# Smart Grid AMI | Spec-Driven Development — Persona 2

**Versión:** 0.7.0 · incorpora contraste con el enunciado original del Parcial 2 · 2026-11-28

## Objetivo
Implementar simulación AMI, preparación del dataset anual y un núcleo de analítica R7 independiente de la arquitectura. Este paquete contiene especificaciones y referencias a la evidencia de T00 ya aportada, no código productivo ni nuevos resultados de ejecución.

## Fuentes y precedencia
- **[F1]** `Proyecto_Final_SmartGrid_AMI.pdf`, Universidad Icesi, 2026-2, pp. 1–4. Particularmente §2.4, numerales 1–6; §3 criterio 4; §4.
- **[F2]** Asignación Persona 2 facilitada por el usuario: `src/simulador-ami/`, `src/analitica-comun/`, `scripts/datos/`.
- **[F3]** Restricción tecnológica comunicada por el usuario: Java y ZeroC Ice.
- **[F4]** El usuario confirma que el proyecto comienza desde cero: crear la estructura inicial es la primera tarea obligatoria.
- **[F5]** Aclaración del usuario: crear exclusivamente la estructura y funcionalidades de Persona 2; no crear ni modificar el resto del proyecto, ni siquiera placeholders.
- **[F6]** División completa de Personas 1–4 facilitada por el usuario; matriz vinculante en `14-ownership-handoffs.md`.
- **[F7]** `Parcial 2 Practico - Correcciones formato original (1).docx`, pp. 4–5, 7–15 y 16–19: R1/R7/R12 literales, CRC, interfaces, deployment preliminar y QAW propuestos. No equivale al enunciado original completo ni al deployment definitivo.
- **[F8]** `SmartGridAMI.zip` y `Texto pegado(6).txt`: esqueleto T00, configuración, registro y logs de compilación aportados por el usuario.
- **[F9]** `docs/enunciado parcial 2/Parcial_2_SmartGrid_AMI.pdf`, 5 páginas: enunciado original y fuente primaria directa para R1, R7, R11, R12, R13, escala y figura 1. F7 conserva los refinamientos Dorfman, CRC, interfaces y QAW; los literales se contrastan contra F9.
- **Precedencia de fuentes:** F9 es la referencia literal para los requerimientos originales; F7 es una fuente complementaria de análisis/correcciones, sin convertir propuestas técnicas en requisitos originales. F1 y F2–F8 conservan su alcance previo.
- **Pendientes:** aprobación externa del borrador de contratos T02, deployment definitivo, archivos/diccionario CSV real, política de criticidad, aclaración de cifras de cadencia/volumen y convenciones de integración. T00/T01 acreditadas; T02 parcial con evidencia en `10-pendientes-trazabilidad.md`.

Leyenda: **OFICIAL** = exigencia explícita de F1; **ASIGNADO** = F2; **PROPUESTA** = decisión técnica revisable; **PENDIENTE** = no puede cerrarse sin evidencia adicional. Los identificadores internos P2-* no sustituyen R7/R12 oficiales. Si el Parcial 2 o un contrato acordado contradice una propuesta, actualizar primero la especificación y sus pruebas. No reinterpretar requisitos oficiales sin documentar la discrepancia.

## Orden de lectura y ejecución

