# CampusResolve — Smart Campus Issue Analysis System (Multi-User Platform)

CampusResolve is a **multi-user campus maintenance complaint management system** combining:
1. A **Java Swing + FlatLaf Desktop Application** (`Offline SQLite Demo Mode` + `Connected API Mode` for Admin, Staff, and Students)
2. A **shared Spring Boot 3 REST API** (`backend-api/`) backed by **PostgreSQL + Flyway** (with zero-config H2 PostgreSQL-mode default for local dev & tests)
3. A **shared Python analysis engine** (`python/analyzer.py`) — transparent keyword categorization, explainable priority rules, and TF-IDF cosine-similarity duplicate detection
4. A **mobile-friendly Streamlit Student Portal** (`streamlit_app/portal_app.py`) connecting to the shared API via JWT
5. The **existing standalone Streamlit Online Demo** (`streamlit_app/app.py`) — preserved untouched

---

## Real-World Problem Statement

Campus maintenance workflows fail when complaints arrive through disconnected channels (paper registers, email, chat): urgent safety hazards get buried, duplicate reports flood technicians, students have zero visibility into fixes or SLA delays, and administrators lack audit history or hotspot analytics.

---

## Complete Multi-User Architecture

```mermaid
flowchart TB
    subgraph Clients["Clients Sharing Live Records"]
        PORTAL["Mobile-Friendly Student Portal<br/>streamlit_app/portal_app.py"]
        DESK["Java Swing + FlatLaf Desktop App<br/>(Connected API Mode)"]
        SQLITE_MODE["Desktop Offline Fallback<br/>(Local SQLite Demo Mode)"]
    end

    subgraph API["Spring Boot 3 REST API (backend-api/)"]
        SEC["Spring Security + Stateless JWT<br/>(PBKDF2 Hashing + RBAC + IDOR Guards)"]
        WF["Complaint Workflow + SLA Engine<br/>(Confirm / Reopen / Overdue)"]
        PY["python/cli.py → analyzer.py<br/>(Keywords + TF-IDF Cosine)"]
        PHOTO["PhotoStorageService<br/>(Disabled | Local | Supabase Free)"]
    end

    subgraph Data["Persistence"]
        PG[("PostgreSQL 16+ (Flyway V1__init.sql)<br/>Neon / Supabase / Docker")]
        OBJ[("Optional Free Photo Bucket<br/>(Supabase Storage 1 GB)")]
    end

    PORTAL -- "HTTPS + Bearer JWT" --> SEC
    DESK -- "HTTPS + Bearer JWT" --> SEC
    DESK -. "Offline Fallback" .-> SQLITE_MODE
    SEC --> WF
    WF --> PY
    WF --> PG
    WF --> PHOTO
    PHOTO -. "Optional env vars" .-> OBJ
```

---

## Complete Multi-User Lifecycle

```mermaid
flowchart LR
    S["1. Student / Faculty<br/>Login & Submit<br/>(Building, Floor, Room)"] --> PY["2. Python Analysis<br/>Category, Priority Reason,<br/>Duplicates & SLA due_at"]
    PY --> A["3. Admin Review<br/>Confirm Priority &<br/>Assign Staff"]
    A --> M["4. Maintenance Staff<br/>Pending → In Progress → Resolved<br/>+ Remarks & Timestamp"]
    M --> C["5. Student Confirms<br/>→ Closed"]
    M --> R["5b. Student Reopens<br/>→ Reopened (+ Reason)<br/>Fresh SLA Deadline"]
    R --> M
```

**Overdue Detection:** Each complaint receives a `due_at` deadline from configurable `sla_config` (default: `High = 24h`, `Medium = 72h`, `Low = 168h`). Any non-terminal complaint (`Pending`, `In Progress`, `Reopened`) past `due_at` is automatically flagged `overdue: true`.

---

## User Roles & Demo Accounts (SYNTHETIC ONLY)

| Role | Demo Account(s) | Password | Allowed Actions |
| --- | --- | --- | --- |
| **Student / Faculty** | `STU-1001`, `FAC-2001` | `Student@123`, `Faculty@123` | Submit complaints, upload optional photo (if enabled), view **only own** complaints, **Confirm Resolved → Closed**, **Reopen with reason**. |
| **Administrator** | `ADMIN-01` | `Admin@123` | View all complaints & overdue alerts, review/finalize priority, assign maintenance staff, manage SLA deadlines, view analytics, export CSV. |
| **Maintenance Staff** | `STAFF-01`, `STAFF-02`, `STAFF-03` | `Staff@123` | View **only assigned** complaints, update `Pending / Reopened → In Progress → Resolved` with required resolution remarks. |

All passwords are stored as salted **PBKDF2-HMAC-SHA256** hashes (`120,000` iterations, constant-time comparison). Authorization is enforced **server-side** in both Spring Security / `ComplaintWorkflowService` (API) and `ComplaintService` (offline desktop mode).

