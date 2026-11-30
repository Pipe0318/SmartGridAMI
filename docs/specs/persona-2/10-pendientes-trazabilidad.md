# Decisiones abiertas, trazabilidad y evidencias

## Insumos que debe aportar el equipo

| ID | Insumo / decisión | Impacto | Prioridad |
|---|---|---|---|
| B01 | Acuerdo de estructura exclusivamente propia, JDK/Ice, toolchain Slice, build y ramas; no existe repo implementado (F4) | Resuelto en T00; decisiones, rama conservada y comandos registrados en `13-bootstrap.md` | Cerrado para T00 |
| B02 | R1/R7/R12 literales en F9 y refinamientos F7; confirmar códigos estandarizados, unidades, zona y reportes | Esquema, eventos, semántica R7 | T02 propuesta validada localmente con 20 pruebas exitosas; firma/catálogo/acuerdos de receptores pendientes |
| B03 | Deployment corregido/refinado y contratos de ingesta monolito/distribuido (Slice, proxies, modos Ice, transporte, puertos, formato, ACK) | Adaptadores y medición de entrega | Bloqueante para integración real |
| B04 | Inventariar CSV estructurados de topología, datagramas y balance; obtener diccionario, cadencia, unidades, zona, acumulado vs intervalo y resets | Mapeo, normalización y fidelidad real | SSH alcanzó `10.147.20.65:22`, pero no se autenticó por `Host key verification failed`; archivos/esquema/semántica no inspeccionados. No se acepta ni guarda una clave sin confirmar su huella por canal confiable. |
| B05 | Umbral de pérdidas, persistencia temporal, política de faltantes, precisión, definición de circuito y posible macro de cabecera | Clasificación y calidad R7 | P2-R7-POLICY-01 v0.1 en 17 propone reglas; parámetros productivos y aprobación siguen pendientes |
| B06 | Interfaces y permisos de consumo por arquitectura, coordinados por P3/P4; acceso a la ubicación externa del dataset | Integración de datos preparados y verificación de consulta | No asigna a P2 bases de datos ni persistencia definitiva; P2 entrega lotes/manifiestos por sink neutral. |
| B07 | Patrones de procesamiento analítico acordados, interfaz de invocación y particionado | Ejecución dual y evidencia de fidelidad | Bloqueante para integración analítica |
| B08 | Tres QAW propuestos disponibles F7 pp. 17–19; confirmar versión final, límites de hardware/red y protocolo P4 | Niveles y objetivos de carga, mediciones comparables | Bloqueante para benchmark definitivo |
| B09 | Aclarar alcance y significado de frecuencia 30/60 s, población conceptual y 15–25 millones de datagramas/día | Oferta simulada, interpretación de carga y QAW | Inconsistencia aritmética documentada en 03; explicación y alcance pendientes de P1/docentes/P4, sin hipótesis adoptada |

No hace falta enviar todo el dataset anual para diseñar el parser: inicialmente bastan cabeceras, diccionario, árbol de archivos y muestras de cada formato, incluyendo límites de mes, duplicados/reset si existen. No compartir credenciales en chat ni exportar información innecesaria. Para la validación anual sí se necesita acceso autorizado al dataset real.

## Decisiones tomadas en este borrador (revisables)
- Markdown versionable en Git; Java y ZeroC Ice confirmados por F3. Para T00 se fijó localmente JDK 21, Maven 3.9.16, Ice 3.7.11 y `slice2java` 3.7.11; los contratos concretos siguen pendientes.
- Identificadores JSON en snake_case y event codes textuales solo para fixtures; no son el contrato de red Ice. Transporte y modo de invocación sin definir.
- Núcleo puro con agregación por transformador/mes y consolidación ponderada por energía del circuito si no hay macro de cabecera.
- Calidad conservadora sin imputaciones; criticidad por umbral y racha de meses configurables. 15% y 3 meses solo fixture.
- Replay, semilla, límites de concurrencia, manifiestos, claves de identidad, carga idempotente y registro de métricas como propuestas para reproducibilidad.

## Matriz de trazabilidad oficial
| Referencia F1 | Specs | Tareas | Pruebas / evidencia |
|---|---|---|---|
| p. 2 §2.4.1 baseline centralizado y secuencial | 01,05,06 | T20,T22–23 | AT-18,20,22; llamada local secuencial |
| p. 2 §2.4.2 arquitectura refinada | 01,06 | T21–23 | AT-18,20,22; ejecución según deployment |
| p. 2 §2.4.3 simulador, R12 y eventos | 02,03,06 | T09–14,T20–21 | AT-01–07; logs y contratos |
| p. 2 §2.4.4 histórico docente | 04 | T15–19 | AT-08–11; manifiesto y conciliación |
| p. 2 §2.4.4 fórmulas R7 y críticos | 05 | T04–08,T22–23 | AT-12–20; fixture, resultados y equivalencia |
| p. 2 §2.4.5 dashboard | 03,06 (solo fuente/integración) | T20–21 | AT-04; P3 posee dashboard, P4 integra notificaciones; P2 solo aporta emisión |
| p. 2 §2.4.6 comparación cuantitativa | 03,09 | T24–25 | AT-21–22; P4 dirige runs comparativos; P2 aporta perfiles, métricas emisor y oráculos |
| p. 3 §3 criterio 4 (35%) | 01,09 | T20–26 | pruebas propias y aportes a experimentos de P4; evidencia real |
| p. 4 §4 código/README y demostración en vivo | 00,07,09 | T26 | instrucciones propias reproducibles y participación en demo |
| p. 4 §4 Anexo IAG Nivel 3 | 01,11 | T26 | registro real de prompts y revisión |

## Trazabilidad directa del enunciado original F9
| F9 | Evidencia textual | Especificaciones/tareas P2 | Límite |
|---|---|---|---|
| R1, p. 2 | Eventos de medidores/transformadores; reportes de campo preconfigurados | 02,03,15; T02/T09–14; AT-03 | P2 modela/emite; no implementa C3/C15 ni inventa códigos/categorías/prioridades |
| R7, p. 3 | Balance y porcentaje mensuales de transformadores/circuitos con datos históricos | 02,05,17; T03–08; AT-12–20 | T03 conserva propuesta parcial; no hay datos ni resultados Java R7 |
| R12, p. 3 | Siete elementos de extracción | 02,03,16; T02/T09–14; AT-02/23 | Coincide con los siete campos de P2-CONTRACT-01; tipos/unidades/códigos concretos siguen pendientes |
| R11, p. 3 | Análisis actualizado frente a crecimiento de volumen y fuentes; disponibilidad/fidelidad | 02,03,09; T12–14/T24–25; AT-21/22 | Requisito de sistema completo, no prueba de disponibilidad P2; sensores de subestación no asignados expresamente a P2 |
| R13, p. 3 | Escalabilidad horizontal del procesamiento continuo | 02,09,14; T24–25; AT-21/22 | Implementación/harness horizontal de P4; P2 entrega perfiles y participa en evaluación |

## Actualización de compatibilidad F9 — SDD v0.7.0
El enunciado se leyó completo (5 páginas) y se inspeccionó visualmente la figura 1. La jerarquía de la figura respalda la relación circuito→transformador→macromedidor/Smart Meters; las etiquetas de los ocho medidores ilustran perfiles residenciales, comerciales e industriales, sin definir proporciones ni curvas reales. La nota al pie confirma CSV estructurados tanto para listados topológicos como para los registros anuales de datagramas. Ningún archivo CSV docente fue recibido en esta carpeta; layout/columnas/cadencia histórica continúan como B04.

**T02:** R12 literal del PDF contiene los mismos siete elementos que el contrato Slice propuesto. F9 también menciona sensores que registran corriente, potencia reactiva, factor de potencia y tamper; no queda claro que todos sean miembros del mismo R12. No existe contradicción demostrada con el Slice de siete campos, pero sí una ambigüedad de completitud que debe resolver el equipo antes de ampliar/ratificar el contrato. R1 exige identificadores estandarizados sin enumerar valores; enums/códigos de las 20 pruebas siguen siendo candidatos. No se reemplazaron contrato, fixtures ni pruebas.

**T03:** no hay contradicción matemática con R7 original. La fórmula por transformador coincide directamente; la suma ponderada por energía de transformadores para circuito es consistente con la figura, pero F9 no la expresa como fórmula independiente ni confirma un medidor de cabecera. Se conserva como propuesta P2-R7-POLICY-01 v0.1, pendiente de confirmación. No se repitió T03 ni se cambiaron sus decisiones de política.

**Cadencia/volumen:** con una emisión por cada 30/60 segundos, las poblaciones contextuales implican entre 1.152.000.000 y 5.760.000.000 datagramas diarios; F9 declara 15–25 millones. La discrepancia está registrada, sin asignarle explicación. Las cifras de población y frecuencia son contexto del sistema; no se establecen como valores por defecto ni como prueba de capacidad del prototipo.

**Estado a ese cierre documental:** T00 aprobada, T01 completada, T02 parcial con 20 pruebas exitosas y aprobación externa pendiente, T03 trabajo local finalizado pero estado parcial por aprobaciones/datos pendientes. T04 todavía no se había iniciado; su ejecución posterior se registra abajo.

## Registro de decisiones (plantilla)
`ADR-ID | fecha | estado (propuesto/aprobado/rechazado) | contexto | alternativas | decisión | justificación | responsables | impacto en specs y tests`.

## Estado de evidencia
F8 aporta esqueleto, POM, smoke tests y logs: ambos clean verify exitosos, una prueba por módulo sin fallos ni omisiones; T00 aprobada. T01 se verificó el 2026-11-28; su registro histórico sigue a continuación. F7 aporta R7/R12/R1 literales, Dorfman, deployment preliminar y QAW propuestos. T01 solo inspeccionó reportes y resolvió árboles Maven; la ampliación T02 de pruebas locales y sus límites están documentados después del registro inicial. AT-01–25 no están acreditadas en su totalidad; no hay dataset docente ni resultados experimentales.

## Registro de ejecución T01 — inventario y toolchain (2026-11-28)

**Estado:** completada para los criterios de inventario y comandos reales de 08. No se ejecutó T02 ni se cambió código. T00 no se repitió.

**Repositorio y ownership:** rama actual `feat/pipe`, HEAD `9d4d04b`, seguimiento `origin/feat/pipe`; `main` apunta a `29cc89a`. La copia de trabajo ya tenía cambios documentales de la actualización v0.6.0 en `docs/specs/persona-2/` antes del registro de T01; se conservaron. Los cambios de esta sesión se limitan a especificaciones propias. El árbol rastreado no contiene archivos de otros integrantes; no hay POM raíz, configuración global de build ni CI. No se usaron `git clean`, checkout temporal ni worktree, y no se afirma que la copia de trabajo esté limpia.

**Toolchain observada:** `java -version` y `javac -version` informan Eclipse Temurin 21.0.4; `mvn -version` informa Apache Maven 3.9.16; `slice2java --version` informa ZeroC Slice compiler 3.7.11 desde `C:\Program Files\ZeroC\Ice-3.7.11\bin\slice2java.exe`. No se modificó ninguna instalación o configuración global.

**Build y dependencias:** ambos POM locales fijan Java release 21 y JUnit Jupiter 5.12.2 de test. El simulador declara `com.zeroc:ice:3.7.11` como dependencia de compilación; analítica común no depende de Ice ni de infraestructura de comunicación. Se ejecutaron y terminaron `BUILD SUCCESS` los siguientes comandos de inventario, en modo offline:

```text
mvn -o -f src/simulador-ami/pom.xml org.apache.maven.plugins:maven-dependency-plugin:3.7.0:tree
mvn -o -f src/analitica-comun/pom.xml org.apache.maven.plugins:maven-dependency-plugin:3.7.0:tree
```

Los árboles muestran Ice 3.7.11 y JUnit 5.12.2 en el simulador; analítica común contiene JUnit 5.12.2 y no Ice. El generador del POM del simulador toma `slice2java` de `PATH` y no aplica una comprobación automática de versión; la compatibilidad observada (3.7.11) coincide con el runtime del POM. Esta verificación es del entorno actual, no una protección reproducible ante otra instalación.

**Slice y smoke tests existentes:** el único `.ice` está en `src/simulador-ami/src/test/slice/BootstrapSmoke.ice`; define un marcador de prueba aislado, sin operaciones R12. La generación observada se dirige a `target/generated-test-sources/slice`, no a fuentes productivas ni compartidas. Los reportes Surefire existentes de ambos módulos registran una prueba `BootstrapSmokeTest` cada uno, 0 fallos, 0 errores y 0 omitidas. Se inspeccionaron, no se volvieron a ejecutar. Los comandos de aceptación `mvn -f src/simulador-ami/pom.xml clean verify` y `mvn -f src/analitica-comun/pom.xml clean verify` constan en la evidencia histórica de T00 de `13-bootstrap.md`.

