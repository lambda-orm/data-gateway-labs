# Test: Azure Cosmos DB

## Goal

Checks that the λORM Data Gateway works on **Azure Cosmos DB**
(`mcr.microsoft.com/cosmosdb/linux/azure-cosmos-emulator:vnext-preview`): it loads the 8 entities of TPC-H through the
gateway (`bulkInsert`) and runs the 78 cases that every engine shares ([what each one is](../../CASES.md)) with `dgw`:
reads, filters, relations, aggregates, streaming, writes, transactions, errors and types. The expected results of the
reads come from DuckDB, on the same data.

## Requirements

Docker with Compose, `bash` and `flock` (Linux). Nothing else is installed: `dgw`, DuckDB and Python run in containers.
The first run downloads the images; the next ones take about 5 minutes.

## Run it

```sh
./start
```

It runs in the background and prints the folder of the results. At the end it writes the report and removes the
containers.

| Option | What it does | Default |
|---|---|---|
| `--sf <n>` | scale factor of the data: `0.01` is 60 000 `LineItems`; `0.01` is the maximum | `0.01` |
| `--only <text>` | only the cases with the text in their id or their category | all |
| `--image <image>` | the image of the gateway to test | `flaviorita/data-gateway:latest` |
| `--wait` | wait for the end and exit with the result | no |
| `--keep` | leave the containers up at the end, to investigate | no |

```sh
# one version of the gateway, only the cases of writes, waiting for the result
./start --image flaviorita/data-gateway:9.38.5 --only write --wait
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

## Particularities

- It is the emulator of Linux, with its well known key: its times are not the ones of the service. The service `setup`
  creates the database and its container ([setup.py](setup.py)).
- It has no DDL: there is no `push`, the first write creates what it needs.
- The data are loaded 1000 rows at a time.
- λORM only deletes by the key here: what the cases wrote stays until the end (`cleanup`). Each case writes its own
  keys.
- The scale factor can be `0.01` at most: loading more takes too long.

## What it does not support

These cases count as `unsupported`, not as failures (`unsupported` of [lab.yaml](lab.yaml)):

- λORM does not read a field of a relation on Cosmos DB in the same query (use include):
  [`join.one`](../../CASES.md#joinone), [`join.several`](../../CASES.md#joinseveral),
  [`aggregate.group.relation`](../../CASES.md#aggregategrouprelation), [`tpch.q03`](../../CASES.md#tpchq03),
  [`tpch.q05`](../../CASES.md#tpchq05).
- λORM does not support subqueries on Cosmos DB: [`subquery.average`](../../CASES.md#subqueryaverage).
- λORM only updates and deletes by the key on Cosmos DB: [`write.updateAll`](../../CASES.md#writeupdateall),
  [`bulk.updateAll`](../../CASES.md#bulkupdateall), [`bulk.delete`](../../CASES.md#bulkdelete).
- Cosmos DB has no foreign keys: [`error.foreignKey.parent`](../../CASES.md#errorforeignkeyparent),
  [`error.foreignKey.children`](../../CASES.md#errorforeignkeychildren).
