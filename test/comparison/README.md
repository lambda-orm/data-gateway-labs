# Tests: comparison

The same queries on the same PostgreSQL, with λORM and with the ORMs of each language. Each test has a program for its language, and its README has the results by type of query, how each
query is written in λORM and in each ORM, and the bugs and opportunities that it found.

**Purpose:** to know what λORM costs, or saves, against the ORMs that a program would use in its place, and in which language its client has more to improve.

## The tests

| Test | Language | λORM against | Run it |
|---|---|---|---|
| [java](java/README.md) | Java | Hibernate; λORM with its client and with its provider of JPA | [▶ start](java/start) `./java/start` |
| [node](node/README.md) | Node.js | Prisma and TypeORM | [▶ start](node/start) `./node/start` |
| [python](python/README.md) | Python | SQLAlchemy | [▶ start](python/start) `./python/start` |
| [csharp](csharp/README.md) | C# | EF Core | [▶ start](csharp/start) `./csharp/start` |
| [go](go/README.md) | Go | GORM | [▶ start](go/start) `./go/start` |
| [rust](rust/README.md) | Rust | Diesel and SeaORM | [▶ start](rust/start) `./rust/start` |
| [rust-direct](rust-direct/README.md) | Rust | Diesel; λORM as a library, without the gateway | [▶ start](rust-direct/start) `./rust-direct/start` |
| [java-writes](java-writes/README.md) | Java | Hibernate, writing | [▶ start](java-writes/start) `./java-writes/start` |

## Results

Runs of 2026-12-29, from 08:59 to 10:12. **Three things have to be known to read them:**

- **The gateway and the clients are not published yet**: they are the ones of the branches `feature/clients-performance` of data-gateway and `feature/java-performance` of lambdaorm-rust.
  With the published versions `./start` gives other times.
- **The clients of Java, C#, Go and Rust read the rows in binary**, and the one of Python keeps its connections open.
- **\* Node.js is of an earlier run** (05:31), with the published client and an earlier build of the gateway: its new run stopped halfway, when the machine restarted. Its numbers are not
  comparable with the others until it runs again.

### By language and type of query

How many times the time of the ORM λORM takes: **less than 1 is that λORM is faster**. It is the geometric mean of the queries of each type. In the last column, how many times the calls per
second of the ORM: there more is better.

In all the rows λORM goes through its gateway, but in the last one: there it is a library inside the program, and goes straight to PostgreSQL, as Diesel. It is of another run, from 08:48 to 08:58.

