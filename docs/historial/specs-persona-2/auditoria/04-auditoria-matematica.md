# 04. Auditoría matemática

## Fórmulas que aplican

Para un transformador y un mes evaluable:

- Energía Smart Meter: suma de energías mensuales normalizadas de la población esperada, una fila por medidor.
- Pérdida/residual absoluta: energía del macromedidor menos suma de Smart Meters.
- Porcentaje: 100 × residual / energía del macromedidor, solo si el denominador es positivo.

Para un circuito bajo la propuesta provisional:

- Energía inyectada: suma de energías de transformador.
- Energía consumida: suma de consumos de transformador.
- Residual: inyección total menos consumo total.
- Porcentaje: 100 × residual total / inyección total. No se promedian porcentajes de transformadores.

T07 no usa el porcentaje formateado: compara con BigDecimal sin redondear mediante 100 × lossKwh >= thresholdPct × macroKwh. Esa comparación implementa exactamente el límite inclusivo especificado.

## Oráculos manuales independientes

| Caso | Cálculo manual | Resultado esperado |
|---|---|---|
| AT-14 transformador | 450 + 350 = 800; 1000 − 800 = 200; 100 × 200 / 1000 | 800 kWh Smart, 200 kWh residual, 20 % |
| AT-15 macro cero | 0 − 0 = 0; dividir por 0 no está definido | residual 0 preservado, porcentaje nulo, ZERO_MACRO/no evaluable |
| AT-15 faltante | Se conoce 450 de los 450 + 350 esperados; no hay evidencia para el segundo sumando | no publicar suma oficial, residual ni porcentaje; INCOMPLETE, sin reemplazar el faltante por cero |
| AT-15 residual negativo | 100 − 120 | −20 kWh y −20 % preservados, REVIEW_REQUIRED; nunca NORMAL/CRITICAL |
| AT-16 circuito | 4000 − 3650 = 350; 100 × 350 / 4000 | 350 kWh y 8.75 % |
| Promedio incorrecto AT-16 | (20 % + 5 %) / 2 | 12.5 %, incorrecto: pierde la ponderación por energía |
| AT-17 racha | 20 %, 15 %, 16 % frente a threshold 15 % y K=3 | WATCH, WATCH, CRITICAL |
| AT-17 hueco | Después de CRITICAL, mes faltante/no evaluable | NOT_EVALUABLE y contador de racha a cero |
| Normalización contador AT-12 | 1120 − 1000 | 120 kWh |
| Reset explícito | (120 − 100) + (30 − 0) | 50 kWh, sin contabilizar el salto del reset |
| Rollover explícito | (1000 − 990) + 20, con módulo declarado | 30 unidades del contador |
| Potencia por intervalo | 1 kW × 20/60 h | 1/3 kWh; con DECIMAL128, aproximación decimal de 34 dígitos |

Los cinco primeros oráculos concuerdan con la implementación. En AT-16 el código agrega primero las energías y calcula un único porcentaje. La reducción usa BigDecimal; en las sumas y restas no hay redondeo binario. Las divisiones de integración no terminantes usan DECIMAL128, mientras que el porcentaje de presentación toma escala y modo de redondeo de R7Policy. El clasificador compara cantidades no redondeadas.

## Recorrido del código T05–T07

Este es el recorrido auditado en las rutinas productivas, no solo una comprobación del resultado de tests:

