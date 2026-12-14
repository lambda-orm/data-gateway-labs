# Go Lab - Repository

**In this laboratory we will see:**

- How to use the repositories that `dgw build` generates: insert with relations, first, update, delete
- How a repository runs its queries on the connection to the gateway

## The lab

The application connects to the gateway with the client of Go (the data port, with the API key); `dgw` prepares the schema (management: `build`, `push`, `drop`). The gateway and PostgreSQL run in docker compose.

![the lab](architecture.svg)

## Schema diagram

![schema](schema.svg)

## Pre-requisites

- [Go](https://go.dev) 1.22 or later
- `dgw`, the command line of the Data Gateway (Go 1.22 or later):

```sh
go install github.com/lambda-orm/data-gateway/packages/cli/cmd/dgw@latest
```

`go install` leaves `dgw` in the `bin` folder of Go: add it to the `PATH` if it is not there yet:

```sh
export PATH="$PATH:$(go env GOPATH)/bin"
```

```sh
dgw --version
```

## Create project

Create the folder of the lab and position inside it:

```sh
mkdir lab
cd lab
mkdir orm_state
```

Every file of the next steps is created **inside this folder** (`lab`), and every command runs from it.

Create a Go module with the client of the gateway ([client-go](https://github.com/lambda-orm/data-gateway/tree/main/packages/client-go)):

```sh
go mod init lab
```

```sh
go get github.com/lambda-orm/data-gateway/packages/client-go@latest
```

## Configure

### Configure the variables

The `.env` file has the variables of the lab: docker compose takes the ones of PostgreSQL and of the gateway, the gateway takes the connection of the source from it, and the application its API key.

Create file ".env"

```dotenv
POSTGRES_DB=test
POSTGRES_USER=test
POSTGRES_PASSWORD=test
# the source of lambdaORM.yaml: the gateway reaches PostgreSQL by the name of its service, postgres
CNN_POSTGRES={"host":"postgres","port":5432,"user":"test","password":"test","database":"test"}
# the API key of the user lab of the gateway (data-gateway.config.yaml); dgw and the application send it
LAB_API_KEY=lab-local-api-key
```

### Configure Schema

In the schema we will configure: the entities Countries and States, a source in PostgreSQL, its mapping and its stage.

Create file "lambdaORM.yaml"

```yaml
domain:
  entities:
    - name: Countries
      primaryKey: ["iso3"]
      uniqueKey: ["name"]
      properties:
        - name: name
          required: true
        - name: iso3
          required: true
          length: 3
      relations:
        - name: states
          type: manyToOne
          composite: true
          from: iso3
          entity: States
          to: countryCode
    - name: States
      primaryKey: ["id"]
      uniqueKey: ["countryCode", "name"]
      properties:
        - name: id
          type: integer
          required: true
        - name: name
          required: true
        - name: countryCode
          required: true
          length: 3
      relations:
        - name: country
          from: countryCode
          entity: Countries
          to: iso3
infrastructure:
  sources:
    - name: default
      dialect: PostgreSQL
      mapping: default
      connection: ${CNN_POSTGRES}
  stages:
    - name: default
      sources:
        - name: default
  paths:
    src: src
    domain: countries/domain
```

### Configure the Data Gateway

The gateway serves the schema `lab` from `/workspace/lab`. The user `lab` (role `lab.default.owner`: every action on the
schema, in every stage) comes in with its API key.

Create file "data-gateway.config.yaml"

```yaml
orm:
  schemas:
    - path: lab
      workspace: /workspace/lab
authorization:
  users:
    # lab.default.owner: the whole schema lab, every stage and every action (push, drop, export, import…)
    lab: { roles: [lab.default.owner], keys: [{ name: lab, value: $LAB_API_KEY }] }
authentication:
  adapter: local
  type: apikey
transports:
  http: { port: 9291 }
  management: { port: 9292 }
```

### Configure docker compose

Configure docker compose to create the containers of PostgreSQL and the gateway. The databases publish no port: only the gateway reaches them, in the network of compose (and `docker exec`, to look at them).

Create file "docker-compose.yaml"

```yaml
name: dgw-lab-go-repository
services:
  postgres:
    container_name: lab-postgres
    image: postgres:16
    restart: always
    environment:
      POSTGRES_DB: ${POSTGRES_DB}
      POSTGRES_USER: ${POSTGRES_USER}
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD}
    healthcheck:
      test: ["CMD", "pg_isready", "-U", "${POSTGRES_USER}", "-d", "${POSTGRES_DB}"]
      interval: 5s
      timeout: 5s
      retries: 30
  data-gateway:
    container_name: lab-data-gateway
    image: flaviorita/data-gateway:latest
    restart: always
    depends_on:
      postgres:
        condition: service_healthy
    env_file: .env
    volumes:
      - ./data-gateway.config.yaml:/config/data-gateway.config.yaml:ro
      - ./lambdaORM.yaml:/workspace/lab/lambdaORM.yaml
      - ./.env:/workspace/lab/.env:ro
      - ./orm_state:/workspace/lab/orm_state
    ports:
      - 9291:9291
      - 9292:9292
```

## Start

```sh
docker compose up -d
```

### Connect dgw

Load the variables of the `.env` in the shell (dgw takes the API key from `LAB_API_KEY`):

```sh
set -a; . ./.env; set +a
```

Create the profile of the lab and use it:

```sh
dgw profile set lab --url http://localhost:9291/lab --admin-url http://localhost:9292 --api-key-env LAB_API_KEY
```

```sh
dgw profile use lab
```

Log in to management: `push`, `export`, `import` and `drop` run with this session; the queries (`execute`) go to the
data port with the API key.

```sh
dgw login
```

### Build

`dgw build -l go` generates the code of the schema for the client of Go: `model.go` (a struct by entity, with its relations, in the package `domain`) and a repository by entity (`NewCountryRepository(client)`, on the `Repository[Country]` of the client). `--out` is the folder where it writes them. The model is rewritten on each build, and so are the repositories: once you change a repository, build only the model (`-m`).

```sh
dgw build -l go --out countries/domain
```

```sh
ls countries/domain
```

Output:

```text
model.go  repository_country.go  repository_state.go
```

### Push

```sh
dgw push
```

### The application

The application inserts Argentina with two states through its repository, reads it, changes its name and updates it, sets its name back and deletes it with its states.

Create file "main.go"

```go
package main

import (
	"context"
	"encoding/json"
	"fmt"
	"log"
	"os"

	gateway "github.com/lambda-orm/data-gateway/packages/client-go"

	"lab/countries/domain"
)

func main() {
	ctx := context.Background()
	client, err := gateway.Connect(ctx, "http://localhost:9291/lab", gateway.WithAPIKey(os.Getenv("LAB_API_KEY")))
	if err != nil {
		log.Fatal(err)
	}
	defer client.Close()

	// the repositories that dgw build generated work on the connection to the gateway
	countries := domain.NewCountryRepository(client)
	states := domain.NewStateRepository(client)

	// insert a country with its states
	country := domain.Country{Name: "Argentina", Iso3: "ARG", States: []domain.State{{Id: 1, Name: "Bs As"}, {Id: 2, Name: "Cordoba"}}}
	if _, err := countries.Insert(ctx, country, "p => p.states"); err != nil {
		log.Fatal(err)
	}
	inserted, err := countries.Query().Filter("p => p.iso3 == iso3").Include("p => p.states").First(ctx, map[string]any{"iso3": "ARG"})
	if err != nil {
		log.Fatal(err)
	}
	text, _ := json.Marshal(inserted)
	fmt.Println(string(text))

	// get it, change its name and update it
	arg, err := countries.Query().Filter("p => p.iso3 == 'ARG'").First(ctx, nil)
	if err != nil || arg == nil {
		log.Fatal("ARG is not there ", err)
	}
	fmt.Printf("name is %s\n", arg.Name)
	original := arg.Name
	arg.Name = arg.Name + "1"
	if _, err := countries.Update(ctx, *arg); err != nil {
		log.Fatal(err)
	}

	// get it modified, and set its name back
	modified, err := countries.Query().Filter("p => p.iso3 == 'ARG'").First(ctx, nil)
	if err != nil || modified == nil {
		log.Fatal("ARG is not there ", err)
	}
	fmt.Printf("name is %s\n", modified.Name)
	modified.Name = original
	if _, err := countries.Update(ctx, *modified); err != nil {
		log.Fatal(err)
	}

	// delete its states and it
	if _, err := states.Query().Filter("p => p.countryCode == 'ARG'").DeleteAll(ctx, nil); err != nil {
		log.Fatal(err)
	}
	if _, err := countries.Delete(ctx, *modified); err != nil {
		log.Fatal(err)
	}
	left, err := countries.List(ctx, nil)
	if err != nil {
		log.Fatal(err)
	}
	fmt.Printf("countries left: %d\n", len(left))
}
```

## Run

```sh
go run .
```

## End

Drop the tables:

```sh
dgw drop --confirm default
```

Close the session:

```sh
dgw logout
```

Remove the containers:

```sh
docker compose down
```
