# Test: λORM with its client, λORM with JPA, and Hibernate

## Goal

Compares three ways to read the same PostgreSQL from **Java**, with the same queries, the same data and the same CPU and
memory for the program:

| Variant | What it is | The way of a query |
|---|---|---|
| `client` | λORM with its common client (`data-gateway-client`): queries of λORM, read into plain objects | program → HTTP → gateway → PostgreSQL |
| `jpa` | λORM with its provider of JPA (`data-gateway-jpa-3.2`): entities and JPQL | program → HTTP → gateway → PostgreSQL |
| `hibernate` | Hibernate, with the same entities as `jpa` | program → JDBC → PostgreSQL |

The difference between `client` and `jpa` is the cost of JPA; the one between `client` and `hibernate`, the cost of having
a gateway in the middle.

The writes are in [comparison/java-writes](../java-writes/README.md).

## Results

Runs of 2026-12-31, at night, with the machine free and **everything published**: the gateway 9.52.1, the client 0.12.0 and the provider of JPA 0.5.0.
The versions before the improvements are in [Before and now](#before-and-now).

Times in **milliseconds, the median: less is better**. `λORM / Hibernate` is how many times the time of Hibernate: `2.0×` is the double, `0.5×` the half.

### By type of query

The geometric mean of the queries of each type, and between brackets the lowest and the highest.

| Type of query | What it is | λORM / Hibernate | λORM with JPA / Hibernate |
| --- | --- | ---: | ---: |
| [Reads](#reads) | one call for each row, or a few rows | **1.0×** (0.4 to 3.2) | **1.3×** (0.5 to 4.5) |
| [Heavy queries](#heavy-queries) | 100 000 rows, and 1 000 000 by batches | **0.4×** (0.2 to 0.7) | **0.6×** (0.5 to 0.8) |
| [Groups](#groups) | totals: the database does the work | **0.9×** (0.8 to 1.0) | **0.9×** (0.8 to 1.0) |
| [Joins](#joins) | flat rows with columns of several tables | **1.2×** (1.0 to 1.4) | **1.2×** (1.0 to 1.5) |
| [Includes](#includes) | entities with one relation | **0.4×** (0.3 to 0.6) | **0.7×** (0.5 to 1.2) |
| [Includes of many levels](#includes-of-many-levels) | entities with relations of 4 and 5 levels | **0.7×** (0.6 to 0.7) | **0.8×** (0.7 to 0.9) |

In [concurrency](#concurrency), how many times the calls per second of Hibernate: here **more is better** for λORM.

| Callers | λORM / Hibernate | λORM with JPA / Hibernate |
| ---: | ---: | ---: |
| 1 | 0.5× | 0.4× |
| 8 | 1.0× | 0.9× |
| 32 | 1.3× | 1.3× |
| 128 | 1.3× | 1.2× |

### What they say

- **The large reads are faster than with Hibernate**: in 100 000 rows, 0.2 times with the client and 0.5 with JPA, and 0.4 and 0.5 in the million by batches. With 3 columns, 0.7 and 0.8. The rows come in
  binary, and the program reads them while they arrive.
- **The client takes about half the time of the run of 2026-12-29** in the reads of 10 000 rows or more with all their columns, and in `include.many`. Since then its classes do not have the annotation
  `@JsonDeserialize` in their dates, that made each one go through text, and the gateway is another. How much each change gives was not measured apart.
- **The includes are faster than with Hibernate, with one request**: from 0.3 to 0.7 times, with the client and with JPA, but `include.lazy.batch` with JPA (1.2×).
- **JPA costs more than the client in the large reads**: 2.7 times in `read.rows.100k` and 1.8 in `include.many`. In the groups, the joins and `deep.five` they are the same.
- **Hibernate is faster in the small reads one after another**: a read by its key takes 0.09 ms with the client, 0.13 with JPA and 0.03 with Hibernate, that has no gateway in the middle. One query that
  brings the 500 rows pays the request once. It is faster too in `join.detail` (1.4× and 1.5×).
- **When the database does the work, the three are about the same**: the groups and `join.top`.
- **The jumps of some 40 ms are gone.** They were in some executions of `include.one` and `deep.tree.100`, because the gateway did not set `TCP_NODELAY`. It does since 9.51.0: the slowest execution of `include.one`
  takes 27 ms with the client and 30 with JPA.
- **Concurrency:** with one thread Hibernate answers more than the double, with 8 they are about equal, and from 32 on λORM answers from 1.2 to 1.3 times as many calls with a lower p95.
- **N+1:** by default Hibernate sends 504 statements in `include.lazy`; λORM sends one request with the client and 3 with JPA. With a network each statement would wait for it: see
  [with a network](#with-a-network).
- **JPA by batches takes 1.8 GB** in `read.stream.1m`, more than the client (215 MB) and Hibernate (425).
- **Two queries were slower than usual in this run, in the three variants**: `read.find` and `group.many`. Repeated alone three times, `read.find` took from 40 to 41 ms with the client, from 39 to 44 with JPA and
  from 10 to 11 with Hibernate; `group.many`, from 415 to 452 with the three. The tables have the complete run.

### Reads

| Query | What it reads | λORM | λORM with JPA | Hibernate | λORM / Hibernate | λORM with JPA / Hibernate |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`read.find`](#readfind) | 500 orders, one call each, by their key | 45.7 | 63.6 | 14.1 | 3.2× | 4.5× |
| [`read.rows.1k`](#readrows1k-readrows10k-and-readrows100k) | 1 000 lines with their 16 columns | 2.8 | 3.6 | 3.4 | 0.8× | 1.1× |
| [`read.rows.10k`](#readrows1k-readrows10k-and-readrows100k) | 10 000 lines with their 16 columns | 12.0 | 16.4 | 33.0 | 0.4× | 0.5× |

### Heavy queries

| Query | What it reads | λORM | λORM with JPA | Hibernate | λORM / Hibernate | λORM with JPA / Hibernate |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`read.rows.100k`](#readrows1k-readrows10k-and-readrows100k) | 100 000 lines with their 16 columns | 101 | 278 | 517 | 0.2× | 0.5× |
| [`read.columns.100k`](#readcolumns100k) | 100 000 lines with 3 columns | 29.9 | 33.5 | 40.4 | 0.7× | 0.8× |
| [`read.stream.1m`](#readstream1m) | 1 000 000 lines with their 16 columns, by batches | 1 301 | 1 636 | 3 446 | 0.4× | 0.5× |

### Groups

| Query | What it reads | λORM | λORM with JPA | Hibernate | λORM / Hibernate | λORM with JPA / Hibernate |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`group.pricing`](#grouppricing) | Q1 of TPC-H: 10 totals of 5 900 000 lines, in 4 groups | 1 374 | 1 411 | 1 408 | 1.0× | 1.0× |
| [`group.join`](#groupjoin) | the sales of a year by the nation of the supplier: 5 tables, 5 groups | 2 255 | 2 262 | 2 833 | 0.8× | 0.8× |
| [`group.many`](#groupmany) | the totals of the customers with 10 orders or more: some 77 000 groups | 615 | 629 | 634 | 1.0× | 1.0× |

### Joins

| Query | What it reads | λORM | λORM with JPA | Hibernate | λORM / Hibernate | λORM with JPA / Hibernate |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`join.detail`](#joindetail) | 20 000 lines with columns of 6 tables, in flat rows | 112 | 113 | 77.3 | 1.4× | 1.5× |
| [`join.filter`](#joinfilter) | the lines of a month, a segment and a brand: the filters are of other tables | 71.0 | 74.3 | 65.8 | 1.1× | 1.1× |
| [`join.top`](#jointop) | Q3 of TPC-H: the 10 orders not sent yet with the highest revenue | 198 | 206 | 201 | 1.0× | 1.0× |

### Includes

| Query | What it reads | λORM | λORM with JPA | Hibernate | λORM / Hibernate | λORM with JPA / Hibernate |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`include.one`](#includeone) | 10 000 orders with their customer | 23.6 | 29.2 | 42.6 | 0.6× | 0.7× |
| [`include.many`](#includemany) | 10 000 orders with their 40 000 lines | 58.7 | 107 | 230 | 0.3× | 0.5× |
| [`include.lazy`](#includelazy) | 500 orders, and the lines of each when they are used (LAZY) | 5.8 | 10.2 | 18.9 | 0.3× | 0.5× |
| [`include.lazy.batch`](#includelazybatch) | the same, with the lines of all the orders asked for together | 5.7 | 10.6 | 8.9 | 0.6× | 1.2× |

### Includes of many levels

| Query | What it reads | λORM | λORM with JPA | Hibernate | λORM / Hibernate | λORM with JPA / Hibernate |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`deep.chain`](#deepchain) | 10 000 lines with their order, customer, part and supplier, up to the regions: 4 levels to one | 70.4 | 76.5 | 94.5 | 0.7× | 0.8× |
| [`deep.tree.100`](#deeptree100-and-deeptree1k) | 100 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 13 000 objects | 28.9 | 36.0 | 40.9 | 0.7× | 0.9× |
| [`deep.tree.1k`](#deeptree100-and-deeptree1k) | 1 000 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 130 000 objects | 222 | 285 | 367 | 0.6× | 0.8× |
| [`deep.five`](#deepfive) | 20 suppliers with their 12 000 lines, the part, the order, its customer, nation and region: 5 levels | 101 | 101 | 151 | 0.7× | 0.7× |

### Concurrency

A mix of 5 small queries from several threads. **Calls per second: more is better.**

| Callers | λORM | λORM with JPA | Hibernate | λORM: p50 / p95 | λORM with JPA: p50 / p95 | Hibernate: p50 / p95 |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 2 026 | 1 802 | 4 367 | 0.3 / 1.6 ms | 0.3 / 1.8 ms | 0.1 / 1.0 ms |
| 8 | 10 369 | 9 840 | 10 757 | 0.4 / 2.6 ms | 0.4 / 2.8 ms | 0.2 / 2.2 ms |
| 32 | 11 677 | 11 237 | 8 912 | 2.4 / 5.4 ms | 2.4 / 5.7 ms | 1.3 / 9.0 ms |
| 128 | 11 413 | 10 478 | 8 531 | 11.0 / 14.5 ms | 11.2 / 15.6 ms | 1.8 / 76.1 ms |

No call failed, and none gave another result under the load.

### With a network

Measures of 2026-12-28. In the other tables the network has almost no latency. Here each round trip takes 1 or 5 ms more (`--latency`). *To the program*: the program is far, and the
gateway is next to the database. *To the database*: the gateway is next to the program, and only the database is far.

| Query | Network | Client | JPA provider | Hibernate |
| --- | --- | ---: | ---: | ---: |
| `read.find` | none | 47.9 | 42.7 | 10.6 |
|  | 1 ms to the program | 662 | 663 | 601 |
|  | 5 ms to the program | 2 817 | 2 824 | 2 686 |
|  | 1 ms to the database | 677 | 648 | 586 |
| `include.lazy` | none | 9.6 | 10.9 | 18.2 |
|  | 1 ms to the program | 17.4 | 16.9 | 623 |
|  | 5 ms to the program | 17.9 | 41.6 | 2 719 |
|  | 1 ms to the database | 12.3 | 16.2 | 598 |
| `include.lazy.batch` | none | 9.0 | 12.1 | 11.5 |
|  | 1 ms to the program | 14.2 | 21.5 | 29.6 |
|  | 5 ms to the program | 15.8 | 42.7 | 75.4 |
|  | 1 ms to the database | 11.6 | 17.3 | 24.5 |
| `include.many` | none | 142 | 124 | 248 |
|  | 1 ms to the program | 180 | 192 | 333 |
|  | 5 ms to the program | 161 | 143 | 311 |
|  | 1 ms to the database | 169 | 177 | 329 |

- **What counts is the number of trips.** In `include.lazy` Hibernate sends 504 statements: with 1 ms it takes 623 ms, and λORM 17; with
  5 ms, 2.7 seconds, and λORM 18 and 42.
- **With its batch of 50 Hibernate makes 12 trips**, and it is still 2 times slower than the client with 1 ms, and 5 with 5 ms.
- **The small reads become equal**: `read.find` took 4 times as long with λORM without a network, and 1.1 times with 1 ms. The 500 calls wait for
  the network, and the gateway adds little.
- **Where the gateway is changes little** in these queries.

### Before and now

The complete run of the published versions (gateway 9.44.0, client 0.11.0, provider 0.4.0) against the code of the branch, on 2026-12-28. Milliseconds,
except where it says another thing.

| Query | Client: before | Client: now | JPA: before | JPA: now |
| --- | ---: | ---: | ---: | ---: |
| `read.find` | 115 | 47.9 | 126 | 42.7 |
| `read.rows.1k` | 8.6 | 4.4 | 15.7 | 4.0 |
| `read.rows.10k` | 79.2 | 30.6 | 131 | 28.4 |
| `read.rows.100k` | 718 | 301 | 1 592 | 340 |
| `read.columns.100k` | 117 | 39.1 | 143 | 58.0 |
| `read.stream.1m` | 3 671 | 2 302 | 12 886 | 2 091 |
| `group.pricing` | 1 291 | 1 436 | 1 322 | 1 519 |
| `group.join` | 2 244 | 2 485 | 2 246 | 2 511 |
| `group.many` | 487 | 431 | 522 | 446 |
| `join.detail` | 138 | 89.4 | 140 | 87.9 |
| `join.filter` | 76.8 | 72.2 | 76.9 | 67.4 |
| `join.top` | 200 | 198 | 211 | 202 |
| `include.one` | 76.3 | 35.6 | 129 | 33.5 |
| `include.many` | 386 | 142 | 622 | 124 |
| `include.lazy` | 20.7 | 9.6 | 49.9 | 10.9 |
| `include.lazy.batch` | 19.6 | 9.0 | 51.1 | 12.1 |
| `deep.chain` | 253 | 105 | 353 | 82.0 |
| `deep.tree.100` | 72.7 | 36.7 | 118 | 36.4 |
| `deep.tree.1k` | 620 | 285 | 1 337 | 359 |
| `deep.five` | 264 | 120 | 420 | 112 |
| 1 threads (calls per second) | 1 071 | 1 599 | 800 | 1 682 |
| 8 threads (calls per second) | 4 212 | 9 442 | 2 066 | 9 269 |
| 32 threads (calls per second) | 3 598 | 11 061 | 1 795 | 10 987 |
| 128 threads (calls per second) | 3 547 | 10 894 | 1 854 | 9 904 |

What changed is in [JAVA_IMPROVENTS.md](../../../docs/JAVA_IMPROVENTS.md).

### Trips, CPU and memory

Of one execution. The trips are the requests to the gateway, or the statements that Hibernate sends. **The CPU adds the one of the program, the gateway and the
database.** `MB` is the highest memory of the program, that depends on when the JVM collects.

| Query | λORM: trips | λORM with JPA: trips | Hibernate: trips | λORM: CPU (ms) | λORM with JPA: CPU (ms) | Hibernate: CPU (ms) | λORM: MB | λORM with JPA: MB | Hibernate: MB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 500 | 500 | 500 | 92.7 | 115 | 19.8 | 123 | 157 | 247 |
| `read.rows.1k` | 1 | 1 | 1 | 5.6 | 5.0 | 7.4 | 141 | 240 | 347 |
| `read.rows.10k` | 1 | 1 | 1 | 33.6 | 45.0 | 45.2 | 225 | 488 | 519 |
| `read.rows.100k` | 1 | 1 | 1 | 313 | 708 | 770 | 1 168 | 1 738 | 2 216 |
| `read.columns.100k` | 1 | 1 | 1 | 82.1 | 112 | 50.7 | 303 | 469 | 793 |
| `read.stream.1m` | 1 | 1 | 1 | 3 369 | 4 968 | 3 812 | 215 | 1 797 | 425 |
| `group.pricing` | 1 | 1 | 1 | 4 249 | 4 253 | 4 273 | 72.0 | 97.0 | 227 |
| `group.join` | 1 | 1 | 1 | 2 445 | 2 312 | 2 809 | 72.0 | 96.0 | 231 |
| `group.many` | 1 | 1 | 1 | 1 661 | 1 669 | 1 576 | 109 | 146 | 226 |
| `join.detail` | 1 | 1 | 1 | 413 | 425 | 269 | 135 | 208 | 297 |
| `join.filter` | 1 | 1 | 1 | 209 | 211 | 190 | 89.0 | 110 | 231 |
| `join.top` | 1 | 1 | 1 | 555 | 564 | 561 | 73.0 | 96.0 | 230 |
| `include.one` | 1 | 1 | 1 | 61.1 | 67.2 | 86.0 | 232 | 717 | 594 |
| `include.many` | 1 | 1 | 1 | 178 | 236 | 419 | 492 | 1 433 | 1 426 |
| `include.lazy` | 1 | 3 | 504 | 10.9 | 16.7 | 31.9 | 141 | 202 | 293 |
| `include.lazy.batch` | 1 | 3 | 12 | 11.1 | 19.1 | 12.4 | 129 | 214 | 420 |
| `deep.chain` | 1 | 1 | 1 | 149 | 159 | 215 | 381 | 1 007 | 1 029 |
| `deep.tree.100` | 1 | 1 | 2 | 53.6 | 59.6 | 55.5 | 148 | 467 | 553 |
| `deep.tree.1k` | 1 | 1 | 2 | 561 | 694 | 733 | 876 | 1 800 | 2 363 |
| `deep.five` | 1 | 1 | 1 | 213 | 211 | 355 | 296 | 1 162 | 1 245 |

## The conditions

| | |
|---|---|
| Date | 2026-12-31 |
| Gateway | 9.52.1 |
| Client of λORM | `data-gateway-client` 0.12.0 |
| Provider of JPA of λORM | `data-gateway-jpa-3.2` 0.5.0 |
| Hibernate | 7.4.18.Final, with HikariCP 7.0.2 and the JDBC driver 42.7.15 |
| Java | 21 (Eclipse Temurin), G1, `-XX:MaxRAMPercentage=75` |
| Database | PostgreSQL 17 (`postgres:17-alpine`), `shared_buffers=1GB` |
| Data | TPC-H, scale factor 1: 6 000 000 lines, 1 500 000 orders, 150 000 customers |
| Machine | Intel Core i7-14700HX (28 threads), 31 GB, Linux, Docker 29.1.3 |

| Container | CPU | Memory | Cores |
|---|--:|--:|---|
| the program | 2 | 4 GB | threads 12-15 |
| the gateway (only `client` and `jpa` use it) | 4 | 4 GB | threads 8-11 |
| PostgreSQL | 4 | 4 GB | threads 0-7 |

- **The cores are fixed** when the processor has fast and slow ones, as this one: before fixing them, the same query
  with the same plan took up to twice as long in one variant as in another. In another processor, Linux chooses.
- **The same connections to the database: 10**, in the pool of the gateway and in the one of Hibernate.
- **The times are with the plan of the query already in the cache.** The first call of a query makes its plan, in the gateway or in Hibernate,
  and takes longer: it is part of the warm-up, that does not count.
- **All in one machine**: the network has almost no latency, unless `--latency` adds it with `tc netem`, without a limit of bandwidth. The gateway and the database are in their containers.
- **HTTP** between the program and the gateway. WebSocket is not measured here.
- **Each query of each variant has its own container and its own JVM**, and the three variants of a query run one after the
  other. There is a warm-up of at least 5 seconds and 5 executions, unless they take more than 20 seconds, and then 10
  executions (5 in `read.stream.1m`).
- **Concurrency**: all the threads are in one program. 10 seconds of warm-up and 20 of measure, without a pause between calls.
- **Each execution has its own `EntityManager`**: nothing comes from the context of another one. There is no second level cache.
- **The entities are the same for `jpa` and `hibernate`**, with all their relations `LAZY`. The provider of λORM has
  `lambdaorm.gateway.lazyToOne=true`, so that it does not read the relations to one that nobody asks for, as Hibernate. The
  other options have their default values.
- **Each one reads the trees in its best way**: Hibernate cannot bring two lists in one query
  (`MultipleBagFetchException`), so it does it in two.
- **Every result is checked** against DuckDB: the rows, and the sum of the values of all the levels. In concurrency, each
  call against the one it gave without load. If something differs, the case is `wrong` and its time does not count.
- **The gateway also does what Hibernate does not**: it authenticates each request and checks its permissions. Its price is
  in these times.

- [With a network](#with-a-network) and [Before and now](#before-and-now) are of another day, 2026-12-28, with a build of the gateway and of the client from before they were published: their numbers are not the ones of the results.

**How much they vary:** between the runs of the two days the same query changed up to 1.25 times, and `read.rows.1k` with the client 1.5 times. So compare the variants of one query,
and not a time with the one of another day. Differences under 20 % say nothing.

## Run it

```sh
./start --wait                          # everything, about 19 minutes
./start --only deep --wait              # only some queries
./start --only concurrent --wait        # only the concurrency
./start --only /hibernate --wait        # only one variant
./start --sf 0.01 --quick --wait        # only check the results, in some 5 minutes: its times say nothing
```

It needs Docker with Compose, `bash` and `flock` (Linux). The first run loads the data in a volume of Docker
(`dgw-test-tpch-sf1`), that the tests of [performance](../../performance/README.md) share.

| Option | What it does | Default |
|---|---|---|
| `--image <image>` | the image of the gateway | `flaviorita/data-gateway:latest` |
| `--sf <n>` | scale factor of the data, 10 at most | `1` |
| `--only <text>` | only the queries with the text in their id or their category | all |
| `--latency <ms>` | a network between the program and the servers: each round trip takes these milliseconds more | none |
| `--near-gateway` | with `--latency`: the gateway is next to the program, and only the database is far | no |
| `--quick` | only check the results, without a warm-up | no |
| `--fresh` | load the data again | no |
| `--wait` | wait for the end and exit with the result | no |
| `--keep` | leave the containers up at the end | no |

`start` does not update an image that the machine already has: `docker pull flaviorita/data-gateway:latest` brings the last
one. The versions of the clients and of Hibernate are in [app/Dockerfile](app/Dockerfile).

`./stop` stops it, and writes the report with what ran. Each run leaves in `results/`, that is not in git, its `report.md`,
`report.json`, the logs and, if something failed, `errors.log`.

To measure well, do not use the machine for anything else. No other test can be running: `start` does not start then.

## The queries

How each one is written. The one of λORM is a text, that the client runs:

```java
Order[] orders = client.execute("Orders.filter(p => p.orderKey <= last)", Map.of("last", 40000), null, Order[].class);
```

The ones of JPA run with `em.createQuery(jpql, type)`, and `setMaxResults` when they have a page. Hibernate has its own only where it needs another. The queries are in
[common/queries/comparison.json](../../common/queries/comparison.json), and the program in [app](app/src/main/java/app).

### read.find

500 orders, one call each, by their key.

λORM with its client:

```js
Orders.filter(p => p.orderKey == key)
```

λORM with JPA, and Hibernate:

```java
em.find(Order.class, key)
```

### read.rows.1k, read.rows.10k and read.rows.100k

- `read.rows.1k`: 1 000 lines with their 16 columns.
- `read.rows.10k`: 10 000 lines with their 16 columns.
- `read.rows.100k`: 100 000 lines with their 16 columns.

Only the size of the page changes.

λORM with its client:

```js
LineItems.sort(p => [p.orderKey, p.lineNumber]).page(1, 1000)
```

λORM with JPA, and Hibernate:

```sql
SELECT l
FROM LineItems l
ORDER BY l.orderKey, l.lineNumber
```

### read.columns.100k

100 000 lines with 3 columns.

λORM with its client:

```js
LineItems
  .map(p => [p.orderKey, p.lineNumber, p.extendedPrice])
  .sort(p => [p.orderKey, p.lineNumber])
  .page(1, 100000)
```

λORM with JPA, and Hibernate:

```sql
SELECT NEW app.LinePrice(l.orderKey, l.lineNumber, l.extendedPrice)
FROM LineItems l
ORDER BY l.orderKey, l.lineNumber
```

### read.stream.1m

1 000 000 lines with their 16 columns, by batches.

λORM with its client:

```js
LineItems.sort(p => [p.orderKey, p.lineNumber]).page(1, 1000000)
```

λORM with JPA, and Hibernate:

```sql
SELECT l
FROM LineItems l
ORDER BY l.orderKey, l.lineNumber
```

### group.pricing

Q1 of TPC-H: 10 totals of 5 900 000 lines, in 4 groups.

Data: `until = "1998-09-02"`.

λORM with its client:

```js
LineItems
  .filter(p => p.shipDate <= until)
  .map(p => ({
    returnFlag: p.returnFlag, lineStatus: p.lineStatus, sumQty: sum(p.quantity), sumBase: sum(p.extendedPrice),
    sumDisc: sum(p.extendedPrice * (1 - p.discount)), sumCharge: sum(p.extendedPrice * (1 - p.discount) * (1 + p.tax)),
    avgQty: avg(p.quantity), avgPrice: avg(p.extendedPrice), avgDisc: avg(p.discount), orders: count(1)
  }))
  .sort(p => [p.returnFlag, p.lineStatus])
```

λORM with JPA, and Hibernate:

```sql
SELECT NEW app.Pricing(l.returnFlag, l.lineStatus, SUM(l.quantity), SUM(l.extendedPrice), SUM(l.extendedPrice * (1 - l.discount)), SUM(l.extendedPrice * (1 - l.discount) * (1 + l.tax)), AVG(l.quantity), AVG(l.extendedPrice), AVG(l.discount), COUNT(l.orderKey))
FROM LineItems l
WHERE l.shipDate <= :until
GROUP BY l.returnFlag, l.lineStatus
ORDER BY l.returnFlag, l.lineStatus
```

### group.join

The sales of a year by the nation of the supplier: 5 tables, 5 groups.

Data: `from = "1994-01-01"`, `until = "1995-01-01"`, `region = "ASIA"`.

λORM with its client:

```js
LineItems
  .filter(p => p.order.orderDate >= from && p.order.orderDate < until && p.supplier.nation.region.name == region)
  .map(p => ({ name: p.supplier.nation.name, lines: count(1), total: sum(p.extendedPrice * (1 - p.discount)) }))
  .sort(p => p.name)
```

λORM with JPA, and Hibernate:

```sql
SELECT NEW app.NationTotal(n.name, COUNT(l.orderKey), SUM(l.extendedPrice * (1 - l.discount)))
FROM LineItems l JOIN l.order o JOIN l.supplier s JOIN s.nation n JOIN n.region r
WHERE o.orderDate >= :from AND o.orderDate < :until AND r.name = :region
GROUP BY n.name
ORDER BY n.name
```

### group.many

The totals of the customers with 10 orders or more: some 77 000 groups.

Data: `least = 10`.

λORM with its client:

```js
Orders
  .having(p => count(1) >= least)
  .map(p => ({ custKey: p.custKey, orders: count(1), total: sum(p.totalPrice) }))
```

λORM with JPA, and Hibernate:

```sql
SELECT NEW app.CustomerTotal(o.customer.custKey, COUNT(o.orderKey), SUM(o.totalPrice))
FROM Orders o
GROUP BY o.customer.custKey
HAVING COUNT(o.orderKey) >= :least
```

### join.detail

20 000 lines with columns of 6 tables, in flat rows.

Data: `last = 20000`.

λORM with its client:

```js
LineItems
  .filter(p => p.orderKey <= last)
  .map(p => ({
    orderKey: p.orderKey, lineNumber: p.lineNumber, orderDate: p.order.orderDate, customer: p.order.customer.name,
    nation: p.order.customer.nation.name, part: p.part.name, supplier: p.supplier.name, extendedPrice: p.extendedPrice
  }))
```

λORM with JPA, and Hibernate:

```sql
SELECT NEW app.LineDetail(l.orderKey, l.lineNumber, o.orderDate, c.name, n.name, p.name, s.name, l.extendedPrice)
FROM LineItems l JOIN l.order o JOIN o.customer c JOIN c.nation n JOIN l.part p JOIN l.supplier s
WHERE l.orderKey <= :last
```

### join.filter

The lines of a month, a segment and a brand: the filters are of other tables.

Data: `from = "1995-03-01"`, `until = "1995-04-01"`, `segment = "BUILDING"`, `brand = "Brand#23"`.

λORM with its client:

```js
LineItems
  .filter(p => p.order.orderDate >= from && p.order.orderDate < until && p.order.customer.mktSegment == segment && p.part.brand == brand)
  .map(p => ({
    orderKey: p.orderKey, lineNumber: p.lineNumber, orderDate: p.order.orderDate, customer: p.order.customer.name,
    nation: p.order.customer.nation.name, part: p.part.name, supplier: p.supplier.name, extendedPrice: p.extendedPrice
  }))
```

λORM with JPA, and Hibernate:

```sql
SELECT NEW app.LineDetail(l.orderKey, l.lineNumber, o.orderDate, c.name, n.name, p.name, s.name, l.extendedPrice)
FROM LineItems l JOIN l.order o JOIN o.customer c JOIN c.nation n JOIN l.part p JOIN l.supplier s
WHERE o.orderDate >= :from AND o.orderDate < :until AND c.mktSegment = :segment AND p.brand = :brand
```

### join.top

Q3 of TPC-H: the 10 orders not sent yet with the highest revenue.

Data: `segment = "BUILDING"`, `day = "1995-03-15"`.

λORM with its client:

```js
LineItems
  .filter(p => p.order.customer.mktSegment == segment && p.order.orderDate < day && p.shipDate > day)
  .map(p => ({
    orderKey: p.orderKey, orderDate: p.order.orderDate, shipPriority: p.order.shipPriority,
    revenue: sum(p.extendedPrice * (1 - p.discount))
  }))
  .sort(p => [desc(p.revenue), p.orderDate])
  .page(1, 10)
```

λORM with JPA, and Hibernate:

```sql
SELECT NEW app.TopOrder(l.orderKey, o.orderDate, o.shipPriority, SUM(l.extendedPrice * (1 - l.discount)))
FROM LineItems l JOIN l.order o JOIN o.customer c
WHERE c.mktSegment = :segment AND o.orderDate < :day AND l.shipDate > :day
GROUP BY l.orderKey, o.orderDate, o.shipPriority
ORDER BY SUM(l.extendedPrice * (1 - l.discount)) DESC, o.orderDate
```

### include.one

10 000 orders with their customer.

Data: `last = 40000`.

λORM with its client:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.customer)
```

λORM with JPA, and Hibernate:

```sql
SELECT o
FROM Orders o JOIN FETCH o.customer
WHERE o.orderKey <= :last
```

### include.many

10 000 orders with their 40 000 lines.

Data: `last = 40000`.

λORM with its client:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
```

λORM with JPA:

```sql
SELECT DISTINCT o
FROM Orders o JOIN FETCH o.lineItems
WHERE o.orderKey <= :last
```

Hibernate:

```sql
SELECT o
FROM Orders o JOIN FETCH o.lineItems
WHERE o.orderKey <= :last
```

### include.lazy

500 orders, and the lines of each when they are used (LAZY).

Data: `last = 2000`.

λORM with its client:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
```

λORM with JPA, and Hibernate:

```sql
SELECT o
FROM Orders o
WHERE o.orderKey <= :last
```

### include.lazy.batch

The same, and Hibernate with default_batch_fetch_size = 50.

Data: `last = 2000`.

λORM with its client:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
```

λORM with JPA, and Hibernate:

```sql
SELECT o
FROM Orders o
WHERE o.orderKey <= :last
```

### deep.chain

10 000 lines with their order, customer, part and supplier, up to the regions: 4 levels to one.

Data: `last = 10000`.

λORM with its client:

```js
LineItems
  .filter(p => p.orderKey <= last)
  .include(p => [
    p.order.include(o => o.customer.include(c => c.nation.include(n => n.region))),
    p.part,
    p.supplier.include(s => s.nation.include(n => n.region))
  ])
```

λORM with JPA, and Hibernate:

```sql
SELECT l
FROM LineItems l JOIN FETCH l.order o JOIN FETCH o.customer c JOIN FETCH c.nation n JOIN FETCH n.region JOIN FETCH l.part JOIN FETCH l.supplier s JOIN FETCH s.nation m JOIN FETCH m.region
WHERE l.orderKey <= :last
```

### deep.tree.100 and deep.tree.1k

- `deep.tree.100`: 100 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 13 000 objects.
- `deep.tree.1k`: 1 000 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 130 000 objects.

Data: `last = 100` (100 and 1000).

λORM with its client:

```js
Customers
  .filter(p => p.custKey <= last)
  .include(p => [p.nation.include(n => n.region), p.orders.include(o => o.lineItems.include(l => [l.part, l.supplier]))])
```

λORM with JPA:

```sql
SELECT DISTINCT c
FROM Customers c JOIN FETCH c.nation n JOIN FETCH n.region LEFT JOIN FETCH c.orders o LEFT JOIN FETCH o.lineItems l LEFT JOIN FETCH l.part LEFT JOIN FETCH l.supplier
WHERE c.custKey <= :last
```

Hibernate:

```sql
SELECT c
FROM Customers c JOIN FETCH c.nation n JOIN FETCH n.region LEFT JOIN FETCH c.orders
WHERE c.custKey <= :last;
SELECT o
FROM Orders o LEFT JOIN FETCH o.lineItems l LEFT JOIN FETCH l.part LEFT JOIN FETCH l.supplier
WHERE o.customer.custKey <= :last;
```

### deep.five

20 suppliers with their 12 000 lines, the part, the order, its customer, nation and region: 5 levels.

Data: `last = 20`.

λORM with its client:

```js
Suppliers
  .filter(p => p.suppKey <= last)
  .include(p => p.lineItems.include(l => [
    l.part,
    l.order.include(o => o.customer.include(c => c.nation.include(n => n.region)))
  ]))
```

λORM with JPA:

```sql
SELECT DISTINCT s
FROM Suppliers s JOIN FETCH s.lineItems l JOIN FETCH l.part JOIN FETCH l.order o JOIN FETCH o.customer c JOIN FETCH c.nation n JOIN FETCH n.region
WHERE s.suppKey <= :last
```

Hibernate:

```sql
SELECT s
FROM Suppliers s JOIN FETCH s.lineItems l JOIN FETCH l.part JOIN FETCH l.order o JOIN FETCH o.customer c JOIN FETCH c.nation n JOIN FETCH n.region
WHERE s.suppKey <= :last
```

### The queries of the concurrency

Each thread runs these five, one after the other, over 400 orders and 400 customers.

**Order with its customer and lines**

λORM with its client:

```js
Orders.filter(p => p.orderKey == key).include(p => [p.customer, p.lineItems])
```

λORM with JPA:

```sql
SELECT DISTINCT o
FROM Orders o JOIN FETCH o.customer JOIN FETCH o.lineItems
WHERE o.orderKey = :key
```

Hibernate:

```sql
SELECT o
FROM Orders o JOIN FETCH o.customer JOIN FETCH o.lineItems
WHERE o.orderKey = :key
```

**Last 20 orders of a customer**

λORM with its client:

```js
Orders.filter(p => p.custKey == key).sort(p => [desc(p.orderDate), p.orderKey]).page(1, 20)
```

λORM with JPA, and Hibernate:

```sql
SELECT o
FROM Orders o
WHERE o.customer.custKey = :key
ORDER BY o.orderDate DESC, o.orderKey
```

**Totals of a customer by state**

λORM with its client:

```js
Orders
  .filter(p => p.custKey == key)
  .map(p => ({ status: p.orderStatus, orders: count(1), total: sum(p.totalPrice) }))
```

λORM with JPA, and Hibernate:

```sql
SELECT NEW app.StatusTotal(o.orderStatus, COUNT(o.orderKey), SUM(o.totalPrice))
FROM Orders o
WHERE o.customer.custKey = :key
GROUP BY o.orderStatus
```

**Lines of an order with the name of their part**

λORM with its client:

```js
LineItems
  .filter(p => p.orderKey == key)
  .map(p => ({ lineNumber: p.lineNumber, part: p.part.name, quantity: p.quantity, extendedPrice: p.extendedPrice }))
```

λORM with JPA, and Hibernate:

```sql
SELECT NEW app.PartLine(l.lineNumber, p.name, l.quantity, l.extendedPrice)
FROM LineItems l JOIN l.part p
WHERE l.orderKey = :key
```

**The whole tree of a customer, 4 levels**

λORM with its client:

```js
Customers
  .filter(p => p.custKey == key)
  .include(p => [p.nation.include(n => n.region), p.orders.include(o => o.lineItems.include(l => [l.part, l.supplier]))])
```

λORM with JPA:

```sql
SELECT DISTINCT c
FROM Customers c JOIN FETCH c.nation n JOIN FETCH n.region LEFT JOIN FETCH c.orders o LEFT JOIN FETCH o.lineItems l LEFT JOIN FETCH l.part LEFT JOIN FETCH l.supplier
WHERE c.custKey = :key
```

Hibernate:

```sql
SELECT c
FROM Customers c JOIN FETCH c.nation n JOIN FETCH n.region LEFT JOIN FETCH c.orders
WHERE c.custKey = :key;
SELECT o
FROM Orders o LEFT JOIN FETCH o.lineItems l LEFT JOIN FETCH l.part LEFT JOIN FETCH l.supplier
WHERE o.customer.custKey = :key;
```

## Pending

What is left for the client of Java and its provider of JPA, on 2026-12-31. The analysis of each `M` is in
[JAVA_IMPROVENTS.md](../../../docs/JAVA_IMPROVENTS.md), in Spanish.

### Bugs

None known in the common client. In the provider of JPA, 144 of the 2 130 tests of its TCK fail. The whole list is in `packages/client-java/jpa/tck/TCK_STATUS.md` of
data-gateway. Some 16 fail because the gateway does not run the SQL of a client, on purpose; others need [a part that was left out](#parts-of-jpa-left-out). These look like
errors, or parts not noted before. The number is how many tests fail with that message:

| | What fails | Tests |
|---|---|--:|
| **B1** | The minutes of a time: `cannot cast type time without time zone to timestamp without time zone` | 3 |
| **B2** | `LOCATE` with an integer: `operator does not exist: integer + text` | 2 |
| **B3** | The product of two integers as `BigInteger`: `integer out of range` | 1 |
| **B4** | The type of the numbers in Criteria: `sumAsDouble`, `toFloat`, `toBigDecimal` and `prod` | 4 |
| **B5** | A date and time: `DateTimeEntity.getId()` is null | 1 |
| **B6** | The generation of the schema with `@OrderColumn`: `property fkMgr not found in employee` | 1 |
| **B7** | `getSingleResult` of a stored procedure | 3 |
| **B8** | Subqueries, that λORM does not have, and `TREAT` in Criteria | 3 |
| **B9** | Queries of JPQL and of Criteria with another result (`queryTest17`, `32`, `43`, `61`, `71`…): the cause of each one is not known | 15 in `core.query`; `core.criteriaapi` has 48 with the ones above |

### Performance

The times are of 2026-12-31, in milliseconds, except where it says another day.

| | What to do | Now | How it is known |
|---|---|---|---|
| **O1** | `merge` reads the entities one by one (M10). To read them together, the read has to wait until somebody uses the result | `write.merge.1k`: 1 004 requests, 132 ms; Hibernate, 56. With 1 ms of network, 1 377 and 2 271 | Measured |
| **O2** | Find out why `write.update.1k` takes longer with JPA than with Hibernate | 53 against 31; the client, 21 | Measured. The cause is not known |
| **O3** | Real `LAZY` in the relations to one, with the same proxies as `getReference`. Today they are read by batches | It avoids reads that nobody asked for | Read in the code |
| **O5** | Less memory in `getResultStream` (M1) | 1.8 GB in `read.stream.1m`; it was 3.2 before the changes, and the aim is 1 | Measured |
| **O6** | One caller alone: each call goes through the gateway | 1 802 calls per second against 4 367 of Hibernate. From 32 callers on, λORM answers more | Measured. A part is the price of having a gateway |
| **O7** | The fast connections of the client also with `https://`, a proxy or an `HttpClient` of the program. Today those use the one of the JDK | The small calls | Read in the code |
| **O8** | `bulkMerge` sends the rows together only in PostgreSQL, and with keys that are integers, texts or uuid. The other databases, and the tables with columns of their own types or arrays, still go one by one | The writes of many rows | Read in the code |

### Not measured yet

- WebSocket, with the current versions (M7).
- `readOnly` in the reads of JPA and of Hibernate (M7).
- Compression: the gateway compresses the large answers when the client accepts `gzip`, and this one does. In a fast network it can cost more than it saves.

### Parts of JPA left out

They were left out on purpose, because they are complex or little used. The reasons, and what would bring each one back, are in
`docs/pending/JPA/CLIENT_JAVA_JPA_TECHNICAL_DEBT.md` of data-gateway.

| Part | What is missing |
|---|---|
| Queries | `union`, `intersect` and `except`; `CAST`; `JOIN … ON` with its own condition; `@SqlResultSetMapping` |
| Mappings | `@MapsId`; a `Map` with an entity as its key |
| Schema | `SchemaManager`; `dgw build --jpa` does not write the static metamodel (`Order_`) |
| Transactions | JTA; `Idempotency-Key` in the commit; `PessimisticLockScope.EXTENDED` |
| Cache | the second level cache, and its invalidation with subscriptions |
| Platforms | listeners created by CDI; `module-info.java`; the native image of GraalVM |
| Other clients | a `version` property checked by λORM: today only the provider of JPA checks it |
| Others | the module of Jackson for collections that are not loaded; the rest of the TCK, and its certification |
