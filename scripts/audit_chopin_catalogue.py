#!/usr/bin/env python3
"""Audit the curated Chopin catalogue against the bundled MusicBrainz works.

The app ships two different Chopin datasets:

* ``app/src/main/assets/chopin/chopin-catalogue.json`` — the curated catalogue
  with movements, publication state and artwork references.
* ``app/src/main/assets/catalogue/musicbrainz-core-*/catalogue.dbz`` — the
  100-composer MusicBrainz snapshot, which still contains generic records for
  works the curated catalogue now presents properly.

This audit identifies only *demonstrably* superseded bundle records. A record is
removed only when all of these hold:

* it is credited to Frédéric Chopin in the bundle,
* its normalized title matches the curated work (exact or curated title prefix),
* its opus number or B./KK catalogue identifier matches that curated work,
* the curated work is ``secure`` (uncertain, doubtful and disputed works stay),
* it is not a movement-level record, arrangement, transcription, orchestration
  or version (those are distinct works and stay in the general catalogue),
* it is not a bundled artwork source.

The resulting reviewed list is consumed by ``scripts/build_curated_bundle.py``.
``--check`` is the regression gate: no listed id may return to the bundle and
every listed entry must still name a curated, secure, non-artwork work.

Usage:
    scripts/audit_chopin_catalogue.py
    scripts/audit_chopin_catalogue.py --write-superseded
    scripts/audit_chopin_catalogue.py --check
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
ROOT = REPO / "app/src/main/assets"
CHOPIN = ROOT / "chopin" / "chopin-catalogue.json"
BUNDLE = ROOT / "catalogue" / "musicbrainz-core-20261205" / "catalogue.dbz"
ARTWORK = ROOT / "catalogue" / "artwork" / "manifest.json"
SUPERSEDED = REPO / "scripts/chopin-superseded.json"
REPORT_REL = Path("docs/catalogue/CHOPIN-CATALOGUE-AUDIT.json")
REPORT = REPO / REPORT_REL
CHOPIN_MBID = "09ff1fe8-d61c-4b98-bb82-18487c74d7b7"

OPUS = re.compile(r"\bop(?:us)?\.?\s*(?:posth\.?\s*)?(\d+)(?:\s*/\s*(\d+))?", re.IGNORECASE)
IDENTIFIER = re.compile(r"\b(B|KK|WN)\.?\s*([IVXa-z]*)\s*(\d+)([a-z]?)(?:\s*[/\u2013-]\s*(\d+))?")
ARRANGEMENT = re.compile(
    r"arrang|transcri|orchestr|orch\.|simplif|version|paraphrase|rework|"
    r"for (violin|orchestra|cello|two|piano and|chamber|string|wind|guitar|flute|choir)",
    re.IGNORECASE,
)


def normalize(value):
    value = (value or "").replace("\u2010", "-").replace("\u2011", "-")
    value = "".join(c for c in unicodedata.normalize("NFD", value) if unicodedata.category(c) != "Mn").lower()
    value = re.sub(r"\bop(?:us)?\.?\s*(?:posth\.?\s*)?\d+(?:\s*/\s*\d+)?\b", " ", value)
    value = re.sub(r"\b(?:b|kk|wn)\.?\s*[ivxa-z]*\s*\d+[a-z]?(?:\s*[/\u2013-]\s*\d+)?\b", " ", value)
    value = re.sub(r"[^a-z0-9]+", " ", value)
    return re.sub(r"\s+", " ", value).strip()


def opus_of(title):
    match = OPUS.search(title or "")
    return (int(match.group(1)), int(match.group(2)) if match.group(2) else None) if match else None


def identifiers_of(title):
    found = set()
    for match in IDENTIFIER.finditer(title or ""):
        found.add((match.group(1).upper(), normalize(match.group(2)), int(match.group(3))))
    return found


def identifier_keys(work):
    """B./KK identities of a curated work, reduced to (kind, roman prefix, number)."""
    keys = set()
    for value in [work.get("catalog") or ""] + [row.get("value", "") for row in work.get("identifiers") or []]:
        match = IDENTIFIER.match(value)
        if match:
            keys.add((match.group(1).upper(), normalize(match.group(2)), int(match.group(3))))
    return keys


def extract_bundle(path):
    directory = Path(tempfile.mkdtemp(prefix="gould-chopin-audit-"))
    target = directory / "catalogue.db"
    with gzip.open(path, "rb") as source, target.open("wb") as out:
        shutil.copyfileobj(source, out, 1 << 20)
    return target


def chopin_bundle_works(db_path, mbid=CHOPIN_MBID):
    connection = sqlite3.connect(f"file:{db_path}?mode=ro", uri=True)
    try:
        return connection.execute(
            "SELECT e.id, e.title, COALESCE(e.disambiguation, '') FROM works w "
            "JOIN entities e ON e.entityKey = w.entityKey "
            "JOIN relationships r ON r.fromKey = w.entityKey AND r.type = 'credit' AND r.role = 'composer' "
            "WHERE r.toKey = (SELECT entityKey FROM entities WHERE id = ?) ORDER BY e.title",
            (mbid,)).fetchall()
    finally:
        connection.close()


def catalogue_problems(catalogue):
    problems = []
    works = catalogue["works"]
    ids = [work["id"] for work in works]
    if len(set(ids)) != len(ids):
        problems.append(f"duplicate work ids: {sorted({value for value in ids if ids.count(value) > 1})}")
    movements = [movement["id"] for work in works for movement in work.get("movements") or []]
    if len(set(movements)) != len(movements):
        problems.append("duplicate movement ids")
    if set(movements) & set(ids):
        problems.append("a movement id collides with a work id")
    known = set(ids)
    for work in works:
        if not work.get("title") or not str(work["title"]).strip():
            problems.append(f"work {work.get('id')!r} has no title")
        for collection in catalogue["collections"]:
            for entry in collection.get("entries") or []:
                if entry.get("workId") is not None and entry["workId"] not in known:
                    problems.append(f"{collection['id']} links to missing work {entry['workId']}")
    return problems


def match(record_title, works):
    core = normalize(record_title)
    if len(core) < 8:
        return None
    opus = opus_of(record_title)
    identifiers = identifiers_of(record_title)
    best = None
    for work in works:
        curated_core = normalize(work["title"])
        if not curated_core or not (core == curated_core or core.startswith(curated_core)):
            continue
        matched = bool(opus and work.get("catalogNumber") and opus[0] == work["catalogNumber"])
        if not matched and identifiers:
            matched = bool(identifiers & identifier_keys(work))
        if matched:
            best = work
            break
    return best


def classify(records, catalogue, artwork_ids):
    superseded, protected = [], []
    for record_id, title, disambiguation in records:
        if record_id in artwork_ids:
            protected.append((record_id, title, "bundled composition artwork"))
            continue
        work = match(title, catalogue["works"])
        if work is None:
            continue
        if ":" in title:
            protected.append((record_id, title, "movement-level record; kept as a distinct generic work"))
            continue
        if ARRANGEMENT.search(disambiguation or ""):
            protected.append((record_id, title, f"arrangement/version: {disambiguation}"))
            continue
        if work.get("confidence") != "secure" or work.get("doubtful"):
            protected.append((record_id, title, f"curated work is {work.get('confidence')} / uncertain: {work['id']}"))
            continue
        superseded.append({
            "id": record_id, "kind": "work", "action": "SUPERSEDED", "confidence": "high",
            "title": title, "canonicalId": work["id"], "canonicalCatalog": work.get("catalog") or "",
            "canonicalTitle": work["title"],
            "evidence": f"MusicBrainz work {record_id} is credited to Frédéric Chopin with the same "
                        f"normalized title and catalogue identity as the curated work {work['id']} "
                        f"({work.get('catalog') or work.get('title')})",
            "reason": "superseded generic duplicate of a curated Chopin work; the curated work, its "
                      "movements and practice state replace it",
        })
    return superseded, protected


def run_audit(bundle_path, write_superseded=False):
    catalogue = json.loads(CHOPIN.read_text(encoding="utf-8"))
    artwork = set((json.loads(ARTWORK.read_text(encoding="utf-8")).get("works") or {}).keys())
    db_path = extract_bundle(bundle_path)
    try:
        records = chopin_bundle_works(db_path)
    finally:
        shutil.rmtree(db_path.parent, ignore_errors=True)
    superseded, protected = classify(records, catalogue, artwork)
    problems = catalogue_problems(catalogue)
    report = {
        "formatVersion": 1,
        "bundle": str(bundle_path),
        "canonicalCatalogue": str(CHOPIN),
        "canonicalWorks": len(catalogue["works"]),
        "canonicalMovements": sum(len(work.get("movements") or []) for work in catalogue["works"]),
        "canonicalIntegrity": {"problems": problems, "ok": not problems},
        "bundleChopinWorks": len(records),
        "superseded": {
            "count": len(superseded),
            "records": [{"id": row["id"], "title": row["title"], "canonicalId": row["canonicalId"],
                         "canonicalCatalog": row["canonicalCatalog"]} for row in superseded],
        },
        "protected": [{"id": record_id, "title": title, "reason": reason}
                      for record_id, title, reason in protected],
        "retained": {
            "outsideCuratedScopeOrNotDirectDuplicates": len(records) - len(superseded) - len(protected),
            "note": "Chopin works outside the curated scope, movements, arrangements and uncertain "
                    "works remain in the general MusicBrainz catalogue.",
        },
    }
    report["remainingAfterPurge"] = len(records) - len(superseded)
    if write_superseded:
        document = {
            "formatVersion": 1,
            "purpose": "Superseded Chopin records removed from the shipped MusicBrainz bundle by "
                       "scripts/build_curated_bundle.py because the curated Chopin catalogue "
                       "(app/src/main/assets/chopin/chopin-catalogue.json) presents the same work. "
                       "Artwork-referenced records, movements, arrangements and uncertain works are "
                       "never listed here.",
            "audit": str(REPORT_REL),
            "canonical": "app/src/main/assets/chopin/chopin-catalogue.json",
            "superseded": superseded,
        }
        SUPERSEDED.write_text(json.dumps(document, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        REPORT.parent.mkdir(parents=True, exist_ok=True)
        REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return report


def check(report):
    problems = list(report["canonicalIntegrity"]["problems"])
    if report["superseded"]["count"]:
        problems.append(f"{report['superseded']['count']} superseded Chopin records are still bundled")
    document = json.loads(SUPERSEDED.read_text(encoding="utf-8"))
    if document.get("formatVersion") != 1:
        problems.append("unsupported chopin-superseded formatVersion")
    catalogue = json.loads(CHOPIN.read_text(encoding="utf-8"))
    works = {work["id"]: work for work in catalogue["works"]}
    artwork = set((json.loads(ARTWORK.read_text(encoding="utf-8")).get("works") or {}).keys())
    ids = [row.get("id") for row in document.get("superseded") or []]
    if len(set(ids)) != len(ids):
        problems.append("chopin-superseded.json contains duplicate ids")
    present = {row["id"] for row in report["superseded"]["records"]}
    for row in document.get("superseded") or []:
        if row.get("kind") != "work" or row.get("action") != "SUPERSEDED" or row.get("confidence") != "high":
            problems.append(f"superseded entry {row.get('id')!r} is not a high-confidence SUPERSEDED work")
        if not row.get("evidence") or not row.get("reason") or not row.get("canonicalId"):
            problems.append(f"superseded entry {row.get('id')!r} lacks evidence, reason or canonicalId")
        work = works.get(row.get("canonicalId"))
        if work is None:
            problems.append(f"superseded entry {row.get('id')!r} names an unknown curated work")
        elif work.get("confidence") != "secure" or work.get("doubtful"):
            problems.append(f"superseded entry {row.get('id')!r} removes a record for an uncertain curated work")
        if row["id"] in artwork:
            problems.append(f"superseded entry {row['id']!r} is a bundled artwork source")
        if row["id"] in present:
            problems.append(f"superseded work {row['id']!r} is still bundled")
    return problems


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--bundle", type=Path, default=BUNDLE)
    parser.add_argument("--write-superseded", action="store_true")
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    report = run_audit(args.bundle, args.write_superseded)
    summary = {
        "canonicalWorks": report["canonicalWorks"],
        "canonicalMovements": report["canonicalMovements"],
        "canonicalIntegrity": report["canonicalIntegrity"],
        "bundleChopinWorks": report["bundleChopinWorks"],
        "supersededBundledDuplicates": report["superseded"]["count"],
        "protectedRecords": len(report["protected"]),
        "retainedOutsideCuratedScope": report["retained"]["outsideCuratedScopeOrNotDirectDuplicates"],
        "report": str(REPORT_REL),
    }
    print(json.dumps(summary, ensure_ascii=False, indent=2))
    if args.check:
        failures = check(report)
        print(json.dumps({"ok": not failures, "failures": failures}, indent=2))
        raise SystemExit(1 if failures else 0)


if __name__ == "__main__":
    main()
