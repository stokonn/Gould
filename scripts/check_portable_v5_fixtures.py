#!/usr/bin/env python3
"""Validate the synthetic portable v5 backup fixtures against the real Room schema.

Replaces the historical Stage 3B checker that was removed with the old planning
directory. It preserves the original guarantees: checksummed envelope, journal
schema 10, size bound, checksummed sections, SQLite row insertion with foreign
keys enforced, draft/archive/evidence hash verification and unique UUIDv5
personal identities. It is version-independent and runs against the committed
fixtures in app/src/androidTest/assets/stage3b/.
"""
import base64
import hashlib
import json
import sqlite3
import sys
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
FIXTURES = ROOT / "app/src/androidTest/assets/stage3b"
SCHEMA = ROOT / "app/schemas/com.opus.piano.data.OpusDatabase/10.json"


def canonical(value) -> bytes:
    return json.dumps(value, ensure_ascii=False, separators=(",", ":"), sort_keys=True).encode()


def digest(value) -> str:
    return hashlib.sha256(canonical(value)).hexdigest()


def check(path: Path) -> dict:
    raw = path.read_bytes()
    document = json.loads(raw)
    expected = document.pop("sha256")
    assert digest(document) == expected, f"{path.name}: envelope checksum mismatch"
    assert document["version"] == 5, f"{path.name}: expected portable format v5"
    assert document["journalSchema"] == 10, f"{path.name}: expected journal schema 10"
    assert len(raw) < 32 * 1024 * 1024, f"{path.name}: fixture exceeds 32 MiB"
    sections = {}
    for key, value in document["sections"].items():
        assert digest(value["data"]) == value["sha256"], f"{path.name}: section {key} checksum mismatch"
        sections[key] = value["data"]

    connection = sqlite3.connect(":memory:")
    connection.execute("PRAGMA foreign_keys = ON")
    entities = json.loads(SCHEMA.read_text(encoding="utf-8"))["database"]["entities"]
    for entity in entities:
        connection.execute(entity["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
        for index in entity.get("indices", []):
            connection.execute(index["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
    for section in ["journal", "identities"]:
        for table in [entity["tableName"] for entity in entities if entity["tableName"] in sections[section]]:
            for row in sections[section][table]:
                columns = ",".join(row)
                placeholders = ",".join("?" for _ in row)
                connection.execute(
                    f"INSERT INTO {table} ({columns}) VALUES ({placeholders})", list(row.values()))
    for row in sections["recovery"]["completions"]:
        connection.execute(
            "INSERT INTO practice_completion_evidence VALUES (?,?)",
            (row["token"], row["durationMillis"]))
    for section, table in [("drafts", "practice_drafts"),
                           ("archives", "practice_recovery_archives"),
                           ("evidence", "recovery_evidence")]:
        for row in sections["recovery"][section]:
            payload = base64.b64decode(row["rawBase64"], validate=True)
            assert hashlib.sha256(payload).hexdigest() == row["sha256"], (
                f"{path.name}: {section} payload hash mismatch")
            if section == "drafts":
                connection.execute(
                    "INSERT INTO practice_drafts VALUES (?,CAST(? AS TEXT),?)",
                    (row["id"], payload, row["updatedAt"]))
            elif section == "archives":
                connection.execute(
                    "INSERT INTO practice_recovery_archives VALUES (?,CAST(? AS TEXT),?,?)",
                    (row["id"], payload, row["updatedAt"], row["archivedAt"]))
            else:
                connection.execute(
                    "INSERT INTO recovery_evidence VALUES (?,?,?,?,?,?,?,?)",
                    (row["id"], payload, row["sha256"], row["updatedAt"], row["archivedAt"],
                     row["origin"], row["classification"], row["completionToken"]))
    assert not connection.execute("PRAGMA foreign_key_check").fetchall(), (
        f"{path.name}: foreign key violation after insertion")
    ids = [row["canonicalId"] for row in sections["identities"]["personal_catalogue_identities"]]
    assert len(ids) == len(set(ids)), f"{path.name}: duplicate personal catalogue identity"
    assert all(str(uuid.UUID(value)) == value for value in ids), (
        f"{path.name}: non-canonical UUID in identities")
    result = {
        "file": path.name,
        "bytes": len(raw),
        "sha256": hashlib.sha256(raw).hexdigest(),
        "pieces": connection.execute("SELECT count(*) FROM pieces").fetchone()[0],
        "sessions": connection.execute("SELECT count(*) FROM sessions").fetchone()[0],
        "creditMillis": connection.execute(
            "SELECT coalesce(sum(durationMillis),0) FROM sessions").fetchone()[0],
    }
    print("PASS", json.dumps(result))
    return result


def main() -> int:
    try:
        for name in ["full-v5.json", "minimal-v5.json", "unknown-v5.json"]:
            check(FIXTURES / name)
    except (AssertionError, KeyError, ValueError, sqlite3.Error) as error:
        print(f"FAIL: {error}", file=sys.stderr)
        return 1
    print("PASS: portable v5 backup fixtures validated against Room schema 10")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
