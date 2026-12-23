# Stops RabbitMQ, makes a blocked payment, restarts it and checks the alert still arrives.
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
$api = 'http://127.0.0.1:8080'
function Post($path, $body, $headers = @{}) {
    Invoke-RestMethod -Method Post -Uri "$api$path" -ContentType 'application/json' -Headers $headers -Body ($body | ConvertTo-Json)
}
$n = Get-Random -Maximum 999999
$pw = 'demo-password-1'
foreach ($u in "ebuyer$n", "eseller$n") { Post '/api/auth/register' @{ username = $u; password = $pw } | Out-Null }
$auth = @{ Authorization = "Bearer $((Post '/api/auth/login' @{ username = "ebuyer$n"; password = $pw }).access_token)" }
Post '/api/wallet/demo-funds' @{ amount = 200000 } $auth | Out-Null
Post '/api/payments' @{ payee = "eseller$n"; amount = 500 } ($auth + @{ 'Idempotency-Key' = 'e1'; 'X-Device-Id' = 'a' }) | Out-Null

docker compose stop rabbitmq
try {
    $p = Post '/api/payments' @{ payee = "eseller$n"; amount = 90000 } ($auth + @{ 'Idempotency-Key' = 'e2'; 'X-Device-Id' = 'b' })
} finally { docker compose start rabbitmq }
if ($p.status -ne 'BLOCKED') { throw "FAIL expected BLOCKED, got $($p.status)" }
Write-Host 'PASS payment blocked while RabbitMQ was down'

foreach ($i in 1..45) {
    Start-Sleep 2
    $count = docker compose exec -T postgres psql -U sentinelpay -d sentinelpay -tAc "select count(*) from alerts.alert where payment_id='$($p.id)'"
    if ("$count".Trim() -eq '1') { Write-Host 'PASS alert delivered after RabbitMQ returned'; Write-Host 'All event checks passed.'; exit 0 }
}
throw 'FAIL no alert. Run: docker compose logs payment-api alert-service rabbitmq'
