# 03. Hallazgos técnicos

Los hallazgos se refieren al código visible en el árbol de trabajo auditado; algunos archivos productivos están modificados o sin seguimiento en Git. No se alteró ninguno. Las líneas son inclusivas y corresponden a la revisión ejecutada. Las referencias abreviadas a clases R7 apuntan al paquete src/analitica-comun/src/main/java/edu/icesi/smartgrid/ami/analitica/r7/.

## AUD-01 — HIGH — Clasificación no aplica el mínimo de cobertura

- **Archivo/líneas:** src/analitica-comun/src/main/java/edu/icesi/smartgrid/ami/analitica/r7/EnergyClassificationService.java:218–229; DomainValidation.java:83–108.
- **Evidencia:** evaluable verifica estado VALID, macro positiva, pérdida no negativa y flags, pero no compara coverageFraction con R7Policy.minimumCoverageFraction. La validación del balance solo limita cobertura al rango [0,1]; una fila VALID puede declarar cobertura 0.5.
- **Requisito afectado:** T07, AT-17 y política 17 §5/§10: una cobertura bajo el mínimo no es evaluable y debe romper la racha.
- **Problema e impacto:** al construir una fila pública VALID con macro 1000, pérdida 200, coverage 0.5 y política mínimo 1.0, el servicio devuelve CRITICAL con umbral 15 % y K=1. Un resultado de cobertura parcial puede parecer una señal crítica concluyente.
- **Reproducción:** crear una fila TransformerMonthlyBalance (o CircuitMonthlyBalance) con qualityStatus VALID, classification NOT_EVALUABLE, expected=observed, coverageFraction=0.5, macro=1000, smart=800, loss=200 y flags vacíos; incluirla en R7Result compatible con un R7Request cuya política exige 1.0; llamar EnergyClassificationService.classify con threshold=15 y consecutiveMonths=1. Resultado observado: classification CRITICAL.
- **Corrección recomendada:** comprobar que coverageFraction no sea null y sea >= mínimo configurado dentro de evaluable, además de validar coherencia estado/flags; devolver NOT_EVALUABLE y reiniciar racha si no cumple. Añadir regresión de transformador y circuito.

## AUD-02 — MEDIUM — El dominio permite pérdida negativa como VALID/NORMAL

- **Archivo/líneas:** src/analitica-comun/src/main/java/edu/icesi/smartgrid/ami/analitica/r7/DomainValidation.java:91–108, en particular 94–96.
- **Evidencia:** VALID exige macro positiva, consumo no negativo y consistencia de signos entre lossKwh y lossPct, pero no exige lossKwh >= 0 ni exige NEGATIVE_RESIDUAL/REVIEW_REQUIRED para residual negativo. La clase pública TransformerMonthlyBalance invoca este validador.
- **Requisito afectado:** T04 consistencia entre estado/flags; T05 AT-15; política 17 §10 y tabla §10: residual negativo se conserva pero queda REVIEW_REQUIRED y NOT_EVALUABLE.
- **Problema e impacto:** los calculadores aplican bien la regla, pero el dominio público acepta el estado contradictorio. Cualquier consumidor que construya o reconstruya balances puede publicar como normal una lectura cuyo consumo supera la inyección.
- **Reproducción:** construir TransformerMonthlyBalance con macro=100, smart=120, loss=−20, lossPct=−20, expected=observed=1, cobertura=1, status VALID, flags vacíos y classification NORMAL. El constructor lo acepta; se reproduce también en CircuitMonthlyBalance.
- **Corrección recomendada:** en el estado VALID rechazar residual negativo; exigir los totales preservados, NEGATIVE_RESIDUAL y REVIEW_REQUIRED con classification NOT_EVALUABLE, o restringir construcción de estados a fábricas validadas que apliquen esa transición. Añadir prueba negativa directa a R7DomainTest.

## AUD-03 — MEDIUM — Potencia muestreada negativa sin par pierde el rechazo de calidad

- **Archivo/líneas:** src/analitica-comun/src/main/java/edu/icesi/smartgrid/ami/analitica/r7/MonthlyEnergyNormalizer.java:316–352, especialmente 322–331.
- **Evidencia:** la validación de signo ocurre dentro del bucle de pares (índice desde 1). Para una sola muestra negativa no se ejecuta el cuerpo; el resultado se marca incompleto por cobertura desconocida, pero no se genera RejectedObservation ni UNKNOWN_POWER_SIGN. Con un par cuya muestra left es negativa y right positiva, se rechaza right, no la muestra negativa que originó el fallo.
- **Requisito afectado:** T08 / AT-13, política 17 §16: potencia negativa queda inválida con signo no resuelto y los rechazos deben ser auditables.
- **Problema e impacto:** no se convierte a energía válida ni se imputa, pero se omite o atribuye mal la anomalía de origen. La trazabilidad del dato queda incompleta y las herramientas que clasifican rechazos no detectan el signo inválido.
- **Reproducción:** invocar normalize con estrategia POWER_SAMPLES, una PowerSample negativa dentro del mes, unidad y método explícitos. Resultado observado: INCOMPLETE con COVERAGE_UNKNOWN, sin rechazo y sin UNKNOWN_POWER_SIGN. Con dos muestras consecutivas, una negativa primero y una positiva después, el rechazo apunta a la segunda.
- **Corrección recomendada:** validar individualmente todas las muestras dentro del intervalo pertinente antes de emparejarlas; emitir rechazo y flag para cada observación negativa y evitar integrarla con cualquier vecino. Cubrir un único registro negativo y ambas posiciones del par.

