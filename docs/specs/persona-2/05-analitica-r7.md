# Especificación analítica común R7

**Fuente oficial:** F1 §2.4.4 y enunciado original F9 p. 3 (R7). La fórmula de transformador está respaldada literalmente. La semántica del CSV histórico, las políticas de calidad, la agregación explícita de circuitos y los criterios cuantitativos de criticidad se deben validar con responsables/docentes.

La propuesta de política para T03 está versionada en [`17-politica-analitica-r7.md`](17-politica-analitica-r7.md) como **P2-R7-POLICY-01 v0.1**. Este documento conserva la especificación funcional de R7; la política 17 detalla reglas provisionales, API Java propuesta y oráculos. Ninguna decisión pendiente allí se convierte en requisito docente ni en default productivo.

## 1. Contrato de cálculo
Entradas lógicas: topología efectiva; energías mensuales en kWh por medidor y macromedidor, con estado de calidad; mes calendario en zona acordada; versión de datos; política de cobertura y clasificación. Separar la extracción y normalización del cálculo aritmético. El núcleo no consulta bases ni decide qué proceso lo llama.

## 2. Obtener energía mensual: elegir según semántica real

| Fuente | Método candidato | Restricciones |
|---|---|---|
| Energía por intervalo (kWh) | Sumar intervalos únicos pertenecientes al mes | Para intervalos que cruzan mes, dividir únicamente con regla de atribución aprobada |
| Contador acumulado (kWh) | Diferencias de contador válidas dentro del período | Requiere información de límites y continuidad; nunca sumar contadores |
| Potencia (kW) | Integrar potencia por duración en horas | Solo si es fuente autorizada y se conoce el método de integración y cadencia |
| Agregado mensual (kWh) | Usar valor mensual verificado | No reagregar múltiples versiones sin regla de identidad |

Ventana mensual semiabierta [inicio del mes, inicio del siguiente), zona horaria acordada. Para contadores acumulados, se necesita el valor en los límites o método de asignación aprobado con observaciones adyacentes; `última - primera` de las filas internas no garantiza el mes completo. Detectar reset/rollover y segmentar únicamente si hay reglas y evidencia suficientes; no usar valor absoluto de un delta negativo ni estimar silenciosamente. Si no hay límites, se reporta cobertura incompleta según política; no imputar como cero. Evitar duplicar intervalos en límites y entre particiones.

## 3. Transformador — fórmula oficial

Para transformador T y mes m:

- Entrada: `E_macro(T,m)`.
- Consumo: `E_smart(T,m) = Σ E_smart_meter(s,m)` para los medidores asociados y válidos.
- Pérdida absoluta: `L(T,m) = E_macro(T,m) − E_smart(T,m)`.
- Porcentaje: `P(T,m) = 100 × L(T,m) / E_macro(T,m)`.

Ejemplo: 1000 − (450 + 350) = 200 kWh; 20 %.

## 4. Circuito — propuesta de consolidación
Para el conjunto de transformadores de C en m, sumar `E_macro` y `E_smart` una sola vez por transformador válido. `L_C = Σ E_macro − Σ E_smart`; `P_C = 100 × L_C / Σ E_macro`. No promediar porcentajes. Si existe medición de cabecera de circuito y R7 exige usarla, revisar esta fórmula y su semántica (pérdida de circuito puede incluir segmentos adicionales). Sin cabecera, el resultado es el residual agregado de sus transformadores, no una medición independiente de pérdidas de línea.

Ejemplo: T1: 1000/800 → 20%; T2: 3000/2850 → 5%; C: 4000/3650 → 350 kWh y 8.75%, no 12.5%.

## 5. Política inicial de calidad (propuesta conservadora)
- `VALID`: datos requeridos completos y consistentes según criterio confirmado. Un medidor de consumo cero con evidencia es válido.
- `INCOMPLETE`: falta macro, lectura/medidor esperado, límites o cobertura. No confundir dato faltante con cero. No emitir balance completo ni crítico definitivo. Un subtotal diagnóstico se identifica aparte y no se mezcla con el oficial.
- `INVALID`: unidad incompatible, dato no finito, identidad conflictiva no resuelta o energía físicamente inadmisible según modelo aprobado. No clasificar.
- `ZERO_INPUT`: macro = 0; si ambos valores son válidos, conservar pérdida absoluta, porcentaje nulo y advertencia si el consumo es positivo; no clasificar por porcentaje.
- `NEGATIVE_RESIDUAL`: si la entrada es positiva y consumo la supera, conservar diferencia/porcentaje negativos y flag de revisión. No truncar a cero; revisar exportación, sincronía o calidad; no marcar como crítico por pérdida positiva.
- Sin medidores asociados: distinguir transformador vacío legítimo confirmado de inventario incompleto; no usar suma vacía como prueba de fraude.
- Circuito con miembros faltantes/inválidos: política estricta inicial de no reportar porcentaje completo si no se cubre toda la población. El caso de macro cero válido puede aportar energía absoluta si es coherente; si consumo > 0 se requiere revisión y no clasificar el circuito hasta resolver. Declarar explicitamente la política definitiva.

