# Arquitectura distribuida — Persona 4

Implementación local Java 21 / Ice 3.7.11. Solo modifica `src/arquitectura-distribuida/`, `infra/` y `tests/performance/`. La rama nace de `main` sin fusionar ni editar módulos de P2/P3. Revisar [dependencias del equipo](DEPENDENCIAS.md) antes de integrar.

## Estado de las responsabilidades

| Responsabilidad | Entrega local | Falta para validación completa |
|---|---|---|
| Backend distribuido / Broker | Receptor Ice twoway, broker de cola PostgreSQL | P1 confirma los patrones y deployment; P2/P3 homologan Slice |
| Colas, workers y entrega confiable | Validados localmente con PostgreSQL/Ice: deduplicación, contrapresión, caída tras reclamo, recuperación por lease, fencing, retry y DEAD | Escenarios completos QAW, reinicio de infraestructura y carga comparativa |
| Eventos al dashboard | API de consulta y SSE persistente; adaptador espera aplicación async y reabre desde cursor guardado al fallar | P3 incorpora el adaptador al dashboard y acuerda snapshot/autorización |
| Cálculo anual | Fuente mensual verificada, lector CSV P2, dos circuitos/año sintéticos ejecutados en workers separados | P2 publica preparación del histórico real; contrastar con ejecución secuencial P3 |
| Contenedores y despliegue | Compose completo ejecutado y retirado en proyecto temporal, con workers de ambas colas | Homologar deployment P1 y entorno experimental conjunto |
| Carga comparativa | Controlador, preflight, recolector P4, métricas por ID, exportador y comparador R7 | Emisor P2, recolector monolítico P3, dataset/QAW y medición CPU/RAM; ejecución comparativa aplazada |

## Flujo y garantías implementadas (pendientes de pruebas de integración)

`Simulador → Ice Ingestion → transacción cola PostgreSQL → worker → transacción resultado/estado/notificación → consulta y SSE → adaptador dashboard`.

Ingesta valida formato R12, fecha estricta, metadatos, números finitos e inventario propio. La respuesta `Accepted/Persisted` ocurre después de commit del mensaje en cola; **no significa procesamiento terminado**. La identidad es `messageId` global y la huella SHA-256 cubre payload y metadatos canónicos. Repetir contenido idéntico devuelve `Duplicate`; reutilizar ID con otro contenido devuelve `Conflict`. La serialización ordena propiedades y claves para que la huella sea estable entre procesos. No usar el prefijo reservado `annual:` para mensajes del emisor.

Workers reclaman trabajos mediante `FOR UPDATE SKIP LOCKED` y cierran esa transacción antes del cómputo. Cada reclamo tiene token y vencimiento; otro worker puede recuperar un lease vencido. El token se comprueba dentro de la transacción que registra resultado, último estado eléctrico y notificación. Un worker atrasado no puede confirmar efectos. El heartbeat renueva cada tercio del lease. Tras fallo temporal, reintento diferido exponencial de 2 a 60 segundos, hasta `AMI_MAX_ATTEMPTS`; entrada inválida o intentos agotados terminan en `DEAD`. No se implementa replay automático de DEAD: investigar antes de reprogramar con una identidad nueva.

La entrega es al menos una vez; el cómputo puede repetirse. El commit de resultado por job es único. Los cursores de notificaciones se asignan bajo un bloqueo de orden de commit para no saltar eventos concurrentes al reconectar. No hay cola de clientes en RAM ni eliminación automática del log. El almacenamiento y admisión usan bloqueos cortos y una base central: su capacidad y disponibilidad **no están demostradas**, y deben medirse. PostgreSQL debe conservar `fsync` y `synchronous_commit` para que el ACK durable mantenga su significado.

## Compilar sin tests

```powershell
mvn -f src/arquitectura-distribuida/pom.xml "-Dmaven.test.skip=true" clean package
```

Genera Slice dentro de `target/`, el JAR ejecutable y `target/lib/`. No modifica ni instala los módulos ajenos. Los scripts de [infraestructura](../../infra/README.md) usan el mismo build. Si el shim de Oracle no funciona, configurar `JAVA_HOME` al JDK 21 real y anteponer su `bin` al PATH de la sesión.

