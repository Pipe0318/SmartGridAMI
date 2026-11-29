# Especificación analítica común R7

**Fuente oficial:** F1 §2.4.4 y enunciado original F9 p. 3 (R7). La fórmula de transformador está respaldada literalmente. La semántica del CSV histórico, las políticas de calidad, la agregación explícita de circuitos y los criterios cuantitativos de criticidad se deben validar con responsables/docentes.

La propuesta de política para T03 está versionada en [`17-politica-analitica-r7.md`](17-politica-analitica-r7.md) como **P2-R7-POLICY-01 v0.1**. Este documento conserva la especificación funcional de R7; la política 17 detalla reglas provisionales, API Java propuesta y oráculos. Ninguna decisión pendiente allí se convierte en requisito docente ni en default productivo.

## 1. Contrato de cálculo
Entradas lógicas: topología efectiva; energías mensuales en kWh por medidor y macromedidor, con estado de calidad; mes calendario en zona acordada; versión de datos; política de cobertura y clasificación. Separar la extracción y normalización del cálculo aritmético. El núcleo no consulta bases ni decide qué proceso lo llama.

## 2. Obtener energía mensual: elegir según semántica real

| Fuente | Método candidato | Restricciones |
|---|---|---|
| Energía por intervalo (kWh) | Sumar intervalos únicos pertenecientes al mes | Para intervalos que cruzan mes, dividir únicamente con regla de atribución aprobada |
| Contador acumulado (kWh) | Diferencias de contador válidas dentro del período | Requiere información de límites y continuidad; nunca sumar contadores |
| Potencia (kW) | Integrar potencia por duración en horas | Solo si es fuente autorizada y se conoce el método de integración y cadencia |
| Agregado mensual (kWh) | Usar valor mensual verificado | No reagregar múltiples versiones sin regla de identidad |

Ventana mensual semiabierta [inicio del mes, inicio del siguiente), zona horaria acordada. Para contadores acumulados, se necesita el valor en los límites o método de asignación aprobado con observaciones adyacentes; `última - primera` de las filas internas no garantiza el mes completo. Detectar reset/rollover y segmentar únicamente si hay reglas y evidencia suficientes; no usar valor absoluto de un delta negativo ni estimar silenciosamente. Si no hay límites, se reporta cobertura incompleta según política; no imputar como cero. Evitar duplicar intervalos en límites y entre particiones.

## 3. Transformador — fórmula oficial

Para transformador T y mes m:

- Entrada: `E_macro(T,m)`.
- Consumo: `E_smart(T,m) = Σ E_smart_meter(s,m)` para los medidores asociados y válidos.
- Pérdida absoluta: `L(T,m) = E_macro(T,m) − E_smart(T,m)`.
- Porcentaje: `P(T,m) = 100 × L(T,m) / E_macro(T,m)`.

Ejemplo: 1000 − (450 + 350) = 200 kWh; 20 %.

## 4. Circuito — propuesta de consolidación
Para el conjunto de transformadores de C en m, sumar `E_macro` y `E_smart` una sola vez por transformador válido. `L_C = Σ E_macro − Σ E_smart`; `P_C = 100 × L_C / Σ E_macro`. No promediar porcentajes. Si existe medición de cabecera de circuito y R7 exige usarla, revisar esta fórmula y su semántica (pérdida de circuito puede incluir segmentos adicionales). Sin cabecera, el resultado es el residual agregado de sus transformadores, no una medición independiente de pérdidas de línea.

Ejemplo: T1: 1000/800 → 20%; T2: 3000/2850 → 5%; C: 4000/3650 → 350 kWh y 8.75%, no 12.5%.

## 5. Política inicial de calidad (propuesta conservadora)
- `VALID`: datos requeridos completos y consistentes según criterio confirmado. Un medidor de consumo cero con evidencia es válido.
- `INCOMPLETE`: falta macro, lectura/medidor esperado, límites o cobertura. No confundir dato faltante con cero. No emitir balance completo ni crítico definitivo. Un subtotal diagnóstico se identifica aparte y no se mezcla con el oficial.
- `INVALID`: unidad incompatible, dato no finito, identidad conflictiva no resuelta o energía físicamente inadmisible según modelo aprobado. No clasificar.
- `ZERO_INPUT`: macro = 0; si ambos valores son válidos, conservar pérdida absoluta, porcentaje nulo y advertencia si el consumo es positivo; no clasificar por porcentaje.
- `NEGATIVE_RESIDUAL`: si la entrada es positiva y consumo la supera, conservar diferencia/porcentaje negativos y flag de revisión. No truncar a cero; revisar exportación, sincronía o calidad; no marcar como crítico por pérdida positiva.
- Sin medidores asociados: distinguir transformador vacío legítimo confirmado de inventario incompleto; no usar suma vacía como prueba de fraude.
- Circuito con miembros faltantes/inválidos: política estricta inicial de no reportar porcentaje completo si no se cubre toda la población. El caso de macro cero válido puede aportar energía absoluta si es coherente; si consumo > 0 se requiere revisión y no clasificar el circuito hasta resolver. Declarar explicitamente la política definitiva.

