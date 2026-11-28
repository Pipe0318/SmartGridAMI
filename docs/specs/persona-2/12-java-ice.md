# Especificación técnica Java + ZeroC Ice

**Estado:** Java y ZeroC Ice confirmados por F3. Diseño de clases y opciones técnicas propuestos; no son contratos aprobados ni implementación. Fuente de requisitos: F1 §2.4 y asignación F2. Referencia técnica: documentación oficial Ice 3.8 (solo para explicar conceptos, no fija versión del proyecto).

## 1. Creación de toolchain (T00) y verificación (T01)
- Seleccionar y comprobar durante T00, y verificar durante T01, JDK y target de compilación, Maven/Gradle u otro build, versión Ice, plugin o ejecutable `slice2java`, ubicación de .ice, dependencias y nombres de paquetes generados; verificar la configuración local confirmada Java 21 e Ice 3.7.11; no actualizar unilateralmente.
- Confirmar versión JUnit, comandos reales de build/test, CI y ejecución de cada nodo. Crear configuración de generación inicial o conservar la existente; no editar bindings a mano.
- Localizar contratos de ingesta, identidad de objeto, operaciones, endpoint/locator, autenticación, serialización, unidades y política de respuesta. Acordar cambios con propietarios.

## 2. Diseño Java propuesto
| Clase o interfaz lógica | Responsabilidad | Dependencias |
|---|---|---|
| TopologyProvider | Cargar y validar IDs y relaciones | Dominio, fuente topológica |
| DeviceState | Estado por dispositivo; contador y último instante | Dominio Java |
| TelemetryGenerator | Generar R12 reproducible | Dominio, reloj/semilla |
| EventScheduler | Agenda determinista de eventos | Dominio |
| SimulationRunner | Planificar, limitar y cerrar tareas | Java concurrency, TransportAdapter |
| TransportAdapter | Puerto de salida; reportar etapas | Dominio Java |
| IceTransportAdapter | Mapear dominio a tipos Slice, invocar proxy | Bindings Java, Ice runtime |
| RunRecorder | Identidad, métricas y evidencia | I/O acotado |
| MonthlyEnergyNormalizer / BalanceCalculator / CriticalityClassifier | R7 puro; nombres orientativos | Java estándar, sin Ice |

Separar artefactos de simulación y analítica; usar el mecanismo de dependencias del build real para compartir la biblioteca R7. No crear un proceso R7 común ni copiar código matemático entre arquitecturas.

## 3. Concurrencia del simulador
- Agenda por semilla y reloj lógico, con `ScheduledExecutorService` si encaja con repo. No encolar el año completo ni crear un hilo o Communicator por dispositivo. Limitar trabajos pendientes y en vuelo; un `ThreadPoolExecutor` con cola acotada o un límite explícito equivalente. Registrar rechazo/saturación.
- Mantener cambios de estado serializados por dispositivo y agenda independiente del orden de finalización de envíos. Mantener identidad lógica en retry. No bloquear el scheduler con RPC lentas.
- Para llamadas bloqueantes usar workers acotados; para llamadas async generadas por Ice, limitar futures pendientes y liberar permisos una sola vez incluso con fallo o cancelación. No confundir concurrencia del cliente con paralelismo del backend.
- Medir duración local con `System.nanoTime()`; usar reloj UTC/Instant para correlación y registrar sincronización si se comparan relojes entre nodos. Cerrar ordenadamente admisión, envíos pendientes, executor y Communicator según API de la versión confirmada.

## 4. Slice y frontera Ice (T02, T13, T20–21)
No generar un `.ice` normativo antes de acordar el contrato del equipo. Una prueba Slice aislada de toolchain en T00 no es un contrato R12. El mapa lógico provisional es: meter id → String; transformer id → String; timestamp → Instant en dominio si se acuerda zona; formato lógico F7 `uuuu-MM-dd HH:mm:ss`, representación Slice pactada con receptores; voltage rms → valor numérico en V (propuesta); active power → valor numérico en kW (propuesta); cumulative kwh → valor numérico en kWh; event code → enum/código pactado. Para cantidades con representación decimal exacta en R7, mapear desde datos fuente, no imponer double como almacenamiento analítico. JSON de ejemplo es fixture, no formato de RPC.