**Contratos funcionales confirmados por F7/Dorfman:** nombres y responsabilidades lógicas registrados en 15: `IRecepcionDatagramas` (C1), `IIngresoReportesCampo` (C1), `IExtraccionAMI` (C2), `IClasificacionEventos` (C3), `IConsultaHistorica` (C4), `IConsultaTopologia` (C6), `ICalculoBalanceEnergetico` (C8), `IConsultaResultadosBalance` (C9) y `IAplicacionMovilCampo` (C15). R12 contiene siete elementos lógicos; el timestamp literal es `YYYY-MM-DD HH24:MI:SS`, con patrón Java `uuuu-MM-dd HH:mm:ss` y sin zona horaria fijada. R7 define balances mensuales por transformador y consolidación de circuito con ponderación energética propuesta en 05. Los reportes de campo constituyen un canal lógico distinto de la telemetría.

**Pendiente de aprobación (no inferido ni implementado):** firmas, tipos/nombres Slice y formato de fecha de red; transporte/mapeo del nombre “datagramas”; unidades, catálogo/códigos, identidad y metadatos; zona horaria; gateway, proxies, endpoints, modo de invocación, ACK y retry; política y tipos concretos R7; dataset/destino. El deployment de F7 es preliminar. Los escenarios QAW son propuestas disponibles, no objetivos medidos o aprobados. Corresponde coordinar esos acuerdos con P1/P3/P4 según 14/15; P4 conserva la titularidad de las pruebas comparativas.

**Límite de la evidencia:** no se creó checkout limpio ni se repitieron los builds smoke porque eso reabriría la verificación ya aprobada de T00 y el árbol actual contiene cambios documentales del usuario. Las versiones y árboles Maven sí se verificaron en la copia actual. No hay evidencia nueva de compilación/pruebas en T01.

## Registro de ejecución T02 — propuesta de contratos R12/R1 (2026-11-28)

**Estado:** parcial, pendiente de aprobación externa. La fuente Slice propuesta compila sintácticamente y genera bindings en aislamiento; esto no acredita acuerdo de P1/P3/P4 ni integración real. No se inició T03 ni se creó implementación productiva.

**Precondición/inventario:** rama `feat/pipe`, HEAD `5ebc551` al inicio, árbol limpio. Se releen las 16 especificaciones y ejemplos propios de la versión 0.6.0. La fuente Slice nueva se colocó únicamente en `src/simulador-ami/src/test/slice/proposal/`; no se editó el POM y ningún binding generado se añadió a fuentes rastreadas.

**Propuesta versionada:** P2-CONTRACT-01 v0.1 en `16-propuesta-contratos-r12-r1.md` y `R12FieldReportsV1.ice`. R12 se modela como payload de siete campos; correlación (`messageId`, `runId`, `sourceKind`, `sequenceNumber`) queda en sobre separado. Reportes de campo tienen otro payload/interfaz y no incluyen lecturas R12. Se proponen enums, unidades, zona, validaciones, recibos, ACK y política conservadora de reintentos, marcando cada decisión pendiente de los receptores. No se eligió transporte/endpoint ni el modo Ice del Deployment.

**Verificaciones ejecutadas:**

```text
slice2java --version
```

Resultado: `3.7.11`. La primera generación informó que no podía crear el subdirectorio `ami` porque faltaba la carpeta raíz de salida; se creó la carpeta bajo `src/simulador-ami/target/` y se repitió:

```text
slice2java --output-dir src/simulador-ami/target/t02-slice-proposal src/simulador-ami/src/test/slice/proposal/R12FieldReportsV1.ice
```

Resultado: exit code 0, generó 18 archivos Java bajo `target/t02-slice-proposal/`. Los bindings se compilaron con `javac 21.0.4` y el runtime Ice 3.7.11 ya resuelto localmente:

```text
javac -cp C:\Users\zunig\.m2\repository\com\zeroc\ice\3.7.11\ice-3.7.11.jar -d src/simulador-ami/target/t02-slice-proposal-classes (Get-ChildItem src/simulador-ami/target/t02-slice-proposal -Recurse -Filter *.java | ForEach-Object { $_.FullName })
```

Resultado: exit code 0, sin errores. La clase generada `R12Telemetry` contiene exactamente los siete miembros Slice y la interface generada expone la operación twoway propuesta con `IngestionReceipt`. Los cinco fixtures T02 pasaron parseo JSON mediante `ConvertFrom-Json`; sus casos inválidos son semánticos (fecha imposible e ID vacío), no JSON malformado. No se ejecutaron Maven builds, smoke tests ni pruebas funcionales.

**Ownership y alcance:** `src/analitica-comun/` y `scripts/datos/` no fueron modificados. No hubo cambios en POM, fuentes productivas, receptores, contratos globales, CI, configuración Git, documentación raíz, módulos P1/P3/P4 ni harness comparativo. Los archivos generados y clases compiladas están bajo `target/` del módulo propio e ignorados por Git.

**Aprobación requerida:** P1 debe confirmar ruta/gateway/Deployment y ubicación/versionado del contrato común; P3/P4 deben revisar operaciones, tipos, códigos, unidades, zona, límites, deduplicación y nivel de ACK para sus receptores. P4 mantiene la propiedad del benchmark. Hasta recibir confirmación, el `.ice` no se consume en producción y T02 no se marca completa.

### Ampliación T02 — validación funcional e integración local

**Estado T02:** sigue parcial/pendiente de aprobación. Las pruebas viven solo bajo `src/test`; no se añadieron receptores ni funcionalidad productiva.

**Automatización Maven:** el POM conserva Java release 21, Ice 3.7.11 y JUnit Jupiter 5.12.2. Jackson Databind 2.21.9 es dependencia exclusivamente de test para leer JSON. `slice2java` genera el smoke Slice y `R12FieldReportsV1.ice` durante `generate-test-sources`; Build Helper agrega la salida solo a test sources. Surefire ejecuta las unitarias; Failsafe 3.5.5 vincula `integration-test` y `verify` y descubre `IceContractIT`. Los test resources referencian los cinco fixtures de `docs/specs/persona-2/examples/`; bindings y fixtures no entran al JAR.

La resolución offline `mvn -o -f src/simulador-ami/pom.xml org.apache.maven.plugins:maven-dependency-plugin:3.7.0:tree` terminó `BUILD SUCCESS`: Ice 3.7.11 figura `compile`; JUnit 5.12.2 y Jackson Databind 2.21.9 figuran `test` (con sus transitivas de test).

**Prueba funcional JUnit:** `ContractFixtureValidatorTest` ejecuta 13 métodos. Valida la forma exacta del envelope y de los siete campos R12, tipos JSON, IDs/metadatos, secuencia, catálogo candidato, finitud/rangos provisionales y compatibilidad de tipo de reporte/activo. El timestamp usa expresión de forma exacta y `DateTimeFormatter` con `ResolverStyle.STRICT`. Acepta fixture normal/crítico, fecha bisiesta y límites provisionales; rechaza fecha imposible, campos faltantes/adicionales, tipos erróneos, IDs vacíos/controlados/largos, valores no finitos o negativos según regla candidata, eventos desconocidos y canales/activos inconsistentes. Los fixtures inválidos fallan por `INVALID_TIMESTAMP` y `EMPTY_OR_INVALID_ID`, respectivamente. No valida IDs huérfanos topológicos ni umbrales pendientes.

**Integración Ice JUnit/Failsafe:** `IceContractIT` ejecuta seis casos con servants dobles de ambas interfaces generadas. Cada prueba crea cliente/servidor con Communicator separados y `ObjectAdapter` TCP en `127.0.0.1` con puerto dinámico (`-p 0`); los proxies se verifican vía Ice y desactivan explícitamente collocation. El servant confirma `Current.con != null`, evidencia de transporte real. Verifica serialización round-trip de R12 y metadatos, siete códigos candidatos, cuatro reportes R1 y su ruta independiente, recibos Accepted/Duplicate/Rejected/RetryableFailure, servidor detenido, timeout y cuatro envíos concurrentes controlados. Los executors se apagan en `finally`; las barreras se liberan antes de destruir adapters/Communicators.

**Primera ejecución:** `mvn -f src/simulador-ami/pom.xml clean verify` llegó a `testCompile` y falló por imports ausentes de las interfaces servant generadas; se corrigieron. **Ejecución final:** el mismo comando terminó `BUILD SUCCESS` (código 0), Surefire 14/14 y Failsafe 6/6, todos con cero fallos, errores y omisiones. Reportes XML: `src/simulador-ami/target/surefire-reports/TEST-edu.icesi.smartgrid.ami.simulador.BootstrapSmokeTest.xml`, `TEST-edu.icesi.smartgrid.ami.simulador.contractproposal.ContractFixtureValidatorTest.xml`, `src/simulador-ami/target/failsafe-reports/TEST-edu.icesi.smartgrid.ami.simulador.contractproposal.IceContractIT.xml` y `failsafe-summary.xml` (`completed=6`, `errors=0`, `failures=0`, `skipped=0`).

**Separación productiva:** inspección con `jar tf src/simulador-ami/target/simulador-ami-0.1.0-SNAPSHOT.jar` contó 8 entradas y cero nombres `p2contractproposalv1`, `BootstrapSmoke`, `contractproposal` o `IceContractIT`. Los 18 bindings están bajo `target/generated-test-sources/slice` y las clases de prueba en `target/test-classes`; no se incluyeron en el JAR.

**Límite AT:** AT-02 tiene pruebas funcionales parciales, pero carece de validación contra topología/contrato aprobado. AT-03 cubre transporte de enums candidatos, no agenda/estado ni coherencia con umbrales. AT-23 cubre tráfico Ice real a un servidor doble en el mismo proceso JVM; no prueba proceso separado ni receptores reales. AT-24 cubre indisponibilidad/timeout y recibos, no la política aprobada de retry/deduplicación ni respuesta perdida después de efectos. Ninguno de AT-02/03/23 se declara satisfecho. No se ejecutaron pruebas de P3/P4, rendimiento ni arquitectura.

## Registro de ejecución T03 — política matemática R7 (2026-11-28)

**Estado:** parcial. P2-R7-POLICY-01 v0.1 está documentada en `17-politica-analitica-r7.md`; falta revisión/aprobación externa de la frontera de circuito, calidad/cobertura, parámetros de criticidad, precisión y semántica del dataset. No se inició T04 ni se implementaron clases/algoritmos.

**Precondición y lectura:** rama `feat/pipe`, HEAD `3f7e6e4` al inicio, árbol limpio. Se revisaron 01, 02, 04–06, 08–10, 14–16, 15-Dorfman y el fixture `examples/r7-fixture.json`. No aparece dataset docente ni diccionario; el fixture existente se identifica como sintético y no se toma como fuente de la política. T02 permanece parcial, pero sus decisiones de transporte no son dependencia del cálculo R7.

**Decisiones versionadas:** se formalizan las fórmulas confirmadas por F1/F7 para transformador; se propone consolidar circuito mediante suma de energías antes de dividir, sin promedio de porcentajes, y se deja pendiente la posible cabecera. Las estrategias de normalización para contador, intervalo, potencia y agregado mensual quedan condicionales a B04. `YearMonth`, zona explícita, cobertura estricta provisional, `BigDecimal`, DECIMAL128 para divisiones de integración, porcentaje presentado a escala 6 HALF_EVEN y comparación sin redondeo se registran como propuesta, no dato observado ni decisión docente. Umbral/racha carecen de default. Se propone API pública Java y estados/flags, sin crear fuentes Java.

**Evidencia aritmética independiente:** se recalcularon en una ejecución efímera en memoria los oráculos de §9, sin invocar código del proyecto: T1 `1000−(450+350)=200`, `20%`; T2 `3000−2850=150`, `5%`; circuito `4000−3650=350`, `8.75%` (promedio porcentual incorrecto `12.5%`); acumulados `120` y `70 kWh`; rollover confirmado `25 kWh`; residual negativo `−20 kWh/−20%`; potencia `2 kW × 3 h=6 kWh`; clasificación sintética `WATCH, WATCH, CRITICAL, NOT_EVALUABLE, WATCH` con parámetros explícitos `15%/3`. Estos cálculos verifican los ejemplos escritos, no una implementación.

**Criterios/AT:** AT-12/13 tienen estrategias contractuales de normalización y casos de límite documentados, pero no se ejecutaron contra datos. AT-14–16 tienen fórmulas/oráculos sintéticos recalculados, no pruebas Java. AT-17 tiene semántica de racha propuesta y ejemplo, no algoritmo implementado. AT-18/19/20 y toda equivalencia externa siguen pendientes. Ningún criterio de aceptación se marca como satisfecho por este documento.

**Comandos/evidencia:** la verificación correspondiente a T03 es revisión documental, cálculo aritmético independiente en memoria, `git diff --check` y comparación de `git status`/rutas. No se ejecutó Maven porque esta tarea solo produce especificaciones y no modificó fuentes/build; no se afirma compilación o prueba funcional R7.

**T04 habilitable con política provisional:** puede seleccionarse después mediante instrucción explícita usando DTOs inmutables, cálculo puro con entradas ya normalizadas, versiones explícitas, `YearMonth`, `ZoneId` requerido y parámetros de clasificación inyectados. No escoger formato docente, defaults oficiales, parser/carga T08 ni la macro de cabecera. Pendientes B04/B05 siguen bloqueando normalización y clasificación definitivas.

## Registro de ejecución T04 — dominio R7 y fixtures (2026-11-28)