La integración anual opcional se empaqueta con `./infra/scripts/build.ps1 -WithR7 -PackageOnly`. Extrae R7 y el lector CSV desde el SHA fijo `316db5c7224875f42b53aaebde6a4e2849048825` publicado en `origin/feat/pipe`, en caché propia ignorada, y compila ambos módulos en el mismo reactor sin instalar un SNAPSHOT global. Escribe `target/r7-provenance.json` con commit, huella del JAR y estado limpio/sucio del backend. No modifica los archivos de P2. `-AnalyticsRef` selecciona otra revisión explícita, que debe incluir el paquete `analitica.dataset`; la revisión anterior 5ecdd78 ya no basta para compilar esta fuente. El perfil `r7` añade adaptadores y Jackson Java Time/Optional. Ver [integración](integracion/README.md).

`MonthlyCsvHistoricalSource` lee el [intercambio mensual preparado](integracion/historico-mensual.md). Exige versiones/zona, huella de manifiesto y de cada partición, inventario completo y políticas explícitas. Usa la normalización P2 para emitir procedencia auténtica y conserva faltantes/calidad. No interpreta ni suma los contadores del CSV bruto del profesor. El mapeo de ese histórico sigue siendo entrega P2.

Los workers calculan la huella SHA-256 del JAR R7 realmente cargado y exigen que coincida con `analyticsJarSha256` de la solicitud, además de validar `reportingZone` contra el contexto. Se rechaza mezclar zonas o binarios. Los decimales de salida se serializan como texto sin exponente y las fechas ISO como texto para conservar exactitud al exportar/comparar en JavaScript. Esta representación local necesita homologación con P3.

## Ejecutar procesos sin contenedores

Requiere PostgreSQL 16 y una base propia vacía. Variables mínimas `AMI_DB_PASSWORD`, `AMI_JDBC_URL` (por defecto `jdbc:postgresql://localhost:5432/ami`) y `AMI_DB_USER` (por defecto `ami`). Desde la raíz, ejecutar primero migración:

```powershell
java -jar src/arquitectura-distribuida/target/arquitectura-distribuida-0.1.0-SNAPSHOT.jar migrate
```

Luego ejecutar el mismo JAR en terminales separadas con `broker`, `worker` y `dashboard`. Se pueden iniciar varios workers en distintos procesos/nodos con acceso a la misma base. `AMI_WORKER_QUEUE=realtime` es el valor predeterminado; `annual` exige el proveedor R7. La ingesta necesita inventario en `p4_devices`: cargar desde la fuente acordada; [seed-demo.sql](../../infra/seed-demo.sql) es opcional y exclusivamente sintético.

Configuración adicional: `AMI_ICE_ENDPOINTS` (localhost:10010), `AMI_HTTP_HOST` (localhost), `AMI_DASHBOARD_PORT` (8080), `AMI_DASHBOARD_ORIGIN`, `AMI_QUEUE_CAPACITY` (100000), `AMI_LEASE_SECONDS` (120), `AMI_MAX_ATTEMPTS` (5) y `AMI_EVENT_CATALOG` (ruta opcional). Los valores de capacidad y límites son decisiones de desarrollo, no objetivos de la ciudad ni métricas QAW. El catálogo incluido replica los códigos candidatos de la demo P3; prioridad/categoría siguen pendientes de homologación. El broker no convierte residual R7 en fraude probado.

## Evidencia real y pendientes

Primera entrega, 2026-11-29: Maven `package` base y repetición offline finalizaron `BUILD SUCCESS` con tests omitidos y generación Slice 3.7.11. JDK `21.0.12`, Maven `3.9.16`. Se compiló también el adaptador contra fuentes R7 extraídas en un directorio ignorado; esa primera comprobación no empaquetó el perfil Maven R7.

Continuaciones, 2026-11-29: reactor Maven con R7 y lector CSV P2 finalizó `BUILD SUCCESS`, tests Maven omitidos. Nueve verificaciones offline Node pasaron. Después, `validate-local.ps1` comprobó 41 condiciones con PostgreSQL real, Ice TCP, procesos worker independientes y dataset mensual sintético. Incluye API/SSE, caída de un proceso tras reclamar un trabajo, fencing con su token real, retry, DEAD y cola llena. `validate-deployment.ps1` ejecuta el Compose completo en un proyecto aleatorio con dos workers por cola y retira sus recursos al terminar. Evidencia y límites en [validación local](integracion/validacion-local.md). No se ejecutó año docente ni carga comparativa: no hay cifras de throughput, latencia, speedup o capacidad.

Referencias técnicas: [ObjectAdapter Ice 3.7](https://doc.zeroc.com/api/ice/3.7/java/com/zeroc/Ice/ObjectAdapter.html), [bloqueos y SELECT PostgreSQL](https://www.postgresql.org/docs/16/sql-select.html). Las propuestas de P2 están en `docs/specs/persona-2/`; referencias documentales a PDF/DOCX no sustituyen archivos ausentes del checkout.
