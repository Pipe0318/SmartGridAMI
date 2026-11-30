# Entrega final de Persona 2 — Smart Grid AMI

**Fecha:** 2026-11-29
**Base:** cambios propios sobre `316db5c`, integrados con `origin/develop` en `3a6c09c` antes del commit de entrega.
**Alcance:** simulador AMI, analítica común R7 y preparación de datos propia de P2.

## A. Resumen ejecutivo

Quedaron implementados y verificados localmente el simulador configurable, el cliente Ice de P2 contra un contrato Slice provisional, la biblioteca R7, el lector CSV streaming configurable, las APIs de preparación por lotes, cuarentena y procedencia, y comparadores de salidas. Los gates locales actuales pasan: 88 pruebas del simulador (72 Surefire + 16 Failsafe) y 129 de analítica común. El JAR R7 se instaló en Maven local y el ejemplo sintético del simulador ejecutó tres streams y nueve mensajes.

La fuente docente real no se inspeccionó. El host SSH no tiene una clave conocida que se haya confirmado por un canal independiente; por seguridad no se aceptó la huella anunciada ni se intentó el acceso en esta continuación. Por eso T15 y la preparación fuente-específica de T19 quedan pendientes. No se inventan esquemas, mappings ni unidades. La aceptación con receptores P3/P4, el contrato de equipo y los resultados anuales/comparativos tampoco se presentan como realizados.

## B. Estado de T00–T26

`Completa local` significa que el entregable propio P2 tiene implementación y evidencia local. `Parcial` identifica decisiones o evidencia externa, o una limitación propia expresamente registrada. `Bloqueada` identifica un requisito que no se puede ejecutar sin su fuente externa.

| Tarea | Estado final | Evidencia / pendiente concreto |
|---|---|---|
| T00 | Completa | Bootstrap y gate del entorno ya aprobados; sin cambios globales. |
| T01 | Completa | Inventario y toolchain existentes reutilizados. |
| T02 | Parcial | Propuesta R12/R1 versionada y cliente implementado; falta acuerdo P1/P3/P4 y aceptación contractual. |
| T03 | Parcial | Política P2-R7 v0.1 y oráculos locales; umbrales, fórmula y semántica oficiales requieren decisión externa. |
| T04 | Completa local | Dominio R7 y fixtures propios. |
| T05 | Completa local | Balance mensual por transformador y oráculos sintéticos. |
| T06 | Completa local | Balance mensual por circuito, cobertura y flags; regla oficial aún provisional. |
| T07 | Completa local | Clasificación y rachas con política versionada; umbrales oficiales pendientes. |
| T08 | Parcial | Normalización R7 configurable y verificada sintéticamente; perfil del CSV real pendiente. |
| T09 | Completa local | Topología, dispositivos, asociaciones y validación local; aceptación contractual externa pendiente. |
| T10 | Completa local | Generación determinista, secuencias por dispositivo y energía acumulada. |
| T11 | Completa local | Eventos críticos y reportes de campo separados; catálogo oficial pendiente. |
| T12 | Completa local | Runner concurrente con concurrencia/pendientes acotados, métricas, cancelación y gestión de fallos. |
| T13 | Completa local | Puerto, registro acotado y adaptador cliente Ice productivo provisional; receptores externos pendientes. |
| T14 | Parcial | `SimulationMain`, perfiles y ejecución configurables; SIM-T14-01 permanece como limitación del manifiesto caller-owned. |
| T15 | Bloqueada en fuente | Inspector read-only listo; no se obtuvieron tamaños, cabeceras ni muestras reales por host key no verificada. |
| T16 | Completa local | Mapping explícito, validación por rol, diagnóstico y cuarentena; nombres reales de columnas no observados. |
| T17 | Completa local | Lectura CSV streaming, batches acotados, mapper/sink intercambiables y SHA-256. |
| T18 | Completa local | Resumen conciliable, comparador de referencia y reconciliador R7; checkpoint/idempotencia pertenecen al sink consumidor. |
| T19 | Bloqueada en fuente | La preparación está habilitada por APIs, pero no se puede seleccionar y validar mapping/semántica/año real sin los CSV y su diccionario. |
| T20 | Completa local | Cliente Ice reusable para telemetría; faltan contrato aprobado y prueba con receptor monolítico real. |
| T21 | Completa local | El mismo cliente es configurable para el receptor distribuido; falta prueba con P4. |
| T22 | Completa local | Artefacto Maven, APIs, guía, fixtures y ejemplos disponibles; falta evidencia de consumo desde ambos módulos. |
| T23 | Parcial | Comparadores implementados y probados con oráculos sintéticos; no se recibieron exportaciones anuales de P3/P4. |
| T24 | Parcial | Ejecución local y una medida de capacidad disponibles; perfiles coordinados y benchmark comparativo son externos. |
| T25 | Parcial | Oráculos matemáticos y reconciliación local; validación anual contra datos/resultados externos pendiente. |
| T26 | Completa | README propios, handoff, decisiones provisionales, trazabilidad y este informe actualizados. |

