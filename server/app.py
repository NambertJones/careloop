"""CareLoop link server.

It stores encrypted prescriptions it cannot read, hands them out after a one-time code, and keeps per-item
status. The decryption key lives in the link's #fragment, which browsers never send here.
"""
import hashlib
import hmac
import os
import secrets
import sqlite3
import time
from contextlib import contextmanager
from pathlib import Path
from typing import Literal

from fastapi import FastAPI, Header, HTTPException
from fastapi.responses import FileResponse
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field

HERE = Path(__file__).parent
DB = os.environ.get("CARELOOP_DB", str(HERE / "careloop.db"))
MAX_ATTEMPTS = 5
ROLES = ("patient", "pharmacy", "nurse", "caregiver")
Role = Literal["patient", "pharmacy", "nurse", "caregiver"]
# What each role may record. Everything else is read-only.
ALLOWED = {
    "pharmacy": {"dispensed", "out_of_stock", "substitute", "pending"},
    "nurse": {"given"},
    "patient": {"taken", "missed"},
    "caregiver": set(),
}

import auth
import demo
import db as accounts_db
import groups
import prescriptions

app = FastAPI(title="CareLoop", docs_url=None, redoc_url=None, openapi_url=None)
accounts_db.init()
for _module in (auth, demo, groups, prescriptions):
    app.include_router(_module.router)


@contextmanager
def db():
    con = sqlite3.connect(DB)
    con.row_factory = sqlite3.Row
    try:
        with con:
            yield con
    finally:
        con.close()


with db() as _c:
    _c.executescript("""
    CREATE TABLE IF NOT EXISTS cases(id TEXT PRIMARY KEY, doctor_hash TEXT, sealed TEXT, created REAL, expires REAL);
    CREATE TABLE IF NOT EXISTS links(id TEXT PRIMARY KEY, case_id TEXT, role TEXT, code_hash TEXT, attempts INTEGER DEFAULT 0, session_hash TEXT);
    CREATE TABLE IF NOT EXISTS events(n INTEGER PRIMARY KEY, case_id TEXT, role TEXT, item TEXT, status TEXT, slot TEXT, note TEXT, at REAL);
    CREATE TABLE IF NOT EXISTS log(n INTEGER PRIMARY KEY, case_id TEXT, role TEXT, action TEXT, at REAL);
    """)


def digest(*parts: str) -> str:
    return hashlib.sha256(":".join(parts).encode()).hexdigest()


def same(a: str | None, b: str) -> bool:
    return a is not None and hmac.compare_digest(a, b)


def log(con, case_id, role, action):
    con.execute("INSERT INTO log(case_id, role, action, at) VALUES(?,?,?,?)", (case_id, role, action, time.time()))


def bearer(authorization: str | None) -> str:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(401, "Open the link and enter the code first")
    return authorization[7:]


def live_case(con, case_id):
    case = con.execute("SELECT * FROM cases WHERE id=?", (case_id,)).fetchone()
    if not case:
        raise HTTPException(404, "This link does not exist")
    if case["expires"] < time.time():
        raise HTTPException(410, "This link has expired. Ask the doctor for a new one")
    return case


def events(con, case_id):
    rows = con.execute("SELECT role, item, status, slot, note, at FROM events WHERE case_id=? ORDER BY n", (case_id,))
    return [dict(r) for r in rows]


def new_code(con, link_id) -> str:
    code = f"{secrets.randbelow(1_000_000):06d}"
    con.execute("UPDATE links SET code_hash=?, attempts=0 WHERE id=?", (digest(link_id, code), link_id))
    return code


class NewCase(BaseModel):
    sealed: str = Field(min_length=20, max_length=200_000, pattern=r"^[A-Za-z0-9_-]+$")
    roles: list[Role] = list(ROLES)
    hours: int = Field(default=72, ge=1, le=24 * 60)


class Unlock(BaseModel):
    code: str = Field(pattern=r"^\d{6}$")


class NewEvent(BaseModel):
    item: str = Field(min_length=1, max_length=20)
    status: str = Field(max_length=20)
    slot: str = Field(default="", max_length=30)
    # Free text such as a substitute's name, encrypted in the browser with the link key.
    note: str = Field(default="", max_length=2000, pattern=r"^[A-Za-z0-9_-]*$")


@app.post("/api/cases")
def create_case(body: NewCase):
    case_id, token, now = secrets.token_urlsafe(9), secrets.token_urlsafe(24), time.time()
    links = []
    with db() as con:
        con.execute("INSERT INTO cases VALUES(?,?,?,?,?)", (case_id, digest(token), body.sealed, now, now + body.hours * 3600))
        for role in dict.fromkeys(body.roles):
            link_id = secrets.token_urlsafe(9)
            con.execute("INSERT INTO links(id, case_id, role) VALUES(?,?,?)", (link_id, case_id, role))
            links.append({"id": link_id, "role": role, "code": new_code(con, link_id)})
        log(con, case_id, "doctor", "shared")
    return {"case": case_id, "token": token, "links": links, "expires": now + body.hours * 3600}


def doctor_case(con, case_id, authorization):
    case = live_case(con, case_id)
    if not same(case["doctor_hash"], digest(bearer(authorization))):
        raise HTTPException(403, "Not allowed")
    return case


