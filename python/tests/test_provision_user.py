"""Unit tests for the secure local production account provisioning utility."""

from __future__ import annotations

import base64
import hashlib
import sys
import tempfile
import unittest
from pathlib import Path

PROJECT_ROOT = Path(__file__).resolve().parent.parent.parent
if str(PROJECT_ROOT) not in sys.path:
    sys.path.insert(0, str(PROJECT_ROOT))

from python.provision_user import (  # noqa: E402
    ITERATIONS,
    hash_password_pbkdf2,
    validate_password,
    validate_user_id,
    write_provisioning_sql,
)


class TestProvisionUserUtility(unittest.TestCase):
    def test_blocks_reserved_demo_ids(self) -> None:
        for demo_id in ("ADMIN-01", "STU-1001", "FAC-2001", "STAFF-01", "STAFF-02", "STAFF-03"):
            ok, msg = validate_user_id(demo_id)
            self.assertFalse(ok, f"Expected {demo_id} to be blocked")
            self.assertIn("demo", msg.lower())

        ok, normalized = validate_user_id("admin-campus-01")
        self.assertTrue(ok)
        self.assertEqual(normalized, "ADMIN-CAMPUS-01")

    def test_blocks_demo_and_weak_passwords(self) -> None:
        for bad in ("Student@123", "Faculty@123", "Admin@123", "Staff@123", "short1!", "alllowercase1!", "NOUPPERCASE1!"):
            ok, _ = validate_password(bad)
            self.assertFalse(ok, f"Expected weak/demo password to be rejected: {bad}")

        ok, _ = validate_password("Campus#Prod2026!")
        self.assertTrue(ok)

    def test_hash_format_matches_java_password_hasher(self) -> None:
        pw = "Campus#Prod2026!"
        h1 = hash_password_pbkdf2(pw)
        h2 = hash_password_pbkdf2(pw)
        self.assertNotEqual(h1, h2)
        self.assertNotIn(pw, h1)

        parts = h1.split(":")
        self.assertEqual(len(parts), 3)
        self.assertEqual(int(parts[0]), ITERATIONS)
        salt = base64.b64decode(parts[1])
        expected = base64.b64decode(parts[2])
        self.assertEqual(len(salt), 16)
        self.assertEqual(len(expected), 32)

        recomputed = hashlib.pbkdf2_hmac("sha256", pw.encode("utf-8"), salt, ITERATIONS, dklen=32)
        self.assertEqual(expected, recomputed)

    def test_writes_gitignored_sql_without_plaintext_password_and_is_demo_false(self) -> None:
        pw = "Strong#Admin99!"
        with tempfile.TemporaryDirectory() as tmp:
            out = write_provisioning_sql(
                user_id="ADMIN-CAMPUS-01",
                full_name="O'Brien Admin",
                role="ADMIN",
                department="Facilities",
                plain_password=pw,
                out_dir=Path(tmp),
            )
            self.assertTrue(out.exists())
            sql = out.read_text(encoding="utf-8")
            self.assertNotIn(pw, sql)
            self.assertIn("'O''Brien Admin'", sql)
            self.assertIn("FALSE", sql)
            self.assertIn("ON CONFLICT (user_id) DO NOTHING", sql)


if __name__ == "__main__":
    unittest.main()