## C. Quality Gate local de R7

**APTO.** `mvn -f src/analitica-comun/pom.xml clean verify` terminó `BUILD SUCCESS`: 129 pruebas, cero fallos, errores u omitidas. `mvn -f src/analitica-comun/pom.xml clean install` también terminó correctamente e instaló `edu.icesi.smartgrid.ami:analitica-comun:0.1.0-SNAPSHOT` en el Maven local. El gate acredita el código y fixtures locales; no valida la fuente docente ni resultados anuales. El veredicto histórico de R7 está en `auditoria/14-veredicto-local-r7.md`.

## D. Quality Gate local del simulador

**APTO.** La ejecución final de `mvn -f src/simulador-ami/pom.xml clean verify` terminó `BUILD SUCCESS`: Surefire 72 + Failsafe 16 = 88, cero fallos, errores u omitidas. `IceContractIT` usa TCP loopback real, con communicators separados y collocation desactivado; no usa los receptores P3/P4. El cierre histórico SIM-REM-02 de 83 pruebas no se sobrescribió; este informe y `09-testing.md` registran la ejecución posterior de 88.

SIM-T14-01 permanece como limitación documentada: la reconstrucción autónoma del manifiesto de planes/factories caller-owned no se afirma. No afecta al gate local ejecutado ni se disfraza como resultado medido.

## E. Funcionalidades implementadas

- Topología inmutable con circuitos, transformadores, Smart Meters, macromedidores y terminales; validación de IDs, referencias y asociaciones.
- Generación por stream determinista, escenarios críticos configurables, acumulación energética y reportes de campo independientes de telemetría eléctrica.
- Runner con workers y cola/pendientes limitados, contrapresión, cancelación, fallos, timeout/cierre y registro de intentos acotado.
- `SimulationMain` carga un archivo `.properties`, genera topología y flujos, ejecuta modo `local` o `ice` y muestra estado/resultados/métricas. `simulation.properties.example` contiene datos sintéticos explícitos, sin endpoints de producción.
- Cliente Ice concurrente configurable, sin reintentos automáticos; conserva correlación, corrida, secuencia y payload, clasifica rechazo, timeout ambiguo, conexión, protocolo y respuesta no clasificable, y no interpreta ACK como persistencia.
- Lector CSV streaming con delimitador/charset/mapping explícitos, cabeceras y conversiones validadas, batches acotados, diagnósticos/cuarentena, conciliación y SHA-256 de la lectura.
- Adaptación neutral a modelos R7/topología existente, normalización con política versionada y procesamiento por particiones. `ReferenceBalanceComparator` compara filas de referencia mapeadas; `R7ResultReconciler` compara resultados tipados con cobertura, flags, clasificación, versiones y tolerancias.

## F. Dataset realmente inspeccionado

**No se inspeccionó ningún CSV del servidor.** La ruta y nombres comunicados son `~/ingesoft_iv_proyecto_final_datos/dataset_anual_completo/` y `balance_mensual_referencia.csv`, `circuitos.csv`, `eventos_cuadrillas.csv`, `medidores.csv`, `telemetria_ami_piloto.csv` y `transformadores.csv`. El total aproximado de 50 GB es una estimación reportada, no medida.

El PDF original del Parcial 2, consultado localmente, describe en F9 los siete campos lógicos R12 (`meter_id`, `transformer_id`, `timestamp`, `voltage_rms`, `active_power`, `cumulative_kwh`, `event_code`), timestamp de segundos, cadencia fuente de 30/60 segundos, eventos críticos, reportes de campo y balances mensuales por transformador/circuito. No publica cabeceras ni describe el esquema de estos seis CSV.

