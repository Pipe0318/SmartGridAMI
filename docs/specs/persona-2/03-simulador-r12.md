# Especificación del simulador concurrente y R12

**Fuentes:** F1 §2.4.3; F9 pp. 1–3 (enunciado original); F7 pp. 8–9 (CRC-01/02) precisa campos y formato temporal literal. Unidades no explícitas, códigos estandarizados concretos, zona y contrato Slice siguen pendientes.

## Cadencia y escala del escenario
F9 p. 1 indica transmisión periódica por medidor cada **30 o 60 segundos**. `transmission_interval_seconds` debe ser configurable; los perfiles alineados con fuente usan esos dos valores. Cualquier intervalo distinto es una desviación experimental declarada, no una nueva frecuencia oficial. El enunciado no determina si cada evento crítico agrega un datagrama fuera de la cadencia periódica.

F9 describe aproximadamente 800.000 Smart Meters, 2.000.000 proyectados, cerca de 120 circuitos, miles de transformadores y 15–25 millones de datagramas diarios. Con una hipótesis meramente aritmética de que cada medidor transmite exactamente una vez por intervalo y todos están activos:

| Población conceptual | 60 s | 30 s |
|---:|---:|---:|
| 800.000 | 1.152.000.000 datagramas/día | 2.304.000.000 datagramas/día |
| 2.000.000 | 2.880.000.000 datagramas/día | 5.760.000.000 datagramas/día |

La cifra fuente de 15–25 millones/día es entre 46,08 y 384 veces menor que los extremos de esa combinación de hipótesis. Es una **inconsistencia de magnitudes no resuelta**: el PDF no precisa si las cifras cubren idéntico alcance, población activa o definición de datagrama. No se elige una explicación. Los números son contexto, no valores por defecto ni capacidad garantizada del simulador. La capacidad real del prototipo se mide para una configuración, hardware y entorno concretos; P4 dirige las pruebas comparativas.

El enunciado enumera categorías residencial, comercial e industrial en la figura 1. Se modelan como perfiles seleccionables, con curvas/valores sintéticos configurables para pruebas. No hay curva horaria, potencia nominal, mezcla poblacional ni consumo oficial por categoría.

## Componentes lógicos propuestos
- `TopologyProvider`: carga topología normalizada y valida asociaciones.
- `DeviceState`: identidad, tipo, último instante simulado y energía acumulada propia.
- `TelemetryGenerator`: produce lecturas coherentes por dispositivo con semilla derivada estable.
- `EventScheduler`: planifica eventos y ráfagas independientemente del orden de ejecución de threads.
- `SimulationRunner`: planifica tareas concurrentes con límite, administra reloj, pacing, contrapresión, cancelación y cierre.
- `TransportAdapter`: envía el mensaje al destino acordado y devuelve estado de intento; adaptador Java/Ice; JSON de ejemplo no implica HTTP ni serialización JSON en red.
- `RunRecorder`: registra manifiesto, identidad lógica, tiempos y resultado de cada mensaje de forma acotada.

## Contrato lógico de R12

| Campo citado en F1 | Representación propuesta | Validación / pendiente |
|---|---|---|
| meter id | `meter_id` string no vacío | ID estable, existe en inventario de dispositivos según tipo |
| transformer id | `transformer_id` string no vacío | Asociación topológica válida; semántica terminal pendiente |
| timestamp | `timestamp` texto `YYYY-MM-DD HH24:MI:SS` (Java `uuuu-MM-dd HH:mm:ss`) | Formato literal F7, fecha válida; zona acordada pendiente. Instant interno posible; no asumir UTC en texto sin offset |
| voltage rms | `voltage_rms` número finito | V propuesta, no negativo |
| active power | `active_power` número finito | kW propuesta; signo/importación/exportación pendiente |
| cumulative kwh | `cumulative_kwh` número finito | kWh acumulados; no decreciente en operación normal |
| event code | `event_code` | Enum y representación exacta pendientes |

