# CLI Lab - Client

**In this laboratory we will see:**

- How the λORM Data Gateway serves a schema as a service: REST, WebSocket and MCP
- How to consume it from `dgw`, as its client: queries, and what λORM knows of a query before running it (its parameters, its model, its constraints, its plan)
- How to consume it from any HTTP client: `curl`

In the labs of λORM this was `lambdaorm-svc`, the service of λORM, and the CLI as its client. Now the service is the
Data Gateway, and its client, `dgw`.

## The lab

`dgw` runs on your terminal; the Data Gateway and PostgreSQL, in docker compose. The gateway serves the schema `lab`:
its `lambdaORM.yaml` and its `.env` are files of this folder mounted in its workspace. `dgw` reaches it on two ports:
the data (the queries, with the API key) and management (the session of `dgw login`, for the commands of a stage).

![the lab](architecture.svg)

## Schema diagram

The domain of Northwind, in PostgreSQL.

![schema](schema.svg)

## Install dgw

`dgw` is the command line of the [λORM Data Gateway](https://github.com/lambda-orm/data-gateway). Install it with Go
(1.22 or later):

```sh
go install github.com/lambda-orm/data-gateway/packages/cli/cmd/dgw@latest
```

`go install` leaves `dgw` in the `bin` folder of Go (`~/go/bin`): add it to the `PATH` if it is not there yet (`dgw:
command not found`):

```sh
export PATH="$PATH:$(go env GOPATH)/bin"
```

Or download the binary of your system from its [releases](https://github.com/lambda-orm/data-gateway/releases) and put
it in a folder of the `PATH`.

Test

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

`orm_state` is where the gateway keeps what λORM knows of the databases. It is created here so that it belongs to your
user: the gateway runs as the user 1000.

## Configure

### Configure the variables

The `.env` file has the variables of the lab: docker compose takes the ones of PostgreSQL and of the gateway, and the gateway takes the connection of the source from it.

Create file ".env"

```dotenv
POSTGRES_DB=northwind
POSTGRES_USER=northwind
POSTGRES_PASSWORD=northwind
# the source of lambdaORM.yaml: the gateway reaches PostgreSQL by the name of its service, postgres
CNN_POSTGRES={"host":"postgres","port":5432,"user":"northwind","password":"northwind","database":"northwind"}
# the API key of the user lab of the gateway (data-gateway.config.yaml); dgw and curl send it
LAB_API_KEY=lab-local-api-key
```

### Configure Schema

In the schema we will configure:

- Domain
  - The entities of Northwind
- Infrastructure
  - The mapping `default`: the names of the tables and the columns of Northwind
  - The source `Northwind`, in PostgreSQL, its connection from the `.env`
  - The stage `default`

Create file "lambdaORM.yaml"

```yaml
domain:
  enums:
  entities:
  - name: Address
    abstract: true
    indexes:
    - name: postalCode
      fields: ["postalCode"]
    - name: region
      fields: ["region", "country"]
    - name: city
      fields: ["city"]
    properties:
    - name: address
    - name: city
    - name: region
    - name: postalCode
      length: 20
    - name: country
  - name: Categories
    primaryKey: ["id"]
    uniqueKey: ["name"]
    properties:
    - name: id
      type: integer
      required: true
      autoIncrement: true
    - name: name
      required: true
  - name: Customers
    extends: Address
    primaryKey: ["id"]
    indexes:
    - name: name
      fields: ["name"]
    properties:
    - name: id
      length: 5
      required: true
    - name: name
      required: true
  - name: Products
    primaryKey: ["id"]
    uniqueKey: ["name", "supplierId"]
    properties:
    - name: id
      type: integer
      required: true
      autoIncrement: true
    - name: name
      required: true
    - name: categoryId
      type: integer
    - name: quantity
    - name: price
      type: decimal
      default: 0
    relations:
    - name: category
      from: categoryId
      entity: Categories
      to: id
      target: products
  - name: Orders
    primaryKey: ["id"]
    indexes:
    - name: orderDate
      fields: ["orderDate"]
    properties:
    - name: id
      type: integer
      required: true
      autoIncrement: true
    - name: customerId
      required: true
      length: 5
    - name: orderDate
      type: dateTime
    relations:
    - name: customer
      from: customerId
      entity: Customers
      to: id
      target: orders
  - name: Orders.details
    primaryKey: ["orderId", "productId"]
    properties:
    - name: orderId
      required: true
      type: integer
    - name: productId
      required: true
      type: integer
    - name: unitPrice
      type: decimal
    - name: quantity
      type: decimal
    relations:
    - name: order
      from: orderId
      entity: Orders
      to: id
      target: details
    - name: product
      from: productId
      entity: Products
      to: id
      target: orderDetails
infrastructure:
  views:
  - name: default
  mappings:
  - name: default
    entities:
    - name: Address
      abstract: true
      properties:
      - name: address
        mapping: Address
      - name: city
        mapping: City
      - name: region
        mapping: Region
      - name: postalCode
        mapping: PostalCode
      - name: country
        mapping: Country
    - name: Categories
      mapping: Categories
      properties:
      - name: id
        mapping: CategoryID
      - name: name
        mapping: CategoryName
    - name: Customers
      extends: Address
      mapping: Customers
      properties:
      - name: id
        mapping: CustomerID
      - name: name
        mapping: CompanyName
    - name: Products
      mapping: Products
      properties:
      - name: id
        mapping: ProductID
      - name: name
        mapping: ProductName
      - name: categoryId
        mapping: CategoryID
      - name: quantity
        mapping: QuantityPerUnit
      - name: price
        mapping: UnitPrice
    - name: Orders
      mapping: Orders
      properties:
      - name: id
        mapping: OrderID
      - name: customerId
        mapping: CustomerID
      - name: orderDate
        mapping: OrderDate
    - name: Orders.details
      mapping: Order Details
      properties:
      - name: orderId
        mapping: OrderID
      - name: productId
        mapping: ProductID
      - name: unitPrice
        mapping: UnitPrice
      - name: quantity
        mapping: Quantity
  sources:
    - name: Northwind
      mapping: default
      dialect: PostgreSQL
      connection: ${CNN_POSTGRES}
  stages:
    - name: default
      sources:
        - name: Northwind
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
name: dgw-lab-client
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

### Create the tables and import the data

```sh
dgw push
```

```sh
wget https://raw.githubusercontent.com/lambda-orm/data-gateway-labs/main/source/northwind/data.json
```

```sh
dgw import -d @data.json
```

### Test the service

A query by REST, with `curl`: the API key in its header, the query, its data and its options in the body.

```sh
curl -s -X POST http://localhost:9291/lab/execute -H "Content-Type: application/json" -H "x-api-key: $LAB_API_KEY" -d '{"query": "Orders.filter(p => p.customerId == customerId).include(p => [p.details.include(p => p.product.map(p => p.name)).map(p => { subTotal: p.quantity * p.unitPrice }), p.customer.map(p => p.name)]).sort(p => p.orderDate).page(1,1)", "data": {"customerId": "CENTC"}, "options": {}}'; echo
```

The documentation of the REST API, from the gateway itself (OpenAPI; open http://localhost:9291/doc in a browser to
try it):

```sh
curl -s http://localhost:9291/openapi.json | head -c 300; echo
```

## dgw as client

### Queries

Some fields of the first product:

```sh
dgw execute "Products.first(p => ({ category: p.category.name, name: p.name, quantity: p.quantity }))"
```

The details of the orders of 1997 with a unit price over 10, with their category and product, sorted:

```sh
dgw execute "Orders.details.filter(p => between(p.order.orderDate, from, to) && p.unitPrice > minValue).map(p => ({ category: p.product.category.name, product: p.product.name, unitPrice: p.unitPrice, quantity: p.quantity })).sort(p => [p.category, p.product]).page(1,2)" --var minValue=10 --var from=1997-01-01 --var to=1997-12-31
```

The largest price by category, for those over 100:

```sh
dgw execute "Products.having(p => max(p.price) > 100).map(p => ({ category: p.category.name, largestPrice: max(p.price) })).sort(p => desc(p.largestPrice))" -o table
```

The distinct quantities by category:

```sh
dgw execute "Products.distinct(p => ({ quantity: p.quantity, category: p.category.name })).sort(p => p.category).page(1,3)" -o table
```

An order with its customer, and its details with their product and its category:

```sh
dgw execute "Orders.filter(p => p.id == id).include(p => [p.customer.map(p => p.name), p.details.include(p => p.product.include(p => p.category.map(p => p.name)).map(p => p.name)).map(p => [p.quantity, p.unitPrice])])" --var id=1
```

### What λORM knows of a query

Before running a query, λORM knows its parameters (the variables it needs, and their types):

```sh
dgw parameters "Orders.filter(p => p.id == id).include(p => [p.customer.map(p => p.name), p.details.include(p => p.product.include(p => p.category.map(p => p.name)).map(p => p.name)).map(p => [p.quantity, p.unitPrice])])"
```

the model of its result (the fields of each row):

```sh
dgw model "Orders.filter(p => p.id == id).include(p => [p.customer.map(p => p.name), p.details.include(p => p.product.include(p => p.category.map(p => p.name)).map(p => p.name)).map(p => [p.quantity, p.unitPrice])])"
```

the constraints a write checks (the required fields, the keys of each entity):

```sh
dgw constraints "Orders.bulkInsert().include(p => p.details)"
```

and its plan (the sentences it runs):

```sh
dgw plan "Orders.filter(p => p.id == id).include(p => [p.customer.map(p => p.name), p.details.include(p => p.product.include(p => p.category.map(p => p.name)).map(p => p.name)).map(p => [p.quantity, p.unitPrice])])"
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
