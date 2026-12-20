# CampusResolve — Smart Campus Issue Analysis System

**CampusResolve** is a multi-user campus maintenance complaint management system combining a **Java Swing + FlatLaf desktop application**, a **Spring Boot 3 REST API**, **Neon PostgreSQL (Flyway)**, a **shared Python TF-IDF issue analyzer**, and a **mobile-friendly Streamlit Student Portal**.

- **GitHub Repository:** https://github.com/bargavreddy399-crypto/CampusResolve
- **Working Branch:** `feat/multi-user-platform` (`main` preserves the original standalone release)
- **Live Backend API (Render Free + Neon PostgreSQL):** https://campusresolve-7s25.onrender.com/api/health
- **Original Standalone Demo:** `streamlit_app/app.py` (preserved untouched)
- **Connected Student Portal:** `streamlit_app/portal_app.py` (Streamlit Community Cloud ready)

---

## Key Features

- **Role-Based Authentication & Server-Side Authorization:** Stateless JWT (HMAC-SHA256), salted `PBKDF2WithHmacSHA256` hashing (120,000 iterations), rate-limited auth endpoints (`429`), strict ownership/IDOR checks (`401`/`403`), and production profile blocking demo accounts and weak passwords.
- **Complete Multi-User Complaint Lifecycle:**
  `Student registers/submits → Python categorizes, scores priority & flags duplicates → Admin reviews & assigns real Maintenance Staff → Staff updates Pending/Reopened → In Progress → Resolved with remarks → Student confirms Closed OR reopens with reason`.
- **Overdue SLA Detection:** Configurable `High` (`24h`), `Medium` (`72h`), and `Low` (`168h`) deadlines stored in `sla_config`; automatically flags past-due active tickets `OVERDUE`.
- **Dual-Mode Java Swing + FlatLaf Desktop App:**
  - **Connected Cloud API Mode:** Connects to Render/Neon or local Docker API with async `SwingWorker` requests, live KPIs, filters + Overdue filter, dynamic staff assignment (`/api/users/staff`), audit history timeline, SLA settings, and CSV export.
  - **Offline SQLite Demo Mode:** Zero-config local fallback preserved completely intact.
- **Transparent Python Issue Analysis (`python/analyzer.py`):** 8-category keyword classification, explainable priority rules with mandatory human review, and unigram+bigram TF-IDF cosine similarity duplicate detection boosted by building/location/category.
- **Optional Pluggable Photo Storage:** Supports `disabled` (default on Render free tier), `local` (dev/Docker), or optional free `supabase` Storage with magic-byte validation (JPEG/PNG/WebP, ≤ 3 MB, UUID keys, `nosniff`).
- **One-Time Production Account Provisioning:** `python/provision_user.py` (`.\provision-user.bat`) prompts passwords privately via `getpass` and outputs a gitignored SQL snippet with `is_demo = FALSE` (never prints passwords or hashes).

---

## Architecture

```mermaid
flowchart TB
    subgraph Clients["Clients Sharing Live Records"]
        PORTAL["Streamlit Student Portal<br/>streamlit_app/portal_app.py"]
        DESK["Java Swing + FlatLaf Desktop App<br/>(Connected Cloud API Mode)"]
        OFFLINE["Offline SQLite Demo Mode<br/>(Local Fallback Preserved)"]
    end

    subgraph Cloud["Render Free Docker Service"]
        API["Spring Boot 3 REST API<br/>(JWT · RBAC · Rate Limit · SLA)"]
        PY["python/cli.py → analyzer.py<br/>(Keywords + TF-IDF Cosine)"]
    end

    subgraph Data["Free-Tier Storage"]
        NEON[("Neon PostgreSQL<br/>(Flyway V1__init.sql)")]
        SUPA[("Optional Supabase Storage<br/>(Disabled by default)")]
    end

    PORTAL -- "HTTPS + Bearer JWT" --> API
    DESK -- "HTTPS + Bearer JWT" --> API
    DESK -. "Offline Fallback" .-> OFFLINE
    API --> PY
    API --> NEON
    API -. "Optional env vars" .-> SUPA
```

---

## Technology Stack

| Layer | Technology |
| --- | --- |
| Desktop Application | Java 21+ (verified on JDK 25.0.2), Java Swing, FlatLaf `3.5.4`, JDK `HttpClient` |
| Backend REST API | Spring Boot `3.4.3`, Spring Security, Spring Data JPA, Flyway, JJWT `0.12.6` |
| Databases | **Neon PostgreSQL** (cloud), PostgreSQL 16 (Docker), H2 `MODE=PostgreSQL` (local dev/tests), SQLite (offline desktop fallback) |
| Analysis & NLP | Python 3, `scikit-learn` TF-IDF & cosine similarity (with pure-Python fallback if Windows policy blocks compiled DLLs) |
| Student Portal & Demo | Streamlit, Pandas, Requests |
| Testing | JUnit 5, Spring Boot `MockMvc`, Python `unittest`, Streamlit `AppTest` |

---

## P + K + R Interview Summary

- **Problem:** Campus maintenance complaints get lost across email/chat/paper, duplicates waste technician effort, urgent hazards miss SLA deadlines, and students have no visibility or way to confirm/reopen fixes.
- **Knowledge & Engineering:** Shared **Spring Boot 3 + Neon PostgreSQL** backend serving both a **Java Swing + FlatLaf desktop app** and a **mobile-friendly Streamlit Student Portal**, secured with **stateless JWT**, **PBKDF2 hashing**, **rate limiting**, **RBAC/IDOR checks**, and a **hardened `prod` profile**. Reuses one explainable Python TF-IDF engine (`python/analyzer.py`) across cloud and offline modes.
- **Result:** Deployed backend running free on Render + Neon (`https://campusresolve-7s25.onrender.com/api/health`), preserving the original offline desktop app & standalone demo, backed by automated Java, Spring Boot, and Python test suites (zero paid APIs, zero fabricated metrics).

---

## Quick Start

```powershell
# 1. Provision first production ADMIN / MAINTENANCE_STAFF account privately
.\provision-user.bat

# 2. Run Java Swing Desktop App (choose Cloud API or Offline SQLite Mode)
.\run.bat

# 3. Run Connected Streamlit Student Portal locally
.\run-portal.bat

# 4. Run Original Standalone Demo
.\run-demo.bat

# 5. Run All Automated Tests
python -m unittest discover -s python/tests -v
.\mvnw.cmd test
mvn -f backend-api\pom.xml test
```

See [DEPLOYMENT.md](DEPLOYMENT.md) for Render, Neon, Streamlit Cloud secrets, CORS setup, free-tier limitations, and troubleshooting.
