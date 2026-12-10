#!/usr/bin/env python3
"""Regression tests for the shipped Bach catalogue and its static check."""
import json
import sys
import unittest
from copy import deepcopy
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import check_gould_bach_catalogue as check  # noqa: E402

MANIFEST = json.loads(check.MANIFEST.read_text(encoding="utf-8"))
ARTWORK = set(json.loads(check.ARTWORK.read_text(encoding="utf-8"))["works"])


class BachCatalogueTest(unittest.TestCase):
    def test_shipped_manifest_is_valid(self):
        self.assertEqual([], check.problems(MANIFEST, ARTWORK))

    def test_two_hundred_unique_works(self):
        works = MANIFEST["works"]
        self.assertEqual(200, len(works))
        self.assertEqual(200, len({w["bwv"] for w in works}))
        self.assertEqual(200, len({w["id"] for w in works}))

    def test_goldberg_has_aria_and_thirty_variations(self):
        goldberg = next(w for w in MANIFEST["works"] if w["bwv"] == "BWV 988")
        self.assertEqual("Aria", goldberg["movements"][0]["title"])
        self.assertEqual(31, len(goldberg["movements"]))
        self.assertEqual("Variatio 30", goldberg["movements"][-1]["title"])

    def test_arrangements_are_marked_and_sourced(self):
        arrangements = [w for w in MANIFEST["works"] if w["arrangement"]]
        self.assertEqual(16, len(arrangements))
        self.assertTrue(all(w["note"] for w in arrangements))
        self.assertTrue(all("BWV 972" <= w["bwv"] <= "BWV 998" for w in arrangements))

    def test_doubtful_attributions_are_flagged(self):
        doubtful = [w for w in MANIFEST["works"] if w["doubtful"]]
        self.assertGreaterEqual(len(doubtful), 10)
        self.assertTrue(all(w["confidence"] == "doubtful" for w in doubtful))

    def test_notebooks_are_collections_not_works(self):
        collections = MANIFEST["collections"]
        self.assertEqual(["amb-1722", "amb-1725"], [c["id"] for c in collections])
        work_ids = {w["id"] for w in MANIFEST["works"]}
        self.assertFalse({"amb-1722", "amb-1725"} & work_ids)

    def test_notebook_1725_keeps_other_composers(self):
        entries = MANIFEST["collections"][1]["entries"]
        composers = {e["composer"] for e in entries}
        self.assertIn("Christian Petzold", composers)
        self.assertIn("Carl Philipp Emanuel Bach", composers)
        self.assertIn("François Couperin", composers)
        self.assertIn("Unknown", composers)

    def test_notebook_links_only_existing_works(self):
        work_ids = {w["id"] for w in MANIFEST["works"]}
        for collection in MANIFEST["collections"]:
            for entry in collection["entries"]:
                if entry.get("workId"):
                    self.assertIn(entry["workId"], work_ids)

    def test_movement_ids_are_globally_unique(self):
        ids = [m["id"] for w in MANIFEST["works"] for m in w["movements"]]
        self.assertEqual(len(ids), len(set(ids)))

    def test_check_rejects_a_duplicate_bwv(self):
        broken = deepcopy(MANIFEST)
        broken["works"].append(deepcopy(broken["works"][0]))
        self.assertTrue(any("BWV" in p for p in check.problems(broken, ARTWORK)))

    def test_check_rejects_missing_notebook(self):
        broken = deepcopy(MANIFEST)
        broken["collections"] = broken["collections"][:1]
        self.assertTrue(check.problems(broken, ARTWORK))

    def test_check_rejects_unbundled_artwork(self):
        broken = deepcopy(MANIFEST)
        broken["works"][0]["artworkWorkId"] = "not-a-bundled-artwork"
        self.assertTrue(check.problems(broken, ARTWORK))


if __name__ == "__main__":
    unittest.main()
