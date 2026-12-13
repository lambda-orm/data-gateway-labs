# Java Lab - JPA

**In this laboratory we will see:**

- How to use the gateway from Jakarta Persistence (JPA 3.2), with the provider of the Data Gateway instead of Hibernate and JDBC
- How `dgw build -l java --jpa` writes the entity classes with the annotations of JPA from the schema
- How an `EntityManager` persists, finds, queries with JPQL, updates and removes: each transaction, one script of λORM on the gateway

## The lab

The application connects to the gateway with the provider of JPA (`data-gateway-jpa-3.2`, on the client of Java: the data port, with the API key); `dgw` prepares the schema (management: `build`, `push`, `drop`). The gateway and PostgreSQL run in docker compose.

![the lab](architecture.svg)

## Schema diagram

![schema](schema.svg)

## Pre-requisites

- Java 17 or later and [Maven](https://maven.apache.org) 3.9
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

Create a Maven project with the provider of JPA of the gateway ([io.github.lambda-orm:data-gateway-jpa-3.2](https://central.sonatype.com/artifact/io.github.lambda-orm/data-gateway-jpa-3.2)): it brings Jakarta Persistence 3.2 and the client of the gateway, no Hibernate nor JDBC driver.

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
    <!-- the provider of JPA 3.2 of the gateway: its latest version from 0.2.0 -->
    <dependency>
      <groupId>io.github.lambda-orm</groupId>
      <artifactId>data-gateway-jpa-3.2</artifactId>
      <version>[0.2.0,)</version>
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
          autoIncrement: true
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
schema, in every stage) comes in with its API key. The provider of JPA needs the scripts and the interactive transactions of the gateway.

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
# the provider of JPA writes each transaction as one script, or as an interactive transaction when it needs one
# (an id the database generates, a flush)
scripts: { enabled: true }
transactions: { enabled: true }
transports:
  http: { port: 9291 }
  management: { port: 9292 }
```

### Configure docker compose

Configure docker compose to create the containers of PostgreSQL and the gateway. The databases publish no port: only the gateway reaches them, in the network of compose (and `docker exec`, to look at them).

Create file "docker-compose.yaml"

```yaml
name: dgw-lab-java-jpa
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

`dgw build -l java --jpa` generates the entity classes of the schema with the annotations of JPA: `Country.java` (`@Entity(name = "Countries")`, its `@Id`, the list of its states `@OneToMany` with `cascade` and `orphanRemoval`: the relation is `composite`) and `State.java` (`@Id @GeneratedValue(strategy = IDENTITY)`: its id is `autoIncrement`, and its country `@ManyToOne`), in the package `countries.domain`, the one of `paths.domain`. No `@Table` nor `@Column`: λORM maps the domain to the database. With `--jpa` it writes no repositories: the `EntityManager` is the repository. `--out` is the folder where it writes them; they are rewritten on each build.

```sh
dgw build -l java --jpa --out src/main/java/countries/domain
```

```sh
ls src/main/java/countries/domain
```

Output:

```text
Country.java  State.java
```

### Push

```sh
dgw push
```

### The persistence unit

The persistence unit `lab` names the provider of the gateway, the classes of its entities, the connection of the schema and the API key (`${env.LAB_API_KEY}`: the variable of the environment).

Create file "src/main/resources/META-INF/persistence.xml"

```xml
<persistence xmlns="https://jakarta.ee/xml/ns/persistence" version="3.0">
  <persistence-unit name="lab">
    <provider>io.github.lambdaorm.gateway.jpa.GatewayPersistenceProvider</provider>
    <class>countries.domain.Country</class>
    <class>countries.domain.State</class>
    <properties>
      <property name="lambdaorm.gateway.url" value="http://localhost:9291/lab"/>
      <property name="lambdaorm.gateway.apiKey" value="${env.LAB_API_KEY}"/>
    </properties>
  </persistence-unit>
</persistence>
```

### The application

The application persists Argentina with three states in a transaction (the ids of the states come from the database: the provider gives them at the `persist`, from 0.2.1; 0.2.0 gives them at the commit), finds it with its states, queries with JPQL (a filter with a parameter, and the states by country with `GROUP BY` and `HAVING`), changes its name in another transaction (a managed entity: no `update` to call), and removes it with its states (`orphanRemoval`).

Create file "src/main/java/lab/Main.java"

```java
package lab;

import countries.domain.Country;
import countries.domain.State;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import java.util.ArrayList;
import java.util.List;

public class Main {
	public static void main(String[] args) {
		// the persistence unit lab of META-INF/persistence.xml: the provider of the gateway
		try (EntityManagerFactory emf = Persistence.createEntityManagerFactory("lab")) {
			// persist a country with its states in a transaction: the states go with it (cascade)
			emf.runInTransaction(em -> {
				Country argentina = new Country().setIso3("ARG").setName("Argentina");
				List<State> states = new ArrayList<>();
				states.add(new State().setName("Buenos Aires").setCountry(argentina));
				states.add(new State().setName("Cordoba").setCountry(argentina));
				states.add(new State().setName("Mendoza").setCountry(argentina));
				argentina.setStates(states);
				em.persist(argentina);
				// IDENTITY: the database gives the id of each state at the persist
				states.forEach(s -> System.out.println("persisted " + s.getName() + " with id " + s.getId()));
			});
			emf.runInTransaction(em -> {
				Country brazil = new Country().setIso3("BRA").setName("Brazil");
				brazil.setStates(new ArrayList<>(List.of(new State().setName("Bahia").setCountry(brazil))));
				em.persist(brazil);
			});

			emf.runInTransaction(em -> {
				// find by its id: its states come with it (the relation is EAGER)
				Country argentina = em.find(Country.class, "ARG");
				System.out.println(argentina.getName() + " has " + argentina.getStates().size() + " states");

				// JPQL: the names are those of the domain of λORM (Countries, States), the values parameters
				List<Country> countries = em.createQuery(
						"select c from Countries c where c.name like :pattern order by c.name", Country.class)
					.setParameter("pattern", "%a%")
					.getResultList();
				countries.forEach(c -> System.out.println("country " + c.getIso3() + " " + c.getName()));

				// JPQL with GROUP BY and HAVING: the countries with more than one state
				List<Object[]> totals = em.createQuery(
						"select s.country.name, count(s) from States s group by s.country.name having count(s) > :min",
						Object[].class)
					.setParameter("min", 1L)
					.getResultList();
				totals.forEach(t -> System.out.println(t[0] + " has " + t[1] + " states"));

				// a managed entity: its change is written at the commit, no update to call
				argentina.setName("Argentina!");
			});

			emf.runInTransaction(em -> {
				Country argentina = em.find(Country.class, "ARG");
				System.out.println("name is " + argentina.getName());
				// remove the countries: their states go with them (orphanRemoval)
				em.remove(argentina);
				em.remove(em.find(Country.class, "BRA"));
			});

			emf.runInTransaction(em -> System.out.println("states left: "
				+ em.createQuery("select count(s) from States s", Long.class).getSingleResult()));
		}
	}
}
```

## Run

```sh
mvn -q compile exec:java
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
