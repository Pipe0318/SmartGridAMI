# Política de analítica R7

**ID:** P2-R7-POLICY-01 · **Versión:** 0.1 · **Fecha:** 2026-11-28 · **Estado:** propuesta técnica de T03; parcial y pendiente de aprobación externa.

**Alcance:** contrato lógico y reglas reproducibles para normalizar energía mensual, calcular balances por transformador/circuito y clasificar criticidad energética.

Esta política no describe columnas ni características inferidas del dataset docente. F1/F7 y el enunciado original F9 confirman el cálculo R7 y la relación funcional; F9 confirma que los archivos para verificación/prototipado son CSV estructurados, pero no se encontró el CSV real, su diccionario ni una aprobación de las políticas cuantitativas. Los términos **confirmado**, **propuesto** y **pendiente** distinguen el respaldo de cada decisión. Los ejemplos de este documento son fixtures sintéticos, nunca mediciones reales.

## 1. Respaldo y decisiones

| Elemento | Estado | Base o límite |
|---|---|---|
| Balance mensual de transformadores: energía del macromedidor menos suma de energías de Smart Meters asociados; porcentaje sobre la energía del macromedidor | Confirmado por F1 §2.4.4, F7 CRC-08 y F9 R7 p. 3 | La fórmula es funcional; todavía falta validar las semánticas del CSV histórico y los límites de medición |
| Calcular todos los transformadores y circuitos del período anual; clasificar automáticamente el indicador energético | Confirmado como capacidad por F1/F7 | El umbral y la persistencia no están cuantificados por la fuente |
| R7 como capacidad C8, con C4 (histórico) y C6 (topología) como dependencias externas | Confirmado por F7; límite de propiedad en 14 | P2 propone la biblioteca; P3 la ejecuta secuencialmente y P4 integra la ejecución distribuida |
| Formato del histórico, unidades, cadencia, zona, precisión docente, resets y topología efectiva | Pendiente | No se infiere desde R12 ni desde los fixtures |
| Consolidación de circuito sumando energías de sus transformadores, sin promediar porcentajes | Propuesta P2 v0.1 | Confirmar si existe medición de cabecera y si R7 debe usarla |
| Cobertura completa como condición provisional de evaluación; sin imputación | Propuesta conservadora P2 v0.1 | Ajustar solo mediante decisión explícita y versionada |
| Tipos Java, nombres de paquete, estados, flags, escala de presentación y contexto decimal | Propuesta técnica P2 v0.1 | Contrato de biblioteca sujeto a revisión de P3/P4 y responsable funcional |
| Umbral porcentual y número de meses consecutivos | Configurables; valores productivos pendientes | La biblioteca no provee valores por defecto. Los números en casos de prueba son solo ejemplos sintéticos |

La independencia de T02 se limita al cálculo: T03 no utiliza las firmas, proxies ni el modo de invocación Ice. T02 sigue en estado parcial, pero su aprobación de transporte no es precondición matemática para definir o implementar localmente R7.

## 2. Ventana temporal y energía mensual

La clave lógica del período es `YearMonth`. Para observaciones con instante, la ventana de un mes `m` es semiabierta:

```text
[inicio(m, ZoneId), inicio(m + 1 mes, ZoneId))
```

La zona se entrega explícitamente junto con la versión del dataset/política. No se utiliza la zona por defecto del host. Un `Instant` se asigna según esos límites; un timestamp local ambiguo o inexistente requiere una regla acordada y, mientras no exista, se marca no evaluable. Una lectura en el inicio del mes pertenece a ese mes; una lectura exactamente en el inicio del mes siguiente no se cuenta dos veces. La duración real de la ventana respeta cambios de horario de la zona elegida.

El rango anual puede contener doce `YearMonth`; no se presupone que tenga 365 días. Los meses son consecutivos solo cuando `mesSiguiente.equals(mesActual.plusMonths(1))`. Diciembre y enero consecutivos atraviesan el año si ambos están incluidos en el rango solicitado. No se envuelve el fin del año automáticamente.

### 2.1 Estrategia según el formato de origen

La entrada docente puede adoptar cualquiera de estos formatos; no se elige uno antes del perfilado B04. El adaptador de fuente debe declarar su semántica y mapear explícitamente sus unidades. La normalización entrega kWh por dispositivo, mes y asociación topológica efectiva.

| Formato posible | Regla candidata de normalización | Cuándo es evaluable |
|---|---|---|
| Contador acumulado en kWh | Ordenar lecturas por instante y calcular diferencias válidas entre límites del mes. Nunca sumar valores de registro. | Se dispone del valor de frontera al inicio y al final, o de otra asignación aprobada que cubra exactamente la ventana. `última − primera` de lecturas internas no prueba cobertura mensual |
| Energía por intervalo en kWh | Sumar una sola vez cada intervalo único totalmente contenido en la ventana. Identidad y límites pertenecen a la observación. | Todos los intervalos esperados están presentes y no se solapan conflictivamente. Un intervalo que cruza un límite no se prorratea por defecto |
| Potencia por intervalo en kW | Para potencia media de intervalo, `E_kWh = P_kW × duración_horas`. | Intervalo, unidad y significado de potencia están declarados; cobertura temporal completa |
| Muestras instantáneas de potencia en kW | Integrar únicamente con método declarado: retención constante por la izquierda o interpolación lineal, según semántica de fuente aprobada. | Método, cadencia esperada, signo y límites temporales definidos. Sin esto no se infiere una integral |
| Agregado mensual en kWh | Usar el total una sola vez para su dispositivo y `YearMonth`; no volver a sumar otra representación del mismo total. | El agregado identifica el mes exacto y viene con señal/procedencia de completitud y versión verificable |

Para observaciones con potencia, una potencia firmada no se interpreta automáticamente como consumo neto, importación o exportación. Si la fuente es bidireccional, la transformación de esos flujos se define antes de R7; sin esa regla, el mes no es evaluable. No se deduce la unidad por la magnitud del número.

Para intervalos que cruzan mes, la estrategia preferida es disponer de lecturas/subintervalos que permitan atribución exacta. Una división proporcional solo es válida con una hipótesis de distribución aprobada (por ejemplo, potencia constante) y se registra en la versión de normalización. Si falta, los meses tocados quedan incompletos; no se asigna todo el intervalo a uno ni a ambos.

## 3. Fórmulas

Sea `T` un transformador, `m` un mes calendario, `M(T,m)` la energía mensual válida del macromedidor designado para T, y `S(T,m)` el conjunto de Smart Meters asociados y activos según la topología aplicable. Cada contribución se atribuye una vez.

```text
E_smart(T,m) = Σ E(s,m), para s ∈ S(T,m)
L(T,m)       = M(T,m) − E_smart(T,m)                    [kWh]
P(T,m)       = 100 × L(T,m) / M(T,m)                    [%], solo si M(T,m) > 0
```

