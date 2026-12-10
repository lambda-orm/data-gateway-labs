# CLI Lab - Simple

**In this laboratory we will see:**

- How to use the commands of `dgw`, the command line of the λORM Data Gateway
- How to serve a schema with the Data Gateway: its `lambdaORM.yaml` and its `.env` as volumes of the gateway
- How to define a schema
- How to run a bulkInsert from a file
- How to export data from a schema
- How to import data into a schema from a previously generated export file

## The lab

`dgw` runs on your terminal; the Data Gateway and MariaDB, in docker compose. The gateway serves the schema `lab`: its
`lambdaORM.yaml` and its `.env` are files of this folder mounted in its workspace. `dgw` reaches it on two ports: the
data (the queries, with the API key) and management (the session of `dgw login`, for the commands of a stage).

![the lab](architecture.svg)

## Schema diagram

The schema defines how the entities of the model are mapped with the database tables.

![schema](schema.svg)

## Install dgw

`dgw` is the command line of the [λORM Data Gateway](https://github.com/lambda-orm/data-gateway): it asks the gateway,
and the gateway runs the commands with λORM on its databases. Install it with Go (1.22 or later):

```sh
go install github.com/lambda-orm/data-gateway/packages/cli/cmd/dgw@latest
```

`go install` leaves `dgw` in the `bin` folder of Go (`~/go/bin`): add it to the `PATH` if it is not there yet (`dgw:
command not found`):

```sh
export PATH="$PATH:$(go env GOPATH)/bin"
```

To keep it for the next terminals, add that line to your `~/.bashrc` (or `~/.zshrc`):

```sh
echo 'export PATH="$PATH:$(go env GOPATH)/bin"' >> ~/.bashrc
```

Or download the binary of your system from its [releases](https://github.com/lambda-orm/data-gateway/releases)
(`dgw_<version>_<os>_<arch>`) and put it in a folder of the `PATH`.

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

Every file of the next steps is created **inside this folder** (`lab`), and every command runs from it: docker compose
looks for its `docker-compose.yaml` (and the `.env` it names) in the current folder, or else in the folders above.

`orm_state` is where the gateway keeps what λORM knows of the databases (the model of the last push, the DDL it ran,
the record of each command). It is created here so that it belongs to your user: the gateway runs as the user 1000.

## Configure

### Configure the variables

The `.env` file has the variables of the lab: docker compose takes the ones of MariaDB and of the gateway, and the gateway
takes the connection of the source from it (it is mounted in the workspace of the schema).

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
  - Entities
- Infrastructure
  - Default Mapping
  - Default Source
  - Default Stage

Create file "lambdaORM.yaml" with the Country and State entities, and a MariaDB source whose connection is the variable
`CNN_MARIADB` of the `.env`:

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
  mappings:
    - name: test
      entities: []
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

The gateway serves the schema `lab`, whose workspace is `/workspace/lab` (where its `lambdaORM.yaml` and its `.env` are
mounted). The user `lab` has the role `lab.default.owner`: the whole schema, every stage and every action (`push`,
`drop`, `export`, `import`…). It comes in with its API key, the variable `LAB_API_KEY`. The gateway listens on two
ports: `9291`, the data (the queries), and `9292`, management (the sessions of `dgw login` and the commands of a stage).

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

Configure docker compose to create the following containers:

- mariadb: MariaDB database
- data-gateway: the λORM Data Gateway, with the configuration, the `lambdaORM.yaml`, the `.env` and `orm_state` as
  volumes

The databases publish no port: only the gateway reaches them, in the network of compose (and `docker exec`, to look
at them).

Create file "docker-compose.yaml"

```yaml
name: dgw-lab-simple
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

Create the MariaDB database and start the gateway (it waits until MariaDB is ready):

```sh
docker compose up -d
```

Check that the gateway serves the schema:

```sh
docker logs lab-data-gateway
```

Output:

```text
info  [data-gateway] data-gateway <version> serving 1 schema(s): lab
info  [data-gateway] http listening on 0.0.0.0:9291/
info  [data-gateway] management listening on 0.0.0.0:9292/
```

### Connect dgw

Load the variables of the `.env` in the shell (dgw takes the API key from `LAB_API_KEY`):

```sh
set -a; . ./.env; set +a
```

Create a profile of dgw for the lab: the URL of the schema, the URL of management and the name of the variable that has
the API key (the profile never keeps the key itself):

```sh
dgw profile set lab --url http://localhost:9291/lab --admin-url http://localhost:9292 --api-key-env LAB_API_KEY
```

Use it for the next commands:

```sh
dgw profile use lab
```

Check that dgw reaches the gateway: it shows the versions of dgw, of its Go client and of the gateway.

```sh
dgw version
```

Log in to management: the commands of a stage (`push`, `export`, `import`, `drop`) run with this session. The queries
(`execute`) go to the data port with the API key.

```sh
dgw login
```

See who you are in the gateway: the user `lab`, its role in the schema `lab` and its actions.

```sh
dgw whoami
```

### Push

When executing the push command, the gateway shows what it is going to run (the preview) and asks before running it;
`--yes` runs it without asking. The DDL is executed according to the definition in the schema file:

- Tables, indexes and keys will be created
- The executed code is added to a file in the `orm_state` folder.
- The `default-model.json` file will be created or updated which maintains the source state since the last
  synchronization.

```sh
dgw push
```

Output:

```text
push on the stage default:
-- source test
CREATE TABLE IF NOT EXISTS Countries (name VARCHAR(80) NOT NULL ,iso3 VARCHAR(3) NOT NULL ,CONSTRAINT Countries_PK PRIMARY KEY (iso3));
ALTER TABLE Countries ADD CONSTRAINT Countries_UK UNIQUE (name);
CREATE TABLE IF NOT EXISTS States (id INTEGER NOT NULL ,name VARCHAR(80) NOT NULL ,countryCode VARCHAR(3) NOT NULL ,CONSTRAINT States_PK PRIMARY KEY (id));
ALTER TABLE States ADD CONSTRAINT States_UK UNIQUE (countryCode,name);
ALTER TABLE States ADD CONSTRAINT States_country_FK FOREIGN KEY (countryCode) REFERENCES Countries (iso3);
Run push on the stage default of lab? [y/N] y
✓ pushed on the stage default of lab: 5 sentences run in 47 ms
  ✓ create table Countries
  ✓ add addUk Countries_UK
  ✓ create table States
  ✓ add addUk States_UK
  ✓ add foreign key States_country_FK
```

Files generated:

```text
├── orm_state
│   ├── default-model.json
│   ├── jobs
│   │   └── <id>.json
│   └── test
│       └── ...
```

Verify that the database was created:

```sh
docker exec lab-mariadb mariadb -utest -ptest -e "use test;show tables;"
```

### Populate Data

For the import we will download the following file.

```sh
wget https://raw.githubusercontent.com/lambda-orm/data-gateway-labs/main/source/countries/data.json
```

Then we will execute the following command (it prints the rows inserted). A query goes to the data port with the API
key of the profile (`LAB_API_KEY`), not with the session of `dgw login`: that one is for the commands of a stage.

```sh
dgw execute "Countries.bulkInsert().include(p => p.states)" -d @data.json > /dev/null
```

Verify the rows inserted:

```sh
docker exec lab-mariadb mariadb -utest -ptest -e "use test; select count(*) from Countries; select count(*) from States;"
```

### Export Data

We proceed to export the data from the database with the following command

```sh
dgw export > default-export.json
```

will generate a file called "default-export.json" (each country with its states: the relation is composite)

### Import Data

Before importing we are going to delete all the records:

```sh
dgw execute "States.deleteAll()"
```

```sh
dgw execute "Countries.deleteAll()"
```

We verify that there are no records left:

```sh
dgw execute "Countries.page(1,10).include(p=>p.states)"
```

we import the file that we generate when exporting (the preview shows the rows of each entity)

```sh
dgw import -d @default-export.json
```

Output:

```text
import on the stage default:
Countries: 250 rows
Run import on the stage default of lab? [y/N] y
✓ imported 250 rows on the stage default of lab in 48 ms
  Countries 250
```

(each country with its states: they are imported with it)

We verify that the data was imported.

```sh
dgw execute "Countries.page(1,10).include(p => p.states)"
```

The commands run by the gateway are jobs; `dgw jobs` lists the last ones:

```sh
dgw jobs -o table
```

## End

To finish the lab we drop the tables (dgw asks to confirm the stage):

```sh
dgw drop --confirm default
```

Output:

```text
drop on the stage default:
-- source test
ALTER TABLE States DROP FOREIGN KEY States_country_FK;
DROP TABLE IF EXISTS States;
DROP TABLE IF EXISTS Countries;
✓ dropped on the stage default of lab: 3 sentences run in 32 ms
  ✓ drop foreign key States_country_FK
  ✓ drop table States
  ✓ drop table Countries
```

close the session:

```sh
dgw logout
```

and remove the containers:

```sh
docker compose down
```
