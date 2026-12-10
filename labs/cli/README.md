# CLI Labs

It is a series of labs that show how to use [dgw](https://github.com/lambda-orm/data-gateway/tree/main/packages/cli),
the command line of the [λORM Data Gateway](https://github.com/lambda-orm/data-gateway): each lab serves its schema
with the gateway (its `lambdaORM.yaml` and its `.env` as volumes, in docker compose) and works with it from `dgw`.

## Simple Lab

**In this laboratory we will see:**

- How to use the commands of dgw
- How to serve a schema with the Data Gateway: its `lambdaORM.yaml` and its `.env` as volumes
- How to define a schema
- how to run a bulkInsert from a file
- how to export data from a schema
- how to import data into a schema from a previously generated export file

[lab](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/cli/01-simple)