Las energías de entrada a esta fórmula son no negativas y están normalizadas a kWh bajo una semántica de fuente declarada. `L` y `P` sí pueden ser negativos cuando el agregado de consumo supera la inyección. No se trunca el residual a cero. Un residual es un indicador de pérdidas; por sí solo no prueba hurto, fraude ni pérdida no técnica confirmada.

Para un circuito `C` con conjunto completo de transformadores `T(C,m)`:

```text
M(C,m) = Σ M(T,m)
S(C,m) = Σ E_smart(T,m)
L(C,m) = M(C,m) − S(C,m) = Σ L(T,m)
P(C,m) = 100 × L(C,m) / M(C,m), si M(C,m) > 0
```

Se agregan energías y después se calcula el porcentaje. No se promedian porcentajes de transformadores. Esta es una propuesta de consolidación, no una fórmula global aprobada. Si el circuito tiene un macromedidor de cabecera o la definición de R7 incluye segmentos fuera de los transformadores, los dueños deben confirmar el límite y versionar el cambio antes del cálculo oficial. No se suma simultáneamente cabecera y macromedidores descendientes.

Cuando falta un componente requerido, los campos oficiales de balance completo y porcentaje son nulos; un subtotal diagnóstico, si se expone, va en campos separados y marcado `PARTIAL_DIAGNOSTIC_ONLY`. No puede alimentar clasificación.

## 4. Reglas provisionales de calidad

La normalización, la topología y el balance producen estado y flags separados. Una advertencia no se elimina al agregar circuitos. La política v0.1 es conservadora: sin imputación, truncamiento, `last-write-wins` ni descarte silencioso.

| Situación | Regla P2 v0.1 | Estado/flags propuestos |
|---|---|---|
| Registros duplicados | Identidad por clave de fuente; si no existe, clave lógica acordada por dispositivo/canal/instante o intervalo. Duplicados idénticos se contabilizan una vez. Misma clave con contenido diferente es conflicto; no elegir una fila arbitrariamente | `VALID` + `IDENTICAL_DUPLICATE_IGNORED`; conflicto `INVALID` + `DUPLICATE_CONFLICT` |
| Llegada desordenada | Ordenar determinísticamente por instante, ID de fuente y clave lógica antes de calcular. El orden de entrada no cambia el resultado | `VALID` + `INPUT_REORDERED`; esto no corrige huecos |
| Medición faltante | No convertir a cero ni imputar. Comparar contra el inventario topológico y cobertura esperada; si falta energía macro o una contribución smart esperada, no emitir balance completo | `INCOMPLETE` + `MISSING_MACRO` o `MISSING_EXPECTED_SMART_METER` |
| Transformador esperado faltante en un circuito | Comparar el inventario topológico completo con los resultados presentes; no publicar el subtotal de los transformadores disponibles como balance oficial | `INCOMPLETE` + `MISSING_EXPECTED_TRANSFORMER` |
| Contador reiniciado | Segmentar solo con evidencia explícita de reset y lecturas que cubran los deltas a ambos lados. Si queda energía entre lecturas desconocida, declarar el mes incompleto | `INCOMPLETE` + `COUNTER_RESET_UNRESOLVED`; segmentación válida puede llevar `COUNTER_RESET_SEGMENTED` |
| Contador desbordado | Corregir una disminución solo si se conoce el módulo/rango del registro, la cantidad de rollover y los límites de las lecturas. Delta candidato para un rollover: `(módulo − anterior) + nuevo` | Sin evidencia, `INCOMPLETE` + `COUNTER_DECREASE_UNEXPLAINED`; aplicado con evidencia, `COUNTER_ROLLOVER_APPLIED` |
| Energía mensual/intervalo negativa | Rechazar como dato inválido bajo semántica de consumo/inyección no negativa. Flujos firmados requieren normalización previa explícita | `INVALID` + `NEGATIVE_INPUT_ENERGY` o `UNKNOWN_POWER_SIGN` |
| División por cero | Si el macro válido es cero, conservar diferencia absoluta `0 − S`, poner porcentaje nulo y no clasificar por porcentaje | `ZERO_MACRO` + `ZERO_MACRO_INPUT` |
| Transformador sin medidores smart | No confundir población vacía legítima con topología incompleta. Sin confirmación de inventario, `INCOMPLETE`. Si está confirmado vacío, se permite solo balance diagnóstico con población vacía y sin clasificación automática | `EMPTY_POPULATION` + `NO_ASSOCIATED_SMART_METERS` |
| Topología inconsistente | Exigir IDs únicos, FK válidas circuito→transformador→medidor, exactamente una asociación efectiva por medidor/instante y un macro designado por transformador/instante. Una asociación temporal conflictiva invalida los meses afectados | `INVALID` + `TOPOLOGY_CONFLICT`, `TOPOLOGY_ORPHAN` o `MISSING_MACRO` |
| Cobertura mensual incompleta | El umbral de cobertura es parámetro explícito de política. Candidato conservador v0.1: exigir cobertura completa (`1`) de cada dispositivo activo, no promedio entre dispositivos. Agregado mensual requiere evidencia de completitud. Sin cadencia/ventana esperada la cobertura es desconocida y no evaluable | `INCOMPLETE` + `COVERAGE_INCOMPLETE` o `COVERAGE_UNKNOWN` |
| Límite entre meses/años | Usar ventanas semiabiertas y una zona explícita. Asignar una observación una vez. Intervalos cruzados requieren subintervalo o regla explícita; no hacer wrap de diciembre a enero si el rango no contiene ambos meses | `INCOMPLETE` + `BOUNDARY_UNALLOCATED`; ordenar con `YearMonth` |
| Números no decimales o unidad incompatible | Rechazar `NaN`, infinito, parseo no numérico, unidad desconocida o conversión implícita | `INVALID` + `NON_DECIMAL_INPUT` o `UNIT_UNRESOLVED` |
| Intervalos solapados | Duplicado idéntico se resuelve por regla de duplicados. Solapamiento parcial del mismo dispositivo/canal cuenta dos veces y se rechaza hasta resolver | `INVALID` + `INTERVAL_OVERLAP` |

La asociación temporal de topología se evalúa sobre el intervalo de medición. Si un medidor cambia de transformador dentro de un mes, se requieren subintervalos de energía atribuibles a cada asociación efectiva. Si la fuente solo ofrece un total mensual que no se puede distribuir, el mes de las entidades afectadas no es evaluable. No se clona el total completo en dos transformadores.

Un circuito solo tiene balance completo cuando su inventario de transformadores y todos los datos/estados requeridos cubren el conjunto esperado. Un miembro inválido o faltante impide publicar el total como completo. Los subtotales pueden conservarse aparte para diagnóstico, nunca usarse como porcentaje ni criticidad oficiales.