Flujo: estado Java → generador R12 → adaptador emisor → DTO generado por Slice → proxy Ice → servant del receptor → ingesta según arquitectura. El cliente configura destino externo; reutiliza Communicator y proxies apropiados, sin recrearlos por mensaje. Receptores, operaciones, códigos, endpoints y registro/descubrimiento son decisiones conjuntas.

| Modo Ice | Semántica relevante | Restricción |
|---|---|---|
| twoway | Espera respuesta de operación | La respuesta solo confirma la etapa definida por contrato; no equivale automáticamente a persistencia final |
| oneway | No espera respuesta de servidor | No usar como evidencia de procesamiento |
| datagram | Sin respuesta, sobre UDP | Operación compatible: void, sin out ni excepciones declaradas; no garantiza entrega |
| batch | Agrupa envíos sin respuesta individual (según modo) | Solo si aprobado y comparable; documentar flush y límites |

Datagrama R12 es un concepto de dominio; no implica por sí solo Ice datagram. Si el deployment exige UDP, respetarlo y diseñar con los responsables la evidencia y mecanismo de fiabilidad para eventos críticos. No cambiar protocolo ni añadir canales por iniciativa unilateral. Ante timeout de twoway el resultado puede ser ambiguo. Declarar operación idempotente solo si su semántica y efectos lo justifican; registrar políticas de retry del runtime y aplicación. No afirmar exactly-once.

## 5. Ejecución analítica R7
- Biblioteca Java compartida con tipos inmutables, reglas puras, precisión explícita (05). Sin imports de Ice, acceso a BD, pools, parallelStream ni I/O.
- Baseline: lectura y cálculo secuenciales, llamadas locales al mismo JAR/módulo, proceso centralizado. Distribuido: acceso/partición, invocaciones remotas y reducción en sus propios componentes según deployment; cada worker llama localmente al mismo código R7. Reducir energías y calidad, no promediar porcentajes. Misma versión de biblioteca, datos y política.
- Si se requiere RPC de analítica, los propietarios de arquitectura definen Slice de orquestación/worker y mapean DTO a dominio; Persona 2 no altera topología ni implementa su broker.

## 6. Gates y pruebas
T00 crea solo estructura y builds locales de Persona 2 y valida AT-26–28; T01 confirma inventario; T02 contrato aprobado; T04–08 tests puros JUnit; T09–14 stub con límites y posterior adaptador; T20–21 validación con receptores Ice en procesos separados; T22 verifica misma biblioteca y ejecución diferenciada; T23–26 dataset real, equivalencia, evidencia y docs. AT-23–25 complementan AT-01–22. T00 aprobada con smoke tests según 13; pruebas funcionales y de integración pendientes.

## 7. Fuentes técnicas oficiales (consultadas 2026-11-28)
- Ice Invocation: https://docs.zeroc.com/ice/3.8/runtime/invocation
- Invocation Mode: https://docs.zeroc.com/ice/3.8/runtime/invocation/invocation-mode
- Datagram Invocations: https://docs.zeroc.com/ice/3.8/runtime/invocation/invocation-mode/datagram-invocations
- Slice Interfaces: https://docs.zeroc.com/ice/3.8/slice/interfaces
- Slice Operations: https://docs.zeroc.com/ice/3.8/slice/operations

Usar documentación de la versión instalada al implementar API concreta. T00 ejecutada y T01 verificada; el inventario consta en 10. Pendientes: deployment definitivo, Slice, dataset y aprobación final QAW. No se han ejecutado pruebas funcionales nuevas en T01.

## Propiedad F6
P2 implementa solo cliente/emisor Ice y stubs aislados de pruebas locales. Los contratos Slice globales, si existen, se leen/importan según aprobación; los cambios se entregan como propuestas a sus responsables, nunca se editan directamente. Servants productivos, Broker, workers, infraestructura y harness comparativo pertenecen a P3/P4 según 14. No crear placeholders de esos componentes.
