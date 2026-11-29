param([switch]$WithR7, [string]$AnalyticsRef = '316db5c7224875f42b53aaebde6a4e2849048825', [switch]$PackageOnly)
$ErrorActionPreference = 'Stop'
$p4Root = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$p4Pom = Join-Path $p4Root 'src/arquitectura-distribuida/pom.xml'
if ($WithR7) {
    & (Join-Path $PSScriptRoot 'package-r7.ps1') -AnalyticsRef $AnalyticsRef
} else {
    & mvn -B -f $p4Pom '-Dmaven.test.skip=true' clean package
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo compilar; no se construye la imagen.' }
}
if ($PackageOnly) { return }
& docker info --format '{{.ServerVersion}}' | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Paquete listo, pero el motor Docker esta apagado. Iniciar Docker Desktop y repetir build.' }
& docker build -f (Join-Path $p4Root 'infra/Dockerfile.distributed') -t smartgrid-p4:local $p4Root
if ($LASTEXITCODE -ne 0) { throw 'Fallo al construir la imagen.' }
