# Auditoría de generación de telemetría y escenarios — T10/T11

## T10 — dominio de telemetría

### Proyección R12 y validación

TelemetryReading contiene los siete componentes lógicos: meterId, transformerId, timestamp, voltageRms, activePower, cumulativeKwh y eventCode (src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/generation/TelemetryReading.java:12-43). El timestamp se parsea como fecha-hora local estricta; el constructor exige referencias no nulas y texto/eventCode con validación local. La topología resuelve IDs antes de construir los iteradores. Esto acredita la forma Java local, no la serialización Ice o conformidad con un contrato aprobado.

Las fixtures y ContractFixtureValidator se compilan/ejecutan en test scope. Su aceptación de rangos finitos, enum o tipos se refiere al esquema candidato, no debe extenderse como validación productiva. BigDecimal no codifica NaN ni infinito; un perfil que intente construir BigDecimal desde dichos valores falla antes de emitir. Los valores negativos y magnitudes arbitrarias sí se aceptan. Sin acuerdo de signo, rangos, escalas, tensión nominal y unidades no corresponde declarar esos valores inválidos ni atribuirles significado eléctrico oficial.

### Determinismo y concurrencia

El iterador conserva estado por dispositivo, genera ordinales en secuencia y deriva una semilla estable desde seed/tipo/ID y la muestra. El perfil recibe contexto con semilla de muestra, ordinal, Instant y categoría. Bajo la precondición de perfil puro/determinista, cambiar el orden de invocación entre dispositivos no cambia la secuencia de cada uno; TelemetryGeneratorTest lo contrasta. Si el caller usa Random global, reloj real o estado mutable compartido, la reproducibilidad no está garantizada: ese comportamiento está fuera del perfil puro documentado.

El runId no interviene en la semilla de telemetría. Cambiar runId conserva contenido lógico y cambia el messageId/correlación de transporte. El test T14 verifica el caso de dos corridas con factories iguales y runIds diferentes.

### Tiempo simulado, cadencias y energía

La muestra ordinal n parte del Instant inicial más n × cadence. El acumulador suma la potencia de la muestra previa × duración del intervalo en horas, con BigDecimal y contexto DECIMAL128 para el producto (TelemetryGenerator.java:89-110). Es una integración de retención de orden cero. La primera muestra conserva energía inicial; con N muestras se integran N−1 intervalos. No hay uso de reloj de pared en este cálculo.

Cadencias de 30 y 60 s son las fuente; T10 admite otros segundos enteros positivos como cadencia experimental. T14 exige motivo para desviaciones de 30/60. Los tests comparan ambos timelines/energías y usan oráculo de potencia constante. En BURST el runner solo elimina pacing de pared: los mismos streams generan timestamps y energía para el tiempo simulado (T14SimulationRunExecutorTest).

No se encontró un acumulador precalculado ni lista de toda corrida. Cada iterador usa O(1) estado, excluido el objeto de salida actual. La fuente produce bajo demanda.

### Zonas, rango temporal y límites numéricos

SIM-T10-01 es reproducible en zonas con retroceso DST porque la conversión a LocalDateTime descarta offset. El campo local no identifica el instante de forma reversible en esa hora. UTC y zonas sin transición no presentan este caso. SDD AT-02a exige conversión reversible según zona acordada; esa decisión está pendiente.

GenerationRequest requiere instante sin fracciones para R12, cadencia entera positiva, cantidad no negativa y energía inicial explícita. Instant.plus y la multiplicación de Duration pueden aún fallar si se pide una corrida que sale del rango temporal representable; no se verifican todos los extremos en el constructor del request. T14 valida el intervalo proyectado en su configuración, pero el API T10 puede usarse directamente. El riesgo aparece solo en límites de Instant o cadencias/cantidades extremas; no se midió una corrida prolongada. Recomendación: validar último instante al crear request y añadir prueba del límite sin simular millones de lecturas.

