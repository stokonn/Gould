#!/usr/bin/env python3
"""Regression tests for the catalogue schema allow-list and the shipped bundle pin.

A regenerated catalogue once shipped the app's runtime-only relationships index. Room rejected
the packaged schema, no catalogue installed, and every search returned nothing. These tests keep
both guards honest without touching the multi-hundred-megabyte real asset.
"""
import importlib.util
import sqlite3
import unittest
from pathlib import Path


def _load(name):
    spec = importlib.util.spec_from_file_location(name, Path(__file__).with_name(name + ".py"))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


builder = _load("build_curated_catalogue")
checker = _load("check_curated_catalogue")

SCHEMA = {
    "entities": [
        {"tableName": "entities", "indices": [{"name": "index_relationships_fromId", "unique": False}]},
        {"tableName": "relationships", "indices": [{"name": "index_entities_kind", "unique": True}]},
    ],
    "identityHash": "437013a61680fd9e34065937d3ef14a8",
}
DECLARED = {index["name"] for entity in SCHEMA["entities"] for index in entity["indices"]}
FTS_TRIGGER = "room_fts_content_sync_alias_fts_AFTER_INSERT"
RUNTIME_INDEX = "index_relationships_type_toId"
RUNTIME_TRIGGER = "_immutable_assertions_source"


def _database(path, *, indices=(), triggers=(), identity=SCHEMA["identityHash"]):
    db = sqlite3.connect(path)
    db.execute("CREATE TABLE entities(id TEXT PRIMARY KEY, kind TEXT)")
    db.execute("CREATE TABLE relationships(id TEXT PRIMARY KEY, fromId TEXT, toId TEXT, type TEXT)")
    db.execute("CREATE TABLE room_master_table(id INTEGER PRIMARY KEY, identity_hash TEXT)")
    db.execute("INSERT INTO room_master_table VALUES(42,?)", (identity,))
    for name, sql in indices:
        db.execute(sql)
    for name, sql in triggers:
        db.execute(sql)
    db.commit()
    return db


class CopyRoomObjectsTest(unittest.TestCase):
    def test_drops_runtime_only_index(self):
        source = sqlite3.connect("file:source?mode=memory&cache=shared", uri=True)
        source.execute("CREATE TABLE entities(id TEXT PRIMARY KEY)")
        source.execute("CREATE INDEX index_entities_kind ON entities(id)")
        source.execute(f"CREATE INDEX {RUNTIME_INDEX} ON entities(id)")
        source.execute(f"CREATE TRIGGER {FTS_TRIGGER} AFTER INSERT ON entities BEGIN SELECT 1; END")
        source.execute(f"CREATE TRIGGER {RUNTIME_TRIGGER} AFTER UPDATE ON entities BEGIN SELECT 1; END")
        target = sqlite3.connect("file:target?mode=memory&cache=shared", uri=True)
        target.execute("CREATE TABLE entities(id TEXT PRIMARY KEY)")
        copied = builder.copy_room_objects(source, target, {"index_entities_kind"})
        self.assertEqual([RUNTIME_INDEX], copied["dropped_indices"])
        self.assertEqual([RUNTIME_TRIGGER], copied["dropped_triggers"])
        self.assertEqual(["index_entities_kind"], copied["shipped_indices"])
        self.assertEqual([FTS_TRIGGER], copied["shipped_triggers"])
        self.assertEqual(["index_entities_kind"],
                         [row[0] for row in target.execute(
                             "SELECT name FROM sqlite_master WHERE type='index' AND sql IS NOT NULL")])
        source.close()
        target.close()

    def test_missing_declared_index_fails_the_build(self):
        source = sqlite3.connect("file:source2?mode=memory&cache=shared", uri=True)
        source.execute("CREATE TABLE entities(id TEXT PRIMARY KEY)")
        target = sqlite3.connect("file:target2?mode=memory&cache=shared", uri=True)
        target.execute("CREATE TABLE entities(id TEXT PRIMARY KEY)")
        with self.assertRaises(ValueError) as caught:
            builder.copy_room_objects(source, target, {"index_entities_kind"})
        self.assertIn("missing schema indices", str(caught.exception))
        source.close()
        target.close()


