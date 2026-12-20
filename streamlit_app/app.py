"""
CampusResolve - Online Issue Analysis & Lifecycle Demonstration (Streamlit)

IMPORTANT:
This is a lightweight online DEMONSTRATION reusing the shared Python analysis
engine (`python/analyzer.py`) and synthetic sample data.
It is NOT a shared live campus complaint system and NOT the full Java Swing +
FlatLaf desktop application (which provides PBKDF2 authentication, role-based
portals, SQLite/MySQL persistence, and audit tables).
"""

from __future__ import annotations

import json
import sys
from datetime import datetime
from pathlib import Path
from typing import Any, Dict, List

import pandas as pd
import streamlit as st

PROJECT_ROOT = Path(__file__).resolve().parent.parent
if str(PROJECT_ROOT) not in sys.path:
    sys.path.insert(0, str(PROJECT_ROOT))

from python.analyzer import (  # noqa: E402
    CATEGORIES,
    DEFAULT_SIMILARITY_THRESHOLD,
    SKLEARN_AVAILABLE,
    analyze_complaint,
)

st.set_page_config(
    page_title="CampusResolve — Online Analysis & Lifecycle Demo",
    page_icon="🏫",
    layout="wide",
)

st.markdown(
    """
    <style>
    .demo-banner {
        background: #0F1E36;
        color: #FFFFFF;
        padding: 1rem 1.25rem;
        border-radius: 10px;
        border-left: 5px solid #3B82F6;
        margin-bottom: 1rem;
    }
    .demo-banner h1 { margin: 0; font-size: 1.6rem; color: #FFFFFF; }
    .demo-banner p { margin: 0.3rem 0 0 0; color: #CBD5E1; font-size: 0.92rem; }
    .badge-high { background:#FEE2E2; color:#B91C1C; padding:3px 10px; border-radius:999px; font-weight:700; }
    .badge-medium { background:#FEF3C7; color:#B45309; padding:3px 10px; border-radius:999px; font-weight:700; }
    .badge-low { background:#DCFCE7; color:#15803D; padding:3px 10px; border-radius:999px; font-weight:700; }
    </style>
    """,
    unsafe_allow_html=True,
)


@st.cache_data
def load_synthetic_complaints() -> List[Dict[str, Any]]:
    data_path = PROJECT_ROOT / "data" / "synthetic_complaints.json"
    with data_path.open("r", encoding="utf-8") as fh:
        return json.load(fh)["complaints"]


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

FLOORS = ["Ground Floor", "1st Floor", "2nd Floor", "3rd Floor", "4th Floor", "Basement", "Outdoor / Courtyard"]

SYNTHETIC_STAFF = [
    "Ramesh Kumar (STAFF-01 · Electrical & Classroom)",
    "Sunil Yadav (STAFF-02 · Plumbing & Cleanliness)",
    "Kiran Patel (STAFF-03 · Network & Safety)",
]

SAMPLE_PROMPTS = {
    "Custom input": ("", "", "Engineering Block A", "Ground Floor", ""),
    "Duplicate water leak (Science Block)": (
        "Heavy water pipe leak near ground floor restroom",
        "Water pipe burst outside the restroom and is flooding the corridor floor, making it very slippery.",
        "Science Block B",
        "Ground Floor",
        "Corridor near Restroom",
    ),
    "Electrical hazard (sparking outlet)": (
        "Sparking power socket near lab entrance",
        "The wall socket is sparking with an exposed wire and smells burnt. High electric shock risk.",
        "Engineering Block A",
        "1st Floor",
        "Lab 102",
    ),
    "Library Wi-Fi outage (duplicate test)": (
        "No Wi-Fi internet in library reading room",
        "Cannot connect to campus Wi-Fi network on the third floor reading room of Central Library.",
        "Central Library",
        "3rd Floor",
        "Reading Area",
    ),
    "Minor cosmetic issue (Low priority)": (
        "Peeling paint on hallway wall",
        "There is minor peeling paint and dust on the corner wall near the notice board.",
        "Computer Center",
        "1st Floor",
        "Hallway",
    ),
}

