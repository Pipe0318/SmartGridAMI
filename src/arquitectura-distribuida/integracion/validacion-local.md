# Estado real de la entrega

Fecha: 2026-11-29. Alcance: Persona 4, tres carpetas propias; fuentes P2 tomadas de un SHA fijo sin modificar sus archivos.

## Evidencia ya obtenida

- Fuente `MonthlyCsvHistoricalSource` integrada con lector CSV y normalización P2, manifiestos/digests, lectura circuito-mes y controles de calidad.
- Antes de incorporar RabbitMQ: 41 comprobaciones PostgreSQL/Ice aprobadas, incluidos duplicados, contrapresión, leases, caída tras reclamo, fencing, reintentos, API/SSE y R7 sintético en procesos independientes.
- Antes de incorporar RabbitMQ: Compose completo aprobado con dos workers por cola y exportación de 48 filas R7 coincidentes con un oráculo sintético independiente. Recursos temporales retirados.
- Tras recibir PDF y deployment: se añadieron RabbitMQ, outbox/inbox, ACK manual, publisher confirms, retry/DLQ, coordinador Ice, pool/cola acotados, WebSocket con snapshot/replay y gateway HTTPS/WSS. El build Maven del código actualizado finalizó `BUILD SUCCESS`.

## Validación pendiente de la revisión RabbitMQ

La última ejecución se detuvo porque RabbitMQ no quedó listo. No se declara validado el recorrido nuevo de mensajería/WSS. Se limita Erlang a dos schedulers para el siguiente arranque; ese ajuste aún necesita ejecución. Reproducir con `infra/scripts/validate-local.ps1` y después `validate-deployment.ps1`. El segundo script mantiene las comprobaciones previas de despliegue/exportación; la conexión WSS/TLS requiere una comprobación adicional con la CA local del gateway.

Los 41 checks y las 48 filas anteriores corresponden a la revisión previa de notificaciones SQL/SSE, no prueban automáticamente RabbitMQ ni WSS. No se ejecutó el histórico docente de 45 GB, una comparación de carga con el monolito ni QAW a escala de ciudad.

## Trazabilidad a los archivos recibidos

El PDF, páginas 13-14, establece C4 -> eventos persistidos -> C7 -> C14 y consulta inicial/resincronización. La imagen concreta exchange `ami.estado`, cola `cod.actualizaciones`, DLQ, AMQP 0-9-1, outbox/inbox y HTTPS/WSS. Se conserva SSE como interfaz de diagnóstico y compatibilidad; el contrato de entrega del diagrama es `dashboard-websocket.mjs`.

El QAW del PDF exige medir 99 % en <=10 s, detección <=15 s/recuperación <=60 s y 95 % de balances mensuales en <30 s. Son objetivos, no resultados obtenidos. Lease predeterminado ajustado a 10 s; no equivale a acreditar esos objetivos bajo carga.

## Dependencias que siguen abiertas

P2: publicación del histórico preparado y contrato de emisor acordado. P3: conexión del cliente C14 al adaptador WSS y baseline ejecutable/instrumentado para comparar. Las fórmulas, CSV bruto y UI ajenos no se sustituyen por implementaciones ficticias. Esta entrega contiene código y herramientas de P4, con los pendientes de ejecución descritos arriba.
