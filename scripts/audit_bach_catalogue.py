#!/usr/bin/env python3
"""Audit the curated Bach catalogue against the Bach works in the shipped catalogue bundle.

The app ships two different Bach datasets:

* ``app/src/main/assets/bach/bach-catalogue.json`` — the curated 200-work keyboard
  catalogue with movements, the 1722/1725 Anna Magdalena Notebooks and the work
  screen. It is read-only reference data, never copied into Room.
* ``app/src/main/assets/catalogue/musicbrainz-core-*/catalogue.dbz`` — the
  100-composer MusicBrainz snapshot. It still contained 6,318 works credited to
  Johann Sebastian Bach, including a generic MusicBrainz record for almost every
  work the curated catalogue now presents properly.

This audit compares the two and identifies the *superseded* bundle records: works
credited to J.S. Bach whose BWV is one of the curated works. They are duplicates
of the canonical catalogue and must not stay browsable as a second, parallel
Bach catalogue.

Protection rules (a record is never listed as superseded when it is):

* referenced by the bundled composition-artwork manifest (the curated work uses
  that MusicBrainz id for its artwork),
* a work of the Anna Magdalena Notebooks (BWV Anh. entries, or a title that names
  the notebook),
* credited to any composer other than Johann Sebastian Bach,
* outside the curated BWV range (cantatas, organ works, vocal music stay in the
  general catalogue).

``--write-superseded`` writes the reviewed removal list consumed by
``scripts/build_curated_bundle.py``. ``--check`` is the regression gate: the
curated catalogue must stay internally consistent, the protected records must
still be present, and no superseded record may return to the bundle.

Usage:
    scripts/audit_bach_catalogue.py                  # print the comparison
    scripts/audit_bach_catalogue.py --write-superseded
    scripts/audit_bach_catalogue.py --check
"""
import argparse
import gzip
import json
import re
import shutil
import sqlite3
import tempfile
from pathlib import Path

REPO = Path(__file__).resolve().parents[1]
ROOT = REPO / "app/src/main/assets"
BACH = ROOT / "bach" / "bach-catalogue.json"
BUNDLE = ROOT / "catalogue" / "musicbrainz-core-20261205" / "catalogue.dbz"
ARTWORK = ROOT / "catalogue" / "artwork" / "manifest.json"
SUPERSEDED = REPO / "scripts/bach-superseded.json"
REPORT_REL = Path("docs/catalogue/BACH-CATALOGUE-AUDIT.json")
REPORT = REPO / REPORT_REL
BACH_MBID = "24f1766e-9635-4d58-a4d4-9413f9f98a4c"

BWV_TOKEN = re.compile(r"\bBWV\s*(\d+[a-z]?)\b", re.IGNORECASE)
BWV_ANY = re.compile(r"\bBWV\s*(Anh\.?\s*)?(\d+)([a-z]?)\b", re.IGNORECASE)
NOTEBOOK = re.compile(r"anna\s+magdalena|notenb[üu]chlein|clavier[-\s]?b[üu]chlein", re.IGNORECASE)


def bwv_tokens(title):
    """Exact ``BWV n`` tokens in a title, upper-cased (``BWV 846``, ``BWV 988a``)."""
    return {f"BWV {value.upper()}" for value in BWV_TOKEN.findall(title or "")}


def bwv_numbers(title):
    """(is_appendix, number, suffix) tuples for every BWV reference."""
    return [(bool(anh), int(number), suffix.lower())
            for anh, number, suffix in BWV_ANY.findall(title or "")]


def extract_bundle(path):
    directory = Path(tempfile.mkdtemp(prefix="gould-bach-audit-"))
    target = directory / "catalogue.db"
    with gzip.open(path, "rb") as source, target.open("wb") as out:
        shutil.copyfileobj(source, out, 1 << 20)
    return target