st.markdown(
    """
    <div class="demo-banner">
      <h1>CampusResolve — Online Issue Analysis &amp; Lifecycle Demo</h1>
      <p>Interactive Python demonstration reusing <code>python/analyzer.py</code> (transparent keyword rules + TF-IDF cosine similarity). <strong>Notice:</strong> This is a synthetic, browser-session <em>demonstration</em> — not a shared live campus complaint system and not the full Java Swing + FlatLaf desktop app with PBKDF2 login and SQLite/MySQL storage.</p>
    </div>
    """,
    unsafe_allow_html=True,
)

demo_complaints = load_synthetic_complaints()

if "session_results" not in st.session_state:
    st.session_state["session_results"] = []
if "lifecycle_tickets" not in st.session_state:
    st.session_state["lifecycle_tickets"] = []

with st.sidebar:
    st.header("Demo Settings")
    threshold = st.slider(
        "Duplicate similarity threshold",
        min_value=0.10,
        max_value=0.95,
        value=DEFAULT_SIMILARITY_THRESHOLD,
        step=0.05,
        help="Complaints with combined text + location + category score at or above this threshold are flagged as potential duplicates (never auto-deleted).",
    )
    st.caption(f"TF-IDF engine: **{'scikit-learn' if SKLEARN_AVAILABLE else 'pure-Python fallback'}**")
    st.caption(f"Synthetic reference complaints: **{len(demo_complaints)}**")
    st.divider()
    st.markdown(
        "**Demo Roles (Desktop App)**\n"
        "- `STU-1001` — Student\n"
        "- `FAC-2001` — Faculty\n"
        "- `ADMIN-01` — Administrator\n"
        "- `STAFF-01..03` — Maintenance\n\n"
        "*Zero real student data · Zero paid APIs*"
    )

tab_analyze, tab_lifecycle, tab_analytics, tab_dataset = st.tabs(
    ["Analyze a Complaint", "Complaint Lifecycle Demo", "Sample Analytics", "Synthetic Demo Dataset"]
)

