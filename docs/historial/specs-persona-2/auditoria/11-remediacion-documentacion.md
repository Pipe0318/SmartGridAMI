# REM-03 — Remediación documental y cierre local R7

**Alcance:** AUD-05, revisión de regresiones de T04–T08, guía de integración P3/P4 y preparación de los dos veredictos. No cambia P2-R7-POLICY-01 v0.1 ni implementa T09.

## AUD-05 — Documentación obsoleta

**Estado:** CORREGIDO localmente.

**Causa raíz.** El README quedó desde T00 y el `<description>` del POM nunca se actualizó al crecer el módulo. La evidencia visible antes del cambio afirmaba “En T00 solo se configura el build y un smoke test; no se implementan reglas ni algoritmos analíticos” y “Esqueleto local de la biblioteca R7 de Persona 2”, pese a las implementaciones productivas T04–T08. El contraste con las fuentes y pruebas actuales reproduce la discrepancia documental; AUD-05 no era una ruta de cálculo y, por tanto, no tiene una prueba funcional roja anterior.

**Cambios.** Se reescribió `src/analitica-comun/README.md` para describir propósito, alcance implementado, arquitectura/paquete, APIs y flujo R7, estados/flags, valores faltantes, calidad/cobertura, procedencia, versiones, índices, particiones, políticas provisionales y comandos. El POM ahora describe la biblioteca efectiva, sin llamarla esqueleto. Se añadió `auditoria/12-guia-integracion-r7.md` con coordenadas, migración y una clase Java completa; esa misma clase compila y ejecuta en `R7IntegrationGuideExampleTest`.

**Prueba antes/después.** Antes: inspección del texto de README/POM mostró la afirmación obsoleta; no aplicaba una prueba de código. Después: la compilación y ejecución dirigida del ejemplo (`R7IntegrationGuideExampleTest`) terminó `BUILD SUCCESS`, 1 prueba, 0 fallos, 0 errores y 0 omitidas. Las pruebas focalizadas de normalización y particiones también pasan: 29 pruebas, 0 fallos/errores/omitidas. La verificación limpia final de este cierre se registra en `14-veredicto-local-r7.md` y `09-testing.md`.

**Archivos/líneas.** `src/analitica-comun/README.md:1–100`; `src/analitica-comun/pom.xml:11`; ejemplo compilable `src/analitica-comun/src/test/java/edu/icesi/smartgrid/ami/analitica/r7/R7IntegrationGuideExample.java:1–170`; ejecución `R7IntegrationGuideExampleTest.java:1–12`; guía P3/P4 `auditoria/12-guia-integracion-r7.md`.

**Impacto sobre consumidores.** No cambian coordenadas, firmas, records ni comportamiento del JAR por AUD-05. README identifica que la biblioteca es núcleo matemático/contratos y no orquestador. La guía hace explícito que constructores legacy no prueban procedencia; especifica la ruta recomendada y que los overloads conservan ciertos constructores, pero no hacen compatibles componentes de record, reflexión, igualdad, serialización o deconstrucción. En la API ya presente antes de REM-03, `R7Request` agregó componentes `normalizationProvenance` y `topologyIndex`, `NormalizationRequest` agregó `topologyIndex`, y `NormalizationResult` agregó `provenance`; los constructores canónicos cambiaron aunque se mantienen overloads previos. P3 y P4 deben revisar su recompilación/mapeadores al migrar; ninguno se modifica en REM-03.

**Limitaciones y estado.** README/POM ya no presentan T00 como alcance actual. La guía usa datos sintéticos, se prueba en JVM local y no sustituye revisión contractual, AT-18 de consumidores, AT-19 real, decisiones B04/B05 o aprobación externa. El cambio cierra AUD-05 documentalmente, no acepta el sistema integral.

## Regresiones adicionales de REM-03

La revisión de cobertura no requirió cambiar algoritmo de producción. Se añadieron dos pruebas JUnit: salto y repetición de DST real en `America/New_York` (743 y 721 horas por meses de 2024) con conservación de energía/cobertura; y ejecución de la guía de integración. En `R7PartitionProcessingTest` se extendió la prueba existente para probar rechazo de una misma partición dispositivo-mes dos veces y para comprobar que la ausencia de un Smart Meter esperado produce `INCOMPLETE`, `MISSING_EXPECTED_SMART_METER` y `NOT_EVALUABLE`. Estas aserciones cubren la protección contra doble conteo y clasificación prematura sin aumentar artificialmente el conteo de métodos.

Las propiedades de conservación ya cuentan con oráculos matemáticos independientes AT-14/AT-16 (transformador: macro menos suma de Smart; circuito: sumas de energía y porcentaje sobre agregado, no promedio), precisión decimal, orden de entrada, cálculo integral contra particionado y pruebas de ordenamiento determinista. No se añadió una segunda prueba generativa que repitiera esos oráculos sin revelar un riesgo nuevo. Casos de transición DST, mes bisiesto/duración mensual, límites inclusivos de clasificación, solapamientos seeded, cursor entre particiones, versiones, inmutabilidad y concurrencia quedan trazados en `13-matriz-cierre-hallazgos.md`.

**Resultado focalizado después de las pruebas nuevas:** `MonthlyEnergyNormalizerTest` 24, `R7PartitionProcessingTest` 4 y `R7IntegrationGuideExampleTest` 1; 29 pruebas, 0 fallos, 0 errores y 0 omitidas. La suite completa final incluye las 115 pruebas anteriores y las dos nuevas, más las aserciones de partición; suma esperada/verificada de 117, detallada al cerrar el build.

## Trazabilidad y fronteras

- Los informes originales `auditoria/01`–`08` permanecen sin modificar como evidencia histórica.
- `auditoria/13-matriz-cierre-hallazgos.md` contrasta AUD-01–05 y PERF-01–05 con fuente y pruebas actuales.
- `auditoria/14-veredicto-local-r7.md` separa capacidad local para proceder en el plan de T09 de aceptación integral del sistema.
- Se actualizan `08-tasks.md`, `09-testing.md`, `10-pendientes-trazabilidad.md`, `17-politica-analitica-r7.md` y `05-analitica-r7.md` como trazabilidad SDD.
- Solo se modifican `src/analitica-comun/` y `docs/specs/persona-2/`; P1/P3/P4, simulador y POM raíz quedan fuera.
- No se añaden dependencias productivas ni mecanismos propios de paralelización. No se inician REM-04 ni T09.
