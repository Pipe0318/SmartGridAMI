# Hallazgos técnicos

Los hallazgos se limitan a evidencia verificable del código y criterios vigentes. Las limitaciones contractuales documentadas se etiquetan INFO y no se elevan a defecto sin requisito incumplido.

## SIM-T11-01 — potencia de sobrecarga no entra en el acumulador

- **Severidad:** HIGH
- **Archivo/líneas:** src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/scenario/ScenarioTelemetryGenerator.java:106-119,126-129; src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/generation/TelemetryGenerator.java:90-110.
- **Requisito afectado:** T10 coherencia de energía acumulada; T11 overload; R12 activePower/cumulativeKwh; AT-03.
- **Evidencia:** T10 integra previousPowerKw y actualiza dicho estado con los resultados del perfil. T11 aplica OVERLOAD después, copiando una lectura con activePower sustituida; cumulativeKwh se conserva sin ajuste. El siguiente intervalo vuelve a integrar la potencia de perfil anterior, no la potencia reportada en la lectura de sobrecarga.
- **Oráculo independiente y reproducción:** perfil constante 2 kW, cadencia 1 h, energía inicial 0 y tres muestras. La fórmula T10 declarada es E[n+1] = E[n] + P[n] × 1 h. t0: 0 kWh / 2 kW. Se programa OVERLOAD de 8 kW en t1: el registro reporta 2 kWh / 8 kW. Si esa potencia es la lectura instantánea que se retiene hasta t2, el acumulado correcto en t2 es 10 kWh; el código produce 4 kWh porque el estado interno conserva 2 kW. La prueba T11 comprueba activePower=8 en el evento (T11ScenarioTest.java:34-58), pero no el acumulado posterior.
- **Impacto:** la serie eléctrica es internamente incompatible en el evento y el intervalo siguiente; cualquier balance/consumo aguas abajo que use ambos campos obtiene resultados sesgados.
- **Corrección recomendada:** construir la potencia efectiva de escenario antes de alimentar el acumulador T10, o introducir una API de transición que actualice explícitamente potencia de estado y energía. Conservar el oráculo de cero-orden-hold y agregar aserciones antes/durante/después del evento. Si la semántica deseada es “solo alarma puntual”, definirla en contrato y no presentar la potencia alterada como potencia retenida.
- **Dependencias externas:** definición oficial de unidad y semántica de power/cumulative kWh; no se necesita para demostrar la inconsistencia frente a la regla local T10.

## SIM-T10-01 — pérdida de orden de pared en el retroceso DST

- **Severidad:** MEDIUM
- **Archivo/líneas:** src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/generation/TelemetryGenerator.java:89-100; TelemetryReading.java:12-43.
- **Requisito afectado:** T10 orden temporal y zona; AT-02a (proyección reversible según zona acordada); timestamp lógico R12.
- **Evidencia:** el generador calcula instantes crecientes como Instant, los convierte a la zona solicitada y descarta offset mediante toLocalDateTime(). El campo queda como cadena local estricta sin offset.
- **Reproducción:** inicio 2026-11-01T05:59:30Z, cadencia 30 s, zona America/New_York. La salida local pasa de 01:59:30 EDT a 01:00:00 EST aunque el instante avanza. Instantes distintos también pueden compartir la misma etiqueta local durante la hora repetida.
- **Impacto:** un receptor que ordene solo por timestamp R12 puede observar retroceso o ambigüedad. No ocurre en UTC ni en zonas sin cambios DST.
- **Corrección recomendada:** decidir y aprobar una representación temporal reversible (UTC, offset incluido o epoch más zona) o restringir/validar la zona a una que satisfaga el contrato. Agregar pruebas de salto hacia delante y atrás antes de declarar soporte de zona arbitraria.
- **Dependencias externas:** formato R12 y zona del contrato compartido aún pendientes; no afirmar que el formato local candidato sea contrato productivo.

## SIM-T09-01 — ID acepta sustituto Unicode no escalar y se serializa con pérdida

- **Severidad:** LOW
- **Archivo/líneas:** src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/domain/EntityId.java:6-18; transport/TransportEnvelope.java:49-55; generation/TelemetryGenerator.java:123-129.
- **Requisito afectado:** validación de identidad T09, unicidad de messageId T13 e independencia de semilla T10.
- **Evidencia:** EntityId comprueba blanco, controles y longitud en code points, pero no rechaza sustitutos aislados UTF-16. Tanto messageId como stableHash codifican String a UTF-8 con getBytes, que sustituye entradas UTF-16 malformadas por bytes de reemplazo. Dos Strings distintos pueden por ello compartir bytes, ID correlacionado o semilla.
- **Reproducción:** crear String.valueOf((char) 0xD800) como ID junto a "?", con el mismo tipo/run/secuencia; comprobar la salida UTF-8 de ambos y el messageId. El primero se acepta en T09 y la codificación lo reemplaza.
- **Impacto:** para IDs externos no restringidos a Unicode escalar, dos activos distintos pueden colisionar en correlación o reproducibilidad. Si el dataset oficial restringe IDs a ASCII/Unicode válido, el caso queda fuera de esa entrada.
- **Corrección recomendada:** rechazar sustitutos aislados en EntityId (validar pares surrogate), y decidir normalización/alfabeto solo con contrato aprobado. Añadir prueba negativa y prueba de unicidad del messageId.
- **Dependencias externas:** formato real de IDs del inventario y normalización contractual pendientes; la fuente no está disponible.

## SIM-T12-01 — cancelación sin conciliación/manifest parcial

