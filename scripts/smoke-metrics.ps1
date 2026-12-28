# Checks that Prometheus scrapes all services and sees payments. Run smoke.ps1 first.
$ErrorActionPreference = 'Stop'
function Query($q) { (Invoke-RestMethod "http://127.0.0.1:9090/api/v1/query?query=$([uri]::EscapeDataString($q))").data.result }
foreach ($i in 1..30) {
    try {
        $up = @(Query 'up == 1')
        $paid = @(Query 'sum(sentinelpay_payments_total) > 0')
        if ($up.Count -eq 3 -and $paid.Count -eq 1) { Write-Host 'All metrics checks passed.'; exit 0 }
    } catch {}
    Start-Sleep 2
}
throw "FAIL targets up: $($up.Count)/3, payments seen: $($paid.Count). See http://127.0.0.1:9090/targets"
