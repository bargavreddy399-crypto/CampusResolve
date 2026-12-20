# CampusResolve — Smart Campus Issue Analysis System

CampusResolve is a **Java Swing + FlatLaf desktop application** with **role-based authentication**, integrated with a **Python issue-analysis engine** (transparent keyword categorization, explainable priority rules, and TF-IDF cosine-similarity duplicate detection), plus a **separate Streamlit online demonstration**.

> **Portfolio Positioning:** Built intentionally as a **Java desktop application** with local SQLite persistence (plus optional MySQL via environment variables) and a separate Python online demo — **not** a full-stack web app. Zero paid APIs, paid databases, or paid hosting are required.

---

## Real-World Problem Statement

Campuses often manage electrical, plumbing, network, cleanliness, hostel, and safety complaints through paper registers, emails, or chat groups. That creates four operational problems:
1. **Unstructured intake & delayed triage** — urgent safety hazards sit mixed with minor cosmetic issues.
2. **Duplicate complaints** — multiple students report the same leak or Wi-Fi outage, wasting technician time.
3. **Unclear ownership** — students cannot see whether a complaint was reviewed or assigned, and maintenance teams lack scoped work orders.
4. **No audit trail or hotspot analytics** — recurring building/category failures stay invisible to administrators.

CampusResolve solves this with a role-based desktop workflow, transparent Python triage suggestions (with mandatory human review), duplicate flagging (never auto-deleting), and live SQL-backed analytics.

---

## User Roles & Permissions

Authentication uses **PBKDF2WithHmacSHA256** (120,000 iterations, random 16-byte per-user salt, constant-time verification). Authorization is enforced in the **Java service layer** (`ComplaintService`), not just by hiding UI buttons.

| Role | Demo Account(s) (SYNTHETIC) | Password | Capabilities |
| --- | --- | --- | --- |
| **Student / Faculty** | `STU-1001` (Aarav Sharma)<br/>`FAC-2001` (Dr. Meera Nair) | `Student@123`<br/>`Faculty@123` | Submit complaints (building, floor, room), preview Python analysis, track **only their own** complaints, view status & resolution remarks. |
| **Administrator** | `ADMIN-01` (Priya Verma) | `Admin@123` | View all complaints & submitter identities, review/override Python priority (human review), inspect duplicates, assign Maintenance Staff, view live analytics, export CSV, configure settings & reset demo data. |
| **Maintenance Staff** | `STAFF-01` (Ramesh Kumar – Electrical)<br/>`STAFF-02` (Sunil Yadav – Plumbing)<br/>`STAFF-03` (Kiran Patel – Network) | `Staff@123` | View **only assigned** complaints, inspect descriptions & exact locations, update status (`Pending → In Progress → Resolved`), enter resolution remarks (required on resolve), record completion timestamps. |

---

## Complete Complaint Lifecycle

```mermaid
flowchart LR
    S["1. Student / Faculty<br/>Logs in & Submits Complaint<br/>(Building, Floor, Room)"] --> PY["2. Python Analysis<br/>Category, Priority Reason<br/>& Duplicate Scores"]
    PY --> A["3. Administrator Review<br/>Mandatory Human Review<br/>of Final Priority"]
    A --> AS["4. Assign Maintenance Staff<br/>Recorded in<br/>maintenance_assignments"]
    AS --> M["5. Maintenance Staff<br/>Pending → In Progress → Resolved<br/>+ Remarks & Timestamp"]
    M --> T["6. Student / Faculty Tracks<br/>Updated Status, Remarks<br/>& Full Audit Timeline"]
```

---

## System Architecture

