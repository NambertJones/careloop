"""Care groups: only a verified doctor creates one and invites people into a role slot.

The group's encryption key never reaches the server. It travels in the invite link's #fragment.
"""
import secrets
import time
from typing import Literal

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, Field

from auth import current_user
from db import db, log

router = APIRouter(prefix="/api", tags=["groups"])

InviteRole = Literal["patient", "pharmacy", "nurse", "caregiver"]
INVITE_HOURS = 72


class NewGroup(BaseModel):
    name: str = Field(min_length=1, max_length=80)
    patient_name: str = Field(default="", max_length=80)


class NewInvite(BaseModel):
    role: InviteRole


def member_of(con, group_id, user):
    """Returns (group, role in group). A removed member or a closed group raises."""
    group = con.execute("SELECT * FROM groups WHERE id=?", (group_id,)).fetchone()
    if not group:
        raise HTTPException(404, "This group does not exist")
    if group["doctor_id"] == user["id"]:
        return group, "doctor"
    m = con.execute("SELECT * FROM members WHERE group_id=? AND user_id=? AND removed=0", (group_id, user["id"])).fetchone()
    if not m:
        raise HTTPException(403, "You are not in this group")
    return group, m["role"]


def need_doctor(group, role):
    if role != "doctor":
        raise HTTPException(403, "Only the doctor who made this group can do that")
    if group["closed"]:
        raise HTTPException(409, "This group is closed")


@router.post("/groups")
def create_group(body: NewGroup, user=Depends(current_user)):
    if user["role"] != "doctor":
        raise HTTPException(403, "Only doctors can create a group")
    if not user["verified"]:
        raise HTTPException(403, "Your doctor registration is waiting for verification")
    gid = secrets.token_urlsafe(9)
    with db() as con:
        con.execute("INSERT INTO groups(id, name, patient_name, doctor_id, created) VALUES(?,?,?,?,?)",
                    (gid, body.name.strip(), body.patient_name.strip(), user["id"], time.time()))
        log(con, gid, user, "group created")
    return {"id": gid}


@router.get("/groups")
def my_groups(user=Depends(current_user)):
    with db() as con:
        rows = con.execute(
            "SELECT g.id, g.name, g.patient_name, g.closed, g.created, "
            "CASE WHEN g.doctor_id=? THEN 'doctor' ELSE m.role END AS my_role FROM groups g "
            "LEFT JOIN members m ON m.group_id=g.id AND m.user_id=? AND m.removed=0 "
            "WHERE g.doctor_id=? OR m.user_id IS NOT NULL ORDER BY g.created DESC", (user["id"],) * 3)
        return [dict(r) for r in rows]


@router.get("/groups/{group_id}")
def group_detail(group_id: str, user=Depends(current_user)):
    with db() as con:
        group, role = member_of(con, group_id, user)
        members = con.execute(
            "SELECT u.id, u.name, m.role, m.joined FROM members m JOIN users u ON u.id=m.user_id "
            "WHERE m.group_id=? AND m.removed=0 ORDER BY m.joined", (group_id,))
        doctor = con.execute("SELECT id, name, reg_id FROM users WHERE id=?", (group["doctor_id"],)).fetchone()
        out = {"id": group["id"], "name": group["name"], "patient_name": group["patient_name"], "closed": bool(group["closed"]),
               "my_role": role, "doctor": {"id": doctor["id"], "name": doctor["name"], "reg_id": doctor["reg_id"]},
               "members": [dict(r) for r in members]}
        if role == "doctor":
            invites = con.execute("SELECT id, role, expires FROM invites WHERE group_id=? AND used_by IS NULL AND expires>?",
                                  (group_id, time.time()))
            out["invites"] = [dict(r) for r in invites]
        return out