**Estado:** parcial. Se creó el contrato de dominio inmutable y se verificó que los fixtures sintéticos AT-14/15/16 se representan sin contradicciones. No se implementaron balances por transformador, consolidación por circuito, clasificación por rachas ni normalización histórica; por ello AT-14, AT-15 y AT-16 no se declaran satisfechos matemáticamente y T05–T08 siguen pendientes.

**Fuentes y límites:** se releen 01, 02, 05, 06, 08, 09, 14 y 17, además del PDF original `docs/enunciado parcial 2/Parcial_2_SmartGrid_AMI.pdf`. La búsqueda del workspace encontró ese PDF, pero no un archivo separado del proyecto final ni CSV/diccionario docente. El contrato conserva P2-R7-POLICY-01 v0.1 como propuesta: no fija umbrales oficiales, esquema del CSV, curvas de consumo, clasificación productiva ni fórmula de circuito aprobada.

**Implementación:** se añadieron 29 fuentes Java productivas al paquete `edu.icesi.smartgrid.ami.analitica.r7` (33 entradas `.class`, incluidas clases auxiliares del compilador): IDs y versiones tipados; circuitos, transformadores, macromedidores, Smart Meters y asociaciones temporales; snapshot topológico; `MonthlyEnergy`; entradas de transformador/circuito; política R7 explícita; resultados mensuales y agregados versionados; enums de calidad/clasificación/flags. Las colecciones se copian y ordenan donde el contrato exige orden estable. `BigDecimal` conserva la precisión entregada; los modelos no convierten a `double`, redondean ni calculan balances. `YearMonth` representa meses; `ZoneId` es obligatorio en el request.

Los constructores validan identificadores, referencias de topología, IDs duplicados, solapamientos de asociaciones, coherencia de versiones/rango, correlación entre energía y asociación, cobertura `[0,1]`, umbrales explícitos, conteos, residuales declarados y compatibilidad entre estado, valores y flags. Un cero medido se conserva como `BigDecimal.ZERO`; valor `null`/`Optional.empty()` expresa desconocido o ausencia. Entradas macro y poblaciones esperadas ausentes se distinguen de lecturas iguales a cero. Los estados `INCOMPLETE`, `INVALID`, `ZERO_MACRO`, `REVIEW_REQUIRED` y `EMPTY_POPULATION` se modelan sin clasificarlos como evaluables.

**Fixtures y pruebas:** tres archivos `.properties` bajo `src/test/resources/fixtures/r7/` declaran explícitamente ser sintéticos. AT-14 contiene macro `1000`, Smart Meters `450 + 350` y oráculo esperado `800/200/20%`; AT-15 registra macro cero con porcentaje nulo, lectura faltante con 2 esperados/1 observado y residual `100/120 = −20/−20%` marcado para revisión; AT-16 contiene el ejemplo de circuito `4000/3650/350/8.75%` y una variante incompleta. JUnit verifica construcción/invariantes y representación de esos oráculos; no invoca un algoritmo R7.

**Verificación ejecutada:** la primera ejecución de `mvn -f src/analitica-comun/pom.xml clean verify` falló con 9 errores de prueba por una comprobación de nulos incompatible con `Set.of`; se corrigió el defecto y se repitió el comando. La corrida final terminó `BUILD SUCCESS`, compiló con `javac --release 21` y ejecutó 19 pruebas (smoke 1, dominio 15, fixtures 3), 0 fallidas, 0 errores y 0 omitidas. Los XML Surefire están en `src/analitica-comun/target/surefire-reports/`.

`mvn -o -f src/analitica-comun/pom.xml org.apache.maven.plugins:maven-dependency-plugin:3.7.0:tree -Dscope=compile` terminó `BUILD SUCCESS` y mostró únicamente el propio artefacto: sin dependencias de compilación, Ice, JDBC ni framework. JUnit 5.12.2 permanece solo en scope `test` según el POM. `jar tf src/analitica-comun/target/analitica-comun-0.1.0-SNAPSHOT.jar` muestra las clases productivas del dominio y metadatos Maven; no incluye clases de test, fixtures ni bindings Ice.

**Propiedad:** fuentes, tests, fixtures y artefacto generado permanecen dentro de `src/analitica-comun/`; este registro actualiza solo especificaciones propias. No se tocó el simulador, scripts/datos, contratos globales, build raíz ni módulos ajenos. La ausencia del proyecto final y del CSV real no bloquea el modelado estructural provisional, pero sí la ratificación de versiones/campos del dataset y la validación matemática real.

## Trazabilidad F3
Java/Ice → P2-TECH-01 → T01–02, T12–13, T20–22 → AT-23–25; evidencia: inventario T01, borrador Slice T02 generado/compilado localmente; aprobación de contrato, prueba Ice real y dependencia Java compartida siguen pendientes.

## Trazabilidad F4
Creación inicial → P2-BOOT-01 → T00 → AT-26–28. Evidencia esperada: árbol propio versionable, manifests locales, versiones, smoke tests y evidencia de cero cambios ajenos. Maven independiente fue adoptado en T00 (no requisito docente). T02 añade una propuesta Slice aislada de test y su evidencia de generación/compilación; no altera el bootstrap ni la configuración productiva.

## Trazabilidad F6
F6 → 14 (matriz vinculante) → T00–26 → control de rutas en cada sesión y AT-26–28. P1 entrega QAW/deployment (B03/B08 según corresponda); P3/P4 acuerdan receptores y almacenamiento (B03/B06/B07); P4 dirige protocolo comparativo (B08). Las decisiones compartidas se solicitan a sus responsables; no se modifican sus archivos. F7 resuelve el contexto funcional; no se recibieron contratos Slice aprobados ni dataset.

## Registro de ejecución T05 — balance energético mensual por transformador (2026-11-28)

**Estado:** completada localmente bajo P2-R7-POLICY-01 v0.1 provisional. AT-14 y AT-15 se verifican con entradas sintéticas y oráculos independientes; esta evidencia no aprueba externamente las políticas ni el contrato Java. T04 conserva su estado parcial respecto a la cobertura integral AT-16, que depende de T06. T02 y T03 mantienen sus estados anteriores.

**Fuentes y alcance:** se revisaron 01, 02, 05, 08, 09, 14 y 17, junto con los modelos Java, fixtures y pruebas existentes de T04. Se implementó únicamente el cálculo por transformador/mes a partir de energías mensuales ya normalizadas. No se modificó el simulador ni se implementaron consolidación de circuito, rachas, clasificación o normalización histórica.

**API pública añadida:** `TransformerMonthlyBalanceCalculator.calculate(TransformerBalanceInput, TopologySnapshot, R7Policy, ZoneId)` y sobrecarga que recibe `SmartMeterPopulationEvidence` para distinguir `UNCONFIRMED` de `CONFIRMED_EMPTY`. El calculador es inmutable y no guarda estado. El primer método no toma la ausencia de filas como prueba de población vacía. Las entradas temporales usan `YearMonth` y la zona se pasa explícitamente; no se consulta la zona del host. Es una ampliación aditiva: no se cambiaron constructores ni firmas existentes de los modelos T04. `DataVersion` permanece en el sobre `R7Request`/`R7Result`; los consumidores que invoquen el cálculo por transformador deben conservar ese contexto de versión junto al balance. Esta API concreta todavía requiere revisión de P3/P4.

**Reglas implementadas:** `smartKwh = Σ energía mensual de los Smart Meters esperados y observados`; `lossKwh = macroKwh − smartKwh`; con macro mayor que cero, `lossPct = 100 × lossKwh / macroKwh`. Sumas y residual conservan aritmética exacta `BigDecimal`; solo el porcentaje aplica `percentageScale` y `roundingMode` explícitos de `R7Policy`. El orden de reducción es estable. El macro cero conserva el residual y deja el porcentaje nulo; el residual negativo se conserva con flags de revisión. Faltantes, cobertura desconocida/insuficiente y límites topológicos no asignables no se convierten a cero ni producen totales oficiales. Energía o topología inválidas devuelven estado `INVALID` sin totales. Asociaciones fuera del mes o incompatibles con la entrada invalidan el balance; una sustitución temporal de macro dentro del mes queda incompleta hasta contar con energía separable. La población confirmada vacía solo produce salida diagnóstica `EMPTY_POPULATION`; la ausencia de esa evidencia permanece incompleta. Ningún estado de T05 se clasifica como normal/crítico: `classification` queda `NOT_EVALUABLE`.

**Pruebas/oráculos:** `TransformerMonthlyBalanceCalculatorTest` usa `at-14-transformer-balance.properties` y `at-15-quality-boundaries.properties`, ambos fixtures sintéticos existentes de T04. AT-14: macro `1000`, consumos `450 + 350`, salida comprobada macro `1000`, Smart `800`, pérdida `200` kWh, porcentaje `20%`, estado `VALID`. AT-15: macro `0` conserva porcentaje nulo; 2 medidores esperados y 1 observado da `INCOMPLETE` y totales nulos; macro/consumo `100/120` conserva `−20 kWh`, `−20%` y revisión. Casos límite adicionales prueban energía Smart igual a cero, macro cero con consumo positivo, cobertura bajo mínimo/desconocida, macro ausente, energía negativa inválida, topología fuera/inconsistente, asociación temporal de macro, población vacía confirmada/no confirmada, redondeo configurado, versiones/períodos incompatibles y llamadas independientes concurrentes. Las respuestas numéricas esperadas no se generan invocando el calculador.

**Verificación ejecutada:** `mvn -f src/analitica-comun/pom.xml clean verify` terminó `BUILD SUCCESS`, compiló 31 fuentes productivas con Java 21 y ejecutó 37 pruebas (smoke 1, dominio previo 15, fixtures previos 3, T05 18), 0 fallidas, 0 errores y 0 omitidas. Surefire reportó los mismos conteos. El árbol offline de dependencias de compilación (`mvn -o -f src/analitica-comun/pom.xml org.apache.maven.plugins:maven-dependency-plugin:3.7.0:tree -Dscope=compile`) mostró únicamente el artefacto del módulo; JUnit sigue en alcance de pruebas y no hay Ice/JDBC en dependencias productivas. El JAR contiene las clases productivas y metadatos Maven, sin clases de test ni recursos de fixtures. `git diff --check` no señaló errores de whitespace.

**Propiedad y estado de criterios:** cambios limitados a `src/analitica-comun/` y `docs/specs/persona-2/`; el directorio preexistente/no rastreado `docs/enunciado parcial 2/` se dejó intacto. AT-14/15 quedan verificados localmente con política provisional. AT-16/17 y AT-12/13 permanecen pendientes. No se avanzó a T06.

## Registro de ejecución T06 — balance energético mensual por circuito (2026-11-28)

**Estado:** completada localmente con AT-16 verificado sobre `at-16-circuit-balance.properties`, fixture sintético de T04. La consolidación implementa la propuesta provisional de P2-R7-POLICY-01 v0.1; no implica aprobación de la frontera de circuito, de un posible macromedidor de cabecera ni de las políticas de estados/calidad. T04/T05 se consideran completos localmente para AT-14/15; T06 completa la verificación local AT-16. T02/T03 conservan sus aprobaciones externas pendientes.

**API pública:** `CircuitMonthlyBalanceCalculator.calculate(CircuitBalanceInput, TopologySnapshot, R7Policy, ZoneId) -> CircuitMonthlyBalance`, más una sobrecarga `calculate(CircuitBalanceInput, R7Request)` para ligar el cálculo al sobre común de datos/topología/política. Esta sobrecarga rechaza meses fuera del rango, versiones de normalización incompatibles y filas que no pertenecen al `R7Request`. El servicio es sin estado y delega cada miembro a `TransformerMonthlyBalanceCalculator`; consolida resultados ordenados por ID de transformador. No se alteraron las firmas de `CircuitBalanceInput`, `CircuitMonthlyBalance`, `TransformerBalanceInput` ni `TransformerMonthlyBalance`.

**Cálculo:** para cada transformador esperado y válido, sumar `macroKwh` y `smartKwh`; `lossKwh = Σ macroKwh − Σ smartKwh`; si la macro agregada es positiva, `lossPct = 100 × lossKwh / Σ macroKwh`. Nunca se promedian porcentajes. Una utilidad interna `BalanceMath` comparte la operación decimal con T05. `BigDecimal` suma/resta sin pérdida; solamente el porcentaje usa escala/modo explícitos de `R7Policy`. La cobertura del circuito es el mínimo de las coberturas de sus miembros, nunca su promedio.

