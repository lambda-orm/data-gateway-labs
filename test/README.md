# Tests of the Data Gateway

The automatic tests of the [λORM Data Gateway](https://github.com/lambda-orm/data-gateway): 50 tests in five categories.
Each one runs in Docker with one command, by itself, and leaves a report. The [labs](../README.md) teach how to use the
gateway; these tests check that it works.

## The categories

| Category | Tests | What it does | Purpose | What changes | Run them all |
|---|--:|---|---|---|---|
| [**Dialects**](dialects/README.md) | 22 | the same 78 cases on each database engine | know if λORM does the same on every engine | the engine | `./all dialects` |
| [**Clients**](clients/README.md) | 9 | the same 78 cases with each client of the gateway | know if every client gives the same result | the client | `./all clients` |
| [**Performance**](performance/README.md) | 8 | large queries, up to a million rows, from each language | know how long each language takes, and how much memory and CPU it uses | the language | `./all performance` |
| [**Comparison**](comparison/README.md) | 7 | the same queries with λORM and with the ORMs of each language, and the [writes](comparison/java-writes/README.md) from Java | know what λORM costs against Hibernate, Prisma, TypeORM, SQLAlchemy, EF Core, GORM, Diesel and SeaORM | the language and the library | `./all comparison` |
| [**Concurrency**](concurrency/README.md) | 4 | many calls at the same time, with one or several replicas | know how much the gateway holds, and if it improves with more replicas | the load and the replicas | `./all concurrency` |

**[The cases](CASES.md)** says what each one is: its query, its data and what it has to answer.

The README of each category has the list of its tests, with the purpose of each one and how to run it, and the
comparison of their results.

## Start here

Only Docker with Compose, `bash` and `flock` (Linux) are needed. From this folder:

```sh
./dialects/postgres/start --wait     # one test, about 30 seconds
./all                                # the dialects and the clients, with a summary: about an hour
./all performance comparison concurrency   # the ones that measure times
./all --summary                      # only the summary of what already ran
```

[▶ all](all) runs several tests, one after the other, and writes in `results/` a table of every case on every engine and
every client. `./all --help` says how.

| Option of `start` and of `all` | What it does |
|---|---|
| `--image <image>` | the gateway to test; `flaviorita/data-gateway:latest` by default |
| `--sf <n>` | the scale factor of the data |
| `--only <text>` | only the cases with the text in their id or their category; not in concurrency |

Only `start` has `--wait`, that waits for the end and exits with the result, and `--keep`, that leaves the containers
up. `start` does not update an image that the machine already has: the report says the version that it tested.

## How they are now

| Category | Gateway 9.38.5 | Gateway 9.38.7 |
|---|---|---|
| Dialects | every engine has some failure: from 1 to 3 on nine of them, and from 4 to 14 on the others | the 22 without failures |
| Clients | 8 of 9 have only one failure, that is of the gateway; JPA has 5 | the 9 without failures |
| Performance | the 8 pass, with 12 queries | the 8 pass, with 26 queries |
| Concurrency | the 4 pass | the 4 pass, and also `load` and `scale` only with relations |

Runs of 2026-12-24 and 25, with the published images. 9.38.7 has the corrections of the errors that these tests found.
The comparison is newer: Java passed with the gateway 9.44.0 on 2026-12-28, and the others were measured on 2026-12-29 with a gateway that is not published yet.
What is still open is in [docs/TEST_ERRORS.md](../docs/TEST_ERRORS.md) (in Spanish).

Some numbers with 9.38.7, on one machine:

- A tree of 131 820 objects in 4 levels, already joined, takes between 0.55 and 0.83 seconds with the clients.
- A replica with 1 CPU answers about 4 200 calls per second, and four about 10 200. Only with relations, 840 and 2 330.
- Node reads a million rows of 16 columns in 2.4 seconds, and Rust in 2.9 with 13 MB of memory.
- JPA takes between 3.7 and 4.7 times as long as the client of Java to read whole entities.

## How they work

- **The data** are the ones of TPC-H, the same in all. They are always loaded through the gateway: the load is part of
  the test.
- **The expected results** come from DuckDB, that has nothing to do with λORM.
- **The results** stay in the folder `results/` of each test, that is not in git: `report.md` to read, `report.json` to
  compare, the logs, and `errors.log` only if something failed.
- **The state of a case** is `ok`, `wrong` (another result than the expected one), `error`, `unsupported` (the engine or
  the client does not have it, and it is declared) or `not run`.
- **At the same time:** the dialects and the clients can run together. Performance, comparison and concurrency measure times:
  they do not start if another test is running.
- **`common/`** has what all share: the cases, the model, the programs and the scripts.

The design, and why it is so, is in [docs/TEST.md](../docs/TEST.md) (in Spanish).
