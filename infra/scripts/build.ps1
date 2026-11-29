param([switch]$WithR7)
$ErrorActionPreference = 'Stop'
$p4Root = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$p4Pom = Join-Path $p4Root 'src/arquitectura-distribuida/pom.xml'
$p4Arguments = @('-B', '-f', $p4Pom, '-Dmaven.test.skip=true', 'clean', 'package')
if ($WithR7) { $p4Arguments += '-Pr7' }
& mvn @p4Arguments
if ($LASTEXITCODE -ne 0) { throw 'No se pudo compilar; no se construye la imagen.' }
& docker build -f (Join-Path $p4Root 'infra/Dockerfile.distributed') -t smartgrid-p4:local $p4Root
if ($LASTEXITCODE -ne 0) { throw 'Fallo al construir la imagen.' }
