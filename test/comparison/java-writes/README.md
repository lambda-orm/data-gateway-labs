# Test: writing with the client of λORM, with its provider of JPA, and with Hibernate

## Goal

The same as [comparison/java](../java/README.md), but it **writes**: the same three variants, the same program and the same CPU
and memory. It has its own database, so that the data of the other tests are only read.

## Results

Runs of 2026-12-28 (`write.update.1k` and `write.merge.1k` were measured again later, after `bulkMerge` changed), of **code that is not published yet**: the branches `feature/java-performance` of data-gateway and lambdaorm-rust.
Times in **milliseconds, the median: less is better**.

| Case | What it does | Client | JPA provider | Hibernate | Client / Hibernate | JPA / Hibernate |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| **One by one** |  |  |  |  |  |  |
| `write.insert` | 200 new orders, each one in its transaction | 186 | 241 | 159 | 1.2× | 1.5× |
| `write.insert.tree` | 200 new orders with their 4 lines, each order in its transaction | 261 | 339 | 198 | 1.3× | 1.7× |
| `write.update` | 200 orders: read one, change its price and save it, each one in its transaction | 208 | 199 | 120 | 1.7× | 1.7× |
| **Many in one transaction** |  |  |  |  |  |  |
| `write.insert.1k` | 1 000 new orders in one transaction | 21.1 | 114 | 36.2 | 0.6× | 3.1× |
| `write.tree.1k` | 1 000 new orders with their 4 000 lines in one transaction | 188 | 358 | 303 | 0.6× | 1.2× |
| `write.update.1k` | read 1 000 orders, change each one and save them in one transaction | 25.5 | 66.0 | 40.2 | 0.6× | 1.6× |
| `write.merge.1k` | save 1 000 orders that come from outside, already changed, in one transaction | 19.5 | 225 | 68.4 | 0.3× | 3.3× |
| `write.delete.1k` | read 1 000 orders and delete them in one transaction | 19.2 | 26.8 | 44.4 | 0.4× | 0.6× |
| `write.insert.1k.batch` | 1 000 new orders in one transaction, and Hibernate with jdbc.batch_size = 50 | 21.0 | 115 | 32.3 | 0.7× | 3.6× |
| `write.tree.1k.batch` | 1 000 new orders with their 4 000 lines in one transaction, and Hibernate with jdbc.batch_size = 50 | 187 | 330 | 225 | 0.8× | 1.5× |
| `write.update.1k.batch` | read 1 000 orders, change each one and save them in one transaction, and Hibernate with jdbc.batch_size = 50 | 25.1 | 90.0 | 26.7 | 0.9× | 3.4× |
| `write.merge.1k.batch` | save 1 000 orders that come from outside, already changed, in one transaction, and Hibernate with jdbc.batch_size = 50 | 20.1 | 220 | 47.6 | 0.4× | 4.6× |
| `write.delete.1k.batch` | read 1 000 orders and delete them in one transaction, and Hibernate with jdbc.batch_size = 50 | 23.0 | 22.5 | 35.8 | 0.6× | 0.6× |
| `write.update.all` | change the price of 10 000 orders with one statement | 45.8 | 44.6 | 49.7 | 0.9× | 0.9× |
| **From several threads** |  |  |  |  |  |  |
| `write.threads.8` | 2 000 new orders with their 4 lines, each order in its transaction, from 8 threads | 676 | 896 | 367 | 1.8× | 2.4× |
| `write.threads.32` | 2 000 new orders with their 4 lines, each order in its transaction, from 32 threads | 406 | 584 | 469 | 0.9× | 1.2× |

### What they say

- **Many new rows in one call are where the client is fastest**: 1 000 orders in 21 ms, 0.6 times the time of Hibernate, and 0.7
  with its batch. With their lines, 0.6 and 0.8 times.
- **Reading and deleting 1 000 orders is faster with λORM**, with the client and with JPA: one request reads them and another one deletes them all.
- **One by one Hibernate is faster**: 1.2 to 1.7 times with the client, 1.5 to 1.7 with JPA. Each order pays its request to the gateway.
- **Changing 1 000 orders is as fast as inserting them with the client**: `bulkMerge` sends them together. It takes 0.3 and 0.6 times as long as
  Hibernate, and 0.4 and 0.9 with its batch. Before, λORM sent one upsert for each row, and the same took more than 500 ms.
