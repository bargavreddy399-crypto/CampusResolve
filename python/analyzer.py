"""
CampusResolve - Transparent Issue Analysis & Duplicate Detection Engine.

This module is shared by:
1. The Java Swing desktop application (via python/cli.py JSON subprocess bridge).
2. The Streamlit online demonstration app (streamlit_app/app.py).

Design principles:
- Transparent keyword-based categorization across 8 campus maintenance categories.
- Explainable rule-based priority suggestion (High / Medium / Low) with human-review notice.
- Duplicate detection using scikit-learn TF-IDF vectorization and cosine similarity,
  combined with optional location and category bonuses.
- Never auto-deletes complaints; only flags potentially duplicate complaint IDs.
"""

from __future__ import annotations

import math
import re
from collections import Counter
from dataclasses import dataclass, asdict
from typing import Any, Dict, List, Optional, Tuple

SKLEARN_IMPORT_ERROR: Optional[str] = None
try:
    from sklearn.feature_extraction.text import TfidfVectorizer
    from sklearn.metrics.pairwise import cosine_similarity

    SKLEARN_AVAILABLE = True
except (ImportError, OSError) as exc:  # pragma: no cover - handles missing or OS-blocked DLLs
    TfidfVectorizer = None  # type: ignore[assignment]
    cosine_similarity = None  # type: ignore[assignment]
    SKLEARN_AVAILABLE = False
    SKLEARN_IMPORT_ERROR = str(exc)

# Standard English stop words used when pure-Python TF-IDF fallback is active
_STOP_WORDS = frozenset({
    "a", "about", "above", "after", "again", "against", "all", "am", "an", "and",
    "any", "are", "as", "at", "be", "because", "been", "before", "being", "below",
    "between", "both", "but", "by", "can", "could", "did", "do", "does", "doing",
    "down", "during", "each", "few", "for", "from", "further", "had", "has", "have",
    "having", "he", "her", "here", "hers", "herself", "him", "himself", "his", "how",
    "i", "if", "in", "into", "is", "it", "its", "itself", "just", "me", "more",
    "most", "my", "myself", "no", "nor", "not", "of", "off", "on", "once", "only",
    "or", "other", "our", "ours", "ourselves", "out", "over", "own", "same", "she",
    "should", "so", "some", "such", "than", "that", "the", "their", "theirs", "them",
    "themselves", "then", "there", "these", "they", "this", "those", "through", "to",
    "too", "under", "until", "up", "very", "was", "we", "were", "what", "when",
    "where", "which", "while", "who", "whom", "why", "will", "with", "would", "you",
    "your", "yours", "yourself", "yourselves",
})

CATEGORIES: List[str] = [
    "Electrical",
    "Water and Plumbing",
    "Internet and Network",
    "Cleanliness",
    "Classroom Equipment",
    "Hostel Maintenance",
    "Safety",
    "Other",
]

PRIORITIES: List[str] = ["High", "Medium", "Low"]

