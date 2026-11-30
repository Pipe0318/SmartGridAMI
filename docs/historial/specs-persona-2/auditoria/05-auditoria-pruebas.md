# 05. Auditoría de pruebas

## Ejecución registrada

Se ejecutó literalmente:

    mvn -f src/analitica-comun/pom.xml clean verify

Resultado observado: BUILD SUCCESS. JDK 21.0.4 Temurin; Maven 3.9.16; compilación con release 21; 94 pruebas, 0 fallidas, 0 errores y 0 omitidas. Los conteos Surefire observados:

| Clase de prueba | Casos |
|---|---:|
| BootstrapSmokeTest | 1 |
| CircuitMonthlyBalanceCalculatorTest | 18 |
| EnergyClassificationServiceTest | 17 |
| MonthlyEnergyNormalizerTest | 22 |
| R7DomainTest | 15 |
| SyntheticR7FixtureTest | 3 |
| TransformerMonthlyBalanceCalculatorTest | 18 |
| **Total** | **94** |

Se inspeccionaron individualmente las aserciones y fixtures de estas siete clases; no se usó el mero conteo como criterio de calidad.

## Calidad de oráculos y aserciones

- AT-14 comprueba por campos macro, consumo, residual, porcentaje y estado contra entradas de fixture 1000, 450 y 350; el resultado esperado no se deriva llamando al calculador.
- AT-15 prueba macro cero, población faltante y residual negativo; se comprueban nulos, estado, flags y conservación de números, no solo ausencia de excepción.
- AT-16 carga fixture 4000/3650/350/8.75 % y verifica que el promedio simple 12.5 % sea incorrecto. La variante incompleta verifica estado, flag y totales nulos.
- AT-17 usa expectativas de fixture para igualdad, racha exacta/superior, cambio de año, huecos, reinicio por normalidad, independencia de entidades, orden, versiones y preservación de campos. Compara datos sin redondear.
- T08 usa fixtures sintéticos declarados como tales. Aserciones cubren diferencia acumulada, cero, límites, duplicado idéntico/conflictivo, reinicio, rollover explícito, energía negativa, solapamiento, zona y febrero bisiesto, cadencia, cambio de asociación, cobertura y flujo combinado T05–T07.
- Las pruebas de concurrencia ejecutan invocaciones independientes y comparan resultados; el código productivo no administra esos ejecutores.
- SyntheticR7FixtureTest prueba que los oráculos se representan en el dominio. Su alcance es estructural, no prueba por sí mismo los algoritmos; esa brecha queda cubierta parcialmente por los tests de los calculadores.

## Defectos que la suite no detecta

1. **Cobertura de T07:** falta un caso que entregue al clasificador un balance VALID con coverageFraction bajo R7Policy.minimumCoverageFraction. La aserción actual no puede detectar AUD-01.
2. **Invariante de residual en dominio:** R7DomainTest no construye un balance VALID/NORMAL con residual negativo; falta rechazarlo. Los tests de T05 prueban el calculador, que sí convierte el caso a REVIEW_REQUIRED, pero no prueban directamente toda entrada pública del record.
3. **Potencia negativa aislada:** MonthlyEnergyNormalizerTest cubre potencia negativa en una serie con pares, pero no una única muestra negativa ni que el rechazo apunte a la muestra negativa. No detecta AUD-03.
4. **Procedencia de versión:** no se combina explícitamente NormalizationResult de DataVersion distinta dentro de R7Request. Las filas MonthlyEnergy no contienen ese dato; la API no tiene información para detectar AUD-04.
5. **DST real:** febrero bisiesto y una zona nombrada no ejercitan el salto/repetición horaria de un mes que contenga transición de horario estacional.
6. **Datos reales y escala anual:** no hay CSV docente, replay anual, parser ni prueba de volumen. Los casos sintéticos no prueban la semántica histórica B04.
7. **AT-18 externo:** no hay comparación de ejecución en monolito y consumidor distribuido ni baseline secuencial contra esos procesos.
8. **Propiedades amplias:** existen permutación/estabilidad en casos concretos, pero no una prueba generativa que recorra propiedades de energía/partición a escala o combinaciones de errores.

## Falsos positivos y alcance de los nombres

Los tests de normalización que verifican rechazo por falta de ancla no demuestran que cualquier falta de dato esté rechazada con el motivo correcto; AUD-03 es un contraejemplo de trazabilidad. Los tests de contexto T06 verifican filas ausentes del request y versiones de normalización incompatibles, pero no prueban coherencia de DataVersion por cada fila porque el tipo de fila no la transporta. Las pruebas de calendario verifican YearMonth, zona nombrada y año bisiesto; no equivalen a una prueba de transición DST. Los tests de integración T08 son integración entre algoritmos locales, no una integración de sistema con los consumidores externos.

No encontré aserciones que dependan del orden accidental de HashSet para valores numéricos, ni tests que generen su esperado llamando a la implementación probada. La suite es determinista en los casos revisados y usa entradas explícitas.

## Artefacto y dependencias

Comando de dependencias, ejecutado offline:

    mvn -o -f src/analitica-comun/pom.xml org.apache.maven.plugins:maven-dependency-plugin:3.7.0:tree -Dverbose

El árbol solo incluye junit-jupiter y transitivas de prueba en scope test; no aparece dependencia productiva. Inspección de analitica-comun-0.1.0-SNAPSHOT.jar: 64 archivos de clase de producción, más META-INF/manifest y pom/properties Maven; no contiene pruebas, fixtures, Ice ni bibliotecas externas. El contenido confirma que es un JAR de biblioteca, no un bundle con dependencias.

Los siete reportes Surefire XML de la ejecución concuerdan con el total de 94. No se agregaron ni modificaron pruebas durante esta auditoría.
