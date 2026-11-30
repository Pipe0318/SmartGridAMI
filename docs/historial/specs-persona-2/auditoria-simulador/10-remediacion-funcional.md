# SIM-REM-01 — Remediación funcional T09–T14

**Fecha:** 2026-11-29
**Base:** SDD Persona 2 v0.7.0.
**Alcance:** exclusivamente `src/simulador-ami/` y trazabilidad de `docs/specs/persona-2/`. Los nueve informes originales de `auditoria-simulador/01–09` se conservan.

SIM-REM-01 está implementado y verificado localmente. Este documento **no declara superado el Quality Gate**; su cierre queda pendiente de SIM-REM-02. La aceptación integral sigue abierta por las decisiones y evidencias externas listadas al final.

## Evidencia de regresión

Se añadieron regresiones focalizadas y se ejecutaron primero contra las rutas defectuosas. El primer comando focal terminó con 35 pruebas: 6 fallos reproducibles —dos oráculos de sobrecarga, dos validaciones de tiempo, una colisión Unicode y aceptación de streams duplicados—. Los detalles observados fueron 4 kWh en vez de 10 kWh, aceptación de la hora repetida de New York, aceptación de un último timestamp fuera del formato candidato, `messageId` idéntico para sustituto alto aislado y `?`, y ausencia de excepción ante identidad repetida.

Para cancelación se restableció temporalmente la conducta anterior de lanzar `InterruptedException` sin snapshot. Las dos regresiones de cancelación fallaron: no existía `snapshot()` y T14 no recibía evidencia parcial. Restaurada la implementación, ambas pasaron. El cambio temporal se revirtió antes de continuar.

Después de las correcciones, la ejecución focal abarcó 47 pruebas sin fallos, errores ni omisiones. La verificación limpia completa posterior se registra en «Verificación final».

## SIM-T11-01 — Sobrecarga y acumulación energética

- **Causa raíz:** `ScenarioTelemetryGenerator` sustituía `activePower` después de que `TelemetryGenerator` integrara la lectura. T10 retenía la potencia del perfil para el intervalo siguiente; la potencia de evento visible no alimentaba ese estado.
- **Reproducción antes:** perfil base 2, energía inicial 0, sobrecarga 8 en ordinal 1, cadencia experimental de una hora y tres muestras. La secuencia observada era 0, 2, 4 kWh; el oráculo de retención de orden cero exige 0, 2, 10 kWh. La regresión `overloadPowerFeedsTheFollowingZeroOrderHoldInterval` falló antes del cambio.
- **Corrección:** el perfil envuelto aplica `effectivePowerAt(ordinal)` antes de la integración. La lectura y el acumulador reciben una sola medición de potencia efectiva; se retiró la sustitución posterior para OVERLOAD y LAST_GASP. No se compensa el acumulador después de generar la lectura.
- **Cobertura después:** oráculo 2/8 kW y energía 0/2/10; eventos en ordinales 0, 1 y 2; cadencias 30 y 60 segundos; recuperación de la potencia base; repetibilidad; varias clases de escenarios en un plan; ejecución T14 REPLAY/BURST con la misma energía. No se convierte kW sintético en unidad contractual oficial.
- **Last Gasp:** se añadieron pruebas para ordinal inicial, recuperación inmediata, potencia de outage distinta de cero permitida por la política local, varias muestras omitidas, energía durante todo el tiempo simulado, recuperación sin reset y agenda de 0/1 muestra. También se admite un Last Gasp final sin ordinal de recuperación posterior; el factory anterior con recuperación explícita sigue disponible.
- **Archivos y líneas:** [ScenarioTelemetryGenerator.java](../../../../src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/scenario/ScenarioTelemetryGenerator.java:27), [CriticalScenarioPlan.java](../../../../src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/scenario/CriticalScenarioPlan.java:93), [CriticalTelemetryScenario.java](../../../../src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/scenario/CriticalTelemetryScenario.java:55), [T11ScenarioTest.java](../../../../src/simulador-ami/src/test/java/edu/icesi/smartgrid/ami/simulador/scenario/T11ScenarioTest.java:61), [T14SimulationRunExecutorTest.java](../../../../src/simulador-ami/src/test/java/edu/icesi/smartgrid/ami/simulador/execution/T14SimulationRunExecutorTest.java:130).
- **Compatibilidad:** no cambia los siete campos ni el formato timestamp. La energía ahora sigue la potencia efectiva ya reportada, conforme a la retención de orden cero de T10. Los constructores/factories de Last Gasp anteriores permanecen; se agregó una sobrecarga sin recuperación.
- **Memoria y concurrencia:** generación y acumulador siguen O(1) por iterador; agendas siguen O(E). No se comparten iteradores ni se altera el límite de workers.
- **Estado: CORREGIDO.**

