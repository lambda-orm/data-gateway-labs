# Java Lab - Spring Data JPA

**In this laboratory we will see:**

- How a Spring Boot application uses Spring Data JPA on the gateway: the starter of its provider in the place of `spring-boot-starter-data-jpa`, no Hibernate, no JDBC, no `DataSource`
- How to write the repositories as usual: `JpaRepository`, derived queries, pages and sorts, `@Query` of JPQL with projections
- How `@Transactional` writes a transaction on the gateway: the entities of `dgw build -l java --jpa`, a cascade, a managed change

## The lab

The application (Spring Boot 3 and Spring Data JPA) connects to the gateway with the starter of the provider of JPA (`data-gateway-jpa-spring-boot-3-starter`, on the client of Java: the data port, with the API key); `dgw` prepares the schema (management: `build`, `push`, `drop`). The gateway and PostgreSQL run in docker compose.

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

Create a Maven project of Spring Boot 3 with the starter of the provider of JPA of the gateway ([io.github.lambda-orm:data-gateway-jpa-spring-boot-3-starter](https://central.sonatype.com/artifact/io.github.lambda-orm/data-gateway-jpa-spring-boot-3-starter)): it brings Spring Data JPA, Jakarta Persistence 3.1 and the client of the gateway, in the place of `spring-boot-starter-data-jpa` (no Hibernate nor JDBC driver).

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
    <exec.mainClass>lab.Application</exec.mainClass>
  </properties>

  <dependencyManagement>
    <dependencies>
      <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-dependencies</artifactId>
        <version>3.5.16</version>
        <type>pom</type>
        <scope>import</scope>
      </dependency>
    </dependencies>
  </dependencyManagement>

  <dependencies>
    <!-- Spring Data JPA on the gateway (Spring Boot 3, JPA 3.1): its latest version from 0.2.0 -->
    <dependency>
      <groupId>io.github.lambda-orm</groupId>
      <artifactId>data-gateway-jpa-spring-boot-3-starter</artifactId>
      <version>[0.2.0,)</version>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter</artifactId>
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
    domain: lab/domain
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
name: dgw-lab-java-spring-data-jpa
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

`dgw build -l java --jpa` generates the entity classes of the schema with the annotations of JPA: `Country.java` (`@Entity(name = "Countries")`, its `@Id`, the list of its states `@OneToMany` with `cascade` and `orphanRemoval`: the relation is `composite`) and `State.java` (`@Id @GeneratedValue(strategy = IDENTITY)`: its id is `autoIncrement`, and its country `@ManyToOne`), in the package `lab.domain` (the one of `paths.domain`), under the one of the application: Spring finds them there. No `@Table` nor `@Column`: λORM maps the domain to the database. With `--jpa` it writes no repositories: those are the ones of Spring Data. They are rewritten on each build.

```sh
dgw build -l java --jpa --out src/main/java/lab/domain
```

```sh
ls src/main/java/lab/domain
```

Output:

```text
Country.java  State.java
```

### Push

```sh
dgw push
```

### Configure Spring

`spring.lambdaorm.gateway` is the connection of the schema and its API key: with it the starter configures the `EntityManagerFactory` of the entities of the application and its `JpaTransactionManager` (a `@Transactional` is a transaction of the gateway).

Create file "src/main/resources/application.yaml"

```yaml
spring:
  main:
    banner-mode: off
  lambdaorm:
    gateway:
      url: http://localhost:9291/lab
      api-key: ${LAB_API_KEY}
logging:
  level:
    root: warn
```

### The application

The application of Spring Boot enables the repositories of JPA (the auto-configuration of Spring Boot would ask for a `DataSource`).

Create file "src/main/java/lab/Application.java"

```java
package lab;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

// the entities and the repositories of the packages of lab; the EntityManagerFactory is the one of the gateway
@SpringBootApplication
@EnableJpaRepositories
public class Application {
	public static void main(String[] args) {
		SpringApplication.run(Application.class, args).close();
	}
}
```

The repository of the countries: a derived query, and a `@Query` of JPQL (the names of the domain of λORM, `States`) with `GROUP BY` and `HAVING`, read into a projection.

Create file "src/main/java/lab/CountryRepository.java"

```java
package lab;

import java.util.List;
import lab.domain.Country;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CountryRepository extends JpaRepository<Country, String> {
	// a derived query: Spring Data writes its JPQL from the name of the method
	List<Country> findByNameStartingWithOrderByName(String prefix);

	// JPQL with GROUP BY and HAVING, read into a projection
	@Query("select s.country.name as country, count(s) as states from States s group by s.country.name having count(s) > :minimum order by s.country.name")
	List<CountryStates> withMoreStatesThan(@Param("minimum") long minimum);

	interface CountryStates {
		String getCountry();

		Long getStates();
	}
}
```

A service with its transactions: a country created with its states (one `save`, the states by its cascade), and a name changed on the managed entity.

Create file "src/main/java/lab/Countries.java"

```java
package lab;

import java.util.ArrayList;
import java.util.List;
import lab.domain.Country;
import lab.domain.State;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Countries {
	private final CountryRepository repository;

	public Countries(CountryRepository repository) {
		this.repository = repository;
	}

	// one transaction: the country with its states (cascade), the ids of the states from the database
	@Transactional
	public Country create(String iso3, String name, String... states) {
		Country country = new Country().setIso3(iso3).setName(name);
		List<State> list = new ArrayList<>();
		for (String state : states) list.add(new State().setName(state).setCountry(country));
		country.setStates(list);
		return repository.save(country);
	}

	// a managed entity: its change is written at the commit
	@Transactional
	public void rename(String iso3, String name) {
		repository.findById(iso3).orElseThrow().setName(name);
	}
}
```

What the lab does when the application starts: it creates three countries, counts them, runs the derived query, reads a page, runs the `@Query`, renames Argentina, reads it again with its states and deletes everything.

Create file "src/main/java/lab/Lab.java"

```java
package lab;

import org.springframework.boot.CommandLineRunner;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

@Component
public class Lab implements CommandLineRunner {
	private final Countries countries;
	private final CountryRepository repository;

	public Lab(Countries countries, CountryRepository repository) {
		this.countries = countries;
		this.repository = repository;
	}

	@Override
	public void run(String... args) {
		countries.create("ARG", "Argentina", "Buenos Aires", "Cordoba", "Mendoza");
		countries.create("BRA", "Brazil", "Bahia", "Parana");
		countries.create("CHL", "Chile", "Santiago");
		System.out.println("countries: " + repository.count());

		// a derived query
		repository.findByNameStartingWithOrderByName("B").forEach(c -> System.out.println("starts with B: " + c.getName()));

		// a page, sorted
		repository.findAll(PageRequest.of(0, 2, Sort.by("name").descending()))
			.forEach(c -> System.out.println("page 1: " + c.getName()));

		// a @Query of JPQL into a projection
		repository.withMoreStatesThan(1).forEach(t -> System.out.println(t.getCountry() + " has " + t.getStates() + " states"));

		// a change in a transaction, and the entity read again with its states
		countries.rename("ARG", "Argentina!");
		var argentina = repository.findById("ARG").orElseThrow();
		System.out.println(argentina.getName() + " has " + argentina.getStates().size() + " states");

		// delete everything: the states go with their countries (orphanRemoval)
		repository.deleteAll();
		System.out.println("countries left: " + repository.count());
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
