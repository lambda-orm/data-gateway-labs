# CLI Lab - Northwind, multiple stages

**In this laboratory we will see:**

- How to configure the schema to work with multiple data sources and multiple stages
- How to run, from `dgw`, a query that gets its data from several data sources
- How to see, with `dgw plan`, which data source runs each part of a query
- How to export the data of one stage and import it into another
- How a query gives the same result whether its data is in one data source or in several

## The lab

`dgw` runs on your terminal; the Data Gateway and three databases, MariaDB, PostgreSQL and MongoDB, in docker compose. The gateway serves the schema `lab`:
its `lambdaORM.yaml` and its `.env` are files of this folder mounted in its workspace. `dgw` reaches it on two ports:
the data (the queries, with the API key) and management (the session of `dgw login`, for the commands of a stage).

![the lab](architecture.svg)

## Schema diagram

Two stages of the same domain. In `default`, Northwind is spread over three databases: the catalog in MariaDB,
the customers in PostgreSQL, the orders in MongoDB. In `insights`, all of it is in one database of PostgreSQL,
`insights`, for analysis. The entities say their source in `default`.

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

The `.env` file has the variables of the lab: docker compose takes the ones of the databases and of the gateway, and the gateway takes the connections of the sources from it. `CNN_INSIGHTS` is another database of the same PostgreSQL.

Create file ".env"

```dotenv
MARIADB_DATABASE=test
MARIADB_USER=test
MARIADB_PASSWORD=test
MARIADB_ROOT_PASSWORD=root
POSTGRES_DB=test
POSTGRES_USER=test
POSTGRES_PASSWORD=test
# the sources of lambdaORM.yaml: the gateway reaches each database by the name of its service
CNN_MARIADB={"host":"mariadb","port":3306,"user":"test","password":"test","database":"test"}
CNN_POSTGRES={"host":"postgres","port":5432,"user":"test","password":"test","database":"test"}
CNN_INSIGHTS={"host":"postgres","port":5432,"user":"test","password":"test","database":"insights"}
CNN_MONGODB={"url":"mongodb://mongodb:27017/?replicaSet=rs0","database":"test"}
# the API key of the user lab of the gateway (data-gateway.config.yaml); dgw sends it
LAB_API_KEY=lab-local-api-key
```

### Configure Schema

In the schema we will configure:

- Domain
  - The entities of Northwind
- Infrastructure
  - The mapping `default` (the names of Northwind), and `mongoDb`, which extends it for the orders in MongoDB
  - Four sources: `Catalog` in MariaDB, `Crm` in PostgreSQL, `Ordering` in MongoDB and `Insights`, the database
    `insights` of PostgreSQL
  - Two stages: `default`, which spreads the entities over the first three (`condition`), and `insights`, with all of
    them in `Insights`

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
  - name: mongoDb
    extends: default
    entities:
      - name: Orders
        sequence: SQ_ORDERS
        properties:
          - name: id
            mapping: _id
  sources:
  - name: Catalog
    dialect: MariaDB
    mapping: default
    connection: ${CNN_MARIADB}
  - name: Crm
    dialect: PostgreSQL
    mapping: default
    connection: ${CNN_POSTGRES}
  - name: Ordering
    dialect: MongoDB
    mapping: mongoDb
    connection: ${CNN_MONGODB}
  - name: Insights
    dialect: PostgreSQL
    mapping: default
    connection: ${CNN_INSIGHTS}
  stages:
  - name: default
    sources:
    - name: Catalog
      condition: entity.in(["Categories","Products"])
    - name: Crm
      condition: entity.in(["Address","Customers"])
    - name: Ordering
      condition: entity.in(["Orders","Orders.details"])
  - name: insights
    sources:
    - name: Insights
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

Configure docker compose to create the containers of MariaDB, PostgreSQL, MongoDB and the gateway. The databases publish no port: only the gateway reaches them, in the network of compose (and `docker exec`, to look at them).

Create file "docker-compose.yaml"

