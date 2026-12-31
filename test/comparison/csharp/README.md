# Test: λORM with its client of C#, and EF Core

## Goal

Compares ways to read the same PostgreSQL from **C#**, with the same queries, the same data and the same CPU and memory for the
program:

| Variant | What it is | The way of a query |
|---|---|---|
| `client` | λORM with its client of .NET: queries of λORM, read into classes | program → HTTP → gateway → PostgreSQL |
| `efcore` | Entity Framework Core, on Npgsql | program → PostgreSQL |

[The queries](#the-queries) are the same in all the languages, so the results can also be compared
[between languages](../README.md).

## Results

Runs of 2026-12-31, in the morning, with the machine free and **everything published**: the gateway 9.52.1 and the client 0.13.0.

Times in **milliseconds, the median: less is better**. `λORM / EF Core` is how many
times the time of EF Core: `2.0×` is the double, `0.5×` the half.

### By type of query

The geometric mean of the queries of each type, and between brackets the lowest and the highest.

| Type of query | What it is | λORM / EF Core |
| --- | --- | ---: |
| [Reads](#reads) | one call for each row, or a few rows | **1.6×** (1.0 to 3.4) |
| [Heavy queries](#heavy-queries) | 100 000 rows, and 1 000 000 by batches | **1.2×** (0.9 to 1.4) |
| [Groups](#groups) | totals: the database does the work | **1.0×** (1.0 to 1.0) |
| [Joins](#joins) | flat rows with columns of several tables | **1.1×** (1.0 to 1.1) |
| [Includes](#includes) | entities with one relation | **0.4×** (0.1 to 1.2) |
| [Includes of many levels](#includes-of-many-levels) | entities with relations of 4 and 5 levels | **0.4×** (0.4 to 0.5) |

In [concurrency](#concurrency), how many times the calls per second of the ORM: here **more is better** for λORM.

| Callers | λORM / EF Core |
| ---: | ---: |
| 1 | 1.4× |
| 8 | 3.0× |
| 32 | 3.5× |
| 128 | 3.3× |

### What they say

- **The reads of many rows are near EF Core**: 10 000 rows take the same, 100 000 take 0.9 times as long, and the million by batches 1.4. The rows come in binary, straight into the classes.
- **EF Core is faster in the small lists**: 1 000 rows take 3.4 ms with λORM and 1.0 with EF Core. With 3 columns, 100 000 rows take 1.3 times as long.
- **`read.find` is about the same in both** (1.1×), with the gateway in the middle.
- **The includes are where λORM wins the most**: the ones of many levels take from 0.4 to 0.5 times as long, and `include.many` 0.5, in one request. With the default of EF Core the parents
  come again in each row, and the database and the program work more: in `deep.tree.1k`, 1.7 seconds of CPU against 0.7. `AsSplitQuery` could be better for EF Core there: it is only measured in
  `include.lazy.batch`.
- **N+1:** in `include.lazy`, the 504 statements of EF Core take 14 times as long as the request of λORM. With the lines of all the orders together, EF Core is a little faster (1.2×).
- **When the database does the work, both are about the same**: the groups and the joins.
- **Concurrency:** λORM answers more calls in all the cases, and 3.5 times as many with 32 callers. With EF Core the database works at 3.6 of its 4 cores.
- **λORM needs less memory** in almost all: 153 MB for 100 000 lines, against 201, and 76 by batches, against 122. Only in `deep.tree.1k` it needs more.

### Reads

| Query | What it reads | λORM | EF Core | λORM / EF Core |
| --- | --- | ---: | ---: | ---: |
| [`read.find`](#readfind) | 500 orders, one call each, by their key | 40.1 | 35.2 | 1.1× |
| [`read.rows.1k`](#readrows1k-readrows10k-and-readrows100k) | 1 000 lines with their 16 columns | 3.4 | 1.0 | 3.4× |
| [`read.rows.10k`](#readrows1k-readrows10k-and-readrows100k) | 10 000 lines with their 16 columns | 11.3 | 11.0 | 1.0× |

### Heavy queries

| Query | What it reads | λORM | EF Core | λORM / EF Core |
| --- | --- | ---: | ---: | ---: |
| [`read.rows.100k`](#readrows1k-readrows10k-and-readrows100k) | 100 000 lines with their 16 columns | 107 | 119 | 0.9× |
| [`read.columns.100k`](#readcolumns100k) | 100 000 lines with 3 columns | 40.0 | 30.6 | 1.3× |
| [`read.stream.1m`](#readstream1m) | 1 000 000 lines with their 16 columns, by batches | 1 259 | 889 | 1.4× |

### Groups

| Query | What it reads | λORM | EF Core | λORM / EF Core |
| --- | --- | ---: | ---: | ---: |
| [`group.pricing`](#grouppricing) | Q1 of TPC-H: 10 totals of 5 900 000 lines, in 4 groups | 1 263 | 1 253 | 1.0× |
| [`group.join`](#groupjoin) | the sales of a year by the nation of the supplier: 5 tables, 5 groups | 2 251 | 2 223 | 1.0× |
| [`group.many`](#groupmany) | the totals of the customers with 10 orders or more: some 77 000 groups | 431 | 430 | 1.0× |

### Joins

| Query | What it reads | λORM | EF Core | λORM / EF Core |
| --- | --- | ---: | ---: | ---: |
| [`join.detail`](#joindetail) | 20 000 lines with columns of 6 tables, in flat rows | 83.8 | 77.0 | 1.1× |
| [`join.filter`](#joinfilter) | the lines of a month, a segment and a brand: the filters are of other tables | 74.4 | 67.4 | 1.1× |
| [`join.top`](#jointop) | Q3 of TPC-H: the 10 orders not sent yet with the highest revenue | 207 | 198 | 1.0× |

### Includes

| Query | What it reads | λORM | EF Core | λORM / EF Core |
| --- | --- | ---: | ---: | ---: |
| [`include.one`](#includeone) | 10 000 orders with their customer | 31.1 | 36.1 | 0.9× |
| [`include.many`](#includemany) | 10 000 orders with their 40 000 lines | 73.8 | 160 | 0.5× |
| [`include.lazy`](#includelazy) | 500 orders, and the lines of each when they are used (LAZY) | 5.7 | 81.7 | 0.1× |
| [`include.lazy.batch`](#includelazybatch) | the same, with the lines of all the orders asked for together | 6.2 | 5.2 | 1.2× |

### Includes of many levels

| Query | What it reads | λORM | EF Core | λORM / EF Core |
| --- | --- | ---: | ---: | ---: |
| [`deep.chain`](#deepchain) | 10 000 lines with their order, customer, part and supplier, up to the regions: 4 levels to one | 93.8 | 212 | 0.4× |
| [`deep.tree.100`](#deeptree100-and-deeptree1k) | 100 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 13 000 objects | 33.0 | 71.1 | 0.5× |
| [`deep.tree.1k`](#deeptree100-and-deeptree1k) | 1 000 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 130 000 objects | 266 | 724 | 0.4× |
| [`deep.five`](#deepfive) | 20 suppliers with their 12 000 lines, the part, the order, its customer, nation and region: 5 levels | 102 | 237 | 0.4× |

### Concurrency

A mix of 5 small queries from several callers at the same time (tasks). **Calls per second: more is better.**

| Callers | λORM | EF Core | λORM: p50 / p95 | EF Core: p50 / p95 |
| ---: | ---: | ---: | ---: | ---: |
| 1 | 1 900 | 1 363 | 0.3 / 1.6 ms | 0.3 / 2.7 ms |
| 8 | 10 314 | 3 404 | 0.4 / 2.6 ms | 0.5 / 5.5 ms |
| 32 | 11 571 | 3 351 | 2.4 / 5.5 ms | 5.2 / 49.0 ms |
| 128 | 11 316 | 3 441 | 11.1 / 15.2 ms | 25.3 / 69.4 ms |

No call failed, and none gave another result under the load.

### Trips, CPU and memory

Of one execution. The trips are the requests to the gateway, or the statements that the ORM sends. **The CPU adds the one of the program, the
gateway and the database.** `MB` is the highest memory of the program.

| Query | λORM: trips | EF Core: trips | λORM: CPU (ms) | EF Core: CPU (ms) | λORM: MB | EF Core: MB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 500 | 500 | 93.4 | 100 | 85.0 | 125 |
| `read.rows.1k` | 1 | 1 | 3.6 | 3.4 | 79.0 | 126 |
| `read.rows.10k` | 1 | 1 | 30.8 | 31.1 | 134 | 164 |
| `read.rows.100k` | 1 | 1 | 345 | 265 | 153 | 201 |
| `read.columns.100k` | 1 | 1 | 114 | 76.1 | 91.0 | 139 |
| `read.stream.1m` | 1 | 1 | 3 196 | 2 672 | 76.0 | 122 |
| `group.pricing` | 1 | 1 | 3 844 | 3 839 | 57.0 | 106 |
| `group.join` | 1 | 1 | 2 365 | 2 304 | 57.0 | 108 |
| `group.many` | 1 | 1 | 1 090 | 1 102 | 87.0 | 137 |
| `join.detail` | 1 | 1 | 281 | 249 | 122 | 162 |
| `join.filter` | 1 | 1 | 226 | 218 | 80.0 | 127 |
| `join.top` | 1 | 1 | 595 | 593 | 65.0 | 114 |
| `include.one` | 1 | 1 | 69.9 | 99.6 | 128 | 166 |
| `include.many` | 1 | 1 | 204 | 359 | 161 | 173 |
| `include.lazy` | 1 | 504 | 9.6 | 195 | 73.0 | 152 |
| `include.lazy.batch` | 1 | 2 | 9.5 | 11.7 | 72.0 | 133 |
| `deep.chain` | 1 | 1 | 179 | 561 | 157 | 185 |
| `deep.tree.100` | 1 | 1 | 57.6 | 172 | 90.0 | 133 |
| `deep.tree.1k` | 1 | 1 | 655 | 1 685 | 232 | 216 |
| `deep.five` | 1 | 1 | 211 | 489 | 158 | 185 |

## How each one reads

- **EF Core** reads without tracking (`NoTracking`), with a pool of contexts. `Include` brings everything in **one statement with `JOIN`**, its default: the columns of the
  parent come again in each row of the list. `include.lazy.batch` uses `AsSplitQuery`, that is a statement for each list.
- **`include.lazy`** asks for the lines of each order with `LoadAsync`, that needs the context to track the orders.
- **All the queries are LINQ**, also the totals: none needs SQL.

## Bugs and opportunities

Found with this test and reading the code of the client, to work on them later. **What each one would gain is not measured**, unless it says so.

### Bugs

None found: all the results are the expected ones, and no call failed.

### Done

| What | What it gave |
|---|---|
| The rows are decoded while they arrive, from the bytes into the classes, also in the streams. The answer was a `string` and a tree of `JsonNode` first | With the next one: `read.rows.100k`, from 605 ms and 1 060 MB to 103 ms and 144 MB |
| The rows in binary (`application/vnd.lambdaorm.rows`), straight into the classes. An older gateway answers JSON, as before | `read.stream.1m`, from 3 294 ms to 1 267; `include.many`, from 319 to 92.5 |

All of it is in the client since 0.11.0. The times are of the morning of 2026-12-29, not of the tables of above. Before is a run of that morning with the client 0.10.0 and an earlier build of the gateway. EF Core took from 0.7 to 0.9 times as long in the second one, because the machine was less busy: that part is not of the changes.

### Opportunities

| | What to do | What it would improve | How it is known |
|---|---|---|---|
| **O1** | Measure if compressed answers are good, and in which network. The gateway does not compress them (seen with 9.52.1), though this client already accepts them (`AutomaticDecompression` with `gzip` and `br`). In a fast network it is CPU in both sides; in a slow one it helps | The large answers, in a slow network | Seen in the answers: none came compressed. What it would give is not measured |

## The conditions

| | |
|---|---|
| Date | 2026-12-31 |
| Gateway | 9.52.1 |
| Program | LambdaOrm.DataGateway.Client 0.13.0, EF Core 10.0.16 with Npgsql 10.0.4 (.NET 10) |
| Database | PostgreSQL 17 (`postgres:17-alpine`) |
| Data | TPC-H, scale factor 1: 6 000 000 lines, 1 500 000 orders, 150 000 customers |
| Machine | Intel Core i7-14700HX (28 threads), 31 GB, Linux, Docker 29.1.3 |

The program has 2 CPU and 4 GB; the gateway and the database, 4 and 4 GB each. All of them have 10 connections to the database at most. The
rest is the same for all the languages: [the conditions](../README.md#the-conditions).

## Run it

```sh
./start --wait                          # everything, about 12 minutes
./start --only deep --wait              # only some queries
./start --only /efcore --wait            # only one variant
./start --sf 0.01 --quick --wait        # only check the results: its times say nothing
```

The options are the ones of [comparison/java](../java/README.md#run-it), and `./stop` stops it. The versions of the libraries are in
[Dockerfile](app/Dockerfile), and the program in [app](app).

## The queries

How each one is written. The one of λORM is a text, the same in every language, that the client runs:

```csharp
var orders = await client.ExecuteAsync<List<Order>>("Orders.filter(p => p.orderKey <= last)", new Dictionary<string, object?> { ["last"] = 40000 });
```

The ones of the ORMs are the ones of the program, in [app](app), without what it does with the rows. The names (`last`, `from`…) are the data of the query.

### read.find

500 orders, one call each, by their key.

λORM:

```js
Orders.filter(p => p.orderKey == key)
```

EF Core:

```csharp
await db.Orders.SingleAsync(o => o.OrderKey == key);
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

EF Core:

```csharp
await db.LineItems.OrderBy(l => l.OrderKey).ThenBy(l => l.LineNumber).Take(1000).ToListAsync();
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

EF Core:

```csharp
await db.LineItems.OrderBy(l => l.OrderKey).ThenBy(l => l.LineNumber).Take(100000)
    .Select(l => new LinePrice(l.OrderKey, l.LineNumber, l.ExtendedPrice)).ToListAsync();
```

### read.stream.1m

1 000 000 lines with their 16 columns, by batches.

λORM:

```js
LineItems.sort(p => [p.orderKey, p.lineNumber]).page(1, 1000000)
```

EF Core:

```csharp
await foreach (var line in db.LineItems.OrderBy(l => l.OrderKey).ThenBy(l => l.LineNumber).Take(1000000).AsAsyncEnumerable()) { }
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

EF Core:

```csharp
await db.LineItems.Where(l => l.ShipDate <= until)
    .GroupBy(l => new { l.ReturnFlag, l.LineStatus }).OrderBy(g => g.Key.ReturnFlag).ThenBy(g => g.Key.LineStatus)
    .Select(g => new Pricing(g.Key.ReturnFlag, g.Key.LineStatus, g.Sum(l => l.Quantity), g.Sum(l => l.ExtendedPrice),
        g.Sum(l => l.ExtendedPrice * (1 - l.Discount)), g.Sum(l => l.ExtendedPrice * (1 - l.Discount) * (1 + l.Tax)),
        g.Average(l => l.Quantity), g.Average(l => l.ExtendedPrice), g.Average(l => l.Discount), g.Count())).ToListAsync();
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

EF Core:

```csharp
await db.LineItems
    .Where(l => l.Order.OrderDate >= from && l.Order.OrderDate < until && l.Supplier.Nation.Region.Name == region)
    .GroupBy(l => l.Supplier.Nation.Name).OrderBy(g => g.Key)
    .Select(g => new NationTotal(g.Key, g.Count(), g.Sum(l => l.ExtendedPrice * (1 - l.Discount)))).ToListAsync();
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

EF Core:

```csharp
await db.Orders.GroupBy(o => o.CustKey).Where(g => g.Count() >= least)
    .Select(g => new CustomerTotal(g.Key, g.Count(), g.Sum(o => o.TotalPrice))).ToListAsync();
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

EF Core:

```csharp
await db.LineItems.Where(l => l.OrderKey <= last)
    .Select(l => new LineDetail(l.OrderKey, l.LineNumber, l.Order.OrderDate, l.Order.Customer.Name, l.Order.Customer.Nation.Name,
        l.Part.Name, l.Supplier.Name, l.ExtendedPrice)).ToListAsync();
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

EF Core:

```csharp
await db.LineItems
    .Where(l => l.Order.OrderDate >= from && l.Order.OrderDate < until && l.Order.Customer.MktSegment == segment && l.Part.Brand == brand)
    .Select(l => new LineDetail(/* the same as in join.detail */)).ToListAsync();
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

EF Core:

```csharp
await db.LineItems.Where(l => l.Order.Customer.MktSegment == segment && l.Order.OrderDate < day && l.ShipDate > day)
    .GroupBy(l => new { l.OrderKey, l.Order.OrderDate, l.Order.ShipPriority })
    .Select(g => new { g.Key.OrderKey, g.Key.OrderDate, g.Key.ShipPriority, Revenue = g.Sum(l => l.ExtendedPrice * (1 - l.Discount)) })
    .OrderByDescending(t => t.Revenue).ThenBy(t => t.OrderDate).Take(10)
    .Select(t => new TopOrder(t.OrderKey, t.OrderDate, t.ShipPriority, t.Revenue)).ToListAsync();
```

### include.one

10 000 orders with their customer.

Data: `last = 40000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.customer)
```

EF Core:

```csharp
await db.Orders.Where(o => o.OrderKey <= last).Include(o => o.Customer).ToListAsync();
```

### include.many

10 000 orders with their 40 000 lines.

Data: `last = 40000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
```

EF Core:

```csharp
await db.Orders.Where(o => o.OrderKey <= last).Include(o => o.LineItems).ToListAsync();
```

### include.lazy

500 orders, and the lines of each when they are used (LAZY).

Data: `last = 2000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
```

EF Core:

```csharp
// the lines of each order are asked for when they are used
var orders = await db.Orders.Where(o => o.OrderKey <= last).AsTracking().ToListAsync();
foreach (var order in orders) await db.Entry(order).Collection(o => o.LineItems).LoadAsync();
```

### include.lazy.batch

The same, with the lines of all the orders asked for together.

Data: `last = 2000`.

λORM:

```js
Orders.filter(p => p.orderKey <= last).include(p => p.lineItems)
```

EF Core:

```csharp
await db.Orders.Where(o => o.OrderKey <= last).Include(o => o.LineItems).AsSplitQuery().ToListAsync();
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

EF Core:

```csharp
await db.LineItems.Where(l => l.OrderKey <= last)
    .Include(l => l.Order.Customer.Nation.Region).Include(l => l.Part).Include(l => l.Supplier.Nation.Region).ToListAsync();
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

EF Core:

```csharp
await db.Customers.Where(c => c.CustKey <= last).Include(c => c.Nation.Region)
    .Include(c => c.Orders).ThenInclude(o => o.LineItems).ThenInclude(l => l.Part)
    .Include(c => c.Orders).ThenInclude(o => o.LineItems).ThenInclude(l => l.Supplier).ToListAsync();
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

EF Core:

```csharp
await db.Suppliers.Where(s => s.SuppKey <= last)
    .Include(s => s.LineItems).ThenInclude(l => l.Part)
    .Include(s => s.LineItems).ThenInclude(l => l.Order.Customer.Nation.Region).ToListAsync();
```

### The queries of the concurrency

Each caller runs these five, one after the other, with another key each time.

**Order with its customer and lines**

λORM:

```js
Orders.filter(p => p.orderKey == key).include(p => [p.customer, p.lineItems])
```

EF Core:

```csharp
await db.Orders.Where(o => o.OrderKey == key).Include(o => o.Customer).Include(o => o.LineItems).ToListAsync();
```

**Last 20 orders of a customer**

λORM:

```js
Orders.filter(p => p.custKey == key).sort(p => [desc(p.orderDate), p.orderKey]).page(1, 20)
```

EF Core:

```csharp
await db.Orders.Where(o => o.CustKey == key).OrderByDescending(o => o.OrderDate).ThenBy(o => o.OrderKey).Take(20).ToListAsync();
```

**Totals of a customer by state**

λORM:

```js
Orders
  .filter(p => p.custKey == key)
  .map(p => ({ status: p.orderStatus, orders: count(1), total: sum(p.totalPrice) }))
```

EF Core:

```csharp
await db.Orders.Where(o => o.CustKey == key).GroupBy(o => o.OrderStatus)
    .Select(g => new StatusTotal(g.Key, g.Count(), g.Sum(o => o.TotalPrice))).ToListAsync();
```

**Lines of an order with the name of their part**

λORM:

```js
LineItems
  .filter(p => p.orderKey == key)
  .map(p => ({ lineNumber: p.lineNumber, part: p.part.name, quantity: p.quantity, extendedPrice: p.extendedPrice }))
```

EF Core:

```csharp
await db.LineItems.Where(l => l.OrderKey == key)
    .Select(l => new PartLine(l.LineNumber, l.Part.Name, l.Quantity, l.ExtendedPrice)).ToListAsync();
```

**The whole tree of a customer, 4 levels**

λORM:

```js
Customers
  .filter(p => p.custKey == key)
  .include(p => [p.nation.include(n => n.region), p.orders.include(o => o.lineItems.include(l => [l.part, l.supplier]))])
```

EF Core:

```csharp
await db.Customers.Where(c => c.CustKey == key)/* the includes of deep.tree */.ToListAsync();
```
