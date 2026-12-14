# Kotlin Lab - Transaction

**In this laboratory we will see:**

- How to run several writes in one transaction: a script of λORM the gateway runs
- How a script that fails leaves nothing written

## The lab

The application connects to the gateway with the client of Java (the data port, with the API key); `dgw` prepares the schema (management: `build`, `push`, `drop`). The gateway and PostgreSQL run in docker compose.

![the lab](architecture.svg)

## Schema diagram

![schema](schema.svg)

## Pre-requisites

- Java 17 or later and [Gradle](https://gradle.org) 8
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

Create a Gradle project with Kotlin and the client of the gateway (the one of Java, [io.github.lambda-orm:data-gateway-client](https://central.sonatype.com/artifact/io.github.lambda-orm/data-gateway-client)):

Create file "settings.gradle.kts"

```kotlin
rootProject.name = "lab"
```

Create file "build.gradle.kts"

```kotlin
plugins {
    kotlin("jvm") version "2.1.21"
    application
}

repositories {
    mavenCentral()
}

dependencies {
    // the client of the gateway (the one of Java): its latest version from 0.6.0
    implementation("io.github.lambda-orm:data-gateway-client:[0.6.0,)")
}

application {
    mainClass.set("lab.MainKt")
}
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
# scripts: what the application runs in one transaction (executeScript)
scripts: { enabled: true }
transports:
  http: { port: 9291 }
  management: { port: 9292 }
```

### Configure docker compose

Configure docker compose to create the containers of PostgreSQL and the gateway. The databases publish no port: only the gateway reaches them, in the network of compose (and `docker exec`, to look at them).

Create file "docker-compose.yaml"

```yaml
name: dgw-lab-kotlin-transaction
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

`dgw build -l kotlin` generates the code of the schema for the client of Java: `Model.kt` (a data class by entity, with its relations, in the package `countries.domain`, the one of `paths.domain`) and a repository by entity (`CountryRepository(client)`, a `Repository<Country>` of the client of Java). `--out` is the folder where it writes them. The model is rewritten on each build, and so are the repositories: once you change a repository, build only the model (`-m`).

```sh
dgw build -l kotlin --out src/main/kotlin/countries/domain
```

```sh
ls src/main/kotlin/countries/domain
```

Output:

```text
CountryRepository.kt  Model.kt  StateRepository.kt
```

### Push

```sh
dgw push
```

### The application

The application runs a script that inserts Argentina, renames it and reads it, all in one transaction, and another that inserts Brazil and fails: Brazil is not there. The gateway runs scripts because `data-gateway.config.yaml` enables them (`scripts.enabled`).

Create file "src/main/kotlin/lab/Main.kt"

```kotlin
package lab

import com.fasterxml.jackson.databind.ObjectMapper
import countries.domain.Country
import countries.domain.State
import io.github.lambdaorm.gateway.GatewayClient
import io.github.lambdaorm.gateway.GatewayException
import io.github.lambdaorm.gateway.GatewayOptions

val json = ObjectMapper()

fun main() {
    // Connect to the schema lab of the gateway, with the API key of the .env
    val options = GatewayOptions.builder().apiKey(System.getenv("LAB_API_KEY")).build()
    GatewayClient.connect("http://localhost:9291/lab", options).use { client ->
        val country = Country(name = "Argentina", iso3 = "ARG", states = mutableListOf(State(id = 1, name = "Bs As"), State(id = 2, name = "Cordoba")))
        // the value of a script is the one of its last statement
        val committed = client.executeScript(INSERT_AND_RENAME, mapOf("country" to country), null, Array<Country>::class.java)
        println("committed: ${json.writeValueAsString(committed)}")
        try {
            client.executeScript(INSERT_AND_FAIL, mapOf("country" to Country(name = "Brazil", iso3 = "BRA")), null)
        } catch (e: GatewayException) {
            println("rolled back: ${e.status()} ${e.message}")
        }
        println("Brazil is there: ${client.execute("Countries.filter(p => p.iso3 == 'BRA')").size() > 0}")

        // delete everything, in one script too
        client.executeScript("""orm.execute("States.deleteAll()"); orm.execute("Countries.deleteAll()")""", null, null)
    }
}

// A script of λORM: its statements run in the gateway, in one transaction. All of them are written, or none.
const val INSERT_AND_RENAME = """
    orm.execute("Countries.insert().include(p => p.states)", country);
    orm.execute("Countries.updateAll(p => ({ name: name })).filter(p => p.iso3 == iso3)", { name: "Argentina!", iso3: country.iso3 });
    orm.execute("Countries.filter(p => p.iso3 == iso3).include(p => p.states)", { iso3: country.iso3 })
"""

// a script that fails after it wrote: nothing of it stays
const val INSERT_AND_FAIL = """
    orm.execute("Countries.insert()", country);
    throw { status: 422, message: "something went wrong after the insert" }
"""
```

## Run

```sh
gradle run -q --console=plain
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
