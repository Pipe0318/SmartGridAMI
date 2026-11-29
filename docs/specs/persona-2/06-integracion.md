# Contratos e integración con ambas arquitecturas

## Matriz de propiedad

| Responsabilidad | Persona 2 | Responsable de arquitectura receptora |
|---|---|---|
| R12 | Generación, validación de salida, adaptadores emisores | Ingesta, contrato receptor y resultado procesado |
| Histórico | Perfilado, scripts, equivalencia lógica | Persistencia y adaptador de consulta de su arquitectura |
| R7 | Cálculo puro, reglas compartidas, fixtures | Orquestación, concurrencia, persistencia y exposición de resultados |
| Benchmark | Agenda de carga, logs del emisor, oráculos | P4: harness, dirección y métricas comparativas; P3/P4: logs de procesamiento de sus servicios |

## Flujos de tiempo real (conceptuales)

```mermaid
flowchart TD
    S[Simulador AMI] --> A{Destino de la ejecución}
    A --> M[Adaptador monolito]
    A --> D[Adaptador distribuido]
    M --> B[Ingesta directa y síncrona]
    D --> R[Ingesta según deployment aprobado]
    B --> MB[Persistencia y estado]
    R --> DB[Patrones, persistencia y estado]
```

No enviar simultáneamente a ambas arquitecturas durante pruebas comparativas ordinarias. Cada run tiene un destino; replay de misma agenda para el siguiente. No introducir broker en la línea base. El simulador puede ser concurrente aunque el monolito procese de forma centralizada.

## Flujo R7

```mermaid
flowchart TD
    H[Dataset docente versionado] --> M[Acceso histórico del monolito]
    H --> D[Acceso histórico distribuido]
    M --> S[Iteración secuencial en el proceso base]
    D --> P[Partición y despacho según deployment]
    P --> W[Workers o nodos de cálculo]
    S --> C1[Copia del núcleo R7]
    W --> C2[Copia del mismo núcleo R7]
    C1 --> O1[Resultados monolito]
    C2 --> R[Reducción y clasificación]
    R --> O2[Resultados distribuido]
    O1 --> V[Verificador de equivalencia]
    O2 --> V
```

El verificador es un comparador de salidas exportadas, no un orquestador ni un harness de carga. La partición y reducción distribuidas son de P4; el acceso histórico y la iteración secuencial del monolito son de P3. Los dos nodos rotulados núcleo representan el mismo código/versionado, ejecutado localmente por cada consumidor, no un servidor compartido. Ambas implementaciones Java deben depender de la misma biblioteca R7 (módulo/artefacto JAR según build real); Ice se usa en las fronteras remotas según deployment, no para convertir el núcleo R7 en un servicio central.

## Contrato de entrada de telemetría — para aprobación

| Decisión | Estado |
|---|---|
| Middleware | ZeroC Ice (F3) |
| Propuesta Slice/operaciones | Borrador P2-CONTRACT-01 v0.1 y generación local en 16; pendiente aprobación P1/P3/P4. No es dependencia productiva |
| Modo de invocación/transporte, identidad Ice, endpoints/locator | Pendiente del Deployment y receptores; no se deduce del nombre `IRecepcionDatagramas` |
| Representación R12, tipos, unidades y códigos | Campos y fecha R12 confirmados por F7; tipos, unidades V/kW, enums y zona son propuestas pendientes de consumidores |
| Identificación de dispositivo, mensaje y corrida | Pendiente; propuesta en 03 |
| ACK, timeout, retry, rechazo, duplicado y persistencia | Pendiente por arquitectura; distinguir etapas |
| Autenticación y configuración | Pendiente; nunca guardar secretos en repo |

La propuesta técnica y los acuerdos solicitados están en `16-propuesta-contratos-r12-r1.md`; el `.ice` solo reside en el source set de pruebas para validación sintáctica y generación aislada. La semántica de respuesta del documento es candidata, no acuerdo de los receptores.