# Transparent keyword dictionaries for each category.
# Longer multi-word phrases receive slightly higher weight (2 pts) than single words (1 pt).
CATEGORY_KEYWORDS: Dict[str, List[str]] = {
    "Electrical": [
        "electric", "electrical", "electricity", "wire", "wiring", "switch",
        "switchboard", "socket", "outlet", "plug", "fuse", "breaker", "mcb",
        "power", "power outage", "blackout", "short circuit", "spark", "sparking",
        "voltage", "light", "lights", "bulb", "tube light", "tubelight",
        "flickering", "fan", "ceiling fan", "generator", "inverter", "transformer",
        "ac unit", "air conditioner", "shock",
    ],
    "Water and Plumbing": [
        "water", "pipe", "plumbing", "plumber", "leak", "leaking", "leakage",
        "burst", "flood", "flooding", "tap", "faucet", "sink", "drain", "drainage",
        "clog", "clogged", "blocked drain", "sewage", "toilet", "washroom",
        "restroom", "bathroom", "flush", "shower", "geyser", "tank", "overflow",
        "water cooler", "ro water", "dripping", "drips", "pump", "no water",
        "dirty water", "slippery",
    ],
    "Internet and Network": [
        "wifi", "wi-fi", "internet", "network", "router", "access point", "lan",
        "ethernet", "broadband", "bandwidth", "connection", "disconnect",
        "disconnects", "no signal", "weak signal", "slow internet", "packet",
        "packets", "port", "jack", "modem", "campus net", "online", "firewall",
        "dns", "ip address", "hotspot", "cable internet", "switch port",
    ],
    "Cleanliness": [
        "clean", "cleaning", "dirty", "dust", "dusty", "dustbin", "dustbins",
        "garbage", "trash", "waste", "litter", "smell", "odor", "odour", "foul",
        "stain", "stains", "mop", "sweep", "sweeping", "unclean", "unhygienic",
        "hygiene", "pest", "pests", "cockroach", "mosquito", "mosquitoes", "flies",
        "rat", "rats", "overflowing", "sanitize", "sanitation", "spit", "mess",
    ],
    "Classroom Equipment": [
        "projector", "hdmi", "vga", "screen", "smartboard", "smart board",
        "whiteboard", "blackboard", "chalkboard", "marker", "podium", "mic",
        "microphone", "speaker", "speakers", "audio", "desk", "desks", "chair",
        "chairs", "bench", "benches", "table", "curtain", "blinds", "furniture",
        "computer", "monitor", "keyboard", "mouse", "remote", "lab equipment",
        "lecture hall", "seminar hall", "classroom",
    ],
    "Hostel Maintenance": [
        "hostel", "dorm", "dormitory", "roommate", "wardrobe", "cupboard",
        "mattress", "bed", "cot", "bunk", "window latch", "door lock", "latch",
        "hinge", "door handle", "balcony", "mess hall", "dining hall", "laundry",
        "washing machine", "corridor rail", "curtain rod", "mosquito net",
        "hostel wing", "warden", "room door", "almirah", "ceiling plaster",
    ],
    "Safety": [
        "safety", "hazard", "hazardous", "danger", "dangerous", "emergency",
        "exit", "fire", "fire extinguisher", "smoke", "alarm", "cctv", "camera",
        "dark area", "streetlight", "street light", "broken glass", "sharp",
        "security", "guard", "stranger", "trespassing", "harassment", "theft",
        "stolen", "railing", "guardrail", "loose tile", "slip hazard",
        "falling", "collapse", "crack", "structural", "chemical", "gas leak",
        "unsafe", "accident", "injury",
    ],
    "Other": [],
}

# Keywords for transparent priority suggestions.
HIGH_PRIORITY_KEYWORDS: List[str] = [
    "fire", "smoke", "gas leak", "spark", "sparking", "shock", "electric shock",
    "short circuit", "live wire", "exposed", "burst", "flood", "flooding",
    "emergency", "hazard", "hazardous", "danger", "dangerous", "unsafe",
    "collapse", "falling", "injury", "accident", "broken glass", "chemical",
    "theft", "trespassing", "security", "locked out", "door lock", "no power",
    "blackout", "slippery", "sewage", "urgent", "critical", "immediately",
    "exit sign", "exit light", "fire extinguisher",
]

MEDIUM_PRIORITY_KEYWORDS: List[str] = [
    "not working", "stopped working", "down", "outage", "broken", "leak",
    "leaking", "leakage", "clog", "clogged", "blocked", "overflow", "overflowing",
    "no water", "no internet", "wifi", "wi-fi", "disconnect", "disconnects",
    "flickering", "damaged", "jammed", "malfunction", "stuck", "smell", "foul",
    "garbage", "trash", "pest", "mosquitoes", "flies", "rat", "projector",
    "hdmi", "no signal", "slow", "cooler", "drips", "dripping", "tap",
    "flush", "toilet", "washroom", "restroom", "power", "heating", "hot",
]

LOW_PRIORITY_KEYWORDS: List[str] = [
    "minor", "cosmetic", "paint", "peeling", "faded", "scratch", "scratched",
    "worn", "dust", "dusty", "routine", "cleaning", "loose", "wobbly", "squeak",
    "squeaking", "suggestion", "request", "replace soon", "aesthetic", "dim",
    "notice board", "curtain", "poster", "label", "later", "whenever",
]

DEFAULT_SIMILARITY_THRESHOLD = 0.45
LOCATION_BONUS = 0.12
BUILDING_BONUS = 0.08
CATEGORY_BONUS = 0.05


@dataclass
class DuplicateMatch:
    complaint_id: str
    title: str
    building: str
    location: str
    category: str
    status: str
    text_similarity: float
    location_bonus: float
    category_bonus: float
    combined_score: float