## SIM-T10-01 — Timestamp local y DST

- **Causa raíz:** el generador derivaba cada muestra como `Instant`, pero proyectaba a `LocalDateTime` y descartaba el offset. Dos instantes del retroceso DST podían producir la misma hora local o una secuencia local decreciente.
- **Reproducción antes:** inicio `2026-11-01T05:59:30Z`, 30 s, `America/New_York`; el formato local avanzaba de `01:59:30` a `01:00:00`. La solicitud también aceptaba una muestra final fuera del rango imprimible por el formato candidato. Ambas aserciones de rechazo fallaron antes.
- **Corrección/mitigación:** `GenerationRequest` y `SimulationRunConfiguration` validan el timeline a partir de `Instant`, inicio, cadencia y ordinal final. Si una muestra cae dentro de una hora repetida, la configuración se rechaza explícitamente. Se valida el rango de `Instant` y que los extremos puedan expresarse con el formato local candidato de 19 caracteres. La secuencia de primavera se conserva como salto local `01:59:30` → `03:00:00`. No se cambian campos, offset en R12 ni el formato candidato.
- **Cobertura después:** UTC, `America/Bogota`, pliegue de `America/New_York`, salto hacia delante, años 0001/9999 y rechazo del segundo que excede el límite superior. T14 también rechaza la configuración ambigua antes de crear el adapter. Las pruebas focales pasan.
- **Archivos y líneas:** [TelemetryGenerator.java](../../../../src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/generation/TelemetryGenerator.java:169), [SimulationRunConfiguration.java](../../../../src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/execution/SimulationRunConfiguration.java:100), [TelemetryGeneratorTest.java](../../../../src/simulador-ami/src/test/java/edu/icesi/smartgrid/ami/simulador/generation/TelemetryGeneratorTest.java:208), [T14RunConfigurationTest.java](../../../../src/simulador-ami/src/test/java/edu/icesi/smartgrid/ami/simulador/execution/T14RunConfigurationTest.java:51).
- **Compatibilidad:** no cambia la API de lectura ni el candidato R12. Corridas cuyas muestras caerían en la hora repetida se rechazan mientras el contrato sin offset no pueda distinguirlas. Internamente la agenda conserva tiempo inequívoco mediante `Instant` más ordinal/cadencia.
- **Memoria y concurrencia:** validación O(1) de memoria, sin generar/materializar muestras; el recorrido considera transiciones de zona en el intervalo configurado. No crea tareas ni cambia concurrencia.
- **Decisiones pendientes:** P1/P3/P4 deben aprobar zona y representación temporal de R12. El rechazo es una restricción provisional, no una decisión contractual sobre zonas o formato.
- **Estado: CORREGIDO** localmente mediante rechazo explícito de las configuraciones no representables.

## SIM-T12-01 — Evidencia de cancelación y conciliación

- **Causa raíz:** la interrupción cancelaba futures y cerraba el pool, pero propagaba un `InterruptedException` sin resumen. `SimulationRunExecutor` solo construía `RunManifest` tras retorno normal; los contadores dejaban de ser accesibles.
- **Reproducción antes:** el test con latch no encontraba método `snapshot()` en la excepción; la ruta T14 no exponía contadores parciales. Al reinstaurar temporalmente esa conducta, ambas regresiones fallaron como se describe arriba.
- **Corrección:** se agregó `SimulationCancellationException extends InterruptedException` con `CancellationSnapshot` inmutable, por lo que el `throws InterruptedException` existente sigue siendo compatible. El snapshot distingue resumen parcial, generados, ofrecidos (`attemptedEmissions`), callback completado/fallido, payloads generados no ofrecidos y callbacks en curso/resultado desconocido. `EmissionPlan` permite conocer cardinalidad sin consumir la fuente: el snapshot expone opcionalmente muestras planificadas, mensajes planificados tras supresión, muestras suprimidas y muestras planificadas aún no generadas. Si la fuente lazy no declara cardinalidad o no se agotó, los totales quedan desconocidos.
- **Transporte T14:** `BoundedAttemptRegistry` cuenta intentos iniciados. Tras cerrar el handler/adaptador, la excepción enriquecida incluye outcomes ACK, rechazo y las demás categorías de fallo de transporte, más intentos en curso/de resultado desconocido (`attemptsStarted - totalAttempts`). La prueba interrumpe una llamada sin ACK y verifica que no se inventa confirmación.
- **AT-06:** satisface localmente la evidencia parcial que AT-06 solicita en cancelación, junto con cierre y límites ya existentes. No calcula el resto recorriendo/materializando fuentes; `plannedMessages` y `intentionallySuppressedMessages` son opcionales si no se puede demostrar su cardinalidad.
- **Archivos y líneas:** [SimulationRunner.java](../../../../src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/execution/SimulationRunner.java:161), [SimulationRunExecutor.java](../../../../src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/execution/SimulationRunExecutor.java:60), [EmissionPlan.java](../../../../src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/generation/EmissionPlan.java:1), [BoundedAttemptRegistry.java](../../../../src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/transport/BoundedAttemptRegistry.java:69), [TransportEmissionHandler.java](../../../../src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/transport/TransportEmissionHandler.java:32), [SimulationRunnerTest.java](../../../../src/simulador-ami/src/test/java/edu/icesi/smartgrid/ami/simulador/execution/SimulationRunnerTest.java:198), [T14SimulationRunExecutorTest.java](../../../../src/simulador-ami/src/test/java/edu/icesi/smartgrid/ami/simulador/execution/T14SimulationRunExecutorTest.java:225).
- **Compatibilidad:** los callers existentes continúan capturando `InterruptedException`; el subtipo añade acceso a snapshot. El `RunManifest` normal no se presenta como cancelado ni se fabrican métricas finales.
- **Memoria y concurrencia:** snapshot O(1) aparte de mapas de métricas ya acotados. `EmissionPlan` conserva evaluación lazy; cardinalidad se agrega solo desde metadatos declarados. Workers/pendientes siguen limitados por W+P. Cierre de adapter/executor, flag de interrupción y ausencia de threads worker con callbacks cooperativos verificados.
- **Límite:** no se garantiza terminar por fuerza un callback o factory caller-owned que ignore interrupciones. Si no termina en `terminationTimeout`, se informa operación en curso/desconocida y no se promete que el hilo haya terminado.
- **Estado: CORREGIDO** para callbacks cooperativos; el límite de código caller-owned no cooperativo queda explícito.

