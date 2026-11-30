# Crea infra\.env con claves aleatorias (si no existe).
$ErrorActionPreference = "Stop"
$raiz = Split-Path -Parent $PSScriptRoot
$destino = Join-Path $raiz "infra\.env"
if (Test-Path $destino) {
    Write-Host "infra\.env ya existe, no se toca."
    return
}
function New-Clave {
    $bytes = New-Object byte[] 24
    $generador = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $generador.GetBytes($bytes)
    $generador.Dispose()
    return ([Convert]::ToBase64String($bytes) -replace "[+/=]", "x")
}
$lineas = Get-Content (Join-Path $raiz "infra\.env.example") | ForEach-Object {
    if ($_ -match "^([A-Z_0-9]+)=CAMBIAR$") { "$($Matches[1])=$(New-Clave)" } else { $_ }
}
[System.IO.File]::WriteAllLines($destino, [string[]]$lineas)
Write-Host "Creado infra\.env. La clave de los usuarios de demostracion es AMI_CLAVE_DEMO dentro de ese archivo."
