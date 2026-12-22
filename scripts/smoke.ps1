# End-to-end check against the running containers.
$ErrorActionPreference = 'Stop'
$api = 'http://127.0.0.1:8080'
function Post($path, $body, $headers = @{}) {
    Invoke-RestMethod -Method Post -Uri "$api$path" -ContentType 'application/json' -Headers $headers -Body ($body | ConvertTo-Json)
}
function Expect($name, $actual, $expected) {
    if ($actual -ne $expected) { throw "FAIL $name : expected $expected, got $actual" }
    Write-Host "PASS $name ($actual)"
}

$ready = $false
foreach ($i in 1..60) {
    try { Invoke-RestMethod "$api/actuator/health" | Out-Null; $ready = $true; break } catch { Start-Sleep 2 }
}
if (-not $ready) { throw 'API not ready. Run: docker compose logs payment-api' }

$n = Get-Random -Maximum 999999
$alice = "alice$n"; $shop = "shop$n"; $password = 'demo-password-1'
Post '/api/auth/register' @{ username = $alice; password = $password } | Out-Null
Post '/api/auth/register' @{ username = $shop; password = $password } | Out-Null
$token = (Post '/api/auth/login' @{ username = $alice; password = $password }).access_token
$auth = @{ Authorization = "Bearer $token" }

Expect 'funding' (Post '/api/wallet/demo-funds' @{ amount = 200000 } $auth).balance 200000

$h = $auth + @{ 'Idempotency-Key' = 'k1'; 'X-Device-Id' = 'laptop' }
$first = Post '/api/payments' @{ payee = $shop; amount = 500 } $h
Expect 'normal payment' $first.status 'COMPLETED'
Expect 'repeat returns same payment' (Post '/api/payments' @{ payee = $shop; amount = 500 } $h).id $first.id

$h = $auth + @{ 'Idempotency-Key' = 'k2'; 'X-Device-Id' = 'new-phone' }
Expect 'large payment from new device' (Post '/api/payments' @{ payee = $shop; amount = 90000 } $h).status 'BLOCKED'
Expect 'final balance' (Invoke-RestMethod "$api/api/wallet" -Headers $auth).balance 199500

try { Invoke-RestMethod "$api/api/wallet" | Out-Null; $code = 200 } catch { $code = [int]$_.Exception.Response.StatusCode }
Expect 'no token is rejected' $code 401
Write-Host 'All checks passed.'

