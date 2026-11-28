# Decisiones abiertas, trazabilidad y evidencias

## Insumos que debe aportar el equipo

| ID | Insumo / decisión | Impacto | Prioridad |
|---|---|---|---|
| B01 | Acuerdo de estructura exclusivamente propia, JDK/Ice, toolchain Slice, build y ramas; no existe repo implementado (F4) | Resuelto en T00; decisiones, rama conservada y comandos registrados en `13-bootstrap.md` | Cerrado para T00 |
| B02 | Enunciado Parcial 2 / catálogo original R7 y R12, códigos/unidades y reglas de terminales | Esquema, eventos, semántica R7 | Bloqueante para contrato final |
| B03 | Deployment corregido/refinado y contratos de ingesta monolito/distribuido (Slice, proxies, modos Ice, transporte, puertos, formato, ACK) | Adaptadores y medición de entrega | Bloqueante para integración real |
| B04 | Inventario/muestra representativa del histórico y topología CSV, diccionario, cadencia, año/zona, acumulado vs intervalo y resets | Parser, normalización, exactitud y carga real | Bloqueante para histórico definitivo |
| B05 | Umbral de pérdidas, persistencia temporal, política de faltantes, precisión, definición de circuito y posible macro de cabecera | Clasificación y calidad R7 | Bloqueante para política final |
| B06 | Motores/esquemas y credenciales mediante canal autorizado, ubicación del dataset, reglas de acceso | Carga y consulta de ambas arquitecturas | Bloqueante para carga real |
| B07 | Patrones de procesamiento analítico acordados, interfaz de invocación y particionado | Ejecución dual y evidencia de fidelidad | Bloqueante para integración analítica |
| B08 | Drivers/QAW priorizados, límites de hardware/red y protocolo de pruebas del equipo | Niveles y objetivos de carga, mediciones comparables | Bloqueante para benchmark definitivo |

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
No se inspeccionó el código del repositorio, ni se recibieron el Parcial 2 completo, el deployment ni el dataset docente en esta solicitud. No se han ejecutado pruebas de software o experimentos. El paquete solo define especificación, ejemplos, criterios y plan. Actualizar este registro al recibir los documentos y cerrar cada bloqueo con enlace o ruta verificable.

## Trazabilidad F3
Java/Ice → P2-TECH-01 → T01–02, T12–13, T20–22 → AT-23–25; evidencia: build reproducible, contrato Slice acordado, prueba Ice real y dependencia Java compartida.

## Trazabilidad F4
Creación inicial → P2-BOOT-01 → T00 → AT-26–28. Evidencia esperada: árbol propio versionable, manifests locales, versiones, smoke tests y evidencia de cero cambios ajenos. Maven es una propuesta de arranque, no una elección del usuario ni exigencia docente. La versión 0.5.0 actualiza solo la documentación; no crea el repositorio de código ni ejecuta su compilación.

## Trazabilidad F6
F6 → 14 (matriz vinculante) → T00–26 → control de rutas en cada sesión y AT-26–28. P1 entrega QAW/deployment (B03/B08 según corresponda); P3/P4 acuerdan receptores y almacenamiento (B03/B06/B07); P4 dirige protocolo comparativo (B08). Las decisiones compartidas se solicitan a sus responsables; no se modifican sus archivos. No se recibió aún el Parcial 2, contratos ni dataset.
