# Deployment Guide — CampusResolve (Free-Tier Stack)

This guide covers **$0 / free-tier** deployment (no credit card required) on branch `feat/multi-user-platform`, keeping the original `main` demo intact.

---

## Live Services & URLs

| Service | Status / URL |
| --- | --- |
| **GitHub Repository** | https://github.com/bargavreddy399-crypto/CampusResolve (`feat/multi-user-platform`) |
| **Backend API (Render Free + Neon PostgreSQL)** | https://campusresolve-7s25.onrender.com (`/api/health`) |
| **Standalone Demo (Original)** | `streamlit_app/app.py` (untouched on `main` & `feat/multi-user-platform`) |
| **Mobile Student Portal (Connected)** | Deploy `streamlit_app/portal_app.py` on Streamlit Community Cloud (instructions below) |

---

## 1. Secure Production Account Provisioning (One-Time, Local)

Because `SPRING_PROFILES_ACTIVE=prod` disables demo seeding and `/api/auth/register` strictly creates `STUDENT_FACULTY` accounts only, create your initial `ADMIN` and `MAINTENANCE_STAFF` accounts privately from your machine:

```powershell
# Interactive hidden password prompt (PBKDF2-HMAC-SHA256 matching Java PasswordHasher)
.\provision-user.bat
# or:
python python/provision_user.py
```

1. Enter a distinct production ID (e.g., `ADMIN-CAMPUS-01`, `STAFF-ELEC-01` — reserved demo IDs are blocked).
2. Enter a strong password (hidden via `getpass`: ≥ 10 chars, upper, lower, digit, symbol; demo passwords blocked).
3. Neither the password nor its hash is printed to the terminal. A gitignored `.sql` file is created under `exports/provision_<id>.sql`.
4. Open **Neon SQL Editor** (`neondb`), paste and execute that `.sql` file once (`is_demo = FALSE`).
5. **Delete the local `.sql` file** immediately afterwards.

---

## 2. Streamlit Community Cloud — Connected Student Portal (Free)

Do **not** overwrite the existing standalone demo app (`streamlit_app/app.py`). Create a **second** free app on [https://share.streamlit.io](https://share.streamlit.io):

- **Repository:** `bargavreddy399-crypto/CampusResolve`
- **Branch:** `feat/multi-user-platform`
- **Main file path:** `streamlit_app/portal_app.py`
- **App Secrets** (Settings → Secrets):
  ```toml
  CAMPUSRESOLVE_API_URL = "https://campusresolve-7s25.onrender.com"
  ```
- Click **Deploy**.
- Copy the resulting `https://<your-portal>.streamlit.app` URL and set it in Render Dashboard → **Environment** → `CAMPUSRESOLVE_CORS_ORIGINS` (no trailing slash, comma-separated if multiple).

---

## 3. Connect the Java Swing Desktop Application to the Cloud API

```powershell
.\run.bat
```
1. On `LoginFrame`, change **Connection Mode** to **`Connected Cloud API Mode (Render / Local)`**.
2. Server URL defaults to `https://campusresolve-7s25.onrender.com` (also supports `http://localhost:8080` for local Docker/dev).
3. Sign in with your provisioned `ADMIN` or `MAINTENANCE_STAFF` account. *(First request after Render sleep may take 30–60s to wake.)*
4. Switch back to **`Offline SQLite Demo Mode (Local)`** anytime for zero-config offline demonstrations.

---

## 4. Local Multi-User Development (Docker or H2)

```powershell
# Option A: Docker Compose (PostgreSQL 16 + Spring Boot API + Python)
docker compose up --build

# Option B: Without Docker (H2 PostgreSQL-compatibility mode)
mvn -f backend-api\pom.xml spring-boot:run

# Connected Student Portal locally (http://localhost:8502)
.\run-portal.bat
```

---

## 5. Free-Tier Limitations & Troubleshooting

| Symptom / Limitation | Cause & Solution |
| --- | --- |
| First API call takes 30–60s or times out once | Render Free Web Service sleeps when idle. Retry once — `ApiClient` and `portal_app.py` use 65–70s timeouts. |
| Neon database error after inactivity | Neon free compute suspends when idle and auto-resumes on connection (first query adds a short delay). |
| Photo uploads disabled | `CAMPUSRESOLVE_STORAGE_MODE=disabled` on Render because free disk storage is ephemeral. Set optional free Supabase Storage vars (`SUPABASE_URL`, `SUPABASE_SERVICE_KEY`, `SUPABASE_BUCKET`) to enable persistent cloud photos. |
| Demo accounts (`ADMIN-01`, `STU-1001`) fail to log in on Render | Expected by design! `prod` profile disables demo seeding and blocks demo logins (`401`/`403`). |
| `429 Too Many Requests` on login | `AuthRateLimitFilter` limits auth POST calls to `10/min` per IP (`Retry-After: 60`). Wait 60 seconds. |
| `CORS` error from Streamlit Cloud | Verify `CAMPUSRESOLVE_CORS_ORIGINS` on Render matches your exact `https://<app>.streamlit.app` origin (no trailing slash). |
| OneDrive lock during `mvn clean` | Use `.\mvnw.cmd package` (without `clean`) or pause OneDrive sync briefly. |
| Local Windows `scikit-learn` DLL warning | Windows Application Control may block `_target_encoder_fast.pyd`; `python/analyzer.py` transparently falls back to its built-in pure-Python TF-IDF cosine engine. Linux / Render / Streamlit Cloud uses `scikit-learn` directly. |
