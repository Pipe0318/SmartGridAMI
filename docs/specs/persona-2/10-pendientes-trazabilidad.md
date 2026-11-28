# Decisiones abiertas, trazabilidad y evidencias

## Insumos que debe aportar el equipo

| ID | Insumo / decisión | Impacto | Prioridad |
|---|---|---|---|
| B01 | Acuerdo de estructura exclusivamente propia, JDK/Ice, toolchain Slice, build y ramas; no existe repo implementado (F4) | Resuelto en T00; decisiones, rama conservada y comandos registrados en `13-bootstrap.md` | Cerrado para T00 |
| B02 | R7/R12/R1 literales obtenidos en F7; confirmar códigos/unidades, zona y formato de reportes | Esquema, eventos, semántica R7 | Parcialmente resuelto; bloqueante solo para contrato técnico final |
| B03 | Deployment corregido/refinado y contratos de ingesta monolito/distribuido (Slice, proxies, modos Ice, transporte, puertos, formato, ACK) | Adaptadores y medición de entrega | Bloqueante para integración real |
| B04 | Inventario/muestra representativa del histórico y topología CSV, diccionario, cadencia, año/zona, acumulado vs intervalo y resets | Parser, normalización, exactitud y carga real | Bloqueante para histórico definitivo |
| B05 | Umbral de pérdidas, persistencia temporal, política de faltantes, precisión, definición de circuito y posible macro de cabecera | Clasificación y calidad R7 | Bloqueante para política final |
| B06 | Motores/esquemas y credenciales mediante canal autorizado, ubicación del dataset, reglas de acceso | Carga y consulta de ambas arquitecturas | Bloqueante para carga real |
| B07 | Patrones de procesamiento analítico acordados, interfaz de invocación y particionado | Ejecución dual y evidencia de fidelidad | Bloqueante para integración analítica |
| B08 | Tres QAW propuestos disponibles F7 pp. 17–19; confirmar versión final, límites de hardware/red y protocolo P4 | Niveles y objetivos de carga, mediciones comparables | Bloqueante para benchmark definitivo |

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

## Registro de decisiones (plantilla)
`ADR-ID | fecha | estado (propuesto/aprobado/rechazado) | contexto | alternativas | decisión | justificación | responsables | impacto en specs y tests`.

## Estado de evidencia
F8 aporta esqueleto, POM, smoke tests y logs: ambos clean verify exitosos, una prueba por módulo sin fallos ni omisiones; T00 aprobada. T01 se verificó el 2026-11-28; el registro detallado sigue a continuación. F7 aporta R7/R12/R1 literales, Dorfman, deployment preliminar y QAW propuestos. En T01 solo se inspeccionaron los reportes existentes y se resolvieron los árboles de dependencias en modo offline; no se repitieron builds ni pruebas. AT-01–25 siguen pendientes; no hay dataset docente ni resultados experimentales.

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

## Trazabilidad F3
Java/Ice → P2-TECH-01 → T01–02, T12–13, T20–22 → AT-23–25; evidencia: build reproducible, contrato Slice acordado, prueba Ice real y dependencia Java compartida.

## Trazabilidad F4
Creación inicial → P2-BOOT-01 → T00 → AT-26–28. Evidencia esperada: árbol propio versionable, manifests locales, versiones, smoke tests y evidencia de cero cambios ajenos. Maven independiente fue adoptado en T00 (no requisito docente). La versión 0.6.0 actualiza solo las specs existentes; no recrea ni modifica código ni ejecuta compilaciones nuevas.

## Trazabilidad F6
F6 → 14 (matriz vinculante) → T00–26 → control de rutas en cada sesión y AT-26–28. P1 entrega QAW/deployment (B03/B08 según corresponda); P3/P4 acuerdan receptores y almacenamiento (B03/B06/B07); P4 dirige protocolo comparativo (B08). Las decisiones compartidas se solicitan a sus responsables; no se modifican sus archivos. F7 resuelve el contexto funcional; no se recibieron contratos Slice aprobados ni dataset.