## AUD-04 — MEDIUM — El sobre R7 no puede verificar procedencia de DataVersion por fila

- **Archivo/líneas:** MonthlyEnergy.java:9–23; NormalizationResult.java:9–20, 42–46; R7Request.java:11–48.
- **Evidencia:** NormalizationResult conserva DataVersion en el sobre, mientras que MonthlyEnergy no incluye esa versión. R7Request aplana una lista de MonthlyEnergy, verifica rango, asociación y normalizationPolicyVersion, pero no recibe los sobres de origen ni puede comparar sus DataVersion.
- **Requisito afectado:** versionado/coherencia de contexto en T04–T08, AT-18 y docs/specs/persona-2/17-politica-analitica-r7.md §8 y §16.
- **Problema e impacto:** el caller puede mezclar filas de dos NormalizationResult con DataVersion distintas y etiquetar la lista con una sola versión en R7Request. La validación de contexto posterior solo compara esa etiqueta con R7Result; no detecta la mezcla previa. En una tubería distribuida puede producir un balance consistente aritméticamente pero sin versión lógica uniforme.
- **Reproducción:** normalizar dos particiones bajo DataVersion A y B con misma política/topología; concatenar monthlyEnergies de ambas; crear R7Request con dataVersion A. El constructor no puede detectar la mezcla y la acepta si el resto del contexto coincide.
- **Corrección recomendada:** conservar la procedencia por partición hasta el armado de R7Request y rechazar sobres cuyo dataVersion, topologyVersion o normalizationPolicyVersion difiera; alternativamente, añadir un tipo contenedor de fila versionada y no aceptar filas desnudas en el constructor de contexto. Si el contrato delega esa obligación al caller, dejarlo expreso y exigir una comprobación en el adaptador P3/P4 antes de crear la petición.

## AUD-05 — LOW — README y metadatos Maven describen un esqueleto T00

- **Archivo/líneas:** src/analitica-comun/README.md:3 y src/analitica-comun/pom.xml:11.
- **Evidencia:** README afirma que solo se configura T00 y que no hay reglas ni algoritmos; POM describe el artefacto como esqueleto. En el árbol ya existen T04–T08 y algoritmos probados.
- **Requisito afectado:** claridad de API, mantenimiento y reutilización de la biblioteca.
- **Problema e impacto:** un equipo consumidor puede interpretar que el JAR no ofrece la capacidad o estabilidad presente y pasar por alto sus límites/estados actuales.
- **Reproducción:** comparar esas descripciones con clases productivas y JAR del build actual.
- **Corrección recomendada:** actualizar README y descripción Maven al alcance efectivamente implementado, enlazar a las políticas/limitaciones provisionales y distinguir las estrategias sintéticas de la validación histórica pendiente.

## Evaluación de dominio/API restante

Los identificadores y entidades se modelan con tipos dedicados; BigDecimal evita la aritmética binaria aproximada; YearMonth expresa período mensual; ZoneId es explícito en solicitudes. Las listas se copian con List.copyOf y los flags con copia no modificable. Al ser registros cuyos componentes también son valores inmutables, las copias superficiales son suficientes. Null se rechaza donde se requiere; energía nula y cero se distinguen con estado/Optional.

TopologySnapshot verifica IDs duplicados, pertenencia de transformer a circuito, medidor existente de tipo compatible y solapamiento de asociaciones ambiguas. La topología es circuito→transformador; la asociación temporal vincula medidor→transformador, y el circuito se deriva del transformador. Las APIs separan observación, normalización, energía mensual, balance y clasificación; no se observan clases de transporte o persistencia innecesarias. El riesgo estructural de validación de asociaciones se describe en el informe de rendimiento.

## Arquitectura

La inspección del código productivo y el grafo Maven no encontró dependencia de ZeroC Ice, persistencia, base de datos, transporte, broker, workers, filesystem, red o paralelismo propio. Las clases de cálculo no tienen estado mutable estático y sus colecciones de trabajo son locales. La concurrencia de pruebas usa ejecutores externos al código productivo. La biblioteca es reutilizable desde ambos estilos de arquitectura una vez que sus consumidores aprueben el contrato; esa integración no se probó.

El mayor límite arquitectónico para grandes históricos no es acoplamiento de infraestructura, sino el modo de construir el contexto: R7Request concentra filas en una lista anual y los índices de topología se reconstruyen/recorren repetidamente. Ver 06-rendimiento-y-escalabilidad.md.
