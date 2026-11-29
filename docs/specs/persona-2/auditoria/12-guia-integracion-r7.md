# Guía de integración del núcleo R7 para P3 y P4

**Propiedad:** P2 mantiene esta biblioteca matemática y sus contratos. P3 integra la ejecución secuencial desde el monolito. P4 coordina la ejecución distribuida y sus estrategias de ejecución. Esta guía define consumo del núcleo; no implementa coordinación, workers, transporte, persistencia ni paralelismo.

## Artefacto y compilación local

Desde la raíz del repositorio, P3/P4 pueden instalar el artefacto localmente:

```shell
mvn -f src/analitica-comun/pom.xml clean install
```

Las coordenadas exactas son `edu.icesi.smartgrid.ami:analitica-comun:0.1.0-SNAPSHOT`. El consumidor Maven declara:

```xml
<dependency>
  <groupId>edu.icesi.smartgrid.ami</groupId>
  <artifactId>analitica-comun</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

La compilación requiere Java 21. La biblioteca no requiere servicios ni dependencias productivas externas. El ejemplo completo de abajo es código ejecutable: vive en `src/analitica-comun/src/test/java/edu/icesi/smartgrid/ami/analitica/r7/R7IntegrationGuideExample.java`, y `R7IntegrationGuideExampleTest` lo compila y ejecuta durante `mvn -f src/analitica-comun/pom.xml verify`.

## Ejemplo Java completo

El ejemplo normaliza tres meses para un transformador, valida procedencia, calcula por transformador y circuito, clasifica en modo batch y por particiones, mantiene una racha entre meses, representa explícitamente febrero ausente y rechaza duplicados o una versión de datos relabelada. Los valores son sintéticos; sirven para explicar el contrato, no para afirmar semántica o umbrales oficiales.

```java
package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Complete executable sample mirrored by auditoria/12-guia-integracion-r7.md. */
public final class R7IntegrationGuideExample {
    private static final DataVersion DATA = new DataVersion("synthetic-integration-v1");
    private static final TopologyVersion TOPOLOGY_VERSION = new TopologyVersion("topology-v1");
    private static final NormalizationPolicyVersion NORMALIZATION =
            new NormalizationPolicyVersion("normalization-v0.1");
    private static final YearMonth JAN = YearMonth.of(2025, 1);
    private static final YearMonth MAR = JAN.plusMonths(2);
    private static final ZoneId ZONE = ZoneId.of("UTC");
    private static final MeterId MACRO = new MeterId("M-MACRO");
    private static final MeterId SMART = new MeterId("M-SMART");
    private static final TransformerId TRANSFORMER = new TransformerId("T-1");
    private static final CircuitId CIRCUIT = new CircuitId("C-1");
    private static final R7Policy POLICY = new R7Policy(new R7PolicyVersion("r7-policy-v0.1"),
            BigDecimal.ONE, new BigDecimal("10"), 2, 6, RoundingMode.HALF_EVEN);
    private static final EnergyNormalizationPolicy SOURCE_POLICY = new EnergyNormalizationPolicy(
            NORMALIZATION, NormalizationStrategy.MONTHLY_AGGREGATE,
            EnergySourceUnit.KILOWATT_HOUR, Optional.empty(), Optional.empty());

    private R7IntegrationGuideExample() { }

    public static void main(String[] args) { run(); }

    public static void run() {
        TopologySnapshot topology = topology();
        TopologyIndex index = TopologyIndex.forSnapshot(topology);
        R7ProcessingContext context = new R7ProcessingContext(DATA, TOPOLOGY_VERSION,
                NORMALIZATION, JAN, MAR, ZONE, topology, index, POLICY);
        runBatch(context, topology);
        runStreaming(context);
        runMissingMonth(context);
    }