F9 p. 1 también menciona corriente, potencia reactiva, factor de potencia y estado de tamper como variables registradas por sensores. R12 p. 3 enumera siete elementos de extracción; no se agregan campos a la propuesta Slice, fixtures ni contrato hasta que los responsables aclaren si esas otras variables viajan en el mismo datagrama o pertenecen a otra medición.

No imponer campos extra obligatorios. `device_type`, `message_id`, `run_id`, `sequence` y timestamps de medición experimental son **metadatos propuestos** para correlación y deduplicación, en envoltura o transporte solo si los consumidores lo aprueban. Si no se aceptan, acordar una identidad inequívoca por canal, no deduplicar por timestamp únicamente. El esquema de `examples/` es un fixture lógico JSON para pruebas, no el contrato Slice ni el formato binario de Ice.

Ejemplo ilustrativo (valores sintéticos; `NORMAL` no es código oficial):
```json
{"meter_id":"SM-001","transformer_id":"T-001","timestamp":"2026-01-15 15:00:00","voltage_rms":120.0,"active_power":1.2,"cumulative_kwh":135.4,"event_code":"NORMAL"}
```

### Tipos de dispositivo
| Tipo | Responsabilidad simulada | Decisión a confirmar |
|---|---|---|
| SMART_METER | Lecturas de cliente asociado a transformador; perfil seleccionable `RESIDENTIAL`, `COMMERCIAL` o `INDUSTRIAL` | F9 ilustra las tres categorías, no sus curvas, mezcla ni valores; rangos y perfil de potencia pendientes |
| MACROMETER | Energía de entrada del transformador | Identidad, coherencia con carga y pérdidas |
| FIELD_TERMINAL | Reportes de cuadrilla concurrentes | Canal funcional IIngresoReportesCampo (C1), separado de R12; firma y campos pendientes; no inventar lecturas |

### Eventos críticos
| Nombre lógico propuesto | Comportamiento del escenario | Prueba |
|---|---|---|
| OVERVOLTAGE | Lectura por encima de umbral configurable (R1 F7) | Código y valor consistentes |
| VOLTAGE_DROP | Lectura por debajo de umbral configurable acordado | Código y valor consistentes |
| OVERLOAD | Superar umbral de potencia/carga aplicable | Código y lectura coherentes |
| LAST_GASP | Emitir señal de pérdida de suministro; detener lecturas normales hasta recuperación configurada | Evento emitido y estado de dispositivo |
| TAMPER | Evento sintético de manipulación/fraude | Código y correlación visibles |

No fijar voltaje nominal ni límites de sobrecarga como requisito oficial; separar valores de fixture y parámetros de topología. Los nombres lógicos de esta tabla no son códigos oficiales. Códigos, límites y recuperación se acuerdan con P3/P4. El evento TAMPER es una alarma simulada; no equivale a demostrar hurto por R7.

F9 p. 2 requiere identificadores de estado estandarizados, pero no provee el catálogo ni sus valores. Los nombres de evento aquí y en P2-CONTRACT-01 siguen siendo candidatos; las 20 pruebas T02 validan la propuesta local, no una estandarización aprobada.

## Generación y concurrencia
1. Validar configuración y topología, asignar estados independientes a cada dispositivo.
2. Crear agenda determinista (tiempos lógicos, semilla por dispositivo/escenario y ordinal). Puede persistirse en streaming o bloques para replay.
3. Planificar envíos con ScheduledExecutorService para agenda y ExecutorService acotado o invocaciones Ice asíncronas con límite explícito, según contrato, sin un hilo obligatorio por medidor; límite de in-flight y de pendientes explícito.
4. Calcular energía acumulada usando el modelo acordado. Para un perfil de potencia constante durante un intervalo, incremento `P_kW * duración_h`; usar reloj simulado, no tiempo de respuesta del receptor. No compartir un contador entre medidores. Macro coherente con suma y pérdida simulada si el escenario así lo define.
5. Aplicar evento, construir/validar payload y enviar por adaptador. Serializar cambios de estado por dispositivo; no exigir orden global de llegada.
6. Registrar ofrecidos, intentos, confirmaciones y errores; manejar timeout, límite de cola, cierre y cancelación. Sin bucles de retry infinitos.