1. **T05, contrato y contexto:** TransformerMonthlyBalanceCalculator.java:28–45 valida entradas, evidencia de población vacía, consistencia de normalizationPolicyVersion y topología. assessTopology, líneas 165–234, contrasta transformador/circuito, conjunto de medidores esperados, asociaciones vigentes y asociación declarada en cada energía.
2. **T05, calidad y cobertura:** líneas 47–87 reúnen flags y cortan ante conflicto topológico, energía inválida, dato faltante, energía incompleta, cobertura desconocida/bajo mínimo o frontera temporal sin asignar. completePopulationCoverage, líneas 243–253, toma el mínimo de coberturas de macro y miembros, no un promedio. Una energía faltante no contribuye como cero.
3. **T05, aritmética:** líneas 88–120 suman Smart Meter en orden estable (sumSmartEnergy, líneas 255–261), restan consumo de macro y separan población vacía, macro cero y residual negativo. El negativo conserva valores con REVIEW_REQUIRED; macro cero evita dividir. BalanceMath.java:12–20 aplica escala/modo únicamente al porcentaje de presentación.
4. **T06, población y delegación:** CircuitMonthlyBalanceCalculator.java:42–91 comprueba contexto, circuito, conjunto esperado de transformadores y entradas observadas, y calcula cada transformador con el mismo T05. INVALID invalida el agregado; miembros incompletos o vacíos impiden publicar un total completo.
5. **T06, cobertura y suma:** líneas 92–120 obtienen la cobertura mínima entre transformadores, exigen cobertura mínima y población completa, suman macro y consumo antes de restar. Líneas 121–149 tratan energías negativas, macro total cero y residual negativo. No promedian porcentajes ni suman un transformador dos veces si la entrada pasa sus claves únicas.
6. **T07, serie calendarizada:** EnergyClassificationService.java:185–215 itera cada mes de firstMonth a lastMonth por entidad, crea fila incompleta para una ausencia, reinicia la racha ante no evaluable o debajo de umbral y preserva datos al reemplazar solo classification. reachesThreshold, líneas 232–235, compara cross-products sin dividir ni depender de lossPct presentado. La excepción detectada es que evaluable, líneas 218–229, no vuelve a contrastar cobertura (AUD-01).

Los recorridos de topología son correctos como validación semántica para casos acotados, pero sus búsquedas repetidas y la validación por pares tienen los riesgos de capacidad detallados en 06-rendimiento-y-escalabilidad.md.

## Recorrido del normalizador T08

- MonthlyEnergyNormalizer.normalize, líneas 30–120, deriva instantes de inicio/fin desde YearMonth y ZoneId, verifica dispositivo y asociaciones activas, clasifica estrategia/unidad, canonicaliza observaciones y despacha una sola estrategia. No consulta reloj ni fuente externa.
- toMonthlyEnergy, líneas 132–160, calcula la unión de intervalos cubiertos, limita coverage a 1, marca cobertura desconocida/incompleta y entrega energyKwh=null cuando el total no es publicable. Diferencia cero medido de falta.
- normalizeCounters, líneas 166–280, ordena por instante/fase/ID, comprueba lecturas negativas, transiciones, reset y rollover explícitos, deriva diferencias y solo asigna tramos que respetan fronteras. El primer valor establece ancla, no energía.
- normalizeEnergyIntervals y normalizePowerIntervals, líneas 282–314, rechazan magnitud energética negativa/solapamiento; integran potencia media por duración solo para intervalo válido completamente atribuible.
- normalizePowerSamples e integrateSamples, líneas 316–353 y 520–541, ordenan las muestras, exigen el gap de política y método temporal explícitos, recortan a mes/asociación e integran pares por el método declarado. La comprobación de signo dentro del bucle de pares es la excepción AUD-03.
- normalizeAggregates, líneas 355–400, acepta una fila del mes solo si es completa y existe una única asociación que cubre el mes entero. Una fila de otro mes, duplicada, incompleta o no atribuible no se replica a varias asociaciones.
- assignInterval, líneas 402–431, requiere que el intervalo no cruce el mes y tenga exactamente un propietario temporal. Si no, deja el período incompleto y no prorratea. markUnassignedSampleSegment, líneas 432–449, señala segmentos sin asociación activa. rejectOverlaps, líneas 450–474, detecta solapamientos.
- canonicalize, líneas 542–618, ordena/deduplica observaciones idénticas por identidad declarada y marca conflictos lógicos; el conteo/rechazo se propaga al resultado. La semántica real de la llave/ID aún se debe contrastar con B04.

La lógica respeta el requisito de no inventar energía bajo las políticas locales documentadas: no toma valor absoluto de deltas, no estima falta de frontera, no interpola contadores y no distribuye intervalos de energía entre meses o asociaciones. La interpolación lineal existe solo para muestras de potencia cuando el caller la declara expresamente; hasta la confirmación de B04 no puede asumirse que represente el dataset piloto.

## Casos de dominio matemático

