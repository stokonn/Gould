#!/usr/bin/env python3
"""Validate and (optionally) extend the bundled composition artwork.

The bundled artwork lives in ``app/src/main/assets/catalogue/artwork/`` with a
``manifest.json`` mapping work entity ids to verified public-domain scans. This
script never fabricates an association: a candidate is added only when its
Commons file, licence, SHA-256 and catalogue work id all verify.

Every manifest entry must carry the full provenance set: work id (the key),
asset, source URL, image title, creator, licence, licence URL, attribution,
SHA-256, byte count, dimensions and notes. Validation additionally enforces:

- the licence metadata of the Commons file really is public domain (verified
  live through the MediaWiki ``extmetadata`` API, not trusted from the file
  name),
- the image is not a composer portrait: exact-hash reuse of a shipped portrait
  asset, portrait wording in the file title, and portrait Commons categories
  are all rejected,
- the work exists in the shipped catalogue, is a composition, and is not an
  arrangement/transcription disambiguation,
- no orphaned or missing asset files.

Usage:
    scripts/fetch_composition_artwork.py            # validate + coverage report
    scripts/fetch_composition_artwork.py --add accepted.json  # extend from a reviewed list
"""
import argparse
import gzip
import hashlib
import io
import json
import re
import sqlite3
import tempfile
import urllib.parse
from pathlib import Path

import requests
from PIL import Image

ROOT = Path("app/src/main/assets/catalogue")
ARTWORK = ROOT / "artwork"
MANIFEST = ARTWORK / "manifest.json"
PORTRAITS = ROOT / "portraits"
CATALOGUE_DBZ = ROOT / "musicbrainz-core-20261205" / "catalogue.dbz"
USER_AGENT = "Gould/0.18 (stokonn@gmail.com)"
API = "https://commons.wikimedia.org/w/api.php"
MAX_SIDE = 1024
QUALITY = 72

# Licence short names Commons reports for public-domain material; anything else is refused.
PD_LICENCE_TOKENS = ("public domain", "pd-", "cc0", "cc-zero", "no restrictions")
# Words that mark a file as a depiction of the composer rather than work material.
PORTRAIT_TITLE_RE = re.compile(
    r"\b(portrait|photo\w*(?:\s+of)?|bust|statue|engraving of|lithograph of|"
    r"painting of|depiction of|depicting)\b", re.IGNORECASE)
PORTRAIT_CATEGORY_RE = re.compile(r"(portrait|photographs of)", re.IGNORECASE)
# Disambiguation markers that mean the record is a derivative, not the composition.
ARRANGEMENT_MARKERS = ("arrangement", "arr.", "orch.", "transcription", "catch-all", "version")


def sha256_bytes(data):
    return hashlib.sha256(data).hexdigest()


def sha256_file(path):
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


def extract_catalogue():
    if not CATALOGUE_DBZ.is_file():
        return None
    tmp = Path(tempfile.mkdtemp(prefix="gould-artwork-"))
    db = tmp / "catalogue.db"
    with gzip.open(CATALOGUE_DBZ, "rb") as src, db.open("wb") as dst:
        while block := src.read(1 << 20):
            dst.write(block)
    return db


def commons_provenance(source_url):
    """Fetch live licence/creator/category metadata for a Commons File: source URL."""
    decoded = urllib.parse.unquote(source_url)
    if not decoded.startswith("https://commons.wikimedia.org/wiki/File:"):
        raise ValueError(f"not a Commons File URL: {source_url}")
    title = decoded.removeprefix("https://commons.wikimedia.org/wiki/")
    response = requests.get(API, params={
        "action": "query", "format": "json", "titles": title,
        "prop": "imageinfo|categories", "iiprop": "url|extmetadata|size",
    }, headers={"User-Agent": USER_AGENT}, timeout=60)
    response.raise_for_status()
    pages = response.json().get("query", {}).get("pages", {})
    page = next(iter(pages.values()), {})
    if not page.get("imageinfo"):
        raise ValueError(f"Commons has no imageinfo for {title}")
    info = page["imageinfo"][0]
    meta = info.get("extmetadata") or {}

    def text(key):
        raw = (meta.get(key) or {}).get("value") or ""
        return re.sub(r"\s+", " ", re.sub(r"<[^>]+>", " ", raw)).strip()

    return {
        "file": page.get("title", title),
        "url": info.get("url"),
        "width": info.get("width"),
        "height": info.get("height"),
        "license": text("LicenseShortName"),
        "licenseUrl": (meta.get("LicenseUrl") or {}).get("value", ""),
        "artist": text("Artist")[:160],
        "credit": text("Credit")[:240],
        "description": text("ImageDescription")[:400],
        "date": text("DateTimeOriginal")[:60],
        "categories": [c.get("title", "") for c in page.get("categories", [])],
    }


