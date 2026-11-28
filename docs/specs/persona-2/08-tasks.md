# Backlog de implementación (SDD)

T00 está **aprobada** y T01 **completada**. T02 cuenta con contrato/propuesta técnicamente validada, 20 pruebas exitosas y sigue **parcial / pendiente de aprobación externa**. El trabajo local de T03 finalizó con política P2-R7-POLICY-01 v0.1, pero su estado permanece **parcial / pendiente de decisiones externas**. T04 está **parcial**: dominio R7 y fixtures sintéticos implementados; AT-14–16 solo cubren representación/invariantes, no el cálculo matemático reservado para T05/T06. T05–T26 no se han ejecutado. SDD v0.7.0 incorpora F9. La evidencia está en `13-bootstrap.md` y `10-pendientes-trazabilidad.md`. Bxx remite a decisiones de 10; AT-xx a `09-testing.md`. T02 no introduce integración productiva ni receptor.

| Estado | ID | Tarea y entregable verificable | Depende de | Aceptación |
|---|---|---|---|---|
| [x] | T00 | Crear solo las tres rutas propias desde cero, configurar builds locales y toolchain, ejecutar smoke tests y registrar evidencia | Ninguna tarea previa; decisiones de B01 dentro de T00 | AT-26–28, gate obligatorio |
| [x] | T01 | Verificar inventario y documentar JDK/Ice, Slice, generación, build, test, ramas y ownership | T00 | Inventario y comandos reales; limitaciones registradas en 10 |
| [~] | T02 | Proponer y acordar con P3/P4, consultar P1: mapear R12 literal a Slice, IRecepcionDatagramas e IIngresoReportesCampo, códigos R1/F1, zona, metadatos, proxies y ACK (sin editar contratos globales) | T00,T01,B02–B03 | Borrador versionado y validado; aprobación externa y fixtures contractuales aprobados aún pendientes |
| [~] | T03 | Definir y versionar la política matemática/técnica R7 P2-R7-POLICY-01 v0.1; independiente del transporte Ice de T02 | T00,T01; B04/B05 para aprobación y semántica definitiva del dataset/clasificación | Política, contrato Java propuesto y oráculos sintéticos; parcial mientras falten confirmaciones externas |
| [~] | T04 | Crear dominio R7 y fixtures independientes de transporte; algoritmos fuera de alcance | T01; T03 provisional | AT-14–16: modelos, invariantes y fixtures representables; resultados matemáticos siguen pendientes de T05/T06 |
| [ ] | T05 | Implementar cálculo puro por transformador; validar entradas | T04 | AT-14–15 |
| [ ] | T06 | Implementar agregación de circuito con flags y cobertura | T05 | AT-16 |
| [ ] | T07 | Implementar rachas de criticidad y pruebas de meses no evaluables | T06 | AT-17 |
| [ ] | T08 | Implementar/validar normalización mensual según semántica y límites | T04,T03,B04 | AT-12–13,18–19 |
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
T00 y T01 aprobadas; no repetir bootstrap ni inventario. Todas las tareas T02–26 dependen de T00/T01, incluso si la tabla no repite esa dependencia transitiva. T02 (transporte/contratos de telemetría) y T03 (política matemática R7) son tracks independientes; la aprobación de T02 no bloqueó el cálculo local puro. T04 produjo el dominio y fixtures sintéticos con T03 v0.1 provisional; no eligió formato docente ni parámetros críticos oficiales y sigue parcial hasta implementar/verificar cálculos en T05/T06. T15 requiere acceso docente, T08 definitivo requiere semántica real, T17 requiere destino acordado, T20–23 requieren integración. Implementar interfaces sustituibles y pruebas de unidades sin inventar archivos de entrada. Si un requisito se bloquea, registrar motivo y continuar con tareas independientes.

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

## Propiedad de tareas F6
Todas las tareas de código son exclusivamente P2. T20–21 solo emisor propio; receptores P3/P4. T19, T22–25 incluyen entregas y dependencias externas: no crear tareas para modificar sus módulos. T24 tiene prueba local independiente y participación externa; registrar ambos estados por separado. T26 puede cerrar documentación local aun si los gates externos están pendientes; dejar constancia sin declarar la integración global completa. T00 y el límite de escritura de 14 son obligatorios en cada sesión.
