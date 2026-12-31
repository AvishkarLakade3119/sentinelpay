# SentinelPay

![CI](https://github.com/AvishkarLakade3119/sentinelpay/actions/workflows/ci.yml/badge.svg)

A simulated payment platform with fraud checks. No real money is involved.

![Dashboard](dashboard.png)

## What it does
- React + TypeScript web page: wallet, payments, analyst review
- Spring Boot 4 API: JWT roles, idempotent payments, PostgreSQL
- FastAPI fraud service: XGBoost model plus blocking rules
- RabbitMQ with an outbox, feeding an alert service
- Analyst copilot: matches payment facts to demo policy text (embeddings in pgvector, no LLM)
- Prometheus and Grafana, MLflow tracking, amount drift check, k6 load test
- Kubernetes Helm chart, deployed and tested on a kind cluster in CI
- GitHub Actions: tests, end-to-end checks, secret and vulnerability scans

## Run (Windows, Docker Desktop)
    powershell -ExecutionPolicy Bypass -File scripts\up.ps1

Open http://127.0.0.1:3000

Monitoring (needs GRAFANA_PASSWORD in .env):

    docker compose -f docker-compose.yml -f docker-compose.monitoring.yml up -d
