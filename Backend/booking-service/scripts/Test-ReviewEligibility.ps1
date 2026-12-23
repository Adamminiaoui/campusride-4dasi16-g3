# Tests GET /internal/bookings/eligibility (Booking <-> Review, W-S1) against the running instances.
# Creates two bookings on ride 2 through the Gateway, runs the checks, then deletes them.
# Usage (from the repository root):
#   $env:INTERNAL_API_KEY = '<the shared key>'   (or pass -Key)
#   powershell -ExecutionPolicy Bypass -File Backend\booking-service\scripts\Test-ReviewEligibility.ps1
# The internal key is never written in this file: it comes from -Key or from INTERNAL_API_KEY.
param(
    [string]$Key = $env:INTERNAL_API_KEY,
    [string]$Gateway = 'http://localhost:8089',
    [int[]]$Ports = @(8094, 8096)
)

$ErrorActionPreference = 'Stop'
if ([string]::IsNullOrWhiteSpace($Key)) { throw 'Internal key missing: set INTERNAL_API_KEY or pass -Key.' }
$tmp = Join-Path $env:TEMP ('eligibility-' + [guid]::NewGuid())
New-Item -ItemType Directory -Path $tmp | Out-Null
$script:failures = 0

# curl.exe gives the real status code for 401/404 (Invoke-RestMethod throws on them in PowerShell 5.1).
function Invoke-Http([string]$Method, [string]$Url, [string]$Json, [string]$InternalKey) {
    $out = Join-Path $tmp 'body.txt'
    $curlArgs = @('-s', '-m', '10', '-o', $out, '-w', '%{http_code}', '-X', $Method)
    if ($InternalKey) { $curlArgs += @('-H', "X-Internal-Key: $InternalKey") }
    if ($Json) {
        $in = Join-Path $tmp 'request.json'
        [IO.File]::WriteAllText($in, $Json)
        $curlArgs += @('-H', 'Content-Type: application/json', '--data-binary', "@$in")
    }
    $code = & curl.exe @curlArgs $Url
    $body = if (Test-Path $out) { [IO.File]::ReadAllText($out) } else { '' }
    Remove-Item $out -ErrorAction SilentlyContinue
    [pscustomobject]@{ Status = [int]$code; Body = $body }
}

function Test-Case([string]$Name, [string]$Url, [string]$InternalKey, [int]$ExpectedStatus, [string]$ExpectedText) {
    $r = Invoke-Http 'GET' $Url $null $InternalKey
    $ok = ($r.Status -eq $ExpectedStatus) -and (-not $ExpectedText -or $r.Body.Contains($ExpectedText))
    if (-not $ok) { $script:failures++ }
    $label = if ($ok) { 'PASS' } else { 'FAIL' }
    $color = if ($ok) { 'Green' } else { 'Red' }
    Write-Host ("[{0}] {1,-44} -> {2} {3}" -f $label, $Name, $r.Status, $r.Body) -ForegroundColor $color
}

$created = @()
try {
    Write-Host '--- Test data: ride 2, driver 4, passenger 1 COMPLETED, passenger 3 CONFIRMED'
    foreach ($b in @(@{ p = 1; s = 'COMPLETED' }, @{ p = 3; s = 'CONFIRMED' })) {
        $json = '{"rideId":2,"driverId":4,"passengerId":' + $b.p + ',"seats":1,"totalPrice":5.00,"status":"' + $b.s + '","changedBy":' + $b.p + '}'
        $r = Invoke-Http 'POST' "$Gateway/dev/bookings" $json $null
        if ($r.Status -ne 201) { throw "Creation failed through the Gateway ($($r.Status)): $($r.Body)" }
        $created += ($r.Body | ConvertFrom-Json).id
    }
    Write-Host "Created bookings: $($created -join ', ')"

    $base = "http://localhost:$($Ports[0])/internal/bookings/eligibility"
    Write-Host "--- Checks on port $($Ports[0])"
    Test-Case '1. no key'                    "${base}?rideId=2&authorId=1&targetId=4" $null 401 '"status":401'
    Test-Case '2. wrong key'                 "${base}?rideId=2&authorId=1&targetId=4" 'wrong-key' 401 '"status":401'
    Test-Case '3. passenger 1 -> driver 4'   "${base}?rideId=2&authorId=1&targetId=4" $Key 200 '"eligible":true'
    Test-Case '4. driver 4 -> passenger 1'   "${base}?rideId=2&authorId=4&targetId=1" $Key 200 '"authorRole":"DRIVER"'
    Test-Case '5. passenger 3 not finished'  "${base}?rideId=2&authorId=3&targetId=4" $Key 200 'BOOKING_NOT_COMPLETED'
    Test-Case '6. passenger -> passenger'    "${base}?rideId=2&authorId=1&targetId=3" $Key 200 'PASSENGER_TO_PASSENGER'
    Test-Case '7. same user'                 "${base}?rideId=2&authorId=1&targetId=1" $Key 200 'SAME_USER'
    Test-Case '8. outsider 9'                "${base}?rideId=2&authorId=9&targetId=4" $Key 200 'NOT_PARTICIPANT'
    Test-Case '9. missing targetId'          "${base}?rideId=2&authorId=1" $Key 400 'targetId'
    foreach ($port in $Ports | Select-Object -Skip 1) {
        Test-Case "10. same as 3 on port $port" "http://localhost:$port/internal/bookings/eligibility?rideId=2&authorId=1&targetId=4" $Key 200 '"eligible":true'
    }
    Test-Case '11. through Gateway (hidden)' "$Gateway/internal/bookings/eligibility?rideId=2&authorId=1&targetId=4" $Key 404 $null
}
finally {
    foreach ($id in $created) {
        $r = Invoke-Http 'DELETE' "$Gateway/dev/bookings/$id" $null $null
        Write-Host "Cleanup booking ${id}: $($r.Status)"
    }
    Remove-Item $tmp -Recurse -ErrorAction SilentlyContinue
}

if ($script:failures -eq 0) { Write-Host 'All checks passed.' -ForegroundColor Green }
else { Write-Host "$($script:failures) check(s) failed." -ForegroundColor Red; exit 1 }