```yaml
name: dgw-lab-northwind-multiples-stages
services:
  mariadb:
    container_name: lab-mariadb
    image: mariadb:11
    restart: always
    environment:
      MARIADB_DATABASE: ${MARIADB_DATABASE}
      MARIADB_USER: ${MARIADB_USER}
      MARIADB_PASSWORD: ${MARIADB_PASSWORD}
      MARIADB_ROOT_PASSWORD: ${MARIADB_ROOT_PASSWORD}
    healthcheck:
      test: ["CMD", "healthcheck.sh", "--connect", "--innodb_initialized"]
      interval: 5s
      timeout: 5s
      retries: 30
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
  mongodb:
    container_name: lab-mongodb
    image: mongo:7
    restart: always
    # a replica set of one node: λORM writes in MongoDB in transactions, which a standalone server doesn't have
    command: ["--replSet", "rs0", "--bind_ip_all"]
    healthcheck:
      # the first time, it starts the replica set; healthy when this node is its primary
      test: ["CMD", "mongosh", "--quiet", "--eval", "try { rs.status() } catch (e) { rs.initiate({ _id: 'rs0', members: [{ _id: 0, host: 'mongodb:27017' }] }) }; quit(db.hello().isWritablePrimary ? 0 : 1)"]
      interval: 5s
      timeout: 10s
      retries: 30
  data-gateway:
    container_name: lab-data-gateway
    image: flaviorita/data-gateway:latest
    restart: always
    depends_on:
      mariadb:
        condition: service_healthy
      postgres:
        condition: service_healthy
      mongodb:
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

Create the database `insights` in PostgreSQL:

```sh
docker exec lab-postgres psql -U test -d test -c "CREATE DATABASE insights"
```

### Push

Create the tables and collections of each stage:

```sh
dgw push
```

```sh
dgw push --stage insights
```

### Populate Data

Download the data of Northwind:

```sh
wget https://raw.githubusercontent.com/lambda-orm/data-gateway-labs/main/source/northwind/data.json
```

Import it in the stage `default`: each entity goes to its database.

```sh
dgw import -d @data.json
```

### Populate Insights

Export the data of `default` (from its three databases):

```sh
dgw export > default-export.json
```

and import it in `insights` (one database):

```sh
dgw import -d @default-export.json --stage insights
```

## Queries

The same query, on each stage. On `default`:

```sh
dgw execute "Orders.filter(p => p.customerId == customerId).include(p => [p.customer.map(p => p.name), p.details.include(p => p.product.include(p => p.category.map(p => p.name)).map(p => p.name)).map(p => [p.quantity, p.unitPrice])]).sort(p => p.id).page(1,1)" --var customerId=HANAR
```

On `insights`, the same result:

```sh
dgw execute "Orders.filter(p => p.customerId == customerId).include(p => [p.customer.map(p => p.name), p.details.include(p => p.product.include(p => p.category.map(p => p.name)).map(p => p.name)).map(p => [p.quantity, p.unitPrice])]).sort(p => p.id).page(1,1)" --var customerId=HANAR --stage insights
```

### Plans

On `default`, a sentence for each database: MongoDB, PostgreSQL and MariaDB.

```sh
dgw plan "Orders.filter(p => p.customerId == customerId).include(p => [p.customer.map(p => p.name), p.details.include(p => p.product.include(p => p.category.map(p => p.name)).map(p => p.name)).map(p => [p.quantity, p.unitPrice])]).sort(p => p.id).page(1,1)"
```

On `insights`, all of them on PostgreSQL:

```sh
dgw plan "Orders.filter(p => p.customerId == customerId).include(p => [p.customer.map(p => p.name), p.details.include(p => p.product.include(p => p.category.map(p => p.name)).map(p => p.name)).map(p => [p.quantity, p.unitPrice])]).sort(p => p.id).page(1,1)" --stage insights
```

## End

Drop the tables of each stage:

```sh
dgw drop --confirm default
```

```sh
dgw drop --confirm insights --stage insights
```

Close the session:

```sh
dgw logout
```

Remove the containers:

```sh
docker compose down
```