class SchemaOnlyTest(unittest.TestCase):
    def setUp(self):
        self.db = _database(":memory:", indices=[("index_entities_kind", "CREATE UNIQUE INDEX index_entities_kind ON entities(kind)"),
                                                 ("index_relationships_fromId", "CREATE INDEX index_relationships_fromId ON relationships(fromId)")],
                            triggers=[(FTS_TRIGGER, f"CREATE TRIGGER {FTS_TRIGGER} AFTER INSERT ON entities BEGIN SELECT 1; END")])

    def tearDown(self):
        self.db.close()

    def test_clean_database_passes(self):
        checker.assert_room_schema_only(checker.schema_snapshot(self.db), SCHEMA)

    def test_leaked_runtime_index_is_rejected(self):
        self.db.execute(f"CREATE INDEX {RUNTIME_INDEX} ON relationships(type, toId)")
        with self.assertRaises(AssertionError) as caught:
            checker.assert_room_schema_only(checker.schema_snapshot(self.db), SCHEMA)
        self.assertIn(RUNTIME_INDEX, str(caught.exception))

    def test_leaked_runtime_trigger_is_rejected(self):
        self.db.execute(f"CREATE TRIGGER {RUNTIME_TRIGGER} AFTER INSERT ON entities BEGIN SELECT 1; END")
        with self.assertRaises(AssertionError) as caught:
            checker.assert_room_schema_only(checker.schema_snapshot(self.db), SCHEMA)
        self.assertIn(RUNTIME_TRIGGER, str(caught.exception))

    def test_identity_hash_mismatch_is_rejected(self):
        snapshot = checker.schema_snapshot(self.db)
        snapshot["identityHash"] = "different"
        with self.assertRaises(AssertionError):
            checker.assert_room_schema_only(snapshot, SCHEMA)


class PinTest(unittest.TestCase):
    def setUp(self):
        self.db = _database(":memory:", indices=[("index_entities_kind", "CREATE UNIQUE INDEX index_entities_kind ON entities(kind)"),
                                                 ("index_relationships_fromId", "CREATE INDEX index_relationships_fromId ON relationships(fromId)")],
                            triggers=[(FTS_TRIGGER, f"CREATE TRIGGER {FTS_TRIGGER} AFTER INSERT ON entities BEGIN SELECT 1; END")])
        self.snapshot = checker.schema_snapshot(self.db)
        self.env = {"providerRevision": "20261114-002230",
                    "hashes": {"database": {"bytes": 1, "sha256": "a" * 64},
                               "asset": {"file": "catalogue.dbz", "bytes": 2, "sha256": "b" * 64}}}
        self.pin = checker.build_pin(self.snapshot, self.env)

    def tearDown(self):
        self.db.close()

    def test_matching_bundle_is_accepted(self):
        checker.assert_matches_pin(self.snapshot, self.env, self.pin)

    def test_rebuilt_leak_is_rejected(self):
        # This is the exact shipped failure: a rebuilt asset gains the runtime-only index.
        leaked = dict(self.snapshot)
        leaked["indices"] = self.snapshot["indices"] + [
            {"name": RUNTIME_INDEX, "table": "relationships", "unique": False, "columns": ["type", "toId"]}]
        with self.assertRaises(AssertionError) as caught:
            checker.assert_matches_pin(leaked, self.env, self.pin)
        self.assertIn(f"object not in the reviewed pin: {RUNTIME_INDEX}", str(caught.exception))
        # The report must stay readable: name the leaked object, never dump the whole schema.
        self.assertLess(len(str(caught.exception)), 400)

    def test_changed_database_hash_is_rejected(self):
        env = {"providerRevision": self.env["providerRevision"],
               "hashes": {"database": {"bytes": 1, "sha256": "c" * 64}, "asset": self.env["hashes"]["asset"]}}
        with self.assertRaises(AssertionError) as caught:
            checker.assert_matches_pin(self.snapshot, env, self.pin)
        self.assertIn("database.sha256", str(caught.exception))

    def test_pin_covers_every_reviewed_field(self):
        self.assertEqual({"formatVersion", "purpose", "providerRevision", "tables", "indices", "triggers",
                          "identityHash", "userVersion", "content", "database", "asset"}, set(self.pin))
        self.assertEqual(SCHEMA["identityHash"], self.pin["identityHash"])
        self.assertEqual(0, self.pin["userVersion"])


if __name__ == "__main__":
    unittest.main()
