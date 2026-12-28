from test_fraud import BODY, H, client  # noqa: F401

def explain(c, **kw):
    return c.post("/api/v1/copilot/explain", json={**BODY, **kw}, headers=H).json()["findings"]

def test_cites_matching_policies(client):
    found = explain(client, amount=30000, device_changed=True, ip_changed=True,
                    transaction_velocity=9, account_age_days=2)
    assert [f["policy"]["source"] for f in found][:4] == ["FP-1", "FP-2", "FP-3", "FP-4"]

def test_nothing_to_report(client):
    assert explain(client) == []

def test_needs_token(client):
    assert client.post("/api/v1/copilot/explain", json=BODY).status_code == 401