    private static void runBatch(R7ProcessingContext context, TopologySnapshot topology) {
        List<NormalizationResult> allPartitions = new ArrayList<>();
        for (YearMonth month = JAN; !month.isAfter(MAR); month = month.plusMonths(1)) {
            allPartitions.addAll(normalizeMonth(context, month));
        }
        R7Request request = R7Request.fromNormalizationResults(DATA, TOPOLOGY_VERSION,
                NORMALIZATION, JAN, MAR, ZONE, topology, allPartitions, POLICY);
        require(request.hasVerifiedNormalizationProvenance(), "verified provenance required");

        List<TransformerMonthlyBalance> transformers = new ArrayList<>();
        List<CircuitMonthlyBalance> circuits = new ArrayList<>();
        for (YearMonth month = JAN; !month.isAfter(MAR); month = month.plusMonths(1)) {
            YearMonth requestedMonth = month;
            List<NormalizationResult> monthRows = allPartitions.stream()
                    .filter(result -> result.month().equals(requestedMonth)).toList();
            transformers.add(context.balanceTransformers(month, monthRows).getFirst().balance());
            circuits.add(context.balanceCircuits(month, monthRows).getFirst().balance());
        }
        R7Result raw = new R7Result(DATA, TOPOLOGY_VERSION, NORMALIZATION,
                POLICY.policyVersion(), ZONE, JAN, MAR, transformers, circuits);
        R7Result classified = new EnergyClassificationService().classify(raw, request);
        require(classified.transformerBalances().get(0).classification() == EnergyClassification.WATCH,
                "first above-threshold month starts a streak");
        require(classified.transformerBalances().get(1).classification() == EnergyClassification.CRITICAL,
                "second above-threshold month reaches the sample streak");

        expectRejected(() -> R7Request.fromNormalizationResults(new DataVersion("other-data"),
                        TOPOLOGY_VERSION, NORMALIZATION, JAN, MAR, ZONE,
                        topology, allPartitions, POLICY),
                "normalized rows cannot be relabeled with another data version");
    }

    private static void runStreaming(R7ProcessingContext context) {
        R7StreamingClassifier classifier = new R7StreamingClassifier();
        R7ClassificationCursor transformerCursor = classifier.startTransformer(context, TRANSFORMER);
        R7ClassificationCursor circuitCursor = classifier.startCircuit(context, CIRCUIT);
        int monthIndex = 0;
        for (YearMonth month = JAN; !month.isAfter(MAR); month = month.plusMonths(1), monthIndex++) {
            List<NormalizationResult> monthRows = normalizeMonth(context, month);
            R7ClassifiedPartition<TransformerMonthlyBalance> transformerStep = classifier.classify(
                    context.balanceTransformer(TRANSFORMER, month, monthRows), transformerCursor);
            R7ClassifiedPartition<CircuitMonthlyBalance> circuitStep = classifier.classify(
                    context.balanceCircuit(CIRCUIT, month, monthRows), circuitCursor);
            EnergyClassification expected = monthIndex == 0
                    ? EnergyClassification.WATCH : EnergyClassification.CRITICAL;
            require(transformerStep.balance().classification() == expected,
                    "transformer streak must continue across streaming calls");
            require(circuitStep.balance().classification() == expected,
                    "circuit streak must continue across streaming calls");
            transformerCursor = transformerStep.nextCursor();
            circuitCursor = circuitStep.nextCursor();
            // monthRows become unreachable here before the next month is normalized.
        }
        require(transformerCursor.isComplete() && circuitCursor.isComplete(), "all months must be consumed");
    }

    private static void runMissingMonth(R7ProcessingContext context) {
        R7StreamingClassifier classifier = new R7StreamingClassifier();
        R7ClassificationCursor cursor = classifier.startTransformer(context, TRANSFORMER);
        List<NormalizationResult> januaryRows = normalizeMonth(context, JAN);
        R7ClassifiedPartition<TransformerMonthlyBalance> january = classifier.classify(
                context.balanceTransformer(TRANSFORMER, JAN, januaryRows), cursor);
        cursor = january.nextCursor();
        R7ClassifiedPartition<TransformerMonthlyBalance> february = classifier.classify(
                context.missingTransformer(TRANSFORMER, JAN.plusMonths(1)), cursor);
        cursor = february.nextCursor();
        List<NormalizationResult> marchRows = normalizeMonth(context, MAR);
        R7ClassifiedPartition<TransformerMonthlyBalance> march = classifier.classify(
                context.balanceTransformer(TRANSFORMER, MAR, marchRows), cursor);
        require(february.balance().classification() == EnergyClassification.NOT_EVALUABLE,
                "a missing month is not evaluable");
        require(march.balance().classification() == EnergyClassification.WATCH,
                "missing data resets the streak");

        List<NormalizationResult> januaryPartitions = normalizeMonth(context, JAN);
        expectRejected(() -> context.balanceTransformer(TRANSFORMER, JAN,
                        List.of(januaryPartitions.getFirst(), januaryPartitions.getFirst())),
                "duplicate device-month partitions must be rejected");
    }