**Estados, flags y validaciones:** el conjunto esperado de transformadores debe coincidir con la pertenencia circuito-transformador en la topología suministrada; de lo contrario se devuelve `INVALID` con conflicto topológico. Un transformador esperado ausente se marca `MISSING_EXPECTED_TRANSFORMER`; miembros incompletos/empty-population, cobertura nula o inferior al mínimo hacen el circuito `INCOMPLETE` sin totales ni subtotal oficial. Un miembro inválido invalida el circuito. Flags y estados que requieran revisión se propagan; pérdidas negativas se preservan. Macro circuito cero conserva pérdida absoluta y porcentaje nulo. Si un miembro tiene macro cero pero el circuito agregado tiene macro positiva, el resultado queda `REVIEW_REQUIRED` y `NOT_EVALUABLE` para no ocultar la condición no evaluable del miembro. Circuitos sin transformadores y sin evidencia energética quedan incompletos, no se representan como ceros medidos. El servicio requiere una sola `TopologySnapshot`, una sola `R7Policy` y un `YearMonth`; cada entrada de transformador ya valida mes/entidad. Se rechaza mezclar `normalizationPolicyVersion` entre miembros. `DataVersion` es un dato de nivel `R7Request` y no existe en `CircuitBalanceInput`; el consumidor debe conservar un único sobre de request al construir esa entrada. El modelo actual no temporaliza la relación circuito-transformador. T05 deja `BOUNDARY_UNALLOCATED` si el mismo medidor tiene varias asociaciones activas dentro de un mismo transformador/mes; cuando el cambio de transformador está delimitado y la normalización retorna una fila por asociación, P3/P4 pueden enviar cada fila a su balance por separado.

**Compatibilidad externa:** se añadió `QualityFlag.MISSING_EXPECTED_TRANSFORMER` al final del enum para conservar el ordinal de los valores existentes. Es una ampliación aditiva del contrato Java y puede requerir actualizar `switch` exhaustivos, validadores o serializadores de P3/P4. No se deben serializar ordinales; la aprobación de consumidores continúa pendiente. El cálculo consume el contrato local existente y no introduce dependencias.

**Pruebas y oráculos:** la prueba AT-16 carga los resultados esperados directamente de `at-16-circuit-balance.properties`: macro `4000`, consumo `3650`, pérdida `350` kWh y porcentaje `8.75%`. Los transformadores individuales son `20%` y `5%`, cuyo promedio `12.5%` se comprueba como incorrecto. La variante incompleta usa `incomplete.expected_transformer_count=2`, `incomplete.observed_transformer_count=1` y espera `INCOMPLETE`, flag de faltante y totales nulos. Se añadieron pruebas de entradas incompletas/inválidas, duplicados, topología ajena, circuito vacío, macro cero, residuales negativos, asociación temporal, mes/versiones incompatibles, cobertura, redondeo, permutación de orden y llamadas concurrentes. Los oráculos numéricos vienen del fixture o de valores explícitos calculados independientemente, no del algoritmo productivo.

**Verificación ejecutada:** pruebas localizadas `mvn -f src/analitica-comun/pom.xml -Dtest=CircuitMonthlyBalanceCalculatorTest test` finalizaron `BUILD SUCCESS`, 18 pruebas, 0 fallidas, 0 errores y 0 omitidas. Una primera corrida local falló por dos errores en la preparación de los tests (valor de cobertura mal posicionado y asociaciones topológicas solapadas); se corrigió la preparación y las ejecuciones localizadas finales pasaron. La verificación final `mvn -f src/analitica-comun/pom.xml clean verify` terminó `BUILD SUCCESS`, compiló 33 fuentes con Java 21 y ejecutó 55 pruebas: smoke 1, dominio 15, fixtures sintéticos 3, T05 18 y T06 18; 0 fallidas, 0 errores y 0 omitidas. Los reportes Surefire confirman esos resultados en `src/analitica-comun/target/surefire-reports/`.

`jar tf src/analitica-comun/target/analitica-comun-0.1.0-SNAPSHOT.jar` contabiliza 39 clases productivas y cero entradas de tests, fixtures, Ice o JUnit. El árbol offline `mvn -o -f src/analitica-comun/pom.xml org.apache.maven.plugins:maven-dependency-plugin:3.7.0:tree -Dscope=compile` termina `BUILD SUCCESS` y muestra únicamente el artefacto `analitica-comun`; JUnit permanece en scope de test. La inspección de fuentes productivas no encuentra referencias a Ice, JDBC/SQL, brokers, executors ni `parallelStream`. `git diff --check` termina sin errores de whitespace.

**Propiedad y límites:** solo se modifican fuentes/tests de `src/analitica-comun/` y estas especificaciones propias; no se edita el simulador ni archivos de P1/P3/P4. No se implementa clasificación T07 ni normalización T08. La aprobación externa de los contratos/umbrales/calidad y la frontera de circuito siguen pendientes. No se avanzó a T07.

## Registro de ejecución T07 — clasificación energética y pérdidas persistentes (2026-11-28)

**Estado:** completada localmente bajo P2-R7-POLICY-01 v0.1 provisional. AT-17 queda verificado por fixtures y pruebas sintéticos; esto no aprueba los valores oficiales de umbral/duración ni el contrato Java de consumo. T08 no se inició. T02/T03 conservan sus estados de aprobación externa pendientes.

**Archivos de T07:** se agregó `src/analitica-comun/src/main/java/edu/icesi/smartgrid/ami/analitica/r7/EnergyClassificationService.java`, `src/analitica-comun/src/test/java/edu/icesi/smartgrid/ami/analitica/r7/EnergyClassificationServiceTest.java` y el fixture sintético `src/analitica-comun/src/test/resources/fixtures/r7/at-17-energy-classification.properties`. Se actualizaron la trazabilidad T07 en `08-tasks.md`, los criterios/evidencia en `09-testing.md`, este registro, el alcance de clasificación en `05-analitica-r7.md` y la matriz/registro de política en `17-politica-analitica-r7.md`.

**API y comportamiento:** `EnergyClassificationService.classify(R7Result, R7Request) -> R7Result` clasifica independientemente las series de transformadores y circuitos mediante una rutina común. Compara `100 × lossKwh` contra `lossThresholdPct × macroKwh` sin división ni redondeo, con igualdad inclusiva. Al recorrer el rango completo, inserta los meses ausentes como `INCOMPLETE`, `COVERAGE_UNKNOWN`, `NOT_EVALUABLE`; los faltantes, estados incompletos/inválidos, macro cero, residual negativo, flags de revisión o una clasificación anterior no continúan una racha. `NORMAL` reinicia; `WATCH` indica un mes sobre el umbral antes de completar K; al alcanzar K y en meses altos posteriores se retorna `CRITICAL`. Diciembre/enero son consecutivos si ambos son evaluables. Los datos y flags de entrada se copian sin cambios; solo se reemplaza la clasificación.

El servicio comprueba que resultado y request compartan versiones de datos, topología, normalización y política, así como rango y zona. Usa las entidades del snapshot topológico para completar meses incluso en series parcialmente ausentes; rechaza balances de entidades desconocidas o con asociación transformer/circuito incompatible. Un `R7Result` porta una sola versión de datos a nivel de sobre; los modelos mensuales no declaran versiones individuales. No se añadieron estados ni flags al enum existentes.

**Oráculos/pruebas:** `at-17-energy-classification.properties` identifica sus entradas como sintéticas. Con umbral de prueba `15%` y K=3 espera, para 20%, 15%, 16%, enero ausente, 18%, 14%, 15%: `WATCH, WATCH, CRITICAL, NOT_EVALUABLE, WATCH, NORMAL, WATCH`. Las pruebas incluyen igualdad inclusiva, debajo/encima, racha K y mayor a K, interrupción normal, ausencia y cambio de año, invalid/incomplete/zero macro/residuo negativo, duplicados, orden, mezcla de entidades, incompatibilidad de versiones, clasificación separada de transformador/circuito, varias políticas, comparación de precisión y 20 invocaciones concurrentes deterministas.

**Comandos y resultados reales:**

- `mvn -f src/analitica-comun/pom.xml -Dtest=EnergyClassificationServiceTest test` — `BUILD SUCCESS`, 17 pruebas, 0 fallidas, 0 errores, 0 omitidas.
- `mvn -f src/analitica-comun/pom.xml clean verify` — `BUILD SUCCESS`, 72 pruebas totales (55 anteriores más T07: smoke 1, dominio 15, fixtures 3, T05 18, T06 18, T07 17), 0 fallidas, 0 errores, 0 omitidas.
- Reportes `src/analitica-comun/target/surefire-reports/TEST-*.xml` — suites y conteos coinciden con la consola.
- `jar tf src/analitica-comun/target/analitica-comun-0.1.0-SNAPSHOT.jar` — 53 entradas, 40 clases; 0 entradas de test, fixtures, Ice o JUnit.
- `mvn -o -f src/analitica-comun/pom.xml org.apache.maven.plugins:maven-dependency-plugin:3.7.0:tree -Dscope=compile` — `BUILD SUCCESS`; el árbol productivo solo incluye el artefacto del módulo. JUnit permanece en `test`.
- `git diff --check` — sin errores de whitespace (Git mostró avisos de conversión LF/CRLF, no fallos).

**Propiedad/impacto externo:** los archivos agregados/modificados de esta entrega pertenecen a `src/analitica-comun/` y `docs/specs/persona-2/`. Se dejó intacto el directorio no rastreado y preexistente `docs/enunciado parcial 2/`; no se modificaron simulador, archivos globales, P1, P3 o P4. P3/P4 deberán revisar la nueva API pública y consumir clasificación únicamente después de reunir la serie mensual completa por entidad; P4 mantiene la responsabilidad de orquestar particiones. El núcleo no crea hilos ni dependencias de infraestructura. Las aprobaciones externas y la validación con dataset real continúan pendientes.


## Registro de ejecucion T08 — normalizacion mensual R7 (2026-11-28)

**Estado:** parcial. Se implemento y verifico localmente la normalizacion fuente-neutral usando observaciones sinteticas con semantica declarada. B04 (perfil real del CSV), aprobacion de la nueva API por P3/P4 y baseline de AT-18 en los consumidores siguen pendientes. No se importo ni se supuso esquema del dataset.

**Fuentes revisadas:** 01-constitution, 02-spec, 04-dataset-anual, 05-analitica-r7, 08-tasks, 09-testing, 10-pendientes-trazabilidad, 14-ownership-handoffs, 17-politica-analitica-r7, mas inventario de clases y servicios R7 existentes.

**Archivos propios T08:**
- Nuevos modelos/API: `EnergyObservation`, `EnergySourceUnit`, `NormalizationStrategy`, `CounterReadingPhase`, `CounterTransitionKind`, `CumulativeReading`, `IntervalEnergy`, `PowerInterval`, `PowerSample`, `MonthlyAggregate`, `PowerIntegrationMethod`, `CounterRolloverPolicy`, `PowerSamplingPolicy`, `EnergyNormalizationPolicy`, `NormalizationRequest`, `NormalizationRejectionReason`, `RejectedObservation`, `NormalizationResult`.
- Nuevo servicio puro: `MonthlyEnergyNormalizer`.
- Ajustes compatibles en dominio: `NormalizationResult` ahora porta razones de rechazo de particion; `QualityFlag` agrega `SOURCE_SEMANTICS_UNRESOLVED`; `DomainValidation` y el validador de entradas T05 reconocen esa flag como estado invalido. No se cambia la regla topologica T05: si un Smart Meter tiene varias asociaciones activas dentro del mismo transformador/mes, conserva `BOUNDARY_UNALLOCATED`; si cambia de transformador, la normalizacion produce una fila por asociacion que P3/P4 deben enrutar al balance correspondiente.
- Pruebas: `MonthlyEnergyNormalizerTest`; fixtures sinteticos `at-12-13-monthly-normalization.properties` y `r7-normalization-end-to-end.properties`.
- Documentacion: 05, 08, 09, 10 y 17 de las especificaciones propias.

**Semanticas soportadas:**
- Contador: diferencia de registros ordenados con anclas exactas del mes y evidencia `CONTINUOUS`; el registro no se suma. Disminucion sin prueba -> incompleto/no evaluable. Reset solo se segmenta con fases explicitas BEFORE_RESET/AFTER_RESET en el mismo instante. Rollover solo si hay modulo/count explicitos y lecturas dentro del modulo.
- Intervalos de energia: dedupe logico de duplicado identico; solapamiento contradictorio invalido. No se corta intervalo que cruce mes/asociacion.
- Intervalo de potencia media: `kW x duracion`; W y Wh convierten exactamente a kW/kWh.
- Muestras: LEFT_HOLD o interpolacion lineal y `maximumSampleGap` versionados y obligatorios; integra solo segmentos entre muestras aceptadas (sin extrapolacion). El modelo de interpolacion permite integrar en limite de mes/asociacion usando la curva declarada.
- Agregado mensual: requiere `complete=true`, mes solicitado y una unica asociacion activa a traves de todo el mes; si la topologia cambia, no clona ni distribuye el agregado.
- Todas las operaciones de energia usan `BigDecimal`; integracion/division de duracion no terminante usa DECIMAL128. Mes calendario es semiabierto y se deriva de `YearMonth` en `ZoneId` explicita.

**Pruebas/oraculos independientes:** 22 pruebas nuevas. AT-12 `1000 -> 1120` en limites exactos = `120 kWh`; cero medido queda `VALID` con cero. Casos incluyen diciembre/enero, febrero bisiesto y zona, orden, duplicados, faltantes, decremento desconocido, reset segmentado = `50 kWh`, rollover declarado = `30 kWh` y rollover sin modulo = invalido, energia negativa, unidad distinta, cobertura parcial, mes/asociacion, intervalos solapados, agregado incompleto, muestras `LEFT_HOLD` y lineal, gap excedido, oraculo de integracion DECIMAL128 `1 kW x 20 min = 0.3333333333333333333333333333333333 kWh`, aislamiento por dispositivo y llamadas concurrentes independientes. La prueba integral usa `1000/800 -> 200 kWh, 20%` y APIs T05/T06/T07 con parametros de prueba no oficiales.

