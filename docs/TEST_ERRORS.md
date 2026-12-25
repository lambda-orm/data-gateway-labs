# Errores abiertos que encontraron los tests

Actualizado el 2026-12-25, con la gateway **9.38.7** (`flaviorita/data-gateway:9.38.7`, λORM 0.3.1). Aquí está solo lo
que sigue abierto: al corregir algo, se saca.

Los 22 errores de la primera pasada (E1 a E22, con la gateway 9.38.5 y el proveedor de JPA 0.2.2) están corregidos en la
9.38.7 y en el proveedor de JPA 0.2.3. Cómo era cada uno está en la historia de este archivo (`git log -p`).

## Cómo reproducir uno

Con un test cuyos contenedores quedan arriba, y la consulta a `/tpch/execute` o `/tpch/script`:

```sh
cd test/dialects/mariadb
./start --image flaviorita/data-gateway:9.38.7 --only write.insert --keep --wait
```

Al terminar, `./stop`. Los tests no los cubren todavía: cada corrección debería agregar su caso.

## De la gateway y de λORM

| # | Gravedad | Error |
|---|---|---|
| [A1](#a1) | media | una comilla no se puede escapar dentro de un texto |
| [A2](#a2) | baja | un script mal escrito da un 500 y no un 400 |
| [A3](#a3) | baja | `page` dentro de un `include` da un 400 que no dice por qué (**corregido en λORM 0.3.2**, falta la gateway) |
| [A4](#a4) | media | `server.maxConcurrent` se lee, pero no se aplica |
| [A5](#a5) | media | no se puede filtrar por "tiene algún hijo que…" |

### A1

**Una comilla no se puede escapar dentro de un texto.** Con una región cuyo nombre es `a"b`:

| Consulta | Respuesta |
|---|---|
| `Regions.filter(p => p.name == "a\"b")` | 400, `Not found character """` |
| `Regions.filter(p => p.name == "a""b")` | `[]`, **sin aviso** |
| `Regions.filter(p => p.name == 'a"b')` | la fila |
| `Regions.filter(p => p.name == n)`, con `n` en una variable | la fila |

- Se nota más en un script, donde la consulta va dentro de un texto: `orm.execute("… p.name == \"ASIA\" …")` da un 500,
  `Operand undefined`. Mientras tanto, comillas simples dentro de dobles, o una variable.
- En JavaScript, `\"` es una comilla: es lo que se espera de este lenguaje.

### A2

**Un script mal escrito da un 500**, y debería ser un 400, como una consulta mal escrita. Por ejemplo
`const a = (1 + ; return a` o `return noexiste(1)`. El mensaje sí dice qué pasa.

### A3

**`page` dentro de un `include`** responde `Error to add include operand ChildFunc:page`. Que no se pueda es a propósito:
sería de las filas de todos los padres. λORM 0.3.2 lo explica en el mensaje; falta una gateway con esa versión.

### A4

**`server.maxConcurrent` se lee, pero no se aplica**: con demasiada carga, las llamadas se acumulan.

### A5

**`exists` o `some` sobre los hijos de una entidad** da un 400, `lineItems.* fields are not allowed`. Por eso Q4, Q21 y
Q22 de TPC-H quedaron fuera.

## De los tests

| # | Error | Solución |
|---|---|---|
| T1 | `dialects/greenplum` puede no arrancar (`push: … error connecting to server`): la imagen reinicia la base una vez al crearla, y el control de salud la da por lista justo antes | probada: agregar `pgrep -f '[t]ail -f .*gpdb-' >/dev/null &&` al principio del control de salud. Ese proceso solo corre cuando la imagen terminó de arrancar. Con eso pasa: 76 `ok` y 2 `unsupported` |
| T2 | `dialects/elasticsearch` no carga los datos (`primary shard is not active`) si el disco de la máquina está usado a más del 90 % | probada: `cluster.routing.allocation.disk.threshold_enabled: "false"` en el `environment` de la base; conviene también en `opensearch` |
| T3 | Todos los tests usan un solo usuario, con todos los permisos: no hay casos de vistas, roles ni `readExp`, de un parámetro que falta, de vectores, ni de MCP | una familia o una categoría de casos nueva |

## No son errores, pero conviene saberlos

- **Al recibir `SIGTERM`, la gateway termina las llamadas en curso, pero cierra sus conexiones enseguida.** Si el
  balanceador manda una llamada justo por una de ellas, se pierde: entre 6 y 9 de unas 4 000 por segundo. El test
  `elastic` lo evita sacando antes la réplica de HAProxy. Ayudaría que `/health` pasara a 503 unos segundos antes de
  cerrar.
- **El `? :`** no es parte de la sintaxis, a propósito: Q12 y Q14 de TPC-H usan una condición dentro de un agregado.
- **Los `$lookup` de FerretDB son muy lentos**: es del motor.
