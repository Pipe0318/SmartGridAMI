$ErrorActionPreference = 'Stop'
$p4Infra = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
& docker compose --project-directory $p4Infra -f (Join-Path $p4Infra 'compose.yaml') down
if ($LASTEXITCODE -ne 0) { throw 'Fallo al detener los servicios.' }
# Se conserva el volumen con mensajes y resultados. No usar down -v durante recuperacion.
