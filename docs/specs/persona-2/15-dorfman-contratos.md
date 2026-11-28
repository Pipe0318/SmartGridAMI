# Alineación con Dorfman Fase 2 — F7

Estado v0.6.0: requisitos funcionales confirmados por el documento corregido; contratos técnicos pendientes. Este documento prevalece sobre propuestas anteriores contradictorias, sin sustituir F1 ni la matriz de propiedad 14.

## Fuentes y trazabilidad

| Fuente F7 (página) | Confirmación | Acción propia |
|---|---|---|
| 4, 8–9 (CRC-01/02) | R12: meter_id, transformer_id, timestamp YYYY-MM-DD HH24:MI:SS, voltaje RMS, potencia activa, kWh acumulado y código/bandera | T02, T09–14; AT-02/23 |
| 8–9 (CRC-01/03), 13 (CRC-15) | R1: sobretensión, caída, corte, tamper; reportes parametrizados de cuadrilla | T02, T11; AT-03 |
| 5, 10–11 (CRC-08) | R7: balance y porcentaje mensual de todos los transformadores/circuitos del piloto | T03–08; AT-12–20 |
| 13–15 | Interfaces y dependencias funcionales | T02–03, T20–23 |
| 15–16 | Deployment anterior, referencia no definitiva | T02/T13: confirmar destino con P1 |
| 17–19 | QAW propuestos, no mediciones | T14/T24–25: aportar perfiles y oráculos a P4 |

## Contratos funcionales y responsables

| Interfaz F7 | Proveedor funcional | Papel P2 | Acción externa |
|---|---|---|---|
| IRecepcionDatagramas | C1 | Emisor R12; vía gateway si procede | P3/P4 acuerdan Slice receptor; P1 ruta |
| IIngresoReportesCampo | C1 | Emisor simulado de reporte | P3/P4 acuerdan firma, catálogo y autorización de prueba |
| IExtraccionAMI | C2 | Payload compatible, no decodificador | P3/P4 receptor |
| IClasificacionEventos | C3 | Genera tipo de evento, no prioridad operacional | P3/P4 o dueño acordado |
| IConsultaHistorica | C4 | Datos preparados y contrato de entrada del núcleo | P3/P4 acceso y persistencia |
| IConsultaTopologia | C6 | Asociaciones validadas para simulación/cálculo | P3/P4 acceso productivo o dueño acordado |
| ICalculoBalanceEnergetico | C8 | Núcleo Java reutilizable | P3 secuencial, P4 distribuido |
| IConsultaResultadosBalance | C9 | Filas de salida del núcleo, no API de consulta | P3/P4 exposición o dueño acordado |
| IAplicacionMovilCampo | C15 | Simulación de emisión, no aplicación real | Equipo asigna implementación real si necesaria |

## R12 y reportes

R12 se aplica a datagramas eléctricos. El formato temporal literal usa sintaxis documental Oracle; en Java usar DateTimeFormatter con patrón `uuuu-MM-dd HH:mm:ss` y ResolverStyle.STRICT. No presupone zona: acordarla y documentar si se usa America/Bogota; no reinterpretar sin acuerdo. El modelo interno puede usar Instant, conversiones explícitas y reloj simulado. Los códigos NORMAL, VOLTAGE_DROP, OVERVOLTAGE, OVERLOAD, LAST_GASP, TAMPER son nombres lógicos ilustrativos, no códigos oficiales. Los cuatro eventos críticos del final siguen obligatorios. R1 añade sobretensión y ejemplos de reportes: fusible primario fundido, aceite dieléctrico degradado, acometida adulterada y transformador sobrecargado. Reporte lógico separado, sin inventar datos eléctricos. No fijar prioridad ni categoría de producción (C3).

## R7

Calcular por transformador y mes: inyección menos suma de consumos asociados; porcentaje sobre inyección. Agregar circuito sumando energías, no porcentajes; verificar si existe macro de cabecera. Normalización acumulada, límites del mes, resets, calidad y clasificación según 05. R7 estima pérdidas; no acredita fraude. C8 depende de C4 y C6 funcionalmente; los adaptadores de consulta son externos. Entregar una única versión de JAR y fixtures, sin red, workers ni orquestación en biblioteca.

## QAW propuestos (no son resultados)

- QAW1: crecimiento de 800.000 a 2.000.000 medidores; ≥99% datagramas procesados y persistidos en ≤10 s desde recepción bajo carga objetivo, sin pérdida de confirmados. P2 genera perfiles configurables; cadencia y escala experimental se acuerdan con P4. No prometer capacidad de millones de dispositivos en un único proceso.
- QAW2: falla worker; detección ≤15 s, recuperación ≤60 s, sin pérdida de confirmados. P4 induce/valida; P2 mantiene agenda y correlación.
- QAW3: ≥95% solicitudes de balance mensual del sector piloto en <30 s sin interrumpir telemetría. P2 valida exactitud; P4 mide ambas arquitecturas y P1 valida objetivos.
- El enunciado final pide además latencia de notificación e interoperabilidad/modificabilidad: P1/P4 deben completar escenarios finales; no es trabajo de implementación P2.

## Gate T02: hoja de acuerdos (no aprobada aún)

| Decisión | Responsable de acuerdo | Estado |
|---|---|---|
| Firmas Slice de recepción y reporte, tipos y nombres, formato de fecha/zona | P2/P3/P4, P1 coherencia | Pendiente |
| Catálogo y unidades (V/kW son propuestas), metadatos e identidad | P2/P3/P4 | Pendiente |
| Gateway, proxies, endpoints, modo Ice, ACK y retry | P1/P3/P4 con P2 | Pendiente |
| Modelo de entrada R7 y política, versión del JAR | P2/P3/P4 | Pendiente T03 |
| Formato histórico, cadencia, año y destino de carga | Equipo/docentes | Pendiente |

T02 tiene el borrador P2-CONTRACT-01 v0.1 en 16 y una fuente Slice en aislamiento de pruebas; la sintaxis y generación local están verificadas. Sigue parcial hasta que P1/P3/P4 confirmen firmas, tipos, códigos, unidades, zona, ACK y frontera de Deployment, y aprueben los fixtures. No crear un `.ice` global ni modificar receptores. T00/T01 están cerradas; su evidencia está en 13 y 10. T03 sigue pendiente.
