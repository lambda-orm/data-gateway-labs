# Mejoras para Java: el cliente y el proveedor de JPA

Actualizado el 2026-12-31. Lo que mostró la comparación de Java con Hibernate, y qué conviene mejorar. Los resultados
completos, las condiciones y las consultas están en [test/comparison/java](../test/comparison/java/README.md).

Versiones medidas: gateway 9.44.0, `data-gateway-client` 0.11.0, `data-gateway-jpa-3.2` 0.4.0, Hibernate 7.4.18.

**Qué es medido y qué no:** los números salen de esa corrida. Las causas marcadas como *hipótesis* no se comprobaron.

## Estado: hecho y publicado

M1 a M6 están hechas en las ramas `feature/java-performance` de `data-gateway` y de `lambdaorm-rust`. Están publicadas
(gateway 9.50.0, cliente 0.12.0 y JPA 0.5.0), y el lab se repitió con ellas el 2026-12-31. De M7 falta WebSocket y `readOnly`. Medir las escrituras mostró M8 a M11: M8, M9 y M11 están hechas, y M10, no.

Mediana en milisegundos; en concurrencia, llamadas por segundo. *Antes* es la corrida publicada (gateway 9.44.0). *Ahora* es el
código de esas ramas, y Hibernate, el de la misma sesión. Las tres variantes dieron las mismas filas y sumas que antes.

| Consulta | Cliente antes | Cliente ahora | JPA antes | JPA ahora | Hibernate |
|---|--:|--:|--:|--:|--:|
| `read.find` (500 llamadas) | 115 | 47,9 | 126 | 42,7 | 10,6 |
| `read.rows.1k` | 8,6 | 4,4 | 15,7 | 4,0 | 4,1 |
| `read.rows.10k` | 79,2 | 30,6 | 131 | 28,4 | 30,4 |
| `read.rows.100k` | 718 | 301 | 1 592 | 340 | 478 |
| `read.columns.100k` | 117 | 39,1 | 143 | 58,0 | 33,3 |
| `read.stream.1m` | 3 671 | 2 302 | 12 886 | 2 091 | 3 322 |
| `include.one` | 76,3 | 35,6 | 129 | 33,5 | 37,5 |
| `include.many` | 386 | 142 | 622 | 125 | 248 |
| `include.lazy` | 20,7 | 9,6 | 49,9 | 10,9 | 18,2 |
| `include.lazy.batch` | 19,6 | 9,0 | 51,1 | 12,1 | 11,5 |
| `deep.chain` | 253 | 105 | 353 | 82,0 | 109 |
| `deep.tree.100` | 72,7 | 36,7 | 118 | 36,4 | 42,7 |
| `deep.tree.1k` | 620 | 285 | 1 337 | 359 | 428 |
| `deep.five` | 264 | 120 | 420 | 112 | 135 |
| `join.detail` | 138 | 89,4 | 140 | 87,9 | 76,6 |
| `concurrent.8` (más es mejor) | 4 212 | 9 442 | 2 066 | 9 269 | 10 134 |
| `concurrent.32` (más es mejor) | 3 598 | 11 061 | 1 796 | 10 987 | 8 476 |
| `concurrent.128` (más es mejor) | 3 547 | 10 894 | 1 854 | 9 904 | 8 101 |

**Los includes ya igualan o superan a Hibernate.** La ventaja es clara (más del 20 %) en `include.many`, `include.lazy` y, con el cliente, en
`deep.tree.1k` e `include.lazy.batch`; con JPA, también en `deep.chain`. En los demás es menor. Lo que sigue por detrás:

- **`read.find`**: cada lectura pasa por el gateway además de la base. Bajó a menos de la mitad, pero no puede igualar a quien habla
  directo con la base. Una consulta que trae las 500 filas paga el pedido una vez.
- **`read.columns.100k` con JPA** (1,7 veces) y los `join.*` (de 1,0 a 1,2 veces).

Una diferencia de menos del 20 % no dice nada: en esas filas, son iguales.

En la lectura con un solo hilo (`concurrent.1`), Hibernate sigue haciendo el doble de llamadas: 3 175 contra 1 600.

### Qué se hizo