| Language | Which | Reads | Heavy queries | Groups | Joins | Includes | Includes of many levels | Calls per second, 32 callers |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| [Java](java/README.md) | λORM / Hibernate | 1.6× | 0.6× | 1.0× | 1.1× | 0.8× | 0.8× | 1.3× |
| [Java](java/README.md) | JPA of λORM / Hibernate | 1.5× | 0.6× | 1.0× | 1.1× | 0.8× | 0.8× | 1.3× |
| [Node.js](node/README.md) \* | λORM / Prisma | 1.2× | 0.7× | 1.0× | 0.9× | 0.6× | 0.8× | 2.2× |
| [Node.js](node/README.md) \* | λORM / TypeORM | 1.1× | 0.7× | 1.0× | 1.1× | 0.6× | 0.7× | 2.8× |
| [Python](python/README.md) | λORM / SQLAlchemy | 0.9× | 0.8× | 1.0× | 1.2× | 0.5× | 0.7× | 3.2× |
| [C#](csharp/README.md) | λORM / EF Core | 1.4× | 1.1× | 1.0× | 1.1× | 0.5× | 0.5× | 3.4× |
| [Go](go/README.md) | λORM / GORM | 1.2× | 0.4× | 1.0× | 1.0× | 0.7× | 0.7× | 2.0× |
| [Rust](rust/README.md) | λORM / Diesel | 2.2× | 1.0× | 1.0× | 1.1× | 1.4× | 1.4× | 2.2× |
| [Rust](rust/README.md) | λORM / SeaORM | 1.7× | 0.8× | 1.0× | 1.1× | 0.8× | 1.4× | 1.4× |
| [Rust, without the gateway](rust-direct/README.md) | λORM as a library / Diesel | 1.2× | 1.1× | 1.0× | 1.0× | 1.0× | 1.0× | 1.4× |

- **The includes are the best of λORM**: they are faster than the ORM in all the languages, except against Diesel, and against SeaORM in the ones of many levels. One request brings the whole tree.
- **With the rows in binary, the large reads are no longer a weak point**: λORM takes 0.4 times as long as GORM and 0.6 as Hibernate, and about the same as EF Core and Diesel.
- **Reading one row in each call is the weak point** (`read.find`): from 2.9 to 4.1 times as long as Hibernate, GORM, Diesel and SeaORM. It is the price of HTTP and of the gateway. In C# it
  is the same as EF Core, and in Python half of SQLAlchemy.
- **Diesel is still the fastest in Rust**: λORM takes 1.4 times as long in the includes, and 2.2 in the reads. [Without the gateway](rust-direct/README.md) both take about the same.
- **When the database does the work, all are the same**: the groups, and most of the joins.
- **With 32 callers λORM answers more calls** than all the ORMs, from 1.3 to 3.4 times as many, and no call failed.
- **N+1:** where the program asks for the lines of each order (`include.lazy`), λORM is faster in all the languages, even without a network.

### What the improvements gave

How many times the time of the earlier run of the same day each one takes now: **less than 1 is that it is faster now**. In the last column, how many times the calls per second: there more is better.
The ORMs did not change, so what they gain is the machine, that was busier before. **Only what λORM gains above its ORM is of the improvements.**

| Language | Which | Reads | Heavy queries | Includes | Includes of many levels | Calls per second, 32 callers |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| Java | λORM | 0.7× | 0.7× | 1.0× | 1.0× | 1.0× |
| Java | Hibernate | 0.9× | 0.9× | 0.9× | 1.0× | 1.0× |
| Python | λORM | 0.5× | 0.7× | 0.7× | 0.7× | 1.6× |
| Python | SQLAlchemy | 0.6× | 0.8× | 0.7× | 0.6× | 1.1× |
| C# | λORM | 0.5× | 0.3× | 0.4× | 0.4× | 1.6× |
| C# | EF Core | 0.9× | 0.8× | 0.7× | 0.8× | 1.2× |
| Go | λORM | 0.5× | 0.2× | 0.4× | 0.4× | 2.2× |
| Go | GORM | 1.0× | 1.0× | 1.0× | 1.0× | 1.0× |
| Rust | λORM | 0.6× | 0.4× | 0.6× | 0.7× | 1.2× |
| Rust | Diesel | 0.9× | 1.0× | 1.0× | 1.0× | 1.0× |

- **Go and C# gain the most**, and then Rust: the large reads take from 0.2 to 0.4 times as long, and the ORMs almost the same as before.
- **In Python the reads of many rows gain nothing clear**: SQLAlchemy improved as much. What the open connections give is in `read.find` (from 263 ms to 75.7; SQLAlchemy, from 183 to 145)
  and in the calls per second.
- **Java already had its improvements in the earlier run**: what it gains now in the large reads comes from the gateway, that sends the rows while they arrive from the database, or from the machine.
- **The memory** to read 100 000 rows goes from 1 060 MB to 144 in C#, from 626 to 144 in Rust, and from 182 to 130 in Go.

### The last changes of λORM, through the gateway

The gateway with λORM of the pull request #99 (`data-gateway:typed`) against the one of the tables of above (`data-gateway:java-perf`), with the same client, the one of Rust: three runs of each one,
alternated, on 2026-12-29 from 15:14 to 15:51. The median of the three, in milliseconds.

| Query | Before | Now | Now / before |
| --- | ---: | ---: | ---: |
| `include.many` | 121 | 109 | 0.90× |
| `include.one` | 77.9 | 73.9 | 0.95× |

- **Only these two are faster in all the three rounds.** In the other 18 queries, and in the calls per second, the difference changes of sign from one round to another: nothing can be said.
- **The large gain of that pull request is `execute_as`**, that the gateway does not use: it is for the programs in Rust that use λORM as a library.
- The six languages also ran with this gateway, from 13:37 to 15:14, with all the results right. The machine was busier, with a virtual machine on: λORM and the ORMs took longer in about the same
  proportion, so the tables of this page are still the ones of the morning.

### λORM in each language

The common client, in **milliseconds, the median: less is better**.

| Query | Java | Node.js \* | Python | C# | Go | Rust |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 38.3 | 99.9 | 75.7 | 41.8 | 49.2 | 39.0 |
| `read.rows.1k` | 4.7 | 4.7 | 6.8 | 2.9 | 3.3 | 3.4 |
| `read.rows.10k` | 25.3 | 35.8 | 58.6 | 14.7 | 14.3 | 17.8 |
| `read.rows.100k` | 218 | 419 | 592 | 103 | 109 | 171 |
| `read.columns.100k` | 28.4 | 82.4 | 118 | 39.0 | 29.7 | 31.0 |
| `read.stream.1m` | 2 228 | 2 063 | 5 644 | 1 267 | 1 290 | 1 263 |
| `group.pricing` | 1 252 | 1 492 | 1 268 | 1 287 | 1 255 | 1 271 |
| `group.join` | 2 289 | 2 385 | 2 276 | 2 310 | 2 276 | 2 258 |
| `group.many` | 434 | 482 | 504 | 435 | 442 | 433 |
| `join.detail` | 85.5 | 119 | 132 | 81.6 | 80.0 | 88.1 |
| `join.filter` | 76.5 | 77.7 | 75.1 | 72.1 | 71.6 | 70.3 |
| `join.top` | 197 | 208 | 200 | 192 | 202 | 203 |
| `include.one` | 39.3 | 51.5 | 81.1 | 35.4 | 70.9 | 77.7 |
| `include.many` | 144 | 168 | 326 | 92.5 | 74.1 | 108 |
| `include.lazy` | 9.1 | 11.5 | 17.5 | 7.7 | 6.5 | 7.3 |
| `include.lazy.batch` | 12.3 | 11.6 | 16.1 | 5.9 | 6.3 | 7.1 |
| `deep.chain` | 98.9 | 165 | 339 | 97.3 | 76.3 | 131 |
| `deep.tree.100` | 38.9 | 48.6 | 75.3 | 32.7 | 32.9 | 77.7 |
| `deep.tree.1k` | 284 | 480 | 774 | 280 | 237 | 287 |
| `deep.five` | 127 | 182 | 320 | 113 | 126 | 161 |

C#, Go and Rust are the fastest in almost all that brings many rows. Java also reads them in binary, but takes up to the double in the lists of whole rows. The database and the gateway do the same work
for all: the difference is in the client and in its language.

**`include.one` and `deep.tree.100` have jumps of some 40 ms**: the same query takes about 35 ms or about 75, and almost never a time between them. In Rust it is almost always the slow one, in Go it is most of
`include.one`, and in Java some of them. So their times in Rust, and `include.one` in Go, are about the double of what the work takes. See [the first opportunity](#bugs-and-opportunities).

### The ORMs

Also in milliseconds.

| Query | Hibernate (Java) | Prisma (Node.js) \* | TypeORM (Node.js) \* | SQLAlchemy (Python) | EF Core (C#) | GORM (Go) | Diesel (Rust) | SeaORM (Rust) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 10.6 | 43.2 | 38.7 | 145 | 42.9 | 16.8 | 9.5 | 13.1 |
| `read.rows.1k` | 3.2 | 4.6 | 4.7 | 5.0 | 1.5 | 2.8 | 1.6 | 2.1 |
| `read.rows.10k` | 34.2 | 49.5 | 62.8 | 59.2 | 9.1 | 28.5 | 14.3 | 18.8 |
| `read.rows.100k` | 500 | 449 | 468 | 773 | 131 | 292 | 159 | 194 |
| `read.columns.100k` | 35.5 | 128 | 120 | 117 | 29.9 | 65.2 | 39.9 | 47.3 |
| `read.stream.1m` | 3 267 | 4 110 | 3 026 | 7 102 | 877 | 3 580 | 969 | 1 251 |
| `group.pricing` | 1 275 | 1 405 | 1 408 | 1 250 | 1 263 | 1 269 | 1 268 | 1 392 |
| `group.join` | 2 266 | 2 469 | 2 551 | 2 269 | 2 222 | 2 273 | 2 216 | 2 277 |
| `group.many` | 431 | 526 | 536 | 542 | 432 | 433 | 432 | 436 |
| `join.detail` | 80.6 | 152 | 86.4 | 98.0 | 73.5 | 84.5 | 73.3 | 80.2 |
| `join.filter` | 64.3 | 76.1 | 73.0 | 67.9 | 65.3 | 61.9 | 67.1 | 66.5 |
| `join.top` | 202 | 213 | 215 | 195 | 201 | 191 | 204 | 198 |
| `include.one` | 36.0 | 57.9 | 50.9 | 116 | 33.9 | 34.9 | 26.6 | 43.9 |
| `include.many` | 200 | 384 | 300 | 506 | 162 | 193 | 79.3 | 219 |
| `include.lazy` | 19.2 | 51.1 | 64.8 | 116 | 88.3 | 24.1 | 15.4 | 20.5 |
| `include.lazy.batch` | 11.0 | 11.1 | 11.1 | 18.4 | 5.5 | 7.3 | 3.6 | 5.3 |
| `deep.chain` | 106 | 178 | 265 | 339 | 152 | 158 | 122 | 84.1 |
| `deep.tree.100` | 40.6 | 60.5 | 60.1 | 130 | 74.6 | 36.3 | 24.8 | 33.0 |
| `deep.tree.1k` | 441 | 634 | 666 | 1 677 | 722 | 399 | 221 | 389 |
| `deep.five` | 164 | 206 | 240 | 356 | 238 | 163 | 190 | 118 |

### Concurrency

Calls per second of a mix of 5 small queries: **more is better**.

| Callers | λORM: Java | λORM: Node.js \* | λORM: Python | λORM: C# | λORM: Go | λORM: Rust | Hibernate | Prisma \* | TypeORM \* | SQLAlchemy | EF Core | GORM | Diesel | SeaORM |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 1 856 | 1 106 | 1 174 | 1 946 | 1 849 | 1 834 | 4 148 | 1 689 | 1 081 | 624 | 1 355 | 2 112 | 2 347 | 2 670 |
| 8 | 9 412 | 4 443 | 2 667 | 10 093 | 9 276 | 9 990 | 10 589 | 2 514 | 2 290 | 851 | 3 333 | 5 554 | 5 382 | 8 460 |
| 32 | 11 025 | 5 550 | 2 683 | 11 292 | 11 218 | 11 646 | 8 421 | 2 545 | 1 993 | 842 | 3 301 | 5 687 | 5 256 | 8 333 |
| 128 | 10 643 | 4 870 | 2 626 | 11 111 | 11 013 | 11 330 | 7 960 | 2 241 | 2 151 | 832 | 3 366 | 5 677 | 5 270 | 8 122 |

### Memory

The highest one of the program to read 100 000 rows of 16 columns in a list, and with λORM a million by batches.

| Language | λORM: MB | The ORMs: MB | λORM by batches: MB |
| --- | ---: | ---: | ---: |
| Java | 1 193 | Hibernate 2 699 | 390 |
| Node.js \* | 402 | Prisma 690 · TypeORM 484 | 120 |
| Python | 204 | SQLAlchemy 266 | 29 |
| C# | 144 | EF Core 219 | 80 |
| Go | 130 | GORM 143 | 17 |
| Rust | 144 | Diesel 122 · SeaORM 104 | 22 |

Java needs the most, also by batches, though less than half of Hibernate in the list.

## Bugs and opportunities

### Pending

In the order that seems best to work on them. **What each one gains is not measured yet**: the test of its language says it.

| | Where | What to do | Why |
|---|---|---|---|
| 1 | Gateway | Find out where the jumps of 40 ms come from. **It is a supposition**: 40 ms is the delay of the ACK of TCP in Linux, that appears when the server does not use `TCP_NODELAY`, and the gateway does not set it (`web.rs`, `axum::serve`) | `include.one` and `deep.tree.100` would take about half the time in Rust, and `include.one` in Go |
| 2 | All, and [Node.js](node/README.md#bugs-and-opportunities) | Run the six again with the machine free, without the virtual machine, and update these tables and the ones of the wiki | The runs of the afternoon of 2026-12-29 are right but slower, for the machine. The one of Node.js with its new client is among them: here it still has an earlier one |
| 3 | All | Publish: λORM, the gateway, and then the clients. After that, run the tests again | What is measured here is only in the branches |
| 4 | Clients | Measure if asking for compressed answers is good in a fast network | The gateway compresses the ones of 8 KB or more |
| 5 | [Python](python/README.md#bugs-and-opportunities) and [Node.js](node/README.md#bugs-and-opportunities) | Measure if the rows in binary are worth it | They still read JSON, that both decode with native code |
| 6 | [Go](go/README.md#how-each-one-reads) | Take out of the program the free connections that it raises, and run the concurrency | To prove the correction of the client |
| 7 | [Java](java/README.md#pending) | `merge` one by one, and the others | |

### Done in the branches, not published

| Where | What | What it gave |
|---|---|---|
| Gateway (λORM) | **Bug:** it ran out of threads with many scripts: each one left a thread until its `timeout` | See [java](java/README.md#pending) |
| [Go](go/README.md#bugs-and-opportunities) | **Bug:** the calls failed with 32 callers or more, because it kept only 2 free connections. Now it keeps up to 256 | Its own test, in the client. The program of this one still raises the connections, so it does not prove it |
| Go, C# and Rust | The rows in binary, straight into the types of the program. The JSON of an older gateway is decoded only once | [What the improvements gave](#what-the-improvements-gave) |
| [Python](python/README.md#bugs-and-opportunities) | Keeps the connections: it opened one for each request | `read.find` and the calls per second |

## The conditions

The same in all of them:

| Container | CPU | Memory | Cores |
|---|--:|--:|---|
| the program | 2 | 4 GB | threads 12-15 |
| the gateway (only λORM uses it) | 4 | 4 GB | threads 8-11 |
| PostgreSQL 17 | 4 | 4 GB | threads 0-7 |

- **The data** are the ones of TPC-H with scale factor 1: 6 000 000 lines, 1 500 000 orders and 150 000 customers.
- **The same connections to the database: 10**, in the pool of the gateway and in the one of each ORM.
- **One query at a time**, each one of each variant in its own container, and the variants of a query one after the other. The cores are fixed.
- **The first calls do not count.** They make the plan of the query, in the gateway and in the ORM. There are at least 5 seconds and 5 executions before measuring 10 (5 in `read.stream.1m`).
- **Concurrency:** all the callers are in one program, 10 seconds before and 20 of measure, without a pause between calls.
- **All in one machine**, an Intel Core i7-14700HX: the network has almost no latency. With one, the queries of many trips get much slower: see
  [with a network](java/README.md#with-a-network).
- **Every result is checked** against DuckDB: the rows, and the sum of the values of all the levels. If something differs, the case is `wrong` and its time does not count.
- **The gateway also does what the ORMs do not**: it authenticates each request and checks its permissions. Its price is in these times.
- **Each ORM reads as its documentation says**, with its defaults. Another way could be faster in some query: the README of each test says how it reads.
- **One run.** Differences under 20 % say nothing. The languages were measured one after the other, in an hour and a quarter (Node.js, hours before), so between languages only large differences count.

## Run them

```sh
./node/start --wait                  # one language, from 12 to 19 minutes
./node/start --only deep --wait      # only some queries
../all comparison                    # all of them, one after the other: about an hour and three quarters
./compare                            # the last complete run of each language, side by side, in results/
```

No other test can be running: `start` does not start then. The options are in [comparison/java](java/README.md#run-it).
