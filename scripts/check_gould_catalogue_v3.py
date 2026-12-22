#!/usr/bin/env python3
"""Read-only validation of the generated Gould CID catalogue package."""
import hashlib
import json
import sqlite3
import sys
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
DIR=ROOT/"app/src/main/assets/catalogue/gould-catalogue-v3"

def main():
    manifest=json.loads((DIR/"manifest.json").read_text())
    ids=json.loads((DIR/"identity-manifest.json").read_text())
    digest=hashlib.sha256((DIR/"catalogue.db").read_bytes()).hexdigest()
    if digest!=manifest["sha256"]: raise SystemExit("catalogue.db hash mismatch")
    uri=f"file:{DIR/'catalogue.db'}?mode=ro"
    db=sqlite3.connect(uri,uri=True)
    db.execute("PRAGMA foreign_keys=ON")
    counts=dict(db.execute("SELECT kind,count(*) FROM catalogue_entity GROUP BY kind"))
    expected={"composer":100,"work":324,"movement":602,"collection":6}
    if counts!=expected: raise SystemExit(f"wrong entity counts: {counts}")
    if db.execute("PRAGMA integrity_check").fetchone()[0]!="ok": raise SystemExit("integrity_check failed")
    if db.execute("PRAGMA foreign_key_check").fetchall(): raise SystemExit("foreign_key_check failed")
    if db.execute("SELECT count(*) FROM catalogue_entity e LEFT JOIN (SELECT cid FROM composer UNION ALL SELECT cid FROM work UNION ALL SELECT cid FROM collection UNION ALL SELECT cid FROM movement) x ON e.cid=x.cid WHERE x.cid IS NULL").fetchone()[0]:
        raise SystemExit("entity subtype missing")
    if db.execute("SELECT count(*) FROM catalogue_fts").fetchone()[0]!=sum(expected.values()): raise SystemExit("FTS row count mismatch")
    if len({e["cid"] for e in ids["entities"]})!=len(ids["entities"]): raise SystemExit("duplicate canonical CID")
    print(f"Gould catalogue v3 PASS: {counts}; {len(ids['aliases'])} aliases; SHA-256 {digest}")
    db.close()

if __name__=="__main__": main()
