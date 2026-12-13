# Kotlin Labs

A series of labs that show how to use the λORM Data Gateway from a Kotlin application, with the client of Java ([io.github.lambda-orm:data-gateway-client](https://central.sonatype.com/artifact/io.github.lambda-orm/data-gateway-client)):
its queries, the model and the repositories `dgw build -l kotlin` generates, its transactions (scripts) and
the administration of the gateway. They are the labs of Node, in Kotlin.

They need the Data Gateway 9.3.0 or later and data-gateway-client 0.6.0 or later (`dgw build -l kotlin`, the repositories and the administration of the client).

## Basic

**In this laboratory we will see:**

- How to generate the model of a schema with `dgw build`
- How to insert the countries of a file, with their states, and query them with the client of Java
- How to read the rows of a query into the model

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/kotlin/01-basic)

## Queries

**In this laboratory we will see:**

- How to write queries of λORM as text: include, sort, page, map, aggregates, variables
- How to read their rows into the model, or into a type of the program (the shape of a map)

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/kotlin/02-queries)

## Repository

**In this laboratory we will see:**

- How to use the repositories that `dgw build` generates: insert with relations, first, update, delete
- How a repository runs its queries on the connection to the gateway

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/kotlin/03-repository)

## Repository query

**In this laboratory we will see:**

- How to build the queries of a repository by their clauses: filter, include, map, sort
- How to insert, read the first row and delete with a query of the repository

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/kotlin/04-repository-query)

## Transaction

**In this laboratory we will see:**

- How to run several writes in one transaction: a script of λORM the gateway runs
- How a script that fails leaves nothing written

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/kotlin/05-transaction)

## Typed query

**In this laboratory we will see:**

- How to build the queries of a repository with the metamodel of its entity (`QCountry`), checked by the compiler
- How the values of a typed query go to its data as variables, never into its text
- How to write includes with their own clauses, aggregates with having, and deletes with a typed query

It needs the Data Gateway 9.6.0 or later and data-gateway-client 0.7.0 or later (the metamodels of `dgw build -l kotlin`).

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/kotlin/06-typed-query)

## Fetch and read

**In this laboratory we will see:**

- How to administer the gateway from the application: the `AdminClient` of the client of Java (a session with the API key, `command`)
- How to read what a database has, as λORM reads it (`structure`): its tables, columns, types, keys and relations
- How to compare a database with the schema (the command `fetch`, as a job)

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/kotlin/10-fetch)

## Pull

**In this laboratory we will see:**

- How to run the command `pull` from the application: its preview (the diff of the lambdaORM.yaml) and its job
- How the gateway writes the `lambdaORM.yaml`, keeping its comments, and the database and the schema are the same after it

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/kotlin/11-pull)

## Introspect

**In this laboratory we will see:**

- How to run the command `introspect` from the application: the entities of some data in the schema, and their tables

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/kotlin/12-introspect)

## Incorporate

**In this laboratory we will see:**

- How to run the command `incorporate` from the application: the entities of some data in the schema, their tables and the data
- How to query the data incorporated with the client

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/kotlin/13-incorporate)
