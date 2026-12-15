import importlib
import time

import pytest
from fastapi.testclient import TestClient

SEALED = "A" * 60


@pytest.fixture
def api(tmp_path, monkeypatch):
    monkeypatch.setenv("CARELOOP_DB", str(tmp_path / "t.db"))
    import app
    return TestClient(importlib.reload(app).app)


def share(api, **extra):
    case = api.post("/api/cases", json={"sealed": SEALED, **extra}).json()
    return case, {link["role"]: link for link in case["links"]}


def auth(token):
    return {"Authorization": f"Bearer {token}"}


def unlock(api, link):
    return api.post(f"/api/links/{link['id']}/unlock", json={"code": link["code"]})


def test_pharmacy_flow_reaches_doctor(api):
    case, links = share(api)
    opened = unlock(api, links["pharmacy"]).json()
    assert opened["sealed"] == SEALED and opened["role"] == "pharmacy"
    url = f"/api/links/{links['pharmacy']['id']}"
    assert api.post(url + "/events", json={"item": "m1", "status": "dispensed"}, headers=auth(opened["session"])).status_code == 200
    seen = api.get(f"/api/cases/{case['case']}", headers=auth(case["token"])).json()
    assert seen["events"][0]["status"] == "dispensed"
    assert {"shared", "opened", "dispensed"} <= {entry["action"] for entry in seen["log"]}


def test_code_works_once_and_can_be_reissued(api):
    case, links = share(api)
    link = links["nurse"]
    old = unlock(api, link).json()["session"]
    assert unlock(api, link).status_code == 409
    code = api.post(f"/api/cases/{case['case']}/links/{link['id']}/code", headers=auth(case["token"])).json()["code"]
    assert api.get(f"/api/links/{link['id']}", headers=auth(old)).status_code == 401
    assert unlock(api, {**link, "code": code}).status_code == 200


def test_wrong_codes_lock_the_link(api):
    _, links = share(api)
    link = links["pharmacy"]
    wrong = "000000" if link["code"] != "000000" else "111111"
    for _ in range(5):
        assert api.post(f"/api/links/{link['id']}/unlock", json={"code": wrong}).status_code == 403
    assert unlock(api, link).status_code == 429


def test_roles_and_tokens_are_enforced(api):
    case, links = share(api)
    session = unlock(api, links["caregiver"]).json()["session"]
    url = f"/api/links/{links['caregiver']['id']}/events"
    assert api.post(url, json={"item": "m1", "status": "dispensed"}, headers=auth(session)).status_code == 403
    assert api.post(url, json={"item": "m1", "status": "taken"}).status_code == 401
    assert api.get(f"/api/cases/{case['case']}", headers=auth("nope")).status_code == 403
    # A session for one link does not open another.
    assert api.get(f"/api/links/{links['nurse']['id']}", headers=auth(session)).status_code == 401


def test_dose_is_recorded_once(api):
    _, links = share(api)
    session = unlock(api, links["nurse"]).json()["session"]
    url = f"/api/links/{links['nurse']['id']}/events"
    for _ in range(2):
        out = api.post(url, json={"item": "m1", "status": "given", "slot": "2026-12-15T MORNING"}, headers=auth(session)).json()
    assert len(out["events"]) == 1


def test_expired_link(api, monkeypatch):
    _, links = share(api, hours=1)
    later = time.time() + 7200
    monkeypatch.setattr(time, "time", lambda: later)
    assert unlock(api, links["patient"]).status_code == 410


def test_plaintext_is_refused(api):
    assert api.post("/api/cases", json={"sealed": '{"medicines": [{"name": "Dolo"}]}'}).status_code == 422