## 6. Detección automática — pendiente de criterio docente
Proponer dos parámetros obligatorios de política `loss_threshold_pct` y `consecutive_months`, con comparación `>=` y consecutividad por meses calendario. Clasificar por separado transformadores y circuitos, usando sus propios porcentajes. Un mes no evaluable rompe la racha (no demuestra continuidad). `CRITICAL` si se alcanza el umbral en K meses válidos consecutivos; `WATCH` si supera umbral sin alcanzar racha; `NORMAL` si no supera y es evaluable; `NOT_EVALUABLE` si falta información. Para fixtures usar 15% y 3 meses **solo como ejemplo**, no como requisito oficial. Umbrales de producción/entrega deben ser aprobados y registrados en la salida.

R7 llama pérdidas no técnicas al residual solicitado, pero el balance por sí mismo puede contener pérdidas técnicas, errores de medición, desfases o exportación. No afirmar hurto confirmado. Reportar detecciones como críticos según indicador R7, para investigación.

## 7. Firmas lógicas para biblioteca Java

```text
normalizeMonthlyEnergy(device, observations, window, qualityPolicy) -> MonthlyEnergy
balanceTransformer(transformer, month, macroEnergy, expectedSmartEnergies, policy) -> BalanceResult
balanceCircuit(circuit, month, expectedTransformerBalances, policy) -> BalanceResult
classifySeries(orderedMonthlyBalances, criticalityPolicy) -> ClassifiedBalance[]
```

Resultados incluyen `entity_type`, `entity_id`, `month`, `macro_kwh`, `smart_kwh`, `loss_kwh`, `loss_pct` nullable, `quality_status`, `quality_flags`, `expected_count`, `observed_count`, `classification`, `data_version`, `policy_version`. Reglas para nulos y orden estable se acuerdan en integración. Normalización puede ser módulo puro de streaming o responsabilidad del adaptador, pero debe existir una sola semántica compartida y testeada.

## 8. Precisión y paralelismo
Propuesta Java: BigDecimal o enteros de escala fija con escala basada en precisión de fuente, política de redondeo documentada, redondear para presentación al final y no antes de clasificar. Si el contrato de entrada usa double/float, definir tolerancia absoluta/relativa y orden estable o suma compensada. No usar comparación de porcentajes redondeados para criticidad. Particiones son disjuntas por transformador/mes (o bloques por dispositivo con límites correctos); reducción combina energías y flags, nunca promedios de porcentajes. Detectar duplicados de partición y faltantes antes de consolidar. Clasificar rachas únicamente después de ordenar todos los meses de cada entidad. El núcleo es determinista y no crea threads.

## Implementación Java
Usar tipos de dominio inmutables (records si la versión JDK confirmada los admite), YearMonth para el período, Instant para instantes y ZoneId para límites locales. BigDecimal creado desde representación decimal de fuente, con política explícita para divisiones no exactas; comparar criticidad sin redondeo de presentación (multiplicación cruzada cuando macro > 0). Evitar estado mutable global, parallelStream, ExecutorService e imports Ice/JDBC dentro del núcleo. Los workers distribuidos pueden usar la misma biblioteca mediante llamadas Java locales; sus DTO Slice se mapean en el borde.

### Implementación local T05
`TransformerMonthlyBalanceCalculator` implementa el balance mensual puro de un transformador a partir de energías ya normalizadas, una instantánea topológica, una `R7Policy` explícita y una `ZoneId` explícita. Suma Smart Meters en orden estable con `BigDecimal`, conserva sin redondeo el residual `macro − consumo` y calcula el porcentaje como `100 × residual / macro`, redondeado únicamente a la escala y modo indicados por la política. No realiza clasificación: el resultado permanece `NOT_EVALUABLE` hasta T07.

La implementación aplica el manejo provisional de faltantes, cobertura, entradas inválidas, topología temporal y límites mensuales descrito en 17. Una población esperada vacía requiere evidencia explícita para producir un diagnóstico `EMPTY_POPULATION`; sin ella queda incompleta. La API y su estado de aprobación permanecen sujetos a revisión de P3/P4. La evidencia de AT-14 y AT-15 está en `09-testing.md` y `10-pendientes-trazabilidad.md`; T06–T08 no forman parte de esta implementación.

