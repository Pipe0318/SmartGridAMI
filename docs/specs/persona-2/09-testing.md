# Pruebas, oráculos y validación experimental

## Estrategia
Unitarias para dominio/generador; contratos para serialización y adaptadores; integración para carga y consumidores; pruebas de carga y comparación anual en ambiente real. Casos sintéticos no sustituyen el dataset docente. La ampliación T02 ejecutó validación JUnit de fixtures y pruebas Ice contra dobles locales; no ejecutó integración con receptores reales, pruebas del simulador productivo ni pruebas comparativas. La evidencia y los límites de AT constan abajo y en 10.

## Matriz de aceptación
| ID | Caso | Resultado verificable |
|---|---|---|
| AT-01 | SM, macro y terminal con al menos dos envíos en vuelo contra stub retardado | Los tres tipos emiten; concurrencia >1 y <= límite; estados independientes |
| AT-02 | Payload válido, campo faltante, fecha inválida, ID huérfano, NaN | Siete campos R12 presentes conforme contrato aprobado; inválidos rechazados explícitamente |
| AT-03 | Inyectar cuatro eventos críticos F1, sobretensión R1 y cuatro ejemplos de reporte de campo F7 | Códigos acordados, evento en agenda y registro, coherencia de estado/lectura; reportes por contrato de campo sin lecturas ficticias |
| AT-04 | Repetir agenda con cada destino | Cada receptor recibe y procesa conforme su contrato; sin envíos cruzados; correlación por ID |
| AT-05 | Dos runs misma semilla/configuración (incluida cadencia fuente 30/60 s y perfil residencial/comercial/industrial) y uno con otra | Misma agenda lógica y payloads en los primeros; la figura 1 no fija curvas ni proporciones; el tercero cambia solo según la opción variada |
| AT-06 | Picos superiores a capacidad y cancelación | Límite de concurrencia y pendientes respetado, contabilización de no ofrecidos y cierre sin fugas |
| AT-07 | Timeout, conexión fallida, rechazo y retry configurado | Identidad estable, intentos acotados, sin falsas confirmaciones |
| AT-08 | Perfilado de CSV estructurados de topología y datagramas del año piloto | Inventario, esquema, cadencia histórica/unidades y cobertura de 12 meses; faltantes visibles. CSV está confirmado por F9, sus columnas no |
| AT-09 | Topología inválida, duplicada o huérfana | Rechazo/advertencia según política, no crear asociaciones falsas |
| AT-10 | Carga repetida e interrupción/reanudación | No duplica, manifiesto conciliado, publicación únicamente al completar; ambas arquitecturas misma versión lógica |
| AT-11 | Registros corruptos/conflictivos y lectura por lotes | Rechazos con motivo, conteos reconciliados, memoria acotada y dry-run no escribe |
| AT-12 | Contador en límites: 1000 al inicio y 1120 al siguiente inicio | 120 kWh del mes, sin sumar contadores ni doble conteo |
| AT-13 | Reset no explicado, hueco, frontera sin cobertura, intervalo duplicado | Calidad no evaluable cuando no se puede resolver; duplicado exacto no duplica energía; sin imputación silenciosa |
| AT-14 | Macro 1000, SM 450+350 | 200 kWh; 20% |
| AT-15 | Macro cero, faltante y pérdida negativa | Cero: porcentaje nulo; faltante: incompleto; 100/120: -20 kWh y -20%, flag de revisión |
| AT-16 | T1 1000/800, T2 3000/2850; variante incompleta | Circuito 4000/3650, 350 kWh, 8.75%; variante incompleta no reporta balance completo |
| AT-17 | Umbral de prueba 15%, 3 meses seguidos: 20, 15, 16; luego hueco | WATCH, WATCH, CRITICAL, NOT_EVALUABLE; racha se reinicia; no se redondea antes de comparar |
| AT-18 | Invocar núcleo desde proceso base y worker; inspección de dependencias | Misma versión de cálculo, sin red/BD/orquestador en núcleo; baseline secuencial real |
| AT-19 | Fixture conocido y pruebas de propiedades | Resultados iguales al oráculo; L = macro − consumo; agregación asociativa en valores válidos; orden de entrada no cambia resultado |
| AT-20 | Comparar resultados completos ordenados de ambas arquitecturas; omitir/duplicar una partición en prueba | Mismas llaves, valores/tolerancia, flags, clasificación y versión; falta no se declara completa, duplicado no altera total |
| AT-21 | Runs de carga y fallos iguales bajo condiciones documentadas | Se registran latencia, throughput, éxito, pérdidas y rechazos por IDs; carga ofrecida comparable |
| AT-22 | Ejecutar cálculo anual en ambas arquitecturas | Tiempo, recursos, resultados mensuales y críticos verificados; mismos límites de medición |

## Oráculos adicionales
- Para acumulados en meses consecutivos: contador en inicio enero=100, inicio febrero=220, inicio marzo=290; enero=120 kWh, febrero=70 kWh, total=190 kWh. El valor del límite se usa como ancla de ambas ventanas sin duplicar energía.
- Potencia de 2 kW constante durante 30 minutos equivale a 1 kWh si esa semántica está aprobada.
- Un medidor esperado ausente es distinto de uno presente con energía 0.
- Criticidad: con meses enero, febrero y abril sobre umbral, abril no puede completar tres meses consecutivos. Probar cambio de año y mes bisiesto.
- Reproducir `examples/r7-fixture.json` como prueba independiente; expectativas calculadas a mano, no generadas por el código bajo prueba.

## Referencia para colaborar con el protocolo experimental de P4 (F1 §2.4.6)
**Propietario:** Persona 4 diseña, implementa y dirige las pruebas comparativas en `tests/performance/` y su infraestructura. Los cuatro colaboran en ejecución y análisis. Lo siguiente es una referencia de coordinación, no un backlog de implementación para P2. P2 aporta agenda, logs, oráculos y validación; mide localmente su generador. P1 proporciona QAW; P3/P4 instrumentan sus servicios.

1. Acordar QAW y límites, recursos hardware/red, destinos y datasets; registrar CPU/RAM, nodos, versiones, almacenamiento y topología. Medir capacidad del generador contra stub; evitar que sea cuello de botella.
2. Preparar escenarios smoke (no benchmark), carga sostenida, ráfaga a distintos niveles y fallos inducidos autorizados. Elegir niveles numéricos con equipo después del piloto; usar mismos niveles, agenda/semilla y duración por arquitectura. No mezclar tráfico de ambos destinos.
3. Reiniciar/aislar estado de manera equivalente, registrar warm-up y política de cache; proponer al menos 3 repeticiones por nivel y alternar orden A/B para reducir sesgo. No incluir warm-up en métricas si no se incluye en ambos. Registrar si hay diferencias inevitables de recursos; no afirmar igualdad si no existe.
4. Instrumentar ofrecidos lógicos, intentos, confirmación de transporte, ingreso y procesamiento definitivo. Medir ventana de oferta y ventana de drenaje/timeout separadamente; esperar un corte predefinido para clasificar pendientes. Sincronizar relojes para latencia entre hosts y reportar incertidumbre; si no hay sincronía, usar mediciones locales y reconocer que no equivalen a end-to-end.
5. Exportar resultados crudos por run y resumen de latencia, throughput, tasas y recursos. Conservar datos de cada repetición, no solo promedios.

### Métricas de ingesta
Sea N = IDs lógicos ofrecidos (primer intento efectivo al transporte); P = IDs procesados correctamente al corte; R = IDs definitivamente rechazados sin éxito posterior; M = IDs sin resultado final conocido. Clasificar categorías disjuntas, N=P+R+M. `Success Rate = P/N × 100`; `Missing Rate = M/N × 100` (sin resultado observado al corte, no prueba de pérdida física); `Rejected Rate = R/N × 100`. Si N=0, tasas no evaluables. Reportar además planificados/no ofrecidos, duplicados, intentos y razones. Throughput = procesados únicos en ventana medida / segundos de dicha ventana. Para ventana de oferta, distinguir del throughput incluyendo drenaje. Latencia desde primer intento al procesamiento final si observable; reportar p50/p95/p99 y tamaño de muestra; timeouts y faltantes por separado. Nunca equiparar ACK de broker a procesamiento.

