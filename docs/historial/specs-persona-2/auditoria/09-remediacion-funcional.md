# REM-01 — Remediación funcional AUD-01 a AUD-04

**Fecha:** 2026-11-28

**Alcance:** únicamente corrección funcional de AUD-01, AUD-02, AUD-03 y AUD-04 sobre el núcleo de Persona 2.

**Base:** los ocho informes de auditoría T04–T08 existentes en esta carpeta; se conservan sin modificación.

**Política:** se conserva P2-R7-POLICY-01 v0.1 como política provisional.

**Fuera de alcance:** PERF-01–05, REM-02, T09, módulos consumidores P3/P4, simulador AMI, dataset real y aprobaciones externas.

## Resumen de resultado

Los cuatro hallazgos funcionales quedan **corregidos localmente** bajo P2-R7-POLICY-01 v0.1. Para cada hallazgo se añadió una regresión, se ejecutó antes de la corrección y se guardó su fallo en la evidencia de consola de esta sesión; después se aplicó la corrección mínima y se ejecutaron las pruebas específicas. Las pruebas preexistentes se conservan.

El Quality Gate general **permanece abierto**: esta remediación no resuelve los hallazgos de rendimiento PERF-01–05 ni los bloqueos externos ya registrados. No se declara la auditoría T04–T08 cerrada en general.

## AUD-01 — Cobertura insuficiente en clasificación

**Estado REM-01:** corregido localmente.

**Causa raíz.** `EnergyClassificationService` determinaba evaluabilidad por estado y valores del balance, pero no aplicaba el mínimo de cobertura de `R7Policy`. Por ello un balance de baja cobertura podía participar en la clasificación y prolongar una racha.

**Reproducción antes de corregir.** La nueva prueba `EnergyClassificationServiceTest.minimumCoverageIsRequiredForTransformerAndCircuitClassificationAndResetsStreaks` se ejecutó con:

```text
mvn -f src/analitica-comun/pom.xml -Dtest=EnergyClassificationServiceTest#minimumCoverageIsRequiredForTransformerAndCircuitClassificationAndResetsStreaks test
```

Resultado: `BUILD FAILURE`. Enero, con cobertura `0.89` frente al mínimo `0.90`, se esperaba `NOT_EVALUABLE` pero se obtuvo `WATCH`; la secuencia real comenzaba `WATCH, CRITICAL, CRITICAL, CRITICAL...` en transformadores y circuitos. La prueba ejercita también cobertura exactamente igual y superior al mínimo, cobertura desconocida, y reinicio/reanudación de racha.

**Cambio.** La comprobación común de evaluabilidad ahora recibe la cobertura de cada balance y exige que sea conocida y `coverage >= minimumCoverageFraction`. Se usa en series de transformadores y circuitos. Los períodos insuficientes o con cobertura desconocida producen `NOT_EVALUABLE` y rompen la racha. El clasificador conserva energía, cobertura, estado y flags originales; solo calcula la clasificación.

**Resultado después de corregir.** `mvn -f src/analitica-comun/pom.xml -Dtest=EnergyClassificationServiceTest test` terminó `BUILD SUCCESS`: 18 pruebas, 0 fallidas, 0 errores, 0 omitidas.

## AUD-02 — Estados contradictorios con pérdidas negativas

**Estado REM-01:** corregido localmente.

**Causa raíz.** Los validadores de dominio comprobaban consistencia aritmética y porcentual, pero permitían construir directamente un balance `VALID` con residual negativo. En el caso de macro cero, el cálculo preservaba el residual negativo pero no garantizaba `NEGATIVE_RESIDUAL` junto a `REVIEW_REQUIRED`.

**Reproducción antes de corregir.** Se añadieron aserciones para los constructores públicos de `TransformerMonthlyBalance` y `CircuitMonthlyBalance`, además de las combinaciones de estado/flags de macro cero. Comando:

```text
mvn -f src/analitica-comun/pom.xml -Dtest=R7DomainTest test
```

Resultado: `BUILD FAILURE`, 2 métodos fallidos. Los constructores aceptaban `VALID/NORMAL` con macro `100`, consumo `120` y pérdida `-20`; también se aceptaba `ZERO_MACRO` negativo sin la flag `NEGATIVE_RESIDUAL`.

**Cambio.** `DomainValidation` prohíbe residual negativo en `VALID`, exige preservar el valor negativo y las flags `NEGATIVE_RESIDUAL` y `REVIEW_REQUIRED` en los estados de revisión aplicables, y rechaza combinaciones contradictorias en construcción directa. Los calculadores de transformador y circuito añaden esas flags al diagnóstico `ZERO_MACRO` con consumo positivo. No se convierte el valor a cero ni a valor absoluto. La validación conserva la flag `NEGATIVE_RESIDUAL` en un agregado de circuito cuyo residual neto resulte no negativo si un miembro tuvo residual negativo; sigue siendo un estado de revisión y no `VALID/NORMAL`.

