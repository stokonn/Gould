#!/usr/bin/env python3
"""Regression tests for the shipped Chopin catalogue and its static check."""
import json
import sys
import unittest
from copy import deepcopy
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import check_gould_chopin_catalogue as check  # noqa: E402

MANIFEST = json.loads(check.MANIFEST.read_text(encoding="utf-8"))
ARTWORK = json.loads(check.ARTWORK.read_text(encoding="utf-8"))["works"]


class ChopinCatalogueTest(unittest.TestCase):
    def test_shipped_manifest_is_valid(self):
        self.assertEqual([], check.problems(MANIFEST, ARTWORK))

    def test_unique_work_and_catalogue_identifiers(self):
        works = MANIFEST["works"]
        self.assertGreaterEqual(len(works), 100)
        self.assertEqual(len(works), len({w["id"] for w in works}))
        self.assertEqual(len(works), len({w["catalog"] for w in works}))

    def test_preludes_keep_all_twenty_four_movements(self):
        preludes = next(w for w in MANIFEST["works"] if w["catalog"] == "Op. 28")
        self.assertEqual(24, len(preludes["movements"]))
        self.assertEqual("Prelude no. 1 in C major", preludes["movements"][0]["title"])
        self.assertEqual("Prelude no. 24 in D minor", preludes["movements"][-1]["title"])

    def test_etudes_are_two_works_of_twelve(self):
        op10 = next(w for w in MANIFEST["works"] if w["catalog"] == "Op. 10")
        op25 = next(w for w in MANIFEST["works"] if w["catalog"] == "Op. 25")
        self.assertEqual(12, len(op10["movements"]))
        self.assertEqual(12, len(op25["movements"]))
        self.assertNotEqual(op10["id"], op25["id"])

    def test_ballades_are_four_separate_works(self):
        ballades = [w for w in MANIFEST["works"] if w["set"] == "ballades"]
        self.assertEqual(4, len(ballades))
        self.assertTrue(all(not w["movements"] for w in ballades))

    def test_sonatas_are_three_separate_works_with_movements(self):
        sonatas = [w for w in MANIFEST["works"] if w["set"] == "sonatas"]
        self.assertEqual(3, len(sonatas))
        self.assertTrue(all(len(w["movements"]) == 4 for w in sonatas))

    def test_posthumous_works_are_not_presented_as_lifetime(self):
        for w in MANIFEST["works"]:
            if w["publication"] == "posthumous":
                self.assertNotEqual("lifetime", w["publication"])
                self.assertIn("posth", w["catalog"])

    def test_uncertain_attributions_are_flagged_and_kept_separate(self):
        doubtful = [w for w in MANIFEST["works"] if w["doubtful"]]
        self.assertGreaterEqual(len(doubtful), 5)
        self.assertTrue(all(w["confidence"] in {"uncertain", "doubtful", "disputed"} for w in doubtful))
        confirmed_ids = {w["id"] for w in MANIFEST["works"] if w["confidence"] == "secure"}
        self.assertFalse(confirmed_ids & {w["id"] for w in doubtful})

    def test_ensemble_and_orchestral_works_are_included(self):
        instrumentation = {w["instrumentation"] for w in MANIFEST["works"]}
        self.assertIn("Piano and orchestra", instrumentation)
        self.assertIn("Cello and piano", instrumentation)
        self.assertIn("Violin, cello and piano", instrumentation)
        self.assertIn("Voice and piano", instrumentation)

    def test_collections_link_only_existing_works(self):
        work_ids = {w["id"] for w in MANIFEST["works"]}
        collections = MANIFEST["collections"]
        self.assertGreaterEqual(len(collections), 2)
        for collection in collections:
            self.assertTrue(collection["entries"])
            for entry in collection["entries"]:
                self.assertTrue(entry["composer"])
                if entry.get("workId"):
                    self.assertIn(entry["workId"], work_ids)

    def test_artwork_references_are_bundled_and_match_the_opus(self):
        for w in MANIFEST["works"]:
            if w.get("artworkWorkId"):
                self.assertIn(w["artworkWorkId"], ARTWORK)
                if check.opus(w["catalog"]) is not None:
                    self.assertEqual(check.opus(w["catalog"]),
                                     check.opus(ARTWORK[w["artworkWorkId"]]["title"]))

    def test_movement_ids_are_globally_unique(self):
        ids = [m["id"] for w in MANIFEST["works"] for m in w["movements"]]
        self.assertEqual(len(ids), len(set(ids)))

    def test_check_rejects_a_duplicate_identifier(self):
        broken = deepcopy(MANIFEST)
        broken["works"].append(deepcopy(broken["works"][0]))
        self.assertTrue(any("catalogue identifiers" in p for p in check.problems(broken, ARTWORK)))

    def test_check_rejects_a_missing_category(self):
        broken = deepcopy(MANIFEST)
        broken["sets"] = [s for s in broken["sets"] if s["id"] != "chamber"]
        self.assertTrue(any("missing categories" in p for p in check.problems(broken, ARTWORK)))

    def test_check_rejects_unbundled_artwork(self):
        broken = deepcopy(MANIFEST)
        broken["works"][0]["artworkWorkId"] = "not-a-bundled-artwork"
        self.assertTrue(any("artwork id" in p for p in check.problems(broken, ARTWORK)))

    def test_check_rejects_artwork_for_a_different_opus(self):
        broken = deepcopy(MANIFEST)
        row = next(w for w in broken["works"] if w.get("artworkWorkId"))
        row["catalog"] = "Op. 999"
        self.assertTrue(any("different opus" in p for p in check.problems(broken, ARTWORK)))


if __name__ == "__main__":
    unittest.main()
