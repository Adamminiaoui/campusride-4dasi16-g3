# Cree Backend/.env avec des secrets aleatoires. Ne remplace jamais un fichier existant.
$ErrorActionPreference = 'Stop'
$backend = Join-Path (Split-Path $PSScriptRoot -Parent) 'Backend'
$target = Join-Path $backend '.env'
if (Test-Path $target) { Write-Host "Backend/.env existe deja, rien n'est change."; exit 0 }
$random = [Security.Cryptography.RandomNumberGenerator]::Create()
$lines = Get-Content (Join-Path $backend '.env.example') -Encoding UTF8 | ForEach-Object {
    if ($_ -match '^(\w+)=changer-moi$') {
        $bytes = New-Object byte[] 24
        $random.GetBytes($bytes)
        $Matches[1] + '=' + [BitConverter]::ToString($bytes).Replace('-', '').ToLower()
    } else { $_ }
}
[IO.File]::WriteAllText($target, ($lines -join "`n") + "`n")
Write-Host 'Backend/.env cree.'