### Métricas de analítica anual
Mismo dataset, alcance, versión del núcleo y salida. Medir desde inicio de consulta/ejecución hasta resultados consolidados y disponibles, incluyendo I/O, partición y coordinación si aplican; excluir carga previa de ambos o medirla aparte. Reportar tiempo total por repetición, CPU (tiempo/uso), RAM pico, recursos de workers y coordinador, y opcionalmente I/O/red. Distinguir pico simultáneo agregado y picos individuales; no sumar picos de tiempos diferentes como si fueran simultáneos. Comparar `speedup = tiempo_monolito / tiempo_distribuido` para condiciones equivalentes y tiempos positivos; informar dispersión y limitaciones. Verificar primero exactitud por entidad/mes y clasificaciones; una ejecución incorrecta no acredita rendimiento válido.

## Evidencias para entregar al equipo (sin editar el informe global)
`run_id`, fecha, commit, versión dataset/política, configuración, hardware/red, destino, log/salida, resumen métricas y resultado de validación. Capturas reales de emisión de eventos y recepción; salida de carga y conciliación; tabla/archivo de balances comparados; aportes de exactitud y explicación de fallos propios. P4 consolida las mediciones comparativas con el equipo; P2 no implementa el harness ni asume la elaboración de gráficos globales. Conservar artefactos de pruebas sin datos sensibles ni secretos.

## T14 — evidencia local de perfiles y manifiestos

**Focal ejecutada:** `mvn -f src/simulador-ami/pom.xml '-Dtest=T14RunConfigurationTest,T14SimulationRunExecutorTest,T14AttemptMetricsTest' test` → BUILD SUCCESS, 9 pruebas, 0 fallos, errores u omitidas. La coma del selector requiere argumento quoted bajo PowerShell.

`T14RunConfigurationTest` valida configuración externa REPLAY/BURST/FAILURE_INJECTION, rechaza valores inválidos, claves desconocidas, conteos negativos y selectores sintéticos faltantes/ACK. `T14SimulationRunExecutorTest` usa una topología pequeña y factories caller-owned para el recorrido topología→generadores T10/T11→runner→adapter de prueba. Dos replays con misma semilla/configuración y run IDs diferentes, y un BURST, producen el mismo contenido por dispositivo/secuencia. Oráculo independiente: el acumulado mensual sintético se compara contra potencia previa × 30/3600 y se prueba que TAMPER no altera la potencia; el reporte de campo se mantiene como payload de terminal separado. Prueba fault injection selecciona timeout por dispositivo/secuencia: métricas contabilizan timeout aparte de ACK, no hacen retry y el stream deja de emitir después del fallo. Prueba de cancelación sincroniza con latch, interrumpe coordinator/worker y verifica cierre del adapter e interrupción propagada; no depende del tiempo de procesamiento.

`T14AttemptMetricsTest` produce los siete outcomes T13 frente a un ring con capacidad 2; verifica conteos de vida por outcome, duración agregada, evicciones y desglose por ID. El ring guarda los dos últimos registros, pero las métricas cuentan los siete intentos. La agregación tiene un límite configurable de claves de dispositivo; al excederlo, los totales globales siguen exactos y `untrackedDeviceAttempts` visibiliza lo que falta en el desglose por ID.

| Criterio | Evidencia | Estado de este módulo |
|---|---|---|
| AT-05 replay determinista | `T14SimulationRunExecutorTest` repite streams por semilla y compara los payloads por orden propio del dispositivo; REPLAY y BURST conservan los payloads aunque cambia runId | Verificado con fixture sintético y callback puro; parcial integral mientras los planes caller-owned y receptores aprobados no se fijen |
| AT-06 límites/cancelación | T12 conserva pruebas de worker/pendientes/contrapresión; T14 comprueba que el executor cierre su adapter en cancelación | Verificado localmente; no es medición de capacidad |
| AT-07 resultados de transporte | selector exacto sintético verifica timeout ambiguo sin retry; T13 cubre loopback provisional de timeout/rechazo/conexión/protocolo | Parcial: falta semántica aprobada y política de idempotencia/retry |
| AT-21 métricas de carga/fallos | `RunManifest`, agregación global y por dispositivo, burst sin pacing de pared y outcomes sintéticos diferenciados | Instrumentación local; AT-21 integral pendiente de condiciones, hardware/red y receptores comunes; comparativo es de P4 |

Esta evidencia no convierte ACK en persistencia ni permite concluir entrega durable. `RunManifest` solo retorna tras terminación normal. Si el coordinator se interrumpe, el adapter se cierra y se propaga `InterruptedException`; no existe manifiesto parcial de cancelación. `scenario.id` es caller-owned y no contiene el cuerpo del plan ni de MeasurementProfile: reproducirlo requiere conservar las referencias/versiones del caller. La verificación integral terminó `BUILD SUCCESS`: Surefire 56 y Failsafe 15, total 71; 0 fallos, 0 errores y 0 omitidas, confirmados en los reportes XML.

## Evidencia documental de T03 — política R7

`17-politica-analitica-r7.md` presenta oráculos sintéticos revisados por aritmética independiente, reglas para los cuatro formatos posibles, estados de calidad y clasificación configurable. Esta revisión acredita consistencia de los ejemplos documentados; no ejecuta AT-12–20 ni implementa el normalizador/calculador. AT-12/13 siguen pendientes de observaciones/dataset real; AT-14–16 quedan con oráculos matemáticos propuestos; AT-17 conserva valores de umbral/racha solo para ejemplo; AT-18–20 requieren código y/o consumidores externos. Ninguno de esos AT se marca como aprobado por T03.

## Evidencia de ejecución T05 — balance mensual por transformador

La clase `TransformerMonthlyBalanceCalculatorTest` ejercita el cálculo puro con fixtures/oráculos sintéticos existentes de T04 y parámetros de política explícitos. La ejecución `mvn -f src/analitica-comun/pom.xml clean verify` del 2026-11-28 registró 18 pruebas nuevas de T05, además de las 19 previas de smoke, dominio y fixtures: total 37, 0 fallidas, 0 errores y 0 omitidas. Los reportes Surefire registran por clase: `BootstrapSmokeTest` 1, `R7DomainTest` 15, `SyntheticR7FixtureTest` 3 y `TransformerMonthlyBalanceCalculatorTest` 18.

| Criterio | Evidencia ejecutada | Estado local / límite |
|---|---|---|
| AT-14 | Fixture `at-14-transformer-balance.properties`: macro 1000 kWh; Smart Meters 450 + 350 kWh; resultado comprobado 800 kWh consumidos, 200 kWh de pérdida y 20% | Verificado en el cálculo local por transformador; entradas sintéticas y política provisional |
| AT-15: macro cero | Fixture de calidad; 0/0 conserva residual 0 y porcentaje nulo, con `ZERO_MACRO_INPUT` | Verificado bajo política provisional |
| AT-15: dato faltante | 2 Smart Meters esperados, 1 observado; estado `INCOMPLETE`, sin totales publicados ni imputación a cero | Verificado bajo política provisional |
| AT-15: residual negativo | 100/120 produce −20 kWh y −20%, con `REVIEW_REQUIRED` y `NEGATIVE_RESIDUAL` | Verificado bajo política provisional |

Casos adicionales cubren cero medido distinto de faltante, cobertura bajo mínimo y desconocida, energía inválida, topología inconsistente/fuera del mes, cambio de asociación de macromedidor, versiones/períodos incompatibles, población vacía confirmada/no confirmada, escala/redondeo explícitos y llamadas independientes concurrentes. El único paralelismo está en una prueba controlada; el núcleo no crea ejecutores ni coordina concurrencia. AT-14/15 quedan satisfechos para esta ejecución local con los oráculos disponibles, no constituyen aprobación externa de la política. Al cierre de T05, AT-16 seguía pendiente de T06; AT-17 sigue pendiente de T07.

## Evidencia de ejecución T06 — balance mensual por circuito

`CircuitMonthlyBalanceCalculatorTest` reutiliza `at-16-circuit-balance.properties`, el fixture sintético de T04, y verifica tanto el caso completo como la variante incompleta. `CircuitMonthlyBalanceCalculator` delega los balances de miembros a T05 y consolida los resultados; el oráculo esperado se mantiene en el fixture.

| Criterio | Esperado por fixture/política | Resultado ejecutado |
|---|---|---|
| AT-16 completo | 4.000 kWh macro; 3.650 kWh Smart; 350 kWh pérdida; 8,75% | Coincide; estado `VALID`, clasificación `NOT_EVALUABLE` |
| Evitar promedio incorrecto | Los transformadores dan 20% y 5%; su promedio incorrecto sería 12,5% | El cálculo retorna 8,75%, calculado sobre las energías agregadas |
| AT-16 incompleto | 2 transformadores esperados, 1 observado; no balance completo | `INCOMPLETE`, flag `MISSING_EXPECTED_TRANSFORMER`, totales nulos |

