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

Runs of 2026-12-24, gateway 9.38.5, on an Intel Core i7-14700HX with 28 threads and 31 GB. Each replica has 1 CPU and 20
connections, the database 12 CPUs, k6 6 and HAProxy 2. The [mix of queries](../CASES.md#the-mix-of-queries) is 80 % of
reads and 20 % of writes. The four tests pass.

### load: one replica

| Calls at the same time | Calls/s | p50 (ms) | p95 (ms) | p99 (ms) | Errors |
|--:|--:|--:|--:|--:|--:|
| 1 | 1 080 | 0.8 | 1.8 | 2.3 | 0.00 % |
| 5 | 3 274 | 1.2 | 2.4 | 9.0 | 0.00 % |
| 10 | 4 264 | 1.5 | 3.3 | 30.8 | 0.00 % |
| 20 | 4 429 | 2.7 | 8.8 | 37.8 | 0.00 % |
| 50 | 4 236 | 7.5 | 40.0 | 47.5 | 0.00 % |
| 100 | 4 373 | 15.5 | 50.5 | 59.4 | 0.00 % |
| 200 | 4 155 | 46.0 | 75.7 | 86.0 | 0.00 % |
| 400 | 4 159 | 94.2 | 122.2 | 153.9 | 0.00 % |

- With 5 calls at the same time it already uses its whole CPU, and from 10 on it stays between 4 150 and 4 450 calls per
  second: more calls only wait longer.
- It never fails: with 400, the p95 is 122 ms, far from the limit of 2 seconds.

### scale: more replicas

| Replicas | Best calls/s | Times the ones of one | Efficiency | p95 with 200 calls (ms) |
|--:|--:|--:|--:|--:|
| 1 | 4 350 | 1 | 100 % | 74 |
| 2 | 6 388 | 1.5 | 73 % | 79 |
| 4 | 10 114 | 2.3 | 58 % | 78 |

- The calls are spread equally, and the limit is the CPU of the gateway: neither the database nor the pool.
- Everything runs on one machine, whose cores are not all equal. The efficiency should be higher with a machine for each
  replica, but it was not measured.
- A replica uses less than 100 MB of memory.

### elastic: replicas that arrive, leave and die

| Phase | Calls/s | Errors |
|---|--:|--:|
| one replica | 4 714 | 0 |
| two more arrive | 8 030 | 0 |
| one leaves | 6 009 | 0 |
| one dies | 4 104 | 35 |

- The 35 errors are the calls that the dead replica got until HAProxy noticed, in 3 seconds. After that there are none.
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
- **`server.maxConcurrent`** is read but not applied in 9.38.5: with too much load the calls pile up, they are not
  rejected.
- **What they do not test:** replicas in several machines, or a scaling that decides by itself.
- The design is in [docs/TEST.md](../../docs/TEST.md) (in Spanish).