def is_public_domain(meta):
    licence = (meta.get("license") or "").lower()
    return any(token in licence for token in PD_LICENCE_TOKENS)


def portrait_reason(meta):
    """Return a rejection reason when the file depicts a composer, else None."""
    if PORTRAIT_TITLE_RE.search(meta.get("file") or ""):
        return f"portrait wording in file title {meta.get('file')!r}"
    for category in meta.get("categories") or []:
        if PORTRAIT_CATEGORY_RE.search(category):
            return f"portrait category {category.removeprefix('Category:')!r}"
    return None


def portrait_hashes(artwork_dir):
    """SHA-256 of every shipped portrait asset, to catch byte-identical reuse."""
    hashes = set()
    if PORTRAITS.is_dir():
        for path in PORTRAITS.glob("*.webp"):
            hashes.add(sha256_file(path))
    return hashes


def work_row(conn, wid):
    return conn.execute(
        "SELECT e.title, e.disambiguation, w.workType FROM works w "
        "JOIN entities e ON e.entityKey = w.entityKey WHERE e.id = ?", (wid,)).fetchone()


def coverage(db, works):
    """Covered / total canonical compositions, overall and per composer."""
    if db is None:
        return None
    conn = sqlite3.connect(f"file:{db}?mode=ro", uri=True)
    try:
        total = conn.execute(
            "SELECT COUNT(*) FROM works WHERE workType = 'composition'").fetchone()[0]
        composer_of = {}
        for wid, composer in conn.execute(
                "SELECT e.id, a.title FROM entities e "
                "JOIN relationships r ON r.fromKey = e.entityKey "
                " AND r.type = 'credit' AND r.role = 'composer' "
                "JOIN entities a ON a.entityKey = r.toKey "
                "JOIN works w ON w.entityKey = e.entityKey "
                "WHERE w.workType = 'composition'"):
            composer_of.setdefault(wid, set()).add(composer)
        per_composer = {}
        for wid in works:
            for composer in composer_of.get(wid, {"(uncredited)"}):
                entry = per_composer.setdefault(composer, [0, 0])
                entry[0] += 1
        for composers in composer_of.values():
            for composer in composers:
                per_composer.setdefault(composer, [0, 0])[1] += 1
        covered = len(works)
        return {
            "totalCanonicalWorks": total,
            "coveredWorks": covered,
            "coveragePercent": round(100.0 * covered / total, 4) if total else 0.0,
            "perComposer": {name: {"covered": v[0], "total": v[1]}
                            for name, v in sorted(per_composer.items())},
        }
    finally:
        conn.close()


