# 01. Resumen ejecutivo

**Objeto:** auditoría independiente de Persona 2, tareas T04–T08 del SDD v0.7.0, en el estado actual del árbol de trabajo.

**Veredicto:** **REQUIERE CORRECCIONES ANTES DE CONTINUAR.**

El módulo es una biblioteca Java pequeña y separada, sin dependencias productivas externas, con modelos mayormente inmutables, cálculo decimal determinista, manejo explícito de períodos y una normalización condicional que evita imputar energía ante fronteras no demostradas. La compilación solicitada y sus 94 pruebas pasan. Los oráculos sintéticos de balances, circuito y rachas coinciden con cálculos manuales independientes.

Ese resultado no alcanza para dar por cerradas T04–T08. Encontré dos rutas públicas que permiten una clasificación o estado de dominio engañoso y una ruta T08 que pierde el rechazo explícito de una potencia negativa. Además, el modelo anual público y varias validaciones de topología no son adecuados para escalar sin indexación y particionado. La compatibilidad con los CSV reales y varias decisiones funcionales continúan sin evidencia porque no están en el workspace ni existe aprobación externa verificable.

## Hallazgos que determinan el veredicto

| ID | Severidad | Síntesis |
|---|---|---|
| AUD-01 | HIGH | T07 puede devolver CRITICAL con cobertura menor al mínimo declarado si recibe una fila pública marcada VALID. |
| AUD-02 | MEDIUM | El dominio acepta un balance VALID con pérdida negativa y clasificación NORMAL, aunque la política exige conservarlo para revisión. |
| AUD-03 | MEDIUM | T08 no marca ni rechaza una PowerSample negativa cuando no existe una segunda muestra; con pares también puede señalar la observación incorrecta. |
| AUD-04 | MEDIUM | El sobre R7Request no puede comprobar que las filas mensuales provengan de su DataVersion declarado. |
| PERF-01 | HIGH | La validación de asociaciones de TopologySnapshot compara pares y crece cuadráticamente. |
| PERF-02 | HIGH | El request anual materializa y vuelve a ordenar todas las energías; validaciones por fila vuelven a recorrer topología global. |

Los hallazgos y pasos de reproducción aparecen en los informes técnicos y matemáticos. No se modificó código, pruebas, POM ni contratos.

## Estado general

- **T04:** dominio y fixtures sintéticos están implementados. Se observan copias defensivas, validaciones útiles y uso coherente de BigDecimal/YearMonth; queda una inconsistencia de estado válida en el constructor de balances.
- **T05:** AT-14/15 pasan con oráculos sintéticos independientes. Los balances calculados correctamente preservan residual negativo y denominador cero. La API pública depende de que sus filas no se mezclen entre versiones de datos.
- **T06:** AT-16 coincide numéricamente con la consolidación propuesta: se suman energías y se calcula el porcentaje una vez. La frontera funcional del circuito sigue pendiente de confirmación.
- **T07:** las reglas de umbral inclusivo, secuencia, huecos, reinicio, año y aislamiento por entidad pasan los casos cubiertos. Falta aplicar el mínimo de cobertura en el predicado de evaluabilidad.
- **T08:** implementa varias estrategias fuente-neutrales, límites mensuales y de asociación, marcas de cobertura y no imputación en casos probados. Falta verificar la semántica docente real y corregir la ruta de potencia negativa sin par.

## Límites de la evidencia

Se encontró y leyó el enunciado original Parcial_2_SmartGrid_AMI.pdf, de cinco páginas, incluida la figura de topología. No se encontró el enunciado del proyecto final, el archivo F7 citado como corrección CRC-08, los CSV de topología/datagramas ni su diccionario de datos. Por ello no se atribuyen a esos materiales requisitos o semánticas que no constan. Los hallazgos independientes de código sí son reproducibles sin esos insumos.

La política P2-R7-POLICY-01 v0.1 está documentada como provisional. Siguen bloqueados por insumos o confirmaciones externas: perfil real B04, decisiones B05 (umbral, racha, cobertura mínima, calidad y frontera de circuito/macromedidor), aprobación de APIs por consumidores P3/P4 y el baseline de AT-18 en ambas arquitecturas. No se encontró constancia de esas aprobaciones; este informe no las declara.

## Verificaciones ejecutadas

- mvn -f src/analitica-comun/pom.xml clean verify: BUILD SUCCESS, 94 pruebas, 0 fallidas, 0 errores y 0 omitidas.
- Grafo completo de Maven: JUnit Jupiter y sus transitivas solo en alcance test; ninguna dependencia de compilación/productiva.
- JAR: 64 clases productivas y metadatos Maven; sin clases de pruebas, fixtures, Ice ni bibliotecas empaquetadas.
- Escaneo de fuentes productivas: sin referencias a Ice, JDBC/SQL, filesystem, red, brokers, executor, threads ni parallelStream.
- No se ejecutaron benchmarks. Las observaciones de rendimiento son estructurales, no mediciones.

Los detalles, matriz SDD y remediación priorizada se encuentran en los siete documentos siguientes. T09 no se inició.
