#!/usr/bin/env python3
"""Static check for the curated Chopin catalogue shipped with the app.

Fails when the manifest drifts from the reviewed shape: stable work/movement ids, unique
identifiers, every category populated, the documented groupings preserved (24 Preludes, 12 + 12
Études, four separate Ballades, three sonatas with their movements), explicit publication and
attribution states, resolvable collection links and artwork references that exist in the bundled,
provenance-checked artwork manifest and actually name the same opus.

It never rewrites the manifest; run build_gould_chopin_catalogue.py for that.
"""
import json
import re
import sys
from pathlib import Path

MANIFEST = Path("app/src/main/assets/chopin/chopin-catalogue.json")
ARTWORK = Path("app/src/main/assets/catalogue/artwork/manifest.json")
ASSETS = Path("app/src/main/assets")
COMPOSER_ID = "09ff1fe8-d61c-4b98-bb82-18487c74d7b7"

REQUIRED_SETS = {"ballades", "etudes", "impromptus", "mazurkas", "nocturnes", "polonaises",
                 "preludes", "rondos", "scherzos", "sonatas", "waltzes", "variations", "fantasies",
                 "other-piano", "concertos", "concertante", "chamber", "songs"}
CONFIDENCE = {"secure", "probable", "uncertain", "doubtful", "disputed"}
PUBLICATION = {"lifetime", "posthumous", "without opus"}


def opus(title):
    match = re.search(r"op\.\s*(?:posth\.\s*)?(\d+)", title, re.IGNORECASE)
    return int(match.group(1)) if match else None


