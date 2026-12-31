# Test: λORM without the gateway against Diesel

## Goal

λORM can also be a library of a program in **Rust** (the crate `lambdaorm`). This test compares it with Diesel **inside the same program**: without HTTP,
without the gateway, and with the same queries, data, CPU and memory as [the test of Rust](../rust/README.md). So it says which part of the
time of λORM is its own, and which one is of the way through the gateway.

| Variant | What it is | The way of a query |
|---|---|---|
| `lambdaorm` | λORM as a library: queries of λORM, whose values become structs | program → PostgreSQL |
| `diesel` | Diesel, with `libpq` and a pool of `r2d2` | program → PostgreSQL |

Both have 10 connections and give the same structs.

## Results

Runs of 2026-12-31, in the morning, with the published λORM, 0.3.11, and the machine free. Times in **milliseconds, the median: less is better**. The column *by the gateway* is of the test of
Rust, with the gateway 9.52.1 and the client 0.13.0: another run, on the same machine and data.

### By type of query

The geometric mean of the queries of each type, and between brackets the lowest and the highest.

| Type of query | What it is | λORM / Diesel | By the gateway / Diesel |
| --- | --- | ---: | ---: |
| Reads | one call for each row, or a few rows | **1.2×** (1.0 to 1.4) | 2.2× (1.3 to 3.6) |
| Heavy queries | 100 000 rows, and 1 000 000 by batches | **1.2×** (0.9 to 1.5) | 1.0× (0.8 to 1.4) |
| Groups | totals: the database does the work | **1.0×** (1.0 to 1.0) | 1.0× (1.0 to 1.0) |
| Joins | flat rows with columns of several tables | **1.0×** (1.0 to 1.1) | 1.1× (1.0 to 1.1) |
| Includes | entities with one relation | **0.9×** (0.4 to 1.4) | 1.1× (0.5 to 1.7) |
| Includes of many levels | entities with relations of 4 and 5 levels | **1.0×** (0.7 to 1.5) | 0.9× (0.6 to 1.5) |

### What they say

- **Without the gateway, λORM takes about the same time as Diesel**: the same in the groups and the joins, and 1.4 times as long in 1 000 rows.
- **In the chains of relations to one, λORM is faster** (0.7× in `deep.chain` and `deep.five`): it reads each customer, nation or part once, and a JOIN brings them again in
  each row. In the trees of lists Diesel is faster (1.5× and 1.3×).
- **What the gateway costs is in the small calls**: `read.find` takes 35.4 ms by the gateway and 11.2 without it. In the large reads it costs little, and nothing in `read.columns.100k` and `read.stream.1m`,
  that are faster by the gateway: it decodes the rows of PostgreSQL in its own processors.
- **In the includes the gateway costs little or nothing**, now that the jumps of some 40 ms are gone (since 9.51.0): `deep.tree.100` takes the same, and `include.one` 32 ms against 26.
- **Diesel needs less memory**: with 100 000 rows, 122 MB against 271. λORM makes a value for each cell, and then the structs.
- **1 000 000 rows by batches are its weak point** (1.5×). It was near 3 times before asking the cursor for several batches at once.
- **Concurrency:** from 8 callers on, λORM answers some 50 % more calls than Diesel, that has the database at its limit. By the gateway there are even more, because the work of λORM is
  on the processors of the gateway, and not on the 2 of the program.

### Reads

| Query | What it reads | λORM | Diesel | λORM / Diesel | λORM by the gateway | MB: λORM / Diesel |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 500 orders, one call each, by their key | 11.2 | 9.2 | 1.2× | 35.4 | 26.0 / 18.0 |
| `read.rows.1k` | 1 000 lines with their 16 columns | 2.1 | 1.5 | 1.4× | 3.6 | 29.0 / 18.0 |
| `read.rows.10k` | 10 000 lines with their 16 columns | 15.1 | 14.9 | 1.0× | 17.6 | 51.0 / 28.0 |

### Heavy queries

| Query | What it reads | λORM | Diesel | λORM / Diesel | λORM by the gateway | MB: λORM / Diesel |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| `read.rows.100k` | 100 000 lines with their 16 columns | 143 | 158 | 0.9× | 175 | 271 / 122 |
| `read.columns.100k` | 100 000 lines with 3 columns | 49.6 | 41.4 | 1.2× | 30.1 | 65.0 / 28.0 |
| `read.stream.1m` | 1 000 000 lines with their 16 columns, by batches | 1 458 | 955 | 1.5× | 1 291 | 41.0 / 18.0 |

### Groups

| Query | What it reads | λORM | Diesel | λORM / Diesel | λORM by the gateway | MB: λORM / Diesel |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| `group.pricing` | Q1 of TPC-H: 10 totals of 5 900 000 lines, in 4 groups | 1 245 | 1 257 | 1.0× | 1 264 | 26.0 / 18.0 |
| `group.join` | the sales of a year by the nation of the supplier: 5 tables, 5 groups | 2 264 | 2 223 | 1.0× | 2 229 | 26.0 / 18.0 |
| `group.many` | the totals of the customers with 10 orders or more: some 77 000 groups | 430 | 440 | 1.0× | 424 | 50.0 / 26.0 |