- **Severidad:** MEDIUM
- **Archivo/líneas:** src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/execution/SimulationRunner.java:128-145,194-229; SimulationRunExecutor.java:55-70; RunManifest.java:10-20.
- **Requisito afectado:** AT-06 “contabilización de no ofrecidos y cierre sin fugas”; T14 manifest/cancelación.
- **Evidencia:** la interrupción cancela futures, cierra worker pool y vuelve a propagar InterruptedException. SimulationRunExecutor solo construye RunManifest después de que runner retorna normalmente. No existe resultado parcial/status CANCELLED que exponga generated/attempted/completed/failed/notOffered.
- **Reproducción:** bloquear un handler con latch, tener al menos un stream adicional pendiente, interrumpir el coordinador y capturar InterruptedException. Se verifica cierre, pero no queda objeto de ejecución que concilie mensajes antes de cancelación.
- **Impacto:** operación/soporte no puede auditar desde el resultado de corrida cuántos mensajes llegaron a ser generados, intentados, terminados o quedaron sin ofrecer. Los contadores atómicos internos dejan de estar accesibles.
- **Corrección recomendada:** propagar un resultado parcial inmutable con estado CANCELLED y contadores, o enriquecer la excepción con snapshot conciliado. Definir el significado de generated para fuentes lazy y ordinales suprimidos. Si AT-06 excluyera contabilidad en cancelación, actualizar el criterio antes de cerrar aceptación.
- **Dependencias externas:** interpretación de “no ofrecidos” en SDD; el runner puede preservar los contadores locales sin esperar receptores reales.

## SIM-T12-02 — streams duplicados pueden romper el orden por dispositivo

- **Severidad:** LOW
- **Archivo/líneas:** src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/execution/SimulationRunner.java:36-100,267-289; transport/TransportEnvelope.java:41-55.
- **Requisito afectado:** orden/identidad por dispositivo en T12/T13; AT-01/05.
- **Evidencia:** el runner garantiza ejecución secuencial dentro de cada DeviceStream, pero no mantiene un registro de claves (sourceKind, deviceId) para rechazar streams duplicados. Dos instancias con la misma identidad se pueden asignar a workers distintos. Ambas enumeran su primera muestra como ordinal cero; TransportEnvelope deriva sequence/messageId de esa identidad y ordinal.
- **Reproducción:** entregar dos DeviceStream con igual tipo/ID y payloads ordinales 0,1 a una corrida con dos workers; bloquear la primera emisión y permitir que la otra avance. Ambas pueden emitir sequenceNumber=1/messageId idéntico y sus secuencias pueden intercalarse. El TopologyStreamIterator T14 actual recorre mapas tipados únicos y no crea esta entrada duplicada.
- **Impacto:** violación bajo uso directo del API público o factory defectuosa; no se reproduce en el camino T14 con topología validada.
- **Corrección recomendada:** rechazar identidad duplicada al planificar streams o documentar y validar la precondición de unicidad. Añadir una prueba concurrente con identidad duplicada.
- **Dependencias externas:** no aplica al camino actual T14; política de namespace global queda pendiente por contrato.

## SIM-T13-01 — dependencia Ice productiva sin adaptador productivo

- **Severidad:** LOW
- **Archivo/líneas:** src/simulador-ami/pom.xml:27-31,85-120; src/simulador-ami/src/test/slice/; helper en src/simulador-ami/src/test/java/.../contractproposal/.
- **Requisito afectado:** separación entre puerto neutral, transporte provisional y transporte productivo; T13.
- **Evidencia:** Ice 3.7.11 aparece en scope compile; la generación Slice se ejecuta en generate-test-sources y el helper/adaptador están bajo src/test. El JAR no incluye bindings Slice ni clases Ice productivas, pero los consumidores del artefacto reciben la dependencia compile transitivamente.
- **Impacto:** acoplamiento/dependencia runtime de un protocolo aún no aprobado sin clase productiva que la utilice. No afecta las pruebas ni demuestra un defecto de comunicación.
- **Corrección recomendada:** mantener Ice en scope test mientras no exista adapter productivo; cuando se apruebe, separar el adapter o declarar explícitamente la dependencia productiva en el módulo que lo posea.
- **Dependencias externas:** la decisión final depende del transporte aprobado; no empaquetar por anticipado bindings de la propuesta.

## SIM-T14-01 — manifest no reconstruye factories (limitación explícita)

- **Severidad:** INFO — limitación documentada; no es defecto local aislado.
- **Archivo/líneas:** src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/execution/SimulationRunConfiguration.java:21-36; RunManifest.java:10-20; SimulationRunExecutor.java:30-59; docs/specs/persona-2/08-tasks.md:119-127; 09-testing.md:72.
- **Requisito afectado:** AT-05 reproducibilidad, trazabilidad de manifest.
- **Evidencia:** el manifest retiene config/scenarioId, contadores y métricas, pero la medición, DeviceStreamFactory, planes y código/versiones son suministrados por caller y no se serializan ni hashean. La documentación señala explícitamente que reproducir exige conservar tales referencias/versiones.
- **Impacto:** no se puede reproducir únicamente con el manifest si se pierde o cambia el factory/plan aunque la semilla/config sobreviva.
- **Reproducción:** conservar solo el RunManifest completado y volver a ejecutar sin la implementación usada para crear los streams; faltan artefactos para reconstruirla.
- **Recomendación:** para reproducción autónoma futura, versionar y registrar hash/identificador inmutable del factory, plan, topología y fuente; alternativamente mantener esta precondición explícita en el proceso de operación.
- **Dependencias externas:** contrato de manifest y almacenamiento de artefactos aún no fijados. La limitación no bloquea AT-05 bajo sus precondiciones documentadas.
