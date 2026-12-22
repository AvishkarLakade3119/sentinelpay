#!/usr/bin/env bash
# Trains the model, runs all tests, then runs the Java -> Python integration demo.
set -euo pipefail
cd "$(dirname "$0")/.."
JUNIT=${JUNIT_JAR:-/usr/share/java/junit-platform-console-standalone.jar}
python3 ai-ml/training/train.py
python3 -m pytest -q -p no:cacheprovider ai-ml/tests
OUT=$(mktemp -d); trap 'rm -rf "$OUT"; kill ${PID:-} 2>/dev/null || true' EXIT
javac -d "$OUT" -cp "$JUNIT" backend/payment-core/{src,test}/sentinelpay/*.java
java -jar "$JUNIT" execute -cp "$OUT" --scan-classpath "$OUT" --disable-banner
export SERVICE_TOKEN=$(python3 -c 'import secrets;print(secrets.token_hex(16))')
python3 -m uvicorn app:app --app-dir ai-ml/fraud-service --port 8000 --log-level warning & PID=$!
for i in $(seq 50); do curl -sf localhost:8000/readyz >/dev/null && break; sleep .2; done
kill -0 $PID
java -cp "$OUT" sentinelpay.Demo
