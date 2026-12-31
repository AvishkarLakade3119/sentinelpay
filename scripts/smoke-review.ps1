# Holds a payment by stopping the fraud service, then approves it as the analyst.
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
$api = 'http://127.0.0.1:8080'
function Post($path, $body, $headers = @{}) {
    Invoke-RestMethod -Method Post -Uri "$api$path" -ContentType 'application/json' -Headers $headers -Body ($body | ConvertTo-Json)
}
function Expect($name, $actual, $expected) {
    if ($actual -ne $expected) { throw "FAIL $name : expected $expected, got $actual" }
    Write-Host "PASS $name ($actual)"
}
function Login($u, $p) { @{ Authorization = "Bearer $((Post '/api/auth/login' @{ username = $u; password = $p }).access_token)" } }
function Status($path, $headers) {
    try { Invoke-RestMethod "$api$path" -Headers $headers | Out-Null; 200 } catch { [int]$_.Exception.Response.StatusCode }
}
$n = Get-Random -Maximum 999999
$pw = 'demo-password-1'
foreach ($u in "buyer$n", "seller$n") { Post '/api/auth/register' @{ username = $u; password = $pw } | Out-Null }
$buyer = Login "buyer$n" $pw
$analyst = Login 'fraud-analyst' ((Select-String -Path .env -Pattern '^ANALYST_PASSWORD=(.+)$').Matches[0].Groups[1].Value)
Post '/api/wallet/demo-funds' @{ amount = 1000 } $buyer | Out-Null

docker compose stop fraud
try {
    $held = Post '/api/payments' @{ payee = "seller$n"; amount = 100 } ($buyer + @{ 'Idempotency-Key' = 'r1' })
} finally { docker compose start fraud; docker compose exec -T fraud python -c "import socket,time; any(socket.socket().connect_ex(('127.0.0.1',8000))==0 or time.sleep(1) for _ in range(60))"; Start-Sleep 15 }

Expect 'held when fraud service is down' $held.status 'PENDING_REVIEW'
Expect 'customer cannot open the queue' (Status '/api/review/payments' $buyer) 403
$decision = @{ approve = $true; reason = 'Checked in smoke test' }
Expect 'analyst approval' (Post "/api/review/payments/$($held.id)" $decision $analyst).status 'COMPLETED'
try { Post "/api/review/payments/$($held.id)" $decision $analyst | Out-Null; $code = 200 } catch { $code = [int]$_.Exception.Response.StatusCode }
Expect 'second decision rejected' $code 409
Expect 'balance charged once' (Invoke-RestMethod "$api/api/wallet" -Headers $buyer).balance 900
$events = Invoke-RestMethod "$api/api/review/audit" -Headers $analyst
Expect 'audit record' @($events | Where-Object { $_.paymentId -eq $held.id }).Count 1
$why = Invoke-RestMethod "$api/api/review/payments/$($held.id)/explanation" -Headers $analyst
Expect 'copilot cites a policy' (@($why.findings).Count -ge 1) $true
Expect 'retrieval uses pgvector' $why.findings[0].policy.method 'pgvector'
Write-Host 'All review checks passed.'
