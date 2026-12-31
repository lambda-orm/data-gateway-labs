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

Runs of 2026-12-31, from 07:03 to 08:42, one after the other and with the machine free. **Everything is published**: the gateway 9.52.1, with λORM 0.3.11, and these clients:

| Client | Version |
|---|---|
| Java, and its provider of JPA | 0.12.0 and 0.5.0 |
| Node.js | 0.17.0 |
| Python | 0.8.0 |
| C# | 0.13.0 |
| Go | 0.16.0 |
| Rust | 0.13.0 |

**Node.js was measured again** the same day, from 18:24 to 18:42, with the client 0.17.0, that was published after the others. Prisma and TypeORM gave the same as in the morning (3 % slower), so its numbers can be read with the ones of the other languages.

**All the clients read the rows in binary, except the one of Python**, that reads JSON.

### By language and type of query

How many times the time of the ORM λORM takes: **less than 1 is that λORM is faster**. It is the geometric mean of the queries of each type. In the last column, how many times the calls per
second of the ORM: there more is better.

In all the rows λORM goes through its gateway, but in the last one: there it is a library inside the program, and goes straight to PostgreSQL, as Diesel. It is of another run, from 08:31 to 08:42, with the published λORM 0.3.11.

| Language | Which | Reads | Heavy queries | Groups | Joins | Includes | Includes of many levels | Calls per second, 32 callers |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| [Java](java/README.md) | λORM / Hibernate | 1.0× | 0.4× | 1.0× | 1.0× | 0.4× | 0.6× | 1.3× |
| [Java](java/README.md) | JPA of λORM / Hibernate | 1.2× | 0.6× | 1.0× | 1.1× | 0.7× | 0.8× | 1.3× |
| [Node.js](node/README.md) | λORM / Prisma | 0.8× | 0.4× | 1.0× | 0.9× | 0.3× | 0.6× | 4.5× |
| [Node.js](node/README.md) | λORM / TypeORM | 0.8× | 0.4× | 1.0× | 1.1× | 0.4× | 0.5× | 4.8× |
| [Python](python/README.md) | λORM / SQLAlchemy | 0.9× | 0.8× | 1.0× | 1.1× | 0.5× | 0.7× | 3.2× |
| [C#](csharp/README.md) | λORM / EF Core | 1.6× | 1.2× | 1.0× | 1.1× | 0.4× | 0.4× | 3.5× |
| [Go](go/README.md) | λORM / GORM | 1.1× | 0.5× | 1.0× | 1.0× | 0.5× | 0.6× | 2.0× |
| [Rust](rust/README.md) | λORM / Diesel | 2.2× | 1.0× | 1.0× | 1.1× | 1.1× | 0.9× | 2.3× |
| [Rust](rust/README.md) | λORM / SeaORM | 1.5× | 0.8× | 1.0× | 1.1× | 0.6× | 0.9× | 1.4× |
| [Rust, without the gateway](rust-direct/README.md) | λORM as a library / Diesel | 1.2× | 1.2× | 1.0× | 1.0× | 0.9× | 1.0× | 1.5× |

- **The includes are the best of λORM**: they are faster than the ORM in all the languages, except the ones of one relation against Diesel (1.1×). One request brings the whole tree.
- **The large reads are not a weak point**: the heavy queries take 0.4 times as long as with Hibernate, as with Prisma and as with TypeORM, 0.5 as with GORM, 0.8 as with SQLAlchemy and SeaORM, and the same as with Diesel. Only EF Core is a little faster (1.2×).
- **Reading one row in each call is the weak point** (`read.find`): from 2.6 to 3.6 times as long as Hibernate, GORM, Diesel and SeaORM. It is the price of HTTP and of the gateway. Against Prisma and
  TypeORM it is now 1.2 and 1.4. In C# it is about the same as EF Core, and in Python half of SQLAlchemy.
- **Diesel is still the fastest in the small reads of Rust**: λORM takes 2.2 times as long in them. In the rest they are near, from 0.9 to 1.1 times. [Without the gateway](rust-direct/README.md) both take about the same.
- **When the database does the work, all are the same**: the groups, and most of the joins.
- **With 32 callers λORM answers more calls** than all the ORMs, from 1.3 to 4.8 times as many, and no call failed.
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
| `read.find` | 39.2 | 48.4 | 67.8 | 40.1 | 47.5 | 35.4 |
| `read.rows.1k` | 3.4 | 3.1 | 8.5 | 3.4 | 3.8 | 3.6 |
| `read.rows.10k` | 12.6 | 16.1 | 55.3 | 11.3 | 12.8 | 17.6 |
| `read.rows.100k` | 98.3 | 168 | 582 | 107 | 108 | 175 |
| `read.columns.100k` | 28.7 | 33.8 | 114 | 40.0 | 38.7 | 30.1 |
| `read.stream.1m` | 1 246 | 1 601 | 5 637 | 1 259 | 1 286 | 1 291 |
| `group.pricing` | 1 267 | 1 309 | 1 260 | 1 263 | 1 262 | 1 264 |
| `group.join` | 2 271 | 2 301 | 2 218 | 2 251 | 2 236 | 2 229 |
| `group.many` | 421 | 443 | 499 | 431 | 432 | 424 |
| `join.detail` | 78.9 | 93.3 | 123 | 83.8 | 80.0 | 85.7 |
| `join.filter` | 73.0 | 74.5 | 75.4 | 74.4 | 76.3 | 73.0 |
| `join.top` | 203 | 204 | 202 | 207 | 203 | 207 |
| `include.one` | 26.2 | 30.3 | 79.0 | 31.1 | 28.2 | 32.2 |
| `include.many` | 60.4 | 86.5 | 315 | 73.8 | 63.7 | 97.9 |
| `include.lazy` | 5.6 | 6.9 | 17.1 | 5.7 | 6.4 | 7.1 |
| `include.lazy.batch` | 7.2 | 7.9 | 16.8 | 6.2 | 7.6 | 6.8 |
| `deep.chain` | 84.5 | 87.5 | 337 | 93.8 | 75.7 | 84.9 |
| `deep.tree.100` | 30.5 | 36.0 | 72.9 | 33.0 | 30.7 | 34.4 |
| `deep.tree.1k` | 214 | 292 | 772 | 266 | 222 | 288 |
| `deep.five` | 88.0 | 124 | 330 | 102 | 92.9 | 114 |

Java, C# and Go are the fastest in almost all that brings many rows, and Rust and Node.js are near. Python, that reads JSON, takes longer. The database and the gateway do the same work
for all: the difference is in the client and in its language.

**The jumps of some 40 ms are gone.** In the runs of 2026-12-29 `include.one` and `deep.tree.100` took about 35 ms or about 75, and in Rust always the slow one. The gateway sets `TCP_NODELAY` since 9.51.0:
in Rust they take now 32 and 34 ms.

### The ORMs

Also in milliseconds.

| Query | Hibernate (Java) | Prisma (Node.js) | TypeORM (Node.js) | SQLAlchemy (Python) | EF Core (C#) | GORM (Go) | Diesel (Rust) | SeaORM (Rust) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `read.find` | 11.1 | 39.1 | 35.4 | 142 | 35.2 | 16.7 | 9.8 | 13.6 |
| `read.rows.1k` | 3.5 | 3.5 | 3.7 | 5.6 | 1.0 | 3.3 | 1.5 | 2.6 |
| `read.rows.10k` | 42.8 | 37.7 | 37.7 | 63.2 | 11.0 | 28.0 | 13.7 | 18.4 |
| `read.rows.100k` | 490 | 400 | 413 | 766 | 119 | 285 | 154 | 197 |
| `read.columns.100k` | 33.6 | 80.1 | 95.0 | 119 | 30.6 | 57.9 | 40.0 | 48.2 |
| `read.stream.1m` | 3 244 | 4 137 | 2 939 | 7 011 | 889 | 3 532 | 954 | 1 215 |
| `group.pricing` | 1 262 | 1 344 | 1 305 | 1 255 | 1 253 | 1 254 | 1 262 | 1 375 |
| `group.join` | 2 244 | 2 267 | 2 305 | 2 199 | 2 223 | 2 222 | 2 226 | 2 200 |
| `group.many` | 443 | 490 | 438 | 516 | 430 | 425 | 442 | 443 |
| `join.detail` | 78.3 | 138 | 81.3 | 99.0 | 77.0 | 84.8 | 79.3 | 80.9 |
| `join.filter` | 66.5 | 70.1 | 65.2 | 66.4 | 67.4 | 66.9 | 64.0 | 65.8 |
| `join.top` | 208 | 209 | 206 | 201 | 198 | 208 | 203 | 201 |
| `include.one` | 37.4 | 55.6 | 46.7 | 111 | 36.1 | 34.1 | 24.5 | 43.5 |
| `include.many` | 294 | 308 | 251 | 506 | 160 | 203 | 78.7 | 231 |
| `include.lazy` | 20.2 | 49.3 | 54.1 | 114 | 81.7 | 23.3 | 13.1 | 20.4 |
| `include.lazy.batch` | 8.9 | 11.6 | 10.3 | 19.4 | 5.2 | 7.2 | 4.0 | 5.3 |
| `deep.chain` | 96.6 | 155 | 249 | 330 | 212 | 159 | 125 | 82.8 |
| `deep.tree.100` | 45.0 | 48.5 | 57.3 | 123 | 71.1 | 32.8 | 23.2 | 34.0 |
| `deep.tree.1k` | 418 | 561 | 622 | 1 632 | 724 | 400 | 232 | 406 |
| `deep.five` | 152 | 194 | 219 | 360 | 237 | 167 | 176 | 118 |

### Concurrency

Calls per second of a mix of 5 small queries: **more is better**.

| Callers | λORM: Java | λORM: Node.js | λORM: Python | λORM: C# | λORM: Go | λORM: Rust | Hibernate | Prisma | TypeORM | SQLAlchemy | EF Core | GORM | Diesel | SeaORM |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 2 121 | 1 847 | 1 141 | 1 900 | 1 844 | 1 704 | 4 178 | 1 720 | 1 096 | 636 | 1 363 | 2 122 | 2 326 | 2 785 |
| 8 | 10 506 | 9 466 | 2 686 | 10 314 | 9 406 | 10 195 | 10 373 | 2 732 | 2 449 | 862 | 3 404 | 5 519 | 5 395 | 8 500 |
| 32 | 11 531 | 11 810 | 2 717 | 11 571 | 11 409 | 11 788 | 8 867 | 2 645 | 2 484 | 855 | 3 351 | 5 709 | 5 086 | 8 414 |
| 128 | 11 292 | 11 460 | 2 607 | 11 316 | 11 293 | 11 535 | 8 611 | 2 474 | 2 310 | 836 | 3 441 | 5 715 | 5 203 | 8 278 |

### Memory

The highest one of the program to read 100 000 rows of 16 columns in a list, and with λORM a million by batches.

| Language | λORM: MB | The ORMs: MB | λORM by batches: MB |
| --- | ---: | ---: | ---: |
| Java | 1 177 | Hibernate 2 473 | 191 |
| Node.js | 347 | Prisma 808 · TypeORM 497 | 131 |
| Python | 204 | SQLAlchemy 265 | 28 |
| C# | 153 | EF Core 201 | 76 |
| Go | 137 | GORM 142 | 17 |
| Rust | 144 | Diesel 122 · SeaORM 102 | 21 |

Java needs the most, also by batches, though less than half of Hibernate in the list.

## Bugs and opportunities

### Pending

In the order that seems best to work on them. **What each one gains is not measured yet**: the test of its language says it.

| | Where | What to do | Why |
|---|---|---|---|
| 1 | Gateway | Measure if compressing the large answers is good, and in which network | The gateway does not compress them (seen with 9.52.1), though the clients of Node.js, Java, C#, Go and Rust accept them |
| 2 | [Python](python/README.md#bugs-and-opportunities) | Read the rows in binary | Measured on 2026-12-31: it only pays with a reader that is compiled |
| 3 | [Java](java/README.md#pending) | `merge` one by one, and the others | |

### Done

All of it is published.

| Where | What | What it gave |
|---|---|---|
| [Node.js](node/README.md#bugs-and-opportunities), 0.17.0 | The rows in binary, straight into the objects | The includes take 0.7 times as long, the large reads 0.75, and there are 1.15 times as many calls per second with 32 callers |
| Gateway, 9.51.0 | The jumps of 40 ms: it did not set `TCP_NODELAY` | `include.one` and `deep.tree.100` take less than half in Rust |
| Gateway (λORM), 9.50.0 | **Bug:** it ran out of threads with many scripts: each one left a thread until its `timeout` | See [java](java/README.md#pending) |
| [Go](go/README.md#bugs-and-opportunities), 0.14.0 | **Bug:** the calls failed with 32 callers or more, because it kept only 2 free connections. Now it keeps up to 256 | No call fails, and the program no longer raises the connections |
| Go 0.14.0, C# and Rust 0.11.0 | The rows in binary, straight into the types of the program. The JSON of an older gateway is decoded only once | [What the improvements gave](#what-the-improvements-gave) |
| [Node.js](node/README.md#bugs-and-opportunities), 0.14.0 | `node:http`, with its connections open, instead of `fetch` | `read.find` and the calls per second |
| [Python](python/README.md#bugs-and-opportunities), 0.6.0 | Keeps the connections: it opened one for each request | `read.find` and the calls per second |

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
