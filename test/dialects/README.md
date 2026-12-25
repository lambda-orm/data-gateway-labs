# Tests: dialects

The same [76 cases](../CASES.md#the-76-cases-of-dialects-and-clients) on 22 database engines, one test for each.

**Purpose:** to know if λORM does the same on every engine. The client (`dgw`), the data (TPC-H) and the cases are
always the same: the only thing that changes is the engine. A case that passes on one and fails on another is a problem
of that dialect. The expected results of the reads come from DuckDB, that has nothing to do with λORM.

## The tests

The link of each test opens its `start`, and its command runs it: a page of Markdown cannot run a script by itself. The
commands are relative to this folder.

### Main engines

| Test | Engine | What it is for | Run it | Takes |
|---|---|---|---|--:|
| [postgres](postgres/README.md) | PostgreSQL 17 | the reference of the relational engines: the clients, performance and concurrency tests use it too | [▶ start](postgres/start) `./postgres/start` | 30 s |
| [mysql](mysql/README.md) | MySQL 8.4 | the dialect of MySQL: its types, and at most 65 535 parameters in a statement | [▶ start](mysql/start) `./mysql/start` | 30 s |
| [mariadb](mariadb/README.md) | MariaDB 11.4 | that MariaDB answers the same as MySQL, with its own dialect | [▶ start](mariadb/start) `./mariadb/start` | 20 s |
| [sqlserver](sqlserver/README.md) | SQL Server 2022 | the dialect of SQL Server: its paging, its types and its errors | [▶ start](sqlserver/start) `./sqlserver/start` | 30 s |
| [oracle](oracle/README.md) | Oracle 23ai Free | the dialect of Oracle: its reserved names, its dates, and an empty text that is a null | [▶ start](oracle/start) `./oracle/start` | 70 s |
| [mongodb](mongodb/README.md) | MongoDB 7 | the queries as aggregation pipelines, the relations as `$lookup`, and transactions in a replica set | [▶ start](mongodb/start) `./mongodb/start` | 3 min |

### Compatible with a main engine

| Test | Engine | What it is for | Run it | Takes |
|---|---|---|---|--:|
| [timescaledb](timescaledb/README.md) | TimescaleDB (PostgreSQL 16) | that the extension changes nothing of what works on PostgreSQL | [▶ start](timescaledb/start) `./timescaledb/start` | 20 s |
| [greenplum](greenplum/README.md) | Greenplum 7 | the protocol of PostgreSQL on a distributed engine, that does not check the foreign keys | [▶ start](greenplum/start) `./greenplum/start` | 60 s |
| [cratedb](cratedb/README.md) | CrateDB 5.10 | the protocol of PostgreSQL without transactions, and with writes that are read a second later | [▶ start](cratedb/start) `./cratedb/start` | 2 min |
| [h2](h2/README.md) | H2 2.3 | the protocol of PostgreSQL on an engine of Java, with fewer parameters in a statement | [▶ start](h2/start) `./h2/start` | 80 s |
| [libsql](libsql/README.md) | libSQL | the dialect of SQLite over HTTP, with its limit in the size of an answer | [▶ start](libsql/start) `./libsql/start` | 20 s |
| [ferretdb](ferretdb/README.md) | FerretDB 2.1 | the protocol of MongoDB on top of PostgreSQL | [▶ start](ferretdb/start) `./ferretdb/start` | 8 min |

### Documents, search and key-value

| Test | Engine | What it is for | Run it | Takes |
|---|---|---|---|--:|
| [redis](redis/README.md) | Redis 7 | that λORM filters, sorts and aggregates by itself on a key-value engine | [▶ start](redis/start) `./redis/start` | 70 s |
| [valkey](valkey/README.md) | Valkey 8 | that Valkey answers the same as Redis | [▶ start](valkey/start) `./valkey/start` | 40 s |
| [etcd](etcd/README.md) | etcd 3.5 | the same on the key-value engine of Kubernetes | [▶ start](etcd/start) `./etcd/start` | 3 min |
| [couchdb](couchdb/README.md) | CouchDB 3.4 | documents over HTTP, with their revisions | [▶ start](couchdb/start) `./couchdb/start` | 4 min |
| [couchbase](couchbase/README.md) | Couchbase 7.6 | documents in a keyspace, through its query service | [▶ start](couchbase/start) `./couchbase/start` | 3 min |
| [elasticsearch](elasticsearch/README.md) | Elasticsearch 8.17 | an index of search as a database: its mapping and its refresh | [▶ start](elasticsearch/start) `./elasticsearch/start` | 4 min |
| [opensearch](opensearch/README.md) | OpenSearch 2.18 | that OpenSearch answers the same as Elasticsearch | [▶ start](opensearch/start) `./opensearch/start` | 4 min |
| [solr](solr/README.md) | Solr 9.7 | a core of search: its schema and its commits | [▶ start](solr/start) `./solr/start` | 3 min |
| [dynamodb](dynamodb/README.md) | DynamoDB (`dynamodb-local`) | tables by key, with the version that AWS gives to develop | [▶ start](dynamodb/start) `./dynamodb/start` | 5 min |
| [cosmosdb](cosmosdb/README.md) | Azure Cosmos DB (emulator) | documents in a container, with the emulator of Linux | [▶ start](cosmosdb/start) `./cosmosdb/start` | 5 min |

`Takes` is the last run on its own with the gateway 9.38.5, with the images already downloaded.

## Run them

```sh
./postgres/start --wait                      # one engine
./mysql/start --only bulk --wait             # only some cases
../all dialects                              # all of them, one after the other, with a summary: about an hour
../all dialects/mysql dialects/mariadb       # some of them
```

`start` runs in the background, prints the folder of the results, and removes the containers at the end. `--wait` waits
and exits with the result, `--only <text>` runs only some cases, `--image <image>` chooses the gateway and
`./postgres/stop` stops it. The README of each test has all its options.

Requirements: Docker with Compose, `bash` and `flock` (Linux). Nothing else is installed.

## What each category of cases checks

[What each case is](../CASES.md): its query, its data and what it has to answer. They are in
[common/cases](../common/cases).

| Category | Cases | What it checks |
|---|--:|---|
| [`read`](../CASES.md#reads) | 9 | by its key, all the columns, some of them, expressions, `distinct`, `sort`, the first page and a deep one |
| [`filter`](../CASES.md#filters) | 11 | comparisons, `between`, lists, texts, dates and combinations of conditions |
| [`relation`](../CASES.md#relations) | 6 | filter and project by a relation (join), and `include` of one, of many, nested and filtered |
| [`aggregate`](../CASES.md#aggregates) | 6 | totals, groups, `having`, by year, by a relation and over no rows |
| [`subquery`](../CASES.md#subqueries) | 1 | compare with an aggregate of another query |
| [`tpch`](../CASES.md#tpc-h) | 4 | Q1, Q3, Q5 and Q6 of TPC-H |
| [`stream`](../CASES.md#streaming) | 3 | read a whole table by batches, small and large |
| [`write`](../CASES.md#writes) | 8 | `insert`, with its lines, `update`, `updateAll`, `delete` and `upsert` |
| [`bulk`](../CASES.md#bulk-writes) | 8 | `bulkInsert` from 1 to 10 000 rows, `bulkMerge`, and update and delete many rows |
| [`transaction`](../CASES.md#transactions) | 3 | a script that confirms, and two that fail and must leave nothing |
| [`error`](../CASES.md#errors) | 7 | the same code of error on every engine: `unique`, `foreign_key`, `invalid`… |
| [`type`](../CASES.md#types) | 10 | nulls, empty texts, accents, emojis, quotes, decimals, limit dates and reserved names |

## Results by engine

- **9.38.5** is the published image, `flaviorita/data-gateway:9.38.5` (runs of 2026-12-24 and 25).
- **9.38.6 fixed** is a local build with the corrections of the errors that these tests found (runs of 2026-12-25). It
  is not `flaviorita/data-gateway:9.38.6`: these tests have not run on that image.

| Engine | Scale factor | ok, 9.38.5 | Failures, 9.38.5 | ok, 9.38.6 fixed | Failures, 9.38.6 fixed | Unsupported |
|---|--:|--:|--:|--:|--:|--:|
| H2 2.3 | 0.01 | 75 | 1 | 76 | 0 | 0 |
| PostgreSQL 17 | 0.01 | 75 | 1 | 76 | 0 | 0 |
| TimescaleDB (PostgreSQL 16) | 0.01 | 75 | 1 | 76 | 0 | 0 |
| Greenplum 7 | 0.01 | 73 | 1 | 74 | 0 | 2 |
| MariaDB 11.4 | 0.01 | 74 | 2 | 76 | 0 | 0 |
| MySQL 8.4 | 0.01 | 74 | 2 | 76 | 0 | 0 |
| Oracle 23ai Free | 0.01 | 73 | 2 | 75 | 0 | 1 |
| CrateDB 5.10 | 0.01 | 69 | 3 | 72 | 0 | 4 |
| libSQL | 0.01 | 72 | 4 | 76 | 0 | 0 |
| MongoDB 7 | 0.01 | 63 | 7 | 70 | 0 | 6 |
| FerretDB 2.1 | 0.01 | 61 | 7 | 68 | 0 | 8 |
| SQL Server 2022 | 0.01 | 73 | 3 | 75 | 1 | 0 |
| Couchbase 7.6 | 0.01 | 57 | 9 | 65 | 1 | 10 |
| DynamoDB (`dynamodb-local`) | 0.01 | 57 | 9 | 65 | 1 | 10 |
| etcd 3.5 | 0.01 | 57 | 9 | 65 | 1 | 10 |
| Redis 7 | 0.01 | 57 | 9 | 65 | 1 | 10 |
| Valkey 8 | 0.01 | 57 | 9 | 65 | 1 | 10 |
| Azure Cosmos DB (emulator) | 0.001 | 56 | 10 | 65 | 1 | 10 |
| CouchDB 3.4 | 0.001 | 56 | 10 | 65 | 1 | 10 |
| Solr 9.7 | 0.001 | 55 | 11 | 65 | 1 | 10 |
| Elasticsearch 8.17 | 0.001 | 52 | 14 | 65 | 1 | 10 |
| OpenSearch 2.18 | 0.001 | 52 | 14 | 65 | 1 | 10 |

What still fails with the fixed build: [`subquery.average`](../CASES.md#subqueryaverage) on the ten engines of
documents, search and key-value, and [`error.foreignKey.children`](../CASES.md#errorforeignkeychildren) on SQL Server.
Each error, with its cause, is in [docs/TEST_ERRORS.md](../../docs/TEST_ERRORS.md) (in Spanish; its table of results is
the one of 9.38.5).

## What each engine does not support

They count as `unsupported`, not as failures. Each `lab.yaml` declares its own.

| Engines | Cases | Why |
|---|---|---|
| the ten of documents, search and key-value | [`join.*`](../CASES.md#relations), [`aggregate.group.relation`](../CASES.md#aggregategrouprelation), [`tpch.q03`](../CASES.md#tpchq03), [`tpch.q05`](../CASES.md#tpchq05) | λORM does not read a field of a relation there in the same query: use `include` |
| the same ten | [`write.updateAll`](../CASES.md#writeupdateall), [`bulk.updateAll`](../CASES.md#bulkupdateall), [`bulk.delete`](../CASES.md#bulkdelete) | λORM only updates and deletes by the key |
| the same ten, MongoDB, FerretDB, Greenplum, CrateDB | [`error.foreignKey.*`](../CASES.md#errorforeignkeyparent) | the engine has no foreign keys, or does not check them |
| MongoDB, FerretDB | [`subquery.average`](../CASES.md#subqueryaverage), [`write.upsert.*`](../CASES.md#writeupsertinsert), [`bulk.merge`](../CASES.md#bulkmerge) | λORM does not support them there |
| CrateDB, FerretDB | [`transaction.rollback`](../CASES.md#transactionrollback), [`transaction.rollback.database`](../CASES.md#transactionrollbackdatabase) | without transactions |
| Oracle | [`type.text.empty`](../CASES.md#typetextempty) | an empty text is a null |

## Times

Median in milliseconds, with the gateway 9.38.5. No other test was running. They include the start of the process of
`dgw`, and the containers have no limit of CPU: they are good to see orders of magnitude, not to choose an engine.

| Engine | One row by its key | 1 500 rows | 28 orders with their lines | Q1 of TPC-H | Insert 1 000 rows |
|---|--:|--:|--:|--:|--:|
| PostgreSQL 17 | 6.0 | 21 | 8.2 | 57 | 38 |
| MySQL 8.4 | 5.2 | 15 | 5.5 | 67 | 41 |
| MariaDB 11.4 | 5.7 | 15 | 6.1 | 59 | 28 |
| SQL Server 2022 | 4.6 | 18 | 6.0 | 44 | 28 |
| Oracle 23ai Free | 4.7 | 17 | 5.2 | 16 | 739 |
| MongoDB 7 | 5.4 | 25 | 7.1 | 140 | 60 |
| TimescaleDB (PostgreSQL 16) | 4.3 | 16 | 5.4 | 40 | 29 |
| Greenplum 7 | 12 | 20 | 18 | 51 | 28 |
| CrateDB 5.10 | 7.7 | 29 | 9.1 | 20 | 47 |
| H2 2.3 | 46 | 62 | 49 | 47 | 75 |
| libSQL | 5.1 | 21 | 7.1 | 33 | 40 |
| FerretDB 2.1 | 4.3 | 29 | 20 | 218 | 79 |
| Redis 7 | 5.6 | 44 | 495 | 552 | 52 |
| Valkey 8 | 3.8 | 26 | 223 | 313 | 30 |
| etcd 3.5 | 4.8 | 26 | 596 | 633 | 1 182 |
| Couchbase 7.6 | 4.5 | 44 | 887 | 938 | 588 |
| DynamoDB (`dynamodb-local`) | 5.6 | 33 | 3 666 | 3 800 | 198 |

These use scale factor 0.001, about ten times less data (150 rows in the second column), so they do not compare with the
ones above:

| Engine | One row by its key | 150 rows | 28 orders with their lines | Q1 of TPC-H | Insert 1 000 rows |
|---|--:|--:|--:|--:|--:|
| CouchDB 3.4 | 5.1 | 10 | 235 | 199 | 5 620 |
| Elasticsearch 8.17 | 6.7 | 12 | 62 | 69 | 6 502 |
| OpenSearch 2.18 | 5.3 | 12 | 66 | 71 | 7 284 |
| Solr 9.7 | 5.3 | 9.5 | 98 | 106 | 5 627 |
| Azure Cosmos DB (emulator) | 7.1 | 19 | 4 535 | 4 411 | 3 502 |

- On the relational engines the database does the work. On the ones of documents, search and key-value, λORM solves a
  good part of the query in its memory: the ones over a whole table take from tens of milliseconds to seconds.
- `dynamodb` and `cosmosdb` are local versions to develop: their times are not the ones of the service.

### Load through the gateway

Rows per second of `LineItems.bulkInsert()`, on the engines where 9.38.5 wrote one document at a time (E18):

| Engine | 9.38.5 | 9.38.6 fixed |
|---|--:|--:|
| CouchDB 3.4 | 143 | 6 334 |
| Elasticsearch 8.17 | 164 | 4 946 |
| OpenSearch 2.18 | 129 | 5 489 |
| Solr 9.7 | 162 | 2 614 |
| etcd 3.5 | 759 | 5 211 |
| Azure Cosmos DB (emulator) | 361 | 289 |

The runs of the fixed build had other tests at the same time, so its real numbers are probably higher.

## Good to know

- **Scale factor:** `0.01` by default (60 000 `LineItems`), and `0.001` on CouchDB, Elasticsearch, OpenSearch, Solr and
  Cosmos DB, that write slowly. `--sf` changes it, up to the maximum of each engine.
- **At the same time:** these tests can run together, but then their times do not compare.
- **Out of the tests:** Cassandra, ScyllaDB, Firebird and Virtuoso need a gateway built with other features; the engines
  of time series and observability do not fit the data of TPC-H.
- **Another engine** is another folder with its `README.md`, `start`, `stop`, `compose.yaml` and `lab.yaml`. The cases
  do not change. The design is in [docs/TEST.md](../../docs/TEST.md) (in Spanish).
