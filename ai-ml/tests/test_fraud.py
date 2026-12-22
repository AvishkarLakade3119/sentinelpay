import sys
from pathlib import Path
import pytest
from fastapi.testclient import TestClient
ROOT = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(ROOT/"training"), str(ROOT/"fraud-service")]
import app as svc, train

BODY = {"transaction_id": "TXN-1", "amount": 500, "currency": "INR", "device_changed": False,
        "ip_changed": False, "transaction_velocity": 0, "account_age_days": 900}
H = {"X-Service-Token": "t"}

@pytest.fixture
def client(monkeypatch):
    monkeypatch.setenv("SERVICE_TOKEN", "t")
    return TestClient(svc.app)

def post(c, headers=H, **kw):
    return c.post("/api/v1/fraud/score", json={**BODY, **kw}, headers=headers)

def test_model_is_loaded(client):
    assert client.get("/readyz").json()["scoring"] == "model"

def test_low_and_high_risk(client):
    assert post(client).json()["decision"] == "APPROVE"
    bad = post(client, amount=90000, device_changed=True, ip_changed=True,
               transaction_velocity=9, account_age_days=2).json()
    assert bad["decision"] == "BLOCK"

def test_auth_required(client):
    assert post(client, headers={}).status_code == 401

@pytest.mark.parametrize("kw", [{"amount": -1}, {"currency": "XXX"}, {"extra": 1}])
def test_invalid_input(client, kw):
    assert post(client, **kw).status_code == 422

def test_fallback_never_approves(client, monkeypatch):
    monkeypatch.setattr(svc, "model", None)
    assert post(client).json()["decision"] == "REVIEW"
    assert post(client, transaction_velocity=10).json()["decision"] == "BLOCK"

def test_regression_gate():
    assert train.gate(.50, None) and train.gate(.49, .50)
    assert not train.gate(.40, .50)