### API lógica de adaptador emisor
`send(payload, metadata) -> SendOutcome` con estados conceptuales `TRANSPORT_ACCEPTED`, `TRANSPORT_REJECTED`, `TIMEOUT`, `SEND_ERROR`, `UNCONFIRMED`. `PROCESSED` solo mediante confirmación inequívoca o log del consumidor. En Ice datagram/oneway, la finalización local no confirma recepción ni procesamiento; en twoway, interpretar la respuesta según la semántica pactada. No fijar códigos HTTP como universales. Registrar ID de correlación, intento, instante y error sanitizado.

## Contrato de analítica entre equipos
- Entrada: versión histórica, período, topología, energías normalizadas o iterador de observaciones, política. Salida: filas del contrato 05, en orden canónico por `entity_type`, `entity_id`, `month`.
- Una partición tiene ID estable, claves incluidas, versión de dataset/política y reglas de cobertura. En distribuido no confirmar resultado completo si faltan particiones; consolidar idempotentemente bajo el mecanismo aprobado.
- Cada consumidor entrega un comando o punto de entrada reproducible para la ejecución anual, exportación de resultados y métricas (pendiente del build y contratos reales). Evitar que un modo precalculado reutilice resultados del otro.
- Ambos ejecutan el mismo alcance temporal, entidades, filtros y validaciones; la prueba comparativa informa carga previa, cache, I/O, serialización y tiempo de orquestación según límites medidos.

## Prueba de contrato previa a integración
1. Aprobar fixture R12, cuatro eventos críticos F1, sobretensión R1 y reportes de campo diferenciados con ambos responsables.
2. Enviar fixture a un stub que valide esquema y registre concurrencia; luego a cada receptor real.
3. Verificar el ID en la persistencia y/o confirmación final; medir separadamente recepción y procesamiento.
4. Ejecutar fixtures R7 por ambos adaptadores con la misma política y comparar filas y estados.
5. Resolver diferencias de contrato mediante revisión de specs; no adaptar unilateralmente datos para que pasen solo en un consumidor.

## Integración Ice
Compartir o importar el Slice acordado, generar bindings Java con toolchain compatible, configurar proxies por destino y mapear el contrato sin editar código generado. El monolito conserva ingesta directa y síncrona y análisis secuencial; el distribuido ejecuta patrones del deployment. Si el baseline usa Ice datagram para recepción, su procesamiento interno seguirá siendo directo y síncrono; no confundirlo con RPC twoway. No obligar a introducir IceGrid, IceStorm ni un broker nuevo sin acuerdo. Ver 12.

## Límite operativo F5
Los módulos receptores son externos al alcance de escritura. Persona 2 solo implementa el emisor, la biblioteca R7, scripts/fixtures propios y pruebas del lado propio. Los dueños de monolito y distribuido implementan, despliegan y ejecutan sus consumidores y entregan evidencias; si no están disponibles, registrar integración bloqueada, usar stubs de prueba locales y no crear sustitutos productivos ni modificar código ajeno.

## Handoffs F6
Consultar 14 para entregables y propietarios. P1 confirma coherencia de protocolos y deployment; P3/P4 acuerdan contratos de recepción y ejecutan sus consumidores. P4 posee las pruebas de carga comparativas. Persona 2 no crea adaptadores receptores, workers ni cambios de infraestructura; solo adaptadores emisores y pruebas locales (o validación de interfaces externas disponibles).


## Interfaces funcionales F7 (no firmas Slice)
`IRecepcionDatagramas` y `IIngresoReportesCampo` provistas por C1 son puntos funcionales distintos; el simulador consume sus equivalentes acordados. La ruta preliminar de medidores pasa por Gateway AMI (externo); reportes de C15 llegan a C1. P1 confirma si el simulador representa también el salto de gateway o usa un destino directo; P2 no implementa infraestructura de gateway. C8 provee `ICalculoBalanceEnergetico` y depende funcionalmente de `IConsultaHistorica`/`IConsultaTopologia`; P3/P4 proporcionan sus adaptadores. Ver 15; ninguna firma, puerto, modo Ice ni topología física se deduce de un nombre de interfaz.