**Resultado después de corregir.** Las pruebas focalizadas de dominio y ambos calculadores terminaron `BUILD SUCCESS`: 52 pruebas, 0 fallidas, 0 errores, 0 omitidas. Tras reforzar la aserción de flags del caso cero macro, `TransformerMonthlyBalanceCalculatorTest` volvió a pasar: 18 pruebas, 0 fallidas, 0 errores, 0 omitidas.

## AUD-03 — Validación de potencia negativa

**Estado REM-01:** corregido localmente.

**Causa raíz.** La ruta de integración de muestras de potencia basaba el rechazo en los pares que podía integrar. Una muestra negativa aislada podía dejar el resultado como incompleto sin atribuir un rechazo a su propio registro; la evaluación por pares también podía asociar el motivo a la observación vecina.

**Reproducción antes de corregir.** La regresión `MonthlyEnergyNormalizerTest.negativePowerSamplesAreRejectedByTheirOwnRecordBeforePairIntegration` se ejecutó con:

```text
mvn -f src/analitica-comun/pom.xml -Dtest=MonthlyEnergyNormalizerTest#negativePowerSamplesAreRejectedByTheirOwnRecordBeforePairIntegration test
```

Resultado: `BUILD FAILURE`: una muestra negativa aislada produjo `INCOMPLETE` donde se esperaba `INVALID`, sin rechazo preciso `UNKNOWN_POWER_SIGN`. Los escenarios también incluyen muestras negativas a izquierda/derecha y varias consecutivas.

**Cambio.** `MonthlyEnergyNormalizer` valida muestras negativas individualmente antes de formar intervalos, identifica el `sourceRecordId` causante y conserva el motivo/flag de rechazo. Después considera únicamente pares adyacentes en la secuencia original; no elimina la muestra y no conecta sus vecinos, no integra los intervalos afectados y no atribuye el error a muestras válidas. La energía de intervalos afectados permanece desconocida con la calidad incompleta o inválida definida por el conjunto de rechazos; no se inventa energía.

**Resultado después de corregir.** `mvn -f src/analitica-comun/pom.xml -Dtest=MonthlyEnergyNormalizerTest test` terminó `BUILD SUCCESS`: 23 pruebas, 0 fallidas, 0 errores, 0 omitidas.

## AUD-04 — Procedencia y versiones de datos

**Estado REM-01:** corregido en la ruta de integración recomendada; se mantiene una limitación explícita de la ruta legacy.

**Causa raíz.** Al aplanar las filas `MonthlyEnergy` se descartaba el sobre `NormalizationResult`; el `R7Request` recibía etiquetas de versión declaradas por el caller y no tenía prueba de que todas las filas provinieran de particiones normalizadas bajo esas versiones.

**Reproducción antes de corregir.** La prueba `R7DomainTest.recommendedRequestPathMustRejectPartitionsFromDifferentDataVersions` confirmó que la API pública no ofrecía una fábrica que aceptara los sobres originales de normalización y comprobara su procedencia. La ruta legacy de filas aplanadas no podía detectar una mezcla, lo que se documentó en la prueba antes de implementar la fábrica. El primer resultado de la regresión fue `BUILD FAILURE` porque no existía el contrato recomendado ni un indicador de procedencia verificada.

**Cambio.** Se introduce el token inmutable y opaco `NormalizationProvenance`. El normalizador lo emite y lo enlaza con una copia inmutable de las versiones, identidad, período, filas, rechazos y conteos del resultado. `NormalizationResult` conserva el token y ofrece `hasVerifiedProvenance()`. `R7Request.fromNormalizationResults(...)` recibe resultados originales y rechaza procedencia ausente/no verificable, `DataVersion`, topología o versión de normalización diferentes, período fuera del request, partición duplicada y filas que no coincidan con el contenido sellado. Resultados de una misma versión pueden combinarse.

Para compatibilidad, se mantiene el constructor público previo de nueve argumentos de `R7Request` y el constructor público previo de once argumentos de `NormalizationResult`. El constructor legacy de `R7Request` crea un request sin procedencia comprobada; `hasVerifiedNormalizationProvenance()` devuelve `false`. No se cambia directamente P3/P4. La etiqueta `DataVersion` que recibe `NormalizationRequest` sigue siendo declarada por quien llama: el token demuestra que esa etiqueta y las filas permanecieron enlazadas a la salida del normalizador, pero no autentica un fichero/repositorio externo ni su contenido de origen. No se inventa un manifiesto de dataset.

**Resultado después de corregir.** `mvn -f src/analitica-comun/pom.xml "-Dtest=R7DomainTest,MonthlyEnergyNormalizerTest" test` terminó `BUILD SUCCESS`: 42 pruebas, 0 fallidas, 0 errores, 0 omitidas. Las regresiones cubren versiones iguales y mezcladas, token ausente, período, topología y política de normalización incompatibles, retagging y filas aplanadas no correspondientes.

