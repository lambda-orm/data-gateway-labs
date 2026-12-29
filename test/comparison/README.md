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
| [java-writes](java-writes/README.md) | Java | Hibernate, writing | [▶ start](java-writes/start) `./java-writes/start` |

## Results

Runs of 2026-12-29. **Two things have to be known to read them:**

- The gateway is a version that **is not published yet** (the branches `feature/java-performance` of data-gateway and lambdaorm-rust), the same for all.
- **Only the client of Java has its improvements**, also not published: it reads the rows in binary. The others are the published ones, and read JSON.

### By language and type of query

How many times the time of the ORM λORM takes: **less than 1 is that λORM is faster**. It is the geometric mean of the queries of each type. In the last column, how many times the calls per
second of the ORM: there more is better.

| Language | Which | Reads | Heavy queries | Groups | Joins | Includes | Includes of many levels | Calls per second, 32 callers |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| [Java](java/README.md) | λORM / Hibernate | 1.9× | 0.8× | 1.0× | 1.2× | 0.7× | 0.9× | 1.3× |
| [Java](java/README.md) | JPA of λORM / Hibernate | 1.4× | 0.9× | 1.0× | 1.1× | 0.7× | 0.8× | 1.3× |
| [Node.js](node/README.md) | λORM / Prisma | 1.2× | 0.7× | 1.0× | 0.9× | 0.6× | 0.8× | 2.2× |
| [Node.js](node/README.md) | λORM / TypeORM | 1.1× | 0.7× | 1.0× | 1.1× | 0.6× | 0.7× | 2.8× |
| [Python](python/README.md) | λORM / SQLAlchemy | 1.1× | 0.9× | 0.9× | 1.2× | 0.5× | 0.7× | 2.2× |
| [C#](csharp/README.md) | λORM / EF Core | 2.7× | 3.5× | 1.0× | 1.0× | 0.9× | 1.0× | 2.6× |
| [Go](go/README.md) | λORM / GORM | 2.7× | 1.6× | 1.1× | 1.3× | 1.5× | 1.8× | 0.9× |
| [Rust](rust/README.md) | λORM / Diesel | 3.5× | 2.8× | 1.1× | 1.2× | 2.3× | 1.9× | 1.8× |
| [Rust](rust/README.md) | λORM / SeaORM | 2.8× | 2.2× | 1.0× | 1.2× | 1.2× | 1.9× | 1.2× |

- **The includes are the best of λORM**: they are faster than the ORM, or the same, in Java, Node.js, Python and C#. One request brings the whole tree.
- **In Go and Rust the ORMs are faster in almost all that brings rows.** Their programs read the binary format of PostgreSQL with very little work, and there the JSON weighs the most.
- **In C# the reads of many rows are the weak point**: the client decodes the answer twice.
- **When the database does the work, all are the same**: the groups, and most of the joins.
- **With 32 callers λORM answers more calls** than all the ORMs except GORM.
- **N+1:** where the program asks for the lines of each order (`include.lazy`), λORM is faster in all the languages, even without a network.

### λORM in each language

The common client, in **milliseconds, the median: less is better**.

| Query | Java | Node.js | Python | C# | Go | Rust |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 44.7 | 99.9 | 263 | 54.1 | 50.2 | 38.1 |
| `read.rows.1k` | 6.7 | 4.7 | 8.9 | 5.9 | 7.2 | 5.6 |
| `read.rows.10k` | 38.0 | 35.8 | 87.3 | 49.7 | 66.7 | 56.7 |
| `read.rows.100k` | 346 | 419 | 965 | 605 | 645 | 504 |
| `read.columns.100k` | 41.4 | 82.4 | 157 | 129 | 118 | 88.1 |
| `read.stream.1m` | 2 401 | 2 063 | 8 223 | 3 294 | 3 727 | 2 867 |
| `group.pricing` | 1 485 | 1 492 | 1 717 | 1 532 | 1 316 | 1 248 |
| `group.join` | 2 371 | 2 385 | 2 966 | 2 923 | 2 325 | 2 364 |
| `group.many` | 462 | 482 | 697 | 567 | 500 | 482 |
| `join.detail` | 111 | 119 | 237 | 132 | 151 | 117 |
| `join.filter` | 77.8 | 77.7 | 105 | 80.4 | 79.1 | 72.1 |
| `join.top` | 226 | 208 | 257 | 246 | 207 | 191 |
| `include.one` | 34.7 | 51.5 | 113 | 81.6 | 87.8 | 66.8 |
| `include.many` | 157 | 168 | 386 | 319 | 317 | 214 |
| `include.lazy` | 10.2 | 11.5 | 30.7 | 16.2 | 16.9 | 13.4 |
| `include.lazy.batch` | 9.5 | 11.6 | 28.8 | 14.4 | 17.1 | 14.5 |
| `deep.chain` | 101 | 165 | 480 | 270 | 292 | 216 |
| `deep.tree.100` | 39.9 | 48.6 | 116 | 73.6 | 75.0 | 56.6 |
| `deep.tree.1k` | 307 | 480 | 1 068 | 658 | 678 | 542 |
| `deep.five` | 132 | 182 | 476 | 253 | 301 | 235 |

Java is the fastest in almost all that brings many rows, and it is the only one that reads them in binary. The database and the gateway do the same work for all: the difference is in the client and in its language.

### The ORMs

Also in milliseconds.

| Query | Hibernate (Java) | Prisma (Node.js) | TypeORM (Node.js) | SQLAlchemy (Python) | EF Core (C#) | GORM (Go) | Diesel (Rust) | SeaORM (Rust) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 12.4 | 43.2 | 38.7 | 183 | 42.3 | 14.9 | 11.5 | 13.2 |
| `read.rows.1k` | 3.7 | 4.6 | 4.7 | 11.9 | 1.5 | 2.8 | 1.6 | 2.2 |
| `read.rows.10k` | 37.1 | 49.5 | 62.8 | 78.3 | 12.2 | 30.8 | 14.7 | 19.6 |
| `read.rows.100k` | 529 | 449 | 468 | 902 | 168 | 310 | 147 | 199 |
| `read.columns.100k` | 36.0 | 128 | 120 | 148 | 34.4 | 65.7 | 39.2 | 46.9 |
| `read.stream.1m` | 3 614 | 4 110 | 3 026 | 11 191 | 991 | 3 630 | 967 | 1 228 |
| `group.pricing` | 1 439 | 1 405 | 1 408 | 1 661 | 1 450 | 1 292 | 1 255 | 1 336 |
| `group.join` | 2 362 | 2 469 | 2 551 | 3 495 | 2 802 | 2 284 | 2 232 | 2 222 |
| `group.many` | 468 | 526 | 536 | 926 | 561 | 432 | 437 | 433 |
| `join.detail` | 83.5 | 152 | 86.4 | 137 | 97.9 | 84.1 | 72.3 | 78.9 |
| `join.filter` | 70.7 | 76.1 | 73.0 | 105 | 80.4 | 65.8 | 60.4 | 63.7 |
| `join.top` | 215 | 213 | 215 | 252 | 311 | 205 | 189 | 192 |
| `include.one` | 41.8 | 57.9 | 50.9 | 134 | 55.2 | 34.4 | 24.5 | 44.2 |
| `include.many` | 272 | 384 | 300 | 594 | 208 | 204 | 77.0 | 223 |
| `include.lazy` | 19.4 | 51.1 | 64.8 | 185 | 115 | 22.7 | 14.8 | 19.9 |
| `include.lazy.batch` | 9.1 | 11.1 | 11.1 | 31.7 | 6.7 | 8.8 | 3.7 | 7.0 |
| `deep.chain` | 105 | 178 | 265 | 481 | 185 | 173 | 129 | 80.9 |
| `deep.tree.100` | 43.0 | 60.5 | 60.1 | 198 | 91.1 | 32.7 | 22.5 | 33.7 |
| `deep.tree.1k` | 427 | 634 | 666 | 2 829 | 842 | 396 | 224 | 404 |
| `deep.five` | 160 | 206 | 240 | 579 | 279 | 173 | 174 | 116 |

### Concurrency

Calls per second of a mix of 5 small queries: **more is better**.

| Callers | λORM: Java | λORM: Node.js | λORM: Python | λORM: C# | λORM: Go | λORM: Rust | Hibernate | Prisma | TypeORM | SQLAlchemy | EF Core | GORM | Diesel | SeaORM |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 1 875 | 1 106 | 642 | 1 471 | 1 303 | 1 461 | 4 061 | 1 689 | 1 081 | 373 | 1 281 | 2 087 | 2 369 | 2 679 |
| 8 | 9 474 | 4 443 | 1 698 | 6 851 | 4 538 | 7 422 | 10 263 | 2 514 | 2 290 | 639 | 3 136 | 5 531 | 5 451 | 8 563 |
| 32 | 11 258 | 5 550 | 1 699 | 7 178 | 5 050 | 9 695 | 8 399 | 2 545 | 1 993 | 786 | 2 774 | 5 710 | 5 290 | 8 371 |
| 128 | 10 858 | 4 870 | 1 883 | 6 824 | 5 152 | 9 760 | 8 260 | 2 241 | 2 151 | 780 | 3 121 | 5 681 | 5 268 | 8 097 |

### Memory

The highest one of the program to read 100 000 rows of 16 columns in a list, and with λORM a million by batches.

| Language | λORM: MB | The ORMs: MB | λORM by batches: MB |
| --- | ---: | ---: | ---: |
| Java | 1 120 | Hibernate 2 642 | 288 |
| Node.js | 402 | Prisma 690 · TypeORM 484 | 120 |
| Python | 204 | SQLAlchemy 266 | 28.0 |
| C# | 1 060 | EF Core 200 | 80.0 |
| Go | 182 | GORM 138 | 21.0 |
| Rust | 626 | Diesel 119 · SeaORM 100 | 21.0 |

## Bugs and opportunities

The ones of each client, with where they are in the code, are in its README. This is the order that seems best to work on them: first what fails, then what gives more with less work.
**What each one gains is not measured yet**: the test of its language says it.

| | Client | What to do | Why |
|---|---|---|---|
| 0 | Gateway (λORM) | **Bug, corrected in the branch and not published:** it ran out of threads with many scripts: each one left a thread until its `timeout` | Any client that sends many scripts, and JPA in each commit. See [java](java/README.md#pending) |
| 1 | [Go](go/README.md#bugs-and-opportunities) | **Bug:** the calls fail with 32 callers or more, because it keeps only 2 free connections | It is the only failure found in a client, and any program with many callers can have it |
| 2 | [Python](python/README.md#bugs-and-opportunities) | Keep the connections: today it opens one for each request | A small change, and with a network it counts in each call |
| 3 | [C#](csharp/README.md#bugs-and-opportunities) | Decode the answer once | It takes 3.6 times as long as EF Core in 100 000 rows, and 5 times its memory |
| 4 | [Rust](rust/README.md#bugs-and-opportunities) | Decode the answer once | It takes 3.4 times as long as Diesel in 100 000 rows, and 5 times its memory |
| 5 | [Go](go/README.md#bugs-and-opportunities) | Decode the answer once | It goes over it three times |
| 6 | Rust, C# and Go | Read the rows in binary, as the client of Java | The reads and the includes. In Java this and the rest of its improvements took half the time off, or more |
| 7 | Rust, Go, C#, Node.js and Java | Measure if asking for compressed answers is good in a fast network | The gateway compresses the ones of 8 KB or more |
| 8 | [Node.js](node/README.md#bugs-and-opportunities) | Another HTTP client in place of `fetch`, and not copying the body of each request | `read.find` and the large writes |
| 9 | [Java](java/README.md#pending) | What is pending: publish, `merge` one by one, and the others | |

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
- **One run.** Differences under 20 % say nothing. The languages were measured one after the other, in two hours, so between languages only large differences count.

## Run them

```sh
./node/start --wait                  # one language, from 12 to 19 minutes
./node/start --only deep --wait      # only some queries
../all comparison                    # all of them, one after the other: about an hour and three quarters
./compare                            # the last complete run of each language, side by side, in results/
```

No other test can be running: `start` does not start then. The options are in [comparison/java](java/README.md#run-it).
