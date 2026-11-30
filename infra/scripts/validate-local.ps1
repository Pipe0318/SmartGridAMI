param([switch]$SkipPackage)
$ErrorActionPreference = 'Stop'
$p4Root = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$p4Module = Join-Path $p4Root 'src/arquitectura-distribuida'
if (-not $SkipPackage) { & (Join-Path $PSScriptRoot 'build.ps1') -WithR7 -PackageOnly }
$p4Names = @('POSTGRES_PASSWORD','RABBITMQ_DEFAULT_PASS','AMI_AMQP_URI','AMI_COORDINATOR_PROXY','AMI_DB_PASSWORD','AMI_DB_USER','AMI_JDBC_URL','AMI_LEASE_SECONDS','AMI_MAX_ATTEMPTS','AMI_QUEUE_CAPACITY','AMI_ANNUAL_ENGINE','AMI_HISTORICAL_SOURCE','AMI_HISTORICAL_ROOT','AMI_VALIDATION_MODE','AMI_EVENT_CATALOG')
$p4Original = @{}
foreach ($p4Name in $p4Names) { $p4Original[$p4Name] = [Environment]::GetEnvironmentVariable($p4Name, 'Process') }
$p4ContainerId = $null
$p4RabbitId = $null
$p4PreviousDirectory = Get-Location
try {
    Set-Location -LiteralPath $p4Root
    $p4Classes = Join-Path $p4Module 'target/validation-classes'
    New-Item -ItemType Directory -Force $p4Classes | Out-Null
    $p4Classpath = "$p4Module/target/classes;$p4Module/target/lib/*"
    $p4Sources = (Get-ChildItem (Join-Path $p4Module 'src/validation/java') -Recurse -Filter *.java).FullName
    & javac --release 21 -cp $p4Classpath -d $p4Classes @p4Sources
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo compilar la validacion local.' }
    $env:POSTGRES_PASSWORD = [guid]::NewGuid().ToString('N')
    $env:AMI_DB_PASSWORD = $env:POSTGRES_PASSWORD
    $env:AMI_DB_USER = 'ami'
    $p4ContainerId = (& docker run -d --rm --label smartgrid.p4.validation=true --env POSTGRES_PASSWORD --env POSTGRES_USER=ami --env POSTGRES_DB=ami -p '127.0.0.1::5432' postgres:16)
    if ($LASTEXITCODE -ne 0 -or $p4ContainerId -notmatch '^[0-9a-f]{64}$') { throw 'No se pudo crear PostgreSQL aislado.' }
    $p4Ready = $false
    for ($p4Attempt = 0; $p4Attempt -lt 60; $p4Attempt++) {
        & docker exec $p4ContainerId pg_isready -h 127.0.0.1 -U ami -d ami *> $null
        if ($LASTEXITCODE -eq 0) { $p4Ready = $true; break }
        Start-Sleep -Milliseconds 500
    }
    if (-not $p4Ready) { throw 'PostgreSQL no quedo listo.' }
    $p4Address = (& docker port $p4ContainerId '5432/tcp').Trim()
    if ($p4Address -notmatch '^127\.0\.0\.1:(\d+)$') { throw 'Puerto de validacion inesperado.' }
    $env:AMI_JDBC_URL = "jdbc:postgresql://127.0.0.1:$($Matches[1])/ami"
    $env:RABBITMQ_DEFAULT_PASS = [guid]::NewGuid().ToString('N')
    $p4RabbitId = (& docker run -d --rm --label smartgrid.p4.validation=true --env RABBITMQ_DEFAULT_PASS --env RABBITMQ_DEFAULT_USER=ami --env RABBITMQ_DEFAULT_VHOST=smartgrid --env 'RABBITMQ_SERVER_ADDITIONAL_ERL_ARGS=+S 2:2' -p '127.0.0.1::5672' rabbitmq:4-management)
    if ($LASTEXITCODE -ne 0 -or $p4RabbitId -notmatch '^[0-9a-f]{64}$') { throw 'No se pudo crear RabbitMQ aislado.' }
    $p4Ready = $false
    for ($p4Attempt = 0; $p4Attempt -lt 60; $p4Attempt++) {
        & docker exec $p4RabbitId rabbitmq-diagnostics -q check_running *> $null
        if ($LASTEXITCODE -eq 0) { $p4Ready = $true; break }
        Start-Sleep -Milliseconds 500
    }
    if (-not $p4Ready) { throw 'RabbitMQ no quedo listo.' }
    $p4Address = (& docker port $p4RabbitId '5672/tcp').Trim()
    if ($p4Address -notmatch '^127\.0\.0\.1:(\d+)$') { throw 'Puerto RabbitMQ inesperado.' }
    $env:AMI_AMQP_URI = "amqp://ami:$($env:RABBITMQ_DEFAULT_PASS)@127.0.0.1:$($Matches[1])/smartgrid"
    $env:AMI_COORDINATOR_PROXY = ''
    $env:AMI_LEASE_SECONDS = '3'
    $env:AMI_MAX_ATTEMPTS = '3'
    $env:AMI_QUEUE_CAPACITY = '100'
    $env:AMI_ANNUAL_ENGINE = 'edu.icesi.smartgrid.ami.distributed.r7.SharedR7Engine'
    $env:AMI_HISTORICAL_SOURCE = 'edu.icesi.smartgrid.ami.distributed.r7.MonthlyCsvHistoricalSource'
    $env:AMI_HISTORICAL_ROOT = Join-Path $p4Module 'target/validation-fixture'
    $env:AMI_VALIDATION_MODE = 'isolated-postgres'
    $env:AMI_EVENT_CATALOG = ''
    & java -cp "$p4Classes;$p4Classpath" edu.icesi.smartgrid.ami.distributed.LocalIntegrationCheck
    if ($LASTEXITCODE -ne 0) { throw 'Fallo la validacion; revisar target/worker-*.log.' }
    Write-Output 'Validacion finalizada; evidencia en target/validation-summary.json. No es benchmark.'
} finally {
    if ($p4RabbitId -and $p4RabbitId -match '^[0-9a-f]{64}$') { & docker stop $p4RabbitId | Out-Null }
    if ($p4ContainerId -and $p4ContainerId -match '^[0-9a-f]{64}$') {
        & docker stop $p4ContainerId | Out-Null
    }
    foreach ($p4Name in $p4Names) { [Environment]::SetEnvironmentVariable($p4Name, $p4Original[$p4Name], 'Process') }
    Set-Location -LiteralPath $p4PreviousDirectory.Path
}
