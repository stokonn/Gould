#!/usr/bin/env python3
"""Audit the canonical bundled catalogue for duplicates, placeholders and technical artifacts.

The audit reads the shipped bundle (``app/src/main/assets/catalogue/musicbrainz-core-*``),
never a user's personal ``opus.db``, and emits a structured candidate report: every candidate
carries its stable catalogue id, composer id, title, identifiers, proposed action (KEEP, MERGE,
EXCLUDE), evidence, reason, confidence and the impact on artwork coverage.

Confidence policy (matches the Gould 0.18 catalogue-quality audit):

* HIGH  — exact duplicates with verified matching identity, artificial placeholder entries,
          obviously corrupt technical records, non-composition import artifacts. Only these may
          be cleaned up automatically.
* MEDIUM — similar titles that may be legitimate variants, ambiguous identities, possible
           duplicate arrangements. Reported for review, never removed automatically.
* LOW    — rare or unfamiliar works that merely look unusual, or works with incomplete metadata
           but a plausible identity. Reported only.

Usage:
    scripts/audit_canonical_catalogue.py                 # write the report and print a summary
    scripts/audit_canonical_catalogue.py --check         # regression gate: fail on broken
                                                          # invariants or leftover HIGH records
"""
import argparse
import gzip
import json
import re
import shutil
import sqlite3
import tempfile
import unicodedata
from pathlib import Path

REPO = Path(__file__).resolve().parents[1]
ROOT = REPO / "app/src/main/assets/catalogue"
BUNDLE_DIR = ROOT / "musicbrainz-core-20261205"
BUNDLE = BUNDLE_DIR / "catalogue.dbz"
EXCLUSIONS = REPO / "scripts/catalogue-exclusions.json"
# Bach records replaced by the curated Bach catalogue; see scripts/audit_bach_catalogue.py.
SUPERSEDED = REPO / "scripts/bach-superseded.json"
BACH_CATALOGUE = REPO / "app/src/main/assets/bach/bach-catalogue.json"
# Source dataset the curated bundle is rebuilt from; present in a rebuild checkout only.
DATASET = REPO / "build/curated-catalogue/dataset.json"
DEFAULT_REPORT = Path("docs/catalogue/catalogue-quality-audit.json")