@dataclass
class AnalysisResult:
    predicted_category: str
    category_confidence: float
    matched_category_keywords: List[str]
    category_scores: Dict[str, int]
    suggested_priority: str
    priority_reason: str
    matched_priority_keywords: List[str]
    requires_human_review: bool
    similarity_threshold: float
    potential_duplicates: List[Dict[str, Any]]
    all_similarity_scores: List[Dict[str, Any]]
    engine: str
    warnings: List[str]

    def to_dict(self) -> Dict[str, Any]:
        return asdict(self)


def normalize_text(text: str) -> str:
    """Lowercase and normalize whitespace/punctuation while preserving hyphens."""
    if not text:
        return ""
    cleaned = text.lower()
    cleaned = re.sub(r"[^a-z0-9\-\s]", " ", cleaned)
    cleaned = re.sub(r"\s+", " ", cleaned).strip()
    return cleaned


def _keyword_matches(normalized_text: str, keyword: str) -> bool:
    """Match whole word or multi-word phrase cleanly."""
    escaped = re.escape(keyword.lower())
    pattern = rf"(?<![a-z0-9]){escaped}(?![a-z0-9])"
    return re.search(pattern, normalized_text) is not None


def classify_category(title: str, description: str) -> Tuple[str, float, List[str], Dict[str, int]]:
    """
    Transparent keyword-based categorization across the 8 required categories.
    Returns (predicted_category, confidence_0_to_1, matched_keywords, raw_scores).
    """
    combined_text = normalize_text(f"{title} {description}")
    scores: Dict[str, int] = {cat: 0 for cat in CATEGORIES}
    matched_by_cat: Dict[str, List[str]] = {cat: [] for cat in CATEGORIES}

    if not combined_text:
        return "Other", 0.0, [], scores

    for category, keywords in CATEGORY_KEYWORDS.items():
        if category == "Other":
            continue
        for kw in keywords:
            if _keyword_matches(combined_text, kw):
                weight = 2 if " " in kw else 1
                scores[category] += weight
                matched_by_cat[category].append(kw)

    best_category = "Other"
    best_score = 0
    total_score = sum(scores.values())

    # Deterministic tie-breaking: Safety > Electrical > Water and Plumbing > others
    priority_order = [
        "Safety",
        "Electrical",
        "Water and Plumbing",
        "Internet and Network",
        "Hostel Maintenance",
        "Classroom Equipment",
        "Cleanliness",
        "Other",
    ]
    for cat in priority_order:
        if scores[cat] > best_score:
            best_score = scores[cat]
            best_category = cat

    if best_score == 0:
        return "Other", 0.15, [], scores

    confidence = round(min(0.98, 0.35 + (best_score / max(total_score, 1)) * 0.60), 2)
    return best_category, confidence, matched_by_cat[best_category][:8], scores


def suggest_priority(
    title: str,
    description: str,
    category: str,
) -> Tuple[str, str, List[str]]:
    """
    Suggest High / Medium / Low priority with a transparent human-readable reason.
    Always requires human review before final assignment.
    """
    combined_text = normalize_text(f"{title} {description}")

    if not combined_text:
        return (
            "Low",
            "Description is empty; defaulted to Low priority. Human review required.",
            [],
        )

    high_hits = [kw for kw in HIGH_PRIORITY_KEYWORDS if _keyword_matches(combined_text, kw)]
    if high_hits:
        unique_hits = list(dict.fromkeys(high_hits))[:6]
        return (
            "High",
            f"Matched urgent safety/hazard keywords: {', '.join(unique_hits)}. Human review required.",
            unique_hits,
        )

    # Specific Safety category escalation when no explicit high keyword matched
    if category == "Safety":
        return (
            "High",
            "Categorized under Safety; escalated to High for human verification.",
            ["Safety category"],
        )

    medium_hits = [kw for kw in MEDIUM_PRIORITY_KEYWORDS if _keyword_matches(combined_text, kw)]
    low_hits = [kw for kw in LOW_PRIORITY_KEYWORDS if _keyword_matches(combined_text, kw)]

    if medium_hits and not (len(low_hits) >= 2 and len(medium_hits) == 1 and "broken" in medium_hits):
        unique_hits = list(dict.fromkeys(medium_hits))[:6]
        return (
            "Medium",
            f"Matched service disruption/maintenance keywords: {', '.join(unique_hits)}. Human review required.",
            unique_hits,
        )

    if low_hits:
        unique_hits = list(dict.fromkeys(low_hits))[:6]
        return (
            "Low",
            f"Matched minor/routine maintenance keywords: {', '.join(unique_hits)}. Human review required.",
            unique_hits,
        )

    return (
        "Low",
        "No urgent or severe disruption keywords found. Assigned Low by default; human review required.",
        [],
    )


