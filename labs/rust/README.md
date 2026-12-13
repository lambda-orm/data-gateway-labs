# Rust Labs

Labs that show how to use the λORM Data Gateway from a Rust application, with its client
([lambdaorm-data-gateway-client](https://crates.io/crates/lambdaorm-data-gateway-client)).

## Typed query

**In this laboratory we will see:**

- How to build typed queries with the metamodel `dgw build -l rust` writes (`Countries`, `States`), checked by the compiler: the same API as the expression builder of λORM in Rust (`lambdaorm::builder`)
- How the values of a typed query go to its data as variables, never into its text
- How to write includes with their own clauses, aggregates with having, and deletes with a typed query

It needs the Data Gateway 9.6.0 or later and lambdaorm-data-gateway-client 0.6.0 or later (`dgw build -l rust` and the typed queries).

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/rust/06-typed-query)
