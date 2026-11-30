# Rendimiento y escalabilidad

## Método y límites

Esta revisión analiza algoritmos y estructuras desde el código. No ejecuta benchmark de capacidad ni compara monolito/distribuido; AT-21/22 son propiedad/dirigidos por P4. No se extrapola un tiempo observado de pruebas pequeñas a 800.000–2.000.000 medidores. Las cifras del enunciado son contexto, no población obligatoria en una sola JVM.

## Complejidad y memoria por subsistema

| Subsistema | Complejidad temporal | Memoria retenida | Observación |
|---|---|---|---|
| TopologySnapshot | Cinco construcciones de TreeMap: O(N log N) total aproximado; validación de relaciones O(N log N) por búsquedas; lookup O(log N). | O(N) nodos/entradas y objetos de dominio; vistas inmutables envuelven índices. | No se observa búsqueda global repetida/cuadrática en el constructor. No hay índice invertido transformer→hijos; si se añadieran consultas de hijos frecuentes, escanear todos los medidores por llamada sería O(N). No se usa en el camino medido actual. |
| EntityId y records | Validación/copia por tamaño de ID y entidad. | O(N) por ID/record. | Límite provisional de 128 puntos reduce la longitud de claves. |
| TelemetryGenerator | O(1) por muestra, más función del perfil; N muestras O(N) CPU. | O(1) por iterador/dispositivo, excluido resultado actual. | No materializa listas completas. Semilla estable e integración BigDecimal por muestra. |
| ScenarioTelemetryGenerator | Plan se ordena O(E log E); avance de source O(N). Consultas de plan usan mapas ordenados; event lookups O(log E). | O(E) escenarios/recovery; wrapper O(1). | Las muestras omitidas de Last Gasp se recorren para mantener energía; transmisión menor, cálculo sigue cubriendo el tiempo. |
| FieldReportGenerator | La agenda se crea desde colección caller y se ordena/itera según fábrica. | O(R) para agenda suministrada/ordenada. | R depende de eventos declarados, no datagramas eléctricos totales. |
| SimulationRunner | O(S + M) para streams y emisiones; una coordinación por completion/stream y una llamada al handler por emisión. | O(W + P) futures/trabajos/completions + W iteradores activos; W workers, P pendientes. | Ventana bounded; no se crea una tarea por datagrama. La carga completa no se materializa. |
| Pacing | Una sección sincronizada por oferta si intervalo > 0. | O(1). | Puede serializar ofertas; es comportamiento de pacing global. BURST elimina ese pacing, no altera el tiempo simulado. |
| BoundedAttemptRegistry | O(1) amortizado por intento en ring y acumuladores; actualización sincronizada. | O(C) registros retenidos + O(Dcap) claves de métrica. | Capacidades configurables y evictedRecords; memoria no crece con intentos totales si caps se mantienen. El lock único puede limitar throughput bajo concurrencia. |
| RunManifest | Copia/referencia de summary, config, metrics y snapshots acotados. | O(Dcap + ringCapacity + fallas retenidas). | Solo retorno normal; no es almacenamiento duradero. |
| Adaptador | No determinable por API neutral. | Interna/desconocida. | Debe declarar thread-safety, buffering, timeout y cierre. No afirmar boundedness de un adapter futuro hasta acordarlo. |

## Búsquedas, índices y duplicación

TopologySnapshot usa mapas TreeMap por tipo y validación de referencias contra índice. No recorre todo el inventario para resolver cada ID. La construcción/copia de cada mapa añade overhead logarítmico frente a hash maps, a cambio de orden canónico reproducible y vistas ordenadas. Para el número de entidades referido en el Parcial 2 no se concluye que sea excesivo; hace falta perfil de memoria real antes de cambiar estructura.

El camino T14 recorre las vistas de topología lazymente y crea un DeviceStream por activo. No forma una lista agregada de todos los datagramas. El iterator por dispositivo, worker, cola outstanding y completion queue están acotados por maxConcurrentDevices + maxPending. En configuración, el caller aún puede elegir valores muy altos; “acotado” significa acotado por ese valor, no que exista máximo operativo universal.

## Buffers, métricas y manifest

El ring retiene hasta attempt.buffer.capacity; métricas acumuladas persisten tras eviction. El mapa por dispositivo está limitado al número esperado de streams, con contador untracked cuando excede cap. RunSummary y RunManifest guardan agregados en vez de todos los mensajes/fallos. SimulationRunner retiene el primer Failure detallado y cuenta fallos posteriores; evita historial ilimitado.

No existe manifiesto parcial de cancelación ni historial completo de intentos. Esto reduce memoria pero compromete reconciliación/diagnóstico post-cancelación (SIM-T12-01) y reproducción autónoma (SIM-T14-01). Los límites configurados deben elegirse cuidadosamente: capacity o concurrencia cercanos al máximo de int pueden causar gran asignación/OOM; el parser valida positividad/overflow de sumas, pero no impone cap operativo. Es riesgo de configuración explícita, no estructura ilimitada.

## Puntos de medición pendientes

1. Memoria heap/RSS y GC durante topología con inventario real B04 y durante una ejecución larga lazy.
2. Throughput/latencia de perfil puro frente a BigDecimal, con y sin pacing.
3. Contención del lock de métricas y handler con concurrencia controlada.
4. Costo y retención de planes de eventos a escala; eventos dispersos vs densos.
5. Adaptadores reales, límites de conexión, colas internas, ACK/timeout y desconexión.
6. Medición comparable P4, carga ofrecida y configuración fija para AT-21/22.

Ninguna de estas cifras se inventa en este informe. No se ejecutó benchmarking comparativo ni se modificó harness de P4.
