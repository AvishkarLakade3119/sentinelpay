# Windows: trains the model, runs all tests, then runs the Java -> Python demo.
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
Set-Location (Join-Path $PSScriptRoot '..')

function Check($step) { if ($LASTEXITCODE -ne 0) { throw "$step failed (exit $LASTEXITCODE)" } }

$py = Join-Path (Get-Location) '.venv\Scripts\python.exe'
if (-not (Test-Path $py)) { py -3.12 -m venv .venv; Check 'create venv' }
& $py -m pip install -q -r ai-ml\requirements-dev.txt; Check 'pip install'

New-Item -ItemType Directory -Force build\classes | Out-Null
$junit = 'build\junit.jar'
if (-not (Test-Path $junit)) {
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    Invoke-WebRequest -UseBasicParsing -OutFile $junit -Uri 'https://repo1.maven.org/maven2/org/junit/platform/junit-platform-console-standalone/1.10.1/junit-platform-console-standalone-1.10.1.jar'
}

& $py ai-ml\training\train.py; Check 'training'
& $py -m pytest -q -p no:cacheprovider ai-ml\tests; Check 'Python tests'

$sources = Get-ChildItem backend\payment-core -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac -d build\classes -cp $junit $sources; Check 'javac'
java -jar $junit execute -cp build\classes --scan-classpath build\classes --disable-banner; Check 'Java tests'

if (Get-NetTCPConnection -LocalPort 8000 -State Listen -ErrorAction SilentlyContinue) { throw 'Port 8000 is already in use' }
$env:SERVICE_TOKEN = [guid]::NewGuid().ToString('N')
$server = Start-Process -FilePath $py -PassThru -NoNewWindow -ArgumentList '-m uvicorn app:app --app-dir ai-ml/fraud-service --port 8000 --log-level warning'
try {
    $ready = $false
    foreach ($i in 1..100) {
        try { Invoke-WebRequest -UseBasicParsing http://127.0.0.1:8000/readyz | Out-Null; $ready = $true; break }
        catch { Start-Sleep -Milliseconds 300 }
    }
    if (-not $ready) { throw 'Fraud service did not start' }
    java -cp build\classes sentinelpay.Demo; Check 'demo'
}
finally { Stop-Process -Id $server.Id -Force -ErrorAction SilentlyContinue }
