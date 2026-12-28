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

## Results

Run of 2026-12-28. Times in **milliseconds, the median: less is better**. `Client / Hibernate` is how many times the time of
Hibernate: `2.0×` is the double.

| Query | What it reads | Client | JPA provider | Hibernate | Client / Hibernate | JPA / Hibernate |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| **Reads** |  |  |  |  |  |  |
| `read.find` | 500 orders, one call each, by their key | 115 | 126 | 10.9 | 10.6× | 11.6× |
| `read.rows.1k` | 1 000 lines with their 16 columns | 8.6 | 15.7 | 3.3 | 2.6× | 4.8× |
| `read.rows.10k` | 10 000 lines with their 16 columns | 79.2 | 131 | 31.7 | 2.5× | 4.1× |
| **Heavy queries** |  |  |  |  |  |  |
| `read.rows.100k` | 100 000 lines with their 16 columns | 718 | 1 592 | 498 | 1.4× | 3.2× |
| `read.columns.100k` | 100 000 lines with 3 columns | 117 | 143 | 30.3 | 3.9× | 4.7× |
| `read.stream.1m` | 1 000 000 lines with their 16 columns, by batches | 3 671 | 12 886 | 3 271 | 1.1× | 3.9× |
| **Groups** |  |  |  |  |  |  |
| `group.pricing` | Q1 of TPC-H: 10 totals of 5 900 000 lines, in 4 groups | 1 291 | 1 322 | 1 288 | 1.0× | 1.0× |
| `group.join` | the sales of a year by the nation of the supplier: 5 tables, 5 groups | 2 244 | 2 246 | 2 230 | 1.0× | 1.0× |
| `group.many` | the totals of the customers with 10 orders or more: some 77 000 groups | 487 | 522 | 433 | 1.1× | 1.2× |
| **Joins** |  |  |  |  |  |  |
| `join.detail` | 20 000 lines with columns of 6 tables, in flat rows | 138 | 140 | 77.5 | 1.8× | 1.8× |
| `join.filter` | the lines of a month, a segment and a brand: the filters are of other tables | 76.8 | 76.9 | 63.3 | 1.2× | 1.2× |
| `join.top` | Q3 of TPC-H: the 10 orders not sent yet with the highest revenue | 200 | 211 | 201 | 1.0× | 1.0× |
| **Includes** |  |  |  |  |  |  |
| `include.one` | 10 000 orders with their customer | 76.3 | 129 | 37.2 | 2.1× | 3.5× |
| `include.many` | 10 000 orders with their 40 000 lines | 386 | 622 | 218 | 1.8× | 2.8× |
| `include.lazy` | 500 orders, and the lines of each when they are used (LAZY) | 20.7 | 49.9 | 18.9 | 1.1× | 2.6× |
| `include.lazy.batch` | the same, and Hibernate with default_batch_fetch_size = 50 | 19.6 | 51.1 | 8.7 | 2.3× | 5.9× |
| **Includes of many levels** |  |  |  |  |  |  |
| `deep.chain` | 10 000 lines with their order, customer, part and supplier, up to the regions: 4 levels to one | 253 | 353 | 94.6 | 2.7× | 3.7× |
| `deep.tree.100` | 100 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 13 000 objects | 72.7 | 118 | 40.4 | 1.8× | 2.9× |
| `deep.tree.1k` | 1 000 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 130 000 objects | 620 | 1 337 | 379 | 1.6× | 3.5× |
| `deep.five` | 20 suppliers with their 12 000 lines, the part, the order, its customer, nation and region: 5 levels | 264 | 420 | 156 | 1.7× | 2.7× |

### Concurrency

A mix of 5 small queries (below) from several threads. **Calls per second: more is better.**