### Implementación local T06
`CircuitMonthlyBalanceCalculator` recibe `CircuitBalanceInput`, una `TopologySnapshot`, una `R7Policy` y una `ZoneId`; ofrece además una sobrecarga ligada a un `R7Request`, que verifica rango mensual, versión de normalización y pertenencia de cada fila al request antes de delegar. Calcula cada miembro con `TransformerMonthlyBalanceCalculator` de T05 y agrega sus energías en orden estable. La pérdida del circuito se obtiene de las sumas de inyección y consumo; el porcentaje se calcula una vez con la política explícita. Nunca promedia los porcentajes de transformador. Propaga flags y estados no evaluables y no publica subtotales como un balance oficial completo.

La pertenencia esperada de transformadores debe coincidir con el inventario del circuito en la topología suministrada. La falta de un miembro esperado o un resultado incompleto impide publicar totales; conflictos de pertenencia producen `INVALID`. Un macro cero total conserva la pérdida y deja el porcentaje nulo; una anomalía o un miembro no evaluable que requiera revisión deja el resultado en `REVIEW_REQUIRED`. El circuito vacío y sin evidencia de energía queda incompleto. El resultado no clasifica criticidad: permanece `NOT_EVALUABLE` hasta T07. La consolidación sigue siendo la propuesta provisional de P2-R7-POLICY-01 v0.1 y requiere confirmación externa, incluida la frontera del circuito/macromedidor de cabecera.

### Implementación local T07

`EnergyClassificationService.classify(R7Result, R7Request)` aplica la misma reducción cronológica por `YearMonth` a balances mensuales de transformador y circuito, sin mantener estado entre llamadas. Usa la política y la topología versionadas del request; valida que coincidan `dataVersion`, `topologyVersion`, `normalizationPolicyVersion`, `policyVersion`, rango y zona del resultado. Una fila que identifica una entidad ajena o un transformador asociado a otro circuito se rechaza para evitar mezclar poblaciones.

El servicio recorre todos los meses del rango para cada entidad topológica. Un resultado ausente se representa explícitamente como `INCOMPLETE` con `COVERAGE_UNKNOWN` y `NOT_EVALUABLE`; cualquier estado no evaluable reinicia la racha. `VALID`, macro positivo, pérdida no negativa y ausencia de flags que exigen revisión son requisitos para clasificar. Para comparar, usa `100 × lossKwh >= lossThresholdPct × macroKwh` con `BigDecimal` exacto; no consulta `lossPct`, porque ese valor es de presentación y puede estar redondeado. Los meses consecutivos cruzan diciembre/enero naturalmente. Las filas resultantes preservan energías, estado y flags originales; solo cambia `classification`.

Los umbrales y la cantidad de meses siguen siendo parámetros obligatorios explícitos de P2-R7-POLICY-01 v0.1 y no defaults oficiales. El resultado `CRITICAL` describe exclusivamente la criticidad del indicador energético para investigación, no confirma fraude. La evidencia de AT-17, compatibilidad y pruebas está en `09-testing.md` y `10-pendientes-trazabilidad.md`; la API Java sigue pendiente de aceptación de P3/P4.

### Implementación local T08

`MonthlyEnergyNormalizer.normalize(NormalizationRequest)` procesa una partición acotada por dispositivo y mes. Recibe observaciones Java independientes del formato físico, `YearMonth`, `ZoneId`, topología/versiones y semántica de fuente explícitas. Retorna `NormalizationResult` con una fila `MonthlyEnergy` por asociación temporal, cobertura, estado y flags, además de observaciones rechazadas y razones de rechazo. No lee CSV ni almacena el año completo.

Se implementaron diferencias de contadores acumulados (nunca suma de lecturas), suma de intervalos únicos completamente atribuibles, integración de intervalos de potencia media, integración de muestras instantáneas solamente con método/cadencia máxima explícitos (`LEFT_HOLD` o interpolación lineal), y agregados mensuales únicamente con evidencia de integridad y atribución a una asociación que cubra el mes. Wh/W se convierten exactamente a kWh/kW; la integración temporal usa `BigDecimal` con `DECIMAL128` solo para divisiones no terminantes. Los límites mensuales se calculan desde `YearMonth` en la zona explícita.

