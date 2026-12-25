# Tests: clients

The same [78 cases](../CASES.md#the-78-cases-of-dialects-and-clients) with each client of the gateway, one test for
each.

**Purpose:** to know if every client gives the same result. The engine (PostgreSQL 17), the data and the cases are
always the same: the only thing that changes is the client. Each test uses the **published** package, in a container
with its language. The program of the client only writes what it receives: the report compares it, so no client checks
itself.

## The tests

The link of each test opens its `start`, and its command runs it: a page of Markdown cannot run a script by itself. The
commands are relative to this folder.

| Test | Client | Version | What it checks | Run it | Takes |
|---|---|---|---|---|--:|
| [dgw](dgw/README.md) | the command line | dgw 0.7.0 | the reference: the tests of the engines use it, so what fails only with another client is of that client | [▶ start](dgw/start) `./dgw/start` | 20 s |
| [node](node/README.md) | Node | `@lambdaorm/data-gateway-client-node` 0.13.0 (Node 22) | the client of Node | [▶ start](node/start) `./node/start` | 30 s |
| [go](go/README.md) | Go | `client-go` v0.13.0 (Go 1.25) | the client of Go | [▶ start](go/start) `./go/start` | 20 s |
| [python](python/README.md) | Python | `lambdaorm-data-gateway-client` 0.5.0 (Python 3.12) | the client of Python | [▶ start](python/start) `./python/start` | 30 s |
| [rust](rust/README.md) | Rust | `lambdaorm-data-gateway-client` 0.10.0 | the client of Rust | [▶ start](rust/start) `./rust/start` | 30 s |
| [csharp](csharp/README.md) | C# | `LambdaOrm.DataGateway.Client` 0.10.0 (.NET 8) | the client of .NET | [▶ start](csharp/start) `./csharp/start` | 20 s |
| [java](java/README.md) | Java | `data-gateway-client` 0.10.0 (Java 21) | the client of Java, with the text of λORM | [▶ start](java/start) `./java/start` | 30 s |
| [java-jpa](java-jpa/README.md) | Java with JPA | `data-gateway-jpa-3.2` 0.2.3 (Java 21) | the provider of JPA: the same cases asked with entities and JPQL | [▶ start](java-jpa/start) `./java-jpa/start` | 20 s |
| [kotlin](kotlin/README.md) | Kotlin | `data-gateway-client` 0.10.0 (Kotlin 2.1, Java 21) | the client of Java, used from Kotlin | [▶ start](kotlin/start) `./kotlin/start` | 30 s |

`Takes` is the last run with the images already built.

## Run them

```sh
./node/start --wait                    # one client
./java-jpa/start --only error --wait   # only some cases
../all clients                         # all of them, one after the other, with a summary: about 5 minutes
```

`start` runs in the background, prints the folder of the results, and removes the containers at the end. `--wait` waits
and exits with the result, `--only <text>` runs only some cases, `--image <image>` chooses the gateway and `./node/stop`
stops it. The README of each test has all its options.

Requirements: Docker with Compose, `bash` and `flock` (Linux). Nothing else is installed.

## The 78 cases, one by one

They are the ones of the [dialects](../dialects/README.md). The link of each name has its detail: the data and what it
has to answer. The longest queries are cut here (`…`).

### Reads

| Name | What it checks | Query |
|---|---|---|
| [`read.key`](../CASES.md#readkey) | Reads one order by its key. | `Orders.filter(p => p.orderKey == key)` |
| [`read.compositeKey`](../CASES.md#readcompositekey) | Reads one row by a key of two properties. | `PartSupps.filter(p => p.partKey == part && p.suppKey == supp)` |
| [`read.all`](../CASES.md#readall) | Reads a whole table with all its columns. | `Customers` |
| [`read.map`](../CASES.md#readmap) | Reads some columns, with other names. | `Customers.map(p => ({ key: p.custKey, name: p.name, balance: p.acctBal }))` |
| [`read.expressions`](../CASES.md#readexpressions) | Reads columns that are calculated: a text in capitals, its length and a multiplication. | `Parts.map(p => ({ key: p.partKey, name: upper(p.name), length: len(p.name), double: p.retailPrice * 2 }))` |
| [`read.distinct`](../CASES.md#readdistinct) | Reads the combinations of two columns, without repeating them. | `Orders.distinct(p => ({ status: p.orderStatus, priority: p.orderPriority }))` |
| [`read.sort`](../CASES.md#readsort) | Sorts by three columns, one of them descending. The order of the rows is checked too. | `Customers.map(p => ({ key: p.custKey, nation: p.nationKey, balance: p.acctBal })).sort(p => [p.nation, desc(p.balance), p.key])` |
| [`read.page.first`](../CASES.md#readpagefirst) | Reads the first page of 100 rows. | `Orders.map(p => ({ key: p.orderKey, total: p.totalPrice })).sort(p => p.key).page(1, 100)` |
| [`read.page.deep`](../CASES.md#readpagedeep) | Reads the page 150, the last one: 14 900 rows are skipped. With scale factor 0.001 there are not so many orders, and it has to come empty. | `Orders.map(p => ({ key: p.orderKey, total: p.totalPrice })).sort(p => p.key).page(150, 100)` |

### Filters

| Name | What it checks | Query |
|---|---|---|
| [`filter.comparison`](../CASES.md#filtercomparison) | Compares with `>`, `<=` and `!=`, with the values in variables. | `Orders.filter(p => p.totalPrice > low && p.totalPrice <= high && p.orderStatus != status).map(p => ({ n: count(1) }))` |
| [`filter.between`](../CASES.md#filterbetween) | A range that includes both ends: 0.03 and 0.05 count. | `LineItems.filter(p => between(p.discount, 0.03, 0.05)).map(p => ({ n: count(1) }))` |
| [`filter.list.literal`](../CASES.md#filterlistliteral) | A value of a list that is written in the query. | `Orders.filter(p => in(p.orderPriority, ["1-URGENT", "2-HIGH"])).map(p => ({ n: count(1) }))` |
| [`filter.list.variable`](../CASES.md#filterlistvariable) | A value of a list that arrives in a variable. | `Orders.filter(p => in(p.orderStatus, statuses)).map(p => ({ n: count(1) }))` |
| [`filter.text.startsWith`](../CASES.md#filtertextstartswith) | Texts that start with another one. | `Parts.filter(p => startsWith(p.type, prefix)).map(p => ({ n: count(1) }))` |
| [`filter.text.includes`](../CASES.md#filtertextincludes) | Texts that have another one inside. | `Parts.filter(p => includes(p.name, text)).map(p => ({ n: count(1) }))` |
| [`filter.text.literal`](../CASES.md#filtertextliteral) | `%` and `_` in the text searched are not wildcards: no part has them. | `Parts.filter(p => includes(p.name, text) \|\| startsWith(p.type, prefix)).map(p => ({ n: count(1) }))` |
| [`filter.date.equal`](../CASES.md#filterdateequal) | The orders of one day. | `Orders.filter(p => p.orderDate == day).map(p => ({ n: count(1) }))` |
| [`filter.date.range`](../CASES.md#filterdaterange) | The orders of a year, with the first day inside and the last one outside. | `Orders.filter(p => p.orderDate >= since && p.orderDate < until).map(p => ({ n: count(1) }))` |
| [`filter.variable.reserved`](../CASES.md#filtervariablereserved) | The same as `filter.date.range`, but its variables are called `from` and `to`, that are reserved words of SQL. | `Orders.filter(p => p.orderDate >= from && p.orderDate < to).map(p => ({ n: count(1) }))` |
| [`filter.date.parts`](../CASES.md#filterdateparts) | Filters by the year and the month of a date. | `Orders.filter(p => year(p.orderDate) == 1995 && month(p.orderDate) == 3).map(p => ({ n: count(1) }))` |
| [`filter.and.or.not`](../CASES.md#filterandornot) | Combines `&&`, `\|\|`, `!` and parentheses. | `Orders.filter(p => (p.orderStatus == "F" \|\| p.orderStatus == "P") && !(p.totalPrice < 100000)).map(p => ({ n: count(1) }))` |

### Relations

| Name | What it checks | Query |
|---|---|---|
| [`join.one`](../CASES.md#joinone) | Filters by a field of a relation and reads another one: a join. | `Orders.filter(p => p.customer.mktSegment == segment).map(p => ({ key: p.orderKey, customer: p.customer.name }))` |
| [`join.several`](../CASES.md#joinseveral) | The same through three relations: customer, nation and region. | `Orders.filter(p => p.customer.nation.region.name == region).map(p => ({ key: p.orderKey, nation: p.customer.nation.name }))` |
| [`include.one`](../CASES.md#includeone) | Each order with its customer, as an object inside it. | `Orders.filter(p => p.orderKey <= 100).include(p => p.customer.map(c => c.name)).map(p => p.orderKey)` |
| [`include.many`](../CASES.md#includemany) | Each order with its lines, as a list inside it. | `Orders.filter(p => p.orderKey <= 100).include(p => p.lineItems.map(l => [l.lineNumber, l.quantity])).map(p => p.orderKey)` |
| [`include.nested`](../CASES.md#includenested) | Two levels: each order with its customer and the nation of the customer, and with its lines and the part of each line. | `Orders.filter(p => p.orderKey <= 100).include(p => [p.customer.include(c => c.nation.map(n => n.name)) …` |
| [`include.filtered`](../CASES.md#includefiltered) | Each customer only with the orders that are finished. A customer without any has to come too, with its list empty. | `Customers.filter(p => p.custKey <= 100).include(p => p.orders.filter(o => o.orderStatus == "F").map(o => o.orderKey)).map(p => p.custKey)` |

### Aggregates

| Name | What it checks | Query |
|---|---|---|
| [`aggregate.all`](../CASES.md#aggregateall) | `sum`, `avg`, `min`, `max` and `count` of a whole table. | `LineItems.map(p => ({ sum: sum(p.quantity), avg: avg(p.discount), min: min(p.extendedPrice), max: max(p.shipDate), count: count(1) }))` |
| [`aggregate.empty`](../CASES.md#aggregateempty) | Counts over no rows: it has to answer one row with a `0`, and not an empty list. | `Orders.filter(p => p.orderKey == 0).map(p => ({ count: count(1) }))` |
| [`aggregate.group`](../CASES.md#aggregategroup) | Adds up by two columns. λORM groups by the ones that are not aggregates. | `LineItems.map(p => ({ mode: p.shipMode, status: p.lineStatus, quantity: sum(p.quantity) }))` |
| [`aggregate.group.relation`](../CASES.md#aggregategrouprelation) | Groups by a field that is three relations away. | `LineItems.map(p => ({ region: p.supplier.nation.region.name, quantity: sum(p.quantity) })).sort(p => p.region)` |
| [`aggregate.group.year`](../CASES.md#aggregategroupyear) | Groups by the year of a date. | `Orders.map(p => ({ year: year(p.orderDate), orders: count(1), total: sum(p.totalPrice) })).sort(p => p.year)` |
| [`aggregate.having`](../CASES.md#aggregatehaving) | Only the groups that meet a condition: the customers with more than 25 orders. | `Orders.having(p => count(1) > 25).map(p => ({ customer: p.custKey, orders: count(1) })).sort(p => p.customer)` |

### Subqueries

| Name | What it checks | Query |
|---|---|---|
| [`subquery.average`](../CASES.md#subqueryaverage) | Compares each row with an aggregate of another query: the customers with a balance over the average. | `Customers.filter(p => p.acctBal > Customers.map(c => ({ average: avg(c.acctBal) }))).map(p => p.custKey)` |

### TPC-H

| Name | What it checks | Query |
|---|---|---|
| [`tpch.q01`](../CASES.md#tpchq01) | Q1 of TPC-H, the summary of prices: it reads almost the whole table and calculates eight aggregates in four groups. | `LineItems.filter(p => p.shipDate <= until) …` |
| [`tpch.q03`](../CASES.md#tpchq03) | Q3 of TPC-H, the ten orders not sent yet with the highest revenue: joins, groups, sort and a page. | `LineItems.filter(p => p.order.customer.mktSegment == segment && p.order.orderDate < day && p.shipDate > day) …` |
| [`tpch.q05`](../CASES.md#tpchq05) | Q5 of TPC-H, the revenue of each nation of a region: the query with the most relations, and a condition between two of them. | `LineItems.filter(p => p.supplier.nationKey == p.order.customer.nationKey && p.supplier.nation.region.name == region && p …` |
| [`tpch.q06`](../CASES.md#tpchq06) | Q6 of TPC-H, what would be earned without some discounts: a filter with ranges and only one aggregate. | `LineItems.filter(p => p.shipDate >= since && p.shipDate < until && between(p.discount, 0.05, 0.07) && p.quantity < 24) …` |

### Streaming

| Name | What it checks | Query |
|---|---|---|
| [`stream.batch.100`](../CASES.md#streambatch100) | Reads a whole table by small batches: 100 rows each. With `stream`. | `Orders` |
| [`stream.batch.5000`](../CASES.md#streambatch5000) | Reads the largest table by batches of 5 000 rows. With `stream`. | `LineItems` |
| [`stream.include`](../CASES.md#streaminclude) | Reads by batches of 1 000 orders, each one with its lines. With `stream`. | `Orders.include(p => p.lineItems.map(l => [l.lineNumber, l.quantity])).map(p => p.orderKey)` |

### Writes

| Name | What it checks | Query |
|---|---|---|
| [`write.insert`](../CASES.md#writeinsert) | Inserts one row and reads it: all its columns have to be equal. | `Parts.insert()` |
| [`write.insert.include`](../CASES.md#writeinsertinclude) | Inserts an order with its two lines in one call. The lines do not bring the key of the order: λORM puts it. | `Orders.insert().include(p => p.lineItems)` |
| [`write.update.key`](../CASES.md#writeupdatekey) | Changes a whole row, that it finds by its key. The one next to it must not change. | `Parts.update()` |
| [`write.update.map`](../CASES.md#writeupdatemap) | Changes only one column of a row. Its other columns and the row next to it must not change. | `Parts.update(p => ({ partSize: newSize })).filter(p => p.partKey == partKey)` |
| [`write.updateAll`](../CASES.md#writeupdateall) | Changes every row that meets a filter, with a value calculated from the one it had. | `Parts.updateAll(p => ({ partSize: p.partSize + 1 })).filter(p => p.partKey >= 900400000 && p.partKey < 900500000)` |
| [`write.delete`](../CASES.md#writedelete) | Deletes one of two rows: the other one has to stay. | `Parts.delete().filter(p => p.partKey == key)` |
| [`write.upsert.insert`](../CASES.md#writeupsertinsert) | `upsert` of a key that does not exist: it inserts it. | `Parts.upsert()` |
| [`write.upsert.update`](../CASES.md#writeupsertupdate) | `upsert` of a key that exists: it changes it. | `Parts.upsert()` |

### Bulk writes

| Name | What it checks | Query |
|---|---|---|
| [`bulk.insert.1`](../CASES.md#bulkinsert1) | `bulkInsert` with only one row, the smallest list. | `Parts.bulkInsert()` |
| [`bulk.insert.100`](../CASES.md#bulkinsert100) | `bulkInsert` of 100 rows. | `Parts.bulkInsert()` |
| [`bulk.insert.1000`](../CASES.md#bulkinsert1000) | `bulkInsert` of 1 000 rows. | `Parts.bulkInsert()` |
| [`bulk.insert.10000`](../CASES.md#bulkinsert10000) | `bulkInsert` of 10 000 rows, 90 000 values: more than the parameters that several engines accept in a statement, so λORM has to split it. | `Parts.bulkInsert()` |
| [`bulk.insert.include`](../CASES.md#bulkinsertinclude) | Inserts 500 orders with 3 lines each one, in one call. | `Orders.bulkInsert().include(p => p.lineItems)` |
| [`bulk.merge`](../CASES.md#bulkmerge) | Sends 1 000 rows when 500 of them exist: it has to change those and insert the others. | `Parts.bulkMerge()` |
| [`bulk.updateAll`](../CASES.md#bulkupdateall) | Changes 5 000 rows with one call. | `Parts.updateAll(p => ({ partSize: p.partSize * 2 })).filter(p => p.partKey >= 901400000 && p.partKey < 901500000)` |
| [`bulk.delete`](../CASES.md#bulkdelete) | Deletes 4 000 of 5 000 rows with one call: the other 1 000 have to stay. | `Parts.delete().filter(p => p.partKey >= since && p.partKey < until)` |
| [`bulk.deleteList`](../CASES.md#bulkdeletelist) | Deletes 1 000 of 1 100 rows by sending the list of them: the other 100 have to stay. | `Parts.bulkDelete()` |

### Transactions

| Name | What it checks | Query |
|---|---|---|
| [`transaction.commit`](../CASES.md#transactioncommit) | A script that inserts, changes and reads the same row: it has to read what it wrote, and the row has to stay. | `orm.execute("Regions.insert()", region); orm.execute("Regions.updateAll(p => ({ name: name })) …` |
| [`transaction.rollback`](../CASES.md#transactionrollback) | A script that inserts and then fails by its own decision (`throw`): the row must not stay. | `orm.execute("Regions.insert()", region); throw { status: 422, message: "fails after the insert" }` |
| [`transaction.rollback.database`](../CASES.md#transactionrollbackdatabase) | A script that inserts the same key twice: the database rejects the second one, and the first one must not stay. | `orm.execute("Regions.insert()", region); orm.execute("Regions.insert()", region)` |

### Errors

| Name | What it checks | Query |
|---|---|---|
| [`error.unique`](../CASES.md#errorunique) | Inserts a key that exists. | `Regions.insert()` |
| [`error.foreignKey.parent`](../CASES.md#errorforeignkeyparent) | Inserts an order of a customer that does not exist. | `Orders.insert()` |
| [`error.foreignKey.children`](../CASES.md#errorforeignkeychildren) | Deletes an order that has lines. The order has to stay. | `Orders.delete().filter(p => p.orderKey == 1)` |
| [`error.required`](../CASES.md#errorrequired) | Inserts a row without a mandatory property (`name`). | `Regions.insert()` |
| [`error.syntax`](../CASES.md#errorsyntax) | A query that is cut in the middle. | `Regions.filter(p => p.name ==` |
| [`error.entity`](../CASES.md#errorentity) | An entity that does not exist. | `Regionz` |
| [`error.property`](../CASES.md#errorproperty) | A property that does not exist. | `Regions.filter(p => p.nme == "ASIA")` |

### Types

| Name | What it checks | Query |
|---|---|---|
| [`type.null`](../CASES.md#typenull) | Inserts a row without an optional property, and finds it with `isNull`. | `Regions.insert()` |
| [`type.text.empty`](../CASES.md#typetextempty) | Inserts an empty text, and finds it with `== ""`: it must not be a null. | `Regions.insert()` |
| [`type.reservedNames`](../CASES.md#typereservednames) | An entity whose properties are called `comment` and `size`, reserved words in Oracle. | `Notes.insert()` |
| [`type.reservedNames.bulk`](../CASES.md#typereservednamesbulk) | The same with `bulkInsert`. | `Notes.bulkInsert()` |
| [`type.text.accents`](../CASES.md#typetextaccents) | Letters with accents and other signs: they are written, found and read without changes. | `Regions.insert()` |
| [`type.text.emoji`](../CASES.md#typetextemoji) | Emojis, that need 4 bytes in UTF-8. | `Regions.insert()` |
| [`type.text.quotes`](../CASES.md#typetextquotes) | Quotes, double quotes and a backslash, that break a query if they are not escaped. | `Regions.insert()` |
| [`type.decimal`](../CASES.md#typedecimal) | Decimals: the smallest one, a large negative one and a zero, without losing digits. | `Parts.bulkInsert()` |
| [`type.date`](../CASES.md#typedate) | The days next to the start of the time of Unix (1969-12-31 and 1970-01-01) and a 29th of February. | `Orders.bulkInsert()` |
| [`type.date.max`](../CASES.md#typedatemax) | The date `9999-12-31`, that many systems use as "without an end". | `Orders.insert()` |

## Results by client

Both are published images:

- **9.38.7** has the corrections of the errors that these tests found, and ran with the versions of the clients of the
  table at the start (run of 2026-12-25, 78 cases; `dgw` is 0.7.0 in both).
- **9.38.5** is the one where they were found, with the versions before those. They were 76 cases: `filter.text.literal`
  and `bulk.deleteList` were added later.

| Client | ok, 9.38.5 | Failures, 9.38.5 | ok, 9.38.7 | Failures, 9.38.7 | Unsupported, 9.38.7 |
|---|--:|--:|--:|--:|--:|
| the command line | 75 | 1 | 78 | 0 | 0 |
| Node | 75 | 1 | 78 | 0 | 0 |
| Go | 75 | 1 | 78 | 0 | 0 |
| Python | 75 | 1 | 78 | 0 | 0 |
| Rust | 75 | 1 | 78 | 0 | 0 |
| C# | 75 | 1 | 78 | 0 | 0 |
| Java | 75 | 1 | 78 | 0 | 0 |
| Java with JPA | 67 | 5 | 74 | 0 | 4 |
| Kotlin | 75 | 1 | 78 | 0 | 0 |

- The failure of 9.38.5 that the other eight share is [`type.date.max`](../CASES.md#typedatemax) (E6), an error of the
  gateway and not of the clients.
- **The five failures of JPA** were of its provider (E22): up to 0.2.2 it did not write a column that is mapped both as
  a field and as a read-only relation. An insert failed, and **an update was lost without an error**. Use 0.2.3 or later.
- The detail is in [docs/TEST_ERRORS.md](../../docs/TEST_ERRORS.md) (in Spanish).

## Java or Java with JPA

| | [java](java/README.md) | [java-jpa](java-jpa/README.md) |
|---|---|---|
| How it asks | the text of λORM | entities, JPQL, `persist` and `merge` |
| Relations | `include` | `JOIN FETCH`, or an entity graph |
| Several writes together | a script | a transaction |
| Read by batches (`stream`) | yes | no |
| `include` with a filter | yes | no |
| Needs in the gateway | – | `scripts` and `transactions` enabled |

The cost in time of JPA is measured in [performance](../performance/README.md).

## Times

Median in milliseconds with the gateway 9.38.5, measured inside the program. In `dgw` they include the start of its
process.

| Client | One row by its key | 1 500 rows | 60 000 rows by `stream` | Insert 1 row | Insert 10 000 rows |
|---|--:|--:|--:|--:|--:|
| the command line | 4.1 | 15 | 427 | 7.1 | 150 |
| Node | 2.0 | 6.1 | 195 | 2.7 | 124 |
| Go | 0.5 | 9.6 | 305 | 2.5 | 95 |
| Python | 1.2 | 8.1 | 367 | 3.1 | 133 |
| Rust | 0.6 | 7.0 | 207 | 3.3 | 159 |
| C# | 1.3 | 11 | 375 | 1.9 | 94 |
| Java | 2.2 | 12 | 330 | 3.8 | 156 |
| Java with JPA | 4.5 | 38 | – | 14 | 285 |
| Kotlin | 3.5 | 14 | 301 | 4.2 | 176 |

They are few executions of small queries, without a limit of CPU: to compare languages, use
[performance](../performance/README.md).

## Good to know

- **Only REST** is tested. The protocol of the clients (transports, roles, JWT) has its own suite in the repository of
  the gateway, `packages/conformance`.
- **Another version of a client:** `CLIENT_VERSION` in its `app/Dockerfile`. The one of `dgw` is in
  [common/tools/Dockerfile](../common/tools/Dockerfile).
- **A new case** in [common/cases](../common/cases) runs in every client without changes, except in `java-jpa`, that
  needs its translation to JPQL.
