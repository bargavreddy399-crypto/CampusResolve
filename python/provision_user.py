"""
CampusResolve — Secure Local Production Account Provisioning Utility.

Creates idempotent PostgreSQL INSERT statements for the initial ADMIN and
MAINTENANCE_STAFF accounts using the exact PBKDF2WithHmacSHA256 format expected
by Java's PasswordHasher (120000:<saltBase64>:<hashBase64>).

Security guarantees:
- Standard library only (no external packages required).
- Prompts for passwords privately via getpass (never echoed, never via CLI flags).
- Rejects known demo/weak passwords and enforces strong password rules.
- NEVER prints passwords or password hashes to stdout/stderr/logs.
- Writes SQL strictly to a gitignored file under `exports/` (never committed).
- Always sets `is_demo = FALSE` so production accounts work with block-demo-login=true.

Usage (interactive):
    python python/provision_user.py
"""

from __future__ import annotations

import argparse
import base64
import getpass
import hashlib
import os
import re
from datetime import datetime
from pathlib import Path
from typing import Tuple

ITERATIONS = 120_000
SALT_BYTES = 16
KEY_BYTES = 32
ALLOWED_ROLES = ("ADMIN", "MAINTENANCE_STAFF", "STUDENT_FACULTY")
USER_ID_RE = re.compile(r"^[A-Za-z0-9_-]{4,32}$")
KNOWN_BLOCKED_PASSWORDS = frozenset({
    "student@123",
    "faculty@123",
    "admin@123",
    "staff@123",
    "password",
    "password123",
    "password@123",
    "12345678",
    "1234567890",
    "qwerty@123",
    "admin@1234",
})


def validate_user_id(user_id: str) -> Tuple[bool, str]:
    uid = (user_id or "").strip().upper()
    if not USER_ID_RE.match(uid):
        return False, "User ID must be 4-32 characters using only letters, digits, '-' or '_'."
    if uid in {"ADMIN-01", "STU-1001", "FAC-2001", "STAFF-01", "STAFF-02", "STAFF-03"}:
        return False, f"'{uid}' is a reserved synthetic demo ID. Choose a distinct production ID (e.g., ADMIN-CAMPUS-01)."
    return True, uid


def validate_password(password: str) -> Tuple[bool, str]:
    if not password:
        return False, "Password must not be empty."
    if password.lower() in KNOWN_BLOCKED_PASSWORDS:
        return False, "Known demo or weak passwords are blocked in production."
    if len(password) < 10:
        return False, "Password must be at least 10 characters long."
    if not re.search(r"[A-Z]", password):
        return False, "Password must contain at least one uppercase letter."
    if not re.search(r"[a-z]", password):
        return False, "Password must contain at least one lowercase letter."
    if not re.search(r"\d", password):
        return False, "Password must contain at least one digit."
    if not re.search(r"[^A-Za-z0-9]", password):
        return False, "Password must contain at least one special character."
    return True, ""


def hash_password_pbkdf2(plain_password: str) -> str:
    """Exact match for com.campusresolve.api.security.PasswordHasher."""
    ok, msg = validate_password(plain_password)
    if not ok:
        raise ValueError(msg)
    salt = os.urandom(SALT_BYTES)
    derived = hashlib.pbkdf2_hmac("sha256", plain_password.encode("utf-8"), salt, ITERATIONS, dklen=KEY_BYTES)
    salt_b64 = base64.b64encode(salt).decode("ascii")
    hash_b64 = base64.b64encode(derived).decode("ascii")
    return f"{ITERATIONS}:{salt_b64}:{hash_b64}"


def _sql_lit(value: str) -> str:
    return "'" + value.replace("'", "''") + "'"