`coverageFraction` se calcula sobre la duración de actividad esperada del dispositivo/asociación dentro del mes: unión de intervalos válidos dividida por duración esperada, sin sumar tiempo solapado. En contador se acredita cobertura completa solo con fronteras exactas y continuidad demostrable según cadencia/regla versionada; en agregado mensual requiere comprobación de completitud. Si no se puede establecer la ventana o cadencia esperada, se usa `null` y `COVERAGE_UNKNOWN`. Para un balance de transformador/circuito se reporta el mínimo entre sus entradas requeridas, nunca su promedio; un solo valor bajo el mínimo configurado hace no evaluable el conjunto.

## 5. Criticidad energética configurable

La clasificación se calcula por separado para cada transformador y circuito y en serie cronológica completa. La biblioteca no trae umbral ni duración por defecto. Una política de clasificación válida requiere:

- `lossThresholdPct`: `BigDecimal` no negativo, declarado por el consumidor/docente y versionado.
- `consecutiveMonths`: entero positivo declarado explícitamente.
- Meses `YearMonth` esperados del período; una ausencia explícita cuenta como no evaluable.
- Una fila de balance evaluable: cobertura y topología aceptables, energía completa, `M > 0` y sin condición que requiera revisión.

Reglas propuestas:

1. Un mes alcanza el umbral si `P >= lossThresholdPct` (comparación inclusiva, sin redondeo previo).
2. `CRITICAL` cuando el mes actual y los `consecutiveMonths − 1` meses calendario anteriores son evaluables y cada uno alcanza el umbral.
3. `WATCH` cuando el mes actual alcanza el umbral pero aún no completa la racha requerida.
4. `NORMAL` cuando el mes es evaluable y queda bajo el umbral.
5. `NOT_EVALUABLE` para faltantes, cobertura/topología insuficiente, macro cero, población vacía, residual negativo sujeto a revisión o política de criticidad ausente.
6. Cualquier mes no evaluable o ausente rompe la racha; una nueva racha comienza en el próximo mes calendario. Diciembre y enero cuentan como consecutivos si ambos están incluidos. No se hereda una racha previa fuera del rango recibido; el consumidor debe incluir los meses previos necesarios como contexto.

Validación de parámetros propuesta: `minimumCoverageFraction` debe estar en `(0,1]`; la recomendación conservadora v0.1 es `1` y se aplica a cada dispositivo activo, sin tolerancia ni promedio para ocultar un faltante. `lossThresholdPct` debe ser `>= 0`; `consecutiveMonths >= 1`; `percentageScale >= 0`. El valor de cobertura también queda en el objeto/versionado de política. Los casos sintéticos pueden usar una política explícita para comprobar el algoritmo, pero esos parámetros no son valores oficiales ni defaults. El resultado nunca se denomina fraude confirmado; representa el estado del indicador energético R7 para investigación.

## 6. Precisión y representación decimal

Propuesta Java 21: `BigDecimal` para energías, pérdidas, porcentajes y umbrales; `YearMonth` para el período. No convertir a `double`, no construir `BigDecimal` desde un `double`, y no usar `equals` para comparar magnitudes (`compareTo` sí compara valor numérico independientemente de la escala).

| Operación | Política propuesta v0.1 |
|---|---|
| Parseo | Construir desde texto decimal del origen después de validar unidad y escala permitida por el perfil del dataset; conservar precisión/escala de origen |
| Suma, resta, multiplicación por 100 y comparación | Aritmética `BigDecimal` exacta, sin `MathContext` ni redondeo intermedio |
| Integración de potencia con división no terminante | `MathContext.DECIMAL128` (34 dígitos significativos, `HALF_EVEN`), declarado como política de normalización/versionado |
| Porcentaje expuesto | `100 × L / M`, escala de presentación propuesta de 6 decimales y `RoundingMode.HALF_EVEN`; si `M=0`, `null` |
| Criticidad | No usar el porcentaje presentado/redondeado. Comparar exactamente `100 × L` contra `thresholdPct × M`, con `M > 0` |
| Energía de salida | Conservar el valor exacto de sumas/restas; solo las operaciones de integración anteriores tienen precisión contextual. La serialización puede quitar ceros finales, nunca cambiar el valor |

DECIMAL128, escala de porcentaje y redondeo son decisiones técnicas propuestas, no propiedades observadas del dataset ni acuerdos docentes. El perfil real puede requerir ajustar precisión. La versión de política/normalización debe cambiar si cambia cualquiera de ellas. No se fija una cota de dígitos de entrada hasta conocer la precisión real; el parser posterior tendrá límites explícitos basados en ese perfil y rechazará exceso, no lo redondeará silenciosamente.

## 7. Contrato público Java propuesto

Los nombres siguientes definen una API lógica para revisar con los consumidores; no son clases implementadas ni firmas aprobadas. Paquete sugerido: `edu.icesi.smartgrid.ami.analitica.r7`. El artefacto es una biblioteca local sin ZeroC Ice, bases de datos, red, brokers, workers, framework ni executor.

```java
public interface ICalculoBalanceEnergetico {
    R7Result calcular(R7Request request);
}

public interface NormalizadorEnergiaMensual {
    NormalizationResult normalizar(NormalizationRequest request);
}

public sealed interface EnergyObservation
    permits CumulativeReading, IntervalEnergy, PowerSample,
            PowerInterval, MonthlyAggregate {}

public record NormalizationRequest(
    String dataVersion,
    String normalizationPolicyVersion,
    YearMonth firstMonth,
    YearMonth lastMonth,
    ZoneId reportingZone,
    EnergySourcePolicy sourcePolicy,
    TopologySnapshot topology,
    List<EnergyObservation> observations
) {}

public record NormalizationResult(
    String dataVersion,
    String normalizationPolicyVersion,
    List<MonthlyEnergy> monthlyEnergies,
    List<RejectedObservation> rejected,
    long acceptedCount,
    long duplicateCount
) {}

public record TopologySnapshot(
    String topologyVersion,
    List<CircuitTopology> circuits,
    List<TransformerTopology> transformers,
    List<MeterAssociation> meterAssociations
) {}

public record R7Request(
    String dataVersion,
    String topologyVersion,
    String normalizationPolicyVersion,
    YearMonth firstMonth,
    YearMonth lastMonth,
    ZoneId reportingZone,
    TopologySnapshot topology,
    List<MonthlyEnergy> monthlyEnergies,
    R7Policy policy
) {}

public record MonthlyEnergy(
    String deviceId,
    MeterKind meterKind,
    String normalizationPolicyVersion,
    String topologyAssociationId,
    String transformerId,
    YearMonth month,
    BigDecimal energyKwh,
    BigDecimal coverageFraction,
    EnergyQualityStatus qualityStatus,
    Set<QualityFlag> qualityFlags
) {}

public record R7Policy(
    String policyVersion,
    BigDecimal minimumCoverageFraction,
    BigDecimal lossThresholdPct,
    int consecutiveMonths,
    int percentageScale,
    RoundingMode roundingMode
) {}

public record TransformerMonthlyBalance(
    String transformerId,
    String circuitId,
    YearMonth month,
    BigDecimal macroKwh,
    BigDecimal smartKwh,
    BigDecimal lossKwh,
    BigDecimal lossPct,
    int expectedSmartMeterCount,
    int observedSmartMeterCount,
    BigDecimal coverageFraction,
    BalanceQualityStatus qualityStatus,
    Set<QualityFlag> qualityFlags,
    EnergyClassification classification
) {}

public record CircuitMonthlyBalance(
    String circuitId,
    YearMonth month,
    BigDecimal macroKwh,
    BigDecimal smartKwh,
    BigDecimal lossKwh,
    BigDecimal lossPct,
    int expectedTransformerCount,
    int observedTransformerCount,
    BigDecimal coverageFraction,
    BalanceQualityStatus qualityStatus,
    Set<QualityFlag> qualityFlags,
    EnergyClassification classification
) {}

public record R7Result(
    String dataVersion,
    String topologyVersion,
    String normalizationPolicyVersion,
    String policyVersion,
    ZoneId reportingZone,
    YearMonth firstMonth,
    YearMonth lastMonth,
    List<TransformerMonthlyBalance> transformerBalances,
    List<CircuitMonthlyBalance> circuitBalances
) {}
```

