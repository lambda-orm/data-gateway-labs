# Test: performance of Java with JPA

## Goal

Measures how long **Java with JPA** takes to read large results from the λORM Data Gateway, and how much memory and CPU
it uses. It asks for the queries of [common/queries/performance.json](../../common/queries/performance.json), one at a
time, on PostgreSQL 17:

| Query | What it brings | Sizes |
|---|---|---|
| [`flat`](../../CASES.md#query-flat) | `LineItems`, 16 columns | 10 000, 100 000 and 1 000 000 rows |
| [`narrow`](../../CASES.md#query-narrow) | `LineItems`, 3 columns | 100 000 and 1 000 000 rows |
| [`nested`](../../CASES.md#query-nested) | `Orders` with their customer and their lines | 10 000 and 100 000 orders |
| [`include.*`](../../CASES.md#queries-include) | relations of up to 4 levels, with filters, some columns and totals | from 1 000 to 10 000 rows, up to 1 300 000 objects |
| [`aggregate`](../../CASES.md#query-aggregate) | Q1 of TPC-H: 4 rows | the work is of the database |

Each one with `execute` (the whole list) and with `stream` (by batches); the largest ones only with `stream`. Every row
is read into an entity. A result with other rows or another checksum than the ones of DuckDB is `wrong`, and its time
does not count.

## Requirements

Docker with Compose, `bash` and `flock` (Linux). Nothing else is installed: `dgw`, DuckDB and Python run in containers.
The first run downloads the images.

## Run it

```sh
./start
```

It runs in the background and prints the folder of the results. At the end it writes the report and removes the
containers.

| Option | What it does | Default |
|---|---|---|
| `--sf <n>` | scale factor of the data: `1` is 6 000 000 `LineItems`, `10` is the maximum | `1` |
| `--only <text>` | only the queries with the text in their id | all |
| `--fresh` | load the data again | no |
| `--image <image>` | the image of the gateway to test | `flaviorita/data-gateway:latest` |
| `--wait` | wait for the end and exit with the result | no |
| `--keep` | leave the containers up at the end, to investigate | no |

```sh
# only the queries of 100 000 rows, waiting for the result
./start --only 100k --wait
```

`start` does not update an image that the machine already has: `docker pull flaviorita/data-gateway:latest` brings the
last one. The report says the version that was tested.

With `--wait`, the exit code is `0` passed, `1` failed cases, `2` wrong use, `3` the preparation failed, `4` stopped.

## Stop it

```sh
./stop
```

It stops the test, writes the report with what ran and removes the containers. After a `--keep`, it only removes the
containers. The results always stay.

## Results

Each run has its folder in `results/`, that is not in git:

| File | What it has |
|---|---|
| `report.md`, `report.json` | the times, the rows per second, the memory and the CPU of each query |
| `errors.log` | only when something failed: each error with its query, its data, its SQL and the command to repeat it |
| `run.log`, `gateway.log`, `database.log` | what happened in each step and in each container |
| `stats.csv` | CPU and memory of each container while the test ran |
| `raw/` | each execution, and the CPU of each query |

## The data

They stay in a volume of Docker, `dgw-test-tpch-sf<n>`, that all the tests of performance share: only the first run
loads them. `--fresh` loads them again, and `docker volume rm dgw-test-tpch-sf1` frees the space. If the model changes,
they are loaded again.

## So that it can be compared

- No other test can be running: `start` does not start then.
- Each query runs in a new container, with 2 CPUs and 4 GB; the gateway and the database have 4 CPUs and 4 GB each.
- A warm-up, and then 5 executions (3 the largest ones).
- `../compare` puts the last run of each language side by side.

## Particularities

- The same rows are asked in JPQL; `nested` is a `JOIN FETCH`. The difference with `java-client` is the cost of JPA.
- Each execution has its own `EntityManager`: its context does not keep the entities of the others.
- The queries `include` have their own entities (`app.tree`), with all the relations. The provider reads a relation to
  one with its entity, also when it is `LAZY`: so `flat` also brings the order and the customer of each line, that
  `java-client` does not. With the part and the supplier too, its 100 000 rows did not fit in the memory.
- JPA does not read by batches: the queries with `stream` are `unsupported`.