| Archivo | Propósito |
|---|---|
| `14-ownership-handoffs.md` | Matriz vinculante de propiedad y entregas a P1/P3/P4 (leer antes de T00) |
| `13-bootstrap.md` | Primera tarea T00: estructura inicial y gate de compilación (leer primero después de la constitución) |
| `01-constitution.md` | Reglas de implementación y límites de propiedad |
| `02-spec.md` | Requisitos, escenarios y criterios de aceptación |
| `03-simulador-r12.md` | Simulación concurrente, datagramas y carga reproducible |
| `04-dataset-anual.md` | Perfilado, normalización y carga histórica |
| `05-analitica-r7.md` | Semántica, fórmulas, agregación y casos extremos |
| `06-integracion.md` | Contratos y fronteras con ambas arquitecturas |
| `07-plan.md` | Diseño técnico, fases y estrategia de implementación |
| `08-tasks.md` | Backlog ordenado con dependencias y verificación |
| `09-testing.md` | Casos propios, oráculos y dependencias del protocolo de P4 |
| `10-pendientes-trazabilidad.md` | Decisiones abiertas, matriz de cobertura y evidencia |
| `11-prompt-implementacion.md` | Prompt de ejecución SDD y registro IAG |
| `12-java-ice.md` | Arquitectura técnica Java, concurrencia, Slice, proxies y pruebas |
| `15-dorfman-contratos.md` | Trazabilidad F7, contratos lógicos, decisiones abiertas y handoffs |
| `16-propuesta-contratos-r12-r1.md` | Propuesta T02 de Slice, R12/R1, ACK e integración para aprobación |
| `17-politica-analitica-r7.md` | Política matemática/técnica R7 propuesta en T03, parcial hasta acuerdos externos |
| `examples/r12.provisional.schema.json` | Fixture lógico JSON ilustrativo; no define el formato de red Ice |
| `examples/r7-fixture.json` | Fixture sintético de referencia, no dataset docente |
| `examples/r12.*.json`, `examples/field-report.*.json` | Fixtures sintéticos de contrato T02; no son datos docentes ni serialización Ice |

## Incorporación al repositorio
Descomprimir en la raíz preservando `docs/specs/persona-2/`. No reemplazar archivos existentes sin revisar diferencias. No confundir esta carpeta documental con el informe maestro `docs/Informe Arquitectura SmartGrid AMI.pdf` exigido por F1. Conservar sin modificar el README general; documentar instrucciones en los README propios.

## Flujo SDD
1. Ejecutar T00: crear exclusivamente el esqueleto de los tres directorios propios desde cero conforme a `13-bootstrap.md`. Establecer el build inicial y verificarlo; no implementar lógica funcional todavía. Las decisiones de toolchain se documentan dentro de T00.
2. T01 verifica inventario y toolchain. T02 sigue pendiente de aprobación externa; T03 dejó una política R7 v0.1 versionada y parcial. Su cálculo local es independiente de la aprobación del transporte T02. T04 puede seleccionarse con la política provisional explícita y sin elegir el formato docente.
3. Implementar tareas pequeñas en orden, primero pruebas de contrato y casos matemáticos; registrar resultados de comandos realmente ejecutados.
4. Integrar solo los adaptadores propios y proporcionar fixtures; los responsables externos ejecutan sus consumidores. Colaborar con Persona 4 en la ejecución y análisis de experimentos, sin implementar su harness, y conservar evidencias propias. Actualizar las especificaciones si cambia una decisión, nunca ajustar el oráculo solo para hacer pasar una prueba.

**Estado (actualización 2026-11-29):** T00 aprobada y T01 completada. T02 técnicamente validada, parcial y pendiente de aprobación externa; T03 conserva estado parcial por decisiones externas. T04–T08 tienen Quality Gate local R7 APTO según REM-03; aceptación integral permanece abierta. T09 sigue parcial por cobertura integral AT-01/02. T10 tiene generación determinista local verificada, con aceptación R12 externa pendiente. T11 tiene escenarios críticos configurables y flujo de reportes terminales verificados localmente; AT-03 integral sigue pendiente. T12 tiene runner local con workers, cola y callbacks acotados, contrapresión, cancelación y cierre probado; permanece parcial porque AT-01/06–07 integrales requieren el stub/contrato y transporte que corresponden a T13 y T02. T13 está iniciada y parcial: puerto de transporte neutral, correlación, registro local acotado y pruebas de loopback sobre contrato provisional; adaptador productivo pendiente de Slice compartido aprobado. T14 está iniciada y parcial; T15–T26 no se han iniciado. El Quality Gate local del simulador aún requiere auditoría integral. Evidencias: `13-bootstrap.md`, `08-tasks.md`, `09-testing.md`, `10-pendientes-trazabilidad.md`, `16-propuesta-contratos-r12-r1.md` y `17-politica-analitica-r7.md`.
