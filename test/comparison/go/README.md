# Test: λORM with its client of Go, and GORM

## Goal

Compares ways to read the same PostgreSQL from **Go**, with the same queries, the same data and the same CPU and memory for the
program:

| Variant | What it is | The way of a query |
|---|---|---|
| `client` | λORM with its client (`client-go`): queries of λORM, read into structs | program → HTTP → gateway → PostgreSQL |
| `gorm` | GORM, on `pgx` | program → PostgreSQL |

[The queries](#the-queries) are the same in all the languages, so the results can also be compared
[between languages](../README.md).

## Results

Runs of 2026-12-29. The gateway has changes that **are not published yet** (the branches `feature/java-performance` of data-gateway and
lambdaorm-rust); the client (v0.13.0) is the published one. Times in **milliseconds, the median: less is better**. `λORM / GORM` is how many
times the time of GORM: `2.0×` is the double, `0.5×` the half.

### By type of query

The geometric mean of the queries of each type, and between brackets the lowest and the highest.

| Type of query | What it is | λORM / GORM |
| --- | --- | ---: |
| [Reads](#reads) | one call for each row, or a few rows | **2.7×** (2.2 to 3.4) |
| [Heavy queries](#heavy-queries) | 100 000 rows, and 1 000 000 by batches | **1.6×** (1.0 to 2.1) |
| [Groups](#groups) | totals: the database does the work | **1.1×** (1.0 to 1.2) |
| [Joins](#joins) | flat rows with columns of several tables | **1.3×** (1.0 to 1.8) |
| [Includes](#includes) | entities with one relation | **1.5×** (0.7 to 2.6) |
| [Includes of many levels](#includes-of-many-levels) | entities with relations of 4 and 5 levels | **1.8×** (1.7 to 2.3) |

In [concurrency](#concurrency), how many times the calls per second of the ORM: here **more is better** for λORM.

| Callers | λORM / GORM |
| ---: | ---: |
| 1 | 0.6× |
| 8 | 0.8× |
| 32 | 0.9× |
| 128 | 0.9× |

### What they say

- **GORM is faster in the reads and in most of the includes**: λORM takes from 2.1 to 3.4 times as long in the reads of whole rows, and from 1.6 to 2.6 in most of the includes. GORM reads the
  binary format of PostgreSQL with `pgx`; the client of λORM reads JSON, that `encoding/json` decodes slowly, and goes over it [three times](#bugs-and-opportunities).
- **The million by batches takes the same** (`read.stream.1m`).
- **N+1:** in `include.lazy`, the 504 statements of GORM take 1.3 times as long as the request of λORM. With the lines of all the orders together, GORM takes half the time.
- **When the database does the work, both are about the same**: the groups, `join.filter` and `join.top`.
- **Concurrency:** GORM answers more calls with one caller, and from 8 on about 1.1 to 1.2 times as many as λORM. They have different limits: with GORM the database is at the limit of its 4
  cores, and with λORM the program uses its 2 whole CPU.
- **λORM needs somewhat more memory** when it brings the whole list (182 MB against 138), and the same by batches.

### Reads

| Query | What it reads | λORM | GORM | λORM / GORM |
| --- | --- | ---: | ---: | ---: |
| [`read.find`](#readfind) | 500 orders, one call each, by their key | 50.2 | 14.9 | 3.4× |
| [`read.rows.1k`](#readrows1k-readrows10k-and-readrows100k) | 1 000 lines with their 16 columns | 7.2 | 2.8 | 2.6× |
| [`read.rows.10k`](#readrows1k-readrows10k-and-readrows100k) | 10 000 lines with their 16 columns | 66.7 | 30.8 | 2.2× |

### Heavy queries

| Query | What it reads | λORM | GORM | λORM / GORM |
| --- | --- | ---: | ---: | ---: |
| [`read.rows.100k`](#readrows1k-readrows10k-and-readrows100k) | 100 000 lines with their 16 columns | 645 | 310 | 2.1× |
| [`read.columns.100k`](#readcolumns100k) | 100 000 lines with 3 columns | 118 | 65.7 | 1.8× |
| [`read.stream.1m`](#readstream1m) | 1 000 000 lines with their 16 columns, by batches | 3 727 | 3 630 | 1.0× |

### Groups

| Query | What it reads | λORM | GORM | λORM / GORM |
| --- | --- | ---: | ---: | ---: |
| [`group.pricing`](#grouppricing) | Q1 of TPC-H: 10 totals of 5 900 000 lines, in 4 groups | 1 316 | 1 292 | 1.0× |
| [`group.join`](#groupjoin) | the sales of a year by the nation of the supplier: 5 tables, 5 groups | 2 325 | 2 284 | 1.0× |
| [`group.many`](#groupmany) | the totals of the customers with 10 orders or more: some 77 000 groups | 500 | 432 | 1.2× |

### Joins

| Query | What it reads | λORM | GORM | λORM / GORM |
| --- | --- | ---: | ---: | ---: |
| [`join.detail`](#joindetail) | 20 000 lines with columns of 6 tables, in flat rows | 151 | 84.1 | 1.8× |
| [`join.filter`](#joinfilter) | the lines of a month, a segment and a brand: the filters are of other tables | 79.1 | 65.8 | 1.2× |
| [`join.top`](#jointop) | Q3 of TPC-H: the 10 orders not sent yet with the highest revenue | 207 | 205 | 1.0× |

### Includes

| Query | What it reads | λORM | GORM | λORM / GORM |
| --- | --- | ---: | ---: | ---: |
| [`include.one`](#includeone) | 10 000 orders with their customer | 87.8 | 34.4 | 2.6× |
| [`include.many`](#includemany) | 10 000 orders with their 40 000 lines | 317 | 204 | 1.6× |
| [`include.lazy`](#includelazy) | 500 orders, and the lines of each when they are used (LAZY) | 16.9 | 22.7 | 0.7× |
| [`include.lazy.batch`](#includelazybatch) | the same, with the lines of all the orders asked for together | 17.1 | 8.8 | 1.9× |

### Includes of many levels

| Query | What it reads | λORM | GORM | λORM / GORM |
| --- | --- | ---: | ---: | ---: |
| [`deep.chain`](#deepchain) | 10 000 lines with their order, customer, part and supplier, up to the regions: 4 levels to one | 292 | 173 | 1.7× |
| [`deep.tree.100`](#deeptree100-and-deeptree1k) | 100 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 13 000 objects | 75.0 | 32.7 | 2.3× |
| [`deep.tree.1k`](#deeptree100-and-deeptree1k) | 1 000 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 130 000 objects | 678 | 396 | 1.7× |
| [`deep.five`](#deepfive) | 20 suppliers with their 12 000 lines, the part, the order, its customer, nation and region: 5 levels | 301 | 173 | 1.7× |

### Concurrency

A mix of 5 small queries from several callers at the same time (goroutines). **Calls per second: more is better.**

| Callers | λORM | GORM | λORM: p50 / p95 | GORM: p50 / p95 |
| ---: | ---: | ---: | ---: | ---: |
| 1 | 1 303 | 2 087 | 0.4 / 2.8 ms | 0.1 / 2.1 ms |
| 8 | 4 538 | 5 531 | 0.7 / 6.5 ms | 0.4 / 5.6 ms |
| 32 | 5 050 | 5 710 | 5.2 / 15.8 ms | 3.7 / 17.3 ms |
| 128 | 5 152 | 5 681 | 21.2 / 57.4 ms | 16.2 / 64.7 ms |

No call failed, and none gave another result under the load. For that the program raises the free connections of the client: see [B1](#bugs-and-opportunities).

### Trips, CPU and memory

Of one execution. The trips are the requests to the gateway, or the statements that the ORM sends. **The CPU adds the one of the program, the
gateway and the database.** `MB` is the highest memory of the program.

| Query | λORM: trips | GORM: trips | λORM: CPU (ms) | GORM: CPU (ms) | λORM: MB | GORM: MB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 500 | 500 | 64.3 | 19.4 | 17.0 | 18.0 |
| `read.rows.1k` | 1 | 1 | 8.4 | 3.6 | 17.0 | 18.0 |
| `read.rows.10k` | 1 | 1 | 88.0 | 44.6 | 34.0 | 26.0 |
| `read.rows.100k` | 1 | 1 | 899 | 429 | 182 | 138 |
| `read.columns.100k` | 1 | 1 | 168 | 101 | 34.0 | 26.0 |
| `read.stream.1m` | 1 | 1 | 7 691 | 4 916 | 21.0 | 19.0 |
| `group.pricing` | 1 | 1 | 3 989 | 3 919 | 12.0 | 13.0 |
| `group.join` | 1 | 1 | 2 397 | 2 356 | 12.0 | 13.0 |
| `group.many` | 1 | 1 | 1 135 | 1 110 | 26.0 | 24.0 |
| `join.detail` | 1 | 1 | 336 | 252 | 32.0 | 28.0 |
| `join.filter` | 1 | 1 | 220 | 198 | 16.0 | 18.0 |
| `join.top` | 1 | 1 | 574 | 585 | 12.0 | 13.0 |
| `include.one` | 1 | 1 | 124 | 65.2 | 36.0 | 28.0 |
| `include.many` | 1 | 2 | 446 | 656 | 87.0 | 92.0 |
| `include.lazy` | 1 | 504 | 21.1 | 29.8 | 19.0 | 21.0 |
| `include.lazy.batch` | 1 | 2 | 21.0 | 11.8 | 19.0 | 20.0 |
| `deep.chain` | 1 | 1 | 395 | 309 | 89.0 | 53.0 |
| `deep.tree.100` | 1 | 3 | 102 | 64.5 | 31.0 | 27.0 |
| `deep.tree.1k` | 1 | 3 | 994 | 883 | 166 | 140 |
| `deep.five` | 1 | 2 | 417 | 361 | 75.0 | 53.0 |

## How each one reads

- **GORM** reads the relations to one with `Joins`, in the same statement, and the ones to many with `Preload`, that is one more statement for each list. It has no lazy relations:
  in `include.lazy` the program asks for the lines of each order.
- **The totals are SQL in text**: `Select`, `Group` and `Having` of GORM take the names of the columns of the database.
- **The free connections of the client of λORM are raised to 128** in the program. The client uses `http.DefaultClient`, that keeps only 2 for each server and closes the rest: with
  32 callers it opened so many that the machine had no ports left, and calls failed with `cannot assign requested address`. The client has no option for it, so a program with
  many callers has to change `http.DefaultTransport`, as this one does.

## Bugs and opportunities

Found with this test and reading the code of the client, to work on them later. **What each one would gain is not measured**, unless it says so.

### Bugs

| | What happens | Where | What to do | State |
|---|---|---|---|---|
| **B1** | **The calls fail with many callers**: `dial tcp …: connect: cannot assign requested address`, with 32 and 128 callers. The client keeps 2 free connections and closes the rest, until there are no ports left | `client.go:203`: it uses `http.DefaultClient` | Its own `http.Transport`, with more free connections for the gateway, and an option to give an `http.Client` | Reproduced in the first run of this test. With 128 free connections the same cases passed, without a failed call. The client still has it |

### Opportunities

The first ones are the ones that should give the most.

| | What to do | What it would improve | How it is known |
|---|---|---|---|
| **O1** | Decode the answer once. It goes over it three times: `json.Valid` (`rest.go:80`), the check that `json.Unmarshal` does before it begins, and the decoding (`client.go:255`) | All that brings rows | Read in the code |
| **O2** | Decode each line of the stream straight into its struct. Today it copies the line (`stream.go:222`), and `Decode` joins the batch in one text to read it again (`stream.go:80`) | `read.stream.1m` | Read in the code |
| **O3** | Read the rows in binary (`application/vnd.lambdaorm.rows`, `docs/ROWS_FORMAT.md` of the branch of data-gateway), straight into the structs. The gateway of the branch already sends it: the names of the columns go once, and so does an object that is in several rows. The client of Java does it | All that brings rows, and the includes the most | Read in the code |
| **O4** | Decide when to ask for compressed answers. The gateway compresses the ones of 8 KB or more when the client accepts it, and this one always does (`net/http` asks for `gzip` by itself). In a fast network it is CPU in both sides; in a slow one it helps | The large answers | Read in the code. How much it costs here is not measured |

## The conditions

| | |
|---|---|
| Date | 2026-12-29 |
| Gateway | 9.49.0 with the changes of the branch |
| Program | client-go v0.13.0, GORM v1.31.2 with pgx (Go 1.25) |
| Database | PostgreSQL 17 (`postgres:17-alpine`) |
| Data | TPC-H, scale factor 1: 6 000 000 lines, 1 500 000 orders, 150 000 customers |
| Machine | Intel Core i7-14700HX (28 threads), 31 GB, Linux, Docker 29.1.3 |

The program has 2 CPU and 4 GB; the gateway and the database, 4 and 4 GB each. All of them have 10 connections to the database at most. The
rest is the same for all the languages: [the conditions](../README.md#the-conditions).

## Run it

```sh
./start --wait                          # everything, about 12 minutes
./start --only deep --wait              # only some queries
./start --only /gorm --wait              # only one variant
./start --sf 0.01 --quick --wait        # only check the results: its times say nothing
```

The options are the ones of [comparison/java](../java/README.md#run-it), and `./stop` stops it. The versions of the libraries are in
[Dockerfile](app/Dockerfile), and the program in [app](app).

## The queries

How each one is written. The one of λORM is a text, the same in every language, that the client runs:

```go
orders, err := gateway.ExecuteInto[[]Order](ctx, client, "Orders.filter(p => p.orderKey <= last)", map[string]any{"last": 40000}, nil)
```

The ones of the ORMs are the ones of the program, in [app](app), without what it does with the rows. The names (`last`, `from`…) are the data of the query.

### read.find

500 orders, one call each, by their key.

λORM:

```js
Orders.filter(p => p.orderKey == key)
```

GORM:

```go
var order Order
db.First(&order, key)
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

GORM:

```go
var lines []LineItem
db.Order("l_orderkey, l_linenumber").Limit(1000).Find(&lines)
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

GORM:

```go
var rows []LinePrice
db.Model(&LineItem{}).
	Select("l_orderkey AS order_key, l_linenumber AS line_number, l_extendedprice AS extended_price").
	Order("l_orderkey, l_linenumber").Limit(100000).Scan(&rows)
```

### read.stream.1m

1 000 000 lines with their 16 columns, by batches.

λORM:

```js
LineItems.sort(p => [p.orderKey, p.lineNumber]).page(1, 1000000)
```

GORM:

```go
rows, err := db.Model(&LineItem{}).Order("l_orderkey, l_linenumber").Limit(1000000).Rows()
for rows.Next() {
	var line LineItem
	db.ScanRows(rows, &line)
}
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

GORM:

```go
var rows []Pricing
db.Model(&LineItem{}).
	Select("l_returnflag AS return_flag, l_linestatus AS line_status, SUM(l_quantity) AS sum_qty, SUM(l_extendedprice) AS sum_base, "+
		"SUM(l_extendedprice * (1 - l_discount)) AS sum_disc, SUM(l_extendedprice * (1 - l_discount) * (1 + l_tax)) AS sum_charge, "+
		"AVG(l_quantity) AS avg_qty, AVG(l_extendedprice) AS avg_price, AVG(l_discount) AS avg_disc, COUNT(*) AS orders").
	Where("l_shipdate <= ?", until).
	Group("l_returnflag, l_linestatus").Order("l_returnflag, l_linestatus").Scan(&rows)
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

GORM:

```go
var rows []NationTotal
db.Model(&LineItem{}).
	Joins("JOIN orders ON o_orderkey = l_orderkey").Joins("JOIN supplier ON s_suppkey = l_suppkey").
	Joins("JOIN nation ON n_nationkey = s_nationkey").Joins("JOIN region ON r_regionkey = n_regionkey").
	Select("n_name AS name, COUNT(*) AS lines, SUM(l_extendedprice * (1 - l_discount)) AS total").
	Where("o_orderdate >= ? AND o_orderdate < ? AND r_name = ?", from, until, region).
	Group("n_name").Order("n_name").Scan(&rows)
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

GORM:

```go
var rows []CustomerTotal
db.Model(&Order{}).Select("o_custkey AS cust_key, COUNT(*) AS orders, SUM(o_totalprice) AS total").
	Group("o_custkey").Having("COUNT(*) >= ?", least).Scan(&rows)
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

GORM:

```go
var rows []LineDetail
db.Model(&LineItem{}).
	Joins("JOIN orders ON o_orderkey = l_orderkey").Joins("JOIN customer ON c_custkey = o_custkey").
	Joins("JOIN nation ON n_nationkey = c_nationkey").Joins("JOIN part ON p_partkey = l_partkey").
	Joins("JOIN supplier ON s_suppkey = l_suppkey").
	Select("l_orderkey AS order_key, l_linenumber AS line_number, o_orderdate AS order_date, c_name AS customer, n_name AS nation, "+
		"p_name AS part, s_name AS supplier, l_extendedprice AS extended_price").
	Where("l_orderkey <= ?", last).Scan(&rows)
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

GORM:

```go
// the same as in join.detail, with
	Where("o_orderdate >= ? AND o_orderdate < ? AND c_mktsegment = ? AND p_brand = ?", from, until, segment, brand)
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

GORM:

```go
var rows []TopOrder
db.Model(&LineItem{}).
	Joins("JOIN orders ON o_orderkey = l_orderkey").Joins("JOIN customer ON c_custkey = o_custkey").
	Select("l_orderkey AS order_key, o_orderdate AS order_date, o_shippriority AS ship_priority, "+
		"SUM(l_extendedprice * (1 - l_discount)) AS revenue").
	Where("c_mktsegment = ? AND o_orderdate < ? AND l_shipdate > ?", segment, day, day).
	Group("l_orderkey, o_orderdate, o_shippriority").Order("revenue DESC, o_orderdate").Limit(10).Scan(&rows)
```

### include.one

10 000 orders with their customer.

Data: `last = 40000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.customer)
```

GORM:

```go
var orders []Order
db.Joins("Customer").Where("o_orderkey <= ?", last).Find(&orders)
```

### include.many

10 000 orders with their 40 000 lines.

Data: `last = 40000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
```

GORM:

```go
var orders []Order
db.Preload("LineItems").Where("o_orderkey <= ?", last).Find(&orders)
```

### include.lazy

500 orders, and the lines of each when they are used (LAZY).

Data: `last = 2000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
```

GORM:

```go
// it has no lazy relations: the program asks for the lines of each order
var orders []Order
db.Where("o_orderkey <= ?", last).Find(&orders)
for i := range orders {
	db.Where("l_orderkey = ?", orders[i].OrderKey).Find(&orders[i].LineItems)
}
```

### include.lazy.batch

The same, with the lines of all the orders asked for together.

Data: `last = 2000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
```

GORM:

```go
var orders []Order
db.Preload("LineItems").Where("o_orderkey <= ?", last).Find(&orders)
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

GORM:

```go
var lines []LineItem
db.Joins("Order").Joins("Order.Customer").Joins("Order.Customer.Nation").Joins("Order.Customer.Nation.Region").
	Joins("Part").
	Joins("Supplier").Joins("Supplier.Nation").Joins("Supplier.Nation.Region").
	Where("l_orderkey <= ?", last).Find(&lines)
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

GORM:

```go
var customers []Customer
db.Joins("Nation").Joins("Nation.Region").
	Preload("Orders.LineItems", func(db *gorm.DB) *gorm.DB { return db.Joins("Part").Joins("Supplier") }).
	Where("c_custkey <= ?", last).Find(&customers)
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

GORM:

```go
var suppliers []Supplier
db.Preload("LineItems", func(db *gorm.DB) *gorm.DB {
	return db.Joins("Order").Joins("Order.Customer").Joins("Order.Customer.Nation").Joins("Order.Customer.Nation.Region").Joins("Part")
}).Where("s_suppkey <= ?", last).Find(&suppliers)
```

### The queries of the concurrency

Each caller runs these five, one after the other, with another key each time.

**Order with its customer and lines**

λORM:

```js
Orders.filter(p => p.orderKey == key).include(p => [p.customer, p.lineItems])
```

GORM:

```go
var orders []Order
db.Joins("Customer").Preload("LineItems").Where("o_orderkey = ?", key).Find(&orders)
```

**Last 20 orders of a customer**

λORM:

```js
Orders.filter(p => p.custKey == key).sort(p => [desc(p.orderDate), p.orderKey]).page(1, 20)
```

GORM:

```go
var orders []Order
db.Where("o_custkey = ?", key).Order("o_orderdate DESC, o_orderkey").Limit(20).Find(&orders)
```

**Totals of a customer by state**

λORM:

```js
Orders
  .filter(p => p.custKey == key)
  .map(p => ({ status: p.orderStatus, orders: count(1), total: sum(p.totalPrice) }))
```

GORM:

```go
var rows []StatusTotal
db.Model(&Order{}).Select("o_orderstatus AS status, COUNT(*) AS orders, SUM(o_totalprice) AS total").
	Where("o_custkey = ?", key).Group("o_orderstatus").Scan(&rows)
```

**Lines of an order with the name of their part**

λORM:

```js
LineItems
  .filter(p => p.orderKey == key)
  .map(p => ({ lineNumber: p.lineNumber, part: p.part.name, quantity: p.quantity, extendedPrice: p.extendedPrice }))
```

GORM:

```go
var rows []PartLine
db.Model(&LineItem{}).Joins("JOIN part ON p_partkey = l_partkey").
	Select("l_linenumber AS line_number, p_name AS part, l_quantity AS quantity, l_extendedprice AS extended_price").
	Where("l_orderkey = ?", key).Scan(&rows)
```

**The whole tree of a customer, 4 levels**

λORM:

```js
Customers
  .filter(p => p.custKey == key)
  .include(p => [p.nation.include(n => n.region), p.orders.include(o => o.lineItems.include(l => [l.part, l.supplier]))])
```

GORM:

```go
// the same as in deep.tree, with
	Where("c_custkey = ?", key)
```
