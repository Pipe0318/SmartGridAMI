# Propuesta técnica de contratos R12 y R1 para revisión del equipo

**ID:** P2-CONTRACT-01 · **Versión:** 0.1 · **Estado:** propuesta no aprobada · **Fecha:** 2026-11-28
**Destinatarios:** Personas 1, 3 y 4.
**Alcance:** propuesta del lado emisor para revisar nombres Slice, tipos, validaciones y semántica de respuestas. No implementa receptores ni fija el Deployment.

## 1. Decisiones respaldadas por el enunciado y F7

| Elemento | Evidencia respaldada | Límite de lo confirmado |
|---|---|---|
| Middleware | Java y ZeroC Ice, decisión F3 | Ice 3.7.11 es la versión local fijada; no determina transporte ni modo de invocación |
| R12 | Siete campos: `meter_id`, `transformer_id`, `timestamp`, `voltage_rms`, `active_power`, `cumulative_kwh`, `event_code`/bandera | F7 no determina tipos Slice, unidades completas ni catálogo de códigos |
| Fecha R12 | Forma literal `YYYY-MM-DD HH24:MI:SS`; patrón Java `uuuu-MM-dd HH:mm:ss` | No incluye offset ni zona horaria |
| Eventos | F1/F7 requieren escenarios críticos de caída de tensión, sobrecarga, Last Gasp y tamper; F7/R1 añade sobretensión y reporta corte/interrupción | Los nombres exactos de código, umbrales y reglas de transición no son oficiales |
| Reportes R1 | Canal funcional separado para terminales; F7 da ejemplos de fusible primario fundido, aceite dieléctrico degradado, acometida adulterada y transformador sobrecargado | F7 no fija esquema, identidad, catálogo de códigos ni mecanismo de autorización |
| Interfaces funcionales | F7 nombra `IRecepcionDatagramas` e `IIngresoReportesCampo` como capacidades distintas de C1 | Esos nombres no fijan interfaz Slice, operación, proxy, dirección ni uso del modo Ice `datagram` |

## 2. Propuesta Slice v0.1

La fuente validada se conserva en [`src/simulador-ami/src/test/slice/proposal/R12FieldReportsV1.ice`](../../../../src/simulador-ami/src/test/slice/proposal/R12FieldReportsV1.ice). Está bajo `src/test`, fuera de las fuentes y dependencias productivas; no se agrega al generador de producción ni al POM. El namespace `p2contractproposalv1` identifica esta propuesta y no es el nombre acordado del contrato común.

```slice
module ami {
    module p2contractproposalv1 {
        enum TelemetryEventCode {
            Normal, VoltageDrop, Overload, LastGasp, Tamper,
            Overvoltage, PowerOutage
        };
        enum SourceKind { SmartMeter, MacroMeter, FieldTerminal };
        enum FieldReportKind {
            PrimaryFuseBlown, DielectricOilDegradation,
            ServiceConnectionTampering, TransformerOverloaded
        };
        enum AffectedAssetKind {
            PrimaryFuse, Transformer, ServiceConnection, CircuitElement
        };
        enum ReceiptStatus { Accepted, Duplicate, Rejected, RetryableFailure };
        enum AcknowledgementLevel { None, Received, Validated, Enqueued, Persisted };

        struct R12Telemetry {
            string meterId;
            string transformerId;
            string timestamp;
            double voltageRms;
            double activePower;
            double cumulativeKwh;
            TelemetryEventCode eventCode;
        };
        struct MessageMetadata {
            string messageId;
            string runId;
            SourceKind sourceKind;
            long sequenceNumber;
        };
        struct TelemetryEnvelope {
            R12Telemetry payload;
            MessageMetadata metadata;
        };
        struct FieldReport {
            string terminalId;
            AffectedAssetKind affectedAssetKind;
            string affectedAssetId;
            string reportedAt;
            FieldReportKind reportKind;
        };
        struct FieldReportEnvelope {
            FieldReport payload;
            MessageMetadata metadata;
        };
        struct IngestionReceipt {
            string messageId;
            ReceiptStatus status;
            AcknowledgementLevel acknowledgementLevel;
            string reasonCode;
        };
        interface IRecepcionDatagramas {
            IngestionReceipt receiveTelemetry(TelemetryEnvelope message);
        };
        interface IIngresoReportesCampo {
            IngestionReceipt receiveFieldReport(FieldReportEnvelope report);
        };
    };
};
```

