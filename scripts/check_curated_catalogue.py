#!/usr/bin/env python3
"""Check that the packaged catalogue is the exact reviewed 100-composer Core subset.

Two independent guards keep a runtime-only schema object out of the shipped bundle:

* ``assert_room_schema_only`` compares the packaged database with the exported Room schema,
  so a rebuild that copies an app-created index or trigger is rejected.
* the pin (``scripts/curated-catalogue-pin.json``, written once with ``--write-pin`` after
  review) records the reviewed schema objects, Room identity hash and database/asset hashes of
  the bundle that actually shipped. Any future rebuild that differs must be re-reviewed and
  re-pinned instead of silently replacing the asset.
"""
import argparse
import gzip
import hashlib
import json
import shutil
import sqlite3
import sys
import tempfile
import uuid
from pathlib import Path

SCHEMA_DIR = Path("app/schemas/com.opus.piano.data.catalogue.CatalogueDatabase")
SCHEMA_PATH = SCHEMA_DIR / "1.json"
PIN_PATH = Path("scripts/curated-catalogue-pin.json")
FTS_TRIGGER_PREFIX = "room_fts_content_sync_"
PIN_PURPOSE = ("Reviewed shipped catalogue. Bump only together with a reviewed rebuild; a leaked "
               "runtime index/trigger or a changed Room identity hash must fail this pin, never be re-pinned silently.")
REQUIRED = {"Johann Sebastian Bach", "Wolfgang Amadeus Mozart", "Ludwig van Beethoven", "Frédéric Chopin",
            "Franz Liszt", "Claude Debussy", "Antonín Dvořák", "Bedřich Smetana"}
# Snapshot provenance recorded in the bundle's `sources` rows and `catalogue_state`. A curated
# rebuild legitimately changes this digest, so it is compared with the bundle's own recorded
# value instead of an old archive literal; the pin still locks the reviewed bundle bytes.
ARCHIVE_STATE_KEY = "musicbrainz_core_sha256"


def schema_path(version) -> Path:
    """The exported Room schema the shipped bundle must match for its manifest schemaVersion."""
    return SCHEMA_DIR / f"{int(version)}.json"


def schema_snapshot(connection: sqlite3.Connection) -> dict:
    """Describe the objects Room will validate, in a stable order suitable for a pin."""
    tables = sorted(row[0] for row in connection.execute(
        "SELECT name FROM sqlite_master WHERE type='table' AND sql IS NOT NULL"))
    indices = []
    for table, name in connection.execute(
            "SELECT tbl_name,name FROM sqlite_master WHERE type='index' AND sql IS NOT NULL"):
        unique = connection.execute(
            "SELECT `unique` FROM pragma_index_list(?) WHERE name=?", (table, name)).fetchone()[0]
        columns = [row[2] for row in connection.execute("SELECT * FROM pragma_index_info(?)", (name,))]
        indices.append({"name": name, "table": table, "unique": bool(unique), "columns": columns})
    triggers = sorted(row[0] for row in connection.execute("SELECT name FROM sqlite_master WHERE type='trigger'"))
    identity = connection.execute("SELECT identity_hash FROM room_master_table WHERE id=42").fetchone()
    return {"tables": tables, "indices": sorted(indices, key=lambda index: index["name"]),
            "triggers": triggers, "identityHash": identity[0] if identity else None,
            "userVersion": connection.execute("PRAGMA user_version").fetchone()[0],
            "content": content_digest(connection)}


def content_digest(connection: sqlite3.Connection) -> str:
    """Hash every row of every table so a rebuild can prove the data did not drift.

    The file bytes of a rebuild are not reproducible (page fill order differs); the logical
    content is, and that is what makes a rebuilt bundle comparable with the reviewed one.
    """
    digest = hashlib.sha256()
    for (name,) in connection.execute(
            "SELECT name FROM sqlite_master WHERE type='table' AND sql IS NOT NULL ORDER BY name").fetchall():
        digest.update(name.encode())
        count = 0
        for row in connection.execute(f'SELECT * FROM "{name}" ORDER BY rowid'):
            digest.update(repr(row).encode())
            count += 1
        digest.update(str(count).encode())
    return digest.hexdigest()


