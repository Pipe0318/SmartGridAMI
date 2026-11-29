# Backlog de implementación (SDD)

T00 está **aprobada** y T01 **completada**. T02 cuenta con contrato/propuesta técnicamente validada, 20 pruebas exitosas y sigue **parcial / pendiente de aprobación externa**. El trabajo local de T03 finalizó con política P2-R7-POLICY-01 v0.1, pero su estado permanece **parcial / pendiente de decisiones externas**. T04–T07 están **completadas localmente** con dominio, balances, clasificación y fixtures sintéticos; AT-14–17 fueron verificados bajo la política provisional. REM-01 corrigió localmente AUD-01 y AUD-02 sobre T04–T07, y AUD-03/AUD-04 sobre T08; evidencia en `auditoria/09-remediacion-funcional.md`. T06 no convierte la consolidación de circuito en decisión oficial; siguen pendientes la aprobación funcional y la frontera/cabecera. T07 implementa y prueba la regla provisional, sin fijar umbrales oficiales; T08 sigue parcial: normalización sintética local verificada, REM-01 añade rechazo individual de potencia negativa y procedencia verificable en la ruta recomendada; AT-18 externo y validación del CSV real (B04) pendientes. T09–T26 no se han ejecutado. SDD v0.7.0 incorpora F9. La evidencia está en `13-bootstrap.md`, `09-testing.md` y `10-pendientes-trazabilidad.md`. Bxx remite a decisiones de 10; AT-xx a `09-testing.md`. T02 no introduce integración productiva ni receptor.

| Estado | ID | Tarea y entregable verificable | Depende de | Aceptación |
|---|---|---|---|---|
| [x] | T00 | Crear solo las tres rutas propias desde cero, configurar builds locales y toolchain, ejecutar smoke tests y registrar evidencia | Ninguna tarea previa; decisiones de B01 dentro de T00 | AT-26–28, gate obligatorio |
| [x] | T01 | Verificar inventario y documentar JDK/Ice, Slice, generación, build, test, ramas y ownership | T00 | Inventario y comandos reales; limitaciones registradas en 10 |
| [~] | T02 | Proponer y acordar con P3/P4, consultar P1: mapear R12 literal a Slice, IRecepcionDatagramas e IIngresoReportesCampo, códigos R1/F1, zona, metadatos, proxies y ACK (sin editar contratos globales) | T00,T01,B02–B03 | Borrador versionado y validado; aprobación externa y fixtures contractuales aprobados aún pendientes |
| [~] | T03 | Definir y versionar la política matemática/técnica R7 P2-R7-POLICY-01 v0.1; independiente del transporte Ice de T02 | T00,T01; B04/B05 para aprobación y semántica definitiva del dataset/clasificación | Política, contrato Java propuesto y oráculos sintéticos; parcial mientras falten confirmaciones externas |
| [x] | T04 | Crear dominio R7 y fixtures independientes de transporte; algoritmos fuera de alcance | T01; T03 provisional | Dominio y fixtures implementados; criterios AT-14–16 verificados posteriormente en T05/T06 |
| [x] | T05 | Implementar cálculo puro por transformador; validar entradas | T04 | AT-14–15 verificados con fixtures/oráculos sintéticos y política provisional |
| [x] | T06 | Implementar agregación de circuito con flags y cobertura | T05 | AT-16 verificado con fixtures/oráculos sintéticos y política provisional |
| [x] | T07 | Implementar clasificación energética y rachas por transformador/circuito bajo la política provisional, con meses no evaluables | T06 | AT-17 verificado localmente; REM-01 confirma cobertura mínima conocida como requisito de evaluabilidad; umbrales oficiales y contrato Java aún requieren aprobación externa |
| [~] | T08 | Implementar y probar normalización mensual condicional y source-neutral | T04,T03; B04 para perfil real del CSV | AT-12–13 y núcleo local de AT-18–19; REM-01 corrige rechazo de potencia negativa y procedencia; integración externa/dataset real pendientes |
| [ ] | T09 | Modelar topología, dispositivos y validación de IDs | T01,T02 | AT-01–02 |
| [ ] | T10 | Generar telemetría determinista y energía acumulada coherente | T09 | AT-02,05 |
| [ ] | T11 | Implementar escenarios críticos programables y terminales | T10,T02 | AT-03 |
| [ ] | T12 | Construir runner Java concurrente con pacing, límites y cierre | T10 | AT-01,06–07 |
| [ ] | T13 | Crear interfaz Java de transporte, stub, adaptador Ice y registro de intentos | T09,T12 | AT-04,07 |
| [ ] | T14 | Configurar perfiles de replay, ráfaga, fallos y manifiestos | T11–13 | AT-05–07,21 |
| [ ] | T15 | Inventariar y perfilar fuente real en modo lectura | T01,B04 | AT-08 |
| [ ] | T16 | Definir mapeo, validador de topología/lecturas y cuarentena | T15 | AT-09–11 |
| [ ] | T17 | Implementar lectura streaming, staging y carga por lotes | T16,B06 | AT-10–11 |
| [ ] | T18 | Probar reejecución, recuperación y conciliación | T17 | AT-10–11 |
| [ ] | T19 | Cargar el año real en destino autorizado y entregar manifiesto; P3/P4 verifican consulta y versión lógica | T18,B04,B06 | AT-08–10 |
| [ ] | T20 | Validar adaptador emisor propio contra monolito externo disponible | T02,T14,B03 | AT-04,21,23–24 |
| [ ] | T21 | Validar adaptador emisor propio contra distribuido externo disponible | T02,T14,B03 | AT-04,21,23–24 |
| [ ] | T22 | Entregar artefacto R7 y fixtures a P3/P4; contrastar evidencia de ejecución externa | T07,T08,B07 | AT-18,20,25 |
| [ ] | T23 | Reconciliar salidas exportadas de ambos análisis ejecutados por P3/P4 sobre año real (gate coordinado) | T19,T22 | AT-20,22 |
| [ ] | T24 | Medir capacidad local del simulador con stub, entregar perfiles y participar en experimentos dirigidos por P4; no crear harness | T14 para prueba local; T20,T21,B08 para colaboración externa | AT-21 |
| [ ] | T25 | Aportar oráculos R7 y verificar exactitud de salidas; colaborar con P4 en análisis de métricas externas | T23,B08 | AT-22 |
| [ ] | T26 | Actualizar README propios, instrucciones reales, evidencias e IAG; entregar aportes a P1/P4 | T24,T25 o bloqueos externos registrados | DoD 01 |

