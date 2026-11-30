# 06. Rendimiento y escalabilidad

## Alcance y método

El dataset puede tener muchos medidores y registros por año. Esta evaluación revisa complejidad visible en el código; no es un benchmark y no atribuye milisegundos, memoria máxima ni throughput medidos. Las recomendaciones no implementan benchmarks de Persona 4.

Las referencias abreviadas a clases R7 apuntan al paquete src/analitica-comun/src/main/java/edu/icesi/smartgrid/ami/analitica/r7/.

El SDD contextualiza cerca de 800.000 Smart Meters, crecimiento a 2.000.000 y 15–25 millones de datagramas diarios, pero especifica que esas cifras no son necesariamente el tamaño del prototipo ni un resultado medido (docs/specs/persona-2/02-spec.md:9). Sirven para evaluar complejidad asintótica, no para afirmar que ese volumen ya esté cargado aquí.

## Hallazgos estructurales

### PERF-01 — HIGH — Validación cuadrática de asociaciones topológicas

- **Archivo/líneas:** TopologySnapshot.java:51–63.
- **Evidencia:** compara cada asociación con cada asociación posterior para comprobar solapamiento. El trabajo crece como A × (A−1) / 2 para A asociaciones.
- **Impacto:** una topología histórica con muchas asociaciones temporales puede exigir miles de millones de comparaciones. La construcción ocurre antes de cualquier balance, por lo que afecta a todo el flujo.
- **Requisito afectado:** procesamiento acotado y reutilizable ante topología histórica; docs/specs/persona-2/01-constitution.md:6, 11.
- **Reproducción:** construir un snapshot válido con A asociaciones de medidores distintos y rangos que no se solapen; el bucle exterior e interior evalúa todos los pares, aunque no se active ningún conflicto. El número de comparaciones crece como A × (A−1) / 2. Este conteo se deriva del código; no se midió tiempo.
- **Recomendación:** ordenar por clave de medidor y fecha; revisar solapamientos únicamente dentro del grupo de mismo medidor y, para macromedidores, del transformador. Mantener validación de intervalos semiabiertos en O(A log A) o cercano.

### PERF-02 — HIGH — Búsquedas globales repetidas para cada fila/partición

- **Archivos/líneas:** R7Request.java:30–48, 52–64; MonthlyEnergyNormalizer.java:37–53; TransformerMonthlyBalanceCalculator.java:179–221; EnergyClassificationService.java:235–256.
- **Evidencia:** R7Request busca asociación por stream completo para cada energía mensual. La normalización escanea smartMeters/macrometers y después todas las asociaciones por partición dispositivo-mes. T05 escanea asociaciones globales por transformador y vuelve a buscarlas por cada energía, además de recorrer smartMeters por esperado. T07 vuelve a contar asociaciones para filas mensuales faltantes.
- **Impacto:** combinaciones de millones de filas y muchas asociaciones convierten verificaciones de pertenencia en O(E×A), y validaciones T05 en O(T×A + E×A). Ejecutar un normalizador por medidor no amortiza el recorrido de TopologySnapshot.
- **Requisito afectado:** procesamiento por particiones y núcleo reusable; docs/specs/persona-2/01-constitution.md:6, 11; docs/specs/persona-2/05-analitica-r7.md:88.
- **Reproducción:** construir una topología con A asociaciones y una lista de E energías de medidores válidos; crear R7Request o ejecutar balances T05. Para cada energía, validateAssociation ejecuta stream sobre la lista completa. En normalización, repetir normalize para dispositivos distintos vuelve a recorrer inventario y asociaciones. El número de filas inspeccionadas demuestra los productos E×A; no se midieron tiempos.
- **Recomendación:** construir un índice inmutable una vez por snapshot/contexto: entidad por ID, asociaciones por ID, por medidor, por transformador y orden temporal. Reutilizarlo al crear request, normalizar y calcular. Para intervalos grandes, usar búsqueda binaria por inicio/fin, preservando exactitud temporal.

### PERF-03 — HIGH — El contrato anual materializa y ordena todas las filas

