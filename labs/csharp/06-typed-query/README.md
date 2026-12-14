# C# Lab - Typed query

**In this laboratory we will see:**

- How to build the queries of a repository with the metamodel of its entity (`QCountry`), checked by the compiler
- How the values of a typed query go to its data as variables, never into its text
- How to write includes with their own clauses, aggregates with having, and deletes with a typed query

## The lab

The application connects to the gateway with the client of .NET (the data port, with the API key); `dgw` prepares the schema (management: `build`, `push`, `drop`). The gateway and PostgreSQL run in docker compose.

![the lab](architecture.svg)

## Schema diagram

![schema](schema.svg)

## Pre-requisites

- [.NET SDK](https://dotnet.microsoft.com/download) 8 or later
- `dgw`, the command line of the Data Gateway (Go 1.22 or later):

```sh
go install github.com/lambda-orm/data-gateway/packages/cli/cmd/dgw@latest
```

`go install` leaves `dgw` in the `bin` folder of Go: add it to the `PATH` if it is not there yet:

```sh
export PATH="$PATH:$(go env GOPATH)/bin"
```

```sh
dgw --version
```

## Create project

Create the folder of the lab and position inside it:

```sh
mkdir lab
cd lab
mkdir orm_state
```

Every file of the next steps is created **inside this folder** (`lab`), and every command runs from it.

Create a console project with the client of the gateway ([LambdaOrm.DataGateway.Client](https://www.nuget.org/packages/LambdaOrm.DataGateway.Client)):

```sh
dotnet new console --force
```

```sh
dotnet add package LambdaOrm.DataGateway.Client
```

## Configure

### Configure the variables

The `.env` file has the variables of the lab: docker compose takes the ones of PostgreSQL and of the gateway, the gateway takes the connection of the source from it, and the application its API key.

Create file ".env"

```dotenv
POSTGRES_DB=test
POSTGRES_USER=test
POSTGRES_PASSWORD=test
# the source of lambdaORM.yaml: the gateway reaches PostgreSQL by the name of its service, postgres
CNN_POSTGRES={"host":"postgres","port":5432,"user":"test","password":"test","database":"test"}
# the API key of the user lab of the gateway (data-gateway.config.yaml); dgw and the application send it
LAB_API_KEY=lab-local-api-key
```

### Configure Schema

In the schema we will configure: the entities Countries and States, a source in PostgreSQL, its mapping and its stage.

Create file "lambdaORM.yaml"

```yaml
domain:
  entities:
    - name: Countries
      primaryKey: ["iso3"]
      uniqueKey: ["name"]
      properties:
        - name: name
          required: true
        - name: iso3
          required: true
          length: 3
      relations:
        - name: states
          type: manyToOne
          composite: true
          from: iso3
          entity: States
          to: countryCode
    - name: States
      primaryKey: ["id"]
      uniqueKey: ["countryCode", "name"]
      properties:
        - name: id
          type: integer
          required: true
        - name: name
          required: true
        - name: countryCode
          required: true
          length: 3
      relations:
        - name: country
          from: countryCode
          entity: Countries
          to: iso3
infrastructure:
  sources:
    - name: default
      dialect: PostgreSQL
      mapping: default
      connection: ${CNN_POSTGRES}
  stages:
    - name: default
      sources:
        - name: default
  paths:
    src: src
    domain: countries/domain
```

### Configure the Data Gateway

The gateway serves the schema `lab` from `/workspace/lab`. The user `lab` (role `lab.default.owner`: every action on the
schema, in every stage) comes in with its API key.

Create file "data-gateway.config.yaml"

```yaml
orm:
  schemas:
    - path: lab
      workspace: /workspace/lab
authorization:
  users:
    # lab.default.owner: the whole schema lab, every stage and every action (push, drop, export, import…)
    lab: { roles: [lab.default.owner], keys: [{ name: lab, value: $LAB_API_KEY }] }
authentication:
  adapter: local
  type: apikey
transports:
  http: { port: 9291 }
  management: { port: 9292 }
```

### Configure docker compose

Configure docker compose to create the containers of PostgreSQL and the gateway. The databases publish no port: only the gateway reaches them, in the network of compose (and `docker exec`, to look at them).

Create file "docker-compose.yaml"

```yaml
name: dgw-lab-csharp-typed-query
services:
  postgres:
    container_name: lab-postgres
    image: postgres:16
    restart: always
    environment:
      POSTGRES_DB: ${POSTGRES_DB}
      POSTGRES_USER: ${POSTGRES_USER}
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD}
    healthcheck:
      test: ["CMD", "pg_isready", "-U", "${POSTGRES_USER}", "-d", "${POSTGRES_DB}"]
      interval: 5s
      timeout: 5s
      retries: 30
  data-gateway:
    container_name: lab-data-gateway
    image: flaviorita/data-gateway:latest
    restart: always
    depends_on:
      postgres:
        condition: service_healthy
    env_file: .env
    volumes:
      - ./data-gateway.config.yaml:/config/data-gateway.config.yaml:ro
      - ./lambdaORM.yaml:/workspace/lab/lambdaORM.yaml
      - ./.env:/workspace/lab/.env:ro
      - ./orm_state:/workspace/lab/orm_state
    ports:
      - 9291:9291
      - 9292:9292
```

## Start

```sh
docker compose up -d
```

### Connect dgw

Load the variables of the `.env` in the shell (dgw takes the API key from `LAB_API_KEY`):

```sh
set -a; . ./.env; set +a
```

Create the profile of the lab and use it:

```sh
dgw profile set lab --url http://localhost:9291/lab --admin-url http://localhost:9292 --api-key-env LAB_API_KEY
```

```sh
dgw profile use lab
```

Log in to management: `push`, `export`, `import` and `drop` run with this session; the queries (`execute`) go to the
data port with the API key.

```sh
dgw login
```

### Build

`dgw build -l csharp` generates the code of the schema for the client of .NET: `Model.cs` (a class by entity, with its relations, in the namespace `Countries.Domain`, the one of `paths.domain`) a repository by entity (`new CountryRepository(client)`, a `Repository<Country>` of the client) and `Metamodel.cs` (the metamodel of each entity, `QCountry` and `QState`: its properties as expressions of their type, its relations as properties), for the typed queries. `--out` is the folder where it writes them. The model is rewritten on each build, and so are the repositories: once you change a repository, build only the model (`-m`).

```sh
dgw build -l csharp --out Countries/Domain
```

```sh
ls Countries/Domain
```

Output:

```text
CountryRepository.cs  Metamodel.cs  Model.cs  StateRepository.cs
```

### Push

```sh
dgw push
```

### Download Data

```sh
wget https://raw.githubusercontent.com/lambda-orm/data-gateway-labs/main/source/countries/data.json
```

### The application

The application inserts the countries of `data.json` with their states, builds typed queries with `QCountry` and `QState` (`countries.Query(p => new QCountry(p))`): one with `Filter`, `Map` and `Sort`, read into a record; one country with its states that start with B (an include with its own `Filter` and `Sort`); the countries with more than 30 states (`Having` and `Fn.Count()`); and deletes everything. Each query prints the text of λORM it writes: its values are variables (`_v1`, `_v2`…) of its data.

Create file "Program.cs"

```csharp
using System.Text.Json;
using Countries.Domain;
using LambdaOrm.DataGateway;
using LambdaOrm.DataGateway.Typed;

// Connect to the schema lab of the gateway, with the API key of the .env
await using var client = await GatewayClient.ConnectAsync("http://localhost:9291/lab",
    new GatewayOptions { ApiKey = Environment.GetEnvironmentVariable("LAB_API_KEY") });

// The countries of data.json, with their states, read into the model that dgw build generated
var data = JsonSerializer.Deserialize<List<Country>>(File.ReadAllText("data.json"), GatewayClient.Json)!;
var countries = new CountryRepository(client);
var states = new StateRepository(client);
await countries.BulkInsertAsync(data, "p => p.states");

// the countries that start with A, as country and code, sorted: the compiler checks every property
var query = countries.Query(p => new QCountry(p))
    .Filter(p => p.Name.StartsWith("A"))
    .Map(p => Projection.Of("country", p.Name).And("code", p.Iso3))
    .Sort(p => p.Name);
Console.WriteLine(query.Text);
Console.WriteLine(string.Join(", ", query.Values.Select(v => $"{v.Key}={v.Value}")));
foreach (var row in await query.ExecuteAsync<List<Row>>()) Console.WriteLine($"{row.Code} {row.Country}");

// a country with its states that start with B: the include has its own clauses
var argentina = await countries.Query(p => new QCountry(p))
    .Filter(p => p.Iso3.Eq("ARG"))
    .Include(p => p.States.Filter(s => s.Name.StartsWith("B")).Sort(s => s.Name))
    .FirstAsync() ?? throw new Exception("no Argentina");
Console.WriteLine($"{argentina.Name}: {argentina.States?.Count ?? 0} states that start with B");

// the countries with more than 30 states: aggregates, a having and a relation in the map
var many = states.Query(s => new QState(s))
    .Having(s => Fn.Count() > 30)
    .Map(s => Projection.Of("country", s.Country.Name).And("states", Fn.Count()))
    .Sort(s => s.Country.Name);
Console.WriteLine(many.Text);
foreach (var total in await many.ExecuteAsync<List<Total>>()) Console.WriteLine($"{total.Country} {total.States}");

// delete everything: DeleteAllAsync of a typed query deletes the rows of its filter (none: all)
Console.WriteLine($"states deleted: {await states.Query(s => new QState(s)).DeleteAllAsync()}");
Console.WriteLine($"countries deleted: {await countries.Query(p => new QCountry(p)).DeleteAllAsync()}");

record Row(string Country, string Code);
record Total(string Country, long States);
```

## Run

```sh
dotnet run
```

## End

Drop the tables:

```sh
dgw drop --confirm default
```

Close the session:

```sh
dgw logout
```

Remove the containers:

```sh
docker compose down
```