    private static List<NormalizationResult> normalizeMonth(R7ProcessingContext context, YearMonth month) {
        String smartKwh = switch (month.getMonthValue()) {
            case 1 -> "80";
            case 2 -> "70";
            default -> "60";
        };
        return List.of(normalize(context, MACRO, MeterKind.TRANSFORMER_MACRO_METER,
                        month, "100", "macro-" + month),
                normalize(context, SMART, MeterKind.SMART_METER, month,
                        smartKwh, "smart-" + month));
    }

    private static NormalizationResult normalize(R7ProcessingContext context, MeterId meter,
                                                 MeterKind kind, YearMonth month,
                                                 String kwh, String recordId) {
        return context.normalize(meter, kind, month, SOURCE_POLICY,
                List.of(new MonthlyAggregate(meter, month, new BigDecimal(kwh),
                        EnergySourceUnit.KILOWATT_HOUR, recordId, true)));
    }

    private static TopologySnapshot topology() {
        return new TopologySnapshot(TOPOLOGY_VERSION, List.of(new Circuit(CIRCUIT)),
                List.of(new Transformer(TRANSFORMER, CIRCUIT)), List.of(new MacroMeter(MACRO)),
                List.of(new SmartMeter(SMART, ConsumerProfile.RESIDENTIAL)), List.of(
                association("A-M", MACRO, MeterKind.TRANSFORMER_MACRO_METER),
                association("A-S", SMART, MeterKind.SMART_METER)));
    }

