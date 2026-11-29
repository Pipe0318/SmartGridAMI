# Despliegue local Persona 4

Requisitos: Java 21, Maven, `slice2java` 3.7.11, Docker con Compose. Desde la raíz:

```powershell
Copy-Item infra/.env.example infra/.env
# Elegir AMI_DB_PASSWORD en infra/.env; no versionarlo.
./infra/scripts/build.ps1
./infra/scripts/start.ps1 -Workers 2
docker compose --project-directory infra -f infra/compose.yaml ps
docker compose --project-directory infra -f infra/compose.yaml logs --tail 100
./infra/scripts/stop.ps1
```

`build` compila con tests omitidos y construye la imagen; no inicia servicios. `start` exige imagen ya construida, inicia PostgreSQL, ejecuta migración idempotente y luego broker, workers y API. Sin inventario aprobado la ingesta rechaza dispositivos; cargarlo explícitamente. Para una demostración sintética opcional (no ejecutada automáticamente):

Para solo empaquetar, sin requerir Docker: `./infra/scripts/build.ps1 -PackageOnly`. Para incluir R7: `./infra/scripts/build.ps1 -WithR7 -PackageOnly`. Esta última extrae las fuentes publicadas de P2 desde el commit fijo `5ecdd78bededacabb65b842d50b7ca977ceb326e` de develop hacia `.cache`, compila ambos módulos en un reactor y registra commit/huella en `target/r7-provenance.json`. No instala un SNAPSHOT global ni modifica fuentes ajenas. `-AnalyticsRef` selecciona otra referencia explícita. Timestamp del JAR común fijado al commit fuente para poder reproducir el mismo artefacto.

```powershell
Get-Content infra/seed-demo.sql | docker compose --project-directory infra -f infra/compose.yaml exec -T postgres psql -v ON_ERROR_STOP=1 -U ami -d ami
```

Puertos expuestos únicamente en localhost: Ice 10010, API 8080. PostgreSQL solo es accesible entre contenedores. Volumen `p4-data` persiste al detener y reiniciar. No hay credenciales reales en Git; el ejemplo exige sustituir la clave. `migrate` crea solo tablas/índices propios `p4_*`; futuras modificaciones de esquema necesitarán migraciones versionadas, no basta editar `CREATE TABLE IF NOT EXISTS`.

Para escalar: `./infra/scripts/start.ps1 -Workers 4`. Cada worker procesa un trabajo a la vez; colas separadas para tiempo real y anual. Mantener iguales límites de cola, lease y reintentos en todas las réplicas. El Compose base activa solo tiempo real. El override `compose.r7.yaml` incorpora workers anuales y monta el JAR proveedor y el histórico en solo lectura: exige paquete `-WithR7`, `AMI_HISTORICAL_SOURCE`, `AMI_PROVIDER_JAR` y `AMI_HISTORICAL_DIR` con entregas reales del equipo. Ejecutar con ambos `-f` y `--scale annual-worker=N` tras completar esas variables; el proveedor puede leer `AMI_HISTORICAL_ROOT=/historical`. No levantar un worker vacío para simular integración. Las solicitudes anuales exigen zona y SHA-256 del JAR real, tomado de `r7-provenance.json`.

Límites locales por proceso: 1 CPU/512 MiB; no son presupuesto experimental aprobado ni capacidad demostrada. Medir recursos totales de todos los procesos, incluyendo base y broker. El diseño local usa un PostgreSQL sin réplica; necesita decisiones P1 antes de afirmar tolerancia a caída de infraestructura. Broker y workers se recuperan por persistencia, reintentos y leases, pero esa propiedad sigue pendiente de validación de fallos.

Primera entrega: validación Compose estática, sin construir imágenes. Continuación 2026-11-29: se inició Docker Desktop mediante su CLI, se empaquetó el perfil R7 y `docker build -f infra/Dockerfile.distributed -t smartgrid-p4:local .` terminó correctamente. La imagen existe localmente y usa UID 10001; la configuración base + override anual y los cuatro scripts PowerShell pasan validación estática. No se levantaron servicios del Compose, no se ejecutaron cargas comparativas y no se publicaron imágenes a un registry. Docker Desktop queda iniciado; no hay servicios de la aplicación iniciados por esta tarea. El equipo decide el entorno y ejecuta escenarios antes de reportar resultados.
