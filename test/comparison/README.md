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

Runs of 2026-12-29, from 21:04 to 22:50, one after the other and with the machine free. **Two things have to be known to read them:**

- **The gateway is the published one**, 9.50.0, with λORM 0.3.9. **The clients have changes that are merged but not published yet**: with the published ones `./start` gives other times.
- **The clients of Java, C#, Go and Rust read the rows in binary**, and the ones of Python and Node.js keep their connections open.

### By language and type of query

How many times the time of the ORM λORM takes: **less than 1 is that λORM is faster**. It is the geometric mean of the queries of each type. In the last column, how many times the calls per
second of the ORM: there more is better.

In all the rows λORM goes through its gateway, but in the last one: there it is a library inside the program, and goes straight to PostgreSQL, as Diesel. It is of another run, from 22:39 to 22:50, with the published λORM 0.3.9.

| Language | Which | Reads | Heavy queries | Groups | Joins | Includes | Includes of many levels | Calls per second, 32 callers |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| [Java](java/README.md) | λORM / Hibernate | 1.6× | 0.7× | 1.0× | 1.1× | 0.8× | 0.8× | 1.3× |
| [Java](java/README.md) | JPA of λORM / Hibernate | 1.3× | 0.7× | 1.0× | 1.1× | 0.8× | 0.8× | 1.3× |
| [Node.js](node/README.md) | λORM / Prisma | 1.2× | 0.5× | 1.0× | 0.9× | 0.5× | 0.9× | 2.2× |
| [Node.js](node/README.md) | λORM / TypeORM | 1.1× | 0.6× | 1.0× | 1.1× | 0.5× | 0.7× | 2.4× |
| [Python](python/README.md) | λORM / SQLAlchemy | 0.8× | 0.9× | 1.0× | 1.2× | 0.5× | 0.7× | 3.2× |
| [C#](csharp/README.md) | λORM / EF Core | 1.4× | 1.2× | 1.0× | 1.1× | 0.4× | 0.5× | 3.5× |
| [Go](go/README.md) | λORM / GORM | 1.0× | 0.4× | 1.0× | 1.1× | 0.5× | 0.7× | 2.0× |
| [Rust](rust/README.md) | λORM / Diesel | 2.0× | 1.0× | 1.0× | 1.1× | 1.3× | 1.4× | 2.3× |
| [Rust](rust/README.md) | λORM / SeaORM | 1.6× | 0.8× | 1.0× | 1.1× | 0.7× | 1.3× | 1.4× |
| [Rust, without the gateway](rust-direct/README.md) | λORM as a library / Diesel | 1.1× | 1.1× | 1.0× | 1.0× | 0.9× | 1.0× | 1.5× |

- **The includes are the best of λORM**: they are faster than the ORM in all the languages, except against Diesel, and against SeaORM in the ones of many levels. One request brings the whole tree.
- **With the rows in binary, the large reads are no longer a weak point**: the heavy queries take 0.4 times as long as with GORM, 0.5 and 0.6 as with Prisma and TypeORM, 0.7 as with Hibernate, and about the same as with Diesel. Only EF Core is a little faster (1.2×).
- **Reading one row in each call is the weak point** (`read.find`): from 2.1 to 3.8 times as long as Hibernate, Prisma, TypeORM, GORM, Diesel and SeaORM. It is the price of HTTP and of the gateway. In C# it
  is about the same as EF Core, and in Python half of SQLAlchemy.
- **Diesel is still the fastest in Rust**: λORM takes 1.3 and 1.4 times as long in the includes, and 2.0 in the reads. [Without the gateway](rust-direct/README.md) both take about the same.
- **When the database does the work, all are the same**: the groups, and most of the joins.
- **With 32 callers λORM answers more calls** than all the ORMs, from 1.3 to 3.5 times as many, and no call failed.
- **N+1:** where the program asks for the lines of each order (`include.lazy`), λORM is faster in all the languages, even without a network.

### What the improvements gave

Of the morning of 2026-12-29: the run with the changes against the one before them, so these times are not the ones of the tables of above. How many times the time of the run before each one takes: **less than 1 is that it is faster now**. In the last column, how many times the calls per second: there more is better.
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

The gateway with λORM of the pull request #99 (`data-gateway:typed`) against the one of the run of the morning (`data-gateway:java-perf`), with the same client, the one of Rust: three runs of each one,
alternated, on 2026-12-29 from 15:14 to 15:51. The median of the three, in milliseconds.

| Query | Before | Now | Now / before |
| --- | ---: | ---: | ---: |
| `include.many` | 121 | 109 | 0.90× |
| `include.one` | 77.9 | 73.9 | 0.95× |

- **Only these two are faster in all the three rounds.** In the other 18 queries, and in the calls per second, the difference changes of sign from one round to another: nothing can be said.
- **The large gain of that pull request is `execute_as`**, that the gateway does not use: it is for the programs in Rust that use λORM as a library.

### λORM in each language

The common client, in **milliseconds, the median: less is better**.

| Query | Java | Node.js | Python | C# | Go | Rust |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 39.7 | 83.2 | 79.1 | 43.2 | 58.2 | 35.5 |
| `read.rows.1k` | 4.7 | 5.0 | 7.6 | 2.9 | 3.1 | 3.3 |
| `read.rows.10k` | 25.0 | 25.3 | 64.0 | 13.6 | 15.2 | 20.9 |
| `read.rows.100k` | 230 | 294 | 655 | 118 | 106 | 189 |
| `read.columns.100k` | 38.4 | 53.3 | 132 | 40.0 | 29.5 | 32.0 |
| `read.stream.1m` | 2 350 | 1 644 | 6 240 | 1 359 | 1 337 | 1 318 |
| `group.pricing` | 1 420 | 1 378 | 1 382 | 1 458 | 1 443 | 1 419 |
| `group.join` | 2 344 | 2 356 | 2 368 | 2 383 | 2 342 | 2 382 |
| `group.many` | 453 | 473 | 529 | 457 | 452 | 459 |
| `join.detail` | 88.0 | 98.6 | 134 | 87.8 | 83.7 | 91.8 |
| `join.filter` | 78.4 | 76.8 | 78.7 | 78.4 | 79.0 | 73.1 |
| `join.top` | 213 | 220 | 215 | 220 | 217 | 212 |
| `include.one` | 48.7 | 42.3 | 85.6 | 32.6 | 35.1 | 73.9 |
| `include.many` | 139 | 152 | 344 | 76.6 | 66.1 | 98.5 |
| `include.lazy` | 12.1 | 12.0 | 17.1 | 6.0 | 6.2 | 7.5 |
| `include.lazy.batch` | 9.7 | 10.2 | 19.4 | 7.2 | 6.2 | 6.9 |
| `deep.chain` | 102 | 155 | 367 | 99.8 | 79.4 | 131 |
| `deep.tree.100` | 42.2 | 47.8 | 79.9 | 33.7 | 34.2 | 76.9 |
| `deep.tree.1k` | 319 | 447 | 824 | 272 | 266 | 302 |
| `deep.five` | 127 | 167 | 342 | 106 | 129 | 169 |

C#, Go and Rust are the fastest in almost all that brings many rows. Java also reads them in binary, but takes up to the double in the largest lists. The database and the gateway do the same work
for all: the difference is in the client and in its language.

**`include.one` and `deep.tree.100` have jumps of some 40 ms**: the same query takes about 35 ms or about 75, and almost never a time between them. In Rust it is always the slow one, in Java it is about half of
`include.one`, and in Go only some. So the times of these two in Rust are more than the double of what the work takes: without the gateway they are 27 and 34 ms. See [the first opportunity](#bugs-and-opportunities).

### The ORMs

Also in milliseconds.

| Query | Hibernate (Java) | Prisma (Node.js) | TypeORM (Node.js) | SQLAlchemy (Python) | EF Core (C#) | GORM (Go) | Diesel (Rust) | SeaORM (Rust) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 10.4 | 38.7 | 34.3 | 167 | 48.4 | 22.6 | 9.7 | 14.3 |
| `read.rows.1k` | 3.4 | 3.8 | 4.1 | 5.7 | 1.3 | 3.5 | 1.9 | 2.1 |
| `read.rows.10k` | 34.2 | 39.8 | 58.7 | 67.7 | 10.7 | 31.7 | 16.3 | 20.0 |
| `read.rows.100k` | 540 | 420 | 432 | 837 | 129 | 311 | 166 | 217 |
| `read.columns.100k` | 32.9 | 96.1 | 104 | 136 | 33.0 | 64.7 | 41.0 | 47.9 |
| `read.stream.1m` | 3 570 | 4 401 | 3 073 | 7 554 | 956 | 3 847 | 1 117 | 1 324 |
| `group.pricing` | 1 416 | 1 426 | 1 415 | 1 424 | 1 491 | 1 429 | 1 415 | 1 530 |
| `group.join` | 2 329 | 2 307 | 2 305 | 2 342 | 2 323 | 2 354 | 2 354 | 2 334 |
| `group.many` | 476 | 504 | 451 | 566 | 466 | 454 | 455 | 455 |
| `join.detail` | 79.5 | 150 | 78.5 | 104 | 76.2 | 88.1 | 81.0 | 85.1 |
| `join.filter` | 69.1 | 70.7 | 67.7 | 66.6 | 69.4 | 66.5 | 71.1 | 66.7 |
| `join.top` | 214 | 209 | 215 | 215 | 218 | 209 | 208 | 214 |
| `include.one` | 37.1 | 58.1 | 48.3 | 125 | 35.2 | 36.2 | 27.0 | 48.0 |
| `include.many` | 261 | 312 | 256 | 534 | 172 | 212 | 84.7 | 240 |
| `include.lazy` | 18.7 | 54.4 | 56.4 | 121 | 106 | 23.4 | 14.1 | 21.1 |
| `include.lazy.batch` | 9.5 | 10.7 | 12.4 | 19.6 | 7.0 | 8.9 | 4.3 | 6.9 |
| `deep.chain` | 122 | 152 | 254 | 357 | 159 | 167 | 134 | 86.3 |
| `deep.tree.100` | 42.2 | 49.7 | 59.0 | 131 | 79.1 | 35.9 | 24.2 | 35.0 |
| `deep.tree.1k` | 427 | 589 | 628 | 1 726 | 747 | 444 | 230 | 417 |
| `deep.five` | 181 | 217 | 231 | 371 | 246 | 174 | 174 | 132 |

### Concurrency

Calls per second of a mix of 5 small queries: **more is better**.

| Callers | λORM: Java | λORM: Node.js | λORM: Python | λORM: C# | λORM: Go | λORM: Rust | Hibernate | Prisma | TypeORM | SQLAlchemy | EF Core | GORM | Diesel | SeaORM |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 1 824 | 1 174 | 1 193 | 1 866 | 1 766 | 1 745 | 4 072 | 1 710 | 1 114 | 615 | 1 300 | 2 035 | 2 236 | 2 806 |
| 8 | 9 484 | 4 637 | 2 636 | 10 038 | 9 067 | 9 868 | 10 314 | 2 650 | 2 461 | 828 | 3 294 | 5 362 | 5 322 | 8 306 |
| 32 | 11 052 | 5 636 | 2 591 | 11 243 | 11 165 | 11 637 | 8 474 | 2 605 | 2 383 | 821 | 3 218 | 5 520 | 5 157 | 8 245 |
| 128 | 10 576 | 5 312 | 2 512 | 11 072 | 10 875 | 11 272 | 8 351 | 2 433 | 2 317 | 808 | 3 267 | 5 476 | 5 138 | 8 074 |

### Memory

The highest one of the program to read 100 000 rows of 16 columns in a list, and with λORM a million by batches.

| Language | λORM: MB | The ORMs: MB | λORM by batches: MB |
| --- | ---: | ---: | ---: |
| Java | 1 193 | Hibernate 2 699 | 390 |
| Node.js | 402 | Prisma 690 · TypeORM 484 | 120 |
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
| 1 | Gateway | Find out where the jumps of 40 ms come from. **It is a supposition**: 40 ms is the delay of the ACK of TCP in Linux, that appears when the server does not use `TCP_NODELAY`, and the gateway does not set it (`web.rs`, `axum::serve`) | `include.one` and `deep.tree.100` would take about half the time in Rust, and `include.one` less in Java |
| 2 | Clients | Publish them. After that, run the tests again, with the published versions of the programs | What they gain is merged, but not published |
| 3 | Clients | Measure if asking for compressed answers is good in a fast network | The gateway compresses the ones of 8 KB or more |
| 4 | [Python](python/README.md#bugs-and-opportunities) and [Node.js](node/README.md#bugs-and-opportunities) | Measure if the rows in binary are worth it | They still read JSON, that both decode with native code |
| 5 | [Go](go/README.md#how-each-one-reads) | Take out of the program the free connections that it raises, and run the concurrency | To prove the correction of the client |
| 6 | [Java](java/README.md#pending) | `merge` one by one, and the others | |

### Done

The ones of the clients are merged but not published yet.

| Where | What | What it gave |
|---|---|---|
| Gateway (λORM), published in 9.50.0 | **Bug:** it ran out of threads with many scripts: each one left a thread until its `timeout` | See [java](java/README.md#pending) |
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
- **One run.** Differences under 20 % say nothing. The languages were measured one after the other, in an hour and three quarters, so between languages only large differences count.

## Run them

```sh
./node/start --wait                  # one language, from 12 to 19 minutes
./node/start --only deep --wait      # only some queries
../all comparison                    # all of them, one after the other: about an hour and three quarters
./compare                            # the last complete run of each language, side by side, in results/
```

No other test can be running: `start` does not start then. The options are in [comparison/java](java/README.md#run-it).