Por tanto siguen **desconocidos** los tamaños reales, encabezados, separador, encoding, tipos concretos, relaciones observadas, zona temporal, unidades/signo, semántica de energía/potencia, orden físico, duplicados, granularidad, cobertura y compatibilidad del balance de referencia. No se descargó ni modificó el dataset y no se instalaron paquetes remotos.

El host `10.147.20.65` no tiene una entrada confiable en `known_hosts`. Una huella Ed25519 anunciada en un intento anterior (`SHA256:xP1Z4YgaS2uidLi4hSex/AKtQAo2XlMAwJSu93jPy30`) no se verificó independientemente. No se aceptó la clave, no se desactivó su comprobación y no se intentó autenticar en esta continuación. Para inspeccionar, el propietario debe confirmar la huella por canal independiente y contar con identidad autorizada; luego se ejecuta el inspector documentado.

## G. Estrategia de procesamiento

`CsvStreamingReader` recorre una ruta externa una vez, requiere configuración explícita y no carga el archivo completo. `DatasetCsvProcessor` entrega como máximo el tamaño de lote configurado al sink del consumidor, reporta registros inválidos con ubicación y conserva conteos/digest. R7 recibe observaciones tipadas y metadatos/política/topología versionados; los balances se solicitan por mes y por conjuntos de particiones, no materializando todo el año en `R7Request`.

Los sinks y cuarentena son interfaces del consumidor; no se crea staging ni base temporal P2. La limpieza y la idempotencia durable de una reejecución pertenecen al consumidor. El orden real de CSV no se observó, de modo que no se declara que el año pueda agruparse en memoria ni se afirma que el origen venga ordenado. Si el perfil revela datos desordenados, el consumidor debe proveer particionamiento externo acotado: scratch en una ruta configurada, permisos del proceso, espacio dimensionado para el original y corridas intermedias, subdirectorio propio por run ID y borrado limitado a ese subdirectorio después de confirmar la salida. Si requiere reanudación, debe conservarlo bajo política explícita. No se limpia un padre compartido ni temporales ajenos. Esa estrategia no puede seleccionarse ni probarse sin conocer esquema y orden reales; está descrita en `scripts/datos/README.md`.

## H. Contrato Ice y estado

No se encontró un Slice acordado compartido. Se implementó `P2-CONTRACT-01 v0.1` en `src/simulador-ami/src/main/slice/proposal/R12FieldReportsV1.ice`, etiquetado **provisional de Persona 2**, y se genera como fuente principal para que el JAR contenga bindings consumibles. La dependencia `com.zeroc:ice:3.7.11` es productiva porque el adaptador vive en `src/main`.

El contrato separa los siete campos R12 de los metadatos de transporte de corrida/secuencia y define un canal independiente para reportes de campo. No es aprobación de P1/P3/P4. La unidad wire de `active_power`, formato/zona de timestamps, catálogo de códigos, semántica de ACK, idempotencia y retry requieren acuerdo. El cliente no reintenta; un ACK solo confirma la etapa opaca que informa el proxy.

## I. APIs disponibles

- Simulador: `SimulationMain.execute(Properties)`, `SimulationRunConfiguration`, `SimulationRunExecutor`, `SimulationRunner`, `TopologySnapshot`, generadores de telemetría/escenarios/reportes, `LocalValidationTransportAdapter` y `ProvisionalIceTransportAdapter`.
- Configuración Ice: proxies de telemetría y reportes, timeout de invocación y zona de reportes en properties; el ejemplo no contiene endpoints reales.
- Datos: `CsvStreamingReader`, `CsvColumnMapping`, `CsvRowMapper`, `DatasetCsvProcessor`, `DatasetProcessingSummary`, `RecordMappingException` y callbacks de batch/cuarentena.
- Analítica: artefacto Maven `edu.icesi.smartgrid.ami:analitica-comun:0.1.0-SNAPSHOT`; modelos `TopologySnapshot`/R7, `R7ProcessingContext`, `MonthlyEnergyNormalizer`, calculadores mensuales, `R7StreamingClassifier`, `ReferenceBalanceComparator` y `R7ResultReconciler`.
- Guía de integración R7: `auditoria/12-guia-integracion-r7.md`; guía de preparación histórica: `18-dataset-implementacion.md` y `scripts/datos/README.md`.

