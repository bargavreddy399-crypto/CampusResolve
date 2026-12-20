"""
One-way SQLite -> PostgreSQL migration SQL exporter (non-destructive).

Reads existing local `data/campusresolve.db` without modifying it and writes
idempotent PostgreSQL INSERT statements (`ON CONFLICT DO NOTHING`) to a `.sql`
file you can run against Neon, Supabase, or local Docker PostgreSQL.

Usage:
    python python/export_sqlite_to_pg.py --sqlite data/campusresolve.db --out exports/migrate_to_pg.sql
"""

from __future__ import annotations

import argparse
import sqlite3
from pathlib import Path


def sql_literal(val) -> str:
    if val is None:
        return "NULL"
    if isinstance(val, bool):
        return "TRUE" if val else "FALSE"
    if isinstance(val, (int, float)):
        return str(val)
    escaped = str(val).replace("'", "''")
    return f"'{escaped}'"


def export_db(sqlite_path: Path, out_path: Path) -> None:
    if not sqlite_path.exists():
        raise FileNotFoundError(f"SQLite database not found: {sqlite_path}")
    out_path.parent.mkdir(parents=True, exist_ok=True)

    conn = sqlite3.connect(sqlite_path)
    conn.row_factory = sqlite3.Row
    lines = [
        "-- Generated non-destructive migration from local SQLite to PostgreSQL",
        "BEGIN;",
        "",
    ]
    try:
        for row in conn.execute("SELECT * FROM users"):
            lines.append(
                "INSERT INTO users (user_id, full_name, role, department, password_hash, is_demo, created_at) VALUES ("
                f"{sql_literal(row['user_id'])}, {sql_literal(row['full_name'])}, {sql_literal(row['role'])}, "
                f"{sql_literal(row['department'])}, {sql_literal(row['password_hash'])}, "
                f"{sql_literal(bool(row['is_demo']))}, {sql_literal(row['created_at'])}"
                ") ON CONFLICT (user_id) DO NOTHING;"
            )
        lines.append("")

        for row in conn.execute("SELECT * FROM complaints"):
            due_offset = {"High": 24, "Medium": 72}.get(row["final_priority"], 168)
            lines.append(
                "INSERT INTO complaints (id, title, description, building, floor, room_number, location, "
                "submitted_at, submitted_by_user_id, category, suggested_priority, final_priority, "
                "priority_reason, priority_reviewed, status, assigned_to_user_id, resolution_remarks, "
                "duplicate_of_ids, max_similarity, due_at, resolved_at, confirmed_at, reopened_count, is_demo, updated_at) "
                "VALUES ("
                f"{sql_literal(row['id'])}, {sql_literal(row['title'])}, {sql_literal(row['description'])}, "
                f"{sql_literal(row['building'])}, {sql_literal(row['floor'])}, {sql_literal(row['room_number'])}, "
                f"{sql_literal(row['location'])}, {sql_literal(row['submitted_at'])}, "
                f"{sql_literal(row['submitted_by_user_id'] or 'STU-1001')}, {sql_literal(row['category'])}, "
                f"{sql_literal(row['suggested_priority'])}, {sql_literal(row['final_priority'])}, "
                f"{sql_literal(row['priority_reason'])}, {sql_literal(bool(row['priority_reviewed']))}, "
                f"{sql_literal(row['status'])}, {sql_literal(row['assigned_to_user_id'])}, "
                f"{sql_literal(row['resolution_remarks'] or '')}, {sql_literal(row['duplicate_of_ids'] or '')}, "
                f"{sql_literal(row['max_similarity'] or 0.0)}, "
                f"({sql_literal(row['submitted_at'])}::timestamp + INTERVAL '{due_offset} hours')::text, "
                f"{sql_literal(row['resolved_at'])}, NULL, 0, {sql_literal(bool(row['is_demo']))}, "
                f"{sql_literal(row['updated_at'])}"
                ") ON CONFLICT (id) DO NOTHING;"
            )
        lines.append("")

        for row in conn.execute("SELECT * FROM maintenance_assignments"):
            lines.append(
                "INSERT INTO maintenance_assignments (complaint_id, assigned_to_user_id, assigned_by_user_id, assigned_at, note, active) VALUES ("
                f"{sql_literal(row['complaint_id'])}, {sql_literal(row['assigned_to_user_id'])}, "
                f"{sql_literal(row['assigned_by_user_id'])}, {sql_literal(row['assigned_at'])}, "
                f"{sql_literal(row['note'] or '')}, {sql_literal(bool(row['active']))});"
            )
        lines.append("")

        for row in conn.execute("SELECT * FROM resolution_history"):
            lines.append(
                "INSERT INTO resolution_history (complaint_id, event_time, old_status, new_status, note, actor_user_id) VALUES ("
                f"{sql_literal(row['complaint_id'])}, {sql_literal(row['event_time'])}, "
                f"{sql_literal(row['old_status'])}, {sql_literal(row['new_status'])}, "
                f"{sql_literal(row['note'])}, {sql_literal(row['actor_user_id'])});"
            )
        lines.append("\nCOMMIT;")
    finally:
        conn.close()

    out_path.write_text("\n".join(lines), encoding="utf-8")
    print(f"Exported non-destructive PostgreSQL migration script to {out_path}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Export SQLite data to PostgreSQL SQL script.")
    parser.add_argument("--sqlite", default="data/campusresolve.db")
    parser.add_argument("--out", default="exports/migrate_to_pg.sql")
    args = parser.parse_args()
    export_db(Path(args.sqlite), Path(args.out))