### 7.1 Diccionario de modelos

| Modelo | Propósito y campos relevantes |
|---|---|
| `EnergyObservation` (un tipo sellado propuesto) | Observación lógica parseada; `CumulativeReading` (ID de dispositivo, instante, registro kWh, ID de fuente y evidencia de reset/rollover), `IntervalEnergy` (dispositivo, límites semiabiertos, kWh e ID), `PowerSample` (dispositivo, instante, kW e ID), `PowerInterval` (dispositivo, límites, potencia media kW e ID), `MonthlyAggregate` (dispositivo, `YearMonth`, kWh y evidencia de completitud). Las variantes no representan columnas docentes |
| `EnergySourcePolicy` | Formato semántico declarado, mapeo versionado de unidad/tiempo, método de integración de potencia, cadencia/ventanas esperadas y regla de contador cuando aplica; cada valor no confirmado queda explícito, no se infiere por magnitud |
| `NormalizationRequest` | `dataVersion`, zona explícita, rango `YearMonth`, topología efectiva, `EnergySourcePolicy`, observaciones parseadas y `normalizationPolicyVersion` |
| `MonthlyEnergy` | Energía kWh normalizada por dispositivo, mes y asociación topológica; identifica `normalizationPolicyVersion`. `coverageFraction` está entre 0 y 1; energía/cobertura desconocida no se codifica como cero |
| `NormalizationResult` | Versiones de datos/normalización, filas mensuales ordenadas, conteos de aceptados/duplicados/rechazados por motivo y cobertura incompleta/desconocida para conciliación |
| `RejectedObservation` | ID/clave de origen cuando existe, período/entidad identificable y motivo estable; no descarta ni reescribe la fila fuente |
| `TopologySnapshot` | `topologyVersion`; circuitos, transformadores y asociaciones de medidor con IDs e intervalos efectivos semiabiertos (`Instant`). Validación de huérfanos y solapamientos precede al balance |
| `R7Request` | Rango inclusivo de meses, versiones de datos/topología/política, zona, topología y energías normalizadas. Repetición del mismo contenido y política debe producir el mismo resultado ordenado |
| `TransformerMonthlyBalance` | Balance macro vs. smart de una entidad y mes, porcentaje nullable, `coverageFraction` (mínimo de entradas requeridas si se conoce), contadores esperados/observados, estado, flags y clasificación |
| `CircuitMonthlyBalance` | Consolidación de transformadores sin promediar porcentajes; coverage es el mínimo conocido de miembros requeridos y counts/estado reflejan la población completa |
| `R7Policy` | Umbral y racha explícitos, cobertura mínima, escala y redondeo. No tiene valores críticos por defecto; cada resultado lleva `policyVersion` |
| `R7Result` | Salida inmutable ordenada por ID y `YearMonth`; identifica versiones de datos, topología, normalización y política R7, zona y rango |

Tipos enumerados propuestos:

- `MeterKind`: `SMART_METER`, `TRANSFORMER_MACRO_METER`.
- `EnergyQualityStatus`: `VALID`, `INCOMPLETE`, `INVALID`.
- `BalanceQualityStatus`: `VALID`, `INCOMPLETE`, `INVALID`, `ZERO_MACRO`, `REVIEW_REQUIRED`, `EMPTY_POPULATION`.
- `EnergyClassification`: `NORMAL`, `WATCH`, `CRITICAL`, `NOT_EVALUABLE`.
- `QualityFlag`: al menos las flags de §4, incluida `MISSING_EXPECTED_TRANSFORMER`; se extienden solo con cambio versionado.

Las listas/sets se copian a formas inmutables al construir el request/result. T04 implementó modelos y validaciones locales de acuerdo con esta propuesta; las firmas Java finales y las reglas que dependan de consumidores continúan sujetas a revisión externa. El request implementado rechaza rango invertido, filas fuera del rango, versiones incompatibles, asociaciones ausentes/ambiguas, IDs duplicados conflictivos y parámetros inválidos; no hace coerción silenciosa. Todas las filas corresponden a `dataVersion`, `topologyVersion` y `normalizationPolicyVersion` declaradas. La normalización es una función pura sobre observaciones ya parseadas; no abre archivos ni accede a C4/C6. El cálculo R7 consume energías normalizadas y topología proporcionadas como valores. El acceso a histórico/topología, parsing CSV, concurrencia, particionado y ejecución pertenecen a los adaptadores o a P3/P4 según 14.

## 8. Determinismo y límites arquitectónicos

La misma entrada lógica, `dataVersion`, `topologyVersion`, `policyVersion`, zona y parámetros produce las mismas filas, estados, flags y clasificación. El cálculo ordena por clave estable (`circuitId`, `transformerId`, `deviceId`, `YearMonth`) antes de reducir. Un cambio en entrada, versión, tolerancia, cobertura, precisión o parámetros requiere nueva versión identificable.

El núcleo no lee reloj, zona del host, aleatoriedad, environment variables, red, Ice, JDBC, filesystem, brokers, colas, workers, servicios, `parallelStream`, threads ni executor. No almacena estado global mutable. Sus métodos reciben estructuras inmutables y retornan resultados; no mantienen rachas entre invocaciones. Para clasificar una racha que empieza antes del rango visible, el caller incluye el contexto de meses anteriores requerido por la política. P3 llama secuencialmente a la misma biblioteca; P4 define partición, despacho, reducción y manejo operativo distribuido sin portar esa concurrencia al núcleo.

## 9. Casos matemáticos sintéticos y oráculos

