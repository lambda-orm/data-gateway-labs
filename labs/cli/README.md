# CLI Labs

A series of labs that show how to use [dgw](https://github.com/lambda-orm/data-gateway/tree/main/packages/cli), the command
line of the [λORM Data Gateway](https://github.com/lambda-orm/data-gateway): each lab serves its schema with the gateway
(its `lambdaORM.yaml` and its `.env` as volumes, in docker compose) and works with it from `dgw`.

They are the labs of the λORM CLI ([lambdaorm-labs](https://github.com/lambda-orm/lambdaorm-labs/tree/main/labs/cli)),
with `dgw` and the gateway in the place of `lambdaorm`.

## Simple

**In this laboratory we will see:**

- How to use the commands of `dgw`, the command line of the λORM Data Gateway
- How to serve a schema with the Data Gateway: its `lambdaORM.yaml` and its `.env` as volumes of the gateway
- How to define a schema
- How to run a bulkInsert from a file
- How to export data from a schema
- How to import data into a schema from a previously generated export file

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/cli/01-simple)

## Extend Model

**In this laboratory we will see:**

- How to serve a schema with the Data Gateway and work with it from `dgw`
- How to define a schema
- How to extend entities using abstract entities
- How to insert data from a file
- How to run queries from `dgw`: filters, includes, projections and groups

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/cli/02-extend-model)

## Two stages

**In this laboratory we will see:**

- How to work with two sources with different mappings
- How to define two stages and work with them from `dgw` (`--stage`)
- How to use environment variables to set the connections to the databases
- How to insert data from a file into more than one table
- How to export the data of one stage and import it into another

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/cli/03-two-stages)

## Two data sources, the same query

**In this laboratory we will see:**

- How to define a stage whose entities are in different databases
- How to use environment variables to set the connections to the databases
- How to run a bulkInsert on entities in different databases
- How to see, with `dgw plan`, which database runs each part of a query
- How to export and import the data of entities in different databases

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/cli/04-two-datasource-same-query)

## Northwind

**In this laboratory we will see:**

- How to create the tables of the Northwind sample database and load it with its data
- A database with non-standard cases: names of tables and columns with spaces, composite primary keys, ids that are numbers and ids that are texts
- How to run queries from `dgw`, with their variables (`--var`) and as a table (`-o table`)

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/cli/05-northwind)

## Northwind, multiple data sources

**In this laboratory we will see:**

- How to configure the schema to work with multiple data sources: MariaDB, PostgreSQL and MongoDB
- How to run queries from `dgw` that get their data from several of them at once
- How to see, with `dgw plan`, which data source runs each part of a query

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/cli/06-northwind-multiples-datasources)

## Northwind, multiple stages

**In this laboratory we will see:**

- How to configure the schema to work with multiple data sources and multiple stages
- How to run, from `dgw`, a query that gets its data from several data sources
- How to see, with `dgw plan`, which data source runs each part of a query
- How to export the data of one stage and import it into another
- How a query gives the same result whether its data is in one data source or in several

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/cli/07-northwind-multiples-stages)

## Northwind, CQRS

**In this laboratory we will see:**

- How to configure three stages of the same domain: `default`, spread over three databases; `insights`, all of it in one; and `cqrs`, which reads from `insights` and writes in the databases of `default`
- How a listener keeps `insights` in step: each write in `default` or `cqrs` is written in `insights` too
- How to see, with `dgw plan`, where a read and a write of `cqrs` go
- That λORM behaves the same whether the entities of the domain are in one data source or in several

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/cli/08-northwind-cqrs)

## Client

**In this laboratory we will see:**

- How the λORM Data Gateway serves a schema as a service: REST, WebSocket and MCP
- How to consume it from `dgw`, as its client: queries, and what λORM knows of a query before running it (its parameters, its model, its constraints, its plan)
- How to consume it from any HTTP client: `curl`

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/cli/09-client)

## Fetch and read

**In this laboratory we will see:**

- How to see what a database has, as λORM reads it, with `dgw read`: its tables, columns, types, keys and relations
- How to compare a database with the schema, with `dgw fetch`: what one has that the other doesn't (exit code 1 when they differ: a check for a pipeline)

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/cli/10-fetch)

## Pull

**In this laboratory we will see:**

- How to bring what a database has to the schema with `dgw pull`: its entities, properties, keys and relations
- How the gateway writes the `lambdaORM.yaml`: only what changed, keeping its comments

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/cli/11-pull)

## Introspect

**In this laboratory we will see:**

- How to put in the schema the entities of some data with `dgw introspect`: their properties, keys and relations, inferred from a JSON
- How it creates their tables (a push of the new entities)
- How the gateway writes the `lambdaORM.yaml`: only what changed, keeping its comments

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/cli/12-introspect)

## Incorporate

**In this laboratory we will see:**

- How to put in the schema the entities of some data, create their tables and import the data, in one command: `dgw incorporate`
- How the gateway writes the `lambdaORM.yaml`: only what changed, keeping its comments
- How to query the data incorporated, with its relations

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/cli/13-incorporate)
