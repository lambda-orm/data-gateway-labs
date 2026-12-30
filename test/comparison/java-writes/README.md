# Test: writing with the client of λORM, with its provider of JPA, and with Hibernate

## Goal

The same as [comparison/java](../java/README.md), but it **writes**: the same three variants, the same program and the same CPU
and memory. It has its own database, so that the data of the other tests are only read.

## Results

Runs of 2026-12-29, of **code that is not published yet**: the branches `feature/java-performance` of data-gateway and lambdaorm-rust.
Times in **milliseconds, the median: less is better**.

| Case | What it does | Client | JPA provider | Hibernate | Client / Hibernate | JPA / Hibernate |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| **One by one** |  |  |  |  |  |  |
| `write.insert` | 200 new orders, each one in its transaction | 141 | 172 | 164 | 0.9× | 1.0× |
| `write.insert.tree` | 200 new orders with their 4 lines, each order in its transaction | 280 | 388 | 203 | 1.4× | 1.9× |
| `write.update` | 200 orders: read one, change its price and save it, each one in its transaction | 144 | 219 | 161 | 0.9× | 1.4× |
| **Many in one transaction** |  |  |  |  |  |  |
| `write.insert.1k` | 1 000 new orders in one transaction | 18.9 | 22.9 | 31.6 | 0.6× | 0.7× |
| `write.tree.1k` | 1 000 new orders with their 4 000 lines in one transaction | 163 | 187 | 240 | 0.7× | 0.8× |
| `write.update.1k` | read 1 000 orders, change each one and save them in one transaction | 22.4 | 56.0 | 32.8 | 0.7× | 1.7× |
| `write.merge.1k` | save 1 000 orders that come from outside, already changed, in one transaction | 18.3 | 135 | 54.5 | 0.3× | 2.5× |
| `write.delete.1k` | read 1 000 orders and delete them in one transaction | 17.3 | 19.7 | 37.8 | 0.5× | 0.5× |
| `write.insert.1k.batch` | 1 000 new orders in one transaction, and Hibernate with jdbc.batch_size = 50 | 18.9 | 22.4 | 23.9 | 0.8× | 0.9× |
| `write.tree.1k.batch` | 1 000 new orders with their 4 000 lines in one transaction, and Hibernate with jdbc.batch_size = 50 | 162 | 189 | 188 | 0.9× | 1.0× |
| `write.update.1k.batch` | read 1 000 orders, change each one and save them in one transaction, and Hibernate with jdbc.batch_size = 50 | 22.3 | 52.6 | 25.3 | 0.9× | 2.1× |
| `write.merge.1k.batch` | save 1 000 orders that come from outside, already changed, in one transaction, and Hibernate with jdbc.batch_size = 50 | 20.4 | 125 | 45.9 | 0.4× | 2.7× |
| `write.delete.1k.batch` | read 1 000 orders and delete them in one transaction, and Hibernate with jdbc.batch_size = 50 | 19.1 | 18.8 | 28.3 | 0.7× | 0.7× |
| `write.update.all` | change the price of 10 000 orders with one statement | 31.7 | 46.4 | 32.3 | 1.0× | 1.4× |
| **From several threads** |  |  |  |  |  |  |
| `write.threads.8` | 2 000 new orders with their 4 lines, each order in its transaction, from 8 threads | 444 | 542 | 348 | 1.3× | 1.6× |
| `write.threads.32` | 2 000 new orders with their 4 lines, each order in its transaction, from 32 threads | 382 | 438 | 302 | 1.3× | 1.5× |

### What they say

- **Many rows in one call are where λORM is fastest**: 1 000 orders in 19 ms with the client and 23 with JPA, 0.6 and 0.7 times the time of Hibernate. With its batch they are closer: 0.8 and 0.9.
  With their lines, 0.7 and 0.8 times, and about the same with the batch.
- **Reading and deleting 1 000 orders takes half the time**, with the client and with JPA: one request reads them and another one deletes them all.
- **Changing 1 000 orders is as fast as inserting them with the client**, that sends them together with `bulkMerge`: 0.3 and 0.7 times the time of Hibernate.
- **JPA is slower than Hibernate in two cases**: `write.update.1k` (1.7×, and 2.1× with the batch), whose cause is not known, and `write.merge.1k` (2.5×), because `merge` reads the entities one by
  one. Hibernate reads them one by one too, but each read of λORM goes through the gateway.
- **One by one** the client takes about the same as Hibernate, except with the lines (1.4×). JPA takes from 1.0 to 1.9 times as long.
- **From several threads Hibernate is faster**: 1.3 times the client, and 1.5 and 1.6 JPA.
- **`getReference` of the provider does not read the entity any more**: 1 000 orders of 1 000 customers are one request, and they were 1 004.

### With a network

The program at 1 ms from the gateway or from the database (`--latency 1`), and the gateway next to the database.

| Case | Client: without | with 1 ms | JPA: without | with 1 ms | Hibernate: without | with 1 ms |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `write.insert` | 141 | 362 | 172 | 383 | 164 | 565 |
| `write.insert.tree` | 280 | 429 | 388 | 500 | 203 | 1 500 |
| `write.insert.1k` | 18.9 | 20.7 | 22.9 | 23.4 | 31.6 | 1 141 |
| `write.insert.1k.batch` | 18.9 | 20.5 | 22.4 | 25.1 | 23.9 | 44.6 |

