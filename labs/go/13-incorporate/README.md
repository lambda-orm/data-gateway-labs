# Go Lab - Incorporate

**In this laboratory we will see:**

- How to run the command `incorporate` from the application: the entities of some data in the schema, their tables and the data
- How to query the data incorporated with the client

## The lab

The application administers the gateway with the package `admin` of the client (`admin.New`, a session with the API key, `Command`): a session on its management port, with the API key, and the commands of λORM on the stage as jobs. The gateway and MariaDB run in docker compose; the `lambdaORM.yaml` is a volume of this folder, so what the gateway writes in it is seen here.

![the lab](architecture.svg)

## Pre-requisites

- [Go](https://go.dev) 1.22 or later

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

The `.env` file has the variables of the lab: docker compose takes the ones of MariaDB and of the gateway, the gateway takes the connection of the source from it, and the application its API key.

Create file ".env"

```dotenv
MARIADB_DATABASE=test
MARIADB_USER=test
MARIADB_PASSWORD=test
MARIADB_ROOT_PASSWORD=root
# the source of lambdaORM.yaml: the gateway reaches MariaDB by the name of its service, mariadb
CNN_MARIADB={"host":"mariadb","port":3306,"user":"test","password":"test","database":"test"}
# the API key of the user lab of the gateway (data-gateway.config.yaml); the application sends it
LAB_API_KEY=lab-local-api-key
```

### Configure Schema

In the schema we will configure only the infrastructure: a source in MariaDB, its mapping and its stage. The domain has no entities.

Create file "lambdaORM.yaml"

```yaml
# The schema of the lab: the domain starts empty, the application (incorporate) brings the entities of some data to it
domain:
  entities: []
infrastructure:
  mappings:
    - name: default
  sources:
    - name: default
      dialect: MariaDB
      mapping: default
      connection: ${CNN_MARIADB}
  stages:
    - name: default
      sources:
        - name: default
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

Configure docker compose to create the containers of MariaDB and the gateway. The databases publish no port: only the gateway reaches them, in the network of compose (and `docker exec`, to look at them).

Create file "docker-compose.yaml"

```yaml
name: dgw-lab-go-incorporate
services:
  mariadb:
    container_name: lab-mariadb
    image: mariadb:11
    restart: always
    environment:
      MARIADB_DATABASE: ${MARIADB_DATABASE}
      MARIADB_USER: ${MARIADB_USER}
      MARIADB_PASSWORD: ${MARIADB_PASSWORD}
      MARIADB_ROOT_PASSWORD: ${MARIADB_ROOT_PASSWORD}
    healthcheck:
      test: ["CMD", "healthcheck.sh", "--connect", "--innodb_initialized"]
      interval: 5s
      timeout: 5s
      retries: 30
  data-gateway:
    container_name: lab-data-gateway
    image: flaviorita/data-gateway:latest
    restart: always
    depends_on:
      mariadb:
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

Load the variables of the `.env` in the shell (the application takes its API key from `LAB_API_KEY`):

```sh
set -a; . ./.env; set +a
```

### Download the data

```sh
wget https://raw.githubusercontent.com/lambda-orm/data-gateway-labs/main/source/countries/countries.json
```

### The application

The application runs `incorporate` with the data of `countries.json` and queries Argentina, with its region and its time zones.

Create file "main.go"

```go
package main

import (
	"context"
	"encoding/json"
	"fmt"
	"log"
	"os"
	"strings"

	gateway "github.com/lambda-orm/data-gateway/packages/client-go"
	"github.com/lambda-orm/data-gateway/packages/client-go/admin"
)

func main() {
	ctx := context.Background()
	client, err := admin.New("http://localhost:9292")
	if err != nil {
		log.Fatal(err)
	}
	if _, err := client.Login(ctx, admin.APIKey(os.Getenv("LAB_API_KEY"), ""), admin.ClientInfo{App: "lab"}); err != nil {
		log.Fatal(err)
	}
	defer client.Logout(ctx)

	text, err := os.ReadFile("countries.json")
	if err != nil {
		log.Fatal(err)
	}
	var data any
	if err := json.Unmarshal(text, &data); err != nil {
		log.Fatal(err)
	}
	request := admin.CommandRequest{Data: data, Name: "Countries"}

	// what incorporate would do: the diff of the lambdaORM.yaml, the rows of each entity and the sentences of its push
	preview, err := client.Preview(ctx, "lab", "incorporate", request)
	if err != nil {
		log.Fatal(err)
	}
	var rows struct {
		Rows map[string]int `json:"rows"`
	}
	_ = json.Unmarshal(preview.Raw, &rows)
	fmt.Printf("rows: %v\n", rows.Rows)

	// incorporate: the entities of the data in the schema, their tables and the data
	job, err := client.Command(ctx, "lab", "incorporate", request, admin.RunRequest{})
	if err != nil {
		log.Fatal(err)
	}
	var result struct {
		Results []struct {
			Description string `json:"description"`
		} `json:"results"`
	}
	_ = json.Unmarshal(job.Result, &result)
	var done []string
	for _, r := range result.Results {
		done = append(done, r.Description)
	}
	fmt.Printf("incorporate: %s\n", strings.Join(done, "; "))
	schema, err := os.ReadFile("lambdaORM.yaml")
	if err != nil {
		log.Fatal(err)
	}
	fmt.Println(strings.Join(strings.Split(string(schema), "\n")[:12], "\n"))

	// the data is there, with its relations
	gw, err := gateway.Connect(ctx, "http://localhost:9291/lab", gateway.WithAPIKey(os.Getenv("LAB_API_KEY")))
	if err != nil {
		log.Fatal(err)
	}
	defer gw.Close()
	argentina, err := gw.Execute(ctx, "Countries.include(p => [p.region, p.timezones]).filter(p => p.name == name)", map[string]any{"name": "Argentina"}, nil)
	if err != nil {
		log.Fatal(err)
	}
	shown, _ := json.MarshalIndent(argentina, "", "  ")
	fmt.Println(string(shown))
}
```

## Run

```sh
go run .
```

## End

Remove the containers (with the tables):

```sh
docker compose down
```
