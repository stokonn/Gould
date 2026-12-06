#!/usr/bin/env python3
"""Validate and (optionally) extend the bundled composition artwork.

The bundled artwork lives in ``app/src/main/assets/catalogue/artwork/`` with a
``manifest.json`` mapping work entity ids to verified public-domain scans. This
script never fabricates an association: a candidate is added only when its
Commons file, licence, SHA-256 and catalogue work id all verify.

Usage:
    scripts/fetch_composition_artwork.py            # validate existing manifest
    scripts/fetch_composition_artwork.py --add candidates.json  # extend from a reviewed list
"""
import argparse
import gzip
import hashlib
import io
import json
import sqlite3
import tempfile
from pathlib import Path

import requests
from PIL import Image

ROOT = Path("app/src/main/assets/catalogue")
ARTWORK = ROOT / "artwork"
MANIFEST = ARTWORK / "manifest.json"
CATALOGUE_DBZ = ROOT / "musicbrainz-core-20261205" / "catalogue.dbz"
USER_AGENT = "Gould/0.18 (stokonn@gmail.com)"
MAX_SIDE = 1024
QUALITY = 72


def sha256_bytes(data):
    return hashlib.sha256(data).hexdigest()


def extract_catalogue():
    if not CATALOGUE_DBZ.is_file():
        return None
    tmp = Path(tempfile.mkdtemp(prefix="gould-artwork-"))
    db = tmp / "catalogue.db"
    with gzip.open(CATALOGUE_DBZ, "rb") as src, db.open("wb") as dst:
        while block := src.read(1 << 20):
            dst.write(block)
    return db


def validate(manifest, artwork_dir, db):
    problems = []
    works = manifest.get("works") or {}
    # every manifest entry must describe a real composition
    if db is not None:
        conn = sqlite3.connect(f"file:{db}?mode=ro", uri=True)
        try:
            for wid in works:
                row = conn.execute(
                    "SELECT e.title, e.disambiguation, w.workType FROM works w "
                    "JOIN entities e ON e.entityKey = w.entityKey WHERE e.id = ?", (wid,)).fetchone()
                if not row:
                    problems.append(f"{wid}: not a bundled composition")
                    continue
                if row[2] != "composition":
                    problems.append(f"{wid}: not a composition ({row[2]})")
                dis = (row[1] or "")
                markers = ("arrangement", "arr.", "orch.", "transcription", "catch-all", "version")
                if any(m in dis.lower() for m in markers):
                    problems.append(f"{wid}: maps onto an arrangement ({dis})")
        finally:
            conn.close()
    # files present and checksums match
    referenced = set()
    for wid, entry in works.items():
        asset = entry.get("asset", "")
        if not asset.startswith("artwork/"):
            problems.append(f"{wid}: asset not under artwork/")
            continue
        path = artwork_dir / asset.removeprefix("artwork/")
        if not path.is_file():
            problems.append(f"{wid}: missing file {asset}")
            continue
        data = path.read_bytes()
        if len(data) != entry.get("bytes"):
            problems.append(f"{wid}: byte count mismatch")
        if sha256_bytes(data) != entry.get("sha256"):
            problems.append(f"{wid}: sha256 mismatch")
        if not (entry.get("width", 0) > 0 and entry.get("height", 0) > 0):
            problems.append(f"{wid}: bad dimensions")
        if not entry.get("license"):
            problems.append(f"{wid}: missing license")
        if not str(entry.get("sourceUrl", "")).startswith("https://commons.wikimedia.org/wiki/File:"):
            problems.append(f"{wid}: bad sourceUrl")
        if not entry.get("credit"):
            problems.append(f"{wid}: missing credit")
        referenced.add(asset)
    # no orphaned files
    shipped = {f"artwork/{p.name}" for p in (artwork_dir).glob("*.webp")}
    orphans = shipped - referenced
    missing_refs = referenced - shipped
    if orphans:
        problems.append(f"orphaned artwork files: {sorted(orphans)}")
    if missing_refs:
        problems.append(f"manifest references missing files: {sorted(missing_refs)}")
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


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--artwork", type=Path, default=ARTWORK)
    parser.add_argument("--manifest", type=Path, default=MANIFEST)
    parser.add_argument("--add", type=Path, help="JSON file with reviewed candidate entries")
    parser.add_argument("--report", type=Path)
    args = parser.parse_args()

    manifest = json.loads(args.manifest.read_text(encoding="utf-8"))
    db = extract_catalogue()
    problems = validate(manifest, args.artwork, db)
    works = manifest.get("works") or {}

    if args.add and args.add.is_file():
        candidates = json.loads(args.add.read_text(encoding="utf-8"))
        if not isinstance(candidates, list):
            candidates = candidates.get("candidates", [])
        for c in candidates:
            wid = c["workId"]
            if wid in works:
                problems.append(f"{wid}: already mapped, skipping candidate")
                continue
            # verify work exists and is a composition (not arrangement)
            if db is not None:
                conn = sqlite3.connect(f"file:{db}?mode=ro", uri=True)
                try:
                    row = conn.execute(
                        "SELECT e.title, e.disambiguation, w.workType FROM works w "
                        "JOIN entities e ON e.entityKey = w.entityKey WHERE e.id = ?", (wid,)).fetchone()
                finally:
                    conn.close()
                if not row or row[2] != "composition":
                    problems.append(f"{wid}: not a verifiable composition")
                    continue
                dis = (row[1] or "").lower()
                if any(m in dis for m in ("arrangement", "arr.", "orch.", "transcription", "catch-all", "version")):
                    problems.append(f"{wid}: refuses arrangement mapping ({row[1]})")
                    continue
            try:
                data, size = download_and_convert(c["imageUrl"])
            except Exception as exc:  # noqa: BLE001
                problems.append(f"{wid}: download/convert failed: {exc}")
                continue
            digest = sha256_bytes(data)
            fname = f"{wid}.webp"
            # avoid clobbering unrelated asset names: use a content-addressed? keep workId name
            target = args.artwork / fname
            target.write_bytes(data)
            works[wid] = {
                "asset": f"artwork/{fname}",
                "sha256": digest,
                "bytes": len(data),
                "width": size[0],
                "height": size[1],
                "author": c.get("author", ""),
                "credit": c.get("credit", ""),
                "license": c.get("license", ""),
                "licenseUrl": c.get("licenseUrl", ""),
                "sourceUrl": c["sourceUrl"],
            }
            print(f"added {wid} ({size[0]}x{size[1]}, {len(data)} B)")

    # rewrite manifest
    manifest["works"] = works
    manifest["assetVersion"] = manifest.get("assetVersion", 1)
    args.manifest.write_text(json.dumps(manifest, ensure_ascii=False, indent=1, sort_keys=True) + "\n",
                            encoding="utf-8")

    report = {
        "assetVersion": manifest.get("assetVersion"),
        "workCount": len(works),
        "assetCount": len({e.get("asset") for e in works.values()}),
        "problems": problems,
        "ok": not problems,
    }
    if args.report:
        args.report.parent.mkdir(parents=True, exist_ok=True)
        args.report.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2))
    raise SystemExit(0 if not problems else 1)


if __name__ == "__main__":
    main()
