# Kotlin Lab - Incorporate

**In this laboratory we will see:**

- How to run the command `incorporate` from the application: the entities of some data in the schema, their tables and the data
- How to query the data incorporated with the client

## The lab

The application administers the gateway with the `AdminClient` of the client of Java (a session with the API key, `command`): a session on its management port, with the API key, and the commands of λORM on the stage as jobs. The gateway and MariaDB run in docker compose; the `lambdaORM.yaml` is a volume of this folder, so what the gateway writes in it is seen here.

![the lab](architecture.svg)

## Pre-requisites

- Java 17 or later and [Gradle](https://gradle.org) 8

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
name: dgw-lab-kotlin-incorporate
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

Create file "src/main/kotlin/lab/Main.kt"

```kotlin
package lab

import com.fasterxml.jackson.databind.ObjectMapper
import io.github.lambdaorm.gateway.AdminClient
import io.github.lambdaorm.gateway.GatewayClient
import io.github.lambdaorm.gateway.GatewayOptions
import java.io.File

val json = ObjectMapper()

fun main() {
    // the administration of the gateway (its management port): a session with the API key of the .env
    val admin = AdminClient("http://localhost:9292")
    admin.login(AdminClient.apiKey(System.getenv("LAB_API_KEY")))
    try {
        val request = mapOf("data" to json.readTree(File("countries.json")), "name" to "Countries")
        // what incorporate would do: the diff of the lambdaORM.yaml, the rows of each entity and the sentences of its push
        val preview = admin.preview("lab", "incorporate", request)
        println("rows: ${preview.path("rows")}")
        // incorporate: the entities of the data in the schema, their tables and the data
        val job = admin.command("lab", "incorporate", request)
        println("incorporate: " + job.result().path("results").joinToString("; ") { it.path("description").asText() })
        File("lambdaORM.yaml").readLines().take(12).forEach(::println)
        // the data is there, with its relations
        val options = GatewayOptions.builder().apiKey(System.getenv("LAB_API_KEY")).build()
        GatewayClient.connect("http://localhost:9291/lab", options).use { client ->
            val argentina = client.execute("Countries.include(p => [p.region, p.timezones]).filter(p => p.name == name)", mapOf("name" to "Argentina"), null)
            println(argentina.toPrettyString())
        }
    } finally {
        admin.logout()
    }
}
```

## Run

```sh
gradle run -q --console=plain
```

## End

Remove the containers (with the tables):

```sh
docker compose down
```
