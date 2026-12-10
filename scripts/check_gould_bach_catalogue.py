#!/usr/bin/env python3
"""Static check for the curated Bach catalogue shipped with the app.

Fails when the manifest drifts from the reviewed shape: the exact 200 keyboard
works, unique BWV numbers, both Anna Magdalena notebooks with their own
attributions, collection links that resolve, movements numbered 1..n, and
artwork references that exist in the bundled, provenance-checked artwork
manifest. It never rewrites the manifest; run build_gould_bach_catalogue.py
for that.
"""
import json
import re
import sys
from pathlib import Path

MANIFEST = Path("app/src/main/assets/bach/bach-catalogue.json")
ARTWORK = Path("app/src/main/assets/catalogue/artwork/manifest.json")
COMPOSER_ID = "24f1766e-9635-4d58-a4d4-9413f9f98a4c"
EXPECTED_WORKS = 200


def problems(manifest, artwork_ids):
    found = []
    works = manifest.get("works") or []
    if len(works) != EXPECTED_WORKS:
        found.append(f"expected {EXPECTED_WORKS} works, found {len(works)}")
    if manifest.get("composer", {}).get("id") != COMPOSER_ID:
        found.append("composer id is not the bundled Bach artist id")
    if not manifest.get("composer", {}).get("biography", "").strip():
        found.append("composer biography is empty")
    if len(manifest.get("composer", {}).get("essentials") or []) < 4:
        found.append("composer essentials are incomplete")

    ids = [w.get("id") for w in works]
    if len(set(ids)) != len(ids) or any(not i for i in ids):
        found.append("work ids must be unique and non-empty")
    bwvs = [w.get("bwv") for w in works]
    if len(set(bwvs)) != len(bwvs) or any(not b for b in bwvs):
        found.append("BWV numbers must be unique and non-empty")

    set_ids = {s.get("id") for s in manifest.get("sets") or []}
    for w in works:
        bwv = w.get("bwv") or "?"
        number = w.get("bwvNumber")
        if not isinstance(number, int) or not 772 <= number <= 998:
            found.append(f"{bwv}: outside the reviewed keyboard/lute range")
        if w.get("set") not in set_ids:
            found.append(f"{bwv}: unknown set {w.get('set')}")
        if not (w.get("title") or "").strip():
            found.append(f"{bwv}: empty title")
        if not 0 <= len(w.get("movements") or []) <= 40:
            found.append(f"{bwv}: implausible movement count")
        positions = [m.get("position") for m in w.get("movements") or []]
        if positions != list(range(1, len(positions) + 1)):
            found.append(f"{bwv}: movements are not numbered 1..n")
        if w.get("arrangement") and not (w.get("note") or "").strip():
            found.append(f"{bwv}: arrangement without its model")
        if w.get("doubtful") and w.get("confidence") != "doubtful":
            found.append(f"{bwv}: doubtful work without doubtful confidence")
        if w.get("artworkWorkId") and artwork_ids and w["artworkWorkId"] not in artwork_ids:
            found.append(f"{bwv}: artwork id is not in the bundled artwork manifest")

    for row in manifest.get("sets") or []:
        if row.get("artworkWorkId") and artwork_ids and row["artworkWorkId"] not in artwork_ids:
            found.append(f"set {row.get('id')}: artwork id is not bundled")

    collections = manifest.get("collections") or []
    if [c.get("id") for c in collections] != ["amb-1722", "amb-1725"]:
        found.append("expected exactly the 1722 and 1725 notebooks")
    work_ids = set(ids)
    for collection in collections:
        entries = collection.get("entries") or []
        if not entries:
            found.append(f"{collection.get('id')}: no entries")
        for entry in entries:
            if not (entry.get("composer") or "").strip():
                found.append(f"{collection.get('id')}: entry without attribution")
            if entry.get("workId") and entry["workId"] not in work_ids:
                found.append(f"{collection.get('id')}: link to unknown work {entry['workId']}")
    if len(collections) == 2:
        others = [e for e in collections[1]["entries"] if e.get("composer") != "Johann Sebastian Bach"]
        if not others:
            found.append("the 1725 notebook must not attribute every entry to Bach")
        if not any(e.get("workId") for e in collections[1]["entries"]):
            found.append("the 1725 notebook must link works that already exist")
    return found


def main():
    if not MANIFEST.is_file():
        print(f"missing {MANIFEST}", file=sys.stderr)
        return 1
    artwork_ids = set()
    if ARTWORK.is_file():
        artwork_ids = set(json.loads(ARTWORK.read_text(encoding="utf-8"))["works"])
    manifest = json.loads(MANIFEST.read_text(encoding="utf-8"))
    found = problems(manifest, artwork_ids)
    if found:
        print("\n".join(found), file=sys.stderr)
        return 1
    movements = sum(len(w["movements"]) for w in manifest["works"])
    entries = sum(len(c["entries"]) for c in manifest["collections"])
    print(f"Bach catalogue ok: {len(manifest['works'])} works, {movements} movements, "
          f"{len(manifest['collections'])} collections, {entries} entries")
    return 0


if __name__ == "__main__":
    sys.exit(main())
