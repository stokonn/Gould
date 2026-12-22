import importlib.util
import json
import sqlite3
import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
spec=importlib.util.spec_from_file_location("build_gould_catalogue_v3",ROOT/"scripts/build_gould_catalogue_v3.py")
module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)

class GouldCatalogueV3Test(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.manifest=json.loads(module.MANIFEST.read_text())
        cls.db=sqlite3.connect(f"file:{module.DATABASE}?mode=ro",uri=True)
        cls.by_key={e["key"]:e for e in cls.manifest["entities"]}

    @classmethod
    def tearDownClass(cls): cls.db.close()

    def test_cids_are_stable_uuids_of_matching_kind(self):
        module.validate_manifest(self.manifest)
        self.assertEqual(module.identity_digest(self.manifest),module.LOCK.read_text().strip())
        for e in self.manifest["entities"]:
            self.assertEqual(self.db.execute("select kind from catalogue_entity where cid=?",(e["cid"],)).fetchone()[0],e["kind"])

    def test_exact_typed_aliases_and_unknown_fallback(self):
        alias=self.manifest["aliases"][0]
        row=self.db.execute("select entity_cid from legacy_identity where namespace=? and entity_kind=? and legacy_id=?",(alias["namespace"],alias["kind"],alias["legacyId"])).fetchone()
        self.assertEqual(row[0],self.by_key[alias["entityKey"]]["cid"])
        self.assertIsNone(self.db.execute("select entity_cid from legacy_identity where namespace=? and entity_kind=? and legacy_id=?",(alias["namespace"],"work","definitely-unknown")).fetchone())

    def test_duplicate_alias_and_title_only_merge_are_rejected(self):
        bad=json.loads(json.dumps(self.manifest));bad["aliases"].append(dict(bad["aliases"][0]))
        with self.assertRaisesRegex(ValueError,"alias collision"): module.validate_manifest(bad)
        composers=[e for e in self.manifest["entities"] if e["kind"]=="composer"]
        self.assertGreater(len(composers),1)
        self.assertEqual(self.db.execute("select count(*) from catalogue_entity where kind='composer'").fetchone()[0],100)

    def test_all_curated_entities_and_ordered_relationships_are_present(self):
        self.assertEqual(self.db.execute("select count(*) from work").fetchone()[0],324)
        self.assertEqual(self.db.execute("select count(*) from movement").fetchone()[0],602)
        self.assertEqual(self.db.execute("select count(*) from collection").fetchone()[0],6)
        self.assertEqual(self.db.execute("select count(*) from work_set_member").fetchone()[0],324)
        self.assertEqual(self.db.execute("select count(*) from collection_entry").fetchone()[0],67)
        for row in self.db.execute("select work_cid,position from movement"):
            self.assertEqual(self.db.execute("select count(*) from movement where work_cid=? and position=?",row).fetchone()[0],1)

    def test_search_is_derived_and_returns_cids(self):
        row=self.db.execute("select cid,kind from catalogue_fts where catalogue_fts match ? limit 1",("Bach",)).fetchone()
        self.assertIsNotNone(row)
        self.assertTrue(row[0].startswith(f"gould:{row[1]}:"))

if __name__=="__main__": unittest.main()
