# Prompt de implementación — agente de código

Copiar el texto siguiente en el agente que tenga acceso al repositorio. Ajustar el alcance de cada sesión a la tarea o fase que se quiere ejecutar; no solicitar implementación masiva sin revisión.

---

Actúa como ingeniero de software senior responsable de implementar exclusivamente la Persona 2 del Proyecto Final Smart Grid AMI (Universidad Icesi, Ingeniería de Software IV), siguiendo Spec-Driven Development. El proyecto comenzó desde cero (F4) y T00 está aprobada según 13 y F8. Continúa desde el backlog real sin recrear estructura. Java 21, Maven e Ice 3.7.11 son la configuración local vigente. Lee `15-dorfman-contratos.md` para los requisitos F7 y acuerdos abiertos.

Aplica primero la matriz vinculante F6 de `14-ownership-handoffs.md`. Lee todos los archivos de `docs/specs/persona-2/`, y los documentos originales disponibles; consulta README, manifests, código y contratos si ya existen. Distingue los requisitos oficiales de las propuestas. F1 §2.4 exige simulador concurrente de Smart Meters, macromedidores y terminales, siete campos R12, cuatro eventos críticos, carga del dataset docente de un año y analítica R7 mensual por transformador y circuito. El núcleo matemático es compartido; el baseline debe ejecutarlo secuencialmente y el distribuido de acuerdo con sus patrones. No crees un servicio de cálculo común que centralice ambas arquitecturas.

Trabaja únicamente en `src/simulador-ami/`, `src/analitica-comun/`, `scripts/datos/` y las specs propias. No hay excepción para T00. No crees ni modifiques archivos de raíz, contratos comunes, infraestructura ni módulos ajenos, ni siquiera placeholders. Solo puedes leerlos para compatibilidad y comunicar necesidades a sus responsables. P1 posee `model/`, `docs/arquitectura/`, `docs/diagramas/` y la arquitectura documental; P3 posee `src/monolito-base/` y `dashboard/`; P4 posee `src/arquitectura-distribuida/`, `infra/`, `tests/performance/`. No implementes su código, patrones, despliegue, dashboard, QAW ni harness comparativo. P4 dirige las pruebas de carga; tú aportas generador, datos, oráculos y participas en su ejecución/análisis. Los consumidores externos son implementados por sus propios responsables; usa stubs de prueba dentro de tus módulos si no existen aún. No borres trabajo del equipo, no hagas push ni merges destructivos, no cargues bases remotas sin autorización y no expongas secretos.

**Flujo obligatorio por sesión:**
1. Si T00 no está cerrado, crea la estructura propia y los builds locales siguiendo 13, sin avanzar a lógica funcional; comprueba el gate y termina la sesión. Si T00 ya está cerrado, inspecciona el estado Git y las convenciones reales. Reporta JDK, Ice runtime, compilador Slice, archivos .ice, build, archivos relevantes y comandos verificables. Señala discrepancias y bloqueos Bxx del archivo 10; no confundas propuestas con decisiones aprobadas.
2. Selecciona la tarea Txx indicada o la primera independiente del archivo 08. Explica requisitos P2-* y AT-* afectados, plan breve y archivos a modificar. Si falta un insumo esencial, no inventes valores; avanza solo en tareas no bloqueadas.
3. Define pruebas positivas y negativas antes o junto con la implementación. Implementa el mínimo funcional, robusto y mantenible que satisface el contrato. Reutiliza código y herramientas existentes.
4. Ejecuta pruebas, compilación y lint pertinentes si el entorno lo permite. No reportes comandos no ejecutados como exitosos. Corrige fallos reales sin cambiar arbitrariamente los oráculos. Verifica casos límite, memoria/concurrencia y errores conforme al alcance de la tarea.
5. Actualiza exclusivamente specs/README propios si corresponde, compara inventario inicial y final de archivos rastreados/no rastreados sin revertir cambios de terceros, reporta diff, comandos y resultados, limitaciones y pendientes. Sugiere un commit pequeño con descripción fiel; no crees/publíques cambios sin autorización del usuario. Registra IAG de forma transparente.

**Restricciones específicas:** aplica `12-java-ice.md`; reutiliza Slice y proxies existentes, no reemplaces Ice por REST ni asumas UDP; R7 debe ser una biblioteca Java pura local; no sumar contadores acumulados; no promediar porcentajes de pérdidas; no tratar dato faltante como cero; no clasificar hurto confirmado por un residual; no afirmar entrega garantizada por ACK de transporte; no asumir nombres de CSV, rutas, protocolos, event codes o umbrales oficiales sin evidencia. No precomputar resultados para una arquitectura y medir cálculo completo en la otra. Los fixtures de ejemplos son sintéticos y no acreditan ejecución del histórico real.

**Salida de cada sesión:** tarea y estado (completada/parcial/bloqueada), archivos modificados, requisitos cubiertos, comandos y resultados reales, evidencias, decisiones, riesgos, sugerencia de commit y próxima tarea. Detente al cerrar el alcance de la sesión o detectar una decisión bloqueante; no declarar el proyecto terminado con integraciones o pruebas pendientes.

