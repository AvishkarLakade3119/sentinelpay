"""Train on SYNTHETIC data, pick thresholds on validation, report on a later holdout, gate promotion."""
import hashlib, json, sys
from pathlib import Path
import joblib, numpy as np
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import (average_precision_score, confusion_matrix, f1_score,
                             precision_recall_curve, precision_score, recall_score, roc_auc_score)
from sklearn.pipeline import make_pipeline
from sklearn.preprocessing import StandardScaler
from xgboost import XGBClassifier

FEATURES = ["amount", "device_changed", "ip_changed", "transaction_velocity", "account_age_days"]
ART = Path(__file__).resolve().parents[1] / "artifacts"
MAX_PR_AUC_DROP = 0.02

def make_data(n=60000, seed=42):
    """Rows are generated in 'time order'. Labels come from a noisy hand-written rule."""
    r = np.random.default_rng(seed)
    amount = np.round(r.lognormal(7, 1.3, n), 2)
    device = r.binomial(1, .07, n)
    ip = r.binomial(1, .15, n)
    velocity = r.poisson(1.5, n)
    age = r.integers(0, 2000, n)
    z = (-7.2 + 1.1*np.log1p(amount/5000) + 2.2*device + 1.0*ip + .55*velocity
         + 1.4*(age < 30) + 1.5*device*(amount > 5000))
    y = r.binomial(1, 1/(1+np.exp(-z)))
    return np.column_stack([amount, device, ip, velocity, age]).astype(float), y

def evaluate(y, p, t):
    pred = p >= t
    return {"precision": precision_score(y, pred, zero_division=0), "recall": recall_score(y, pred),
            "f1": f1_score(y, pred), "roc_auc": roc_auc_score(y, p),
            "pr_auc": average_precision_score(y, p), "confusion_matrix": confusion_matrix(y, pred).tolist()}

def gate(candidate_pr_auc, champion_pr_auc):
    return champion_pr_auc is None or candidate_pr_auc >= champion_pr_auc - MAX_PR_AUC_DROP

def main():
    X, y = make_data()
    a, b = int(len(y)*.6), int(len(y)*.8)          # train / validation / test, no shuffling
    models = {
        "logistic_regression": make_pipeline(StandardScaler(), LogisticRegression(max_iter=1000)),
        "xgboost": XGBClassifier(n_estimators=200, max_depth=3, learning_rate=.05,
                                 eval_metric="aucpr", random_state=42, n_jobs=1),
    }
    val = {}
    for name, m in models.items():
        m.fit(X[:a], y[:a])
        val[name] = average_precision_score(y[a:b], m.predict_proba(X[a:b])[:, 1])
    best = max(val, key=val.get)                   # chosen on validation only
    model = models[best]
    pv = model.predict_proba(X[a:b])[:, 1]
    prec, rec, th = precision_recall_curve(y[a:b], pv)
    f1 = 2*prec*rec/np.maximum(prec+rec, 1e-12)
    review = float(th[np.argmax(f1[:-1])])
    ok = np.where(prec[:-1] >= .7)[0]
    block = max(float(th[ok[0]]) if len(ok) else .9, review)
    test = evaluate(y[b:], model.predict_proba(X[b:])[:, 1], review)

    ART.mkdir(exist_ok=True)
    meta_file = ART / "metadata.json"
    old = json.loads(meta_file.read_text()) if meta_file.exists() else None
    if not gate(test["pr_auc"], old and old["test_metrics"]["pr_auc"]):
        print("GATE FAILED: candidate is worse than champion; champion kept", file=sys.stderr)
        sys.exit(1)
    joblib.dump(model, ART / "model.joblib")
    meta = {"model": best, "features": FEATURES, "review_threshold": review, "block_threshold": block,
            "data": "synthetic, seed=42, n=60000", "data_sha256": hashlib.sha256(X.tobytes()+y.tobytes()).hexdigest(),
            "sha256": hashlib.sha256((ART/"model.joblib").read_bytes()).hexdigest(),
            "validation_pr_auc": val, "test_fraud_rate": float(y[b:].mean()), "test_metrics": test}
    meta["model_version"] = meta["sha256"][:12]
    meta_file.write_text(json.dumps(meta, indent=2))
    print(json.dumps(meta, indent=2))

if __name__ == "__main__":
    main()
