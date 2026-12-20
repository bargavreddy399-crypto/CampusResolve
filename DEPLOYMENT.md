# Deployment Guide — CampusResolve

This guide covers both deliverables:
1. **Desktop App Packaging (Java Swing + FlatLaf)**
2. **Online Analysis Demo Deployment (Streamlit Community Cloud — Free)**

No paid APIs, paid databases, or paid hosting are required.

---

## 1. Java Desktop Application (Windows Packaging)

### Build the Runnable Fat JAR
```powershell
.\mvnw.cmd clean package
```
This produces:
- `target\campus-resolve-1.0.0-shaded.jar` — self-contained executable JAR containing FlatLaf, SQLite JDBC, MySQL Connector/J, Jackson, and the bundled synthetic demo dataset fallback.

### Distribute to Another Windows Computer
Copy these items together into a folder:
- `target\campus-resolve-1.0.0-shaded.jar`
- `run.bat`
- `python\` folder
- `data\synthetic_complaints.json`
- `requirements.txt`

On the target Windows machine:
1. Install **Java 21+** (or JDK 25) and **Python 3.10+**.
2. Install Python dependencies:
   ```powershell
   python -m pip install -r requirements.txt
   ```
3. Double-click `run.bat` (or run `java -jar target\campus-resolve-1.0.0-shaded.jar`).
4. Open **Settings → Test Python Connection** inside the app to confirm the Python analyzer is detected.

> **Tip:** If Python is installed in a custom path or virtual environment (e.g., `.venv\Scripts\python.exe`), browse to it in **Settings → Python Executable** and click **Save Settings**.

---

## 2. Optional MySQL Database Setup

1. Install MySQL 8+ locally or on a campus server.
2. Execute `db/schema-mysql.sql` to create the `campusresolve` database and tables.
3. Configure environment variables (never commit real passwords to Git):
   ```powershell
   $env:CAMPUSRESOLVE_DB_TYPE="mysql"
   $env:CAMPUSRESOLVE_MYSQL_URL="jdbc:mysql://localhost:3306/campusresolve?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
   $env:CAMPUSRESOLVE_MYSQL_USER="your_user"
   $env:CAMPUSRESOLVE_MYSQL_PASSWORD="your_password"
   ```
4. Launch `.\run.bat` from the same terminal session.

---

## 3. Streamlit Online Analysis Demo (Free Hosting on Streamlit Community Cloud)

### Local Preview
```powershell
python -m pip install -r requirements.txt
python -m streamlit run streamlit_app/app.py
```

### Deploy to Streamlit Community Cloud
1. **Push this repository to GitHub** (only when you are ready — verify no `.db`, `.env`, `.venv`, or `target/` files are tracked via `git status`).
2. Go to [https://share.streamlit.io](https://share.streamlit.io) and sign in with GitHub (free tier).
3. Click **New app** and choose:
   - **Repository:** `<your-username>/CampusResolve`
   - **Branch:** `main`
   - **Main file path:** `streamlit_app/app.py`
4. Streamlit Cloud automatically installs `requirements.txt` (`scikit-learn`, `streamlit`, `pandas`).
5. Click **Deploy!** — within ~1–2 minutes you will get a shareable public URL for your resume.

### Important Note for Your Resume
Label the live Streamlit link clearly as **"Online Issue Analysis Demo (Python + Streamlit)"** and link your GitHub repository for the full **"Java Swing + FlatLaf Desktop Application"** with screenshots or a short screen recording.

---

## 4. Pre-Push Git Checklist
Before pushing to GitHub:
- Confirm `target/`, `*.db`, `.venv/`, `__pycache__/`, and `.env` are **excluded** (already handled by `.gitignore`).
- Confirm `data/synthetic_complaints.json`, `db/*.sql`, `python/`, `src/`, `streamlit_app/`, `requirements.txt`, `pom.xml`, `mvnw.cmd`, `run.bat`, `README.md`, and `DEPLOYMENT.md` are **included**.
