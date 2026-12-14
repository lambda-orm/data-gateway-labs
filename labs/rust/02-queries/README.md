# Rust Lab - Queries

**In this laboratory we will see:**

- How to write queries of λORM as text: include, sort, page, map, aggregates, variables
- How to read their rows into the model, or into a type of the program (the shape of a map)

## The lab

The application connects to the gateway with the client of Rust (the data port, with the API key); `dgw` prepares the schema (management: `build`, `push`, `drop`). The gateway and PostgreSQL run in docker compose.

![the lab](architecture.svg)

## Schema diagram

![schema](schema.svg)

## Pre-requisites

- [Rust](https://www.rust-lang.org/tools/install) 1.80 or later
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

Create a Rust project with the client of the gateway ([lambdaorm-data-gateway-client](https://crates.io/crates/lambdaorm-data-gateway-client)), tokio, serde and serde_json:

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
cargo add serde --features derive
```

```sh
cargo add serde_json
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
name: dgw-lab-rust-queries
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

`dgw build -l rust` generates the code of the schema for the client of Rust: `model.rs` (a struct by entity, `Country` and `State`, with serde, and the metamodel of each entity, `Countries` and `States`: its properties and relations as constants for the typed queries), a repository by entity (`CountryRepository::new(&client)`, on the `Repository<Country>` of the client) and `mod.rs`. `--out` is the folder where it writes them. The model and `mod.rs` are rewritten on each build, and so are the repositories: once you change a repository, build only the model (`-m`).

```sh
dgw build -l rust --out src/domain
```

```sh
ls src/domain
```

Output:

```text
country_repository.rs  mod.rs  model.rs  state_repository.rs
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

Create file "src/main.rs"

```rust
mod domain;

use domain::model::Country;
use lambdaorm_gateway::{Client, Options};
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};

/// prints a result as JSON
fn show(title: &str, result: &impl Serialize) -> serde_json::Result<()> {
    println!("{title}\n{}", serde_json::to_string_pretty(result)?);
    Ok(())
}

// a map answers its own shape: a struct of the program
#[derive(Debug, Serialize, Deserialize)]
struct ByRegion {
    // the countries without a region are a group too: its region is null
    region: Option<String>,
    count: i64,
}

#[tokio::main]
async fn main() -> Result<(), Box<dyn std::error::Error>> {
    let key = std::env::var("LAB_API_KEY")?;
    let client = Client::connect("http://localhost:9291/lab", Options::new().api_key(&key)).await?;

    let data: Vec<Country> = serde_json::from_str(&std::fs::read_to_string("data.json")?)?;
    client.execute("Countries.bulkInsert().include(p => p.states)", &data, None).await?;

    // 3 countries with the name of their states, read into the model
    let countries: Vec<Country> =
        client.execute_as("Countries.include(p => p.states.map(p => p.name)).sort(p => p.name).page(1, 3)", (), None).await?;
    show("3 countries with their states", &countries)?;

    // 2 countries with some fields of their states
    let countries: Vec<Country> = client
        .execute_as("Countries.include(p => p.states.map(p => [p.name, p.latitude, p.longitude])).sort(p => p.name).page(1, 2)", (), None)
        .await?;
    show("2 countries with some fields of their states", &countries)?;

    let regions: Vec<ByRegion> =
        client.execute_as("Countries.map(p => { region: p.region, count: count(p.iso3) }).sort(p => desc(p.count))", (), None).await?;
    show("The number of countries by region", &regions)?;

    // a query with variables: the countries of a region
    let in_region: Value = client
        .execute("Countries.filter(p => p.region == region).map(p => p.name).sort(p => p.name).page(1, 5)", json!({ "region": "Oceania" }), None)
        .await?;
    show("5 countries of Oceania", &in_region)?;

    for query in ["States.deleteAll()", "Countries.deleteAll()"] {
        client.execute(query, (), None).await?;
    }
    client.close().await;
    Ok(())
}
```

## Run

```sh
cargo run -q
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