def _location_bonus(
    new_building: str,
    new_location: str,
    existing_building: str,
    existing_location: str,
) -> float:
    nb = normalize_text(new_building)
    nl = normalize_text(new_location)
    eb = normalize_text(existing_building)
    el = normalize_text(existing_location)

    bonus = 0.0
    if nb and eb and (nb == eb or nb in eb or eb in nb):
        bonus += BUILDING_BONUS
        if nl and el and (nl == el or nl in el or el in nl):
            bonus += LOCATION_BONUS
    elif nl and el and nl == el:
        bonus += LOCATION_BONUS
    return round(min(bonus, BUILDING_BONUS + LOCATION_BONUS), 4)


def _pure_python_tfidf_cosine(corpus: List[str]) -> List[float]:
    """
    Pure-Python TF-IDF (sublinear TF, smooth IDF, L2 norm, unigrams + bigrams)
    and cosine similarity between corpus[0] and corpus[1:].
    Matches scikit-learn TfidfVectorizer(sublinear_tf=True, ngram_range=(1, 2)) math.
    """
    def tokenize_ngrams(doc: str) -> List[str]:
        tokens = [t for t in doc.split() if len(t) > 1 and t not in _STOP_WORDS]
        terms = list(tokens)
        for i in range(len(tokens) - 1):
            terms.append(f"{tokens[i]} {tokens[i + 1]}")
        return terms

    tokenized = [tokenize_ngrams(doc) for doc in corpus]
    if not tokenized[0]:
        raise ValueError("Empty vocabulary after stop-word removal.")

    n_docs = len(tokenized)
    df: Counter[str] = Counter()
    for terms in tokenized:
        df.update(set(terms))

    def vectorize(terms: List[str]) -> Dict[str, float]:
        tf = Counter(terms)
        vec: Dict[str, float] = {}
        for term, count in tf.items():
            sublinear = 1.0 + math.log(count)
            smooth_idf = math.log((1.0 + n_docs) / (1.0 + df[term])) + 1.0
            vec[term] = sublinear * smooth_idf
        norm = math.sqrt(sum(v * v for v in vec.values()))
        if norm > 0.0:
            for term in vec:
                vec[term] /= norm
        return vec

    query_vec = vectorize(tokenized[0])
    scores: List[float] = []
    for terms in tokenized[1:]:
        cand_vec = vectorize(terms)
        dot = sum(val * cand_vec.get(term, 0.0) for term, val in query_vec.items())
        scores.append(max(0.0, min(1.0, dot)))
    return scores


