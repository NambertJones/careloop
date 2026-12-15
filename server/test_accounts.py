import importlib

import pytest
from fastapi.testclient import TestClient

SEALED = "A" * 60
OTP = "123456"


@pytest.fixture
def api(tmp_path, monkeypatch):
    monkeypatch.setenv("CARELOOP_DB", str(tmp_path / "t.db"))
    monkeypatch.delenv("CARELOOP_DEMO", raising=False)
    import app
    return TestClient(importlib.reload(app).app)


def login(api, phone, role, name="Someone", reg_id=""):
    r = api.post("/api/auth/login", json={"phone": phone, "code": OTP, "role": role, "name": name, "reg_id": reg_id})
    assert r.status_code == 200, r.text
    return {"Authorization": f"Bearer {r.json()['token']}"}


def doctor(api):
    return login(api, "9000000001", "doctor", "Dr Meena", "TN-12345")


def group_with(api, dr, *roles):
    gid = api.post("/api/groups", json={"name": "Ravi", "patient_name": "Ravi K"}, headers=dr).json()["id"]
    heads = {}
    for i, role in enumerate(roles):
        inv = api.post(f"/api/groups/{gid}/invites", json={"role": role}, headers=dr).json()
        h = login(api, f"90000001{i}0", role, role.title())
        assert api.post(f"/api/invites/{inv['id']}/join", headers=h).status_code == 200
        heads[role] = h
    return gid, heads


def test_wrong_code_and_lockout(api):
    for _ in range(5):
        assert api.post("/api/auth/login", json={"phone": "9111111111", "code": "000000", "role": "patient", "name": "A"}).status_code == 403
    assert api.post("/api/auth/login", json={"phone": "9111111111", "code": OTP, "role": "patient", "name": "A"}).status_code == 429


def test_new_account_needs_role_name_and_doctor_reg(api):
    body = {"phone": "9222222222", "code": OTP}
    assert api.post("/api/auth/login", json=body).status_code == 404
    assert api.post("/api/auth/login", json={**body, "role": "doctor", "name": "Dr X"}).status_code == 422
    assert api.post("/api/auth/login", json={**body, "role": "patient"}).status_code == 422


def test_role_cannot_change_on_login(api):
    login(api, "9333333333", "patient")
    r = api.post("/api/auth/login", json={"phone": "9333333333", "code": OTP, "role": "doctor", "name": "x", "reg_id": "1"})
    assert r.status_code == 403


def test_only_doctor_creates_group(api):
    p = login(api, "9444444444", "patient")
    assert api.post("/api/groups", json={"name": "x"}, headers=p).status_code == 403
    assert api.post("/api/groups", json={"name": "x"}).status_code == 401


def test_unverified_doctor_blocked_when_not_demo(tmp_path, monkeypatch):
    monkeypatch.setenv("CARELOOP_DB", str(tmp_path / "u.db"))
    monkeypatch.setenv("CARELOOP_DEMO", "0")
    import app
    c = TestClient(importlib.reload(app).app)
    dr = login(c, "9555555555", "doctor", "Dr Y", "TN-9")
    assert c.post("/api/groups", json={"name": "x"}, headers=dr).status_code == 403


def test_invite_is_role_locked_single_use_and_expires(api):
    dr = doctor(api)
    gid = api.post("/api/groups", json={"name": "g"}, headers=dr).json()["id"]
    inv = api.post(f"/api/groups/{gid}/invites", json={"role": "pharmacy"}, headers=dr).json()
    assert api.get(f"/api/invites/{inv['id']}").json()["role"] == "pharmacy"
    nurse = login(api, "9666666666", "nurse")
    assert api.post(f"/api/invites/{inv['id']}/join", headers=nurse).status_code == 403
    ph = login(api, "9777777777", "pharmacy")
    assert api.post(f"/api/invites/{inv['id']}/join", headers=ph).status_code == 200
    ph2 = login(api, "9888888888", "pharmacy")
    assert api.post(f"/api/invites/{inv['id']}/join", headers=ph2).status_code == 410
    import db
    with db.db() as con:
        con.execute("UPDATE invites SET expires=1")
    inv2 = api.post(f"/api/groups/{gid}/invites", json={"role": "nurse"}, headers=dr).json()
    with db.db() as con:
        con.execute("UPDATE invites SET expires=1 WHERE id=?", (inv2["id"],))
    assert api.post(f"/api/invites/{inv2['id']}/join", headers=nurse).status_code == 410


