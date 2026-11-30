# Veredicto final

## A. Quality Gate local del simulador

### **REQUIERE CORRECCIONES ANTES DE CONTINUAR**

El código productivo no puede considerarse listo para cerrar su gate local por SIM-T11-01 (HIGH): potencia de sobrecarga reportada y energía acumulada divergen bajo el método de integración del propio T10. La suite de 71 pruebas no incluye la energía posterior a ese evento.

El resultado de **mvn -f src/simulador-ami/pom.xml clean verify** fue BUILD SUCCESS con 56 Surefire y 15 Failsafe, sin fallos/errores/omitidas. Esa evidencia confirma compilación, tests y comunicación TCP loopback de la propuesta; no invalida el hallazgo.

Hay observaciones de menor impacto que no justifican por sí solas el gate: zona DST ambigua, ausencia de resumen parcial al cancelar, streams duplicados admitidos por API genérica, IDs Unicode malformados, dependencia Ice compile y reconstrucción de replay desde manifest. Se documentan en 03 y 08.

## B. Aceptación integral del simulador

### **PARCIAL; ACEPTACIÓN INTEGRAL PENDIENTE**

La implementación cubre localmente las responsabilidades esperadas de Persona 2: dominio topológico, perfiles lazy, escenarios, reportes separados, runner acotado, puerto de transporte genérico, identidad de mensaje, métricas y configuración de corrida. Mantiene separación razonable entre dominio, generación, escenarios, ejecución y transporte. No implementa persistencia de backend, broker, worker distribuido ni responsabilidades de P3/P4.

La comunicación Ice probada es TCP loopback con bindings de una propuesta Slice compilada solo para test. No valida un contrato compartido aprobado, endpoints ni receptores reales. No se puede declarar aprobados campo R12, unidades, códigos R1/F1/F7, zona, formato de reportes, ACK, entrega, persistencia, política de retries o configuración de adapters productivos sin esa evidencia.

Tampoco están disponibles el enunciado del proyecto final como artefacto, dataset/inventario B04 y su diccionario. El Parcial 2 sí está disponible; los ejemplos visuales no sustituyen el inventario docente. La integración con P3/P4 y benchmarks AT-21/22 permanecen externos/pendientes. Esta auditoría no inventa resultados de esas fuentes.

## Continuidad del proyecto

El gate local requiere reparar la incoherencia overload antes de continuar con aceptación del simulador. La ausencia de dataset, receptores o benchmark no convierte automáticamente T15 en bloqueada: el backlog debe decidir si el trabajo de dataset puede prepararse con sus entradas disponibles. Esta auditoría no inició T15 ni cambió módulos, contratos, pruebas o código.

La auditoría R7 previa se conserva sin cambios y sirvió solo de referencia metodológica. Ver hallazgos y matriz en 03-hallazgos-tecnicos.md y 02-matriz-cumplimiento-sdd.md.
