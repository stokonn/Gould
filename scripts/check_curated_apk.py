#!/usr/bin/env python3
"""Inspect the signed APK's catalogue ZIP entries and verify the bundled seed bytes.

Expected payload and seed values come from the reviewed pin
(`scripts/curated-catalogue-pin.json`) and the bundle manifest, never from literals
here: hardcoded 0.15-era values silently stopped the guard from passing when the
0.18 schema-v2 bundle shipped.
"""
import argparse
import gzip
import hashlib
import json
import zipfile
from pathlib import Path

ASSET = "assets/catalogue/musicbrainz-core-20261205/catalogue.dbz"
ROOT = Path(__file__).resolve().parents[1]
PIN = ROOT / "scripts/curated-catalogue-pin.json"


def check(apk_path: Path):
    pin = json.loads(PIN.read_text(encoding="utf-8"))
    with zipfile.ZipFile(apk_path) as apk:
        assert apk.testzip() is None, "APK ZIP integrity check failed"
        names = apk.namelist()
        catalogue_entries = [name for name in names if name.endswith((".db", ".dbz", ".db.gz"))]
        assert catalogue_entries == [ASSET], catalogue_entries
        info = apk.getinfo(ASSET)
        # The bundle is deliberately stored, not deflated: it is read directly after extraction.
        assert info.file_size == pin["asset"]["bytes"], (info.file_size, pin["asset"]["bytes"])
        assert info.compress_type == zipfile.ZIP_STORED
        digest = hashlib.sha256()
        unpacked = hashlib.sha256()
        unpacked_bytes = 0
        with apk.open(ASSET) as compressed:
            for block in iter(lambda: compressed.read(1024 * 1024), b""):
                digest.update(block)
            compressed.seek(0)
            with gzip.GzipFile(fileobj=compressed) as seed:
                for block in iter(lambda: seed.read(1024 * 1024), b""):
                    unpacked.update(block)
                    unpacked_bytes += len(block)
        assert digest.hexdigest() == pin["asset"]["sha256"], digest.hexdigest()
        assert unpacked.hexdigest() == pin["database"]["sha256"], unpacked.hexdigest()
        assert unpacked_bytes == pin["database"]["bytes"], (unpacked_bytes, pin["database"]["bytes"])
        manifest = json.loads(apk.read("assets/catalogue/musicbrainz-core-20261205/manifest.json"))
        selection = json.loads(apk.read("assets/catalogue/classical-composers.json"))
        assert len(selection) == len({entry["mbid"] for entry in selection}) == 100
        assert manifest["revision"] == int(pin["providerRevision"].replace("-", ""))
        assert manifest["files"][0]["sha256"] == unpacked.hexdigest()
        assert manifest["files"][0]["bytes"] == unpacked_bytes
        assert not any("full-dump" in name or "generated-catalogue" in name for name in names)
        return {"apk_bytes": apk_path.stat().st_size, "catalogue_entries": catalogue_entries,
                "catalogue_payload_bytes": info.file_size, "catalogue_payload_sha256": digest.hexdigest(),
                "seed_bytes": unpacked_bytes, "seed_sha256": unpacked.hexdigest(),
                "pin_asset_bytes": pin["asset"]["bytes"], "provider_revision": pin["providerRevision"]}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    args = parser.parse_args()
    print(json.dumps(check(args.apk), indent=2))
