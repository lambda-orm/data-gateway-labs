# Data Gateway Labs

This repository contains the labs of the [λORM Data Gateway](https://github.com/lambda-orm/data-gateway).

## Labs

### CLI Labs

[The Data Gateway from the command line, with dgw](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/cli)

### Node Labs

[The Data Gateway from a Node application, with its client](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/node)

### Go Labs

[The Data Gateway from a Go application](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/go)

### C# Labs

[The Data Gateway from a .NET application](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/csharp)

### Java Labs

[The Data Gateway from a Java application](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/java)

### Kotlin Labs

[The Data Gateway from a Kotlin application](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/kotlin)

### Rust Labs

[The Data Gateway from a Rust application](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/rust)

### Python Labs

[The Data Gateway from a Python application](https://github.com/lambda-orm/data-gateway-labs/tree/main/labs/python)

## Tests

[`test/`](https://github.com/lambda-orm/data-gateway-labs/tree/main/test): the automatic tests of the gateway, that run in Docker with one command and write a report.

- [**Dialects**](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects), the same cases in 22 engines: [PostgreSQL](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/postgres) · [MySQL](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/mysql) · [MariaDB](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/mariadb) · [SQL Server](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/sqlserver) · [Oracle](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/oracle) · [MongoDB](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/mongodb) · [TimescaleDB](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/timescaledb) · [Greenplum](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/greenplum) · [CrateDB](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/cratedb) · [H2](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/h2) · [libSQL](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/libsql) · [FerretDB](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/ferretdb) · [Redis](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/redis) · [Valkey](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/valkey) · [etcd](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/etcd) · [CouchDB](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/couchdb) · [Couchbase](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/couchbase) · [Elasticsearch](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/elasticsearch) · [OpenSearch](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/opensearch) · [Solr](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/solr) · [DynamoDB](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/dynamodb) · [Cosmos DB](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/dialects/cosmosdb)
- [**Clients**](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/clients), the same cases with each client: [dgw](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/clients/dgw) · [Node](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/clients/node) · [Go](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/clients/go) · [Python](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/clients/python) · [Rust](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/clients/rust) · [C#](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/clients/csharp) · [Java](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/clients/java) · [Java with JPA](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/clients/java-jpa) · [Kotlin](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/clients/kotlin)
- [**Performance**](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/performance), large results in each language: [Node](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/performance/node) · [Go](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/performance/go) · [Python](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/performance/python) · [Rust](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/performance/rust) · [C#](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/performance/csharp) · [Java](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/performance/java-client) · [Java with JPA](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/performance/java-jpa) · [Kotlin](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/performance/kotlin)
- [**Comparison**](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/comparison), the same queries with λORM and with the ORMs of each language: [Java](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/comparison/java) (Hibernate) · [Node](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/comparison/node) (Prisma, TypeORM) · [Python](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/comparison/python) (SQLAlchemy) · [C#](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/comparison/csharp) (EF Core) · [Go](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/comparison/go) (GORM) · [Rust](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/comparison/rust) (Diesel, SeaORM); and the [writes from Java](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/comparison/java-writes)
- [**Concurrency**](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/concurrency), many calls at the same time and several replicas: [load](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/concurrency/load) · [scale](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/concurrency/scale) · [elastic](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/concurrency/elastic) · [consistency](https://github.com/lambda-orm/data-gateway-labs/tree/main/test/concurrency/consistency)

`test/all` runs several, one after the other, and writes a summary. `test/all --help` says how.

## Source

`source/`: the data the labs load (`countries/data.json`).