## J. Pruebas ejecutadas

| Verificación | Resultado |
|---|---|
| Simulador `clean verify` | 72 Surefire + 16 Failsafe = 88; 0 fallos, 0 errores, 0 omitidas; BUILD SUCCESS |
| Analítica `clean verify` | 129; 0 fallos, 0 errores, 0 omitidas; BUILD SUCCESS |
| Analítica `clean install` | BUILD SUCCESS; 129 pruebas; SNAPSHOT instalado en Maven local |
| Inspector `scripts/datos/tests/inspector-script-test.ps1` | PASS; sintaxis/guardas sin red |
| CLI con configuración de ejemplo | 3 streams, 9 generados/intentos, 0 fallidos; BUILD SUCCESS |
| TCP loopback Ice | 16 Failsafe aprobadas; no receptores externos |
| Inspección de JAR | bindings Slice provisional incluidos; sin clases de test/IT/fixtures en ambos JAR |
| Dependency tree runtime | Simulador: Ice 3.7.11; analítica común: árbol vacío |

La corrida local puntual de capacidad (1.001 dispositivos, dos muestras, 16 workers, 64 pendientes) obtuvo 2.002 intentos, cero fallos y 117 ms en el manifiesto; el buffer retuvo 256 y desalojó 1.746. No se conoce hardware por límites de WMI. No es comparativo ni se extrapola.

## K. Comandos verificados

Desde la raíz, en Windows PowerShell o shell POSIX:

```text
mvn -f src/simulador-ami/pom.xml clean verify
mvn -f src/analitica-comun/pom.xml clean verify
mvn -f src/analitica-comun/pom.xml clean install
mvn -f src/simulador-ami/pom.xml dependency:tree -Dscope=runtime
mvn -f src/analitica-comun/pom.xml dependency:tree -Dscope=runtime
```

Ejecución sintética local en PowerShell:

```powershell
mvn -f src/simulador-ami/pom.xml org.codehaus.mojo:exec-maven-plugin:3.5.0:java '-Dexec.mainClass=edu.icesi.smartgrid.ami.simulador.execution.SimulationMain' '-Dexec.args=src/simulador-ami/simulation.properties.example'
```

Ejecución equivalente en Linux/macOS:

```sh
mvn -f src/simulador-ami/pom.xml org.codehaus.mojo:exec-maven-plugin:3.5.0:java -Dexec.mainClass=edu.icesi.smartgrid.ami.simulador.execution.SimulationMain -Dexec.args=src/simulador-ami/simulation.properties.example
```