def problems(manifest, artwork):
    found = []
    works = manifest.get("works") or []
    if len(works) < 100:
        found.append(f"implausibly small catalogue: {len(works)} works")
    composer = manifest.get("composer") or {}
    if composer.get("id") != COMPOSER_ID:
        found.append("composer id is not the bundled Chopin artist id")
    if not (composer.get("biography") or "").strip():
        found.append("composer biography is empty")
    if len(composer.get("essentials") or []) < 4:
        found.append("composer essentials are incomplete")
    if manifest.get("assetDir") != "chopin":
        found.append("assetDir must be the chopin asset directory")

    ids = [w.get("id") for w in works]
    if len(set(ids)) != len(ids) or any(not i for i in ids):
        found.append("work ids must be unique and non-empty")
    if any(not i.startswith("chopin-") for i in ids):
        found.append("every work id must use the chopin- prefix")
    catalogs = [w.get("catalog") for w in works]
    if len(set(catalogs)) != len(catalogs) or any(not c for c in catalogs):
        found.append("catalogue identifiers must be unique and non-empty")

    set_ids = {s.get("id") for s in manifest.get("sets") or []}
    missing = REQUIRED_SETS - set_ids
    if missing:
        found.append(f"missing categories: {sorted(missing)}")

    for w in works:
        label = w.get("id") or "?"
        if w.get("set") not in set_ids:
            found.append(f"{label}: unknown set {w.get('set')}")
        if w.get("confidence") not in CONFIDENCE:
            found.append(f"{label}: invalid confidence {w.get('confidence')}")
        if w.get("publication") not in PUBLICATION:
            found.append(f"{label}: invalid publication state {w.get('publication')}")
        if w.get("doubtful") and w.get("confidence") not in {"uncertain", "doubtful", "disputed"}:
            found.append(f"{label}: doubtful flag without an uncertain attribution")
        if not (w.get("title") or "").strip():
            found.append(f"{label}: empty title")
        if not w.get("identifiers"):
            found.append(f"{label}: no catalogue identifier recorded")
        if w.get("arrangement") and not (w.get("note") or "").strip():
            found.append(f"{label}: arrangement without its model")
        if w.get("publication") == "lifetime" and not (w.get("catalog") or "").startswith("Op."):
            found.append(f"{label}: lifetime publication without an opus number")
        if w.get("publication") == "posthumous" and "posth" not in (w.get("catalog") or ""):
            found.append(f"{label}: posthumous publication without a posthumous opus")
        if len(w.get("movements") or []) > 40:
            found.append(f"{label}: implausible movement count")
        positions = [m.get("position") for m in w.get("movements") or []]
        if positions != list(range(1, len(positions) + 1)):
            found.append(f"{label}: movements are not numbered 1..n")
        if w.get("artworkWorkId"):
            if artwork and w["artworkWorkId"] not in artwork:
                found.append(f"{label}: artwork id is not in the bundled artwork manifest")
            else:
                row = artwork.get(w["artworkWorkId"], {})
                expected = opus(w.get("catalog") or "")
                if expected is not None and opus(row.get("title", "")) != expected:
                    found.append(f"{label}: artwork names a different opus than the work")

    movement_ids = [m.get("id") for w in works for m in w.get("movements") or []]
    if len(set(movement_ids)) != len(movement_ids):
        found.append("movement ids must be globally unique")

    by_catalog = {w.get("catalog"): w for w in works}
    preludes = by_catalog.get("Op. 28")
    if not preludes or len(preludes["movements"]) != 24:
        found.append("Op. 28 must keep its 24 preludes as movements")
    elif preludes["movements"][0]["title"] != "Prelude no. 1 in C major":
        found.append("Op. 28 must begin with the C major prelude")
    for catalog in ("Op. 10", "Op. 25"):
        row = by_catalog.get(catalog)
        if not row or len(row["movements"]) != 12:
            found.append(f"{catalog} must keep its 12 études as movements")
    ballades = [w for w in works if w.get("set") == "ballades"]
    if len(ballades) != 4 or any(w["movements"] for w in ballades):
        found.append("the four Ballades must be four separate single-movement works")
    sonatas = [w for w in works if w.get("set") == "sonatas"]
    if len(sonatas) != 3 or any(len(w["movements"]) != 4 for w in sonatas):
        found.append("the three piano sonatas must be separate four-movement works")
    if not any(w.get("set") == "chamber" for w in works):
        found.append("chamber music must not be omitted")
    if not any(w.get("set") == "concertos" for w in works):
        found.append("the concertos must not be omitted")
    if not any(w.get("doubtful") for w in works):
        found.append("doubtful works must remain separately identifiable")
    if not any(w.get("publication") == "posthumous" for w in works):
        found.append("posthumous works must be represented")
    if not any(w.get("publication") == "without opus" for w in works):
        found.append("works without opus numbers must be represented")

    work_ids = set(ids)
    for collection in manifest.get("collections") or []:
        entries = collection.get("entries") or []
        if not entries:
            found.append(f"{collection.get('id')}: no entries")
        image = collection.get("image")
        if image:
            if not (ASSETS / image.get("asset", "")).is_file():
                found.append(f"{collection.get('id')}: collection image is not bundled")
            if not image.get("sourceUrl") or not image.get("license"):
                found.append(f"{collection.get('id')}: collection image without provenance")
        for entry in entries:
            if not (entry.get("composer") or "").strip():
                found.append(f"{collection.get('id')}: entry without attribution")
            if entry.get("workId") and entry["workId"] not in work_ids:
                found.append(f"{collection.get('id')}: link to unknown work {entry['workId']}")
    if len(manifest.get("collections") or []) < 2:
        found.append("the profile needs documented collections")
    return found


def main():
    if not MANIFEST.is_file():
        print(f"missing {MANIFEST}", file=sys.stderr)
        return 1
    artwork = {}
    if ARTWORK.is_file():
        artwork = json.loads(ARTWORK.read_text(encoding="utf-8"))["works"]
    manifest = json.loads(MANIFEST.read_text(encoding="utf-8"))
    found = problems(manifest, artwork)
    if found:
        print("\n".join(found), file=sys.stderr)
        return 1
    works = manifest["works"]
    movements = sum(len(w["movements"]) for w in works)
    confirmed = sum(1 for w in works if w["confidence"] == "secure")
    print(f"Chopin catalogue ok: {len(works)} works ({confirmed} confirmed), {movements} movements, "
          f"{len(manifest['collections'])} collections, "
          f"{sum(len(c['entries']) for c in manifest['collections'])} entries")
    return 0


if __name__ == "__main__":
    sys.exit(main())
