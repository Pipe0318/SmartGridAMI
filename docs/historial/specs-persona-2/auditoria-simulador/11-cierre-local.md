# SIM-REM-02 — cierre del Quality Gate local del simulador

**Fecha:** 2026-11-29

**Base:** SDD Persona 2 v0.7.0 y `10-remediacion-funcional.md`.
**Alcance:** verificación focalizada de las seis correcciones SIM-REM-01, empaquetado local y dependencias externas. Los informes `01–10` se conservan.

## Resultado

**Quality Gate local del simulador: APTO.** La ejecución limpia de `mvn -f src/simulador-ami/pom.xml clean verify` terminó `BUILD SUCCESS`: 68 pruebas Surefire y 15 Failsafe, cero fallos, errores u omisiones. La comprobación incluyó las regresiones citadas abajo. No se repitió la auditoría integral ni se ejecutaron benchmarks comparativos.

| Hallazgo original | Contraste focalizado | Resultado |
|---|---|---|
| SIM-T11-01 — la potencia de sobrecarga no entraba en la energía acumulada | `T11ScenarioTest`: oráculo 2/8 kW produce 0/2/10 kWh; incluye bordes de Last Gasp, muestras suprimidas, recuperación y cadencias. `T14SimulationRunExecutorTest` conserva la energía al ejecutar REPLAY/BURST. | Corregido y verificado. La potencia efectiva entra al integrador antes de emitir la lectura. |
| SIM-T10-01 — timestamp local ambiguo/decreciente durante DST | `TelemetryGeneratorTest` cubre la hora repetida y el salto DST; la configuración rechaza corridas que no se pueden representar sin offset y valida el rango imprimible. | Corregido localmente mediante rechazo explícito de las corridas ambiguas. |
| SIM-T12-01 — cancelación sin métricas parciales | `SimulationRunnerTest` y `T14SimulationRunExecutorTest` verifican snapshot parcial, estado de callbacks/transporte en curso, cierre y restauración de interrupción. | Corregido para callbacks cooperativos; el código caller-owned no cooperativo permanece como límite documentado. |
| SIM-T09-01 — sustitutos UTF-16 inválidos podían colisionar al codificar ID | `TopologySnapshotTest` verifica rechazo de sustitutos aislados y aceptación de Unicode BMP/suplementario válido, sin normalizar NFC/NFD. | Corregido y verificado. |
| SIM-T12-02 — streams duplicados podían emitir la misma secuencia | `SimulationRunnerTest` verifica rechazo por `(SourceKind, EntityId)` y permite texto igual bajo namespaces de origen distintos. | Corregido y verificado. |
| SIM-T13-01 — Ice en dependencias productivas sin uso productivo | La búsqueda de imports/uso Ice en `src/main/java` no encontró referencias. `dependency:tree -Dscope=test` muestra Ice 3.7.11 en `test`; el árbol `runtime` no contiene dependencias. El JAR construido contiene paquetes propios y no bindings Slice, fixtures ni clases de prueba. | Corregido y verificado. Slice y adaptador siguen siendo pruebas de contrato, no transporte productivo. |

## Reproducibilidad y límites

SIM-T14-01 continúa como **limitación documentada**, no como defecto local bloqueante: `RunManifest` no reconstruye factories, perfiles ni planes aportados por caller. La reproducción requiere conservar los artefactos/versiones de entrada que enumera `10-remediacion-funcional.md`; no se atribuyen hashes ausentes ni autonomía al manifiesto.

El cierre no aprueba decisiones contractuales ni sustituye la integración externa. Permanecen pendientes, por separado:

- P1/P3/P4: contrato R12/Slice compartido, receptores reales, semántica de ACK/rechazo/reintento, unidades, signo, catálogos de eventos y representación temporal/zona.
- P3/P4: ejecución del emisor contra sus destinos y verificación de consultas de consumidor.
- P4: benchmarks comparativos y capacidad; no se realizaron en este bloque.
- Datos docentes: inspección real, diccionario, semántica energética y validación anual. Estos elementos afectan la aceptación integral, no el gate local del simulador.

**Evidencia ejecutada en este cierre:** `clean verify` (68 + 15), `dependency:tree` con scopes `test` y `runtime`, búsqueda de uso Ice en fuentes productivas, inspección del JAR y `git diff --check` (sin errores de whitespace; Git solo advirtió conversión LF/CRLF en archivos existentes).
