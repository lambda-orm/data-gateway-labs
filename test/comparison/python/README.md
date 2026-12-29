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

Runs of 2026-12-29. The gateway has changes that **are not published yet** (the branches `feature/java-performance` of data-gateway and
lambdaorm-rust); the client (0.5.0) is the published one. Times in **milliseconds, the median: less is better**. `λORM / SQLAlchemy` is how many
times the time of SQLAlchemy: `2.0×` is the double, `0.5×` the half.

### By type of query

The geometric mean of the queries of each type, and between brackets the lowest and the highest.

| Type of query | What it is | λORM / SQLAlchemy |
| --- | --- | ---: |
| [Reads](#reads) | one call for each row, or a few rows | **1.1×** (0.7 to 1.4) |
| [Heavy queries](#heavy-queries) | 100 000 rows, and 1 000 000 by batches | **0.9×** (0.7 to 1.1) |
| [Groups](#groups) | totals: the database does the work | **0.9×** (0.8 to 1.0) |
| [Joins](#joins) | flat rows with columns of several tables | **1.2×** (1.0 to 1.7) |
| [Includes](#includes) | entities with one relation | **0.5×** (0.2 to 0.9) |
| [Includes of many levels](#includes-of-many-levels) | entities with relations of 4 and 5 levels | **0.7×** (0.4 to 1.0) |

In [concurrency](#concurrency), how many times the calls per second of the ORM: here **more is better** for λORM.

| Callers | λORM / SQLAlchemy |
| ---: | ---: |
| 1 | 1.7× |
| 8 | 2.7× |
| 32 | 2.2× |
| 128 | 2.4× |

### What they say

- **The includes are where λORM wins the most**: from 0.4 to 1.0 times the time of SQLAlchemy. `deep.tree.1k`, with 130 000 objects, takes 1.1 seconds against 2.8. The database and the
  gateway put the tree together, and the program only makes its objects.
- **The reads of whole rows are about the same** (from 0.7 to 1.1), and the million by batches is faster (0.7). In Python most of the time goes in making the objects, in both.
- **N+1:** in `include.lazy`, the 504 statements of SQLAlchemy take 6 times as long as the request of λORM. With the lines of all the orders together, they are the same.
- **`read.find`** takes 1.4 times as long: each call goes through the gateway, and the client opens a connection for each one.
- **`join.detail`** is the worst (1.7×): SQLAlchemy gives light rows there, and λORM makes a dataclass with its date from the text.
- **When the database does the work, both are about the same**: `group.pricing`, `join.filter` and `join.top`.
- **Concurrency:** λORM answers from 1.7 to 2.7 times as many calls. Both stop growing at 8 callers, because the threads share the GIL.
- **λORM needs less memory in all the queries**: 28 MB against 105 in `read.stream.1m`.

### Reads

| Query | What it reads | λORM | SQLAlchemy | λORM / SQLAlchemy |
| --- | --- | ---: | ---: | ---: |
| [`read.find`](#readfind) | 500 orders, one call each, by their key | 263 | 183 | 1.4× |
| [`read.rows.1k`](#readrows1k-readrows10k-and-readrows100k) | 1 000 lines with their 16 columns | 8.9 | 11.9 | 0.7× |
| [`read.rows.10k`](#readrows1k-readrows10k-and-readrows100k) | 10 000 lines with their 16 columns | 87.3 | 78.3 | 1.1× |

### Heavy queries

| Query | What it reads | λORM | SQLAlchemy | λORM / SQLAlchemy |
| --- | --- | ---: | ---: | ---: |
| [`read.rows.100k`](#readrows1k-readrows10k-and-readrows100k) | 100 000 lines with their 16 columns | 965 | 902 | 1.1× |
| [`read.columns.100k`](#readcolumns100k) | 100 000 lines with 3 columns | 157 | 148 | 1.1× |
| [`read.stream.1m`](#readstream1m) | 1 000 000 lines with their 16 columns, by batches | 8 223 | 11 191 | 0.7× |

### Groups

| Query | What it reads | λORM | SQLAlchemy | λORM / SQLAlchemy |
| --- | --- | ---: | ---: | ---: |
| [`group.pricing`](#grouppricing) | Q1 of TPC-H: 10 totals of 5 900 000 lines, in 4 groups | 1 717 | 1 661 | 1.0× |
| [`group.join`](#groupjoin) | the sales of a year by the nation of the supplier: 5 tables, 5 groups | 2 966 | 3 495 | 0.8× |
| [`group.many`](#groupmany) | the totals of the customers with 10 orders or more: some 77 000 groups | 697 | 926 | 0.8× |

### Joins

| Query | What it reads | λORM | SQLAlchemy | λORM / SQLAlchemy |
| --- | --- | ---: | ---: | ---: |
| [`join.detail`](#joindetail) | 20 000 lines with columns of 6 tables, in flat rows | 237 | 137 | 1.7× |
| [`join.filter`](#joinfilter) | the lines of a month, a segment and a brand: the filters are of other tables | 105 | 105 | 1.0× |
| [`join.top`](#jointop) | Q3 of TPC-H: the 10 orders not sent yet with the highest revenue | 257 | 252 | 1.0× |

### Includes

| Query | What it reads | λORM | SQLAlchemy | λORM / SQLAlchemy |
| --- | --- | ---: | ---: | ---: |
| [`include.one`](#includeone) | 10 000 orders with their customer | 113 | 134 | 0.8× |
| [`include.many`](#includemany) | 10 000 orders with their 40 000 lines | 386 | 594 | 0.7× |
| [`include.lazy`](#includelazy) | 500 orders, and the lines of each when they are used (LAZY) | 30.7 | 185 | 0.2× |
| [`include.lazy.batch`](#includelazybatch) | the same, with the lines of all the orders asked for together | 28.8 | 31.7 | 0.9× |

### Includes of many levels

| Query | What it reads | λORM | SQLAlchemy | λORM / SQLAlchemy |
| --- | --- | ---: | ---: | ---: |
| [`deep.chain`](#deepchain) | 10 000 lines with their order, customer, part and supplier, up to the regions: 4 levels to one | 480 | 481 | 1.0× |
| [`deep.tree.100`](#deeptree100-and-deeptree1k) | 100 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 13 000 objects | 116 | 198 | 0.6× |
| [`deep.tree.1k`](#deeptree100-and-deeptree1k) | 1 000 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 130 000 objects | 1 068 | 2 829 | 0.4× |
| [`deep.five`](#deepfive) | 20 suppliers with their 12 000 lines, the part, the order, its customer, nation and region: 5 levels | 476 | 579 | 0.8× |

### Concurrency

A mix of 5 small queries from several callers at the same time (threads, with the GIL). **Calls per second: more is better.**

| Callers | λORM | SQLAlchemy | λORM: p50 / p95 | SQLAlchemy: p50 / p95 |
| ---: | ---: | ---: | ---: | ---: |
| 1 | 642 | 373 | 1.0 / 4.4 ms | 1.3 / 9.4 ms |
| 8 | 1 698 | 639 | 3.9 / 10.2 ms | 9.9 / 27.9 ms |
| 32 | 1 699 | 786 | 17.8 / 32.0 ms | 10.6 / 26.4 ms |
| 128 | 1 883 | 780 | 64.5 / 110.6 ms | 10.7 / 27.9 ms |

No call failed, and none gave another result under the load.

### Trips, CPU and memory

Of one execution. The trips are the requests to the gateway, or the statements that the ORM sends. **The CPU adds the one of the program, the
gateway and the database.** `MB` is the highest memory of the program.

| Query | λORM: trips | SQLAlchemy: trips | λORM: CPU (ms) | SQLAlchemy: CPU (ms) | λORM: MB | SQLAlchemy: MB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 500 | 500 | 274 | 194 | 27.0 | 61.0 |
| `read.rows.1k` | 1 | 1 | 9.7 | 12.5 | 29.0 | 64.0 |
| `read.rows.10k` | 1 | 1 | 103 | 84.8 | 47.0 | 82.0 |
| `read.rows.100k` | 1 | 1 | 1 168 | 946 | 204 | 266 |
| `read.columns.100k` | 1 | 1 | 203 | 158 | 65.0 | 98.0 |
| `read.stream.1m` | 1 | 1 | 13 508 | 13 485 | 28.0 | 105 |
| `group.pricing` | 1 | 1 | 5 278 | 5 299 | 27.0 | 61.0 |
| `group.join` | 1 | 1 | 3 091 | 3 405 | 27.0 | 61.0 |
| `group.many` | 1 | 1 | 1 680 | 1 791 | 54.0 | 89.0 |
| `join.detail` | 1 | 1 | 487 | 371 | 50.0 | 79.0 |
| `join.filter` | 1 | 1 | 325 | 287 | 28.0 | 61.0 |
| `join.top` | 1 | 1 | 829 | 704 | 27.0 | 60.0 |
| `include.one` | 1 | 1 | 145 | 145 | 55.0 | 94.0 |
| `include.many` | 1 | 21 | 504 | 613 | 119 | 152 |
| `include.lazy` | 1 | 504 | 31.0 | 207 | 32.0 | 65.0 |
| `include.lazy.batch` | 1 | 3 | 35.3 | 34.6 | 32.0 | 67.0 |
| `deep.chain` | 1 | 1 | 589 | 616 | 122 | 148 |
| `deep.tree.100` | 1 | 4 | 137 | 202 | 48.0 | 83.0 |
| `deep.tree.1k` | 1 | 23 | 1 445 | 2 753 | 199 | 221 |
| `deep.five` | 1 | 2 | 588 | 768 | 112 | 155 |

## How each one reads

- **SQLAlchemy** reads the relations to one with `joinedload`, and the ones to many with `selectinload`: a statement for each 500 parents. `include.lazy` uses its lazy
  relations, that read the lines when they are used.
- **The client of λORM opens a connection for each request**: it uses `urllib`, that does not keep them. It costs in `read.find` and in the concurrency, that are many small calls.
- **The program makes the dataclasses** of the client from each row, and their dates from the text.
- **The threads share the GIL**: only one runs Python at a time, so the calls per second do not grow with the callers.

## Bugs and opportunities

Found with this test and reading the code of the client, to work on them later. **What each one would gain is not measured**, unless it says so.

### Bugs

None found: all the results are the expected ones, and no call failed.

### Opportunities

The first ones are the ones that should give the most.

| | What to do | What it would improve | How it is known |
|---|---|---|---|
| **O1** | Keep the connections. `urllib` opens and closes one for each request (`_http.py:60`): `http.client` with a pool can keep them, without a new dependency | `read.find`, the concurrency, and much more with a network | Read in the code |
| **O2** | Make the dataclasses in the client, with their dates and their relations. Today `factory` receives a `dict` and the program writes a `__post_init__` in each class | The use of the client, and the reads | Seen writing this program |
| **O3** | Use `orjson` when it is installed, instead of `json` | All that brings rows, until the binary format | A supposition: it has to be measured |
| **O4** | Read the rows in binary (`application/vnd.lambdaorm.rows`, `docs/ROWS_FORMAT.md` of the branch of data-gateway), straight into the dataclasses. The gateway of the branch already sends it: the names of the columns go once, and so does an object that is in several rows. The client of Java does it. **It may not be worth it here**: `json` is written in C, and a reader of the binary format written in Python would probably be slower: it needs an extension, or one in Rust shared with the other clients | All that brings rows, and the includes the most | A supposition: it has to be measured |

## The conditions

| | |
|---|---|
| Date | 2026-12-29 |
| Gateway | 9.49.0 with the changes of the branch |
| Program | lambdaorm-data-gateway-client 0.5.0, SQLAlchemy 2.1.10 with psycopg 3.3.11 (Python 3.12) |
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
