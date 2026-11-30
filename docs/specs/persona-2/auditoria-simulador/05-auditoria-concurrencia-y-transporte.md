# Auditoría de concurrencia y transporte — T12/T13

## T12 — SimulationRunner

### Planificación y contrapresión

SimulationRunner crea un pool fijo con maxConcurrentDevices, una cola de trabajo acotada por maxPending (ArrayBlockingQueue) o SynchronousQueue si el máximo pendiente es cero, una cola de terminaciones cuyo tamaño cubre los outstanding permitidos y un conjunto de futuros acotado por workers + pendientes (execution/SimulationRunner.java:36-100). El coordinador obtiene streams de forma lazy y deja de solicitar streams cuando se alcanza outstandingLimit. Por tanto los pendientes y tareas submitidas no crecen con el número total de muestras. No se observa creación de hilo por datagrama.

Cada worker consume secuencialmente su propio DeviceStream. Los callbacks ocurren concurrentemente en workers distintos; la contrapresión se apoya en la ventana de outstanding. El pacing global serializa la oferta mínima mediante un lock y usa tiempo de pared solamente para espaciar callbacks. No se altera Instant, cadence ni energía de T10.

### Errores, recursos e interrupciones

Las excepciones de source/handler se capturan como resultado fallido del stream, se cuentan y no se reintentan; streams independientes pueden continuar. En interrupción, el coordinador cancela futures, hace shutdownNow, espera terminación y preserva el estado de interrupción. Las pruebas usan CountDownLatch/barriers para controlar consumidor lento/cancelación; no dependen exclusivamente de sleeps.

No se encontró un interbloqueo intrínseco entre completion queue, pool y outstanding: la cola de terminaciones no puede llenarse por encima de los trabajos outstanding y el coordinador retira completions antes de aumentar la ventana. No hay política de equidad de planificación; fairness no se garantiza, pero no se observó starvation con las pruebas. No se midió carga extrema.

Hay un límite intencional relevante: hasNext/next de la fuente de streams corre en coordinador, e Iterator de payload y handler son caller-owned. Una fuente/handler que se quede bloqueada o ignore interrupción puede impedir la finalización; terminationTimeout acota espera de cierre, no puede terminar con seguridad código no cooperativo. Esto consta en README y SDD (08-tasks.md:99; 10-pendientes-trazabilidad.md:396). No se clasifica como defecto de T12 mientras el contrato siga exigiendo callback cooperativo; integradores deben imponer timeout de operación en transporte.

### Riesgos concretos

- SIM-T12-01: la ruta de interrupción no devuelve métricas/manifest parcial. El cierre está cubierto; la conciliación contable queda pendiente.
- SIM-T12-02: el runner ordena por instancia de stream, no clave de dispositivo; un caller puede inyectar streams duplicados. La ruta T14 actual recorre índices únicos y evita el caso.
- No se verificó un caso de handler permanentemente no cooperativo porque implicaría colgar el proceso de prueba; la limitación está documentada. Falta definir manejo operacional externo y confirmar compatibilidad entre invocation timeout Ice y terminationTimeout.
- Las excepciones normales son capturadas; Errors/JVM abort no tienen garantía de resumen, como es habitual para fallo del proceso.

## T13 — integridad, correlación y resultados

TransportEnvelope conserva el objeto payload tipado (TelemetryReading o FieldReport), runId, SourceKind, deviceId y secuencia 1-based derivada del ordinal del runner. messageId codifica runId/tipo/dispositivo/secuencia. Para un stream único y cadenas UTF-8 válidas, la identidad es estable y separa corridas/tipos/dispositivos. SIM-T09-01 documenta entrada Unicode malformada; SIM-T12-02 la precondición de stream único.

TransportEmissionHandler llama una sola vez por emisión, verifica que la respuesta se correlacione con messageId, registra duración monotónica y outcome, y convierte fallos en excepción de transporte. Distingue ACK explícito, rechazo, respuesta no clasificada, timeout ambiguo, conexión fallida, protocolo y error de send. No hay retry automático, correctamente ausente mientras no se apruebe idempotencia. Un ACK solo acredita la etapa que reporte el adapter; no es evidencia de persistencia.

BoundedAttemptRegistry conserva ring de capacidad configurada y métricas globales acumuladas; indica registros desalojados. El límite por dispositivo evita crecimiento de claves más allá del cap; eventos sin clave rastreada incrementan un contador agregado. Las métricas agregadas sobreviven a evicción según T14AttemptMetricsTest. El registro es sincronizado por intento, lo cual mantiene consistencia pero serializa actualización de métricas a través de workers: riesgo de throughput bajo alta concurrencia que debe medir P4, no resultado observado.

El adapter es caller-selected y compartido por trabajadores. La API no especifica explícitamente su thread-safety; cualquier adapter productivo debe aceptar sends concurrentes o serializar internamente. El double loopback sí cubre llamadas concurrentes; no reemplaza contrato productivo.

## Ice y Slice provisional

POM genera BootstrapSmoke y R12FieldReportsV1 en target/generated-test-sources/slice durante generate-test-sources y agrega ese directorio solo como test source. IceContractIT crea communicators servidor/cliente distintos, escucha TCP loopback, fija ice_collocationOptimized(false) y valida Current.con. Los tests son comunicación TCP local real, no invocación colocada. Incluyen timeout posterior a recepción en servidor, rechazo, desconexión, correlación incorrecta y cierre.

El JAR revisado no contiene código generado Slice, helpers, fixtures ni servidor de test. No hay adapter Ice productivo ni endpoints de P3/P4. P2-CONTRACT-01 v0.1 no tiene evidencia de aprobación. Los nombres de campos, conversiones BigDecimal→double, códigos, formato horario, receipt/ACK y semántica de retry son candidatos. SIM-T13-01 identifica solo el scope compile de la dependencia Ice; no implica que Slice se haya empaquetado.

## Evaluación de preguntas de auditoría

| Riesgo | Resultado |
|---|---|
| Race/deadlock/pérdida silenciosa en límites configurados | No se encontró en ruta normal. Los streams fallidos se reflejan en summary; ventana y colas son finitas. |
| Límite workers/pendientes | Sí, fijado por RunOptions y comprobado con latches. |
| Memoria proporcional a datagramas totales | No en runner/generador. Estructuras dependientes de concurrencia y límites explícitos; topología, agendas, ring y métricas por dispositivo se acotan por entradas/config. |
| Orden por dispositivo | Dentro de un stream sí; streams con misma identidad no se rechazan (SIM-T12-02). |
| Consumidor lento | Contrapresión verificada; handler no cooperativo puede colgar, limitación explícita. |
| Fallos/timeouts/rechazos/respuestas desconocidas | Distinguidos, registrados y correlacionados; sin retries. |
| Cancelación y cierre | Pools/adapters se cierran en rutas probadas y se restaura interrupción; no hay resultado parcial conciliado (SIM-T12-01). |
| Invocación real por loopback | Sí, TCP loopback forzado, no collocation. |
| Receptores reales | No disponibles; sin aceptación integral. |
