# Checks that Zipkin received traces from both Java services. Run smoke.ps1 first.
$ErrorActionPreference = 'Stop'
$z = 'http://127.0.0.1:9411/api/v2'
foreach ($i in 1..30) {
    try {
        $names = @((Invoke-WebRequest -UseBasicParsing "$z/services").Content | ConvertFrom-Json | ForEach-Object { $_ })
        $raw = (Invoke-WebRequest -UseBasicParsing "$z/traces?serviceName=payment-api&limit=100").Content
        if ($names -contains 'payment-api' -and $names -contains 'alert-service' -and $raw -match '"kind":"CLIENT"') {
            Write-Host 'All tracing checks passed.'; exit 0
        }
    } catch {}
    Start-Sleep 2
}
throw "FAIL services seen: $names. See http://127.0.0.1:9411"
