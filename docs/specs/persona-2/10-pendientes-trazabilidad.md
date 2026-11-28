# Decisiones abiertas, trazabilidad y evidencias

## Insumos que debe aportar el equipo

| ID | Insumo / decisión | Impacto | Prioridad |
|---|---|---|---|
| B01 | Acuerdo de estructura exclusivamente propia, JDK/Ice, toolchain Slice, build y ramas; no existe repo implementado (F4) | Resuelto en T00; decisiones, rama conservada y comandos registrados en `13-bootstrap.md` | Cerrado para T00 |
| B02 | R1/R7/R12 literales en F9 y refinamientos F7; confirmar códigos estandarizados, unidades, zona y reportes | Esquema, eventos, semántica R7 | T02 propuesta validada localmente con 20 pruebas exitosas; firma/catálogo/acuerdos de receptores pendientes |
| B03 | Deployment corregido/refinado y contratos de ingesta monolito/distribuido (Slice, proxies, modos Ice, transporte, puertos, formato, ACK) | Adaptadores y medición de entrega | Bloqueante para integración real |
| B04 | Recibir e inventariar CSV estructurados de topología y datagramas del año piloto; obtener diccionario, cadencia histórica, unidades, zona, acumulado vs intervalo y resets | Parser, normalización, exactitud y carga real | F9 confirma formato CSV estructurado para verificación/prototipado; los archivos reales, esquema y semántica aún no están en el workspace |
| B05 | Umbral de pérdidas, persistencia temporal, política de faltantes, precisión, definición de circuito y posible macro de cabecera | Clasificación y calidad R7 | P2-R7-POLICY-01 v0.1 en 17 propone reglas; parámetros productivos y aprobación siguen pendientes |
| B06 | Motores/esquemas y credenciales mediante canal autorizado, ubicación del dataset, reglas de acceso | Carga y consulta de ambas arquitecturas | Bloqueante para carga real |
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