- **Archivo/líneas:** R7Request.java:11–15 y 30–48; R7Result.java y las listas de salida de EnergyClassificationService.java:49–109, 215.
- **Evidencia:** R7Request conserva una lista de MonthlyEnergy de todo el rango y crea una lista ordenada nueva con stream().sorted().toList(). T07 indexa y luego materializa nuevas listas para cada entidad y todos los meses del rango.
- **Impacto:** un año con millones de dispositivos y doce filas mensuales fuerza la retención simultánea de entrada, copia ordenada, mapas de índices y resultado. El contrato contradice la regla de no cargar el año completo y no ofrece interfaz incremental de cálculo/entrega. No se midió el consumo; la preocupación deriva del tamaño multiplicado de estructuras retenidas.
- **Requisito afectado:** procesamiento acotado; docs/specs/persona-2/01-constitution.md:11. T08 por sí solo declara partición de dispositivo-mes, pero el contrato superior vuelve a aceptar un rango completo.
- **Reproducción:** alimentar R7Request con las filas de todos los meses y asociaciones del rango anual; inspeccionar que constructor conserva una nueva lista ordenada mientras la lista original aún puede estar viva, y que T07 crea índices y listas de salida. El crecimiento de referencias/filas retenidas se infiere de las colecciones explícitas; no se midió heap.
- **Recomendación:** procesar por mes/dispositivo/partición y mantener solo el estado de racha necesario por entidad. Si el consumidor debe pedir una serie anual para T07, limitarla a una entidad o partición y escribir resultados por bloques. Evitar duplicar listas cuando el orden ya es estable o permitir que el caller entregue un iterador/bloque validado.

### PERF-04 — MEDIUM — Detección de solapamientos puede ser cuadrática

- **Archivo/líneas:** MonthlyEnergyNormalizer.java:450–474.
- **Evidencia:** tras ordenar, cada intervalo compara con los siguientes y solo corta cuando sus inicios dejan de solaparse con el final del intervalo actual. En una partición densa de intervalos que se solapan, la lista conflicted puede llenarse mediante pares repetidos.
- **Impacto:** entradas corruptas o de alta densidad de solapamiento pueden degradar la normalización a O(I²) y producir muchas inserciones repetidas. En entradas normales no solapadas el corte temprano reduce el trabajo; no se afirma que el caso normal sea cuadrático.
- **Requisito afectado:** procesamiento histórico estable ante registros repetidos/contradictorios y errores de origen; docs/specs/persona-2/05-analitica-r7.md:19, 88.
- **Reproducción:** en una única partición dispositivo-mes, entregar I intervalos distintos por ID con un rango temporal común y anchos solapados; el bucle visita pares y añade los dos objetos conflictivos repetidamente a un HashSet. La complejidad se deriva del bucle en densidad alta; no se midieron tiempos.
- **Recomendación:** usar barrido con máximo fin activo, marcar los intervalos en conflicto y cortar de forma eficiente una vez establecido el conflicto. Mantener el rechazo de todos los registros involucrados y una salida estable.

### PERF-05 — MEDIUM — Pertenencia de medidores esperados usa búsqueda lineal

- **Archivo/líneas:** TransformerBalanceInput.java:26–34.
- **Evidencia:** para cada energía observada se llama expectedSmartMeterIds.contains sobre una lista. El coste de validación es O(E×S) en ese input antes del calculador.
- **Impacto:** para transformadores con poblaciones grandes, la creación de la entrada agrega comparaciones evitables.
- **Requisito afectado:** escalabilidad de la validación de población de Smart Meters en T05.
- **Reproducción:** crear un TransformerBalanceInput con S IDs esperados y E energías observadas; la comprobación de pertenencia llama List.contains por cada energía y puede recorrer hasta S IDs cada vez. Se deriva del contrato List y el bucle visible; no se midieron tiempos.
- **Recomendación:** construir una vez un HashSet local al validar o conservar una estructura de pertenencia inmutable junto a la lista ordenada, cuidando que no quede estado mutable expuesto.

## Memoria y límites de partición

T08 sí describe NormalizationRequest como partición de un dispositivo y un mes y no retiene estado entre llamadas. Esa es una frontera adecuada para la normalización, siempre que el caller alimente y consuma particiones. Sin embargo, R7Request acepta la lista plana multi-mes y la retiene; por tanto, la partición de T08 no garantiza por sí sola un pipeline acotado. El integrador puede materializar todo el año antes de T05–T07.

Una estrategia viable es agrupar datos por mes y dispositivo, mantener índices compactos para topología y validar repetición de anclas entre particiones. La racha T07 requiere historial por entidad, no necesariamente que todas las observaciones del año permanezcan residentes a la vez. La opción concreta depende de las interfaces que P3/P4 aprueben.

## Evitar optimizaciones prematuras

No se recomienda paralelizar este módulo ni añadir workers. La implementación actual no crea concurrencia y es determinista. La prioridad es eliminar recorridos repetidos y copias de año completo, luego medir con datasets representativos bajo las responsabilidades de P4. No se ejecutó benchmark en esta auditoría y no se implementó infraestructura de medición.
