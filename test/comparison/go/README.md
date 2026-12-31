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

Runs of 2026-12-31, in the morning, with the machine free and **everything published**: the gateway 9.52.1 and the client 0.16.0.

Times in **milliseconds, the median: less is better**. `λORM / GORM` is how many
times the time of GORM: `2.0×` is the double, `0.5×` the half.

### By type of query

The geometric mean of the queries of each type, and between brackets the lowest and the highest.

| Type of query | What it is | λORM / GORM |
| --- | --- | ---: |
| [Reads](#reads) | one call for each row, or a few rows | **1.1×** (0.5 to 2.8) |
| [Heavy queries](#heavy-queries) | 100 000 rows, and 1 000 000 by batches | **0.5×** (0.4 to 0.7) |
| [Groups](#groups) | totals: the database does the work | **1.0×** (1.0 to 1.0) |
| [Joins](#joins) | flat rows with columns of several tables | **1.0×** (0.9 to 1.1) |
| [Includes](#includes) | entities with one relation | **0.5×** (0.3 to 1.1) |
| [Includes of many levels](#includes-of-many-levels) | entities with relations of 4 and 5 levels | **0.6×** (0.5 to 0.9) |

In [concurrency](#concurrency), how many times the calls per second of the ORM: here **more is better** for λORM.

| Callers | λORM / GORM |
| ---: | ---: |
| 1 | 0.9× |
| 8 | 1.7× |
| 32 | 2.0× |
| 128 | 2.0× |

### What they say

- **λORM is faster in the reads of many rows**: from 0.4 to 0.5 times the time of GORM from 10 000 rows on, and in the million by batches. The rows come in binary, and the client reads them straight into the structs.
- **Reading one row in each call is the weak point**: `read.find` takes 2.8 times as long. It is the price of HTTP and of the gateway.
- **The includes are faster too**, from 0.3 to 0.9 times, but `include.lazy.batch`, that is about the same (1.1×).
- **The jumps of some 40 ms are gone**: the slowest execution of `include.one` takes 31 ms, and the one of `deep.tree.100` 35. The gateway sets `TCP_NODELAY` since 9.51.0.
- **N+1:** in `include.lazy`, the 504 statements of GORM take 3.6 times as long as the request of λORM.
- **When the database does the work, both are about the same**: the groups and the joins.
- **Concurrency:** with one caller GORM answers a few more calls. From 8 on λORM answers from 1.7 to 2.0 times as many, with a lower p95. With 32, GORM has the database at the limit of its 4
  cores, and λORM the gateway (3.8 of its 4).
- **The memory is about the same**: 137 MB against 142 for 100 000 rows. λORM needs somewhat more in `include.one`, `deep.chain` and `deep.five`.

### Reads

| Query | What it reads | λORM | GORM | λORM / GORM |
| --- | --- | ---: | ---: | ---: |
| [`read.find`](#readfind) | 500 orders, one call each, by their key | 47.5 | 16.7 | 2.8× |
| [`read.rows.1k`](#readrows1k-readrows10k-and-readrows100k) | 1 000 lines with their 16 columns | 3.8 | 3.3 | 1.2× |
| [`read.rows.10k`](#readrows1k-readrows10k-and-readrows100k) | 10 000 lines with their 16 columns | 12.8 | 28.0 | 0.5× |

### Heavy queries

| Query | What it reads | λORM | GORM | λORM / GORM |
| --- | --- | ---: | ---: | ---: |
| [`read.rows.100k`](#readrows1k-readrows10k-and-readrows100k) | 100 000 lines with their 16 columns | 108 | 285 | 0.4× |
| [`read.columns.100k`](#readcolumns100k) | 100 000 lines with 3 columns | 38.7 | 57.9 | 0.7× |
| [`read.stream.1m`](#readstream1m) | 1 000 000 lines with their 16 columns, by batches | 1 286 | 3 532 | 0.4× |

### Groups

| Query | What it reads | λORM | GORM | λORM / GORM |
| --- | --- | ---: | ---: | ---: |
| [`group.pricing`](#grouppricing) | Q1 of TPC-H: 10 totals of 5 900 000 lines, in 4 groups | 1 262 | 1 254 | 1.0× |
| [`group.join`](#groupjoin) | the sales of a year by the nation of the supplier: 5 tables, 5 groups | 2 236 | 2 222 | 1.0× |
| [`group.many`](#groupmany) | the totals of the customers with 10 orders or more: some 77 000 groups | 432 | 425 | 1.0× |

### Joins

| Query | What it reads | λORM | GORM | λORM / GORM |
| --- | --- | ---: | ---: | ---: |
| [`join.detail`](#joindetail) | 20 000 lines with columns of 6 tables, in flat rows | 80.0 | 84.8 | 0.9× |
| [`join.filter`](#joinfilter) | the lines of a month, a segment and a brand: the filters are of other tables | 76.3 | 66.9 | 1.1× |
| [`join.top`](#jointop) | Q3 of TPC-H: the 10 orders not sent yet with the highest revenue | 203 | 208 | 1.0× |

### Includes

| Query | What it reads | λORM | GORM | λORM / GORM |
| --- | --- | ---: | ---: | ---: |
| [`include.one`](#includeone) | 10 000 orders with their customer | 28.2 | 34.1 | 0.8× |
| [`include.many`](#includemany) | 10 000 orders with their 40 000 lines | 63.7 | 203 | 0.3× |
| [`include.lazy`](#includelazy) | 500 orders, and the lines of each when they are used (LAZY) | 6.4 | 23.3 | 0.3× |
| [`include.lazy.batch`](#includelazybatch) | the same, with the lines of all the orders asked for together | 7.6 | 7.2 | 1.1× |

### Includes of many levels

| Query | What it reads | λORM | GORM | λORM / GORM |
| --- | --- | ---: | ---: | ---: |
| [`deep.chain`](#deepchain) | 10 000 lines with their order, customer, part and supplier, up to the regions: 4 levels to one | 75.7 | 159 | 0.5× |
| [`deep.tree.100`](#deeptree100-and-deeptree1k) | 100 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 13 000 objects | 30.7 | 32.8 | 0.9× |
| [`deep.tree.1k`](#deeptree100-and-deeptree1k) | 1 000 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 130 000 objects | 222 | 400 | 0.6× |
| [`deep.five`](#deepfive) | 20 suppliers with their 12 000 lines, the part, the order, its customer, nation and region: 5 levels | 92.9 | 167 | 0.6× |

### Concurrency

A mix of 5 small queries from several callers at the same time (goroutines). **Calls per second: more is better.**

| Callers | λORM | GORM | λORM: p50 / p95 | GORM: p50 / p95 |
| ---: | ---: | ---: | ---: | ---: |
| 1 | 1 844 | 2 122 | 0.3 / 1.7 ms | 0.1 / 2.1 ms |
| 8 | 9 406 | 5 519 | 0.5 / 2.6 ms | 0.4 / 5.6 ms |
| 32 | 11 409 | 5 709 | 2.4 / 5.5 ms | 3.7 / 17.7 ms |
| 128 | 11 293 | 5 715 | 11.1 / 15.0 ms | 16.1 / 64.3 ms |

No call failed, and none gave another result under the load. The program no longer raises the free connections of the client: see [B1](#bugs-and-opportunities).

### Trips, CPU and memory

Of one execution. The trips are the requests to the gateway, or the statements that the ORM sends. **The CPU adds the one of the program, the
gateway and the database.** `MB` is the highest memory of the program.

| Query | λORM: trips | GORM: trips | λORM: CPU (ms) | GORM: CPU (ms) | λORM: MB | GORM: MB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 500 | 500 | 66.8 | 19.6 | 16.0 | 18.0 |
| `read.rows.1k` | 1 | 1 | 3.6 | 4.3 | 16.0 | 18.0 |
| `read.rows.10k` | 1 | 1 | 36.8 | 41.2 | 24.0 | 27.0 |
| `read.rows.100k` | 1 | 1 | 368 | 392 | 137 | 142 |
| `read.columns.100k` | 1 | 1 | 100 | 88.5 | 25.0 | 27.0 |
| `read.stream.1m` | 1 | 1 | 3 313 | 4 737 | 17.0 | 19.0 |
| `group.pricing` | 1 | 1 | 3 823 | 3 817 | 12.0 | 13.0 |
| `group.join` | 1 | 1 | 2 334 | 2 280 | 12.0 | 13.0 |
| `group.many` | 1 | 1 | 1 063 | 1 079 | 20.0 | 23.0 |
| `join.detail` | 1 | 1 | 273 | 250 | 25.0 | 28.0 |
| `join.filter` | 1 | 1 | 212 | 195 | 16.0 | 17.0 |
| `join.top` | 1 | 1 | 564 | 571 | 14.0 | 13.0 |
| `include.one` | 1 | 1 | 64.7 | 63.8 | 37.0 | 28.0 |
| `include.many` | 1 | 2 | 188 | 647 | 63.0 | 90.0 |
| `include.lazy` | 1 | 504 | 9.6 | 29.6 | 17.0 | 20.0 |
| `include.lazy.batch` | 1 | 2 | 10.0 | 10.1 | 17.0 | 20.0 |
| `deep.chain` | 1 | 1 | 161 | 295 | 68.0 | 55.0 |
| `deep.tree.100` | 1 | 3 | 54.9 | 64.8 | 27.0 | 28.0 |
| `deep.tree.1k` | 1 | 3 | 581 | 871 | 108 | 140 |
| `deep.five` | 1 | 2 | 204 | 347 | 72.0 | 53.0 |

## How each one reads

- **GORM** reads the relations to one with `Joins`, in the same statement, and the ones to many with `Preload`, that is one more statement for each list. It has no lazy relations:
  in `include.lazy` the program asks for the lines of each order.
- **The totals are SQL in text**: `Select`, `Group` and `Having` of GORM take the names of the columns of the database.
- **The client of λORM keeps up to 256 free connections** since 0.14.0, and the program uses it as it is. The one before kept only 2 for each server, and with 32 callers the calls failed.

## Bugs and opportunities

Found with this test and reading the code of the client, to work on them later. **What each one would gain is not measured**, unless it says so.

### Bugs

| | What happens | Where | What to do | State |
|---|---|---|---|---|
| **B1** | **The calls failed with many callers**: `dial tcp …: connect: cannot assign requested address`, with 32 and 128 callers. The client kept 2 free connections and closed the rest, until there were no ports left | The client used `http.DefaultClient` | Its own `http.Client`, that keeps up to 256, and the option `WithHTTPClient` | **Corrected in 0.14.0, and proved here**: the program no longer raises the connections, and with 128 callers no call failed |

### Done

| What | What it gave |
|---|---|
| **B1**, above | No call fails with 32 and 128 callers, without help of the program |
| The rows are decoded while they arrive, also in the streams. The client went over the answer three times | With the next one: `read.rows.100k`, from 645 ms and 182 MB to 109 ms and 130 MB |
| The rows in binary (`application/vnd.lambdaorm.rows`), straight into the structs. An older gateway answers JSON, as before | `read.stream.1m`, from 3 727 ms to 1 290; `include.many`, from 317 to 74.1 |

All of it is in the client since 0.14.0. The times are of the morning of 2026-12-29, not of the tables of above. Before is a run of that morning with the client 0.13.0 and an earlier build of the gateway. GORM took about the same in both runs, so the difference is of the changes.

### Opportunities

| | What to do | What it would improve | How it is known |
|---|---|---|---|
| **O1** | Measure if compressed answers are good, and in which network. The gateway does not compress them (seen with 9.52.1), though this client already accepts them (`net/http` asks for `gzip` by itself). In a fast network it is CPU in both sides; in a slow one it helps | The large answers, in a slow network | Seen in the answers: none came compressed. What it would give is not measured |

## The conditions

| | |
|---|---|
| Date | 2026-12-31 |
| Gateway | 9.52.1 |
| Program | client-go v0.16.0, GORM v1.31.2 with pgx (Go 1.25) |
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