def detect_duplicates(
    title: str,
    description: str,
    building: str,
    location: str,
    category: str,
    existing_complaints: List[Dict[str, Any]],
    threshold: float = DEFAULT_SIMILARITY_THRESHOLD,
    exclude_id: Optional[str] = None,
) -> Tuple[List[DuplicateMatch], List[DuplicateMatch], List[str]]:
    """
    Compare a complaint against existing complaints using TF-IDF + cosine similarity,
    plus transparent location and category bonuses.

    Uses scikit-learn TfidfVectorizer when available; falls back to the equivalent
    pure-Python TF-IDF + cosine implementation if scikit-learn cannot load.

    Returns (potential_duplicates_above_threshold, all_ranked_scores, warnings).
    """
    warnings: List[str] = []
    if not SKLEARN_AVAILABLE:
        reason = SKLEARN_IMPORT_ERROR or "not installed"
        warnings.append(
            f"scikit-learn unavailable ({reason}); using built-in pure-Python TF-IDF cosine engine."
        )

    new_doc = normalize_text(f"{title} {description}")
    if not new_doc:
        warnings.append("Empty complaint text; duplicate comparison skipped.")
        return [], [], warnings

    candidates: List[Dict[str, Any]] = []
    for item in existing_complaints:
        item_id = str(item.get("id", "")).strip()
        if exclude_id and item_id == exclude_id:
            continue
        candidate_text = normalize_text(
            f"{item.get('title', '')} {item.get('description', '')}"
        )
        if candidate_text:
            candidates.append(item)

    if not candidates:
        return [], [], warnings

    corpus = [new_doc] + [
        normalize_text(f"{c.get('title', '')} {c.get('description', '')}")
        for c in candidates
    ]

    try:
        if SKLEARN_AVAILABLE:
            vectorizer = TfidfVectorizer(
                stop_words="english",
                ngram_range=(1, 2),
                sublinear_tf=True,
            )
            tfidf_matrix = vectorizer.fit_transform(corpus)
            sim_scores = cosine_similarity(tfidf_matrix[0:1], tfidf_matrix[1:])[0]
        else:
            sim_scores = _pure_python_tfidf_cosine(corpus)
    except ValueError:
        warnings.append("Complaint text contains insufficient meaningful terms for TF-IDF vectorization.")
        return [], [], warnings

    all_matches: List[DuplicateMatch] = []
    for idx, candidate in enumerate(candidates):
        text_sim = float(sim_scores[idx])
        loc_bonus = _location_bonus(
            building,
            location,
            str(candidate.get("building", "")),
            str(candidate.get("location", "")),
        )
        cand_cat = str(candidate.get("category", "")).strip()
        cat_bonus = CATEGORY_BONUS if (category and cand_cat and category.lower() == cand_cat.lower()) else 0.0

        # Location/category bonuses boost complaints that already have some textual overlap
        # or share the exact same building and location.
        if text_sim >= 0.08 or (loc_bonus >= (BUILDING_BONUS + LOCATION_BONUS) and cat_bonus > 0):
            combined = min(1.0, text_sim + loc_bonus + cat_bonus)
        else:
            combined = text_sim

        all_matches.append(
            DuplicateMatch(
                complaint_id=str(candidate.get("id", "")),
                title=str(candidate.get("title", "")),
                building=str(candidate.get("building", "")),
                location=str(candidate.get("location", "")),
                category=cand_cat,
                status=str(candidate.get("status", "Pending")),
                text_similarity=round(text_sim, 4),
                location_bonus=round(loc_bonus, 4),
                category_bonus=round(cat_bonus, 4),
                combined_score=round(combined, 4),
            )
        )

    all_matches.sort(key=lambda m: m.combined_score, reverse=True)
    duplicates = [m for m in all_matches if m.combined_score >= threshold]
    return duplicates, all_matches, warnings


def analyze_complaint(
    title: str = "",
    description: str = "",
    building: str = "",
    location: str = "",
    existing_complaints: Optional[List[Dict[str, Any]]] = None,
    threshold: float = DEFAULT_SIMILARITY_THRESHOLD,
    exclude_id: Optional[str] = None,
) -> AnalysisResult:
    """Run full categorization, priority suggestion, and duplicate detection."""
    title_clean = (title or "").strip()
    desc_clean = (description or "").strip()
    building_clean = (building or "").strip()
    location_clean = (location or "").strip()

    try:
        clamped_threshold = max(0.05, min(0.99, float(threshold)))
    except (TypeError, ValueError):
        clamped_threshold = DEFAULT_SIMILARITY_THRESHOLD

    warnings: List[str] = []
    if not title_clean and not desc_clean:
        warnings.append("Both title and description are empty.")
    elif not desc_clean:
        warnings.append("Description is empty; analysis used title only.")

    category, confidence, cat_keywords, cat_scores = classify_category(title_clean, desc_clean)
    priority, reason, prio_keywords = suggest_priority(title_clean, desc_clean, category)

    duplicates, all_matches, dup_warnings = detect_duplicates(
        title=title_clean,
        description=desc_clean,
        building=building_clean,
        location=location_clean,
        category=category,
        existing_complaints=existing_complaints or [],
        threshold=clamped_threshold,
        exclude_id=exclude_id,
    )
    warnings.extend(dup_warnings)

    engine = "keyword+sklearn-tfidf-cosine" if SKLEARN_AVAILABLE else "keyword+pure-python-tfidf-cosine"
    return AnalysisResult(
        predicted_category=category,
        category_confidence=confidence,
        matched_category_keywords=cat_keywords,
        category_scores=cat_scores,
        suggested_priority=priority,
        priority_reason=reason,
        matched_priority_keywords=prio_keywords,
        requires_human_review=True,
        similarity_threshold=round(clamped_threshold, 2),
        potential_duplicates=[asdict(m) for m in duplicates],
        all_similarity_scores=[asdict(m) for m in all_matches[:10]],
        engine=engine,
        warnings=warnings,
    )
