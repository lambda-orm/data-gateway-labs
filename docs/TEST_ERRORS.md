# Errores que encontraron los tests

> **Corregidos.** El 2026-12-25, con la gateway 9.38.7 (`flaviorita/data-gateway:9.38.7`, λORM 0.3.1) y los clientes
> nuevos (JPA 0.2.3), los 78 casos pasan en los 22 motores y los 9 clientes, sin fallos. `subquery.average` está
> declarado `unsupported` en los motores en memoria: E1 ya no corta la conexión, responde `invalid`. Lo que sigue es
> el registro de cómo eran, con la 9.38.5.

Escrito el 2026-12-24. Son los errores de la gateway y de λORM que aparecieron al hacer los tests de [TEST.md](TEST.md),
para que los corrija otro agente. Los tests no los esquivan: cada uno deja un caso en `wrong` o `error` hasta que se
corrija.

- **Versión probada:** gateway 9.38.5 (`flaviorita/data-gateway:9.38.5`), que trae λORM 0.2.1, y `dgw` 0.7.0.
- **Antes de corregir, reproducirlo con la última versión de λORM:** la 0.2.2 y la 0.3.0 ya tienen correcciones que esa
  gateway no incluye. E5 está corregido ahí; el resto no figura en `lambdaorm-rust/docs/pending/ERRORS_PENDING.md`.

## Cómo reproducir uno

```sh
cd test/dialects/mysql
./start --image flaviorita/data-gateway:9.38.5 --only type.date.max --wait
```

El detalle queda en `results/<corrida>/errors.log`: la consulta, los datos, el SQL, lo esperado y lo recibido. Con
`--keep` los contenedores quedan arriba, y `errors.log` trae el comando para repetir la consulta con `dgw`.

Al corregirlo, la misma orden termina con código 0. Para probar una gateway sin publicar: `--image <imagen local>`.

## Resumen

Gravedad: **alta**, pierde datos, responde mal sin avisar o corta la conexión; **media**, algo válido da un error;
**baja**, el código del error o la documentación.

"En memoria" son los motores donde λORM filtra y agrega él mismo: Redis, Valkey, etcd, CouchDB, Elasticsearch,
OpenSearch, Solr, DynamoDB, Couchbase y Cosmos DB.