@app.get("/api/cases/{case_id}")
def case_status(case_id: str, authorization: str | None = Header(default=None)):
    with db() as con:
        doctor_case(con, case_id, authorization)
        rows = con.execute("SELECT role, action, at FROM log WHERE case_id=? ORDER BY n DESC LIMIT 100", (case_id,))
        return {"events": events(con, case_id), "log": [dict(r) for r in rows]}


@app.post("/api/cases/{case_id}/links/{link_id}/code")
def reissue(case_id: str, link_id: str, authorization: str | None = Header(default=None)):
    """A code works once. The doctor can issue another, which also signs out the previous device."""
    with db() as con:
        doctor_case(con, case_id, authorization)
        link = con.execute("SELECT * FROM links WHERE id=? AND case_id=?", (link_id, case_id)).fetchone()
        if not link:
            raise HTTPException(404, "This link does not exist")
        con.execute("UPDATE links SET session_hash=NULL WHERE id=?", (link_id,))
        log(con, case_id, link["role"], "new code issued")
        return {"code": new_code(con, link_id)}


@app.post("/api/links/{link_id}/unlock")
def unlock(link_id: str, body: Unlock):
    error = None
    with db() as con:
        con.execute("BEGIN IMMEDIATE")
        link = con.execute("SELECT * FROM links WHERE id=?", (link_id,)).fetchone()
        if not link:
            raise HTTPException(404, "This link does not exist")
        case = live_case(con, link["case_id"])
        if link["code_hash"] is None:
            error = HTTPException(409, "This code was already used. Ask the doctor for a new one")
        elif link["attempts"] >= MAX_ATTEMPTS:
            error = HTTPException(429, "Too many wrong codes. Ask the doctor for a new one")
        elif not same(link["code_hash"], digest(link_id, body.code)):
            con.execute("UPDATE links SET attempts=attempts+1 WHERE id=?", (link_id,))
            log(con, case["id"], link["role"], "wrong code")
            error = HTTPException(403, f"Wrong code. {MAX_ATTEMPTS - link['attempts'] - 1} tries left")
        else:
            session = secrets.token_urlsafe(24)
            con.execute("UPDATE links SET code_hash=NULL, session_hash=? WHERE id=?", (digest(session), link_id))
            log(con, case["id"], link["role"], "opened")
            return {"session": session, "role": link["role"], "sealed": case["sealed"], "expires": case["expires"],
                    "events": events(con, case["id"])}
    raise error  # after the transaction commits, so the failed attempt is counted


def open_link(con, link_id, authorization):
    link = con.execute("SELECT * FROM links WHERE id=?", (link_id,)).fetchone()
    if not link or not same(link["session_hash"], digest(bearer(authorization))):
        raise HTTPException(401, "Open the link and enter the code first")
    return link, live_case(con, link["case_id"])


@app.get("/api/links/{link_id}")
def read_link(link_id: str, authorization: str | None = Header(default=None)):
    with db() as con:
        link, case = open_link(con, link_id, authorization)
        return {"role": link["role"], "sealed": case["sealed"], "expires": case["expires"], "events": events(con, case["id"])}


@app.post("/api/links/{link_id}/events")
def add_event(link_id: str, body: NewEvent, authorization: str | None = Header(default=None)):
    with db() as con:
        link, case = open_link(con, link_id, authorization)
        if body.status not in ALLOWED[link["role"]]:
            raise HTTPException(403, "This link cannot record that")
        con.execute("BEGIN IMMEDIATE")
        # A dose is recorded once per slot, so a double tap or two nurses cannot log it twice.
        if body.slot and con.execute(
            "SELECT 1 FROM events WHERE case_id=? AND role=? AND item=? AND slot=? AND status=?",
            (case["id"], link["role"], body.item, body.slot, body.status),
        ).fetchone():
            return {"events": events(con, case["id"])}
        con.execute("INSERT INTO events(case_id, role, item, status, slot, note, at) VALUES(?,?,?,?,?,?,?)",
                    (case["id"], link["role"], body.item, body.status, body.slot, body.note, time.time()))
        log(con, case["id"], link["role"], body.status.replace("_", " "))
        return {"events": events(con, case["id"])}


@app.middleware("http")
async def headers(request, call_next):
    response = await call_next(request)
    response.headers["Cache-Control"] = "no-store"
    response.headers["Referrer-Policy"] = "no-referrer"
    response.headers["X-Content-Type-Options"] = "nosniff"
    response.headers["X-Frame-Options"] = "DENY"
    response.headers["Content-Security-Policy"] = (
        "default-src 'none'; script-src 'self'; style-src 'self'; connect-src 'self'; img-src 'self'; base-uri 'none'; form-action 'none'")
    return response


@app.get("/l/{link_id}")
def page(link_id: str):
    return FileResponse(HERE / "web" / "index.html")


@app.get("/")
@app.get("/app")
@app.get("/join/{invite_id}")
def portal(invite_id: str = ""):
    """Accounts portal: login, care groups, prescriptions. Separate from the one-time-code pages above."""
    return FileResponse(HERE / "web" / "portal" / "index.html")


@app.get("/health")
def health():
    return {"ok": True}


app.mount("/web", StaticFiles(directory=HERE / "web"), name="web")
