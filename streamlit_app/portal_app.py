"""
CampusResolve — Mobile-Friendly Student Portal (Connected to Spring Boot API)

NOTE:
- Kept SEPARATE from `streamlit_app/app.py` so the existing live demo deployment
  on `main` is never overwritten.
- Connects to the shared Spring Boot REST API (`CAMPUSRESOLVE_API_URL`) using
  stateless Bearer JWT authentication so students and the Java Swing desktop
  app read/write the exact same PostgreSQL records.
- Works cleanly even when photo evidence storage is disabled (no Supabase needed).
"""

from __future__ import annotations

import os
import time
from typing import Any, Dict, List, Optional

import requests
import streamlit as st

st.set_page_config(
    page_title="CampusResolve — Student Portal",
    page_icon="📱",
    layout="centered",
    initial_sidebar_state="collapsed",
)

# Mobile-first clean Navy / Blue / Neutral styles
st.markdown(
    """
    <style>
    .block-container { padding-top: 1.1rem; padding-bottom: 2.5rem; max-width: 720px; }
    .portal-header {
        background: #0F1E36;
        color: #FFFFFF;
        padding: 1rem 1.15rem;
        border-radius: 12px;
        border-left: 5px solid #3B82F6;
        margin-bottom: 1rem;
    }
    .portal-header h1 { margin: 0; font-size: 1.35rem; color: #FFFFFF; }
    .portal-header p { margin: 0.25rem 0 0 0; color: #CBD5E1; font-size: 0.85rem; }
    .ticket-card {
        background: #FFFFFF;
        border: 1px solid #E2E8F0;
        border-radius: 12px;
        padding: 0.9rem 1rem;
        margin-bottom: 0.7rem;
    }
    .pill { display:inline-block; padding:2px 9px; border-radius:999px; font-size:0.75rem; font-weight:700; margin-right:6px; }
    .pill-pending { background:#DBEAFE; color:#1D4ED8; }
    .pill-progress { background:#FEF3C7; color:#B45309; }
    .pill-resolved { background:#DCFCE7; color:#15803D; }
    .pill-closed { background:#E2E8F0; color:#334155; }
    .pill-reopened { background:#FEE2E2; color:#B91C1C; }
    .pill-overdue { background:#DC2626; color:#FFFFFF; }
    .stButton > button, .stFormSubmitButton > button {
        min-height: 44px;
        font-weight: 600;
        border-radius: 9px;
    }
    </style>
    """,
    unsafe_allow_html=True,
)

BUILDINGS = [
    "Engineering Block A",
    "Science Block B",
    "Central Library",
    "Computer Center",
    "Admin & Seminar Block",
    "Hostel Wing C",
    "Main Cafeteria",
    "Main Auditorium",
    "Sports Complex",
]

FLOORS = [
    "Ground Floor",
    "1st Floor",
    "2nd Floor",
    "3rd Floor",
    "4th Floor",
    "Basement",
    "Outdoor / Courtyard",
]


DEFAULT_CLOUD_API_URL = "https://campusresolve-7s25.onrender.com"


def default_api_url() -> str:
    try:
        if "CAMPUSRESOLVE_API_URL" in st.secrets:
            return str(st.secrets["CAMPUSRESOLVE_API_URL"]).rstrip("/")
    except Exception:
        pass
    return os.getenv("CAMPUSRESOLVE_API_URL", DEFAULT_CLOUD_API_URL).rstrip("/")


