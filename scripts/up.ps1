# Creates .env with random secrets (first run only), then builds and starts everything.
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
function Secret { [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N') }
if (-not (Test-Path .env)) {
    "DB_PASSWORD=$(Secret)", "JWT_SECRET=$(Secret)", "SERVICE_TOKEN=$(Secret)" | Set-Content -Encoding ASCII .env
}
if (-not (Select-String -Path .env -Pattern '^ANALYST_PASSWORD=' -Quiet)) {
    Add-Content -Encoding ASCII .env "ANALYST_PASSWORD=$([guid]::NewGuid().ToString('N').Substring(0,16))"
}
if (-not (Select-String -Path .env -Pattern '^RABBIT_PASSWORD=' -Quiet)) {
    Add-Content -Encoding ASCII .env "RABBIT_PASSWORD=$([guid]::NewGuid().ToString('N'))"
}
docker compose up -d --build
if ($LASTEXITCODE -ne 0) { throw 'docker compose failed' }
docker compose ps
