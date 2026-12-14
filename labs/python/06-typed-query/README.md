# Python Lab - Typed query

**In this laboratory we will see:**

- How to build typed queries with the metamodel `dgw build -l python` writes (`Countries`, `States`), with the operators of Python and the functions of λORM, like SQLAlchemy
- How the values of a typed query go to its data as variables, never into its text
- How to write includes with their own clauses, aggregates with having, and deletes with a typed query

## The lab

The application connects to the gateway with the client of Python (the data port, with the API key); `dgw` prepares the schema (management: `build`, `push`, `drop`). The gateway and PostgreSQL run in docker compose.

![the lab](architecture.svg)

## Schema diagram

![schema](schema.svg)

## Pre-requisites

- [Python](https://www.python.org/downloads) 3.10 or later, with `venv`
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

Create a virtual environment with the client of the gateway ([lambdaorm-data-gateway-client](https://pypi.org/project/lambdaorm-data-gateway-client)):

```sh
python3 -m venv .venv
```

```sh
.venv/bin/pip install -q lambdaorm-data-gateway-client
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
name: dgw-lab-python-typed-query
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

`dgw build -l python` generates the code of the schema for the client of Python: `model.py` (a dataclass by entity, `Country` and `State`, with `from_json` and `to_json` for the names of the JSON, and the metamodel of each entity, `Countries` and `States`: its properties and relations for the typed queries), a repository by entity (`CountryRepository(client)`, a `Repository` of the client that makes a `Country` of each row) and `__init__.py`. `--out` is the folder where it writes them. The model and `__init__.py` are rewritten on each build, and so are the repositories: once you change a repository, build only the model (`-m`).

```sh
dgw build -l python --out domain
```

```sh
ls domain
```

Output:

```text
country_repository.py  __init__.py  model.py  state_repository.py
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

The application inserts the countries of `data.json` with their states and builds typed queries with `Countries` and `States`: one with `filter`, `map` and `sort`; one country with its states that start with B (an include with its own `filter` and `sort`); the countries with more than 30 states (`having` and `func.count`); and deletes everything. It prints the text of λORM of the queries: their values are variables (`_v1`, `_v2`…) of their data. `&`, `|` and `~` are the `and`, `or` and `not` of a condition.

Create file "main.py"

```python
import json
import os

from lambdaorm_gateway import connect
from lambdaorm_gateway.typed import delete_all, func, query, select

from domain import Countries, Country, CountryRepository, StateRepository, States

# Connect to the schema lab of the gateway, with the API key of the .env
with connect("http://localhost:9291/lab", api_key=os.environ["LAB_API_KEY"]) as client:
    countries = CountryRepository(client)
    states = StateRepository(client)

    # The countries of data.json, with their states, read into the model that dgw build generated
    with open("data.json") as file:
        data = [Country.from_json(row) for row in json.load(file)]
    countries.bulk_insert(data, "p => p.states")

    # the countries that start with A, as country and code, sorted: every property comes from the metamodel
    by_letter = (query(Countries)
                 .filter(Countries.name.starts_with("A"))
                 .map(select(country=Countries.name, code=Countries.iso3))
                 .sort(Countries.name.asc()))
    text, values = by_letter.build()
    print(text)
    print(values)
    for row in countries.run(by_letter):
        print(row["code"], row["country"])

    # a country with its states that start with B: the include has its own clauses
    argentina = countries.fetch(
        query(Countries)
        .filter(Countries.iso3 == "ARG")
        .include(Countries.states.filter(States.name.starts_with("B")).sort(States.name.asc()))
    )[0]
    print(f"{argentina.name}: {len(argentina.states or [])} states that start with B")

    # the countries with more than 30 states: aggregates, a having and a relation in the map
    many = (query(States)
            .map(select(country=States.country.name, states=func.count(States.id)))
            .having(func.count(States.id) > 30)
            .sort(States.country.name.asc()))
    print(many.text)
    for row in states.run(many):
        print(row["country"], row["states"])

    # delete everything: delete_all of a query deletes the rows of its filter (none: all)
    print("states deleted:", states.count(delete_all(States)))
    print("countries deleted:", countries.count(delete_all(Countries)))
```

## Run

```sh
.venv/bin/python main.py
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