    private static TopologyAssociation association(String id, MeterId meter, MeterKind kind) {
        return new TopologyAssociation(new AssociationId(id), meter, kind, TRANSFORMER,
                Instant.parse("2020-01-01T00:00:00Z"), Optional.empty());
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private static void expectRejected(Runnable action, String message) {
        try {
            action.run();
            throw new IllegalStateException(message);
        } catch (IllegalArgumentException expected) {
            // The boundary rejected incompatible or duplicate input.
        }
    }
}
```

## Cómo adaptar el flujo

### Índices y normalización

Construya una instancia inmutable `TopologySnapshot` de la versión concreta y cree una vez `TopologyIndex.forSnapshot(snapshot)`. Pase ambas mismas instancias al constructor de `R7ProcessingContext`; el contexto las valida y `normalize(...)` reutiliza ese índice en cada dispositivo/mes. No reconstruya el snapshot o el índice dentro del ciclo por medidor.

El ejemplo usa `MonthlyAggregate` porque su semántica es explícita. Para telemetría de otra forma, el productor debe elegir una estrategia compatible (`CumulativeReading`, `IntervalEnergyReading`, `PowerIntervalReading` o `PowerSample`), unidad y parámetros; entregue únicamente las observaciones de un dispositivo y mes, además de las lecturas de frontera que la estrategia necesite para estimar cobertura/delta. Una falta de ancla se conserva como cobertura incompleta, no se rellena con energía inventada.

### Balance integral o mensual

Para volúmenes pequeños y consumidores batch, conserve `NormalizationResult` de las particiones y use `R7Request.fromNormalizationResults(...)`. Construya `R7Result` con balances del mismo rango/versiones y clasifique con `EnergyClassificationService`. Esta ruta mantiene compatibilidad con contratos previos, pero materializa filas del periodo completo.

Para grandes históricos, use `R7ProcessingContext` por todo el rango, pero procese un mes a la vez: obtenga todas las particiones de dispositivos de ese mes, calcule `balanceTransformers(month, partitions)` y `balanceCircuits(month, partitions)`, consuma y libere esas filas antes del siguiente mes. No combine años/versiones en el mismo contexto. La API rechaza particiones repetidas `(medidor, tipo, mes)`; el consumidor debe asignar cada fila a exactamente una partición.

### Clasificación, continuidad y meses faltantes

`R7StreamingClassifier.startTransformer(context, id)` y `startCircuit(context, id)` crean cursores independientes. Después de clasificar cada mes, conserve en memoria el `nextCursor` para el siguiente fragmento del mismo flujo y entidad. Los cursores y las particiones de balance son objetos en memoria ligados por identidad a una instancia de `R7ProcessingContext`; no implementan un contrato de serialización ni pueden continuar en otra JVM. Al procesar por bloques dentro de esa misma ejecución, pase el cursor previo; no inicie uno nuevo por partición si se debe conservar una racha.

Para P4, la forma compatible hoy es asignar todos los meses de una entidad a una ejecución con contexto estable (por ejemplo, afinidad por entidad) y distribuir entre ejecuciones entidades independientes u otro trabajo que no requiera trasladar el cursor. Si se requiere mover meses de una entidad entre JVM/procesos, queda pendiente acordar con P2/P3 un contrato de continuación/procedencia serializable, versionado y verificable. No reconstruya ni invente el estado de racha.

Por cada mes sin dato, clasifique `context.missingTransformer(id, month)` o `missingCircuit(...)`. El estado es incompleto, la clasificación `NOT_EVALUABLE`, y la racha se reinicia. Si se omite un mes, el cursor rechaza el siguiente mes en vez de clasificar prematuramente una serie que no tenga continuidad demostrada.

No cierre ni publique un resultado “completo” con cobertura desconocida. Para el batch, el clasificador completa meses/entidades ausentes como `NOT_EVALUABLE`; para el streaming, la aplicación debe recorrer el rango hasta que el cursor indique `isComplete()`.

## Versiones, estados y flags

Los resultados llevan `DataVersion`, `TopologyVersion`, `NormalizationPolicyVersion` y `R7PolicyVersion`, junto con zona y rango en el sobre R7. En la ruta recomendada, `fromNormalizationResults` comprueba procedencia emitida por el normalizador contra versiones, política, cobertura mínima, zona, periodo y la instancia exacta del snapshot. No se debe crear una etiqueta `DataVersion` nueva para envolver filas existentes.

Estados resumidos:

| Estado / clasificación | Lectura operativa |
| --- | --- |
| `VALID` + clasificación evaluable | Datos balanceables con cobertura y calidad aceptables según la política indicada. |
| `INCOMPLETE` o `INVALID` | No hay base suficiente para clasificación normal/alerta; revisar flags y rechazos. |
| `REVIEW_REQUIRED` o flag `NEGATIVE_RESIDUAL` | Se preserva el residuo negativo para revisión; no es `NORMAL`. |
| `ZERO_MACRO` | Porcentaje no interpretable con denominador cero; no imputar porcentaje. |
| `NOT_EVALUABLE` | Mes ausente, cobertura no conocida/insuficiente u otra condición de calidad; interrumpe la racha. |

El resultado de normalización expone `rejectedObservations()` con registro origen y razón, `qualityFlags()`, estado y cobertura. Preserve esos metadatos al persistir/traducir resultados. Las flags son enums sin orden semántico; no use `ordinal()`.

## Migración de las APIs previas y compatibilidad

- Cambie construcciones manuales de `R7Request` desde filas por `R7Request.fromNormalizationResults(...)` para obtener verificación de procedencia.
- Cambie creación repetida de `NormalizationRequest` por `R7ProcessingContext.normalizationRequest(...)` o `context.normalize(...)` con un `TopologyIndex` compartido.
- Sustituya acopio anual en memoria por las APIs mensuales de `R7ProcessingContext` y continúe cada serie con el cursor inmutable.
- Los constructores históricos públicos de `R7Request`, `NormalizationRequest` y `NormalizationResult` se conservan; también hay constructores con índice reutilizable donde aplica.
- Esos tipos son Java records: `R7Request` incorporó componentes `normalizationProvenance` y `topologyIndex`; `NormalizationRequest`, `topologyIndex`; `NormalizationResult`, `provenance`. Cambiaron la lista de componentes y el constructor canónico. Los overloads conservan ciertas llamadas fuente/binarias, pero **no** preservan equivalencia de reflexión, `equals`/`hashCode`, `toString`, serialización que dependa de componentes ni patrones de deconstrucción. Los consumidores P3/P4 deben volver a compilar y revisar mapeadores, serializers, esquemas JSON y usos reflexivos antes de actualizar el artefacto. No se promete compatibilidad de wire format.

La procedencia prueba coherencia del sobre en la JVM; no es firma criptográfica ni certifica el origen externo. Política, fórmula, rollover, cobertura real y perfil del dataset continúan condicionados a decisiones/evidencia fuera de P2.

## Responsabilidades de integración

- **P2:** evolución del núcleo matemático R7 y de los contratos comunes; mantiene determinismo, precisión, calidad y pruebas locales.
- **P3:** ejecución secuencial del núcleo desde el monolito, adquisición de particiones y persistencia/traducción de resultados conforme a contratos aprobados.
- **P4:** coordinación y estrategias distribuidas; cada partición usa las mismas versiones/contratos y cursors/versiones se gestionan por entidad, sin duplicar o mezclar rangos.

AT-18/AT-19 requieren la validación externa indicada en la trazabilidad. Esta guía y su fixture prueban el consumo de la biblioteca local, no la integración real del monolito/worker ni el rendimiento comparativo distribuido.
