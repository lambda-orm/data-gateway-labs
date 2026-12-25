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
| [`aggregate`](../CASES.md#query-aggregate) | Q1 of TPC-H: 4 rows | the control: the database works, so it must be the same in all |

`execute` brings the whole list; `stream` reads it by batches. In the tables,
[`flat.10k.execute`](../CASES.md#flat10kexecute) is the query `flat`, with 10 000 rows, read with `execute`: [what each
one is](../CASES.md#the-12-queries-of-performance).

### The 12 queries, one by one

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
| [`aggregate.execute`](../CASES.md#aggregateexecute) | Q1 of TPC-H: the totals of almost all the `LineItems`, in 4 rows | all in one answer | `LineItems.filter(p => p.shipDate <= "1998-09-02").map(…).sort(…)` |

## Comparison

Runs of 2026-12-24, gateway 9.38.5, scale factor 1, Intel Core i7-14700HX. Each program has 2 CPUs and 4 GB; the gateway
and the database, 4 CPUs and 4 GB each.

### Time, in seconds (median)

| Query | Node | Go | Python | Rust | C# | Java | Java with JPA | Kotlin |
|---|--:|--:|--:|--:|--:|--:|--:|--:|
| [flat.10k.execute](../CASES.md#flat10kexecute) | 0.05 | 0.07 | 0.07 | 0.05 | 0.11 | 0.09 | 0.27 | 0.09 |
| [flat.10k.stream](../CASES.md#flat10kstream) | 0.03 | 0.04 | 0.06 | 0.04 | 0.16 | 0.08 | – | 0.09 |
| [flat.100k.execute](../CASES.md#flat100kexecute) | 0.54 | 0.69 | 0.73 | 0.54 | 0.65 | 0.71 | 2.73 | 0.71 |
| [flat.100k.stream](../CASES.md#flat100kstream) | 0.26 | 0.36 | 0.55 | 0.31 | 0.36 | 0.37 | – | 0.42 |
| [flat.1m.stream](../CASES.md#flat1mstream) | 2.45 | 3.41 | 5.36 | 2.97 | 3.38 | 3.28 | – | 3.25 |
| [narrow.100k.execute](../CASES.md#narrow100kexecute) | 0.11 | 0.14 | 0.15 | 0.13 | 0.26 | 0.17 | 0.20 | 0.15 |
| [narrow.100k.stream](../CASES.md#narrow100kstream) | 0.10 | 0.10 | 0.23 | 0.10 | 0.28 | 0.17 | – | 0.13 |
| [narrow.1m.stream](../CASES.md#narrow1mstream) | 0.96 | 1.00 | 2.13 | 0.90 | 1.00 | 1.00 | – | 1.03 |
| [nested.10k.execute](../CASES.md#nested10kexecute) | 0.30 | 0.38 | 0.41 | 0.33 | 0.38 | 0.41 | 0.86 | 0.40 |
| [nested.10k.stream](../CASES.md#nested10kstream) | 0.15 | 0.22 | 0.24 | 0.16 | 0.29 | 0.21 | – | 0.23 |
| [nested.100k.stream](../CASES.md#nested100kstream) | 1.36 | 1.94 | 2.18 | 1.41 | 1.75 | 1.78 | – | 1.73 |
| [aggregate.execute](../CASES.md#aggregateexecute) | 1.19 | 1.21 | 1.20 | 1.21 | 1.19 | 1.19 | 1.19 | 1.19 |

### Highest memory of the program, in MB

| Query | Node | Go | Python | Rust | C# | Java | Java with JPA | Kotlin |
|---|--:|--:|--:|--:|--:|--:|--:|--:|
| [flat.10k.execute](../CASES.md#flat10kexecute) | 136 | 21 | 45 | 48 | 154 | 231 | 706 | 247 |
| [flat.10k.stream](../CASES.md#flat10kstream) | 101 | 13 | 27 | 12 | 66 | 175 | – | 162 |
| [flat.100k.execute](../CASES.md#flat100kexecute) | 450 | 178 | 203 | 379 | 698 | 1003 | 1155 | 907 |
| [flat.100k.stream](../CASES.md#flat100kstream) | 119 | 13 | 27 | 12 | 75 | 277 | – | 241 |
| [flat.1m.stream](../CASES.md#flat1mstream) | 121 | 14 | 27 | 12 | 72 | 306 | – | 281 |
| [narrow.100k.execute](../CASES.md#narrow100kexecute) | 174 | 26 | 64 | 97 | 283 | 344 | 403 | 359 |
| [narrow.100k.stream](../CASES.md#narrow100kstream) | 99 | 12 | 27 | 8 | 77 | 283 | – | 270 |
| [narrow.1m.stream](../CASES.md#narrow1mstream) | 114 | 13 | 27 | 8 | 75 | 306 | – | 314 |
| [nested.10k.execute](../CASES.md#nested10kexecute) | 433 | 71 | 132 | 194 | 578 | 736 | 1022 | 837 |
| [nested.10k.stream](../CASES.md#nested10kstream) | 117 | 24 | 27 | 12 | 73 | 266 | – | 223 |
| [nested.100k.stream](../CASES.md#nested100kstream) | 122 | 58 | 27 | 14 | 72 | 247 | – | 283 |
| [aggregate.execute](../CASES.md#aggregateexecute) | 88 | 7 | 26 | 8 | 48 | 83 | 101 | 85 |

### Rows per second

| Query | Node | Go | Python | Rust | C# | Java | Java with JPA | Kotlin |
|---|--:|--:|--:|--:|--:|--:|--:|--:|
| [flat.10k.execute](../CASES.md#flat10kexecute) | 211 906 | 140 665 | 144 445 | 191 460 | 87 053 | 106 305 | 37 049 | 107 536 |
| [flat.10k.stream](../CASES.md#flat10kstream) | 327 204 | 263 894 | 178 049 | 277 074 | 62 620 | 123 483 | – | 117 627 |
| [flat.100k.execute](../CASES.md#flat100kexecute) | 186 539 | 144 024 | 137 009 | 184 395 | 153 876 | 140 068 | 36 679 | 141 516 |
| [flat.100k.stream](../CASES.md#flat100kstream) | 379 839 | 275 360 | 181 771 | 326 721 | 279 537 | 269 383 | – | 240 078 |
| [flat.1m.stream](../CASES.md#flat1mstream) | 408 973 | 293 335 | 186 645 | 336 786 | 295 735 | 304 984 | – | 307 706 |
| [narrow.100k.execute](../CASES.md#narrow100kexecute) | 934 955 | 709 965 | 645 292 | 797 160 | 383 101 | 600 688 | 496 274 | 675 825 |
| [narrow.100k.stream](../CASES.md#narrow100kstream) | 1 032 125 | 992 930 | 444 246 | 1 028 452 | 354 993 | 597 011 | – | 771 332 |
| [narrow.1m.stream](../CASES.md#narrow1mstream) | 1 041 466 | 998 155 | 470 534 | 1 108 261 | 1 002 032 | 997 774 | – | 973 267 |
| [nested.10k.execute](../CASES.md#nested10kexecute) | 33 293 | 26 438 | 24 398 | 29 969 | 26 036 | 24 520 | 11 676 | 24 827 |
| [nested.10k.stream](../CASES.md#nested10kstream) | 68 325 | 46 217 | 41 420 | 63 510 | 34 216 | 46 521 | – | 44 267 |
| [nested.100k.stream](../CASES.md#nested100kstream) | 73 349 | 51 667 | 45 891 | 70 960 | 57 024 | 56 274 | – | 57 668 |

### What they say

- **`stream` or `execute`:** with 100 000 rows of 16 columns, `stream` takes less in every language that has it, and the
  memory stays almost flat: 12 MB in Rust and 14 in Go for a million rows. The first rows arrive in less than 10 ms (20
  to 40 in `nested`), and not at the end. With 3 columns it is not always faster: in C# and Python, `execute` wins with
  100 000 rows.
- **Fastest:** Node in the wide and nested queries, with Rust close; in a million narrow rows, Rust. Node reads a
  million rows in 2.45 s, Rust in 2.97, and Go, C#, Java and Kotlin in 3.2 to 3.4.
- **Python** is the slowest by `stream` in the largest queries (5.36 s for the million wide rows, and twice the time of
  the others with narrow ones), but it is like them with `execute`, and it uses little memory.
- **C#** is the slowest by `stream` in the smallest ones, and like Go and Java in the largest.
- **Least memory:** Rust, Go and Python by `stream`. Java and Kotlin use between 160 and 320 MB there.
- **JPA** costs up to 3.8 times the time of the client to read whole entities (2.73 s and 0.71 s for 100 000 rows), and
  little more with 3 columns (0.20 s and 0.17 s). It has no `stream`.
- **`aggregate`** takes 1.2 s in all of them: when the database does the work, the language does not matter.

## Good to know

- Every program converts each row to a type of its language, and not only to generic JSON.
- There is a warm-up, and then 5 executions (3 the largest ones).
- `compare` only compares runs with the same machine, gateway, scale factor and resources: if something differs, it says
  so.
- With other tests running or on another machine, only the proportions are useful.