Las operaciones que retornan `IngestionReceipt` son una propuesta twoway para permitir respuesta de aplicación. El archivo Slice solo tipa las operaciones; no fija endpoint, transporte, proxy, timeout ni identidad Ice. La versión y las firmas requieren aprobación antes de importarse en cualquier consumidor.

## 3. Diccionario de campos y tipos

Los nombres `snake_case` son los del requisito/fixtures; Slice usa `camelCase`. El payload `R12Telemetry` contiene exactamente los siete campos R12. La correlación se lleva en `MessageMetadata`, dentro de un sobre separado, y no se contabiliza como campos obligatorios R12.

| Campo lógico | Campo Slice | Tipo Slice | Regla propuesta | Estado |
|---|---|---|---|---|
| `meter_id` | `meterId` | `string` | No vacío; ID del Smart Meter o macromedidor asignado en topología | Campo confirmado; representación propuesta |
| `transformer_id` | `transformerId` | `string` | No vacío; asociación válida para el dispositivo | Campo confirmado; representación propuesta |
| `timestamp` | `timestamp` | `string` | `uuuu-MM-dd HH:mm:ss`, calendario y hora estrictos | Forma confirmada; tipo/zona propuestos |
| `voltage_rms` | `voltageRms` | `double` | Finito, ≥ 0; unidad candidata: voltios RMS (V) | Campo confirmado; tipo/unidad propuestos |
| `active_power` | `activePower` | `double` | Finito; unidad candidata kW. Convención candidata: positivo consumo, negativo exportación | Campo confirmado; tipo/unidad/signo propuestos |
| `cumulative_kwh` | `cumulativeKwh` | `double` | Finito y ≥ 0; kWh acumulados del dispositivo | Campo confirmado; tipo de red propuesto |
| `event_code`/bandera | `eventCode` | `TelemetryEventCode` | Código enum del catálogo candidato de §4 | Campo confirmado; enum/mapeo propuestos |
| ID lógico del mensaje | `messageId` | `string` | Estable durante reintentos; único en el ámbito acordado | Metadato propuesto, fuera de R12 |
| ID de corrida | `runId` | `string` | Igual para los mensajes de una ejecución reproducible | Metadato propuesto, fuera de R12 |
| Clase de emisor | `sourceKind` | `SourceKind` | SmartMeter/MacroMeter en telemetría; FieldTerminal en reportes | Metadato propuesto, fuera de R12 |
| Secuencia | `sequenceNumber` | `long` | Entero positivo y monótono por emisor dentro de una corrida | Metadato propuesto, fuera de R12 |
| ID de terminal | `terminalId` | `string` | No vacío; identidad de quien reporta | Campo lógico R1 propuesto |
| Elemento afectado | `affectedAssetKind`, `affectedAssetId` | enum, `string` | Tipo e ID coherentes con el reporte | Campo lógico R1 propuesto |
| Instante del reporte | `reportedAt` | `string` | Mismo patrón temporal candidato que R12; zona externa a la cadena | Campo lógico R1 propuesto |
| Tipo de reporte | `reportKind` | `FieldReportKind` | Una de las clases de reporte de §4 | Ejemplos respaldados; enum propuesto |

El emisor genera el `messageId` de forma determinista a partir de la corrida, clase/ID de emisor y secuencia, o mediante otro esquema aprobado. El mismo mensaje lógico conserva el mismo ID en todos sus intentos; contador de intento y tiempos monotónicos de envío son métricas locales, no parte de R12 ni de los metadatos de correlación.

### Unidades y tiempo

