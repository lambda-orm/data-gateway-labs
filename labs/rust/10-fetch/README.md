# Rust Lab - Fetch and read

**In this laboratory we will see:**

- How to administer the gateway from the application: the module `admin` of the client (`AdminClient::new`, a session with the API key, `command`)
- How to read what a database has, as λORM reads it (`structure`): its tables, columns, types, keys and relations
- How to compare a database with the schema (the command `fetch`, as a job)

## The lab

The application administers the gateway with the module `admin` of the client (`AdminClient::new`, a session with the API key, `command`): a session on its management port, with the API key, and the commands of λORM on the stage as jobs. The gateway and MariaDB run in docker compose; the `lambdaORM.yaml` is a volume of this folder, so what the gateway writes in it is seen here.

![the lab](architecture.svg)

## Pre-requisites

- [Rust](https://www.rust-lang.org/tools/install) 1.80 or later

## Create project

Create the folder of the lab and position inside it:

```sh
mkdir lab
cd lab
mkdir orm_state
```

Every file of the next steps is created **inside this folder** (`lab`), and every command runs from it.

Create a Rust project with the client of the gateway ([lambdaorm-data-gateway-client](https://crates.io/crates/lambdaorm-data-gateway-client)), tokio and serde_json:

```sh
cargo init --name lab
```

```sh
cargo add lambdaorm-data-gateway-client
```

```sh
cargo add tokio --features macros,rt-multi-thread
```

```sh
cargo add serde_json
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
name: dgw-lab-rust-fetch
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

Create file "src/main.rs"

```rust
use lambdaorm_gateway::admin::{AdminClient, ClientInfo, CommandRequest, Credential, RunRequest};
use serde_json::Value;

/// The items of an array of JSON (none when it is not one)
fn items(value: &Value) -> &[Value] {
    value.as_array().map_or(&[], |a| a.as_slice())
}

#[tokio::main]
async fn main() -> Result<(), Box<dyn std::error::Error>> {
    // the administration of the gateway (its management port): a session with the API key of the .env
    let key = std::env::var("LAB_API_KEY")?;
    let mut admin = AdminClient::new("http://localhost:9292")?;
    admin.login(Credential::api_key(&key, None), ClientInfo { app: Some("lab".into()), ..Default::default() }).await?;

    // what λORM reads of the databases of the stage: by table, its columns (with their type), keys and relations
    let structure = admin.structure("lab", None, None).await?;
    std::fs::write("mappings.json", serde_json::to_string_pretty(&structure)?)?;
    let tables: Vec<&str> = items(&structure["mappings"][0]["entities"]).iter().filter_map(|e| e["name"].as_str()).collect();
    println!("tables read: {}", tables.join(", "));

    // the differences between the databases and the schema (fetch), as a job
    let job = admin.command("lab", "fetch", &CommandRequest::default(), RunRequest::default()).await?;
    let fetched = job.result.unwrap_or_default();
    for mapping in items(&fetched) {
        for entity in items(&mapping["entities"]) {
            let differences: Vec<&str> = items(&entity["differences"]).iter().filter_map(|d| d.as_str()).collect();
            println!("{}: {}", entity["name"].as_str().unwrap_or_default(), differences.join(", "));
        }
    }
    admin.logout().await?;
    Ok(())
}
```

## Run

```sh
cargo run -q
```

## End

Remove the containers (with the tables):

```sh
docker compose down
```
