# Tests Booking's GET /internal/bookings/{id} (Payment P-S2) from any PC on the team network.
# Nothing to install: Windows PowerShell 5.1 and curl.exe (included in Windows 10/11).
# Usage:
#   powershell -ExecutionPolicy Bypass -File Test-BookingForPayment.ps1 -Key 'THE_SHARED_KEY'
#   powershell -ExecutionPolicy Bypass -File Test-BookingForPayment.ps1 -Key 'THE_SHARED_KEY' -BookingId 17 -BookingHost 10.71.100.175
param(
    [Parameter(Mandatory = $true)][string]$Key,
    [string]$BookingHost = '10.71.100.175',
    [int[]]$Ports = @(8094, 8096),
    [long]$BookingId = 17
)

$tmp = Join-Path $env:TEMP ('booking-for-payment-' + [guid]::NewGuid() + '.txt')
$script:failures = 0

# curl.exe gives the real status code for 4xx answers (Invoke-RestMethod throws on them in PowerShell 5.1).
function Invoke-Get([string]$Url, [string]$InternalKey) {
    $curlArgs = @('-s', '-m', '10', '-o', $tmp, '-w', '%{http_code}')
    if ($InternalKey) { $curlArgs += @('-H', "X-Internal-Key: $InternalKey") }
    $code = & curl.exe @curlArgs $Url
    $body = if (Test-Path $tmp) { [IO.File]::ReadAllText($tmp) } else { '' }
    Remove-Item $tmp -ErrorAction SilentlyContinue
    [pscustomobject]@{ Status = [int]$code; Body = $body }
}

function Test-Case([string]$Name, [string]$Url, [string]$InternalKey, [int]$ExpectedStatus, [string[]]$ExpectedTexts) {
    $r = Invoke-Get $Url $InternalKey
    $ok = $r.Status -eq $ExpectedStatus
    foreach ($text in $ExpectedTexts) { if (-not $r.Body.Contains($text)) { $ok = $false } }
    if (-not $ok) { $script:failures++ }
    $label = if ($ok) { 'PASS' } else { 'FAIL' }
    $color = if ($ok) { 'Green' } else { 'Red' }
    $shown = if ($r.Status -eq 0) { 'no answer (network, firewall or VPN)' } else { "$($r.Status) $($r.Body)" }
    Write-Host ("[{0}] {1,-38} -> {2}" -f $label, $Name, $shown) -ForegroundColor $color
}

$fields = @('"id":', '"rideId":', '"driverId":', '"passengerId":', '"seats":', '"totalPrice":', '"status":', '"createdAt":')
$first = "http://${BookingHost}:$($Ports[0])/internal/bookings"

Write-Host "--- Booking at $BookingHost, booking $BookingId"
foreach ($port in $Ports) {
    Test-Case "1. booking $BookingId on port $port" "http://${BookingHost}:$port/internal/bookings/$BookingId" $Key 200 ($fields + "`"id`":$BookingId,")
}
Test-Case '2. unknown booking'      "$first/999999"     $Key 404 @('"status":404', '"error":', '"message":', '"timestamp":')
Test-Case '3. without the key'      "$first/$BookingId" $null 401 @('"status":401')
Test-Case '4. wrong key'            "$first/$BookingId" 'wrong-key' 401 @('"status":401')
Test-Case '5. invalid id'           "$first/0"          $Key 400 @('"status":400')

if ($script:failures -eq 0) { Write-Host 'All checks passed.' -ForegroundColor Green }
else { Write-Host "$($script:failures) check(s) failed." -ForegroundColor Red; exit 1 }
