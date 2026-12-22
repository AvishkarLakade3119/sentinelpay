# SentinelPay (milestone 1)

Simulated payments only. This is a **partial build**; see BUILD-STATUS.md.

## Run on Windows (PowerShell)
    winget install EclipseAdoptium.Temurin.21.JDK
    winget install Python.Python.3.12

Open a new PowerShell window in the SentinelPay folder, then:

    powershell -ExecutionPolicy Bypass -File scripts\test.ps1

The first run needs internet to fetch Python packages and JUnit. Port 8000 must be free.

## Run (Ubuntu / WSL2)
    sudo apt-get install -y openjdk-21-jdk-headless junit5 curl python3-pip
    python3 -m venv .venv && . .venv/bin/activate
    pip install -r ai-ml/requirements-dev.txt
    make test          # trains the model, runs all tests, runs the end-to-end demo

Port 8000 must be free.

## How it works
    PaymentService (Java) --HTTP + X-Service-Token--> fraud service (FastAPI + XGBoost)

- Hard rules always block: new device with amount >= 25000, or velocity >= 8.
- If the model is unavailable, the service answers REVIEW or BLOCK, never APPROVE.
- If the service is unreachable, Java holds the payment for review.
- The ledger is double-entry and repeated idempotency keys do not charge twice.

## API
`POST /api/v1/fraud/score` with header `X-Service-Token`. Fields: transaction_id, amount,
currency (INR), device_changed, ip_changed, transaction_velocity, account_age_days.
`GET /healthz`, `GET /readyz`. Interactive docs at `/docs`.