Los otros 16 casos cubren estados incompletos e inválidos de miembros, entradas/transformadores duplicados, pertenencia topológica errónea, circuito sin transformadores, macro cero, pérdida negativa, residual negativo de un miembro compensado por otro, cambios temporales de asociación, períodos/versiones de normalización y el sobre `R7Request`, cobertura insuficiente, escala/redondeo explícitos, orden de entrada y llamadas concurrentes independientes. Se conservan todas las flags de calidad y la clasificación queda `NOT_EVALUABLE`. La flag nueva `MISSING_EXPECTED_TRANSFORMER` se agregó al final del enum para no desplazar los ordinales existentes; los consumidores deben usar nombres simbólicos y revisar el cambio antes de congelar el contrato.

`mvn -f src/analitica-comun/pom.xml clean verify` ejecuta Surefire con 55 pruebas en total (37 anteriores y 18 de T06), sin fallos ni omitidas, según la verificación registrada en `10-pendientes-trazabilidad.md`. AT-16 queda verificado localmente con datos sintéticos y la política provisional; la fórmula de circuito y su frontera física siguen pendientes de aprobación externa.

## Evidencia de ejecución T07 — clasificación energética y rachas

`EnergyClassificationService.classify(R7Result, R7Request)` clasifica por separado las series de transformadores y circuitos usando el mismo algoritmo cronológico. El request aporta la política, población topológica, rango y versiones esperadas. El servicio retorna un nuevo `R7Result`; conserva energías, estados y flags de las filas originales. Para cada entidad de la topología materializa todos los meses del rango; un mes faltante queda `INCOMPLETE`/`NOT_EVALUABLE` con `COVERAGE_UNKNOWN` y reinicia la racha. Las filas ajenas a la topología y los sobres con versiones incompatibles se rechazan.

El fixture `at-17-energy-classification.properties` está marcado sintético. Su oráculo independiente usa umbral `15%` y racha `3` únicamente como parámetros de prueba: octubre 2025 `20%` → `WATCH`; noviembre `15%` → `WATCH`; diciembre `16%` → `CRITICAL`; enero 2026 ausente → `NOT_EVALUABLE`; febrero `18%` → `WATCH`; marzo `14%` → `NORMAL`; abril `15%` → `WATCH`. La secuencia verifica igualdad inclusiva, continuidad diciembre–enero cuando ambos meses son evaluables, hueco, reinicio y retorno a normal.

| Criterio | Evidencia | Resultado |
|---|---|---|
| AT-17: `20, 15, 16` con hueco posterior | Fixture independiente; secuencia probada tanto para transformador como para circuito | `WATCH, WATCH, CRITICAL, NOT_EVALUABLE`; la serie se reinicia y el siguiente mes alto es `WATCH` |
| Umbral inferior/igual/superior y duración exacta/mayor | Casos JUnit con valores bajo, igual y sobre el umbral; K=3 y cuatro meses consecutivos | Bajo → `NORMAL`; igualdad se cuenta; K y meses posteriores → `CRITICAL` |
| Interrupción, año, faltantes e inválidos | Casos para mes normal, diciembre/enero, mes ausente, `INCOMPLETE`, `INVALID`, macro cero y residual negativo | Los periodos no evaluables nunca se vuelven normales/críticos y rompen rachas |
| Precisión del límite | Macro `3`, pérdida `1`, porcentaje presentado `33.333333%`, umbral `33.3333333%` | `CRITICAL` con K=1 porque `100 >= 99.9999999`; no se usa el porcentaje redondeado |
| Identidad/versiones/orden/estado compartido | Duplicados y entidades topológicas ajenas rechazados; versiones de datos, política, topología y normalización comprobadas; orden permutado; 20 llamadas concurrentes | Rechazo determinista, mismo resultado y sin modificación de balances originales |

`mvn -f src/analitica-comun/pom.xml clean verify` finalizó `BUILD SUCCESS`: 72 pruebas totales, 0 fallidas, 0 errores y 0 omitidas. Las 55 pruebas de T00/T04–T06 siguen pasando. Surefire: smoke 1, dominio 15, fixtures 3, T05 18, T06 18 y T07 17. El JAR contiene 40 clases productivas y cero entradas de pruebas, fixtures, Ice o JUnit. El árbol de dependencias de compilación no contiene dependencias externas; JUnit permanece en alcance de pruebas. La inspección confirma que el clasificador no añade paralelismo ni dependencias de infraestructura.

AT-17 queda verificado localmente con datos sintéticos bajo P2-R7-POLICY-01 v0.1. No quedan aprobados el umbral/duración oficiales ni el contrato público Java; la clasificación es un indicador R7 y no prueba definitiva de fraude.

Preferir JUnit en la versión del repo; no agregar otro framework sin coordinación.

## Pruebas Java/Ice adicionales

| ID | Preparación y acción | Aceptación |
|---|---|---|
| AT-23 | Compilar bindings del Slice acordado y enviar R12 a servidor Ice de prueba en proceso separado; repetir con cada receptor | Los siete campos, eventos, IDs y unidades llegan sin alteración; se verifica endpoint/proxy y compatibilidad de versiones |
| AT-24 | Simular timeout, desconexión y respuesta perdida con los modos acordados; repetir evento con identidad estable cuando la política lo permita | Recursos acotados, resultado ambiguo registrado, no se marca procesado sin evidencia; deduplicación y retry verificados según contrato receptor |
| AT-25 | Solicitar a responsables externos construir sus arquitecturas usando mismo artefacto Java R7; ejecutar fixture y revisar grafo de dependencias y ejecución | Mismo resultado y versión, núcleo sin Ice/IO/concurrencia; baseline secuencial y distribuido conforme al deployment |

Estas pruebas son nuevas y no han sido ejecutadas. El stub no sustituye la validación de receptores reales.

## Pruebas de inicialización — gate T00 (ver registro de ejecución en 13)
| ID | Preparación y acción | Aceptación |
|---|---|---|
| AT-26 | Revisar el árbol y `git status` | Solo rutas propias creadas; directorios vacíos versionables mediante README o marcador; diff e inventario sin cambios ajenos, incluidos archivos nuevos; no se versionan secretos/datos masivos |
| AT-27 | Ejecutar builds locales independientes y smoke tests Java del simulador y R7; verificar dependencias y herramienta Slice | Ambos módulos compilan y ejecutan sus pruebas mínimas; versión JDK, Ice y compilador registrada, prueba de generación Slice aislada si es necesaria; R7 sin dependencia Ice; comandos y salida reales conservados |
| AT-28 | Repetir preparación sobre el árbol inicial, probar instrucciones desde checkout limpio cuando sea posible | Sin duplicados ni cambios destructivos; build reproducible con toolchain fijada; README propios identifican responsabilidades y comandos; no se crean ni editan archivos ajenos, incluidos placeholders |
Si no se dispone de toolchain compatible, registrar T00 como parcial y no avanzar a implementación funcional hasta completar el gate. No simular resultados de pruebas.

Las pruebas con receptores reales o ejecución anual dual son gates de integración coordinados: Persona 2 aporta datos, adaptadores, oráculos y verifica salidas, pero no crea ni modifica los consumidores. Si faltan, registrar dependencia externa; los stubs propios solo acreditan pruebas locales.

## Clasificación de aceptación y dueño F6
- Local P2: AT-01–03,05–07,09,11–17,19,26–28; AT-08,10 con fuente/destino autorizados; AT-23–24 en stub propio.
- Coordinada: AT-04,18,20,25 y parte real de AT-23–24 (receptores, integración R7 y deduplicación son P3/P4). AT-10 incluye verificación externa de versión por P3/P4. No implementar pruebas de particiones en código ajeno; verificar resultados exportados o solicitar a P4 su evidencia.
- Comparativa dirigida por P4: AT-21–22. P2 contribuye con capacidad local del generador, perfiles, oráculos, ejecución coordinada y análisis de exactitud. No es propietario de `tests/performance/`.
AT-26–27 acreditados por T00; AT-28 parcial respecto a checkout limpio, ver 13. AT-01–25 no están acreditados en su totalidad; las pruebas T02 aportan evidencia parcial en AT-02/03/23–24, detallada abajo. Si no existen consumidores, marcar el tramo externo pendiente y conservar el estado de pruebas locales.


