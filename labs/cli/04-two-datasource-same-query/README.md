# CLI Lab - Two data sources, the same query

**In this laboratory we will see:**

- How to define a stage whose entities are in different databases
- How to use environment variables to set the connections to the databases
- How to run a bulkInsert on entities in different databases
- How to see, with `dgw plan`, which database runs each part of a query
- How to export and import the data of entities in different databases

## The lab

`dgw` runs on your terminal; the Data Gateway and two databases, MariaDB and PostgreSQL, in docker compose. The gateway serves the schema `lab`:
its `lambdaORM.yaml` and its `.env` are files of this folder mounted in its workspace. `dgw` reaches it on two ports:
the data (the queries, with the API key) and management (the session of `dgw login`, for the commands of a stage).

![the lab](architecture.svg)

## Schema diagram

One stage, `default`, with two sources: the countries are in MariaDB (`source1`) and their states in PostgreSQL
(`source2`). A query of the domain doesn't know it: λORM sends each part to its database and joins the results.

![schema](schema.svg)

## Install dgw

`dgw` is the command line of the [λORM Data Gateway](https://github.com/lambda-orm/data-gateway). Install it with Go
(1.22 or later):

```sh
go install github.com/lambda-orm/data-gateway/packages/cli/cmd/dgw@latest
```

`go install` leaves `dgw` in the `bin` folder of Go (`~/go/bin`): add it to the `PATH` if it is not there yet (`dgw:
command not found`):

```sh
export PATH="$PATH:$(go env GOPATH)/bin"
```

Or download the binary of your system from its [releases](https://github.com/lambda-orm/data-gateway/releases) and put
it in a folder of the `PATH`.

Test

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

`orm_state` is where the gateway keeps what λORM knows of the databases. It is created here so that it belongs to your
user: the gateway runs as the user 1000.

## Configure

### Configure the variables

The `.env` file has the variables of the lab: docker compose takes the ones of the databases and of the gateway, and the gateway takes the connections of the sources from it.

Create file ".env"

```dotenv
MARIADB_DATABASE=test
MARIADB_USER=test
MARIADB_PASSWORD=test
MARIADB_ROOT_PASSWORD=root
POSTGRES_DB=test
POSTGRES_USER=test
POSTGRES_PASSWORD=test
# the sources of lambdaORM.yaml: the gateway reaches each database by the name of its service
CNN_MARIADB={"host":"mariadb","port":3306,"user":"test","password":"test","database":"test"}
CNN_POSTGRES={"host":"postgres","port":5432,"user":"test","password":"test","database":"test"}
# the API key of the user lab of the gateway (data-gateway.config.yaml); dgw sends it
LAB_API_KEY=lab-local-api-key
```

### Configure Schema

In the schema we will configure:

- Domain
  - The entities Countries and States
- Infrastructure
  - One mapping, `default`
  - Two sources: `source1` in MariaDB and `source2` in PostgreSQL, their connections from the `.env`
  - One stage, `default`: `source1` takes the entity `Countries` and `source2` the entity `States` (`condition`)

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
          length: 3
          required: true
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
  mappings:
    - name: default
  sources:
    - name: source1
      dialect: MariaDB
      mapping: default
      connection: ${CNN_MARIADB}
    - name: source2
      dialect: PostgreSQL
      mapping: default
      connection: ${CNN_POSTGRES}
  stages:
    - name: default
      sources:
        - name: source1
          condition: entity == "Countries"
        - name: source2
          condition: entity == "States"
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

Configure docker compose to create the containers of MariaDB, PostgreSQL and the gateway. The databases publish no port: only the gateway reaches them, in the network of compose (and `docker exec`, to look at them).

Create file "docker-compose.yaml"

```yaml
name: dgw-lab-two-datasource-same-query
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
      mariadb:
        condition: service_healthy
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

### Push

`push` creates each table in its database:

```sh
dgw push
```

Output:

```text
push on the stage default:
-- source source1
CREATE TABLE IF NOT EXISTS Countries (name VARCHAR(80) NOT NULL ,iso3 VARCHAR(3) NOT NULL ,CONSTRAINT Countries_PK PRIMARY KEY (iso3));
ALTER TABLE Countries ADD CONSTRAINT Countries_UK UNIQUE (name);
-- source source2
CREATE TABLE IF NOT EXISTS States (id INTEGER NOT NULL ,name TEXT NOT NULL ,countryCode VARCHAR(3) NOT NULL ,CONSTRAINT States_PK PRIMARY KEY (id));
ALTER TABLE States ADD CONSTRAINT States_UK UNIQUE (countryCode,name);
```

`Countries` is in MariaDB:

```sh
docker exec lab-mariadb mariadb -utest -ptest -e "use test; show tables;"
```

and `States` in PostgreSQL:

```sh
docker exec lab-postgres psql -U test -d test -c "\dt"
```

(no foreign key between them: they are in different databases)

### Populate Data

Download the data:

```sh
wget https://raw.githubusercontent.com/lambda-orm/data-gateway-labs/main/source/countries/data.json
```

One `bulkInsert` writes the countries in MariaDB and their states in PostgreSQL:

```sh
dgw execute "Countries.bulkInsert().include(p => p.states)" -d @data.json > /dev/null
```

Count them in each database:

```sh
docker exec lab-mariadb mariadb -utest -ptest -e "use test; select count(*) from Countries;"
```

```sh
docker exec lab-postgres psql -U test -d test -c "select count(*) from States"
```

### Query

A query with the countries and their states, from both databases:

```sh
dgw execute "Countries.sort(p => p.name).page(1,3).include(p => p.states)"
```

How λORM runs it: a sentence in each database, then it joins the results:

```sh
dgw plan "Countries.sort(p => p.name).page(1,3).include(p => p.states)"
```

Output:

```text
{
  "children": [
    {
      "dialect": "PostgreSQL",
      "entity": "States",
      "sentence": "SELECT s.id AS \"id\", s.name AS \"name\", s.countryCode AS \"countryCode\", s.countryCode AS \"LambdaOrmParentId\" FROM States s  WHERE  s.countryCode IN ($1) ",
      "source": "source2"
    }
  ],
  "dialect": "MariaDB",
  "entity": "Countries",
  "sentence": "SELECT c.name AS name, c.iso3 AS iso3, c.iso3 AS `__iso3` FROM Countries c  ORDER BY c.name asc  LIMIT 0,3 ",
  "source": "source1"
}
```

The countries come from MariaDB (`source1`); then, with their `iso3`, their states from PostgreSQL (`source2`).

### Export Data

```sh
dgw export > default-export.json
```

### Delete Data

```sh
dgw execute "States.deleteAll()"
```

```sh
dgw execute "Countries.deleteAll()"
```

```sh
dgw execute "Countries.map(p => count(1))"
```

### Import Data

```sh
dgw import -d @default-export.json
```

```sh
dgw execute "Countries.sort(p => p.name).page(1,3).include(p => p.states)"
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
