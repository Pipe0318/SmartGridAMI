# Especificación funcional — Persona 2

## Alcance y actores
El operador de pruebas configura el generador y selecciona el destino. Los Smart Meters, Macromedidores de Transformador y Terminales Portátiles de Campo son dispositivos simulados. Los consumidores son la implementación monolítica y la arquitectura distribuida. El responsable de datos prepara el repositorio histórico; cada arquitectura ejecuta su propio análisis.

No incluye implementar ingesta productiva, dashboard COD, broker, almacenamiento de producción ni orquestador de analítica distribuida de los compañeros. Sí incluye acordar sus interfaces y probar la integración desde el lado emisor/biblioteca/datos. F5 prohíbe crear o modificar cualquier módulo ajeno, incluso su estructura.

## Contexto de escala y topología (F9, enunciado original)
El COD contextualiza cerca de 800.000 Smart Meters, crecimiento proyectado a 2.000.000, cerca de 120 circuitos y miles de transformadores. La transmisión periódica indicada es cada 30 o 60 segundos; también se reportan 15–25 millones de datagramas por día. Estas cifras describen el sistema objetivo y no son el tamaño obligatorio ni el resultado de capacidad del prototipo. La incompatibilidad aritmética aparente se analiza en 03/10 y no recibe explicación inventada.

La figura 1 muestra una subestación/alimentador 34.5/13.2 kV → circuitos MT-01 norte y MT-02 sur a 13.2 kV → transformadores T-101/T-102 y T-201/T-202, cada uno con macromedidor M1–M4 → SM-01…SM-08. Sus etiquetas ilustran perfiles residencial, comercial e industrial; no fijan la distribución de usuarios, curvas de carga o consumo del sistema real. Los nombres y cantidades de la figura son ilustrativos.

## Requisitos trazables

| ID | Especificación | Origen | Aceptación principal |
|---|---|---|---|
| P2-SIM-01 | Simular concurrentemente los tres tipos de dispositivo | F1 §2.4.3 | AT-01 |
| P2-SIM-02 | Emitir R12 con los siete campos requeridos | F1 §2.4.3 | AT-02 |
| P2-SIM-03 | Provocar caída de tensión, sobrecarga, Last Gasp y fraude/tamper | F1 §2.4.3 | AT-03 |
| P2-SIM-04 | Seleccionar destino monolito o distribuido | F1 §2.4.3 | AT-04 |
| P2-SIM-05 | Configurar población, intensidad, intervalo periódico, semilla, duración, ráfagas y cierre; escenarios source-aligned incluyen 30/60 s | F9 p. 1; reproducibilidad F1 §2.4.6 | AT-05–07 |
| P2-SIM-06 | Permitir tipos de perfil residencial, comercial e industrial sin fijar curvas o proporciones no provistas | F9 p. 2, figura 1 | AT-05 |
| P2-DAT-01 | Inspeccionar dataset docente de un año y topología CSV | F1 §2.4.4 | AT-08 |
| P2-DAT-02 | Cargar o habilitar consulta del mismo dataset lógico para ambas arquitecturas | F1 §2.4.4 | AT-09–10 |
| P2-DAT-03 | Registrar calidad, rechazos, cobertura y versiones; repetir carga sin duplicados | Propuesta | AT-10–11 |
| P2-ANA-01 | Obtener energía mensual por medidor y macromedidor con semántica de fuente validada | Derivado de R7 | AT-12–13 |
| P2-ANA-02 | Calcular diferencia energética y porcentaje mensual por transformador | F1 §2.4.4 | AT-14–15 |
| P2-ANA-03 | Calcular balance mensual por circuito | F1 §2.4.4; agregación propuesta | AT-16 |
| P2-ANA-04 | Identificar automáticamente transformadores y circuitos críticos | F1 §2.4.4 | AT-17 |
| P2-ANA-05 | Compartir cálculo independiente de la ejecución | F2 | AT-18 |
| P2-VAL-01 | Validar con fixtures y datos conocidos; reconciliar resultados entre consumidores | F2 y F1 §2.4.6 | AT-19–20 |
| P2-VAL-02 | Entregar escenarios, manifiestos, métricas del emisor y oráculos para que P4 compare carga y analítica | F1 §2.4.6 | AT-21–22 |

## Trazabilidad directa con el enunciado original (F9)
| Requisito | Evidencia original | Aporte Persona 2 | Frontera |
|---|---|---|---|
| R1 | p. 2: eventos eléctricos de medidores/transformadores y reportes de cuadrilla previamente parametrizados | Simular envío de eventos y reportes R1 separados; mantener candidatos de catálogo | Categoría/prioridad operativa y UI real son C3/C15 o responsabilidad asignada; los códigos exactos no se dan |
| R7 | p. 3: balance y porcentaje mensual de todos los transformadores/circuitos usando datagramas históricos | Núcleo común R7, energía normalizada, balances y oráculos | Acceso histórico/topología C4/C6 y ejecución secuencial/distribuida son de P3/P4 |
| R12 | p. 3: siete elementos de extracción enumerados literalmente | Contrato emisor/fixture separado de metadatos de correlación | F9 no establece tipos de red, unidades completas, catálogo ni zona |
| R11 | p. 3: actualización analítica ante crecimiento de datos/fuentes, disponibilidad y fidelidad operativa | Reproducibilidad, versiones, registros de cobertura/calidad y perfiles configurables | No prueba disponibilidad ni capacidad del backend; incluye sensores de subestación no asignados expresamente a P2 |
| R13 | p. 3: escalabilidad horizontal del procesamiento continuo | Perfiles de carga configurables y oráculos de exactitud para colaboración | Arquitectura, ejecución horizontal y pruebas comparativas pertenecen a P4; P2 no implementa ese backend/harness |