| Threads | Client | JPA provider | Hibernate | Client: p50 / p95 | JPA: p50 / p95 | Hibernate: p50 / p95 |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 1 071 | 800 | 4 322 | 0.6 / 2.9 ms | 0.7 / 4.1 ms | 0.1 / 1.0 ms |
| 8 | 4 212 | 2 066 | 10 487 | 0.9 / 5.4 ms | 1.3 / 11.1 ms | 0.2 / 2.3 ms |
| 32 | 3 598 | 1 796 | 8 668 | 5.4 / 41.3 ms | 11.1 / 58.5 ms | 1.3 / 9.6 ms |
| 128 | 3 547 | 1 854 | 8 528 | 25.8 / 83.9 ms | 79.6 / 164.8 ms | 1.8 / 76.2 ms |

No call failed, and none gave another result under the load.

### What they say

- **Hibernate is the fastest in almost all**: it has no gateway in the middle, and it turns the rows of PostgreSQL into
  objects in the same process. With λORM each row also goes by HTTP as JSON.
- **When the database does the work, the three are the same.** The groups and `join.top` are between 1.0 and 1.2 times:
  what the gateway adds does not matter there.
- **The common client takes from 1.4 to 2.7 times as long as Hibernate in the includes and in the reads of 10 000 and
  100 000 complete rows**, except in `include.lazy` (1.1). By batches (`read.stream.1m`), 1.1 times, with 344 MB of memory.
- **The largest difference is in the small calls**: a read by its key takes 0.23 ms with the client and 0.02 ms with
  Hibernate, 11 times. It is the cost of a request, and 500 of them pay it 500 times: one query that brings the 500 rows
  pays it once.
- **JPA costs up to 2.6 times the time of the client** when it reads entities: 2.2 times in `read.rows.100k` and in
  `deep.tree.1k`, and 2.4 to 2.6 in `include.lazy`, where it makes 12 requests and the client one. With `SELECT NEW`, in the
  joins and in the groups, it is 1.2 times at most.
- **`read.stream.1m` with JPA is not a stream**: the provider receives the whole answer before the first row. It takes 3.5
  times as long as the client, with 3.2 GB of memory.
- **N+1:** by default Hibernate sends 504 statements in `include.lazy`, and even so it takes the same as the client,
  because here a statement takes 0.02 ms. With a network between the program and the database each one would wait for it.
  This test does not measure that.
- **Concurrency:** Hibernate answers 2.4 to 2.5 times the calls of the client from 8 threads on, and 4 times with one. From 8
  threads on **the limit is the program**, that uses its 2 CPUs in the three variants, and not the gateway, that uses 1.7 of
  its 4 at most. So this measures how much CPU of the application each way needs, and not how much the gateway holds: that is
  in [concurrency](../../concurrency/README.md).

### Trips, CPU and memory

Of one execution. The trips are the requests to the gateway, or the statements that Hibernate sends to the database. The CPU
adds the one of the program, the gateway and the database. `MB` is the highest memory of the program, that depends on when the
JVM collects.

