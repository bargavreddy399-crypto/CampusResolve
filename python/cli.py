"""
JSON Command-Line Interface for Java <-> Python integration.

Usage:
    python python/cli.py --action analyze   < input.json
    python python/cli.py --action health

All input is read from UTF-8 stdin as JSON (for --action analyze).
All output is written to stdout as a single valid JSON object.
Errors return structured JSON with {"ok": false, "error": "..."} and non-zero exit code.
"""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path
from typing import Any, Dict

# Ensure project root is importable when invoked from any working directory.
SCRIPT_DIR = Path(__file__).resolve().parent
PROJECT_ROOT = SCRIPT_DIR.parent
if str(PROJECT_ROOT) not in sys.path:
    sys.path.insert(0, str(PROJECT_ROOT))

from python.analyzer import (  # noqa: E402
    CATEGORIES,
    DEFAULT_SIMILARITY_THRESHOLD,
    PRIORITIES,
    SKLEARN_AVAILABLE,
    analyze_complaint,
)


def _write_json(payload: Dict[str, Any], exit_code: int = 0) -> None:
    sys.stdout.write(json.dumps(payload, ensure_ascii=False))
    sys.stdout.flush()
    raise SystemExit(exit_code)


def _handle_health() -> None:
    try:
        import sklearn

        sklearn_version = sklearn.__version__
    except (ImportError, OSError):
        sklearn_version = None

    _write_json(
        {
            "ok": True,
            "action": "health",
            "python_version": sys.version.split()[0],
            "sklearn_available": SKLEARN_AVAILABLE,
            "sklearn_version": sklearn_version,
            "tfidf_engine": "sklearn" if SKLEARN_AVAILABLE else "pure-python-fallback",
            "categories": CATEGORIES,
            "priorities": PRIORITIES,
        }
    )


def _handle_analyze() -> None:
    raw = sys.stdin.read()
    if not raw or not raw.strip():
        _write_json({"ok": False, "error": "Empty JSON payload received on stdin."}, exit_code=2)

    try:
        payload = json.loads(raw)
    except json.JSONDecodeError as exc:
        _write_json({"ok": False, "error": f"Invalid JSON input: {exc}"}, exit_code=2)

    if not isinstance(payload, dict):
        _write_json({"ok": False, "error": "JSON input must be an object."}, exit_code=2)

    existing = payload.get("existing_complaints", [])
    if not isinstance(existing, list):
        _write_json({"ok": False, "error": "'existing_complaints' must be a list."}, exit_code=2)

    result = analyze_complaint(
        title=str(payload.get("title", "")),
        description=str(payload.get("description", "")),
        building=str(payload.get("building", "")),
        location=str(payload.get("location", "")),
        existing_complaints=existing,
        threshold=payload.get("similarity_threshold", DEFAULT_SIMILARITY_THRESHOLD),
        exclude_id=payload.get("exclude_id"),
    )

    _write_json({"ok": True, "action": "analyze", "result": result.to_dict()})


def main() -> None:
    parser = argparse.ArgumentParser(description="CampusResolve Python Analysis CLI")
    parser.add_argument(
        "--action",
        choices=["analyze", "health"],
        default="analyze",
        help="Operation to perform.",
    )
    args = parser.parse_args()

    try:
        if args.action == "health":
            _handle_health()
        else:
            _handle_analyze()
    except SystemExit:
        raise
    except Exception as exc:  # pragma: no cover - defensive boundary
        _write_json({"ok": False, "error": f"Unexpected analysis error: {exc}"}, exit_code=1)


if __name__ == "__main__":
    main()