R11/R13 describen requisitos del sistema completo. La escala conceptual no cambia automáticamente la escala de un experimento ni acredita AT-21/22.

## Escenarios de aceptación (Given / When / Then)

### S1 — Telemetría simultánea
Dada una topología válida con los tres tipos de dispositivo y una configuración reproducible, cuando el simulador inicia, entonces genera mensajes concurrentemente con identificadores válidos; medidores emiten payload R12 y terminales emiten reportes de campo diferenciados; el receptor de prueba observa múltiples envíos en vuelo y la ejecución se detiene según duración/cantidad configurada sin fugas de recursos.

### S2 — Alarma crítica
Dada una configuración con un escenario Last Gasp (o cada una de las otras tres alarmas), cuando llega el punto de disparo, entonces el simulador emite el código acordado y registra el intento y resultado; no simula entrega garantizada si solo recibió un ACK de transporte. Si la entrega definitiva no es observable, se informa como tal.

### S3 — Preparar histórico
Dado el dataset docente y su diccionario, cuando se perfila y carga, entonces se preserva su contenido lógico, se validan las relaciones circuito–transformador–medidor y se reportan conteos, cobertura, unidades y rechazos. Ambas arquitecturas disponen de la misma versión y política de inclusión.

### S4 — Calcular R7
Dado un transformador con 1000 kWh de energía macro y 800 kWh de consumo agregado en un mes válido, cuando se calcula su balance, entonces la pérdida es 200 kWh y el porcentaje 20%. Si el denominador es cero o la cobertura insuficiente, el resultado se marca no evaluable según la política, sin producir infinitos ni falsos críticos.

### S5 — Equivalencia de arquitecturas (gate externo coordinado, no implementación P2)
Dado el mismo histórico y configuración R7, cuando el monolito ejecuta secuencialmente y el distribuido ejecuta según sus patrones, entonces sus resultados finales ordenados por entidad/mes coinciden dentro de la tolerancia acordada y sus responsables reportan el tiempo y recursos del cálculo; P4 dirige la comparación y P2 valida la exactitud.

## Requisitos de calidad
- Determinismo del contenido lógico bajo igual configuración, no de la latencia ni del orden de llegada de hilos.
- Memoria acotada y registro de fallos, sin umbrales de throughput inventados: los objetivos numéricos se obtienen de QAW aprobados y se prueban con el hardware real.
- Independencia de transporte, base de datos y orquestación en el núcleo analítico.
- Validación estricta de entradas y resultados; errores explícitos y sin omisión silenciosa.

## No objetivos
No demostrar todavía hurto físico real, definir códigos oficiales ausentes, generar el año docente ficticiamente ni afirmar superioridad del distribuido sin resultados experimentales. No convertir el simulador en un sustituto del broker o la ingesta productiva.

## Restricción tecnológica (F3)
P2-TECH-01: implementar simulador y núcleo R7 en Java; integrar las comunicaciones Ice según los contratos Slice y deployment acordados. Aceptación: AT-23–25. La biblioteca R7 no importa Ice. Java 21, Maven e Ice 3.7.11 ya están fijados localmente en T00; T01 verifica inventario y T02 acuerda modo de invocación. Ver `12-java-ice.md`.

## Requisito previo de inicialización (F4)
P2-BOOT-01: crear exclusivamente la estructura local de `src/simulador-ami/`, `src/analitica-comun/` y `scripts/datos/`, con builds Java propios y preparación Ice en el simulador. No crear directorios ni archivos ajenos, contratos comunes o manifests raíz. Antes de iniciar el desarrollo funcional se debe comprobar el build inicial y las pruebas smoke de los módulos propios. Aceptación: AT-26–28; tarea T00; detalle en `13-bootstrap.md`.

## No objetivos adicionales F6
No implementar CUC, Deployment, drivers/QAW, documentación global, receptores, persistencia operativa, dashboard, notificaciones, colas/broker/workers, contenedores ni harness comparativo. P2 puede realizar tests de su emisor y biblioteca, validar salidas exportadas y participar en experimentos dirigidos por P4. Ver 14.


## Refinamiento F7 (Dorfman corregido)
- P2-SIM: R12 literal requiere timestamp `YYYY-MM-DD HH24:MI:SS` (Java `uuuu-MM-dd HH:mm:ss` estricto); el dominio puede usar Instant, pero el contrato lógico externo conserva la forma literal. Zona pendiente. No confundir con ISO 8601 del registro experimental.
- R1: medidores/macromedidores generan también sobretensión; los terminales generan reportes de eventos parametrizados (fusible primario fundido, aceite dieléctrico degradado, acometida adulterada y transformador sobrecargado, ejemplos de F7). P2 no clasifica ni prioriza operativamente eventos (C3), ni implementa C15.
- R7: C8 es responsable funcional; P2 implementa exclusivamente su núcleo común. C4/C6 aportan histórico/topología y C9 consulta resultados en las arquitecturas externas. Ver 15 para interfaces y QAW.