## Subcasos F7 (extensiones de AT existentes)
- AT-02a: aceptar `2026-01-15 15:00:00`, rechazar día imposible y formato ISO con offset en el campo lógico R12; probar conversión reversible según zona acordada. El formato de logs no se restringe.
- AT-03a: emisión de sobretensión y reportes de campo de los cuatro ejemplos F7, catálogo parametrizado y sin inventar medidas eléctricas; stub distingue ambos canales. AT-23 verifica mapeo Ice cuando se apruebe.
- AT-21/22 (coordinados): QAW F7 pp. 17–19 siguen siendo objetivos propuestos: 99% procesado y persistido en ≤10 s desde recepción bajo carga objetivo, detección de falla ≤15 s y recuperación ≤60 s sin pérdida de confirmados, ≥95% solicitudes mensuales en <30 s sin interrumpir telemetría. F9 añade contexto de 800.000/2.000.000 dispositivos, transmisión cada 30/60 s y 15–25 millones diarios, cuya inconsistencia no se ha resuelto. P4 mide backend y P1 confirma objetivos; P2 ofrece configuraciones/perfiles y evidencia propia, no afirma cumplimiento. La cifra de población no se convierte en número de hilos, carga obligatoria ni capacidad demostrada.

## Contexto de escala y control experimental F9
Los runs deben registrar dispositivos activos por perfil, cadencia configurada, tasa ofrecida, duración, destino, población simulada y hardware. Los escenarios fuente-alineados incluyen 30 y 60 segundos; otros intervalos deben declararse como desviación experimental. El contexto de 800.000 a 2.000.000 de medidores y 120 circuitos/miles de transformadores no obliga a reproducir toda la ciudad en una máquina. El volumen contextual de 15–25 millones diarios y el cálculo derivado de la cadencia se mantienen como discrepancia abierta; no modificar los oráculos ni afirmar AT-21/22 con base en la aritmética conceptual.

## Evidencia de ampliación T02 — 2026-11-28

| Criterio | Evidencia local | Alcance que sigue pendiente |
|---|---|---|
| AT-02 | `ContractFixtureValidatorTest`: campos R12 exactos, tipos, IDs/metadatos, secuencia, formato/calendario estricto, enum, finitud/rangos provisionales, reportes separados y motivos de rechazo; fixtures válidos e inválidos ejecutados | Parcial: no comprueba ID huérfano contra topología ni contrato ya aprobado; las reglas siguen siendo propuesta |
| AT-03 | Se enviaron por Ice los siete códigos candidatos y cuatro tipos de reporte a dobles de prueba | Parcial: no prueba agenda/estado del simulador, umbrales eléctricos ni código aprobado; no hay clasificación operativa |
| AT-23 | Bindings generados por Maven, compilados y ejercitados sobre TCP loopback, puertos del SO, dos Communicator, proxy con collocation desactivado y `Current.con` no nulo en cada servant | Parcial: el servidor está en el mismo proceso JVM y no son los receptores de P3/P4; AT-23 completo requiere contrato acordado y pruebas con receptores según entorno |
| AT-24 | Pruebas locales observan `InvocationTimeoutException`, conexión a servidor detenido y recibos de estados provisionales | Parcial: no verifica retry/deduplicación aprobados ni respuesta perdida tras efecto remoto |

`mvn -f src/simulador-ami/pom.xml clean verify` terminó `BUILD SUCCESS`. Surefire: `BootstrapSmokeTest` 1 y `ContractFixtureValidatorTest` 13; total 14, 0 failures, 0 errors, 0 skipped. Failsafe: `IceContractIT` 6, 0 failures, 0 errors, 0 skipped. No hubo pruebas omitidas. El build creó el JAR de módulo y el chequeo de su contenido encontró cero bindings/propuestas o clases de test.


## Evidencia de ejecucion T08 — normalizacion mensual historica (2026-11-28)

**Estado:** implementacion y verificacion local sobre semanticas de fuente explicitas y fixtures sinteticos. T08 permanece parcial en el backlog: B04 (CSV real y su semantica) y el baseline secuencial/distribuido de AT-18 requieren evidencia externa de P3/P4. P2 no invento columnas ni afirmo compatibilidad con el dataset docente.

**API:** `MonthlyEnergyNormalizer.normalize(NormalizationRequest)` trabaja con una sola identidad de dispositivo y un `YearMonth`; la entrada inmutable incluye `DataVersion`, `ZoneId`, instantanea/version de topologia, `R7Policy`, estrategia/unidad/version de normalizacion y una lista acotada de observaciones, incluidos los anclajes de frontera necesarios. El resultado incluye versiones, filas `MonthlyEnergy` por asociacion, cobertura, estado, flags, rechazos y conteos. El normalizador no retiene estado entre llamadas ni conoce archivos, bases de datos, transporte o ejecucion.

**Estrategias verificadas:** contador acumulado por diferencias entre lecturas (nunca suma registros); energia por intervalos unicos completamente contenidos y asociados; potencia media por `kW x horas`; muestras de potencia mediante integracion `LEFT_HOLD` o lineal solo con metodo y gap maximo explicitos; agregado mensual solo si se declara completo y la asociacion cubre el mes entero. Wh/W a kWh/kW se convierten sin perdida decimal. Integracion no terminante usa `MathContext.DECIMAL128`. Los segmentos de muestras se integran segun la curva explicita en limites de mes/asociacion; no se extrapola fuera del intervalo entre muestras.

**Entradas y oraculos independientes:** `at-12-13-monthly-normalization.properties` y `r7-normalization-end-to-end.properties` estan declarados sinteticos. AT-12: contador `1000` al inicio de enero y `1120` al inicio de febrero -> `120 kWh`, cobertura `1`. Casos adicionales: cero medido, diciembre/enero, febrero bisiesto en `America/New_York`, datos desordenados, duplicado identico/conflictivo, falta de frontera, decremento sin prueba, reset explicito segmentado (`(120-100)+(30-0)=50 kWh`), rollover con modulo declarado (`1000-990+20=30 kWh`), cruce de mes/asociacion, solapamiento, negativos, unidad incompatible, agregado incompleto, cadencia excedida y metodos `LEFT_HOLD`/lineal, dispositivo separado e integracion DECIMAL128 (`1 kW x 20 min = 0.3333333333333333333333333333333333 kWh`).

**Flujo integral:** los agregados sinteticos de `1000 kWh` macro y `800 kWh` Smart Meter se normalizan y se pasan por las APIs existentes de T05, T06 y T07. Oraculo independiente: perdida por transformador y circuito `200 kWh`, porcentaje `20%`; con umbral `15%` y K=1 unicamente como politica del fixture, ambas clasificaciones resultan `CRITICAL`. No se duplicaron los algoritmos de balance ni clasificacion.

| Criterio | Evidencia ejecutada | Estado demostrable |
|---|---|---|
| AT-12 | JUnit `at12UsesCounterDifferencesAtExactMonthBoundaries`; fixture de frontera exacta | Verificado localmente con fixture sintetico; no valida fuente docente |
| AT-13 | Reset/decremento, cobertura/frontera, duplicado exacto/conflictivo, intervalo solapado, falta sin imputacion | Verificado para estos casos sinteticos; semantica real de resets/cadencia sigue pendiente de B04 |
| AT-18 | Aislamiento de compilacion del nucleo y prueba extremo a extremo en la misma biblioteca | Solo evidencia local; baseline en procesos/arquitecturas P3/P4 no ejecutado |
| AT-19 | Oraculos fixture independientes, particion por dispositivo, orden determinista, anos/fronteras y flujo T05-T07 | Verificado localmente para los casos incluidos; no representa validacion anual real |

**Verificacion real:** `mvn -f src/analitica-comun/pom.xml clean verify` termino `BUILD SUCCESS` con 94 pruebas totales: smoke 1, T06 18, T07 17, T08 22, dominio 15, fixtures 3 y T05 18; 0 fallidas, 0 errores y 0 omitidas. Los 7 reportes Surefire XML concuerdan. El JAR productivo, grafo de dependencias, escaneo de infraestructura y auditoria Git se registran en `10-pendientes-trazabilidad.md`.

## Evidencia de remediación REM-01 — AUD-01 a AUD-04 (2026-11-28)