UUID_RE = re.compile(r"^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
# MusicBrainz uses "[unknown work by X]" exclusively as a placeholder entity for works that
# are not individually identified; it is not a composition.
UNKNOWN_WORK_RE = re.compile(r"^\[unknown work by .+\]$", re.IGNORECASE)
# Bracketed titles that MusicBrainz editors supply for real, identified works
# (e.g. "[Capriccio] in G minor, HWV 483") are legitimate editorial reconstructions.
BRACKETED_RE = re.compile(r"^\[(?!unknown work by).+\]", re.IGNORECASE)
PLACEHOLDER_TITLES = {"no title", "[untitled]", "untitled", "unknown", "n/a", "none", "null"}
# Markers MusicBrainz uses in a disambiguation to name a derivative or editorial role.
VARIANT_MARKERS = ("arrangement", "arr.", "orch.", "orchestr", "transcription", "transcribed",
                   "for guitar", "for cello", "for violin", "for viola", "for flute", "for organ",
                   "for piano", "for harp", "rework", "re-imagin", "catch-all", "catch‐all",
                   "catch‑all", "version", "revision", "paraphrase", "simplified")


def extract_bundle(bundle: Path) -> Path:
    """Decompress the shipped bundle into a disposable file; never touch a personal database."""
    tmp = Path(tempfile.mkdtemp(prefix="gould-catalogue-audit-"))
    target = tmp / "catalogue.db"
    with gzip.open(bundle, "rb") as source, target.open("wb") as out:
        shutil.copyfileobj(source, out, 1 << 20)
    return target


def normalize_title(value: str) -> str:
    """Aggressive title key: accents folded, case folded, every separator dropped.

    Letters outside the Latin alphabet (Cyrillic, CJK, Hebrew …) are kept — folding them away
    would group unrelated works whose titles are simply not written in Latin letters.
    """
    value = "".join(c for c in unicodedata.normalize("NFD", value) if unicodedata.category(c) != "Mn")
    return "".join(c for c in value.lower() if c.isalnum())


def composers_of(conn, entity_key: int) -> list[dict]:
    rows = conn.execute(
        "SELECT a.id, a.title FROM relationships r JOIN entities a ON a.entityKey = r.toKey "
        "WHERE r.fromKey = ? AND r.type = 'credit' AND r.role = 'composer' "
        "ORDER BY a.title", (entity_key,)).fetchall()
    return [{"id": row[0], "name": row[1]} for row in rows]


def identifiers_of(conn, entity_key: int) -> dict:
    external = conn.execute(
        "SELECT provider, providerKind, externalId FROM external_identities "
        "WHERE entityKey = ? ORDER BY provider, providerKind", (entity_key,)).fetchall()
    aliases = conn.execute(
        "SELECT COUNT(*) FROM aliases WHERE entityKey = ?", (entity_key,)).fetchone()[0]
    return {"external": [f"{p}:{k}:{v}" for p, k, v in external], "aliasCount": aliases}


_ARTWORK_CACHE: dict[str, set[str]] = {}


def artwork_ids(manifest_path: Path) -> set[str]:
    """Work ids the artwork manifest maps; parsed once and cached for the whole audit."""
    key = str(manifest_path)
    if key not in _ARTWORK_CACHE:
        _ARTWORK_CACHE[key] = set()
        if manifest_path.is_file():
            manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
            _ARTWORK_CACHE[key] = set((manifest.get("works") or {}).keys())
    return _ARTWORK_CACHE[key]


def integrity_problems(conn) -> list[str]:
    problems = []
    if conn.execute("PRAGMA integrity_check").fetchone()[0] != "ok":
        problems.append("PRAGMA integrity_check failed")
    if conn.execute("PRAGMA foreign_key_check").fetchone() is not None:
        problems.append("PRAGMA foreign_key_check reported violations")
    checks = [
        ("orphan relationships", "SELECT COUNT(*) FROM relationships r WHERE NOT EXISTS "
                                 "(SELECT 1 FROM entities e WHERE e.entityKey = r.fromKey) OR NOT EXISTS "
                                 "(SELECT 1 FROM entities e WHERE e.entityKey = r.toKey)"),
        ("orphan aliases", "SELECT COUNT(*) FROM aliases a WHERE NOT EXISTS "
                           "(SELECT 1 FROM entities e WHERE e.entityKey = a.entityKey)"),
        ("orphan external identities", "SELECT COUNT(*) FROM external_identities x WHERE NOT EXISTS "
                                       "(SELECT 1 FROM entities e WHERE e.entityKey = x.entityKey)"),
        ("works without a composer credit", "SELECT COUNT(*) FROM works w WHERE NOT EXISTS "
                                            "(SELECT 1 FROM relationships r WHERE r.fromKey = w.entityKey "
                                            "AND r.type = 'credit' AND r.role = 'composer')"),
        ("composer credits targeting a non-artist", "SELECT COUNT(*) FROM relationships r WHERE r.type = 'credit' "
                                                    "AND r.role = 'composer' AND NOT EXISTS "
                                                    "(SELECT 1 FROM artists a WHERE a.entityKey = r.toKey)"),
        ("empty titles", "SELECT COUNT(*) FROM entities WHERE kind = 'work' AND TRIM(title) = ''"),
        ("non-composition work rows", "SELECT COUNT(*) FROM works WHERE workType <> 'composition'"),
        ("inactive work rows", "SELECT COUNT(*) FROM entities WHERE kind = 'work' AND status <> 'active'"),
    ]
    for label, sql in checks:
        count = conn.execute(sql).fetchone()[0]
        if count:
            problems.append(f"{label}: {count}")
    malformed = [row[0] for row in conn.execute("SELECT id FROM entities")
                 if not UUID_RE.match(row[0])]
    if malformed:
        problems.append(f"malformed canonical ids: {malformed[:5]}")
    return problems


def candidate_record(conn, entity_key: int, action: str, evidence: str, reason: str,
                     confidence: str, artwork_impact: str) -> dict:
    row = conn.execute("SELECT id, title, disambiguation FROM entities WHERE entityKey = ?",
                       (entity_key,)).fetchone()
    return {
        "catalogueId": row[0],
        "composer": composers_of(conn, entity_key),
        "title": row[1],
        "disambiguation": row[2],
        "identifiers": identifiers_of(conn, entity_key),
        "action": action,
        "evidence": evidence,
        "reason": reason,
        "confidence": confidence,
        "artworkImpact": artwork_impact,
    }


def audit_duplicates(conn) -> tuple[list[dict], dict]:
    """Duplicate detection on (composer set, separator-insensitive title)."""
    rows = conn.execute(
        "SELECT e.entityKey, e.title, e.disambiguation FROM works w "
        "JOIN entities e ON e.entityKey = w.entityKey").fetchall()
    groups: dict[tuple, list[int]] = {}
    composers: dict[int, list[dict]] = {}
    for entity_key, title, disambiguation in rows:
        composers[entity_key] = composers_of(conn, entity_key)
        key = (tuple(sorted(c["name"] for c in composers[entity_key])), normalize_title(title))
        groups.setdefault(key, []).append(entity_key)

    candidates = []
    for (composer_names, _), keys in sorted(groups.items()):
        if len(keys) < 2:
            continue
        entries = [conn.execute("SELECT title, disambiguation FROM entities WHERE entityKey = ?",
                                (key,)).fetchone() for key in keys]
        disambiguations = [(entry[1] or "").lower() for entry in entries]
        titles = [entry[0] for entry in entries]
        artwork = artwork_ids(ROOT / "artwork" / "manifest.json")
        impacted = [key for key in keys if conn.execute("SELECT id FROM entities WHERE entityKey = ?",
                                                        (key,)).fetchone()[0] in artwork]
        shared = (f"same composer(s) {', '.join(composer_names)} and identical titles after "
                  f"normalisation: {titles!r}")
        distinct_disambiguations = {entry[1] for entry in entries}
        has_variant_marker = any(any(marker in dis for marker in VARIANT_MARKERS)
                                 for dis in disambiguations)
        if has_variant_marker:
            action, confidence = "KEEP", "medium"
            reason = ("disambiguation names an arrangement, orchestration, version or editorial "
                      "role, so the records are legitimate variants of one composition")
        elif len(distinct_disambiguations) > 1:
            action, confidence = "KEEP", "medium"
            reason = ("the records are distinguished by their disambiguations (for example "
                      "different source works, films, orchestrations or editions), so they are "
                      "separate records that happen to share a title")
        else:
            action, confidence = "MERGE", "medium"
            reason = ("titles differ only by separators/spacing with no disambiguation "
                      "distinguishing the records; may be two MusicBrainz records of one work")
        evidence = shared + (f"; disambiguations {[entry[1] for entry in entries]!r}")
        for key, title in zip(keys, titles):
            record = candidate_record(conn, key, action, evidence, reason, confidence,
                                      "artwork mapped to this id" if key in impacted else "none")
            record["groupId"] = f"{composer_names}|{normalize_title(title)}"
            candidates.append(record)
    summary = {"groups": sum(1 for keys in groups.values() if len(keys) > 1),
               "records": sum(len(keys) for keys in groups.values() if len(keys) > 1)}
    return candidates, summary


def audit_placeholders(conn) -> tuple[list[dict], dict]:
    candidates = []
    counts = {"unknownWorkPlaceholders": 0, "bracketedEditorial": 0, "placeholderTitles": 0}
    rows = conn.execute(
        "SELECT e.entityKey, e.id, e.title, e.disambiguation FROM works w "
        "JOIN entities e ON e.entityKey = w.entityKey").fetchall()
    artwork = artwork_ids(ROOT / "artwork" / "manifest.json")
    for entity_key, record_id, title, disambiguation in rows:
        stripped = title.strip()
        lowered = stripped.lower()
        impact = "artwork mapped to this id" if record_id in artwork else "none"
        if UNKNOWN_WORK_RE.match(stripped):
            counts["unknownWorkPlaceholders"] += 1
            candidates.append(candidate_record(
                conn, entity_key, "EXCLUDE",
                f"title {stripped!r} is MusicBrainz's placeholder entity for unidentified works"
                + (f"; disambiguation {disambiguation!r}" if disambiguation else ""),
                "non-composition technical placeholder: the record names no identifiable "
                "composition, so it must not be listed as a work",
                "high", impact))
        elif lowered in PLACEHOLDER_TITLES or lowered.startswith("untitled"):
            counts["placeholderTitles"] += 1
            candidates.append(candidate_record(
                conn, entity_key, "KEEP",
                f"title {stripped!r} is unusual but the record carries a composer credit and "
                "a MusicBrainz identity",
                "placeholder-looking title that may still name a real work (a sketch, an "
                "untitled piece or a work catalogued under that name); not removable without "
                "evidence that the record is artificial",
                "low" if lowered.startswith("untitled") else "medium", impact))
        elif BRACKETED_RE.match(stripped):
            counts["bracketedEditorial"] += 1
            candidates.append(candidate_record(
                conn, entity_key, "KEEP",
                f"bracketed title {stripped!r} is an editorially supplied name for an identified "
                "work (MusicBrainz convention for reconstructed titles)",
                "legitimate editorial title, not an import artifact",
                "low", impact))
    return candidates, counts


def audit_catalogue_numbers(conn) -> dict:
    """Aggregate view of records sharing one catalogue number with different titles.

    Same-composer records such as ``K. 545 "Sonata facile"`` and ``K. 545 "Sonata semplice"``
    may be one composition recorded twice, but they may equally be a parent work and a variant,
    so they are counted and exemplified here rather than merged.
    """
    pattern = re.compile(
        r"\b(op\.?\s*\d+\s*(?:no\.?\s*\d+)?|K\.\s*\d+[a-z]*(?:/[0-9a-z]+)?|BWV\s*\d+|"
        r"S\.\s*\d+(?:\s*no\.?\s*\d+)?|D\.\s*\d+|HWV\s*\d+|R\.\s*\d+|Sz\.\s*\d+|"
        r"BB\s*\d+|L\.\s*\d+|Anh\.\s*\d+)\b", re.IGNORECASE)
    rows = conn.execute(
        "SELECT e.entityKey, e.title, e.disambiguation FROM works w "
        "JOIN entities e ON e.entityKey = w.entityKey").fetchall()
    composers: dict[int, list[str]] = {}
    groups: dict[tuple, list[int]] = {}
    for entity_key, title, _ in rows:
        composers[entity_key] = [c["name"] for c in composers_of(conn, entity_key)]
        # Movement rows ("...: I. Allegro") are intentionally catalogued separately.
        base = title.split(":", 1)[0]
        numbers = {re.sub(r"\s+", "", m.group(0)).lower() for m in pattern.finditer(base)}
        if not numbers:
            continue
        for number in numbers:
            groups.setdefault((tuple(sorted(composers[entity_key])), number), []).append(entity_key)
    duplicate_groups = 0
    duplicate_records = 0
    examples = []
    for (composer_names, number), keys in sorted(groups.items()):
        keys = sorted(set(keys))
        if len(keys) < 2:
            continue
        titles = {conn.execute("SELECT title FROM entities WHERE entityKey = ?",
                               (key,)).fetchone()[0].split(":", 1)[0] for key in keys}
        if len(titles) < 2:
            continue  # same base title: already covered by title-normalised duplicate detection
        duplicate_groups += 1
        duplicate_records += len(keys)
        if len(examples) < 25:
            examples.append({"composers": list(composer_names), "catalogueNumber": number,
                             "records": [{"catalogueId": conn.execute(
                                 "SELECT id FROM entities WHERE entityKey = ?", (key,)).fetchone()[0],
                                 "title": conn.execute(
                                     "SELECT title FROM entities WHERE entityKey = ?",
                                     (key,)).fetchone()[0]} for key in keys]})
    return {"groups": duplicate_groups, "records": duplicate_records, "examples": examples,
            "note": "medium-confidence candidates only; never merged automatically"}


def run_audit(db_path: Path, report_path: Path | None) -> dict:
    conn = sqlite3.connect(f"file:{db_path}?mode=ro", uri=True)
    try:
        totals = {
            "entities": conn.execute("SELECT COUNT(*) FROM entities").fetchone()[0],
            "works": conn.execute("SELECT COUNT(*) FROM works").fetchone()[0],
            "artists": conn.execute("SELECT COUNT(*) FROM artists").fetchone()[0],
            "composerCredits": conn.execute(
                "SELECT COUNT(*) FROM relationships WHERE type='credit' AND role='composer'").fetchone()[0],
            "aliases": conn.execute("SELECT COUNT(*) FROM aliases").fetchone()[0],
            "externalIdentities": conn.execute("SELECT COUNT(*) FROM external_identities").fetchone()[0],
        }
        problems = integrity_problems(conn)
        duplicates, duplicate_summary = audit_duplicates(conn)
        placeholders, placeholder_summary = audit_placeholders(conn)
        number_summary = audit_catalogue_numbers(conn)

        candidates = duplicates + placeholders
        high = [c for c in candidates if c["confidence"] == "high"]
        medium = [c for c in candidates if c["confidence"] == "medium"]
        low = [c for c in candidates if c["confidence"] == "low"]
        invalid_titles = [c for c in high if c["action"] == "EXCLUDE"]
        artwork = artwork_ids(ROOT / "artwork" / "manifest.json")
        known_ids = {row[0] for row in conn.execute("SELECT id FROM entities")}
        artwork_unknown = sorted(artwork - known_ids)

        report = {
            "formatVersion": 1,
            "bundle": "app/src/main/assets/catalogue/musicbrainz-core-20261205/catalogue.dbz",
            "totals": totals,
            "integrity": {"problems": problems, "ok": not problems},
            "duplicates": duplicate_summary,
            "catalogueNumberDuplicates": number_summary,
            "placeholders": placeholder_summary,
            "candidateCounts": {"high": len(high), "medium": len(medium), "low": len(low),
                                "total": len(candidates)},
            "highConfidenceExclusions": invalid_titles,
            "mediumConfidenceCandidates": [c for c in medium if c["action"] != "KEEP"],
            "lowConfidenceCandidates": low,
            "retainedForReview": {
                "keepMedium": [c for c in medium if c["action"] == "KEEP"],
                "note": ("Medium- and low-confidence candidates are retained in the catalogue "
                         "and listed here for later review; only HIGH-confidence records are "
                         "ever removed automatically.")},
            "artwork": {"mappedWorkIds": len(artwork), "mappedIdsMissingFromCatalogue": artwork_unknown},
        }
        if report_path:
            report_path.parent.mkdir(parents=True, exist_ok=True)
            report_path.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n",
                                   encoding="utf-8")
        return report
    finally:
        conn.close()