## 6. Detección automática — pendiente de criterio docente
Proponer dos parámetros obligatorios de política `loss_threshold_pct` y `consecutive_months`, con comparación `>=` y consecutividad por meses calendario. Clasificar por separado transformadores y circuitos, usando sus propios porcentajes. Un mes no evaluable rompe la racha (no demuestra continuidad). `CRITICAL` si se alcanza el umbral en K meses válidos consecutivos; `WATCH` si supera umbral sin alcanzar racha; `NORMAL` si no supera y es evaluable; `NOT_EVALUABLE` si falta información. Para fixtures usar 15% y 3 meses **solo como ejemplo**, no como requisito oficial. Umbrales de producción/entrega deben ser aprobados y registrados en la salida.

R7 llama pérdidas no técnicas al residual solicitado, pero el balance por sí mismo puede contener pérdidas técnicas, errores de medición, desfases o exportación. No afirmar hurto confirmado. Reportar detecciones como críticos según indicador R7, para investigación.

## 7. Firmas lógicas para biblioteca Java

```text
normalizeMonthlyEnergy(device, observations, window, qualityPolicy) -> MonthlyEnergy
balanceTransformer(transformer, month, macroEnergy, expectedSmartEnergies, policy) -> BalanceResult
balanceCircuit(circuit, month, expectedTransformerBalances, policy) -> BalanceResult
classifySeries(orderedMonthlyBalances, criticalityPolicy) -> ClassifiedBalance[]
```

Resultados incluyen `entity_type`, `entity_id`, `month`, `macro_kwh`, `smart_kwh`, `loss_kwh`, `loss_pct` nullable, `quality_status`, `quality_flags`, `expected_count`, `observed_count`, `classification`, `data_version`, `policy_version`. Reglas para nulos y orden estable se acuerdan en integración. Normalización puede ser módulo puro de streaming o responsabilidad del adaptador, pero debe existir una sola semántica compartida y testeada.

## 8. Precisión y paralelismo
Propuesta Java: BigDecimal o enteros de escala fija con escala basada en precisión de fuente, política de redondeo documentada, redondear para presentación al final y no antes de clasificar. Si el contrato de entrada usa double/float, definir tolerancia absoluta/relativa y orden estable o suma compensada. No usar comparación de porcentajes redondeados para criticidad. Particiones son disjuntas por transformador/mes (o bloques por dispositivo con límites correctos); reducción combina energías y flags, nunca promedios de porcentajes. Detectar duplicados de partición y faltantes antes de consolidar. Clasificar rachas únicamente después de ordenar todos los meses de cada entidad. El núcleo es determinista y no crea threads.

## Implementación Java
Usar tipos de dominio inmutables (records si la versión JDK confirmada los admite), YearMonth para el período, Instant para instantes y ZoneId para límites locales. BigDecimal creado desde representación decimal de fuente, con política explícita para divisiones no exactas; comparar criticidad sin redondeo de presentación (multiplicación cruzada cuando macro > 0). Evitar estado mutable global, parallelStream, ExecutorService e imports Ice/JDBC dentro del núcleo. Los workers distribuidos pueden usar la misma biblioteca mediante llamadas Java locales; sus DTO Slice se mapean en el borde.

## Propiedad F6
P2 entrega el JAR, contrato Java, pruebas de exactitud y comparador de resultados exportados. P3 integra y ejecuta R7 secuencialmente; P4 integra y ejecuta R7 distribuido, incluyendo particiones, despacho, workers, reducción y gestión de faltantes/duplicados en ejecución. El núcleo puede validar entradas y proporcionar funciones de agregación puras; no contiene orquestación ni modifica módulos ajenos.


## Trazabilidad F7 y frontera C8
CRC-08 (p. 11) confirma el cálculo de todos los circuitos y transformadores por mes del año piloto, comparando inyección del macromedidor contra consumo de medidores asociados. `ICalculoBalanceEnergetico` es la interfaz funcional provista por C8; `IConsultaHistorica` (C4) e `IConsultaTopologia` (C6) son requeridas. La biblioteca Java recibe datos normalizados y asociaciones como valores/iteradores definidos con consumidores; no implementa las consultas remotas, C9, ni un servicio central. Las firmas Java concretas y políticas de calidad están propuestas en T03/17, todavía sujetas a aprobación. La estimación residual no separa por sí sola pérdidas técnicas de fraude confirmado.
