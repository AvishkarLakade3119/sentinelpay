# Build status (22 December 2026)

## Verified on Windows with Docker Compose
- Spring Boot 3.5.16 payment API: registration, JWT login, demo funding, payments, PostgreSQL with Flyway
- smoke.ps1 passed: idempotent repeat, risky payment blocked, correct balance, 401 without token
- FastAPI fraud service (XGBoost plus hard rules); 8 Python tests
- Standalone Java payment rules; 7 JUnit tests

## Limitations
- Model is trained on synthetic data and is weak (recall 0.20)
- No Spring unit tests, analyst review, login rate limiting, refresh tokens
- Spring Boot 3.5 no longer receives free updates

## Not built
Other microservices, RabbitMQ, Redis, MongoDB, RAG Copilot, MLflow, drift monitoring,
Kubernetes, AWS, Jenkins, monitoring, load tests

Web page (React): sign up, funding, payment and blocking checked by hand in the browser.


Web page (React): sign up, funding, payment and blocking checked by hand in the browser.