Prueba del inspector en Windows (no conecta al host):

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/datos/tests/inspector-script-test.ps1
```

La ejecución Ice requiere una copia de configuración externa con `transport.adapter_id=ice`, `ice.telemetry_proxy`, `ice.field_report_proxy`, `ice.invocation_timeout_ms` y `ice.field_report_zone`. Debe ejecutarse solo cuando los proxies compatibles existan; no se define endpoint de producción en el repositorio.

## L. Handoff a P3 y P4

1. Construir/instalar R7 con `mvn -f src/analitica-comun/pom.xml clean install` y declarar la coordenada Maven de I. Usar la guía de integración y los tipos/versiones R7 públicos; no acoplar la biblioteca a Ice o persistencia.
2. Para historia, proporcionar ruta compartida del CSV, charset/separador, cabeceras observadas, versión del mapping, estrategia, zona/unidades, topología y política R7. Consumir `DatasetCsvProcessor` mediante un sink propio por lotes y conectar cuarentena a su salida administrada. Verificar orden antes de decidir si hace falta particionamiento externo.
3. Para comparar, mapear filas de balance a `ReferenceBalanceComparator.Row` solo después de validar unidades/granularidad; adaptar exportaciones R7 versionadas a `R7ResultReconciler`.
4. Para simulación, iniciar `SimulationMain` con properties de topología y mediciones revisadas. Proveer endpoint de cada proxy, timeout y zona de reportes en modo Ice. El consumidor debe implementar sus receptores conforme al Slice acordado; el ejemplo `local` solo valida en memoria.
5. P1/P3/P4 deben reemplazar o aceptar explícitamente el contrato Slice provisional y acordar unidades, timestamps, catálogos, ACK e idempotencia antes de despliegue. P3/P4 son responsables de receptor, persistencia y lectura de sus arquitecturas.

## M. Decisiones provisionales

- P2-CONTRACT-01 v0.1 se usa para que exista cliente Ice productivo compilable; no se declara oficial.
- Power activa Java se expresa en kW y se mapea sin escala a `double`; unidad de wire por confirmar. Se rechazan valores no finitos y subdesbordamiento no nulo.
- Reportes con `Instant` se proyectan a la cadena del Slice usando zona configurada explícitamente.
- No se reintenta ninguna llamada porque no hay semántica de idempotencia/recibo acordada.
- Los IDs, mediciones, perfil, eventos y reportes de `simulation.properties.example` son sintéticos, nunca inferidos del dataset.
- No se asume encoding, delimitador, cabeceras, orden, semántica de medidas ni zona del dataset.

## N. Dependencias externas pendientes

- Verificación independiente de la host key SSH y acceso autorizado al directorio de datos.
- Diccionario de columnas y aclaraciones de unidades, signo, zona, resets de acumuladores, cadencia y orden de CSV.
- Acuerdo de P1/P3/P4 del contrato Slice, R12/R1, ACK, errores y correlación.
- Receptores Ice compatibles y configuración segura suministrada por P3/P4.
- Corridas/exports anuales de las dos arquitecturas, construcción consumidora R7 y benchmark dirigido por P4.
- Decisiones oficiales de fórmula, umbrales y cobertura matemática R7.

## O. Limitaciones conocidas

- T15/T19 no incluyen cabeceras/mapping docente ni prueba anual real; no se declara el esquema del dataset.
- No se implementó ni probó staging temporal externo para un dataset que resulte desordenado; el orden debe perfilarse antes de elegirlo. El lector actual no carga el CSV entero.
- La reanudación idempotente depende del sink de P3/P4; P2 no implementa persistencia.
- Ice loopback es evidencia de protocolo local provisional, no integración de arquitectura.
- SIM-T14-01 se conserva: reconstrucción autónoma de contexto caller-owned no demostrada.
- La medición de 117 ms es una muestra puntual local; no es benchmark ni resultado comparativo.

## P. Archivos propios modificados

- `docs/specs/persona-2/08-tasks.md`, `09-testing.md`, `10-pendientes-trazabilidad.md`, `19-estado-final-persona-2.md`, este informe nuevo `20-entrega-final-persona-2.md`.
- `src/simulador-ami/README.md`, `pom.xml`, `simulation.properties.example`; `SimulationMain`, `LocalValidationTransportAdapter`, `ProvisionalIceTransportAdapter`, Slice provisional, `SimulationRunner`; pruebas `SimulationMainTest`, `SimulationRunnerTest`, `IceContractIT`; eliminación del adaptador y Slice de prueba duplicados que fueron movidos a main.
- `src/analitica-comun/README.md`; `ReferenceBalanceComparator`, `R7ResultReconciler` y sus dos pruebas.
- `scripts/datos/README.md`.

El directorio de enunciado `docs/enunciado parcial 2/` permanece untracked y sin modificación. No se cambiaron módulos ajenos, builds globales, base de datos ni infraestructura.

## Q. Trabajo exclusivo de otros integrantes

P3/P4 poseen receptores, persistencia, consultas y operación de sus arquitecturas; P4 coordina el experimento comparativo. El equipo (P1/P3/P4) formaliza o reemplaza contratos compartidos. El despliegue final y la ejecución comparativa no son tareas P2. P2 entrega cliente, generadores, R7, datos preparados y documentación de integración.

## R. Veredicto de finalización individual

**Implementación propia lista para integrar con estado condicionado por la fuente docente.** El código P2 local que puede desarrollarse sin esquemas ni servicios externos quedó implementado y con gates locales aprobados. No se declara el cierre total de T00–T26: T15 y T19 requieren acceso seguro y perfilado real del dataset antes de concretar y verificar su mapping; T23–T25 requieren outputs, consumidores y experimento de las otras arquitecturas. El próximo paso para cerrar el tramo de datos es que el propietario confirme la host key por un canal independiente y facilite acceso autorizado; luego P2 puede inspeccionar muestras pequeñas y cerrar el mapping sin descargar los 50 GB.