- **Cero vs desconocido:** el dominio distingue BigDecimal.ZERO de null. Una lectura medida cero puede ser válida con cobertura suficiente; ausencia, frontera faltante y miembro faltante no se transforman en cero.
- **Denominador cero:** los calculadores conservan el residual, emiten ZERO_MACRO y lossPct nulo. El clasificador excluye el estado.
- **Residual negativo:** los calculadores conservan la diferencia y el porcentaje negativo y emiten revisión. No usan valor absoluto ni lo borran. AUD-02 es una inconsistencia en los constructores públicos, no en ese camino calculado.
- **Cobertura:** los balances completos usan mínimo de las coberturas componentes y comparan contra la política. La consolidación no promedia porcentajes. AUD-01 está en T07: el servicio no vuelve a comprobar la cobertura del balance recibido.
- **Miembros ausentes/duplicados:** las entradas rechazan duplicados de medidor y filas repetidas por clave; un miembro faltante vuelve incompleto el balance. La asociación temporal impide considerar un medidor simultáneamente asignado a dos transformadores en ventanas solapadas.
- **Redondeo/clasificación:** la presentación puede redondear porcentaje, pero la decisión de threshold usa las energías brutas. Se cubre un caso de límite decimal cuya visualización redondeada podría cambiar el resultado.
- **Topología cambiante:** T08 asigna observaciones únicamente a una asociación compatible. Energía por intervalo que cruza mes o asociación queda sin asignar; muestras de potencia pueden integrarse en segmentos solo bajo método de muestreo explícito. Un reemplazo de macromedidor dentro del mes permanece no evaluable por el contrato T05 documentado.

## Umbral, mes y estados

La comparación usa >=, por lo que igualdad alcanza threshold. Se ordena la serie por entidad y YearMonth y el recorrido calendarizado cruza diciembre/enero; un mes ausente o no evaluable rompe la secuencia. Cada transformador y circuito mantiene contador independiente. La salida reconstruye la fila conservando energías, estado y flags y cambia solo clasificación. En ningún punto el valor CRITICAL confirma fraude: indica que el residual energético superó un threshold configurable durante K meses.

Threshold, K, mínimo de cobertura, significado físico del circuito y varios estados siguen siendo política P2-R7-POLICY-01 v0.1. Que los números de prueba sean correctos no convierte esos parámetros en requisitos productivos aprobados.

## Normalización temporal y precisión

T08 calcula ventanas semiabiertas de mes con YearMonth y ZoneId explícito, y usa instantes para comparar los límites. Incluye casos de año nuevo, febrero bisiesto en America/New_York, fronteras de mes y particiones por asociación. La longitud del mes se deriva de los instantes, por lo que el diseño puede representar cambios de offset/DST. No hay un test identificado que atraviese de manera explícita un salto o repetición de hora por DST.

Contadores se diferencian; no se suman sus lecturas. Reinicios necesitan fases BEFORE_RESET/AFTER_RESET en el mismo instante. Rollovers requieren política explícita, módulo, contador dentro del módulo y cantidad declarada. No se estima el cambio durante el salto. Un decrecimiento no explicado, una frontera ausente o un intervalo no asignable deja energía desconocida/incompleta. La fórmula de rollover con count explícito es consistente para múltiples vueltas permitidas; no es defecto que el valor final pueda ser mayor que el anterior cuando hay evidencia de un wrap.

Duplicados idénticos se deduplican, contradicciones y solapamientos invalidan. Un intervalo energético que cruza frontera no se prorratea; el método explícito de potencia muestreada sí integra el tramo temporal con la forma declarada, no copia un total entre meses. Para intervalos de potencia media se usa potencia por duración. El dato real aún podría exigir otra semántica; B04 no está disponible.

## Resultado y límites

No se identificó un error aritmético en los oráculos AT-14–17 ni en los casos sintéticos numéricos de AT-12/13. Sí hay problemas de semántica de calidad y validación del estado de entrada:

1. AUD-01 hace posible declarar una alerta CRITICAL sin alcanzar cobertura mínima.
2. AUD-02 permite representar un residual negativo como balance VALID/NORMAL fuera del calculador.
3. AUD-03 omite el rechazo de una potencia negativa aislada y puede reportar la observación incorrecta en un par.

No se ejecutó el CSV histórico; no se afirma precisión ni corrección del resultado para los datos del año piloto.
