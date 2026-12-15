"""Prescriptions inside a care group. The doctor approves and seals one; members record status by role."""
import secrets
import time

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, Field

from auth import current_user
from db import db, log
from groups import member_of, need_doctor

router = APIRouter(prefix="/api/groups/{group_id}", tags=["prescriptions"])

# What each role may record. Everything else is read-only.
ALLOWED = {
    "pharmacy": {"dispensed", "out_of_stock", "substitute", "pending"},
    "nurse": {"given"},
    "patient": {"taken", "missed"},
    "caregiver": set(),
    "doctor": set(),
}


class NewRx(BaseModel):
    sealed: str = Field(min_length=20, max_length=200_000, pattern=r"^[A-Za-z0-9_-]+$")
    consent: bool  # the patient agreed to the consultation being recorded and shared


class NewEvent(BaseModel):
    item: str = Field(min_length=1, max_length=20)
    status: str = Field(max_length=20)
    slot: str = Field(default="", max_length=30)
    note: str = Field(default="", max_length=2000, pattern=r"^[A-Za-z0-9_-]*$")


def events(con, group_id):
    rows = con.execute("SELECT e.rx_id, e.role, e.item, e.status, e.slot, e.note, e.at, u.name FROM rx_events e "
                       "LEFT JOIN users u ON u.id=e.user_id WHERE e.group_id=? ORDER BY e.n", (group_id,))
    return [dict(r) for r in rows]


@router.post("/prescriptions")
def approve(group_id: str, body: NewRx, user=Depends(current_user)):
    if not body.consent:
        raise HTTPException(422, "Patient consent is needed before a prescription is shared")
    with db() as con:
        group, role = member_of(con, group_id, user)
        need_doctor(group, role)
        rid = secrets.token_urlsafe(9)
        con.execute("INSERT INTO prescriptions VALUES(?,?,?,?)", (rid, group_id, body.sealed, time.time()))
        log(con, group_id, user, "prescription approved and shared")
        return {"id": rid}


@router.get("/prescriptions")
def read(group_id: str, user=Depends(current_user)):
    with db() as con:
        _, role = member_of(con, group_id, user)
        rows = con.execute("SELECT id, sealed, created FROM prescriptions WHERE group_id=? ORDER BY created DESC", (group_id,))
        log(con, group_id, user, "opened prescriptions")
        return {"role": role, "prescriptions": [dict(r) for r in rows], "events": events(con, group_id)}


@router.post("/prescriptions/{rx_id}/events")
def record(group_id: str, rx_id: str, body: NewEvent, user=Depends(current_user)):
    with db() as con:
        group, role = member_of(con, group_id, user)
        if group["closed"]:
            raise HTTPException(409, "This group is closed")
        if body.status not in ALLOWED[role]:
            raise HTTPException(403, "Your role cannot record that")
        latest = con.execute("SELECT id FROM prescriptions WHERE group_id=? ORDER BY created DESC LIMIT 1", (group_id,)).fetchone()
        if not latest or latest["id"] != rx_id:
            raise HTTPException(409, "This prescription was replaced by a newer one")
        con.execute("BEGIN IMMEDIATE")
        # A dose is recorded once per slot, so a double tap or two nurses cannot log it twice.
        if body.slot and con.execute(
            "SELECT 1 FROM rx_events WHERE rx_id=? AND role=? AND item=? AND slot=? AND status=?",
            (rx_id, role, body.item, body.slot, body.status),
        ).fetchone():
            return {"events": events(con, group_id)}
        con.execute("INSERT INTO rx_events(group_id, rx_id, user_id, role, item, status, slot, note, at) VALUES(?,?,?,?,?,?,?,?,?)",
                    (group_id, rx_id, user["id"], role, body.item, body.status, body.slot, body.note, time.time()))
        log(con, group_id, user, body.status.replace("_", " "))
        return {"events": events(con, group_id)}