- **Each trip counts**: `write.insert.1k` is one request with the client and with JPA, and takes the same as without a network. Hibernate without a batch sends 1 000 statements, and takes more than a
  second.
- **Hibernate needs its batch**: with it, the same takes 45 ms, still the double.
- **An order with its lines** is one request with λORM, and 5 statements and a commit with Hibernate: 429 and 500 ms against 1 500.

### Trips, CPU and memory

Of one execution. `Trips` are the requests to the gateway. `Statements` are the ones that Hibernate prepares: with a batch, each one is sent once for 50 rows, and the commits are not counted.
**The CPU adds the one of the program, the gateway and the database.** `MB` is the highest memory of the program.

| Case | client: trips | JPA: trips | Hibernate: statements | client: CPU (ms) | JPA: CPU (ms) | Hibernate: CPU (ms) | client: MB | JPA: MB | Hibernate: MB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `write.insert` | 200 | 200 | 200 | 95.5 | 120 | 53.4 | 134 | 176 | 219 |
| `write.insert.tree` | 200 | 200 | 1000 | 116 | 179 | 63.1 | 130 | 186 | 212 |
| `write.update` | 400 | 400 | 400 | 83.1 | 124 | 104 | 134 | 165 | 226 |
| `write.insert.1k` | 1 | 1 | 1000 | 11.8 | 14.6 | 18.4 | 144 | 234 | 236 |
| `write.tree.1k` | 1 | 1 | 5000 | 66.1 | 116 | 74.7 | 243 | 370 | 231 |
| `write.update.1k` | 2 | 2 | 1001 | 13.9 | 49.0 | 21.8 | 160 | 257 | 227 |
| `write.merge.1k` | 1 | 1004 | 2000 | 11.8 | 146 | 37.6 | 157 | 200 | 216 |
| `write.delete.1k` | 2 | 2 | 1001 | 5.5 | 5.9 | 18.4 | 124 | 215 | 231 |
| `write.insert.1k.batch` | 1 | 1 | 1 | 12.1 | 14.6 | 6.6 | 143 | 216 | 224 |
| `write.tree.1k.batch` | 1 | 1 | 2 | 66.3 | 116 | 45.0 | 234 | 385 | 237 |
| `write.update.1k.batch` | 2 | 2 | 2 | 15.3 | 45.2 | 10.8 | 138 | 260 | 232 |
| `write.merge.1k.batch` | 1 | 1004 | 1001 | 11.0 | 128 | 28.1 | 160 | 196 | 226 |
| `write.delete.1k.batch` | 2 | 2 | 2 | 7.7 | 5.8 | 9.6 | 124 | 252 | 232 |
| `write.update.all` | 1 | 1 | 1 | 4.2 | 4.2 | 4.8 | 88.0 | 111 | 210 |
| `write.threads.8` | 2000 | 2000 | 10000 | 947 | 1 359 | 256 | 134 | 252 | 225 |
| `write.threads.32` | 2000 | 2000 | 10000 | 980 | 1 541 | 390 | 158 | 206 | 232 |

### The error that this test found

In its first complete run with these changes, `write.threads.32` failed with JPA: `failed to spawn thread: Resource temporarily unavailable`. λORM made a thread for the `timeout` of each script, that
lived until the end of that time, and each commit of JPA is a script. The error was there before these changes. It is corrected in the branch: now one thread watches all of them. The highest
memory of the gateway in the whole test went from 1.8 GB to 99 MB.

What is left to do is in [comparison/java](../java/README.md#pending).

## The conditions

The ones of [comparison/java](../java/README.md#the-conditions), with these differences:

- **The data** are the ones of TPC-H with scale factor 0.1: 600 000 lines and 150 000 orders, in a volume of its own
  (`dgw-test-tpch-writes-sf0.1`).
- **The times are with the plan of the query already in the cache.** The first call of a query makes its plan and takes longer: it is part of
  the warm-up (5 executions and 5 seconds at least), that does not count.
- **What is not measured goes straight to the database**, the same for the three: before each execution, the rows that it needs; after
  it, how many rows it left and the sum of their prices, that has to be the expected one.
- **The orders have keys from 100 000 000 on**, and they are deleted before each execution and at the end.
- **The client sends maps**, and JPA and Hibernate, entities. To change 1 000 orders the client uses `bulkMerge`, that sends whole rows.
- **`.batch`** is Hibernate with `jdbc.batch_size = 50`, `order_inserts` and `order_updates`. For the client and JPA it is the same case again:
  the difference between the two says how much the times vary.
- **One run.** Differences under 20 % say nothing.

## Run it

```sh
./start --wait                               # everything, about 10 minutes
./start --only write.insert --latency 1 --wait   # with a network of 1 ms
./start --quick --wait                       # only check the results
```

The options are the ones of [comparison/java](../java/README.md#run-it). The cases are in
[common/queries/writes.json](../../common/queries/writes.json), and the program is the one of [comparison/java](../java/app/src/main/java/app):
`ClientWriter` and `JpaWriter`.