## SIM-T09-01 — Sustitutos UTF-16 aislados en EntityId

- **Causa raíz:** validación previa de blanco/control/longitud usaba conteo de puntos de código, pero no rechazaba pares sustitutos malformados. La conversión estándar a UTF-8 reemplazaba el sustituto por `?` y podía colisionar en seed o `messageId`.
- **Reproducción antes:** `U+D800` y `?` producían el mismo `messageId` `p2-local:cnVu:SMART_METER:Pw:1`; la regresión falló antes.
- **Corrección:** `EntityId` valida pares sustitutos antes del hashing/codificación y rechaza sustitutos altos o bajos aislados.
- **Cobertura después:** Unicode BMP válido y carácter suplementario válido se conservan literalmente; alto/bajo aislado se rechazan; cadenas NFC/NFD válidas no se normalizan y generan identidades distintas.
- **Archivos y líneas:** [EntityId.java](../../../../src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/domain/EntityId.java:10), [TopologySnapshotTest.java](../../../../src/simulador-ami/src/test/java/edu/icesi/smartgrid/ami/simulador/topology/TopologySnapshotTest.java:135).
- **Compatibilidad:** no se agrega alfabeto, normalización ni regla contractual adicional; solo se rechaza texto UTF-16 que no representa valores escalares Unicode.
- **Memoria y concurrencia:** recorrido O(longitud del ID), memoria adicional O(1); la identidad es inmutable y segura para compartir.
- **Estado: CORREGIDO.**

## SIM-T12-02 — Identidad duplicada de DeviceStream

- **Causa raíz:** el runner secuenciaba cada instancia de stream, pero no verificaba la clave `(SourceKind, EntityId)`. Dos streams podían emitir ordinal 0 y el mismo `messageId` desde workers concurrentes.
- **Reproducción antes:** dos streams SMART_METER con el mismo ID no lanzaban excepción; la regresión falló antes. Después, el runner rechaza el segundo al admitirlo. Una prueba concurrente adicional permite el mismo texto en namespaces SMART_METER y MACRO_METER, con message IDs diferentes. T14 conserva ese comportamiento en la ruta topológica integrada.
- **Corrección:** conjunto de identidades observado por el coordinador; la comprobación sucede antes de someter cada nuevo stream. La detección tardía no revierte callbacks ni emisiones ya aceptadas.
- **Archivos y líneas:** [SimulationRunner.java](../../../../src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/execution/SimulationRunner.java:32), [SimulationRunnerTest.java](../../../../src/simulador-ami/src/test/java/edu/icesi/smartgrid/ami/simulador/execution/SimulationRunnerTest.java:278), [T14SimulationRunExecutorTest.java](../../../../src/simulador-ami/src/test/java/edu/icesi/smartgrid/ami/simulador/execution/T14SimulationRunExecutorTest.java:161).
- **Compatibilidad:** el uso directo que antes aceptaba dos streams de misma clase/ID ahora falla explícitamente. Los namespaces tipados se conservan; no se impone unicidad global del texto del ID.
- **Memoria y concurrencia:** el conjunto retiene O(D) claves de dispositivos observados durante la corrida, no O(mensajes). Solo lo modifica el coordinador; procesamiento, iteradores lazy, pool y límites W+P no cambian.
- **Estado: CORREGIDO.**

