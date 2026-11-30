# REM-03 — Veredictos de calidad R7

**Fecha de evidencia:** 2026-11-29. **Política conservada:** P2-R7-POLICY-01 v0.1, provisional. **T09:** no iniciado por esta remediación.

## A. Quality Gate local de T04–T08

### VEREDICTO: APTO LOCALMENTE PARA CONTINUAR HACIA T09

El veredicto se limita a la evidencia técnica que Persona 2 controla dentro de `analitica-comun` y a sus especificaciones. No significa que la política R7 esté aprobada, que el dataset docente esté validado, que P3/P4 hayan integrado el JAR ni que el sistema integral haya sido aceptado. La tabla SDD de T09 declara T01/T02 y AT-01/02 como sus dependencias inmediatas; no muestra el CSV B04 como dependencia directa. En consecuencia, que el CSV no esté disponible no bloquea automáticamente trabajo independiente del simulador si al iniciar T09 no se identifica una dependencia técnica concreta.

### Evidencia contrastada con el código actual

- AUD-01–04 se contrastaron nuevamente contra clasificadores, invariantes de dominio, normalizador, `R7Request` y `R7ProcessingContext`; cobertura, residuo negativo, rechazo individual de potencia y procedencia/versiones cuentan con regresiones activas. AUD-05 queda subsanado en README/POM y la guía compila/ejecuta.
- PERF-01–05 se contrastaron con los algoritmos actuales y sus oráculos independientes: comparación topológica cuadrática reemplazada por agrupación/ordenamiento, índices inmutables, ruta mensual, sweep temporal y conjuntos de pertenencia.
- Las regresiones REM-03 incluyen DST spring-forward/fall-back (743/721 horas), febrero bisiesto, límites exactos de clasificación/cobertura, meses faltantes/rachas, integración batch/particionada, versiones/procedencia, duplicación de particiones, población incompleta, overlap denso, determinismo, precisión decimal, inmutabilidad y concurrencia independiente.
- La guía de integración contiene una clase Java completa probada por JUnit. P3/P4 pueden estudiar coordenadas, modelos, APIs, versiones, flags y migración sin que se hayan modificado sus módulos.
- `mvn -f src/analitica-comun/pom.xml clean verify` terminó `BUILD SUCCESS`: **117 pruebas, 0 fallidas, 0 errores, 0 omitidas** (115 anteriores más 2 métodos de prueba nuevos; también se agregaron asserts de doble contabilización/población faltante a una prueba existente). El detalle y desglose de Surefire está en `09-testing.md`.
- Árbol de dependencias, JAR, descriptores públicos, escaneo de infraestructura/paralelismo, límites de propiedad y `git diff --check` están registrados más adelante en esta sección.

### Límites que acompañan el pase local

1. Las estrategias de normalización se ejecutan sobre semánticas declaradas y fixtures sintéticos. No se ha validado unidad, cadencia, zona, resets, rollover ni layout contra dataset/docencia (B04).
2. Umbral, duración de racha, cobertura mínima, residual negativo, población vacía y consolidación de circuito mantienen su carácter provisional; falta definición/aprobación B05.
3. La ruta batch `R7Request` conserva el rango completo en memoria; históricos grandes deben usar `R7ProcessingContext` mes a mes y `R7StreamingClassifier`, manteniendo frontera de lecturas, unicidad y cursor consecutivo.
4. El cursor/particiones son in-memory y ligados a la instancia de contexto. P4 debe mantener cada serie temporal en una ejecución estable o acordar un contrato versionado serializable antes de mover meses de una entidad entre JVM. No se ha probado integración externa ni coordinación distribuida.
5. La introducción de componentes en records conserva overloads de constructores concretos, no toda la compatibilidad de Java record/serialización/reflexión; los consumidores deben revisar usos correspondientes.
6. No se midieron tiempos, heap ni throughput; los argumentos de escalabilidad son análisis de complejidad/estructuras y pruebas sintéticas. No se ejecutó benchmark monolito/distribuido de P4.

Este veredicto de preparación local **no inicia T09**. La decisión de continuar el plan es separada; aquí solo se registra que las tareas R7 revisadas ya tienen evidencia técnica local suficiente para no bloquear por sí mismas la etapa siguiente.

## B. Aceptación integral del sistema

### VEREDICTO: NO ACEPTADO / QUALITY GATE GENERAL ABIERTO