def check(db_path: Path, report: dict) -> list[str]:
    """Regression gate: integrity must hold and no HIGH-confidence invalid record may remain."""
    failures = [f"integrity: {problem}" for problem in report["integrity"]["problems"]]
    leftovers = [c["catalogueId"] for c in report["highConfidenceExclusions"]]
    if leftovers:
        failures.append(f"high-confidence invalid records still bundled: {leftovers}")
    if EXCLUSIONS.is_file():
        exclusions = json.loads(EXCLUSIONS.read_text(encoding="utf-8"))
        documented = {row["id"] for row in exclusions["excluded"]}
        for row in exclusions["excluded"]:
            if row.get("confidence") != "high" or row.get("action") != "EXCLUDE":
                failures.append(f"exclusion {row.get('id')!r} is not a high-confidence EXCLUDE entry")
            if not row.get("evidence") or not row.get("reason"):
                failures.append(f"exclusion {row.get('id')!r} lacks evidence or reason")
        conn = sqlite3.connect(f"file:{db_path}?mode=ro", uri=True)
        try:
            present = {row[0] for row in conn.execute(
                "SELECT id FROM entities WHERE id IN (%s)" % ",".join("?" for _ in documented),
                sorted(documented))} if documented else set()
        finally:
            conn.close()
        if present:
            failures.append(f"documented exclusions still present in the bundle: {sorted(present)}")
        # Every documented exclusion must be a record that really exists in the source dataset:
        # an id that was never there would mean the cleanup file invented a finding.
        if DATASET.is_file():
            dataset = json.loads(DATASET.read_text(encoding="utf-8"))
            dataset_ids = {work["id"] for composer in dataset for work in composer.get("works") or []}
            invented = documented - dataset_ids
            if invented:
                failures.append(f"exclusions reference ids absent from the source dataset: {sorted(invented)}")
    elif report["highConfidenceExclusions"]:
        failures.append("high-confidence exclusions exist but scripts/catalogue-exclusions.json is missing")
    if SUPERSEDED.is_file():
        # Every record superseded by the curated Bach catalogue must be gone from the bundle and
        # must still name a real curated work; a stale list would otherwise hide a real removal.
        document = json.loads(SUPERSEDED.read_text(encoding="utf-8"))
        canonical = json.loads(BACH_CATALOGUE.read_text(encoding="utf-8"))
        canonical_ids = {work["id"] for work in canonical["works"]}
        ids = [row["id"] for row in document.get("superseded") or []]
        if len(set(ids)) != len(ids):
            failures.append("bach-superseded.json contains duplicate ids")
        for row in document.get("superseded") or []:
            if row.get("canonicalId") not in canonical_ids:
                failures.append(f"superseded {row.get('id')!r} names an unknown curated work {row.get('canonicalId')!r}")
        conn = sqlite3.connect(f"file:{db_path}?mode=ro", uri=True)
        try:
            present = {row[0] for row in conn.execute(
                "SELECT id FROM entities WHERE id IN (%s)" % ",".join("?" for _ in ids), ids)} if ids else set()
        finally:
            conn.close()
        if present:
            failures.append(f"superseded Bach records still bundled: {sorted(present)}")
    if report["artwork"]["mappedIdsMissingFromCatalogue"]:
        failures.append("artwork mapped to ids absent from the catalogue: "
                        f"{report['artwork']['mappedIdsMissingFromCatalogue']}")
    return failures


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--bundle", type=Path, default=BUNDLE)
    parser.add_argument("--report", type=Path, default=DEFAULT_REPORT,
                        help="report path, relative to the repository root")
    parser.add_argument("--check", action="store_true",
                        help="exit non-zero when an invariant or a HIGH-confidence record fails")
    args = parser.parse_args()

    db = extract_bundle(args.bundle)
    report_path = args.report if args.report.is_absolute() else REPO / args.report
    try:
        report = run_audit(db, report_path)
    finally:
        shutil.rmtree(db.parent, ignore_errors=True)

    summary = {
        "totals": report["totals"],
        "integrityOk": report["integrity"]["ok"],
        "duplicates": report["duplicates"],
        "catalogueNumberDuplicates": {key: report["catalogueNumberDuplicates"][key]
                                      for key in ("groups", "records")},
        "placeholders": report["placeholders"],
        "candidateCounts": report["candidateCounts"],
        "report": str(args.report),
    }
    print(json.dumps(summary, ensure_ascii=False, indent=2))
    if args.check:
        # Re-run against a fresh extraction so `check` sees the same bundle the report describes.
        db = extract_bundle(args.bundle)
        try:
            failures = check(db, report)
        finally:
            shutil.rmtree(db.parent, ignore_errors=True)
        if failures:
            print(json.dumps({"ok": False, "failures": failures}, indent=2))
            raise SystemExit(1)
        print(json.dumps({"ok": True, "failures": []}, indent=2))
    raise SystemExit(0 if report["integrity"]["ok"] else 1)


if __name__ == "__main__":
    main()
