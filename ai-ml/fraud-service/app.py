"""Fraud scoring API. Hard block rules always apply. Falls back to deterministic rules; the fallback never approves."""
import hashlib, hmac, json, logging, os, time
from pathlib import Path
import joblib, numpy as np
from fastapi import Depends, FastAPI, Header, HTTPException, Response
from prometheus_client import CONTENT_TYPE_LATEST, Counter, Histogram, generate_latest
from pydantic import BaseModel, ConfigDict, Field

log = logging.getLogger("fraud")
logging.basicConfig(level=logging.INFO, format="%(message)s")
ART = Path(os.getenv("MODEL_DIR", Path(__file__).resolve().parents[1] / "artifacts"))

class Txn(BaseModel):
    model_config = ConfigDict(extra="forbid")
    transaction_id: str = Field(min_length=1, max_length=64, pattern=r"^[A-Za-z0-9_-]+$")
    amount: float = Field(gt=0, le=10_000_000, allow_inf_nan=False)
    currency: str = Field(pattern=r"^INR$")
    device_changed: bool
    ip_changed: bool
    transaction_velocity: int = Field(ge=0, le=10_000)
    account_age_days: int = Field(ge=0, le=36_500)

def load():
    try:
        meta = json.loads((ART/"metadata.json").read_text())
        # Integrity check before unpickling
        if hashlib.sha256((ART/"model.joblib").read_bytes()).hexdigest() != meta["sha256"]:
            raise ValueError("model checksum mismatch")
        return joblib.load(ART/"model.joblib"), meta
    except Exception as e:
        log.warning(json.dumps({"event": "model_unavailable", "reason": type(e).__name__}))
        return None, None

def rules(t: Txn):
    hit = (t.device_changed and t.amount >= 25_000) or t.transaction_velocity >= 8
    return "BLOCK" if hit else "REVIEW"

def auth(x_service_token: str = Header(default="")):
    expected = os.getenv("SERVICE_TOKEN", "")
    if not expected or not hmac.compare_digest(x_service_token.encode(), expected.encode()):
        raise HTTPException(401, "invalid service token")

app = FastAPI(title="SentinelPay Fraud Service")
model, meta = load()
DECISIONS = Counter("sentinelpay_decisions", "Fraud decisions", ["decision"])
SECONDS = Histogram("sentinelpay_scoring_seconds", "Scoring time")

@app.get("/metrics")
def metrics():
    return Response(generate_latest(), media_type=CONTENT_TYPE_LATEST)

@app.get("/healthz")
def healthz():
    return {"status": "up"}

@app.get("/readyz")
def readyz():
    return {"status": "ready", "scoring": "model" if model is not None else "rules"}

@app.post("/api/v1/fraud/score", dependencies=[Depends(auth)])
def score(t: Txn):
    start = time.perf_counter()
    prob, version = None, "rules-1"
    try:
        if model is None:
            raise RuntimeError("no model")
        row = np.array([[float(getattr(t, f)) for f in meta["features"]]])
        prob = float(model.predict_proba(row)[0, 1])
        decision = ("BLOCK" if prob >= meta["block_threshold"]
                    else "REVIEW" if prob >= meta["review_threshold"] else "APPROVE")
        version = meta["model_version"]
        if rules(t) == "BLOCK":  # hard policy rules override the model
            decision = "BLOCK"
    except Exception as e:
        decision = rules(t)
        log.warning(json.dumps({"event": "fallback", "id": t.transaction_id, "reason": type(e).__name__}))
    DECISIONS.labels(decision).inc()
    SECONDS.observe(time.perf_counter() - start)
    return {"transaction_id": t.transaction_id, "fraud_probability": prob, "decision": decision,
            "risk_level": {"APPROVE": "LOW", "REVIEW": "MEDIUM", "BLOCK": "HIGH"}[decision],
            "model_version": version, "inference_latency_ms": round((time.perf_counter()-start)*1000, 2)}

# Analyst copilot: facts plus policy passages found by TF-IDF retrieval. No LLM.
from sklearn.feature_extraction.text import TfidfVectorizer

SECTIONS = [s.strip().split("\n", 1) for s in (Path(__file__).parent / "policy.md").read_text().split("## ") if s.strip()]
VECTORS = TfidfVectorizer(stop_words="english")
MATRIX = VECTORS.fit_transform([f"{title} {body}" for title, body in SECTIONS])

def retrieve(query):
    title, body = SECTIONS[int((MATRIX @ VECTORS.transform([query]).T).toarray().argmax())]
    return {"source": title.split()[0], "title": title, "text": body.strip()}

@app.post("/api/v1/copilot/explain", dependencies=[Depends(auth)])
def explain(t: Txn):
    found = []
    if t.device_changed and t.amount >= 25_000:
        found.append((f"New device and amount {t.amount:.0f} INR", "large payment new device"))
    if t.transaction_velocity >= 8:
        found.append((f"{t.transaction_velocity} payments in the previous hour", "high payment velocity hour"))
    if t.account_age_days < 30:
        found.append((f"Account was {t.account_age_days} days old", "new account younger history"))
    if t.ip_changed:
        found.append(("IP address differs from the previous payment", "changed IP network address"))
    probability = None
    if model is not None:
        row = np.array([[float(getattr(t, f)) for f in meta["features"]]])
        probability = float(model.predict_proba(row)[0, 1])
        if meta["review_threshold"] <= probability < meta["block_threshold"]:
            found.append((f"Model score {probability:.2f} is in the review band", "model score review thresholds"))
    return {"model_probability": probability,
            "findings": [{"fact": fact, "policy": retrieve(q)} for fact, q in found]}

# Use pgvector when configured; otherwise, or on any error, fall back to the TF-IDF search above.
import rag

keyword_retrieve = retrieve

def retrieve(query):
    if os.getenv("VECTOR_DB_URL"):
        try:
            return rag.search(SECTIONS, query)
        except Exception as e:
            log.warning(json.dumps({"event": "vector_search_failed", "reason": type(e).__name__}))
    return {**keyword_retrieve(query), "method": "tfidf"}

if os.getenv("VECTOR_DB_URL"):
    try:
        rag.embed(["warm up"])  # load the model at startup, not on an analyst's first request
    except Exception as e:
        log.warning(json.dumps({"event": "embedding_model_unavailable", "reason": type(e).__name__}))