def build_insert_sql(user_id: str, full_name: str, role: str, department: str, password_hash: str) -> str:
    ok, uid_or_err = validate_user_id(user_id)
    if not ok:
        raise ValueError(uid_or_err)
    norm_role = role.strip().upper()
    if norm_role not in ALLOWED_ROLES:
        raise ValueError(f"Role must be one of: {', '.join(ALLOWED_ROLES)}")
    name_clean = full_name.strip()
    if len(name_clean) < 2:
        raise ValueError("Full name must be at least 2 characters.")
    dept_clean = department.strip()
    if len(dept_clean) < 2:
        raise ValueError("Department must be at least 2 characters.")

    ts = datetime.now().strftime("%Y-%m-%dT%H:%M:%S")
    return (
        "-- CampusResolve production account provisioning (generated locally; delete after executing)\n"
        "INSERT INTO users (user_id, full_name, role, department, password_hash, is_demo, created_at)\n"
        "VALUES (\n"
        f"    {_sql_lit(uid_or_err)},\n"
        f"    {_sql_lit(name_clean)},\n"
        f"    {_sql_lit(norm_role)},\n"
        f"    {_sql_lit(dept_clean)},\n"
        f"    {_sql_lit(password_hash)},\n"
        "    FALSE,\n"
        f"    {_sql_lit(ts)}\n"
        ")\n"
        "ON CONFLICT (user_id) DO NOTHING;\n"
    )


def write_provisioning_sql(user_id: str, full_name: str, role: str, department: str,
                           plain_password: str, out_dir: Path = Path("exports")) -> Path:
    uid_ok, uid_or_err = validate_user_id(user_id)
    if not uid_ok:
        raise ValueError(uid_or_err)
    pw_hash = hash_password_pbkdf2(plain_password)
    sql = build_insert_sql(uid_or_err, full_name, role, department, pw_hash)

    out_dir.mkdir(parents=True, exist_ok=True)
    out_path = out_dir / f"provision_{uid_or_err.lower()}.sql"
    out_path.write_text(sql, encoding="utf-8")
    try:
        os.chmod(out_path, 0o600)
    except OSError:
        pass
    return out_path


def main() -> None:
    parser = argparse.ArgumentParser(
        description="Securely generate a gitignored SQL script for a production CampusResolve account."
    )
    parser.add_argument("--out-dir", default="exports", help="Output directory (default: exports/, gitignored).")
    args = parser.parse_args()

    print("CampusResolve — Secure Account Provisioning Utility")
    print("Note: Passwords are entered privately and NEVER printed to the terminal.\n")

    while True:
        user_id_raw = input("Account ID (e.g., ADMIN-CAMPUS-01 or STAFF-ELEC-01): ")
        ok, res = validate_user_id(user_id_raw)
        if ok:
            user_id = res
            break
        print(f"  Error: {res}")

    full_name = input("Full Name: ").strip()
    department = input("Department (e.g., Campus Administration / Electrical): ").strip()

    while True:
        role = input(f"Role {ALLOWED_ROLES}: ").strip().upper()
        if role in ALLOWED_ROLES:
            break
        print(f"  Error: Choose one of {', '.join(ALLOWED_ROLES)}")

    while True:
        pw1 = getpass.getpass("New Password (hidden, min 10 chars, upper/lower/digit/symbol): ")
        ok, err = validate_password(pw1)
        if not ok:
            print(f"  Error: {err}")
            continue
        pw2 = getpass.getpass("Confirm Password (hidden): ")
        if pw1 != pw2:
            print("  Error: Passwords do not match. Please try again.")
            continue
        break

    out_path = write_provisioning_sql(user_id, full_name, role, department, pw1, Path(args.out_dir))
    print(f"\nSuccess! Provisioning SQL written privately to: {out_path.resolve()}")
    print("Next steps:")
    print("  1. Open your Neon SQL Editor and execute the contents of that file once.")
    print("  2. Verify the account row exists (is_demo = false).")
    print("  3. DELETE the generated .sql file immediately afterwards.")
    print("  (Neither the password nor the hash was printed to this console.)")


if __name__ == "__main__":
    main()