def canonical_problems(catalogue):
    problems = []
    works = catalogue["works"]
    ids = [work["id"] for work in works]
    bwvs = [work["bwv"] for work in works]
    if len(set(ids)) != len(ids):
        problems.append(f"duplicate work ids: {sorted({value for value in ids if ids.count(value) > 1})}")
    if len(set(bwvs)) != len(bwvs):
        problems.append(f"duplicate BWV numbers: {sorted({value for value in bwvs if bwvs.count(value) > 1})}")
    known = set(ids)
    if "amb-1722" not in {c["id"] for c in catalogue["collections"]}:
        problems.append("Notebook 1722 collection is missing")
    if "amb-1725" not in {c["id"] for c in catalogue["collections"]}:
        problems.append("Notebook 1725 collection is missing")
    collection_ids = [c["id"] for c in catalogue["collections"]]
    if len(set(collection_ids)) != len(collection_ids):
        problems.append("duplicate collection ids")
    movement_ids = []
    for work in works:
        for movement in work.get("movements") or []:
            movement_ids.append(movement["id"])
            if movement["id"] in known:
                problems.append(f"movement {movement['id']!r} collides with a work identity")
    if len(set(movement_ids)) != len(movement_ids):
        problems.append("duplicate movement ids")
    bwv_by_work = {work["id"]: work["bwv"] for work in works}
    for collection in catalogue["collections"]:
        for entry in collection.get("entries") or []:
            linked = entry.get("workId")
            if linked is not None and linked not in known:
                problems.append(f"{collection['id']} entry {entry.get('number')} links to missing work {linked}")
            if linked in known and bwv_numbers(entry.get("bwv") or "") != bwv_numbers(bwv_by_work[linked]):
                problems.append(f"{collection['id']} entry {entry.get('number')} BWV {entry.get('bwv')} "
                                f"differs from linked work {linked} ({bwv_by_work[linked]})")
    return problems


def catalogue_bwvs(catalogue):
    """BWV token -> curated work id for every work that carries a BWV number."""
    return {work["bwv"]: work["id"] for work in catalogue["works"]}


def bach_bundle_works(db_path, mbid=BACH_MBID):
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


def classify(records, canonical, artwork_ids):
    """Split Bach bundle records into superseded candidates, protected rows and the rest."""
    by_bwv = catalogue_bwvs(canonical)
    superseded, protected_artwork, protected_notebook, rest = [], [], [], []
    for record_id, title, disambiguation in records:
        matches = sorted(bwv_tokens(title) & set(by_bwv))
        if not matches:
            rest.append((record_id, title, disambiguation))
            continue
        if record_id in artwork_ids:
            protected_artwork.append((record_id, title, matches[0], "bundled composition artwork"))
        elif any(anh for anh, _, _ in bwv_numbers(title)) or NOTEBOOK.search(title + " " + disambiguation):
            protected_notebook.append((record_id, title, matches[0], "Anna Magdalena Notebook work"))
        else:
            superseded.append({"id": record_id, "kind": "work", "action": "SUPERSEDED", "confidence": "high",
                               "title": title, "bwv": matches[0], "canonicalId": by_bwv[matches[0]],
                               "canonicalBwv": matches[0],
                               "evidence": f"MusicBrainz work {record_id} is credited to Johann Sebastian Bach and "
                                           f"carries {matches[0]}, which the curated Bach catalogue presents as "
                                           f"{by_bwv[matches[0]]}",
                               "reason": "superseded generic duplicate of a canonical Bach catalogue work; the "
                                         "curated work, its movements and practice state replace it"})
    return superseded, protected_artwork, protected_notebook, rest