def assert_room_schema_only(snapshot: dict, schema: dict) -> None:
    """Reject any packaged object Room would not expect, and any missing declared index.

    Room validates a packaged catalogue against its entities. An index or trigger the app adds
    at runtime (not declared in the schema) makes that validation fail, and then no catalogue
    installs at all: search and autocomplete return nothing. Ship schema objects only.
    """
    declared = {index["name"] for entity in schema["entities"] for index in entity.get("indices", [])}
    shipped = {index["name"] for index in snapshot["indices"]}
    assert shipped == declared, ("undeclared indices", sorted(shipped - declared), "missing indices", sorted(declared - shipped))
    leaked = [name for name in snapshot["triggers"] if not name.startswith(FTS_TRIGGER_PREFIX)]
    assert not leaked, ("runtime-only triggers", leaked)
    assert snapshot["identityHash"] == schema["identityHash"], "Room identity hash differs from the exported schema"


def _diff(expected, actual, path="") -> list[str]:
    """Report only the meaningful differences so a pin failure stays readable."""
    if isinstance(expected, dict) and isinstance(actual, dict):
        problems = []
        for key in sorted(set(expected) | set(actual)):
            problems += _diff(expected.get(key), actual.get(key), f"{path}.{key}" if path else key)
        return problems
    if isinstance(expected, list) and isinstance(actual, list) and all(isinstance(item, str) for item in expected + actual):
        added = [item for item in actual if item not in expected]
        removed = [item for item in expected if item not in actual]
        return [] if not (added or removed) else [f"{path}: unpinned {added!r} pinned-but-absent {removed!r}"]
    if isinstance(expected, list) and isinstance(actual, list) and all(
            isinstance(item, dict) and "name" in item for item in expected + actual):
        pinned = {item["name"]: item for item in expected}
        found = {item["name"]: item for item in actual}
        problems = []
        for name in sorted(set(pinned) | set(found)):
            if name not in found:
                problems.append(f"{path}: pinned object absent from the bundle: {name}")
            elif name not in pinned:
                problems.append(f"{path}: object not in the reviewed pin: {name}")
            else:
                problems += _diff(pinned[name], found[name], f"{path}[{name}]")
        return problems
    return [] if expected == actual else [f"{path or '<root>'}: pinned {expected!r}, found {actual!r}"]


def assert_matches_pin(snapshot: dict, manifest_env: dict, pin: dict) -> None:
    """Compare the bundle with the reviewed pin so a leaked rebuild can never ship."""
    actual = {"formatVersion": 1, "providerRevision": manifest_env["providerRevision"],
              **{key: snapshot[key] for key in ("tables", "indices", "triggers", "identityHash", "userVersion", "content")},
              **manifest_env["hashes"]}
    problems = _diff({key: pin[key] for key in pin if key not in {"purpose"}}, actual)
    assert not problems, ("packaged catalogue differs from the reviewed pin; rebuild and re-review before shipping", problems)


def build_pin(snapshot: dict, manifest_env: dict) -> dict:
    return {"formatVersion": 1, "purpose": PIN_PURPOSE, "providerRevision": manifest_env["providerRevision"],
            **{key: snapshot[key] for key in ("tables", "indices", "triggers", "identityHash", "userVersion", "content")},
            **manifest_env["hashes"]}


def check(database: Path | None, selection_path: Path, manifest_path: Path, compressed: Path | None = None,
          pin_path: Path | None = PIN_PATH, write_pin: bool = False):
    selection = json.loads(selection_path.read_text(encoding="utf-8"))
    ids = {row["mbid"] for row in selection}
    if len(selection) != 100 or len(ids) != 100 or not REQUIRED <= {row["name"] for row in selection}:
        raise AssertionError("selection must contain 100 unique MBIDs and all required composers")
    for row in selection:
        if str(uuid.UUID(row["mbid"])) != row["mbid"]:
            raise AssertionError(f"invalid MBID: {row}")
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    schema_file = schema_path(manifest.get("schemaVersion", 1))
    if not schema_file.is_file():
        raise FileNotFoundError(f"exported Room schema for schemaVersion {manifest.get('schemaVersion')} is missing: {schema_file}")
    pin = json.loads(pin_path.read_text(encoding="utf-8")) if pin_path and pin_path.is_file() else None
    if pin is None and not write_pin:
        raise FileNotFoundError(f"reviewed catalogue pin is missing: {pin_path}; review the bundle, then record it with --write-pin")
    if database is None:
        if compressed is None or not compressed.is_file():
            raise FileNotFoundError("curated catalogue database or .dbz asset is required")
        work = Path("app/build/tmp")
        work.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryDirectory(prefix="gould-catalogue-check-", dir=work) as temp:
            database = Path(temp) / "catalogue.db"
            with gzip.open(compressed, "rb") as source, database.open("wb") as target:
                shutil.copyfileobj(source, target, 1024 * 1024)
            return _check_database(database, selection, manifest, compressed, pin, pin_path, write_pin, schema_file)
    return _check_database(database, selection, manifest, compressed if compressed and compressed.exists() else None,
                           pin, pin_path, write_pin, schema_file)


