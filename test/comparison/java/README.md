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

Measures of 2026-12-28, of **code that is not published yet**: the branches `feature/java-performance` of
[data-gateway](https://github.com/lambda-orm/data-gateway) and lambdaorm-rust. With the published versions `./start` gives the times of
[Before and now](#before-and-now), not these.

Times in **milliseconds, the median: less is better**. `Client / Hibernate` is how many times the time of Hibernate: `2.0×` is the
double, `0.5×` the half.

| Query | What it reads | Client | JPA provider | Hibernate | Client / Hibernate | JPA / Hibernate |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| **Reads** |  |  |  |  |  |  |
| `read.find` | 500 orders, one call each, by their key | 47.9 | 42.7 | 10.6 | 4.5× | 4.0× |
| `read.rows.1k` | 1 000 lines with their 16 columns | 4.4 | 4.0 | 4.1 | 1.1× | 1.0× |
| `read.rows.10k` | 10 000 lines with their 16 columns | 30.6 | 28.4 | 30.4 | 1.0× | 0.9× |
| **Heavy queries** |  |  |  |  |  |  |
| `read.rows.100k` | 100 000 lines with their 16 columns | 301 | 340 | 478 | 0.6× | 0.7× |
| `read.columns.100k` | 100 000 lines with 3 columns | 39.1 | 58.0 | 33.3 | 1.2× | 1.7× |
| `read.stream.1m` | 1 000 000 lines with their 16 columns, by batches | 2 302 | 2 091 | 3 322 | 0.7× | 0.6× |
| **Groups** |  |  |  |  |  |  |
| `group.pricing` | Q1 of TPC-H: 10 totals of 5 900 000 lines, in 4 groups | 1 436 | 1 519 | 1 569 | 0.9× | 1.0× |
| `group.join` | the sales of a year by the nation of the supplier: 5 tables, 5 groups | 2 485 | 2 511 | 2 774 | 0.9× | 0.9× |
| `group.many` | the totals of the customers with 10 orders or more: some 77 000 groups | 431 | 446 | 422 | 1.0× | 1.1× |
| **Joins** |  |  |  |  |  |  |
| `join.detail` | 20 000 lines with columns of 6 tables, in flat rows | 89.4 | 87.9 | 76.6 | 1.2× | 1.1× |
| `join.filter` | the lines of a month, a segment and a brand: the filters are of other tables | 72.2 | 67.4 | 62.1 | 1.2× | 1.1× |
| `join.top` | Q3 of TPC-H: the 10 orders not sent yet with the highest revenue | 198 | 202 | 200 | 1.0× | 1.0× |
| **Includes** |  |  |  |  |  |  |
| `include.one` | 10 000 orders with their customer | 35.6 | 33.5 | 37.5 | 0.9× | 0.9× |
| `include.many` | 10 000 orders with their 40 000 lines | 142 | 124 | 248 | 0.6× | 0.5× |
| `include.lazy` | 500 orders, and the lines of each when they are used (LAZY) | 9.6 | 10.9 | 18.2 | 0.5× | 0.6× |
| `include.lazy.batch` | the same, and Hibernate with default_batch_fetch_size = 50 | 9.0 | 12.1 | 11.5 | 0.8× | 1.1× |
| **Includes of many levels** |  |  |  |  |  |  |
| `deep.chain` | 10 000 lines with their order, customer, part and supplier, up to the regions: 4 levels to one | 105 | 82.0 | 109 | 1.0× | 0.8× |
| `deep.tree.100` | 100 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 13 000 objects | 36.7 | 36.4 | 42.7 | 0.9× | 0.9× |
| `deep.tree.1k` | 1 000 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 130 000 objects | 285 | 359 | 428 | 0.7× | 0.8× |
| `deep.five` | 20 suppliers with their 12 000 lines, the part, the order, its customer, nation and region: 5 levels | 120 | 112 | 135 | 0.9× | 0.8× |

### Concurrency

A mix of 5 small queries (below) from several threads. **Calls per second: more is better.**

| Threads | Client | JPA provider | Hibernate | Client: p50 / p95 | JPA: p50 / p95 | Hibernate: p50 / p95 |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 1 599 | 1 682 | 3 175 | 0.3 / 2.1 ms | 0.3 / 1.9 ms | 0.1 / 1.4 ms |
| 8 | 9 442 | 9 269 | 10 134 | 0.4 / 3.0 ms | 0.4 / 2.9 ms | 0.2 / 2.3 ms |
| 32 | 11 061 | 10 987 | 8 476 | 2.3 / 5.9 ms | 2.4 / 5.9 ms | 1.3 / 9.9 ms |
| 128 | 10 894 | 9 904 | 8 101 | 11.2 / 15.4 ms | 11.3 / 17.0 ms | 1.8 / 78.6 ms |

No call failed, and none gave another result under the load.

### What they say

- **The includes are as fast as with Hibernate, or faster, with one request.** The client takes from 0.5 to 1.0 times, and JPA from 0.5 to
  1.1. Reading 10 000 orders with their lines takes half the time.
- **The large reads of complete rows are faster too**: 0.6 and 0.7 times in 100 000 rows, and 0.7 and 0.6 in the million by batches. The
  rows come in binary, and the program reads them while they arrive.
- **JPA costs about the same as the client**, except in `deep.tree.1k` and `read.columns.100k`, where it takes 1.3 and 1.5 times as long.
- **Hibernate is faster in the small reads one after another**: a read by its key takes some 0.09 ms with λORM and 0.02 ms with
  Hibernate, that has no gateway in the middle. One query that brings the 500 rows pays the request once.
- **Hibernate is faster too with few columns** (1.2 times the client, 1.7 JPA) and by a little in `join.detail` and `join.filter`.
- **When the database does the work, the three are the same**: the groups and `join.top`.
- **Concurrency:** with one thread Hibernate answers the double, with 8 they are equal, and from 32 on λORM answers more calls (1.3
  times in both, 1.2 with JPA in 128) with a lower p95, because the program needs less CPU for each one.
- **N+1:** by default Hibernate sends 504 statements in `include.lazy`; λORM sends one request with the client and 3 with JPA. Here a
  statement takes 0.02 ms. With a network between the program and the database each one would wait for it. See [with a network](#with-a-network).
- **JPA by batches takes 1.6 GB** in `read.stream.1m`, more than the client and Hibernate (some 440 MB).

### With a network

In the other tables the network has almost no latency. Here each round trip takes 1 or 5 ms more (`--latency`). *To the program*: the program is far, and the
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

The complete run of the published versions (gateway 9.44.0, client 0.11.0, provider 0.4.0) against the code measured above. Milliseconds,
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

Of one execution. The trips are the requests to the gateway, or the statements that Hibernate sends to the database. **The CPU is only the
one of the program**: these measures did not take the one of the gateway and the database, that λORM also uses. `MB` is the highest
memory of the program, that depends on when the JVM collects.

| Query | client: trips | JPA: trips | Hibernate: trips | client: CPU (ms) | JPA: CPU (ms) | Hibernate: CPU (ms) | client: MB | JPA: MB | Hibernate: MB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 500 | 500 | 500 | 43.2 | 38.8 | 5.3 | 124 | 157 | 268 |
| `read.rows.1k` | 1 | 1 | 1 | 4.2 | 4.5 | 7.9 | 201 | 229 | 426 |
| `read.rows.10k` | 1 | 1 | 1 | 22.2 | 21.0 | 30.4 | 364 | 442 | 544 |
| `read.rows.100k` | 1 | 1 | 1 | 217 | 406 | 587 | 1 144 | 1 918 | 2 436 |
| `read.columns.100k` | 1 | 1 | 1 | 13.7 | 31.7 | 17.5 | 177 | 378 | 713 |
| `read.stream.1m` | 1 | 1 | 1 | 2 322 | 2 125 | 2 718 | 444 | 1 590 | 437 |
| `group.pricing` | 1 | 1 | 1 | 3.5 | 5.0 | 8.1 | 74 | 105 | 230 |
| `group.join` | 1 | 1 | 1 | 4.5 | 6.1 | 10.8 | 72 | 104 | 222 |
| `group.many` | 1 | 1 | 1 | 10.1 | 27.9 | 30.0 | 105 | 140 | 312 |
| `join.detail` | 1 | 1 | 1 | 19.8 | 15.5 | 23.8 | 251 | 190 | 300 |
| `join.filter` | 1 | 1 | 1 | 4.2 | 4.8 | 6.2 | 105 | 117 | 224 |
| `join.top` | 1 | 1 | 1 | 3.2 | 2.7 | 6.3 | 73 | 105 | 229 |
| `include.one` | 1 | 1 | 1 | 17.2 | 20.2 | 26.2 | 291 | 1 031 | 591 |
| `include.many` | 1 | 1 | 1 | 98.6 | 86.7 | 287 | 785 | 1 555 | 2 040 |
| `include.lazy` | 1 | 3 | 504 | 8.4 | 11.5 | 12.1 | 220 | 221 | 289 |
| `include.lazy.batch` | 1 | 3 | 12 | 6.7 | 14.4 | 14.7 | 259 | 220 | 440 |
| `deep.chain` | 1 | 1 | 1 | 77.0 | 45.0 | 82.8 | 516 | 1 539 | 696 |
| `deep.tree.100` | 1 | 1 | 2 | 18.9 | 16.4 | 28.8 | 181 | 235 | 473 |
| `deep.tree.1k` | 1 | 1 | 2 | 152 | 322 | 398 | 1 011 | 1 965 | 1 318 |
| `deep.five` | 1 | 1 | 1 | 59.5 | 44.0 | 93.5 | 544 | 849 | 967 |

## The conditions

| | |
|---|---|
| Date | 2026-12-28 |
| Gateway | 9.49.0 with the changes of the branch, and λORM 0.3.8 with its own (before: `flaviorita/data-gateway:9.44.0`) |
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

- **How the code that is not published was measured**: the same program, containers, limits and warm-up, one query at a time, with
  the image of the gateway built from the branch and its jars in place of the published ones. The queries went in four groups, and the
  three variants of each query always together. The last fix of the provider, in the updates, came after most of them.

**How much they vary:** repeating some queries later the same day gave up to 1.25 times the time in the three variants, and once 1.7 times in
`read.find` with JPA. So compare the variants of one query, and not a time with the one of another day. Differences under 20 % say
nothing: that is the case of `read.rows.1k`, `read.rows.10k`, `include.one`, `include.lazy.batch`,
`deep.tree.100`, `deep.five`, `join.filter` and `join.top`.

## Run it

```sh
./start --wait                          # everything, about 20 minutes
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

They are in [common/queries/comparison.json](../../common/queries/comparison.json). `Hibernate` is only where it needs
another JPQL than the provider of λORM. The program is in [app](app/src/main/java/app).

### read.find

500 orders, one call each, by their key.

```text
λORM       Orders.filter(p => p.orderKey == key)
JPQL       em.find(Order.class, key)
```

### read.rows.1k

1 000 lines with their 16 columns.

```text
λORM       LineItems.sort(p => [p.orderKey, p.lineNumber]).page(1, 1000)
JPQL       SELECT l FROM LineItems l ORDER BY l.orderKey, l.lineNumber
```

### read.rows.10k

10 000 lines with their 16 columns.

```text
λORM       LineItems.sort(p => [p.orderKey, p.lineNumber]).page(1, 10000)
JPQL       SELECT l FROM LineItems l ORDER BY l.orderKey, l.lineNumber
```

### read.rows.100k

100 000 lines with their 16 columns.

```text
λORM       LineItems.sort(p => [p.orderKey, p.lineNumber]).page(1, 100000)
JPQL       SELECT l FROM LineItems l ORDER BY l.orderKey, l.lineNumber
```

### read.columns.100k

100 000 lines with 3 columns.

```text
λORM       LineItems.map(p => [p.orderKey, p.lineNumber, p.extendedPrice]).sort(p => [p.orderKey, p.lineNumber]).page(1, 100000)
JPQL       SELECT NEW app.LinePrice(l.orderKey, l.lineNumber, l.extendedPrice) FROM LineItems l ORDER BY l.orderKey, l.lineNumber
```

### read.stream.1m

1 000 000 lines with their 16 columns, by batches.

```text
λORM       LineItems.sort(p => [p.orderKey, p.lineNumber]).page(1, 1000000)
JPQL       SELECT l FROM LineItems l ORDER BY l.orderKey, l.lineNumber
```

### group.pricing

Q1 of TPC-H: 10 totals of 5 900 000 lines, in 4 groups.

```text
λORM       LineItems.filter(p => p.shipDate <= until).map(p => ({ returnFlag: p.returnFlag, lineStatus: p.lineStatus, sumQty: sum(p.quantity), sumBase: sum(p.extendedPrice), sumDisc: sum(p.extendedPrice * (1 - p.discount)), sumCharge: sum(p.extendedPrice * (1 - p.discount) * (1 + p.tax)), avgQty: avg(p.quantity), avgPrice: avg(p.extendedPrice), avgDisc: avg(p.discount), orders: count(1) })).sort(p => [p.returnFlag, p.lineStatus])
JPQL       SELECT NEW app.Pricing(l.returnFlag, l.lineStatus, SUM(l.quantity), SUM(l.extendedPrice), SUM(l.extendedPrice * (1 - l.discount)), SUM(l.extendedPrice * (1 - l.discount) * (1 + l.tax)), AVG(l.quantity), AVG(l.extendedPrice), AVG(l.discount), COUNT(l.orderKey)) FROM LineItems l WHERE l.shipDate <= :until GROUP BY l.returnFlag, l.lineStatus ORDER BY l.returnFlag, l.lineStatus
```

### group.join

The sales of a year by the nation of the supplier: 5 tables, 5 groups.

```text
λORM       LineItems.filter(p => p.order.orderDate >= from && p.order.orderDate < until && p.supplier.nation.region.name == region).map(p => ({ name: p.supplier.nation.name, lines: count(1), total: sum(p.extendedPrice * (1 - p.discount)) })).sort(p => p.name)
JPQL       SELECT NEW app.NationTotal(n.name, COUNT(l.orderKey), SUM(l.extendedPrice * (1 - l.discount))) FROM LineItems l JOIN l.order o JOIN l.supplier s JOIN s.nation n JOIN n.region r WHERE o.orderDate >= :from AND o.orderDate < :until AND r.name = :region GROUP BY n.name ORDER BY n.name
```

### group.many

The totals of the customers with 10 orders or more: some 77 000 groups.

```text
λORM       Orders.having(p => count(1) >= least).map(p => ({ custKey: p.custKey, orders: count(1), total: sum(p.totalPrice) }))
JPQL       SELECT NEW app.CustomerTotal(o.customer.custKey, COUNT(o.orderKey), SUM(o.totalPrice)) FROM Orders o GROUP BY o.customer.custKey HAVING COUNT(o.orderKey) >= :least
```

### join.detail

20 000 lines with columns of 6 tables, in flat rows.

```text
λORM       LineItems.filter(p => p.orderKey <= last).map(p => ({ orderKey: p.orderKey, lineNumber: p.lineNumber, orderDate: p.order.orderDate, customer: p.order.customer.name, nation: p.order.customer.nation.name, part: p.part.name, supplier: p.supplier.name, extendedPrice: p.extendedPrice }))
JPQL       SELECT NEW app.LineDetail(l.orderKey, l.lineNumber, o.orderDate, c.name, n.name, p.name, s.name, l.extendedPrice) FROM LineItems l JOIN l.order o JOIN o.customer c JOIN c.nation n JOIN l.part p JOIN l.supplier s WHERE l.orderKey <= :last
```

### join.filter

The lines of a month, a segment and a brand: the filters are of other tables.

```text
λORM       LineItems.filter(p => p.order.orderDate >= from && p.order.orderDate < until && p.order.customer.mktSegment == segment && p.part.brand == brand).map(p => ({ orderKey: p.orderKey, lineNumber: p.lineNumber, orderDate: p.order.orderDate, customer: p.order.customer.name, nation: p.order.customer.nation.name, part: p.part.name, supplier: p.supplier.name, extendedPrice: p.extendedPrice }))
JPQL       SELECT NEW app.LineDetail(l.orderKey, l.lineNumber, o.orderDate, c.name, n.name, p.name, s.name, l.extendedPrice) FROM LineItems l JOIN l.order o JOIN o.customer c JOIN c.nation n JOIN l.part p JOIN l.supplier s WHERE o.orderDate >= :from AND o.orderDate < :until AND c.mktSegment = :segment AND p.brand = :brand
```

### join.top

Q3 of TPC-H: the 10 orders not sent yet with the highest revenue.

```text
λORM       LineItems.filter(p => p.order.customer.mktSegment == segment && p.order.orderDate < day && p.shipDate > day).map(p => ({ orderKey: p.orderKey, orderDate: p.order.orderDate, shipPriority: p.order.shipPriority, revenue: sum(p.extendedPrice * (1 - p.discount)) })).sort(p => [desc(p.revenue), p.orderDate]).page(1, 10)
JPQL       SELECT NEW app.TopOrder(l.orderKey, o.orderDate, o.shipPriority, SUM(l.extendedPrice * (1 - l.discount))) FROM LineItems l JOIN l.order o JOIN o.customer c WHERE c.mktSegment = :segment AND o.orderDate < :day AND l.shipDate > :day GROUP BY l.orderKey, o.orderDate, o.shipPriority ORDER BY SUM(l.extendedPrice * (1 - l.discount)) DESC, o.orderDate
```

### include.one

10 000 orders with their customer.

```text
λORM       Orders.filter(p => p.orderKey <= last).include(p => p.customer)
JPQL       SELECT o FROM Orders o JOIN FETCH o.customer WHERE o.orderKey <= :last
```

### include.many

10 000 orders with their 40 000 lines.

```text
λORM       Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
JPQL       SELECT DISTINCT o FROM Orders o JOIN FETCH o.lineItems WHERE o.orderKey <= :last
Hibernate  SELECT o FROM Orders o JOIN FETCH o.lineItems WHERE o.orderKey <= :last
```

### include.lazy

500 orders, and the lines of each when they are used (LAZY).

```text
λORM       Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
JPQL       SELECT o FROM Orders o WHERE o.orderKey <= :last
```

### include.lazy.batch

The same, and Hibernate with default_batch_fetch_size = 50.

```text
λORM       Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
JPQL       SELECT o FROM Orders o WHERE o.orderKey <= :last
```

### deep.chain

10 000 lines with their order, customer, part and supplier, up to the regions: 4 levels to one.

```text
λORM       LineItems.filter(p => p.orderKey <= last).include(p => [p.order.include(o => o.customer.include(c => c.nation.include(n => n.region))), p.part, p.supplier.include(s => s.nation.include(n => n.region))])
JPQL       SELECT l FROM LineItems l JOIN FETCH l.order o JOIN FETCH o.customer c JOIN FETCH c.nation n JOIN FETCH n.region JOIN FETCH l.part JOIN FETCH l.supplier s JOIN FETCH s.nation m JOIN FETCH m.region WHERE l.orderKey <= :last
```

### deep.tree.100

100 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 13 000 objects.

```text
λORM       Customers.filter(p => p.custKey <= last).include(p => [p.nation.include(n => n.region), p.orders.include(o => o.lineItems.include(l => [l.part, l.supplier]))])
JPQL       SELECT DISTINCT c FROM Customers c JOIN FETCH c.nation n JOIN FETCH n.region LEFT JOIN FETCH c.orders o LEFT JOIN FETCH o.lineItems l LEFT JOIN FETCH l.part LEFT JOIN FETCH l.supplier WHERE c.custKey <= :last
Hibernate  SELECT c FROM Customers c JOIN FETCH c.nation n JOIN FETCH n.region LEFT JOIN FETCH c.orders WHERE c.custKey <= :last
Hibernate  SELECT o FROM Orders o LEFT JOIN FETCH o.lineItems l LEFT JOIN FETCH l.part LEFT JOIN FETCH l.supplier WHERE o.customer.custKey <= :last
```

### deep.tree.1k

1 000 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 130 000 objects.

```text
λORM       Customers.filter(p => p.custKey <= last).include(p => [p.nation.include(n => n.region), p.orders.include(o => o.lineItems.include(l => [l.part, l.supplier]))])
JPQL       SELECT DISTINCT c FROM Customers c JOIN FETCH c.nation n JOIN FETCH n.region LEFT JOIN FETCH c.orders o LEFT JOIN FETCH o.lineItems l LEFT JOIN FETCH l.part LEFT JOIN FETCH l.supplier WHERE c.custKey <= :last
Hibernate  SELECT c FROM Customers c JOIN FETCH c.nation n JOIN FETCH n.region LEFT JOIN FETCH c.orders WHERE c.custKey <= :last
Hibernate  SELECT o FROM Orders o LEFT JOIN FETCH o.lineItems l LEFT JOIN FETCH l.part LEFT JOIN FETCH l.supplier WHERE o.customer.custKey <= :last
```

### deep.five

20 suppliers with their 12 000 lines, the part, the order, its customer, nation and region: 5 levels.

```text
λORM       Suppliers.filter(p => p.suppKey <= last).include(p => p.lineItems.include(l => [l.part, l.order.include(o => o.customer.include(c => c.nation.include(n => n.region)))]))
JPQL       SELECT DISTINCT s FROM Suppliers s JOIN FETCH s.lineItems l JOIN FETCH l.part JOIN FETCH l.order o JOIN FETCH o.customer c JOIN FETCH c.nation n JOIN FETCH n.region WHERE s.suppKey <= :last
Hibernate  SELECT s FROM Suppliers s JOIN FETCH s.lineItems l JOIN FETCH l.part JOIN FETCH l.order o JOIN FETCH o.customer c JOIN FETCH c.nation n JOIN FETCH n.region WHERE s.suppKey <= :last
```

### The mix of concurrency

The five in equal parts, over 400 orders and 400 customers:

1. Order with its customer and lines: `Orders.filter(p => p.orderKey == key).include(p => [p.customer, p.lineItems])`
2. Last 20 orders of a customer: `Orders.filter(p => p.custKey == key).sort(p => [desc(p.orderDate), p.orderKey]).page(1, 20)`
3. Totals of a customer by state: `Orders.filter(p => p.custKey == key).map(p => ({ status: p.orderStatus, orders: count(1), total: sum(p.totalPrice) }))`
4. Lines of an order with the name of their part: `LineItems.filter(p => p.orderKey == key).map(p => ({ lineNumber: p.lineNumber, part: p.part.name, quantity: p.quantity, extendedPrice: p.extendedPrice }))`
5. The whole tree of a customer, 4 levels: `Customers.filter(p => p.custKey == key).include(p => [p.nation.include(n => n.region), p.orders.include(o => o.lineItems.include(l => [l.part, l.supplier]))])`
