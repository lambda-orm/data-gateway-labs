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

Runs of 2026-12-29, at night, with the machine free. The gateway is the published one, 9.50.0. The client and the provider of JPA have changes that **are merged but not published yet**: with
the published ones `./start` gives other times. See [Before and now](#before-and-now).

Times in **milliseconds, the median: less is better**. `λORM / Hibernate` is how many times the time of Hibernate: `2.0×` is the double, `0.5×` the half.

### By type of query

The geometric mean of the queries of each type, and between brackets the lowest and the highest.

| Type of query | What it is | λORM / Hibernate | λORM with JPA / Hibernate |
| --- | --- | ---: | ---: |
| [Reads](#reads) | one call for each row, or a few rows | **1.6×** (0.7 to 3.8) | **1.3×** (0.6 to 3.8) |
| [Heavy queries](#heavy-queries) | 100 000 rows, and 1 000 000 by batches | **0.7×** (0.4 to 1.2) | **0.7×** (0.5 to 1.1) |
| [Groups](#groups) | totals: the database does the work | **1.0×** (1.0 to 1.0) | **1.0×** (1.0 to 1.1) |
| [Joins](#joins) | flat rows with columns of several tables | **1.1×** (1.0 to 1.1) | **1.1×** (1.1 to 1.1) |
| [Includes](#includes) | entities with one relation | **0.8×** (0.5 to 1.3) | **0.8×** (0.4 to 1.8) |
| [Includes of many levels](#includes-of-many-levels) | entities with relations of 4 and 5 levels | **0.8×** (0.7 to 1.0) | **0.8×** (0.7 to 0.9) |

In [concurrency](#concurrency), how many times the calls per second of Hibernate: here **more is better** for λORM.

| Callers | λORM / Hibernate | λORM with JPA / Hibernate |
| ---: | ---: | ---: |
| 1 | 0.4× | 0.4× |
| 8 | 0.9× | 0.9× |
| 32 | 1.3× | 1.3× |
| 128 | 1.3× | 1.2× |

### What they say

- **The large reads are faster than with Hibernate**: 0.4 times in 100 000 rows with the client and 0.6 with JPA, and 0.7 and 0.5 in the million by batches. With 3 columns they take a little more (1.2 and 1.1). The rows come in binary, and the
  program reads them while they arrive.
- **The includes are as fast as with Hibernate, or faster, with one request**: from 0.4 to 1.1 times, with the client and with JPA, but `include.one`, for its jumps (below). `include.many` wins the most, with 0.5 and 0.4.
- **JPA costs about the same as the client.** It is faster in `read.stream.1m` and `include.many`, and slower in `read.rows.100k`.
- **Hibernate is faster in the small reads one after another**: a read by its key takes 0.08 ms with λORM and 0.02 ms with Hibernate, that has no gateway in the middle. One query that
  brings the 500 rows pays the request once. It is faster too in 1 000 rows with the client (1.4×), and by a little in `join.filter`.
- **When the database does the work, the three are the same**: the groups and `join.top`.
- **Some executions of `include.one` and `deep.tree.100` have [jumps of some 40 ms](../README.md#bugs-and-opportunities)**, that seem to be of the network and not of the work. Here they reach the median of `include.one`: 48.7 ms with the client and 66.2 with JPA, when the executions without them take about 30.
- **Concurrency:** with one thread Hibernate answers more than the double, with 8 they are about equal, and from 32 on λORM answers from 1.2 to 1.3 times as many calls with a lower p95, because
  the program needs less CPU for each one.
- **N+1:** by default Hibernate sends 504 statements in `include.lazy`; λORM sends one request with the client and 3 with JPA. With a network each statement would wait for it: see
  [with a network](#with-a-network).
- **JPA by batches takes 1.8 GB** in `read.stream.1m`, more than the client (336 MB) and Hibernate (403).
- **The CPU of everything together** is less with λORM in most of the includes, and more in the small reads and in the million by batches.

### Reads

| Query | What it reads | λORM | λORM with JPA | Hibernate | λORM / Hibernate | λORM with JPA / Hibernate |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`read.find`](#readfind) | 500 orders, one call each, by their key | 39.7 | 39.5 | 10.4 | 3.8× | 3.8× |
| [`read.rows.1k`](#readrows1k-readrows10k-and-readrows100k) | 1 000 lines with their 16 columns | 4.7 | 3.7 | 3.4 | 1.4× | 1.1× |
| [`read.rows.10k`](#readrows1k-readrows10k-and-readrows100k) | 10 000 lines with their 16 columns | 25.0 | 19.9 | 34.2 | 0.7× | 0.6× |

### Heavy queries

| Query | What it reads | λORM | λORM with JPA | Hibernate | λORM / Hibernate | λORM with JPA / Hibernate |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`read.rows.100k`](#readrows1k-readrows10k-and-readrows100k) | 100 000 lines with their 16 columns | 230 | 335 | 540 | 0.4× | 0.6× |
| [`read.columns.100k`](#readcolumns100k) | 100 000 lines with 3 columns | 38.4 | 35.3 | 32.9 | 1.2× | 1.1× |
| [`read.stream.1m`](#readstream1m) | 1 000 000 lines with their 16 columns, by batches | 2 350 | 1 777 | 3 570 | 0.7× | 0.5× |

### Groups

| Query | What it reads | λORM | λORM with JPA | Hibernate | λORM / Hibernate | λORM with JPA / Hibernate |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`group.pricing`](#grouppricing) | Q1 of TPC-H: 10 totals of 5 900 000 lines, in 4 groups | 1 420 | 1 502 | 1 416 | 1.0× | 1.1× |
| [`group.join`](#groupjoin) | the sales of a year by the nation of the supplier: 5 tables, 5 groups | 2 344 | 2 349 | 2 329 | 1.0× | 1.0× |
| [`group.many`](#groupmany) | the totals of the customers with 10 orders or more: some 77 000 groups | 453 | 466 | 476 | 1.0× | 1.0× |

### Joins

| Query | What it reads | λORM | λORM with JPA | Hibernate | λORM / Hibernate | λORM with JPA / Hibernate |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`join.detail`](#joindetail) | 20 000 lines with columns of 6 tables, in flat rows | 88.0 | 84.4 | 79.5 | 1.1× | 1.1× |
| [`join.filter`](#joinfilter) | the lines of a month, a segment and a brand: the filters are of other tables | 78.4 | 77.9 | 69.1 | 1.1× | 1.1× |
| [`join.top`](#jointop) | Q3 of TPC-H: the 10 orders not sent yet with the highest revenue | 213 | 235 | 214 | 1.0× | 1.1× |

### Includes

| Query | What it reads | λORM | λORM with JPA | Hibernate | λORM / Hibernate | λORM with JPA / Hibernate |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`include.one`](#includeone) | 10 000 orders with their customer | 48.7 | 66.2 | 37.1 | 1.3× | 1.8× |
| [`include.many`](#includemany) | 10 000 orders with their 40 000 lines | 139 | 114 | 261 | 0.5× | 0.4× |
| [`include.lazy`](#includelazy) | 500 orders, and the lines of each when they are used (LAZY) | 12.1 | 10.5 | 18.7 | 0.6× | 0.6× |
| [`include.lazy.batch`](#includelazybatch) | the same, with the lines of all the orders asked for together | 9.7 | 10.3 | 9.5 | 1.0× | 1.1× |

### Includes of many levels

| Query | What it reads | λORM | λORM with JPA | Hibernate | λORM / Hibernate | λORM with JPA / Hibernate |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`deep.chain`](#deepchain) | 10 000 lines with their order, customer, part and supplier, up to the regions: 4 levels to one | 102 | 99.3 | 122 | 0.8× | 0.8× |
| [`deep.tree.100`](#deeptree100-and-deeptree1k) | 100 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 13 000 objects | 42.2 | 37.7 | 42.2 | 1.0× | 0.9× |
| [`deep.tree.1k`](#deeptree100-and-deeptree1k) | 1 000 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 130 000 objects | 319 | 330 | 427 | 0.7× | 0.8× |
| [`deep.five`](#deepfive) | 20 suppliers with their 12 000 lines, the part, the order, its customer, nation and region: 5 levels | 127 | 135 | 181 | 0.7× | 0.7× |

### Concurrency

A mix of 5 small queries from several threads. **Calls per second: more is better.**

| Callers | λORM | λORM with JPA | Hibernate | λORM: p50 / p95 | λORM with JPA: p50 / p95 | Hibernate: p50 / p95 |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 1 824 | 1 818 | 4 072 | 0.3 / 1.8 ms | 0.3 / 1.7 ms | 0.1 / 1.1 ms |
| 8 | 9 484 | 9 266 | 10 314 | 0.4 / 3.0 ms | 0.4 / 2.9 ms | 0.2 / 2.3 ms |
| 32 | 11 052 | 10 736 | 8 474 | 2.4 / 5.9 ms | 2.4 / 6.0 ms | 1.3 / 9.9 ms |
| 128 | 10 576 | 9 931 | 8 351 | 11.5 / 16.0 ms | 11.5 / 17.1 ms | 1.7 / 77.7 ms |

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
| `read.find` | 500 | 500 | 500 | 77.8 | 86.7 | 13.6 | 124 | 162 | 250 |
| `read.rows.1k` | 1 | 1 | 1 | 5.7 | 5.5 | 5.5 | 245 | 261 | 395 |
| `read.rows.10k` | 1 | 1 | 1 | 54.3 | 49.8 | 44.0 | 376 | 542 | 550 |
| `read.rows.100k` | 1 | 1 | 1 | 509 | 715 | 779 | 1 198 | 2 109 | 2 437 |
| `read.columns.100k` | 1 | 1 | 1 | 87.2 | 112 | 46.2 | 193 | 444 | 576 |
| `read.stream.1m` | 1 | 1 | 1 | 5 454 | 5 173 | 4 000 | 336 | 1 810 | 403 |
| `group.pricing` | 1 | 1 | 1 | 4 317 | 4 440 | 4 349 | 73.0 | 103 | 222 |
| `group.join` | 1 | 1 | 1 | 2 446 | 2 402 | 2 409 | 72.0 | 103 | 226 |
| `group.many` | 1 | 1 | 1 | 1 135 | 1 175 | 1 129 | 109 | 146 | 315 |
| `join.detail` | 1 | 1 | 1 | 292 | 285 | 232 | 250 | 191 | 300 |
| `join.filter` | 1 | 1 | 1 | 224 | 227 | 199 | 107 | 118 | 239 |
| `join.top` | 1 | 1 | 1 | 604 | 626 | 598 | 74.0 | 103 | 228 |
| `include.one` | 1 | 1 | 1 | 71.0 | 71.5 | 85.5 | 290 | 1 044 | 1 066 |
| `include.many` | 1 | 1 | 1 | 270 | 274 | 443 | 795 | 1 671 | 2 129 |
| `include.lazy` | 1 | 3 | 504 | 17.1 | 17.9 | 25.3 | 205 | 227 | 297 |
| `include.lazy.batch` | 1 | 3 | 12 | 14.7 | 16.5 | 15.6 | 283 | 203 | 419 |
| `deep.chain` | 1 | 1 | 1 | 194 | 153 | 259 | 545 | 989 | 741 |
| `deep.tree.100` | 1 | 1 | 2 | 67.3 | 60.5 | 64.8 | 268 | 556 | 532 |
| `deep.tree.1k` | 1 | 1 | 2 | 727 | 811 | 804 | 688 | 1 641 | 1 424 |
| `deep.five` | 1 | 1 | 1 | 233 | 231 | 431 | 385 | 804 | 651 |

## The conditions

| | |
|---|---|
| Date | 2026-12-29 |
| Gateway | 9.50.0 |
| Client of λORM | `data-gateway-client` 0.11.0 with the changes of the branch (before: 0.11.0) |
| Provider of JPA of λORM | `data-gateway-jpa-3.2` 0.4.0 with the changes of the branch (before: 0.4.0) |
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

- **How the code that is not published was measured**: with the image of the gateway built from the branch, and its jars in place of the published ones.
  [With a network](#with-a-network) and [Before and now](#before-and-now) are of another day, 2026-12-28, with an earlier build of the gateway: their numbers are not the ones of the results.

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

What is left for the client of Java and its provider of JPA, on 2026-12-29. The analysis of each `M` is in
[JAVA_IMPROVENTS.md](../../../docs/JAVA_IMPROVENTS.md), in Spanish.

### Publish

What is done is only in the branches: `feature/clients-performance` of data-gateway and `feature/java-performance` of lambdaorm-rust. The published versions do not have it.

| | What is left |
|---|---|
| **P1** | Done: the references without a read (`getReference`, M9) and the threads of the scripts (M11) are in a commit of their branches |
| **P2** | Publish in order: λORM, the gateway, and then the client and the provider, with their new versions |
| **P3** | Take `@JsonDeserialize(using = LocalDateDeserializer.class)` out of `Rows.java`, `TopOrder.java` and `LineDetail.java` of this test: the new client does not need it, and it is slower |
| **P4** | Run this test and [java-writes](../java-writes/README.md) again with the published versions |

### Bugs

None known in the common client. In the provider of JPA, 144 of the 2 130 tests of its TCK fail. The whole list is in `packages/client-java/jpa/tck/TCK_STATUS.md` of
data-gateway. Some 16 fail because the gateway does not run the SQL of a client, on purpose; others need [a part that was left out](#parts-of-jpa-left-out). These look like
errors, or parts not noted before. The number is how many tests fail with that message:

| | What fails | Tests |
|---|---|--:|
| **B0** | **The gateway ran out of threads with many writes**: `failed to spawn thread: Resource temporarily unavailable`. λORM made a thread for the `timeout` of each script, that lived until the end of that time, and each commit of JPA is a script. **Corrected in the branch** of lambdaorm-rust (M11), not published | 0: found in `write.threads.32` |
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

The times are of 2026-12-28 and 2026-12-29, in milliseconds.

| | What to do | Now | How it is known |
|---|---|---|---|
| **O1** | `merge` reads the entities one by one (M10). To read them together, the read has to wait until somebody uses the result | `write.merge.1k`: 1 004 requests, 135 ms; Hibernate, 55. With 1 ms of network, 1 324 and 2 232 | Measured |
| **O2** | Find out why `write.update.1k` takes longer with JPA than with Hibernate | 56 against 33; the client, 22 | Measured. The cause is not known |
| **O3** | Real `LAZY` in the relations to one, with the same proxies as `getReference`. Today they are read by batches | It avoids reads that nobody asked for | Read in the code |
| **O4** | `read.columns.100k` with JPA: the projections with `NEW` | 32.8 against 35.5 of Hibernate; the client, 28.4. In the earlier run of the day it was 64 against 36 | Measured. What made it faster is not known: the gateway sends the rows while they arrive from the database since then. See if it stays so |
| **O5** | Less memory in `getResultStream` (M1) | 1.9 GB in `read.stream.1m`, and 1.5 in the earlier run of the day; it was 3.2 before the changes, and the aim is 1 | Measured |
| **O6** | One caller alone: each call goes through the gateway | 1 856 calls per second against 4 148 of Hibernate. From 32 callers on, λORM answers more | Measured. A part is the price of having a gateway |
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
