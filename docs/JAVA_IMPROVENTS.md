# Mejoras para Java: el cliente y el proveedor de JPA

Actualizado el 2026-12-28. Lo que mostró la comparación de Java con Hibernate, y qué conviene mejorar. Los resultados
completos, las condiciones y las consultas están en [test/comparison/java](../test/comparison/java/README.md).

Versiones medidas: gateway 9.44.0, `data-gateway-client` 0.11.0, `data-gateway-jpa-3.2` 0.4.0, Hibernate 7.4.18.

**Qué es medido y qué no:** los números salen de esa corrida. Las causas marcadas como *hipótesis* no se comprobaron.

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
| [M7](#m7) | el lab | medir WebSocket, `readOnly` y la red | media |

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
- **La red hasta la base.** Todo corre en una máquina, casi sin latencia. Con red, las 504 sentencias de Hibernate en
  `include.lazy` esperarían cada una su viaje, y λORM hace un solo pedido. Se puede simular con `tc netem` en los contenedores.
- **Las escrituras:** `persist`, `merge` y las cargas en lote.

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
