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

Runs of 2026-12-29. The gateway has changes that **are not published yet** (the branches `feature/java-performance` of data-gateway and
lambdaorm-rust); the client (0.10.0) is the published one. Times in **milliseconds, the median: less is better**. `λORM / EF Core` is how many
times the time of EF Core: `2.0×` is the double, `0.5×` the half.

### By type of query

The geometric mean of the queries of each type, and between brackets the lowest and the highest.

| Type of query | What it is | λORM / EF Core |
| --- | --- | ---: |
| [Reads](#reads) | one call for each row, or a few rows | **2.7×** (1.3 to 4.1) |
| [Heavy queries](#heavy-queries) | 100 000 rows, and 1 000 000 by batches | **3.5×** (3.3 to 3.7) |
| [Groups](#groups) | totals: the database does the work | **1.0×** (1.0 to 1.1) |
| [Joins](#joins) | flat rows with columns of several tables | **1.0×** (0.8 to 1.4) |
| [Includes](#includes) | entities with one relation | **0.9×** (0.1 to 2.1) |
| [Includes of many levels](#includes-of-many-levels) | entities with relations of 4 and 5 levels | **1.0×** (0.8 to 1.5) |

In [concurrency](#concurrency), how many times the calls per second of the ORM: here **more is better** for λORM.

| Callers | λORM / EF Core |
| ---: | ---: |
| 1 | 1.1× |
| 8 | 2.2× |
| 32 | 2.6× |
| 128 | 2.2× |

### What they say

- **EF Core is faster when it brings many rows of one table**: λORM takes from 3.3 to 4.1 times as long. EF Core reads the binary format of PostgreSQL; the client of λORM reads JSON,
  and decodes it [twice](#bugs-and-opportunities).
- **In the trees λORM is a little faster** (0.8×), in one request. With the default of EF Core the parents come again in each row, and the database and the program work more: in
  `deep.tree.1k`, 2.0 seconds of CPU against 1.0. `AsSplitQuery` could be better for EF Core there: it is only measured in `include.lazy.batch`.
- **With one relation or the chain** (`include.one`, `include.many`, `deep.chain`) λORM takes 1.5 times as long.
- **N+1:** in `include.lazy`, the 504 statements of EF Core take 7 times as long as the request of λORM. With the lines of all the orders together, EF Core takes half the time of λORM.
- **When the database does the work, both are the same**: the groups and `join.filter`.
- **Concurrency:** λORM answers more calls in all the cases, and 2.6 times as many with 32 callers. With EF Core the database works at 3.6 of its 4 cores.
- **λORM needs much more memory** when it brings a large list: 1 060 MB for 100 000 lines, against 200. By batches (`read.stream.1m`) it is 80 MB.

### Reads

| Query | What it reads | λORM | EF Core | λORM / EF Core |
| --- | --- | ---: | ---: | ---: |
| [`read.find`](#readfind) | 500 orders, one call each, by their key | 54.1 | 42.3 | 1.3× |
| [`read.rows.1k`](#readrows1k-readrows10k-and-readrows100k) | 1 000 lines with their 16 columns | 5.9 | 1.5 | 3.9× |
| [`read.rows.10k`](#readrows1k-readrows10k-and-readrows100k) | 10 000 lines with their 16 columns | 49.7 | 12.2 | 4.1× |

### Heavy queries

| Query | What it reads | λORM | EF Core | λORM / EF Core |
| --- | --- | ---: | ---: | ---: |
| [`read.rows.100k`](#readrows1k-readrows10k-and-readrows100k) | 100 000 lines with their 16 columns | 605 | 168 | 3.6× |
| [`read.columns.100k`](#readcolumns100k) | 100 000 lines with 3 columns | 129 | 34.4 | 3.7× |
| [`read.stream.1m`](#readstream1m) | 1 000 000 lines with their 16 columns, by batches | 3 294 | 991 | 3.3× |

### Groups

| Query | What it reads | λORM | EF Core | λORM / EF Core |
| --- | --- | ---: | ---: | ---: |
| [`group.pricing`](#grouppricing) | Q1 of TPC-H: 10 totals of 5 900 000 lines, in 4 groups | 1 532 | 1 450 | 1.1× |
| [`group.join`](#groupjoin) | the sales of a year by the nation of the supplier: 5 tables, 5 groups | 2 923 | 2 802 | 1.0× |
| [`group.many`](#groupmany) | the totals of the customers with 10 orders or more: some 77 000 groups | 567 | 561 | 1.0× |

### Joins

| Query | What it reads | λORM | EF Core | λORM / EF Core |
| --- | --- | ---: | ---: | ---: |
| [`join.detail`](#joindetail) | 20 000 lines with columns of 6 tables, in flat rows | 132 | 97.9 | 1.4× |
| [`join.filter`](#joinfilter) | the lines of a month, a segment and a brand: the filters are of other tables | 80.4 | 80.4 | 1.0× |
| [`join.top`](#jointop) | Q3 of TPC-H: the 10 orders not sent yet with the highest revenue | 246 | 311 | 0.8× |

### Includes

| Query | What it reads | λORM | EF Core | λORM / EF Core |
| --- | --- | ---: | ---: | ---: |
| [`include.one`](#includeone) | 10 000 orders with their customer | 81.6 | 55.2 | 1.5× |
| [`include.many`](#includemany) | 10 000 orders with their 40 000 lines | 319 | 208 | 1.5× |
| [`include.lazy`](#includelazy) | 500 orders, and the lines of each when they are used (LAZY) | 16.2 | 115 | 0.1× |
| [`include.lazy.batch`](#includelazybatch) | the same, with the lines of all the orders asked for together | 14.4 | 6.7 | 2.1× |

### Includes of many levels

| Query | What it reads | λORM | EF Core | λORM / EF Core |
| --- | --- | ---: | ---: | ---: |
| [`deep.chain`](#deepchain) | 10 000 lines with their order, customer, part and supplier, up to the regions: 4 levels to one | 270 | 185 | 1.5× |
| [`deep.tree.100`](#deeptree100-and-deeptree1k) | 100 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 13 000 objects | 73.6 | 91.1 | 0.8× |
| [`deep.tree.1k`](#deeptree100-and-deeptree1k) | 1 000 customers with their nation, region, orders, lines, parts and suppliers: 4 levels, 130 000 objects | 658 | 842 | 0.8× |
| [`deep.five`](#deepfive) | 20 suppliers with their 12 000 lines, the part, the order, its customer, nation and region: 5 levels | 253 | 279 | 0.9× |

### Concurrency

A mix of 5 small queries from several callers at the same time (tasks). **Calls per second: more is better.**

| Callers | λORM | EF Core | λORM: p50 / p95 | EF Core: p50 / p95 |
| ---: | ---: | ---: | ---: | ---: |
| 1 | 1 471 | 1 281 | 0.3 / 2.3 ms | 0.3 / 2.9 ms |
| 8 | 6 851 | 3 136 | 0.5 / 4.1 ms | 0.6 / 6.1 ms |
| 32 | 7 178 | 2 774 | 3.1 / 11.0 ms | 6.5 / 50.4 ms |
| 128 | 6 824 | 3 121 | 14.9 / 46.6 ms | 29.7 / 73.2 ms |

No call failed, and none gave another result under the load.

### Trips, CPU and memory

Of one execution. The trips are the requests to the gateway, or the statements that the ORM sends. **The CPU adds the one of the program, the
gateway and the database.** `MB` is the highest memory of the program.

| Query | λORM: trips | EF Core: trips | λORM: CPU (ms) | EF Core: CPU (ms) | λORM: MB | EF Core: MB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 500 | 500 | 108 | 116 | 79.0 | 127 |
| `read.rows.1k` | 1 | 1 | 8.0 | 4.3 | 73.0 | 127 |
| `read.rows.10k` | 1 | 1 | 72.3 | 35.7 | 235 | 165 |
| `read.rows.100k` | 1 | 1 | 846 | 356 | 1 060 | 200 |
| `read.columns.100k` | 1 | 1 | 217 | 82.3 | 353 | 142 |
| `read.stream.1m` | 1 | 1 | 7 551 | 2 862 | 80.0 | 123 |
| `group.pricing` | 1 | 1 | 4 629 | 4 471 | 55.0 | 109 |
| `group.join` | 1 | 1 | 2 995 | 2 878 | 57.0 | 111 |
| `group.many` | 1 | 1 | 1 360 | 1 384 | 296 | 140 |
| `join.detail` | 1 | 1 | 356 | 297 | 177 | 160 |
| `join.filter` | 1 | 1 | 276 | 246 | 68.0 | 126 |
| `join.top` | 1 | 1 | 725 | 1 034 | 60.0 | 110 |
| `include.one` | 1 | 1 | 124 | 167 | 274 | 165 |
| `include.many` | 1 | 1 | 486 | 441 | 534 | 175 |
| `include.lazy` | 1 | 504 | 20.8 | 272 | 94.0 | 149 |
| `include.lazy.batch` | 1 | 2 | 18.1 | 13.1 | 100 | 135 |
| `deep.chain` | 1 | 1 | 372 | 500 | 629 | 191 |
| `deep.tree.100` | 1 | 1 | 130 | 201 | 203 | 134 |
| `deep.tree.1k` | 1 | 1 | 1 022 | 2 041 | 1 127 | 226 |
| `deep.five` | 1 | 1 | 386 | 558 | 452 | 180 |

## How each one reads

- **EF Core** reads without tracking (`NoTracking`), with a pool of contexts. `Include` brings everything in **one statement with `JOIN`**, its default: the columns of the
  parent come again in each row of the list. `include.lazy.batch` uses `AsSplitQuery`, that is a statement for each list.
- **`include.lazy`** asks for the lines of each order with `LoadAsync`, that needs the context to track the orders.
- **All the queries are LINQ**, also the totals: none needs SQL.

## Bugs and opportunities

Found with this test and reading the code of the client, to work on them later. **What each one would gain is not measured**, unless it says so.

### Bugs

None found: all the results are the expected ones, and no call failed.

### Opportunities

The first ones are the ones that should give the most.

| | What to do | What it would improve | How it is known |
|---|---|---|---|
| **O1** | Decode the answer once, from its stream. Today the whole answer is a `string`, then a tree of `JsonNode` (`RestTransport.cs`), and then the classes from that tree (`GatewayClient.cs`, `Deserialize`) | All that brings rows, and the memory of the program | Read in the code. The memory is measured: 1 060 MB in `read.rows.100k`, against 200 of EF Core |
| **O2** | The same in the stream: the bytes are a `string`, that is cut in lines, each one a `JsonNode`, and then its class (`Streams.cs`). `Utf8JsonReader` can read them from the bytes | `read.stream.1m` | Read in the code |
| **O3** | Read the rows in binary (`application/vnd.lambdaorm.rows`, `docs/ROWS_FORMAT.md` of the branch of data-gateway), straight into the classes. The gateway of the branch already sends it: the names of the columns go once, and so does an object that is in several rows. The client of Java does it | All that brings rows, and the includes the most | Read in the code |
| **O4** | Decide when to ask for compressed answers. The gateway compresses the ones of 8 KB or more when the client accepts it, and this one always does (`AutomaticDecompression` with `gzip` and `br`). In a fast network it is CPU in both sides; in a slow one it helps | The large answers | Read in the code. How much it costs here is not measured |

## The conditions

| | |
|---|---|
| Date | 2026-12-29 |
| Gateway | 9.49.0 with the changes of the branch |
| Program | LambdaOrm.DataGateway.Client 0.10.0, EF Core 10.0.16 with Npgsql 10.0.4 (.NET 10) |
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
