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
