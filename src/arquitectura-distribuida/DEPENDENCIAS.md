# Persona 4: inventario, decisiones y entregas pendientes

Revisión inicial: 2026-11-29. Base `main` eeae040; referencias locales `origin/develop` 0c3ff60, `origin/feature/persona-3-monolito-dashboard` 6edec4b y `origin/feat/pipe` 3f6df11. Fetch remoto falló por falta de credenciales (`unable to get password from user`, comprobado con prompts interactivos desactivados): el inventario describe estas referencias, no garantiza novedades del servidor.

`main` contiene P3 y los modelos iniciales P2. Los commits de P3/develop ya son ancestros de main. La diferencia exclusiva de `feat/pipe` contiene normalización, calculadores, clasificación incremental, índices y auditoría R7. No fusionar toda esa rama como si fuese otro backend ni duplicar sus fórmulas. No se encontraron `model/`, diagramas, deployment definitivo ni los PDF/DOCX citados por las specs: solo están sus referencias documentales.

Actualización de esta continuación, 2026-11-29: fetch exitoso autenticando como `ValentinaM31`. `origin/develop` avanzó a `5ecdd78bededacabb65b842d50b7ca977ceb326e` e incorporó R7; `origin/feat/pipe` a `e1b24eb`. No hubo nuevas interfaces productivas del simulador/monolito ni deployment P1. El build P4 ahora extrae el módulo R7 de un SHA fijo en `infra/.cache`, lo compila junto al backend en un reactor y registra SHA-256 del JAR. Esto resuelve el empaquetado local sin esperar publicación Maven ni editar fuentes ajenas; no resuelve el histórico ni los contratos remotos.

| Responsable | Entrega necesaria | Actividad de P4 que depende de ella |
|---|---|---|
| P1 | Patrones seleccionados, deployment final, gateway, QAW y límites medibles | Homologar el broker, puertos y escenarios; no declarar validación del diseño definitivo |
| P2 con P3/P4 | Slice compartido y versión, catálogo, unidades y zona | Conectar el simulador real a la ingesta. El Slice local P4 es propuesta aislada |
| P2 | Mantener API R7 y acordar la versión/JAR usados también por P3 | Empaquetado P4 resuelto desde develop 5ecdd78; falta verificar que ambos consumidores ejecuten el mismo artefacto |
| P2/equipo/docente | Histórico anual y diccionario, normalización, topología temporal, versiones y manifiesto | Implementar proveedor histórico real; ejecutar el año y verificar exactitud |
| P3 | Endpoint Ice monolítico, consulta de confirmación persistida, R7 secuencial y exportación | Benchmark comparable de ambas arquitecturas |
| P3 | Adaptador de red del dashboard, snapshot y autorización acordados | Consumir las notificaciones P4 en la interfaz existente; ejemplo entregado sin editar `dashboard/` |
| Todos | Hardware, agenda/semilla común, parámetros QAW y análisis conjunto | Harness/recolector/comparador disponibles; falta ejecución comparativa y muestreo de recursos, no hay cifras experimentales |

## Decisiones locales revisables

Java 21 + Ice 3.7.11. Broker propio con cola persistente PostgreSQL, workers competidores, leases y fencing. `FOR UPDATE SKIP LOCKED` permite procesos independientes sin mantener una transacción abierta durante el cálculo. No se incorpora un proveedor de broker que no figure en el deployment disponible. P1 debe confirmar si su diseño requiere RabbitMQ/IceStorm: en ese caso se sustituye el adaptador de cola antes de validar arquitectura.

El ACK de ingesta significa `Persisted` en la cola durable, **no** procesamiento completado. Entrega al menos una vez; resultado y notificación idempotentes se confirman juntos. La base de datos es un punto de falla en este prototipo; no se afirma alta disponibilidad. La recuperación por lease puede repetir cómputo pero un token vencido no puede confirmar efectos. Las versiones y la clasificación energética pertenecen a P2.

## Registro IAG

2026-11-29, Codex: solicitud de revisar documentación y ramas, implementar Persona 4 en rama separada, dividir en commits, informar dependencias y aplazar pruebas cuando no convengan. Cambios aceptados automáticamente dentro de las tres rutas propias. Pendiente revisión humana del equipo y homologación de contratos/patrones. La evidencia de compilación y las limitaciones se registran en README; no confundir compilación con pruebas de integración o carga.

2026-11-29, continuación autorizada: revisión remota con cuenta ValentinaM31; build R7 desde develop, control por huella/zona, decimales exactos, replay async acotado, harness/recolectores/exportación/comparación y sampler Docker. Nueve verificaciones offline con fixtures propios pasaron; perfil R7 empaquetado con tests Maven omitidos e imagen local construida. No se ejecutaron cargas comparativas ni se inventó proveedor del histórico, endpoint monolítico o aprobación de patrones. Las tres rutas de propiedad P4 se conservan; fuentes P2 se extraen a caché ignorada, sin modificaciones ajenas.
