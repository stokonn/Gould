#!/usr/bin/env python3
"""Validate artwork coverage for every curated Gould Catalogue 3.0 work.

Each of the 324 curated works must resolve to either:

1. its own bundled, hash-verified work artwork (matched only by canonical CID or an
   explicit manifest alias), or
2. a bundled, hash-verified composer portrait with full credit and licence metadata
   (matched only by the work's exact composer key).

Legacy artwork entries for unresolved source identities are retained for provenance
but never count as coverage and are never shown. No lookup uses work titles.
"""
import argparse
import hashlib
import json
import sys
from datetime import date
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / "app/src/main/assets/catalogue"
V3 = BASE / "gould-catalogue-v3"
ARTWORK_DIR = BASE / "artwork"
PORTRAIT_DIR = BASE / "portraits"
PD_LICENCE_TOKENS = ("public domain", "pd-", "cc0", "cc-zero", "no restrictions")


def sha256_file(path):
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


def load_text_json(path):
    return json.loads(path.read_text(encoding="utf-8"))


def validate_entry(label, entry, directory, require_title, problems):
    for field in ("asset", "sha256", "license", "credit", "sourceUrl", "author"):
        if not str(entry.get(field) or "").strip():
            problems.append(f"{label}: missing {field}")
    if require_title and not str(entry.get("title") or "").strip():
        problems.append(f"{label}: missing title")
    if not str(entry.get("sourceUrl") or "").startswith("https://commons.wikimedia.org/wiki/File:"):
        problems.append(f"{label}: bad sourceUrl")
    licence = str(entry.get("license") or "").lower()
    if not any(token in licence for token in PD_LICENCE_TOKENS):
        problems.append(f"{label}: not a public-domain/CC0 licence ({entry.get('license')!r})")
    asset = str(entry.get("asset") or "")
    if not asset.startswith("artwork/") and not asset.startswith("portraits/"):
        problems.append(f"{label}: asset prefix ({asset!r})")
        return
    path = directory / asset
    if not path.is_file():
        problems.append(f"{label}: missing file {asset}")
        return
    data = path.read_bytes()
    if entry.get("bytes") not in (None, len(data)):
        problems.append(f"{label}: byte count mismatch")
    if entry.get("sha256") and sha256_file(path) != entry["sha256"]:
        problems.append(f"{label}: sha256 mismatch")
    if not (int(entry.get("width") or 0) > 0 and int(entry.get("height") or 0) > 0):
        problems.append(f"{label}: bad dimensions")


def lookup_artwork(works, aliases, candidates):
    for key in candidates:
        if not key:
            continue
        if key in works:
            return key, works[key]
        target = aliases.get(key)
        if target in works:
            return target, works[target]
    return None, None


