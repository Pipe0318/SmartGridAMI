# REM-02 — Remediación de rendimiento y escalabilidad R7

- **Fecha:** 2026-11-28
- **Alcance:** PERF-01–05 de `03-hallazgos-tecnicos.md` y `06-rendimiento-y-escalabilidad.md`, según el plan `07-plan-remediacion.md`.
- **Política:** se conserva P2-R7-POLICY-01 v0.1. No se alteran aritmética `BigDecimal`, reglas de calidad/cobertura, procedencia corregida en REM-01 ni clasificación de residuos negativos.

## Resultado

PERF-01–05 quedan **CORREGIDOS localmente** en `src/analitica-comun/`. `mvn -f src/analitica-comun/pom.xml clean verify` terminó con BUILD SUCCESS: 115 pruebas, 0 fallos, 0 errores y 0 omitidas (100 existentes y 15 nuevas). Se ejecutó además el conjunto dirigido de regresiones: 15 pruebas, sin fallos, errores ni omisiones.

La evidencia sintética comprueba semántica y cardinalidades, no es un benchmark comparativo. No se midieron tiempos ni memoria; los costes de memoria de este informe son cotas asintóticas deducidas de las estructuras inspeccionadas. No se afirma capacidad para el dataset docente ni para un año real de producción.

El Quality Gate general **permanece abierto** por AUD-05 y los pendientes de evidencia del dataset, contratos y aceptación de P3/P4. Este cierre local no declara superada la auditoría completa. REM-03 y T09 no se iniciaron; PERF-01–05 son el único alcance de REM-02.

## PERF-01 — Validación topológica cuadrática

**Estado: CORREGIDO.**

### Causa y estrategia

La validación anterior comparaba globalmente asociaciones entre sí. Para A asociaciones el peor caso era O(A²), aunque la incompatibilidad solo puede existir dentro de la misma identidad de medidor o entre macromedidores asociados al mismo transformador.

`TopologySnapshot.validateAssociationOverlaps` ahora agrupa por identidad y valida cada grupo en orden temporal. La exploración conserva la asociación con el final más lejano, en vez de comparar solo contra la fila inmediatamente anterior: así detecta intervalos anidados y conflictos con intervalos largos. Las asociaciones se ordenan por inicio e ID, y se mantienen grupos ordenados con `TreeMap`, por lo que el resultado y el conflicto informado no dependen del orden de entrada ni de la iteración de un hash. El predicado respeta intervalos semiabiertos: si un inicio coincide con el fin exclusivo no hay solapamiento; un final ausente permanece abierto.

Se mantienen las comprobaciones anteriores de IDs únicos, referencias válidas de circuito/transformador/medidor, compatibilidad entre tipo y asociación y conflicto de asignaciones simultáneas por medidor y de macromedidores por transformador. Los conflictos de más de un grupo se detectan independientemente; el constructor sigue rechazando al encontrar el primer grupo conflictivo, como contrato previo.

### Complejidad, memoria y evidencia

- **Antes:** O(A²) comparaciones y O(1) memoria auxiliar adicional a las listas de entrada.
- **Después:** O(A log A) en el peor caso: agrupación lineal y suma de ordenamientos de grupos acotada por O(A log A). Memoria temporal O(A) para los grupos y listas ordenadas.
- **Fuentes:** `TopologySnapshot.java:26–55,58–101`.
- **Pruebas:** `TopologyValidationEquivalenceTest.java:19–121` contiene escenarios de contigüidad semiabierta, anidamiento, medidor reasignado, conflicto de macromedidor, 400 snapshots reproducibles con semilla `0x5A17C0DE` frente a un oráculo independiente de pares y una topología dispersa de 2.500 asociaciones. La semántica pasó con la validación previa y volvió a pasar tras agrupar y barrer; la prueba no usa el algoritmo productivo como oráculo.
- **Evidencia anterior/posterior:** el oráculo de equivalencia pasó antes con la estrategia de pares y después con la estrategia agrupada. No se usó un límite temporal como criterio ni se inventa una mejora medida.

### Límites e impacto en P3/P4

