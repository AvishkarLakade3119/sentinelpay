# Build status (22 December 2026)

## Implemented and verified (Python 3.12.3, OpenJDK 21, 1 CPU sandbox)
| Item | Evidence |
|---|---|
| Synthetic data, logistic regression vs XGBoost, holdout evaluation | train.py ran |
| FastAPI scoring, token auth, validation, rules fallback, regression gate function | pytest: 8 passed |
| Java payment rules: idempotency, ledger, overspend protection, review | JUnit: 7 passed |
| Java to FastAPI call | demo: COMPLETED, same payment on repeat, risky one BLOCKED |

## Model results (synthetic data: NOT evidence of real fraud performance)
XGBoost on the test split: precision 0.33, recall 0.20, F1 0.25, ROC-AUC 0.77, PR-AUC 0.15
(fraud rate 0.76%). This is weak: 73 of 91 fraud cases were missed. No validation threshold
reached 0.7 precision, so the block threshold defaulted to 0.9 and blocking relies mainly on rules.

## Limitations
- Java code is a plain library with in-memory state. It is not Spring Boot and has no REST API,
  database, JWT or user ownership checks. Data is lost on exit.
- The gate compares only with the local previous model, using the test split.
- ai-ml/Dockerfile has NOT been built or run.

## Not built
- [ ] Gateway, Eureka, Config, Auth, User, Wallet, Transaction, Payment, Alert, Audit, Reporting services
- [ ] PostgreSQL, MongoDB, Redis, RabbitMQ (outbox, DLQ, retries), Resilience4j
- [ ] React frontend (all three dashboards), live alerts
- [ ] Public dataset, MLflow, drift monitoring, RAG Copilot with pgvector
- [ ] Docker Compose, Kubernetes, Helm, Terraform/AWS, Jenkins, security scans
- [ ] Prometheus, Grafana, Zipkin; Testcontainers, Playwright, k6 (no load test was run)

## Why
The build sandbox could not reach Maven Central (so no Spring dependencies) and has no Docker or
Kubernetes. The rest of the scope was not written in this pass.

## External credentials
None. SERVICE_TOKEN is a random value you set yourself (the test script generates one).

## Command
    make test

Windows: `scripts/test.ps1` was added but has NOT been run on Windows.
