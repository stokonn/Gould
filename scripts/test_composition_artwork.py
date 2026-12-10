#!/usr/bin/env python3
"""Regression tests for the composition artwork provenance gate (no network access)."""
import hashlib
import json
import tempfile
import unittest
from pathlib import Path

import fetch_composition_artwork as art


def entry_for(data: bytes, **overrides) -> dict:
    entry = {
        "asset": "artwork/w.webp",
        "title": "Sonata for Piano no. 8 in C minor, op. 13 “Pathétique”",
        "sha256": hashlib.sha256(data).hexdigest(),
        "bytes": len(data),
        "width": 100,
        "height": 100,
        "author": "Ludwig van Beethoven",
        "credit": "Beethoven, op. 13 — first edition title page",
        "license": "Public domain",
        "licenseUrl": "https://commons.wikimedia.org/wiki/Commons:Licensing",
        "sourceUrl": "https://commons.wikimedia.org/wiki/File:Beethoven_-_Sonata_Pathetique.jpg",
        "notes": "Work-specific public-domain Commons file; licence verified from file metadata.",
    }
    entry.update(overrides)
    return entry


class LicenceVerificationTest(unittest.TestCase):
    def test_public_domain_licences_are_accepted(self):
        for licence in ("Public domain", "PD-old", "CC0", "CC0-1.0", "No restrictions"):
            self.assertTrue(art.is_public_domain({"license": licence}), licence)

    def test_attribution_licences_are_refused(self):
        for licence in ("CC BY-SA 4.0", "CC BY 3.0", "GFDL", ""):
            self.assertFalse(art.is_public_domain({"license": licence}), licence)


class PortraitGuardTest(unittest.TestCase):
    def test_portrait_file_titles_are_rejected(self):
        for title in ("File:Ludwig van Beethoven (portrait).jpg",
                      "File:Frédéric Chopin photograph1849.jpg",
                      "File:Beethoven bust.jpg"):
            self.assertIsNotNone(art.portrait_reason({"file": title}), title)

    def test_portrait_categories_are_rejected(self):
        reason = art.portrait_reason({
            "file": "File:Johann Sebastian Bach 1746.jpg",
            "categories": ["Category:Portrait photographs of Johann Sebastian Bach"]})
        self.assertIsNotNone(reason)

    def test_work_documents_are_accepted(self):
        for title in ("File:Beethoven - Sonata Pathetique.jpg",
                      "File:Chopin – Bolero Op. 19 (First German Edition, Title Page).png",
                      "File:Mozart K 503.jpg"):
            self.assertIsNone(art.portrait_reason({"file": title, "categories": []}), title)


class ValidateManifestTest(unittest.TestCase):
    def setUp(self):
        self.tmp = Path(tempfile.mkdtemp(prefix="gould-artwork-test-"))
        self.artwork = self.tmp / "artwork"
        self.artwork.mkdir()
        self.data = b"fake-webp-bytes"
        (self.artwork / "w.webp").write_bytes(self.data)

    def tearDown(self):
        for path in self.artwork.iterdir():
            path.unlink()
        self.artwork.rmdir()
        self.tmp.rmdir()

    def manifest(self, entry):
        return {"assetVersion": 1, "works": {"aaaa1111-0000-4000-8000-000000000000": entry}}

    def test_complete_entry_passes(self):
        problems = art.validate(self.manifest(entry_for(self.data)), self.artwork, db=None)
        self.assertEqual(problems, [])

    def test_missing_provenance_fields_fail(self):
        for field in ("title", "author", "credit", "notes", "sha256"):
            entry = entry_for(self.data)
            entry.pop(field)
            problems = art.validate(self.manifest(entry), self.artwork, db=None)
            self.assertTrue(any(f"missing {field.split()[0]}" in p or field in p
                                for p in problems), (field, problems))

    def test_non_public_domain_licence_fails(self):
        entry = entry_for(self.data, license="CC BY-SA 4.0")
        problems = art.validate(self.manifest(entry), self.artwork, db=None)
        self.assertTrue(any("not public domain" in p for p in problems), problems)

    def test_sha_mismatch_fails(self):
        entry = entry_for(self.data, sha256="0" * 64)
        problems = art.validate(self.manifest(entry), self.artwork, db=None)
        self.assertTrue(any("sha256 mismatch" in p for p in problems), problems)

    def test_orphan_asset_fails(self):
        (self.artwork / "stray.webp").write_bytes(b"other")
        problems = art.validate(self.manifest(entry_for(self.data)), self.artwork, db=None)
        self.assertTrue(any("orphaned" in p for p in problems), problems)

    def test_non_commons_source_url_fails(self):
        entry = entry_for(self.data, sourceUrl="https://example.org/file.jpg")
        problems = art.validate(self.manifest(entry), self.artwork, db=None)
        self.assertTrue(any("bad sourceUrl" in p for p in problems), problems)

    def test_portrait_byte_identity_fails(self):
        # Even a correctly licensed file must be refused when its bytes are a shipped portrait.
        portrait = self.tmp / "portrait.webp"
        portrait.write_bytes(self.data)
        saved = art.PORTRAITS
        art.PORTRAITS = self.tmp
        try:
            problems = art.validate(self.manifest(entry_for(self.data)), self.artwork, db=None)
        finally:
            art.PORTRAITS = saved
            portrait.unlink()
        self.assertTrue(any("composer portrait" in p for p in problems), problems)


class CoverageReportTest(unittest.TestCase):
    def test_no_database_means_no_coverage(self):
        self.assertIsNone(art.coverage(None, {"x": {}}))


if __name__ == "__main__":
    unittest.main()