**Impacto de API y migración.** Las firmas de los constructores existentes permanecen disponibles mediante sobrecargas explícitas, y los accesores de componentes anteriores se conservan. El contrato de record sí amplía su lista de componentes, el constructor canónico y el comportamiento de `equals`, `hashCode` y `toString`; consumidores que usen reflexión de componentes, patrón/desestructuración de record o el constructor canónico completo deben recompilar/adaptarse. Migración recomendada: conservar cada `NormalizationResult` emitido por `MonthlyEnergyNormalizer` y construir el request con `R7Request.fromNormalizationResults(...)`; las llamadas legacy siguen disponibles, pero no deben considerarse procedencia verificada. No se modificó ningún módulo consumidor.

## Archivos y fronteras de propiedad

Los cambios de código y regresiones de REM-01 están limitados a `src/analitica-comun/`. La documentación de decisión, evidencia y trazabilidad está limitada a `docs/specs/persona-2/`. Los ocho informes fuente de auditoría se conservan intactos. No se modificaron Persona 1, Persona 3, Persona 4 ni `src/simulador-ami/`; tampoco se añadieron dependencias, persistencia, brokers, workers o paralelismo productivo.

Archivos funcionales principales: `EnergyClassificationService.java`, `DomainValidation.java`, `TransformerMonthlyBalanceCalculator.java`, `CircuitMonthlyBalanceCalculator.java`, `MonthlyEnergyNormalizer.java`, `NormalizationResult.java`, `NormalizationProvenance.java` (nuevo), `R7Request.java`. Pruebas: `EnergyClassificationServiceTest.java`, `R7DomainTest.java`, `MonthlyEnergyNormalizerTest.java` y la aserción de flags en `TransformerMonthlyBalanceCalculatorTest.java`.

**Líneas/anchors principales (rutas relativas al workspace):**

| Archivo | Líneas o métodos clave |
|---|---|
| `src/analitica-comun/src/main/java/edu/icesi/smartgrid/ami/analitica/r7/EnergyClassificationService.java` | 200, 222, 236 (`evaluable` exige cobertura conocida y mínima). |
| `.../DomainValidation.java` | 91, 101, 128, 140, 149, 156, 229 (invariantes por estado y flags de residual). |
| `.../TransformerMonthlyBalanceCalculator.java` | 111, 122 (flags de residual negativo/revisión). |
| `.../CircuitMonthlyBalanceCalculator.java` | 129, 138 (flags de residual negativo/revisión). |
| `.../MonthlyEnergyNormalizer.java` | 317 (validación de muestras previa a pares; rechazos exactos y omisión de pares afectados). |
| `.../NormalizationResult.java` | 12, 21, 70, 74 (token, constructor compatible y verificación). |
| `.../NormalizationProvenance.java` | 14, 19, 40, 44 (emisión interna, snapshot y comprobación de correspondencia). |
| `.../R7Request.java` | 12, 22, 77, 101 (componente nuevo, constructor compatible, fábrica y consulta de garantía). |
| Pruebas `EnergyClassificationServiceTest.java`, `R7DomainTest.java`, `MonthlyEnergyNormalizerTest.java` | 223, 173, 287, 310 (regresiones principales; los casos versionados adicionales están en R7DomainTest 198–251). |
| Prueba `TransformerMonthlyBalanceCalculatorTest.java` | 166–177 (`zeroMacroWithPositiveSmartEnergyPreservesResidualAndRequiresReview`, flag negativa añadida en 175). |
| `docs/specs/persona-2/05-analitica-r7.md`, `08-tasks.md`, `09-testing.md`, `10-pendientes-trazabilidad.md`, `17-politica-analitica-r7.md` | 103, 38, 176, 279, 391; trazabilidad del contrato, tareas, pruebas y política. |
| Este informe | 1, 91, 120; alcance, archivos/anchors y estado individual. |

## Limitaciones y decisiones pendientes

- La cobertura mínima, umbrales y cantidad de meses siguen siendo parámetros de P2-R7-POLICY-01 v0.1, no valores aprobados para producción.
- Los tokens de procedencia enlazan la salida Java del normalizador con el request; la autenticación del origen externo requiere en el futuro un identificador/manifiesto acordado para los datos. Esa evidencia no existe en este alcance.
- El constructor legacy de `R7Request` no verifica procedencia por diseño de compatibilidad. Integraciones que necesiten la garantía deben migrar a la fábrica recomendada.
- B04 (perfil/semántica del dataset real), B05 (política definitiva) y la revisión de contrato de P3/P4 siguen pendientes.
- PERF-01–05 permanecen abiertos; por ello esta remediación no supera el Quality Gate general. No se ejecuta REM-02 ni se inicia T09.

## Estado individual

| Hallazgo | Resultado REM-01 | Pendiente relacionado |
|---|---|---|
| AUD-01 | Corregido localmente; cobertura requerida y racha reiniciada. | Aprobación externa de mínimo/umbrales. |
| AUD-02 | Corregido localmente; negativos preservados con revisión, no `VALID/NORMAL`. | Ninguno funcional adicional identificado en este alcance; aprobación externa de política sigue pendiente. |
| AUD-03 | Corregido localmente; validación individual y atribución exacta del registro. | Semántica del dataset real sigue en B04. |
| AUD-04 | Ruta recomendada verifica procedencia/versiones; legacy queda compatible pero no verificada. | Autenticación de origen externo y migración de consumidores. |