Valores calculados independientemente por suma, resta y razón decimal; no son registros docentes, ni resultados de una implementación Java. `15%` y `3 meses` solo aparecen como parámetros ilustrativos en el caso de clasificación.

| Caso | Entrada sintética | Resultado esperado |
|---|---|---|
| Transformador ordinario T1 | Macro `1000`; smart `450 + 350` kWh | Smart `800`; pérdida `200 kWh`; `100×200/1000 = 20%`; evaluable si calidad/topología/cobertura completas |
| Transformador T2 | Macro `3000`; smart `2850` kWh | Pérdida `150 kWh`; `5%` |
| Circuito C1 | T1 + T2 del caso anterior, cada uno una vez | Macro `4000`; smart `3650`; pérdida `350 kWh`; `8.75%`. Promedio simple de porcentajes sería `12.5%` y es incorrecto |
| Igualdad al umbral | Macro `1000`, smart `850`; umbral explícito `15%` | Pérdida `150`; `15%` cuenta como alcanzado por comparación `>=`; clasificación final depende de racha configurada |
| Clasificación con racha (ilustrativo) | Porcentajes `20, 15, 16, no evaluable, 18`; umbral sintético `15%`, racha `3` | `WATCH, WATCH, CRITICAL, NOT_EVALUABLE, WATCH`; el mes incompleto rompe la secuencia. Parámetros no son defaults oficiales |
| Denominador cero | Macro `0`, smart `0` | Pérdida absoluta `0`; porcentaje `null`; `ZERO_MACRO`; clasificación `NOT_EVALUABLE` |
| Denominador cero y consumo positivo | Macro `0`, smart `5` | Pérdida absoluta `−5`; porcentaje `null`; `ZERO_MACRO` + revisión; no división ni clasificación |
| Residual negativo | Macro `100`, smart `120` | Pérdida `−20 kWh`, porcentaje `−20%`; conservar y flag `NEGATIVE_RESIDUAL`; `REVIEW_REQUIRED`, no crítico ni normal automático |
| Smart faltante | Macro `1000`, smart esperado `{450, 350}`, solo se observó `450` | `expected=2`, `observed=1`; balance completo y porcentaje `null`, `INCOMPLETE`; no sustituir el faltante por cero |
| Sin medidores asociados | Macro `1000`, inventario topológico confirma población vacía | Si se muestra diagnóstico: smart `0`, pérdida `1000`, porcentaje aritmético `100%`; estado `EMPTY_POPULATION`, clasificación `NOT_EVALUABLE` |
| Acumulados en fronteras | contador `100` al inicio de enero, `220` al inicio de febrero, `290` al inicio de marzo | Enero `120 kWh`, febrero `70 kWh`, suma `190`; cada ancla se reutiliza como frontera, no como consumo duplicado |
| Rollover confirmado | Módulo `1000`; contador `990` al inicio de febrero y `15` al inicio de marzo; un rollover confirmado | Febrero `(1000−990)+15 = 25 kWh`; sin módulo/evidencia, ese descenso no se convierte en 25 |
| Reset no explicado | Contador `900` y lectura posterior `20`, sin evento/segmentos suficientes | No usar `abs(20−900)=880`; mes `INCOMPLETE`, delta desconocido |
| Energía por intervalo | Intervalos no solapados de `1.25`, `2.75` y `3` kWh dentro de enero | Total enero `7 kWh`; intervalo idéntico duplicado cuenta una sola vez con flag |
| Intervalo cruza mes | `10 kWh` entre `31-ene 23:30` y `01-feb 00:30` | Por defecto no asignar `10` a ambos ni prorratear; ambos meses afectados `INCOMPLETE`. Con hipótesis uniforme aprobada, alternativa documentada sería `5`/`5` |
| Potencia por intervalo | Potencia media declarada `2 kW` durante `3 h` | `2 × 3 = 6 kWh`; si solo existe una muestra sin semántica de integración, no es evaluable |
| Agregado mensual | Agregado completo declarado de `123.45 kWh` para febrero | Febrero `123.45 kWh`, usado una vez. Otra fila conflictiva para la misma identidad/versión invalida la entrada |
| Entrada desordenada | Las lecturas de frontera `100`, `120` llegan en orden inverso | Ordenar por instante y obtener `20 kWh` para intervalo cubierto; el orden no cambia el valor ni cura huecos |
| Cambio de año | Serie alta dic-2025, ene-2026, feb-2026 con política explícita de 3 meses | Los tres son meses consecutivos; si enero falta o no es evaluable, febrero reinicia racha |
| Comparación sin redondeo | Macro `3`, smart `2`, umbral exacto `33.3333333%`, racha `1` | Porcentaje presentado a 6 decimales `33.333333%`; clasificación alcanza umbral porque `100×1 = 100 >= 33.3333333×3 = 99.9999999`; no comparar el texto redondeado |

## 10. Matriz resumida de estado y clasificación

| Calidad del balance | Valores de balance | Clasificación | Efecto en racha |
|---|---|---|---|
| `VALID` y macro positivo | Macro, smart, pérdida y porcentaje completos | `NORMAL`, `WATCH` o `CRITICAL` según umbral/racha | Continúa o reinicia según porcentaje |
| `INCOMPLETE` | Campos oficiales incompletos nulos; subtotal solo diagnóstico separado | `NOT_EVALUABLE` | Rompe la racha |
| `INVALID` | No se publica balance completo | `NOT_EVALUABLE` | Rompe la racha |
| `ZERO_MACRO` | Se preserva pérdida absoluta; porcentaje nulo | `NOT_EVALUABLE` | Rompe la racha |
| `REVIEW_REQUIRED` por residual negativo u otra anomalía definida | Se preservan números válidos y flags; no se suprime el residual | `NOT_EVALUABLE` mientras se revise | Rompe la racha |
| `EMPTY_POPULATION` confirmada | Solo diagnóstico, sin conclusión sobre pérdidas operativas | `NOT_EVALUABLE` | Rompe la racha |
| Política crítica ausente/inválida | Balances aritméticos pueden existir | `NOT_EVALUABLE` | No inicia racha |

Estado de calidad describe la posibilidad/confianza del cálculo; clasificación describe el umbral energético. No son sinónimos y no se deducen uno del otro.

## 11. Aprobaciones pendientes y uso de política provisional en T04–T06