```mermaid
flowchart TB
    subgraph Desktop["Java Swing + FlatLaf Desktop App"]
        LOGIN["LoginFrame (PBKDF2 Auth)"]
        PORTAL["Role-Aware MainFrame<br/>(Student / Admin / Staff Portals)"]
        SVC["AuthService & ComplaintService<br/>(RBAC Enforcement + SwingWorker)"]
        REPO["JDBC Repositories<br/>(Prepared Statements)"]
    end

    subgraph Engine["Shared Python Analysis Engine"]
        CLI["python/cli.py<br/>(UTF-8 JSON stdin/stdout)"]
        ANA["python/analyzer.py<br/>(Keywords + TF-IDF Cosine)"]
    end

    subgraph Storage["Persistence (Zero-Config Default)"]
        SQLITE[("SQLite<br/>data/campusresolve.db")]
        MYSQL[("Optional MySQL 8+<br/>via Env Vars")]
    end

    subgraph Demo["Separate Online Demo"]
        ST["Streamlit App<br/>streamlit_app/app.py"]
    end

    LOGIN --> PORTAL
    PORTAL --> SVC
    SVC -- "subprocess JSON" --> CLI
    CLI --> ANA
    SVC --> REPO
    REPO --> SQLITE
    REPO -. "CAMPUSRESOLVE_DB_TYPE=mysql" .-> MYSQL
    ST --> ANA
```

---

## Database Design

Schema files: [db/schema-sqlite.sql](db/schema-sqlite.sql) and [db/schema-mysql.sql](db/schema-mysql.sql).

| Table | Purpose & Key Relationships |
| --- | --- |
| `users` | `user_id` (PK), `full_name`, `role`, `department`, `password_hash` (salted PBKDF2), `is_demo`, `created_at`. |
| `complaints` | `id` (PK), `title`, `description`, `building`, `floor`, `room_number`, `location`, `submitted_by_user_id` (FK → `users`), `assigned_to_user_id` (FK → `users`), `category`, `suggested_priority`, `final_priority`, `priority_reason`, `priority_reviewed`, `status`, `resolution_remarks`, `duplicate_of_ids`, `max_similarity`, `resolved_at`, `is_demo`, `updated_at`. |
| `maintenance_assignments` | Tracks every assignment/re-assignment (`complaint_id` FK → `complaints`, `assigned_to_user_id` FK → `users`, `assigned_by_user_id` FK → `users`, `assigned_at`, `note`, `active`). |
| `resolution_history` | Immutable status/edit audit trail (`complaint_id` FK → `complaints`, `old_status`, `new_status`, `note`, `actor_user_id` FK → `users`, `event_time`). |
| `app_settings` | Persists Python executable path, similarity threshold, and timeout. |

**Safe Migrations & Backups:** When upgrading an existing SQLite database file, `DatabaseManager` automatically creates a timestamped backup (`data/campusresolve.db.bak-YYYYMMDD-HHmmss`) **before** applying non-destructive `ALTER TABLE` migrations, preserving existing complaints.

---

## P + K + R Interview Explanation

- **P — Problem:** Campus maintenance issues get lost across manual channels, duplicate reports waste technician effort, urgent safety hazards lack structured triage, and students/admins have no transparent resolution workflow.
- **K — Knowledge & Key Engineering Choices:**
  - **Java 21/25 + Swing + FlatLaf** for a clean multi-role desktop application with non-blocking `SwingWorker` execution.
  - **PBKDF2WithHmacSHA256** password hashing + **service-layer RBAC** (`ComplaintService`) enforcing ownership and allowed status transitions (`Pending → In Progress → Resolved`).
  - **SQLite + JDBC prepared statements** with automatic pre-migration backups, foreign keys, and optional MySQL configuration via environment variables.
  - **Java–Python JSON subprocess bridge** reusing a single `python/analyzer.py` engine across both the desktop app and the separate **Streamlit** online demo.
  - **Explainable ML/NLP:** Transparent keyword scoring across 8 categories + human-reviewed priority reasons + unigram/bigram **TF-IDF cosine similarity** boosted by building/location/category bonuses.
- **R — Result (Honest, Verified Output):** Delivered a working end-to-end desktop application packaged as a runnable shaded JAR (`target/campus-resolve-1.0.0-shaded.jar`), a separate Streamlit analysis & lifecycle demo, automated Java JUnit 5 and Python `unittest` suites covering auth, RBAC, lifecycle, migration, duplicates, persistence, and CSV export, and zero paid dependencies. *(No fabricated production accuracy or campus impact metrics are claimed.)*

