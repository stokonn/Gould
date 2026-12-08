#!/usr/bin/env python3
"""Regression tests for the canonical catalogue quality audit gate."""
import json
import sqlite3
import tempfile
import unittest
from pathlib import Path

import audit_canonical_catalogue as audit


def clean_report() -> dict:
    return {
        "integrity": {"problems": [], "ok": True},
        "highConfidenceExclusions": [],
        "artwork": {"mappedWorkIds": 0, "mappedIdsMissingFromCatalogue": []},
    }


class TitleNormalisationTest(unittest.TestCase):
    def test_accents_and_separators_fold(self):
        self.assertEqual(audit.normalize_title("Für Elise"), audit.normalize_title("fur elise"))
        self.assertEqual(audit.normalize_title("Waldstein, op. 53"),
                         audit.normalize_title("Waldstein op 53"))

    def test_non_latin_scripts_are_kept(self):
        # Folding Cyrillic/CJK away would group unrelated works.
        self.assertNotEqual(audit.normalize_title("Лунная соната"), audit.normalize_title("sonata"))


class PlaceholderClassificationTest(unittest.TestCase):
    def test_unknown_work_is_a_placeholder(self):
        self.assertTrue(audit.UNKNOWN_WORK_RE.match("[unknown work by Johann Sebastian Bach]"))
        self.assertFalse(audit.BRACKETED_RE.match("[unknown work by Johann Sebastian Bach]"))

    def test_editorial_bracketed_title_is_not_a_placeholder(self):
        title = "[Capriccio] in G minor, HWV 483"
        self.assertFalse(audit.UNKNOWN_WORK_RE.match(title))
        self.assertTrue(audit.BRACKETED_RE.match(title))


class CheckGateTest(unittest.TestCase):
    def setUp(self):
        self.tmp = Path(tempfile.mkdtemp(prefix="gould-audit-test-"))
        self.db = self.tmp / "catalogue.db"
        conn = sqlite3.connect(self.db)
        conn.execute("CREATE TABLE entities (id TEXT PRIMARY KEY, entityKey INTEGER, title TEXT)")
        conn.execute("INSERT INTO entities VALUES ('aaaa1111-0000-4000-8000-000000000000', 1, 'X')")
        conn.commit()
        conn.close()
        self.exclusions = self.tmp / "exclusions.json"
        self.dataset = self.tmp / "dataset.json"
        self._saved = (audit.EXCLUSIONS, audit.DATASET)
        audit.EXCLUSIONS, audit.DATASET = self.exclusions, self.dataset

    def tearDown(self):
        audit.EXCLUSIONS, audit.DATASET = self._saved
        for path in (self.db, self.exclusions, self.dataset):
            path.unlink(missing_ok=True)
        self.tmp.rmdir()

    def write_exclusions(self, rows):
        self.exclusions.write_text(json.dumps({"formatVersion": 1, "excluded": rows}),
                                   encoding="utf-8")

    def row(self, **overrides):
        row = {"id": "aaaa1111-0000-4000-8000-000000000000", "title": "X", "composers": ["Y"],
               "action": "EXCLUDE", "confidence": "high", "evidence": "placeholder title",
               "reason": "not a composition"}
        row.update(overrides)
        return row

    def test_clean_report_passes(self):
        self.assertEqual(audit.check(self.db, clean_report()), [])

    def test_leftover_high_confidence_record_fails(self):
        report = clean_report()
        report["highConfidenceExclusions"] = [{"catalogueId": "bbbb2222-0000-4000-8000-000000000000"}]
        self.assertTrue(audit.check(self.db, report))

    def test_exclusion_still_present_in_bundle_fails(self):
        self.write_exclusions([self.row()])
        failures = audit.check(self.db, clean_report())
        self.assertTrue(any("still present in the bundle" in f for f in failures), failures)

    def test_exclusion_missing_evidence_fails(self):
        self.write_exclusions([self.row(evidence="")])
        failures = audit.check(self.db, clean_report())
        self.assertTrue(any("lacks evidence" in f for f in failures), failures)

    def test_non_high_confidence_exclusion_fails(self):
        self.write_exclusions([self.row(confidence="medium")])
        failures = audit.check(self.db, clean_report())
        self.assertTrue(any("not a high-confidence EXCLUDE" in f for f in failures), failures)

    def test_dataset_cross_check_catches_invented_id(self):
        # The record is absent from the bundle (removed) and never existed in the source dataset.
        self.write_exclusions([self.row(id="cccc3333-0000-4000-8000-000000000000")])
        self.dataset.write_text(json.dumps([{"id": "aaaa1111-0000-4000-8000-000000000000"}]),
                                encoding="utf-8")
        failures = audit.check(self.db, clean_report())
        self.assertTrue(any("absent from the source dataset" in f for f in failures), failures)

    def test_artwork_mapped_to_unknown_id_fails(self):
        report = clean_report()
        report["artwork"] = {"mappedWorkIds": 1,
                             "mappedIdsMissingFromCatalogue": ["dddd4444-0000-4000-8000-000000000000"]}
        failures = audit.check(self.db, report)
        self.assertTrue(any("artwork mapped to ids absent" in f for f in failures), failures)

    def test_missing_exclusions_file_with_findings_fails(self):
        report = clean_report()
        report["highConfidenceExclusions"] = [{"catalogueId": "bbbb2222-0000-4000-8000-000000000000"}]
        self.assertFalse(self.exclusions.exists())
        failures = audit.check(self.db, report)
        self.assertTrue(any("is missing" in f for f in failures), failures)


if __name__ == "__main__":
    unittest.main()
