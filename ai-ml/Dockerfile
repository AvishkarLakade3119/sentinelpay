FROM python:3.12-slim AS build
WORKDIR /app
COPY requirements.txt .
RUN apt-get update && apt-get install -y --no-install-recommends libgomp1
RUN pip install --no-cache-dir -r requirements.txt
COPY training training
RUN python training/train.py
RUN python -c "from fastembed import TextEmbedding; TextEmbedding('BAAI/bge-small-en-v1.5', cache_dir='/app/models')"

FROM python:3.12-slim
RUN apt-get update && apt-get install -y --no-install-recommends libgomp1 && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /usr/local/lib/python3.12/site-packages /usr/local/lib/python3.12/site-packages
COPY --from=build /app/artifacts artifacts
COPY --from=build /app/models models
ENV MODEL_CACHE=/app/models HF_HUB_OFFLINE=1
COPY fraud-service fraud-service
USER 10001
EXPOSE 8000
CMD ["python", "-m", "uvicorn", "app:app", "--app-dir", "fraud-service", "--host", "0.0.0.0", "--port", "8000"]