| # | Qué cambió |
|---|---|
| M1 | `getResultStream` lee por lotes de 1 000. La memoria pasó de 3,2 GB a 1,6 GB: no llega al objetivo de 1 GB |
| M2 | la causa: λORM no pone en la fila una lista vacía, y el proveedor la volvía a pedir. Ahora un árbol es un pedido. Las listas `LAZY` se leen para 50 entidades la primera vez y hasta 1 000 después |
| M3 | la copia del estado de cada entidad se arma solo si un commit la compara. También se hacía entera en toda clase con un `@JoinColumn(insertable = false, updatable = false)` |
| M4 | las peticiones de hasta 16 KB por `http://` van por sockets propios del cliente, y no por el `HttpClient` del JDK |
| M5 | el cliente lee las fechas de `java.time` sin otro módulo, y `GatewayOptions` acepta un `ObjectMapper` |
| M6 | las filas viajan en binario (`docs/ROWS_FORMAT.md` de `data-gateway`) y se leen mientras llegan: 100 000 filas son 11 MB y no 37 |
| λORM | PostgreSQL: las filas se decodifican mientras llegan, y los `NUMERIC` sin pasar por `Decimal` |

**Límites:** con `https://`, un proxy o un `HttpClient` propio, las peticiones siguen por el del JDK: el formato binario se usa igual, los
sockets propios no. Con un gateway anterior, el cliente nuevo funciona por JSON.

**Al publicar:** quitar del lab los `@JsonDeserialize(using = LocalDateDeserializer.class)` de `Rows.java`, `TopOrder.java` y
`LineDetail.java`. Ya no hacen falta, y obligan al cliente a pasar cada fecha por texto.

Lo que sigue es el análisis de partida, con los números de antes.

## Dónde se pierde

Mediana en milisegundos; en concurrencia, llamadas por segundo.

| Consulta | Cliente | JPA | Hibernate | Qué muestra |
|---|--:|--:|--:|---|
| `read.find` | 115 | 126 | 10,9 | el costo de cada pedido |
| `read.rows.100k` | 718 | 1 592 | 498 | el costo de JPA por entidad |
| `read.columns.100k` | 117 | 143 | 30,3 | el costo por fila, con filas chicas |
| `read.stream.1m` | 3 671 | 12 886 | 3 271 | JPA no lee por lotes |
| `include.lazy` | 20,7 | 49,9 | 18,9 | JPA hace 12 pedidos y el cliente uno |
| `deep.chain` | 253 | 353 | 94,6 | muchos objetos repetidos, a uno |
| `deep.tree.1k` | 620 | 1 337 | 379 | JPA hace 8 pedidos y el cliente uno |
| `concurrent.32` (más es mejor) | 3 598 | 1 796 | 8 668 | la CPU que usa el programa por llamada |

Donde trabaja la base (`group.*`, `join.top`) los tres tardan casi lo mismo, de 1,0 a 1,2 veces: ahí no hay nada que
mejorar en Java.

## Las mejoras