with tab_analyze:
    preset = st.selectbox("Try a sample complaint (optional):", list(SAMPLE_PROMPTS.keys()))
    default_title, default_desc, default_bldg, default_floor, default_room = SAMPLE_PROMPTS[preset]

    col_left, col_right = st.columns([1.05, 1.0], gap="large")

    with col_left:
        st.subheader("Enter Complaint Details")
        with st.form("analysis_form"):
            title = st.text_input("Complaint Title", value=default_title, placeholder="e.g., Water pipe leaking near restroom")
            building = st.selectbox("Campus Building", BUILDINGS, index=BUILDINGS.index(default_bldg))
            loc_c1, loc_c2 = st.columns(2)
            with loc_c1:
                floor = st.selectbox("Floor", FLOORS, index=FLOORS.index(default_floor))
            with loc_c2:
                room = st.text_input("Room / Area", value=default_room, placeholder="e.g., Room 204")
            description = st.text_area(
                "Complaint Description",
                value=default_desc,
                height=130,
                placeholder="Describe the maintenance issue clearly so the analyzer can classify it and check for duplicates...",
            )
            submitted = st.form_submit_button("Analyze Issue", type="primary", width="stretch")

    with col_right:
        st.subheader("Analysis Results")
        if submitted:
            if not title.strip() and not description.strip():
                st.warning("Please enter at least a title or description.")
            else:
                location_str = f"{floor} — {room.strip()}" if room.strip() else floor
                result = analyze_complaint(
                    title=title,
                    description=description,
                    building=building,
                    location=location_str,
                    existing_complaints=demo_complaints,
                    threshold=threshold,
                )

                badge_cls = {
                    "High": "badge-high",
                    "Medium": "badge-medium",
                    "Low": "badge-low",
                }.get(result.suggested_priority, "badge-low")

                m1, m2, m3 = st.columns(3)
                m1.metric("Predicted Category", result.predicted_category)
                m2.metric("Confidence", f"{result.category_confidence * 100:.0f}%")
                m3.metric("Potential Duplicates", len(result.potential_duplicates))

                st.markdown(
                    f"**Suggested Priority:** <span class='{badge_cls}'>{result.suggested_priority}</span> "
                    "&nbsp;*(Human review required before final decision)*",
                    unsafe_allow_html=True,
                )
                st.info(f"**Reason:** {result.priority_reason}")

                if result.matched_category_keywords:
                    st.write("**Matched category keywords:**", ", ".join(f"`{k}`" for k in result.matched_category_keywords))

                if result.warnings:
                    for w in result.warnings:
                        st.warning(w)

                st.markdown("#### Duplicate Similarity Scores")
                if result.potential_duplicates:
                    st.error(
                        f"Found {len(result.potential_duplicates)} potential duplicate complaint(s) "
                        f"at or above threshold **{threshold:.2f}**. Complaints are flagged for review and never auto-deleted."
                    )
                    dup_df = pd.DataFrame(result.potential_duplicates)[
                        ["complaint_id", "title", "building", "location", "text_similarity", "location_bonus", "category_bonus", "combined_score", "status"]
                    ]
                    dup_df.columns = ["ID", "Title", "Building", "Location", "Text Sim", "Loc Bonus", "Cat Bonus", "Score", "Status"]
                    st.dataframe(dup_df, width="stretch", hide_index=True)
                else:
                    st.success(f"No potential duplicates above threshold **{threshold:.2f}**.")

                if result.all_similarity_scores:
                    with st.expander("View top comparison scores (all candidates)"):
                        all_df = pd.DataFrame(result.all_similarity_scores)[
                            ["complaint_id", "title", "category", "text_similarity", "combined_score"]
                        ]
                        all_df.columns = ["ID", "Title", "Category", "Text Sim", "Combined Score"]
                        st.dataframe(all_df, width="stretch", hide_index=True)

                record = {
                    "analyzed_at": datetime.now().strftime("%Y-%m-%d %H:%M:%S"),
                    "title": title.strip(),
                    "building": building,
                    "location": location_str,
                    "predicted_category": result.predicted_category,
                    "confidence": result.category_confidence,
                    "suggested_priority": result.suggested_priority,
                    "priority_reason": result.priority_reason,
                    "duplicate_ids": ", ".join(d["complaint_id"] for d in result.potential_duplicates),
                    "threshold": threshold,
                }
                st.session_state["session_results"].append(record)
        else:
            st.write("Submit a complaint on the left (or pick a sample preset) to inspect transparent categorization, priority reasoning, and duplicate detection scores.")

    if st.session_state["session_results"]:
        st.divider()
        st.subheader("Export Demonstration Results")
        export_df = pd.DataFrame(st.session_state["session_results"])
        st.dataframe(export_df, width="stretch", hide_index=True)
        csv_bytes = export_df.to_csv(index=False).encode("utf-8")
        st.download_button(
            label="Download Session Results as CSV",
            data=csv_bytes,
            file_name=f"campusresolve-demo-results-{datetime.now().strftime('%Y%m%d')}.csv",
            mime="text/csv",
        )

