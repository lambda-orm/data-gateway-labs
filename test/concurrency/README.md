# Tests: concurrency

Many calls at the same time against one or several replicas of the gateway, behind a balancer.

**Purpose:** to know how much load the gateway answers well, if it improves with more replicas, and if it stays correct
when they arrive, leave or die. The database (PostgreSQL 17) and the mix of queries are always the same.

```text
                      ┌─> gateway 1 ─┐
k6 ──> HAProxy ───────┼─> gateway 2 ─┼──> PostgreSQL
                      └─> gateway N ─┘
```

## The tests

The link of each test opens its `start`, and its command runs it: a page of Markdown cannot run a script by itself. The
commands are relative to this folder.

| Test | What it does | What it is for | It passes if | Run it | Takes |
|---|---|---|---|---|--:|
| [load](load/README.md) | one replica, from 1 to 400 calls at the same time | find how much one replica answers well | it answers well with 50 calls or more ([`load.minimum`](../CASES.md#loadminimum)) | [▶ start](load/start) `./load/start` | 3 min |
| [scale](scale/README.md) | the same steps of load with 1, 2 and 4 replicas | know how much more several replicas answer | every replica gets its part, and the calls per second grow at least 1.3 times ([`scale.shared`](../CASES.md#scaleshared), [`scale.gain`](../CASES.md#scalegain)) | [▶ start](scale/start) `./scale/start` | 5 min |
| [elastic](elastic/README.md) | with a constant load, adds replicas, takes one out and kills another | know if the gateway can change its size without a stop | adding and taking out give no errors, and killing one only loses the calls until HAProxy notices ([`elastic.add`](../CASES.md#elasticadd), [`elastic.remove`](../CASES.md#elasticremove), [`elastic.kill`](../CASES.md#elastickill)) | [▶ start](elastic/start) `./elastic/start` | 2 min |
| [consistency](consistency/README.md) | writes at the same time on the same data, from 3 replicas | know if concurrent writes are safe | nothing is lost and nothing is duplicated ([`consistency.unique`](../CASES.md#consistencyunique), [`consistency.counter`](../CASES.md#consistencycounter), [`consistency.transaction`](../CASES.md#consistencytransaction)) | [▶ start](consistency/start) `./consistency/start` | 2 min |

## Run them

```sh
./load/start --wait                                 # one test
./scale/start --replicas 1,3,6 --steps 200 --wait   # other replicas and other load
./load/start --mix reads --wait                     # only reads
../all concurrency                                  # the four, one after the other: about 12 minutes
```

`start` runs in the background, prints the folder of the results, and removes the containers at the end; `./load/stop`
stops it. The README of each test has all its options. **No other test can be running:** `start` does not start then.

Requirements: Docker with Compose, `bash` and `flock` (Linux). Nothing else is installed. The containers have a fixed
CPU: `start` warns if the machine has fewer than they add up to (24 with 4 replicas).

## Results

Runs of 2026-12-25, gateway 9.38.7, on an Intel Core i7-14700HX with 28 threads and 31 GB. Each replica has 1 CPU and 20
connections, the database 12 CPUs, k6 6 and HAProxy 2. The [mix of queries](../CASES.md#the-mix-of-queries) is 80 % of
reads and 20 % of writes. The four tests pass.

### load: one replica

| Calls at the same time | Calls/s | p50 (ms) | p95 (ms) | p99 (ms) | Errors |
|--:|--:|--:|--:|--:|--:|
| 1 | 1 031 | 0.8 | 1.9 | 2.5 | 0.00 % |
| 5 | 3 180 | 1.2 | 2.6 | 9.8 | 0.00 % |
| 10 | 4 008 | 1.6 | 3.7 | 30.4 | 0.00 % |
| 20 | 4 365 | 2.7 | 9.5 | 37.2 | 0.00 % |
| 50 | 4 330 | 7.3 | 39.8 | 47.2 | 0.00 % |
| 100 | 4 189 | 16.7 | 50.8 | 59.9 | 0.00 % |
| 200 | 4 179 | 41.9 | 71.6 | 85.0 | 0.00 % |
| 400 | 4 085 | 96.2 | 119.1 | 146.8 | 0.00 % |

- With 5 calls at the same time it already uses its whole CPU, and from 10 on it stays between 4 000 and 4 400 calls per
  second: more calls only wait longer.
- It never fails: with 400, the p95 is 119 ms, far from the limit of 2 seconds.

**Only with relations** (`--mix includes`: a tree of 4 levels, some of its columns, its filters and its totals):

| Calls at the same time | Calls/s | p50 (ms) | p95 (ms) | p99 (ms) | Errors |
|--:|--:|--:|--:|--:|--:|
| 1 | 376 | 2.2 | 5.4 | 6.9 | 0.00 % |
| 5 | 748 | 4.3 | 31.2 | 38.8 | 0.00 % |
| 10 | 761 | 8.1 | 47.8 | 54.0 | 0.00 % |
| 20 | 818 | 16.8 | 59.8 | 66.6 | 0.00 % |
| 50 | 751 | 73.5 | 95.7 | 103.1 | 0.00 % |
| 100 | 809 | 115.4 | 168.2 | 183.5 | 0.00 % |
| 200 | 810 | 241.2 | 286.3 | 296.1 | 0.00 % |
| 400 | 818 | 491.1 | 545.9 | 866.8 | 0.00 % |

- About 800 calls per second, each one with a tree of objects already joined: it never fails either.

### scale: more replicas

| Replicas | Best calls/s | Times the ones of one | Efficiency | p95 with 200 calls (ms) |
|--:|--:|--:|--:|--:|
| 1 | 4 228 | 1 | 100 % | 71 |
| 2 | 6 189 | 1.5 | 73 % | 84 |
| 4 | 10 247 | 2.4 | 61 % | 74 |

**Only with relations** (`--mix includes`):

| Replicas | Best calls/s | Times the ones of one | Efficiency | p95 with 200 calls (ms) |
|--:|--:|--:|--:|--:|
| 1 | 839 | 1 | 100 % | 292 |
| 2 | 1 331 | 1.6 | 79 % | 209 |
| 4 | 2 330 | 2.8 | 69 % | 297 |

- The calls are spread equally, and the limit is the CPU of the gateway: neither the database nor the pool.
- The queries with relations scale better: joining the objects is work of the gateway, and each replica brings its own CPU.
- Everything runs on one machine, whose cores are not all equal. The efficiency should be higher with a machine for each
  replica, but it was not measured.
- A replica uses about 100 MB of memory.

### elastic: replicas that arrive, leave and die

| Phase | Calls/s | Errors |
|---|--:|--:|
| one replica | 4 498 | 0 |
| two more arrive | 8 198 | 0 |
| one leaves | 6 123 | 0 |
| one dies | 4 246 | 10 |

- The 10 errors are the calls that the dead replica got until HAProxy noticed, in 3 seconds. After that there are none.
- **To take a replica out without errors, take it out of the balancer first**, and stop it later. On `SIGTERM` the
  gateway ends the calls in progress, but it closes its connections at once, and a call that arrives then is lost.

### consistency: writes at the same time

| Check | Result |
|---|---|
| [`consistency.unique`](../CASES.md#consistencyunique): 50 callers insert the same 200 keys | 200 confirmed, 9 800 rejected with `unique`, 200 rows |
| [`consistency.counter`](../CASES.md#consistencycounter): 50 callers add 1 to the same row, 40 times each | 2 000 confirmed, and the row has 2 000 |
| [`consistency.transaction`](../CASES.md#consistencytransaction): 2 000 transactions, half of them with an error | 1 000 whole and 1 000 undone: 1 000 orders and 3 000 lines |

## Good to know

- **A step answers well** with 1 % of errors at most and a p95 of 2 seconds at most. Each `lab.yaml` can change it.
- **Connections:** replicas × pool has to fit in the 200 of the database. `start` checks it.
- **Interactive transactions** live in the replica that opened them: behind a balancer, use scripts, that are one call.
- **`server.maxConcurrent`** is read but not applied in 9.38.7: with too much load the calls pile up, they are not
  rejected.
- **What they do not test:** replicas in several machines, or a scaling that decides by itself.
- The design is in [docs/TEST.md](../../docs/TEST.md) (in Spanish).
