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

Para solo empaquetar, sin requerir Docker: `./infra/scripts/build.ps1 -PackageOnly`. Para incluir R7: `./infra/scripts/build.ps1 -WithR7 -PackageOnly`. Esta última extrae R7 y el lector CSV P2 desde el commit fijo `316db5c7224875f42b53aaebde6a4e2849048825` hacia `.cache`, compila ambos módulos en reactor y registra commit/huella en `target/r7-provenance.json`. No instala un SNAPSHOT global ni modifica fuentes ajenas. `-AnalyticsRef` selecciona otra revisión con API compatible y lector `analitica.dataset`. Timestamp del JAR común fijado al commit fuente.

```powershell
Get-Content infra/seed-demo.sql | docker compose --project-directory infra -f infra/compose.yaml exec -T postgres psql -v ON_ERROR_STOP=1 -U ami -d ami
```

Puertos expuestos únicamente en localhost: Ice 10010, API 8080. PostgreSQL solo es accesible entre contenedores. Volumen `p4-data` persiste al detener y reiniciar. No hay credenciales reales en Git; el ejemplo exige sustituir la clave. `migrate` crea solo tablas/índices propios `p4_*`; futuras modificaciones de esquema necesitarán migraciones versionadas, no basta editar `CREATE TABLE IF NOT EXISTS`.

Para escalar: `./infra/scripts/start.ps1 -Workers 4`. Cada worker procesa un trabajo; colas separadas para tiempo real y anual. Mantener iguales límites de cola, lease y reintentos en réplicas. El Compose base activa solo tiempo real. `compose.r7.yaml` añade workers anuales y la fuente incluida `MonthlyCsvHistoricalSource`: exige paquete `-WithR7` y `AMI_HISTORICAL_DIR` con el intercambio preparado, montado solo lectura en `/historical`. Ejecutar con ambos `-f` y `--scale annual-worker=N`. Otra clase puede seleccionarse con `AMI_HISTORICAL_SOURCE`; para JAR externo, añadir `compose.r7-provider.yaml` con `AMI_PROVIDER_JAR`. Las solicitudes exigen zona, SHA-256 del JAR y, para esta fuente, `historicalManifestSha256`. Ver contrato en el módulo.

Límites locales por proceso: 1 CPU/512 MiB; no son presupuesto experimental aprobado ni capacidad demostrada. Medir recursos totales de todos los procesos, incluyendo base y broker. El diseño local usa un PostgreSQL sin réplica; necesita decisiones P1 antes de afirmar tolerancia a caída de infraestructura. Broker y workers se recuperan por persistencia, reintentos y leases, pero esa propiedad sigue pendiente de validación de fallos.

Validación 2026-11-29: imagen construida y Compose completo probado en un proyecto aleatorio local, con PostgreSQL, migración, broker, API, dos workers realtime y dos anuales, fuente mensual sintética montada solo lectura y puertos aleatorios de loopback. Telemetría y dos circuitos/año completaron su procesamiento. `validate-local.ps1` valida además 41 condiciones de funcionamiento/recuperación mediante PostgreSQL e Ice reales. No es benchmark ni ejecución del año docente; no se publicó imagen.

Reproducir: `./infra/scripts/validate-local.ps1` o `./infra/scripts/validate-deployment.ps1`. La segunda incluye la primera, construye imagen, levanta un proyecto nuevo, comprueba exportación R7 y lo retira junto a su volumen temporal. `-SkipPackage` reutiliza el paquete ya compilado. No se conecta al servidor docente ni usa volúmenes de otros proyectos. `compose.validation.yaml` exige soporte de `!override` (verificado con Compose 5.1.1). Evidencia ignorada en `target/validation-summary.json`, `target/deployment-summary.json`, `target/deployment.log` y subdirectorios `target/export-check-*`. No registrar tiempos de estos checks como métricas QAW.
