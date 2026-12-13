# Node Lab - Typed query

**In this laboratory we will see:**

- How to write the queries of a repository as lambdas of TypeScript, typed by the model `dgw build` writes (`QryCountry`, `QryState`): the compiler checks their properties
- How the values of a query go to its data as variables, never into its text
- How to write includes with their own clauses, aggregates with having, and deletes with the query of a repository

## The lab

The Node application connects to the gateway with its client (the data port, with the API key); `dgw` prepares the
schema (management: `build`, `push`, `drop`). The gateway and PostgreSQL run in docker compose.

![the lab](architecture.svg)

## Schema diagram

![schema](schema.svg)

## Pre-requisites

- [Node](https://nodejs.org) 22 or later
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

Create a Node project with the client of the gateway and TypeScript:

```sh
npm init -y
```

```sh
npm install @lambdaorm/data-gateway-client-node
```

```sh
npm install -D typescript @types/node
```

Create file "tsconfig.json"

```json
{
  "compilerOptions": {
    "target": "ES2022",
    "module": "commonjs",
    "rootDir": "./src",
    "outDir": "./build",
    "strict": true,
    "esModuleInterop": true,
    "skipLibCheck": true,
    "types": [
      "node"
    ]
  },
  "include": [
    "src/**/*"
  ]
}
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

In the schema we will configure the entities Countries and States, a source in PostgreSQL and its stage; `paths` says where the code of the domain goes (`src/countries/domain`).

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
name: dgw-lab-node-typed-query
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

`dgw build` generates the code of the schema for Node: `model.ts` (the classes of the entities and their `Queryable`,
to write the queries as lambdas) and a repository by entity, for the client of the gateway. `--out` is the folder where
it writes them.

```sh
dgw build --out src/countries/domain
```

```sh
ls src/countries/domain
```

Output:

```text
model.ts  repositoryCountry.ts  repositoryState.ts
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

The application inserts the countries of `data.json` with their states and builds queries of the repositories
(`query()`) with lambdas typed by `QryCountry` and `QryState`: one with `filter`, `map` and `sort`, read into a type of
the program; one country with its states that start with B (an include with its own `filter` and `sort`); the
countries with more than 30 states (`having` and `count`); and deletes everything. A lambda is sent as its text, so
the names in it that are not of the entity (`letter`, `iso3`, `minimum`) are variables of λORM: their values go in the
data of `execute`, never into the text, and `declare` gives them their type for the compiler. The functions of λORM
(`count`, `desc`) come typed from the client, which writes their text: the gateway runs them. The application prints
the text of λORM of the first query (`normalize()`) and the sentence the gateway runs for it: the value of `letter` is
a parameter of it.

Create file "src/index.ts"

```ts
import { connect, count, desc } from '@lambdaorm/data-gateway-client-node'
import { Country } from './countries/domain/model'
import { CountryRepository } from './countries/domain/repositoryCountry'
import { StateRepository } from './countries/domain/repositoryState'
import fs from 'fs'

// The variables of the queries, declared for the compiler: none of them is in the JavaScript, the lambdas keep their
// names and the gateway takes their values from the data of the query
declare const letter: string
declare const iso3: string
declare const minimum: number

;(async () => {
	const client = await connect('http://localhost:9291/lab', { apiKey: process.env.LAB_API_KEY })
	try {
		const countries = new CountryRepository(client)
		const states = new StateRepository(client)

		// The countries of data.json, with their states
		const data: Country[] = JSON.parse(fs.readFileSync('data.json', 'utf-8'))
		await countries.bulkInsert(data, p => p.states)

		// the countries that start with A, as country and code, sorted: the compiler checks every property (QryCountry)
		const byLetter = countries.query()
			.filter(p => p.name.startsWith(letter))
			.map(p => ({ country: p.name, code: p.iso3 }))
			.sort(p => p.country)
		// its text of λORM and the sentence the gateway runs: the value of letter is a variable of the data, never in the text
		console.log(byLetter.normalize())
		console.log((await byLetter.sentence()).sentence)
		const rows: { country: string, code: string }[] = await byLetter.execute({ letter: 'A' })
		for (const row of rows) console.log(row.code, row.country)

		// a country with its states that start with B: the include has its own filter and sort
		const [argentina]: Country[] = await countries.query()
			.filter(p => p.iso3 == iso3)
			.include(p => p.states.filter(s => s.name.startsWith(letter)).sort(s => s.name))
			.execute({ iso3: 'ARG', letter: 'B' })
		console.log(`${argentina.name}: ${argentina.states.length} states that start with B`)

		// the countries with more than 30 states: count, a function of λORM, in a having and in the map
		const totals: { country: string, states: number }[] = await states.query()
			.having(p => count(p.id) > minimum)
			.map(p => ({ country: p.country.name, states: count(p.id) }))
			.sort(p => desc(p.states))
			.execute({ minimum: 30 })
		for (const total of totals) console.log(total.country, total.states)

		// delete everything: deleteAll deletes the rows of its filter (none: all)
		console.log('states deleted:', await states.query().deleteAll().execute({}))
		console.log('countries deleted:', await countries.query().deleteAll().execute({}))
	} catch (error) {
		console.error(error)
		process.exitCode = 1
	} finally {
		await client.close()
	}
})()
```

## Run

```sh
npx tsc
```

```sh
node build/index.js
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