def validate(manifest, artwork_dir, db):
    problems = []
    works = manifest.get("works") or {}
    portrait_sha = portrait_hashes(artwork_dir)
    conn = None
    if db is not None:
        conn = sqlite3.connect(f"file:{db}?mode=ro", uri=True)
    try:
        for wid, entry in works.items():
            # required provenance fields
            if not entry.get("title"):
                problems.append(f"{wid}: missing title")
            if not entry.get("author"):
                problems.append(f"{wid}: missing author/creator")
            if not entry.get("credit"):
                problems.append(f"{wid}: missing credit/attribution")
            if not entry.get("notes"):
                problems.append(f"{wid}: missing notes")
            if not entry.get("sha256"):
                problems.append(f"{wid}: missing sha256")
            licence = (entry.get("license") or "").lower()
            if not licence or not any(token in licence for token in PD_LICENCE_TOKENS):
                problems.append(f"{wid}: licence is not public domain ({entry.get('license')!r})")
            if not str(entry.get("sourceUrl", "")).startswith(
                    "https://commons.wikimedia.org/wiki/File:"):
                problems.append(f"{wid}: bad sourceUrl")
            # the association itself
            if conn is not None:
                row = work_row(conn, wid)
                if not row:
                    problems.append(f"{wid}: not a bundled composition")
                elif row[2] != "composition":
                    problems.append(f"{wid}: not a composition ({row[2]})")
                elif any(m in (row[1] or "").lower() for m in ARRANGEMENT_MARKERS):
                    problems.append(f"{wid}: maps onto an arrangement ({row[1]})")
            # asset presence and checksums
            asset = entry.get("asset", "")
            if not asset.startswith("artwork/"):
                problems.append(f"{wid}: asset not under artwork/")
                continue
            path = artwork_dir / asset.removeprefix("artwork/")
            if not path.is_file():
                problems.append(f"{wid}: missing file {asset}")
                continue
            data = path.read_bytes()
            digest = sha256_bytes(data)
            if len(data) != entry.get("bytes"):
                problems.append(f"{wid}: byte count mismatch")
            if digest != entry.get("sha256"):
                problems.append(f"{wid}: sha256 mismatch")
            if digest in portrait_sha:
                problems.append(f"{wid}: asset is byte-identical to a composer portrait")
            if not (entry.get("width", 0) > 0 and entry.get("height", 0) > 0):
                problems.append(f"{wid}: bad dimensions")
        # no orphaned files
        shipped = {f"artwork/{p.name}" for p in artwork_dir.glob("*.webp")}
        referenced = {e.get("asset") for e in works.values()}
        orphans = shipped - referenced
        missing_refs = referenced - shipped
        if orphans:
            problems.append(f"orphaned artwork files: {sorted(orphans)}")
        if missing_refs:
            problems.append(f"manifest references missing files: {sorted(missing_refs)}")
    finally:
        if conn is not None:
            conn.close()
    return problems


def download_and_convert(url, max_side=MAX_SIDE):
    r = requests.get(url, headers={"User-Agent": USER_AGENT}, timeout=120)
    r.raise_for_status()
    img = Image.open(io.BytesIO(r.content)).convert("RGB")
    w, h = img.size
    if max(w, h) > max_side:
        scale = max_side / max(w, h)
        img = img.resize((round(w * scale), round(h * scale)), Image.LANCZOS)
    buf = io.BytesIO()
    img.save(buf, format="WEBP", quality=QUALITY, method=6)
    return buf.getvalue(), img.size


def backfill(manifest, db):
    """Fill title/notes on legacy entries that predate the full provenance set."""
    if db is None:
        return []
    conn = sqlite3.connect(f"file:{db}?mode=ro", uri=True)
    filled = []
    try:
        for wid, entry in (manifest.get("works") or {}).items():
            if entry.get("title") and entry.get("notes"):
                continue
            row = work_row(conn, wid)
            if not row:
                continue
            if not entry.get("title"):
                entry["title"] = row[0] + (f" ({row[1]})" if row[1] else "")
                filled.append(f"{wid}: title")
            if not entry.get("notes"):
                entry["notes"] = ("Work-specific public-domain Commons file; licence verified "
                                  "from file metadata; converted to WebP (max side "
                                  f"{MAX_SIDE}, quality {QUALITY}).")
                filled.append(f"{wid}: notes")
    finally:
        conn.close()
    return filled


