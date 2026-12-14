# Go Lab - Queries

**In this laboratory we will see:**

- How to write queries of λORM as text: include, sort, page, map, aggregates, variables
- How to read their rows into the model, or into a type of the program (the shape of a map)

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

In the schema we will configure: the entities Countries and States, with the position of the states (an abstract entity, Positions, that States extends), a source in PostgreSQL, its mapping and its stage.

Create file "lambdaORM.yaml"

```yaml
domain:
  entities:
    - name: Positions
      abstract: true
      properties:
        - name: latitude
          length: 16
        - name: longitude
          length: 16
    - name: Countries
      extends: Positions
      primaryKey: ["iso3"]
      uniqueKey: ["name"]
      properties:
        - name: name
          required: true
        - name: iso3
          length: 3
          required: true
        - name: iso2
          required: true
          length: 2
        - name: capital
        - name: currency
        - name: region
        - name: subregion
      relations:
        - name: states
          type: manyToOne
          composite: true
          from: iso3
          entity: States
          to: countryCode
    - name: States
      extends: Positions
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
name: dgw-lab-go-queries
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

### Download Data

```sh
wget https://raw.githubusercontent.com/lambda-orm/data-gateway-labs/main/source/countries/data.json
```

### The application

The application inserts the countries of `data.json` and runs some queries: the countries with their states, a page of them, the number of countries by region (a map, read into a type of the program) and the countries of a region (a query with a variable).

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

// show prints a result as JSON
func show(title string, result any) {
	text, _ := json.MarshalIndent(result, "", "  ")
	fmt.Printf("%s\n%s\n", title, text)
}

func main() {
	ctx := context.Background()
	client, err := gateway.Connect(ctx, "http://localhost:9291/lab", gateway.WithAPIKey(os.Getenv("LAB_API_KEY")))
	if err != nil {
		log.Fatal(err)
	}
	defer client.Close()

	text, err := os.ReadFile("data.json")
	if err != nil {
		log.Fatal(err)
	}
	var data []domain.Country
	if err := json.Unmarshal(text, &data); err != nil {
		log.Fatal(err)
	}
	if _, err := client.Execute(ctx, "Countries.bulkInsert().include(p => p.states)", data, nil); err != nil {
		log.Fatal(err)
	}

	// 3 countries with the name of their states, read into the model
	countries, err := gateway.ExecuteInto[[]domain.Country](ctx, client,
		"Countries.include(p => p.states.map(p => p.name)).sort(p => p.name).page(1, 3)", nil, nil)
	if err != nil {
		log.Fatal(err)
	}
	show("3 countries with their states", countries)

	// 2 countries with some fields of their states
	countries, err = gateway.ExecuteInto[[]domain.Country](ctx, client,
		"Countries.include(p => p.states.map(p => [p.name, p.latitude, p.longitude])).sort(p => p.name).page(1, 2)", nil, nil)
	if err != nil {
		log.Fatal(err)
	}
	show("2 countries with some fields of their states", countries)

	// a map answers its own shape: a struct of the program
	type byRegion struct {
		Region string `json:"region"`
		Count  int    `json:"count"`
	}
	regions, err := gateway.ExecuteInto[[]byRegion](ctx, client,
		"Countries.map(p => { region: p.region, count: count(p.iso3) }).sort(p => desc(p.count))", nil, nil)
	if err != nil {
		log.Fatal(err)
	}
	show("The number of countries by region", regions)

	// a query with variables: the countries of a region
	inRegion, err := client.Execute(ctx, "Countries.filter(p => p.region == region).map(p => p.name).sort(p => p.name).page(1, 5)",
		map[string]any{"region": "Oceania"}, nil)
	if err != nil {
		log.Fatal(err)
	}
	show("5 countries of Oceania", inRegion)

	for _, query := range []string{"States.deleteAll()", "Countries.deleteAll()"} {
		if _, err := client.Execute(ctx, query, nil, nil); err != nil {
			log.Fatal(err)
		}
	}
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
