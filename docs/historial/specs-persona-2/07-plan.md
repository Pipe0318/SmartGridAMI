# Plan técnico de implementación

## Fase 0 — Creación de estructura, verificación y acuerdos
T00 aprobada conforme a 13 y T01 completada conforme a 10. No recrear el esqueleto ni repetir T00. T02 está técnicamente validada con 20 pruebas exitosas, pendiente de aprobación externa. El trabajo de definición de T03 está finalizado en P2-R7-POLICY-01 v0.1, pero la tarea conserva estado parcial por aprobaciones/datos pendientes. F9 se incorpora como fuente primaria literal junto con los refinamientos F7. T02 (transporte) no bloquea R7. T04 puede seleccionarse con política v0.1 explícita sin escoger el formato histórico; T08 definitivo sí depende del perfil CSV y su diccionario. Completar pendientes B01–B09 de 10. Java e Ice siguen confirmados. No elegir brokers, transporte definitivo, base de datos ni semántica ausente sin acuerdo. Las fases de simulador, analítica y datos conservan las fronteras de propiedad; no declarar integraciones completas.

## Distribución lógica propuesta (crear según 13 y adaptar si el equipo ya ha iniciado el build)

```text
src/
  simulador-ami/
    README.md
    [Java: config, topology, devices, generator, events, runner, transport/ice, metrics]
    [tests y fixtures del simulador]
  analitica-comun/
    README.md
    [biblioteca Java: domain, monthly-energy, balance, classification, validation]
    [tests y fixtures de R7]
scripts/
  datos/
    README.md
    [inspect, validate, load, verify, mappings]
    [tests y fixtures mínimos]
docs/specs/persona-2/
    [especificaciones de este paquete]
```

Nombres entre corchetes son responsabilidades, no nombres de archivos obligatorios. Respetar convenciones y herramientas existentes. No modificar build raíz; los responsables externos realizan sus cambios de dependencia. No crear una segunda implementación matemática dentro de cada arquitectura.

## Fases y entregables

| Fase | Desarrollo | Gate |
|---|---|---|
| 0A | Crear estructura propia, manifests locales y smoke tests | T00; AT-26–28 |
| 0B | Verificar inventario inicial y acordar contratos y política | T01–03; decisiones versionadas |
| 1 | Dominio y oráculos R7; normalización pura; cálculo, calidad, clasificación | T04–08; fixtures verdes |
| 2 | Simulador: topología, generador, eventos, concurrencia, transporte stub, métricas | T09–14; contrato y carga local reproducible |
| 3 | Dataset: perfilado, normalización, carga y verificación | T15–19; fixture y dataset docente verificables |
| 4 | Integración del lado propio y equivalencia coordinada con consumidores externos | T20–23; entregas propias y gates externos P3/P4 |
| 5 | Evidencias y documentación para sustentación | T24–26; evidencia propia, participación en runs P4 y registro de limitaciones |

Fases 1 y 2 pueden ejecutarse en paralelo solo si se coordinan cambios de dependencias. El mapeo real del dataset condiciona la implementación final de normalización y parser. No hacer optimizaciones que modifiquen el conjunto de trabajo antes de verificar exactitud.

## Estrategia de commits sugerida
0. `chore: bootstrap Persona 2 AMI simulator and shared analytics modules` (T00, primer commit técnico; incluir specs si procede).
1. `docs: add persona 2 SDD specifications` (si no se incluyeron en T00 y el equipo aprueba).
2. `feat: add shared R7 domain and balance calculations` + pruebas.
3. `feat: normalize monthly energy and classify critical losses` + pruebas.
4. `feat: implement concurrent AMI simulator and R12 events` + pruebas.
5. `feat: add reproducible simulation scenarios and transport adapters` + pruebas.
6. `feat: add historical dataset validation and loading scripts` + pruebas y mapeo real si disponible.
7. `test: verify AMI sender contracts and compare exported R7 results` (solo pruebas propias; coordinación externa).
8. `docs: document persona 2 runs, data quality and handoffs`.

No crear commits vacíos ni afirmar que ya se realizaron. Ajustar según ramas y reglas del equipo. Antes de cada commit revisar diff y pruebas, evitar datos docentes y secretos, no reescribir ramas compartidas.

## Riesgos técnicos
| Riesgo | Mitigación |
|---|---|
| Contrato R12 incompatible | Fixtures y validación conjunta previa |
| CSV estructurado confirmado, esquema/semántica desconocidos | Perfilado y mapeo configurable; no asumir columnas, unidades ni layout |
| Cálculo mensual incorrecto | Oráculos independientes, límites temporales y pruebas de calidad |
| Generador saturado | Límite de carga, prueba contra stub, registrar oferta real |
| Comparación injusta | Dataset, configuración, alcance y condiciones documentados |
| Distribuido pierde particiones | P4 implementa control de particiones; P2 verifica cobertura de salidas y entrega oráculos |
| Dependencia entre arquitecturas por núcleo | Biblioteca local reutilizable sin orquestación propia |

## Gate tecnológico
T00: crear y validar esqueleto (AT-26–28). T01: verificar e inventariar JDK, Ice runtime, slice2java/plugin, archivos .ice y generación de código, build local (raíz solo lectura si existe), JUnit, perfiles y comandos. T02: acordar un único contrato Slice o adaptadores compatibles con contratos existentes. T13: stub Java primero y adaptador Ice según contrato. T20–22: pruebas Ice reales y verificación de dependencia común R7; incorporar AT-23–25.