- **`getReference` of the provider of JPA reads the entity**: an order with its customer makes one request more, and 1 000 orders of
  1 000 customers make 1 004, of which 1 000 only read customers. Hibernate reads nothing: it gives a proxy.
- **`merge` reads the entities one by one** with JPA, as Hibernate: 1 000 orders are 1 000 reads. With the ones of `getReference`, 2 004.
- **From several threads there is no clear winner**: Hibernate is faster with 8, the client with 32.

### With a network

The program at 1 ms from the gateway or from the database (`--latency 1`), and the gateway next to the database.

| Case | Client: without | with 1 ms | JPA: without | with 1 ms | Hibernate: without | with 1 ms |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `write.insert` | 186 | 382 | 241 | 727 | 159 | 601 |
| `write.insert.tree` | 261 | 476 | 339 | 888 | 198 | 1 558 |
| `write.insert.1k` | 21.1 | 25.6 | 114 | 1 420 | 36.2 | 1 176 |
| `write.insert.1k.batch` | 21.0 | 26.1 | 115 | 1 383 | 32.3 | 56.8 |

- **Each trip counts**: `write.insert.1k` takes 26 ms with the client, that makes one, and more than a second with JPA and with Hibernate without
  a batch, that make 1 000.
- **Hibernate needs its batch**: with it, the same takes 57 ms. JPA with λORM has no option for it: its trips are the ones of `getReference`.
- **An order with its lines** is one request with the client, and 5 statements and a commit with Hibernate: 476 ms against 1 558.

### Trips, CPU and memory

Of one execution. `Trips` are the requests to the gateway. `Statements` are the ones that Hibernate prepares: with a batch, each one is sent
once for 50 rows, and the commits are not counted. **The CPU is only the one of the program.** `MB` is its highest memory.

| Case | client: trips | JPA: trips | Hibernate: statements | client: CPU (ms) | JPA: CPU (ms) | Hibernate: CPU (ms) | client: MB | JPA: MB | Hibernate: MB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `write.insert` | 200 | 400 | 200 | 59.1 | 84.7 | 57.6 | 135 | 164 | 217 |
| `write.insert.tree` | 200 | 400 | 1000 | 59.6 | 127 | 72.8 | 134 | 178 | 210 |
| `write.update` | 400 | 400 | 400 | 36.7 | 75.5 | 69.5 | 134 | 163 | 219 |
| `write.insert.1k` | 1 | 1004 | 1000 | 9.5 | 50.5 | 19.2 | 150 | 207 | 221 |
| `write.tree.1k` | 1 | 1004 | 5000 | 20.5 | 200 | 91.7 | 226 | 339 | 229 |
| `write.update.1k` | 2 | 2 | 1001 | 13.2 | 13.2 | 30.6 | 154 | 259 | 233 |
| `write.merge.1k` | 1 | 2004 | 2000 | 5.0 | 79.4 | 41.0 | 147 | 226 | 229 |
| `write.delete.1k` | 2 | 2 | 1001 | 4.3 | 6.5 | 22.2 | 121 | 229 | 230 |
| `write.insert.1k.batch` | 1 | 1004 | 1 | 4.7 | 45.6 | 8.4 | 142 | 210 | 212 |
| `write.tree.1k.batch` | 1 | 1004 | 2 | 21.4 | 203 | 57.0 | 208 | 370 | 231 |
| `write.update.1k.batch` | 2 | 2 | 2 | 11.2 | 12.6 | 12.1 | 158 | 246 | 238 |
| `write.merge.1k.batch` | 1 | 2004 | 1001 | 4.6 | 71.2 | 28.5 | 132 | 182 | 228 |
| `write.delete.1k.batch` | 2 | 2 | 2 | 5.1 | 7.1 | 15.5 | 122 | 232 | 222 |
| `write.update.all` | 1 | 1 | 1 | 1.3 | 1.5 | 1.9 | 88 | 111 | 214 |
| `write.threads.8` | 2000 | 4000 | 10000 | 210 | 473 | 358 | 132 | 231 | 226 |
| `write.threads.32` | 2000 | 4000 | 10000 | 203 | 919 | 383 | 148 | 249 | 230 |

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