with tab_lifecycle:
    st.subheader("Interactive Complaint Lifecycle Simulator (Synthetic Session Demo)")
    st.caption(
        "Step through the full CampusResolve workflow using synthetic in-memory tickets: "
        "**Student/Faculty Submit → Python Analysis → Admin Review & Assign → Maintenance Staff Resolves → Student Views Status & Remarks**. "
        "Data lives only in this browser session."
    )

    s1, s2, s3 = st.columns(3, gap="medium")

    with s1:
        st.markdown("#### 1. Student / Faculty Submits")
        with st.form("lifecycle_submit_form"):
            lc_user = st.selectbox("Synthetic Submitter", ["Aarav Sharma (STU-1001)", "Dr. Meera Nair (FAC-2001)"])
            lc_title = st.text_input("Title", value="Sparking wall switch near Lab 205")
            lc_bldg = st.selectbox("Building", BUILDINGS, key="lc_bldg")
            lc_floor = st.selectbox("Floor", FLOORS, index=2, key="lc_floor")
            lc_room = st.text_input("Room", value="Lab 205", key="lc_room")
            lc_desc = st.text_area(
                "Description",
                value="An exposed switchboard wire is sparking near Lab 205 doorway and creates a shock hazard.",
                height=100,
                key="lc_desc",
            )
            create_ticket = st.form_submit_button("Submit & Analyze", type="primary", width="stretch")

        if create_ticket:
            loc = f"{lc_floor} — {lc_room.strip()}" if lc_room.strip() else lc_floor
            analysis = analyze_complaint(
                title=lc_title,
                description=lc_desc,
                building=lc_bldg,
                location=loc,
                existing_complaints=demo_complaints,
                threshold=threshold,
            )
            new_id = f"DEMO-{len(st.session_state['lifecycle_tickets']) + 1:03d}"
            now = datetime.now().strftime("%Y-%m-%d %H:%M:%S")
            st.session_state["lifecycle_tickets"].append(
                {
                    "id": new_id,
                    "submitter": lc_user,
                    "title": lc_title.strip(),
                    "location": f"{lc_bldg} / {loc}",
                    "description": lc_desc.strip(),
                    "category": analysis.predicted_category,
                    "suggested_priority": analysis.suggested_priority,
                    "final_priority": analysis.suggested_priority,
                    "priority_reason": analysis.priority_reason,
                    "reviewed": False,
                    "assigned_to": "Unassigned",
                    "status": "Pending",
                    "remarks": "",
                    "completed_at": "",
                    "duplicates": ", ".join(d["complaint_id"] for d in analysis.potential_duplicates) or "None",
                    "history": [f"{now} | Created (Pending) by {lc_user} · Python: {analysis.predicted_category} / {analysis.suggested_priority}"],
                }
            )
            st.success(f"Created {new_id} — awaiting Administrator review.")

    with s2:
        st.markdown("#### 2. Admin Reviews & Assigns")
        tickets = st.session_state["lifecycle_tickets"]
        if not tickets:
            st.info("Submit a synthetic complaint in Step 1 to begin.")
        else:
            ticket_ids = [t["id"] for t in tickets]
            chosen_id = st.selectbox("Select Ticket (Admin)", ticket_ids, key="admin_ticket")
            ticket = next(t for t in tickets if t["id"] == chosen_id)
            st.write(f"**Python Suggested:** `{ticket['category']}` / `{ticket['suggested_priority']}`")
            st.caption(ticket["priority_reason"])
            st.caption(f"Potential duplicates: **{ticket['duplicates']}**")

            final_p = st.selectbox(
                "Final Priority (Human Decision)",
                ["High", "Medium", "Low"],
                index=["High", "Medium", "Low"].index(ticket["final_priority"]),
                key="admin_prio",
            )
            staff_pick = st.selectbox("Assign Maintenance Staff", SYNTHETIC_STAFF, key="admin_staff")
            if st.button("Confirm Review & Assign Staff", width="stretch"):
                ticket["final_priority"] = final_p
                ticket["reviewed"] = True
                ticket["assigned_to"] = staff_pick
                now = datetime.now().strftime("%Y-%m-%d %H:%M:%S")
                ticket["history"].append(
                    f"{now} | Admin reviewed priority ({final_p}) & assigned {staff_pick}"
                )
                st.success(f"{ticket['id']} assigned to {staff_pick}.")

    with s3:
        st.markdown("#### 3. Maintenance Staff Resolves")
        tickets = st.session_state["lifecycle_tickets"]
        assigned_tickets = [t for t in tickets if t["assigned_to"] != "Unassigned"]
        if not assigned_tickets:
            st.info("Assign a ticket in Step 2 so Maintenance Staff can view and resolve it.")
        else:
            staff_ids = [t["id"] for t in assigned_tickets]
            s_id = st.selectbox("Assigned Ticket (Staff)", staff_ids, key="staff_ticket")
            st_ticket = next(t for t in assigned_tickets if t["id"] == s_id)
            st.write(f"**Assignee:** {st_ticket['assigned_to']}")
            st.write(f"**Location:** {st_ticket['location']}")
            new_status = st.selectbox(
                "Update Status",
                ["Pending", "In Progress", "Resolved"],
                index=["Pending", "In Progress", "Resolved"].index(st_ticket["status"]),
                key="staff_status",
            )
            remarks = st.text_area(
                "Resolution Remarks",
                value=st_ticket["remarks"] or "Isolated circuit, replaced switchboard wiring, and verified safe load.",
                height=90,
                key="staff_remarks",
            )
            if st.button("Save Staff Update", type="primary", width="stretch"):
                now = datetime.now().strftime("%Y-%m-%d %H:%M:%S")
                st_ticket["status"] = new_status
                st_ticket["remarks"] = remarks.strip()
                if new_status == "Resolved":
                    st_ticket["completed_at"] = now
                st_ticket["history"].append(
                    f"{now} | Staff updated status → {new_status}: {remarks.strip()}"
                )
                st.success(f"{st_ticket['id']} updated to {new_status}.")

    if st.session_state["lifecycle_tickets"]:
        st.divider()
        st.markdown("#### 4. Student / Faculty Tracks Updated Status & Remarks")
        lc_df = pd.DataFrame(
            [
                {
                    "ID": t["id"],
                    "Submitter": t["submitter"],
                    "Title": t["title"],
                    "Category": t["category"],
                    "Priority": t["final_priority"],
                    "Reviewed": "Yes" if t["reviewed"] else "No",
                    "Assigned To": t["assigned_to"],
                    "Status": t["status"],
                    "Resolution Remarks": t["remarks"],
                    "Completed At": t["completed_at"],
                }
                for t in st.session_state["lifecycle_tickets"]
            ]
        )
        st.dataframe(lc_df, width="stretch", hide_index=True)

