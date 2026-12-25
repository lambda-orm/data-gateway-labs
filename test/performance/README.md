# Tests: performance

The same large queries from each language, one at a time, against one replica of the gateway.

**Purpose:** to know how long each language takes to read large results, and how much memory and CPU it uses. PostgreSQL
17, the data (6 000 000 `LineItems`), the queries and the resources are always the same: the only thing that changes is
the program. A result with other rows or another checksum than the ones of DuckDB is `wrong`, and its time does not
count.

## The tests

The link of each test opens its `start`, and its command runs it: a page of Markdown cannot run a script by itself. The
commands are relative to this folder.

| Test | Language | What it measures | Run it |
|---|---|---|---|
| [node](node/README.md) | Node | the client of Node | [▶ start](node/start) `./node/start` |
| [go](go/README.md) | Go | the client of Go | [▶ start](go/start) `./go/start` |
| [python](python/README.md) | Python | the client of Python | [▶ start](python/start) `./python/start` |
| [rust](rust/README.md) | Rust | the client of Rust | [▶ start](rust/start) `./rust/start` |
| [csharp](csharp/README.md) | C# | the client of .NET | [▶ start](csharp/start) `./csharp/start` |
| [java-client](java-client/README.md) | Java | the client of Java | [▶ start](java-client/start) `./java-client/start` |
| [java-jpa](java-jpa/README.md) | Java with JPA | the provider of JPA; its difference with `java-client` is the cost of JPA | [▶ start](java-jpa/start) `./java-jpa/start` |
| [kotlin](kotlin/README.md) | Kotlin | the client of Java, used from Kotlin | [▶ start](kotlin/start) `./kotlin/start` |

Each one takes a little more than a minute once the data are loaded.

## Run them

```sh
./node/start --wait                  # one language
./node/start --only 100k --wait      # only some queries
../all performance                   # all of them, one after the other: about 10 minutes
./compare                            # the last run of each language, side by side, in results/
```

`start` runs in the background and prints the folder of the results. The first run loads 8.7 million rows in a volume of
Docker (`dgw-test-tpch-sf1`), that the others reuse; `--fresh` loads them again. **No other test can be running:**
`start` does not start then.

Requirements: Docker with Compose, `bash` and `flock` (Linux). Nothing else is installed.

## The queries

