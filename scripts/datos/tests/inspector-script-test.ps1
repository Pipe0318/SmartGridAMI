$ErrorActionPreference = "Stop"
$scriptPath = Join-Path (Split-Path -Parent $PSScriptRoot) "inspeccionar-remoto.ps1"
$tokens = $null
$parseErrors = $null
[System.Management.Automation.Language.Parser]::ParseFile($scriptPath, [ref]$tokens, [ref]$parseErrors) | Out-Null
if ($parseErrors.Count -gt 0) {
    throw "PowerShell parse failure: $($parseErrors[0].Message)"
}

$source = Get-Content -Raw -Encoding UTF8 -LiteralPath $scriptPath
foreach ($required in @("BatchMode=yes", "StrictHostKeyChecking=yes", "python3 -c", "balance_mensual_referencia.csv", "telemetria_ami_piloto.csv")) {
    if (-not $source.Contains($required)) {
        throw "Inspector is missing required read-only behavior marker: $required"
    }
}
foreach ($forbidden in @("StrictHostKeyChecking=no", "sshpass", "scp ", "rsync ", "rm -")) {
    if ($source.Contains($forbidden)) {
        throw "Inspector contains forbidden or mutating behavior marker: $forbidden"
    }
}

Write-Output "PASS: PowerShell syntax and read-only SSH guardrails"