- Propuesta de unidades: V RMS, kW y kWh. El nombre `cumulative_kwh` respalda kWh acumulados; F7 no fija la unidad de `voltage_rms` ni de `active_power` ni su signo.
- Propuesta de interpretación temporal: parsear como `LocalDateTime` con `uuuu-MM-dd HH:mm:ss` y `ResolverStyle.STRICT`; no añadir `Z` u offset al campo R12.
- Propuesta de zona del piloto: `America/Bogota`, configurada por corrida y nunca tomada del reloj/zona por defecto del host. La conversión a `Instant` se hace explícitamente. Timestamps ambiguos o inexistentes al aplicar reglas de zona se rechazan en lugar de inferirse.
- La zona y el tratamiento de precisión temporal necesitan confirmación del equipo. F7 confirma la forma literal, no `America/Bogota`.

## 4. Catálogo de eventos propuesto

Los valores CamelCase de Slice mapean a los códigos lógicos en mayúsculas de la tabla. Los nombres de código son candidatos, no códigos oficiales. No se asignan severidad, prioridad ni clasificación operativa; eso pertenece a C3.

| Código lógico | Enum Slice | Respaldo/uso | Validación candidata |
|---|---|---|---|
| `NORMAL` | `Normal` | Lectura ordinaria; valor ilustrativo necesario para fixtures | Lectura válida sin alarma |
| `VOLTAGE_DROP` | `VoltageDrop` | Evento crítico de F1; caída de tensión en F7/R1 | Debe corresponder al límite de tensión configurado, no a un umbral Slice fijo |
| `OVERLOAD` | `Overload` | Evento crítico de F1; también ejemplo de reporte R1 | Debe corresponder al límite de carga acordado |
| `LAST_GASP` | `LastGasp` | Evento crítico de F1 | Señal/evento de pérdida inminente o reciente de suministro; no inventa una lectura nula |
| `TAMPER` | `Tamper` | Evento crítico de F1 y R1 | Alarma simulada; no prueba fraude ni determina prioridad |
| `OVERVOLTAGE` | `Overvoltage` | F7/R1 añade sobretensión | Debe corresponder al límite configurado para el tipo de dispositivo |
| `POWER_OUTAGE` | `PowerOutage` | Candidato para el corte/interrupción citado por F7/R1 | Relación exacta con Last Gasp queda por confirmar |

La propuesta incluye seis familias de alarma para cubrir los escenarios recogidos en F1/F7; `POWER_OUTAGE` queda expresamente como alias/candidato adicional, no como séptimo requisito independiente. Códigos exactos, umbrales, nominales, histéresis y recuperación requieren acuerdo P1/P3/P4. Los metadatos de tipo de fuente permiten distinguir Smart Meter y macromedidor sin agregar un octavo campo R12.

### Reportes de cuadrilla

El canal `IIngresoReportesCampo` usa `FieldReportEnvelope`, no `TelemetryEnvelope`. Candidatos de `reportKind`: `PRIMARY_FUSE_BLOWN`, `DIELECTRIC_OIL_DEGRADATION`, `SERVICE_CONNECTION_TAMPERING` y `TRANSFORMER_OVERLOADED`, basados en ejemplos de F7. `affectedAssetKind` es, respectivamente, `PRIMARY_FUSE`, `TRANSFORMER`, `SERVICE_CONNECTION` y `TRANSFORMER`. No se inventan campos de voltaje/potencia/kWh, texto libre, GPS, severidad, prioridad ni autenticación; cualquier ampliación exige acuerdo de los receptores.

## 5. Validaciones y restricciones propuestas

1. Rechazar IDs vacíos o solo espacios, controles/NUL y cadenas de más de 128 puntos de código; el límite es provisional y debe cotejarse con inventario real.
2. Exigir `messageId`/`runId` no vacíos y `sequenceNumber > 0`. `sourceKind` debe ser coherente con la interfaz/carga; la identidad del dispositivo sigue en el payload.
3. Parsear timestamps con patrón literal y calendario estricto. Prohibir zona del host implícita, sufijos `Z` y offsets dentro de R12.
4. Rechazar `NaN`, infinitos y valores no finitos. Proponer `voltageRms >= 0` y `cumulativeKwh >= 0`; permitir potencia firmada con convención aprobada. No serializar valores faltantes como cero.
5. No hacer cumplir monotonía acumulada en un receptor sin política de resets/cambios de medidor. El simulador deberá conservar su estado por dispositivo; las discontinuidades se reportan, no se ocultan.
6. Correlacionar evento y lectura con parámetros de topología acordados. No fijar umbrales eléctricos en el Slice ni clasificar criticidad en el emisor.
7. Validar coherencia del tipo de activo y reporte, por ejemplo aceite dieléctrico degradado → transformador. Un ID repetido con contenido distinto se rechaza como conflicto; un duplicado idéntico puede ser idempotente si el receptor lo aprueba.
8. No incluir lecturas R12 en reportes de campo. La ruta de reporte debe usar `FieldTerminal` y la identidad `terminalId`.

