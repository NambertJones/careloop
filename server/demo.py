"""Demo mode: one tap signs in as a made-up person of any role, inside a ready-made sample care group.

Everything here is fictional. The demo group's key is public on purpose, so never put real patient data in it.
Switched off when CARELOOP_DEMO=0.
"""
import secrets
import time
from typing import Literal

from fastapi import APIRouter, HTTPException
from pydantic import BaseModel

from auth import demo_mode, public
from db import db, digest

router = APIRouter(prefix="/api/demo", tags=["demo"])

DEMO_GROUP = "demo-group"
DEMO_KEY = "Y2FyZWxvb3AtZGVtby1rZXktMDEyMzQ1Njc4OWFiY2Q"
PEOPLE = {
    "doctor": ("9000000001", "Dr Meena (demo)", "DEMO-0001"),
    "patient": ("9000000002", "Ravi K (demo)", ""),
    "pharmacy": ("9000000003", "City Pharmacy (demo)", ""),
    "nurse": ("9000000004", "Nurse Priya (demo)", ""),
    "caregiver": ("9000000005", "Lakshmi, daughter (demo)", ""),
}


class DemoLogin(BaseModel):
    role: Literal["doctor", "patient", "pharmacy", "nurse", "caregiver"]


@router.post("/login")
def demo_login(body: DemoLogin):
    if not demo_mode():
        raise HTTPException(404, "Demo is switched off")
    now = time.time()
    with db() as con:
        ids = {}
        for role, (phone, name, reg) in PEOPLE.items():
            con.execute("INSERT OR IGNORE INTO users(phone, name, role, reg_id, verified, created) VALUES(?,?,?,?,1,?)",
                        (phone, name, role, reg, now))
            ids[role] = con.execute("SELECT id FROM users WHERE phone=?", (phone,)).fetchone()["id"]
        con.execute("INSERT OR IGNORE INTO groups(id, name, patient_name, doctor_id, created) VALUES(?,?,?,?,?)",
                    (DEMO_GROUP, "Demo: Ravi K, after discharge", "Ravi K", ids["doctor"], now))
        for role in ("patient", "pharmacy", "nurse", "caregiver"):
            con.execute("INSERT OR IGNORE INTO members(group_id, user_id, role, joined) VALUES(?,?,?,?)",
                        (DEMO_GROUP, ids[role], role, now))
        seeded = con.execute("SELECT 1 FROM prescriptions WHERE group_id=?", (DEMO_GROUP,)).fetchone() is not None
        user = con.execute("SELECT * FROM users WHERE id=?", (ids[body.role],)).fetchone()
        token = secrets.token_urlsafe(32)
        con.execute("INSERT INTO sessions VALUES(?,?,?)", (digest(token), user["id"], now + 86400))
    return {"token": token, "user": public(user), "group": DEMO_GROUP, "key": DEMO_KEY, "seeded": seeded}