| Decisión | Quién debe confirmar | Bloqueo/impacto |
|---|---|---|
| Si existe macromedidor de cabecera y frontera oficial del balance de circuito | Responsable de R7/docentes; P3/P4 revisan consumo | T06 implementa localmente la suma de balances descendientes como propuesta; una cabecera/frontera distinta puede exigir cambiarla |
| Formato(s), unidades, cadencia, calidad, precision/scale, muestras de límites y semántica firmada | Responsable del dataset/docentes | Impide elegir normalizador definitivo y declarar el año real evaluable (B04) |
| Zona horaria y fuente de timestamp; cambios topológicos durante mes | Responsable de datos y consumidores | Debe versionarse con los datos; prohibido usar zona de host |
| Política de identidad/dedupe y evidencia de reset/rollover | Responsable del dataset; consumidores revisan equivalencia | Define normalización/contabilización sin silencios |
| Umbral porcentual, meses consecutivos, cobertura mínima y tratamiento de vacío/residual negativo | Responsable funcional R7/docentes con P3/P4 | Impide clasificación productiva definitiva (B05) |
| Confirmación del contrato Java/package/estados/flags y precisión propuesta | P3/P4 consumidores y responsable funcional | T04 materializó el dominio y T05 el cálculo local por transformador bajo la política provisional; la aprobación sigue necesaria antes de declararlo contrato final |

T04–T06 se ejecutaron bajo una **política provisional explícita**, sin esperar aprobación de T02 y con estos límites:

1. Crear modelos inmutables para el futuro cálculo puro de energías mensuales ya normalizadas; no abrir el dataset ni elegir su formato.
2. T04 conserva los oráculos de transformador/circuito; T05 implementa el balance mensual por transformador y T06 consolida esos resultados. La fórmula de circuito es una propuesta local, pendiente de confirmar frontera y posible macromedidor de cabecera.
3. Mantener versionado el `R7Request` de nivel superior; T05/T06 reciben `YearMonth`, zona explícita, `TopologySnapshot` y `R7Policy` versionados, y cobertura en cada `MonthlyEnergy`. La sobrecarga T06 ligada a `R7Request` verifica rango mensual, pertenencia de filas y `normalizationPolicyVersion`; `DataVersion` permanece en el sobre común. Para clasificación, pasar umbral/racha explícitos; no codificar defaults oficiales.
4. T04 prueba representación de fixtures; T05/T06 consumen los oráculos sintéticos existentes de §9 y AT-14–16. T07/T08 se ejecutan según sus tareas; validar la semántica histórica real requiere B04.
5. Mantener T03 parcial y registrar cualquier decisión de P3/P4/docentes como ADR/versionado; no acoplar a Ice ni a componentes externos.

El registro de ejecución y sus verificaciones están en `10-pendientes-trazabilidad.md`. T04 implementó modelos de dominio y fixtures; T05/T06 implementaron y probaron balances mensuales de transformador y circuito con AT-14–16 sintéticos y la política provisional. T07/T08 se desarrollaron localmente en §§15–16; la validación de datos históricos sigue pendiente. La fórmula de circuito y el flag nuevo `MISSING_EXPECTED_TRANSFORMER` requieren revisión externa; esta implementación no convierte las decisiones de T03 en acuerdos oficiales ni cierra sus aprobaciones externas.

## 12. Trazabilidad SDD

| Requisito/capacidad | Regla propuesta | Evidencia local | Estado permitido |
|---|---|---|---|
| R7/F1 §2.4.4 y F7 CRC-08 | Fórmula mensual por transformador y porcentaje sobre macro | §3; fixtures y pruebas T05 en `09-testing.md` | Implementación local verificada para AT-14/15 con entradas sintéticas; sin validación con dataset |
| Balance de circuito | Suma de energías antes del porcentaje | §3; AT-16 en `09-testing.md` | Implementación local verificada con fixture sintético; la propuesta de frontera/cabecera sigue pendiente de confirmar |
| Normalización del año docente | Cuatro estrategias según semántica observada | §2; D0/B04 sigue requerido | Definido como contrato condicional, dataset no perfilado |
| Calidad y cobertura | Reglas explícitas sin imputación, duplicado silencioso ni porcentaje parcial | §4, §10 | Política P2 provisional, pendiente aprobación |
| Criticidad energética | Umbral y meses consecutivos requeridos, comparación inclusiva, hueco rompe racha | §5, AT-17 y pruebas T07 en `09-testing.md` | Servicio implementado/verificado localmente bajo política provisional; valores oficiales pendientes |
| Java compartido sin infraestructura | API R7 con `BigDecimal`, `YearMonth` y versiones | §6–8; modelos T04 y calculador T05 | Núcleo local por transformador implementado y verificado; contrato sujeto a aprobación de consumidores |
| AT-12–17 / exactitud R7 | Oráculos numéricos/negativos y estados | §9–10; pruebas ejecutadas AT-14–17; ver 09/10 | AT-12–17 verificadas localmente con fixtures sintéticos y política provisional; núcleo local de AT-18/19 ejercitado; baseline externo y validación de dataset pendientes |

## 13. Registro de cambios

- `0.1` — Primera política matemática/técnica propuesta para T03. Distingue lo confirmado por F1/F7 de las propuestas P2 y de decisiones pendientes. No elige semántica real del dataset ni parámetros críticos de producción.

## 14. Auditoría de compatibilidad con F9 (SDD v0.7.0)

**Resultado: no se encontró contradicción entre la política matemática T03 y R7 del enunciado original.** F9 p. 3 pide estimar por mes los balances y porcentajes no técnicos de todos los circuitos y transformadores, comparando la inyección registrada por el macromedidor del transformador con la suma de consumos de sus Smart Meters asociados usando datagramas históricos del año piloto. Esto coincide con la fórmula por transformador de §3 y no contradice el cálculo residual ni la cautela de no presentar el residuo como prueba de fraude confirmado.

## 15. Implementación local T07 — clasificación energética

La tarea T07 materializa las reglas de §5 sin modificar sus parámetros provisionales ni la política versionada P2-R7-POLICY-01 v0.1. `EnergyClassificationService` recibe un `R7Result` y el `R7Request` que declara su contexto; comprueba versiones de datos, topología, normalización y política, rango y zona. Aplica una única rutina a las series independientes de cada transformador y circuito y utiliza la topología del request para completar cada mes ausente como `INCOMPLETE`/`NOT_EVALUABLE`.

El oráculo AT-17 sintético (umbral `15%`, tres meses, solo para prueba) produjo `WATCH, WATCH, CRITICAL, NOT_EVALUABLE` para `20%, 15%, 16%, ausencia` y `WATCH` al reanudar la serie después del hueco. Las pruebas verifican además límite inclusivo, duración exacta y superior, reinicio por mes normal/no evaluable, cambio de año, estados inválidos, macro cero, residual negativo, datos desordenados/duplicados, aislamiento por entidad, versiones y concurrencia controlada. El comparador usa los valores de energía sin redondear (`100 × lossKwh` frente a `thresholdPct × macroKwh`) y deja intactos los datos y flags originales.

La implementación y AT-17 quedan verificadas localmente; no aprueban umbrales funcionales oficiales, ni el contrato Java por P3/P4, ni la política R7 en general. La clasificación `CRITICAL` representa el indicador energético solicitado y no es evidencia definitiva de fraude. Al cierre de T07, T08 no se había iniciado; su ejecución local posterior consta en §16. El registro de comandos, reportes Surefire y archivos propios está en `10-pendientes-trazabilidad.md`.

