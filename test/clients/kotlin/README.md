# Test: client of Kotlin

## Goal

Checks that the client of **Kotlin** (`data-gateway-client`, the client of Java, used from Kotlin) sends every operation
well and reads every answer and every error well. It runs the same 78 cases of the engines ([what each one
is](../../CASES.md)), always on PostgreSQL 17: a case that passes with another client and fails here is a problem of
this client. The expected results of the reads come from DuckDB.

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
| `--sf <n>` | scale factor of the data: `0.01` is 60 000 `LineItems`, `0.1` is 600 000, `1` is the maximum | `0.01` |
| `--only <text>` | only the cases with the text in their id or their category | all |
| `--image <image>` | the image of the gateway to test | `flaviorita/data-gateway:latest` |
| `--wait` | wait for the end and exit with the result | no |
| `--keep` | leave the containers up at the end, to investigate | no |

```sh
# one version of the gateway, only the cases of errors, waiting for the result
./start --image flaviorita/data-gateway:9.38.5 --only error --wait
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
| `report.md`, `report.json` | the result, the environment, the times of the load and the state and time of each case |
| `errors.log` | only when something failed: each error with its query, its data, its SQL and the command to repeat it |
| `run.log`, `gateway.log`, `database.log` | what happened in each step and in each container |
| `stats.csv` | CPU and memory of each container while the test ran |
| `raw/` | the cases as they ran and every result |

## Another version of the client

The version is `CLIENT_VERSION` in [app/Dockerfile](app/Dockerfile) (`0.10.0`). `start` builds the image again when it
changes.

The program ([app](app)) runs the cases and writes what it receives: the step `report` compares it with what was
expected.
