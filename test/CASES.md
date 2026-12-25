# The cases of the tests

What each case is: what it asks, with which data, and what it has to answer. The names are the ones of the reports, and
the ones of `--only`: `./dialects/postgres/start --only tpch.q03` runs only that one.

| Where they are used | Cases |
|---|---|
| [Dialects](dialects/README.md) and [clients](clients/README.md) | [the 78 cases](#the-78-cases-of-dialects-and-clients) |
| [Performance](performance/README.md) | [the 26 queries](#the-26-queries-of-performance) |
| [Concurrency](concurrency/README.md) | [the 9 checks](#the-9-checks-of-concurrency) and [the mix of queries](#the-mix-of-queries) |

**The data** are the ones of TPC-H: orders (`Orders`) of customers (`Customers`), with their lines (`LineItems`); parts
(`Parts`) that suppliers (`Suppliers`) sell (`PartSupps`); nations (`Nations`) and regions (`Regions`). `Notes` is only
for the cases of reserved names. The numbers of rows of this page are with scale factor `0.01`, the default one of most
of the tests.

## The 78 cases of dialects and clients

- **A read** has to answer the same as DuckDB on the same data. The order only matters if the query sorts. It runs once
  to warm up and then 5 times; the ones of `stream`, only once.
- **A write** runs once, on keys of its own (from 900 000 000). Then the test reads what was left, checks it, and
  deletes it.
- In [java-jpa](clients/java-jpa/README.md) they are asked with entities and JPQL instead of this text.

| Category | Cases |
|---|---|
| [Reads](#reads) | [`read.key`](#readkey) · [`read.compositeKey`](#readcompositekey) · [`read.all`](#readall) · [`read.map`](#readmap) · [`read.expressions`](#readexpressions) · [`read.distinct`](#readdistinct) · [`read.sort`](#readsort) · [`read.page.first`](#readpagefirst) · [`read.page.deep`](#readpagedeep) |
| [Filters](#filters) | [`filter.comparison`](#filtercomparison) · [`filter.between`](#filterbetween) · [`filter.list.literal`](#filterlistliteral) · [`filter.list.variable`](#filterlistvariable) · [`filter.text.startsWith`](#filtertextstartswith) · [`filter.text.includes`](#filtertextincludes) · [`filter.text.literal`](#filtertextliteral) · [`filter.date.equal`](#filterdateequal) · [`filter.date.range`](#filterdaterange) · [`filter.variable.reserved`](#filtervariablereserved) · [`filter.date.parts`](#filterdateparts) · [`filter.and.or.not`](#filterandornot) |
| [Relations](#relations) | [`join.one`](#joinone) · [`join.several`](#joinseveral) · [`include.one`](#includeone) · [`include.many`](#includemany) · [`include.nested`](#includenested) · [`include.filtered`](#includefiltered) |
| [Aggregates](#aggregates) | [`aggregate.all`](#aggregateall) · [`aggregate.empty`](#aggregateempty) · [`aggregate.group`](#aggregategroup) · [`aggregate.group.relation`](#aggregategrouprelation) · [`aggregate.group.year`](#aggregategroupyear) · [`aggregate.having`](#aggregatehaving) |
| [Subqueries](#subqueries) | [`subquery.average`](#subqueryaverage) |
| [TPC-H](#tpc-h) | [`tpch.q01`](#tpchq01) · [`tpch.q03`](#tpchq03) · [`tpch.q05`](#tpchq05) · [`tpch.q06`](#tpchq06) |
| [Streaming](#streaming) | [`stream.batch.100`](#streambatch100) · [`stream.batch.5000`](#streambatch5000) · [`stream.include`](#streaminclude) |
| [Writes](#writes) | [`write.insert`](#writeinsert) · [`write.insert.include`](#writeinsertinclude) · [`write.update.key`](#writeupdatekey) · [`write.update.map`](#writeupdatemap) · [`write.updateAll`](#writeupdateall) · [`write.delete`](#writedelete) · [`write.upsert.insert`](#writeupsertinsert) · [`write.upsert.update`](#writeupsertupdate) |
| [Bulk writes](#bulk-writes) | [`bulk.insert.1`](#bulkinsert1) · [`bulk.insert.100`](#bulkinsert100) · [`bulk.insert.1000`](#bulkinsert1000) · [`bulk.insert.10000`](#bulkinsert10000) · [`bulk.insert.include`](#bulkinsertinclude) · [`bulk.merge`](#bulkmerge) · [`bulk.updateAll`](#bulkupdateall) · [`bulk.delete`](#bulkdelete) · [`bulk.deleteList`](#bulkdeletelist) |
| [Transactions](#transactions) | [`transaction.commit`](#transactioncommit) · [`transaction.rollback`](#transactionrollback) · [`transaction.rollback.database`](#transactionrollbackdatabase) |
| [Errors](#errors) | [`error.unique`](#errorunique) · [`error.foreignKey.parent`](#errorforeignkeyparent) · [`error.foreignKey.children`](#errorforeignkeychildren) · [`error.required`](#errorrequired) · [`error.syntax`](#errorsyntax) · [`error.entity`](#errorentity) · [`error.property`](#errorproperty) |
| [Types](#types) | [`type.null`](#typenull) · [`type.text.empty`](#typetextempty) · [`type.reservedNames`](#typereservednames) · [`type.reservedNames.bulk`](#typereservednamesbulk) · [`type.text.accents`](#typetextaccents) · [`type.text.emoji`](#typetextemoji) · [`type.text.quotes`](#typetextquotes) · [`type.decimal`](#typedecimal) · [`type.date`](#typedate) · [`type.date.max`](#typedatemax) |

### Reads

In [common/cases/01-read.json](common/cases/01-read.json).

#### read.key

Reads one order by its key.

```js
Orders.filter(p => p.orderKey == key)
```

- **Data:** `{"key": 1}`
- **It has to answer:** 1 row, the same as `select * from Orders where orderKey = 1`

#### read.compositeKey

Reads one row by a key of two properties.

```js
PartSupps.filter(p => p.partKey == part && p.suppKey == supp)
```

- **Data:** `{"part": 1, "supp": 2}`
- **It has to answer:** 1 row, the same as `select * from PartSupps where partKey = 1 and suppKey = 2`

#### read.all

Reads a whole table with all its columns.

```js
Customers
```

- **It has to answer:** 1 500 rows, the same as `select * from Customers`

#### read.map

Reads some columns, with other names.

```js
Customers.map(p => ({ key: p.custKey, name: p.name, balance: p.acctBal }))
```

- **It has to answer:** 1 500 rows, the same as `select custKey as "key", name, acctBal as balance from Customers`

#### read.expressions

Reads columns that are calculated: a text in capitals, its length and a multiplication.

```js
Parts.map(p => ({ key: p.partKey, name: upper(p.name), length: len(p.name), double: p.retailPrice * 2 }))
```

- **It has to answer:** 2 000 rows, the same as `select partKey as "key", upper(name) as name, length(name) as length, retailPrice * 2 as double from Parts`

#### read.distinct

Reads the combinations of two columns, without repeating them.

```js
Orders.distinct(p => ({ status: p.orderStatus, priority: p.orderPriority }))
```

- **It has to answer:** 15 rows, the same as `select distinct orderStatus as status, orderPriority as priority from Orders`

#### read.sort

Sorts by three columns, one of them descending. The order of the rows is checked too.

```js
Customers
  .map(p => ({ key: p.custKey, nation: p.nationKey, balance: p.acctBal }))
  .sort(p => [p.nation, desc(p.balance), p.key])
```

- **It has to answer:** 1 500 rows, the same as `select custKey as "key", nationKey as nation, acctBal as balance from Customers order by nation, balance desc, "key"`

#### read.page.first

Reads the first page of 100 rows.

```js
Orders.map(p => ({ key: p.orderKey, total: p.totalPrice })).sort(p => p.key).page(1, 100)
```

- **It has to answer:** 100 rows, the same as `select orderKey as "key", totalPrice as total from Orders order by "key" limit 100`

#### read.page.deep

Reads the page 150, the last one: 14 900 rows are skipped. With scale factor 0.001 there are not so many orders, and it
has to come empty.

```js
Orders.map(p => ({ key: p.orderKey, total: p.totalPrice })).sort(p => p.key).page(150, 100)
```

- **It has to answer:** 100 rows, the same as `select orderKey as "key", totalPrice as total from Orders order by "key" limit 100 offset 14900`

### Filters

In [common/cases/02-filter.json](common/cases/02-filter.json).

#### filter.comparison

Compares with `>`, `<=` and `!=`, with the values in variables.

```js
Orders
  .filter(p => p.totalPrice > low && p.totalPrice <= high && p.orderStatus != status)
  .map(p => ({ n: count(1) }))
```

- **Data:** `{"low": 100000, "high": 200000, "status": "F"}`
- **It has to answer:** 1 row, the same as `select count(*) as n from Orders where totalPrice > 100000 and totalPrice <= 200000 and orderStatus <> 'F'`

#### filter.between

A range that includes both ends: 0.03 and 0.05 count.

```js
LineItems.filter(p => between(p.discount, 0.03, 0.05)).map(p => ({ n: count(1) }))
```

- **It has to answer:** 1 row, the same as `select count(*) as n from LineItems where discount between 0.03 and 0.05`

#### filter.list.literal

A value of a list that is written in the query.

```js
Orders.filter(p => in(p.orderPriority, ["1-URGENT", "2-HIGH"])).map(p => ({ n: count(1) }))
```

- **It has to answer:** 1 row, the same as `select count(*) as n from Orders where orderPriority in ('1-URGENT', '2-HIGH')`

#### filter.list.variable

A value of a list that arrives in a variable.

```js
Orders.filter(p => in(p.orderStatus, statuses)).map(p => ({ n: count(1) }))
```

- **Data:** `{"statuses": ["F", "P"]}`
- **It has to answer:** 1 row, the same as `select count(*) as n from Orders where orderStatus in ('F', 'P')`

#### filter.text.startsWith

Texts that start with another one.

```js
Parts.filter(p => startsWith(p.type, prefix)).map(p => ({ n: count(1) }))
```

- **Data:** `{"prefix": "PROMO"}`
- **It has to answer:** 1 row, the same as `select count(*) as n from Parts where type like 'PROMO%'`

#### filter.text.includes

Texts that have another one inside.

```js
Parts.filter(p => includes(p.name, text)).map(p => ({ n: count(1) }))
```

- **Data:** `{"text": "green"}`
- **It has to answer:** 1 row, the same as `select count(*) as n from Parts where name like '%green%'`

#### filter.text.literal

The text searched is literal: `%` and `_`, the wildcards of `LIKE` in SQL, are one more character. No part has them, so
it has to count `0`; with wildcards, it would count them all.

```js
Parts.filter(p => includes(p.name, text) || startsWith(p.type, prefix)).map(p => ({ n: count(1) }))
```

- **Data:** `{"text": "%", "prefix": "PROM_"}`
- **It has to answer:** 1 row, the same as `select count(*) as n from Parts where contains(name, '%') or starts_with(type, 'PROM_')`

#### filter.date.equal

The orders of one day.

```js
Orders.filter(p => p.orderDate == day).map(p => ({ n: count(1) }))
```

- **Data:** `{"day": "1995-01-01"}`
- **It has to answer:** 1 row, the same as `select count(*) as n from Orders where orderDate = date '1995-01-01'`

#### filter.date.range

The orders of a year, with the first day inside and the last one outside.

```js
Orders.filter(p => p.orderDate >= since && p.orderDate < until).map(p => ({ n: count(1) }))
```

- **Data:** `{"since": "1994-01-01", "until": "1995-01-01"}`
- **It has to answer:** 1 row, the same as `select count(*) as n from Orders where orderDate >= date '1994-01-01' and orderDate < date '1995-01-01'`

#### filter.variable.reserved

The same as `filter.date.range`, but its variables are called `from` and `to`, that are reserved words of SQL.

```js
Orders.filter(p => p.orderDate >= from && p.orderDate < to).map(p => ({ n: count(1) }))
```

- **Data:** `{"from": "1994-01-01", "to": "1995-01-01"}`
- **It has to answer:** 1 row, the same as `select count(*) as n from Orders where orderDate >= date '1994-01-01' and orderDate < date '1995-01-01'`

#### filter.date.parts

Filters by the year and the month of a date.

```js
Orders.filter(p => year(p.orderDate) == 1995 && month(p.orderDate) == 3).map(p => ({ n: count(1) }))
```

- **It has to answer:** 1 row, the same as `select count(*) as n from Orders where year(orderDate) = 1995 and month(orderDate) = 3`

#### filter.and.or.not

Combines `&&`, `||`, `!` and parentheses.

```js
Orders
  .filter(p => (p.orderStatus == "F" || p.orderStatus == "P") && !(p.totalPrice < 100000))
  .map(p => ({ n: count(1) }))
```

- **It has to answer:** 1 row, the same as `select count(*) as n from Orders where (orderStatus = 'F' or orderStatus = 'P') and not (totalPrice < 100000)`

### Relations

In [common/cases/03-relation.json](common/cases/03-relation.json).

#### join.one

Filters by a field of a relation and reads another one: a join.

```js
Orders
  .filter(p => p.customer.mktSegment == segment)
  .map(p => ({ key: p.orderKey, customer: p.customer.name }))
```

- **Data:** `{"segment": "BUILDING"}`
- **It has to answer:** 3 706 rows, the same as `select o.orderKey as "key", c.name as customer from Orders o join Customers c using (custKey) where c.mktSegment = 'BUILDING'`

#### join.several

The same through three relations: customer, nation and region.

```js
Orders
  .filter(p => p.customer.nation.region.name == region)
  .map(p => ({ key: p.orderKey, nation: p.customer.nation.name }))
```

- **Data:** `{"region": "ASIA"}`
- **It has to answer:** 2 959 rows, the same as `select o.orderKey as "key", n.name as nation from Orders o join Customers c using (custKey) join Nations n using (nationKey) join Regions r using (regionKey) where r.name = 'ASIA'`

#### include.one

Each order with its customer, as an object inside it.

```js
Orders.filter(p => p.orderKey <= 100).include(p => p.customer.map(c => c.name)).map(p => p.orderKey)
```

- **It has to answer:** 28 rows, the same as `select o.orderKey, {name: c.name} as customer from Orders o join Customers c using (custKey) where o.orderKey <= 100`

#### include.many

Each order with its lines, as a list inside it.

```js
Orders
  .filter(p => p.orderKey <= 100)
  .include(p => p.lineItems.map(l => [l.lineNumber, l.quantity]))
  .map(p => p.orderKey)
```

- **It has to answer:** 28 rows, the same as `select o.orderKey, list({lineNumber: l.lineNumber, quantity: l.quantity}) as lineItems from Orders o join LineItems l using (orderKey) where o.orderKey <= 100 group by o.orderKey`

#### include.nested

Two levels: each order with its customer and the nation of the customer, and with its lines and the part of each line.

```js
Orders
  .filter(p => p.orderKey <= 100)
  .include(p => [p.customer.include(c => c.nation.map(n => n.name)).map(c => c.name), p.lineItems.include(l => l.part.map(t => t.name)).map(l => l.lineNumber)])
  .map(p => p.orderKey)
```

- **It has to answer:** 28 rows, the same as `select o.orderKey, {name: any_value(c.name), nation: {name: any_value(n.name)}} as customer, list({lineNumber: l.lineNumber, part: {name: t.name}}) as lineItems from Orders o join Customers c using (custKey) join Nations n using (nationKey) join LineItems l using (orderKey) join Parts t using (partKey) where o.orderKey <= 100 group by o.orderKey`

#### include.filtered

Each customer only with the orders that are finished. A customer without any has to come too, with its list empty.

```js
Customers
  .filter(p => p.custKey <= 100)
  .include(p => p.orders.filter(o => o.orderStatus == "F").map(o => o.orderKey))
  .map(p => p.custKey)
```

- **It has to answer:** 100 rows, the same as `select c.custKey, list({orderKey: o.orderKey}) filter (where o.orderKey is not null) as orders from Customers c left join Orders o on o.custKey = c.custKey and o.orderStatus = 'F' where c.custKey <= 100 group by c.custKey`

### Aggregates

In [common/cases/04-aggregate.json](common/cases/04-aggregate.json).

#### aggregate.all

`sum`, `avg`, `min`, `max` and `count` of a whole table.

```js
LineItems
  .map(p => ({ sum: sum(p.quantity), avg: avg(p.discount), min: min(p.extendedPrice), max: max(p.shipDate), count: count(1) }))
```

- **It has to answer:** 1 row, the same as `select sum(quantity) as "sum", avg(discount) as "avg", min(extendedPrice) as "min", max(shipDate) as "max", count(*) as "count" from LineItems`

#### aggregate.empty

Counts over no rows: it has to answer one row with a `0`, and not an empty list.

```js
Orders.filter(p => p.orderKey == 0).map(p => ({ count: count(1) }))
```

- **It has to answer:** 1 row, the same as `select count(*) as "count" from Orders where orderKey = 0`

#### aggregate.group

Adds up by two columns. λORM groups by the ones that are not aggregates.

```js
LineItems.map(p => ({ mode: p.shipMode, status: p.lineStatus, quantity: sum(p.quantity) }))
```

- **It has to answer:** 14 rows, the same as `select shipMode as mode, lineStatus as status, sum(quantity) as quantity from LineItems group by all`

#### aggregate.group.relation

Groups by a field that is three relations away.

```js
LineItems.map(p => ({ region: p.supplier.nation.region.name, quantity: sum(p.quantity) })).sort(p => p.region)
```

- **It has to answer:** 5 rows, the same as `select r.name as region, sum(l.quantity) as quantity from LineItems l join Suppliers s using (suppKey) join Nations n using (nationKey) join Regions r using (regionKey) group by r.name order by region`

#### aggregate.group.year

Groups by the year of a date.

```js
Orders.map(p => ({ year: year(p.orderDate), orders: count(1), total: sum(p.totalPrice) })).sort(p => p.year)
```

- **It has to answer:** 7 rows, the same as `select year(orderDate) as year, count(*) as orders, sum(totalPrice) as total from Orders group by all order by year`

#### aggregate.having

Only the groups that meet a condition: the customers with more than 25 orders.

```js
Orders.having(p => count(1) > 25).map(p => ({ customer: p.custKey, orders: count(1) })).sort(p => p.customer)
```

- **It has to answer:** 55 rows, the same as `select custKey as customer, count(*) as orders from Orders group by custKey having count(*) > 25 order by customer`

### Subqueries

In [common/cases/04-aggregate.json](common/cases/04-aggregate.json).

#### subquery.average

Compares each row with an aggregate of another query: the customers with a balance over the average.

```js
Customers.filter(p => p.acctBal > Customers.map(c => ({ average: avg(c.acctBal) }))).map(p => p.custKey)
```

- **It has to answer:** 726 rows, the same as `select custKey from Customers where acctBal > (select avg(acctBal) from Customers)`

### TPC-H

In [common/cases/05-tpch.json](common/cases/05-tpch.json).

#### tpch.q01

Q1 of TPC-H, the summary of prices: it reads almost the whole table and calculates eight aggregates in four groups.

```js
LineItems
  .filter(p => p.shipDate <= until)
  .map(p => ({ returnFlag: p.returnFlag, lineStatus: p.lineStatus, sumQty: sum(p.quantity), sumBase: sum(p.extendedPrice), sumDisc: sum(p.extendedPrice * (1 - p.discount)), sumCharge: sum(p.extendedPrice * (1 - p.discount) * (1 + p.tax)), avgQty: avg(p.quantity), avgPrice: avg(p.extendedPrice), avgDisc: avg(p.discount), orders: count(1) }))
  .sort(p => [p.returnFlag, p.lineStatus])
```

- **Data:** `{"until": "1998-09-02"}`
- **It has to answer:** 4 rows, the same as `select returnFlag, lineStatus, sum(quantity) as sumQty, sum(extendedPrice) as sumBase, sum(extendedPrice * (1 - discount)) as sumDisc, sum(extendedPrice * (1 - discount) * (1 + tax)) as sumCharge, avg(quantity) as avgQty, avg(extendedPrice) as avgPrice, avg(discount) as avgDisc, count(*) as orders from LineItems where shipDate <= date '1998-09-02' group by all order by returnFlag, lineStatus`

#### tpch.q03

Q3 of TPC-H, the ten orders not sent yet with the highest revenue: joins, groups, sort and a page.

```js
LineItems
  .filter(p => p.order.customer.mktSegment == segment && p.order.orderDate < day && p.shipDate > day)
  .map(p => ({ orderKey: p.orderKey, revenue: sum(p.extendedPrice * (1 - p.discount)), orderDate: p.order.orderDate, shipPriority: p.order.shipPriority }))
  .sort(p => [desc(p.revenue), p.orderDate])
  .page(1, 10)
```

- **Data:** `{"segment": "BUILDING", "day": "1995-03-15"}`
- **It has to answer:** 10 rows, the same as `select l.orderKey, sum(l.extendedPrice * (1 - l.discount)) as revenue, o.orderDate, o.shipPriority from LineItems l join Orders o using (orderKey) join Customers c using (custKey) where c.mktSegment = 'BUILDING' and o.orderDate < date '1995-03-15' and l.shipDate > date '1995-03-15' group by all order by revenue desc, o.orderDate limit 10`

#### tpch.q05

Q5 of TPC-H, the revenue of each nation of a region: the query with the most relations, and a condition between two of
them.

```js
LineItems
  .filter(p => p.supplier.nationKey == p.order.customer.nationKey && p.supplier.nation.region.name == region && p.order.orderDate >= since && p.order.orderDate < until)
  .map(p => ({ nation: p.supplier.nation.name, revenue: sum(p.extendedPrice * (1 - p.discount)) }))
  .sort(p => desc(p.revenue))
```

- **Data:** `{"region": "ASIA", "since": "1994-01-01", "until": "1995-01-01"}`
- **It has to answer:** 5 rows, the same as `select n.name as nation, sum(l.extendedPrice * (1 - l.discount)) as revenue from LineItems l join Orders o using (orderKey) join Customers c using (custKey) join Suppliers s on s.suppKey = l.suppKey and s.nationKey = c.nationKey join Nations n on n.nationKey = s.nationKey join Regions r using (regionKey) where r.name = 'ASIA' and o.orderDate >= date '1994-01-01' and o.orderDate < date '1995-01-01' group by n.name order by revenue desc`

#### tpch.q06

Q6 of TPC-H, what would be earned without some discounts: a filter with ranges and only one aggregate.

```js
LineItems
  .filter(p => p.shipDate >= since && p.shipDate < until && between(p.discount, 0.05, 0.07) && p.quantity < 24)
  .map(p => ({ revenue: sum(p.extendedPrice * p.discount) }))
```

- **Data:** `{"since": "1994-01-01", "until": "1995-01-01"}`
- **It has to answer:** 1 row, the same as `select sum(extendedPrice * discount) as revenue from LineItems where shipDate >= date '1994-01-01' and shipDate < date '1995-01-01' and discount between 0.05 and 0.07 and quantity < 24`

### Streaming

In [common/cases/06-stream.json](common/cases/06-stream.json).

#### stream.batch.100

Reads a whole table by small batches: 100 rows each.

```js
Orders
```

- **Batch:** 100 rows
- **It has to answer:** 15 000 rows, the same as `select * from Orders`

#### stream.batch.5000

Reads the largest table by batches of 5 000 rows.

```js
LineItems
```

- **Batch:** 5 000 rows
- **It has to answer:** 60 175 rows, the same as `select * from LineItems`

#### stream.include

Reads by batches of 1 000 orders, each one with its lines.

```js
Orders.include(p => p.lineItems.map(l => [l.lineNumber, l.quantity])).map(p => p.orderKey)
```

- **Batch:** 1 000 rows
- **It has to answer:** 15 000 rows, the same as `select orderKey, list({lineNumber: l.lineNumber, quantity: l.quantity}) as lineItems from Orders o join LineItems l using (orderKey) group by orderKey`

### Writes

In [common/cases/10-write.json](common/cases/10-write.json).

#### write.insert

Inserts one row and reads it: all its columns have to be equal.

```js
Parts.insert()
```

- **What has to be left:** `[{"partKey": 900000001, "name": "test part", "mfgr": "mfgr", "brand": "brand", "type": "type", "partSize": 1, "container": "box", "retailPrice": 10.55, "remark": "test"}]`

#### write.insert.include

Inserts an order with its two lines in one call. The lines do not bring the key of the order: λORM puts it.

```js
Orders.insert().include(p => p.lineItems)
```

- **What has to be left:** `[{"orderKey": 900100001, "totalPrice": 201.25, "lineItems": [{"lineNumber": 1, "quantity": 1, "shipDate": "1998-01-02"}, {"lineNumber": 2, "quantity": 2, "shipDate": "1998-01-02"}]}]`

#### write.update.key

Changes a whole row, that it finds by its key. The one next to it must not change.

```js
Parts.update()
```

- **It has to answer:** `1`, the rows it changed
- **What has to be left:** `[{"partKey": 900200001, "partSize": 7, "retailPrice": 20.25}, {"partKey": 900200002, "partSize": 1, "retailPrice": 10.55}]`

#### write.update.map

Changes only one column of a row. Its other columns and the row next to it must not change.

```js
Parts.update(p => ({ partSize: newSize })).filter(p => p.partKey == partKey)
```

- **Data:** `{"partKey": 900300001, "newSize": 7}`
- **It has to answer:** `1`, the rows it changed
- **What has to be left:** `[{"partKey": 900300001, "partSize": 7, "retailPrice": 10.55}, {"partKey": 900300002, "partSize": 1, "retailPrice": 10.55}]`

#### write.updateAll

Changes every row that meets a filter, with a value calculated from the one it had.

```js
Parts
  .updateAll(p => ({ partSize: p.partSize + 1 }))
  .filter(p => p.partKey >= 900400000 && p.partKey < 900500000)
```

- **It has to answer:** `2`, the rows it changed
- **What has to be left:** `[{"partKey": 900400001, "partSize": 2, "retailPrice": 10.55}, {"partKey": 900400002, "partSize": 2, "retailPrice": 10.55}]`

#### write.delete

Deletes one of two rows: the other one has to stay.

```js
Parts.delete().filter(p => p.partKey == key)
```

- **Data:** `{"key": 900500001}`
- **It has to answer:** `1`, the rows it changed
- **What has to be left:** `[{"partKey": 900500002, "partSize": 1, "retailPrice": 10.55}]`

#### write.upsert.insert

`upsert` of a key that does not exist: it inserts it.

```js
Parts.upsert()
```

- **What has to be left:** `[{"partKey": 900600001, "partSize": 1, "retailPrice": 10.55}]`

#### write.upsert.update

`upsert` of a key that exists: it changes it.

```js
Parts.upsert()
```

- **What has to be left:** `[{"partKey": 900700001, "partSize": 9, "retailPrice": 10.55}]`

### Bulk writes

In [common/cases/11-bulk.json](common/cases/11-bulk.json).

#### bulk.insert.1

`bulkInsert` with only one row, the smallest list.

```js
Parts.bulkInsert()
```

- **Data:** 1 rows, that the test generates
- **It has to answer:** 1 row
- **What has to be left:** `[{"n": 1, "total": 1, "price": 10.55}]`

#### bulk.insert.100

`bulkInsert` of 100 rows.

```js
Parts.bulkInsert()
```

- **Data:** 100 rows, that the test generates
- **It has to answer:** 100 rows
- **What has to be left:** `[{"n": 100, "total": 100, "price": 1055.0}]`

#### bulk.insert.1000

`bulkInsert` of 1 000 rows.

```js
Parts.bulkInsert()
```

- **Data:** 1 000 rows, that the test generates
- **It has to answer:** 1 000 rows
- **What has to be left:** `[{"n": 1000, "total": 1000, "price": 10550.0}]`

#### bulk.insert.10000

`bulkInsert` of 10 000 rows, 90 000 values: more than the parameters that several engines accept in a statement, so λORM
has to split it.

```js
Parts.bulkInsert()
```

- **Data:** 10 000 rows, that the test generates
- **It has to answer:** 10 000 rows
- **What has to be left:** `[{"n": 10000, "total": 10000, "price": 105500.0}]`

#### bulk.insert.include

Inserts 500 orders with 3 lines each one, in one call.

```js
Orders.bulkInsert().include(p => p.lineItems)
```

- **Data:** 500 rows, that the test generates
- **It has to answer:** 500 rows
- **What has to be left:** `[{"n": 500, "total": 100625}]`
- **What has to be left:** `[{"n": 1500, "quantity": 3000}]`

#### bulk.merge

Sends 1 000 rows when 500 of them exist: it has to change those and insert the others.

```js
Parts.bulkMerge()
```

- **Data:** 1 000 rows, that the test generates
- **It has to answer:** 1 000 rows
- **What has to be left:** `[{"n": 1000, "total": 3000, "price": 10550}]`

#### bulk.updateAll

Changes 5 000 rows with one call.

```js
Parts
  .updateAll(p => ({ partSize: p.partSize * 2 }))
  .filter(p => p.partKey >= 901400000 && p.partKey < 901500000)
```

- **It has to answer:** `5000`, the rows it changed
- **What has to be left:** `[{"n": 5000, "total": 10000, "price": 52750}]`

#### bulk.delete

Deletes 4 000 of 5 000 rows with one call: the other 1 000 have to stay.

```js
Parts.delete().filter(p => p.partKey >= since && p.partKey < until)
```

- **Data:** `{"since": 901501000, "until": 901505000}`
- **It has to answer:** `4000`, the rows it changed
- **What has to be left:** `[{"n": 1000, "total": 1000, "price": 10550}]`

#### bulk.deleteList

Deletes 1 000 of 1 100 rows by sending the list of them, each one with its key: the other 100 have to stay.

```js
Parts.bulkDelete()
```

- **Data:** 1 000 rows, only with their key, that the test generates
- **It has to answer:** `1000`, the rows it changed
- **What has to be left:** `[{"n": 100, "total": 100, "price": 1055}]`

### Transactions

In [common/cases/12-transaction.json](common/cases/12-transaction.json).

#### transaction.commit

A script that inserts, changes and reads the same row: it has to read what it wrote, and the row has to stay.

```js
orm.execute("Regions.insert()", region);
orm.execute("Regions.updateAll(p => ({ name: name })).filter(p => p.regionKey == key)", { name: "changed", key: region.regionKey });
orm.execute("Regions.filter(p => p.regionKey == key).map(p => [p.regionKey, p.name])", { key: region.regionKey })
```

- **Data:** `{"region": {"regionKey": 901600001, "name": "inserted"}}`
- **It has to answer:** `[{"regionKey": 901600001, "name": "changed"}]`
- **What has to be left:** `[{"regionKey": 901600001, "name": "changed"}]`

#### transaction.rollback

A script that inserts and then fails by its own decision (`throw`): the row must not stay.

```js
orm.execute("Regions.insert()", region); throw { status: 422, message: "fails after the insert" }
```

- **Data:** `{"region": {"regionKey": 901700001, "name": "inserted"}}`
- **It has to answer:** the error `invalid`
- **What has to be left:** nothing

#### transaction.rollback.database

A script that inserts the same key twice: the database rejects the second one, and the first one must not stay.

```js
orm.execute("Regions.insert()", region); orm.execute("Regions.insert()", region)
```

- **Data:** `{"region": {"regionKey": 901800001, "name": "inserted"}}`
- **It has to answer:** the error `unique`
- **What has to be left:** nothing

### Errors

In [common/cases/13-error.json](common/cases/13-error.json).

#### error.unique

Inserts a key that exists.

```js
Regions.insert()
```

- **Data:** `{"regionKey": 1, "name": "repeated"}`
- **It has to answer:** the error `unique`

#### error.foreignKey.parent

Inserts an order of a customer that does not exist.

```js
Orders.insert()
```

- **It has to answer:** the error `foreign_key`

#### error.foreignKey.children

Deletes an order that has lines. The order has to stay.

```js
Orders.delete().filter(p => p.orderKey == 1)
```

- **It has to answer:** the error `foreign_key`
- **What has to be left:** `[{"n": 1}]`

#### error.required

Inserts a row without a mandatory property (`name`).

```js
Regions.insert()
```

- **Data:** `{"regionKey": 902200001}`
- **It has to answer:** the error `invalid`

#### error.syntax

A query that is cut in the middle.

```js
Regions.filter(p => p.name == 
```

- **It has to answer:** the error `invalid`

#### error.entity

An entity that does not exist.

```js
Regionz
```

- **It has to answer:** the error `invalid`

#### error.property

A property that does not exist.

```js
Regions.filter(p => p.nme == "ASIA")
```

- **It has to answer:** the error `invalid`

### Types

In [common/cases/14-type.json](common/cases/14-type.json).

#### type.null

Inserts a row without an optional property, and finds it with `isNull`.

```js
Regions.insert()
```

- **Data:** `{"regionKey": 902600001, "name": "null"}`
- **What has to be left:** `[{"regionKey": 902600001}]`

#### type.text.empty

Inserts an empty text, and finds it with `== ""`: it must not be a null.

```js
Regions.insert()
```

- **Data:** `{"regionKey": 902700001, "name": "empty", "remark": ""}`
- **What has to be left:** `[{"regionKey": 902700001}]`

#### type.reservedNames

An entity whose properties are called `comment` and `size`, reserved words in Oracle.

```js
Notes.insert()
```

- **Data:** `{"id": 1, "comment": "reserved", "size": 3}`
- **What has to be left:** `[{"id": 1, "comment": "reserved", "size": 3}]`

#### type.reservedNames.bulk

The same with `bulkInsert`.

```js
Notes.bulkInsert()
```

- **Data:** `[{"id": 11, "comment": "reserved", "size": 5}, {"id": 12, "comment": "reserved", "size": 6}]`
- **What has to be left:** `[{"id": 11, "comment": "reserved", "size": 5}, {"id": 12, "comment": "reserved", "size": 6}]`

#### type.text.accents

Letters with accents and other signs: they are written, found and read without changes.

```js
Regions.insert()
```

- **Data:** `{"regionKey": 903000001, "name": "ñandú Über çà"}`
- **What has to be left:** `[{"regionKey": 903000001, "name": "ñandú Über çà"}]`

#### type.text.emoji

Emojis, that need 4 bytes in UTF-8.

```js
Regions.insert()
```

- **Data:** `{"regionKey": 903100001, "name": "emoji 🎉🚀"}`
- **What has to be left:** `[{"regionKey": 903100001, "name": "emoji 🎉🚀"}]`

#### type.text.quotes

Quotes, double quotes and a backslash, that break a query if they are not escaped.

```js
Regions.insert()
```

- **Data:** `{"regionKey": 903200001, "name": "a 'b' \"c\" \\d"}`
- **What has to be left:** `[{"regionKey": 903200001, "name": "a 'b' \"c\" \\d"}]`

#### type.decimal

Decimals: the smallest one, a large negative one and a zero, without losing digits.

```js
Parts.bulkInsert()
```

- **What has to be left:** `[{"partKey": 903300001, "partSize": 1, "retailPrice": 0.01}, {"partKey": 903300002, "partSize": 1, "retailPrice": -1234567890.12}, {"partKey": 903300003, "partSize": 1, "retailPrice": 0}]`

#### type.date

The days next to the start of the time of Unix (1969-12-31 and 1970-01-01) and a 29th of February.

```js
Orders.bulkInsert()
```

- **What has to be left:** `[{"orderKey": 903400001, "orderDate": "1969-12-31"}, {"orderKey": 903400002, "orderDate": "1970-01-01"}, {"orderKey": 903400003, "orderDate": "2000-02-29"}]`

#### type.date.max

The date `9999-12-31`, that many systems use as "without an end".

```js
Orders.insert()
```

- **What has to be left:** `[{"orderKey": 903500001, "orderDate": "9999-12-31"}]`

## The 26 queries of performance

In [common/queries/performance.json](common/queries/performance.json). The name has three parts: `flat.10k.execute` is
the query `flat`, with 10 000 rows, read with `execute`.

| Part | Values |
|---|---|
| the query | [`flat`](#query-flat), [`narrow`](#query-narrow), [`nested`](#query-nested), [`include.*`](#queries-include), [`aggregate`](#query-aggregate) |
| the size | `10k`, `100k` and `1m`: 10 000, 100 000 and 1 000 000 rows (orders, in `nested`; the rows of the first level, in `include`). `aggregate` and `include.grouped.all` have none |
| how it is read | `execute` brings the whole list in one answer; `stream` brings it by batches, and the program never has all the rows in memory |

The data are the ones of scale factor `1`: 6 000 000 `LineItems`. A result is right if its number of rows and its
checksum are the ones of DuckDB. There is an execution to warm up, that does not count. The largest ones have no
`execute`, because the whole answer would be in memory. [Compare the languages](performance/README.md#comparison).

| Name | What it brings | How it is read | Query |
|---|---|---|---|
| [`flat.10k.execute`](#flat10kexecute) | 10 000 `LineItems` with their 16 columns | all in one answer | `LineItems.page(1, 10000)` |
| [`flat.10k.stream`](#flat10kstream) | 10 000 `LineItems` with their 16 columns | by batches | `LineItems.page(1, 10000)` |
| [`flat.100k.execute`](#flat100kexecute) | 100 000 `LineItems` with their 16 columns | all in one answer | `LineItems.page(1, 100000)` |
| [`flat.100k.stream`](#flat100kstream) | 100 000 `LineItems` with their 16 columns | by batches | `LineItems.page(1, 100000)` |
| [`flat.1m.stream`](#flat1mstream) | 1 000 000 `LineItems` with their 16 columns | by batches | `LineItems.page(1, 1000000)` |
| [`narrow.100k.execute`](#narrow100kexecute) | 100 000 `LineItems` with only 3 columns | all in one answer | `LineItems.map(p => [p.orderKey, p.lineNumber, p.extendedPrice]).sort(p => [p.orderKey, p.lineNumber]).page(1, 100000)` |
| [`narrow.100k.stream`](#narrow100kstream) | 100 000 `LineItems` with only 3 columns | by batches | `LineItems.map(p => [p.orderKey, p.lineNumber, p.extendedPrice]).sort(p => [p.orderKey, p.lineNumber]).page(1, 100000)` |
| [`narrow.1m.stream`](#narrow1mstream) | 1 000 000 `LineItems` with only 3 columns | by batches | `LineItems.map(p => [p.orderKey, p.lineNumber, p.extendedPrice]).sort(p => [p.orderKey, p.lineNumber]).page(1, 1000000)` |
| [`nested.10k.execute`](#nested10kexecute) | 10 000 `Orders`, each one with its customer and its lines | all in one answer | `Orders.filter(p => p.orderKey <= 40000).include(p => [p.customer, p.lineItems])` |
| [`nested.10k.stream`](#nested10kstream) | 10 000 `Orders`, each one with its customer and its lines | by batches | `Orders.filter(p => p.orderKey <= 40000).include(p => [p.customer, p.lineItems])` |
| [`nested.100k.stream`](#nested100kstream) | 100 000 `Orders`, each one with its customer and its lines | by batches | `Orders.filter(p => p.orderKey <= 400000).include(p => [p.customer, p.lineItems])` |
| [`include.chain.10k.execute`](#includechain10kexecute) | 10 000 `LineItems`, each one with its order, customer, part and supplier, up to the regions: 90 000 objects | all in one answer | `LineItems.filter(p => p.orderKey <= last).include(p => [p.order.include(…), p.part, p.supplier.include(…)])` |
| [`include.chain.10k.stream`](#includechain10kstream) | 10 000 `LineItems`, each one with its order, customer, part and supplier, up to the regions: 90 000 objects | by batches | `LineItems.filter(p => p.orderKey <= last).include(p => [p.order.include(…), p.part, p.supplier.include(…)])` |
| [`include.tree.1k.execute`](#includetree1kexecute) | 1 000 `Customers` with their nation and region, and their orders with lines, parts and suppliers: 130 000 objects | all in one answer | `Customers.filter(p => p.custKey <= last).include(p => [p.nation.include(…), p.orders.include(o => o.lineItems.include(…))])` |
| [`include.tree.1k.stream`](#includetree1kstream) | 1 000 `Customers` with their nation and region, and their orders with lines, parts and suppliers: 130 000 objects | by batches | `Customers.filter(p => p.custKey <= last).include(p => [p.nation.include(…), p.orders.include(o => o.lineItems.include(…))])` |
| [`include.tree.10k.stream`](#includetree10kstream) | 10 000 `Customers`, the same tree: 1 300 000 objects, 342 MB | by batches | `Customers.filter(p => p.custKey <= last).include(p => [p.nation.include(…), p.orders.include(o => o.lineItems.include(…))])` |
| [`include.brief.1k.execute`](#includebrief1kexecute) | the tree of 1 000 `Customers`, with only 10 columns in all | all in one answer | `Customers.filter(…).include(p => [p.nation.map(…), p.orders.include(…).map(…)]).map(p => [p.name, p.acctBal])` |
| [`include.brief.1k.stream`](#includebrief1kstream) | the tree of 1 000 `Customers`, with only 10 columns in all | by batches | `Customers.filter(…).include(p => [p.nation.map(…), p.orders.include(…).map(…)]).map(p => [p.name, p.acctBal])` |
| [`include.filtered.10k.execute`](#includefiltered10kexecute) | 9 000 `Customers`, with the orders and the lines that pass a filter at each level | all in one answer | `Customers.filter(…).include(p => p.orders.filter(…).include(o => o.lineItems.filter(…)))` |
| [`include.filtered.10k.stream`](#includefiltered10kstream) | 9 000 `Customers`, with the orders and the lines that pass a filter at each level | by batches | `Customers.filter(…).include(p => p.orders.filter(…).include(o => o.lineItems.filter(…)))` |
| [`include.grouped.10k.execute`](#includegrouped10kexecute) | 10 000 `Customers`, with the totals of their orders by year | all in one answer | `Customers.filter(…).include(p => p.orders.map(o => ({ year: year(o.orderDate), orders: count(1), total: sum(o.totalPrice) })))` |
| [`include.grouped.10k.stream`](#includegrouped10kstream) | 10 000 `Customers`, with the totals of their orders by year | by batches | `Customers.filter(…).include(p => p.orders.map(o => ({ year: year(o.orderDate), orders: count(1), total: sum(o.totalPrice) })))` |
| [`include.grouped.level3.1k.execute`](#includegroupedlevel31kexecute) | 1 000 `Customers`, their orders, and the totals of the lines of each one by ship mode | all in one answer | `Customers.filter(…).include(p => p.orders.include(o => o.lineItems.map(l => ({ name: l.shipMode, … }))))` |
| [`include.grouped.relation.1k.execute`](#includegroupedrelation1kexecute) | 1 000 `Suppliers`, with the totals of their lines by the brand of the part, and `having` | all in one answer | `Suppliers.filter(…).include(p => p.lineItems.having(…).map(l => ({ name: l.part.brand, … })))` |
| [`include.grouped.all.execute`](#includegroupedallexecute) | the 5 `Regions`, their nations, and the totals of all their customers and suppliers | all in one answer | `Regions.include(p => p.nations.include(n => [n.customers.map(…), n.suppliers.map(…)]))` |
| [`aggregate.execute`](#aggregateexecute) | Q1 of TPC-H: the totals of almost all the `LineItems`, in 4 rows | all in one answer | `LineItems.filter(p => p.shipDate <= "1998-09-02").map(…).sort(…)` |

### Query flat

**Many rows with all their columns.** `LineItems` with its 16 columns, without relations. It shows how long a language
takes to read many rows and to convert them.

```js
LineItems.page(1, size)
```

#### flat.10k.execute

10 000 rows of 16 columns, in one answer. It is measured 5 times.

#### flat.10k.stream

10 000 rows of 16 columns, by batches. It is measured 5 times.

#### flat.100k.execute

100 000 rows of 16 columns, in one answer. It is measured 5 times.

#### flat.100k.stream

100 000 rows of 16 columns, by batches. It is measured 5 times.

#### flat.1m.stream

1 000 000 rows of 16 columns, by batches. It is measured 3 times.

### Query narrow

**Many rows with few columns.** `LineItems` with only 3 columns. Compared with `flat`, it shows how much the width of
the row weighs.

```js
LineItems
  .map(p => [p.orderKey, p.lineNumber, p.extendedPrice])
  .sort(p => [p.orderKey, p.lineNumber])
  .page(1, size)
```

#### narrow.100k.execute

100 000 rows of 3 columns, in one answer. It is measured 5 times.

#### narrow.100k.stream

100 000 rows of 3 columns, by batches. It is measured 5 times.

#### narrow.1m.stream

1 000 000 rows of 3 columns, by batches. It is measured 3 times.

### Query nested

**Objects inside objects.** `Orders`, each one with its customer and its lines. It shows the cost of building nested
objects.

```js
Orders.filter(p => p.orderKey <= last).include(p => [p.customer, p.lineItems])
```

TPC-H uses 8 of each 32 keys: up to the key 40 000 there are 10 000 orders.

#### nested.10k.execute

10 000 orders with their customer and their lines, in one answer (`last` is 40 000). It is measured 5 times.

#### nested.10k.stream

10 000 orders with their customer and their lines, by batches (`last` is 40 000). It is measured 5 times.

#### nested.100k.stream

100 000 orders with their customer and their lines, by batches (`last` is 400 000). It is measured 3 times.

### Queries include

**What λORM does best: relations inside relations.** One query brings a tree of objects already built, with its filters,
its columns and its totals at any level. λORM reads each relation for many rows at once and joins them in memory. They are
one shape each, and all of them check in DuckDB the values of every level, not only the ones of the first.

[java-jpa](performance/java-jpa/README.md) only has `chain` and `tree`: in JPQL a relation that is fetched cannot be
filtered, nor have some columns, nor totals.

**`page`, `first` and `last` are not supported inside an include**, and no query here uses them: one statement reads the
relation for all the rows, so the page would be of all of them and not of each one. A page goes on the first entity.

### Query include.chain

**Up, from the line to the region.** Each `LineItems` with the relations of its relations, up to 4 levels: 8 includes. The
objects at the end of the chain are few and they repeat: 25 nations and 5 regions for all the lines.

```js
LineItems
  .filter(p => p.orderKey <= last)
  .include(p => [
    p.order.include(o => o.customer.include(c => c.nation.include(n => n.region))),
    p.part,
    p.supplier.include(s => s.nation.include(n => n.region))
  ])
```

#### include.chain.10k.execute

10 000 `LineItems`, each one with its order, customer, part and supplier, up to the regions: 90 000 objects. In one answer (`last` is 10 000). It is measured 5 times.

#### include.chain.10k.stream

10 000 `LineItems`, each one with its order, customer, part and supplier, up to the regions: 90 000 objects. By batches (`last` is 10 000). It is measured 5 times.

### Query include.tree

**Down, from the customer to the part.** The whole tree of a customer: 7 entities in 4 levels, all with all their columns.
It is the largest one: λORM reads each relation for many rows at once, and not row by row.

```js
Customers
  .filter(p => p.custKey <= last)
  .include(p => [
    p.nation.include(n => n.region),
    p.orders.include(o => o.lineItems.include(l => [l.part, l.supplier]))
  ])
```

#### include.tree.1k.execute

1 000 `Customers` with their nation and region, and their orders with lines, parts and suppliers: 130 000 objects. In one answer (`last` is 1 000). It is measured 5 times.

#### include.tree.1k.stream

1 000 `Customers` with their nation and region, and their orders with lines, parts and suppliers: 130 000 objects. By batches (`last` is 1 000). It is measured 5 times.

#### include.tree.10k.stream

10 000 `Customers`, the same tree: 1 300 000 objects, 342 MB. By batches (`last` is 10 000). It is measured 3 times.

### Query include.brief

**The same tree with only the columns that are needed.** Each level has its `map`. Compared with `include.tree`, it shows
how much is saved by asking only for what is used: the answer goes from 34 MB to 6.

```js
Customers
  .filter(p => p.custKey <= last)
  .include(p => [
    p.nation.include(n => n.region.map(r => r.name)).map(n => n.name),
    p.orders
      .include(o => o.lineItems
        .include(l => [l.part.map(t => t.name), l.supplier.map(s => s.name)])
        .map(l => [l.quantity, l.extendedPrice]))
      .map(o => [o.orderDate, o.totalPrice])
  ])
  .map(p => [p.name, p.acctBal])
```

#### include.brief.1k.execute

The tree of 1 000 `Customers`, with only 10 columns in all. In one answer (`last` is 1 000). It is measured 5 times.

#### include.brief.1k.stream

The tree of 1 000 `Customers`, with only 10 columns in all. By batches (`last` is 1 000). It is measured 5 times.

### Query include.filtered

**A filter at each level.** The customers come even if none of their orders pass, and the orders even if none of their
lines do.

```js
Customers
  .filter(p => p.custKey <= last && p.acctBal > 0)
  .include(p => p.orders
    .filter(o => o.orderStatus == status && o.orderDate >= from)
    .include(o => o.lineItems.filter(l => l.returnFlag == flag && l.quantity >= 30)))
```

Its data, besides `last`, are `{"status": "F", "from": "1994-01-01", "flag": "R"}`.

#### include.filtered.10k.execute

9 000 `Customers`, with the orders and the lines that pass a filter at each level. In one answer (`last` is 10 000). It is measured 5 times.

#### include.filtered.10k.stream

9 000 `Customers`, with the orders and the lines that pass a filter at each level. By batches (`last` is 10 000). It is measured 5 times.

### Query include.grouped

**Totals inside a relation.** Each customer with its orders grouped by year: the database groups, and λORM puts the groups
of each customer inside it.

```js
Customers
  .filter(p => p.custKey <= last)
  .include(p => p.orders
    .map(o => ({ year: year(o.orderDate), orders: count(1), total: sum(o.totalPrice) }))
    .sort(o => o.year))
  .map(p => [p.custKey, p.name])
```

#### include.grouped.10k.execute

10 000 `Customers`, with the totals of their orders by year. In one answer (`last` is 10 000). It is measured 5 times.

#### include.grouped.10k.stream

10 000 `Customers`, with the totals of their orders by year. By batches (`last` is 10 000). It is measured 5 times.

### Query include.grouped.level3

**Totals in the third level.** Each customer, its orders one by one, and the lines of each order grouped.

```js
Customers
  .filter(p => p.custKey <= last)
  .include(p => p.orders
    .filter(o => o.orderStatus == status)
    .include(o => o.lineItems
      .map(l => ({ name: l.shipMode, lines: count(1), total: sum(l.extendedPrice * (1 - l.discount)) })))
    .map(o => [o.orderKey, o.totalPrice]))
  .map(p => [p.custKey, p.name])
```

Its data, besides `last`, are `{"status": "F"}`.

#### include.grouped.level3.1k.execute

1 000 `Customers`, their orders, and the totals of the lines of each one by ship mode. In one answer (`last` is 1 000). It is measured 5 times.

### Query include.grouped.relation

**Totals by a field of another relation, with `having`.** The lines of each supplier grouped by the brand of their part,
with only the brands of 5 lines or more. The database does the most work here.

```js
Suppliers
  .filter(p => p.suppKey <= last)
  .include(p => [
    p.nation.map(n => n.name),
    p.lineItems
      .filter(l => l.shipDate >= from)
      .having(l => count(1) >= 5)
      .map(l => ({ name: l.part.brand, lines: count(1), total: sum(l.extendedPrice) }))
  ])
  .map(p => [p.suppKey, p.name])
```

Its data, besides `last`, are `{"from": "1996-01-01"}`.

#### include.grouped.relation.1k.execute

1 000 `Suppliers`, with the totals of their lines by the brand of the part, and `having`. In one answer (`last` is 1 000). It is measured 5 times.

### Query include.grouped.all

**All the customers and suppliers, in 5 rows.** Two relations with totals, inside another relation.

```js
Regions
  .include(p => p.nations
    .include(n => [
      n.customers.map(c => ({ name: c.mktSegment, lines: count(1), total: sum(c.acctBal) })),
      n.suppliers.map(s => ({ lines: count(1), total: sum(s.acctBal) }))
    ])
    .map(n => n.name))
  .map(p => p.name)
```

#### include.grouped.all.execute

The 5 `Regions`, their nations, and the totals of all their customers and suppliers. In one answer. It is measured 5 times.

### Query aggregate

**The work is of the database.** Q1 of TPC-H: the database reads almost the whole table and answers 4 rows. It is the
control: the language has almost nothing to do, so it must take the same in all of them.

```js
LineItems
  .filter(p => p.shipDate <= until)
  .map(p => ({ returnFlag: p.returnFlag, lineStatus: p.lineStatus, sumQty: sum(p.quantity), sumBase: sum(p.extendedPrice), sumDisc: sum(p.extendedPrice * (1 - p.discount)), sumCharge: sum(p.extendedPrice * (1 - p.discount) * (1 + p.tax)), avgQty: avg(p.quantity), avgPrice: avg(p.extendedPrice), avgDisc: avg(p.discount), orders: count(1) }))
  .sort(p => [p.returnFlag, p.lineStatus])
```

Its data are `{"until": "1998-09-02"}`. It is the same query as [`tpch.q01`](#tpchq01), with 100 times more data.

#### aggregate.execute

4 rows, in one answer. It is measured 5 times.

## The 9 checks of concurrency

They are not queries: each test puts its load and then checks this.

#### load.minimum

Test [load](concurrency/load/README.md). Finds the most calls at the same time that one replica answers well (1 % of
errors and a p95 of 2 seconds, at most).

- **It passes if** it is 50 or more (`minimum` of its `lab.yaml`).

#### scale.shared

Test [scale](concurrency/scale/README.md). Counts the calls that each replica got in each step.

- **It passes if** every replica got at least half of what an equal share would be.

#### scale.gain

Test [scale](concurrency/scale/README.md). Compares the best calls per second of the most replicas (4) with the ones of
the fewest (1).

- **It passes if** they are at least 1.3 times as many (`minimumGain`), unless the limit was the database or the load
  generator.

#### elastic.add

Test [elastic](concurrency/elastic/README.md). Starts with 1 replica and gets to 3 while k6 calls.

- **It passes if** the 3 get calls, and there are no errors.

#### elastic.remove

Test [elastic](concurrency/elastic/README.md). Takes a replica out of HAProxy, and then stops it with `docker stop`.

- **It passes if** there are no errors.

#### elastic.kill

Test [elastic](concurrency/elastic/README.md). Kills a replica with `docker kill`, without a warning.

- **It passes if** the errors end when HAProxy notices, 3 seconds later, and another replica goes on answering.

#### consistency.unique

Test [consistency](concurrency/consistency/README.md). 50 callers insert the same 200 keys.

- **It passes if** each key is confirmed once, all the others receive `unique`, and the database has 200 rows.

#### consistency.counter

Test [consistency](concurrency/consistency/README.md). 50 callers add 1 to the same row, 40 times each.

- **It passes if** the row has exactly what was confirmed: 2 000.

#### consistency.transaction

Test [consistency](concurrency/consistency/README.md). 50 callers write 40 transactions each, an order with 3 lines;
half of them fail after writing.

- **It passes if** the 1 000 that were confirmed are whole, and nothing of the others stays.

### The mix of queries

What k6 sends in `load`, `scale` and `elastic` ([common/k6/load.js](common/k6/load.js)). `--mix mixed`, the default one,
is 80 % of reads and 20 % of writes; `reads` and `writes` have only theirs. The reads are chosen at random with keys at
random. In the writes, each caller inserts an order, changes it and deletes its lines, and starts again with another
one.

| Name | Kind | Query | What it touches |
|---|---|---|---|
| `byKey` | read | `Orders.filter(p => p.orderKey == key)` | one order |
| `page` | read | `Customers.filter(p => p.nationKey == nation).sort(p => desc(p.acctBal)).page(page, 20)` | a page of 20 customers |
| `include` | read | `Orders.filter(p => p.orderKey >= from && p.orderKey < to).include(p => [p.customer, p.lineItems])` | about 8 orders, with their customer and their lines |
| `aggregate` | read | `LineItems.filter(p => p.orderKey >= from && p.orderKey < to).map(p => ({ flag: p.returnFlag, lines: count(1), price: sum(p.extendedPrice) }))` | the totals of about 100 orders |
| `insert` | write | `Orders.insert().include(p => p.lineItems)` | an order with 3 lines |
| `update` | write | `Orders.updateAll(p => ({ totalPrice: price })).filter(p => p.orderKey == key)` | the price of that order |
| `delete` | write | `LineItems.delete().filter(p => p.orderKey == key)` | the lines of that order |

`--mix includes` has only these reads, one of them at random each time. A call brings much more than one of `mixed`, so
their calls per second are not comparable:

| Name | What it brings |
|---|---|
| `tree` | a customer with its nation and region, and all its orders with their lines, parts and suppliers |
| `brief` | 20 customers with their orders, lines and parts, with only some columns |
| `filtered` | 20 customers, with their orders that are finished and the lines of 30 units or more that were returned |
| `grouped` | 20 customers, with the totals of their orders by year |

## Add a case

A case is an object of its JSON file: its `id`, its `query`, and its `reference` (the SQL for DuckDB) or its `expect`.
The format is in [docs/TEST.md](../docs/TEST.md) (in Spanish). Describe it here too: this page is not generated by
itself.