Se conservaron las pruebas existentes y se agregaron regresiones sin deshabilitar ni relajar aserciones.

| Hallazgo | Regresión y fallo observado antes de la corrección | Verificación focalizada posterior |
|---|---|---|
| AUD-01 | `EnergyClassificationServiceTest#minimumCoverageIsRequiredForTransformerAndCircuitClassificationAndResetsStreaks`: `BUILD FAILURE`; cobertura `0.89` fue `WATCH` y extendió la racha. | `EnergyClassificationServiceTest`: 18 pruebas, 0 fallidas, 0 errores, 0 omitidas. Comprueba bajo/igual/sobre mínimo, desconocida, transformador/circuito y reinicio. |
| AUD-02 | `R7DomainTest`: `BUILD FAILURE`, 2 métodos; ambos modelos públicos admitían estado contradictorio `VALID/NORMAL` para residual negativo y macro cero negativo sin flag requerida. | `R7DomainTest`, `TransformerMonthlyBalanceCalculatorTest`, `CircuitMonthlyBalanceCalculatorTest`: 52 pruebas, 0 fallidas, 0 errores, 0 omitidas. La prueba de transformador se repitió después de reforzar flags: 18 pruebas, 0 fallidas, 0 errores, 0 omitidas. |
| AUD-03 | `MonthlyEnergyNormalizerTest#negativePowerSamplesAreRejectedByTheirOwnRecordBeforePairIntegration`: `BUILD FAILURE`; muestra negativa aislada produjo `INCOMPLETE` en lugar de `INVALID` con rechazo exacto. | `MonthlyEnergyNormalizerTest`: 23 pruebas, 0 fallidas, 0 errores, 0 omitidas. Casos de negativa aislada, lado izquierdo/derecho y consecutivas. |
| AUD-04 | `R7DomainTest#recommendedRequestPathMustRejectPartitionsFromDifferentDataVersions`: `BUILD FAILURE`; no había ruta de construcción que recibiera sobres y comprobara procedencia; el request de filas aplanadas no podía detectar la mezcla. | `R7DomainTest,MonthlyEnergyNormalizerTest`: 42 pruebas, 0 fallidas, 0 errores, 0 omitidas. Incluye versiones iguales/diferentes y topología, política, período, token ausente, alterado y datos sin procedencia. |

El registro íntegro de causa raíz, cambios, impacto y límites se encuentra en `auditoria/09-remediacion-funcional.md`. La verificación limpia final posterior a REM-01 terminó `BUILD SUCCESS`: 100 pruebas (94 anteriores + 6 nuevas), 0 fallidas, 0 errores y 0 omitidas. El desglose Surefire, JAR, API pública, árbol de dependencias y límites de propiedad están en `10-pendientes-trazabilidad.md`.

## Evidencia de remediación REM-02 — PERF-01 a PERF-05 (2026-11-28)

Las optimizaciones se verificaron una por una. Los oráculos topológicos y de intervalos son independientes del algoritmo optimizado; los casos de pertenencia conservaron los mismos rechazos antes y después, y la mejora se demuestra por estructuras/recorridos del código, sin afirmar tiempos ni consumo de memoria medidos.

| Optimización | Evidencia previa y focalizada posterior |
|---|---|
| PERF-01 | Antes: `TopologyValidationEquivalenceTest` pasó 3 casos con la validación por pares. Después: la misma suite pasó 3 casos contra el oráculo independiente (400 snapshots generados con semilla fija y topología dispersa de 2.500 asociaciones); `R7DomainTest` también pasó. |
| PERF-02 | Antes: la prueba de contrato falló porque `R7Request` no exponía un índice reutilizable. Después: `TopologyIndexReuseTest` pasó 3 casos, incluido contraste independiente de 500 ventanas sobre 900 asociaciones temporales; las suites de normalización, balances y clasificación pasaron con el índice compartido. |
| PERF-03 | Antes: solo existían las rutas por `R7Request`/`R7Result` que materializan filas y series del rango; no había un contrato incremental que conservara el contexto. Se usó el flujo integral como oráculo funcional. Después: `R7PartitionProcessingTest` pasó 4 casos: igualdad integral/particionado, orden de entrada, versiones incompatibles/procedencia ausente, hueco mensual y 24 cálculos concurrentes independientes. |
| PERF-04 | Antes: el oráculo de pares pasó 3 casos con el detector cuadrático. Después: la misma suite pasó 3 casos con barrido, incluyendo componentes anidados/en cadena, orden aleatorio y 1.200 intervalos generados con semilla fija; también pasaron las 23 pruebas existentes de normalización. |
| PERF-05 | Antes y después: `BalanceInputMembershipTest` pasó 2 casos semánticos (5.000 Smart Meters esperados y 2.500 transformadores esperados), incluyendo duplicados, entradas inesperadas, inmutabilidad y orden. El cambio reemplaza `List.contains` repetido por una sola construcción de `HashSet`. |

**Verificación limpia:** `mvn -f src/analitica-comun/pom.xml clean verify` — `BUILD SUCCESS`, 115 pruebas; 0 fallidas, 0 errores y 0 omitidas. Las 100 anteriores siguen incluidas y se agregaron 15: `BalanceInputMembershipTest` (2), `MonthlyEnergyOverlapSweepTest` (3), `R7PartitionProcessingTest` (4), `TopologyIndexReuseTest` (3) y `TopologyValidationEquivalenceTest` (3). El informe `auditoria/10-remediacion-rendimiento.md` contiene el desglose final.

La clasificación batch conserva la lógica de REM-01 (cobertura conocida y suficiente, pérdidas negativas de revisión y `BigDecimal` sin redondeo previo). Las pruebas de precisión decimal y concurrencia existentes siguen en las suites normales. El detalle de complejidad, coste estructural de memoria, API, impacto P3/P4 y limitaciones está en `auditoria/10-remediacion-rendimiento.md`. No se ejecutaron benchmarks comparativos monolito/distribuido.

## Evidencia de REM-03 — documentación y cierre local R7 (2026-11-29)

Se preservaron las 115 pruebas anteriores. REM-03 añadió `MonthlyEnergyNormalizerTest#springForwardAndFallBackUseActualElapsedHoursForMonthlyEnergyAndCoverage` y `R7IntegrationGuideExampleTest#completePublishedIntegrationExampleCompilesAndRuns`. La prueba existente `R7PartitionProcessingTest#processingRejectsMissingProvenanceAndEveryIncompatibleEnvelopeField` también incorpora asserts para la misma partición enviada dos veces y para una población Smart Meter incompleta que debe quedar `INCOMPLETE`, con flag `MISSING_EXPECTED_SMART_METER` y clasificación `NOT_EVALUABLE`.

**Verificación limpia real:**

```text
mvn -f src/analitica-comun/pom.xml clean verify
BUILD SUCCESS
Tests run: 117, Failures: 0, Errors: 0, Skipped: 0
```

Surefire incluye `BootstrapSmokeTest` 1, `BalanceInputMembershipTest` 2, `CircuitMonthlyBalanceCalculatorTest` 18, `EnergyClassificationServiceTest` 18, `MonthlyEnergyNormalizerTest` 24, `MonthlyEnergyOverlapSweepTest` 3, `R7DomainTest` 19, `R7IntegrationGuideExampleTest` 1, `R7PartitionProcessingTest` 4, `SyntheticR7FixtureTest` 3, `TopologyIndexReuseTest` 3, `TopologyValidationEquivalenceTest` 3 y `TransformerMonthlyBalanceCalculatorTest` 18: total 117, sin skips.

La regresión DST evalúa las fronteras reales de marzo y noviembre de 2024 en `America/New_York`: 743 y 721 horas transcurridas, respectivamente; energía y cobertura se conservan a partir de contadores sintéticos en las fronteras. Los oráculos AT-14/16 ya comprueban conservación energética de transformador/circuito. Las pruebas de equivalencia y semillas reproducibles de topología/solapamientos, precisión decimal, entrada desordenada, límites de clasificación, procedencia/versiones, meses faltantes, concurrencia y estructuras inmutables permanecen en sus suites y se ejecutaron en el mismo build.

**Estado de aceptación:** AUD-05 cierra documentación local; matriz actualizada en `auditoria/13-matriz-cierre-hallazgos.md`. El Quality Gate local queda APTO para continuar hacia T09. Quality Gate integral sigue abierto por B04/B05, revisión e integración de P3/P4 y aceptación de AT-18/AT-19; no se declara aprobación externa ni se inicia T09. Ver `auditoria/14-veredicto-local-r7.md`.