**Condiciones para P3/P4:** ejecutar particiones de un dispositivo/mes con identidad, DataVersion, NormalizationPolicyVersion, TopologyVersion y zona estables; proporcionar semantica y unidad explicitas; enviar lecturas exactas al inicio/fin del mes y de cada cambio de asociacion cuando se use contador; para muestras de potencia aportar una lectura que cierre cada segmento y respetar el gap maximo; procesar boundary anchors sin contarlos dos veces en el mes vecino. No combinar versiones en una salida. El nucleo retorna resultados deterministas, no crea hilos y no carga el año entero.

**Limites y bloqueos:** no hay perfil real CSV, por lo que no se sabe que estrategia, unidad, cadencia, zona, reinicios ni topologia efectiva aplicar. Los resets se aceptan solo en la forma expresa modelada; cualquier otro reset/evento exige confirmacion de fuente y produce incompleto. La salida puede generar varias filas si el mismo dispositivo cambia de asociacion; P3/P4 deben separar filas por asociacion y transformer/mes. El cambio dentro del mismo transformador queda `BOUNDARY_UNALLOCATED` en T05 porque el contrato admite una fila por Smart Meter. T05 sigue teniendo una sola entrada macro mensual por transformador y no suma macromedidores reemplazados durante el mes; esa situacion queda fuera de balance completo y requiere ampliacion contractual de consumidor, no se oculta en normalizacion.

**Verificaciones obligatorias:**
- `mvn -f src/analitica-comun/pom.xml clean verify` — `BUILD SUCCESS`; 94 pruebas totales, 0 fallidas, 0 errores, 0 omitidas; compilación `javac --release 21`. Surefire: smoke 1, T06 18, T07 17, T08 22, dominio 15, fixtures 3 y T05 18.
- Surefire `TEST-*.xml` — 7 suites, 94 tests, 0 failures, 0 errors, 0 skipped; el parseo XML coincide con Maven.
- JAR: 64 clases productivas (77 entradas en total), sin tests/fixtures/JUnit/Ice. `mvn -o -f src/analitica-comun/pom.xml org.apache.maven.plugins:maven-dependency-plugin:3.7.0:tree -Dscope=compile` — `BUILD SUCCESS`, sin dependencias de compilación externas. `git diff --check` — sin errores; auditoría Git limita los cambios propios a `src/analitica-comun/` y `docs/specs/persona-2/`.

**Propiedad:** se limita a `src/analitica-comun/` y `docs/specs/persona-2/`. Se verifico que no haya archivos T08 en simulador, scripts/datos, contratos globales ni rutas de P1/P3/P4. El directorio preexistente `docs/enunciado parcial 2/` no es un cambio T08.


## Verificacion posterior a REM-01 — 2026-11-28

**Alcance y evidencia.** Solo se ejecuto REM-01 para AUD-01–04. Las reproducciones anteriores a cada fix y sus salidas se resumen en `auditoria/09-remediacion-funcional.md`; los ocho informes 01–08 se mantienen como evidencia historica, sin editar. No se ejecutaron REM-02 ni T09. PERF-01–05 siguen abiertos; no se declara superado el Quality Gate general.

**Build y regresiones:**

```text
mvn -f src/analitica-comun/pom.xml clean verify
BUILD SUCCESS
Tests run: 100, Failures: 0, Errors: 0, Skipped: 0
```

Surefire reporto 7 clases: `BootstrapSmokeTest` 1, `CircuitMonthlyBalanceCalculatorTest` 18, `EnergyClassificationServiceTest` 18, `MonthlyEnergyNormalizerTest` 23, `R7DomainTest` 19, `SyntheticR7FixtureTest` 3 y `TransformerMonthlyBalanceCalculatorTest` 18. Total 100 = las 94 previas + 6 pruebas nuevas; ninguna omitida. Se ejecutaron ademas las clases focalizadas y cada regresion antes del fix termino fallando como se documenta en 09.

**Dependencias:** `mvn -f src/analitica-comun/pom.xml dependency:tree -Dverbose` termino `BUILD SUCCESS`. El arbol no contiene dependencias de compilacion/productivas; `org.junit.jupiter:junit-jupiter:5.12.2` y sus transitivas estan solamente en alcance `test`. No se anadieron dependencias para REM-01.

**JAR:** se inspecciono `src/analitica-comun/target/analitica-comun-0.1.0-SNAPSHOT.jar` con `jar tf`: 80 entradas, 67 archivos `.class` (54 fuentes productivas, incluidas clases anidadas); contiene `NormalizationProvenance` y las clases R7. No contiene clases `*Test`, fixtures, JUnit ni bindings Ice. La compilacion se mantuvo en Java release 21 segun Maven.

**API publica:** `javap -classpath ... -p -s` confirma que los constructores previos continuan publicados: `R7Request` de nueve argumentos y `NormalizationResult` de once argumentos, con descriptores JVM anteriores preservados. La nueva fabrica `R7Request.fromNormalizationResults(...)` esta publicada. La forma del record cambia (nuevo componente, constructor canonico y participacion en `equals`/`hashCode`/`toString`); consumidores basados en reflexion/desestructuracion o el constructor canonico completo deben recompilar/adaptarse. Se documenta migracion recomendada en `05-analitica-r7.md` y `auditoria/09-remediacion-funcional.md`. Ningun modulo P3/P4 se modifico.

**Fronteras de propiedad y diff:** los cambios de este cierre estan dentro de `src/analitica-comun/` y `docs/specs/persona-2/`. `git diff --check` no reporto errores. Se revisaron `git status` y rutas diff; el archivo preexistente `docs/enunciado parcial 2/Parcial_2_SmartGrid_AMI.pdf` ya estaba fuera del alcance y no se modifico. Tampoco se modifico el simulador AMI ni otras personas. La evidencia de los cambios previos T04–T08 que ya existian en el arbol se mantiene; REM-01 no los elimino ni revirtio.

**Pendientes:** B04 y B05 y la aceptacion de contrato P3/P4 continuan abiertos. `DataVersion` aun es una etiqueta declarada por el caller de la normalizacion; la procedencia interna enlaza salida y request, pero no autentica archivo o repositorio externo. El constructor legacy produce request sin procedencia verificada; integracion debe migrar a `fromNormalizationResults` para obtener esa garantia. PERF-01–05 son pendientes relevantes para el gate global.

## Verificación posterior a REM-02 — PERF-01 a PERF-05 (2026-11-28)

**Alcance:** optimizaciones locales de la biblioteca R7 con la política provisional sin cambios. `auditoria/10-remediacion-rendimiento.md` detalla causa, estrategia, complejidad, estructura/memoria, pruebas, API, consumidores y limitaciones. PERF-01–05 quedan corregidos localmente. AUD-05, B04/B05, aceptación de P3/P4 y las pruebas anuales reales siguen pendientes; el Quality Gate general permanece abierto. No se ejecutaron REM-03 ni T09.

**Verificación limpia real:**

```text
mvn -f src/analitica-comun/pom.xml clean verify
BUILD SUCCESS
Tests run: 115, Failures: 0, Errors: 0, Skipped: 0
```

Surefire muestra 12 clases: `BootstrapSmokeTest` 1, `BalanceInputMembershipTest` 2, `CircuitMonthlyBalanceCalculatorTest` 18, `EnergyClassificationServiceTest` 18, `MonthlyEnergyNormalizerTest` 23, `MonthlyEnergyOverlapSweepTest` 3, `R7DomainTest` 19, `R7PartitionProcessingTest` 4, `SyntheticR7FixtureTest` 3, `TopologyIndexReuseTest` 3, `TopologyValidationEquivalenceTest` 3 y `TransformerMonthlyBalanceCalculatorTest` 18. Suma 115; las 100 anteriores siguen incluidas y no hay skips.

**Complejidad y pruebas de escala sintética:** equivalencia topológica con 400 casos seeded y 2.500 asociaciones dispersas; temporalidad del índice con 900 asociaciones y 500 consultas contra un escaneo independiente; detección de solapamientos con 1.200 intervalos seeded y oráculo cuadrático de prueba; pertenencia con 5.000 dispositivos/2.500 transformadores. No se hicieron mediciones de duración, heap ni comparación entre arquitecturas. La complejidad se valida por inspección del algoritmo y las estructuras productivas.

**Dependencias:** `mvn -f src/analitica-comun/pom.xml dependency:tree -Dverbose` terminó `BUILD SUCCESS`. El único artefacto raíz es `analitica-comun`; JUnit 5.12.2 y transitivas aparecen únicamente en `test`. No se incorporaron dependencias.

**JAR:** `jar tf src/analitica-comun/target/analitica-comun-0.1.0-SNAPSHOT.jar` contiene 90 entradas, 77 `.class` productivas (incluidas clases anidadas), metadata Maven y ninguna clase de test, fixture, paquete JUnit o Ice. Incluye `TopologyIndex`, `R7ProcessingContext`, `R7StreamingClassifier` y los tipos de partición/cursor.

**Compatibilidad API:** `javap -classpath src/analitica-comun/target/classes -p -s` confirma constructores previos de 9/10 argumentos de `R7Request` y de 9 argumentos de `NormalizationRequest`; sus descriptores JVM permanecen publicados. Los records agregan `topologyIndex` como componente/campo canónico, por lo que reflexión de componentes, igualdad/hash/toString y consumidores del constructor canónico deben recompilar/adaptarse. El informe 10 incluye la estrategia de migración. P3/P4 no se modificaron.

**Regresiones funcionales:** las suites de clasificación, dominio, normalización y balances se repitieron en `clean verify`, incluidas cobertura mínima, residuo negativo, rechazo individual de potencia negativa y procedencia de AUD-01–04. No se debilitó ni deshabilitó ninguna prueba.

**Propiedad y diff:** los cambios de esta remediación permanecen en `src/analitica-comun/` y `docs/specs/persona-2/`; no se tocaron simulador, raíz ni módulos P1/P3/P4. `git diff --check` se ejecutó para el árbol rastreado. La carpeta preexistente `docs/enunciado parcial 2/` se preservó. El Quality Gate general no se declara superado.

## Verificación REM-03 — documentación y preparación del Quality Gate local (2026-11-29)

Se revisaron los ocho informes originales, especificaciones Persona 2 y fuentes/pruebas/fixtures/README/POM actuales del módulo. AUD-05 queda corregido: README describe el núcleo R7 implementado y el POM ya no declara un esqueleto T00. Se añadieron dos pruebas JUnit (DST real y ejemplo integral de integración); asserts existentes ahora comprueban duplicación y población incompleta. La matriz y los veredictos separados son `auditoria/13-matriz-cierre-hallazgos.md` y `auditoria/14-veredicto-local-r7.md`; la guía completa de consumo P3/P4 es `auditoria/12-guia-integracion-r7.md`.

`mvn -f src/analitica-comun/pom.xml clean verify`: BUILD SUCCESS, 117 pruebas, 0 fallos, 0 errores, 0 omitidas. Suite por clase y casos añadidos constan en `09-testing.md`. `dependency:tree` confirma JUnit y transitivas solo con scope test. La inspección del JAR confirma clases productivas y metadata Maven, sin fixtures, tests o dependencias de infraestructura. Se volvieron a inspeccionar los descriptores de constructor público de records; la conservación de overloads no representa compatibilidad plena de componentes/reflexión/serialización/igualdad. El barrido productivo no añade Ice, filesystem, red, persistence, workers, pools ni paralelismo propio. `git diff --check` pasa y los archivos propios modificados están limitados a `src/analitica-comun/` y `docs/specs/persona-2/`.

**Veredicto local:** T04–T08 tienen evidencia local suficiente para continuar hacia T09. **Veredicto integral:** no aceptado; B04/B05, revisión de contrato e integración externa P3/P4, AT-18 y validación anual AT-19 continúan pendientes. La procedencia y cursor de partición son in-memory y ligados al contexto, por lo que intercambio cross-JVM requiere contrato posterior; no se inicia T09. La ausencia del CSV por sí sola no se afirma como bloqueo de una tarea independiente del simulador.

## Inicio T09 — topología y dispositivos (2026-11-29)

**Alcance backlog:** T09 modela topología, dispositivos y validación de IDs; depende de T01/T02 y referencia AT-01–02. Solo se añadió el dominio local de inventario y asociación. AT-01 completo (emisiones concurrentes y estado independiente) no se declara satisfecho: requiere generación/runner de tareas posteriores. AT-02 queda cubierto parcialmente por resolución topológica de IDs, pero payload R12 y validación de emisor siguen pendientes de integración y aprobación de T02. T09 permanece `[~]`; T10–T26 no se iniciaron.

