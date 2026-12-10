# CLI Lab - Extend Model

**In this laboratory we will see:**

- How to serve a schema with the Data Gateway and work with it from `dgw`
- How to define a schema
- How to extend entities using abstract entities
- How to insert data from a file
- How to run queries from `dgw`: filters, includes, projections and groups

## The lab

`dgw` runs on your terminal; the Data Gateway and MariaDB, in docker compose. The gateway serves the schema `lab`: its
`lambdaORM.yaml` and its `.env` are files of this folder mounted in its workspace. `dgw` reaches it on two ports: the
data (the queries, with the API key) and management (the session of `dgw login`, for the commands of a stage).

![the lab](architecture.svg)

## Schema diagram

`Positions` is abstract: it has no table of its own. `Countries` and `States` extend it, so each one has its own
`latitude` and `longitude`, besides their properties.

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

Create file ".env"

```dotenv
MARIADB_DATABASE=test
MARIADB_USER=test
MARIADB_PASSWORD=test
MARIADB_ROOT_PASSWORD=root
# the source of lambdaORM.yaml: the gateway reaches MariaDB by the name of its service, mariadb
CNN_MARIADB={"host":"mariadb","port":3306,"user":"test","password":"test","database":"test"}
# the API key of the user lab of the gateway (data-gateway.config.yaml); dgw sends it
LAB_API_KEY=lab-local-api-key
```

### Configure Schema

In the schema we will configure:

- Domain
  - An abstract entity, Positions, with the latitude and the longitude
  - The entities Countries and States, which extend Positions
- Infrastructure
  - Default Mapping
  - Default Source (MariaDB)
  - Default Stage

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
  mappings:
    - name: test
  sources:
    - name: test
      dialect: MariaDB
      mapping: test
      connection: ${CNN_MARIADB}
  stages:
    - name: default
      sources:
        - name: test
```

### Configure the Data Gateway

The gateway serves the schema `lab` from `/workspace/lab`. The user `lab` (role `lab.default.owner`: every action on the
schema) comes in with its API key.

Create file "data-gateway.config.yaml"

```yaml
orm:
  schemas:
    - path: lab
      workspace: /workspace/lab
authorization:
  users:
    lab: { roles: [lab.default.owner], keys: [{ name: lab, value: $LAB_API_KEY }] }
authentication:
  adapter: local
  type: apikey
transports:
  http: { port: 9291 }
  management: { port: 9292 }
```

### Configure docker compose

The databases publish no port: only the gateway reaches them, in the network of compose (and `docker exec`, to look
at them).

Create file "docker-compose.yaml"

```yaml
name: dgw-lab-extend-model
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

Log in to management (for `push` and `drop`; the queries go with the API key):

```sh
dgw login
```

### Push

```sh
dgw push
```

The tables have the properties of `Positions` too: see the columns of `Countries`.

```sh
docker exec lab-mariadb mariadb -utest -ptest -e "use test; describe Countries;"
```

Output:

```text
Field      Type         Null  Key  Default  Extra
latitude   varchar(16)  YES        NULL
longitude  varchar(16)  YES        NULL
name       varchar(80)  NO    UNI  NULL
iso3       varchar(3)   NO    PRI  NULL
iso2       varchar(2)   NO         NULL
capital    varchar(80)  YES        NULL
currency   varchar(80)  YES        NULL
region     varchar(80)  YES        NULL
subregion  varchar(80)  YES        NULL
```

### Populate Data

Download the data:

```sh
wget https://raw.githubusercontent.com/lambda-orm/data-gateway-labs/main/source/countries/data.json
```

Insert the countries with their states:

```sh
dgw execute "Countries.bulkInsert().include(p => p.states)" -d @data.json > /dev/null
```

### Queries

The first 5 countries, by name (`page` and `sort` keep the output short and the same every time):

```sh
dgw execute "Countries.sort(p => p.name).page(1,5)"
```

The first 5 states:

```sh
dgw execute "States.sort(p => p.id).page(1,5)"
```

Three countries with their states:

```sh
dgw execute "Countries.sort(p => p.name).page(1,3).include(p => p.states)"
```

Three countries with some fields of their states:

```sh
dgw execute "Countries.sort(p => p.name).page(1,3).include(p => p.states.map(p => [p.name, p.latitude, p.longitude]))"
```

Some fields of three countries, with some fields of their states:

```sh
dgw execute "Countries.map(p => [p.name, p.capital, p.currency, p.region]).sort(p => p.name).page(1,3).include(p => p.states.map(p => [p.name, p.latitude, p.longitude]))"
```

The number of countries by region, as a table:

```sh
dgw execute "Countries.map(p => {region: p.region, count: count(p.iso3)}).sort(p => desc(p.count))" -o table
```

Output:

```text
REGION    COUNT
Africa    60
Americas  57
Europe    53
Asia      50
Oceania   27
          2
Polar     1
```

(two countries have no region)

The number of countries by region and subregion:

```sh
dgw execute "Countries.map(p => {region: p.region, subregion: p.subregion, count: count(p.iso3)}).sort(p => [p.region, p.subregion])" -o table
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
