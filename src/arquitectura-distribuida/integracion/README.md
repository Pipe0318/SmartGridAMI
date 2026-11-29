# Entrega a P2/P3

Proxy Ice local: `P4Ingestion:tcp -h 127.0.0.1 -p 10010`. Compilar bindings desde `src/main/slice/DistributedV1.ice`; namespace aislado `ami.p4v1`. Es una propuesta P4, **no** compatible por nombre de tipo con `ami.p2contractproposalv1`; acordar Slice único antes de conectar el emisor. Payload de telemetría conserva siete campos y metadatos separados. Códigos candidatos en mayúsculas y sourceKind `SMART_METER`, `MACRO_METER`, `FIELD_TERMINAL`.

`Accepted/Persisted` confirma commit de cola; `Duplicate/Persisted` confirma mismo contenido ya registrado, aunque el job pueda estar pendiente o fallido. `Conflict/None` indica ID reutilizado con otro contenido; `Rejected/None` indica validación/inventario; `RetryableFailure/None` indica capacidad o dependencia temporal. Reintentar con los mismos ID y contenido. Confirmar procesamiento en `GET /api/v1/messages/{messageId}`: `COMPLETED` y `completedAt`. No contar un ACK de cola como throughput procesado.

## Notificaciones

API de lectura: `GET /api/v1/events?after=0` (máximo 100 filas), `GET /api/v1/stream?after=0` (SSE, evento `grid-event`, ID=cursor), `GET /api/v1/runs/{runId}` (solo analítica), `GET /api/v1/health` (DB y esquema). El cursor se persiste en PostgreSQL, respeta orden de commits y permite replay desde `Last-Event-ID`. No hay poda automática. Entrega al cliente al menos una vez; deduplicar por `messageId`. La notificación anual contiene una referencia al job completado; consultar su resultado en `/messages/{messageId}` para no retransmitir el balance completo en el feed.

`dashboard-events.mjs` es el adaptador entregado para que P3 incorpore el evento a su modelo de presentación; **no está conectado** a `FixtureProvider.snapshot()` ni modifica archivos de P3. `onEvent` debe aplicar el evento síncronamente, sin lanzar excepciones, y ser idempotente. El snapshot de la red, roles de operador y autorización siguen pendientes de P3/P1; esta API no los sustituye. El feed no es un snapshot inicial: eventos normales se persisten sin notificación, y no se reconstruye todo el mapa a partir de él.

La API abre por defecto solo localhost; CORS permite únicamente `http://127.0.0.1:5173` (configurable). No exponer fuera del entorno local sin integrar los controles de acceso del equipo. El registro de estado guarda último código por fecha y desempata por ID; no implementa cierre de alarmas ni garantiza equivalencia del desempate con la política de severidad demo de P3.

## Analítica anual

`scheduleAnnual` recibe objeto JSON con `runId`, `year`, `dataVersion`, `topologyVersion`, `policyVersion` y `normalizationVersion`. Reserva atómicamente un job por circuito para los doce meses; circuito-año es la unidad distribuida para conservar las rachas. No admite planes vacíos/duplicados. `/runs/{runId}` solo declara `COMPLETED` cuando completó cada partición esperada y entrega sus IDs/estados por circuito para consultar `/messages/{messageId}`; cada resultado conserva doce meses de balances/clasificaciones y las versiones de entrada. Un fallo parcial deja el run en `FAILED`, nunca en completo.

Compilar perfil `r7` con el JAR P2 proveniente de `3f6df11` o sucesor compatible. Implementar `HistoricalSource` una vez exista esquema real: consulta de topología temporal, inventario completo de circuitos y lecturas por dispositivo-mes; normalizar llamando a `R7ProcessingContext.normalize`, con observaciones de frontera. El contexto contiene solo el circuito solicitado, el año completo, las versiones y zona acordadas. Ningún consumidor inventa datos faltantes. Proveedor thread-safe y versionado/inmutable durante la corrida; incluir mismo commit de biblioteca y digest de datos que P3.

Activar con `AMI_ANNUAL_ENGINE=edu.icesi.smartgrid.ami.distributed.r7.SharedR7Engine` y `AMI_HISTORICAL_SOURCE=<clase-proveedora>`, con el JAR proveedor en el classpath de broker y workers. Sin proveedor, no configurar esas variables: la ingesta anual responde `Unavailable` y el worker anual se niega a iniciar. No hay resultados anuales ficticios. Una biblioteca y un proveedor por proceso; el núcleo R7 nunca se vuelve un servicio central.
