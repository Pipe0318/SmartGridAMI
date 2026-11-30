# Estado de trabajo — finalización Persona 2

Fecha de continuación: 2026-11-29
Base observada: `316db5c` (`feat/pipe`, igual a `origin/feat/pipe`).

## Fase A — inspección

- Rama y remoto: `feat/pipe` / `origin/feat/pipe`; no hay cambios versionados locales. Se conserva el untracked ajeno `docs/enunciado parcial 2/` sin modificarlo.
- Toolchain disponible: Java 21.0.4, Maven 3.9.16, Ice/slice2java 3.7.11.
- R7 reporta gate local apto y 125 pruebas; simulador reporta gate local apto y 83 pruebas. Sus cierres previos no se repetirán salvo cambios que obliguen a verificarlos.
- No existe Slice compartido aprobado. P2-CONTRACT-01 v0.1 solo está en `src/test/slice/proposal`; se implementará como adaptador provisional propio, dejando el estado contractual claramente etiquetado.
- El backlog identifica T15–T18 como parciales, T19 pendiente y T20–T26 sin completar/condicionados por integración externa.

## Fase C — dataset

- No se encontró entrada de `10.147.20.65` en `known_hosts`; el historial del repositorio registra `Host key verification failed` y la huella recibida aún requiere confirmación independiente. No se hará conexión SSH ni se relajará la verificación.
- Los esquemas reales, tamaños, semánticas y cobertura siguen sin evidencia. El inspector read-only y su prueba local están disponibles.
- Se continuará con procesamiento configurable/genérico sin inventar columnas o semánticas. T19 sobre datos reales permanecerá pendiente hasta obtener host-key confiable, identidad autorizada y muestras reales.

## Fases B–G — progreso

- Fase B: SIM-REM-02 ya consta cerrada como APTO en `auditoria-simulador/11-cierre-local.md`.
- Fase D: lector CSV streaming, mapping explícito, batch acotado, cuarentena y SHA-256 ya existen; falta completar utilidades/configuración consumibles para la preparación histórica y dejar evidencia específica por tareas.
- Fase E: por implementar el Slice productivo provisional y el adaptador Ice de cliente en `src/simulador-ami`, además de hacer el simulador ejecutable con configuración externa.
- Fase F: por completar validación local nueva, README y handoff consolidado; las integraciones con receptores P3/P4 y benchmarks de P4 son externas.
- Fase G: por ejecutar `clean verify` en ambos módulos, las pruebas reales de `scripts/datos`, inspeccionar reportes/artefactos y actualizar el backlog, criterios, trazabilidad e informe final.

## Decisiones y límites vigentes

- No tocar archivos fuera de `src/simulador-ami/`, `src/analitica-comun/`, `scripts/datos/` y `docs/specs/persona-2/`.
- No descargar el dataset, alterar originales, crear persistencia/SQL/JDBC, implementar receptores ni ejecutar benchmarks comparativos.
- No hacer commit ni push.
- No presentar ACK como persistencia, ni el contrato propuesto como oficial, ni pruebas locales como integración externa.

## Verificaciones de esta continuación

Pendientes hasta el cierre de fases; se anotarán aquí comandos exactos y conteos observados.


## Actualización de continuación — cierre parcial de fases

- Se leyó visual y textualmente el enunciado original F9; confirma los siete campos R12, la cadencia 30/60 s y el objetivo de balance mensual, pero no nombres de columnas del dataset. No se encontró enunciado final independiente.
- Fase C: `10.147.20.65` no aparece en `known_hosts`; no se intentó SSH esta continuación. La huella previa no está verificada fuera de banda. Inspección real del dataset permanece bloqueada por seguridad/autorización de host.
- Fase D: lector/mapeo/lotes/cuarentena/hash previos conservados; añadidos comparadores reusables para exportaciones R7 y balance mensual de referencia con mappings/tolerancias explícitos. Sin semántica docente inventada.
- Fase E: Slice provisional de P2 en fuentes main y adaptador cliente Ice configurable productivo; pruebas sobre TCP loopback, sin receptores externos. CLI `SimulationMain` y configuración sintética de ejemplo habilitan modo local/ICE.
- Fase B: gate local del simulador se revalidó tras corregir una carrera del handoff bajo `SynchronousQueue`; SIM-REM-02 permanece APTO. SIM-T14-01 sigue documentado.
- Fase F: README propios actualizados; handoff y decisiones provisionales añadidos a la guía final en curso.
- Gate ya ejecutado: simulador clean verify 72 + 16 = 88, 0 fallos/errores/omitidas. Analítica clean install 129, 0 fallos/errores/omitidas, instalado en Maven local. Prueba de inspector PowerShell PASS.
- Corrida CLI local: el ejemplo sintético produjo 9 mensajes en 3 streams; una corrida local de escala produjo 2.002 intentos para 1.001 dispositivos con 16 workers/64 pendientes, 117 ms de wall duration y buffer 256 (1.746 evicciones). Es una medición puntual no comparativa.
- Fase G pendiente: ejecutar `analitica-comun clean verify` exacto; revisar XML Surefire/Failsafe, JARs/dependencias/APIs, `git diff --check`, `diff --stat`/status; cerrar 08/09/10 e informe 20 con conteos y archivos definitivos.

## Cierre Fases A–G — 2026-11-29

- A/B completadas: árbol conservado; SIM-REM-02/gate local del simulador APTO. El gate posterior al adaptador y regresión de concurrencia pasó 72 Surefire + 16 Failsafe = 88. SIM-T14-01 permanece explícitamente como limitación.
- C completada hasta el límite seguro: no se verificó la host key SSH por canal independiente y no se accedió al servidor. Los seis CSV, esquema real, tamaños/cobertura/unidades y orden siguen sin observación; no se descargaron datos.
- D completada para tooling común verificable: APIs CSV streaming/mapping/batches/cuarentena/hash ya existentes fueron conservadas; se añadieron comparadores de balance de referencia y conciliación R7. T19 fuente-específico sigue bloqueada por ausencia de datos/diccionario.
- E completada localmente: cliente Ice productivo P2-CONTRACT-01 v0.1 provisional, Slice principal generado, CLI y configuración local/ICE; loopback TCP probado. No hay aprobación contractual ni receptores P3/P4.
- F completada: READMEs y handoff actualizados; se corrigieron afirmaciones antiguas del README del simulador sobre Slice/CLI test-only. Instalación local del JAR R7 reportada.
- G completada: `mvn -f src/simulador-ami/pom.xml clean verify` → BUILD SUCCESS, 88 (72 + 16); `mvn -f src/analitica-comun/pom.xml clean verify` → BUILD SUCCESS, 129; script del inspector → PASS. CLI sintético produce 3 streams/9 intentos. Dependency trees y JARs revisados. Informe final: `20-entrega-final-persona-2.md`.
- Estado de entrega individual: código P2 realizable sin dataset ni sistemas externos está listo para integrar; no se declara terminado el trabajo fuente-específico T15/T19 ni la aceptación T23–T25, porque dependen de CSV, decisiones, consumidores o mediciones aún no disponibles.