with tab_analytics:
    st.subheader("Synthetic Sample Dataset Analytics")
    st.caption("Computed live from `data/synthetic_complaints.json` (15 synthetic demonstration records).")

    df = pd.DataFrame(demo_complaints)
    k1, k2, k3, k4, k5 = st.columns(5)
    k1.metric("Total Complaints", len(df))
    k2.metric("Pending", int((df["status"] == "Pending").sum()))
    k3.metric("In Progress", int((df["status"] == "In Progress").sum()))
    k4.metric("Resolved", int((df["status"] == "Resolved").sum()))
    k5.metric("High Priority", int((df["final_priority"] == "High").sum()))

    c1, c2 = st.columns(2)
    with c1:
        st.markdown("#### Category Distribution")
        cat_counts = df["category"].value_counts().reindex(CATEGORIES, fill_value=0)
        st.bar_chart(cat_counts)
    with c2:
        st.markdown("#### Priority Breakdown")
        prio_counts = df["final_priority"].value_counts().reindex(["High", "Medium", "Low"], fill_value=0)
        st.bar_chart(prio_counts)

    st.markdown("#### Recurring Maintenance Hotspots (Building × Category)")
    hotspots = (
        df.groupby(["building", "category"], as_index=False)
        .agg(complaints=("id", "count"), unresolved=("status", lambda s: int((s != "Resolved").sum())))
        .sort_values(["complaints", "unresolved"], ascending=False)
    )
    st.dataframe(hotspots, width="stretch", hide_index=True)

with tab_dataset:
    st.subheader("Synthetic Demo Reference Complaints")
    st.warning("SYNTHETIC DEMO DATA — Created strictly for CampusResolve testing and demonstration. Not real campus records.")
    st.dataframe(
        pd.DataFrame(demo_complaints)[
            ["id", "title", "building", "location", "category", "suggested_priority", "final_priority", "status"]
        ],
        width="stretch",
        hide_index=True,
    )