Permanecen evidencias externas o decisiones pendientes que no pueden derivarse de pruebas locales:

| Pendiente | Estado verificable | Efecto |
|---|---|---|
| Dataset/docencia B04: CSV, diccionario y semántica de medición/topología | No consta en este workspace ni se declaró inspeccionado. | No se afirma compatibilidad de T08 con año real. El trabajo independiente del simulador no se bloquea automáticamente si su dependencia técnica no existe. |
| Política oficial B05 y fórmula/frontera de circuito | P2-R7-POLICY-01 v0.1 continúa marcada provisional; no hay aprobación externa comprobada. | La implementación se valida contra valores explícitos/sintéticos, no como regla oficial. |
| Contrato e integración P3/P4, AT-18 | Solo se valida la biblioteca local. No se modifican ni prueban consumidores externos en REM-03. | Revisión de API, versiones y ruta distribuida queda pendiente; en particular intercambio entre procesos de procedencia/cursor. |
| AT-19 con fuente/oráculo anual acordado | Hay oráculos sintéticos y propiedades locales, no replay con dataset real ni resultados aceptados por consumidores. | Aceptación integral pendiente. |
| AT-18/AT-19 criterios funcionales externos y aceptación docente | No hay evidencia de aprobación visible. | No declarar aceptación del sistema ni cumplimiento final. |

Los ocho informes iniciales permanecen como evidencia histórica del estado previo; los hallazgos cerrados localmente se explican en `09`, `10`, `11` y `13`. La matriz de estados actual está en `13-matriz-cierre-hallazgos.md`; la guía técnica está en `12-guia-integracion-r7.md`. Esta decisión no supone que la ausencia del CSV docente sea por sí misma un impedimento para el simulador.

## Verificación ejecutada

La siguiente tabla se completa con los resultados observados del cierre REM-03; no equivale a certificación externa.

| Control | Resultado |
|---|---|
| `mvn -f src/analitica-comun/pom.xml clean verify` | `BUILD SUCCESS`, 117 tests, 0 failures, 0 errors, 0 skipped. |
| Dependencias | Árbol de Maven con JUnit Jupiter 5.12.2 y transitivas solo `test`; sin dependencia productiva externa. |
| JAR | 90 entradas: 77 clases productivas y metadata Maven; 0 clases de prueba, fixtures, clases o paquetes Ice. Incluye `TopologyIndex`, `R7ProcessingContext`, `R7StreamingClassifier` y tipos de partición/cursor. |
| API | `javap -p -s` confirma overloads públicos previos de `R7Request` (9 y 10 parámetros), `NormalizationRequest` (9) y `NormalizationResult` (11); signatures presentes. Records agregaron componentes, por lo que no se afirma compatibilidad completa de reflexión, igualdad/hash, `toString`, serialización o deconstrucción. |
| Infraestructura/paralelismo | No se añadieron brokers, persistence, filesystem/red/Ice, workers, pools, `parallelStream` u otro paralelismo productivo. |
| AUD-01–04 | Re-regresiones vigentes; evidencia por test en matriz 13 y build completo. |
| Ownership | Cambios rastreados únicamente bajo `src/analitica-comun/` y `docs/specs/persona-2/`; el archivo PDF preexistente y no rastreado se preserva sin cambios. |
| `git diff --check` | Sin errores. |

No se alteraron informes originales de auditoría, módulos de otros integrantes, simulador AMI ni build raíz. No se declara cerrado el Quality Gate general ni se comienza T09.

Entorno observado para el build: Apache Maven 3.9.16, Java 21.0.4, Windows 11 x64. La inspección de contenido se realizó sobre `target/analitica-comun-0.1.0-SNAPSHOT.jar` generado por ese `clean verify`.

### Nota de compatibilidad pública

`javap` confirma los overloads previos publicados de 9 y 10 parámetros de `R7Request`, el de 9 parámetros de `NormalizationRequest` y el overload previo de `NormalizationResult` sin el nuevo componente de procedencia. Las firmas de esos overloads permanecen, pero los records tienen nuevos componentes canónicos: `R7Request` agregó `normalizationProvenance`/`topologyIndex`, `NormalizationRequest` agregó `topologyIndex` y `NormalizationResult` agregó `provenance`. No se promete igualdad, reflexión, `toString`, serialización ni patrones de deconstrucción compatibles.
