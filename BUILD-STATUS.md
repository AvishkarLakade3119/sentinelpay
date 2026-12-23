# Build status

Verified by CI: Python tests, Java payment rule tests, builds, and three end-to-end scripts.

## Limitations
- Model is trained on synthetic data and is weak (recall 0.20)
- Spring services have no unit tests; the dead-letter queue is untested
- Alerts are not shown in the web page
- No login rate limiting or refresh tokens

## Not built
Gateway and discovery services, Redis, MongoDB, RAG Copilot, MLflow, drift monitoring,
Kubernetes, AWS, Jenkins, security scans, monitoring, load tests