La figura 1 (F9 p. 2) organiza circuitos → transformadores → macromedidor y Smart Meters por transformador. Por ello, sumar una vez las energías de los transformadores y luego calcular el porcentaje de circuito es una consolidación coherente con la jerarquía representada; F9 no define una fórmula algebraica independiente para circuito ni muestra un medidor de cabecera. La consolidación sigue etiquetada como propuesta y el posible medidor de cabecera como pregunta pendiente, no se cambia silenciosamente el contrato matemático.

F9 confirma CSV estructurado para topología y registros del año piloto, pero no layout, nombres de columnas, unidades, cadencia histórica, timezone, resets ni si los valores son acumulados o por intervalo. Por tanto las cuatro estrategias condicionales de §2 siguen necesarias y no contradicen el enunciado. Las magnitudes de escala, cadencia, R11 y R13 contextualizan la arquitectura completa; no cambian las fórmulas R7 ni convierten el cálculo puro en infraestructura.

**Corrección aplicada:** ninguna al contenido matemático P2-R7-POLICY-01 v0.1. Se añade esta trazabilidad de fuente y se actualizan las especificaciones de contexto/CSV por F9; estados, fixtures sintéticos, API propuesta y decisiones pendientes de T03 se conservan.


## 17. Remediación funcional REM-01 (2026-11-28)

Este addendum materializa correcciones de implementación bajo las reglas provisionales de esta política; no cambia P2-R7-POLICY-01 v0.1 ni sus parámetros, y no equivale a aprobación externa.

- **Clasificación y cobertura (AUD-01):** un balance requiere cobertura conocida y `coverageFraction >= minimumCoverageFraction`. Si no alcanza el mínimo, su clasificación es `NOT_EVALUABLE` y el mes reinicia la racha. La regla se aplica de igual modo a series de transformadores y circuitos. Energías y metadatos de entrada se conservan.
- **Residuo negativo (AUD-02):** los constructores públicos de balance no admiten un residual negativo en estado `VALID` ni clasificación `NORMAL`. Cuando sea matemáticamente negativo, se preserva con su signo y se acompaña de `NEGATIVE_RESIDUAL` y `REVIEW_REQUIRED` en el estado de revisión aplicable. Un macro cero conserva residual/porcentaje nulo e incluye `ZERO_MACRO_INPUT`; si el consumo es positivo el residual es negativo y también lleva las flags de revisión. La agregación de circuito puede conservar `NEGATIVE_RESIDUAL` por un miembro con residual negativo aunque el residual neto agregado no sea negativo; no se convierte por ello en `VALID` automáticamente.
- **Muestras de potencia (AUD-03):** cada observación negativa se rechaza por su propio `sourceRecordId` antes de formar pares. Se integran solamente pares adyacentes originales que no involucren observaciones rechazadas; una muestra descartada no se elimina para unir artificialmente sus vecinos. El motivo `UNKNOWN_POWER_SIGN`, el rechazo y las flags se conservan, sin energía inventada ni atribución a observaciones válidas.
- **Procedencia de normalización (AUD-04):** la integración recomendada conserva los `NormalizationResult` originales y usa `R7Request.fromNormalizationResults(...)`. La fábrica exige tokens verificables enlazados con datos y filas normalizadas, y rechaza mezclas de versiones de datos/topología/política, períodos fuera del request, particiones repetidas y metadata ausente o filas alteradas. Los constructores anteriores se conservan; un request legacy se marca como no verificado. El token enlaza datos declarados durante la ejecución, pero no autentica el origen externo del dataset.

La evidencia de reproducción anterior a cada corrección, resultados posteriores, archivos modificados, impacto del record/API, migración y decisiones pendientes está en [`auditoria/09-remediacion-funcional.md`](auditoria/09-remediacion-funcional.md). PERF-01–05 siguen abiertos y no se supera el Quality Gate general.


## 16. Implementacion local T08 — normalizacion mensual (2026-11-28)

Esta seccion registra la materializacion local de las reglas condicionales de §2-4; no revisa ni convierte P2-R7-POLICY-01 v0.1 en una politica aprobada. B04 sigue pendiente: no hay esquema, unidad, cadencia, zona o semantica docente confirmados. Ninguna estrategia se selecciona automaticamente desde magnitudes ni nombres de archivo.

### API y particion

`MonthlyEnergyNormalizer.normalize(NormalizationRequest)` es la entrada publica. `NormalizationRequest` contiene `DataVersion`, un `MeterId`/`MeterKind`, `YearMonth`, `ZoneId`, `TopologySnapshot`, `R7Policy`, `EnergyNormalizationPolicy` versionada y observaciones inmutables de un solo dispositivo. El consumidor procesa una particion dispositivo-mes con lecturas dentro del periodo y solo las anclas de frontera necesarias; no se requiere cargar el dataset anual. `NormalizationResult` incluye las versiones, la identidad/mes, `MonthlyEnergy` por asociacion activa, rechazos, motivos de rechazo y conteos. Cada energia preserva kWh, coverageFraction, estado/flags, asociacion y version de normalizacion.

### Estrategias materializadas

- `CUMULATIVE_COUNTER`: ordenar por instante y calcular `delta = lectura_actual - lectura_previa` solo con transicion `CONTINUOUS`; `FIRST` establece ancla y nunca se suma. Se exigen observaciones en los limites del mes y de cada cambio de asociacion para cubrir el tramo. Una disminucion sin evidencia queda incompleta; no se toma valor absoluto ni se adivina reset. Reset se segmenta solo con evidencia explicita `BEFORE_RESET`/`AFTER_RESET` en el mismo instante, sin energia atribuida al salto. Rollover solo con politica que declara modulo y maximo de rollovers, count positivo y ambos registros dentro del modulo; `delta = modulo x count + nuevo - previo`. Cualquier otro caso no calcula delta.
- `INTERVAL_ENERGY`: sumar energia no negativa de cada intervalo unico completamente dentro del mes y exactamente una asociacion. No hay prorrateo al cruzar mes o topologia. Solapamientos parciales son invalidos; duplicados logicos iguales se cuentan una vez.
- `POWER_INTERVAL`: para potencia media declarada, `kWh = kW x horas`. Un intervalo que cruce el mes/asociacion queda sin atribuir, sin distribuir proporcionalmente.
- `POWER_SAMPLES`: requiere politica explicita `LEFT_HOLD` o `LINEAR_INTERPOLATION` y `maximumSampleGap`. Integra unicamente pares de muestras que cierran el intervalo y respetan ese gap, con `BigDecimal`; la forma temporal declarada permite integrar segmentos en limites de mes/asociacion. No extrapola antes de primera muestra ni despues de ultima. Potencia negativa queda invalida con signo no resuelto.
- `MONTHLY_AGGREGATE`: admite una fila completa del `YearMonth` solicitado solo cuando hay una unica asociacion que cubre el mes entero. Un agregado incompleto, de otro mes o no atribuible no se duplica/clona entre asociaciones.

