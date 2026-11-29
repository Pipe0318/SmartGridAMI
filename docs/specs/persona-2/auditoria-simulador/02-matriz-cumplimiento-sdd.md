# Matriz de cumplimiento SDD — T09–T14

## Convenciones

- **Satisfecho localmente:** evidencia del componente dentro del simulador, con el alcance probado.
- **Parcial:** hay trabajo local, pero falta cobertura/requisito o un fallo encontrado.
- **Incumplido localmente:** una conducta implementada contradice el requisito/local semantics.
- **Bloqueado externamente:** no se puede aceptar la integración sin fuente, contrato, consumidor o experimento ajeno al alcance local.

Un criterio puede estar satisfecho localmente y bloqueado externamente a la vez. El estado no convierte una fixture sintética en integración real.

## Criterios de aceptación vigentes

| Criterio | Estado local | Estado integral | Evidencia y límite |
|---|---|---|---|
| AT-01: SM, macromedidor y terminal; concurrencia >1 y dentro del límite | Parcial | Bloqueado externamente | T09 contiene los tres tipos; T12 limita workers/pendientes y T13 prueba streams por loopback. Falta repetir contra contrato y stub/receptores aprobados. |
| AT-02: siete campos R12, fechas, huérfanos, NaN e inválidos | Parcial | Bloqueado externamente | T10 proyecta siete componentes y T09 valida referencias. El validador de fixtures opera solo en test source set y valida una propuesta. BigDecimal no representa NaN/Inf; el contrato productivo, rangos, unidad y zona no están aprobados. SIM-T10-01 afecta el orden local en zona con DST. |
| AT-03: eventos críticos y cuatro reportes F7 sin lecturas ficticias | Incumplido localmente en consistencia de sobrecarga; el resto parcial | Bloqueado externamente | T11 prueba los tipos críticos y conserva reportes como payload distinto. SIM-T11-01 contradice la coherencia potencia/energía para OVERLOAD. Códigos, categoría/prioridad y recepción final dependen del contrato/acuerdo. |
| AT-04: enviar agenda a cada destino con correlación | Satisfecho contra dobles loopback provisionales | Bloqueado externamente | IceContractIT fuerza TCP loopback y corrobora correlación/rutas. No acredita P3/P4, contrato aprobado, persistencia ni aceptación. |
| AT-05: misma semilla/configuración produce mismo contenido lógico | Satisfecho bajo precondiciones; parcial como replay autónomo | Parcial / pendiente de procedencia contractual | T14 compara contenido por dispositivo/secuencia con factories deterministas iguales; cambia runId sin cambiar payload y separa messageId. SIM-T14-01: el manifest no guarda las factories/perfiles/planes. |
| AT-06: picos, límite, pendientes, conteo no ofrecido y cierre al cancelar | Parcial | Parcial | Runner usa pool fijo, cola acotada y contrapresión. Las pruebas verifican límites/cierre con latches. SIM-T12-01: cancelación propaga InterruptedException sin devolver conteos ni manifest parcial, aunque AT-06 pide contabilización de no ofrecidos ante cancelación. |
| AT-07: timeout, conexión, rechazo y retry configurado | Parcial | Bloqueado externamente | Se distinguen outcomes y correlación en handler/loopback; no hay retry automático, apropiadamente no autorizado. Falta política contractual de idempotencia y semántica de retry configurado. |
| AT-21: benchmark de carga/fallos comparable | Instrumentación local disponible; no medido | Bloqueado/dirigido por P4 | Hay duración, throughput derivable, outcomes y conteos; esta auditoría no hizo benchmark. Sin receptores, condiciones/hardware y método P4 no existe resultado comparativo válido. |
| AT-22: cálculo anual en ambas arquitecturas | No evaluado aquí | Bloqueado externamente | La corrida anual, integración del backend y comparación son coordinadas/propiedad P4. |

## Tareas T09–T14

| Tarea | Evaluación del alcance local | Evaluación SDD / dependencia |
|---|---|---|
| T09 — topología e IDs | **Satisfecho localmente con observaciones.** Records inmutables, cinco índices tipados ordenados, IDs repetidos dentro de clase rechazados, referencias jerárquicas comprobadas. | **Parcial** para AT-01/02: faltan inventario docente y validación contractual. SIM-T09-01 afecta IDs Unicode malformados; no hay evidencia para juzgar IDs reales. |
| T10 — telemetría y energía | **Parcial.** Iterador lazy, semilla por corrida/dispositivo/ordinal, siete campos Java, energía previa × duración, 30/60 y cadencias declaradas. | **Parcial** para AT-02/05: unidades/rangos/zona/catálogos pendientes; SIM-T10-01 en zonas DST. Perfil eléctrico es caller-owned, no regla oficial. |
| T11 — escenarios y reportes | **Parcial; defecto local reproducible.** Caída, sobretensión, tamper, overload y last gasp; reportes de campo son objetos separados. | **Incumplido localmente** para la coherencia energética de overload (SIM-T11-01); **parcial/bloqueado** para códigos F1/R1/F7 y recepción aprobada. |
| T12 — runner | **Satisfecho en límites normales; parcial en bordes.** Pool fijo, cola/ventana outstanding acotada, backpressure, orden por stream, cierre y restauración de interrupción. | **Parcial** AT-01/06/07: callback/contrato real pendiente; no hay resumen de cancelación y el API permite identidades duplicadas (SIM-T12-01/02). |
| T13 — transporte | **Satisfecho localmente como puerto neutral y adapter de pruebas.** Correlación, resultados diferenciados, no-retry, ring y loopback TCP. | **Parcial** hasta Slice común, unidades/códigos/ACK, endpoints y consumidores reales. El scope de Ice en POM merece ajuste (SIM-T13-01). |
| T14 — configuración y corrida | **Parcial.** Properties estrictas, perfiles, ejecución integral local, selectors, ring y manifest normal. | **Parcial** AT-05–07/21: replay requiere artefactos caller-owned; cancelación no entrega manifest parcial; benchmark no ejecutado. |

## Contraste con documentos de requisitos

El backlog vigente identifica T09–T14 como iniciadas/parciales en **docs/specs/persona-2/08-tasks.md** y la actualización de **09-testing.md** reconoce 56 Surefire + 15 Failsafe. **10-pendientes-trazabilidad.md** declara expresamente: Slice v0.1 no aprobado, ausencia de adapter productivo, manifest solo normal, factory/plan caller-owned y benchmark AT-21 pendiente. Esta auditoría mantiene esas limitaciones como dependencias o decisiones, no como defectos automáticos.

El Parcial 2 (pp. 1–3) enuncia contexto de 800k a 2M medidores, aprox. 120 circuitos, cadencias 30/60 s, volúmenes diarios y siete valores R12. No se proporcionó el inventario/CSV con el que medir compatibilidad de T09 ni curvas/valores oficiales de T10. Tampoco se encontró un archivo del enunciado final; no se atribuyen requisitos no visibles.