def lookup_portrait(composers, aliases, candidates):
    for key in candidates:
        if not key:
            continue
        if key in composers:
            return key, composers[key]
        target = aliases.get(key)
        if target in composers:
            return target, composers[target]
    return None, None


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--report", type=Path, help="Write a JSON coverage report here")
    args = parser.parse_args()

    identity = load_text_json(V3 / "identity-manifest.json")
    artwork_manifest = load_text_json(V3 / "artwork-manifest.json")
    portrait_manifest = load_text_json(V3 / "portrait-manifest.json")

    entities = identity["entities"]
    works = [entity for entity in entities if entity.get("kind") == "work"]
    composer_by_key = {
        entity["key"]: entity for entity in entities if entity.get("kind") == "composer"
    }
    artwork_entries = artwork_manifest.get("works") or {}
    artwork_aliases = artwork_manifest.get("aliases") or {}
    portrait_entries = portrait_manifest.get("composers") or {}
    portrait_aliases = portrait_manifest.get("aliases") or {}
    unresolved_legacy = {
        row.get("legacyId")
        for row in identity.get("aliases", [])
        if row.get("kind") == "work" and row.get("entityKey") is None
    }

    problems = []
    work_specific = []
    portrait_fallback = []
    uncovered = []
    per_composer = {}

    for work in works:
        cid = work["cid"]
        composer_entity = composer_by_key.get(work.get("composerKey"))
        composer_cid = composer_entity.get("cid") if composer_entity else None
        composer_name = composer_entity.get("name") if composer_entity else None
        record = work.get("record") or {}
        art_key, art_entry = lookup_artwork(
            artwork_entries, artwork_aliases,
            [cid, work.get("legacyId"), record.get("artworkWorkId")],
        )
        if art_key:
            validate_entry(f"work artwork {cid} -> {art_key}", art_entry, BASE, True, problems)
            work_specific.append(cid)
        else:
            portrait_key, portrait_entry = lookup_portrait(
                portrait_entries, portrait_aliases, [composer_cid],
            )
            if portrait_key:
                validate_entry(
                    f"composer portrait {composer_cid} for {cid}",
                    portrait_entry, BASE, False, problems,
                )
                # A portrait fallback is only credited when it names the composer (or entry).
                if not str(portrait_entry.get("name") or "").strip() and not composer_name:
                    problems.append(f"portrait {portrait_key}: missing composer name")
                portrait_fallback.append(cid)
            else:
                uncovered.append(cid)
        bucket = per_composer.setdefault(composer_name or composer_cid or "unknown",
                                         {"total": 0, "workArtwork": 0, "portraitFallback": 0})
        bucket["total"] += 1
        if art_key:
            bucket["workArtwork"] += 1
        elif composer_cid:
            bucket["portraitFallback"] += 1

    # Retained historical entries must be explicitly unresolved, never silently reachable.
    reachable_keys = set()
    for work in works:
        record = work.get("record") or {}
        art_key, _ = lookup_artwork(
            artwork_entries, artwork_aliases,
            [work["cid"], work.get("legacyId"), record.get("artworkWorkId")],
        )
        if art_key:
            reachable_keys.add(art_key)
        for key in (work["cid"], work.get("legacyId"), record.get("artworkWorkId")):
            if key in artwork_entries:
                reachable_keys.add(key)
            if key in artwork_aliases:
                reachable_keys.add(artwork_aliases[key])
    retained_legacy = sorted(
        key for key in artwork_entries
        if key not in reachable_keys and key in unresolved_legacy
    )
    orphan_keys = sorted(
        key for key in artwork_entries
        if key not in reachable_keys and key not in unresolved_legacy
    )
    for key in orphan_keys:
        problems.append(f"artwork {key}: neither attached to a curated work nor an unresolved legacy id")

    # Every shipped work artwork file must be referenced by the manifest.
    referenced = {entry.get("asset") for entry in artwork_entries.values()}
    shipped = {f"artwork/{path.name}" for path in ARTWORK_DIR.glob("*.webp")}
    for asset in sorted(shipped - referenced):
        problems.append(f"orphaned artwork file: {asset}")
    for asset in sorted(referenced - shipped):
        problems.append(f"artwork manifest references missing file: {asset}")

    if uncovered:
        problems.append(f"{len(uncovered)} curated works have no artwork or credited portrait fallback")

    if problems:
        for line in problems:
            print(f"FAIL: {line}", file=sys.stderr)
        raise SystemExit(1)

    report = {
        "stage": "gould-0.20",
        "generated": date.today().isoformat(),
        "totalCuratedWorks": len(works),
        "workSpecificArtwork": len(work_specific),
        "creditedComposerPortraitFallback": len(portrait_fallback),
        "uncoveredWorks": 0,
        "coveragePercent": round(100.0 * (len(work_specific) + len(portrait_fallback)) / len(works), 4),
        "retainedUnresolvedLegacyAssets": len(retained_legacy),
        "perComposer": dict(sorted(per_composer.items())),
    }
    if args.report:
        args.report.parent.mkdir(parents=True, exist_ok=True)
        args.report.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    print(
        "Artwork coverage PASS: "
        f"{report['workSpecificArtwork']} work-specific + "
        f"{report['creditedComposerPortraitFallback']} credited portrait fallbacks = "
        f"{report['totalCuratedWorks']}/{report['totalCuratedWorks']} curated works; "
        f"{report['retainedUnresolvedLegacyAssets']} unresolved legacy assets retained and not shown"
    )


if __name__ == "__main__":
    main()