| Query | client: trips | JPA: trips | Hibernate: trips | client: CPU (ms) | JPA: CPU (ms) | Hibernate: CPU (ms) | client: MB | JPA: MB | Hibernate: MB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 500 | 500 | 500 | 259 | 293 | 13,9 | 151 | 166 | 250 |
| `read.rows.1k` | 1 | 1 | 1 | 14,7 | 21,6 | 5,2 | 312 | 410 | 383 |
| `read.rows.10k` | 1 | 1 | 1 | 91,7 | 163 | 40,6 | 433 | 940 | 803 |
| `read.rows.100k` | 1 | 1 | 1 | 920 | 2 003 | 735 | 2 556 | 2 181 | 2 358 |
| `read.columns.100k` | 1 | 1 | 1 | 158 | 191 | 48,0 | 605 | 502 | 523 |
| `read.stream.1m` | 1 | 1 | 1 | 7 891 | 17 868 | 3 676 | 344 | 3 245 | 404 |
| `group.pricing` | 1 | 1 | 1 | 3 948 | 4 032 | 3 901 | 91 | 120 | 218 |
| `group.join` | 1 | 1 | 1 | 2 330 | 2 295 | 2 279 | 90 | 118 | 218 |
| `group.many` | 1 | 1 | 1 | 1 098 | 1 120 | 1 032 | 352 | 316 | 224 |
| `join.detail` | 1 | 1 | 1 | 316 | 321 | 223 | 510 | 395 | 325 |
| `join.filter` | 1 | 1 | 1 | 221 | 225 | 192 | 122 | 130 | 229 |
| `join.top` | 1 | 1 | 1 | 570 | 576 | 576 | 93 | 118 | 221 |
| `include.one` | 1 | 1 | 1 | 104 | 185 | 78,9 | 296 | 1 149 | 605 |
| `include.many` | 1 | 1 | 1 | 525 | 823 | 416 | 1 502 | 2 001 | 1 550 |
| `include.lazy` | 1 | 12 | 504 | 27,6 | 70,9 | 23,8 | 352 | 425 | 292 |
| `include.lazy.batch` | 1 | 12 | 12 | 24,4 | 68,1 | 20,3 | 249 | 523 | 435 |
| `deep.chain` | 1 | 1 | 1 | 379 | 462 | 219 | 814 | 1 402 | 755 |
| `deep.tree.100` | 1 | 2 | 2 | 94,0 | 155 | 56,2 | 611 | 975 | 391 |
| `deep.tree.1k` | 1 | 8 | 2 | 909 | 2 066 | 750 | 1 667 | 1 766 | 1 851 |
| `deep.five` | 1 | 1 | 1 | 360 | 536 | 355 | 918 | 1 397 | 755 |

| Threads | Variant | p99 (ms) | Program cores (of 2) | Gateway cores (of 4) | Database cores (of 4) | CPU of a call (ms) |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| 1 | client | 3,5 | 0,5 | 0,4 | 0,3 | 1,23 |
| 1 | JPA provider | 5,2 | 0,6 | 0,3 | 0,3 | 1,60 |
| 1 | Hibernate | 1,3 | 0,4 | 0,0 | 0,6 | 0,25 |
| 8 | client | 16,5 | 2,0 | 1,7 | 1,0 | 1,29 |
| 8 | JPA provider | 40,3 | 2,0 | 0,8 | 0,6 | 1,85 |
| 8 | Hibernate | 3,6 | 2,0 | 0,0 | 2,2 | 0,47 |
| 32 | client | 49,8 | 2,0 | 1,5 | 0,9 | 1,38 |
| 32 | JPA provider | 69,9 | 2,0 | 0,7 | 0,5 | 2,01 |
| 32 | Hibernate | 50,9 | 2,0 | 0,0 | 1,8 | 0,51 |
| 128 | client | 105,2 | 2,0 | 1,5 | 0,9 | 1,40 |
| 128 | JPA provider | 210,0 | 2,0 | 0,8 | 0,6 | 1,97 |
| 128 | Hibernate | 103,6 | 2,0 | 0,0 | 1,6 | 0,52 |

## The conditions

| | |
|---|---|
| Date | 2026-12-28 |
| Gateway | `flaviorita/data-gateway:9.44.0` |
| Client of λORM | `data-gateway-client` 0.11.0 |
| Provider of JPA of λORM | `data-gateway-jpa-3.2` 0.4.0 |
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
- **All in one machine**: the network has almost no latency. The gateway and the database are in their containers.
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

**How much they vary:** another complete run of the same day, while the machine was also compiling, gave times up to 2 times
higher (2.3 in `read.stream.1m` and 2.6 in the p50 of 8 threads, both with JPA). The order of the variants only changed where
they are close: in the groups, `join.filter`, `join.top`, `include.lazy`, and between `client` and `jpa` in `read.find`.
Differences under 20 % say nothing.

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
