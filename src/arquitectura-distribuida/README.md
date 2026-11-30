# Arquitectura distribuida refinada

Un solo jar; el primer argumento dice qué nodo del diagrama de despliegue se arranca.

| Nodo del diagrama | Rol | Paquete | Componentes y patrones |
|---|---|---|---|
| Gateway de comunicación AMI | `gateway` | `gateway` | Servicio Gateway AMI (Proxy, detección de réplicas caídas, reintentos) |
| Clúster de ingesta (×2) | `worker-ami` | `ingesta` | C1, C2, C3, cola de tareas (Producer-Consumer), gestor de hilos (Thread Pool) |
| Clúster de almacenamiento | `almacenamiento` | `almacenamiento` | C4 (commit por lotes), publicador confiable (Transactional Outbox) |
| Servidor de mensajería | RabbitMQ | `mensajeria` | exchange `ami.estado`, cola `cod.actualizaciones`, `cod.actualizaciones.dlq` |
| Servidor de aplicaciones COD | `cod` | `cod` | C5, C6, C7 (Observer), C10, C11, consumidor confiable (Inbox) |
| Clúster analítico | `analitica`, `worker-analitico` | `analitica` | C8 (Master-Worker), C9 |
| Servidor de APIs externas | `api-externa` | `apiexterna` | C12, C13 |
| Estación operador COD | estático | `resources/web/cod` | C14 con MVC (`modelo.js`, `vista.js`, `controlador.js`) |
| Terminal de cuadrilla | estático | `resources/web/campo` | C15 |

## Interfaces y transporte

Las interfaces tienen el mismo nombre que en el diagrama.

| Interfaz | Provee → consume | Transporte | Dónde |
|---|---|---|---|
| IRecepcionDatagramas | C1 → Gateway | Ice / TCP | `SmartGrid.ice` |
| IIngresoReportesCampo | C1 → C15 | HTTPS / REST | `NodoWorkerAmi` (`/api/campo/reportes`) |
| IExtraccionAMI, IClasificacionEventos | C2, C3 → C1 | en proceso | `ingesta` |
| IAlmacenamientoTelemetria | C4 → C1, C2 | Ice / TCP | `SmartGrid.ice` |
| IAlmacenamientoEventos | C4 → C3 | Ice / TCP | `SmartGrid.ice` |
| IConsultaEstadoEventos | C3 → C7 | Ice / TCP | `SmartGrid.ice` |
| IEventosEstadoPersistido | C4 → C7 | AMQP 0-9-1 | `mensajeria`, `InterfacesCod` |
| IConsultaUltimoEstado | C4 → C6, C7 | Ice / TCP | `SmartGrid.ice` |
| IConsultaHistorica | C4 → C8, C13 | Ice / TCP | `SmartGrid.ice` |
| IConsultaDatosConsumo | C4 → C13 | Ice / TCP | `SmartGrid.ice` |
| IConsultaTopologia | C6 → C5, C7 (en proceso), C8, C9 (HTTPS) | HTTPS / REST | `/api/interno/topologia` |
| IValidacionSesion | C11 → C5, C10 (en proceso), C12 (HTTPS) | HTTPS / REST | `/api/auth/yo` |
| ICalculoBalanceEnergetico | C8 → C9 | en proceso | `analitica` |
| IConsultaResultadosBalance | C9 → C14 | HTTPS / REST | `/api/analitica/balances` |
| IMapaEstadoRed, IVisualizacionZonasOperador | C7 → C14 | HTTPS / REST | `/api/cod/mapa`, `/api/cod/transformadores/{id}` |
| IActualizacionesMapa | C7 → C14 | WSS | `/ws` |
| IAPIHistorialConsumo, IAPIIndicadoresServicio | C12 → cliente externo | HTTPS / REST | `/api/externa/v1/*` |

`ICoordinadorAnalitico` es interna del clúster analítico (los workers le piden particiones a C8).

## Garantías de entrega

1. El acuse de un datagrama sale después del `COMMIT` en C4. Si C4 no responde, el worker retiene el lote y reintenta hasta 20 s (`AMI_C4_ESPERA_MS`); mientras tanto la cola se llena y frena a quien envía. Si aun así falla, quien envió reintenta.
2. `ts.mensajes` hace idempotente la escritura: un reintento responde `DUPLICADO` y no duplica.
3. La notificación se escribe en `ev.outbox` en la misma transacción que la lectura.
4. El publicador solo marca el evento cuando RabbitMQ lo confirma.
5. El consumidor registra el id en `rel.cod_inbox` en la misma transacción que actualiza el estado y después hace ACK. Tras 5 intentos fallidos el mensaje va a la DLQ.

La garantía es **al menos una vez**, no exactamente una vez.

## Limitaciones conocidas

- C4 y la base primaria son un solo punto de falla. Hay réplica en streaming, pero la promoción es manual.
- El gateway es una sola instancia.
- C1 verifica la firma del token de la cuadrilla, pero no consulta si la sesión fue cerrada.
