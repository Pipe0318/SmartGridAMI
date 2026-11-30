# Analítica común R7 — Persona 2

`analitica-comun` es la biblioteca Java pura que implementa el núcleo matemático y los contratos de entrada/salida de R7. Recibe dominio, topología, observaciones versionadas y políticas explícitas; produce energía mensual normalizada, balances y clasificaciones con cobertura y calidad visibles. No carga archivos ni coordina trabajos.

La implementación local cubre T04–T08: modelos de dominio, balances mensuales por transformador y circuito, clasificación por rachas, normalización source-neutral y procesamiento acotado por particiones. Esta condición técnica no equivale a la aceptación del sistema: siguen pendientes la validación de la fuente docente (B04), las decisiones oficiales de política (B05), la revisión de contrato de P3/P4 y la evidencia de AT-18/AT-19 en consumidores externos.

## Requisitos

- JDK 21 (`maven.compiler.release=21`; verificado con Java 21.0.4).
- Apache Maven; verificación ejecutada con Maven 3.9.16.
- Apache Maven coordinates: `edu.icesi.smartgrid.ami:analitica-comun:0.1.0-SNAPSHOT`.
- Única dependencia declarada: JUnit Jupiter 5.12.2 con alcance `test`; no hay dependencias productivas externas.

## Arquitectura y paquetes

El código público vive en `edu.icesi.smartgrid.ami.analitica.r7`. Las clases se agrupan por responsabilidad dentro de ese paquete:

- Dominio/versiones: `TopologySnapshot`, `TopologyAssociation`, entidades e identificadores, `DataVersion`, `TopologyVersion` y versiones de políticas.
- Normalización: observaciones y unidades, `NormalizationRequest`, `MonthlyEnergyNormalizer`, `NormalizationResult`, `MonthlyEnergy` y procedencia verificable.
- Balance: `TransformerBalanceInput`, `TransformerMonthlyBalanceCalculator`, `CircuitBalanceInput` y `CircuitMonthlyBalanceCalculator`.
- Clasificación: `EnergyClassificationService`, `EnergyClassification`, `R7Policy` y cursor de clasificación incremental.
- Rendimiento/particiones: `TopologyIndex`, `R7ProcessingContext`, particiones de balance y `R7StreamingClassifier`.
- Sobre batch compatible: `R7Request` y `R7Result`.

Los modelos de datos son inmutables. Los cálculos usan `BigDecimal`; no convierten pérdida negativa a cero ni a valor absoluto. No se emplean red, Ice, base de datos, persistencia, brokers, workers ni mecanismos propios de paralelización.

## Flujo R7 implementado

### Normalización mensual

`MonthlyEnergyNormalizer` procesa un único medidor y mes por solicitud. Las estrategias declaradas son `CUMULATIVE_COUNTER`, `INTERVAL_ENERGY`, `POWER_INTERVAL`, `POWER_SAMPLES` y `MONTHLY_AGGREGATE`. Unidades, política de rollover, muestreo y zona horaria se pasan explícitamente; la biblioteca no infiere semántica a partir de la magnitud del valor.

El resultado `NormalizationResult` conserva filas, observaciones rechazadas, razones de rechazo, contadores y una procedencia opaca emitida por la ruta de normalización. `R7ProcessingContext.normalize(...)` construye la solicitud acotada con versiones y topología compartidas.

### Balance por transformador

`TransformerMonthlyBalanceCalculator` calcula `lossKwh = macroKwh - sum(smartKwh)` y el porcentaje según `R7Policy`. La población esperada y observada, la cobertura mínima, los flags y el estado forman parte del resultado. Medidores faltantes o topología conflictiva producen evidencia incompleta o inválida, no energía imputada.

### Consolidación por circuito

`CircuitMonthlyBalanceCalculator` consolida resultados de transformadores de un circuito/mes. Conserva conteos y cobertura; el resultado no crea lecturas ni sustituye la confirmación oficial de la fórmula de circuito.

### Clasificación

`EnergyClassificationService` clasifica series completas desde `R7Request`. `R7StreamingClassifier` aplica la misma decisión mes a mes usando un cursor inmutable por entidad. Las rachas requieren meses consecutivos evaluables; `missingTransformer(...)` y `missingCircuit(...)` representan explícitamente meses sin datos y reinician la racha. No se debe omitir un mes al avanzar el cursor.

## Calidad, estados y valores faltantes

`MonthlyEnergy` diferencia energía cero conocida de energía desconocida (`null`). También expone cobertura conocida/desconocida, `EnergyQualityStatus` y un conjunto inmutable de `QualityFlag`.

