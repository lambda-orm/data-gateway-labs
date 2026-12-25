# Tests of the Data Gateway

The automatic tests of the [λORM Data Gateway](https://github.com/lambda-orm/data-gateway): 43 tests in four categories.
Each one runs in Docker with one command, by itself, and leaves a report. The [labs](../README.md) teach how to use the
gateway; these tests check that it works.

## The categories

| Category | Tests | What it does | Purpose | What changes | Run them all |
|---|--:|---|---|---|---|
| [**Dialects**](dialects/README.md) | 22 | the same 78 cases on each database engine | know if λORM does the same on every engine | the engine | `./all dialects` |
| [**Clients**](clients/README.md) | 9 | the same 78 cases with each client of the gateway | know if every client gives the same result | the client | `./all clients` |
| [**Performance**](performance/README.md) | 8 | large queries, up to a million rows, from each language | know how long each language takes, and how much memory and CPU it uses | the language | `./all performance` |
| [**Concurrency**](concurrency/README.md) | 4 | many calls at the same time, with one or several replicas | know how much the gateway holds, and if it improves with more replicas | the load and the replicas | `./all concurrency` |

**[The cases](CASES.md)** says what each one is: its query, its data and what it has to answer.

The README of each category has the list of its tests, with the purpose of each one and how to run it, and the
comparison of their results.

## Start here

Only Docker with Compose, `bash` and `flock` (Linux) are needed. From this folder:

```sh
./dialects/postgres/start --wait     # one test, about 30 seconds
./all                                # the dialects and the clients, with a summary: about an hour
./all performance concurrency        # the ones that measure times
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

| Category | Gateway 9.38.5 (published) | 9.38.6 fixed (a local build) |
|---|---|---|
| Dialects | every engine has some failure: from 1 to 3 on nine of them, and from 4 to 14 on the others | 11 of 22 engines without failures; the other 11 have one |
| Clients | 8 of 9 have only one failure, that is of the gateway; JPA has 5 | 8 of 9 without failures; JPA has the same 5, of its provider |
| Performance | the 8 pass | not run |
| Concurrency | the 4 pass | not run |

Runs of 2026-12-24 and 25. The local build has the corrections of the errors that these tests found; it is not
`flaviorita/data-gateway:9.38.6`. The errors, with their cause, are in [docs/TEST_ERRORS.md](../docs/TEST_ERRORS.md) (in
Spanish).

Some numbers with 9.38.5, on one machine:

- A replica with 1 CPU answers about 4 350 calls per second, and four about 10 100.
- Node reads a million rows of 16 columns in 2.4 seconds, and Rust in 3 with 12 MB of memory.
- JPA takes up to 3.8 times as long as the client of Java to read whole entities.

## How they work

- **The data** are the ones of TPC-H, the same in all. They are always loaded through the gateway: the load is part of
  the test.
- **The expected results** come from DuckDB, that has nothing to do with λORM.
- **The results** stay in the folder `results/` of each test, that is not in git: `report.md` to read, `report.json` to
  compare, the logs, and `errors.log` only if something failed.
- **The state of a case** is `ok`, `wrong` (another result than the expected one), `error`, `unsupported` (the engine or
  the client does not have it, and it is declared) or `not run`.
- **At the same time:** the dialects and the clients can run together. Performance and concurrency measure times: they
  do not start if another test is running.
- **`common/`** has what all share: the cases, the model, the programs and the scripts.

The design, and why it is so, is in [docs/TEST.md](../docs/TEST.md) (in Spanish).
