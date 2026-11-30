# Auditoría independiente del simulador AMI — T09–T14

**Fecha:** 2026-11-29

**Base:** SDD Persona 2 v0.7.0 y árbol de trabajo disponible en la fecha de auditoría.
**Alcance:** dominio topológico, generación, escenarios/reportes, runner concurrente, transporte, configuración integral, pruebas, empaquetado y escalabilidad local.

## Resultado ejecutivo

**Quality Gate local: REQUIERE CORRECCIONES ANTES DE CONTINUAR.** La causa principal es SIM-T11-01 (HIGH): el evento de sobrecarga sustituye la potencia mostrada en una lectura después de que T10 ya integró la potencia original. La lectura reporta potencia y energía acumulada incompatibles bajo la integración de retención de orden cero que declara T10. Las 71 pruebas pasan, pero ninguna comprueba este caso.

**Aceptación integral: PARCIAL / ABIERTA.** El código local ofrece modelos, generadores lazy, ejecución acotada, métricas y una prueba Ice por TCP loopback contra servidores de prueba. No hay evidencia de un Slice compartido aprobado, receptores reales P3/P4 ni validación de códigos, unidades, zona, ACK/retry y endpoints productivos. No se realizó el benchmark comparativo que pertenece a P4.

| Gate | Veredicto | Motivo |
|---|---|---|
| A. Calidad local del simulador | **REQUIERE CORRECCIONES ANTES DE CONTINUAR** | Inconsistencia de energía/potencia para sobrecarga; además, gaps de cancelación y casos límite que requieren decisión o cobertura. |
| B. Aceptación integral | **NO ACEPTADO AÚN; PARCIAL** | Contrato común, receptores reales y experimentos coordinados no están disponibles o no se han ejecutado. |

La auditoría no inicia T15. La falta de dataset impide validar compatibilidad docente, pero no impide inspeccionar el código ni prepara por sí sola un bloqueo automático de T15.

## Hallazgos principales

| ID | Severidad | Síntesis |
|---|---|---|
| SIM-T11-01 | HIGH | Sobrecarga modifica activePower en la proyección de salida, pero no la potencia que usa el acumulador para el intervalo siguiente. |
| SIM-T10-01 | MEDIUM | La proyección Instant → hora local elimina el offset; en el retroceso DST una secuencia temporalmente creciente produce timestamps locales decrecientes o repetidos. |
| SIM-T12-01 | MEDIUM | Cancelar cierra el runner y propaga interrupción, pero no devuelve resumen/manifest parcial para conciliar los conteos que AT-06 pide también al cancelar. |
| SIM-T09-01 | LOW | EntityId acepta sustitutos UTF-16 aislados que después se codifican con pérdida, con posible colisión de messageId y semilla. |
| SIM-T12-02 | LOW | SimulationRunner no rechaza dos streams con la misma identidad de dispositivo; la API genérica puede romper orden y emitir secuencias/messageId repetidos. El executor T14 sí genera un stream por índice tipado único. |
| SIM-T13-01 | LOW | Ice 3.7.11 está en scope compile aunque el Slice y el adaptador Ice están aislados en pruebas; agrega dependencia runtime sin uso productivo actual. |
| SIM-T14-01 | INFO | REPLAY es determinista bajo precondiciones documentadas; el manifest no contiene factories, código de perfil ni planes y no basta por sí solo para reconstruir la corrida. Es una limitación declarada, no un defecto independiente. |

## Evidencia de ejecución

Se ejecutó el comando solicitado: **mvn -f src/simulador-ami/pom.xml clean verify** → BUILD SUCCESS. Surefire: 56 pruebas; Failsafe: 15; total 71, sin fallos, errores ni omitidas, confirmado en los XML de reporte. Las 15 pruebas Failsafe abren cliente y servidor Ice independientes en 127.0.0.1, desactivan collocation y verifican la conexión del servant; es una prueba real de red loopback, pero no de los receptores de P3/P4.

**mvn -f src/simulador-ami/pom.xml dependency:tree** terminó BUILD SUCCESS. El árbol muestra Ice como compile, JUnit y Jackson como test. Se inspeccionó el JAR: incluye clases de producción, pero no fixtures, Slice generado, servidor/adaptador de prueba, JUnit ni Jackson. El POM genera Slice solo en generate-test-sources.

## Fuentes y límites de evidencia

- Disponible: **docs/enunciado parcial 2/Parcial_2_SmartGrid_AMI.pdf** (5 páginas); SDD Persona 2 00–17, backlog y criterios AT en **08-tasks.md** y **09-testing.md**; trazabilidad vigente en **10-pendientes-trazabilidad.md**; propuesta contractual y ejemplos bajo **16-propuesta-contratos-r12-r1.md** y **examples/**; fuentes productivas y de prueba de **src/simulador-ami/**.
- No disponible: enunciado del proyecto final como archivo, dataset CSV/inventario/diccionario B04, Slice común aprobado, procesos/receptores reales de P3/P4 y evidencia de aceptación cruzada. La propuesta P2-CONTRACT-01 v0.1 y su Slice son provisionales y test-only.
- El Parcial 2 (pp. 1–3) aporta contexto de escalas, cadencias 30/60 s, campos R12 y ejemplos de eventos; no aporta inventario real ni contratos Ice productivos. Las cifras de volumen mencionadas allí y en F9 se mantienen como discrepancia documental, no como capacidad demostrada.
- Se conservó como método la auditoría previa de R7: separar evidencia local e integral, exigir oráculos y líneas concretas y no inferir benchmarks. No se reaudita ni modifica analitica-comun ni los informes R7.

## Mapa de lectura

- **02-matriz-cumplimiento-sdd.md:** estado por criterio y tarea.
- **03-hallazgos-tecnicos.md:** hallazgos trazables, reproducción e impacto.
- **04-auditoria-generacion-y-escenarios.md:** generación, matemática, zonas, eventos y reportes.
- **05-auditoria-concurrencia-y-transporte.md:** concurrencia, cancelación, transporte y Slice.
- **06-auditoria-pruebas.md:** inventario y revisión de las 71 pruebas.
- **07-rendimiento-y-escalabilidad.md:** complejidad, memoria y límites de medición.
- **08-plan-remediacion.md:** acciones sugeridas, sin ejecutar cambios.
- **09-veredicto-final.md:** gates local e integral separados.