---

## Technology Stack

- **Desktop UI:** Java 21+ (built/tested on JDK 25.0.2), Swing, FlatLaf `3.5.4`
- **Build & Packaging:** Maven Wrapper (`mvnw.cmd` / `mvnw`), `maven-shade-plugin`
- **Databases:** SQLite (`sqlite-jdbc 3.47.1.0`), optional MySQL 8+ (`mysql-connector-j 9.1.0`)
- **Serialization:** Jackson `2.18.2`
- **Python Analysis & Demo:** Python 3, `scikit-learn` (with pure-Python TF-IDF cosine fallback if OS policy blocks compiled DLLs), Streamlit, Pandas
- **Testing:** JUnit 5 (`5.11.4`), Python `unittest`, Streamlit `AppTest`

---

## Installation & Run Commands (Windows)

```powershell
# 1. Install Python dependencies
python -m pip install -r requirements.txt

# 2. Run the Java desktop application (builds JAR if missing)
.\run.bat

# Or launch directly from the packaged shaded JAR:
& "C:\Program Files\Java\jdk-25.0.2\bin\java.exe" -jar target\campus-resolve-1.0.0-shaded.jar

# 3. Run the separate Streamlit online demonstration
.\run-demo.bat
# or:
python -m streamlit run streamlit_app\app.py
```

### Automated Tests
```powershell
python -m unittest discover -s python/tests -v
.\mvnw.cmd test
```

### Optional MySQL Setup
Execute `db/schema-mysql.sql`, then set environment variables (see `.env.example`) before running `.\run.bat`:
```powershell
$env:CAMPUSRESOLVE_DB_TYPE="mysql"
$env:CAMPUSRESOLVE_MYSQL_URL="jdbc:mysql://localhost:3306/campusresolve?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$env:CAMPUSRESOLVE_MYSQL_USER="your_mysql_user"
$env:CAMPUSRESOLVE_MYSQL_PASSWORD="your_mysql_password"
.\run.bat
```

---

## Screenshots

No screenshots have been committed to this repository yet. After running `.\run.bat` and `.\run-demo.bat`, consider capturing and placing PNGs under `docs/screenshots/` for:
1. Login screen (`LoginFrame`) with clearly labeled synthetic demo accounts
2. Student / Faculty portal (Submit Complaint & My Complaints)
3. Administrator Dashboard, All Complaints, and Review & Assign screen
4. Maintenance Staff Assigned Tasks portal
5. Analytics page & Streamlit Online Analysis & Lifecycle Demo

---

## Deployment

See [DEPLOYMENT.md](DEPLOYMENT.md) for packaging the Windows desktop JAR and hosting the separate Streamlit online demonstration on **Streamlit Community Cloud** (free tier).

---

## Known Limitations

- **Single-campus demo accounts:** Default user accounts are clearly labeled synthetic demo accounts for testing and interviews; there is no self-registration or password-reset email workflow.
- **Keyword + TF-IDF rules:** Transparent and explainable, but not a fine-tuned deep-learning classifier — mandatory human review by an Administrator handles edge cases.
- **Windows DLL policy fallback:** If Windows Application Control blocks a compiled `scikit-learn` `.pyd` binary (`_target_encoder_fast`), `python/analyzer.py` transparently falls back to its built-in pure-Python TF-IDF + cosine engine with identical math and displays a warning. Linux / Streamlit Cloud runs `scikit-learn` directly.
- **Streamlit demo isolation:** The Streamlit app simulates the complaint lifecycle in browser session state using synthetic sample data; it is **not** a shared live campus complaint database.
- **Optional MySQL:** Schema and JDBC env-var support are included, though local verification ran against SQLite.
- **Harmless JDK 25 warning:** `sqlite-jdbc 3.47.1.0` logs `Use --enable-native-access=ALL-UNNAMED` on stderr under JDK 25 without affecting functionality.
- **Working directory:** Run the shaded JAR from the repository root (or via `run.bat`) so it locates `python\cli.py`.