La validación informa un conflicto representativo al rechazar el snapshot, no enumera todos los pares incompatibles. P3/P4 reciben la misma regla y excepción que antes; la diferencia es el coste de construcción del snapshot. No se requiere migración de llamada.

## PERF-02 — Índices topológicos reutilizables

**Estado: CORREGIDO.**

### Causa y estrategia

Las rutas R7 repetían búsquedas o recorridos sobre las listas de entidades/asociaciones del snapshot. `TopologyIndex` es ahora un índice inmutable ligado por identidad a un `TopologySnapshot` concreto y a su `TopologyVersion`; no existe caché global ni invalidación. Guarda índices por ID para circuitos, transformadores, Smart Meters, macromedidores y asociaciones; asociaciones ordenadas por medidor y transformador; transformadores por circuito; y órdenes globales deterministas.

Las historias por medidor aprovechan la invariante validada de asignaciones no solapadas y hacen búsqueda temporal binaria. Las historias por transformador pueden solaparse entre medidores distintos: para no perder intervalos anidados ni escanear falsos candidatos retenidos por un prefijo largo, cada historia usa un árbol estático de máximos de fin y un indicador de fin abierto. La búsqueda limita por inicio y poda ramas cuyo fin máximo no alcanza el intervalo consultado. La salida sigue orden temporal determinista.

El mismo índice se reutiliza desde `R7Request`, `NormalizationRequest` y `MonthlyEnergyNormalizer`, los calculadores de balances de transformador y circuito, `R7ProcessingContext` y el servicio de clasificación. Requests aceptan el índice y validan que corresponda al snapshot exacto. `R7ProcessingContext` comparte una instancia a lo largo de las particiones.

### Complejidad, memoria y evidencia

- **Construcción:** O(C + T + M + A log A) para C circuitos, T transformadores, M medidores y A asociaciones; incluye agrupación y ordenamientos locales/globales.
- **Consultas:** búsqueda por ID O(1) esperado; asociación por medidor O(log k + r) bajo la invariante de historia no solapada; historia por transformador O(log k + r log k) en el peor caso con reporte por árbol (k es su historia, r las coincidencias). Transformadores por circuito devuelven la lista indexada en O(1 + r). No se recorre la topología ajena a la clave consultada.
- **Memoria adicional:** O(C + T + M + A) referencias/mapas y O(A) nodos/valores de máximos temporales. El árbol por historia usa arreglos de tamaño como máximo 4k para finales finitos e indicadores de extremos abiertos; hay copias de referencias en agrupaciones y listas ordenadas. No se midieron bytes ni heap.
- **Fuentes:** `TopologyIndex.java:13–69,76–144,181–278`; integración en `R7Request.java`, `NormalizationRequest.java:8–45`, `MonthlyEnergyNormalizer.java:38–50`, `TransformerMonthlyBalanceCalculator.java:177–196`, `CircuitMonthlyBalanceCalculator.java` y `EnergyClassificationService.java`.
- **Pruebas:** `TopologyIndexReuseTest.java:25–145` comprueba reutilización y mutabilidad rechazada, orden de consulta, 500 ventanas temporales aleatorias reproducibles sobre 900 asociaciones frente a una búsqueda completa independiente, y una historia adversarial de 501 asociaciones con una asignación larga y cientos de intervalos vencidos. Suite: 3 pruebas, todas pasan.
- **Evidencia anterior/posterior:** antes, la prueba de contrato fallaba porque `R7Request` no exponía el índice reutilizable. Después, las 3 pruebas pasan junto con los tests de normalizador, balances y clasificación.

### Límites e impacto en P3/P4

Cada `TopologyIndex` ocupa memoria lineal adicional; el consumidor de alto volumen debe construir uno por snapshot y compartirlo, no recrearlo por partición. P3/P4 conservan los constructores previos. Sin embargo, `R7Request` y `NormalizationRequest` son records públicos y ahora agregan `topologyIndex` como componente: se preservaron constructores con las firmas anteriores, pero cambian el constructor canónico, `RecordComponent[]`, la igualdad/hash y la representación `toString`. Código que use introspección/desestructuración de componentes debe migrar; el código que invoque los constructores previos mantiene la firma. No se modificaron P3/P4.