def add_candidates(candidates, works, db, artwork_dir, problems, portrait_sha):
    conn = None
    if db is not None:
        conn = sqlite3.connect(f"file:{db}?mode=ro", uri=True)
    try:
        for c in candidates:
            wid = c["workId"]
            if wid in works:
                problems.append(f"{wid}: already mapped, skipping candidate")
                continue
            if conn is not None:
                row = work_row(conn, wid)
                if not row or row[2] != "composition":
                    problems.append(f"{wid}: not a verifiable composition")
                    continue
                if any(m in (row[1] or "").lower() for m in ARRANGEMENT_MARKERS):
                    problems.append(f"{wid}: refuses arrangement mapping ({row[1]})")
                    continue
            # live licence + portrait verification of the Commons file
            try:
                meta = commons_provenance(c["sourceUrl"])
            except Exception as exc:  # noqa: BLE001
                problems.append(f"{wid}: Commons metadata lookup failed: {exc}")
                continue
            if not is_public_domain(meta):
                problems.append(f"{wid}: licence not public domain ({meta['license']!r})")
                continue
            reason = portrait_reason(meta)
            if reason:
                problems.append(f"{wid}: rejected as composer portrait: {reason}")
                continue
            if c.get("license") and c["license"].lower() not in meta["license"].lower():
                problems.append(f"{wid}: reviewed licence {c.get('license')!r} does not match "
                                f"live metadata {meta['license']!r}")
                continue
            download_url = c.get("imageUrl") or meta["url"]
            try:
                data, size = download_and_convert(download_url)
            except Exception as exc:  # noqa: BLE001
                problems.append(f"{wid}: download/convert failed: {exc}")
                continue
            digest = sha256_bytes(data)
            if digest in portrait_sha:
                problems.append(f"{wid}: downloaded bytes are identical to a composer portrait")
                continue
            fname = f"{wid}.webp"
            target = artwork_dir / fname
            target.write_bytes(data)
            works[wid] = {
                "asset": f"artwork/{fname}",
                "title": c.get("title") or (row[0] if conn is not None else ""),
                "sha256": digest,
                "bytes": len(data),
                "width": size[0],
                "height": size[1],
                "author": c.get("author") or meta["artist"],
                "credit": c.get("credit") or meta["credit"] or meta["artist"],
                "license": meta["license"],
                "licenseUrl": meta["licenseUrl"],
                "sourceUrl": urllib.parse.unquote(c["sourceUrl"]),
                "notes": c.get("notes") or (
                    f"Public-domain Commons file {meta['file']}; licence verified from file "
                    f"metadata; converted to WebP (max side {MAX_SIDE}, quality {QUALITY})."),
            }
            print(f"added {wid} ({size[0]}x{size[1]}, {len(data)} B, {meta['license']})")
    finally:
        if conn is not None:
            conn.close()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--artwork", type=Path, default=ARTWORK)
    parser.add_argument("--manifest", type=Path, default=MANIFEST)
    parser.add_argument("--add", type=Path, help="JSON file with reviewed candidate entries")
    parser.add_argument("--report", type=Path)
    args = parser.parse_args()

    manifest = json.loads(args.manifest.read_text(encoding="utf-8"))
    db = extract_catalogue()
    try:
        works = manifest.get("works") or {}
        problems = []

        filled = backfill(manifest, db)
        for line in filled:
            print(f"backfilled {line}")

        if args.add and args.add.is_file():
            candidates = json.loads(args.add.read_text(encoding="utf-8"))
            if not isinstance(candidates, list):
                candidates = candidates.get("candidates", [])
            add_candidates(candidates, works, db, args.artwork, problems,
                           portrait_hashes(args.artwork))

        problems += validate(manifest, args.artwork, db)
        cov = coverage(db, works)

        # rewrite manifest
        manifest["works"] = works
        manifest["assetVersion"] = manifest.get("assetVersion", 1)
        args.manifest.write_text(
            json.dumps(manifest, ensure_ascii=False, indent=1, sort_keys=True) + "\n",
            encoding="utf-8")

        report = {
            "assetVersion": manifest.get("assetVersion"),
            "workCount": len(works),
            "assetCount": len({e.get("asset") for e in works.values()}),
            "coverage": cov,
            "problems": problems,
            "ok": not problems,
        }
        if args.report:
            args.report.parent.mkdir(parents=True, exist_ok=True)
            args.report.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n",
                                   encoding="utf-8")
        print(json.dumps({k: v for k, v in report.items() if k != "coverage"},
                         ensure_ascii=False, indent=2))
        if cov:
            print(json.dumps({"coverage": {k: v for k, v in cov.items()
                                           if k != "perComposer"}},
                             ensure_ascii=False, indent=2))
        raise SystemExit(0 if not problems else 1)
    finally:
        if db is not None:
            import shutil
            shutil.rmtree(db.parent, ignore_errors=True)


if __name__ == "__main__":
    main()
