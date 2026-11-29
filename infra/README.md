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

```powershell
Get-Content infra/seed-demo.sql | docker compose --project-directory infra -f infra/compose.yaml exec -T postgres psql -v ON_ERROR_STOP=1 -U ami -d ami
```

Puertos expuestos únicamente en localhost: Ice 10010, API 8080. PostgreSQL solo es accesible entre contenedores. Volumen `p4-data` persiste al detener y reiniciar. No hay credenciales reales en Git; el ejemplo exige sustituir la clave. `migrate` crea solo tablas/índices propios `p4_*`; futuras modificaciones de esquema necesitarán migraciones versionadas, no basta editar `CREATE TABLE IF NOT EXISTS`.

Para escalar: `./infra/scripts/start.ps1 -Workers 4`. Cada worker procesa un trabajo a la vez; colas separadas para tiempo real y anual. Mantener iguales límites de cola, lease y reintentos en todas las réplicas. El Compose base activa solo tiempo real: anual requiere perfil Maven `r7`, JAR y proveedor histórico descritos en el módulo. Para incorporarlos usar imagen derivada que copie el JAR proveedor a `/app/lib`, y un override Compose revisado por el equipo con `AMI_ANNUAL_ENGINE`, `AMI_HISTORICAL_SOURCE` en broker y workers anuales, `AMI_WORKER_QUEUE=annual` y los accesos al mismo histórico versionado. No levantar un worker anual vacío para simular integración.

Límites locales por proceso: 1 CPU/512 MiB; no son presupuesto experimental aprobado ni capacidad demostrada. Medir recursos totales de todos los procesos, incluyendo base y broker. El diseño local usa un PostgreSQL sin réplica; necesita decisiones P1 antes de afirmar tolerancia a caída de infraestructura. Broker y workers se recuperan por persistencia, reintentos y leases, pero esa propiedad sigue pendiente de validación de fallos.

No se construyeron ni iniciaron contenedores durante la implementación; se valida la configuración Compose de forma estática. El equipo decide el entorno y ejecuta los escenarios antes de reportar resultados.