Reset y rollover requieren evidencia expresa. Un reset solo se segmenta en el caso modelado por evidencia de lecturas antes/después en el mismo instante; cualquier transición no resuelta mantiene la medición no evaluable. Un rollover requiere módulo conocido, contador dentro del módulo y cantidad explícita acotada por la política. No se interpolan contadores, no se dividen intervalos energéticos que cruzan mes/asociación, no se imputan faltantes y una asociación sin atribución suficiente no recibe energía estimada. Registros idénticos se deduplican; contradicciones, solapamientos, unidad incompatible y energía negativa no producen totales válidos.

AT-12/13 tienen evidencia sintética ejecutada; AT-18/19 quedan cubiertos solo en el núcleo local (sin baseline externo); la validación con el CSV real sigue bloqueada por B04. El cambio de API de T08 es nuevo y aún requiere revisión de P3/P4. T05 consume una fila por medidor/transformador/mes; si un Smart Meter cambia de asociación dentro del mismo transformador en el mes, T05 mantiene `BOUNDARY_UNALLOCATED`, pues no agrega varias filas de un dispositivo. Si cambia de transformador, la normalización produce una fila por asociación para que cada balance se construya por separado. El reemplazo de macromedidor dentro del mes no se consolida por T05 y se mantiene no evaluable. Ver evidencias exactas y límites en `09-testing.md` y `10-pendientes-trazabilidad.md`.

## Ruta incremental de alto volumen (REM-02)

Para históricos grandes, P3/P4 deben crear una sola `TopologyIndex` y un `R7ProcessingContext` por conjunto coherente de versiones/rango. Normalizar con `context.normalize(deviceId, meterKind, month, sourcePolicy, observations)` en particiones dispositivo-mes. La procedencia opaca conserva DataVersion, snapshot topológico exacto, NormalizationPolicyVersion, periodo, zona y R7Policy; no reconstruir `NormalizationResult` manualmente.

Al terminar un mes, reunir únicamente sus `NormalizationResult`. Para calcular la población completa de transformadores, llamar una vez a `context.balanceTransformers(month, partitions)`; para la población completa de circuitos, llamar una vez a `context.balanceCircuits(month, partitions)`. Ambas rutas validan y agrupan las filas del mes una sola vez y retornan resultados ordenados por ID. `context.balanceTransformer(...)` y `context.balanceCircuit(...)` quedan para consultas unitarias. Cada ruta valida procedencia, rechaza duplicados e incompatibilidades y mantiene incompleto el balance si faltan entradas esperadas o cobertura. Las agrupaciones son temporales y se descartan al retornar; el contexto no guarda filas anuales.

Para clasificación, mantener un `R7ClassificationCursor` por entidad y entregar `TransformerBalancePartition` o `CircuitBalancePartition` en orden mensual. Cada paso retorna el balance clasificado y un nuevo cursor inmutable con el contador de racha. Los meses faltantes deben representarse explícitamente con `context.missingTransformer(...)`/`missingCircuit(...)` y clasificarse; el cursor rechaza saltos, orden inverso, mezcla de contextos y doble consumo. Así se conserva cobertura, calidad y continuidad sin materializar la serie anual. El consumidor puede emitir cada resultado conforme lo recibe; P3 puede recorrer secuencialmente y P4 puede usar el mismo núcleo desde su estrategia de ejecución, manteniendo cada serie temporal ordenada. Esta API no incluye despacho, persistencia ni paralelismo.

`R7Request.fromNormalizationResults(...)` y `EnergyClassificationService.classify(R7Result, R7Request)` siguen disponibles para compatibilidad e integración sencilla, pero materializan las filas y series del rango en memoria; no son la ruta recomendada para el histórico anual. Los constructores anteriores de `R7Request` y `NormalizationRequest` siguen publicados. Ambos records incorporan `topologyIndex` como nuevo componente/campo canónico: reflexión sobre componentes, `equals`/`hashCode`/`toString` y llamadas al constructor canónico previo requieren recompilación/adaptación. Los overloads anteriores preservan sus descriptores JVM; para procesar particiones a escala, usar el constructor compartido con índice o `R7ProcessingContext`.

La ruta legacy `R7Request.fromNormalizationResults` compara el snapshot, zona, versión de política R7 y mínimo de cobertura; permite que los parámetros de umbral/racha/redondeo de clasificación difieran de la política utilizada al normalizar porque esos campos no cambian la normalización. `R7ProcessingContext` requiere la R7Policy completa idéntica para todo su procesamiento incremental.