**Cambios:** `domain` contiene `EntityId`, `Circuit`, `Transformer`, `SmartMeter`, `MacroMeter` y `FieldTerminal`. `topology.TopologySnapshot` copia las colecciones a índices inmutables ordenados, exige IDs únicos dentro de cada tipo, valida circuito→transformador y transformador→medidores, y expone `validateSmartMeterAssociation`/`validateMacroMeterAssociation` para rechazar asociaciones R12 desconocidas o contradictorias. Los terminales tienen un registro independiente y no se les inventa una asociación eléctrica. No hay generación, perfiles, semilla, eventos, runner, transporte ni ejecución paralela. Los siete campos R12 y la propuesta Slice siguen sin cambios y en test scope.

**IDs y contratos:** los identificadores son sensibles a mayúsculas, se preservan textualmente, y rechazan nulo, blanco, controles y más de 128 puntos de código. La longitud máxima proviene de la validación propuesta en P2-CONTRACT-01 v0.1 y es provisional; requiere confirmación de P3/P4. La unicidad es por namespace de tipo, sin colisiones cruzadas artificiales entre, por ejemplo, ID de circuito y transformador. No es una afirmación sobre el formato real del dataset.

**Línea base y pruebas:** el build previo de `simulador-ami` ejecutó 20 pruebas totales (14 Surefire y 6 Failsafe), cero fallos, errores u omitidas. La primera ejecución focalizada del nuevo test terminó en compilación con código 1 por ausencia de los modelos que debía ejercer; no alcanzó fase JUnit. Tras añadirlos, `-Dtest=TopologySnapshotTest test` ejecutó 6/6 correctamente.

**Verificación final (2026-11-29):** `mvn -f src/simulador-ami/pom.xml clean verify` terminó `BUILD SUCCESS`: Surefire 20 (BootstrapSmokeTest 1, ContractFixtureValidatorTest 13, TopologySnapshotTest 6) y Failsafe 6 (`IceContractIT`), total 26, sin fallos, errores ni omisiones. Los XML de Surefire y Failsafe confirman los conteos. `mvn -f src/analitica-comun/pom.xml clean verify` terminó `BUILD SUCCESS`, 117 pruebas y cero fallos/errores/omitidas; se ejecutó sin cambios de fuente en ese módulo.

**Dependencias y artefacto:** `mvn -f src/simulador-ami/pom.xml dependency:tree` confirma Ice 3.7.11 en compile, JUnit Jupiter y Jackson en test; T09 no añadió dependencias. El árbol de analitica-comun muestra únicamente JUnit en test. `jar tf` del simulador contiene los 8 tipos productivos escritos en T09 (10 classfiles contando clases anidadas), metadata Maven y el `.gitkeep`; no contiene clases de test, fixtures, clases Slice generadas ni Jackson/JUnit. La propuesta Slice sigue aislada bajo `src/test/slice/proposal/`.

**API y compatibilidad:** `javap -public` inspeccionó las firmas públicas de los seis records de dominio, `TopologySnapshot` y `TopologyValidationException`. El módulo no tenía API productiva previa (solo `.gitkeep`), por lo que T09 agrega tipos y no rompe consumidores; no se modificaron ni promovieron los tipos Slice de prueba. Los nombres, firmas de red, longitud máxima de ID, unidades/códigos y semántica de recibo de R12/R1 siguen sujetos a aprobación T02. Ningún consumidor P3/P4 fue cambiado.

**Propiedad y estado:** cambios de código propios de esta tarea están en `src/simulador-ami/` y cambios SDD en `docs/specs/persona-2/`; no se modificaron analitica-comun, raíz, dataset ni módulos ajenos. La verificación R7 fue solamente regresiva. No se implementaron threads, workers, transportes ni generación. B04 permanece abierto; los archivos remotos solo se registran como localización potencial más abajo. T09 sigue parcial porque AT-01 y AT-02 completos dependen de tareas posteriores y aprobación contractual; T10–T26 no iniciados.

**Disponibilidad potencial de B04:** el usuario informó que la fuente está en `swarch@10.147.20.65:~/ingesoft_iv_proyecto_final_datos/dataset_anual_completo/` y enumeró `balance_mensual_referencia.csv`, `circuitos.csv`, `eventos_cuadrillas.csv`, `medidores.csv`, `telemetria_ami_piloto.csv` y `transformadores.csv`. No se accedió a SSH ni se descargó/inspeccionó ningún archivo. La disponibilidad no verifica esquema, semántica, acceso o calidad; B04 no se cierra y las pruebas T09 son sintéticas.

## T10 — evidencia de generación sintética (2026-11-29)

T10 inicia sobre T09 y cubre localmente la generación por dispositivo. `TelemetryGenerator` consulta entidades validadas del snapshot, crea un iterador lazy por dispositivo y deriva semillas estables de (semilla de corrida, tipo/ID, ordinal). `GenerationRequest` exige zona, instante, cadencia, cantidad, energía inicial y código explícitos. No define agendas o perfiles eléctricos; la función de perfil la entrega el consumidor y recibe la semilla/contexto. Categorías residencial, comercial e industrial son etiquetas, no curvas incorporadas.

`TelemetryReading` es una proyección Java de siete campos, con validación estricta del timestamp. La potencia previa se mantiene durante el intervalo para integrar energía `kW × h` con DECIMAL128. Es una opción sintética reproducible, no semántica ratificada para R12; T02 aún debe confirmar unidad, signo, acumulación, zona y catálogo de eventos. No se accedió al dataset B04.

La prueba previa al código `mvn -f src/simulador-ami/pom.xml -Dtest=TelemetryGeneratorTest test` falló en `testCompile` por ausencia de `TelemetryGenerator`/`TelemetryReading`; tras implementar el API, el comando focalizado final ejecutó 9 pruebas, todas aprobadas. AT-05 del núcleo por dispositivo tiene evidencia reproducible para igualdad de salida y cambios controlados de semilla/perfil/cadencia; corrida completa/agenda requiere trabajo posterior. AT-02 solo se acredita como proyección local y lookup topológico: no hay serialización/emisión ni aceptación contra un contrato aprobado. T10 permanece parcial, T11 no iniciado y B04 sigue abierto.

**Build T10:** `mvn -f src/simulador-ami/pom.xml clean verify` terminó `BUILD SUCCESS`: Surefire 29 (smoke 1, fixtures 13, T10 9, T09 6) y Failsafe 6 (`IceContractIT`), total 35; fallos 0, errores 0, omitidas 0. Esta tarea no cambió `analitica-comun`; no se repitió su build. No se añadieron dependencias ni se ejecutó acceso al dataset.

## T11 — escenarios críticos programables y terminales (2026-11-29)

**Alcance y decisiones:** la fila vigente de `08-tasks.md` limita T11 a escenarios críticos programables y terminales, depende de T10/T02 y referencia AT-03. Se añadieron cinco eventos lógicos configurables: caída de tensión, sobrecarga, Last Gasp, tamper y sobretensión. `CriticalTelemetryScenario` requiere códigos del caller y umbrales/valores explícitos para escenarios de umbral; la construcción rechaza comparaciones incoherentes. El plan es inmutable y está asociado al número de muestras, con colisiones y eventos dentro de un outage rechazados. No usa aleatoriedad para elegir instantes: los ordinales constituyen una agenda sintética explícita, mientras el perfil subyacente recibe las semillas deterministas de T10.

Last Gasp requiere índice/código de recuperación y potencia de outage suministrados por el consumidor. El evento se conserva en una lectura, las lecturas intermedias se suprimen y la secuencia reanuda en el ordinal de recuperación. El generador integra la potencia configurada (incluido cero en el fixture de prueba) durante el intervalo, sin inventar energía mientras no hay muestras. Tensión durante outage y significado operativo del marcador siguen siendo decisiones de contrato. El código de reporte distingue los cuatro ejemplos de F7; `FieldReportGenerator` valida terminales y activos transformador mediante T09. El dominio no posee inventario de fusibles ni acometidas, así que no se presentan como verificados. `FieldReport` y `TelemetryReading` son modelos separados; no hay telemetría ficticia en reportes.

**API pública añadida:** paquete `edu.icesi.smartgrid.ami.simulador.scenario`, con `CriticalTelemetryScenario` (fábricas de escenario), `CriticalScenarioPlan`, `ScenarioTelemetryGenerator` (iteradores lazy por Smart Meter/macromedidor), `FieldReport` (modelo inmutable con factory validada) y `FieldReportGenerator`/`ScheduledReport`. `javap -public` verificó las firmas generadas. T10, `FieldTerminal`, topología y POM no requieren cambios funcionales; no se cambió ni se promovió la propuesta Slice. Al ser API nueva, es aditiva con respecto a APIs previas del simulador; los callers de escenario/reporte deben usar códigos, umbrales, fechas y perfiles explicitados y aceptar que los tipos actuales no son wire contracts.

**Pruebas y resultados:** antes de las clases productivas, `mvn -f src/simulador-ami/pom.xml -Dtest=T11ScenarioTest test` falló en `testCompile` porque los tipos T11 no existían. La ejecución final focalizada pasó 6/6. El primer intento tras codificar el API tuvo dos fallos en aserciones del test (escala de BigDecimal y expectativa sobre un activo de fusible que el dominio no inventaría); se corrigieron los oráculos y no se debilitó validación productiva.

```text
mvn -f src/simulador-ami/pom.xml clean verify
BUILD SUCCESS
Surefire: 35 (BootstrapSmoke 1, ContractFixtureValidator 13,
  TelemetryGenerator 9, T11Scenario 6, TopologySnapshot 6)
Failsafe: 6 (IceContractIT)
Total: 41, Failures: 0, Errors: 0, Skipped: 0
```

Los XML de Surefire y Failsafe confirman los conteos anteriores. `javap -public` inspeccionó las cinco APIs añadidas y `jar tf` confirmó que el JAR incluye solo las clases productivas scenario para esta tarea, sin fixtures, bindings contract proposal ni JUnit. No hubo cambios de dependencias; no se repitió el build de analitica-comun ni se accedió al dataset. `git diff --check` terminó sin errores de whitespace (Git solo avisó que normalizaría finales LF a CRLF en archivos modificados).

**Estado:** T11 queda **parcial**. Está verificada localmente la creación programable de los cinco eventos, sus valores consistentes, la continuidad de acumulación durante Last Gasp, semilla reproducible, validación de colisiones y flujo separado de los cuatro tipos de reportes de campo. AT-03 integral exige códigos acordados, agenda/registro durante una corrida y comprobación de emisión/recepción conforme contratos aprobados; no se acredita porque T02 sigue pendiente y T12/T13 no se han implementado. El mapeo R1 continúa como propuesta de P2-CONTRACT-01 v0.1. B04 y la aceptación integral permanecen abiertos. T12 no se inicia.

## T12 — ejecución concurrente acotada (2026-11-29)

**Alcance SDD:** T12 construye el runner Java concurrente con pacing, límites y cierre (dependencia T10; AT-01, AT-06, AT-07). El runner consume fuentes `Iterator<DeviceStream>` de forma perezosa; no duplica generación de T10 ni planificación de eventos de T11 y no contiene un transporte. Cada stream tiene un único worker secuencial; el pool por invocación fija exactamente `maxConcurrentDevices`, la cola de trabajos se limita a `maxPendingDeviceStreams` y la cola de completados/conjunto de futures se acota a concurrencia + pendientes. El presupuesto completo limita la cantidad de objetos de stream retenidos; cada worker solo retiene el mensaje actual. No se crea hilo por dispositivo ni se usa paralelismo de streams.

La saturación detiene la lectura de la fuente hasta que se complete un stream (contrapresión); no se sueltan mensajes generados por falta de capacidad. `RunSummary` separa contadores locales de generación, invocación/completado/fallo del callback, `notOfferedMessages`, streams fallidos, esperas de contrapresión y máximos observados. Su “completado” es el retorno de un callback local, no ACK, recepción remota o persistencia. Una fuente/callback que falla detiene solo su stream y registra el primer fallo; los demás continúan. No hay retry automático.

`RunOptions.minimumWallInterval` regula el espaciamiento mínimo objetivo entre ofertas al callback en tiempo de pared. T10 sigue determinando el tiempo simulado (timestamp, cadence y energía); acelerarlo con intervalo de pared cero no modifica muestras ni integración. Duración de telemetría se configura en T10 con `sampleCount`/`cadence`; el runner no añade duración límite por fuera. La llamada es síncrona; interrupt del coordinador cancela futures y workers y espera hasta `terminationTimeout`. Este último es timeout de cierre, no timeout de un envío. El cierre depende de que código externo del callback responda a interrupción; si no lo hace, el runner no afirma que pueda finalizarlo de manera segura.

**API pública nueva:** `edu.icesi.smartgrid.ami.simulador.execution.SimulationRunner` con `run(Iterator<DeviceStream>, RunOptions, EmissionHandler)`, y tipos anidados `DeviceStream`, `Emission`, `SourceKind`, `RunOptions`, `RunSummary`, `Failure`, `FailureStage`. `javap -public` inspeccionará las firmas tras `clean verify`. La interfaz callback permite integrar T13 cuando exista; `Emission` es un sobre local (identidad, tipo y ordinal) que contiene `TelemetryReading` o `FieldReport`, no Slice/R12/R1. El API es aditivo; no se alteraron constructores ni componentes públicos T09–T11. No hubo cambios al POM ni dependencias productivas nuevas.