def api_headers(token: Optional[str]) -> Dict[str, str]:
    headers = {"Accept": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    return headers


def check_health(base_url: str, status) -> Optional[Dict[str, Any]]:
    deadline = time.monotonic() + 240
    attempt = 0
    while time.monotonic() < deadline:
        attempt += 1
        remaining = deadline - time.monotonic()
        status.info(f"Connecting to CampusResolve… attempt {attempt}. The free cloud server may need 2–4 minutes to start.")
        try:
            resp = requests.get(f"{base_url}/api/health", timeout=(min(10, remaining), min(30, remaining)))
            if resp.status_code == 200:
                data = resp.json()
                if isinstance(data, dict):
                    return data
        except (requests.RequestException, ValueError):
            pass
        time.sleep(min(4, max(0, deadline - time.monotonic())))
    return None


def status_pill_html(status: str, overdue: bool) -> str:
    cls = {
        "Pending": "pill-pending",
        "In Progress": "pill-progress",
        "Resolved": "pill-resolved",
        "Closed": "pill-closed",
        "Reopened": "pill-reopened",
    }.get(status, "pill-pending")
    html = f"<span class='pill {cls}'>{status}</span>"
    if overdue:
        html += "<span class='pill pill-overdue'>OVERDUE</span>"
    return html


if "api_url" not in st.session_state:
    st.session_state["api_url"] = default_api_url()
if "jwt_token" not in st.session_state:
    st.session_state["jwt_token"] = None
if "user" not in st.session_state:
    st.session_state["user"] = None

with st.sidebar:
    st.subheader("Server Connection")
    st.session_state["api_url"] = st.text_input(
        "CampusResolve API URL",
        value=st.session_state["api_url"],
        help="Spring Boot REST API URL (e.g., http://localhost:8080 or your Render free-tier URL).",
    ).rstrip("/")
    if st.session_state["user"]:
        u = st.session_state["user"]
        st.divider()
        st.write(f"**{u['fullName']}**")
        st.caption(f"{u['userId']} · {u['role']}")
        if st.button("Sign Out", width="stretch"):
            st.session_state["jwt_token"] = None
            st.session_state["user"] = None
            st.rerun()

api_url = st.session_state["api_url"]

st.markdown(
    """
    <div class="portal-header">
      <h1>CampusResolve — Student Portal</h1>
      <p>Submit campus issues, upload optional photos, track live status, confirm fixes, or reopen unresolved tickets.</p>
    </div>
    """,
    unsafe_allow_html=True,
)

with st.expander("About CampusResolve — project overview", expanded=not bool(st.session_state["jwt_token"])):
    st.write("A campus complaint management system connecting students, administrators and maintenance staff.")
    st.markdown("**Features:** complaint submission, automated category and priority suggestions, assignment, status tracking and resolution confirmation.")
    st.caption("Java · Python · Spring Boot · PostgreSQL · Streamlit")
    st.markdown("[View source code on GitHub](https://github.com/bargavreddy399-crypto/CampusResolve/tree/feat/multi-user-platform)")

connection_status = st.empty()
health = check_health(api_url, connection_status)
if health is None:
    connection_status.warning("The live server is temporarily unavailable. You can still explore the project overview above. Please try connecting again shortly.")
    if st.button("Retry connection", type="primary"):
        st.rerun()
    st.stop()
connection_status.empty()

storage_info = health.get("storage", {})
storage_enabled = bool(storage_info.get("enabled", False))
storage_provider = str(storage_info.get("provider", "disabled"))

# ---------- UNAUTHENTICATED VIEW ----------
if not st.session_state["jwt_token"] or not st.session_state["user"]:
    tab_login, tab_register = st.tabs(["Sign In", "Create Student Account"])

    with tab_login:
        with st.form("login_form"):
            user_id = st.text_input("Student / Faculty / Staff ID", placeholder="e.g., STU-1001")
            password = st.text_input("Password", type="password", placeholder="Enter your password")
            submit_login = st.form_submit_button("Sign In", type="primary", width="stretch")

        if submit_login:
            try:
                resp = requests.post(
                    f"{api_url}/api/auth/login",
                    json={"userId": user_id.strip(), "password": password},
                    timeout=60,
                )
                if resp.status_code == 200:
                    data = resp.json()
                    st.session_state["jwt_token"] = data["token"]
                    st.session_state["user"] = data["user"]
                    st.rerun()
                else:
                    st.error(resp.json().get("error", "Invalid credentials."))
            except requests.RequestException as exc:
                st.error(f"Network error contacting API: {exc}")

        if "localhost" in api_url or "127.0.0.1" in api_url:
            with st.expander("Synthetic demo accounts (local dev server only)"):
                st.markdown(
                    "- **Student:** `STU-1001` / `Student@123`\n"
                    "- **Faculty:** `FAC-2001` / `Faculty@123`\n"
                    "- *Demo accounts are disabled on production cloud servers.*"
                )
        else:
            st.caption("Production server active: demo accounts are disabled. Register a student account or use your assigned campus ID.")

    with tab_register:
        with st.form("register_form"):
            r_id = st.text_input("Student / Employee ID", placeholder="e.g., STU-2045")
            r_name = st.text_input("Full Name", placeholder="Your name")
            r_dept = st.text_input("Department", placeholder="e.g., Computer Science")
            r_pw = st.text_input("Password (min 8 chars)", type="password")
            submit_reg = st.form_submit_button("Register & Sign In", type="primary", width="stretch")

        if submit_reg:
            try:
                resp = requests.post(
                    f"{api_url}/api/auth/register",
                    json={
                        "userId": r_id.strip(),
                        "fullName": r_name.strip(),
                        "department": r_dept.strip(),
                        "password": r_pw,
                    },
                    timeout=60,
                )
                if resp.status_code == 201:
                    data = resp.json()
                    st.session_state["jwt_token"] = data["token"]
                    st.session_state["user"] = data["user"]
                    st.success("Account created! Signed in.")
                    st.rerun()
                else:
                    st.error(resp.json().get("error", "Registration failed."))
            except requests.RequestException as exc:
                st.error(f"Network error: {exc}")
    st.stop()

# ---------- AUTHENTICATED STUDENT PORTAL ----------
token = st.session_state["jwt_token"]
user = st.session_state["user"]
headers = api_headers(token)

top_c1, top_c2 = st.columns([3, 1])
top_c1.caption(f"Signed in as **{user['fullName']}** (`{user['userId']}`)")
if top_c2.button("Sign Out", key="top_signout", width="stretch"):
    st.session_state["jwt_token"] = None
    st.session_state["user"] = None
    st.rerun()

tab_submit, tab_my = st.tabs(["Submit Complaint", "My Complaints"])

with tab_submit:
    if user["role"] == "MAINTENANCE_STAFF":
        st.info("Maintenance staff submit updates in the Java Swing desktop application (or via API). Switch to 'My Complaints' to view assigned work orders.")
    else:
        with st.form("student_submit_form"):
            title = st.text_input("Issue Title *", placeholder="e.g., Flickering tube light in Room 204")
            building = st.selectbox("Campus Building *", BUILDINGS)
            c_floor, c_room = st.columns(2)
            with c_floor:
                floor = st.selectbox("Floor *", FLOORS)
            with c_room:
                room = st.text_input("Room / Area *", placeholder="e.g., Room 204")
            description = st.text_area(
                "Describe the Issue *",
                height=120,
                placeholder="Provide enough detail so the analyzer can classify urgency and check for duplicates...",
            )

            uploaded_photo = None
            if storage_enabled:
                uploaded_photo = st.file_uploader(
                    f"Optional Photo Evidence (JPG/PNG/WebP, max 3 MB · storage: {storage_provider})",
                    type=["jpg", "jpeg", "png", "webp"],
                )
            else:
                st.caption("Optional photo evidence is currently disabled (no storage configured).")

            submit_btn = st.form_submit_button("Submit Complaint", type="primary", width="stretch")

        if submit_btn:
            try:
                resp = requests.post(
                    f"{api_url}/api/complaints",
                    headers=headers,
                    json={
                        "title": title.strip(),
                        "description": description.strip(),
                        "building": building,
                        "floor": floor,
                        "roomNumber": room.strip(),
                    },
                    timeout=30,
                )
                if resp.status_code == 201:
                    created = resp.json()
                    msg = (
                        f"Submitted **{created['id']}**! "
                        f"Category: `{created['category']}` · "
                        f"Suggested Priority: `{created['suggestedPriority']}` (awaiting admin review)."
                    )
                    if created.get("duplicateOfIds"):
                        msg += f" Potential similar complaint(s): `{created['duplicateOfIds']}`."
                    st.success(msg)

                    if uploaded_photo is not None and storage_enabled:
                        photo_resp = requests.post(
                            f"{api_url}/api/complaints/{created['id']}/photos",
                            headers=headers,
                            files={"file": (uploaded_photo.name, uploaded_photo.getvalue(), uploaded_photo.type or "application/octet-stream")},
                            timeout=25,
                        )
                        if photo_resp.status_code == 201:
                            st.info(f"Photo `{uploaded_photo.name}` attached securely.")
                        else:
                            st.warning(f"Complaint saved, but photo upload failed: {photo_resp.json().get('error', photo_resp.text)}")
                else:
                    st.error(resp.json().get("error", f"Failed (HTTP {resp.status_code})."))
            except requests.RequestException as exc:
                st.error(f"Could not reach API: {exc}")

with tab_my:
    if st.button("Refresh My Complaints", width="stretch"):
        st.rerun()

    try:
        resp = requests.get(f"{api_url}/api/complaints", headers=headers, timeout=15)
        if resp.status_code == 401:
            st.warning("Session expired. Please sign in again.")
            st.session_state["jwt_token"] = None
            st.session_state["user"] = None
            st.rerun()
        resp.raise_for_status()
        items: List[Dict[str, Any]] = resp.json()
    except requests.RequestException as exc:
        st.error(f"Error loading complaints: {exc}")
        items = []

    if not items:
        st.info("No complaints found for your account yet.")
    else:
        total = len(items)
        overdue_cnt = sum(1 for c in items if c.get("overdue"))
        resolved_cnt = sum(1 for c in items if c.get("status") in ("Resolved", "Closed"))
        m1, m2, m3 = st.columns(3)
        m1.metric("Total", total)
        m2.metric("Overdue", overdue_cnt)
        m3.metric("Resolved/Closed", resolved_cnt)

        for c in items:
            with st.container(border=True):
                st.markdown(
                    f"**{c['id']} — {c['title']}** &nbsp; {status_pill_html(c['status'], bool(c.get('overdue')))}",
                    unsafe_allow_html=True,
                )
                st.caption(
                    f"{c['building']} · {c['location']} | {c['category']} | Priority: **{c['finalPriority']}** "
                    f"| Due: `{(c.get('dueAt') or '-')[:16].replace('T', ' ')}`"
                )
                if c.get("assignedToName"):
                    st.write(f"**Assigned to:** {c['assignedToName']}")
                if c.get("resolutionRemarks"):
                    st.info(f"**Resolution Remarks:** {c['resolutionRemarks']}")
                if c.get("reopenedCount", 0) > 0:
                    st.caption(f"Reopened count: {c['reopenedCount']}")

                # Student resolution confirmation & complaint reopening controls
                if user["role"] == "STUDENT_FACULTY":
                    if c["status"] == "Resolved":
                        act_c1, act_c2 = st.columns(2)
                        with act_c1:
                            if st.button("Confirm Fixed & Close", key=f"confirm_{c['id']}", type="primary", width="stretch"):
                                r = requests.post(f"{api_url}/api/complaints/{c['id']}/confirm", headers=headers, timeout=10)
                                if r.status_code == 200:
                                    st.success(f"{c['id']} confirmed and closed!")
                                    st.rerun()
                                else:
                                    st.error(r.json().get("error", "Could not confirm."))
                        with act_c2:
                            with st.expander("Issue not fixed? Reopen"):
                                reason = st.text_input("Reason for reopening", key=f"reopen_reason_{c['id']}", placeholder="Describe what is still broken...")
                                if st.button("Reopen Complaint", key=f"reopen_btn_{c['id']}", width="stretch"):
                                    r = requests.post(
                                        f"{api_url}/api/complaints/{c['id']}/reopen",
                                        headers=headers,
                                        json={"reason": reason.strip()},
                                        timeout=10,
                                    )
                                    if r.status_code == 200:
                                        st.warning(f"{c['id']} reopened for re-inspection.")
                                        st.rerun()
                                    else:
                                        st.error(r.json().get("error", "Could not reopen."))
                    elif c["status"] == "Closed":
                        with st.expander("Problem came back? Reopen"):
                            reason = st.text_input("Reason for reopening", key=f"reopen_closed_reason_{c['id']}", placeholder="Explain why this needs another look...")
                            if st.button("Reopen Closed Complaint", key=f"reopen_closed_btn_{c['id']}", width="stretch"):
                                r = requests.post(
                                    f"{api_url}/api/complaints/{c['id']}/reopen",
                                    headers=headers,
                                    json={"reason": reason.strip()},
                                    timeout=10,
                                )
                                if r.status_code == 200:
                                    st.warning(f"{c['id']} reopened.")
                                    st.rerun()
                                else:
                                    st.error(r.json().get("error", "Could not reopen."))
