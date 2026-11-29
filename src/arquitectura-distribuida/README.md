# Arquitectura distribuida — Persona 4

Implementación local Java 21 / Ice 3.7.11. Solo modifica `src/arquitectura-distribuida/`, `infra/` y `tests/performance/`. La rama nace de `main` sin fusionar ni editar módulos de P2/P3. Revisar [dependencias del equipo](DEPENDENCIAS.md) antes de integrar.

## Estado de las responsabilidades

| Responsabilidad | Entrega local | Falta para validación completa |
|---|---|---|
| Backend distribuido / Broker | Receptor Ice twoway, broker de cola PostgreSQL | P1 confirma los patrones y deployment; P2/P3 homologan Slice |
| Colas, workers y entrega confiable | Cola durable acotada, procesos competidores, leases renovables, fencing, deduplicación, reintentos y estado DEAD | Ejecutar integración, reinicio y caída de workers; no hay evidencia experimental todavía |
| Eventos al dashboard | API de consulta y SSE persistente con replay; adaptador JS entregado | P3 incorpora el adaptador al dashboard y acuerda snapshot/autorización |
| Cálculo anual | Plan circuito-año, control de particiones, adaptador al núcleo R7 y clasificación mensual ordenada | Publicar JAR R7 de P2 e implementar proveedor del dataset real |
| Contenedores y despliegue | Dockerfile, Compose, migración, scripts build/start/stop | Construir y ejecutar contenedores con Docker disponible; revisar deployment con P1 |
| Carga comparativa | Protocolo y manifiesto de captura | Harness y ejecución aplazados por falta de emisor y monolito integrados, histórico y QAW |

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

La integración anual opcional se compila con `-Pr7` **después** de que P2 publique/instale `edu.icesi.smartgrid.ami:analitica-comun:0.1.0-SNAPSHOT` con la API de `origin/feat/pipe` 3f6df11. Registrar el SHA real del artefacto: el nombre SNAPSHOT no identifica su contenido. El perfil añade los adaptadores en `src/r7/java` y los módulos Jackson para Java Time/Optional. Compilar contra el JAR antiguo de `main` fallará por ausencia de calculadores/contexto; no sustituirlos por fórmulas locales. Ver contrato de proveedor en [integración](integracion/README.md).

## Ejecutar procesos sin contenedores

Requiere PostgreSQL 16 y una base propia vacía. Variables mínimas `AMI_DB_PASSWORD`, `AMI_JDBC_URL` (por defecto `jdbc:postgresql://localhost:5432/ami`) y `AMI_DB_USER` (por defecto `ami`). Desde la raíz, ejecutar primero migración:

```powershell
java -jar src/arquitectura-distribuida/target/arquitectura-distribuida-0.1.0-SNAPSHOT.jar migrate
```

Luego ejecutar el mismo JAR en terminales separadas con `broker`, `worker` y `dashboard`. Se pueden iniciar varios workers en distintos procesos/nodos con acceso a la misma base. `AMI_WORKER_QUEUE=realtime` es el valor predeterminado; `annual` exige el proveedor R7. La ingesta necesita inventario en `p4_devices`: cargar desde la fuente acordada; [seed-demo.sql](../../infra/seed-demo.sql) es opcional y exclusivamente sintético.

Configuración adicional: `AMI_ICE_ENDPOINTS` (localhost:10010), `AMI_HTTP_HOST` (localhost), `AMI_DASHBOARD_PORT` (8080), `AMI_DASHBOARD_ORIGIN`, `AMI_QUEUE_CAPACITY` (100000), `AMI_LEASE_SECONDS` (120), `AMI_MAX_ATTEMPTS` (5) y `AMI_EVENT_CATALOG` (ruta opcional). Los valores de capacidad y límites son decisiones de desarrollo, no objetivos de la ciudad ni métricas QAW. El catálogo incluido replica los códigos candidatos de la demo P3; prioridad/categoría siguen pendientes de homologación. El broker no convierte residual R7 en fraude probado.

## Evidencia real y pendientes

2026-11-29: Maven `package` base finalizó `BUILD SUCCESS` con tests omitidos y generación Slice 3.7.11. Repetición offline también `BUILD SUCCESS`. JDK instalado `21.0.12`, Maven `3.9.16`. Se extrajeron las fuentes productivas R7 de `origin/feat/pipe` en `target/p2-check` ignorado, se compilaron con `javac --release 21` y se compiló el adaptador P4 contra esas clases. Esto verifica compatibilidad estática, **no** ejecución anual ni empaquetado Maven del perfil R7.

Compose `config --quiet` y parser de los tres scripts PowerShell: correctos. No se construyó imagen, no se levantaron servicios y no se ejecutaron pruebas unitarias, de integración, fallos ni carga. No hay cifras de throughput, latencia, speedup ni capacidad. [Protocolo experimental](../../tests/performance/README.md) indica los gates para retomar el trabajo con los cuatro integrantes.

Referencias técnicas: [ObjectAdapter Ice 3.7](https://doc.zeroc.com/api/ice/3.7/java/com/zeroc/Ice/ObjectAdapter.html), [bloqueos y SELECT PostgreSQL](https://www.postgresql.org/docs/16/sql-select.html). Las propuestas de P2 están en `docs/specs/persona-2/`; referencias documentales a PDF/DOCX no sustituyen archivos ausentes del checkout.