**Evidencia focal:** el test antes de la implementación no compiló por ausencia de `SimulationRunner`/sus tipos. Después, `mvn -f src/simulador-ami/pom.xml -Dtest=SimulationRunnerTest test` terminó `BUILD SUCCESS`, 6 pruebas, 0 fallos/errores/omitidas. Los casos contrastan fuentes lazy hasta 2 activos + 1 pendiente; tres clases de dispositivo y una terminal; repetición seeded y orden por stream; ausencia de ordinal duplicado; energía esperada por suma independiente de potencia × 30 s/3600; fallo de source/callback sin retry; cancelación con tarea pendiente, terminación del worker y estado de interrupción restaurado; entrada vacía y límites inválidos. Barreras y latches establecen el consumidor lento sin medir latencias frágiles.

**Verificación final:** `mvn -f src/simulador-ami/pom.xml clean verify` terminó `BUILD SUCCESS`. Surefire ejecutó 41 pruebas (smoke 1, contract fixtures 13, runner T12 6, telemetría T10 9, escenarios T11 6 y topología T09 6). Failsafe ejecutó 6 (`IceContractIT`); total 47, cero fallos, errores u omitidas. Se analizaron los 7 XML Surefire/Failsafe: 47 pruebas, 0 failures/errors/skipped. T12 conserva las 41 pruebas anteriores y añade seis. `javap -public` verificó la API nueva; `jar tf` confirma `execution` en el artefacto y ausencia de tests, fixtures, bindings de propuesta y JUnit. No se añadieron dependencias ni se modificó el POM en T12. `git diff --check` terminó limpio; Git emitió solo avisos de normalización LF/CRLF en archivos modificados.

T12 queda **parcial** mientras la integración del callback dependa de un stub/transporte de T13 y de aprobación T02. AT-07 (timeout por envío, conexión, ACK, identidad/retry) no se declara implementado por este callback. No se repitió `analitica-comun`, no se modificó, no se ejecutó benchmark y no se accedió al dataset. T13 no se inicia.

**Revalidación local (2026-11-29, posterior a `git pull origin develop`):** `mvn -f src/simulador-ami/pom.xml -Dtest=SimulationRunnerTest test` terminó `BUILD SUCCESS` con 6/6 pruebas. `mvn -f src/simulador-ami/pom.xml clean verify` terminó `BUILD SUCCESS`: Surefire 41 y Failsafe 6, total 47; 0 fallos, errores u omitidas, confirmados en los 7 XML. `jar tf` confirmó las clases productivas `execution` y no mostró pruebas ni bindings de propuesta en el JAR. `git diff --check` terminó sin errores de whitespace; Git emitió únicamente avisos de conversión LF/CRLF. No se modificó código productivo en esta revalidación; el estado T12 sigue parcial por las dependencias de aceptación indicadas arriba.

## T13 — puerto de transporte y adapter Ice test-only (2026-11-29)

**Verificación de aprobación:** se consultaron backlog T13, AT-04/07, `06-integracion.md`, `12-java-ice.md`, Slice propuesto y pruebas `IceContractIT`. No se encontró contrato común aprobado por P1, P3 y P4. `P2-CONTRACT-01 v0.1` conserva estado de propuesta no aprobada, generado únicamente al compilar pruebas; no se añadió Slice generado ni tipos proposal al source set productivo o JAR.

**Alcance productivo implementado:** paquete `edu.icesi.smartgrid.ami.simulador.transport` añade `TransportAdapter`, `TransportEnvelope`, `TransportResult`, `AttemptRecord`, `BoundedAttemptRegistry`, `IceClientConfiguration`, `TransportFailureException` y `TransportEmissionHandler`. El handler es un `EmissionHandler` compatible con T12; crea ID estable por `runId`/tipo/dispositivo/secuencia, conserva payload tipado R12 o reporte, traduce ordinal 0-based a secuencia positiva 1-based y hace una llamada. Verifica el message ID de respuesta y registra un solo intento (número 1) con duración monotónica. `BoundedAttemptRegistry` es un buffer circular de capacidad explícita, en memoria volátil; informa desalojos y no sustituye persistencia.

`TransportResult.Outcome` separa `ACKNOWLEDGED`, `REJECTED`, `UNCLASSIFIED_RESPONSE`, `TIMED_OUT`, `CONNECTION_FAILED`, `PROTOCOL_ERROR` y `SEND_FAILED`. Timeout no se reinterpreta como rechazo; rechazo exige respuesta negativa explícita. Respuesta no correlacionada o sin evidencia ACK no cuenta como confirmación. Un ACK indica solamente la etapa explícita u opaca retornada por el adapter, nunca persistencia. No se implementan retries automáticos. La excepción del handler detiene el stream actual según el contrato T12.

**Conexión validada:** `IceClientConfiguration` recibe dos referencias de proxy caller-owned (telemetría y reportes), timeout Ice positivo en milisegundos enteros y zona report timestamp explícita; no hay endpoint/default de red hardcodeado. `ProvisionalIceTransportAdapter` reside solo en test source y usa los proxies generados del namespace `p2contractproposalv1`. Un `Communicator` cliente separado del servant de loopback fuerza `ice_collocationOptimized(false)`; los tests verifican `Current.con` remoto. Mapear enum, `BigDecimal` a `double`, `Instant` a cadena local según la zona configurada y status/ACK del recibo son decisiones del Slice candidato únicamente. Evento caller desconocido falla antes de enviar; no se inventa un enum.

**Cancelación y recursos:** el handler posee el `TransportAdapter`, `close()` es idempotente y limpia temporalmente el flag de interrupción mientras el adaptador destruye Ice; después restaura la interrupción. Prueba de loopback mostró que `Communicator.destroy()` puede lanzar `OperationInterruptedException` con el flag activo antes de esa corrección. El RPC bloqueante no tiene cancelación instantánea garantizada: para cierre acotado, el timeout de invocación configurado debe ser compatible con `RunOptions.terminationTimeout`. Testea interrupción durante una llamada servida lentamente, cierre del communicator y estado de interrupción preservado.

**Pruebas:** `TransportEmissionHandlerTest` pasó 6/6. `IceContractIT` pasó 15/15 en el comando focal `mvn -f src/simulador-ami/pom.xml test-compile failsafe:integration-test failsafe:verify`; conserva sus seis pruebas previas y agrega nueve de T13. Cubre R12 y R1 por rutas distintas, campos y metadata, correlación, tres dispositivos con dos llamadas cada uno y límite 2 activos + 1 pendiente, orden por dispositivo, respuesta Accepted/ACK, Accepted sin nivel de ACK, rechazo, ID de recibo incorrecto, timeout tras llegada al servidor (resultado ambiguo), servidor indisponible, código fuera del enum candidato, cancelación y recursos.

El primer test compile reveló dos errores en el helper de Ice de test (acceso estático a zona de reporte y tipo de excepción al extraer texto); fueron corregidos. La primera prueba de cancelación detectó el fallo de cierre con el hilo interrumpido; también fue corregido y la prueba final pasó. `mvn -f src/simulador-ami/pom.xml -Dtest=TransportEmissionHandlerTest test` terminó `BUILD SUCCESS`, 6/6. `mvn -f src/simulador-ami/pom.xml clean verify` terminó `BUILD SUCCESS`: Surefire 47 (41 previas + 6), Failsafe 15 (6 previas + 9), total 62, 0 fallos/errores/omitidas. XML revisados.

**Archivos de T13:** `src/simulador-ami/src/main/java/edu/icesi/smartgrid/ami/simulador/transport/*.java`; `src/simulador-ami/src/test/java/edu/icesi/smartgrid/ami/simulador/transport/TransportEmissionHandlerTest.java`; helper provisional `src/simulador-ami/src/test/java/edu/icesi/smartgrid/ami/simulador/contractproposal/ProvisionalIceTransportAdapter.java`; ampliación T13 de `IceContractIT.java`; `src/simulador-ami/README.md`; `docs/specs/persona-2/00-README.md`, `08-tasks.md`, `09-testing.md`, `10-pendientes-trazabilidad.md`. Sin cambios T13 a POM ni dependencias.

**Estado:** T13 **parcial**, no aceptada integralmente. AT-04 tiene evidencia solo frente a receptores sintéticos de loopback; falta integración real separada con P3 y P4. AT-07 distingue resultados localmente, pero nombres/semántica de recibo requieren aprobación; no hay retry. Pendientes de P1/P3/P4: Slice compartido, operaciones/identidades, endpoints/proxy references, semántica de respuesta y etapa ACK, catálogo de eventos, unidades y precisión R12, zona/representación temporal R1 y política de idempotencia/retry. T14 se registra en la sección siguiente; no se cierra B04/Quality Gate integral, no se modifica ni construye analitica-comun y no se accede al dataset.

## T14 — perfiles y manifiestos (2026-11-29)

**Alcance del backlog:** configurar perfiles de replay, ráfaga, fallos y manifiestos; dependencias T11–T13; AT-05–07/21. La búsqueda previa no encontró configuración/orquestador/manifiesto T14 existente.

**APIs locales:** `SimulationRunConfiguration.fromProperties(Properties)` valida configuración externa cerrada. Incluye identidad de corrida, semilla, inicio/zona/cadencia/muestras, perfil consumidor, conteos por tipo, opciones worker/pendientes/pacing/cierre, selector de adapter, capacidad del ring, `scenario.id` caller-owned y selectores de fallos. `SimulationRunExecutor.run(config, topology, streamFactory, adapterFactory)` exige conteos exactos contra el snapshot y materializa los streams por demanda desde sus índices inmutables ordenados. El `DeviceStreamFactory` implementa el borde T10/T11 usando el seed y plan que reciba; T14 no define curvas ni catálogos. El factory de transporte resuelve la etiqueta externa configurada; no se codifica endpoint.

`REPLAY` puede repetirse con las mismas funciones puras/planes, configuración y seed; use `newRunId()` para no reusar IDs correlacionados. `BURST` obliga pacing de pared cero y mantiene intacta la cadencia/energía lógica. `FAILURE_INJECTION` exige selecciones estables (tipo/ID/secuencia) y solo permite outcomes no ACK; bypass al adapter delegado únicamente para esos mensajes. Ninguna categoría se reintenta ni se atribuye persistencia al ACK. Config externa rechaza propiedades no reconocidas.

**Manifiesto/métricas:** `RunManifest` es un record in-memory con config, tiempos real/simulado separados, `RunSummary`, estado y agregados T13. La agregación de `BoundedAttemptRegistry` cuenta todos los resultados/outcomes y nanosegundos aun cuando se desalojan registros del ring. También produce contadores por `sourceKind + deviceId`; T14 fija el número máximo de claves al número de dispositivos validados. Consumo adicional O(D) claves y contadores de dispositivos, más O(C) ring de intentos (C configurado); no guarda todo el stream. El registry de construcción de un argumento limita agregados por ID a capacidad del ring y reporta `untrackedDeviceAttempts`; el executor T14 usa la sobrecarga con cota derivada del inventario.

**Prueba focal:** 9 pruebas pasaron: Properties válidas/inválidas, replay/BURST por semilla y contenido, conservación energética con cálculo independiente, escenario T11/reporte separado, inyección determinista de timeout, outcomes globales/per-ID bajo evicción, cierre de adapter en cancelación y validación previa de topología. Ruta completa sintética local; no usa el Slice provisional ni configura un receptor productivo. Evidencia en `T14RunConfigurationTest`, `T14SimulationRunExecutorTest` y `T14AttemptMetricsTest`; resultados y cobertura AT, en `09-testing.md`.

**Pendientes/limitaciones:** (1) Cancelación propaga interrupción y cierra transporte, pero no devuelve manifiesto parcial ni identifica cuántos elementos habría producido un iterator T11 lazy/suprimido; no se inventa ese conteo. (2) El manifiesto no serializa ni verifica bytecode/implementación de `MeasurementProfile`, `DeviceStreamFactory` o planes; caller mantiene esas versiones junto a `scenario.id`. (3) `runId` se proporciona o genera con UUID; unicidad global no se coordina. (4) sin Slice común, P2-CONTRACT-01 v0.1 sigue solo en pruebas y el adapter productivo no está aprobado. (5) no se ejecutó benchmark AT-21 ni se modificó harness P4; hardware/red/destino no constan. Por esas razones T14 permanece parcial y el Quality Gate local del simulador no se cierra; falta auditoría integral.

**Verificación final:** `mvn -f src/simulador-ami/pom.xml clean verify` terminó BUILD SUCCESS: Surefire 56 + Failsafe 15 = 71, correspondientes a las 62 anteriores más 9 nuevas; 0 fallos, errores u omitidas según XML. La focal pasó 9/9.

## SIM-REM-01 — Actualización de trazabilidad posterior a la auditoría (2026-11-29)

Esta sección supersede únicamente los estados de remediación previos anotados arriba; los registros históricos de T09–T14 y los nueve informes de auditoría se conservan para mantener la secuencia de evidencia.