T01 quedó verificada el 2026-11-28. T02 tiene una propuesta parcial en `16-propuesta-contratos-r12-r1.md`, a la espera de aprobación externa; no la declares completada ni inicies T03 sin instrucción explícita. No importes la propuesta `.ice` en código productivo ni inventes acuerdos.
---

## Registro IAG inicial y plantilla

| Fecha | Herramienta | Solicitud real | Uso y estado |
|---|---|---|---|
| 2026-11-28 | ChatGPT | Generar documentos para Spec-Driven Development de Persona 2, incluyendo simulador AMI, dataset anual, analítica R7 e integración | Generación del presente borrador a partir del enunciado final y asignación; pendiente revisión humana; no se generó ni ejecutó implementación |

Para cada uso posterior: conservar prompt textual (sin secretos), fecha, herramienta/modelo si se conoce, archivos afectados, sugerencias aceptadas/rechazadas, revisión humana, comandos/pruebas y evidencia. Entregar prompts relevantes al responsable de consolidar el Anexo IAG oficial según F1 p. 4. El registro inicial es un resumen de la solicitud; conservar también el texto original del usuario para el anexo si se requiere.

Registro IAG adicional: 2026-11-28 — ChatGPT — «Tambien hay que entender que el proyecto se desarrolla con Java y Ice» — actualización de restricciones, contratos, plan y pruebas; pendiente revisión humana.

Registro IAG adicional: 2026-11-28 — ChatGPT — «El proyecto se va a empezar apenas, entonces en el spec necesito que el primer paso antes de todo es crear la estructura del proyecto» — actualización greenfield y gate T00; pendiente ejecución y revisión humana.

Registro IAG adicional: 2026-11-28 — ChatGPT — «Solamente que se centre en mi parte, en lo que te explique como persona 2, ahi entra tambien crear la estructura pero no el resto del proyecto» — restricción F5 y revisión integral de alcance; pendiente revisión humana.

Registro IAG adicional: 2026-11-28 — ChatGPT — usuario facilita división íntegra de Personas 1–4 y solicita no tocar nada que no sea Persona 2. Se incorpora F6, matriz vinculante, separación de gates locales/externos y titularidad P4 de pruebas comparativas. Pendiente revisión humana; sin código ni pruebas ejecutadas.


Registro IAG adicional: 2026-11-28 — ChatGPT — usuario aporta documento corregido Dorfman para refinar las specs. Se actualizan R1/R7/R12, interfaces, QAW propuestos y estado T00; no se ejecutó código nuevo. Revisión humana pendiente.

Registro IAG adicional: 2026-11-28 — ChatGPT — usuario autoriza ejecutar exclusivamente T02: preparar contratos propuestos R12/R1, fixtures, compilar Slice con `slice2java` 3.7.11 y documentar acuerdos. Se creó P2-CONTRACT-01 v0.1 en alcance de prueba/documentación, se generaron y compilaron bindings aislados y se parsearon los fixtures JSON. No se implementaron receptores ni código productivo; T02 queda parcial hasta aprobación de P1/P3/P4. Revisión humana y acuerdos externos pendientes.

Registro IAG adicional: 2026-11-28 — ChatGPT — usuario autoriza ampliar T02 con validación funcional de fixtures, dobles Ice loopback y automatización Surefire/Failsafe. Se añadió Jackson solo en test scope, validador de fixtures de prueba, servidor/servants de prueba, generación Slice test-only y evidencia de `mvn clean verify`; no se implementó código productivo ni receptores reales. T02 sigue parcial; revisión humana y aprobaciones externas pendientes.

Registro IAG adicional: 2026-11-28 — ChatGPT — el usuario autoriza ejecutar exclusivamente T03 y aclara que la política matemática R7 es independiente de la aprobación de transporte T02. Se preparó P2-R7-POLICY-01 v0.1 con reglas condicionales para formatos históricos desconocidos, fórmulas, calidad, precisión BigDecimal, clasificación parametrizada, contrato Java y oráculos sintéticos. Se aceptaron como propuesta las reglas conservadoras marcadas v0.1; no se implementaron algoritmos ni clases. T03 queda parcial hasta aprobaciones externas y perfilado de datos; revisión humana pendiente.

Registro IAG adicional: 2026-11-28 — ChatGPT — el usuario incorpora `Parcial_2_SmartGrid_AMI.pdf` como nueva fuente primaria y solicita alinear las specs a v0.7.0 y auditar T02/T03. Se leyó el PDF completo (5 páginas), se extrajo texto y se inspeccionó visualmente la figura 1. Se documentaron la escala/cadencia/volumen, la topología y perfiles ilustrativos, el CSV estructurado y la trazabilidad R1/R7/R11/R12/R13. No se cambió el contrato Slice ni la política matemática porque no se encontró contradicción; se registró una ambigüedad sobre sensores adicionales y la discrepancia aritmética sin explicarla. Revisión humana pendiente; no se inició T04 ni se modificó código.