| Query | What it brings | What it shows |
|---|---|---|
| [`flat`](../CASES.md#query-flat) | `LineItems`, 16 columns: 10 000, 100 000 and 1 000 000 rows | read and convert many rows |
| [`narrow`](../CASES.md#query-narrow) | `LineItems`, 3 columns: 100 000 and 1 000 000 rows | how much the width of the row weighs |
| [`nested`](../CASES.md#query-nested) | `Orders` with their customer and their lines: 10 000 and 100 000 orders | build nested objects |
| [`include.chain`](../CASES.md#query-includechain) | `LineItems` with their order, customer, part and supplier, up to the region | many objects that repeat |
| [`include.tree`](../CASES.md#query-includetree) | `Customers` with their orders, lines, parts and suppliers: 130 000 and 1 300 000 objects | build a tree of 4 levels |
| [`include.brief`](../CASES.md#query-includebrief) | the same tree with 10 columns | what is saved by asking only for what is used |
| [`include.filtered`](../CASES.md#query-includefiltered) | `Customers` with a filter at each level | filter inside the relations |
| [`include.grouped`](../CASES.md#query-includegrouped) | the totals of a relation, in the second and the third level, by a field of another one, and of all the customers | group inside the relations |
| [`aggregate`](../CASES.md#query-aggregate) | Q1 of TPC-H: 4 rows | the control: the database works, so it must be the same in all |

`execute` brings the whole list; `stream` reads it by batches. In the tables,
[`flat.10k.execute`](../CASES.md#flat10kexecute) is the query `flat`, with 10 000 rows, read with `execute`: [what each
one is](../CASES.md#the-26-queries-of-performance).

### The 26 queries, one by one

They are the rows of the tables of the comparison. The link of each name has its detail.

| Name | What it brings | How it is read | Query |
|---|---|---|---|
| [`flat.10k.execute`](../CASES.md#flat10kexecute) | 10 000 `LineItems` with their 16 columns | all in one answer | `LineItems.page(1, 10000)` |
| [`flat.10k.stream`](../CASES.md#flat10kstream) | 10 000 `LineItems` with their 16 columns | by batches | `LineItems.page(1, 10000)` |
| [`flat.100k.execute`](../CASES.md#flat100kexecute) | 100 000 `LineItems` with their 16 columns | all in one answer | `LineItems.page(1, 100000)` |
| [`flat.100k.stream`](../CASES.md#flat100kstream) | 100 000 `LineItems` with their 16 columns | by batches | `LineItems.page(1, 100000)` |
| [`flat.1m.stream`](../CASES.md#flat1mstream) | 1 000 000 `LineItems` with their 16 columns | by batches | `LineItems.page(1, 1000000)` |
| [`narrow.100k.execute`](../CASES.md#narrow100kexecute) | 100 000 `LineItems` with only 3 columns | all in one answer | `LineItems.map(p => [p.orderKey, p.lineNumber, p.extendedPrice]).sort(p => [p.orderKey, p.lineNumber]).page(1, 100000)` |
| [`narrow.100k.stream`](../CASES.md#narrow100kstream) | 100 000 `LineItems` with only 3 columns | by batches | `LineItems.map(p => [p.orderKey, p.lineNumber, p.extendedPrice]).sort(p => [p.orderKey, p.lineNumber]).page(1, 100000)` |
| [`narrow.1m.stream`](../CASES.md#narrow1mstream) | 1 000 000 `LineItems` with only 3 columns | by batches | `LineItems.map(p => [p.orderKey, p.lineNumber, p.extendedPrice]).sort(p => [p.orderKey, p.lineNumber]).page(1, 1000000)` |
| [`nested.10k.execute`](../CASES.md#nested10kexecute) | 10 000 `Orders`, each one with its customer and its lines | all in one answer | `Orders.filter(p => p.orderKey <= 40000).include(p => [p.customer, p.lineItems])` |
| [`nested.10k.stream`](../CASES.md#nested10kstream) | 10 000 `Orders`, each one with its customer and its lines | by batches | `Orders.filter(p => p.orderKey <= 40000).include(p => [p.customer, p.lineItems])` |
| [`nested.100k.stream`](../CASES.md#nested100kstream) | 100 000 `Orders`, each one with its customer and its lines | by batches | `Orders.filter(p => p.orderKey <= 400000).include(p => [p.customer, p.lineItems])` |
| [`include.chain.10k.execute`](../CASES.md#includechain10kexecute) | 10 000 `LineItems`, each one with its order, customer, part and supplier, up to the regions: 90 000 objects | all in one answer | `LineItems.filter(p => p.orderKey <= last).include(p => [p.order.include(…), p.part, p.supplier.include(…)])` |
| [`include.chain.10k.stream`](../CASES.md#includechain10kstream) | 10 000 `LineItems`, each one with its order, customer, part and supplier, up to the regions: 90 000 objects | by batches | `LineItems.filter(p => p.orderKey <= last).include(p => [p.order.include(…), p.part, p.supplier.include(…)])` |
| [`include.tree.1k.execute`](../CASES.md#includetree1kexecute) | 1 000 `Customers` with their nation and region, and their orders with lines, parts and suppliers: 130 000 objects | all in one answer | `Customers.filter(p => p.custKey <= last).include(p => [p.nation.include(…), p.orders.include(o => o.lineItems.include(…))])` |
| [`include.tree.1k.stream`](../CASES.md#includetree1kstream) | 1 000 `Customers` with their nation and region, and their orders with lines, parts and suppliers: 130 000 objects | by batches | `Customers.filter(p => p.custKey <= last).include(p => [p.nation.include(…), p.orders.include(o => o.lineItems.include(…))])` |
| [`include.tree.10k.stream`](../CASES.md#includetree10kstream) | 10 000 `Customers`, the same tree: 1 300 000 objects, 342 MB | by batches | `Customers.filter(p => p.custKey <= last).include(p => [p.nation.include(…), p.orders.include(o => o.lineItems.include(…))])` |
| [`include.brief.1k.execute`](../CASES.md#includebrief1kexecute) | the tree of 1 000 `Customers`, with only 10 columns in all | all in one answer | `Customers.filter(…).include(p => [p.nation.map(…), p.orders.include(…).map(…)]).map(p => [p.name, p.acctBal])` |
| [`include.brief.1k.stream`](../CASES.md#includebrief1kstream) | the tree of 1 000 `Customers`, with only 10 columns in all | by batches | `Customers.filter(…).include(p => [p.nation.map(…), p.orders.include(…).map(…)]).map(p => [p.name, p.acctBal])` |
| [`include.filtered.10k.execute`](../CASES.md#includefiltered10kexecute) | 9 000 `Customers`, with the orders and the lines that pass a filter at each level | all in one answer | `Customers.filter(…).include(p => p.orders.filter(…).include(o => o.lineItems.filter(…)))` |
| [`include.filtered.10k.stream`](../CASES.md#includefiltered10kstream) | 9 000 `Customers`, with the orders and the lines that pass a filter at each level | by batches | `Customers.filter(…).include(p => p.orders.filter(…).include(o => o.lineItems.filter(…)))` |
| [`include.grouped.10k.execute`](../CASES.md#includegrouped10kexecute) | 10 000 `Customers`, with the totals of their orders by year | all in one answer | `Customers.filter(…).include(p => p.orders.map(o => ({ year: year(o.orderDate), orders: count(1), total: sum(o.totalPrice) })))` |
| [`include.grouped.10k.stream`](../CASES.md#includegrouped10kstream) | 10 000 `Customers`, with the totals of their orders by year | by batches | `Customers.filter(…).include(p => p.orders.map(o => ({ year: year(o.orderDate), orders: count(1), total: sum(o.totalPrice) })))` |
| [`include.grouped.level3.1k.execute`](../CASES.md#includegroupedlevel31kexecute) | 1 000 `Customers`, their orders, and the totals of the lines of each one by ship mode | all in one answer | `Customers.filter(…).include(p => p.orders.include(o => o.lineItems.map(l => ({ name: l.shipMode, … }))))` |
| [`include.grouped.relation.1k.execute`](../CASES.md#includegroupedrelation1kexecute) | 1 000 `Suppliers`, with the totals of their lines by the brand of the part, and `having` | all in one answer | `Suppliers.filter(…).include(p => p.lineItems.having(…).map(l => ({ name: l.part.brand, … })))` |
| [`include.grouped.all.execute`](../CASES.md#includegroupedallexecute) | the 5 `Regions`, their nations, and the totals of all their customers and suppliers | all in one answer | `Regions.include(p => p.nations.include(n => [n.customers.map(…), n.suppliers.map(…)]))` |
| [`aggregate.execute`](../CASES.md#aggregateexecute) | Q1 of TPC-H: the totals of almost all the `LineItems`, in 4 rows | all in one answer | `LineItems.filter(p => p.shipDate <= "1998-09-02").map(…).sort(…)` |

## Comparison

Runs of 2026-12-25, gateway 9.38.7, with the clients of that release, scale factor 1, Intel Core i7-14700HX. Each program has 2 CPUs and 4 GB; the gateway
and the database, 4 CPUs and 4 GB each.

### Time, in seconds (median)

| Query | Node | Go | Python | Rust | C# | Java | Java with JPA | Kotlin |
|---|--:|--:|--:|--:|--:|--:|--:|--:|
| [flat.10k.execute](../CASES.md#flat10kexecute) | 0.05 | 0.07 | 0.08 | 0.05 | 0.16 | 0.10 | 0.39 | 0.10 |
| [flat.10k.stream](../CASES.md#flat10kstream) | 0.03 | 0.04 | 0.06 | 0.03 | 0.16 | 0.09 | – | 0.08 |
| [flat.100k.execute](../CASES.md#flat100kexecute) | 0.56 | 0.73 | 0.81 | 0.58 | 0.69 | 0.75 | 3.54 | 0.75 |
| [flat.100k.stream](../CASES.md#flat100kstream) | 0.27 | 0.36 | 0.60 | 0.30 | 0.35 | 0.38 | – | 0.34 |
| [flat.1m.stream](../CASES.md#flat1mstream) | 2.44 | 3.39 | 5.69 | 2.91 | 3.46 | 3.27 | – | 3.01 |
| [narrow.100k.execute](../CASES.md#narrow100kexecute) | 0.11 | 0.15 | 0.15 | 0.12 | 0.22 | 0.16 | 0.23 | 0.17 |
| [narrow.100k.stream](../CASES.md#narrow100kstream) | 0.10 | 0.09 | 0.24 | 0.10 | 0.27 | 0.12 | – | 0.16 |
| [narrow.1m.stream](../CASES.md#narrow1mstream) | 0.88 | 0.93 | 2.23 | 0.88 | 0.97 | 1.01 | – | 1.00 |
| [nested.10k.execute](../CASES.md#nested10kexecute) | 0.30 | 0.41 | 0.43 | 0.36 | 0.40 | 0.41 | 1.17 | 0.42 |
| [nested.10k.stream](../CASES.md#nested10kstream) | 0.16 | 0.22 | 0.28 | 0.18 | 0.23 | 0.26 | – | 0.20 |
| [nested.100k.stream](../CASES.md#nested100kstream) | 1.38 | 1.96 | 2.42 | 1.41 | 1.80 | 1.78 | – | 1.55 |
| [include.chain.10k.execute](../CASES.md#includechain10kexecute) | 0.22 | 0.36 | 0.36 | 0.26 | 0.33 | 0.31 | 0.68 | 0.24 |
| [include.chain.10k.stream](../CASES.md#includechain10kstream) | 0.10 | 0.18 | 0.22 | 0.13 | 0.35 | 0.22 | – | 0.19 |
| [include.tree.1k.execute](../CASES.md#includetree1kexecute) | 0.55 | 0.74 | 0.83 | 0.59 | 0.73 | 0.78 | 1.94 | 0.73 |
| [include.tree.1k.stream](../CASES.md#includetree1kstream) | 0.45 | 0.62 | 0.64 | 0.54 | 0.77 | 0.63 | – | 0.59 |
| [include.tree.10k.stream](../CASES.md#includetree10kstream) | 2.30 | 3.53 | 4.05 | 2.58 | 3.42 | 3.62 | – | 3.30 |
| [include.brief.1k.execute](../CASES.md#includebrief1kexecute) | 0.16 | 0.20 | 0.26 | 0.17 | 0.27 | 0.27 | – | 0.22 |
| [include.brief.1k.stream](../CASES.md#includebrief1kstream) | 0.15 | 0.19 | 0.22 | 0.16 | 0.29 | 0.26 | – | 0.24 |
| [include.filtered.10k.execute](../CASES.md#includefiltered10kexecute) | 0.21 | 0.29 | 0.30 | 0.22 | 0.31 | 0.30 | – | 0.26 |
| [include.filtered.10k.stream](../CASES.md#includefiltered10kstream) | 0.20 | 0.19 | 0.20 | 0.19 | 0.29 | 0.26 | – | 0.24 |
| [include.grouped.10k.execute](../CASES.md#includegrouped10kexecute) | 0.11 | 0.13 | 0.14 | 0.12 | 0.21 | 0.15 | – | 0.15 |
| [include.grouped.10k.stream](../CASES.md#includegrouped10kstream) | 0.14 | 0.14 | 0.15 | 0.15 | 0.16 | 0.17 | – | 0.18 |
| [include.grouped.level3.1k.execute](../CASES.md#includegroupedlevel31kexecute) | 0.06 | 0.07 | 0.07 | 0.06 | 0.11 | 0.09 | – | 0.08 |
| [include.grouped.relation.1k.execute](../CASES.md#includegroupedrelation1kexecute) | 0.36 | 0.37 | 0.38 | 0.34 | 0.36 | 0.47 | – | 0.37 |
| [include.grouped.all.execute](../CASES.md#includegroupedallexecute) | 0.03 | 0.03 | 0.03 | 0.03 | 0.03 | 0.03 | – | 0.03 |
| [aggregate.execute](../CASES.md#aggregateexecute) | 1.31 | 1.32 | 1.36 | 1.24 | 1.25 | 1.30 | 1.17 | 1.25 |

### Highest memory of the program, in MB

| Query | Node | Go | Python | Rust | C# | Java | Java with JPA | Kotlin |
|---|--:|--:|--:|--:|--:|--:|--:|--:|
| [flat.10k.execute](../CASES.md#flat10kexecute) | 133 | 27 | 46 | 49 | 156 | 280 | 781 | 251 |
| [flat.10k.stream](../CASES.md#flat10kstream) | 100 | 12 | 28 | 12 | 68 | 169 | – | 158 |
| [flat.100k.execute](../CASES.md#flat100kexecute) | 418 | 181 | 204 | 353 | 985 | 913 | 1 159 | 966 |
| [flat.100k.stream](../CASES.md#flat100kstream) | 117 | 13 | 28 | 12 | 75 | 282 | – | 270 |
| [flat.1m.stream](../CASES.md#flat1mstream) | 119 | 13 | 28 | 13 | 73 | 297 | – | 302 |
| [narrow.100k.execute](../CASES.md#narrow100kexecute) | 171 | 30 | 64 | 97 | 258 | 430 | 410 | 503 |
| [narrow.100k.stream](../CASES.md#narrow100kstream) | 101 | 12 | 28 | 8 | 74 | 303 | – | 269 |
| [narrow.1m.stream](../CASES.md#narrow1mstream) | 112 | 12 | 28 | 10 | 75 | 323 | – | 307 |
| [nested.10k.execute](../CASES.md#nested10kexecute) | 436 | 73 | 133 | 197 | 595 | 503 | 1 074 | 764 |
| [nested.10k.stream](../CASES.md#nested10kstream) | 113 | 24 | 28 | 13 | 75 | 279 | – | 240 |
| [nested.100k.stream](../CASES.md#nested100kstream) | 119 | 59 | 28 | 13 | 74 | 262 | – | 255 |
| [include.chain.10k.execute](../CASES.md#includechain10kexecute) | 378 | 82 | 122 | 173 | 558 | 599 | 740 | 473 |
| [include.chain.10k.stream](../CASES.md#includechain10kstream) | 113 | 21 | 28 | 12 | 74 | 237 | – | 242 |
| [include.tree.1k.execute](../CASES.md#includetree1kexecute) | 421 | 159 | 199 | 340 | 799 | 927 | 1 155 | 897 |
| [include.tree.1k.stream](../CASES.md#includetree1kstream) | 117 | 235 | 28 | 14 | 78 | 264 | – | 233 |
| [include.tree.10k.stream](../CASES.md#includetree10kstream) | 127 | 399 | 28 | 15 | 79 | 265 | – | 290 |
| [include.brief.1k.execute](../CASES.md#includebrief1kexecute) | 164 | 35 | 74 | 120 | 266 | 540 | – | 419 |
| [include.brief.1k.stream](../CASES.md#includebrief1kstream) | 107 | 41 | 28 | 17 | 78 | 165 | – | 163 |
| [include.filtered.10k.execute](../CASES.md#includefiltered10kexecute) | 311 | 58 | 90 | 103 | 364 | 525 | – | 547 |
| [include.filtered.10k.stream](../CASES.md#includefiltered10kstream) | 115 | 18 | 28 | 14 | 71 | 208 | – | 187 |
| [include.grouped.10k.execute](../CASES.md#includegrouped10kexecute) | 121 | 17 | 47 | 51 | 181 | 205 | – | 268 |
| [include.grouped.10k.stream](../CASES.md#includegrouped10kstream) | 95 | 12 | 28 | 13 | 72 | 176 | – | 146 |
| [include.grouped.level3.1k.execute](../CASES.md#includegroupedlevel31kexecute) | 100 | 14 | 34 | 27 | 106 | 165 | – | 152 |
| [include.grouped.relation.1k.execute](../CASES.md#includegroupedrelation1kexecute) | 97 | 14 | 35 | 28 | 102 | 146 | – | 138 |
| [include.grouped.all.execute](../CASES.md#includegroupedallexecute) | 85 | 7 | 27 | 8 | 47 | 86 | – | 86 |
| [aggregate.execute](../CASES.md#aggregateexecute) | 86 | 7 | 27 | 7 | 48 | 84 | 100 | 87 |

### Rows per second

| Query | Node | Go | Python | Rust | C# | Java | Java with JPA | Kotlin |
|---|--:|--:|--:|--:|--:|--:|--:|--:|
| [flat.10k.execute](../CASES.md#flat10kexecute) | 187 960 | 133 597 | 126 459 | 183 405 | 63 955 | 98 561 | 25 963 | 104 508 |
| [flat.10k.stream](../CASES.md#flat10kstream) | 315 870 | 275 946 | 168 219 | 297 635 | 61 153 | 115 326 | – | 119 139 |
| [flat.100k.execute](../CASES.md#flat100kexecute) | 177 354 | 136 830 | 123 836 | 173 760 | 145 468 | 132 862 | 28 224 | 132 806 |
| [flat.100k.stream](../CASES.md#flat100kstream) | 365 999 | 278 793 | 166 285 | 337 734 | 288 015 | 261 721 | – | 290 321 |
| [flat.1m.stream](../CASES.md#flat1mstream) | 409 724 | 295 099 | 175 819 | 343 888 | 288 746 | 306 202 | – | 332 370 |
| [narrow.100k.execute](../CASES.md#narrow100kexecute) | 937 847 | 686 832 | 649 745 | 818 443 | 458 840 | 636 379 | 428 036 | 598 717 |
| [narrow.100k.stream](../CASES.md#narrow100kstream) | 1 018 702 | 1 069 004 | 425 298 | 1 028 611 | 377 328 | 828 444 | – | 614 290 |
| [narrow.1m.stream](../CASES.md#narrow1mstream) | 1 132 402 | 1 073 492 | 448 659 | 1 135 044 | 1 029 457 | 989 219 | – | 1 002 549 |
| [nested.10k.execute](../CASES.md#nested10kexecute) | 33 864 | 24 460 | 23 145 | 27 621 | 24 971 | 24 664 | 8 567 | 23 980 |
| [nested.10k.stream](../CASES.md#nested10kstream) | 63 249 | 44 645 | 36 050 | 54 402 | 44 276 | 38 772 | – | 48 799 |
| [nested.100k.stream](../CASES.md#nested100kstream) | 72 209 | 50 932 | 41 306 | 70 874 | 55 618 | 56 146 | – | 64 560 |
| [include.chain.10k.execute](../CASES.md#includechain10kexecute) | 45 214 | 27 564 | 27 747 | 37 681 | 30 510 | 32 227 | 14 741 | 40 967 |
| [include.chain.10k.stream](../CASES.md#includechain10kstream) | 100 472 | 56 488 | 44 793 | 75 823 | 28 875 | 45 112 | – | 52 033 |
| [include.tree.1k.execute](../CASES.md#includetree1kexecute) | 1 830 | 1 359 | 1 209 | 1 709 | 1 363 | 1 279 | 516 | 1 378 |
| [include.tree.1k.stream](../CASES.md#includetree1kstream) | 2 211 | 1 609 | 1 553 | 1 854 | 1 302 | 1 585 | – | 1 684 |
| [include.tree.10k.stream](../CASES.md#includetree10kstream) | 4 343 | 2 831 | 2 467 | 3 875 | 2 923 | 2 760 | – | 3 034 |
| [include.brief.1k.execute](../CASES.md#includebrief1kexecute) | 6 349 | 4 965 | 3 789 | 5 837 | 3 715 | 3 747 | – | 4 646 |
| [include.brief.1k.stream](../CASES.md#includebrief1kstream) | 6 683 | 5 155 | 4 489 | 6 332 | 3 425 | 3 790 | – | 4 186 |
| [include.filtered.10k.execute](../CASES.md#includefiltered10kexecute) | 42 947 | 31 336 | 29 666 | 41 343 | 29 049 | 29 971 | – | 34 144 |
| [include.filtered.10k.stream](../CASES.md#includefiltered10kstream) | 46 194 | 46 725 | 45 247 | 47 223 | 31 604 | 34 628 | – | 37 653 |
| [include.grouped.10k.execute](../CASES.md#includegrouped10kexecute) | 92 417 | 77 849 | 70 078 | 85 706 | 47 563 | 65 084 | – | 64 614 |
| [include.grouped.10k.stream](../CASES.md#includegrouped10kstream) | 71 327 | 70 199 | 65 740 | 68 645 | 61 550 | 58 830 | – | 56 027 |
| [include.grouped.level3.1k.execute](../CASES.md#includegroupedlevel31kexecute) | 16 690 | 14 464 | 13 539 | 17 052 | 9 476 | 10 657 | – | 12 234 |
| [include.grouped.relation.1k.execute](../CASES.md#includegroupedrelation1kexecute) | 2 794 | 2 721 | 2 622 | 2 921 | 2 775 | 2 112 | – | 2 704 |
| [include.grouped.all.execute](../CASES.md#includegroupedallexecute) | 179 | 198 | 200 | 178 | 193 | 173 | – | 171 |
| [aggregate.execute](../CASES.md#aggregateexecute) | 3 | 3 | 3 | 3 | 3 | 3 | 3 | 3 |

### What they say

- **The relations are what λORM does best.** `tree.1k` brings 131 820 objects of 7 entities in 4 levels, already joined, in
  0.55 to 0.83 s with the clients; `tree.10k`, ten times as many customers, in 2.3 to 4.1 s by `stream`.
- **What an include does not bring is time saved:** the same tree with only some columns (`brief.1k`) takes about a third.
  With the totals and not the rows (`grouped.10k`), 10 000 customers take 0.11 to 0.21 s, and the totals of all the customers
  and suppliers by nation (`grouped.all`), 0.03 s.
- **`stream` or `execute`:** with 100 000 rows of 16 columns, `stream` takes less in every language that has it, and the
  memory stays almost flat: 13 MB in Rust and in Go for a million rows. The first rows arrive in less than 10 ms, and not
  at the end. With 3 columns it is not always faster: in C# and Python, `execute` wins with 100 000 rows.
- **A row of a `stream` is a whole tree:** in `tree`, the first ones take 0.3 to 0.7 s, because λORM reads the relations of
  a batch before giving it. Go uses 399 MB there; Rust 15 and Python 28.
- **Fastest:** Node in the wide and nested queries and in most includes, with Rust close. Node reads a million rows in
  2.44 s, Rust in 2.91, and Go, C#, Java and Kotlin in 3.0 to 3.5.
- **Python** is the slowest by `stream` in the largest queries (5.69 s for the million wide rows), but it is near the
  others with `execute`, and it uses little memory.
- **Least memory:** Rust and Python by `stream`, and Go except in the trees. Java and Kotlin use between 145 and 325 MB
  there.
- **JPA** costs up to 4.7 times the time of the client to read whole entities (3.54 s and 0.75 s for 100 000 rows;
  2.78 s in another run), and 1.5 times with 3 columns. The provider reads the relations to one also when they are `LAZY`, so it brings more than the
  client; and it is at the limit of its memory. It has no `stream`, and only 2 of the 14 queries `include`.
- **`aggregate`** takes 1.2 to 1.4 s in all of them: when the database does the work, the language does not matter.

**Compared with 9.38.5** (the 12 queries that already were, one run of each version, with the clients of its release): there
is no clear change. 69 of the 89 times are within 10 % up or down, and the median is 4 % slower, less than what two runs
differ. JPA varies the most, because it is at the limit of its memory: `flat.100k.execute` took between 2.8 and 3.6 s in
three runs of the same day.

## Good to know

- Every program converts each row to a type of its language, and not only to generic JSON.
- There is a warm-up, and then 5 executions (3 the largest ones).
- `compare` only compares runs with the same machine, gateway, scale factor and resources: if something differs, it says
  so.
- With other tests running or on another machine, only the proportions are useful.
