# Test: λORM with its client of Node.js, Prisma and TypeORM

## Goal

Compares ways to read the same PostgreSQL from **Node.js**, with the same queries, the same data and the same CPU and memory for the
program:

| Variant | What it is | The way of a query |
|---|---|---|
| `client` | λORM with its client (`@lambdaorm/data-gateway-client-node`): queries of λORM, read into plain objects | program → HTTP → gateway → PostgreSQL |
| `prisma` | Prisma, with its adapter of `pg` | program → PostgreSQL |
| `typeorm` | TypeORM, on `pg` | program → PostgreSQL |

[The queries](#the-queries) are the same in all the languages, so the results can also be compared
[between languages](../README.md).

## Results

Run of 2026-12-31, from 18:24 to 18:42, with the machine free and **everything published**: the gateway 9.52.1 and the client 0.17.0, that reads the rows in binary.

Against the run of that morning with the client 0.16.0, that read JSON, λORM takes 0.7 times as long in the includes and 0.75 in the heavy queries, and
answers 1.15 times as many calls with 32 callers. Prisma and TypeORM gave the same in both (3 % slower in this one).

Times in **milliseconds, the median: less is better**. `λORM / Prisma` is how many
times the time of Prisma: `2.0×` is the double, `0.5×` the half.

### By type of query

The geometric mean of the queries of each type, and between brackets the lowest and the highest.

| Type of query | What it is | λORM / Prisma | λORM / TypeORM |
| --- | --- | ---: | ---: |
| [Reads](#reads) | one call for each row, or a few rows | **0.8×** (0.4 to 1.2) | **0.8×** (0.4 to 1.4) |
| [Heavy queries](#heavy-queries) | 100 000 rows, and 1 000 000 by batches | **0.4×** (0.4 to 0.4) | **0.4×** (0.4 to 0.5) |
| [Groups](#groups) | totals: the database does the work | **1.0×** (0.9 to 1.0) | **1.0×** (1.0 to 1.0) |
| [Joins](#joins) | flat rows with columns of several tables | **0.9×** (0.7 to 1.1) | **1.1×** (1.0 to 1.1) |
| [Includes](#includes) | entities with one relation | **0.3×** (0.1 to 0.7) | **0.4×** (0.1 to 0.8) |
| [Includes of many levels](#includes-of-many-levels) | entities with relations of 4 and 5 levels | **0.6×** (0.5 to 0.7) | **0.5×** (0.4 to 0.6) |

In [concurrency](#concurrency), how many times the calls per second of the ORM: here **more is better** for λORM.

| Callers | λORM / Prisma | λORM / TypeORM |
| ---: | ---: | ---: |
| 1 | 1.1× | 1.7× |
| 8 | 3.5× | 3.9× |
| 32 | 4.5× | 4.8× |
| 128 | 4.6× | 5.0× |

### What they say

- **λORM is faster than both in the reads of many rows and in the includes.** The rows come in binary, and the client makes each object straight from them.
- **The includes are where it wins the most**: `include.many` takes 0.3 times as long as both; `deep.tree.1k`, 0.5.
- **N+1:** in `include.lazy` the 504 statements take about 7 times as long as the request of λORM. With the lines of all the orders together, λORM is a little faster (0.7 and 0.8).
- **`read.find` is no longer so weak**: each call takes 0.10 ms, 1.2 times as long as Prisma and 1.4 as TypeORM. In the run of 2026-12-29 it took 83 ms, and now 48. Since then the client was
  published and the gateway is another: how much each one gives was not measured apart.
- **`join.detail`** takes 1.1 times as long as TypeORM, that gives rows and not entities there.
- **When the database does the work, the three are the same**: the groups, `join.filter` and `join.top`.
- **Concurrency:** with one caller λORM answers about as many calls as Prisma. From 8 on it answers from 3.5 to 5.0 times as many as the others, with a lower p95: with 32, 11 800 per second. They were 5 600 in
  the run of 2026-12-29.
- **They do not give the same objects**: the dates of λORM and TypeORM are text, and Prisma makes a `Date` of each one. A part of the difference with Prisma is that.

### Reads

| Query | What it reads | λORM | Prisma | TypeORM | λORM / Prisma | λORM / TypeORM |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`read.find`](#readfind) | 500 orders, one call each, by their key | 48.4 | 39.1 | 35.4 | 1.2× | 1.4× |
| [`read.rows.1k`](#readrows1k-readrows10k-and-readrows100k) | 1 000 lines with their 16 columns | 3.1 | 3.5 | 3.7 | 0.9× | 0.8× |
| [`read.rows.10k`](#readrows1k-readrows10k-and-readrows100k) | 10 000 lines with their 16 columns | 16.1 | 37.7 | 37.7 | 0.4× | 0.4× |

### Heavy queries

| Query | What it reads | λORM | Prisma | TypeORM | λORM / Prisma | λORM / TypeORM |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`read.rows.100k`](#readrows1k-readrows10k-and-readrows100k) | 100 000 lines with their 16 columns | 168 | 400 | 413 | 0.4× | 0.4× |
| [`read.columns.100k`](#readcolumns100k) | 100 000 lines with 3 columns | 33.8 | 80.1 | 95.0 | 0.4× | 0.4× |
| [`read.stream.1m`](#readstream1m) | 1 000 000 lines with their 16 columns, by batches | 1 601 | 4 137 | 2 939 | 0.4× | 0.5× |

### Groups

| Query | What it reads | λORM | Prisma | TypeORM | λORM / Prisma | λORM / TypeORM |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`group.pricing`](#grouppricing) | Q1 of TPC-H: 10 totals of 5 900 000 lines, in 4 groups | 1 309 | 1 344 | 1 305 | 1.0× | 1.0× |
| [`group.join`](#groupjoin) | the sales of a year by the nation of the supplier: 5 tables, 5 groups | 2 301 | 2 267 | 2 305 | 1.0× | 1.0× |
| [`group.many`](#groupmany) | the totals of the customers with 10 orders or more: some 77 000 groups | 443 | 490 | 438 | 0.9× | 1.0× |

### Joins

| Query | What it reads | λORM | Prisma | TypeORM | λORM / Prisma | λORM / TypeORM |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`join.detail`](#joindetail) | 20 000 lines with columns of 6 tables, in flat rows | 93.3 | 138 | 81.3 | 0.7× | 1.1× |
| [`join.filter`](#joinfilter) | the lines of a month, a segment and a brand: the filters are of other tables | 74.5 | 70.1 | 65.2 | 1.1× | 1.1× |
| [`join.top`](#jointop) | Q3 of TPC-H: the 10 orders not sent yet with the highest revenue | 204 | 209 | 206 | 1.0× | 1.0× |

### Includes

| Query | What it reads | λORM | Prisma | TypeORM | λORM / Prisma | λORM / TypeORM |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`include.one`](#includeone) | 10 000 orders with their customer | 30.3 | 55.6 | 46.7 | 0.5× | 0.6× |
| [`include.many`](#includemany) | 10 000 orders with their 40 000 lines | 86.5 | 308 | 251 | 0.3× | 0.3× |
| [`include.lazy`](#includelazy) | 500 orders, and the lines of each when they are used (LAZY) | 6.9 | 49.3 | 54.1 | 0.1× | 0.1× |
| [`include.lazy.batch`](#includelazybatch) | the same, with the lines of all the orders asked for together | 7.9 | 11.6 | 10.3 | 0.7× | 0.8× |

### Includes of many levels

| Query | What it reads | λORM | Prisma | TypeORM | λORM / Prisma | λORM / TypeORM |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`deep.chain`](#deepchain) | 10 000 lines with their order, customer, part and supplier, up to the regions: 4 levels to one | 87.5 | 155 | 249 | 0.6× | 0.4× |
| [`deep.tree.100`](#deeptree100-and-deeptree1k) | 100 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 13 000 objects | 36.0 | 48.5 | 57.3 | 0.7× | 0.6× |
| [`deep.tree.1k`](#deeptree100-and-deeptree1k) | 1 000 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 130 000 objects | 292 | 561 | 622 | 0.5× | 0.5× |
| [`deep.five`](#deepfive) | 20 suppliers with their 12 000 lines, the part, the order, its customer, nation and region: 5 levels | 124 | 194 | 219 | 0.6× | 0.6× |

### Concurrency

A mix of 5 small queries from several callers at the same time (promises, in one thread). **Calls per second: more is better.**

| Callers | λORM | Prisma | TypeORM | λORM: p50 / p95 | Prisma: p50 / p95 | TypeORM: p50 / p95 |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 1 847 | 1 720 | 1 096 | 0.3 / 1.6 ms | 0.3 / 1.8 ms | 0.6 / 2.7 ms |
| 8 | 9 466 | 2 732 | 2 449 | 0.5 / 2.6 ms | 2.1 / 7.8 ms | 1.8 / 9.8 ms |
| 32 | 11 810 | 2 645 | 2 484 | 2.4 / 5.2 ms | 9.2 / 31.2 ms | 10.8 / 28.7 ms |
| 128 | 11 460 | 2 474 | 2 310 | 11.0 / 14.9 ms | 40.0 / 117.8 ms | 55.0 / 74.5 ms |

No call failed, and none gave another result under the load.

### Trips, CPU and memory

Of one execution. The trips are the requests to the gateway, or the statements that the ORM sends. **The CPU adds the one of the program, the
gateway and the database.** `MB` is the highest memory of the program.

| Query | λORM: trips | Prisma: trips | TypeORM: trips | λORM: CPU (ms) | Prisma: CPU (ms) | TypeORM: CPU (ms) | λORM: MB | Prisma: MB | TypeORM: MB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 500 | 500 | 500 | 60.1 | 43.5 | 39.4 | 81.0 | 164 | 121 |
| `read.rows.1k` | 1 | 1 | 1 | 3.5 | 5.5 | 6.8 | 85.0 | 188 | 152 |
| `read.rows.10k` | 1 | 1 | 1 | 31.5 | 66.3 | 60.8 | 121 | 279 | 194 |
| `read.rows.100k` | 1 | 1 | 1 | 385 | 685 | 621 | 347 | 808 | 497 |
| `read.columns.100k` | 1 | 1 | 1 | 80.8 | 154 | 158 | 151 | 282 | 260 |
| `read.stream.1m` | 1 | 100 | 1 | 5 196 | 6 849 | 3 780 | 131 | 327 | 101 |
| `group.pricing` | 1 | 1 | 1 | 4 007 | 4 038 | 3 994 | 68.0 | 91.0 | 75.0 |
| `group.join` | 1 | 1 | 1 | 2 390 | 2 349 | 2 352 | 68.0 | 91.0 | 77.0 |
| `group.many` | 1 | 1 | 1 | 1 080 | 1 202 | 1 097 | 153 | 345 | 163 |
| `join.detail` | 1 | 6 | 1 | 269 | 263 | 256 | 143 | 635 | 147 |
| `join.filter` | 1 | 6 | 1 | 220 | 200 | 192 | 81.0 | 168 | 108 |
| `join.top` | 1 | 1 | 1 | 584 | 584 | 580 | 70.0 | 92.0 | 77.0 |
| `include.one` | 1 | 2 | 1 | 61.8 | 91.6 | 86.6 | 149 | 397 | 179 |
| `include.many` | 1 | 2 | 1 | 219 | 778 | 478 | 228 | 408 | 368 |
| `include.lazy` | 1 | 504 | 504 | 9.3 | 58.5 | 65.8 | 87.0 | 189 | 145 |
| `include.lazy.batch` | 1 | 2 | 2 | 9.8 | 17.9 | 15.3 | 89.0 | 211 | 154 |
| `deep.chain` | 1 | 9 | 1 | 181 | 288 | 413 | 250 | 480 | 147 |
| `deep.tree.100` | 1 | 7 | 1 | 59.2 | 88.1 | 97.4 | 144 | 245 | 170 |
| `deep.tree.1k` | 1 | 13 | 1 | 669 | 1 233 | 1 080 | 390 | 668 | 490 |
| `deep.five` | 1 | 7 | 1 | 231 | 320 | 373 | 241 | 492 | 248 |

## How each one reads

- **Prisma** reads the relations with `include`. Its `groupBy` only groups by columns of one table and has no totals of an expression, so `group.pricing`, `group.join` and
  `join.top` are SQL (`$queryRaw`). It has no cursor of the database: `read.stream.1m` reads pages of 10 000, each one after the last row of the one before, with a `where`. With its option `cursor`, Prisma 7.10.1 sends the statement **without `LIMIT`**: each page brings
  all the rows that are left, and this query ended without memory (2 GB). With pages it runs with the others.
- **TypeORM** reads the relations with `relations`, that makes `JOIN`, and the totals with its `QueryBuilder`. Its stream gives rows, not entities.
- **In `include.lazy`** the program asks for the lines of each order, with both.
- **They do not give the same objects**: λORM gives plain objects with the dates as text; TypeORM, instances of its classes, also with the dates as text; Prisma, plain objects with `Date`.
- **Node.js runs the program in one thread**: of its 2 CPU, the JavaScript uses one.

## Bugs and opportunities

Found with this test and reading the code of the client, to work on them later. **What each one would gain is not measured**, unless it says so.

### Bugs

None found: all the results are the expected ones, and no call failed.

### Opportunities

The first ones are the ones that should give the most.

| | What to do | What it would improve | How it is known |
|---|---|---|---|
| **O1** | **Done in 0.14.0:** the body of each request is written as JSON once. `clean` wrote it, read it and wrote it again | The writes with many rows, that this test does not measure | Read in the code |
| **O2** | Give the dates as `Date` when the program asks for it: today they are text, and the program has to change them | The use of the client, not its time | Seen in the results |
| **O3** | **Done in 0.14.0:** `node:http`, on connections kept open, instead of `fetch`, that adds work to each call | `read.find` and the concurrency | Measured on 2026-12-29: `read.find` went from 99.9 ms to 83.2, but Prisma and TypeORM also took from 0.89 to 0.90 times as long: a part is of the machine |
| **O4** | Measure if compressed answers are good, and in which network. The gateway does not compress them (seen with 9.52.1), though this client already accepts them. In a fast network it is CPU in both sides; in a slow one it helps | The large answers, in a slow network | Seen in the answers: none came compressed. What it would give is not measured |
| **O5** | **Done in 0.17.0:** read the rows in binary (`application/vnd.lambdaorm.rows`, `docs/ROWS_FORMAT.md` of data-gateway), straight into the objects. The clients of Java, C#, Go and Rust do it | The large reads and the includes | Measured on 2026-12-31, against the client 0.16.0: `read.rows.100k` takes 0.61 times as long, `include.many` 0.60 and `deep.chain` 0.56. `read.find`, the same |

## The conditions

| | |
|---|---|
| Date | 2026-12-31 |
| Gateway | 9.52.1 |
| Program | data-gateway-client-node 0.17.0, Prisma 7.10.1, TypeORM 1.1.4 (Node 22) |
| Database | PostgreSQL 17 (`postgres:17-alpine`) |
| Data | TPC-H, scale factor 1: 6 000 000 lines, 1 500 000 orders, 150 000 customers |
| Machine | Intel Core i7-14700HX (28 threads), 31 GB, Linux, Docker 29.1.3 |

The program has 2 CPU and 4 GB; the gateway and the database, 4 and 4 GB each. All of them have 10 connections to the database at most. The
rest is the same for all the languages: [the conditions](../README.md#the-conditions).

## Run it

```sh
./start --wait                          # everything, about 17 minutes
./start --only deep --wait              # only some queries
./start --only /prisma --wait            # only one variant
./start --sf 0.01 --quick --wait        # only check the results: its times say nothing
```

The options are the ones of [comparison/java](../java/README.md#run-it), and `./stop` stops it. The versions of the libraries are in
[Dockerfile](app/Dockerfile), and the program in [app](app).

## The queries

How each one is written. The one of λORM is a text, the same in every language, that the client runs:

```js
const orders = await client.execute('Orders.filter(p => p.orderKey <= last)', { last: 40000 })
```

The ones of the ORMs are the ones of the program, in [app](app), without what it does with the rows. The names (`last`, `from`…) are the data of the query.

### read.find

500 orders, one call each, by their key.

λORM:

```js
Orders.filter(p => p.orderKey == key)
```

Prisma:

```js
await prisma.order.findUnique({ where: { orderKey: key } })
```

TypeORM:

```js
await orders.findOneBy({ orderKey: key })
```

### read.rows.1k, read.rows.10k and read.rows.100k

- `read.rows.1k`: 1 000 lines with their 16 columns.
- `read.rows.10k`: 10 000 lines with their 16 columns.
- `read.rows.100k`: 100 000 lines with their 16 columns.

Only the size of the page changes.

λORM:

```js
LineItems.sort(p => [p.orderKey, p.lineNumber]).page(1, 1000)
```

Prisma:

```js
await prisma.lineItem.findMany({ orderBy: [{ orderKey: 'asc' }, { lineNumber: 'asc' }], take: 1000 })
```

TypeORM:

```js
await lines.find({ order: { orderKey: 'ASC', lineNumber: 'ASC' }, take: 1000 })
```

### read.columns.100k

100 000 lines with 3 columns.

λORM:

```js
LineItems
  .map(p => [p.orderKey, p.lineNumber, p.extendedPrice])
  .sort(p => [p.orderKey, p.lineNumber])
  .page(1, 100000)
```

Prisma:

```js
await prisma.lineItem.findMany({
  select: { orderKey: true, lineNumber: true, extendedPrice: true },
  orderBy: [{ orderKey: 'asc' }, { lineNumber: 'asc' }],
  take: 100000
})
```

TypeORM:

```js
await lines.find({
  select: { orderKey: true, lineNumber: true, extendedPrice: true },
  order: { orderKey: 'ASC', lineNumber: 'ASC' },
  take: 100000
})
```

### read.stream.1m

1 000 000 lines with their 16 columns, by batches.

λORM:

```js
LineItems.sort(p => [p.orderKey, p.lineNumber]).page(1, 1000000)
```

Prisma:

```js
// it has no cursor of the database: each page begins after the last row of the one before
let last
for (let rest = 1000000; rest > 0; rest -= 10000) {
  const rows = await prisma.lineItem.findMany({
    orderBy: [{ orderKey: 'asc' }, { lineNumber: 'asc' }],
    take: Math.min(10000, rest),
    ...(last && { where: { orderKey: { gte: last.orderKey }, OR: [{ orderKey: { gt: last.orderKey } }, { orderKey: last.orderKey, lineNumber: { gt: last.lineNumber } }] } })
  })
  last = rows.at(-1)
}
```

TypeORM:

```js
// it gives rows, not entities. The program adds the 16 columns with their names
const stream = await lines.createQueryBuilder('l').select([])
  .addSelect('l.orderKey', 'orderKey').addSelect('l.lineNumber', 'lineNumber') // … and the others
  .orderBy('l.orderKey').addOrderBy('l.lineNumber').limit(1000000).stream()
for await (const row of stream) { /* … */ }
```

### group.pricing

Q1 of TPC-H: 10 totals of 5 900 000 lines, in 4 groups.

Data: `until = "1998-09-02"`.

λORM:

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

Prisma:

```js
// groupBy has no totals of an expression: SQL
await prisma.$queryRaw`
  SELECT l_returnflag AS "returnFlag", l_linestatus AS "lineStatus", SUM(l_quantity)::float8 AS "sumQty",
    SUM(l_extendedprice)::float8 AS "sumBase", SUM(l_extendedprice * (1 - l_discount))::float8 AS "sumDisc",
    SUM(l_extendedprice * (1 - l_discount) * (1 + l_tax))::float8 AS "sumCharge", AVG(l_quantity)::float8 AS "avgQty",
    AVG(l_extendedprice)::float8 AS "avgPrice", AVG(l_discount)::float8 AS "avgDisc", COUNT(*)::int AS orders
  FROM lineitem WHERE l_shipdate <= ${until}::date GROUP BY 1, 2 ORDER BY 1, 2`
```

TypeORM:

```js
await lines.createQueryBuilder('l').select([])
  .addSelect('l.returnFlag', 'returnFlag').addSelect('l.lineStatus', 'lineStatus')
  .addSelect('SUM(l.quantity)', 'sumQty').addSelect('SUM(l.extendedPrice)', 'sumBase')
  .addSelect('SUM(l.extendedPrice * (1 - l.discount))', 'sumDisc')
  .addSelect('SUM(l.extendedPrice * (1 - l.discount) * (1 + l.tax))', 'sumCharge')
  .addSelect('AVG(l.quantity)', 'avgQty').addSelect('AVG(l.extendedPrice)', 'avgPrice').addSelect('AVG(l.discount)', 'avgDisc')
  .addSelect('COUNT(1)', 'orders')
  .where('l.shipDate <= :until', { until })
  .groupBy('l.returnFlag').addGroupBy('l.lineStatus').orderBy('l.returnFlag').addOrderBy('l.lineStatus').getRawMany()
```

### group.join

The sales of a year by the nation of the supplier: 5 tables, 5 groups.

Data: `from = "1994-01-01"`, `until = "1995-01-01"`, `region = "ASIA"`.

λORM:

```js
LineItems
  .filter(p => p.order.orderDate >= from && p.order.orderDate < until && p.supplier.nation.region.name == region)
  .map(p => ({ name: p.supplier.nation.name, lines: count(1), total: sum(p.extendedPrice * (1 - p.discount)) }))
  .sort(p => p.name)
```

Prisma:

```js
// groupBy has no columns of other tables: SQL
await prisma.$queryRaw`
  SELECT n_name AS name, COUNT(*)::int AS lines, SUM(l_extendedprice * (1 - l_discount))::float8 AS total
  FROM lineitem JOIN orders ON o_orderkey = l_orderkey JOIN supplier ON s_suppkey = l_suppkey
    JOIN nation ON n_nationkey = s_nationkey JOIN region ON r_regionkey = n_regionkey
  WHERE o_orderdate >= ${from}::date AND o_orderdate < ${until}::date AND r_name = ${region}
  GROUP BY n_name ORDER BY n_name`
```

TypeORM:

```js
await lines.createQueryBuilder('l')
  .innerJoin('l.order', 'o').innerJoin('l.supplier', 's').innerJoin('s.nation', 'n').innerJoin('n.region', 'r')
  .select([]).addSelect('n.name', 'name').addSelect('COUNT(1)', 'lines').addSelect('SUM(l.extendedPrice * (1 - l.discount))', 'total')
  .where('o.orderDate >= :from AND o.orderDate < :until AND r.name = :region', { from, until, region })
  .groupBy('n.name').orderBy('n.name').getRawMany()
```

### group.many

The totals of the customers with 10 orders or more: some 77 000 groups.

Data: `least = 10`.

λORM:

```js
Orders
  .having(p => count(1) >= least)
  .map(p => ({ custKey: p.custKey, orders: count(1), total: sum(p.totalPrice) }))
```

Prisma:

```js
await prisma.order.groupBy({
  by: ['custKey'],
  _count: { orderKey: true },
  _sum: { totalPrice: true },
  having: { orderKey: { _count: { gte: least } } }
})
```

TypeORM:

```js
await orders.createQueryBuilder('o')
  .select([]).addSelect('o.custKey', 'custKey').addSelect('COUNT(1)', 'orders').addSelect('SUM(o.totalPrice)', 'total')
  .groupBy('o.custKey').having('COUNT(1) >= :least', { least }).getRawMany()
```

### join.detail

20 000 lines with columns of 6 tables, in flat rows.

Data: `last = 20000`.

λORM:

```js
LineItems
  .filter(p => p.orderKey <= last)
  .map(p => ({
    orderKey: p.orderKey, lineNumber: p.lineNumber, orderDate: p.order.orderDate, customer: p.order.customer.name,
    nation: p.order.customer.nation.name, part: p.part.name, supplier: p.supplier.name, extendedPrice: p.extendedPrice
  }))
```

Prisma:

```js
await prisma.lineItem.findMany({
  where: { orderKey: { lte: last } },
  select: {
    orderKey: true, lineNumber: true, extendedPrice: true,
    part: { select: { name: true } },
    supplier: { select: { name: true } },
    order: { select: { orderDate: true, customer: { select: { name: true, nation: { select: { name: true } } } } } }
  }
}) // and the program makes the flat rows
```

TypeORM:

```js
await lines.createQueryBuilder('l')
  .innerJoin('l.order', 'o').innerJoin('o.customer', 'c').innerJoin('c.nation', 'n').innerJoin('l.part', 'p').innerJoin('l.supplier', 's')
  .select([]).addSelect('l.orderKey', 'orderKey').addSelect('l.lineNumber', 'lineNumber').addSelect('o.orderDate', 'orderDate')
  .addSelect('c.name', 'customer').addSelect('n.name', 'nation').addSelect('p.name', 'part').addSelect('s.name', 'supplier')
  .addSelect('l.extendedPrice', 'extendedPrice')
  .where('l.orderKey <= :last', { last }).getRawMany()
```

### join.filter

The lines of a month, a segment and a brand: the filters are of other tables.

Data: `from = "1995-03-01"`, `until = "1995-04-01"`, `segment = "BUILDING"`, `brand = "Brand#23"`.

λORM:

```js
LineItems
  .filter(p => p.order.orderDate >= from && p.order.orderDate < until && p.order.customer.mktSegment == segment && p.part.brand == brand)
  .map(p => ({
    orderKey: p.orderKey, lineNumber: p.lineNumber, orderDate: p.order.orderDate, customer: p.order.customer.name,
    nation: p.order.customer.nation.name, part: p.part.name, supplier: p.supplier.name, extendedPrice: p.extendedPrice
  }))
```

Prisma:

```js
await prisma.lineItem.findMany({
  where: {
    order: { orderDate: { gte: from, lt: until }, customer: { mktSegment: segment } },
    part: { brand }
  },
  select: { /* the same as in join.detail */ }
})
```

TypeORM:

```js
// the same as in join.detail, with
  .where('o.orderDate >= :from AND o.orderDate < :until AND c.mktSegment = :segment AND p.brand = :brand', { from, until, segment, brand })
```

### join.top

Q3 of TPC-H: the 10 orders not sent yet with the highest revenue.

Data: `segment = "BUILDING"`, `day = "1995-03-15"`.

λORM:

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

Prisma:

```js
// SQL, as in group.join
await prisma.$queryRaw`
  SELECT l_orderkey AS "orderKey", o_orderdate AS "orderDate", o_shippriority AS "shipPriority",
    SUM(l_extendedprice * (1 - l_discount))::float8 AS revenue
  FROM lineitem JOIN orders ON o_orderkey = l_orderkey JOIN customer ON c_custkey = o_custkey
  WHERE c_mktsegment = ${segment} AND o_orderdate < ${day}::date AND l_shipdate > ${day}::date
  GROUP BY l_orderkey, o_orderdate, o_shippriority ORDER BY revenue DESC, o_orderdate LIMIT 10`
```

TypeORM:

```js
await lines.createQueryBuilder('l').innerJoin('l.order', 'o').innerJoin('o.customer', 'c')
  .select([]).addSelect('l.orderKey', 'orderKey').addSelect('o.orderDate', 'orderDate').addSelect('o.shipPriority', 'shipPriority')
  .addSelect('SUM(l.extendedPrice * (1 - l.discount))', 'revenue')
  .where('c.mktSegment = :segment AND o.orderDate < :day AND l.shipDate > :day', { segment, day })
  .groupBy('l.orderKey').addGroupBy('o.orderDate').addGroupBy('o.shipPriority')
  .orderBy('revenue', 'DESC').addOrderBy('o.orderDate').limit(10).getRawMany()
```

### include.one

10 000 orders with their customer.

Data: `last = 40000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.customer)
```

Prisma:

```js
await prisma.order.findMany({ where: { orderKey: { lte: last } }, include: { customer: true } })
```

TypeORM:

```js
await orders.find({ where: { orderKey: LessThanOrEqual(last) }, relations: { customer: true } })
```

### include.many

10 000 orders with their 40 000 lines.

Data: `last = 40000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
```

Prisma:

```js
await prisma.order.findMany({ where: { orderKey: { lte: last } }, include: { lineItems: true } })
```

TypeORM:

```js
await orders.find({ where: { orderKey: LessThanOrEqual(last) }, relations: { lineItems: true } })
```

### include.lazy

500 orders, and the lines of each when they are used (LAZY).

Data: `last = 2000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
```

Prisma:

```js
// it has no lazy relations: the program asks for the lines of each order
const orders = await prisma.order.findMany({ where: { orderKey: { lte: last } } })
for (const order of orders) {
  order.lineItems = await prisma.lineItem.findMany({ where: { orderKey: order.orderKey } })
}
```

TypeORM:

```js
// the program asks for the lines of each order
const found = await orders.find({ where: { orderKey: LessThanOrEqual(last) } })
for (const order of found) order.lineItems = await lines.findBy({ orderKey: order.orderKey })
```

### include.lazy.batch

The same, with the lines of all the orders asked for together.

Data: `last = 2000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
```

Prisma:

```js
await prisma.order.findMany({ where: { orderKey: { lte: last } }, include: { lineItems: true } })
```

TypeORM:

```js
// the program asks for the lines of all the orders, and gives them to each one
const found = await orders.find({ where: { orderKey: LessThanOrEqual(last) } })
const byOrder = Map.groupBy(await lines.findBy({ orderKey: In(found.map(o => o.orderKey)) }), l => l.orderKey)
for (const order of found) order.lineItems = byOrder.get(order.orderKey) ?? []
```

### deep.chain

10 000 lines with their order, customer, part and supplier, up to the regions: 4 levels to one.

Data: `last = 10000`.

λORM:

```js
LineItems
  .filter(p => p.orderKey <= last)
  .include(p => [
    p.order.include(o => o.customer.include(c => c.nation.include(n => n.region))),
    p.part,
    p.supplier.include(s => s.nation.include(n => n.region))
  ])
```

Prisma:

```js
await prisma.lineItem.findMany({
  where: { orderKey: { lte: last } },
  include: {
    order: { include: { customer: { include: { nation: { include: { region: true } } } } } },
    part: true,
    supplier: { include: { nation: { include: { region: true } } } }
  }
})
```

TypeORM:

```js
await lines.find({
  where: { orderKey: LessThanOrEqual(last) },
  relations: { order: { customer: { nation: { region: true } } }, part: true, supplier: { nation: { region: true } } }
})
```

### deep.tree.100 and deep.tree.1k

- `deep.tree.100`: 100 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 13 000 objects.
- `deep.tree.1k`: 1 000 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 130 000 objects.

Data: `last = 100` (100 and 1000).

λORM:

```js
Customers
  .filter(p => p.custKey <= last)
  .include(p => [p.nation.include(n => n.region), p.orders.include(o => o.lineItems.include(l => [l.part, l.supplier]))])
```

Prisma:

```js
await prisma.customer.findMany({
  where: { custKey: { lte: last } },
  include: {
    nation: { include: { region: true } },
    orders: { include: { lineItems: { include: { part: true, supplier: true } } } }
  }
})
```

TypeORM:

```js
await customers.find({
  where: { custKey: LessThanOrEqual(last) },
  relations: { nation: { region: true }, orders: { lineItems: { part: true, supplier: true } } }
})
```

### deep.five

20 suppliers with their 12 000 lines, the part, the order, its customer, nation and region: 5 levels.

Data: `last = 20`.

λORM:

```js
Suppliers
  .filter(p => p.suppKey <= last)
  .include(p => p.lineItems.include(l => [
    l.part,
    l.order.include(o => o.customer.include(c => c.nation.include(n => n.region)))
  ]))
```

Prisma:

```js
await prisma.supplier.findMany({
  where: { suppKey: { lte: last } },
  include: {
    lineItems: {
      include: { part: true, order: { include: { customer: { include: { nation: { include: { region: true } } } } } } }
    }
  }
})
```

TypeORM:

```js
await suppliers.find({
  where: { suppKey: LessThanOrEqual(last) },
  relations: { lineItems: { part: true, order: { customer: { nation: { region: true } } } } }
})
```

### The queries of the concurrency

Each caller runs these five, one after the other, with another key each time.

**Order with its customer and lines**

λORM:

```js
Orders.filter(p => p.orderKey == key).include(p => [p.customer, p.lineItems])
```

Prisma:

```js
await prisma.order.findUnique({ where: { orderKey: key }, include: { customer: true, lineItems: true } })
```

TypeORM:

```js
await orders.find({ where: { orderKey: key }, relations: { customer: true, lineItems: true } })
```

**Last 20 orders of a customer**

λORM:

```js
Orders.filter(p => p.custKey == key).sort(p => [desc(p.orderDate), p.orderKey]).page(1, 20)
```

Prisma:

```js
await prisma.order.findMany({ where: { custKey: key }, orderBy: [{ orderDate: 'desc' }, { orderKey: 'asc' }], take: 20 })
```

TypeORM:

```js
await orders.find({ where: { custKey: key }, order: { orderDate: 'DESC', orderKey: 'ASC' }, take: 20 })
```

**Totals of a customer by state**

λORM:

```js
Orders
  .filter(p => p.custKey == key)
  .map(p => ({ status: p.orderStatus, orders: count(1), total: sum(p.totalPrice) }))
```

Prisma:

```js
await prisma.order.groupBy({
  by: ['orderStatus'], where: { custKey: key }, _count: { orderKey: true }, _sum: { totalPrice: true }
})
```

TypeORM:

```js
await orders.createQueryBuilder('o')
  .select([]).addSelect('o.orderStatus', 'status').addSelect('COUNT(1)', 'orders').addSelect('SUM(o.totalPrice)', 'total')
  .where('o.custKey = :key', { key }).groupBy('o.orderStatus').getRawMany()
```

**Lines of an order with the name of their part**

λORM:

```js
LineItems
  .filter(p => p.orderKey == key)
  .map(p => ({ lineNumber: p.lineNumber, part: p.part.name, quantity: p.quantity, extendedPrice: p.extendedPrice }))
```

Prisma:

```js
await prisma.lineItem.findMany({
  where: { orderKey: key },
  select: { lineNumber: true, quantity: true, extendedPrice: true, part: { select: { name: true } } }
})
```

TypeORM:

```js
await lines.createQueryBuilder('l').innerJoin('l.part', 'p')
  .select([]).addSelect('l.lineNumber', 'lineNumber').addSelect('p.name', 'part').addSelect('l.quantity', 'quantity')
  .addSelect('l.extendedPrice', 'extendedPrice').where('l.orderKey = :key', { key }).getRawMany()
```

**The whole tree of a customer, 4 levels**

λORM:

```js
Customers
  .filter(p => p.custKey == key)
  .include(p => [p.nation.include(n => n.region), p.orders.include(o => o.lineItems.include(l => [l.part, l.supplier]))])
```

Prisma:

```js
await prisma.customer.findMany({ where: { custKey: key }, include: { /* the same as in deep.tree */ } })
```

TypeORM:

```js
await customers.find({ where: { custKey: key }, relations: { /* the same as in deep.tree */ } })
```