## Secuencia inicial cuando faltan documentos
T00 y T01 aprobadas; no repetir bootstrap ni inventario. Todas las tareas T02–26 dependen de T00/T01, incluso si la tabla no repite esa dependencia transitiva. T02 (transporte/contratos de telemetría) y T03 (política matemática R7) son tracks independientes; la aprobación de T02 no bloqueó el cálculo local puro. T04 creó el dominio y fixtures sintéticos con T03 v0.1 provisional; T05 y T06 implementaron los balances por transformador y circuito y verificaron AT-14–16. T07 implementa la clasificación por rachas y verifica AT-17 con umbral y duración sintéticos, no oficiales. No se eligió formato docente ni parámetros críticos oficiales, y la fórmula de circuito sigue pendiente de confirmación externa. T08 implementa las estrategias con semántica declarada y fixtures; el perfilado del dataset real sigue pendiente de B04. T15 requiere acceso docente, T17 requiere destino acordado, T20–23 requieren integración. Implementar interfaces sustituibles y pruebas de unidades sin inventar archivos de entrada. Si un requisito se bloquea, registrar motivo y continuar con tareas independientes.

### Cierre local REM-01 (sin cerrar el Quality Gate global)

REM-01 remedia únicamente AUD-01–04 conforme al registro `auditoria/09-remediacion-funcional.md`; actualiza evidencias y contratos de T04–T08 sin marcar aprobaciones de política o integración externa. PERF-01–05 permanecen pendientes, por lo que el gate general sigue abierto. REM-02 y T09 no se han iniciado.

## Plantilla de cierre por tarea
```text
Tarea:
Requisitos y AT:
Archivos modificados:
Decisiones y supuestos:
Comandos ejecutados y resultado real:
Evidencias (ruta/commit/run_id):
Riesgos o pendientes:
Estado: completada | parcial | bloqueada
```

## Cierre local REM-02 — optimización R7 (sin cerrar el Quality Gate general)

REM-02 corrigió localmente PERF-01–05 en `src/analitica-comun/`: validación topológica agrupada O(A log A), índices inmutables reutilizables, procesamiento por particiones con procedencia/cursor, barrido de solapamientos O(I log I) y pertenencia esperada con conjuntos. La evidencia completa y las limitaciones están en `auditoria/10-remediacion-rendimiento.md`. `mvn -f src/analitica-comun/pom.xml clean verify` ejecutó 115 pruebas, incluidas las 100 anteriores y 15 nuevas, sin fallos, errores ni omisiones.

El Quality Gate general permanece abierto: AUD-05 y los gates externos de dataset/contratos/integración no se resolvieron en REM-02. No se ejecutaron REM-03 ni T09; no se realizaron comparaciones monolito/distribuido ni mediciones de capacidad de P4.

## Propiedad de tareas F6
Todas las tareas de código son exclusivamente P2. T20–21 solo emisor propio; receptores P3/P4. T19, T22–25 incluyen entregas y dependencias externas: no crear tareas para modificar sus módulos. T24 tiene prueba local independiente y participación externa; registrar ambos estados por separado. T26 puede cerrar documentación local aun si los gates externos están pendientes; dejar constancia sin declarar la integración global completa. T00 y el límite de escritura de 14 son obligatorios en cada sesión.
