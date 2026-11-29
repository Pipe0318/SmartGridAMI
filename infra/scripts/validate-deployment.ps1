param([switch]$SkipPackage)
$ErrorActionPreference = 'Stop'
$p4Root = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$p4PreviousDirectory = Get-Location
try {
    Set-Location -LiteralPath $p4Root
    & (Join-Path $PSScriptRoot 'validate-local.ps1') -SkipPackage:$SkipPackage
    $p4Names = @('AMI_DB_PASSWORD','AMI_MQ_PASSWORD','AMI_HISTORICAL_DIR','AMI_HISTORICAL_SOURCE','AMI_VALIDATION_MODE')
    $p4Original = @{}
    foreach ($p4Name in $p4Names) { $p4Original[$p4Name] = [Environment]::GetEnvironmentVariable($p4Name, 'Process') }
    # New random project: down --volumes below can only remove this invocation's resources.
    $p4Project = 'p4-verify-' + [guid]::NewGuid().ToString('N').Substring(0,12)
    $p4Compose = @('compose','--project-name',$p4Project,'--project-directory',(Join-Path $p4Root 'infra'),'-f','infra/compose.yaml','-f','infra/compose.r7.yaml','-f','infra/compose.validation.yaml')
    $p4Module = Join-Path $p4Root 'src/arquitectura-distribuida'
    try {
        $env:AMI_DB_PASSWORD = [guid]::NewGuid().ToString('N')
        $env:AMI_MQ_PASSWORD = [guid]::NewGuid().ToString('N')
        $env:AMI_HISTORICAL_DIR = Join-Path $p4Module 'target/validation-fixture'
        $env:AMI_HISTORICAL_SOURCE = 'edu.icesi.smartgrid.ami.distributed.r7.MonthlyCsvHistoricalSource'
        $env:AMI_VALIDATION_MODE = 'isolated-postgres'
        & docker build -f infra/Dockerfile.distributed -t smartgrid-p4:local .
        if ($LASTEXITCODE -ne 0) { throw 'No se pudo construir la imagen.' }
        & docker @p4Compose up -d --no-build --scale worker=2 --scale annual-worker=2
        if ($LASTEXITCODE -ne 0) { throw 'No se pudo iniciar el proyecto de validacion.' }
        Get-Content infra/seed-demo.sql | & docker @p4Compose exec -T postgres psql -v ON_ERROR_STOP=1 -U ami -d ami
        if ($LASTEXITCODE -ne 0) { throw 'No se pudo cargar inventario sintetico.' }
        $p4BrokerAddress = (& docker @p4Compose port broker 10010).Trim()
        $p4ApiAddress = (& docker @p4Compose port dashboard-api 8080).Trim()
        if ($p4BrokerAddress -notmatch '^127\.0\.0\.1:(\d+)$') { throw 'Puerto Ice inesperado' }; $p4BrokerPort = $Matches[1]
        if ($p4ApiAddress -notmatch '^127\.0\.0\.1:(\d+)$') { throw 'Puerto API inesperado' }; $p4ApiPort = $Matches[1]
        $p4Ready = $false
        for ($p4Attempt = 0; $p4Attempt -lt 60; $p4Attempt++) {
            try { $p4Health = Invoke-RestMethod "http://127.0.0.1:$p4ApiPort/api/v1/health" -TimeoutSec 2; if ($p4Health.status -eq 'READY') { $p4Ready = $true; break } } catch { }
            Start-Sleep -Milliseconds 500
        }
        if (-not $p4Ready) { throw 'La API no quedo lista.' }
        & java -cp "$p4Module/target/validation-classes;$p4Module/target/classes;$p4Module/target/lib/*" edu.icesi.smartgrid.ami.distributed.DeployedCheck $p4BrokerPort $p4ApiPort (Join-Path $env:AMI_HISTORICAL_DIR 'request.json')
        if ($LASTEXITCODE -ne 0) { throw 'Fallo la comprobacion del despliegue.' }
        $p4Evidence = Join-Path $p4Module ('target/export-check-' + [guid]::NewGuid().ToString('N'))
        New-Item -ItemType Directory -Force $p4Evidence | Out-Null
        $p4Export = Join-Path $p4Evidence 'distributed-r7.jsonl'
        & node tests/performance/export-distributed-r7.mjs "http://127.0.0.1:$p4ApiPort" fixture-annual $p4Export
        if ($LASTEXITCODE -ne 0) { throw 'No se pudo exportar el run anual completo.' }
        $p4Comparison = & node tests/performance/compare-r7.mjs (Join-Path $env:AMI_HISTORICAL_DIR 'oracle.jsonl') $p4Export
        $p4Comparison | Set-Content -LiteralPath (Join-Path $p4Evidence 'comparison.json')
        if ($LASTEXITCODE -ne 0) { throw 'Las 48 filas R7 no coinciden con el oraculo sintetico independiente.' }
        Write-Output 'Las 48 filas exportadas coinciden con el oraculo sintetico. No es comparacion con monolito.'
    } finally {
        & docker @p4Compose logs --no-color --tail 80 | Set-Content -LiteralPath (Join-Path $p4Module 'target/deployment.log')
        & docker @p4Compose down --volumes --remove-orphans
        foreach ($p4Name in $p4Names) { [Environment]::SetEnvironmentVariable($p4Name, $p4Original[$p4Name], 'Process') }
    }
} finally { Set-Location -LiteralPath $p4PreviousDirectory.Path }
