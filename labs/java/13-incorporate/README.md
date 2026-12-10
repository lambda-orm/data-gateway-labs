# Java Lab - Incorporate

**In this laboratory we will see:**

- How to run the command `incorporate` from the application: the entities of some data in the schema, their tables and the data
- How to query the data incorporated with the client

## The lab

The application administers the gateway with the `AdminClient` of the client (a session with the API key, `command`): a session on its management port, with the API key, and the commands of λORM on the stage as jobs. The gateway and MariaDB run in docker compose; the `lambdaORM.yaml` is a volume of this folder, so what the gateway writes in it is seen here.

![the lab](architecture.svg)

## Pre-requisites

- Java 17 or later and [Maven](https://maven.apache.org) 3.9

## Create project

Create the folder of the lab and position inside it:

```sh
mkdir lab
cd lab
mkdir orm_state
```

Every file of the next steps is created **inside this folder** (`lab`), and every command runs from it.

Create a Maven project with the client of the gateway ([io.github.lambda-orm:data-gateway-client](https://central.sonatype.com/artifact/io.github.lambda-orm/data-gateway-client)):

Create file "pom.xml"

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>
  <groupId>lab</groupId>
  <artifactId>lab</artifactId>
  <version>1.0.0</version>

  <properties>
    <maven.compiler.release>17</maven.compiler.release>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
    <exec.mainClass>lab.Main</exec.mainClass>
  </properties>

  <dependencies>
    <!-- the client of the gateway: its latest version from 0.6.0 -->
    <dependency>
      <groupId>io.github.lambda-orm</groupId>
      <artifactId>data-gateway-client</artifactId>
      <version>[0.6.0,)</version>
    </dependency>
  </dependencies>

  <build>
    <plugins>
      <plugin>
        <groupId>org.codehaus.mojo</groupId>
        <artifactId>exec-maven-plugin</artifactId>
        <version>3.5.0</version>
      </plugin>
    </plugins>
  </build>
</project>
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
name: dgw-lab-java-incorporate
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

Create file "src/main/java/lab/Main.java"

```java
package lab;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.lambdaorm.gateway.AdminClient;
import io.github.lambdaorm.gateway.GatewayClient;
import io.github.lambdaorm.gateway.GatewayOptions;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class Main {
	private static final ObjectMapper JSON = new ObjectMapper();

	public static void main(String[] args) throws Exception {
		// the administration of the gateway (its management port): a session with the API key of the .env
		AdminClient admin = new AdminClient("http://localhost:9292");
		admin.login(AdminClient.apiKey(System.getenv("LAB_API_KEY")));
		try {
			Map<String, Object> request = Map.of("data", JSON.readTree(new File("countries.json")), "name", "Countries");
			// what incorporate would do: the diff of the lambdaORM.yaml, the rows of each entity and the sentences of its push
			JsonNode preview = admin.preview("lab", "incorporate", request);
			System.out.println("rows: " + preview.path("rows"));
			// incorporate: the entities of the data in the schema, their tables and the data
			AdminClient.Job job = admin.command("lab", "incorporate", request);
			List<String> done = new ArrayList<>();
			for (JsonNode result : job.result().path("results")) done.add(result.path("description").asText());
			System.out.println("incorporate: " + String.join("; ", done));
			Files.readAllLines(Path.of("lambdaORM.yaml")).stream().limit(12).forEach(System.out::println);
			// the data is there, with its relations
			GatewayOptions options = GatewayOptions.builder().apiKey(System.getenv("LAB_API_KEY")).build();
			try (GatewayClient client = GatewayClient.connect("http://localhost:9291/lab", options)) {
				JsonNode argentina = client.execute("Countries.include(p => [p.region, p.timezones]).filter(p => p.name == name)",
					Map.of("name", "Argentina"), null);
				System.out.println(argentina.toPrettyString());
			}
		} finally {
			admin.logout();
		}
	}
}
```

## Run

```sh
mvn -q compile exec:java
```

## End

Remove the containers (with the tables):

```sh
docker compose down
```
