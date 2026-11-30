# 02. Matriz de cumplimiento SDD

## Criterio de estado

**Satisfecho localmente** significa que el caso sintético y su criterio verificable pasan en el módulo. **Parcial** indica que existe implementación o pruebas, pero hay defectos, una parte del criterio no está cubierta o falta validación integral. **Bloqueado externamente** identifica evidencia que depende de artefactos, contratos o decisiones ausentes. Una fila local correcta no equivale a aprobación de política o de consumidor.

## Matriz T04–T08 y AT-14–AT-19

| Requisito | Estado de auditoría | Evidencia / motivo |
|---|---|---|
| T04: dominio R7, relaciones y valores | Parcial | Registros/enum inmutables, copias defensivas y validación topológica. AUD-02 demuestra que el invariante de balance VALID no excluye pérdida negativa. APIs públicas y relación circuito→transformador→medidores están presentes. |
| T04: fixtures representables | Satisfecho localmente | Fixtures sintéticos de AT-14/15/16 se representan. El test de fixtures verifica estructura/invariantes, no ejecuta algoritmos; los calculadores posteriores sí usan oráculos de fixture. |
| T05 / AT-14 | Satisfecho localmente | 1000 − (450 + 350) = 200 kWh; 100 × 200 / 1000 = 20 %. Pruebas del calculador contrastan los campos esperados. Sin validación de fuente histórica. |
| T05 / AT-15: macro cero | Satisfecho localmente | Conserva pérdida absoluta y produce porcentaje nulo/estado ZERO_MACRO. |
| T05 / AT-15: faltante | Satisfecho localmente | Dos medidores esperados y uno observado producen INCOMPLETE y no publican balance completo ni imputan cero. |
| T05 / AT-15: residual negativo | Parcial | El calculador conserva −20 kWh/−20 % y REVIEW_REQUIRED. AUD-02: los tipos de dominio también aceptan esos números como VALID/NORMAL si se construyen directamente. |
| T06 / AT-16 | Satisfecho localmente, política no aprobada | 4000/3650/350/8.75 % es correcto; prueba rechaza promedio simple de 20 % y 5 %. La fórmula de consolidación y posible macro de cabecera siguen siendo propuestas pendientes de B05. |
| T07 / AT-17: umbral y racha | Parcial | Comparación exacta e inclusiva y rachas cubiertas; 20, 15, 16 con umbral 15 y K=3 → WATCH, WATCH, CRITICAL. AUD-01 permite CRITICAL con cobertura por debajo del mínimo si la fila pública llega como VALID. |
| T07: períodos no evaluables, independencia y preservación | Satisfecho localmente en casos cubiertos | Mes faltante/no evaluable reinicia la racha; diciembre/enero, series independientes y preservación de energía/flags probados. Umbral y K son sintéticos, no defaults aprobados. |
| T08 / AT-12: contador mensual | Satisfecho sintéticamente | Lecturas de frontera 1000 y 1120 dan 120 kWh; no se verificó el esquema/cadencia del CSV real. |
| T08 / AT-13: calidad y fronteras | Parcial | Casos sintéticos cubren anclas ausentes, duplicados, decrementos, reset/rollover explícitos, solapamiento y cruce de mes/asociación. AUD-03 contradice el contrato documentado para potencia muestreada negativa en una entrada de una muestra. |
| T08: no imputación / cobertura | Satisfecho localmente en rutas probadas | Los casos de falta de frontera, transición no resuelta o energía no atribuible devuelven desconocido e incompleto. No hay selección automática por magnitud ni imputación. B04 impide afirmar que una estrategia coincide con los datos reales. |
| T08: año anual real | Bloqueado externamente | CSV, diccionario, semántica, zona, unidad y cadencia no están en el workspace; no se ejecutó replay anual. |
| AT-18: núcleo común y consumidores | Parcial / bloqueado externamente | Se verificó aislamiento del artefacto local, dependencias y flujo extremo a extremo del mismo módulo. No se ejecutó baseline ni integración en los consumidores P3/P4. |
| AT-19: determinismo/oráculos/propiedades | Parcial | Orden, fixtures y casos de frontera sintéticos pasan. No representa el año real ni la validación por propiedades/año completo indicada en la aceptación. |
| T09 y tareas posteriores | No iniciado | Expresamente fuera del alcance de esta auditoría y de la instrucción del usuario. |

## Decisiones o evidencias ausentes

| Elemento | Clasificación | Efecto |
|---|---|---|
| Enunciado del proyecto final | Bloqueado externamente | No es posible contrastar requisitos no presentes. |
| F7 / corrección CRC-08 citada en las especificaciones | Bloqueado externamente | Se toma como evidencia primaria disponible el Parcial 2; no se inventa el contenido F7. |
| CSV histórico/topológico y diccionario B04 | Bloqueado externamente | No se puede fijar estrategia, unidad, zona, cadencia, reinicios ni validar la normalización real. |
| Umbral, persistencia K, mínimo de cobertura, residual negativo y población vacía B05 | Política provisional pendiente | Los valores de fixtures permiten probar código, no definir una regla productiva. |
| Fórmula/frontera de circuito y medidor de cabecera | Política provisional pendiente | La suma antes del porcentaje es aritméticamente consistente, pero su ámbito físico requiere autoridad funcional. |
| API y baseline en monolito/distribuido, AT-18 | Bloqueado externamente | Falta evidencia de P3/P4 y de uso en ambos consumidores. |

## Referencias SDD

- SDD y estatus de tareas: docs/specs/persona-2/08-tasks.md, líneas 3 y 10–15.
- AT-14–19 y estado de pruebas: docs/specs/persona-2/09-testing.md, líneas 20–27, 64–104 y 155–174.
- Registro de bloqueos B04/B05 y estado T08: docs/specs/persona-2/10-pendientes-trazabilidad.md, líneas 11, 244–276.
- Reglas y política versionada: docs/specs/persona-2/05-analitica-r7.md, líneas 19, 39–47, 63, 71–94; docs/specs/persona-2/17-politica-analitica-r7.md, §§ 9–11 y 16.
- Enunciado leído: docs/enunciado parcial 2/Parcial_2_SmartGrid_AMI.pdf, 5 páginas. El registro de lectura está en docs/specs/persona-2/10-pendientes-trazabilidad.md, línea 50.
