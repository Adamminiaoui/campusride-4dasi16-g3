# Makes a TEST JWT signed with the team secret, for calling /api/bookings from Postman or PowerShell
# before a real token from User's /api/auth/login is at hand. Dev use only.
# The secret is read from Backend/booking-service/application-local.properties (booking.jwt.secret), never printed.
# Usage (from the repository root):
#   powershell -ExecutionPolicy Bypass -File Backend\booking-service\scripts\New-TestToken.ps1 -UserId 1
#   powershell -ExecutionPolicy Bypass -File Backend\booking-service\scripts\New-TestToken.ps1 -UserId 4 -Roles DRIVER
param(
    [Parameter(Mandatory = $true)][long]$UserId,
    [string[]]$Roles = @('PASSENGER'),
    [int]$Minutes = 180,
    [string]$PropertiesFile = ''
)

$ErrorActionPreference = 'Stop'
# PowerShell 5.1 does not fill $PSScriptRoot inside param() defaults.
if (-not $PropertiesFile) { $PropertiesFile = Join-Path (Split-Path -Parent $MyInvocation.MyCommand.Path) '..\application-local.properties' }
$line = Get-Content $PropertiesFile | Where-Object { $_ -match '^\s*booking\.jwt\.secret\s*=' } | Select-Object -First 1
if (-not $line) { throw "booking.jwt.secret not found in $PropertiesFile" }
$secret = ($line -split '=', 2)[1].Trim()

function ConvertTo-Base64Url([byte[]]$Bytes) {
    [Convert]::ToBase64String($Bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_')
}

$now = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$rolesJson = ($Roles | ForEach-Object { '"' + $_ + '"' }) -join ','
$header = '{"alg":"HS256","typ":"JWT"}'
$payload = '{"sub":"' + $UserId + '","userId":' + $UserId + ',"roles":[' + $rolesJson + '],"iat":' + $now + ',"exp":' + ($now + $Minutes * 60) + '}'

$utf8 = [Text.Encoding]::UTF8
$unsigned = (ConvertTo-Base64Url $utf8.GetBytes($header)) + '.' + (ConvertTo-Base64Url $utf8.GetBytes($payload))
$hmac = New-Object System.Security.Cryptography.HMACSHA256 -ArgumentList (, $utf8.GetBytes($secret))
$signature = ConvertTo-Base64Url $hmac.ComputeHash($utf8.GetBytes($unsigned))
$unsigned + '.' + $signature
