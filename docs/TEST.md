# Tests de la Data Gateway

Estado: **implementado**, las cinco familias y el resumen. Los errores que siguen abiertos están en
[TEST_ERRORS.md](TEST_ERRORS.md). La lista de los tests, cómo lanzarlos y sus comparaciones están en
[test/README.md](../test/README.md) y en el `README.md` de cada familia; aquí está el diseño.

Los laboratorios de `labs/` son tutoriales: enseñan algo paso a paso. Los tests de este documento son otra cosa y van
aparte, en `test/`: **prueban que todo funcione**. Se lanzan con un comando, corren solos y dejan un reporte.

Hay cinco familias. Todas levantan una base de datos y la Data Gateway, y usan `dgw`:

| Familia | Qué varía | Qué queda fijo | Pregunta que responde |
|---|---|---|---|
| **1. Dialectos** | el motor de base de datos | el cliente (`dgw`), los datos y los casos | ¿λORM hace lo mismo en todos los motores? |
| **2. Clientes** | el cliente de la gateway | el motor (PostgreSQL), los datos y los casos | ¿Todos los clientes dan el mismo resultado? |
| **3. Rendimiento** | el lenguaje del cliente | PostgreSQL, los datos y las consultas grandes | ¿Cuánto tarda y cuánto consume cada lenguaje? |
| **4. Concurrencia y escalado** | las llamadas a la vez y las réplicas de la gateway | PostgreSQL y la mezcla de consultas | ¿Cuánto aguanta, y mejora al agregar réplicas? |
| **5. Comparación** | la librería, en cada lenguaje: el cliente de λORM o los ORM (Hibernate, Prisma, TypeORM, SQLAlchemy, EF Core, GORM, Diesel, SeaORM); en Java, también el proveedor de JPA | PostgreSQL, los datos y las consultas | ¿Cuánto cuesta λORM frente a los ORM de cada lenguaje, y cuánto agrega JPA? |

**Todo corre con Docker Compose:** la base, la gateway, `dgw`, los clientes y la carga. En la máquina solo hace falta
Docker.

Los datos (TPC-H) son los mismos en las cinco. Los casos de las familias 1 y 2 también: se escriben una sola vez. Las
familias 3 y 4 tienen los suyos.

## Uso

Cada test es una carpeta con los mismos dos comandos:

```sh
cd test/dialects/postgres
./start          # levanta todo, corre los casos, escribe el reporte y baja los contenedores
./stop           # opcional: lo detiene antes de que termine
```

`start` corre en segundo plano y devuelve la terminal: imprime la carpeta de resultados y cómo seguir el log.

| Opción de `start` | Qué hace | Por defecto |
|---|---|---|
| `--sf <n>` | tamaño de los datos (*scale factor* de TPC-H) | `0.01`; `1` en rendimiento; `0.1` en concurrencia |
| `--wait` | espera al final y sale con el código del resultado (para CI) | no |
| `--keep` | deja los contenedores arriba al terminar, para investigar; `./stop` los baja | no |
| `--only <texto>` | corre solo los casos cuyo id o categoría contiene el texto | todos |
| `--image <imagen>` | la imagen de la gateway a probar | `flaviorita/data-gateway:latest` |

### Cómo funciona: Docker Compose

Cada test tiene un `compose.yaml`. La base y la gateway son servicios que quedan arriba; lo demás son **tres pasos**,
también servicios, que corren uno detrás del otro y terminan:

| Paso | Qué hace | Imagen |
|---|---|---|
| `prepare` | genera los datos si faltan, hace el `push` y carga las tablas | la de herramientas: `dgw`, DuckDB y Python |
| `run` | corre la prueba y escribe los resultados en crudo | herramientas en dialectos; la del lenguaje en clientes y rendimiento; k6 en concurrencia |
| `report` | compara con lo esperado y escribe el reporte | herramientas |

`start` es un script corto, casi todo `docker compose`:

```sh
docker compose up -d --wait database gateway
docker compose run --rm prepare
docker compose run --rm run
docker compose logs gateway > "$RESULTS_DIR/gateway.log"
docker compose run --rm report     # corre siempre, también si un paso falló
docker compose --profile steps down -v
```

Antes que la gateway corre un cuarto servicio, `config`: arma su `lambdaORM.yaml` con el modelo común y lo propio de
`lab.yaml` (dialecto, conexión y tipos).

Los pasos llevan el perfil `steps`, para que un `docker compose up` a mano levante solo la base y la gateway. Lo común
(la gateway, `prepare` y `report`) está en `common/compose.yaml`, y cada test lo toma con `extends`. Los contenedores
comparten la carpeta de resultados y se hablan por la red de compose.

