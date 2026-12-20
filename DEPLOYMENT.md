# Deployment Guide — CampusResolve (Free-Tier Stack)

This guide covers **$0 / free-tier** deployment options for both the original standalone demo and the upgraded multi-user platform on branch `feat/multi-user-platform`. **Do not push or deploy until you have reviewed local tests.**

---

## 1. Local Multi-User Stack (Zero Cold Starts — Recommended for Interviews)

```powershell
# Start PostgreSQL 16 + Spring Boot API + Python analyzer
docker compose up --build

# In terminal 2: Mobile-friendly Student Portal (http://localhost:8502)
.\run-portal.bat

# In terminal 3: Java Swing Desktop App (select "Connected Multi-User API Mode")
.\run.bat
```

No Docker? Run the Spring Boot API directly against local H2 (PostgreSQL mode):
```powershell
mvn -f backend-api\pom.xml spring-boot:run
```

---

## 2. Free-Tier Cloud Deployment (No Credit Card Required)

### A. PostgreSQL Database — Neon (or Supabase) Free Tier
1. Create a free PostgreSQL database on [https://neon.tech](https://neon.tech) or [https://supabase.com](https://supabase.com).
2. Copy the JDBC connection string, username, and password:
   - `SPRING_DATASOURCE_URL=jdbc:postgresql://<host>/campusresolve?sslmode=require`
   - `SPRING_DATASOURCE_USERNAME=<user>`
   - `SPRING_DATASOURCE_PASSWORD=<password>`
3. Flyway (`V1__init.sql`) automatically initializes tables and default SLA deadlines on first API boot.
4. *(Optional)* Migrate existing local SQLite data without deleting it:
   ```powershell
   python python/export_sqlite_to_pg.py --sqlite data/campusresolve.db --out exports/migrate_to_pg.sql
   ```
   Execute `exports/migrate_to_pg.sql` in your PostgreSQL SQL editor.

### B. Spring Boot REST API — Render Free Web Service
1. A Blueprint file (`render.yaml`) and multi-stage `backend-api/Dockerfile` (Java 21 + Python 3 + `scikit-learn`) are included.
2. Connect the GitHub repo on [https://render.com](https://render.com) → **New Web Service** (Free plan, Docker runtime).
3. Configure env vars in Render Dashboard (never commit secrets):
   - `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`
   - `CAMPUSRESOLVE_JWT_SECRET` (auto-generated ≥ 32 chars)
   - `CAMPUSRESOLVE_CORS_ORIGINS` (your Streamlit Cloud URL)
   - `CAMPUSRESOLVE_STORAGE_MODE=disabled` (recommended on Render free disk) **OR** `supabase` with `SUPABASE_URL`, `SUPABASE_SERVICE_KEY`, `SUPABASE_BUCKET`.

### C. Mobile-Friendly Student Portal — Streamlit Community Cloud (Free)
- Keep your existing standalone demo app pointed at `streamlit_app/app.py`.
- Deploy the **connected student portal** as a separate Streamlit Cloud app with main file path **`streamlit_app/portal_app.py`**.
- Add in Streamlit **Secrets**:
  ```toml
  CAMPUSRESOLVE_API_URL = "https://<your-render-api>.onrender.com"
  ```

### D. Optional Free Photo Evidence — Supabase Storage (1 GB Free)
1. Create a **private** bucket named `campusresolve-evidence` in Supabase Storage.
2. Set `CAMPUSRESOLVE_STORAGE_MODE=supabase`, `SUPABASE_URL`, and `SUPABASE_SERVICE_KEY` on your Spring Boot API.
3. Without these credentials, the API and both clients continue working cleanly with photo uploads disabled.

---

## 3. Offline Windows Desktop Packaging (Preserved)
```powershell
.\mvnw.cmd package
.\run.bat
```
Artifacts: `target\campus-resolve-1.0.0-shaded.jar`. Select **"Offline SQLite Demo Mode"** on the login screen for zero-config local demonstrations.