def _check_database(database: Path, selection, manifest, compressed: Path | None, pin, pin_path, write_pin,
                    schema_file: Path = SCHEMA_PATH):
    file = manifest["files"][0]
    compressed_bytes = compressed.stat().st_size if compressed else None
    ids = {row["mbid"] for row in selection}
    sha = hashlib.sha256()
    with database.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            sha.update(block)
    digest = sha.hexdigest()
    if manifest["state"] != "READY" or manifest["expectedBytes"] != database.stat().st_size or file["bytes"] != database.stat().st_size or file["sha256"] != digest:
        raise AssertionError("manifest does not match the generated database")
    if file["rights"]["license"] != "CC0-1.0" or manifest["providerKind"] != "catalogue":
        raise AssertionError("unexpected seed rights or provider")
    db = sqlite3.connect(f"file:{database}?mode=ro", uri=True)
    try:
        assert db.execute("PRAGMA integrity_check").fetchone()[0] == "ok"
        schema = json.loads(schema_file.read_text(encoding="utf-8"))["database"]
        snapshot = schema_snapshot(db)
        assert_room_schema_only(snapshot, schema)
        assert db.execute("PRAGMA foreign_key_check").fetchone() is None
        # Schema 2 keeps the public MusicBrainz MBID directly on the artist entity row.
        artists = {row[0] for row in db.execute("SELECT id FROM entities WHERE kind='artist'")}
        assert artists == ids, (len(artists), len(ids), artists ^ ids)
        composers = db.execute("SELECT count(*) FROM entities WHERE kind='artist'").fetchone()[0]
        works = db.execute("SELECT count(*) FROM entities WHERE kind='work'").fetchone()[0]
        credits = db.execute("SELECT count(*) FROM relationships WHERE type='credit' AND role='composer'").fetchone()[0]
        assert composers == 100 and works > 0 and credits >= works
        outside = db.execute("""SELECT count(*) FROM relationships r JOIN entities et
            ON et.entityKey=r.toKey
            WHERE r.type='credit' AND r.role='composer' AND et.kind='artist' AND et.id NOT IN (%s)""" % ",".join("?" for _ in ids), tuple(sorted(ids))).fetchone()[0]
        assert outside == 0
        non_artist = db.execute("""SELECT count(*) FROM relationships r JOIN entities et
            ON et.entityKey=r.toKey
            WHERE r.type='credit' AND r.role='composer' AND et.kind<>'artist'""").fetchone()[0]
        assert non_artist == 0, "composer credit targets a non-artist entity"
        assert db.execute("SELECT count(*) FROM sources WHERE provider<>'musicbrainz'").fetchone()[0] == 0
        # Shared provenance lives once in `sources`: every row is the pinned MusicBrainz snapshot
        # and carries the full-export archive digest (schema 2 no longer repeats it per identity).
        provenance = db.execute("SELECT recordId,payloadSha256 FROM sources").fetchall()
        assert provenance, "bundle carries no MusicBrainz source provenance"
        assert {row[0] for row in provenance} == {manifest["providerRevision"]}, provenance
        recorded = dict(db.execute("SELECT `key`,value FROM catalogue_state"))
        assert len({row[1] for row in provenance}) == 1, provenance
        assert provenance[0][1] == recorded.get(ARCHIVE_STATE_KEY), (provenance, recorded.get(ARCHIVE_STATE_KEY))
        assert db.execute("SELECT count(*) FROM external_identities WHERE provider<>'musicbrainz'").fetchone()[0] == 0
        assert db.execute("SELECT count(*) FROM documents").fetchone()[0] == 0
        assert db.execute("SELECT count(*) FROM media").fetchone()[0] == 0
        state = dict(db.execute("SELECT `key`,value FROM catalogue_state WHERE `key` LIKE 'musicbrainz_%'"))
        # Shared provenance must be stored once and still resolve for every identity.
        repeated = db.execute("SELECT count(*) FROM (SELECT evidence FROM external_identities GROUP BY evidence HAVING length(evidence)>64 AND count(*)>1)").fetchone()[0]
        assert repeated == 0, "repeated long provenance evidence returned"
        shared = dict(db.execute("SELECT evidence,count(*) FROM external_identities GROUP BY evidence"))
        for reference, count in shared.items():
            if reference.startswith("shared:"):
                assert count > 1
                key = "evidence:" + reference.removeprefix("shared:")
                assert db.execute("SELECT length(value) FROM catalogue_state WHERE `key`=?", (key,)).fetchone(), reference
        assert state["musicbrainz_core_sha256"], "install pin key missing from catalogue_state"
        # Pin the reviewed bundle itself: schema objects, identity hash and both hashes. A future
        # rebuild that leaks a runtime object or changes content fails here instead of shipping.
        env = {"providerRevision": manifest["providerRevision"],
               "hashes": {"database": {"bytes": database.stat().st_size, "sha256": digest},
                          "asset": {"file": compressed.name if compressed else file["relativePath"],
                                    "bytes": compressed_bytes,
                                    "sha256": _file_sha256(compressed) if compressed else None}}}
        if write_pin:
            assert pin_path is not None, "--write-pin needs an output path"
            pin_path.parent.mkdir(parents=True, exist_ok=True)
            pin_path.write_text(json.dumps(build_pin(snapshot, env), indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        else:
            assert_matches_pin(snapshot, env, pin)
        return {"composers": composers, "works": works, "composer_relationships": credits,
                "database_bytes": database.stat().st_size, "database_sha256": digest,
                "compressed_bytes": compressed_bytes,
                "source_snapshot": manifest["providerRevision"], "selection_periods": sorted({row["period"] for row in selection}),
                "pin": str(pin_path) if pin_path else None, "pin_written": write_pin}
    finally:
        db.close()


def _file_sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def check_rebuild(source: Path, selection: Path, pin_path: Path = PIN_PATH):
    """Rebuild the bundle from the inspected Core database and prove it still matches the pin.

    Requires the pinned source snapshot; run this whenever the builder, the generator or the
    Room schema changes, before replacing the packaged asset.
    """
    import build_curated_catalogue

    pin = json.loads(pin_path.read_text(encoding="utf-8"))
    work = Path("app/build/tmp")
    work.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="gould-catalogue-rebuild-", dir=work) as temp:
        build_curated_catalogue.build(source, selection, Path(temp))
        database = Path(temp) / "catalogue.db"
        db = sqlite3.connect(f"file:{database}?mode=ro", uri=True)
        try:
            snapshot = schema_snapshot(db)
        finally:
            db.close()
        manifest = json.loads((Path(temp) / "manifest.json").read_text(encoding="utf-8"))
        assert_room_schema_only(snapshot, json.loads(schema_path(manifest.get("schemaVersion", 1)).read_text(encoding="utf-8"))["database"])
        env = {"providerRevision": manifest["providerRevision"],
               "hashes": {"database": {"bytes": database.stat().st_size, "sha256": _file_sha256(database)},
                          "asset": {"file": pin["asset"]["file"], "bytes": None, "sha256": None}}}
        # File bytes are not reproducible across rebuilds; the schema objects and the row content are.
        compared = [key for key in pin if key not in {"purpose", "asset", "database"}]
        problems = _diff({key: pin[key] for key in compared}, {key: build_pin(snapshot, env)[key] for key in compared})
        assert not problems, ("rebuilt catalogue differs from the reviewed pin", problems)
        return {"content": snapshot["content"], "identityHash": snapshot["identityHash"],
                "indices": snapshot["indices"], "triggers": snapshot["triggers"], "matchesPin": True,
                "pin": str(pin_path)}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("app/src/main/assets/catalogue/musicbrainz-core-20261205"))
    parser.add_argument("--database", type=Path)
    parser.add_argument("--selection", type=Path)
    parser.add_argument("--manifest", type=Path)
    parser.add_argument("--compressed", type=Path)
    parser.add_argument("--pin", type=Path, default=PIN_PATH)
    parser.add_argument("--write-pin", action="store_true", help="record the reviewed bundle in the pin (review first)")
    parser.add_argument("--rebuild-source", type=Path, help="rebuild from the pinned Core database and compare with the pin")
    args = parser.parse_args()
    selection = args.selection or args.root.parent / "classical-composers.json"
    if args.rebuild_source:
        print(json.dumps(check_rebuild(args.rebuild_source, selection, args.pin), indent=2, ensure_ascii=False))
        sys.exit(0)
    print(json.dumps(check(args.database, selection, args.manifest or args.root / "manifest.json",
                           args.compressed or args.root / "catalogue.dbz", args.pin, args.write_pin),
                     indent=2, ensure_ascii=False))
