# Python Labs

Labs that show how to use the λORM Data Gateway from a Python application, with its client
([lambdaorm-data-gateway-client](https://pypi.org/project/lambdaorm-data-gateway-client)).

## Basic

**In this laboratory we will see:**

- How to generate the model of a schema with `dgw build`
- How to insert the countries of a file, with their states, and query them with the client of Python
- How to read the rows of a query into the model

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/python/01-basic)

## Queries

**In this laboratory we will see:**

- How to write queries of λORM as text: include, sort, page, map, aggregates, variables
- How to read their rows into the model, or into a type of the program (the shape of a map)

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/python/02-queries)

## Repository

**In this laboratory we will see:**

- How to use the repositories that `dgw build` generates: insert with relations, first, update, delete
- How a repository runs its queries on the connection to the gateway

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/python/03-repository)

## Repository query

**In this laboratory we will see:**

- How to build the queries of a repository by their clauses: filter, include, map, sort
- How to insert, read the first row and delete with a query of the repository

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/python/04-repository-query)

## Transaction

**In this laboratory we will see:**

- How to run several writes in one transaction: a script of λORM the gateway runs
- How a script that fails leaves nothing written

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/python/05-transaction)

## Typed query

**In this laboratory we will see:**

- How to build typed queries with the metamodel `dgw build -l python` writes (`Countries`, `States`), with the operators of Python and the functions of λORM, like SQLAlchemy
- How the values of a typed query go to its data as variables, never into its text
- How to write includes with their own clauses, aggregates with having, and deletes with a typed query

It needs the Data Gateway 9.6.0 or later and lambdaorm-data-gateway-client 0.1.0 or later.

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/python/06-typed-query)