## Inicio T09 — evidencia de dominio topológico (2026-11-29)

### Alcance y separación de aceptación

La fila T09 vigente asigna modelado de topología, dispositivos y validación de IDs con dependencia T01/T02 y aceptación AT-01–02. `TopologySnapshotTest` cubre el inventario y las asociaciones; no implementa generación R12, ejecución simultánea ni transporte. AT-01 completo exige emisiones de Smart Meter, macromedidor y terminal con más de una operación en vuelo y estados independientes; queda para T10/T12. AT-02 completo exige el payload R12 y su validación frente a topología bajo contrato aprobado; el validador de fixtures sigue en source set de pruebas y no se declara integración productiva.

### Evidencia reproducible

- Línea base previa a cambios: `mvn -f src/simulador-ami/pom.xml clean verify` terminó `BUILD SUCCESS`, con 14 pruebas Surefire (1 bootstrap y 13 de fixtures) y 6 Failsafe loopback; total 20, cero fallos/errores/omitidas.
- Regresión antes del código: `mvn -f src/simulador-ami/pom.xml -Dtest=TopologySnapshotTest test` terminó con código 1 en `testCompile`, porque aún no existían `EntityId`, modelos de dominio, `TopologySnapshot` ni `TopologyValidationException`; no se ejecutaron pruebas JUnit en esa invocación.
- Tras implementar el dominio: el mismo comando focalizado terminó `BUILD SUCCESS`, 6 pruebas ejecutadas, cero fallos/errores/omitidas.
- Las seis pruebas cubren orden canónico e inmutabilidad, colisiones por tipo, IDs parentales huérfanos, asociación R12 inexistente/mal asociada en Smart Meter y macromedidor, terminal como identidad independiente, y la validación local de `EntityId` (incluida la cota candidata de 128 puntos de código).

Verificación limpia final: simulador `BUILD SUCCESS`, 20 pruebas Surefire (14 anteriores + 6 nuevas) y 6 Failsafe, 26 en total, cero fallos/errores/omitidas; analitica-comun `BUILD SUCCESS`, 117 pruebas, cero fallos/errores/omitidas. La verificación independiente de dependencias, JAR y API pública queda registrada en `10-pendientes-trazabilidad.md`. La propuesta Slice continúa en `src/test/slice/proposal`; no se la promueve.

## Inicio T10 — generación sintética determinista (2026-11-29)

### Alcance y comportamiento

T10 en `08-tasks.md` depende de T09 y referencia AT-02/05. `TelemetryGenerator` consulta el medidor en `TopologySnapshot` y produce un `Iterator<TelemetryReading>` por dispositivo. `GenerationRequest` obliga a declarar semilla, instante inicial, zona, cadencia, cantidad, energía inicial y código de evento. El perfil eléctrico es una función pura que recibe una semilla derivada estable por tipo/ID/ordinal, timestamp y categoría residencial/comercial/industrial. No hay valores o curvas por defecto y no se generan reportes terminales ni eventos agenda (T11).

`TelemetryReading` tiene siete componentes correspondientes a los campos lógicos R12 y comprueba el calendario estricto del timestamp F7. La muestra inicial conserva la energía inicial; para cada muestra siguiente se integra la potencia anterior durante el intervalo, `P_kW × duración_h`, con DECIMAL128. Esta retención de orden cero y la unidad kW son supuestos sintéticos locales, derivados de la propuesta T02 v0.1, no aprobaciones. La función de perfil suministrada debe ser pura respecto de su contexto para asegurar reproducción. Potencia firmada se integra con signo; no se aplica clamp ni se definen aún límites o regla oficial del contador.

### Evidencia reproducible

- Regresión antes de implementar T10: `mvn -f src/simulador-ami/pom.xml -Dtest=TelemetryGeneratorTest test` terminó con código 1 durante `testCompile`, porque `TelemetryGenerator` y `TelemetryReading` aún no existían; no se ejecutaron pruebas JUnit.
- Después de implementar el API y las correcciones de compilación de la prueba: el mismo comando terminó `BUILD SUCCESS`, 9 pruebas, cero fallos/errores/omitidas.
- Las pruebas cubren payload Java de siete componentes para Smart Meter y macromedidor, IDs resueltos desde topología, energía acumulada con oráculo BigDecimal independiente, repetición para misma semilla/perfil/cadencia, diferencias controladas por semilla, perfil y cadencia, las tres categorías con valores sintéticos de prueba, independencia del orden entre dispositivos, cantidad cero/límites de configuración e invalidación de fecha imposible.

### Criterios y límites

AT-05 tiene evidencia del núcleo por dispositivo: la misma solicitud y perfil puro repiten resultados; cambios de perfil, semilla o cadencia afectan sus campos dependientes. No existe aún una corrida/configuración global ni agenda para validar escenarios completos, que pertenecen a tareas posteriores. AT-02 queda parcial: la proyección incorpora sus siete valores y resuelve IDs topológicamente, pero el contrato Slice de T02 sigue no aprobado; no hay serialización/emisión ni comprobación de rangos/catálogos/unidades contra receptor. T09/AT-01 y aceptación R12 externa siguen parciales. No se inicia T11.

Verificación final T10: `mvn -f src/simulador-ami/pom.xml clean verify` terminó `BUILD SUCCESS`. Surefire ejecutó 29 pruebas (BootstrapSmokeTest 1, ContractFixtureValidatorTest 13, TelemetryGeneratorTest 9 y TopologySnapshotTest 6); Failsafe ejecutó 6 pruebas `IceContractIT`. Total 35, cero fallos, errores u omisiones. No se repitió analitica-comun porque T10 no modifica ese módulo y no depende de su build para verificar esta API.

## T11 — evidencia local para AT-03 (2026-11-29)

`T11ScenarioTest` añade seis pruebas con datos sintéticos y aserciones independientes:

- Inyecta caída de tensión, sobrecarga, tamper, sobretensión y Last Gasp con códigos explícitos de prueba; verifica los valores observados contra umbrales configurados y que tamper no cambia las mediciones.
- Comprueba Last Gasp con muestra de recuperación explícita: las muestras intermedias no salen del iterador y el acumulado al regresar coincide con la integración manual de la potencia de interrupción configurada (cero en el fixture).
- Ejecuta la misma configuración/semilla dos veces con perfil seeded y compara la secuencia; el plan vacío conserva exactamente los registros que entrega T10.
- Rechaza límites de muestra, colisiones, eventos durante un outage, desajuste de sampleCount y valores de tensión/potencia que contradicen su umbral.
- Genera los cuatro ejemplos de reportes F7 desde un `FieldTerminal` real del snapshot. Los reportes conservan su tipo/orden y no se convierten en instancias de `TelemetryReading`.
- Rechaza terminal desconocido y transformador reportado inexistente. Fusibles/acometidas no están en el dominio topológico T09 y por tanto sus identificadores no se afirman verificados contra inventario.

La primera ejecución del test antes de añadir las APIs T11 falló en compilación porque los tipos todavía no existían. Una ejecución intermedia posterior ejecutó 6 pruebas y falló en dos expectativas del propio test; se corrigió comparación decimal para ignorar escala y se eliminó la expectativa de rechazo de un activo de fusible que T09 no modela. La ejecución focal final `mvn -f src/simulador-ami/pom.xml -Dtest=T11ScenarioTest test` terminó `BUILD SUCCESS`, 6 pruebas, 0 fallos, 0 errores y 0 omitidas. `mvn -f src/simulador-ami/pom.xml clean verify` terminó `BUILD SUCCESS`: Surefire 35 (BootstrapSmokeTest 1, ContractFixtureValidatorTest 13, TelemetryGeneratorTest 9, T11ScenarioTest 6, TopologySnapshotTest 6), Failsafe 6 (`IceContractIT`), total 41, cero fallos/errores/omitidas. El XML `TEST-*.xml` de ambos plugins confirma estos conteos.

**Estado de AT-03:** escenarios locales de telemetría y cuatro estructuras de reporte cuentan con evidencia sintética. El criterio integral permanece parcial: no hay agenda/registro de corrida ni envío a ambos receptores, y códigos, esquema, unidades/zona y contrato T02 no están aprobados. Esta prueba no acredita integración externa.

## T12 — evidencia local para AT-01/06/07

`SimulationRunnerTest` verifica con `CountDownLatch` y no con umbrales de rendimiento:

- Reproduce dos veces streams de Smart Meters, macromedidor y terminal usando la misma semilla/configuración; ordena solo para comparar el resultado global concurrente y verifica ordinales, unicidad y orden de entrega por dispositivo.
- Contrasta el acumulado con un oráculo independiente basado en las potencias emitidas y la cadencia simulada de 30 segundos. El runner usa pacing de pared cero en esta prueba; timestamps y energía no cambian al acelerar.
- Bloquea dos callbacks hasta una barrera: comprueba dos streams activos, un pendiente, `peakOutstanding ≤ maxConcurrent + maxPending`, fuente lazy detenida en tres streams con límite 2+1, y contrapresión. Al liberar el callback todos los mensajes salen una vez; `notOfferedMessages=0`.
- Lanza una excepción en el callback y en un iterator de origen: solo falla el stream afectado, se registra etapa/motivo, los demás completan y no se intenta retry.
- Interrumpe el coordinador con un worker activo y un stream pendiente; espera el cierre, comprueba que el pendiente no comienza, el worker termina y la marca de interrupción se preserva.
- Rechaza límites de configuración inválidos y prueba entrada vacía sin ejecución de callbacks.

La ejecución focal `mvn -f src/simulador-ami/pom.xml -Dtest=SimulationRunnerTest test` terminó `BUILD SUCCESS`, 6 pruebas, 0 fallos, 0 errores y 0 omitidas. Los timeouts de latch/join se usan como guardas de bloqueo; el resultado no depende de cuánto tarde una tarea individual.

**Estado de aceptación:** evidencia local de límite de concurrencia, pendientes, contrapresión, orden por dispositivo, reproducibilidad, fallo local, cancelación y cierre. AT-01 integral queda parcial porque el consumidor de prueba es un callback local bloqueante, no stub de transporte aprobado. AT-06 local evidencia que saturar el límite produce contrapresión sin pérdida de mensajes generados y que la cancelación cierra workers; no es benchmark de rendimiento. AT-07 queda parcial: se prueba excepción del consumidor sin retry ni falsa confirmación, pero timeout de llamada, fallo/conexión real, identidad de intento y retry pertenecen a T13/contrato aprobado. `terminationTimeout` solo gobierna cierre del pool.

Verificación limpia del módulo: `mvn -f src/simulador-ami/pom.xml clean verify` terminó `BUILD SUCCESS`; Surefire 41, Failsafe 6, total 47. Se conservaron las 41 pruebas previas (incluidas las seis T11) y se añadieron seis T12. Los siete reportes XML reportan 0 fallos, 0 errores y 0 omitidas.

## T13 — transporte local y respuestas (2026-11-29)

**Estado contractual previo:** se revisaron la fila T13 del backlog, AT-04/07, `06-integracion.md`, `12-java-ice.md`, `16-propuesta-contratos-r12-r1.md`, `R12FieldReportsV1.ice` y `IceContractIT`. No se encontró constancia de un Slice común aprobado por P1/P3/P4. P2-CONTRACT-01 v0.1 sigue propuesta; sus bindings se generan solo en `target/generated-test-sources/slice` y no entran al JAR. No se implementa aún un adaptador Ice productivo basado en este esquema candidato.

**Pruebas unitarias nuevas:** `TransportEmissionHandlerTest` ejecutó 6/6 y cubre ID de mensaje repetible, secuencia por dispositivo, preservación del payload tipado, clasificación de rechazo/timeout/conexión/respuesta no clasificada, correlación incorrecta, fallo local sin retry, cierre idempotente y registro circular acotado. También verifica que `FieldReport` permanezca como flujo distinto de `TelemetryReading` y que las opciones Ice exijan endpoints, timeout válido y zona explícita.

**Pruebas Ice de loopback:** `IceContractIT` ejecutó 15/15 en la prueba focal `mvn -f src/simulador-ami/pom.xml test-compile failsafe:integration-test failsafe:verify`. De esas, seis son la cobertura previa de T02 y nueve ejercitan T13. Cliente y servidor tienen `Communicator` separados, se fuerza `ice_collocationOptimized(false)` y el servant verifica `Current.con`; no son llamadas colocadas. Los nuevos casos integran T12 → handler → adapter candidato para telemetría R12 y reportes R1, verifican campos, metadatos, correlación y rutas sin cruce, tres dispositivos concurrentes con límite 2 + 1 y orden por stream, timeout después de que el servidor recibió la llamada, rechazo explícito, Accepted sin evidencia ACK, ID de respuesta incorrecto, servidor detenido, código de evento fuera de la tabla candidata y cancelación/cierre.

El primer `testCompile` detectó dos defectos del adaptador test-only (método estático que requería la configuración de zona y tipo de excepción para sanitizar detalle); se corrigieron. La primera IT de cancelación mostró que `Communicator.destroy()` podía lanzar `OperationInterruptedException` al ejecutarse con el flag interrumpido. `TransportEmissionHandler.close()` ahora despeja temporalmente ese flag durante el cierre y lo restaura; la IT verifica finalización, cierre e interrupción restaurada. La focal final pasó 15/15.

**Verificación final:** `mvn -f src/simulador-ami/pom.xml -Dtest=TransportEmissionHandlerTest test` terminó `BUILD SUCCESS`, 6/6. `mvn -f src/simulador-ami/pom.xml clean verify` terminó `BUILD SUCCESS`: Surefire 47 (las 41 previas + 6 T13), Failsafe 15 (las 6 previas + 9 T13), total 62; 0 fallos, errores u omitidas. Los reportes XML de ambos plugins se revisaron.

**Alcance de aceptación:** AT-04 tiene evidencia de envío/correlación/ruteo contra receptores sintéticos por loopback, no aceptación con los receptores P3/P4. AT-07 local distingue rechazo, timeout ambiguo, conexión fallida y respuesta inválida; no hace retry ni afirma persistencia. T13 permanece **parcial** hasta aprobar contrato y semántica de respuesta, probar ambos consumidores reales y acordar manejo de error/retry. La conversión candidata de `BigDecimal` a `double`, código de evento y zona de reporte no es oficial. Ver detalle de API y límites en README del simulador y `10-pendientes-trazabilidad.md`.

## SIM-REM-01 — Regresiones T09–T14 (2026-11-29)

Esta sección agrega evidencia posterior a los informes históricos anteriores; no los reemplaza. Las regresiones se ejecutaron en rojo antes de corregir potencia/acumulador, zona DST, límite temporal, Unicode y duplicados: 35 pruebas focales, 6 fallos esperados. Para SIM-T12-01 se reinstauró temporalmente la salida previa sin snapshot: las dos pruebas de cancelación fallaron; restaurada la implementación, ambas pasaron.

La focal funcional final ejecutó `TelemetryGeneratorTest`, `T11ScenarioTest`, `TopologySnapshotTest`, `SimulationRunnerTest`, `T14RunConfigurationTest` y `T14SimulationRunExecutorTest`: 47/47, cero fallos/errores/omitidas. Cubre el oráculo 0/2/10 kWh, cadencias y ordinals de OVERLOAD, BURST, Last Gasp con omisiones/supresión, DST UTC/Bogotá/New York, límites `0001`/`9999`, IDs Unicode, duplicados/namespace y evidencia parcial.

La verificación limpia completa posterior a SIM-REM-01: `mvn -f src/simulador-ami/pom.xml clean verify` → BUILD SUCCESS; Surefire 68, Failsafe 15, total 83, cero fallos, errores u omitidas en XML. `dependency:tree` termina BUILD SUCCESS con Ice 3.7.11 en test scope; Slice sigue generado como test source. La cancelación entrega una excepción compatible con `InterruptedException` y snapshot parcial; cuando no se conoce la cardinalidad de una fuente lazy, queda desconocida. AT-06 conserva pendiente la definición externa del contrato de emisión/oferta; esta evidencia es local y no garantiza terminar callbacks caller-owned que ignoran interrupciones.

El detalle por hallazgo, límites de memoria/concurrencia y decisiones pendientes está en [`auditoria-simulador/10-remediacion-funcional.md`](auditoria-simulador/10-remediacion-funcional.md). SIM-REM-02 cerró el Quality Gate **local** del simulador; la aceptación P3/P4 y B04 siguen pendientes.

## SIM-REM-02 y T15–T19 — validación local de datos (2026-11-29)

