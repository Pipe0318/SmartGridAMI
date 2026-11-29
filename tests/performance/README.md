# Validación experimental — Persona 4

Estado actualizado 2026-11-29: **harness, recolector distribuido, sampler Docker, exportador y comparador R7 implementados; ejecución comparativa aplazada**. Nueve verificaciones offline pasaron, sin carga real. No hay resultados experimentales. P4 implementa y dirige; los cuatro participan en ejecución y análisis. Este protocolo recoge `docs/specs/persona-2/09-testing.md` y separa ACK de cola, procesamiento final y notificación. Comandos, contrato de logs y límites en [HERRAMIENTAS.md](HERRAMIENTAS.md).

## Gates antes de ejecutar las comparativas

1. P1 entrega deployment, patrones y QAW aprobados. Las cifras 800000/2000000 medidores y 15–25 millones diarios no son carga ya conciliada: resolver su discrepancia con cadencia 30/60 segundos antes de traducirlas a tasas.
2. P2 entrega simulador Ice funcional con replay de agenda, semilla, IDs y digest, métricas del emisor y capacidad contra stub; P2/P3/P4 acuerdan Slice/códigos/ACK.
3. P3 ofrece ingesta Ice, verificación de procesamiento definitivo, logs instrumentados y ejecución R7 secuencial; su monolito conserva un proceso, sin broker ni workers.
4. P2 entrega histórico/topología versionados, diccionario, política aprobada, JAR común y oráculos. P3/P4 consultan el mismo dataset lógico y publican salidas comparables.
5. P4 valida primero integración y confiabilidad: duplicados idénticos, ID conflictivo, saturación, timeout ambiguo, reinicio del broker, caída del worker, expiración/fencing, fallo de DB, reintentos y DEAD, replay SSE y plan anual incompleto.

No usar un monolito simulado ni fixtures como sustituto del año docente. Los escenarios sintéticos se etiquetan por separado. La compilación del backend no supera estos gates.

## Escenarios y ejecución coordinada

| Escenario | Comparación | Observación necesaria |
|---|---|---|
| Piloto funcional | Misma agenda pequeña contra cada receptor por separado | Reconciliar IDs y resultados antes de medir |
| Sostenida | Mismos niveles configurables, duración y agenda | Throughput procesado, p50/p95/p99 y recursos |
| Ráfaga | Misma agenda y ráfaga | Rechazos, pendientes, profundidad de cola y drenaje |
| Eventos críticos/campo | Mismos eventos y correlaciones | Latencia hasta notificación visible/aplicada por dashboard |
| Caída worker | Distribuido, agenda equivalente antes/después | Tiempo de detección/recuperación, IDs confirmados recuperados, duplicados |
| Analítica anual | Mismo año y alcance con mismo JAR/política | Exactitud primero, tiempo total, recursos y speedup |
| R7 más telemetría | Misma oferta durante cálculo | Impacto en ingesta y notificaciones |

Empezar con escala pequeña acordada según recursos. Fijar niveles, presupuesto total CPU/RAM, topología, warm-up, cache y corte de drenaje antes del piloto. Registrar recursos de DB, broker, API y todos los workers; no comparar un único proceso con recursos adicionales sin declararlo. Alternar orden A/B y B/A, al menos tres repeticiones por nivel. Ejecutar un destino por corrida y reproducir la misma agenda; distinguir `runId` físico de digest lógico para no introducir conflictos entre repeticiones. No borrar estado de otros integrantes para preparar el entorno.

Registrar inicio/fin de oferta y procesamiento, incertidumbre de relojes entre nodos, ventana de drenaje y timeout del corte. Relojes monotónicos de procesos distintos no son comparables. Si no hay sincronización válida, medir latencias en el mismo cliente mediante confirmación/correlación y declarar coste de polling; la resta `completedAt-acceptedAt` de DB mide cola/procesamiento, no extremo a extremo.

## Métricas y conciliación

N = IDs lógicos ofrecidos, P = IDs únicos procesados al corte, R = rechazados definitivamente sin éxito posterior, M = sin resultado final conocido. Exigir categorías disjuntas y `N=P+R+M`. Reportar planificados/no ofrecidos e intentos aparte. Para N>0: éxito `100P/N`, rechazo `100R/N`, sin resultado `100M/N`; para N=0 son no evaluables. M no prueba pérdida física: puede incluir pendientes. `Duplicate` no suma un procesamiento. `Accepted/Persisted` del broker P4 no pertenece todavía a P.

Throughput = procesados únicos / duración de la ventana declarada. Presentar por separado ventana de oferta y total con drenaje. Latencias p50/p95/p99 incluyen tamaño de muestra y convención de percentil; faltantes/timeouts se reportan aparte, sin borrarlos de las tasas. Medir notificación en el cliente que aplica el evento, no solamente en la inserción de `p4_notifications`.

En R7, comparar todas las claves entidad/mes, población, energías, nulos, calidad/flags y clasificación usando mismo JAR/política. No promediar porcentajes ni convertir faltantes a cero. Falta o duplicación de partición invalida la consolidación. Tiempo anual: desde inicio de consulta hasta todos los resultados disponibles, incluyendo I/O y coordinación; medir carga previa por separado de forma idéntica. `speedup = T_monolito/T_distribuido` solo para resultados correctos y tiempos positivos. Informar dispersión, tiempo CPU y pico RAM agregado simultáneo; no sumar picos ocurridos a distintas horas.

## Evidencias y reparto de la sesión

P1 revisa QAW y condiciones; P2 controla agenda, datos, capacidad del emisor y oráculos; P3 verifica baseline y dashboard; P4 coordina, instrumenta y conserva resultados. Los cuatro analizan errores y trade-offs. Conservar por corrida manifiesto (`manifest.example.json`), agenda/digest, versiones/commits, eventos por ID con timestamps y etapas, métricas crudas de recursos, salidas R7 canónicas y resumen. Revisar el manifiesto de ejemplo: sus valores null indican datos obligatorios aún no disponibles, no defaults ejecutables.

El harness valida configuración y digest, ofrece una ejecución por destino y conserva evidencia sin modificar módulos ajenos. Requiere comandos reales de emisor/recolector; el ejemplo es deliberadamente incompleto y no inicia una carga ficticia. Los gates arquitectónicos/experimentales siguen siendo una revisión coordinada del equipo, no un estado aprobado automáticamente por compilar. Conservar resultados reales fuera de Git hasta revisar tamaño y contenido; no publicar secretos ni datos docentes.
