# Test: concurrency, scale

## Goal

Checks whether **more replicas** of the λORM Data Gateway answer more. k6 repeats the same steps of load with 1, 2 and 4
replicas behind HAProxy. It passes if every replica gets its part of the calls, and if the calls per second grow (unless
the limit is the database).

## Requirements

Docker with Compose, `bash` and `flock` (Linux). Nothing else is installed: `dgw`, k6, DuckDB and Python run in
containers. The first run downloads the images; the next ones take about 5 minutes.

## Run it

```sh
./start
```

It runs in the background and prints the folder of the results. At the end it writes the report and removes the
containers.

| Option | What it does | Default |
|---|---|---|
| `--sf <n>` | scale factor of the data; `1` is the maximum | `0.1` |
| `--replicas <n,n>` | replicas of the gateway, 8 at most | `1,2,4` |
| `--steps <n,n>` | calls at the same time of each step | `10,50,100,200` |
| `--seconds <n>` | how long each step lasts | `15` |
| `--mix <mix>` | `reads`, `writes`, `mixed` (80 % of reads) or `includes` (reads with relations of several levels) | `mixed` |
| `--pool <n>` | connections to the database of each replica | `20` |
| `--image <image>` | the image of the gateway to test | `flaviorita/data-gateway:latest` |
| `--wait` | wait for the end and exit with the result | no |
| `--keep` | leave the containers up at the end, to investigate | no |

```sh
# from 1 to 6 replicas with 200 calls at the same time
./start --replicas 1,3,6 --steps 200 --wait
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
| `report.md`, `report.json` | the checks, and each step, the calls of each replica and the efficiency |
| `errors.log` | only when a check failed |
| `run.log`, `gateway.log`, `database.log` | what happened in each step and in each container |
| `stats.csv` | CPU and memory of each container while the test ran |
| `raw/` | what k6 measured, the calls of each replica, the connections of the database and each error (`calls.log`) |

## The replicas

```text
                      ┌─> gateway 1 ─┐
k6 ──> HAProxy ───────┼─> gateway 2 ─┼──> PostgreSQL
                      └─> gateway N ─┘
```

- Each replica has 1 CPU, the database 12, k6 6 and HAProxy 2: `start` warns if the machine has fewer than they add up
  to.
- Replicas × pool has to fit in the connections of the database (200): `start` checks it.
- HAProxy sends a call again only when it did not get to a replica: one that got there could be a write.
- The limits of what is a good answer are in [lab.yaml](lab.yaml).
- No other test can be running: `start` does not start then.