**SIM-REM-02:** `mvn -f src/simulador-ami/pom.xml clean verify` terminó `BUILD SUCCESS`: Surefire 68 + Failsafe 15 = 83, sin fallos, errores u omitidas. La cobertura focal incluye conservación energética/Last Gasp, DST, cancelación con métricas parciales, Unicode, streams duplicados y el contrato Ice test-only. `dependency:tree -Dscope=test` confirma Ice 3.7.11 en `test`; `-Dscope=runtime` no muestra dependencias; el JAR no contiene Slice ni clases de pruebas. `auditoria-simulador/11-cierre-local.md` separa las dependencias externas y conserva SIM-T14-01 como limitación.

**SSH / AT-08:** el intento de lectura a `10.147.20.65:22` conectó con OpenSSH Ubuntu 9.6p1 pero fue rechazado en verificación de clave de host antes de autenticar (`Host key verification failed`, Ed25519 `SHA256:xP1Z4YgaS2uidLi4hSex/AKtQAo2XlMAwJSu93jPy30`). No se cambió `known_hosts` ni se accedió a archivos. AT-08 real no está probado. El inspector `scripts/datos/inspeccionar-remoto.ps1` toma solo tamaño y ventanas pequeñas; su parser PowerShell/guardas de solo lectura pasaron `scripts/datos/tests/inspector-script-test.ps1` sin contactar el servidor.

**Lector genérico / AT-09–11 local:** `CsvStreamingReaderTest` ejecuta 7 pruebas con entradas temporales pequeñas (no son muestras del dataset). Comprueba UTF-8/BOM, separador explícito, comillas y multilinea, batches, filas de columnas incorrectas, cabeceras duplicadas, sintaxis/charset inválidos, mapeo por roles, error de conversión, cuarentena, SHA-256 y conciliación `input = prepared + rejected`. `DatasetR7CompatibilityTest` añade una prueba sintética de filas mapeadas a observaciones R7, procedencia verificada y balance por transformador. No afirma validación de topología docente, orden cronológico real, reinicio, idempotencia del sink o comparación con balances.

**Resultado Maven:** `mvn -f src/analitica-comun/pom.xml clean verify` terminó `BUILD SUCCESS`, 125 pruebas, cero fallos, errores u omitidas. El primer intento tuvo una aserción demasiado estricta sobre el orden de callback de diagnósticos en el lector por lotes; se ajustó a la garantía implementada (posición/código por fila, sin prometer orden global del sink) y las ejecuciones finales pasaron. No se instaló software en el servidor ni se ejecutaron cargas.


## Evidencia final de Persona 2 — continuación 2026-11-29

Esta sección supersede las notas anteriores que indicaban que el ejecutable, el adaptador Ice productivo y sus pruebas aún no existían. La integración con receptores P3/P4 y el dataset docente real siguen siendo externas.

| Verificación | Resultado actual | Límite |
|---|---|---|
| `mvn -f src/simulador-ami/pom.xml clean verify` | BUILD SUCCESS: Surefire 72 + Failsafe 16 = 88; 0 fallos, 0 errores, 0 omitidas | `IceContractIT` usa servidores de prueba sobre TCP loopback en la misma JVM; no son receptores P3/P4 |
| `mvn -f src/analitica-comun/pom.xml clean install` | BUILD SUCCESS: 129 pruebas, 0 fallos/errores/omitidas; JAR instalado en Maven local | El consumidor externo debe construir su módulo para acreditar AT-25 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/datos/tests/inspector-script-test.ps1` | PASS: sintaxis y guardas read-only | Prueba estática; no conecta al servidor del dataset |
| Ejecución `SimulationMain` con `simulation.properties.example` | BUILD SUCCESS; 3 streams y 9 mensajes generados/ofrecidos con mediciones/topología sintéticas | `LOCAL_VALIDATED` es resultado del adaptador en memoria, no un envío remoto |
| Corrida local de capacidad | 1.000 Smart Meters + 1 macromedidor, 2 muestras, 16 workers, cola 64, buffer 256: 2.002 intentos, 117 ms en `RunManifest`, 1.746 evicciones, 0 fallos | Una observación puntual de simulador con sink local; no es benchmark de arquitecturas ni una garantía estadística. Host Windows 11/Java 21; consulta WMI de CPU/RAM denegada |

`SimulationRunnerTest.synchronousQueueWaitsForCompletionHandoffInsteadOfRejectingFastStreams` estresa 1.000 streams con `SynchronousQueue` y confirma que no se rechazan por la carrera de publicación de finalización, con concurrencia/outstanding dentro del límite. La corrección espera el breve handoff de executor bajo contrapresión y respeta cancelación.

`IceContractIT` ejercita el adaptador productivo para los siete campos R12, metadatos y correlación, telemetría y reportes separados, concurrencia por TCP, aceptación/rechazo, respuesta no clasificable, ID de recibo incorrecto, timeout ambiguo sin retry, conexión caída, código fuera del catálogo candidato, cancelación/cierre y rechazo de `BigDecimal` fuera del rango `double` finito o por subdesbordamiento no nulo. Son 16 pruebas Failsafe; contrato y catálogos continúan provisionales.

`SimulationMainTest` cubre 3 casos del entrypoint y propiedades: topología/eventos/reportes explícitos, errores de configuración/referencias y repetición determinista. No hay endpoints codificados; la modalidad `ice` requiere proxies externos configurados.

`R7ResultReconcilerTest` y `ReferenceBalanceComparatorTest` añaden 4 pruebas para comparar resultados tipados, valores con tolerancia, cobertura/flags/clasificación, llaves faltantes/sobrantes y duplicados. `analitica-comun` suma 129 pruebas al conservar las 125 previas.

**Aceptación pendiente:** AT-08/09/10 con CSV real; AT-20/22 con resultados anuales de P3/P4; integración final de AT-23/24 con receptores y semántica aprobada; AT-25 en consumidores externos; comparación AT-21/22 dirigida por P4. La evidencia local no se extrapola a esas pruebas.

## Verificación final de Persona 2 — 2026-11-29 (posterior a `origin/develop` 3a6c09c)

Esta evidencia posterior prevalece para los conteos vigentes; los resultados históricos anteriores se conservan como registro de las ejecuciones previas.

| Comando/ejecución | Resultado observado | Alcance |
|---|---|---|
| `mvn -f src/simulador-ami/pom.xml clean verify` | BUILD SUCCESS; Surefire 72 + Failsafe 16 = 88; 0 fallos, 0 errores, 0 omitidas | `IceContractIT` ejerce cliente y servants por TCP loopback real con communicators separados; no usa receptores P3/P4 |
| `mvn -f src/analitica-comun/pom.xml clean verify` | BUILD SUCCESS; 129; 0 fallos, 0 errores, 0 omitidas | Fixtures sintéticos, lector, comparadores y R7; no valida datos docentes reales |
| `mvn -f src/simulador-ami/pom.xml dependency:tree -Dscope=runtime` | BUILD SUCCESS; `com.zeroc:ice:3.7.11` en runtime | Dependencia productiva justificada por el adaptador Ice en `src/main` |
| `mvn -f src/analitica-comun/pom.xml dependency:tree -Dscope=runtime` | BUILD SUCCESS; sin dependencias de runtime | R7 no depende de Ice, bases de datos ni servicios |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/datos/tests/inspector-script-test.ps1` | PASS | Verifica sintaxis/guardas read-only sin SSH |
| `SimulationMain` con `src/simulador-ami/simulation.properties.example` | BUILD SUCCESS; 3 streams, 9 generados/intentos, 0 fallidos | Topología sintética con adaptador local; no se conecta a red |
| Inspección de ambos JAR con `jar tf` | Simulador incluye los bindings de P2-CONTRACT-01 provisional; analítica incluye dataset/R7/comparadores | No aparecen clases de test, IT o fixtures empaquetadas |

Corrida puntual adicional: 1.001 dispositivos (1.000 Smart Meters y un macromedidor), dos muestras, 16 workers, 64 pendientes y buffer 256; 2.002 intentos, cero fallos, 1.746 evicciones y 256 registros retenidos. Los 117 ms son una sola medida local con sink local, no un benchmark comparativo ni un resultado anual.

`mvn -f src/analitica-comun/pom.xml clean install` también terminó BUILD SUCCESS con 129 pruebas e instaló `edu.icesi.smartgrid.ami:analitica-comun:0.1.0-SNAPSHOT` en Maven local. La compuerta final de esta continuación fue `clean verify`.