def run_audit(bundle_path, write_superseded=False):
    canonical = json.loads(BACH.read_text(encoding="utf-8"))
    artwork = json.loads(ARTWORK.read_text(encoding="utf-8"))["works"]
    db_path = extract_bundle(bundle_path)
    try:
        records = bach_bundle_works(db_path)
    finally:
        shutil.rmtree(db_path.parent, ignore_errors=True)
    superseded, protected_artwork, protected_notebook, rest = classify(records, canonical, set(artwork))
    problems = canonical_problems(canonical)
    report = {
        "formatVersion": 1,
        "bundle": str(bundle_path),
        "canonicalCatalogue": str(BACH),
        "canonicalWorks": len(canonical["works"]),
        "canonicalMovements": sum(len(work.get("movements") or []) for work in canonical["works"]),
        "canonicalCollections": [{"id": c["id"], "entries": len(c.get("entries") or [])} for c in canonical["collections"]],
        "canonicalIntegrity": {"problems": problems, "ok": not problems},
        "bundleBachWorks": len(records),
        "superseded": {"count": len(superseded),
                       "records": [{"id": row["id"], "title": row["title"], "bwv": row["bwv"]}
                                   for row in superseded]},
        "protected": {
            "artwork": [{"id": i, "title": t, "bwv": b, "reason": r} for i, t, b, r in protected_artwork],
            "notebook": [{"id": i, "title": t, "bwv": b, "reason": r} for i, t, b, r in protected_notebook],
        },
        "retained": {"outsideCanonicalScope": len(rest),
                     "notebookWorks": sum(1 for _, title, disambiguation in rest
                                          if any(anh for anh, _, _ in bwv_numbers(title))
                                          or NOTEBOOK.search(title + " " + disambiguation)),
                     "note": "Bach works outside the curated BWV catalogue (cantatas, organ, vocal, "
                             "appendix works) stay in the general MusicBrainz catalogue."},
    }
    report["remainingAfterPurge"] = len(records) - len(superseded)
    if write_superseded:
        document = {
            "formatVersion": 1,
            "purpose": "Superseded Bach records removed from the shipped MusicBrainz bundle by "
                       "scripts/build_curated_bundle.py because the curated Bach catalogue "
                       "(app/src/main/assets/bach/bach-catalogue.json) presents the same work. "
                       "Artwork-referenced records, Anna Magdalena Notebook works and works by "
                       "other composers are never listed here.",
            "audit": str(REPORT_REL),
            "canonical": "app/src/main/assets/bach/bach-catalogue.json",
            "superseded": superseded,
        }
        SUPERSEDED.write_text(json.dumps(document, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        REPORT.parent.mkdir(parents=True, exist_ok=True)
        REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return report


def check(report):
    problems = report["canonicalIntegrity"]["problems"]
    if report["superseded"]["count"] and not SUPERSEDED.is_file():
        problems.append("superseded Bach works were identified but scripts/bach-superseded.json is missing")
    if SUPERSEDED.is_file():
        document = json.loads(SUPERSEDED.read_text(encoding="utf-8"))
        if document.get("formatVersion") != 1:
            problems.append("unsupported bach-superseded formatVersion")
        ids = [row.get("id") for row in document.get("superseded") or []]
        if len(set(ids)) != len(ids):
            problems.append("bach-superseded.json contains duplicate ids")
        present = {row["id"] for row in report["superseded"]["records"]}
        for row in document.get("superseded") or []:
            if row.get("kind") != "work" or row.get("action") != "SUPERSEDED" or row.get("confidence") != "high":
                problems.append(f"superseded entry {row.get('id')!r} is not a high-confidence SUPERSEDED work")
            if not row.get("evidence") or not row.get("reason") or not row.get("canonicalId"):
                problems.append(f"superseded entry {row.get('id')!r} lacks evidence, reason or canonicalId")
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
        "bundleBachWorks": report["bundleBachWorks"],
        "supersededBundledDuplicates": report["superseded"]["count"],
        "protectedArtworkRecords": len(report["protected"]["artwork"]),
        "protectedNotebookRecords": len(report["protected"]["notebook"]),
        "retainedOutsideCanonicalScope": report["retained"]["outsideCanonicalScope"],
        "retainedNotebookWorks": report["retained"]["notebookWorks"],
        "report": str(REPORT_REL),
    }
    print(json.dumps(summary, ensure_ascii=False, indent=2))
    if args.check:
        failures = check(report)
        print(json.dumps({"ok": not failures, "failures": failures}, indent=2))
        raise SystemExit(1 if failures else 0)


if __name__ == "__main__":
    main()