Balances usan `BalanceQualityStatus`: `VALID`, `INCOMPLETE`, `INVALID`, `ZERO_MACRO`, `REVIEW_REQUIRED` o `EMPTY_POPULATION`. `EnergyClassification` usa `NORMAL`, `WATCH`, `CRITICAL` y `NOT_EVALUABLE`. Un resultado no evaluable nunca se debe interpretar como normal. Los residuos negativos mantienen su valor matemático y llevan los indicadores/estado de revisión definidos por la política provisional.

Las flags son evidencia, no una escala ordenada ni un catálogo aprobado externamente. Algunos ejemplos: `COVERAGE_INCOMPLETE`, `COVERAGE_UNKNOWN`, `MISSING_MACRO`, `NEGATIVE_RESIDUAL`, `REVIEW_REQUIRED`, `INTERVAL_OVERLAP` y `TOPOLOGY_CONFLICT`. Consumidores deben comparar nombres de enum y condiciones declaradas, no ordinales.

## Topología, índices y determinismo

`TopologySnapshot` valida identificadores y asociaciones temporales semiabiertas `[desde, hasta)`, incluidos conflictos anidados y contiguos válidos. `TopologyIndex.forSnapshot(snapshot)` construye índices inmutables para IDs, agrupaciones y consultas temporales. Su construcción cuesta O(A log A) por ordenamientos y O(A) memoria adicional para `A` asociaciones; consultas por historial exploran los grupos o el árbol de máximo fin y son output-sensitive. Las entidades/filas públicas se ordenan con claves explícitas; no se exponen resultados dependientes del orden accidental de mapas.

Reutilice el mismo `TopologyIndex` para un snapshot inmutable en `R7ProcessingContext` y `NormalizationRequest`. Un índice solo se acepta con la misma instancia exacta del snapshot que lo originó. No hay caché global ni invalidación; al cambiar el snapshot se construye otro índice.

## Procedencia y versiones

`R7Request.fromNormalizationResults(...)` es la ruta batch recomendada. Comprueba que las particiones tengan procedencia emitida por la biblioteca y que coincidan con `DataVersion`, `TopologyVersion`, `NormalizationPolicyVersion`, periodo, topología exacta, zona y política R7. También rechaza particiones repetidas y filas que difieran de sus resultados de normalización. El constructor legacy desde `MonthlyEnergy` se conserva para consumidores anteriores, pero no demuestra procedencia: `hasVerifiedNormalizationProvenance()` es `false` salvo que se proporcione procedencia verificable.

`R7ProcessingContext` realiza validación equivalente para las particiones mensuales antes de balancear. Esa procedencia demuestra consistencia dentro del proceso Java; no autentica el archivo o sistema externo que originó `DataVersion`.

`R7Request`, `NormalizationRequest` y `NormalizationResult` conservan overloads de constructores previos, pero sus componentes de record cambiaron al agregar `normalizationProvenance`, `topologyIndex` o `provenance`. No se garantiza compatibilidad completa de canonical constructor, reflexión, igualdad, serialización o deconstrucción; revise la migración de [la guía para P3/P4](../../docs/specs/persona-2/auditoria/12-guia-integracion-r7.md).

## Procesamiento por particiones

Para históricos grandes, evite acumular el año completo en `R7Request`/`R7Result`. Cree un `R7ProcessingContext` con rango y versiones inmutables; normalice cada dispositivo/mes, conserve temporalmente las particiones de ese mes, llame `balanceTransformers(month, partitions)` y `balanceCircuits(month, partitions)`, y libere las filas al terminar la partición. Para clasificar, mantenga `R7ClassificationCursor` por entidad y consuma cada mes estrictamente en orden, incluidos meses explícitamente faltantes.

El contexto no retiene filas energéticas o balances históricos. La aplicación consumidora sí decide cómo leer y suministrar observaciones; debe conservar las lecturas de frontera requeridas por la estrategia (por ejemplo, anclas de contador) y no enviar el mismo dispositivo/mes dos veces. El cursor mantiene solo contexto, posición y contador de racha. Las particiones de balance quedan vinculadas al contexto exacto que las creó.

El cursor y las particiones son continuaciones en memoria, no un contrato de serialización entre JVM. Para una ejecución distribuida, cada serie temporal de entidad debe permanecer en una ejecución/contexto estable, o los consumidores deben acordar antes un formato versionado de continuación con P2. P3/P4 deben revisar esta frontera además de la compatibilidad de records.

## Política y decisiones provisionales

`R7Policy` exige valores explícitos para cobertura mínima, umbral, duración de racha, escala decimal y modo de redondeo. `EnergyNormalizationPolicy` declara versión, estrategia, unidad y parámetros opcionales de fuente. La política `P2-R7-POLICY-01 v0.1` sigue provisional: límites, semántica docente, política oficial y consolidación de circuito requieren confirmación. No son valores aprobados por el curso ni evidencia de compatibilidad con un CSV no inspeccionado.

