# Test: writing with the client of λORM, with its provider of JPA, and with Hibernate

## Goal

The same as [comparison/java](../java/README.md), but it **writes**: the same three variants, the same program and the same CPU
and memory. It has its own database, so that the data of the other tests are only read.

## Results

Runs of 2026-12-31, at night, with the machine free and **everything published**: the gateway 9.52.1, the client 0.12.0 and the provider of JPA 0.5.0.
Times in **milliseconds, the median: less is better**.

| Case | What it does | Client | JPA provider | Hibernate | Client / Hibernate | JPA / Hibernate |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| **One by one** |  |  |  |  |  |  |
| `write.insert` | 200 new orders, each one in its transaction | 133 | 172 | 111 | 1.2× | 1.5× |
| `write.insert.tree` | 200 new orders with their 4 lines, each order in its transaction | 236 | 299 | 156 | 1.5× | 1.9× |
| `write.update` | 200 orders: read one, change its price and save it, each one in its transaction | 150 | 178 | 112 | 1.3× | 1.6× |
| **Many in one transaction** |  |  |  |  |  |  |
| `write.insert.1k` | 1 000 new orders in one transaction | 19.7 | 24.2 | 31.0 | 0.6× | 0.8× |
| `write.tree.1k` | 1 000 new orders with their 4 000 lines in one transaction | 158 | 183 | 230 | 0.7× | 0.8× |
| `write.update.1k` | read 1 000 orders, change each one and save them in one transaction | 20.5 | 52.7 | 30.5 | 0.7× | 1.7× |
| `write.merge.1k` | save 1 000 orders that come from outside, already changed, in one transaction | 20.6 | 132 | 56.4 | 0.4× | 2.3× |
| `write.delete.1k` | read 1 000 orders and delete them in one transaction | 16.7 | 18.4 | 36.6 | 0.5× | 0.5× |
| `write.insert.1k.batch` | 1 000 new orders in one transaction, and Hibernate with jdbc.batch_size = 50 | 19.5 | 24.3 | 21.9 | 0.9× | 1.1× |
| `write.tree.1k.batch` | 1 000 new orders with their 4 000 lines in one transaction, and Hibernate with jdbc.batch_size = 50 | 165 | 186 | 189 | 0.9× | 1.0× |
| `write.update.1k.batch` | read 1 000 orders, change each one and save them in one transaction, and Hibernate with jdbc.batch_size = 50 | 20.8 | 53.2 | 23.9 | 0.9× | 2.2× |
| `write.merge.1k.batch` | save 1 000 orders that come from outside, already changed, in one transaction, and Hibernate with jdbc.batch_size = 50 | 20.2 | 132 | 50.9 | 0.4× | 2.6× |
| `write.delete.1k.batch` | read 1 000 orders and delete them in one transaction, and Hibernate with jdbc.batch_size = 50 | 18.8 | 21.4 | 28.9 | 0.7× | 0.7× |
| `write.update.all` | change the price of 10 000 orders with one statement | 38.8 | 42.6 | 35.4 | 1.1× | 1.2× |
| **From several threads** |  |  |  |  |  |  |
| `write.threads.8` | 2 000 new orders with their 4 lines, each order in its transaction, from 8 threads | 677 | 720 | 324 | 2.1× | 2.2× |
| `write.threads.32` | 2 000 new orders with their 4 lines, each order in its transaction, from 32 threads | 352 | 435 | 503 | 0.7× | 0.9× |

### What they say

- **Many rows in one call are where λORM is fastest**: 1 000 orders in 20 ms with the client and 24 with JPA, 0.6 and 0.8 times the time of Hibernate. With its batch they are closer: 0.9 and 1.1.
  With their lines, 0.7 and 0.8 times, and about the same with the batch.
- **Reading and deleting 1 000 orders takes half the time**, with the client and with JPA: one request reads them and another one deletes them all.
- **Changing 1 000 orders is as fast as inserting them with the client**, that sends them together with `bulkMerge`: 0.4 and 0.7 times the time of Hibernate.
- **JPA is slower than Hibernate in two cases**: `write.update.1k` (1.7×, and 2.2× with the batch), whose cause is not known, and `write.merge.1k` (2.3×), because `merge` reads the entities one by
  one. Hibernate reads them one by one too, but each read of λORM goes through the gateway.