@router.post("/groups/{group_id}/invites")
def make_invite(group_id: str, body: NewInvite, user=Depends(current_user)):
    with db() as con:
        group, role = member_of(con, group_id, user)
        if role != "doctor" and not (role == "patient" and body.role == "caregiver"):
            raise HTTPException(403, "Only the doctor can invite people. A patient can invite a caregiver")
        if group["closed"]:
            raise HTTPException(409, "This group is closed")
        iid, expires = secrets.token_urlsafe(16), time.time() + INVITE_HOURS * 3600
        con.execute("INSERT INTO invites(id, group_id, role, created_by, expires) VALUES(?,?,?,?,?)",
                    (iid, group_id, body.role, user["id"], expires))
        log(con, group_id, user, f"invited {body.role}")
        return {"id": iid, "role": body.role, "expires": expires}


@router.get("/invites/{invite_id}")
def peek_invite(invite_id: str):
    """What a person sees before signing in: which group and which role the link is for."""
    with db() as con:
        row = con.execute("SELECT i.*, g.name AS group_name, g.closed FROM invites i JOIN groups g ON g.id=i.group_id WHERE i.id=?",
                          (invite_id,)).fetchone()
    if not row or row["closed"]:
        raise HTTPException(404, "This invite does not exist")
    if row["used_by"] is not None:
        raise HTTPException(410, "This invite was already used. Ask the doctor for a new one")
    if row["expires"] < time.time():
        raise HTTPException(410, "This invite has expired. Ask the doctor for a new one")
    return {"group": row["group_name"], "role": row["role"]}


@router.post("/invites/{invite_id}/join")
def join(invite_id: str, user=Depends(current_user)):
    with db() as con:
        con.execute("BEGIN IMMEDIATE")
        inv = con.execute("SELECT * FROM invites WHERE id=?", (invite_id,)).fetchone()
        if not inv:
            raise HTTPException(404, "This invite does not exist")
        if inv["used_by"] is not None:
            raise HTTPException(410, "This invite was already used. Ask the doctor for a new one")
        if inv["expires"] < time.time():
            raise HTTPException(410, "This invite has expired. Ask the doctor for a new one")
        group = con.execute("SELECT * FROM groups WHERE id=?", (inv["group_id"],)).fetchone()
        if group["closed"]:
            raise HTTPException(409, "This group is closed")
        if user["role"] != inv["role"]:
            raise HTTPException(403, f"This invite is for a {inv['role']}. You are signed in as a {user['role']}")
        if user["id"] == group["doctor_id"]:
            raise HTTPException(409, "You made this group")
        con.execute("INSERT INTO members(group_id, user_id, role, joined) VALUES(?,?,?,?) "
                    "ON CONFLICT(group_id, user_id) DO UPDATE SET removed=0, role=excluded.role, joined=excluded.joined",
                    (group["id"], user["id"], inv["role"], time.time()))
        con.execute("UPDATE invites SET used_by=? WHERE id=?", (user["id"], invite_id))
        log(con, group["id"], user, "joined")
        return {"group": group["id"]}


@router.delete("/groups/{group_id}/members/{user_id}")
def remove_member(group_id: str, user_id: int, user=Depends(current_user)):
    with db() as con:
        group, role = member_of(con, group_id, user)
        need_doctor(group, role)
        con.execute("UPDATE members SET removed=1 WHERE group_id=? AND user_id=?", (group_id, user_id))
        log(con, group_id, user, "removed a member")
    return {"ok": True}


@router.post("/groups/{group_id}/close")
def close_group(group_id: str, user=Depends(current_user)):
    with db() as con:
        group, role = member_of(con, group_id, user)
        need_doctor(group, role)
        con.execute("UPDATE groups SET closed=1 WHERE id=?", (group_id,))
        log(con, group_id, user, "group closed")
    return {"ok": True}


@router.get("/groups/{group_id}/log")
def group_log(group_id: str, user=Depends(current_user)):
    with db() as con:
        group, role = member_of(con, group_id, user)
        if role != "doctor":
            raise HTTPException(403, "Only the doctor can see the access log")
        rows = con.execute("SELECT l.role, l.action, l.at, u.name FROM group_log l LEFT JOIN users u ON u.id=l.user_id "
                           "WHERE l.group_id=? ORDER BY l.n DESC LIMIT 100", (group_id,))
        return [dict(r) for r in rows]