| # | Gravedad | Error | Motores | Caso |
|---|---|---|---|---|
| [E1](#e1) | alta | una subconsulta tira el hilo y corta la conexión | en memoria | [`subquery.average`](../test/CASES.md#subqueryaverage) |
| [E2](#e2) | alta | una relación de dos niveles o más responde mal | MongoDB, FerretDB | [`join.several`](../test/CASES.md#joinseveral), [`aggregate.group.relation`](../test/CASES.md#aggregategrouprelation), [`tpch.q03`](../test/CASES.md#tpchq03), [`tpch.q05`](../test/CASES.md#tpchq05) |
| [E3](#e3) | alta | un `insert` con una clave que existe la pisa sin avisar | en memoria | [`error.unique`](../test/CASES.md#errorunique), [`transaction.rollback.database`](../test/CASES.md#transactionrollbackdatabase) |
| [E4](#e4) | alta | los decimales se truncan al sumarlos | Elasticsearch, OpenSearch | [`bulk.insert.1`](../test/CASES.md#bulkinsert1), `.100`, `.1000`, [`bulk.merge`](../test/CASES.md#bulkmerge) |
| [E5](#e5) | alta | `between` no incluye el límite superior (**corregido en λORM 0.2.2**) | MongoDB, FerretDB, en memoria | [`filter.between`](../test/CASES.md#filterbetween), [`tpch.q06`](../test/CASES.md#tpchq06) |
| [E6](#e6) | alta | la fecha `9999-12-31` da error o se pierde | todos los SQL menos H2 y libSQL | [`type.date.max`](../test/CASES.md#typedatemax) |
| [E7](#e7) | alta | los emojis se pierden | SQL Server | [`type.text.emoji`](../test/CASES.md#typetextemoji) |
| [E8](#e8) | alta | las claves foráneas se declaran pero no se controlan | libSQL | [`error.foreignKey.parent`](../test/CASES.md#errorforeignkeyparent), `.children` |
| [E9](#e9) | media | contar sobre un conjunto vacío no devuelve `0` | MongoDB, FerretDB, en memoria | [`aggregate.empty`](../test/CASES.md#aggregateempty), y [`filter.date.equal`](../test/CASES.md#filterdateequal) con scale factor 0.001 |
| [E10](#e10) | media | un `bulkInsert` grande pasa el máximo de parámetros | MySQL, MariaDB, H2, CrateDB, libSQL | [`bulk.insert.10000`](../test/CASES.md#bulkinsert10000) |
| [E11](#e11) | media | `bulkInsert` con una propiedad de nombre reservado | Oracle | [`type.reservedNames.bulk`](../test/CASES.md#typereservednamesbulk) |
| [E12](#e12) | media | `distinct` de un objeto da error | en memoria | [`read.distinct`](../test/CASES.md#readdistinct) |
| [E13](#e13) | media | `having` con `count(1)` da error | en memoria | [`aggregate.having`](../test/CASES.md#aggregatehaving) |
| [E14](#e14) | media | un script no lee lo que él mismo escribió | en memoria | [`transaction.commit`](../test/CASES.md#transactioncommit) |
| [E15](#e15) | media | `update` por clave incluye la clave en el `SET` | CrateDB | [`write.update.key`](../test/CASES.md#writeupdatekey) |
| [E16](#e16) | media | leer una tabla grande por `stream` da "Response is too large" | libSQL | [`stream.batch.5000`](../test/CASES.md#streambatch5000) |
| [E17](#e17) | media | un texto vacío se guarda como nulo | Solr | [`type.text.empty`](../test/CASES.md#typetextempty) |
| [E18](#e18) | media | escribe de a un documento, y espera cada uno | los de búsqueda y documentos | [`bulk.insert.10000`](../test/CASES.md#bulkinsert10000), y la carga |
| [E19](#e19) | baja | borrar un padre con hijos da `internal` y no `foreign_key` | SQL Server | [`error.foreignKey.children`](../test/CASES.md#errorforeignkeychildren) |
| [E20](#e20) | baja | lo que no está soportado da `internal` (500) y no `invalid` | MongoDB | [`write.upsert.*`](../test/CASES.md#writeupsertinsert) |
| [E21](#e21) | baja | detalles de `dgw` y de la documentación | — | — |
| [E22](#e22) | alta | JPA no escribe una columna mapeada también como relación de solo lectura | proveedor de JPA 0.2.2 | [`write.insert.include`](../test/CASES.md#writeinsertinclude), [`bulk.insert.include`](../test/CASES.md#bulkinsertinclude), [`error.foreignKey.parent`](../test/CASES.md#errorforeignkeyparent), [`type.date`](../test/CASES.md#typedate), [`type.date.max`](../test/CASES.md#typedatemax) |

## La pasada con 9.38.5

El 2026-12-24, con la gateway 9.38.5, los 76 casos en los 22 motores:

| Motor | Scale factor | ok | wrong | error | unsupported |
|---|--:|--:|--:|--:|--:|
| h2 | 0.01 | 75 | 0 | 1 | 0 |
| postgres | 0.01 | 75 | 0 | 1 | 0 |
| timescaledb | 0.01 | 75 | 0 | 1 | 0 |
| greenplum | 0.01 | 73 | 0 | 1 | 2 |
| mariadb | 0.01 | 74 | 1 | 1 | 0 |
| mysql | 0.01 | 74 | 1 | 1 | 0 |
| oracle | 0.01 | 73 | 1 | 1 | 1 |
| sqlserver | 0.01 | 73 | 2 | 1 | 0 |
| cratedb | 0.01 | 69 | 1 | 2 | 4 |
| libsql | 0.01 | 72 | 2 | 2 | 0 |
| mongodb | 0.01 | 63 | 7 | 0 | 6 |
| ferretdb | 0.01 | 61 | 6 | 1 | 8 |
| couchbase | 0.01 | 57 | 6 | 3 | 10 |
| dynamodb | 0.01 | 57 | 6 | 3 | 10 |
| etcd | 0.01 | 57 | 6 | 3 | 10 |
| redis | 0.01 | 57 | 6 | 3 | 10 |
| valkey | 0.01 | 57 | 6 | 3 | 10 |
| cosmosdb | 0.001 | 56 | 7 | 3 | 10 |
| couchdb | 0.001 | 56 | 7 | 3 | 10 |
| solr | 0.001 | 55 | 8 | 3 | 10 |
| elasticsearch | 0.001 | 52 | 10 | 4 | 10 |
| opensearch | 0.001 | 52 | 10 | 4 | 10 |

- **Clientes:** ocho dan el mismo resultado, 75 `ok` y un `error`, que es E6. El noveno, `java-jpa` (agregado el
  2026-12-25), da 67 `ok`, 5 fallos, que son E22, y 4 `unsupported`.
- **Rendimiento:** los ocho lenguajes pasan, con un millón de filas.
- **Concurrencia:** pasan los cuatro tests. Una réplica con 1 CPU responde unas 4 300 llamadas por segundo; cuatro, unas
  10 100.

Para rehacerla: `test/all --image <imagen>`. Tarda alrededor de una hora y deja la matriz caso × motor en
`test/results/`.

## Los errores

### E1

**Una subconsulta tira el hilo y corta la conexión.** El cliente recibe `EOF`, sin respuesta HTTP.

- Consulta: `Customers.filter(p => p.acctBal > Customers.map(c => ({ average: avg(c.acctBal) }))).map(p => p.custKey)`.
- En `gateway.log`: `panicked at lambdaorm-0.2.1/src/sentence/application/completer.rs:186:32: index out of bounds: the
  len is 0 but the index is 0`.
- Esperado: que funcione, o un `invalid` que lo explique, como en MongoDB. Y que un panic dentro de una consulta sea un
  500 con su mensaje, no una conexión cortada.

### E2

**En MongoDB, una relación de dos niveles o más responde mal sin avisar.** El segundo `$lookup` sale al revés:

| | `localField` | `foreignField` |
|---|---|---|
| generado | `c_nationkey` | `c.n_nationkey` |
| correcto | `c.c_nationkey` | `n_nationkey` |

- El filtro por la relación se ignora (15 000 filas en vez de 2 959) y la nación es siempre la misma, `ALGERIA`.
- Se ve con `dgw plan 'Orders.filter(p => p.customer.nation.name == "FRANCE")'`.
- En FerretDB, `tpch.q03` y `tpch.q05` pasan además los 60 segundos. Medirlo de nuevo después de corregir esto.

### E3

**Un `insert` con una clave que ya existe la reemplaza.** Debería dar `unique` (409), como en SQL y en MongoDB.

- Dos `insert` de la misma clave en un script tampoco dan error: queda el segundo.
- Casi todos esos motores permiten la condición: `SET … NX` en Redis y Valkey, `attribute_not_exists` en DynamoDB,
  `op_type=create` en Elasticsearch y OpenSearch, `_version_=-1` en Solr, un `PUT` sin `_rev` en CouchDB, `INSERT` en
  Couchbase, un `POST` sin upsert en Cosmos DB, y una transacción con `create_revision == 0` en etcd.

### E4

**Elasticsearch y OpenSearch truncan los decimales al sumarlos.** Se inserta `10.55` y `sum(p.retailPrice)` responde
`10`. El documento guarda bien el valor; lo que falla es el agregado.

- Causa, comprobada en el mapping del índice: el primer precio de `Parts` es `901`, λORM lo escribe como entero, y el
  motor crea el campo como `long`. Los demás campos decimales, cuyo primer valor tiene decimales, quedaron como `float`.
- `float` tampoco alcanza: tiene 7 dígitos. Corresponde `double` o `scaled_float`.
- Solución: crear el índice con su mapping según los tipos del modelo, en `push` o en la primera escritura.

### E5

**`between` no incluye el límite superior.** `LineItems.filter(p => between(p.discount, 0.05, 0.07))` cuenta 10 984 en
vez de 16 546.

**Ya está corregido en λORM 0.2.2** (commit `680a749`). Falta una gateway con esa versión.

### E6

**La fecha `9999-12-31`**, que se usa como "sin vencimiento", no funciona en casi ningún motor:

| Motor | Qué pasa |
|---|---|
| PostgreSQL, TimescaleDB, Greenplum | el `insert` da `internal` (500): `error serializing parameter 4` |
| SQL Server | el `insert` falla (db 515): λORM manda un nulo |
| MySQL, MariaDB, Oracle | se guarda bien, pero **se lee como nulo**, sin aviso |
| CrateDB | se lee como el texto `9999-12-31 00:00:00.000+00`, y no como las demás fechas |

- En PostgreSQL funciona `2262-04-12`, y en MySQL, `2300-01-01`. Todo apunta a una conversión por nanosegundos en 64
  bits, cuyo máximo es 2262-04-11.

### E7

**SQL Server pierde los emojis**: `push` crea los textos como `varchar`, y no como `nvarchar`. Se guarda `??`. Vale para
cualquier letra fuera de la página de códigos de la base.

### E8

**libSQL no controla las claves foráneas**, aunque `push` las crea: acepta un pedido de un cliente que no existe, y
borrar un pedido con líneas deja las líneas huérfanas. En SQLite hay que activarlas en cada conexión: `PRAGMA
foreign_keys = ON`.

### E9

**`count` sobre un conjunto vacío no devuelve ninguna fila.** `Orders.filter(p => p.orderKey == 0).map(p => ({ count:
count(1) }))` responde `[]`; en SQL, `[{"count": 0}]`. Sin agrupar por nada, un agregado siempre tiene una fila.

- En Elasticsearch y OpenSearch falla con ese filtro por clave, pero no con uno por fecha (`filter.date.equal`): son dos
  caminos distintos.
- En MongoDB, un `$group` con `_id: null` sobre cero documentos no devuelve nada: hay que completar la fila.

### E10

**`bulkInsert` no se divide cuando pasa el máximo de parámetros del motor.** En PostgreSQL y SQL Server sí
(`MAX_PARAMETERS` en `postgres.rs`, `pgtext.rs` y `sqlserver.rs`).

| Motor | Máximo | Error |
|---|---|---|
| MySQL, MariaDB | 65 535 | `Prepared statement contains too many placeholders` |
| H2 | 32 767 | `Parameter "#1" is not set` |
| CrateDB | 32 767 | `Illegal Capacity: -7` |
| libSQL | 32 766 | `too many SQL variables` |

- H2 y CrateDB usan `pgtext.rs`, cuyo máximo es 65 535: leen esa cantidad como un entero de 16 bits con signo.
- MySQL y libSQL pasan por `expand_placeholders`, que no divide.
- Los tests cargan de a menos filas para evitarlo (`batch` en su `lab.yaml`). Corregido esto, se puede volver a 10 000.

### E11

**Oracle: `bulkInsert` falla si una propiedad se llama como una palabra reservada**, como `comment` o `size`:
`ORA-01745: invalid host/bind variable name`. Usa el nombre como variable (`VALUES(:id,:comment,:size)`). El `insert` de
una fila y las variables de una consulta funcionan.

### E12

**`distinct` de un objeto** da `internal`: `Cannot read properties of [object Object] (reading 'length')`. Consulta:
`Orders.distinct(p => ({ status: p.orderStatus, priority: p.orderPriority }))`.

### E13

**`having` con un agregado** da `internal`: `Cannot read properties of 1 (reading 'length')`. Consulta: `Orders.having(p
=> count(1) > 25).map(p => ({ customer: p.custKey, orders: count(1) }))`. Parece evaluar `count(1)` como el `count` de
una lista, en vez de tomar el agregado ya calculado.

### E14

**Dentro de un script, una lectura no ve lo que el script escribió.** Inserta, modifica y lee la misma fila: la lectura
responde `[]`. Al terminar, la fila queda bien. Las escrituras parecen esperar hasta el final: por eso un script que
falla no deja nada escrito, y eso está bien.

- Si es a propósito, falta decirlo en la documentación, y los tests lo declararían `unsupported`.

### E15

**CrateDB: `Parts.update()` incluye la clave en el `SET`** (`UPDATE part SET p_partkey = $1, …`), y CrateDB lo rechaza:
`Updating a primary key is not supported`. Sacar la clave del `SET` sirve en todos los motores. `updateAll` funciona.

### E16

**libSQL: un `stream` de 60 000 filas da `Response is too large`.** Trae todo en una respuesta, así que el tamaño de
lote no ayuda. Hay que leer por páginas.

### E17

**Solr: un texto vacío no se guarda.** Se inserta `""` y después `p.remark == ""` no encuentra la fila.

### E18

**Las escrituras masivas van de a un documento**, y cada una espera a que el motor la confirme. Filas por segundo de
`LineItems.bulkInsert()`:

| Motor | Filas/s | Por qué |
|---|--:|---|
| Elasticsearch, OpenSearch | **1** | `?refresh=wait_for` en cada `PUT` (`documents.rs:638`): espera el refresco, que es cada segundo |
| Solr | 12 | un `commit` por documento |
| CouchDB | 175 | un `PUT` por documento |
| Cosmos DB (emulador) | 200 | un pedido por documento |
| etcd | 870 | un pedido por clave |
| como referencia: Redis | 19 000 | |

- Esos motores tienen escritura por lotes: `_bulk` con un solo refresco al final, `_bulk_docs` en CouchDB, un `update`
  con muchos documentos en Solr.
- Para poder correr, el test de Elasticsearch y el de OpenSearch hacen que el refresco sea inmediato
  (`max_refresh_listeners: 0`), el de Solr guarda en memoria, y todos usan scale factor 0.001. Aun así, `bulk.insert.10000`
  pasa los 60 segundos en Elasticsearch y OpenSearch.
- También se nota al leer: contar 60 000 filas en Cosmos DB pasa los 120 segundos de `server.timeout`, porque las trae
  todas.

### E19

**SQL Server: borrar un pedido con líneas da `internal` (500)**, y debería ser `foreign_key` (409). El mensaje del motor
es `The DELETE statement conflicted with the REFERENCE constraint` (547), y `data-gateway/src/domain/error.rs` solo
busca `foreign key`. El `insert` sin padre sí da `foreign_key`.

### E20

**MongoDB: `upsert` y `bulkMerge` dan `internal` (500)** con un mensaje claro de que no están soportados. Debería ser
`invalid` (400), como con las subconsultas.

### E21

**Detalles:**

- `dgw version` responde `"dgw": ""`. `dgw --version` sí dice la versión.
- La documentación de los repositorios menciona `Entity.bulkDelete()`, pero la gateway responde `function: bulkDelete
  not found`.
- `data-gateway/lab/tpch` tiene `{ dbType: numeric(15,2) }` sin comillas: en YAML se corta en la coma, y un `push`
  fallaría.

### E22

**El proveedor de JPA no escribe una columna mapeada dos veces: como campo y como relación de solo lectura.** Es un
mapeo habitual, para tener la clave a mano sin leer la relación:

```java
@Column(name = "o_custkey")
public Integer custKey;
@ManyToOne(fetch = FetchType.LAZY)
@JoinColumn(name = "o_custkey", insertable = false, updatable = false)
public Customer customer;
```

- **Al insertar**, `custKey` no viaja: `Cannot be null property custKey in entity Orders`. Si la columna admitiera nulos,
  por lo que dice el código se guardaría un nulo sin aviso (esto no se probó).
- **Al modificar, el cambio se pierde sin aviso**: se lee el pedido 1 (`custKey` 370), se le pone 1 y el `commit` termina
  bien, pero la base sigue con 370. Comprobado con un programa aparte: ningún caso lo cubre.
- Causa, en `data-gateway/packages/client-java/jpa/core`: `EntityModel.java:1031` agrega a `notInserted` y `notUpdated`
  la propiedad de la relación (`custKey`), y `Session.entityOp` la saca de la fila aunque haya un campo que sí la escribe.
- Solución: que una propiedad quede fuera solo si **ninguno** de los campos que la mapean la escribe.
- Sin ese doble mapeo pasan todos esos casos menos `type.date.max`, que ahí falla por E6.

## No son errores, pero conviene saberlos

- **Al recibir `SIGTERM`, la gateway termina las llamadas en curso, pero cierra sus conexiones enseguida.** Si el
  balanceador manda una llamada justo por una de ellas, se pierde: entre 6 y 9 de unas 4 000 por segundo. El test
  `elastic` lo evita sacando antes la réplica de HAProxy. Ayudaría que `/health` pasara a 503 unos segundos antes de
  cerrar.
- **`server.maxConcurrent` se lee, pero no se aplica**: con demasiada carga, las llamadas se acumulan.
- **`exists` o `some` sobre las líneas de un pedido** da error, así que Q4, Q21 y Q22 de TPC-H quedaron fuera. Q12 y Q14
  usan una condición dentro de un agregado, y el `? :` no es parte de la sintaxis, a propósito.
- **JPA tarda entre 2 y 4 veces lo que el cliente de Java** en leer entidades: 100 000 `LineItems` en 2,7 s contra 0,7
  s. Al proyectar 3 columnas casi no hay diferencia (0,20 s contra 0,17 s).
- **`endsWith` no está en PostgreSQL**, y los casos no lo usan.
- **Los `$lookup` de FerretDB son muy lentos**: es del motor.
