# 08. Veredicto final

## REQUIERE CORRECCIONES ANTES DE CONTINUAR

Este dictamen se refiere a continuar el desarrollo/consumo de las tareas T04–T08 como capacidad confiable de analítica R7. No autoriza ni inicia T09.

## Justificación verificable

1. El clasificador puede etiquetar CRITICAL una fila que incumple el mínimo de cobertura declarado. Reproducción y fuente: AUD-01, EnergyClassificationService.java:218–229.
2. Los tipos públicos aceptan un balance aritméticamente consistente con pérdida negativa como VALID/NORMAL, contra la política documentada de revisión. Reproducción y fuente: AUD-02, DomainValidation.java:91–108.
3. En T08, una muestra de potencia negativa sin pareja no deja el rechazo/flag exigido, y una pareja puede culpar al registro positivo. Fuente: AUD-03, MonthlyEnergyNormalizer.java:316–352.
4. El sobre del cálculo no puede verificar la procedencia de versión por fila si se combinan particiones normalizadas diferentes. Fuente: AUD-04, MonthlyEnergy.java:9–23, NormalizationResult.java:9–46 y R7Request.java:30–64.
5. La preparación del contexto anual tiene una comprobación O(A²), búsquedas de topología repetidas por fila y materialización/ordenamiento de listas completas. Son riesgos de capacidad incompatibles con afirmar preparación para un histórico considerable sin rediseño o evidencia representativa. Fuentes: PERF-01–04.

## Lo que sí queda acreditado

- mvn -f src/analitica-comun/pom.xml clean verify concluyó BUILD SUCCESS con 94/94 pruebas y sin omisiones.
- Los resultados manuales AT-14, AT-15, AT-16 y AT-17 cubiertos por fixtures concuerdan con los calculadores locales; también concuerdan los ejemplos sintéticos de T08 descritos en 04-auditoria-matematica.md.
- El JAR inspeccionado es una biblioteca sin pruebas ni dependencias de ejecución empaquetadas. El árbol Maven muestra solo JUnit y transitivas con scope test; el escaneo productivo no detectó infraestructura prohibida ni paralelismo propio.
- El núcleo usa estados explícitos, copias defensivas, BigDecimal, YearMonth y zona explícita. No se halló imputación automática en los casos inspeccionados.

## Condiciones no verificadas o pendientes

- No se encontró el enunciado del proyecto final, F7 CRC-08, los CSV ni el diccionario B04. La implementación T08 es condicional a semántica declarada y sus fixtures son sintéticos.
- La política P2-R7-POLICY-01 v0.1 mantiene threshold, K, cobertura, residual negativo, población vacía y consolidación de circuito como decisiones pendientes; no existe aprobación externa visible.
- AT-18 no se ejecutó en los consumidores P3/P4. No se verificó integración en monolito/distribuido ni baseline externo.
- No se ejecutó benchmark, replay anual real ni validación de DST de transición.

Por ello, AT-14–16 tienen evidencia aritmética local sintética; AT-17 requiere la corrección de cobertura y parámetros oficiales; T08/AT-12–13 requieren corregir la ruta de muestra negativa y validar B04; AT-18/19 continúan parciales o bloqueados según la matriz. Ninguna evidencia se interpreta como aprobación docente o de equipos externos.

## Alcance de esta auditoría

Se escribieron únicamente los ocho informes de auditoría solicitados dentro de docs/specs/persona-2/auditoria/. No se modificó código productivo, pruebas existentes, POM, contratos ni archivos de otros integrantes. Se preservaron las modificaciones y archivos preexistentes del árbol de trabajo. T09 no se inició.
