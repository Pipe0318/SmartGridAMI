param(
    [string]$AnalyticsRef = '5ecdd78bededacabb65b842d50b7ca977ceb326e'
)
$ErrorActionPreference = 'Stop'
$p4Root = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
# No cambia ramas ni archivos de los companeros. El SHA se resuelve antes de extraer.
$p4Sha = (& git -C $p4Root rev-parse --verify "$AnalyticsRef^{commit}")
if ($LASTEXITCODE -ne 0) { throw 'No existe la referencia de analitica; actualizar origin antes de compilar.' }
$p4Sha = $p4Sha.Trim()
if ($p4Sha -notmatch '^[0-9a-f]{40}$') { throw 'SHA de analitica invalido.' }
$p4Build = Join-Path $p4Root "infra/.cache/r7/$p4Sha"
$p4Source = Join-Path $p4Build 'source'
New-Item -ItemType Directory -Force $p4Source | Out-Null
$p4Archive = Join-Path $p4Build 'analytics.tar'
& git -C $p4Root archive --format=tar "--output=$p4Archive" $p4Sha src/analitica-comun/pom.xml src/analitica-comun/src/main
if ($LASTEXITCODE -ne 0) { throw 'No se pudo extraer el modulo R7 de la referencia.' }
& tar -xf $p4Archive -C $p4Source
if ($LASTEXITCODE -ne 0) { throw 'No se pudo abrir el archivo de fuentes R7.' }
$p4Module = '../../../../src/arquitectura-distribuida'
$p4Reactor = Join-Path $p4Build 'pom.xml'
@"
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <groupId>edu.icesi.smartgrid.ami.build</groupId><artifactId>p4-r7-reactor</artifactId><version>0.1.0</version><packaging>pom</packaging>
  <modules><module>source/src/analitica-comun</module><module>$p4Module</module></modules>
</project>
"@ | Set-Content -LiteralPath $p4Reactor -Encoding utf8
$p4Timestamp = (& git -C $p4Root show -s '--format=%cI' $p4Sha).Trim()
& mvn -B -f $p4Reactor '-Pr7' '-Dmaven.test.skip=true' "-Dproject.build.outputTimestamp=$p4Timestamp" clean package
if ($LASTEXITCODE -ne 0) { throw 'No se pudo empaquetar R7 y el backend en el mismo reactor.' }
$p4Jar = Join-Path $p4Root 'src/arquitectura-distribuida/target/lib/analitica-comun-0.1.0-SNAPSHOT.jar'
if (-not (Test-Path -LiteralPath $p4Jar)) { throw 'Falta el JAR comun en target/lib.' }
$p4CodeSha = (& git -C $p4Root rev-parse HEAD).Trim()
$p4Dirty = [bool](& git -C $p4Root status --porcelain -- src/arquitectura-distribuida infra/scripts)
@{ analyticsCommit = $p4Sha; analyticsJarSha256 = (Get-FileHash -LiteralPath $p4Jar -Algorithm SHA256).Hash.ToLowerInvariant(); backendCommit = $p4CodeSha; backendDirty = $p4Dirty; outputTimestamp = $p4Timestamp; testsExecuted = $false } |
    ConvertTo-Json | Set-Content -LiteralPath (Join-Path $p4Root 'src/arquitectura-distribuida/target/r7-provenance.json') -Encoding utf8
Write-Output "Empaquetado R7 completo desde $p4Sha; no se ejecutaron tests ni se instalo un SNAPSHOT global."