BigDecimal evita NaN/Infinity, pero no impide negativos, cantidades extremas, escalas altas ni desbordamientos de escala al operar. No hay política de rangos oficiales. No usar las curvas sintéticas como datos del inventario ni como reglas del sistema: perfiles y unidad de potencia son aportados por caller; la kW está identificada como propuesta local en comentarios.

## T11 — escenarios críticos

| Escenario | Auditoría de la transición |
|---|---|
| Caída de tensión | Valida umbral y valor medido frente al threshold caller-owned; reemplaza voltageRms del ordinal de evento. No se confirma unidad/código oficial. |
| Sobretensión | Aplica regla simétrica local para el valor eléctrico; requiere catálogo/código externo pendiente. |
| Tamper | Añade el código/evento sin alterar voltage ni power, de acuerdo con escenario de alarma. |
| Sobrecarga | La validación local exige valor de evento por encima del threshold, pero la lectura transformada ocurre después de la integración. Produce SIM-T11-01. |
| Last Gasp / interrupción | El wrapper de perfil introduce outageActivePower antes de que TelemetryGenerator integre; estado de energía se conserva sobre cada intervalo, incluso los ordinales que luego se omiten de salida. |
| Recuperación | Debe existir ordinal de recuperación posterior al evento; la lectura de recuperación lleva recoveryEventCode y vuelve a usar la potencia del perfil en ese ordinal. |

### Last Gasp en detalle

CriticalScenarioPlan ordena agendas y rechaza ordinales fuera de rango, conflictos/duplicados y planes incompatibles; los ordinales entre evento y recuperación se suprimen como payload, pero el iterador fuente avanza sobre ellos. La prueba de outage confirma que se omiten intermedios, que el evento presenta la potencia configurada y que con 0 kW el acumulado permanece constante hasta recuperación. Esto es una elección sintética: una interrupción no implica necesariamente que el medidor deje de medir instantáneamente; la señal y el formato final dependen del contrato.

Para potencia de interrupción Pout, intervalo Δt y acumulado inicial E, el acumulado en el siguiente ordinal generado es E + Pout × Δt_h. La recuperación no debe reiniciar E ni saltar a una energía de perfil recalculada desde cero. La implementación evita ese salto con el perfil envuelto. Las muestras intermedias omitidas siguen aportando intervalos a la energía; no se reduce el tiempo simulado por no transmitirlas.

Los eventos de Last Gasp cercanos al borde tienen restricciones: el plan requiere recoveryOrdinal > eventOrdinal y ambos dentro de la agenda; por ello un evento al último ordinal sin ordinal de recuperación posterior se rechaza. Los tests cubren un evento intermedio y una recuperación, pero no evento en ordinal 0, recuperación inmediata, ordinal final ni conteo 0/1. Agregar esos casos al remediar sin alterar el contrato.

## Reportes de cuadrilla/campo

FieldReport no hereda ni contiene TelemetryReading; contiene terminal, clase de reporte, clase/ID de activo y fecha-hora. La prueba verifica que los cuatro ejemplos son reportes separados sin campos eléctricos. FieldReportGenerator valida terminal y transformador conocido, pero T09 no modela fusibles ni acometidas/connection ID. Por tanto no se afirma validar esos activos contra el inventario. Categoría y prioridad de R1, catálogo de códigos y contrato de transporte siguen pendientes; no inventar medidas eléctricas para llenar esos campos.

## Cobertura de pruebas y faltantes

Las nueve pruebas T10 incluyen forma de siete campos, energía de perfil constante, seed repeatable, cadencia, orden entre dispositivos, categorías caller-owned, efecto de seed, IDs/rangos y fecha imposible. Las seis T11 cubren eventos configurables, Last Gasp con supresión, repetición, solapes/thresholds, cuatro reportes separados y referencias terminal/transformador.

No hay prueba que detecte el acumulado tras OVERLOAD; tampoco prueba de DST, corrida larga, bordes de Instant, BigDecimal de gran escala/signo, concurrencia de dos consumidores sobre un mismo iterador, Last Gasp en cada borde, ni tasa de materialización bajo millones de muestras. Esta auditoría no introdujo pruebas ni benchmarks.