| # | Dónde | Mejora | Prioridad |
|---|---|---|---|
| [M1](#m1) | proveedor de JPA | leer por lotes en `getResultStream` | alta |
| [M2](#m2) | proveedor de JPA | un solo pedido para un árbol con `JOIN FETCH` | alta |
| [M3](#m3) | proveedor de JPA | bajar el costo de cada entidad | alta |
| [M4](#m4) | cliente y gateway | bajar el costo de cada pedido | media |
| [M5](#m5) | cliente | leer las fechas de `java.time` | media |
| [M6](#m6) | cliente y gateway | bajar el costo de cada fila | media |
| [M7](#m7) | el lab | medir WebSocket y `readOnly` (la red y las escrituras, hecho) | media |
| [M8](#m8) | λORM | `bulkMerge` en una sentencia, y no una por fila (hecho) | alta |
| [M9](#m9) | proveedor de JPA | `getReference` sin leer la entidad (hecho) | alta |
| [M10](#m10) | proveedor de JPA | `merge` de muchas entidades sin una lectura por cada una | media |

### M1

**`getResultStream` no lee por lotes.** El proveedor recibe la respuesta entera antes de dar la primera fila (lo dice el
CHANGELOG del cliente 0.11.0 sobre `forEachRow`). Un millón de filas tardó 12,9 s y ocupó 3,2 GB; el cliente, con `stream`,
3,7 s y 344 MB.

- **Propuesta:** que `getResultStream` use `client.stream`, que ya lee NDJSON por lotes, y no `forEachRow`.
- **Listo cuando:** `read.stream.1m/jpa` queda por debajo de 1 GB y cerca del tiempo de `read.rows.100k` por fila.

### M2

**Un árbol con `JOIN FETCH` hace varios pedidos.** `deep.tree.1k` hizo 8 y `deep.tree.100`, 2; `deep.five` y `deep.chain`,
que también son `JOIN FETCH`, hicieron uno.

- **La causa no se investigó.** Los dos árboles tienen `LEFT JOIN FETCH` y dos listas anidadas, y los otros no: es por donde
  empezar. *Hipótesis:* una parte se lee después, como una colección `LAZY`, por lotes de 50.
- **Cómo verlo:** el log `io.github.lambdaorm.gateway.jpa.query` en DEBUG escribe cada consulta de λORM.
- **Listo cuando:** `deep.tree.1k/jpa` hace 1 pedido.

### M3

**Cada entidad cuesta más que un objeto del cliente.** `read.rows.100k` hace un solo pedido en los dos, y JPA tarda 2,2 veces
y usa 2,2 veces la CPU (2 003 ms contra 920). Con `SELECT NEW`, sin entidades, la diferencia es de 1,2 veces.

- **Por dónde empezar:** un perfil de `read.rows.100k/jpa`. *Hipótesis:* el contexto de persistencia y la copia del estado
  de cada entidad. La opción `lambdaorm.gateway.readOnly`, que no guarda esa copia, ya existe y el lab no la mide en esta consulta.
- **Listo cuando:** JPA queda en 1,5 veces el tiempo del cliente o menos.

### M4

**Cada pedido cuesta 0,23 ms, contra 0,02 ms de una sentencia de Hibernate.** Las 500 lecturas de `read.find` usan 259 ms de
CPU entre el programa, el gateway y la base; Hibernate, 14 ms.

- En concurrencia, desde 8 hilos, el límite es la CPU del programa (usa sus 2) y no el gateway (1,7 de 4). Bajar la CPU del
  cliente por llamada sube directamente las llamadas por segundo.
- **Por dónde empezar:** un perfil del cliente en `concurrent.8`: el `HttpClient` del JDK, el JSON y los hilos.
- **Con lo que ya hay:** WebSocket redujo a la mitad 500 `find` en una medición del 2026-12-12, con versiones anteriores. Y una
  consulta que trae las 500 filas paga el pedido una sola vez.

### M5

**El cliente no lee `LocalDate`.** Una clase con un campo `LocalDate` falla y pide el módulo `jackson-datatype-jsr310`; el
`ObjectMapper` del cliente es fijo (`Json.MAPPER`) y no se puede configurar. El proveedor de JPA sí las lee. El lab lo resuelve
con `@JsonDeserialize` en cada campo.

- **Propuesta:** registrar el módulo cuando está en el classpath, o aceptar un `ObjectMapper` en `GatewayOptions`.

### M6

**Las filas viajan como JSON.** Con 3 columnas (`read.columns.100k`) el cliente tarda 3,9 veces lo que Hibernate; con 16
(`read.rows.100k`), 1,4 veces.

- **Para estudiar:** un formato binario o por columnas entre el gateway y el cliente. Es un cambio grande: conviene medir antes
  cuánto del tiempo es el JSON.

### M7

**Lo que el lab todavía no mide:**

- **WebSocket**, con las versiones actuales.
- **`readOnly`** en las lecturas de JPA y de Hibernate.

**Hecho el 2026-12-28:**

- **La red** (`./start --latency <ms>`). Con 1 ms, `include.lazy` tarda 17 ms con λORM y 623 con Hibernate, y `read.find` casi se iguala:
  [resultados](../test/comparison/java/README.md#with-a-network).
- **Las escrituras**, en un test propio: [comparison/java-writes](../test/comparison/java-writes/README.md).

### M8

**Hecho y publicado** (rama `feature/java-performance` de `lambdaorm-rust`). `write.merge.1k/client` bajó de 521 a 20 ms (Hibernate, 68, y 48 con su
batch) y `write.update.1k/client`, de 566 a 25.

- **La causa:** `bulkMerge` enviaba un upsert por fila.
- **Ahora**, en PostgreSQL, las filas van juntas con `unnest` y `ON CONFLICT`. Si una clave se repite, la repetida empieza otro envío: gana la
  última, como antes.
- **Siguen de a una** las claves que no son enteros, textos o uuid, las tablas con columnas de tipos propios o de arreglos, y los demás motores.
- **Un error deshace el envío entero.** Antes, fuera de una transacción, quedaban las filas anteriores a la que fallaba.
- **De paso se corrigió otro error:** un `bulkInsert` que devuelve ids recortaba, sin avisar, un texto más largo que su columna. Ahora falla, como un `insert`.


### M9

**Hecho y publicado** (rama `feature/java-performance` de `data-gateway`). Guardar 1 000 pedidos de 1 000 clientes hacía 1 004 pedidos al
gateway, y ahora hace 1. Es lo que hace `getReferenceById` de Spring Data.

| Caso | JPA antes | JPA ahora | Hibernate | Hibernate con batch |
|---|--:|--:|--:|--:|
| `write.insert.1k` | 114 | 25,4 | 33,8 | 22,6 |
| `write.insert.1k`, con 1 ms de red | 1 420 | 24,1 | 1 151 | 46,7 |
| `write.tree.1k` | 358 | 186 | 248 | 197 |
| `write.merge.1k` | 225 | 135 | 53,8 | 47,6 |

- **La causa:** `getReference` leía la entidad, porque el proveedor no usaba proxies.
- **Ahora** da una subclase de la entidad, hecha con ByteBuddy, que tiene su id y lee el resto la primera vez que se usa otro método. Es la misma
  instancia que después da `find`. `PersistenceUtil.isLoaded` dice que no está leída.
- **Siguen leyendo en el momento** las clases que no se pueden extender sin riesgo: las `final`, las que tienen métodos `final` o campos
  públicos, las jerarquías y las de id derivado.
- **Agrega una dependencia al proveedor**, `net.bytebuddy:byte-buddy` 1.17.7, sin *shade*. Hibernate también la trae: gana la versión que elija Maven.
- **Comprobado:** 41 suites, las pruebas de extremo a extremo, y el TCK con el mismo total que antes (1 986 de 2 130).

### M10

**`merge` hace una lectura por entidad**, como Hibernate. `write.merge.1k` hace 1 004 pedidos. Con 1 ms de red tarda 1,3 segundos; Hibernate, 2,2, y
1,2 con su batch.

- **Para estudiar:** la API recibe las entidades de a una, así que juntarlas exige demorar la lectura hasta que alguien use el resultado.

### M11

**Hecho y publicado** (rama `feature/java-performance` de `lambdaorm-rust`). **Era un error de λORM:** con muchas escrituras seguidas, el gateway
se quedaba sin hilos y las peticiones fallaban con `failed to spawn thread: Resource temporarily unavailable`. Apareció en `write.threads.32/jpa`.

- **La causa:** cada script con `timeout` creaba un hilo que dormía hasta el plazo, aunque el script terminara antes. El gateway siempre pone uno, y el
  commit de JPA es un script. Ya estaba en `main`: no es de estas mejoras, que solo lo hicieron más fácil de alcanzar.
- **Ahora** un solo hilo vigila los plazos de todos, y cada script quita el suyo al terminar.
- **Comprobado:** una prueba nueva deja 300 hilos vivos con el código anterior y falla; con el nuevo pasa, junto con las demás de scripts y transacciones. En las escrituras completas no falla
  ninguna petición, y la memoria máxima del gateway baja de 1,8 GB a 99 MB.

## Cómo comprobar una mejora

```sh
cd test/comparison/java
./start --sf 0.01 --quick --wait        # los resultados siguen bien, en unos 5 minutos
./start --only deep.tree --wait         # el tiempo de lo que se tocó
./start --wait                          # todo, unos 20 minutos
```

- Las versiones del cliente, del proveedor y de Hibernate están en [app/Dockerfile](../test/comparison/java/app/Dockerfile), y
  la imagen del gateway se elige con `--image`.
- El equipo tiene que estar libre: con compilaciones a la vez, los tiempos subieron hasta 2,6 veces.
- Una diferencia de menos del 20 % no dice nada: repetir la corrida.