Las unidades admitidas se declaran como kWh, Wh, kW o W y deben coincidir con la estrategia y cada observacion; Wh/W se convierten exactamente con escala decimal. La division de segundos/hora y la interpolacion no terminantes usan `MathContext.DECIMAL128`; suma, resta y conversiones exactas no redondean. El limite del mes es semiabierto desde `YearMonth.atDay(1).atStartOfDay(ZoneId)` hasta el inicio del mes siguiente; por ello contempla anio nuevo, bisiesto y zonas con cambios de offset.

### Calidad y no-imputacion

Las lecturas contradichas por mismo ID/llave logica, unidad/estrategia incompatible, solapamiento o magnitud energetica negativa no producen total valido. Duplicado identico deja flag `IDENTICAL_DUPLICATE_IGNORED`. Huecos, cobertura menor que `R7Policy.minimumCoverageFraction`, frontera faltante, decremento/reset no resuelto o intervalo no atribuible producen `INCOMPLETE` con energia desconocida (`null`), nunca cero. Una diferencia medida exactamente cero puede ser `VALID` si su cobertura pasa la politica explicita. El valor minimo de cobertura sigue siendo parametro de la politica provisional, no un default.

`SOURCE_SEMANTICS_UNRESOLVED` es una flag adicional local para entradas cuya interpretacion o unidad declarada no coincide. Consumidores Java deben usar nombres simbolicos, nunca ordinales; revisar el enum antes de congelar su contrato. T05 conserva su contrato: admite una fila por Smart Meter y una entrada macro mensual. Si un medidor tiene varias asociaciones activas dentro del mismo transformador/mes, T05 conserva `BOUNDARY_UNALLOCATED`; si cambia de transformador, P3/P4 deben separar las filas por asociacion al construir cada entrada. Un cambio de macromedidor dentro del mes no se agrega por T05; su balance queda no evaluable hasta que P3/P4 acuerden un contrato consumidor compatible.

### Evidencia, frontera de integracion y estado

Fixtures `at-12-13-monthly-normalization.properties` y `r7-normalization-end-to-end.properties` son sinteticos. AT-12 verifica `1000` al inicio de enero y `1120` al inicio de febrero -> `120 kWh`. AT-13 cubre duplicado exacto/conflictivo, falta de frontera, decremento desconocido, reset segmentado, rollover declarado, energia negativa, intervalo solapado y corte de mes/asociacion. La prueba extremo a extremo normaliza macro `1000 kWh` y Smart Meter `800 kWh`, reutiliza T05/T06/T07 y contrasta independientemente `200 kWh`, `20%` y `CRITICAL` con umbral `15%`/K=1 solo para fixture.

P3/P4 deben mantener particiones y versiones coherentes, usar una estrategia/unidad explicitamente acordada, suministrar anclas al inicio/fin y en cambios topologicos, no contar el mismo ancla como delta dos veces en meses vecinos y no aceptar `INCOMPLETE` como energia mensual oficial. Para potencia muestreada deben conservar muestras de cierre y aplicar el gap declarado. P4 mantiene despacho, paralelismo y reduccion; este core no crea threads ni mecanismos de concurrencia.

El codigo y fixtures ejecutan localmente los casos indicados; no acreditan AT-18 completo (baseline en los dos consumidores), AT-19 anual, parser/CSV real, estabilidad de semantica docente o aprobacion de P3/P4. T08 figura parcial por esos gates; T09 no se inicia en este cierre. Conteos, JAR y comandos efectivos quedan en `09-testing.md` y `10-pendientes-trazabilidad.md`.

## 18. Remediación local de rendimiento REM-02

Se implementaron localmente PERF-01–05 sin cambiar P2-R7-POLICY-01 v0.1, la aritmética `BigDecimal`, estados/flags de calidad, cobertura ni procedencia. Topología y memberships usan agrupación, orden e índices inmutables; los solapamientos usan barrido; y `R7ProcessingContext` más `R7StreamingClassifier` permiten normalizar y balancear dispositivo-mes/transformador-mes/circuito-mes y clasificar con cursor temporal, sin guardar un conjunto anual de filas dentro del núcleo. Los meses faltantes deben enviarse explícitamente para romper la racha.

P3/P4 deben preferir la API incremental para el histórico grande, compartir el mismo `TopologyIndex` y contexto por versiones, conservar cada `NormalizationResult` hasta balancear su mes y mantener un cursor por entidad en orden cronológico. No debe marcarse balance completo sin todas las particiones/cobertura requeridas ni unir contextos/versiones. `R7Request.fromNormalizationResults` y la clasificación batch permanecen para compatibilidad, con coste de memoria proporcional al rango completo; no son necesarias en la nueva ruta para procesar el histórico.

Estado de código local: PERF-01–05 corregidos y probados; AUD-05 y los gates externos del dataset/contratos permanecen pendientes. El Quality Gate general sigue abierto. Ver `auditoria/10-remediacion-rendimiento.md` para complejidad, memoria, API, pruebas y límites; esta remediación no implementa workers, coordinación distribuida ni benchmarks comparativos de P4.

## 19. Remediación documental y preparación del gate local REM-03 (2026-11-29)

AUD-05 queda corregido en el README del artefacto y la descripción Maven: ahora reflejan el núcleo T04–T08 real y apuntan a sus límites provisionales. Se documenta y ejecuta una guía Java de integración P3/P4 con normalización, fábrica de procedencia, balance, clasificación batch/particionada, continuidad y reset por mes faltante. Se añaden pruebas de marzo/noviembre DST y ejecución del ejemplo; las verificaciones de duplicación y falta de población se agregan a una regresión de particiones existente. No cambia el contenido de P2-R7-POLICY-01 v0.1.

Se revalidaron AUD-01–04 y PERF-01–05 en el código, con resultados y limitaciones en `auditoria/13-matriz-cierre-hallazgos.md`. `mvn -f src/analitica-comun/pom.xml clean verify` concluye BUILD SUCCESS con 117 pruebas, 0 fallos, 0 errores y 0 omitidas. La API de records conserva ciertos overloads, no compatibilidad reflexiva, serializada o de igualdad. `R7ClassificationCursor` y las particiones son objetos en memoria atados al mismo contexto; mover una serie temporal entre JVM requiere un contrato versionado futuro.

El Quality Gate **local R7** queda APTO para continuar hacia T09; el Quality Gate **integral** permanece abierto por B04/B05, aprobación e integración P3/P4, AT-18 y AT-19 real. No se inicia T09 y la falta del CSV no se declara automáticamente bloqueante para trabajo independiente del simulador. Ver [`auditoria/14-veredicto-local-r7.md`](auditoria/14-veredicto-local-r7.md).