## Compilar, probar e instalar para integración local

Desde la raíz del repositorio:

```powershell
mvn -f src/analitica-comun/pom.xml clean verify
mvn -f src/analitica-comun/pom.xml clean install
```

La instalación local publica las coordenadas indicadas en `~/.m2/repository`. Un consumidor Maven local las declara así:

```xml
<dependency>
  <groupId>edu.icesi.smartgrid.ami</groupId>
  <artifactId>analitica-comun</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

La guía [R7 para P3 y P4](../../docs/specs/persona-2/auditoria/12-guia-integracion-r7.md) contiene un ejemplo Java completo, compilado y ejecutado como parte de las pruebas del módulo.

## Preparación streaming de CSV

El paquete `edu.icesi.smartgrid.ami.analitica.dataset` aporta `CsvStreamingReader` y `DatasetCsvProcessor`. Ambos exigen encoding y separador explícitos; la segunda API valida un `CsvColumnMapping` contra el encabezado antes de entregar filas. El mapper convierte una fila a un tipo que el consumidor elija, pasa registros válidos al `CsvOutputBatchConsumer<T>` y envía errores esperados a cuarentena con ruta, número de registro y línea física. `DatasetProcessingSummary` reconcilia filas preparadas/rechazadas y devuelve SHA-256 de los bytes leídos.

Ejemplo de integración (los valores de configuración son externos y los nombres de columna deben venir del CSV real):

```java
CsvColumnMapping mapping = new CsvColumnMapping(Map.of(
        "deviceId", properties.getProperty("telemetry.device.column"),
        "reading", properties.getProperty("telemetry.value.column")));

DatasetProcessingSummary summary = new DatasetCsvProcessor().process(
        Path.of(properties.getProperty("source.telemetry.path")),
        Charset.forName(properties.getProperty("source.charset")),
        properties.getProperty("source.delimiter").charAt(0),
        Integer.parseInt(properties.getProperty("source.batch.size")),
        mapping, Set.of("deviceId", "reading"),
        (row, columns) -> mapToTypedObservation(row, columns),
        preparedBatchSink, quarantineSink);
```

`mapToTypedObservation` es parte del mapeo del dataset, no una inferencia del lector: debe elegir una estrategia existente (`CUMULATIVE_COUNTER`, `INTERVAL_ENERGY`, `POWER_INTERVAL`, `POWER_SAMPLES` o `MONTHLY_AGGREGATE`), unidad, parser temporal y zona con evidencia del diccionario. Errores esperados de conversión se representan con `RecordMappingException`; errores de acceso, charset, sintaxis o esquema detienen el proceso.

Para calcular R7, el consumidor conserva como máximo la partición dispositivo/mes y las observaciones de frontera que requiere su estrategia. Invoca `R7ProcessingContext.normalize`, y al cerrar el mes llama `balanceTransformers` y `balanceCircuits`; libera resultados al terminar esa partición. El paquete no abre conexiones ni implementa checkpoint o persistencia. La preparación específica del dataset docente permanece provisional hasta que haya esquema y semántica verificados; consultar `scripts/datos/README.md` y `docs/specs/persona-2/18-dataset-implementacion.md`.


## Reconciliación de resultados exportados

`R7ResultReconciler.compare(expected, actual, tolerance)` compara versiones, rangos, llaves mensuales de transformador/circuito, valores decimales, cobertura, conteos, estado, flags y clasificación. Informa particiones faltantes o inesperadas y diferencias numéricas sin recalcular ni modificar resultados. P3/P4 pueden adaptar sus resultados exportados a `R7Result`; la reconciliación no demuestra que las fuentes o ejecuciones sean equivalentes si las versiones no coinciden.

`ReferenceBalanceComparator` acepta filas de referencia ya mapeadas con tipo/ID, mes, unidad y valor. Rechaza llaves duplicadas, informa filas faltantes/sobrantes y aplica una tolerancia decimal explícita. Antes de usarlo, el consumidor debe verificar que el CSV de referencia comparte granularidad, unidades, entidad, periodo y topología con R7. El dataset real aún no pudo inspeccionarse; no se declara compatibilidad ni validación anual.

Las pruebas de estas APIs usan oráculos sintéticos y se ejecutan con `mvn -f src/analitica-comun/pom.xml clean verify`. Para consumir la biblioteca desde otros módulos, usar `mvn -f src/analitica-comun/pom.xml clean install` y las coordenadas Maven documentadas arriba.
