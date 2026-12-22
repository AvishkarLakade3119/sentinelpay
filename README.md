# SentinelPay

A simulated payment platform with fraud checks. No real money is involved.

![Dashboard](docs/dashboard.png)

## What it does
- React + TypeScript web page: sign up, demo funds, payments, history
- Spring Boot API: JWT login, idempotent payments, PostgreSQL
- FastAPI fraud service: XGBoost model plus hard blocking rules

## Run (Windows, Docker Desktop)
    powershell -ExecutionPolicy Bypass -File scripts\up.ps1
    powershell -ExecutionPolicy Bypass -File scripts\smoke.ps1

Then open http://127.0.0.1:3000

## Limitations
The model is trained on synthetic data and is weak (recall 0.20). See BUILD-STATUS.md.
