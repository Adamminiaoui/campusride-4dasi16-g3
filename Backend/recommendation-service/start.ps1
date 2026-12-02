# Lance automatiquement Eureka (si besoin) puis le Recommendation Service.
# Usage : powershell -ExecutionPolicy Bypass -File .\start.ps1 [-Port 8087] [-NoDemo]
param(
    [int]$Port = 8087,
    [switch]$NoDemo
)
$ErrorActionPreference = 'Stop'
$serviceDir = $PSScriptRoot
$backendDir = Split-Path $serviceDir -Parent
$eurekaUrl = 'http://localhost:8761'

function Test-Eureka {
    try { Invoke-WebRequest -UseBasicParsing "$eurekaUrl/eureka/apps" -TimeoutSec 3 | Out-Null; return $true }
    catch { return $false }
}

# 1. Eureka sur le port 8761
if (Test-Eureka) {
    Write-Host "Eureka tourne deja sur $eurekaUrl"
} else {
    $jar = Join-Path $backendDir 'eureka-server\target\eureka-server-0.1.0-SNAPSHOT.jar'
    if (-not (Test-Path $jar)) {
        Write-Host 'Construction du jar Eureka...'
        Push-Location $backendDir
        try { mvn -q -pl eureka-server -am package -DskipTests; if ($LASTEXITCODE -ne 0) { throw 'Echec du build Eureka' } }
        finally { Pop-Location }
    }
    Write-Host 'Demarrage d''Eureka dans une nouvelle fenetre...'
    Start-Process java -ArgumentList '-jar', "`"$jar`"" -WorkingDirectory $backendDir
    $deadline = (Get-Date).AddSeconds(90)
    while (-not (Test-Eureka)) {
        if ((Get-Date) -gt $deadline) { throw 'Eureka n''a pas demarre en 90 secondes' }
        Start-Sleep -Seconds 2
    }
    Write-Host "Eureka pret sur $eurekaUrl"
}

# 2. Environnement Python
$python = Join-Path $serviceDir '.venv\Scripts\python.exe'
if (-not (Test-Path $python)) {
    Write-Host 'Creation de l''environnement virtuel...'
    python -m venv (Join-Path $serviceDir '.venv')
    & $python -m pip install -q -r (Join-Path $serviceDir 'requirements.txt')
    if ($LASTEXITCODE -ne 0) { throw 'Echec de l''installation des dependances' }
}

# 3. Recommendation Service
if ($NoDemo) {
    $env:DEMO_MODE = 'false'
    if (-not $env:JWT_SECRET) { throw 'Definir $env:JWT_SECRET (32 caracteres minimum) avant d''utiliser -NoDemo' }
} else {
    $env:DEMO_MODE = 'true'
}
$env:PORT = "$Port"
Write-Host "Recommendation Service : http://localhost:$Port/docs  (Ctrl+C pour arreter)"
Set-Location $serviceDir
& $python -m uvicorn app:app --port $Port