---

## Database Design (PostgreSQL v3 / Flyway + SQLite v2 Fallback)

- Flyway migration: [backend-api/src/main/resources/db/migration/V1__init.sql](backend-api/src/main/resources/db/migration/V1__init.sql)
- Reference PostgreSQL schema: [db/schema-postgresql.sql](db/schema-postgresql.sql)
- Offline SQLite schema: [db/schema-sqlite.sql](db/schema-sqlite.sql)
- Non-destructive SQLite → PostgreSQL exporter: [python/export_sqlite_to_pg.py](python/export_sqlite_to_pg.py)

Tables: `users`, `sla_config`, `complaints` (with `due_at`, `confirmed_at`, `reopened_count`), `maintenance_assignments`, `resolution_history`, `complaint_attachments`.

---

## P + K + R Interview Explanation

- **P — Problem:** Campuses lose track of urgent maintenance issues, suffer duplicate complaints, miss deadlines without SLA visibility, and lack student confirmation before closing tickets.
- **K — Knowledge & Engineering:**
  - **Multi-client architecture:** Shared **Spring Boot 3 REST API** + **PostgreSQL/Flyway** serving both a **mobile-friendly Streamlit Student Portal** and the **Java Swing + FlatLaf Desktop App** (with zero-config offline SQLite fallback).
  - **Security:** Stateless signed **JWT**, salted **PBKDF2-HMAC-SHA256** hashing, server-side RBAC & IDOR prevention (`401`/`403`), forced `STUDENT_FACULTY` role on self-registration, magic-byte validation for optional photos (`nosniff`, UUID keys, 3 MB limit).
  - **Workflow & SLA:** Configurable deadlines (`High 24h / Medium 72h / Low 168h`), overdue flagging, resolution confirmation (`Closed`), and reopening (`Reopened` + audit trail).
  - **Explainable Analysis:** Single shared Python engine (`python/analyzer.py`) with keyword classification, mandatory human priority review, and TF-IDF cosine similarity duplicate detection.
- **R — Result (Honest, Verified Locally):** All three automated test suites pass (15 desktop JUnit 5 tests, 5 Spring Boot `MockMvc` security/lifecycle integration tests, 15 Python `unittest` tests) with zero paid services or fabricated metrics.

---

## Local Run Commands (Windows)

```powershell
# 1. Start Offline SQLite Desktop App (zero-config fallback)
.\run.bat

# 2. Start Shared Multi-User Stack (PostgreSQL 16 + Spring Boot API) via Docker Compose
docker compose up --build

# Or run the Spring Boot API locally without Docker (H2 PostgreSQL-compatibility mode):
mvn -f backend-api\pom.xml spring-boot:run

# 3. Start Mobile-Friendly Connected Student Portal (requires API running on :8080)
.\run-portal.bat

# 4. Existing Standalone Demo (unchanged from main branch)
.\run-demo.bat

# 5. Export existing SQLite data to PostgreSQL SQL (non-destructive)
python python/export_sqlite_to_pg.py --sqlite data/campusresolve.db --out exports/migrate_to_pg.sql
```

### Automated Tests
```powershell
python -m unittest discover -s python/tests -v
.\mvnw.cmd test
# Spring Boot API integration tests (requires Maven):
mvn -f backend-api\pom.xml test
```

---

## Free-Tier Deployment Guide

See [DEPLOYMENT.md](DEPLOYMENT.md) for step-by-step free-tier deployment using **Neon/Supabase PostgreSQL + Render Free Web Service (`render.yaml`) + Streamlit Community Cloud**. No credit card or paid APIs required.

---

## Known Limitations

- **Free-tier cold starts:** Render Free Web Services sleep after idle time (~30–60s first request); Supabase Free pauses after 7 days of inactivity. Local `docker compose up` has zero cold starts.
- **Ephemeral cloud disk:** Render's free filesystem is wiped on restart, so cloud photo persistence requires optional free **Supabase Storage** (`CAMPUSRESOLVE_STORAGE_MODE=supabase`). Without Supabase credentials, the app runs normally with photo uploads disabled (or local disk in Docker/dev).
- **Windows DLL policy fallback:** On Windows hosts where Application Control blocks `scikit-learn`'s `_target_encoder_fast.pyd`, `python/analyzer.py` transparently falls back to its built-in pure-Python TF-IDF cosine engine.
- **Not tested against live Neon/Supabase/Render yet:** This branch is verified locally against H2 PostgreSQL mode and SQLite before pushing/deploying.
- **Harmless JDK 25 warnings:** `sqlite-jdbc` and embedded Tomcat emit `--enable-native-access` warnings on stderr under JDK 25 without affecting functionality.
