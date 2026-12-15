"""Accounts: phone + one-time code login, one role per account.

Prototype: no SMS is sent. The code is DEMO_OTP (default 123456). Real SMS and a doctor registry check come later.
Set CARELOOP_DEMO=0 to stop doctors being auto-verified; an admin then calls /api/auth/verify-doctor.
"""
import os
import secrets
import time
from typing import Literal

from fastapi import APIRouter, Depends, Header, HTTPException
from pydantic import BaseModel, Field

from db import db, digest, same

router = APIRouter(prefix="/api/auth", tags=["auth"])

Role = Literal["doctor", "patient", "pharmacy", "nurse", "caregiver"]
SESSION_DAYS = 14
MAX_TRIES = 5
LOCK_SECONDS = 600


def demo_otp() -> str:
    return os.environ.get("CARELOOP_DEMO_OTP", "123456")


def demo_mode() -> bool:
    return os.environ.get("CARELOOP_DEMO", "1") != "0"


class Login(BaseModel):
    phone: str = Field(pattern=r"^\+?\d{8,15}$")
    code: str = Field(pattern=r"^\d{6}$")
    role: Role | None = None
    name: str = Field(default="", max_length=80)
    reg_id: str = Field(default="", max_length=40)


def current_user(authorization: str | None = Header(default=None)):
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(401, "Sign in first")
    with db() as con:
        row = con.execute(
            "SELECT u.* FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.token_hash=? AND s.expires>?",
            (digest(authorization[7:]), time.time())).fetchone()
    if not row:
        raise HTTPException(401, "Your session ended. Sign in again")
    return dict(row)


def public(user):
    return {k: user[k] for k in ("id", "phone", "name", "role", "reg_id", "verified")}


@router.post("/login")
def login(body: Login):
    now = time.time()
    with db() as con:
        con.execute("BEGIN IMMEDIATE")
        tries = con.execute("SELECT * FROM otp_tries WHERE phone=?", (body.phone,)).fetchone()
        if tries and now - tries["since"] > LOCK_SECONDS:
            tries = None
        if tries and tries["attempts"] >= MAX_TRIES:
            raise HTTPException(429, "Too many wrong codes. Try again in a few minutes")
        if not same(digest("otp", body.code), digest("otp", demo_otp())):
            con.execute("INSERT INTO otp_tries(phone, attempts, since) VALUES(?,1,?) "
                        "ON CONFLICT(phone) DO UPDATE SET attempts=CASE WHEN ?-since>? THEN 1 ELSE attempts+1 END, "
                        "since=CASE WHEN ?-since>? THEN ? ELSE since END",
                        (body.phone, now, now, LOCK_SECONDS, now, LOCK_SECONDS, now))
            con.commit()
            raise HTTPException(403, "Wrong code")
        con.execute("DELETE FROM otp_tries WHERE phone=?", (body.phone,))
        user = con.execute("SELECT * FROM users WHERE phone=?", (body.phone,)).fetchone()
        if user is None:
            if not body.role:
                raise HTTPException(404, "New account: choose a role and enter your name")
            if not body.name.strip():
                raise HTTPException(422, "Enter your name")
            if body.role == "doctor" and not body.reg_id.strip():
                raise HTTPException(422, "Doctors must enter a registration number")
            verified = 1 if body.role != "doctor" or demo_mode() else 0
            cur = con.execute("INSERT INTO users(phone, name, role, reg_id, verified, created) VALUES(?,?,?,?,?,?)",
                              (body.phone, body.name.strip(), body.role, body.reg_id.strip(), verified, now))
            user = con.execute("SELECT * FROM users WHERE id=?", (cur.lastrowid,)).fetchone()
        elif body.role and body.role != user["role"]:
            raise HTTPException(403, f"This number is registered as {user['role']}")
        token = secrets.token_urlsafe(32)
        con.execute("INSERT INTO sessions VALUES(?,?,?)", (digest(token), user["id"], now + SESSION_DAYS * 86400))
        return {"token": token, "user": public(user)}


@router.get("/me")
def me(user=Depends(current_user)):
    return public(user)


@router.post("/logout")
def logout(authorization: str | None = Header(default=None), user=Depends(current_user)):
    with db() as con:
        con.execute("DELETE FROM sessions WHERE token_hash=?", (digest(authorization[7:]),))
    return {"ok": True}


@router.post("/verify-doctor/{user_id}")
def verify_doctor(user_id: int, x_admin: str | None = Header(default=None)):
    admin = os.environ.get("CARELOOP_ADMIN")
    if not admin or not same(x_admin, admin):
        raise HTTPException(403, "Not allowed")
    with db() as con:
        con.execute("UPDATE users SET verified=1 WHERE id=? AND role='doctor'", (user_id,))
    return {"ok": True}
