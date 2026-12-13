# Python Lab - Fetch and read

**In this laboratory we will see:**

- How to administer the gateway from the application: the module `admin` of the client (`AdminClient`, a session with the API key, `command`)
- How to read what a database has, as λORM reads it (`structure`): its tables, columns, types, keys and relations
- How to compare a database with the schema (the command `fetch`, as a job)

## The lab

The application administers the gateway with the module `admin` of the client (`AdminClient`, a session with the API key, `command`): a session on its management port, with the API key, and the commands of λORM on the stage as jobs. The gateway and MariaDB run in docker compose; the `lambdaORM.yaml` is a volume of this folder, so what the gateway writes in it is seen here.

![the lab](architecture.svg)

## Pre-requisites

- [Python](https://www.python.org/downloads) 3.10 or later, with `venv`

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
name: dgw-lab-python-fetch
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

### Create the tables and their data

The tables of Northwind, created by its own script:

```sh
wget https://raw.githubusercontent.com/lambda-orm/data-gateway-labs/main/source/northwind/northwind-mysql.sql
```

```sh
docker exec -i lab-mariadb mariadb -uroot -proot test < northwind-mysql.sql
```

### The application

The application reads the structure of the database into `mappings.json` and lists what `fetch` finds: every table is missing in the model.

Create file "main.py"

```python
import json
import os

from lambdaorm_gateway.admin import AdminClient, ClientInfo, Credential

# the administration of the gateway (its management port): a session with the API key of the .env
admin = AdminClient("http://localhost:9292")
admin.login(Credential.api_key(os.environ["LAB_API_KEY"]), ClientInfo(app="lab"))
try:
    # what λORM reads of the databases of the stage: by table, its columns (with their type), keys and relations
    structure = admin.structure("lab")
    with open("mappings.json", "w") as file:
        json.dump(structure, file, indent=2, ensure_ascii=False)
    tables = [entity["name"] for entity in structure["mappings"][0]["entities"]]
    print(f"tables read: {', '.join(tables)}")

    # the differences between the databases and the schema (fetch), as a job
    job = admin.command("lab", "fetch")
    for mapping in job.get("result") or []:
        for entity in mapping.get("entities") or []:
            print(f"{entity['name']}: {', '.join(entity.get('differences') or [])}")
finally:
    admin.logout()
```

## Run

```sh
.venv/bin/python main.py
```

## End

Remove the containers (with the tables):

```sh
docker compose down
```