## 6. Respuesta, ACK, timeout y reintentos

Propuesta de `IngestionReceipt`:

- `Accepted`: el receptor aceptó el mensaje hasta el `acknowledgementLevel` declarado; no significa necesariamente persistido.
- `Duplicate`: el mismo `messageId` y contenido ya fueron vistos; respuesta idempotente con el nivel efectivamente alcanzado por el original.
- `Rejected`: rechazo definitivo con `reasonCode` estable y sanitizado.
- `RetryableFailure`: el receptor garantiza que no aceptó ni persistió el mensaje y que repetir el mismo `messageId` es seguro. Si no puede garantizarlo, no debe retornar esta condición.
- `AcknowledgementLevel`: `Received`, `Validated`, `Enqueued` o `Persisted`. `Enqueued` y `Persisted` son estados distintos y no se comparan como equivalentes. `None` se reserva a respuestas sin etapa completada.

La respuesta debe ecoar el `messageId`; nunca declarar “procesado” con semántica no acordada. El mínimo aceptable de un ACK (recibido, validado, encolado o persistido) debe elegirse con cada consumidor y medirse separadamente para el QAW. En particular, aceptar en un broker no equivale a persistir en el destino final.

**Política candidata del emisor:** usar llamada twoway para obtener la respuesta de aplicación si el receptor la aprueba; timeout explícito y configurable por destino/corrida, sin umbral fijo hasta acordar el objetivo QAW. Un timeout o desconexión después de enviar produce resultado local `UNKNOWN`, porque el servidor pudo haber actuado y la respuesta perderse. Por defecto no reintentar automáticamente hasta que P3/P4 confirmen deduplicación/idempotencia por `messageId`; una vez confirmado, permitir reintentos acotados con el mismo ID, contabilizando cada intento aparte y nunca inflando mensajes ofrecidos/procesados. No hay garantía exactly-once.

## 7. Ice y compatibilidad de ambas arquitecturas

`IRecepcionDatagramas` e `IIngresoReportesCampo` son nombres funcionales. “Datagrama AMI” describe el mensaje lógico; no ordena usar la invocación Ice `datagram` ni UDP.

| Alternativa Ice | Comportamiento | Evaluación para esta propuesta |
|---|---|---|
| Twoway | Espera respuesta de operación; permite `IngestionReceipt` y estado explícito | Candidato inicial para contrato común y monolito síncrono; no elegido hasta aprobación |
| Oneway | Sin respuesta de servidor | No puede entregar este ACK. Si se elige, definir operación/contrato compatible sin retorno y observabilidad externa |
| Datagram | Invocación UDP sin respuesta y con entrega no garantizada | No se deduce del nombre funcional; requiere decisión de Deployment, mecanismo de observación y tratamiento de pérdida |
| Batch oneway | Agrupa envíos, sin ACK individual | Solo evaluar si P1/P3/P4 lo aprueban y si flush/límites se contabilizan igual en ambos runs |

Una operación Slice que retorna `IngestionReceipt` no se debe invocar como oneway/datagram. Cambiar a esos modos exige otra firma compatible o una revisión versionada del contrato, no una configuración oculta del proxy. No se fijan transporte TCP/UDP, endpoint, puerto, identidad Ice, locator, gateway ni middleware adicional.

