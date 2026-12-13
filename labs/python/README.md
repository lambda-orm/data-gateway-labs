# Python Labs

Labs that show how to use the λORM Data Gateway from a Python application, with its client
([lambdaorm-data-gateway-client](https://pypi.org/project/lambdaorm-data-gateway-client)).

## Typed query

**In this laboratory we will see:**

- How to build typed queries with the metamodel `dgw build -l python` writes (`Countries`, `States`), with the operators of Python and the functions of λORM, like SQLAlchemy
- How the values of a typed query go to its data as variables, never into its text
- How to write includes with their own clauses, aggregates with having, and deletes with a typed query

It needs the Data Gateway 9.6.0 or later and lambdaorm-data-gateway-client 0.1.0 or later.

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/python/06-typed-query)