| Hallazgo | Evidencia posterior | Estado SIM-REM-01 |
|---|---|---|
| SIM-T11-01 | La potencia de escenario entra en la medición antes del acumulador; oráculo 0/2/10, cadencias 30/60, ordinales inicial/intermedio/final y BURST pasan. | **CORREGIDO** |
| SIM-T10-01 | Se preserva la línea de tiempo `Instant`; se rechazan muestras dentro de un pliegue DST ambiguo y rangos fuera del formato candidato; UTC/Bogotá y salto hacia delante pasan. | **CORREGIDO** con restricción temporal provisional |
| SIM-T12-01 | `SimulationCancellationException` agrega snapshot parcial; contadores de transporte se capturan después del cierre; las cardinalidades lazy desconocidas siguen opcionales. | **CORREGIDO** para callbacks cooperativos |
| SIM-T09-01 | Sustitutos UTF-16 aislados se rechazan antes de codificación; Unicode válido conserva su texto literal y no se normaliza. | **CORREGIDO** |
| SIM-T12-02 | El runner rechaza duplicados `(SourceKind, EntityId)`; topología T14 conserva namespaces tipados. Memoria adicional O(D), no por mensaje. | **CORREGIDO** |
| SIM-T13-01 | No hay imports/uso Ice en fuentes productivas; Ice 3.7.11 está en scope test, Slice continúa test-only. | **CORREGIDO** |
| SIM-T14-01 | Se describen artefactos caller-owned necesarios; no se añaden hashes/versiones ficticios ni reconstrucción autónoma. | **LIMITACIÓN DOCUMENTADA** |

`mvn -f src/simulador-ami/pom.xml clean verify` terminó BUILD SUCCESS: Surefire 68 + Failsafe 15 = 83; 0 fallos, 0 errores y 0 omitidas según XML. `mvn -f src/simulador-ami/pom.xml dependency:tree` terminó BUILD SUCCESS y lista Ice 3.7.11 en `test`. La inspección del JAR no encontró Slice generado, clases de pruebas o bibliotecas de terceros embebidas. `git diff --check` y la revisión de whitespace se registran tras cerrar las ediciones de documentación.

**Pendiente de decisión externa:** formato temporal/zona R12; unidades y signo; códigos de evento; contrato Slice, namespace de IDs, ACK/idempotencia/retry; si el manifest debe permitir reconstrucción autónoma. Receptores reales P3/P4 y dataset/diccionario B04 no están disponibles en esta remediación. No se ejecutó benchmark AT-21/22 de P4. AT-05 local conserva precondiciones caller-owned; AT-06 tiene conciliación local parcial. No se modifica analitica-comun ni dataset.

**Estado:** SIM-REM-01 implementado. El Quality Gate local queda abierto hasta SIM-REM-02; la aceptación integral sigue parcial. T15 no se inició.

Detalle funcional, regresiones en rojo/verde, APIs y complejidad por hallazgo: [`auditoria-simulador/10-remediacion-funcional.md`](auditoria-simulador/10-remediacion-funcional.md).

## SIM-REM-02 y T15–T19 — actualización 2026-11-29

Esta sección supersede los estados anteriores del Quality Gate local del simulador y de T15–T19. No modifica evidencia histórica ni convierte las dependencias externas en resultados locales.

**SIM-REM-02:** Quality Gate local del simulador **APTO**. `mvn -f src/simulador-ami/pom.xml clean verify` ejecutó 68 Surefire + 15 Failsafe = 83, sin fallos/errores/omitidas. Las regresiones focalizadas se resumen en `auditoria-simulador/11-cierre-local.md`. R12/Slice y receptores externos, aprobación de reglas eléctricas, pruebas reales P3/P4, benchmark P4 y reconstrucción autónoma del manifiesto siguen separados.

**B04 / T15:** se intentó inspección read-only por SSH con `BatchMode=yes`; TCP/22 respondió como OpenSSH 9.6p1 Ubuntu, pero el cliente detuvo el handshake en `Host key verification failed` antes de autenticación. Huella anunciada por el endpoint: `ssh-ed25519 SHA256:xP1Z4YgaS2uidLi4hSex/AKtQAo2XlMAwJSu93jPy30`. No se actualizó `known_hosts`, no se intentó contraseña, no se leyó/descargó/alteró archivo remoto. Por tanto tamaño total/por archivo, esquema, encoding, separador, tipos, topología, timestamps, unidades, semántica, cobertura y compatibilidad del balance siguen **no verificados**. Los únicos nombres conocidos son los indicados en la solicitud.

Siguiente paso reproducible: confirmar la huella con el responsable del servidor por un canal independiente; verificar `ssh-keygen -F 10.147.20.65`; luego ejecutar `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/datos/inspeccionar-remoto.ps1`. El inspector obtiene `stat` equivalente, cabeceras/candidatos de separador y hasta cuatro líneas en pequeñas ventanas de inicio, mitad y final; solo requiere Python 3 ya presente en el servidor y no escribe archivos ahí. Si el key verificado aún no permite autenticar, el siguiente error de SSH identificará la identidad/permisos faltantes. No usar `StrictHostKeyChecking=no`.

**T16–T18 local:** el paquete `analitica.dataset` incorpora lector CSV de paso único, configuración explícita de charset/separador/mapeo, conversión por mapper, cuarentena con ruta/registro/línea/código, batches acotados y SHA-256 como procedencia. Los modelos existentes de R7 y `TopologySnapshot` son las APIs de destino; no se duplicó el dominio. Esto habilita pruebas y preparación genéricas, pero no sustituye el mapeo docente ni resuelve orden real de filas. No se crea staging fijo, checkpoint durable o sink de base de datos; cada consumidor integra un sink intercambiable e idempotente.

Verificación: `mvn -f src/analitica-comun/pom.xml clean verify` → BUILD SUCCESS, 125 pruebas, cero fallos/errores/omitidas. `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/datos/tests/inspector-script-test.ps1` → PASS de sintaxis/guardas del inspector sin conexión remota. No se añadieron fixtures que pretendan representar columnas reales. Tests actuales usan CSV temporales pequeños con semántica sintética para validar el parser y la API.

**T19 / responsabilidades:** P2 entrega datos preparados, versión lógica, manifest/digest, errores, cobertura y sink neutral cuando se disponga de entrada y contrato de mapeo. No realiza ni configura la persistencia definitiva. P3/P4 poseen sus bases, consulta e integración; verifican su propia lectura y versión. `B06` queda interpretado como interfaz/permisos de consumo de P3/P4, no como tarea de base de datos P2. Sin muestra real tampoco se elige estrategia acumulada/intervalo/potencia, unidad, zona o tolerancia contra `balance_mensual_referencia.csv`.

**Estado resultante:** T15 parcial/bloqueada en evidencia; T16 parcial; T17 parcial; T18 parcial; T19 pendiente de la fuente real y mapeo validado. La implementación local independiente continúa disponible en `src/analitica-comun` y `scripts/datos`; no se ejecutó procesamiento anual ni benchmark.


## Continuación final Persona 2 — 2026-11-29

**Fuentes:** se inspeccionó visual y textualmente `docs/enunciado parcial 2/Parcial_2_SmartGrid_AMI.pdf` (5 páginas), además de SDD/contratos/remediaciones propios. F9 confirma datagrama con `meter_id`, `transformer_id`, timestamp `YYYY-MM-DD HH24:MI:SS`, voltaje RMS, potencia activa, energía acumulada en kWh y código de evento; confirma cadencia fuente de 30/60 segundos, eventos críticos, reportes de campo y balance mensual por transformador/circuito. F9 indica que los CSV de circuitos/transformadores y datagramas son estructurados, pero no publica sus cabeceras. No se encontró un enunciado de proyecto final independiente en el checkout.

**B04 / acceso actual:** la inspección local de `known_hosts` no encontró una entrada para `10.147.20.65`. El historial previo registra la huella anunciada, pero nunca fue verificada por un canal independiente. Conforme a la instrucción de seguridad, no se ejecutó SSH, no se aceptó la clave ni se cambió `StrictHostKeyChecking`; tampoco se pidió ni guardó contraseña. `scripts/datos/inspeccionar-remoto.ps1` queda listo para ejecutarse después de que el dueño confirme la huella y la identidad existente tenga autorización. Esquemas, tamaños, orden, semánticas, balances y cobertura reales siguen sin observación.

**R7/dataset:** se conservaron `CsvStreamingReader`, `CsvColumnMapping` y `DatasetCsvProcessor` ya implementados: lectura de una pasada, UTF-8/BOM, comillas/multilínea, campos y tipos explícitos vía mapper, lotes acotados, cuarentena, posiciones, conteos y SHA-256. La topología y R7 se reutilizan; los nombres de columnas y la interpretación de potencia/energía/tiempo siguen requeridos desde el diccionario real. Se añadieron `R7ResultReconciler` para salidas versionadas de ambas arquitecturas y `ReferenceBalanceComparator` para filas de balance ya mapeadas con unidad/tolerancia explícitas. Ambos tienen oráculos sintéticos. No hay checkpoint durable P2 ni almacenamiento persistente: la idempotencia/reanudación depende del contrato del sink P3/P4. T19 sobre año real sigue pendiente.

**Ice/T20–T21:** no hay Slice oficial de equipo. `P2-CONTRACT-01 v0.1` se trasladó a `src/main/slice/proposal/` con etiqueta provisional y se genera en build; `ProvisionalIceTransportAdapter` es cliente de producción P2 contra ese contrato, configurable por proxies/timeout/zona y compartible por ambos receptores. Se añadió dependencia productiva Ice 3.7.11 por uso real. El mapping preserva los siete campos y metadata separada, rechaza double no finito/subdesbordamiento, distingue ACK/rechazo/respuesta no clasificable/timeout/conexión/protocolo y no reintenta. `IceContractIT` valida TCP loopback real y fallos; pruebas de receptor P3/P4, contrato, ACK/idempotencia y unidades aprobados siguen pendientes. Ningún endpoint real está en el repositorio.

**Runner/T14 y T24:** `SimulationMain` ejecutable carga un `.properties` externo con topología explícita, conteos, semilla, perfil/cadencia, mediciones declaradas, eventos críticos, reportes independientes, recursos y selección `local`/`ice`. `simulation.properties.example` es sólo sintético. `LocalValidationTransportAdapter` no simula persistencia ni red. Se corrigió una carrera de `RejectedExecutionException` bajo cola síncrona, con regresión de 1.000 streams. Corrida local puntual: 1.000 SM + 1 macro, 2 muestras, 16 workers, 64 pendientes, 2.002 intentos, 117 ms de duración de manifiesto, 1.746 registros desalojados/256 retenidos, cero fallos. No es benchmark comparativo; WMI no permitió leer CPU/RAM. `SIM-T14-01` se conserva como limitación.

**Evidencia ejecutada:** `mvn -f src/simulador-ami/pom.xml clean verify` → 72 Surefire + 16 Failsafe = 88, cero fallos/errores/omitidas. `mvn -f src/analitica-comun/pom.xml clean install` → 129 pruebas, cero fallos/errores/omitidas y BUILD SUCCESS; el JAR quedó instalado localmente. `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/datos/tests/inspector-script-test.ps1` → PASS sin conexión. La verificación final exacta `analitica-comun clean verify`, empaquetado/grafo/APIs, `git diff --check`, reportes y estados se registran en `20-entrega-final-persona-2.md` al completar Fase G.

**Responsabilidad externa:** P3/P4 implementan receptores y persistencia propios, integran R7 y consultan sus resultados; P1/P3/P4 formalizan el Slice; P4 dirige la comparación de arquitecturas. No se editaron módulos, diagramas, builds globales ni infraestructura ajenos.

## Cierre de trazabilidad P2 — 2026-11-29

La última verificación posterior a la implementación ejecutó `mvn -f src/simulador-ami/pom.xml clean verify` (72 Surefire + 16 Failsafe = 88, cero fallos/errores/omitidas) y `mvn -f src/analitica-comun/pom.xml clean verify` (129, cero fallos/errores/omitidas). La instalación local de R7 terminó con BUILD SUCCESS. `dependency:tree -Dscope=runtime` confirma Ice 3.7.11 productivo en simulador y árbol runtime vacío en analítica; los JARs no contienen clases de test/IT/fixtures. Prueba del inspector local: PASS sin SSH. Evidencia, API, comandos y cambios completos: [`20-entrega-final-persona-2.md`](20-entrega-final-persona-2.md).

**Trazabilidad actual:** T02/T03 permanecen sujetos a decisiones compartidas; T08 y T15/T19 a diccionario y CSV docente; T20/T21 a contrato y receptores reales; T22/T23/T25 a consumo y exports anuales de P3/P4; T24 a perfiles/benchmark dirigido por P4. Las entregas locales P2 de lector/mapping/cuarentena/lotes/digest (T16–T18), Slice/cliente Ice, CLI, métricas, reconciliación y fixtures constan en el informe final. No se atribuye a P2 base de datos, receptores, persistencia o benchmark comparativo.

**Fuente docente:** ningún tamaño, esquema, header, unidad, relación, orden o cobertura CSV pudo verificarse. El host key no está confiado y la huella anunciada no se verificó fuera de banda; el inspector solo se ejecutará después de confirmación confiable y acceso autorizado. Se mantiene el bloqueo concreto de T15/T19 sin desactivar controles SSH.