**Monolito:** puede atender el mismo payload mediante invocación directa síncrona; si expone Ice, su receptor implementa la firma acordada y define claramente el nivel de acuse.
**Distribuida:** el receptor puede reconocer `Enqueued` al confirmar aceptación de cola o `Persisted` al confirmar almacenamiento, según el ACK elegido por P4. No se presenta encolado como persistencia ni se exige un broker concreto.
**Comparación:** replay de la misma agenda y metadatos lógicos, destino único por run, nivel de ACK explícito y métricas separadas de envío, recepción, cola, persistencia y procesamiento. P4 diseña y ejecuta el harness comparativo.

## 8. Fixtures sintéticos

Los siguientes archivos son ejemplos JSON lógicos para revisión humana: **no** son codificación binaria Ice, muestras docentes ni evidencia de integración real.

| Caso | Fixture | Resultado esperado |
|---|---|---|
| Telemetría normal válida | [`r12.valid.normal.json`](examples/r12.valid.normal.json) | Siete campos presentes, IDs válidos, evento `NORMAL` candidato |
| Telemetría crítica válida | [`r12.valid.critical.json`](examples/r12.valid.critical.json) | `VOLTAGE_DROP` candidato; valor coherente con límite solo cuando se configure |
| Telemetría inválida | [`r12.invalid.calendar-date.json`](examples/r12.invalid.calendar-date.json) | Rechazar 30 de febrero con parseo estricto |
| Reporte de campo válido | [`field-report.valid.fuse.json`](examples/field-report.valid.fuse.json) | Reporte independiente, terminal identificado, fusible como activo afectado |
| Reporte de campo inválido | [`field-report.invalid.missing-terminal.json`](examples/field-report.invalid.missing-terminal.json) | Rechazar ID de terminal vacío |

## 9. Decisiones solicitadas

| Confirmación solicitada | Responsable(s) | Estado/impacto |
|---|---|---|
| Revisar coherencia de las dos rutas, si el simulador representa el gateway y el artefacto común que alojaría el Slice aprobado | P1 | Pendiente; Deployment de F7 es preliminar |
| Aprobar o corregir interfaces, operaciones, tipos, formatos de ID y recibos para ingesta síncrona | P3 y P4, con P2 | Pendiente; los nombres F7 son capacidades, no API aprobada |
| Acordar catálogo/códigos, unidades, signo de potencia, zona, límites de IDs y mapping de macromedidor | P2/P3/P4; P1 coherencia | Pendiente; los campos y escenarios base sí están respaldados por F1/F7 |
| Definir deduplicación, persistencia, nivel ACK, timeout y seguridad de retry | P3 para monolito; P4 para distribuido; P1 Deployment | Pendiente; no reintentar en automático antes del acuerdo |
| Alinear escenarios, tasas y métricas de QAW con protocolo comparativo | P4 dirige, P1 aprueba QAW, P2 aporta emisor/fixtures | Pendiente; esta propuesta no implementa ni ejecuta benchmark |

Al aprobarse, los responsables designan el contrato compartido y su versión. P2 adaptará únicamente su emisor a ese contrato; no copiará ni modificará por su cuenta archivos globales ni receptores.

## 10. Verificación local de la propuesta

La propuesta se valida en aislamiento con `slice2java` 3.7.11. Los comandos y sus resultados reales, directorio generado ignorado por Git y revisión de que el `.ice` continúa en test scope se registran en `10-pendientes-trazabilidad.md`. Esta generación no hace al contrato dependencia productiva ni constituye aprobación externa.

## 11. Contraste con el enunciado original F9 (SDD v0.7.0)

F9 p. 3 enumera los mismos siete elementos R12 de esta propuesta. No hay contradicción que justifique reemplazar el `.ice`, fixtures o pruebas, y se conservan sin cambios. F9 p. 1 menciona otras variables que el sensor puede registrar (corriente, potencia reactiva, factor de potencia y estado de tamper); no aclara si todas forman parte del mismo datagrama ni las añade a la lista literal R12. Esta ambigüedad se entrega a revisión externa antes de ampliar o ratificar el esquema. F9 p. 2 pide identificadores de estado estandarizados pero no suministra catálogo ni valores; los enums de esta propuesta y las 20 pruebas de T02 continúan siendo candidatos locales, no códigos oficiales.