## PERF-03 — Procesamiento histórico por particiones

**Estado: CORREGIDO localmente; la API batch sigue disponible por compatibilidad.**

### Causa y estrategia

La ruta anual `R7Request`/`R7Result` mantenía filas y series de todo el rango, sin una API común que transportara contexto/procedencia entre pasos mensuales. Ahora `R7ProcessingContext` guarda solo metadatos inmutables y el índice topológico. `normalizationRequest`/`normalize` procesa un dispositivo-mes con las observaciones de frontera que provea el consumidor; `balanceTransformers(month, partitions)` y `balanceCircuits(month, partitions)` validan y agrupan una vez las filas mensuales para emitir las poblaciones completas ordenadas; `balanceTransformer` y `balanceCircuit` atienden consultas unitarias. Las agrupaciones son locales a la llamada y se descartan al retornar.

`R7ProcessingContext` comprueba procedencia emitida por la ruta normalizadora, DataVersion, TopologyVersion, NormalizationPolicyVersion, identidad exacta del snapshot de topología, zona, política R7, período, asociación/medidor/tipo/transformador y duplicidad de partición. La evidencia sigue siendo la etiqueta DataVersion suministrada al contexto: el núcleo no autentica un fichero ni repositorio externo. Particiones ausentes reducen población observada y dejan evidencia/cobertura incompleta; no se sintetizan lecturas.

La clasificación incremental usa `R7StreamingClassifier` y un cursor inmutable por entidad. El cursor conserva solo contexto, siguiente mes y racha, rechaza mes repetido, saltado o fuera de contexto, y llama a la misma decisión/clasificador de REM-01 que el camino batch. Para un mes ausente se debe producir y clasificar `missingTransformer`/`missingCircuit`; el resultado no evaluable interrumpe la racha. Los indicadores de calidad/cobertura no se eliminan al particionar.

### Complejidad, memoria y evidencia

- **Antes:** la ruta batch retiene O(Y) filas normalizadas y O(Y) saldos/clasificaciones para Y meses del histórico, además de estructuras completas del request/result; ordenamientos agregados son O(Y log Y). No se cuantificó heap.
- **Después:** las nuevas llamadas trabajan sobre el mes actual: O(Pm + Em) validación/agrupación para Pm particiones y Em filas mensuales, más cálculos por población esperada/topología indexada. Las rutas de población `balanceTransformers` y `balanceCircuits` agrupan el mes una sola vez por llamada. Memoria adicional del contexto/cursor O(1) por corrida/entidad, más O(Pm + Em) para particiones y agrupaciones del mes actual. No hay colección anual interna. Para emitir todas las salidas clasificadas, el consumidor puede persistir/consumir cada valor fuera del núcleo.
- **Fuentes:** `R7ProcessingContext.java:17–39,75–164,193–250,259–296`; `R7StreamingClassifier.java:5–69`; `R7ClassificationCursor.java`; `TransformerBalancePartition.java`; `CircuitBalancePartition.java`; `EnergyClassificationService.java:47+`; contrato batch `R7Request.java` y `R7Result.java`.
- **Pruebas:** `R7PartitionProcessingTest.java:44–113` contrasta balances/clasificaciones particionados con ruta integral y permuta el orden de entrada; líneas 116–142 verifica que el hueco interrumpe la racha y que omitirlo se rechaza; 145–178 rechaza ausencia de procedencia, mezcla de cada versión/contexto, zona, política y período; 181–199 ejecuta 24 invocaciones independientes concurrentes con el mismo contexto inmutable. El cursor no contiene historia de balances y el contexto no retiene filas energéticas anuales. Incluye agregados decimales y conserva precisión/igualdad del cálculo existente.
- **Evidencia anterior/posterior:** antes no existía contrato incremental que pudiera ejecutarse; se usó como referencia funcional la ruta batch existente. Después, las 4 pruebas nuevas pasan y los balances/clasificaciones coinciden con la salida integral.

### Guía de consumo para P3/P4 y límites

