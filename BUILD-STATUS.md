# Build status

CI covers Python tests, Java payment rule tests, builds and end-to-end scripts.
Monitoring, MLflow, drift check and load test were run by hand. See load/RESULTS.md.

## Limitations
- Model is trained on synthetic data and is weak (recall 0.20)
- Spring services have no unit tests; the dead-letter queue is untested
- The fraud service does not load its model from the MLflow registry
- Drift check covers payment amount only
- No login rate limiting or refresh tokens

## Not built
Gateway and discovery services, separate auth/user/wallet services, Redis, MongoDB,
LLM-based RAG with pgvector, cloud Kubernetes, Helm, Ingress, autoscaling, AWS, Jenkins, distributed tracing
