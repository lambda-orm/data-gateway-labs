# Test: λORM with its client of Rust, Diesel and SeaORM

## Goal

Compares ways to read the same PostgreSQL from **Rust**, with the same queries, the same data and the same CPU and memory for the
program:

| Variant | What it is | The way of a query |
|---|---|---|
| `client` | λORM with its client (`lambdaorm-data-gateway-client`): queries of λORM, read into structs | program → HTTP → gateway → PostgreSQL |
| `diesel` | Diesel, with `libpq` and a pool of `r2d2` | program → PostgreSQL |
| `seaorm` | SeaORM, on `sqlx` | program → PostgreSQL |

[The queries](#the-queries) are the same in all the languages, so the results can also be compared
[between languages](../README.md).

## Results

Runs of 2026-12-29, at night, with the machine free. The gateway is the published one, 9.50.0. The client has changes that **are merged but not published yet**: with the
published one, `./start` gives other times. What changed is in [Done](#done-and-not-published).

Times in **milliseconds, the median: less is better**. `λORM / Diesel` is how many
times the time of Diesel: `2.0×` is the double, `0.5×` the half.

### By type of query

The geometric mean of the queries of each type, and between brackets the lowest and the highest.

| Type of query | What it is | λORM / Diesel | λORM / SeaORM |
| --- | --- | ---: | ---: |
| [Reads](#reads) | one call for each row, or a few rows | **2.0×** (1.3 to 3.7) | **1.6×** (1.0 to 2.5) |
| [Heavy queries](#heavy-queries) | 100 000 rows, and 1 000 000 by batches | **1.0×** (0.8 to 1.2) | **0.8×** (0.7 to 1.0) |
| [Groups](#groups) | totals: the database does the work | **1.0×** (1.0 to 1.0) | **1.0×** (0.9 to 1.0) |
| [Joins](#joins) | flat rows with columns of several tables | **1.1×** (1.0 to 1.1) | **1.1×** (1.0 to 1.1) |
| [Includes](#includes) | entities with one relation | **1.3×** (0.5 to 2.7) | **0.7×** (0.4 to 1.5) |
| [Includes of many levels](#includes-of-many-levels) | entities with relations of 4 and 5 levels | **1.4×** (1.0 to 3.2) | **1.3×** (0.7 to 2.2) |

In [concurrency](#concurrency), how many times the calls per second of the ORM: here **more is better** for λORM.

| Callers | λORM / Diesel | λORM / SeaORM |
| ---: | ---: | ---: |
| 1 | 0.8× | 0.6× |
| 8 | 1.9× | 1.2× |
| 32 | 2.3× | 1.4× |
| 128 | 2.2× | 1.4× |

### What they say

- **The rows come in binary, and the large reads are no longer slow**: 100 000 rows take 1.1 times as long as with Diesel and 0.9 as with SeaORM, and the million by batches 1.2 and 1.0. With
  3 columns λORM is faster than both.
- **Reading one row in each call is the weak point**: `read.find` takes 3.7 times as long as Diesel and 2.5 as SeaORM. It is the price of HTTP and of the gateway.
- **`include.one` and `deep.tree.100` are slower than they should be**, some 75 ms: all their executions have [jumps of some 40 ms](../README.md#bugs-and-opportunities), that seem to be of the network and not of the work. Without the gateway they take 27 and 34 ms ([rust-direct](../rust-direct/README.md)).
- **The other includes** take from 0.5 to 1.6 times as long as with Diesel, and from 0.4 to 1.5 as with SeaORM, that sends a statement for each relation: 9 in `deep.chain` and 7 in the trees.
  λORM sends one request.
- **N+1:** in `include.lazy` the program of Diesel and of SeaORM asks for the lines of each order: 504 statements, that take 1.9 and 2.8 times as long as the request of λORM, even without a
  network. Asking for the lines of all the orders together (`include.lazy.batch`), Diesel is faster, and SeaORM takes the same.
- **When the database does the work, the three are the same**: the groups, `join.filter` and `join.top`.
- **Concurrency:** with one caller Diesel and SeaORM answer more calls. From 8 on λORM answers the most: with 32, 11 600 per second, against 8 200 of SeaORM and
  5 200 of Diesel, and with the lowest p95. With Diesel the database is at its limit (3.9 of its 4 cores), and with λORM the gateway (3.8 of its 4).
- **The memory is about the one of the ORMs**: 144 MB for 100 000 rows, against 124 and 174.
- **The CPU of everything together** is still more with λORM in the reads: about the double of Diesel in 100 000 rows.

### Reads

| Query | What it reads | λORM | Diesel | SeaORM | λORM / Diesel | λORM / SeaORM |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`read.find`](#readfind) | 500 orders, one call each, by their key | 35.5 | 9.7 | 14.3 | 3.7× | 2.5× |
| [`read.rows.1k`](#readrows1k-readrows10k-and-readrows100k) | 1 000 lines with their 16 columns | 3.3 | 1.9 | 2.1 | 1.7× | 1.6× |
| [`read.rows.10k`](#readrows1k-readrows10k-and-readrows100k) | 10 000 lines with their 16 columns | 20.9 | 16.3 | 20.0 | 1.3× | 1.0× |

### Heavy queries

| Query | What it reads | λORM | Diesel | SeaORM | λORM / Diesel | λORM / SeaORM |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`read.rows.100k`](#readrows1k-readrows10k-and-readrows100k) | 100 000 lines with their 16 columns | 189 | 166 | 217 | 1.1× | 0.9× |
| [`read.columns.100k`](#readcolumns100k) | 100 000 lines with 3 columns | 32.0 | 41.0 | 47.9 | 0.8× | 0.7× |
| [`read.stream.1m`](#readstream1m) | 1 000 000 lines with their 16 columns, by batches | 1 318 | 1 117 | 1 324 | 1.2× | 1.0× |

### Groups

| Query | What it reads | λORM | Diesel | SeaORM | λORM / Diesel | λORM / SeaORM |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`group.pricing`](#grouppricing) | Q1 of TPC-H: 10 totals of 5 900 000 lines, in 4 groups | 1 419 | 1 415 | 1 530 | 1.0× | 0.9× |
| [`group.join`](#groupjoin) | the sales of a year by the nation of the supplier: 5 tables, 5 groups | 2 382 | 2 354 | 2 334 | 1.0× | 1.0× |
| [`group.many`](#groupmany) | the totals of the customers with 10 orders or more: some 77 000 groups | 459 | 455 | 455 | 1.0× | 1.0× |

### Joins

| Query | What it reads | λORM | Diesel | SeaORM | λORM / Diesel | λORM / SeaORM |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`join.detail`](#joindetail) | 20 000 lines with columns of 6 tables, in flat rows | 91.8 | 81.0 | 85.1 | 1.1× | 1.1× |
| [`join.filter`](#joinfilter) | the lines of a month, a segment and a brand: the filters are of other tables | 73.1 | 71.1 | 66.7 | 1.0× | 1.1× |
| [`join.top`](#jointop) | Q3 of TPC-H: the 10 orders not sent yet with the highest revenue | 212 | 208 | 214 | 1.0× | 1.0× |

### Includes

| Query | What it reads | λORM | Diesel | SeaORM | λORM / Diesel | λORM / SeaORM |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`include.one`](#includeone) | 10 000 orders with their customer | 73.9 | 27.0 | 48.0 | 2.7× | 1.5× |
| [`include.many`](#includemany) | 10 000 orders with their 40 000 lines | 98.5 | 84.7 | 240 | 1.2× | 0.4× |
| [`include.lazy`](#includelazy) | 500 orders, and the lines of each when they are used (LAZY) | 7.5 | 14.1 | 21.1 | 0.5× | 0.4× |
| [`include.lazy.batch`](#includelazybatch) | the same, with the lines of all the orders asked for together | 6.9 | 4.3 | 6.9 | 1.6× | 1.0× |

### Includes of many levels

| Query | What it reads | λORM | Diesel | SeaORM | λORM / Diesel | λORM / SeaORM |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| [`deep.chain`](#deepchain) | 10 000 lines with their order, customer, part and supplier, up to the regions: 4 levels to one | 131 | 134 | 86.3 | 1.0× | 1.5× |
| [`deep.tree.100`](#deeptree100-and-deeptree1k) | 100 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 13 000 objects | 76.9 | 24.2 | 35.0 | 3.2× | 2.2× |
| [`deep.tree.1k`](#deeptree100-and-deeptree1k) | 1 000 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 130 000 objects | 302 | 230 | 417 | 1.3× | 0.7× |
| [`deep.five`](#deepfive) | 20 suppliers with their 12 000 lines, the part, the order, its customer, nation and region: 5 levels | 169 | 174 | 132 | 1.0× | 1.3× |

### Concurrency

A mix of 5 small queries from several callers at the same time (tasks of tokio). **Calls per second: more is better.**

| Callers | λORM | Diesel | SeaORM | λORM: p50 / p95 | Diesel: p50 / p95 | SeaORM: p50 / p95 |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 1 745 | 2 236 | 2 806 | 0.3 / 1.8 ms | 0.1 / 2.0 ms | 0.1 / 1.6 ms |
| 8 | 9 868 | 5 322 | 8 306 | 0.4 / 2.7 ms | 0.1 / 4.0 ms | 0.3 / 3.9 ms |
| 32 | 11 637 | 5 157 | 8 245 | 2.3 / 5.5 ms | 0.2 / 50.4 ms | 1.8 / 13.1 ms |
| 128 | 11 272 | 5 138 | 8 074 | 11.1 / 14.8 ms | 0.2 / 169.6 ms | 7.6 / 53.4 ms |

No call failed, and none gave another result under the load.

### Trips, CPU and memory

Of one execution. The trips are the requests to the gateway, or the statements that the ORM sends. **The CPU adds the one of the program, the
gateway and the database.** `MB` is the highest memory of the program.

| Query | λORM: trips | Diesel: trips | SeaORM: trips | λORM: CPU (ms) | Diesel: CPU (ms) | SeaORM: CPU (ms) | λORM: MB | Diesel: MB | SeaORM: MB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 500 | 500 | 500 | 45.6 | 11.2 | 22.1 | 19.0 | 19.0 | 19.0 |
| `read.rows.1k` | 1 | 1 | 1 | 3.5 | 2.1 | 2.6 | 20.0 | 20.0 | 21.0 |
| `read.rows.10k` | 1 | 1 | 1 | 35.5 | 20.3 | 23.7 | 32.0 | 29.0 | 36.0 |
| `read.rows.100k` | 1 | 1 | 1 | 376 | 201 | 249 | 144 | 124 | 174 |
| `read.columns.100k` | 1 | 1 | 1 | 72.2 | 51.0 | 68.7 | 29.0 | 30.0 | 64.0 |
| `read.stream.1m` | 1 | 1 | 1 | 3 865 | 2 114 | 2 170 | 22.0 | 19.0 | 19.0 |
| `group.pricing` | 1 | 1 | 1 | 4 275 | 4 295 | 4 588 | 19.0 | 20.0 | 19.0 |
| `group.join` | 1 | 1 | 1 | 2 457 | 2 406 | 2 414 | 19.0 | 20.0 | 19.0 |
| `group.many` | 1 | 1 | 1 | 1 119 | 1 107 | 1 087 | 28.0 | 29.0 | 39.0 |
| `join.detail` | 1 | 1 | 1 | 274 | 224 | 232 | 31.0 | 34.0 | 38.0 |
| `join.filter` | 1 | 1 | 1 | 214 | 192 | 191 | 20.0 | 21.0 | 19.0 |
| `join.top` | 1 | 1 | 1 | 585 | 577 | 606 | 19.0 | 20.0 | 19.0 |
| `include.one` | 1 | 1 | 1 | 62.9 | 60.5 | 54.8 | 44.0 | 35.0 | 31.0 |
| `include.many` | 1 | 2 | 2 | 202 | 139 | 532 | 57.0 | 63.0 | 68.0 |
| `include.lazy` | 1 | 504 | 504 | 9.6 | 15.8 | 28.8 | 21.0 | 21.0 | 22.0 |
| `include.lazy.batch` | 1 | 2 | 2 | 9.5 | 4.9 | 8.1 | 21.0 | 22.0 | 24.0 |
| `deep.chain` | 1 | 1 | 9 | 152 | 227 | 99.9 | 78.0 | 78.0 | 102 |
| `deep.tree.100` | 1 | 3 | 7 | 54.7 | 29.9 | 41.4 | 33.0 | 29.0 | 39.0 |
| `deep.tree.1k` | 1 | 3 | 7 | 600 | 340 | 726 | 151 | 105 | 148 |
| `deep.five` | 1 | 2 | 7 | 208 | 310 | 145 | 71.0 | 67.0 | 82.0 |

## How each one reads

- **Diesel** reads the relations to one with a `JOIN`, and the ones to many with `belonging_to` and `grouped_by`, as its guide does. It is synchronous: each query runs in
  `block_in_place`. It has no lazy relations, and the chain needs aliases of the tables.
- **SeaORM** reads `include.one` with a `JOIN` (`find_also_related`), and the deeper relations with its loaders (`load_one` and `load_many`): its Entity Loader reaches only two
  levels. The program puts the levels together.
- **The pools do not check the connection** before each query (`test_on_check_out` and `test_before_acquire`, that are on by default): it would be one more trip,
  and the other libraries do not make it.
- **The decimals** are `rust_decimal` in Diesel and SeaORM, and `f64` in the client of λORM.

## Bugs and opportunities

Found with this test and reading the code of the client, to work on them later. **What each one would gain is not measured**, unless it says so.

### Bugs

None found: all the results are the expected ones, and no call failed.

### Done and not published

| What | What it gave |
|---|---|
| A result is decoded once, from the bytes into the structs, also in the streams. It was a `serde_json::Value` first | With the next one: `read.rows.100k`, from 504 ms and 626 MB to 171 ms and 144 MB |
| The rows in binary (`application/vnd.lambdaorm.rows`), straight into the structs by their `Deserialize`. An older gateway answers JSON, as before | `read.stream.1m`, from 2 867 ms to 1 263; `include.many`, from 214 to 108 |

The times are of the morning of 2026-12-29. Before is a run of that morning with the published client and an earlier build of the gateway. Diesel and SeaORM took about the same in both runs, so the difference is of the changes.

### Opportunities

| | What to do | What it would improve | How it is known |
|---|---|---|---|
| **O1** | Decide when to ask for compressed answers. The gateway compresses the ones of 8 KB or more when the client accepts it, and this one always does (the features `gzip` and `brotli` of `reqwest`). In a fast network it is CPU in both sides; in a slow one it helps | The large answers | Read in the code. How much it costs here is not measured |

## The conditions

| | |
|---|---|
| Date | 2026-12-29 |
| Gateway | 9.50.0 |
| Program | lambdaorm-data-gateway-client 0.10.0 with the changes not published yet, Diesel 2.4.1, SeaORM 2.0.4 (Rust 1.99) |
| Database | PostgreSQL 17 (`postgres:17-alpine`) |
| Data | TPC-H, scale factor 1: 6 000 000 lines, 1 500 000 orders, 150 000 customers |
| Machine | Intel Core i7-14700HX (28 threads), 31 GB, Linux, Docker 29.1.3 |

The program has 2 CPU and 4 GB; the gateway and the database, 4 and 4 GB each. All of them have 10 connections to the database at most. The
rest is the same for all the languages: [the conditions](../README.md#the-conditions).

## Run it

```sh
./start --wait                          # everything, about 17 minutes
./start --only deep --wait              # only some queries
./start --only /diesel --wait            # only one variant
./start --sf 0.01 --quick --wait        # only check the results: its times say nothing
```

The options are the ones of [comparison/java](../java/README.md#run-it), and `./stop` stops it. The versions of the libraries are in
[Cargo.toml](app/Cargo.toml), and the program in [app](app).

## The queries

How each one is written. The one of λORM is a text, the same in every language, that the client runs:

```rust
let orders: Vec<Order> = client.execute_as("Orders.filter(p => p.orderKey <= last)", &json!({ "last": 40000 }), None).await?;
```

The ones of the ORMs are the ones of the program, in [app](app), without what it does with the rows. The names (`last`, `from`…) are the data of the query.

### read.find

500 orders, one call each, by their key.

λORM:

```js
Orders.filter(p => p.orderKey == key)
```

Diesel:

```rust
orders::table.find(key).select(Order::as_select()).first(db)?;
```

SeaORM:

```rust
order::Entity::find_by_id(key).one(db).await?;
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

Diesel:

```rust
lineitem::table.select(LineItem::as_select()).order((lineitem::order_key, lineitem::line_number)).limit(1000).load(db)?;
```

SeaORM:

```rust
line_item::Entity::find().order_by_asc(L::OrderKey).order_by_asc(L::LineNumber).limit(1000).all(db).await?;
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

Diesel:

```rust
let rows: Vec<(i32, i32, Decimal)> = lineitem::table
    .select((lineitem::order_key, lineitem::line_number, lineitem::extended_price))
    .order((lineitem::order_key, lineitem::line_number)).limit(100000).load(db)?;
```

SeaORM:

```rust
let rows: Vec<(i32, i32, Decimal)> = line_item::Entity::find()
    .order_by_asc(L::OrderKey).order_by_asc(L::LineNumber).limit(100000)
    .select_only().columns([L::OrderKey, L::LineNumber, L::ExtendedPrice])
    .into_tuple().all(db).await?;
```

### read.stream.1m

1 000 000 lines with their 16 columns, by batches.

λORM:

```js
LineItems.sort(p => [p.orderKey, p.lineNumber]).page(1, 1000000)
```

Diesel:

```rust
let query = lineitem::table.select(LineItem::as_select()).order((lineitem::order_key, lineitem::line_number)).limit(1000000);
for line in query.load_iter::<LineItem, PgRowByRowLoadingMode>(db)? { /* … */ }
```

SeaORM:

```rust
let mut rows = line_item::Entity::find().order_by_asc(L::OrderKey).order_by_asc(L::LineNumber).limit(1000000).stream(db).await?;
while let Some(line) = rows.try_next().await? { /* … */ }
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

Diesel:

```rust
lineitem::table
    .filter(lineitem::ship_date.le(until))
    .group_by((lineitem::return_flag, lineitem::line_status))
    .select((
        (lineitem::return_flag, lineitem::line_status),
        (
            sum(lineitem::quantity),
            sum(lineitem::extended_price),
            sum(sql::<Numeric>("l_extendedprice * (1 - l_discount)")),
            sum(sql::<Numeric>("l_extendedprice * (1 - l_discount) * (1 + l_tax)")),
            avg(lineitem::quantity),
            avg(lineitem::extended_price),
            avg(lineitem::discount),
            count_star(),
        ),
    ))
    .order((lineitem::return_flag, lineitem::line_status))
    .load(db)?;
```

SeaORM:

```rust
let net = || Expr::col(L::ExtendedPrice).mul(Expr::val(1).sub(Expr::col(L::Discount)));
line_item::Entity::find()
    .select_only()
    .columns([L::ReturnFlag, L::LineStatus])
    .column_as(L::Quantity.sum(), "sum_qty")
    .column_as(L::ExtendedPrice.sum(), "sum_base")
    .column_as(Func::sum(net()), "sum_disc")
    .column_as(Func::sum(net().mul(Expr::val(1).add(Expr::col(L::Tax)))), "sum_charge")
    .column_as(L::Quantity.avg(), "avg_qty")
    .column_as(L::ExtendedPrice.avg(), "avg_price")
    .column_as(L::Discount.avg(), "avg_disc")
    .column_as(Func::count(Expr::val(1)), "orders")
    .filter(L::ShipDate.lte(until))
    .group_by(L::ReturnFlag).group_by(L::LineStatus)
    .order_by_asc(L::ReturnFlag).order_by_asc(L::LineStatus)
    .into_tuple().all(db).await?;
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

Diesel:

```rust
lineitem::table
    .inner_join(orders::table)
    .inner_join(supplier::table.inner_join(nation::table.inner_join(region::table)))
    .filter(orders::order_date.ge(from).and(orders::order_date.lt(until)))
    .filter(region::name.eq(region))
    .group_by(nation::name)
    .select((nation::name, count_star(), sum(sql::<Numeric>("l_extendedprice * (1 - l_discount)"))))
    .order(nation::name)
    .load(db)?;
```

SeaORM:

```rust
// to::<A, B>() is the relation between two entities: <A as Related<B>>::to()
line_item::Entity::find()
    .select_only()
    .column(nation::Column::Name)
    .column_as(Func::count(Expr::val(1)), "lines")
    .column_as(Func::sum(net()), "total")
    .inner_join(order::Entity)
    .inner_join(supplier::Entity)
    .join(JoinType::InnerJoin, to::<supplier::Entity, nation::Entity>())
    .join(JoinType::InnerJoin, to::<nation::Entity, region::Entity>())
    .filter(O::OrderDate.gte(from).and(O::OrderDate.lt(until)))
    .filter(region::Column::Name.eq(region))
    .group_by(nation::Column::Name).order_by_asc(nation::Column::Name)
    .into_tuple().all(db).await?;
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

Diesel:

```rust
orders::table
    .group_by(orders::cust_key)
    .having(count_star().ge(least))
    .select((orders::cust_key, count_star(), sum(orders::total_price)))
    .load(db)?;
```

SeaORM:

```rust
order::Entity::find()
    .select_only().column(O::CustKey).column_as(Func::count(Expr::val(1)), "orders").column_as(O::TotalPrice.sum(), "total")
    .group_by(O::CustKey).having(Func::count(Expr::val(1)).gte(least))
    .into_tuple().all(db).await?;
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

Diesel:

```rust
lineitem::table
    .inner_join(orders::table.inner_join(customer::table.inner_join(nation::table)))
    .inner_join(part::table)
    .inner_join(supplier::table)
    .filter(lineitem::order_key.le(last))
    .select((lineitem::order_key, lineitem::line_number, orders::order_date, customer::name, nation::name, part::name, supplier::name,
        lineitem::extended_price))
    .load(db)?;
```

SeaORM:

```rust
line_item::Entity::find()
    .select_only()
    .columns([L::OrderKey, L::LineNumber]).column(O::OrderDate)
    .column_as(C::Name, "customer").column_as(nation::Column::Name, "nation")
    .column_as(part::Column::Name, "part").column_as(supplier::Column::Name, "supplier")
    .column(L::ExtendedPrice)
    .inner_join(order::Entity)
    .join(JoinType::InnerJoin, to::<order::Entity, customer::Entity>())
    .join(JoinType::InnerJoin, to::<customer::Entity, nation::Entity>())
    .inner_join(part::Entity)
    .inner_join(supplier::Entity)
    .filter(L::OrderKey.lte(last))
    .into_tuple().all(db).await?;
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

Diesel:

```rust
// the same as in join.detail, with
    .filter(orders::order_date.ge(from).and(orders::order_date.lt(until)))
    .filter(customer::mkt_segment.eq(segment).and(part::brand.eq(brand)))
```

SeaORM:

```rust
// the same as in join.detail, with
    .filter(O::OrderDate.gte(from).and(O::OrderDate.lt(until)))
    .filter(C::MktSegment.eq(segment).and(part::Column::Brand.eq(brand)))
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

Diesel:

```rust
let revenue = || sum(sql::<Numeric>("l_extendedprice * (1 - l_discount)"));
lineitem::table
    .inner_join(orders::table.inner_join(customer::table))
    .filter(customer::mkt_segment.eq(segment))
    .filter(orders::order_date.lt(day).and(lineitem::ship_date.gt(day)))
    .group_by((lineitem::order_key, orders::order_date, orders::ship_priority))
    .select((lineitem::order_key, orders::order_date, orders::ship_priority, revenue()))
    .order((revenue().desc(), orders::order_date))
    .limit(10)
    .load(db)?;
```

SeaORM:

```rust
line_item::Entity::find()
    .select_only()
    .column(L::OrderKey).columns([O::OrderDate, O::ShipPriority]).column_as(Func::sum(net()), "revenue")
    .inner_join(order::Entity)
    .join(JoinType::InnerJoin, to::<order::Entity, customer::Entity>())
    .filter(C::MktSegment.eq(segment).and(O::OrderDate.lt(day)).and(L::ShipDate.gt(day)))
    .group_by(L::OrderKey).group_by(O::OrderDate).group_by(O::ShipPriority)
    .order_by(Expr::col(Alias::new("revenue")), Sort::Desc).order_by_asc(O::OrderDate)
    .limit(10)
    .into_tuple().all(db).await?;
```

### include.one

10 000 orders with their customer.

Data: `last = 40000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.customer)
```

Diesel:

```rust
let rows: Vec<(Order, Customer)> = orders::table
    .inner_join(customer::table)
    .filter(orders::order_key.le(last))
    .select((Order::as_select(), Customer::as_select()))
    .load(db)?;
```

SeaORM:

```rust
order::Entity::find().filter(O::OrderKey.lte(last)).find_also_related(customer::Entity).all(db).await?;
```

### include.many

10 000 orders with their 40 000 lines.

Data: `last = 40000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
```

Diesel:

```rust
let orders = orders::table.filter(orders::order_key.le(last)).select(Order::as_select()).load(db)?;
let lines = LineItem::belonging_to(&orders).select(LineItem::as_select()).load(db)?.grouped_by(&orders);
let rows: Vec<(Order, Vec<LineItem>)> = orders.into_iter().zip(lines).collect();
```

SeaORM:

```rust
let orders = order::Entity::find().filter(O::OrderKey.lte(last)).all(db).await?;
let lines = orders.load_many(line_item::Entity, db).await?;
```

### include.lazy

500 orders, and the lines of each when they are used (LAZY).

Data: `last = 2000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
```

Diesel:

```rust
// it has no lazy relations: the program asks for the lines of each order
let orders = orders::table.filter(orders::order_key.le(last)).select(Order::as_select()).load(db)?;
for order in &orders {
    let lines = LineItem::belonging_to(order).select(LineItem::as_select()).load(db)?;
}
```

SeaORM:

```rust
// it has no lazy relations: the program asks for the lines of each order
let orders = order::Entity::find().filter(O::OrderKey.lte(last)).all(db).await?;
for order in &orders {
    let lines = line_item::Entity::find().filter(L::OrderKey.eq(order.order_key)).all(db).await?;
}
```

### include.lazy.batch

The same, with the lines of all the orders asked for together.

Data: `last = 2000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
```

Diesel:

```rust
// the same as in include.many
let lines = LineItem::belonging_to(&orders).select(LineItem::as_select()).load(db)?.grouped_by(&orders);
```

SeaORM:

```rust
// the same as in include.many
let lines = orders.load_many(line_item::Entity, db).await?;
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

Diesel:

```rust
// the nation and the region are there twice: the ones of the supplier are aliases
diesel::alias!(nation as from_nation: FromNation, region as from_region: FromRegion);

lineitem::table
    .inner_join(orders::table.inner_join(customer::table.inner_join(nation::table.inner_join(region::table))))
    .inner_join(part::table)
    .inner_join(supplier::table)
    .inner_join(from_nation.on(from_nation.field(nation::nation_key).eq(supplier::nation_key)))
    .inner_join(from_region.on(from_region.field(region::region_key).eq(from_nation.field(nation::region_key))))
    .filter(lineitem::order_key.le(last))
    .select((
        (lineitem::all_columns, orders::all_columns, customer::all_columns, nation::all_columns, region::all_columns),
        (part::all_columns, supplier::all_columns, from_nation.fields(nation::all_columns), from_region.fields(region::all_columns)),
    ))
    .load(db)?;
```

SeaORM:

```rust
// a statement for each relation. all() takes the rows out of their Option, and the program puts the levels together
let lines = line_item::Entity::find().filter(L::OrderKey.lte(last)).all(db).await?;
let orders = all(lines.load_one(order::Entity, db).await?)?;
let customers = all(orders.load_one(customer::Entity, db).await?)?;
let nations = all(customers.load_one(nation::Entity, db).await?)?;
let regions = all(nations.load_one(region::Entity, db).await?)?;
let parts = all(lines.load_one(part::Entity, db).await?)?;
let suppliers = all(lines.load_one(supplier::Entity, db).await?)?;
let supplier_nations = all(suppliers.load_one(nation::Entity, db).await?)?;
let supplier_regions = all(supplier_nations.load_one(region::Entity, db).await?)?;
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

Diesel:

```rust
let found: Vec<(Customer, (Nation, Region))> = customer::table
    .inner_join(nation::table.inner_join(region::table))
    .filter(customer::cust_key.le(last))
    .select((Customer::as_select(), (Nation::as_select(), Region::as_select())))
    .load(db)?;
let (customers, nations): (Vec<_>, Vec<_>) = found.into_iter().unzip();
let orders = Order::belonging_to(&customers).select(Order::as_select()).load(db)?;
let lines = LineItem::belonging_to(&orders)
    .inner_join(part::table)
    .inner_join(supplier::table)
    .select((LineItem::as_select(), (Part::as_select(), Supplier::as_select())))
    .load::<(LineItem, (Part, Supplier))>(db)?
    .grouped_by(&orders);
let orders = orders.into_iter().zip(lines).collect::<Vec<_>>().grouped_by(&customers);
let rows: Vec<_> = customers.into_iter().zip(nations).zip(orders).collect();
```

SeaORM:

```rust
// the loaders work on a flat list, and the program gives the rows back to their parents
let customers = customer::Entity::find().filter(C::CustKey.lte(last)).all(db).await?;
let orders: Vec<_> = customers.load_many(order::Entity, db).await?.into_iter().flatten().collect();
let lines: Vec<_> = orders.load_many(line_item::Entity, db).await?.into_iter().flatten().collect();
let parts = lines.load_one(part::Entity, db).await?;
let suppliers = lines.load_one(supplier::Entity, db).await?;
let nations = all(customers.load_one(nation::Entity, db).await?)?;
let regions = nations.load_one(region::Entity, db).await?;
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

Diesel:

```rust
let suppliers = supplier::table.filter(supplier::supp_key.le(last)).select(Supplier::as_select()).load(db)?;
let lines = LineItem::belonging_to(&suppliers)
    .inner_join(part::table)
    .inner_join(orders::table.inner_join(customer::table.inner_join(nation::table.inner_join(region::table))))
    .select((
        LineItem::as_select(),
        (Part::as_select(), Order::as_select(), Customer::as_select(), Nation::as_select(), Region::as_select()),
    ))
    .load::<(LineItem, (Part, Order, Customer, Nation, Region))>(db)?
    .grouped_by(&suppliers);
```

SeaORM:

```rust
let suppliers = supplier::Entity::find().filter(supplier::Column::SuppKey.lte(last)).all(db).await?;
let lines: Vec<_> = suppliers.load_many(line_item::Entity, db).await?.into_iter().flatten().collect();
let parts = lines.load_one(part::Entity, db).await?;
let orders = all(lines.load_one(order::Entity, db).await?)?;
let customers = all(orders.load_one(customer::Entity, db).await?)?;
let nations = all(customers.load_one(nation::Entity, db).await?)?;
let regions = nations.load_one(region::Entity, db).await?;
```

### The queries of the concurrency

Each caller runs these five, one after the other, with another key each time.

**Order with its customer and lines**

λORM:

```js
Orders.filter(p => p.orderKey == key).include(p => [p.customer, p.lineItems])
```

Diesel:

```rust
let (order, customer) = orders::table
    .inner_join(customer::table)
    .filter(orders::order_key.eq(key))
    .select((Order::as_select(), Customer::as_select()))
    .first(db)?;
let lines = LineItem::belonging_to(&order).select(LineItem::as_select()).load(db)?;
```

SeaORM:

```rust
let order = order::Entity::find_by_id(key).find_also_related(customer::Entity).one(db).await?;
let lines = line_item::Entity::find().filter(L::OrderKey.eq(key)).all(db).await?;
```

**Last 20 orders of a customer**

λORM:

```js
Orders.filter(p => p.custKey == key).sort(p => [desc(p.orderDate), p.orderKey]).page(1, 20)
```

Diesel:

```rust
orders::table
    .filter(orders::cust_key.eq(key))
    .order((orders::order_date.desc(), orders::order_key))
    .limit(20)
    .select(Order::as_select())
    .load(db)?;
```

SeaORM:

```rust
order::Entity::find().filter(O::CustKey.eq(key)).order_by_desc(O::OrderDate).order_by_asc(O::OrderKey).limit(20).all(db).await?;
```

**Totals of a customer by state**

λORM:

```js
Orders
  .filter(p => p.custKey == key)
  .map(p => ({ status: p.orderStatus, orders: count(1), total: sum(p.totalPrice) }))
```

Diesel:

```rust
orders::table
    .filter(orders::cust_key.eq(key))
    .group_by(orders::order_status)
    .select((orders::order_status, count_star(), sum(orders::total_price)))
    .load(db)?;
```

SeaORM:

```rust
order::Entity::find()
    .select_only().column(O::OrderStatus).column_as(Func::count(Expr::val(1)), "orders").column_as(O::TotalPrice.sum(), "total")
    .filter(O::CustKey.eq(key)).group_by(O::OrderStatus)
    .into_tuple().all(db).await?;
```

**Lines of an order with the name of their part**

λORM:

```js
LineItems
  .filter(p => p.orderKey == key)
  .map(p => ({ lineNumber: p.lineNumber, part: p.part.name, quantity: p.quantity, extendedPrice: p.extendedPrice }))
```

Diesel:

```rust
lineitem::table
    .inner_join(part::table)
    .filter(lineitem::order_key.eq(key))
    .select((lineitem::line_number, part::name, lineitem::quantity, lineitem::extended_price))
    .load(db)?;
```

SeaORM:

```rust
line_item::Entity::find()
    .select_only().column(L::LineNumber).column(part::Column::Name).columns([L::Quantity, L::ExtendedPrice])
    .inner_join(part::Entity)
    .filter(L::OrderKey.eq(key))
    .into_tuple().all(db).await?;
```

**The whole tree of a customer, 4 levels**

λORM:

```js
Customers
  .filter(p => p.custKey == key)
  .include(p => [p.nation.include(n => n.region), p.orders.include(o => o.lineItems.include(l => [l.part, l.supplier]))])
```

Diesel:

```rust
// the same as in deep.tree, with
    .filter(customer::cust_key.eq(key))
```

SeaORM:

```rust
// the same as in deep.tree, with
    .filter(C::CustKey.eq(key))
```
