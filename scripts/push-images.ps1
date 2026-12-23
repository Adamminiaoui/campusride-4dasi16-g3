# Construit puis publie les images sur Docker Hub (1.0.0 et latest). Faire "docker login" avant.
# Usage : .\scripts\push-images.ps1 -User <utilisateur-dockerhub> [-Tag 1.0.0]
param([Parameter(Mandatory)][string]$User, [string]$Tag = '1.0.0')
$env:DOCKERHUB_USER = $User; $env:TAG = $Tag; $env:COMPOSE_PROFILES = 'full'
Push-Location (Join-Path (Split-Path $PSScriptRoot -Parent) 'Backend')
try {
    docker compose build
    if ($LASTEXITCODE -ne 0) { throw 'Construction en echec' }
    foreach ($s in 'eureka-server', 'gateway-service', 'user-service', 'vehicle-driver-service', 'ride-service',
                   'booking-service', 'payment-service', 'review-service', 'recommendation-service', 'frontend') {
        docker tag "$User/campusride-${s}:$Tag" "$User/campusride-${s}:latest"
        foreach ($t in $Tag, 'latest') {
            docker push "$User/campusride-${s}:$t"
            if ($LASTEXITCODE -ne 0) { throw "Publication en echec : $s" }
        }
    }
} finally { Pop-Location }
