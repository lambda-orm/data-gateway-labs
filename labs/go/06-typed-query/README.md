# Go Lab - Typed query

**In this laboratory we will see:**

- How to build the queries of a repository with the metamodel of its entity (`QCountry`), checked by the compiler
- How the values of a typed query go to its data as variables, never into its text
- How to write includes with their own clauses, aggregates with having, and deletes with a typed query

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
name: dgw-lab-go-typed-query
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

`dgw build -l go` generates the code of the schema for the client of Go: `model.go` (a struct by entity, with its relations, in the package `domain`) a repository by entity (`NewCountryRepository(client)`, on the `Repository[Country]` of the client) and `metamodel.go` (the metamodel of each entity, `QCountry` and `QState`: its properties as fields of their type, its relations as methods), for the typed queries. `--out` is the folder where it writes them. The model is rewritten on each build, and so are the repositories: once you change a repository, build only the model (`-m`).

```sh
dgw build -l go --out countries/domain
```

```sh
ls countries/domain
```

Output:

```text
metamodel.go  model.go  repository_country.go  repository_state.go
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

The application inserts the countries of `data.json` with their states, builds typed queries with `QCountry` and `QState` (`gateway.Typed(countries.Repository, domain.NewQCountry)`): one with `Filter`, `Map` and `Sort`, read into a struct with `gateway.TypedList`; one country with its states that start with B (an include with its own `Filter` and `Sort`); the countries with more than 30 states (`Having` and `query.Count()`); and deletes everything. Each query prints the text of λORM it writes: its values are variables (`_v1`, `_v2`…) of its data.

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
	"github.com/lambda-orm/data-gateway/packages/client-go/query"

	"lab/countries/domain"
)

func main() {
	ctx := context.Background()
	client, err := gateway.Connect(ctx, "http://localhost:9291/lab", gateway.WithAPIKey(os.Getenv("LAB_API_KEY")))
	if err != nil {
		log.Fatal(err)
	}
	defer client.Close()

	countries := domain.NewCountryRepository(client)
	states := domain.NewStateRepository(client)
	text, err := os.ReadFile("data.json")
	if err != nil {
		log.Fatal(err)
	}
	var data []domain.Country
	if err := json.Unmarshal(text, &data); err != nil {
		log.Fatal(err)
	}
	if _, err := countries.BulkInsert(ctx, data, "p => p.states"); err != nil {
		log.Fatal(err)
	}

	// the countries that start with A, as country and code, sorted: the compiler checks every property
	type row struct {
		Country string `json:"country"`
		Code    string `json:"code"`
	}
	byLetter := gateway.Typed(countries.Repository, domain.NewQCountry).
		Filter(func(p domain.QCountry) query.Condition { return p.Name.StartsWith("A") }).
		Map(func(p domain.QCountry) query.Projection { return query.Project("country", p.Name).And("code", p.Iso3) }).
		Sort(func(p domain.QCountry) query.Expr { return p.Name })
	fmt.Println(byLetter.Text())
	fmt.Println(byLetter.Values())
	rows, err := gateway.TypedList[row](ctx, byLetter)
	if err != nil {
		log.Fatal(err)
	}
	for _, r := range rows {
		fmt.Printf("%s %s\n", r.Code, r.Country)
	}

	// a country with its states that start with B: the include has its own clauses
	argentina, err := gateway.Typed(countries.Repository, domain.NewQCountry).
		Filter(func(p domain.QCountry) query.Condition { return p.Iso3.Eq("ARG") }).
		Include(func(p domain.QCountry) query.Expr {
			return p.States().
				Filter(func(s domain.QState) query.Condition { return s.Name.StartsWith("B") }).
				Sort(func(s domain.QState) query.Expr { return s.Name })
		}).
		First(ctx)
	if err != nil || argentina == nil {
		log.Fatal("no Argentina ", err)
	}
	fmt.Printf("%s: %d states that start with B\n", argentina.Name, len(argentina.States))

	// the countries with more than 30 states: aggregates, a having and a relation in the map
	type total struct {
		Country string `json:"country"`
		States  int64  `json:"states"`
	}
	many := gateway.Typed(states.Repository, domain.NewQState).
		Having(func(s domain.QState) query.Condition { return query.Count().Gt(30) }).
		Map(func(s domain.QState) query.Projection {
			return query.Project("country", s.Country().Name).And("states", query.Count())
		}).
		Sort(func(s domain.QState) query.Expr { return s.Country().Name })
	fmt.Println(many.Text())
	totals, err := gateway.TypedList[total](ctx, many)
	if err != nil {
		log.Fatal(err)
	}
	for _, t := range totals {
		fmt.Printf("%s %d\n", t.Country, t.States)
	}

	// delete everything: DeleteAll of a typed query deletes the rows of its filter (none: all)
	deleted, err := gateway.Typed(states.Repository, domain.NewQState).DeleteAll(ctx)
	if err != nil {
		log.Fatal(err)
	}
	fmt.Printf("states deleted: %d\n", deleted)
	deleted, err = gateway.Typed(countries.Repository, domain.NewQCountry).DeleteAll(ctx)
	if err != nil {
		log.Fatal(err)
	}
	fmt.Printf("countries deleted: %d\n", deleted)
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
