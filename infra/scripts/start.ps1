param([ValidateRange(1, 32)][int]$Workers = 2)
$ErrorActionPreference = 'Stop'
$p4Infra = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
if (-not (Test-Path -LiteralPath (Join-Path $p4Infra '.env'))) { throw 'Crear infra/.env desde .env.example antes de iniciar.' }
& docker compose --project-directory $p4Infra -f (Join-Path $p4Infra 'compose.yaml') up -d --no-build --scale "worker=$Workers"
if ($LASTEXITCODE -ne 0) { throw 'Fallo en despliegue; revisar docker compose logs.' }
