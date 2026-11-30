# Trae del servidor del curso SOLO los CSV pequenos y una muestra del principio de la telemetria.
# El archivo completo (47 GB) nunca se baja.
param(
    [string]$Servidor = "swarch@10.147.20.65",
    [string]$Llave = "$env:USERPROFILE\.ssh\ami_swarch",
    [string]$Carpeta = "ingesoft_iv_proyecto_final_datos/dataset_anual_completo",
    [int]$MuestraMB = 64
)
$ErrorActionPreference = "Stop"
if ($MuestraMB -lt 1 -or $MuestraMB -gt 400) { throw "La muestra debe estar entre 1 y 400 MB." }
$destino = Join-Path (Split-Path -Parent $PSScriptRoot) "datos"
New-Item -ItemType Directory -Force $destino | Out-Null
$opciones = @("-o", "ConnectTimeout=10")
# con llave no pregunta nada; sin llave, ssh pide la clave en la consola (una vez por archivo)
if (Test-Path $Llave) { $opciones += @("-o", "BatchMode=yes", "-i", $Llave) }
foreach ($archivo in "circuitos", "transformadores", "medidores", "eventos_cuadrillas", "balance_mensual_referencia") {
    & scp @opciones "${Servidor}:$Carpeta/$archivo.csv" (Join-Path $destino "$archivo.csv")
    if ($LASTEXITCODE -ne 0) { throw "No se pudo copiar $archivo.csv" }
}
# la redireccion la hace cmd para que los bytes lleguen tal cual (PowerShell 5.1 los convertiria a texto)
$muestra = Join-Path $destino "telemetria_ami_piloto.csv"
$bytes = [long]$MuestraMB * 1048576
$ssh = "ssh " + (($opciones | ForEach-Object { '"' + $_ + '"' }) -join " ")
& cmd /c "$ssh $Servidor `"head -c $bytes $Carpeta/telemetria_ami_piloto.csv | sed '`$d'`" > `"$muestra`""
if ($LASTEXITCODE -ne 0) { throw "No se pudo traer la muestra" }
Write-Host "Datos en $destino (muestra de $MuestraMB MB de telemetria)."
