# Rust Lab - Incorporate

**In this laboratory we will see:**

- How to run the command `incorporate` from the application: the entities of some data in the schema, their tables and the data
- How to query the data incorporated with the client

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
name: dgw-lab-rust-incorporate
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

Create file "src/main.rs"

```rust
use lambdaorm_gateway::admin::{AdminClient, ClientInfo, CommandRequest, Credential, RunRequest};
use lambdaorm_gateway::{Client, Options};
use serde_json::{json, Value};

/// The items of an array of JSON (none when it is not one)
fn items(value: &Value) -> &[Value] {
    value.as_array().map_or(&[], |a| a.as_slice())
}

#[tokio::main]
async fn main() -> Result<(), Box<dyn std::error::Error>> {
    let key = std::env::var("LAB_API_KEY")?;
    let mut admin = AdminClient::new("http://localhost:9292")?;
    admin.login(Credential::api_key(&key, None), ClientInfo { app: Some("lab".into()), ..Default::default() }).await?;

    let data: Value = serde_json::from_str(&std::fs::read_to_string("countries.json")?)?;
    let request = CommandRequest { data: Some(data), name: Some("Countries".into()), ..Default::default() };

    // what incorporate would do: the diff of the lambdaORM.yaml, the rows of each entity and the sentences of its push
    let preview = admin.preview("lab", "incorporate", &request).await?;
    println!("rows: {}", preview.raw["rows"]);

    // incorporate: the entities of the data in the schema, their tables and the data
    let job = admin.command("lab", "incorporate", &request, RunRequest::default()).await?;
    let result = job.result.unwrap_or_default();
    let done: Vec<&str> = items(&result["results"]).iter().filter_map(|r| r["description"].as_str()).collect();
    println!("incorporate: {}", done.join("; "));
    let schema = std::fs::read_to_string("lambdaORM.yaml")?;
    println!("{}", schema.lines().take(12).collect::<Vec<_>>().join("\n"));
    admin.logout().await?;

    // the data is there, with its relations
    let client = Client::connect("http://localhost:9291/lab", Options::new().api_key(&key)).await?;
    let query = "Countries.include(p => [p.region, p.timezones]).filter(p => p.name == name)";
    let argentina = client.execute(query, json!({ "name": "Argentina" }), None).await?;
    println!("{}", serde_json::to_string_pretty(&argentina)?);
    client.close().await;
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
