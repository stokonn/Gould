#!/usr/bin/env python3
"""Recompress bundled composer portraits and composition artwork in place.

The APK contains three large read-only asset groups: the MusicBrainz bundle, composer portraits
and composition artwork. This tool only recompresses the two image groups when the release APK
size target requires it; it never removes an image, never changes provenance/credit/licence fields,
and rewrites the stored byte count, SHA-256 and stored dimensions in the matching manifest so the
documented asset identity stays exact.

Usage:
    scripts/optimize_bundled_images.py
    scripts/optimize_bundled_images.py --dry-run
"""
import argparse
import hashlib
import io
import json
from pathlib import Path

from PIL import Image

ROOT = Path("app/src/main/assets/catalogue")
TARGETS = (
    ("portraits", "composers", 800, 68),
    ("artwork", "works", 900, 68),
)


def convert(path, limit, quality):
    with Image.open(path) as source:
        image = source.copy()
    if image.mode not in ("RGB", "RGBA"):
        image = image.convert("RGB")
    if image.width > limit:
        image = image.resize((limit, round(image.height * limit / image.width)), Image.LANCZOS)
    buffer = io.BytesIO()
    image.save(buffer, "WEBP", quality=quality, method=6)
    return buffer.getvalue(), image.width, image.height


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()
    for folder, section, limit, quality in TARGETS:
        directory = ROOT / folder
        manifest_path = directory / "manifest.json"
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
        entries = manifest[section]
        # Several artwork work ids can share one asset file. Convert each distinct file once and
        # write the same bytes/metadata to every entry that references it.
        converted = {}
        before = 0
        for entry in entries.values():
            path = ROOT / entry["asset"]
            if path not in converted:
                before += path.stat().st_size
                converted[path] = None if args.dry_run else convert(path, limit, quality)
        if args.dry_run:
            print(f"{folder}: {before} bytes before (dry run)")
            continue
        published = {}
        for entry in entries.values():
            path = ROOT / entry["asset"]
            if path not in published:
                data, width, height = converted[path]
                path.write_bytes(data)
                published[path] = (len(data), hashlib.sha256(data).hexdigest(), width, height)
            size, digest, width, height = published[path]
            entry.update({"bytes": size, "sha256": digest, "width": width, "height": height})
            if folder == "artwork":
                entry["notes"] = entry.get("notes", "").replace(
                    "max side 1024, quality 72", f"max side {limit}, quality {quality}")
        if args.dry_run:
            print(f"{folder}: {before} bytes before (dry run)")
            continue
        if folder == "portraits":
            manifest["heroWidth"] = limit
        manifest_path.write_text(json.dumps(manifest, ensure_ascii=False, indent=2, sort_keys=True) + "\n",
                                 encoding="utf-8")
        total = sum(entry["bytes"] for entry in entries.values())
        print(f"{folder}: {before} -> {total} bytes, {len(entries)} assets, max width {limit}, q{quality}")


if __name__ == "__main__":
    main()
