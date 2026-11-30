# Compila los cinco modulos y corre las pruebas.  -SinPruebas para ir mas rapido.
param([switch]$SinPruebas)
$ErrorActionPreference = "Stop"
$raiz = Split-Path -Parent $PSScriptRoot

function Get-VersionJdk([string]$carpeta) {
    if (-not $carpeta) { return 0 }
    $archivo = Join-Path $carpeta "release"
    $compilador = Join-Path $carpeta "bin\javac.exe"
    if (-not (Test-Path $archivo) -or -not (Test-Path $compilador)) { return 0 }
    $linea = Get-Content $archivo | Where-Object { $_ -match '^JAVA_VERSION="(\d+)' } | Select-Object -First 1
    if ($linea -match '"(\d+)') { return [int]$Matches[1] }
    return 0
}

# si JAVA_HOME es mas viejo que 21 se busca otro JDK instalado (solo para esta ejecucion)
$javaOriginal = $env:JAVA_HOME
if ((Get-VersionJdk $env:JAVA_HOME) -lt 21) {
    $candidatos = foreach ($base in "C:\Program Files\Java", "C:\Program Files\Eclipse Adoptium", "C:\Program Files\Microsoft") {
        if (Test-Path $base) { Get-ChildItem $base -Directory | ForEach-Object { $_.FullName } }
    }
    $elegido = $candidatos | Where-Object { (Get-VersionJdk $_) -ge 21 } |
        Sort-Object { Get-VersionJdk $_ } | Select-Object -First 1
    if (-not $elegido) { throw "No encontre un JDK 21 o superior. Instala uno o apunta JAVA_HOME a el." }
    Write-Host "Usando el JDK de $elegido"
    $env:JAVA_HOME = $elegido
}

foreach ($herramienta in "mvn", "slice2java") {
    if (-not (Get-Command $herramienta -ErrorAction SilentlyContinue)) {
        throw "Falta '$herramienta' en el PATH (se necesita Maven y ZeroC Ice 3.7.11)."
    }
}
try {
    $argumentos = @("-B", "-q", "-f", (Join-Path $raiz "pom.xml"), "clean", "package")
    if ($SinPruebas) { $argumentos += "-DskipTests" }
    & mvn @argumentos
    if ($LASTEXITCODE -ne 0) { throw "La compilacion fallo, revisa los mensajes de Maven." }
    Write-Host "Listo: los jar quedaron en src\*\target"
}
finally {
    $env:JAVA_HOME = $javaOriginal
}
