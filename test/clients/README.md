# Tests: clients

The same [76 cases](../CASES.md#the-76-cases-of-dialects-and-clients) with each client of the gateway, one test for
each.

**Purpose:** to know if every client gives the same result. The engine (PostgreSQL 17), the data and the cases are
always the same: the only thing that changes is the client. Each test uses the **published** package, in a container
with its language. The program of the client only writes what it receives: the report compares it, so no client checks
itself.

## The tests

The link of each test opens its `start`, and its command runs it: a page of Markdown cannot run a script by itself. The
commands are relative to this folder.

| Test | Client | Version | What it checks | Run it | Takes |
|---|---|---|---|---|--:|
| [dgw](dgw/README.md) | the command line | dgw 0.7.0 | the reference: the tests of the engines use it, so what fails only with another client is of that client | [▶ start](dgw/start) `./dgw/start` | 20 s |
| [node](node/README.md) | Node | `@lambdaorm/data-gateway-client-node` 0.12.0 (Node 22) | the client of Node | [▶ start](node/start) `./node/start` | 30 s |
| [go](go/README.md) | Go | `client-go` v0.12.0 (Go 1.25) | the client of Go | [▶ start](go/start) `./go/start` | 20 s |
| [python](python/README.md) | Python | `lambdaorm-data-gateway-client` 0.4.0 (Python 3.12) | the client of Python | [▶ start](python/start) `./python/start` | 30 s |
| [rust](rust/README.md) | Rust | `lambdaorm-data-gateway-client` 0.9.0 | the client of Rust | [▶ start](rust/start) `./rust/start` | 30 s |
| [csharp](csharp/README.md) | C# | `LambdaOrm.DataGateway.Client` 0.9.0 (.NET 8) | the client of .NET | [▶ start](csharp/start) `./csharp/start` | 20 s |
| [java](java/README.md) | Java | `data-gateway-client` 0.9.0 (Java 21) | the client of Java, with the text of λORM | [▶ start](java/start) `./java/start` | 30 s |
| [java-jpa](java-jpa/README.md) | Java with JPA | `data-gateway-jpa-3.2` 0.2.2 (Java 21) | the provider of JPA: the same cases asked with entities and JPQL | [▶ start](java-jpa/start) `./java-jpa/start` | 20 s |
| [kotlin](kotlin/README.md) | Kotlin | `data-gateway-client` 0.9.0 (Kotlin 2.1, Java 21) | the client of Java, used from Kotlin | [▶ start](kotlin/start) `./kotlin/start` | 30 s |

`Takes` is the last run with the images already built.

## Run them

```sh
./node/start --wait                    # one client
./java-jpa/start --only error --wait   # only some cases
../all clients                         # all of them, one after the other, with a summary: about 5 minutes
```

`start` runs in the background, prints the folder of the results, and removes the containers at the end. `--wait` waits
and exits with the result, `--only <text>` runs only some cases, `--image <image>` chooses the gateway and `./node/stop`
stops it. The README of each test has all its options.

Requirements: Docker with Compose, `bash` and `flock` (Linux). Nothing else is installed.

## Results by client

- **9.38.5** is the published image. **9.38.6 fixed** is a local build with the corrections of the errors that these
  tests found, and not `flaviorita/data-gateway:9.38.6`: these tests have not run on that image. The versions of the
  clients are the same in both.

| Client | ok, 9.38.5 | Failures, 9.38.5 | ok, 9.38.6 fixed | Failures, 9.38.6 fixed | Unsupported |
|---|--:|--:|--:|--:|--:|
| the command line | 75 | 1 | 76 | 0 | 0 |
| Node | 75 | 1 | 76 | 0 | 0 |
| Go | 75 | 1 | 76 | 0 | 0 |
| Python | 75 | 1 | 76 | 0 | 0 |
| Rust | 75 | 1 | 76 | 0 | 0 |
| C# | 75 | 1 | 76 | 0 | 0 |
| Java | 75 | 1 | 76 | 0 | 0 |
| Java with JPA | 67 | 5 | 67 | 5 | 4 |
| Kotlin | 75 | 1 | 76 | 0 | 0 |

- The failure of 9.38.5 that the other eight share is [`type.date.max`](../CASES.md#typedatemax) (E6), an error of the
  gateway and not of the clients.
- **The five failures of JPA** are of its provider (E22): it does not write a column that is mapped both as a field and
  as a read-only relation. An insert fails, and **an update is lost without an error**. They need a new version of the
  provider.
- The detail is in [docs/TEST_ERRORS.md](../../docs/TEST_ERRORS.md) (in Spanish).

## Java or Java with JPA

| | [java](java/README.md) | [java-jpa](java-jpa/README.md) |
|---|---|---|
| How it asks | the text of λORM | entities, JPQL, `persist` and `merge` |
| Relations | `include` | `JOIN FETCH`, or an entity graph |
| Several writes together | a script | a transaction |
| Read by batches (`stream`) | yes | no |
| `include` with a filter | yes | no |
| Needs in the gateway | – | `scripts` and `transactions` enabled |

The cost in time of JPA is measured in [performance](../performance/README.md).

## Times

Median in milliseconds with the gateway 9.38.5, measured inside the program. In `dgw` they include the start of its
process.

| Client | One row by its key | 1 500 rows | 60 000 rows by `stream` | Insert 1 row | Insert 10 000 rows |
|---|--:|--:|--:|--:|--:|
| the command line | 4.1 | 15 | 427 | 7.1 | 150 |
| Node | 2.0 | 6.1 | 195 | 2.7 | 124 |
| Go | 0.5 | 9.6 | 305 | 2.5 | 95 |
| Python | 1.2 | 8.1 | 367 | 3.1 | 133 |
| Rust | 0.6 | 7.0 | 207 | 3.3 | 159 |
| C# | 1.3 | 11 | 375 | 1.9 | 94 |
| Java | 2.2 | 12 | 330 | 3.8 | 156 |
| Java with JPA | 4.5 | 38 | – | 14 | 285 |
| Kotlin | 3.5 | 14 | 301 | 4.2 | 176 |

They are few executions of small queries, without a limit of CPU: to compare languages, use
[performance](../performance/README.md).

## Good to know

- **Only REST** is tested. The protocol of the clients (transports, roles, JWT) has its own suite in the repository of
  the gateway, `packages/conformance`.
- **Another version of a client:** `CLIENT_VERSION` in its `app/Dockerfile`. The one of `dgw` is in
  [common/tools/Dockerfile](../common/tools/Dockerfile).
- **A new case** in [common/cases](../common/cases) runs in every client without changes, except in `java-jpa`, that
  needs its translation to JPQL.
