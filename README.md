# SentinelPay

![CI](https://github.com/AvishkarLakade3119/sentinelpay/actions/workflows/ci.yml/badge.svg)

A simulated payment platform with fraud checks. No real money is involved.

![Dashboard](dashboard.png)

## What it does
- React + TypeScript web page: wallet, payments, analyst review queue
- Spring Boot API: JWT login with roles, idempotent payments, PostgreSQL
- FastAPI fraud service: XGBoost model plus hard blocking rules
- RabbitMQ with an outbox, feeding a separate alert service
- GitHub Actions: tests, builds and end-to-end checks

## Run (Windows, Docker Desktop)
    powershell -ExecutionPolicy Bypass -File scripts\up.ps1

Then open http://127.0.0.1:3000
