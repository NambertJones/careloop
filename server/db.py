"""Shared SQLite access and the schema for accounts, care groups and group prescriptions."""
import hashlib
import hmac
import os
import sqlite3
import time
from contextlib import contextmanager
from pathlib import Path

HERE = Path(__file__).parent


def path() -> str:
    # Read on every call so tests can point each run at its own file.
    return os.environ.get("CARELOOP_DB", str(HERE / "careloop.db"))


@contextmanager
def db():
    con = sqlite3.connect(path())
    con.row_factory = sqlite3.Row
    try:
        with con:
            yield con
    finally:
        con.close()


def init():
    with db() as con:
        con.executescript("""
        CREATE TABLE IF NOT EXISTS users(id INTEGER PRIMARY KEY, phone TEXT UNIQUE, name TEXT, role TEXT,
            reg_id TEXT, verified INTEGER DEFAULT 0, created REAL);
        CREATE TABLE IF NOT EXISTS otp_tries(phone TEXT PRIMARY KEY, attempts INTEGER DEFAULT 0, since REAL);
        CREATE TABLE IF NOT EXISTS sessions(token_hash TEXT PRIMARY KEY, user_id INTEGER, expires REAL);
        CREATE TABLE IF NOT EXISTS groups(id TEXT PRIMARY KEY, name TEXT, patient_name TEXT, doctor_id INTEGER,
            created REAL, closed INTEGER DEFAULT 0);
        CREATE TABLE IF NOT EXISTS members(group_id TEXT, user_id INTEGER, role TEXT, joined REAL, removed INTEGER DEFAULT 0,
            PRIMARY KEY(group_id, user_id));
        CREATE TABLE IF NOT EXISTS invites(id TEXT PRIMARY KEY, group_id TEXT, role TEXT, created_by INTEGER,
            expires REAL, used_by INTEGER);
        CREATE TABLE IF NOT EXISTS prescriptions(id TEXT PRIMARY KEY, group_id TEXT, sealed TEXT, created REAL);
        CREATE TABLE IF NOT EXISTS rx_events(n INTEGER PRIMARY KEY, group_id TEXT, rx_id TEXT, user_id INTEGER, role TEXT,
            item TEXT, status TEXT, slot TEXT, note TEXT, at REAL);
        CREATE TABLE IF NOT EXISTS group_log(n INTEGER PRIMARY KEY, group_id TEXT, user_id INTEGER, role TEXT,
            action TEXT, at REAL);
        """)


def digest(*parts: str) -> str:
    return hashlib.sha256(":".join(parts).encode()).hexdigest()


def same(a, b) -> bool:
    return a is not None and hmac.compare_digest(a, b)


def log(con, group_id, user, action):
    con.execute("INSERT INTO group_log(group_id, user_id, role, action, at) VALUES(?,?,?,?,?)",
                (group_id, user["id"] if user else None, user["role"] if user else "", action, time.time()))