### Joins

| Query | What it reads | λORM | Diesel | λORM / Diesel | λORM by the gateway | MB: λORM / Diesel |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| `join.detail` | 20 000 lines with columns of 6 tables, in flat rows | 79.9 | 74.9 | 1.1× | 85.7 | 64.0 / 32.0 |
| `join.filter` | the lines of a month, a segment and a brand: the filters are of other tables | 64.1 | 66.2 | 1.0× | 73.0 | 27.0 / 18.0 |
| `join.top` | Q3 of TPC-H: the 10 orders not sent yet with the highest revenue | 200 | 202 | 1.0× | 207 | 26.0 / 18.0 |

### Includes

| Query | What it reads | λORM | Diesel | λORM / Diesel | λORM by the gateway | MB: λORM / Diesel |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| `include.one` | 10 000 orders with their customer | 25.7 | 24.8 | 1.0× | 32.2 | 82.0 / 34.0 |
| `include.many` | 10 000 orders with their 40 000 lines | 95.0 | 78.8 | 1.2× | 97.9 | 180 / 60.0 |
| `include.lazy` | 500 orders, and the lines of each when they are used (LAZY) | 5.5 | 13.3 | 0.4× | 7.1 | 33.0 / 19.0 |
| `include.lazy.batch` | the same, with the lines of all the orders asked for together | 5.9 | 4.1 | 1.4× | 6.8 | 35.0 / 20.0 |

### Includes of many levels

| Query | What it reads | λORM | Diesel | λORM / Diesel | λORM by the gateway | MB: λORM / Diesel |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| `deep.chain` | 10 000 lines with their order, customer, part and supplier, up to the regions: 4 levels to one | 86.2 | 119 | 0.7× | 84.9 | 133 / 76.0 |
| `deep.tree.100` | 100 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 13 000 objects | 33.8 | 23.1 | 1.5× | 34.4 | 60.0 / 27.0 |
| `deep.tree.1k` | 1 000 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 130 000 objects | 310 | 236 | 1.3× | 288 | 391 / 104 |
| `deep.five` | 20 suppliers with their 12 000 lines, the part, the order, its customer, nation and region: 5 levels | 129 | 184 | 0.7× | 114 | 139 / 64.0 |

### Concurrency

Calls per second: here **more is better**. All call five small queries, each one with its key.

| Callers | λORM | Diesel | λORM: p95 | Diesel: p95 | λORM by the gateway |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 3 280 | 2 287 | 1.2 ms | 2.0 ms | 1 704 |
| 8 | 7 957 | 5 315 | 3.8 ms | 4.0 ms | 10 195 |
| 32 | 7 814 | 5 155 | 8.0 ms | 50.3 ms | 11 788 |
| 128 | 7 690 | 5 144 | 22.5 ms | 170.0 ms | 11 535 |

## Why Diesel is so fast

- **It reads each column from the bytes of PostgreSQL straight into the field of the struct**, by its position. There is no value in between, no name of a column, and no JSON.
- **The types and the shape of the SQL are known when it is compiled**: running it only writes the text, and the statement stays prepared in its connection.
- **It is a thin layer on `libpq`**, synchronous, without tasks. On the other side, a query blocks its thread.

λORM knows the query only when it runs, and not the types of the program: it makes an object for each row, that is what gives the same answer to all the languages.
The program pays for it with more code: the tables, the joins and the grouping of the children are written by hand ([the queries of each one](../rust/README.md#the-queries)).

## How a query is written

```rust
// λORM: any query is a text, and its values become the structs of the program
let mut orm = Orm::new();
orm.init("lambdaORM.yaml")?;
let found = orm.execute("Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)", data, &QueryOptions::stage("default")).await?;

// Diesel: two statements, and their rows grouped
let orders = orders::table.filter(orders::order_key.le(last)).select(Order::as_select()).load(db)?;
let lines = LineItem::belonging_to(&orders).select(LineItem::as_select()).load(db)?.grouped_by(&orders);
```

The program is the one of [`../rust/app`](../rust/app/src): `with_orm.rs` and `with_diesel.rs`.

## Bugs and opportunities

| | What | Why |
|---|---|---|
| Done | The streams of PostgreSQL ask for up to 8 batches at once, and prepare the `FETCH` only once | it was two trips for each 1 000 rows |
| Done in 0.3.9, not measured in this test | `execute_as::<T>()`: the rows straight into the structs, without the values in between | a program has to convert each value, as `with_orm.rs` does with 60 lines; and it is most of the memory |
| Opportunity | Ask for the next batches of a stream while the program uses the ones it has | the database and the program wait for each other |
| Opportunity | Export `Value` from `lambdaorm` | a program needs also the crate `h3lp`, with the same version |

## Run it

```sh
./start            # all; --only read.rows for some, --quick only checks the rows
```

It uses the data of the other tests of comparison, and the published `lambdaorm` 0.3.11.
**The machine has to be free**: with another build running, the same query took up to 5 times as long.