## Configuración propuesta (Java; formato según repo)
`target`, `topology_path`, `seed`, `start_timestamp`, `duration_seconds` o `message_limit`, `device_counts`, `consumer_profile` (`RESIDENTIAL`/`COMMERCIAL`/`INDUSTRIAL`), `transmission_interval_seconds` (30/60 para escenario fuente), `rate_per_second`, `burst_schedule`, `max_in_flight`, `max_pending`, `timeout_ms`, `event_schedule`, `retry_policy`, `output_dir`. Validar positivos y consistencia entre población, intervalo y tasa configurados; establecer precedencia entre duración y cantidad. Perfiles de experimento propuestos: smoke, steady, burst, critical, failure. La escala contextual (800k/2M) no se carga como predeterminada ni implica un hilo por medidor; P4 y el equipo acuerdan escalas de prueba según QAW y capacidad disponible. Registrar población, tasa y cadencia reales en cada run.

## Reintentos y comparabilidad
La política de transporte se acuerda con ambos receptores. En pruebas de carga base, mantener misma semántica de oferta; registrar limitación/contrapresión en vez de reemplazar mensajes perdidos. Si se activa retry, preservar identidad lógica, contabilizar intentos por separado y registrar su configuración. El simulador no implementa outbox/inbox del backend ni declara entrega garantizada por publicar en una cola.

## Salida experimental
Manifiesto de run, digest de agenda/contenido lógico (sin timestamps de pared), IDs ofrecidos, timestamps monotónicos locales para latencia de envío, estado de transporte y resumen de intentos. Registro de recepción/procesamiento definitivo proviene del consumidor. Los mensajes no ofrecidos por saturación del generador se reportan aparte; no se atribuyen al receptor. Evitar que logging sea cuello de botella y medir capacidad del generador contra stub antes del benchmark.

## Adaptador Ice
Separar el modelo de dominio Java de las clases generadas a partir de Slice. Mapear campos y unidades explícitamente, reutilizar Communicator y proxies configurados, distinguir finalización local de confirmación remota. Ver 12 para modos twoway y datagram, límites de concurrencia y cierre.

## Propiedad F6
Los perfiles de carga y medición local del generador son propios. P4 implementa y dirige el harness comparativo, colas/broker/workers y entrega confiable; P3/P4 implementan recepción, persistencia y notificaciones de sus servicios. P2 no crea esos componentes. Aportar logs y agenda al equipo.


## Reportes de campo (R1, F7 pp. 8–9, 13–15)
Simular un flujo independiente hacia `IIngresoReportesCampo`: los ejemplos son fusible primario fundido, aceite dieléctrico degradado, acometida adulterada y transformador sobrecargado. No exigir voltaje, potencia o kWh a un reporte sin medición. Propuesta de modelo interno: identidad de terminal, elemento eléctrico afectado, instante y tipo de evento; campos exactos, catálogo y autenticación de prueba sujetos a T02. C3 aplica categoría/prioridad oficial; P2 solo selecciona tipos de evento del catálogo acordado. C15 real y C11 no pertenecen a P2. Agenda reproducible y métricas distinguen telemetría de reportes. Gateway AMI es una frontera externa en F7, no C16 ni nuevo módulo P2; confirmar destino real con P1/P3/P4.

**Propuesta T02:** `16-propuesta-contratos-r12-r1.md` define un payload Slice de exactamente siete campos R12, sobres de correlación separados, enums candidatos y un mensaje R1 independiente. La fuente `.ice` está aislada en `src/test/slice/proposal/`; fue generada con `slice2java` 3.7.11, pero no se usa como contrato productivo hasta aprobación externa.