Para un histórico grande, construir un único `TopologyIndex` y un `R7ProcessingContext` por combinación fija de versiones, rango, zona y política. Por cada mes, normalizar solo las particiones dispositivo-mes y conservar sus `NormalizationResult` hasta calcularlo. Llamar una vez a `context.balanceTransformers(month, partitions)` y una vez a `context.balanceCircuits(month, partitions)` para producir las poblaciones mensuales agrupando filas una sola vez en cada llamada. `balanceTransformer`/`balanceCircuit` quedan para consultas unitarias. Para cada entidad, iniciar un cursor una vez y pasarle cada partición mensual, incluidos los meses sin evidencia mediante `missingTransformer`/`missingCircuit`. Consumir/escribir cada salida fuera de la biblioteca; no acumular el año en otro `R7Result` si el objetivo es procesamiento acotado.

P3/P4 pueden usar el mismo núcleo con sus propios lectores, persistencia o estrategia de ejecución; este cambio no agrega coordinación, workers, transporte ni ejecución paralela al producto. Para datos limpios heredados y lotes pequeños siguen siendo válidos los constructores anteriores y `R7Request.fromNormalizationResults(...)`; esas rutas materializan las colecciones del rango y no son la recomendación de memoria acotada. La normalización debe incluir lecturas de frontera de acuerdo con su estrategia; la biblioteca no puede reconstruir evidencia de frontera que el caller omita. Cambios de record y migración están descritos también en `05-analitica-r7.md`.

## PERF-04 — Solapamiento de intervalos

**Estado: CORREGIDO.**

### Causa y estrategia

`MonthlyEnergyNormalizer.rejectOverlaps` comparaba pares de intervalos relevantes, con peor caso O(I²). Ahora ordena por inicio, fin e ID de registro y realiza barrido por componentes conexas de solapamiento. Mantiene el final más lejano del componente: si el siguiente inicio es anterior a ese final exclusivo pertenece al componente; si lo iguala o supera, se cierra el componente. Así se incluyen cadenas y contenciones sin enumerar pares. Cada componente de tamaño mayor que uno marca todos sus registros; los IDs se almacenan en `TreeMap` para atribución determinista. Se mantiene la política existente sobre filas/medidas afectadas, flags y motivo `INTERVAL_OVERLAP`.

### Complejidad, memoria y evidencia

- **Antes:** O(I²) comparaciones, O(I) para listas/estado de rechazo.
- **Después:** O(I log I) por ordenamiento y O(I) barrido/marcado; memoria temporal O(I) por vistas ordenadas, componente y registros implicados.
- **Fuentes:** `MonthlyEnergyNormalizer.java:462–509`.
- **Pruebas:** `MonthlyEnergyOverlapSweepTest.java:35–79` comprueba contiguidad, intervalos idénticos conforme a su regla preexistente, solapamientos parciales/anidados, cadenas, grupos separados, entrada desordenada y 1.200 intervalos reproducibles frente a un oráculo independiente por pares. La prueba densa verifica identificación de todos los registros afectados sin enumerar pares en producción. También pasó la suite previa del normalizador (23 pruebas).
- **Evidencia anterior/posterior:** los tres escenarios semánticos/oráculo pasan con el detector anterior y con el barrido nuevo. No se usa una medición temporal para probar la complejidad.

### Límites e impacto en P3/P4

El componente resuelve si cada intervalo tiene al menos un conflicto, no materializa todos los pares de conflicto, que la política no necesita. IDs repetidos colisionan al acumular atribución tal como la semántica previa del mapa; la validez/identidad de registros continúa sujeta a las reglas de entrada existentes. No cambia el contrato de normalización de consumidores.

## PERF-05 — Pertenencia de medidores esperados

**Estado: CORREGIDO.**

### Causa y estrategia

`TransformerBalanceInput` y `CircuitBalanceInput` validaban cada observación buscando con `List.contains` repetidamente en la lista esperada: O(E × S) en el caso general. Cada constructor copia sus listas para mantenerlas inmutables, construye un `HashSet` local de IDs esperados (y el conjunto local de observados que ya detecta duplicados) y valida pertenencia en tiempo esperado constante. Las listas originales conservan su orden para resultados deterministas. Se mantienen rechazo de IDs esperados duplicados, observados no esperados, entradas duplicadas y asociaciones circuito/transformador/mes incompatibles.

