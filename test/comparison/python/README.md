# Test: λORM with its client of Python, and SQLAlchemy

## Goal

Compares ways to read the same PostgreSQL from **Python**, with the same queries, the same data and the same CPU and memory for the
program:

| Variant | What it is | The way of a query |
|---|---|---|
| `client` | λORM with its client: queries of λORM, read into dataclasses | program → HTTP → gateway → PostgreSQL |
| `sqlalchemy` | SQLAlchemy, on `psycopg` | program → PostgreSQL |

[The queries](#the-queries) are the same in all the languages, so the results can also be compared
[between languages](../README.md).

## Results

Runs of 2026-12-29. The gateway and the client have changes that **are not published yet** (the branches `feature/clients-performance` of data-gateway and
`feature/java-performance` of lambdaorm-rust): with the published ones, `./start` gives other times. What changed is in [Done](#done-in-the-branch-not-published).

Times in **milliseconds, the median: less is better**. `λORM / SQLAlchemy` is how many
times the time of SQLAlchemy: `2.0×` is the double, `0.5×` the half.

### By type of query

The geometric mean of the queries of each type, and between brackets the lowest and the highest.

| Type of query | What it is | λORM / SQLAlchemy |
| --- | --- | ---: |
| [Reads](#reads) | one call for each row, or a few rows | **0.9×** (0.5 to 1.4) |
| [Heavy queries](#heavy-queries) | 100 000 rows, and 1 000 000 by batches | **0.8×** (0.8 to 1.0) |
| [Groups](#groups) | totals: the database does the work | **1.0×** (0.9 to 1.0) |
| [Joins](#joins) | flat rows with columns of several tables | **1.2×** (1.0 to 1.4) |
| [Includes](#includes) | entities with one relation | **0.5×** (0.2 to 0.9) |
| [Includes of many levels](#includes-of-many-levels) | entities with relations of 4 and 5 levels | **0.7×** (0.5 to 1.0) |

In [concurrency](#concurrency), how many times the calls per second of the ORM: here **more is better** for λORM.

| Callers | λORM / SQLAlchemy |
| ---: | ---: |
| 1 | 1.9× |
| 8 | 3.1× |
| 32 | 3.2× |
| 128 | 3.2× |

### What they say

- **The includes are where λORM wins the most**: from 0.2 to 1.0 times the time of SQLAlchemy. `deep.tree.1k`, with 130 000 objects, takes 0.8 seconds against 1.7. The database and the
  gateway put the tree together, and the program only makes its objects.
- **`read.find` takes half the time**, with the connections that the client keeps open: 0.15 ms each call.
- **The reads of whole rows are about the same or faster**: 0.8 times in 100 000 rows and in the million by batches. With 1 000 rows SQLAlchemy is faster (1.4×). In Python most of the time
  goes in making the objects, in both.
- **N+1:** in `include.lazy`, the 504 statements of SQLAlchemy take 7 times as long as the request of λORM. With the lines of all the orders together, they are about the same.
- **`join.detail`** is the worst of the joins (1.4×): SQLAlchemy gives light rows there, and λORM makes a dataclass with its date from the text.
- **When the database does the work, both are about the same**: the groups, `join.filter` and `join.top`.
- **Concurrency:** λORM answers from 1.9 to 3.2 times as many calls. Both stop growing at 8 callers, because the threads share the GIL.
- **λORM needs less memory in all the queries**: 29 MB against 105 in `read.stream.1m`.

### Reads

| Query | What it reads | λORM | SQLAlchemy | λORM / SQLAlchemy |
| --- | --- | ---: | ---: | ---: |
| [`read.find`](#readfind) | 500 orders, one call each, by their key | 75.7 | 145 | 0.5× |
| [`read.rows.1k`](#readrows1k-readrows10k-and-readrows100k) | 1 000 lines with their 16 columns | 6.8 | 5.0 | 1.4× |
| [`read.rows.10k`](#readrows1k-readrows10k-and-readrows100k) | 10 000 lines with their 16 columns | 58.6 | 59.2 | 1.0× |

### Heavy queries

| Query | What it reads | λORM | SQLAlchemy | λORM / SQLAlchemy |
| --- | --- | ---: | ---: | ---: |
| [`read.rows.100k`](#readrows1k-readrows10k-and-readrows100k) | 100 000 lines with their 16 columns | 592 | 773 | 0.8× |
| [`read.columns.100k`](#readcolumns100k) | 100 000 lines with 3 columns | 118 | 117 | 1.0× |
| [`read.stream.1m`](#readstream1m) | 1 000 000 lines with their 16 columns, by batches | 5 644 | 7 102 | 0.8× |

### Groups

| Query | What it reads | λORM | SQLAlchemy | λORM / SQLAlchemy |
| --- | --- | ---: | ---: | ---: |
| [`group.pricing`](#grouppricing) | Q1 of TPC-H: 10 totals of 5 900 000 lines, in 4 groups | 1 268 | 1 250 | 1.0× |
| [`group.join`](#groupjoin) | the sales of a year by the nation of the supplier: 5 tables, 5 groups | 2 276 | 2 269 | 1.0× |
| [`group.many`](#groupmany) | the totals of the customers with 10 orders or more: some 77 000 groups | 504 | 542 | 0.9× |

### Joins

| Query | What it reads | λORM | SQLAlchemy | λORM / SQLAlchemy |
| --- | --- | ---: | ---: | ---: |
| [`join.detail`](#joindetail) | 20 000 lines with columns of 6 tables, in flat rows | 132 | 98.0 | 1.4× |
| [`join.filter`](#joinfilter) | the lines of a month, a segment and a brand: the filters are of other tables | 75.1 | 67.9 | 1.1× |
| [`join.top`](#jointop) | Q3 of TPC-H: the 10 orders not sent yet with the highest revenue | 200 | 195 | 1.0× |

### Includes

| Query | What it reads | λORM | SQLAlchemy | λORM / SQLAlchemy |
| --- | --- | ---: | ---: | ---: |
| [`include.one`](#includeone) | 10 000 orders with their customer | 81.1 | 116 | 0.7× |
| [`include.many`](#includemany) | 10 000 orders with their 40 000 lines | 326 | 506 | 0.6× |
| [`include.lazy`](#includelazy) | 500 orders, and the lines of each when they are used (LAZY) | 17.5 | 116 | 0.2× |
| [`include.lazy.batch`](#includelazybatch) | the same, with the lines of all the orders asked for together | 16.1 | 18.4 | 0.9× |

### Includes of many levels

| Query | What it reads | λORM | SQLAlchemy | λORM / SQLAlchemy |
| --- | --- | ---: | ---: | ---: |
| [`deep.chain`](#deepchain) | 10 000 lines with their order, customer, part and supplier, up to the regions: 4 levels to one | 339 | 339 | 1.0× |
| [`deep.tree.100`](#deeptree100-and-deeptree1k) | 100 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 13 000 objects | 75.3 | 130 | 0.6× |
| [`deep.tree.1k`](#deeptree100-and-deeptree1k) | 1 000 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 130 000 objects | 774 | 1 677 | 0.5× |
| [`deep.five`](#deepfive) | 20 suppliers with their 12 000 lines, the part, the order, its customer, nation and region: 5 levels | 320 | 356 | 0.9× |

### Concurrency

A mix of 5 small queries from several callers at the same time (threads, with the GIL). **Calls per second: more is better.**

| Callers | λORM | SQLAlchemy | λORM: p50 / p95 | SQLAlchemy: p50 / p95 |
| ---: | ---: | ---: | ---: | ---: |
| 1 | 1 174 | 624 | 0.5 / 2.7 ms | 0.7 / 5.3 ms |
| 8 | 2 667 | 851 | 2.3 / 7.3 ms | 7.5 / 20.3 ms |
| 32 | 2 683 | 842 | 10.8 / 23.6 ms | 9.8 / 24.8 ms |
| 128 | 2 626 | 832 | 44.1 / 93.9 ms | 10.0 / 25.5 ms |

No call failed, and none gave another result under the load.

### Trips, CPU and memory

Of one execution. The trips are the requests to the gateway, or the statements that the ORM sends. **The CPU adds the one of the program, the
gateway and the database.** `MB` is the highest memory of the program.

| Query | λORM: trips | SQLAlchemy: trips | λORM: CPU (ms) | SQLAlchemy: CPU (ms) | λORM: MB | SQLAlchemy: MB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 500 | 500 | 88.5 | 155 | 27.0 | 61.0 |
| `read.rows.1k` | 1 | 1 | 7.3 | 6.6 | 29.0 | 63.0 |
| `read.rows.10k` | 1 | 1 | 84.4 | 65.5 | 46.0 | 82.0 |
| `read.rows.100k` | 1 | 1 | 962 | 818 | 204 | 266 |
| `read.columns.100k` | 1 | 1 | 181 | 129 | 65.0 | 98.0 |
| `read.stream.1m` | 1 | 1 | 9 419 | 7 408 | 29.0 | 105 |
| `group.pricing` | 1 | 1 | 3 853 | 3 794 | 27.0 | 61.0 |
| `group.join` | 1 | 1 | 2 356 | 2 326 | 27.0 | 61.0 |
| `group.many` | 1 | 1 | 1 128 | 1 149 | 55.0 | 90.0 |
| `join.detail` | 1 | 1 | 322 | 235 | 50.0 | 79.0 |
| `join.filter` | 1 | 1 | 216 | 186 | 28.0 | 62.0 |
| `join.top` | 1 | 1 | 568 | 557 | 27.0 | 61.0 |
| `include.one` | 1 | 1 | 112 | 120 | 52.0 | 95.0 |
| `include.many` | 1 | 21 | 434 | 527 | 119 | 153 |
| `include.lazy` | 1 | 504 | 20.4 | 125 | 32.0 | 66.0 |
| `include.lazy.batch` | 1 | 3 | 19.3 | 22.2 | 32.0 | 67.0 |
| `deep.chain` | 1 | 1 | 419 | 425 | 123 | 149 |
| `deep.tree.100` | 1 | 4 | 96.1 | 137 | 47.0 | 84.0 |
| `deep.tree.1k` | 1 | 23 | 1 056 | 1 746 | 199 | 222 |
| `deep.five` | 1 | 2 | 413 | 484 | 113 | 155 |

## How each one reads

- **SQLAlchemy** reads the relations to one with `joinedload`, and the ones to many with `selectinload`: a statement for each 500 parents. `include.lazy` uses its lazy
  relations, that read the lines when they are used.
- **The client of λORM keeps its connections open**, up to 64 without a request for each host. The published one opens a connection for each request.
- **The program makes the dataclasses** of the client from each row, and their dates from the text.
- **The threads share the GIL**: only one runs Python at a time, so the calls per second do not grow with the callers.

## Bugs and opportunities

Found with this test and reading the code of the client, to work on them later. **What each one would gain is not measured**, unless it says so.

### Bugs

None found: all the results are the expected ones, and no call failed.

### Done in the branch, not published

| What | What it gave |
|---|---|
| The connections stay open and are used again. `urllib` opened and closed one for each request | `read.find`, from 263 ms to 75.7 (SQLAlchemy, from 183 to 145); with 32 callers, from 1 699 calls per second to 2 683 (SQLAlchemy, from 786 to 842) |

Before is the run of the same morning with the published client and an earlier build of the gateway. SQLAlchemy took from 0.6 to 0.8 times as long in the second one, because the machine was less busy: in the reads of many rows, what λORM gained is no more than that.

### Opportunities

The first ones are the ones that should give the most.

| | What to do | What it would improve | How it is known |
|---|---|---|---|
| **O1** | Make the dataclasses in the client, with their dates and their relations. Today `factory` receives a `dict` and the program writes a `__post_init__` in each class | The use of the client, and the reads | Seen writing this program |
| **O2** | Use `orjson` when it is installed, instead of `json` | All that brings rows, until the binary format | A supposition: it has to be measured |
| **O3** | Read the rows in binary (`application/vnd.lambdaorm.rows`, `docs/ROWS_FORMAT.md` of the branch of data-gateway), straight into the dataclasses. The gateway of the branch already sends it: the names of the columns go once, and so does an object that is in several rows. The client of Java does it. **It may not be worth it here**: `json` is written in C, and a reader of the binary format written in Python would probably be slower: it needs an extension, or one in Rust shared with the other clients | All that brings rows, and the includes the most | A supposition: it has to be measured |

## The conditions

| | |
|---|---|
| Date | 2026-12-29 |
| Gateway | 9.49.0 with the changes of the branch |
| Program | lambdaorm-data-gateway-client 0.5.0 with the changes of the branch, SQLAlchemy 2.1.10 with psycopg 3.3.11 (Python 3.12) |
| Database | PostgreSQL 17 (`postgres:17-alpine`) |
| Data | TPC-H, scale factor 1: 6 000 000 lines, 1 500 000 orders, 150 000 customers |
| Machine | Intel Core i7-14700HX (28 threads), 31 GB, Linux, Docker 29.1.3 |

The program has 2 CPU and 4 GB; the gateway and the database, 4 and 4 GB each. All of them have 10 connections to the database at most. The
rest is the same for all the languages: [the conditions](../README.md#the-conditions).

## Run it

```sh
./start --wait                          # everything, about 16 minutes
./start --only deep --wait              # only some queries
./start --only /sqlalchemy --wait        # only one variant
./start --sf 0.01 --quick --wait        # only check the results: its times say nothing
```

The options are the ones of [comparison/java](../java/README.md#run-it), and `./stop` stops it. The versions of the libraries are in
[Dockerfile](app/Dockerfile), and the program in [app](app).

## The queries

How each one is written. The one of λORM is a text, the same in every language, that the client runs:

```python
orders = client.execute("Orders.filter(p => p.orderKey <= last)", {"last": 40000}, factory=lambda row: Order(**row))
```

The ones of the ORMs are the ones of the program, in [app](app), without what it does with the rows. The names (`last`, `from`…) are the data of the query.

### read.find

500 orders, one call each, by their key.

λORM:

```js
Orders.filter(p => p.orderKey == key)
```

SQLAlchemy:

```python
session.get(Order, key)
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

SQLAlchemy:

```python
session.scalars(select(LineItem).order_by(LineItem.orderKey, LineItem.lineNumber).limit(1000)).all()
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

SQLAlchemy:

```python
session.execute(select(LineItem.orderKey, LineItem.lineNumber, LineItem.extendedPrice)
                .order_by(LineItem.orderKey, LineItem.lineNumber).limit(100000)).all()
```

### read.stream.1m

1 000 000 lines with their 16 columns, by batches.

λORM:

```js
LineItems.sort(p => [p.orderKey, p.lineNumber]).page(1, 1000000)
```

SQLAlchemy:

```python
query = select(LineItem).order_by(LineItem.orderKey, LineItem.lineNumber).limit(1000000)
for batch in session.scalars(query, execution_options={'yield_per': 10000}).partitions():
    ...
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

SQLAlchemy:

```python
net = LineItem.extendedPrice * (1 - LineItem.discount)
session.execute(
    select(LineItem.returnFlag, LineItem.lineStatus, func.sum(LineItem.quantity).label('sumQty'),
           func.sum(LineItem.extendedPrice).label('sumBase'), func.sum(net).label('sumDisc'),
           func.sum(net * (1 + LineItem.tax)).label('sumCharge'), func.avg(LineItem.quantity).label('avgQty'),
           func.avg(LineItem.extendedPrice).label('avgPrice'), func.avg(LineItem.discount).label('avgDisc'),
           func.count().label('orders'))
    .where(LineItem.shipDate <= until)
    .group_by(LineItem.returnFlag, LineItem.lineStatus).order_by(LineItem.returnFlag, LineItem.lineStatus)).all()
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

SQLAlchemy:

```python
session.execute(
    select(Nation.name, func.count().label('lines'), func.sum(net).label('total'))
    .join(LineItem.order).join(LineItem.supplier).join(Supplier.nation).join(Nation.region)
    .where(Order.orderDate >= from_, Order.orderDate < until, Region.name == region)
    .group_by(Nation.name).order_by(Nation.name)).all()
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

SQLAlchemy:

```python
session.execute(
    select(Order.custKey, func.count().label('orders'), func.sum(Order.totalPrice).label('total'))
    .group_by(Order.custKey).having(func.count() >= least)).all()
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

SQLAlchemy:

```python
session.execute(
    select(LineItem.orderKey, LineItem.lineNumber, Order.orderDate, Customer.name.label('customer'), Nation.name.label('nation'),
           Part.name.label('part'), Supplier.name.label('supplier'), LineItem.extendedPrice)
    .join(LineItem.order).join(Order.customer).join(Customer.nation).join(LineItem.part).join(LineItem.supplier)
    .where(LineItem.orderKey <= last)).all()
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

SQLAlchemy:

```python
# the same as in join.detail, with
    .where(Order.orderDate >= from_, Order.orderDate < until, Customer.mktSegment == segment, Part.brand == brand)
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

SQLAlchemy:

```python
revenue = func.sum(net).label('revenue')
session.execute(
    select(LineItem.orderKey, Order.orderDate, Order.shipPriority, revenue).join(LineItem.order).join(Order.customer)
    .where(Customer.mktSegment == segment, Order.orderDate < day, LineItem.shipDate > day)
    .group_by(LineItem.orderKey, Order.orderDate, Order.shipPriority)
    .order_by(desc(revenue), Order.orderDate).limit(10)).all()
```

### include.one

10 000 orders with their customer.

Data: `last = 40000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.customer)
```

SQLAlchemy:

```python
session.scalars(select(Order).where(Order.orderKey <= last).options(joinedload(Order.customer))).all()
```

### include.many

10 000 orders with their 40 000 lines.

Data: `last = 40000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
```

SQLAlchemy:

```python
session.scalars(select(Order).where(Order.orderKey <= last).options(selectinload(Order.lineItems))).all()
```

### include.lazy

500 orders, and the lines of each when they are used (LAZY).

Data: `last = 2000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
```

SQLAlchemy:

```python
for order in session.scalars(select(Order).where(Order.orderKey <= last)).all():
    order.lineItems     # it is read here
```

### include.lazy.batch

The same, with the lines of all the orders asked for together.

Data: `last = 2000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
```

SQLAlchemy:

```python
session.scalars(select(Order).where(Order.orderKey <= last).options(selectinload(Order.lineItems))).all()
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

SQLAlchemy:

```python
session.scalars(
    select(LineItem).where(LineItem.orderKey <= last).options(
        joinedload(LineItem.order).joinedload(Order.customer).joinedload(Customer.nation).joinedload(Nation.region),
        joinedload(LineItem.part),
        joinedload(LineItem.supplier).joinedload(Supplier.nation).joinedload(Nation.region))).all()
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

SQLAlchemy:

```python
session.scalars(
    select(Customer).where(Customer.custKey <= last).options(
        joinedload(Customer.nation).joinedload(Nation.region),
        selectinload(Customer.orders).selectinload(Order.lineItems)
        .options(joinedload(LineItem.part), joinedload(LineItem.supplier)))).all()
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

SQLAlchemy:

```python
session.scalars(
    select(Supplier).where(Supplier.suppKey <= last).options(
        selectinload(Supplier.lineItems).options(
            joinedload(LineItem.part),
            joinedload(LineItem.order).joinedload(Order.customer).joinedload(Customer.nation).joinedload(Nation.region)))).all()
```

### The queries of the concurrency

Each caller runs these five, one after the other, with another key each time.

**Order with its customer and lines**

λORM:

```js
Orders.filter(p => p.orderKey == key).include(p => [p.customer, p.lineItems])
```

SQLAlchemy:

```python
session.scalars(select(Order).where(Order.orderKey == key)
                .options(joinedload(Order.customer), selectinload(Order.lineItems))).all()
```

**Last 20 orders of a customer**

λORM:

```js
Orders.filter(p => p.custKey == key).sort(p => [desc(p.orderDate), p.orderKey]).page(1, 20)
```

SQLAlchemy:

```python
session.scalars(select(Order).where(Order.custKey == key).order_by(Order.orderDate.desc(), Order.orderKey).limit(20)).all()
```

**Totals of a customer by state**

λORM:

```js
Orders
  .filter(p => p.custKey == key)
  .map(p => ({ status: p.orderStatus, orders: count(1), total: sum(p.totalPrice) }))
```

SQLAlchemy:

```python
session.execute(
    select(Order.orderStatus, func.count().label('orders'), func.sum(Order.totalPrice).label('total'))
    .where(Order.custKey == key).group_by(Order.orderStatus)).all()
```

**Lines of an order with the name of their part**

λORM:

```js
LineItems
  .filter(p => p.orderKey == key)
  .map(p => ({ lineNumber: p.lineNumber, part: p.part.name, quantity: p.quantity, extendedPrice: p.extendedPrice }))
```

SQLAlchemy:

```python
session.execute(
    select(LineItem.lineNumber, Part.name.label('part'), LineItem.quantity, LineItem.extendedPrice)
    .join(LineItem.part).where(LineItem.orderKey == key)).all()
```

**The whole tree of a customer, 4 levels**

λORM:

```js
Customers
  .filter(p => p.custKey == key)
  .include(p => [p.nation.include(n => n.region), p.orders.include(o => o.lineItems.include(l => [l.part, l.supplier]))])
```

SQLAlchemy:

```python
session.scalars(select(Customer).where(Customer.custKey == key).options(...)).all()     # the options of deep.tree
```