## SIM-T13-01 — Scope de Ice

- **Causa raíz:** Ice 3.7.11 estaba en scope compile aunque ninguna clase productiva importaba ni invocaba Ice; Slice y adaptador se generan/usan en pruebas.
- **Reproducción antes:** la auditoría y el árbol previo mostraban `com.zeroc:ice` en compile. La búsqueda de imports/uso Ice en `src/main/java` no encontró dependencia de código productivo.
- **Corrección:** Ice permanece en versión 3.7.11, pasa a scope `test`; generación Slice sigue en `generate-test-sources`, Failsafe y las 15 pruebas loopback se conservan.
- **Verificación después:** `dependency:tree` muestra `com.zeroc:ice:3.7.11:test`; `clean verify` mantiene las IT. El JAR contiene APIs propias, no bindings, fixtures o clases de prueba Slice.
- **Archivos y líneas:** [pom.xml](../../../../src/simulador-ami/pom.xml:23), [IceContractIT.java](../../../../src/simulador-ami/src/test/java/edu/icesi/smartgrid/ami/simulador/contractproposal/IceContractIT.java:1), `src/simulador-ami/src/test/slice/`.
- **Compatibilidad:** las compilaciones/ejecuciones de prueba funcionan; consumidores del artefacto ya no reciben Ice transitivamente. No se implementa adaptador productivo definitivo.
- **Memoria y concurrencia:** se elimina dependencia runtime no usada del classpath consumidor; no cambia código ni concurrencia productiva. Slice sigue siendo test-only.
- **Estado: CORREGIDO.**

## SIM-T14-01 — Reproducibilidad autónoma desde RunManifest

- **Causa raíz/evidencia previa:** `MeasurementProfile`, `DeviceStreamFactory`, planes y contenido topológico son aportados por caller; el manifest conserva configuración y métricas, no esas implementaciones. No hay requisito aprobado de reconstrucción autónoma desde el manifest.
- **Reproducción:** conservar solo el manifest no basta para recrear perfiles/planes caller-owned. No se añadieron hashes o versiones que no puedan verificarse.
- **Tratamiento posterior:** se mantiene como limitación documentada. Para reproducir deben conservarse juntos: configuración completa y `runId`; topología y fuente/dataset exactos; perfiles y factories usados; planes de escenarios/reportes y sus códigos; versión/fuente del simulador y dependencias; versión de Java y reglas TZDB aplicables; selector y configuración del adapter, además de la evidencia de entrada/salida que no contenga secretos. El `scenario.id` por sí solo no sustituye estos artefactos. No se atribuyen hashes a archivos que no los tienen.
- **Archivos y líneas:** [SimulationRunConfiguration.java](../../../../src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/execution/SimulationRunConfiguration.java:21), [RunManifest.java](../../../../src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/execution/RunManifest.java:10), [SimulationRunExecutor.java](../../../../src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/execution/SimulationRunExecutor.java:30), [10-pendientes-trazabilidad.md](../10-pendientes-trazabilidad.md).
- **Compatibilidad, memoria y concurrencia:** sin cambios de API, cómputo o memoria.
- **Decisión pendiente:** P1/P3/P4 confirman si basta reproducibilidad bajo precondiciones o se requiere reconstrucción autónoma versionada.
- **Estado: LIMITACIÓN DOCUMENTADA.**

## Verificación final y decisiones abiertas

`mvn -f src/simulador-ami/pom.xml clean verify`: BUILD SUCCESS; Surefire 68 y Failsafe 15, total 83; cero fallos, errores u omitidas según los reportes XML. `dependency:tree` terminó BUILD SUCCESS con Ice en test scope. `jar tf` no muestra bindings Slice, fixtures, clases de prueba ni dependencias de terceros dentro del JAR. La revisión de `src/main/java` no encontró imports/uso de Ice. No se ejecutaron benchmarks comparativos de P4. La revisión `git diff --check` y el chequeo de whitespace se registran en la trazabilidad.

Pendiente para P1/P3/P4: aprobación del formato temporal/zona R12 y estrategia de DST; unidades/signo y catálogos de evento; Slice y semántica de ACK, rechazo, idempotencia y retry; namespaces/globalidad de IDs si se requiere; confirmar necesidad de reconstrucción autónoma del manifest. Bloqueantes integrales vigentes: receptores reales de P3/P4, contrato compartido aprobado y dataset/diccionario B04. AT-21/22 y benchmarks permanecen dirigidos por P4.

**Estado de SIM-REM-01:** trabajo local realizado; Quality Gate local sigue abierto hasta SIM-REM-02. No se inició T15 ni se ejecutaron commit/push.