def test_members_only_see_their_groups(api):
    dr = doctor(api)
    gid, heads = group_with(api, dr, "patient")
    outsider = login(api, "9999999999", "patient", "Out")
    assert api.get(f"/api/groups/{gid}", headers=outsider).status_code == 403
    assert api.get("/api/groups", headers=outsider).json() == []
    assert [g["id"] for g in api.get("/api/groups", headers=heads["patient"]).json()] == [gid]


def test_only_doctor_invites_except_patient_caregiver(api):
    dr = doctor(api)
    gid, heads = group_with(api, dr, "patient", "nurse")
    assert api.post(f"/api/groups/{gid}/invites", json={"role": "pharmacy"}, headers=heads["patient"]).status_code == 403
    assert api.post(f"/api/groups/{gid}/invites", json={"role": "caregiver"}, headers=heads["patient"]).status_code == 200
    assert api.post(f"/api/groups/{gid}/invites", json={"role": "caregiver"}, headers=heads["nurse"]).status_code == 403


def test_prescription_needs_consent_and_doctor(api):
    dr = doctor(api)
    gid, heads = group_with(api, dr, "patient")
    url = f"/api/groups/{gid}/prescriptions"
    assert api.post(url, json={"sealed": SEALED, "consent": False}, headers=dr).status_code == 422
    assert api.post(url, json={"sealed": SEALED, "consent": True}, headers=heads["patient"]).status_code == 403
    assert api.post(url, json={"sealed": SEALED, "consent": True}, headers=dr).status_code == 200


def test_status_flow_by_role(api):
    dr = doctor(api)
    gid, h = group_with(api, dr, "patient", "pharmacy", "nurse", "caregiver")
    rid = api.post(f"/api/groups/{gid}/prescriptions", json={"sealed": SEALED, "consent": True}, headers=dr).json()["id"]
    ev = f"/api/groups/{gid}/prescriptions/{rid}/events"
    assert api.post(ev, json={"item": "m1", "status": "dispensed"}, headers=h["pharmacy"]).status_code == 200
    assert api.post(ev, json={"item": "m1", "status": "dispensed"}, headers=h["nurse"]).status_code == 403
    slot = {"item": "m1", "status": "given", "slot": "2026-12-15TMORNING"}
    assert api.post(ev, json=slot, headers=h["nurse"]).status_code == 200
    api.post(ev, json=slot, headers=h["nurse"])
    assert api.post(ev, json={"item": "m1", "status": "taken"}, headers=h["caregiver"]).status_code == 403
    data = api.get(f"/api/groups/{gid}/prescriptions", headers=dr).json()
    assert [(e["role"], e["status"]) for e in data["events"]] == [("pharmacy", "dispensed"), ("nurse", "given")]
    names = [a["action"] for a in api.get(f"/api/groups/{gid}/log", headers=dr).json()]
    assert "prescription approved and shared" in names and "joined" in names


def test_removed_member_loses_access_and_closed_group_stops(api):
    dr = doctor(api)
    gid, h = group_with(api, dr, "pharmacy")
    uid = api.get(f"/api/groups/{gid}", headers=dr).json()["members"][0]["id"]
    assert api.delete(f"/api/groups/{gid}/members/{uid}", headers=dr).status_code == 200
    assert api.get(f"/api/groups/{gid}/prescriptions", headers=h["pharmacy"]).status_code == 403
    api.post(f"/api/groups/{gid}/close", headers=dr)
    assert api.post(f"/api/groups/{gid}/invites", json={"role": "nurse"}, headers=dr).status_code == 409


def test_old_share_links_still_work(api):
    assert api.post("/api/cases", json={"sealed": SEALED}).status_code == 200


def test_demo_login_joins_sample_group_and_can_be_switched_off(api, monkeypatch):
    r = api.post("/api/demo/login", json={"role": "nurse"}).json()
    h = {"Authorization": f"Bearer {r['token']}"}
    assert r["group"] == "demo-group" and r["seeded"] is False
    assert [g["my_role"] for g in api.get("/api/groups", headers=h).json()] == ["nurse"]
    dr = {"Authorization": "Bearer " + api.post("/api/demo/login", json={"role": "doctor"}).json()["token"]}
    assert api.post("/api/groups/demo-group/prescriptions", json={"sealed": SEALED, "consent": True}, headers=dr).status_code == 200
    assert api.post("/api/demo/login", json={"role": "patient"}).json()["seeded"] is True
    monkeypatch.setenv("CARELOOP_DEMO", "0")
    assert api.post("/api/demo/login", json={"role": "nurse"}).status_code == 404
