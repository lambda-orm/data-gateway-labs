# Node Lab - Transaction

**In this laboratory we will see:**

- How to run several writes in one transaction from a Node application: a script of λORM, run by the gateway (`executeScript`)
- How a script that fails leaves nothing written
- How to enable the scripts in the gateway (`scripts.enabled`)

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
# scripts: what the application runs in one transaction (executeScript)
scripts: { enabled: true }
transports:
  http: { port: 9291 }
  management: { port: 9292 }
```

### Configure docker compose

Configure docker compose to create the containers of PostgreSQL and the gateway. The gateway enables the scripts (`scripts: { enabled: true }` in its configuration). The databases publish no port: only the gateway reaches them, in the network of compose (and `docker exec`, to look at them).

Create file "docker-compose.yaml"

```yaml
name: dgw-lab-node-transaction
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

### The application

A Node application can't hold a transaction open on a gateway: it sends the whole transaction, a script of λORM
(`orm.execute` statements), and the gateway runs it in one transaction. The application runs a script that inserts
Argentina and renames it (committed), a script that inserts Brazil and fails (rolled back: Brazil is not there), and
deletes everything.

Create file "src/index.ts"

```ts
import { connect } from '@lambdaorm/data-gateway-client-node'

// A script of λORM: its statements run in the gateway, in one transaction. All of them are written, or none.
const insertAndRename = `
	orm.execute("Countries.insert().include(p => p.states)", country);
	orm.execute("Countries.updateAll(p => ({ name: name })).filter(p => p.iso3 == iso3)", { name: "Argentina!", iso3: country.iso3 });
	orm.execute("Countries.filter(p => p.iso3 == iso3).include(p => p.states)", { iso3: country.iso3 })
`
// a script that fails after it wrote: nothing of it stays
const insertAndFail = `
	orm.execute("Countries.insert()", country);
	throw { status: 422, message: "something went wrong after the insert" }
`

;(async () => {
	const client = await connect('http://localhost:9291/lab', { apiKey: process.env.LAB_API_KEY })
	try {
		const country = { name: 'Argentina', iso3: 'ARG', states: [{ id: 1, name: 'Bs As' }, { id: 2, name: 'Cordoba' }] }
		// the value of a script is the one of its last statement
		const inserted = await client.executeScript(insertAndRename, { country })
		console.log('committed:', JSON.stringify(inserted))
		try {
			await client.executeScript(insertAndFail, { country: { name: 'Brazil', iso3: 'BRA' } })
		} catch (error: any) {
			console.log(`rolled back: ${error.message}`)
		}
		const bra = await client.execute('Countries.filter(p => p.iso3 == "BRA")')
		console.log(`Brazil is there: ${bra.length > 0}`)
		// delete everything, in one script too
		await client.executeScript('orm.execute("States.deleteAll()"); orm.execute("Countries.deleteAll()")')
	} catch (error) {
		console.error(error)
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

Output:

```text
committed: [{"name":"Argentina!","iso3":"ARG","states":[…]}]
rolled back: something went wrong after the insert
Brazil is there: false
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
