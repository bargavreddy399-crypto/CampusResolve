"""Automated unit and CLI integration tests for CampusResolve Python analyzer."""

from __future__ import annotations

import json
import subprocess
import sys
import unittest
from pathlib import Path

PROJECT_ROOT = Path(__file__).resolve().parent.parent.parent
if str(PROJECT_ROOT) not in sys.path:
    sys.path.insert(0, str(PROJECT_ROOT))

from python.analyzer import (  # noqa: E402
    CATEGORIES,
    SKLEARN_AVAILABLE,
    analyze_complaint,
    classify_category,
    suggest_priority,
)


def _load_demo_complaints():
    data_path = PROJECT_ROOT / "data" / "synthetic_complaints.json"
    with data_path.open("r", encoding="utf-8") as fh:
        return json.load(fh)["complaints"]


class TestCampusResolveAnalyzer(unittest.TestCase):
    def setUp(self) -> None:
        self.demo_complaints = _load_demo_complaints()

    def test_all_required_categories_present(self) -> None:
        expected = [
            "Electrical",
            "Water and Plumbing",
            "Internet and Network",
            "Cleanliness",
            "Classroom Equipment",
            "Hostel Maintenance",
            "Safety",
            "Other",
        ]
        self.assertEqual(CATEGORIES, expected)

    def test_category_detection_electrical(self) -> None:
        cat, conf, keywords, _ = classify_category(
            "Sparking switchboard",
            "There is an exposed wire sparking near the ceiling fan outlet.",
        )
        self.assertEqual(cat, "Electrical")
        self.assertGreater(conf, 0.5)
        self.assertTrue(len(keywords) > 0)

    def test_category_detection_water_and_plumbing(self) -> None:
        cat, _, _, _ = classify_category(
            "Pipe leak",
            "Water pipe is leaking heavily in the restroom sink and drain is clogged.",
        )
        self.assertEqual(cat, "Water and Plumbing")

    def test_category_detection_internet(self) -> None:
        cat, _, _, _ = classify_category(
            "Wi-Fi down",
            "No internet connection from the router and ethernet LAN port disconnects.",
        )
        self.assertEqual(cat, "Internet and Network")

    def test_category_detection_cleanliness(self) -> None:
        cat, _, _, _ = classify_category(
            "Overflowing garbage bin",
            "Foul smell from overflowing trash and dustbins attracting flies.",
        )
        self.assertEqual(cat, "Cleanliness")

    def test_category_detection_classroom_equipment(self) -> None:
        cat, _, _, _ = classify_category(
            "Projector broken",
            "The lecture hall projector HDMI cable shows no display and desk chair is broken.",
        )
        self.assertEqual(cat, "Classroom Equipment")

    def test_category_detection_hostel_maintenance(self) -> None:
        cat, _, _, _ = classify_category(
            "Hostel room door lock jammed",
            "In hostel wing C the cupboard hinge and door latch are broken.",
        )
        self.assertEqual(cat, "Hostel Maintenance")

    def test_category_detection_safety(self) -> None:
        cat, _, _, _ = classify_category(
            "Emergency exit hazard",
            "Broken glass and fire extinguisher missing near emergency exit.",
        )
        self.assertEqual(cat, "Safety")

    def test_category_detection_other(self) -> None:
        cat, _, _, _ = classify_category(
            "General feedback",
            "Please consider repainting the hallway signage next semester.",
        )
        self.assertEqual(cat, "Other")

    def test_priority_suggestions_and_reasons(self) -> None:
        p_high, r_high, _ = suggest_priority(
            "Exposed live wire",
            "Sparking electrical wire causing shock hazard near stairs.",
            "Electrical",
        )
        self.assertEqual(p_high, "High")
        self.assertIn("human review", r_high.lower())

        p_med, r_med, _ = suggest_priority(
            "Projector not working",
            "Classroom projector HDMI displays no signal during class.",
            "Classroom Equipment",
        )
        self.assertEqual(p_med, "Medium")
        self.assertIn("human review", r_med.lower())

        p_low, r_low, _ = suggest_priority(
            "Minor faded paint",
            "Notice board has minor peeling paint on the frame.",
            "Other",
        )
        self.assertEqual(p_low, "Low")
        self.assertIn("human review", r_low.lower())

    def test_empty_description_handling(self) -> None:
        result = analyze_complaint(
            title="",
            description="",
            building="Engineering Block A",
            location="Room 101",
            existing_complaints=self.demo_complaints,
        )
        self.assertEqual(result.predicted_category, "Other")
        self.assertEqual(result.suggested_priority, "Low")
        self.assertTrue(result.requires_human_review)
        self.assertEqual(len(result.potential_duplicates), 0)
        self.assertTrue(any("empty" in w.lower() for w in result.warnings))

    def test_duplicate_detection_identifies_similar_complaint(self) -> None:
        result = analyze_complaint(
            title="Water pipe leak flooding Science Block corridor",
            description="Burst water pipe outside ground floor restroom is leaking and flooding the corridor making floor slippery.",
            building="Science Block B",
            location="Ground Floor Corridor",
            existing_complaints=self.demo_complaints,
            threshold=0.45,
        )
        dup_ids = [d["complaint_id"] for d in result.potential_duplicates]
        self.assertIn("CMP-1003", dup_ids)
        top = result.potential_duplicates[0]
        self.assertGreaterEqual(top["combined_score"], 0.45)

    def test_duplicate_detection_threshold_configurable(self) -> None:
        strict = analyze_complaint(
            title="Wi-Fi problem in library",
            description="Wireless network not connecting on 3rd floor reading area.",
            building="Central Library",
            location="3rd Floor Reading Area",
            existing_complaints=self.demo_complaints,
            threshold=0.95,
        )
        lenient = analyze_complaint(
            title="Wi-Fi problem in library",
            description="Wireless network not connecting on 3rd floor reading area.",
            building="Central Library",
            location="3rd Floor Reading Area",
            existing_complaints=self.demo_complaints,
            threshold=0.25,
        )
        self.assertGreaterEqual(len(lenient.potential_duplicates), len(strict.potential_duplicates))

    def test_cli_health_and_analyze_json_contract(self) -> None:
        cli_path = PROJECT_ROOT / "python" / "cli.py"
        health = subprocess.run(
            [sys.executable, str(cli_path), "--action", "health"],
            capture_output=True,
            text=True,
            timeout=15,
            check=False,
        )
        self.assertEqual(health.returncode, 0, msg=health.stderr)
        health_data = json.loads(health.stdout)
        self.assertTrue(health_data["ok"])
        self.assertIn("categories", health_data)

        payload = {
            "title": "Wi-Fi down on Central Library 3rd floor",
            "description": "Campus Wi-Fi network has no internet connection in the reading room.",
            "building": "Central Library",
            "location": "3rd Floor Reading Area",
            "similarity_threshold": 0.45,
            "existing_complaints": self.demo_complaints,
        }
        analyze = subprocess.run(
            [sys.executable, str(cli_path), "--action", "analyze"],
            input=json.dumps(payload),
            capture_output=True,
            text=True,
            timeout=15,
            check=False,
        )
        self.assertEqual(analyze.returncode, 0, msg=analyze.stderr)
        data = json.loads(analyze.stdout)
        self.assertTrue(data["ok"])
        self.assertEqual(data["result"]["predicted_category"], "Internet and Network")
        self.assertTrue(data["result"]["requires_human_review"])

    def test_cli_rejects_invalid_json(self) -> None:
        cli_path = PROJECT_ROOT / "python" / "cli.py"
        res = subprocess.run(
            [sys.executable, str(cli_path), "--action", "analyze"],
            input="{not valid json",
            capture_output=True,
            text=True,
            timeout=15,
            check=False,
        )
        self.assertNotEqual(res.returncode, 0)
        data = json.loads(res.stdout)
        self.assertFalse(data["ok"])
        self.assertIn("Invalid JSON", data["error"])


if __name__ == "__main__":
    unittest.main()