### Qué hace `stop`

1. Detiene el paso en curso.
2. Escribe el reporte con lo que llegó a correr. El estado queda en `STOPPED` y los demás casos, en `not run`.
3. Baja los contenedores y borra los volúmenes de la corrida. Los resultados quedan.

Si `start` ya no está corriendo (se cayó o se reinició la máquina), `stop` limpia igual los contenedores. Si no hay nada
corriendo, lo dice y termina bien.

### Reglas de ejecución

- **Aislamiento:** cada test tiene su proyecto de compose (`dgw-test-<familia>-<nombre>`). Los pasos llegan a la
  gateway por la red de compose; hacia la máquina se publica en un puerto de `127.0.0.1` que elige Docker, útil con
  `--keep`. Así no chocan entre sí ni con los tutoriales, que usan 9291 y 9292.
- **Una corrida por test:** si ya está corriendo, `start` lo dice y no arranca otra.
- **De a uno para medir:** los de dialectos y clientes se pueden correr a la vez, pero entonces sus tiempos no se pueden
  comparar. Los de rendimiento y concurrencia no arrancan si hay otro test corriendo.
- **Un caso que falla no detiene el resto.** Si falla la preparación (el motor no arranca, el `push` falla), termina
  ahí, con el reporte y los errores.
- **Siempre limpia:** termine bien, mal o detenido, baja sus contenedores (salvo con `--keep`). Lo único que
  queda es el volumen con los datos de rendimiento ([familia 3](#los-datos-se-cargan-una-sola-vez)).

Códigos de salida con `--wait`: `0` todo bien, `1` hay casos fallidos, `2` uso incorrecto, `3` falló la preparación,
`4` detenido.

### Varios tests seguidos

`test/all` corre varios, de a uno, y al final escribe un resumen con la última corrida de cada test: una matriz caso × motor
y otra caso × cliente.

```sh
test/all                                     # los dialectos y los clientes
test/all dialects/mysql clients performance  # un test, o familias enteras
test/all --summary                           # solo el resumen de lo que ya corrió
```

Las demás opciones (`--image`, `--sf`, `--only`) pasan al `start` de cada uno.

## Resultados

Cada corrida tiene su carpeta, que no va a git:

```text
results/2026-12-24T18-30-00_sf0.01/
  report.md       el reporte, para leer
  report.json     lo mismo, para comparar corridas
  run.log         todo lo que pasó: pasos, comandos, tiempos
  gateway.log     el log del contenedor de la gateway
  database.log    el log del contenedor de la base
  stats.csv       CPU y memoria de cada contenedor durante la prueba (docker stats)
  errors.log      solo si hubo errores
  raw/            los casos tal como corrieron y todos los resultados
```

**`errors.log` existe solo si hubo errores.** Por cada uno: el caso, la consulta, sus datos, lo esperado, lo recibido,
el error completo de la gateway (con el SQL generado) y el comando para repetirlo a mano.

**`report.md`** tiene:

1. El resultado: `PASSED`, `FAILED`, `STOPPED` o `SETUP FAILED`, y cuántos casos hay en cada estado.
2. El entorno: versiones de la gateway, el cliente y el motor, scale factor, máquina y fecha.
3. La preparación: tiempo de arranque, de `push` y de carga por tabla (filas y filas/s).
4. Los casos: id, categoría, estado, filas y tiempo (mediana y p95).
5. Los que fallaron, con su error resumido.

Las familias 3 y 4 agregan sus propias medidas, descritas en cada una.

| Estado de un caso | Significa |
|---|---|
| `ok` | terminó y el resultado es el esperado |
| `wrong` | terminó, pero el resultado **no** es el esperado |
| `error` | dio un error que no se esperaba |
| `unsupported` | el motor no lo soporta y está declarado; no cuenta como falla |
| `not run` | no llegó a correr |

Si un caso declarado `unsupported` funciona, el reporte lo señala: hay que actualizar la declaración.

## Estructura

```text
test/
  CASES.md            qué es cada caso: su consulta, sus datos y lo que debe responder
  README.md           las familias; cada una tiene el suyo, con la lista de sus tests y sus comparaciones
  all                 corre varios tests y arma el resumen
  common/
    compose.yaml      los servicios comunes: gateway, prepare y report
    start  stop       los scripts que usan todos los tests
    performance.sh  comparison.sh  concurrency.sh   lo que esas familias agregan a start
    haproxy.cfg  k6/  el balanceador y la carga de concurrencia
    tools/            Dockerfile y programas de prepare, run (dialectos) y report, en Python
    model/            el lambdaORM.yaml de TPC-H, común a todos
    cases/            los casos de dialectos y clientes, en JSON
    queries/          las consultas de rendimiento y las de la comparación
  dialects/
    postgres/
      README.md       el objetivo del test, cómo lanzarlo y cómo detenerlo
      start  stop     dos líneas: llaman a los de common/
      compose.yaml    el motor, y los servicios comunes con extends
      lab.yaml        dialecto, conexión, ajustes del mapping y lo que no soporta
    mysql/  mariadb/  sqlserver/  oracle/  mongodb/  …
  clients/
    dgw/  node/  go/  python/  rust/  csharp/  java/  java-jpa/  kotlin/
      README.md
      start  stop
      compose.yaml  lab.yaml
      app/            el programa del cliente y su Dockerfile
  performance/
    node/  go/  python/  rust/  csharp/  java-client/  java-jpa/  kotlin/
      README.md  start  stop  compose.yaml  lab.yaml  app/
    compare           la última corrida de cada lenguaje, lado a lado
  comparison/
    README.md         los resultados entre lenguajes, las condiciones comunes, y los errores y mejoras de los clientes
    java/  node/  python/  csharp/  go/  rust/
      README.md       los resultados por tipo de consulta, cada consulta en λORM y en cada ORM, los errores y las mejoras
      app/            un programa con todas las variantes: el cliente de λORM y los ORM del lenguaje
    java-writes/      el programa de java, pero escribe: con su propia base
    compare           la última corrida completa de cada lenguaje, lado a lado
  concurrency/
    load/  scale/  elastic/  consistency/
      README.md  start  stop  compose.yaml  lab.yaml
```

Agregar un motor es agregar una carpeta con su `README.md`, `start`, `stop`, `compose.yaml` y `lab.yaml`, sin tocar los
casos ni los programas comunes.

### El README de cada test

Cada test tiene su `README.md`, obligatorio y corto. Alcanza para usarlo sin leer este documento:

1. **Objetivo:** qué prueba y contra qué (el motor o el cliente, con su versión).
2. **Requisitos:** Docker y lo propio del test, como la memoria que pide el motor.
3. **Lanzarlo:** `./start`, con sus opciones y un ejemplo.
4. **Detenerlo:** `./stop`, y qué pasa con el reporte y los contenedores.
5. **Resultados:** dónde quedan el reporte, los logs y los errores.
6. **Particularidades:** lo que el motor o el cliente no soporta, y por qué. Si no hay, se omite.

## Los datos: TPC-H

Son 8 tablas: `region`, `nation`, `supplier`, `customer`, `part`, `partsupp`, `orders` y `lineitem`. El modelo parte del
que ya existe en `data-gateway/lab/tpch`, con entidades como `Orders`, `LineItems` y `Customers`.

| Scale factor | `orders` | `lineitem` | Uso |
|---|---|---|---|
| `0.01` | 15 000 | ~60 000 | probar que funciona (por defecto) |
| `0.1` | 150 000 | ~600 000 | primeras medidas |
| `1` | 1 500 000 | ~6 000 000 | rendimiento (familia 3) |

DuckDB los genera en el paso `prepare` (`CALL dbgen`), una vez por scale factor. Con los mismos datos, DuckDB también
calcula **los resultados esperados** de las lecturas: así la referencia es independiente de λORM y de los motores.

### Preparación de cada corrida

1. Levantar el motor y esperar a que esté sano; después, la gateway.
2. `dgw push`: crea las tablas a partir del modelo. **Prueba el DDL del dialecto.**
3. Cargar las 8 tablas en orden de dependencias con `dgw execute '<Entidad>.bulkInsert()'`, por lotes. **Prueba el
   bulk insert con volumen.**
4. Contar las filas de cada tabla y compararlas con las generadas.

La carga pasa siempre por la gateway y nunca por la herramienta nativa del motor (`COPY`, `LOAD DATA`): cargar también
es parte de la prueba.

## Los casos

Un caso es una consulta de λORM con sus datos y lo que se espera:

```json
{
  "id": "tpch.q06",
  "category": "tpch",
  "operation": "execute",
  "query": "LineItems.filter(p => p.shipDate >= from && p.shipDate < to && between(p.discount, 0.05, 0.07) && p.quantity < 24).map(p => ({ revenue: sum(p.extendedPrice * p.discount) }))",
  "data": { "from": "1994-01-01", "to": "1995-01-01" },
  "reference": "select sum(extendedPrice * discount) as revenue from LineItems where shipDate >= date '1994-01-01' and shipDate < date '1995-01-01' and discount between 0.05 and 0.07 and quantity < 24",
  "repeat": 5
}
```

`reference` es el SQL que corre DuckDB para obtener lo esperado, con los nombres del modelo. Las escrituras usan en su
lugar:

| Campo | Qué es |
|---|---|
| `setup` | lo que se escribe antes |
| `expect` | lo que devuelve: `result` (el valor), `rows` (cuántas filas) o `error` (el código) |
| `verify` | lecturas posteriores que confirman lo que quedó escrito, cada una con su `expect` |
| `cleanup` | lo que borra lo que el caso escribió |

Las filas de las escrituras masivas no están en el archivo: `{ "$repeat": 1000, "from": 900000000, "row": {…} }` las
describe y `prepare` las genera. Los clientes reciben los casos con sus datos completos, en `raw/cases.json`.

### Catálogo inicial

| Categoría | Casos |
|---|---|
| **Escritura simple** | `insert`; `insert` con include (un pedido con sus líneas); `update` por clave; `updateAll` con filtro; `delete` con filtro; `upsert` que inserta y que actualiza |
| **Escritura masiva** | `bulkInsert` de 1, 100, 1 000 y 10 000 filas; `bulkInsert` con include; `bulkMerge`; `updateAll` y `delete` de muchas filas |
| **Lectura simple** | por clave; todas las columnas; `map` de algunas; `distinct`; `sort` de varios campos; `page` al principio y al final |
| **Filtros** | comparaciones, `between`, listas, texto (`startsWith`, `includes`), fechas, combinaciones de `&&` y `\|\|` |
| **Relaciones** | filtrar y proyectar por una relación (join) de uno y de varios niveles; `include` a uno, a muchos y anidado |
| **Agregados** | `sum`, `avg`, `min`, `max`, `count`; agrupados; `having`; agrupados por una función de fecha (`year`); sobre un conjunto vacío |
| **Subconsultas** | comparar contra un agregado de otra consulta |
| **TPC-H** | Q1, Q3, Q5 y Q6 para empezar |
| **Streaming** | `dgw stream` de una tabla entera, con lotes de distinto tamaño |
| **Transacciones** | un script que confirma; uno que falla después de escribir y no deja nada |
| **Errores** | clave duplicada, clave foránea inexistente, campo obligatorio ausente, sintaxis inválida: se espera **el mismo código de error** en todos |
| **Tipos y bordes** | nulos, decimales, fechas límite, acentos, emojis, comillas, texto vacío, propiedades con nombre reservado |

### Reglas para que sean repetibles

- **Primero las lecturas, después las escrituras.** Las lecturas se comparan con los datos originales.
- **Las escrituras usan claves propias**, desde 900 000 000: un rango distinto para cada caso, que además borra lo suyo. Así un
  caso no afecta a otro ni siquiera en los motores que no permiten borrar por rango.
- **Al comparar** se normalizan las fechas (`1994-02-01` y `1994-02-01T00:00:00.000Z` son iguales), los decimales llevan
  tolerancia y el orden solo importa si la consulta tiene `sort`.
- **Al medir** hay una ejecución de calentamiento que no cuenta y después `repeat` ejecuciones.

## Familia 1: dialectos

Un test por motor. `dgw` corre todos los casos, y `lab.yaml` declara lo propio de cada uno:

```yaml
name: mysql
dialect: MySQL
connection: { host: database, port: 3306, user: lab, password: lab, database: tpch }
maxSf: 1
batch: 10000                # filas por lote en la carga
dbTypes: { decimal: "decimal(15,2)" }   # por tipo, o por propiedad: Orders.orderKey
unsupported: {}             # id o categoría del caso: motivo
```

Hay ajustes opcionales, para los motores que los necesitan:

| Ajuste | Qué hace |
|---|---|
| `sf` | scale factor por defecto, en vez de `0.01` |
| `push: false` | el motor no tiene DDL: la primera escritura crea lo que falta |
| `settleMs` | cuánto esperar para poder leer lo escrito (CrateDB) |
| `cleanup: false` | no borra lo que escriben los casos: el motor solo borra por clave |
| `timeout` | segundos máximos de cada ejecución; `60` por defecto |

**`unsupported` es solo para dos cosas:** lo que el motor no tiene, y lo que la gateway rechaza con un mensaje claro. Una
respuesta equivocada sin aviso queda como falla.

### Motores

La primera entrega incluye todos los de las etapas A, B y C: 22 motores. Las etapas son el orden en que se hacen.

| Etapa | Motores | Por qué |
|---|---|---|
| **A** | PostgreSQL, MySQL, MariaDB, SQL Server, Oracle, MongoDB | los principales: deben pasar todos los casos |
| **B** | TimescaleDB, Greenplum, CrateDB, H2, libSQL, FerretDB | hablan el protocolo de uno de la etapa A, con diferencias |
| **C** | Redis, Valkey, etcd, CouchDB, Couchbase, Elasticsearch, OpenSearch, Solr, DynamoDB, Cosmos DB | documentos y clave-valor: buena parte de la consulta se resuelve en memoria; `0.01` como máximo, y `0.001` por defecto en los más lentos |

Quedan fuera Cassandra, ScyllaDB, Firebird y Virtuoso: necesitan una gateway compilada con las features `cassandra` u
`odbc`, que la imagen publicada no trae. Se agregarán si alguna vez las incluye.

También quedan fuera las series de tiempo (InfluxDB, TDengine, IoTDB, Machbase, GreptimeDB) y la observabilidad (Prometheus,
Loki, Tempo): TPC-H no representa su uso y varias no admiten update o delete. Necesitarían otros datos y otros casos.

Las imágenes y configuraciones de casi todos ya están en `lambdaorm-rust/tools/engines/docker-compose.yaml`.

## Familia 2: clientes

Un test por cliente, siempre sobre PostgreSQL y con la misma preparación, hecha con `dgw`. Después, los casos los
corre el cliente:

| Test | Cliente | Notas |
|---|---|---|
| `dgw` | la línea de comandos | la referencia para los demás |
| `node` | `@lambdaorm/data-gateway-client-node` | |
| `go` | `data-gateway/packages/client-go` | |
| `python` | `lambdaorm-data-gateway-client` (PyPI) | |
| `rust` | `lambdaorm-data-gateway-client` (crates.io) | |
| `csharp` | `LambdaOrm.DataGateway.Client` | |
| `java` | `io.github.lambda-orm:data-gateway-client` | |
| `java-jpa` | `io.github.lambda-orm:data-gateway-jpa-3.2` | los mismos casos, pedidos con entidades y JPQL |
| `kotlin` | el mismo cliente de Java | prueba su uso desde Kotlin |

### Cómo corre los mismos casos

Cada cliente tiene un programa chico en `app/`, que corre en un contenedor con su lenguaje, sin instalar nada en la
máquina. Todos cumplen el mismo contrato:

- **Recibe** la URL de la gateway, la API key y el archivo de casos.
- **Ejecuta** cada paso con el método del cliente: `execute`, `stream` o `executeScript`.
- **Escribe** en la carpeta de resultados una línea JSON por ejecución:

```json
{"id":"tpch.q06","step":"run","run":1,"ms":12.4,"rows":1,"result":[{"revenue":1193053.2253}],"error":null}
```

El programa **no decide si está bien**: eso lo hace el paso `report`, igual para todos. Así ningún cliente se valida a sí mismo.

El tiempo se mide dentro del programa, sin el arranque del lenguaje. El de `dgw` sí incluye el de su proceso, uno por
caso: sirve como referencia de resultados, no de velocidad.

### Qué no repite

La suite `data-gateway/packages/conformance` ya prueba el protocolo de los clientes: transportes, roles y JWT. Estos
tests prueban lo que ella no cubre: el paquete **publicado**, contra una **imagen** de la gateway, con volumen y
midiendo tiempos. Empiezan solo por REST; WebSocket sería una opción posterior (`--transport ws`).

### Java: el cliente y JPA

JPA no ejecuta el texto de λORM. Su programa tiene la traducción de cada caso: JPQL para las consultas
(`app/src/main/resources/queries.json`), y `persist`, `merge` o una transacción para las escrituras. Los datos y lo
esperado son los mismos. Un caso sin traducción da error, así uno nuevo no pasa inadvertido.

- Lo que JPA no puede expresar figura como `unsupported`: leer por lotes (`stream`) y un `include` con filtro.
- El proveedor necesita `transactions: { enabled: true }` en la gateway, para que un `flush` escriba.

## Familia 3: rendimiento por lenguaje

Un test por lenguaje, siempre sobre PostgreSQL y con una sola réplica de la gateway. Todos piden las mismas **consultas
grandes**, de a una, para ver cómo responde cada lenguaje.

Java tiene dos:

| Test | Qué usa |
|---|---|
| `node`, `go`, `python`, `rust`, `csharp`, `kotlin` | el cliente de cada lenguaje |
| `java-client` | el cliente normal, `data-gateway-client` |
| `java-jpa` | el proveedor de JPA de la gateway, `data-gateway-jpa-3.2` |

`dgw` prepara los datos, pero no tiene un test propio: no es un lenguaje y su tiempo incluye el arranque del proceso.

### Las consultas

| Consulta | Qué trae | Tamaños | Qué mide |
|---|---|---|---|
| `flat` | `LineItems`, 16 columnas, sin relaciones | 10 000, 100 000 y 1 000 000 de filas | leer y convertir muchas filas |
| `narrow` | `LineItems`, 3 columnas | 100 000 y 1 000 000 | cuánto pesa el ancho de la fila |
| `nested` | `Orders` con su cliente y sus líneas | 10 000 y 100 000 pedidos | armar objetos anidados |
| `include.chain` | `LineItems` con su pedido, cliente, pieza y proveedor, hasta la región | 10 000 líneas, 90 000 objetos | relaciones hacia arriba, con objetos que se repiten |
| `include.tree` | `Customers` con pedidos, líneas, piezas y proveedores | 130 000 y 1 300 000 objetos | armar un árbol de 4 niveles |
| `include.brief` | el mismo árbol, con 10 columnas | 130 000 objetos | cuánto se ahorra al pedir solo lo que se usa |
| `include.filtered` | `Customers` con un filtro en cada nivel | 10 000 clientes | filtrar dentro de las relaciones |
| `include.grouped.*` | totales dentro de una relación: en el segundo y el tercer nivel, por un campo de otra relación, y de todos los clientes | de 5 a 10 000 filas | agrupar dentro de las relaciones |
| `aggregate` | Q1: recorre casi toda `lineitem` y devuelve 4 filas | — | control: trabaja la base, así que debería dar casi igual en todos |

Cada una se corre de dos formas: con `execute`, que trae todo junto, y con `stream`, por lotes. Los tamaños mayores van
solo con `stream`, porque con `execute` la respuesta entera queda en memoria.

### Qué se mide

- Tiempo total y tiempo hasta la primera fila (mediana, p95, mínimo y máximo).
- Filas por segundo y MB por segundo.
- Memoria máxima y CPU del **programa**, y aparte las de la gateway y de la base.

El reporte dice también dónde se fue el tiempo: si la gateway o la base están al límite, lo que se mide no es el lenguaje.

### Para que la comparación sea justa

- **Mismos recursos:** cada programa corre en un contenedor con la misma CPU y memoria. También son fijas las de la
  gateway y las de la base.
- **Mismo trabajo:** todos convierten cada fila a un tipo propio del lenguaje (una clase, un `struct`, un `dataclass`), no
  solo a JSON genérico. En Java es además lo que hace comparables al cliente y a JPA.
- **Mismo resultado:** cada programa informa la cantidad de filas y una suma de control. Si no coinciden, la medida es
  `wrong` y su tiempo no cuenta.
- **Calentamiento** antes de medir, importante en Java, Kotlin, C# y Node, y después 5 ejecuciones.

### Java: el cliente y JPA

Los dos piden lo mismo por caminos distintos: el cliente manda la consulta de λORM y JPA, su equivalente en JPQL
(`nested`, `include.chain` e `include.tree` son `JOIN FETCH`). La diferencia entre ambos es **el costo de JPA**: traducir la consulta y mantener las
entidades en su contexto de persistencia.

- JPA lee cada consulta en un `EntityManager` nuevo, para que el contexto no acumule entidades entre ejecuciones.
- Lo que JPA no pueda expresar o leer por lotes figura como `unsupported`, no como falla.

`data-gateway/lab/tpch/jpa` ya compara este proveedor con Hibernate. Aquí se lo compara con el cliente normal.

### Los datos se cargan una sola vez

Con scale factor 1 son unos 8,7 millones de filas, y cargarlas en cada corrida tardaría más que la prueba. Como estos
tests solo leen, comparten un volumen de Docker por scale factor. La primera corrida lo carga y lo marca como completo;
las demás lo reutilizan. `./start --fresh` lo vuelve a crear.

### Comparar los lenguajes

`test/performance/compare` toma la última corrida de cada lenguaje y arma una tabla. Solo compara corridas con la misma
máquina, gateway, scale factor y recursos; si algo difiere, lo dice.

## Familia 4: concurrencia y escalado horizontal

Muchas llamadas a la vez contra **una o varias réplicas** de la gateway, detrás de un balanceador:

```text
                      ┌─> gateway 1 ─┐
k6 ──> HAProxy ───────┼─> gateway 2 ─┼──> PostgreSQL
                      └─> gateway N ─┘
```

- **k6** genera la carga por REST, desde un contenedor. `dgw` queda para preparar los datos: abrir un proceso por llamada
  mediría el sistema operativo y no la gateway.
- **HAProxy** reparte entre las réplicas, revisa su salud e informa cuántas llamadas recibió cada una.
- **La gateway** es un solo servicio de compose, sin nombre ni puerto fijos, y se escala con
  `docker compose up -d --scale gateway=N`. HAProxy descubre las réplicas por el DNS de Docker.
  Quien escala es `start`, entre un paso de carga y otro: ningún contenedor necesita acceso a Docker.

### Los tests

| Test | Qué hace | Pasa si |
|---|---|---|
| `load` | una réplica; sube la carga por pasos: 1, 5, 10, 20, 50, 100, 200, 400 llamadas a la vez | informa hasta dónde responde bien; falla si no llega al mínimo de `lab.yaml` |
| `scale` | repite los mismos pasos con 1, 2 y 4 réplicas | todas las réplicas reciben carga y el rendimiento sube, salvo que el límite sea la base |
| `elastic` | con carga constante, agrega réplicas, quita una y mata otra de golpe | agregar y quitar no da errores; al matar una, solo fallan las llamadas que tenía en curso |
| `consistency` | escrituras a la vez sobre los mismos datos, repartidas entre réplicas | no se pierde ni se duplica nada |

Además de las comunes, `start` tiene aquí estas opciones: `--replicas 1,2,4`, `--steps 1,10,50`, `--mix <mezcla>`,
`--seconds <n>` por paso y `--pool <n>`, las conexiones a la base de cada réplica.

**Mezclas de consultas:** `reads` (por clave, páginas, includes y agregados), `writes` (insert con sus líneas, update,
delete) y `mixed`, por defecto, con 80 % de lecturas y 20 % de escrituras.

**Un paso responde bien** si tiene hasta 1 % de errores y un p95 de hasta 2 segundos, los límites que ya usa
`data-gateway/lab/concurrency`. Se pueden cambiar en `lab.yaml`.

**`consistency`** prueba tres cosas:

- Muchos insertan la misma clave: gana uno y los demás reciben `unique`.
- Muchos modifican la misma fila: el valor final corresponde a todas las escrituras confirmadas.
- Muchas transacciones, algunas con error: quedan enteras las confirmadas y nada de las otras.

### Qué informa

- Por paso: llamadas por segundo, p50, p95, p99 y errores por tipo.
- Por réplica: llamadas recibidas, CPU y memoria.
- De la base: CPU y conexiones abiertas.
- En `scale`, la **eficiencia**: el rendimiento con N réplicas dividido por N veces el de una. 100 % es escalado perfecto.
- **Qué fue el límite:** la gateway, el pool, la base o el generador de carga.

### Condiciones para escalar

| Condición | Cómo se resuelve |
|---|---|
| **Conexiones:** cada réplica abre su propio pool | `réplicas × pool` debe quedar por debajo del `max_connections` de PostgreSQL; `start` lo comprueba antes de empezar |
| **CPU:** todo corre en una sola máquina | cada contenedor tiene CPU fija; `start` avisa si la suma supera la de la máquina, porque el resultado no sería válido |
| **Tablas:** el `push` va una sola vez | se hace con una réplica y después se escala |
| **Sesiones de administración** | las cargas usan la API key y no necesitan sesión; `dgw` administra antes de escalar |

Hoy la gateway en Rust (`flaviorita/data-gateway`) tiene límites que afectan al escalado, según su documentación y su
código:

| Límite | Efecto con varias réplicas | En los tests |
|---|---|---|
| Las transacciones interactivas viven en la réplica que las abrió | la llamada siguiente puede caer en otra | se usan scripts, que son una sola llamada |
| Las suscripciones avisan solo las escrituras de su réplica; `cluster.valkey` no está implementado | faltan avisos | quedan fuera hasta que exista |
| `server.maxConcurrent` se lee pero no se aplica, y no hay `rateLimit` | con demasiada carga no rechaza llamadas: se acumulan | `load` lo muestra; cuando se aplique, se agrega un caso |

Consultas, escrituras y scripts son llamadas independientes: cualquier réplica puede atenderlas.

**Qué no prueba:** réplicas en varias máquinas ni escalado automático. Todo corre en una máquina con Docker Compose.

## Lo que ya se comprobó

El 2026-12-24 se probó una parte del diseño con la gateway 9.36.0, PostgreSQL 17 y unas pocas filas:

- Funcionan `push`, `bulkInsert`, `insert` con include, `update`, `updateAll`, `delete`, `upsert`, `bulkMerge`,
  `having`, `distinct`, `include`, la subconsulta, `stream`, la transacción que falla y Q1, Q3, Q5 y Q6.
- Los errores de clave duplicada y clave foránea llegan con código propio (`unique` y `foreign_key`, 409).

También aparecieron límites que el diseño tiene en cuenta:

| Hallazgo | Consecuencia |
|---|---|
| La gateway rechaza cuerpos de más de 14 MiB (`server.requestBodySize`) | la carga va por lotes; 40 000 filas de `Parts` (8 MB) entraron, 100 000 (20 MB) no |
| `bulkInsert` devuelve todas las filas insertadas | el tiempo de carga incluye esa respuesta: no es comparable con un `COPY` |
| En YAML, `{ dbType: numeric(15,2) }` se corta en la coma y el `push` falla | en el modelo va entre comillas. El de `data-gateway/lab/tpch` tiene este error, sin efecto porque nunca hace `push` |
| Una condición dentro de un agregado (`sum(a == b ? 1 : 0)`) da error | Q12 y Q14 quedan fuera hasta encontrar otra forma de escribirlas |
| Un filtro del tipo "tiene alguna línea que…" con `exists` o `some` da error | Q4, Q21 y Q22 quedan fuera por ahora |

La implementación del paso 1 agregó estos, medidos con PostgreSQL 17:

| Hallazgo | Consecuencia |
|---|---|
| Insertar la fecha `9999-12-31` da `internal` (500, `error serializing parameter`), en 9.36.0 y en 9.38.5; con `2262-04-12` funciona | caso `type.date.max`: corregido en la 9.38.7 |
| Una consulta cortada (`p.name == `) da `internal` (500) en 9.36.0; en 9.38.5 ya da `invalid` | caso `error.syntax`: falla con la versión vieja |
| PostgreSQL no crea índices para las claves foráneas: borrar 4 000 `Parts` tardaba 8 s | el modelo los declara; ahora tarda 0,1 s |

Los tipos propios de un motor (`numeric`, `bigint`) no pueden ir en el modelo común: cada `lab.yaml` ajusta los suyos.

Los motores y las otras familias agregaron estos. Los errores que siguen abiertos están en
[TEST_ERRORS.md](TEST_ERRORS.md):

| Hallazgo | Consecuencia |
|---|---|
| Por debajo de scale factor 0.01, `dbgen` repite claves en `partsupp` | `prepare` arma el 0.001 recortando el 0.01: 8 800 filas |
| En los motores de búsqueda y en algunos de documentos, λORM escribe de a un documento | esos tests usan `0.001` |
| `comment` y `size` son palabras reservadas en Oracle | el modelo usa `remark` y `partSize`; la entidad `Notes`, con esos nombres, prueba el caso |
| `docker stats` tarda varios segundos con muchos contenedores | la CPU de cada paso se lee de los cgroups |
| Con 2 CPU por réplica, la base llegaba a su límite con 2 réplicas y `scale` medía la base | 1 CPU por réplica, 12 para la base, y consultas más chicas: 4 réplicas dan 2,3 veces las llamadas de una |
| En una sola máquina, los núcleos no son todos iguales y se reparten entre los contenedores | la eficiencia de `scale` (58 % con 4) es un piso: con una máquina por réplica debería ser mayor |
| Un balanceador puede mandar una llamada por una conexión que la gateway está cerrando | `elastic` saca la réplica de HAProxy antes de detenerla |

## Orden de implementación

1. ✅ **Base:** datos, modelo, imagen de herramientas, `start`, `stop` y reporte, con `dialects/postgres`.
2. ✅ **Etapas A, B y C** de dialectos.
3. ✅ **Clientes.**
4. ✅ **Rendimiento.**
5. ✅ **Concurrencia.**
6. ✅ **Resumen:** `test/all`.

## Decisiones

Tomadas el 2026-12-24:

| # | Tema | Decisión |
|---|---|---|
| 1 | Al terminar | bajar siempre los contenedores, salvo con `--keep` |
| 2 | `start` | en segundo plano, con `--wait` para esperar |
| 3 | Motores de la primera entrega | todos los de las etapas A, B y C |
| 4 | Cassandra, ScyllaDB, Firebird y Virtuoso | fuera, hasta que haya una imagen que los soporte |
| 5 | Datos de rendimiento | scale factor 1, cargado una vez y reutilizado entre corridas |
| 6 | Carga y reparto | k6 y HAProxy |
| 7 | Réplicas por defecto en `scale` | 1, 2 y 4 |
| 8 | Ejecución | todo en Docker Compose |
