# F6 — Propiedad de archivos, responsabilidades y entregas entre integrantes

Fuente: división completa de Personas 1–4 comunicada por el usuario el 28-11-2026. Esta regla prevalece sobre cualquier lectura ambigua de los demás documentos. Los requisitos globales F1 siguen vigentes para el equipo, no amplían el alcance de Persona 2.

## Frontera de escritura (lista positiva)
- `src/simulador-ami/`: generador concurrente, dispositivos, R12, eventos, adaptador emisor Ice, escenarios configurables, métricas locales, pruebas propias y stubs de test.
- `src/analitica-comun/`: biblioteca Java pura R7, normalización matemática, balances y clasificación, fixtures, pruebas y comparador de resultados ya exportados.
- `scripts/datos/`: inspección, mapeo, validación/normalización, preparación streaming por lotes, manifiestos, conciliación y pruebas propias. La persistencia definitiva corresponde al dueño de cada arquitectura.
- `docs/specs/persona-2/`: excepción exclusivamente documental para estas especificaciones, registro de decisiones y aportes propios; no es un módulo de aplicación. Si el equipo no acepta esta ubicación, conservar las specs fuera del repositorio hasta acordarla.

Solo crear ancestros indispensables. Leer rutas ajenas para compatibilidad; no crear, editar, renombrar, borrar, formatear, generar archivos ni preparar commits que las afecten. Prohibidos cambios en raíz, contratos globales, configuración CI/Git o infraestructura. No introducir servicios productivos de prueba como sustitutos de los módulos ajenos. Validar cambios rastreados y no rastreados comparando inventario inicial/final, sin revertir cambios de terceros. Los scripts no implementan/configuran motores, esquemas, conexiones, migraciones o persistencia definitiva; P2 entrega interfaces/lotes/manifiestos a sus responsables. Si falta una dependencia externa, registrar bloqueo y entregar contrato propuesto/fixture al dueño, nunca implementarla por él.

## Matriz de responsabilidades
| Persona | Propiedad | Responsabilidades (resumen de F6) | Interacción permitida de P2 |
|---|---|---|---|
| 1 | `model/`, `docs/arquitectura/`, `docs/diagramas/` | CUC, Deployment, patrones, QAW, trade-offs, VPP, exportaciones y secciones 1–4 | Consultar diagramas y QAW; entregar evidencia técnica propia; no editar modelos ni informe maestro |
| 2 | `src/simulador-ami/`, `src/analitica-comun/`, `scripts/datos/` | Simulador, R12, histórico, núcleo R7 y exactitud energética | Implementar y probar sus tres rutas |
| 3 | `src/monolito-base/`, `dashboard/` | Ingesta síncrona, persistencia, estado de red, integración secuencial R7, dashboard con interfaz estable | Acordar contrato receptor, proporcionar biblioteca y datos; P3 cambia y ejecuta su código |
| 4 | `src/arquitectura-distribuida/`, `infra/`, `tests/performance/` | Broker, colas, workers, entrega confiable, notificaciones, integración distribuida R7, contenedores, despliegue y pruebas comparativas | Aportar generador, perfiles, manifiestos, oráculos y datos; P4 implementa y dirige pruebas comparativas |

Los cuatro participan en ejecución y análisis de experimentos. P2 puede ejecutar su simulador y validar resultados, colaborar en sesiones coordinadas y aportar observaciones; no diseña ni implementa por cuenta propia el harness comparativo, dashboards, gráficos/informe global o infraestructura. Las pruebas locales de concurrencia/capacidad del generador y de exactitud R7 sí son propias; no equivalen a benchmarks de ambas arquitecturas.

## Entregas y aceptación de interfaz
| Entrega P2 | Destinatario | Evidencia P2 | Acción externa (no tarea de implementación P2) |
|---|---|---|---|
| Contrato lógico R12, fixture, escenarios y adaptador emisor Ice | P3/P4; P1 verifica coherencia | pruebas contra stub, configuración de destino, logs de emisión | P3/P4 aprueban Slice/endpoints y desarrollan receptores |
| JAR R7 y contrato Java, política y fixtures | P3/P4 | build reproducible, versión, pruebas matemáticas, ejemplo de invocación local | P3 integra ejecución secuencial; P4 integra partición, workers y reducción |
| Dataset histórico normalizado/versionado y manifiesto | P3/P4 | mapeo, calidad, cobertura, digest y lotes preparados | responsables de cada arquitectura conectan su persistencia y verifican consulta sobre la versión lógica entregada |
| Agenda reproducible, métricas del emisor, oráculos y comparador | P4 | semilla, digest, IDs, logs y resultados esperados | P4 crea harness, coordina mediciones y consolida resultados comparativos con el equipo |
| Evidencia y decisiones de los módulos propios | P1 y equipo | README propios, pruebas reales, limitaciones, registro IAG | P1 consolida secciones 1–4; equipo acuerda consolidación de sección experimental |

## Gate local vs. coordinado
- Cierre local: código propio, pruebas propias, documentación y artefactos listos; registrar limitaciones. Un stub no acredita integración real.
- Gate externo: recepción real, integración anual dual, equivalencia con resultados reales y experimentación comparativa dependen de P3/P4 y del dataset. P2 aporta/verifica evidencia, no asume propiedad de esos entregables. Si faltan, reportar `local listo / integración pendiente` sin declarar el requisito global satisfecho.
- T00 es primera tarea y solo crea las tres rutas técnicas propias. No se crean placeholders ajenos ni se inicializa el build global.


## Mapeo F7
P2: núcleo C8 (`ICalculoBalanceEnergetico` como capacidad lógica), emisión de medidores/terminales y datos. C1/C2/C3/C4/C6/C9 y C15 productivo no se implementan por P2. P3/P4 definen los receptores equivalentes a `IRecepcionDatagramas`/`IIngresoReportesCampo` y acceso a histórico/topología; P1 confirma gateway y deployment. Si una responsabilidad productiva no está asignada explícitamente, elevarla al equipo, no asumirla.