- **One by one Hibernate is faster**: the client takes from 1.2 to 1.5 times as long, and JPA from 1.5 to 1.9.
- **From several threads the times vary too much to say who is faster.** `write.threads.8` was repeated alone three times: from 564 to 644 ms with the client, from 534 to 668 with JPA, and from 332 to 560 with
  Hibernate. In `write.threads.32` Hibernate took 503 ms, and 302 on 2026-12-29.
- **`getReference` of the provider does not read the entity any more**: 1 000 orders of 1 000 customers are one request, and they were 1 004.

### With a network

The program at 1 ms from the gateway or from the database (`--latency 1`), and the gateway next to the database.

| Case | Client: without | with 1 ms | JPA: without | with 1 ms | Hibernate: without | with 1 ms |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `write.insert` | 133 | 366 | 172 | 381 | 111 | 574 |
| `write.insert.tree` | 236 | 431 | 299 | 509 | 156 | 1 509 |
| `write.insert.1k` | 19.7 | 25.6 | 24.2 | 23.6 | 31.0 | 1 142 |
| `write.insert.1k.batch` | 19.5 | 20.4 | 24.3 | 24.9 | 21.9 | 44.9 |

- **Each trip counts**: `write.insert.1k` is one request with the client and with JPA, and takes the same as without a network. Hibernate without a batch sends 1 000 statements, and takes more than a
  second.
- **Hibernate needs its batch**: with it, the same takes 45 ms, still about the double.
- **An order with its lines** is one request with λORM, and 5 statements and a commit with Hibernate: 431 and 509 ms against 1 509.

### Trips, CPU and memory

Of one execution. `Trips` are the requests to the gateway. `Statements` are the ones that Hibernate prepares: with a batch, each one is sent once for 50 rows, and the commits are not counted.
**The CPU adds the one of the program, the gateway and the database.** `MB` is the highest memory of the program.

| Case | client: trips | JPA: trips | Hibernate: statements | client: CPU (ms) | JPA: CPU (ms) | Hibernate: CPU (ms) | client: MB | JPA: MB | Hibernate: MB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `write.insert` | 200 | 200 | 200 | 98.0 | 125 | 42.8 | 133 | 170 | 223 |
| `write.insert.tree` | 200 | 200 | 1000 | 129 | 168 | 61.9 | 135 | 199 | 219 |
| `write.update` | 400 | 400 | 400 | 94.3 | 122 | 44.0 | 133 | 173 | 220 |
| `write.insert.1k` | 1 | 1 | 1000 | 12.2 | 13.8 | 18.7 | 148 | 195 | 212 |
| `write.tree.1k` | 1 | 1 | 5000 | 60.6 | 111 | 68.8 | 322 | 327 | 236 |
| `write.update.1k` | 2 | 2 | 1001 | 14.8 | 44.0 | 24.9 | 151 | 241 | 240 |
| `write.merge.1k` | 1 | 1004 | 2000 | 13.4 | 144 | 31.5 | 152 | 170 | 218 |
| `write.delete.1k` | 2 | 2 | 1001 | 3.9 | 8.0 | 32.0 | 120 | 229 | 233 |
| `write.insert.1k.batch` | 1 | 1 | 1 | 11.0 | 14.4 | 8.9 | 153 | 214 | 223 |
| `write.tree.1k.batch` | 1 | 1 | 2 | 63.8 | 103 | 49.0 | 282 | 471 | 231 |
| `write.update.1k.batch` | 2 | 2 | 2 | 15.7 | 44.2 | 10.2 | 159 | 260 | 243 |
| `write.merge.1k.batch` | 1 | 1004 | 1001 | 13.4 | 136 | 27.2 | 162 | 171 | 230 |
| `write.delete.1k.batch` | 2 | 2 | 2 | 5.2 | 7.5 | 32.1 | 121 | 230 | 234 |
| `write.update.all` | 1 | 1 | 1 | 3.7 | 4.1 | 5.0 | 89.0 | 105 | 213 |
| `write.threads.8` | 2000 | 2000 | 10000 | 1 021 | 1 257 | 246 | 135 | 193 | 246 |
| `write.threads.32` | 2000 | 2000 | 10000 | 996 | 1 447 | 397 | 187 | 247 | 233 |

### The error that this test found

In its first complete run with these changes, `write.threads.32` failed with JPA: `failed to spawn thread: Resource temporarily unavailable`. λORM made a thread for the `timeout` of each script, that
lived until the end of that time, and each commit of JPA is a script. The error was there before these changes. It is corrected since the gateway 9.50.0: now one thread watches all of them. The highest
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