### Complejidad, memoria y evidencia

- **Antes:** O(E × S), O(E + S) por las colecciones propias del input.
- **Después:** O(E + S) esperado y O(E + S) memoria temporal/local (conjuntos de IDs), además de las listas inmutables ya existentes.
- **Fuentes:** `TransformerBalanceInput.java:10–37`; `CircuitBalanceInput.java:9–33`. La validación posterior del calculador de circuito ya comparaba conjuntos (`CircuitMonthlyBalanceCalculator.java:66–71`) y se conserva sin cambios.
- **Pruebas:** `BalanceInputMembershipTest.java:22–72` usa 5.000 medidores y 2.500 transformadores esperados; comprueba duplicados, valores inesperados, asociación/mes, inmutabilidad y orden.
- **Evidencia anterior/posterior:** las pruebas semánticas pasan antes y después; la complejidad se verifica inspeccionando la sustitución de `List.contains` por sets, no con tiempos sintéticos.

### Límites e impacto en P3/P4

Los sets son estado local al constructor; no se comparte estado mutable y no se reordena ninguna lista pública. P3/P4 no requieren migración.

## Matriz de verificación y trazabilidad

| Evidencia | Resultado |
| --- | --- |
| 100 pruebas existentes antes de REM-02 | Se preservan; fueron incluidas en la ejecución final. |
| 15 nuevas pruebas de regresión | Incluidas: `BalanceInputMembershipTest` (2), `MonthlyEnergyOverlapSweepTest` (3), `R7PartitionProcessingTest` (4), `TopologyIndexReuseTest` (3), `TopologyValidationEquivalenceTest` (3). |
| `mvn -f src/analitica-comun/pom.xml clean verify` | BUILD SUCCESS; 115 pruebas, 0 fallos, 0 errores, 0 omitidas. |
| Regresiones dirigidas | 15 pruebas, 0 fallos, 0 errores, 0 omitidas; comando `mvn -f src/analitica-comun/pom.xml "-Dtest=R7PartitionProcessingTest,TopologyIndexReuseTest,TopologyValidationEquivalenceTest,MonthlyEnergyOverlapSweepTest,BalanceInputMembershipTest" test`. |
| `mvn -f src/analitica-comun/pom.xml dependency:tree -Dverbose` | BUILD SUCCESS; dependencia productiva externa: ninguna. JUnit Jupiter 5.12.2 y su árbol aparecen solo con alcance test. |
| JAR | `analitica-comun-0.1.0-SNAPSHOT.jar`: 90 entradas, 77 clases productivas; contiene el índice/contexto/cursor/particiones nuevos, sin clases de prueba, JUnit ni infraestructura Ice. |
| API | `javap -p -s` confirma que permanecen los constructores binarios antiguos de `R7Request` (9 y 10 argumentos) y `NormalizationRequest` (9 argumentos); nuevos constructores aceptan `TopologyIndex`. Persiste el impacto reflexivo de los nuevos componentes record descrito en PERF-02. |
| REM-01 AUD-01–04 | Se conservaron las reglas y pruebas; la ejecución final incluye las suites existentes de clasificación, dominio, normalización y balances (100 previas). |
| Fronteras y diff | Cambios funcionales y documentos dentro de `src/analitica-comun/` y `docs/specs/persona-2/`; no se cambió código de P1/P3/P4, simulador ni build raíz. `git diff --check` sin errores. |

**Trazabilidad SDD:** el cierre local se refleja en `08-tasks.md`, `09-testing.md`, `10-pendientes-trazabilidad.md`, `17-politica-analitica-r7.md` y la guía de consumo en `05-analitica-r7.md`. Los informes 01–09 se conservan como evidencia histórica; este documento añade los resultados posteriores y no los reemplaza.

**Pendiente para cierre global:** AUD-05, validación con evidencia/docencia del dataset real B04/B05 y aceptación de contrato/integración P3/P4. No se midió anualidad/capacidad real, uso de heap ni benchmarks monolito/distribuido. El Quality Gate general sigue abierto.