## Propiedad F6
P2 entrega el JAR, contrato Java, pruebas de exactitud y comparador de resultados exportados. P3 integra y ejecuta R7 secuencialmente; P4 integra y ejecuta R7 distribuido, incluyendo particiones, despacho, workers, reducción y gestión de faltantes/duplicados en ejecución. El núcleo puede validar entradas y proporcionar funciones de agregación puras; no contiene orquestación ni modifica módulos ajenos.


## Trazabilidad F7 y frontera C8
CRC-08 (p. 11) confirma el cálculo de todos los circuitos y transformadores por mes del año piloto, comparando inyección del macromedidor contra consumo de medidores asociados. `ICalculoBalanceEnergetico` es la interfaz funcional provista por C8; `IConsultaHistorica` (C4) e `IConsultaTopologia` (C6) son requeridas. La biblioteca Java recibe datos normalizados y asociaciones como valores/iteradores definidos con consumidores; no implementa las consultas remotas, C9, ni un servicio central. Las firmas Java concretas y políticas de calidad están propuestas en T03/17, todavía sujetas a aprobación. La estimación residual no separa por sí sola pérdidas técnicas de fraude confirmado.

## Procedencia en el flujo T08 → R7 (REM-01 / AUD-04)

La ruta de integración recomendada conserva los sobres `NormalizationResult` emitidos por `MonthlyEnergyNormalizer` hasta crear la entrada de clasificación mediante `R7Request.fromNormalizationResults(...)`. Cada resultado lleva `NormalizationProvenance`, token opaco e inmutable enlazado con versiones, dispositivo/tipo, período, filas, rechazos y conteos. La fábrica verifica que todos los sobres tengan evidencia verificable, que sus `DataVersion`, versión de topología y política de normalización coincidan con el request, que sus períodos estén dentro del rango, que no haya particiones repetidas y que las filas aplanadas sean exactamente las asociadas a los sobres.

Los constructores públicos previos se conservan para compatibilidad; el `R7Request` creado directamente desde filas declara `hasVerifiedNormalizationProvenance() == false` y no brinda esa garantía. Migración: retener los resultados originales del normalizador y llamar a la fábrica recomendada. P3/P4 no se modifican en REM-01. El token enlaza metadatos declarados y resultado normalizado dentro de la JVM; no autentica por sí mismo el contenido externo que originó `DataVersion`. Ver detalles, pruebas de fallo previo, impacto de record/API y límite pendiente en [`auditoria/09-remediacion-funcional.md`](auditoria/09-remediacion-funcional.md).

La clasificación T07 solo evalúa un balance si su cobertura es conocida y alcanza `R7Policy.minimumCoverageFraction`; un mes que no cumple resulta `NOT_EVALUABLE` y rompe la racha, tanto para transformadores como para circuitos. Los residuos negativos permanecen con signo y no se representan como `VALID/NORMAL`: requieren estado/flags de revisión según P2-R7-POLICY-01 v0.1.

## Guía de consumo y compatibilidad — REM-03

La guía de integración ejecutable para P3/P4 está en [`auditoria/12-guia-integracion-r7.md`](auditoria/12-guia-integracion-r7.md). La ruta de gran volumen debe compartir `TopologyIndex`/`R7ProcessingContext`, retener solo filas de un mes, validar cada `NormalizationResult`, balancear y avanzar un cursor por entidad sin saltar meses. `R7Request.fromNormalizationResults(...)` conserva y verifica procedencia para el flujo batch; los constructores desde filas son legacy sin esa garantía.

La API incremental de clasificación y sus particiones están ligadas por identidad a un contexto JVM; no son contrato serializable. P4 puede mantener la serie de una entidad en una ejecución de contexto estable. Si la ejecución requiere enviar continuación o procedencia entre JVM, se debe acordar primero con los equipos un contrato versionado, sin reconstruir el estado de racha. Los records `R7Request` y `NormalizationRequest` mantienen overloads anteriores específicos; la lista de componentes y el constructor canónico han cambiado, por lo que igualdad, reflexión, `toString`, serialización y desestructuración no son plenamente compatibles. Remediación y límites: `auditoria/11-remediacion-documentacion.md`, `13-matriz-cierre-hallazgos.md` y `14-veredicto-local-r7.md`.
### Nota precisa de compatibilidad de records

Además de los cambios de `R7Request` y `NormalizationRequest`, `NormalizationResult` agregó `provenance` como componente record. Conserva el overload constructor previo que no entrega procedencia, pero esa instancia no puede entrar a la ruta recomendada `fromNormalizationResults`. P3/P4 deben considerar los tres tipos al revisar canonical constructors, serializadores, reflexión, igualdad y esquemas; los constructores sobrecargados no hacen compatible el wire format.