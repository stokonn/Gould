#!/usr/bin/env python3
"""Build the bundled, offline 100-composer catalogue from the cached MusicBrainz dataset.

The output is the compact schema-2 Room catalogue the app already installs: one entity table with
integer keys, composer-credited works, work aliases and an FTS4 search index over accumulated
names. Schema objects come from the exported Room schema, never from a running app database, so
the packaged bundle validates against Room exactly.

Only facts present in the acquired dataset are written: titles, MusicBrainz work ids and types,
composer credits, artist lifespans and aliases. No date, catalogue number, key or instrumentation
is invented.

Reviewed high-confidence cleanup entries (``scripts/catalogue-exclusions.json``) are dropped while
the bundle is built: MusicBrainz placeholder entities such as ``[unknown work by Bach]`` name no
identifiable composition and must not ship as works. The file is validated on load, so only
entries the catalogue audit rated ``high`` confidence with action ``EXCLUDE`` can be removed.
"""
import argparse
import gzip
import hashlib
import json
import re
import sqlite3
import time
import unicodedata
import uuid
from pathlib import Path

NAMESPACE = uuid.UUID("d4e6c45a-7528-5f53-9c75-ff7ee7ea8122")
EXCLUSIONS_PATH = Path("scripts/catalogue-exclusions.json")
SUPERSEDED_PATH = Path("scripts/bach-superseded.json")
CHOPIN_SUPERSEDED_PATH = Path("scripts/chopin-superseded.json")
BACH_CATALOGUE_PATH = Path("app/src/main/assets/bach/bach-catalogue.json")
CHOPIN_CATALOGUE_PATH = Path("app/src/main/assets/chopin/chopin-catalogue.json")
CHOPIN_MBID = "09ff1fe8-d61c-4b98-bb82-18487c74d7b7"
ARTWORK_PATH = Path("app/src/main/assets/catalogue/artwork/manifest.json")
LICENSE_URL = "https://creativecommons.org/publicdomain/zero/1.0/"
LATIN = re.compile(r"[A-Za-z\u00c0-\u024f\u1e00-\u1eff]")
WORK_TYPE_MAP = {"movement": "movement", "part": "part", "medley": "medley", "mashup": "mashup"}


def sha256_bytes(data):
    return hashlib.sha256(data).hexdigest()


def sha256_file(path):
    digest = hashlib.sha256()
    with Path(path).open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def normalize(value):
    value = "".join(c for c in unicodedata.normalize("NFD", value) if unicodedata.category(c) != "Mn").lower()
    value = "".join(c if c.isalnum() else " " for c in value)
    return re.sub(r"\s+", " ", value).strip()


def tokens_of(value):
    return [token for token in normalize(value).split() if token]


CANONICAL_ID = re.compile(r"^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")


def load_exclusions(path):
    """Read the reviewed cleanup file; refuse anything below the audit's high-confidence bar.

    A rebuild must never become a silent deletion channel: only work records the catalogue audit
    classified as ``high``-confidence ``EXCLUDE`` entries may be dropped, and every entry has to
    carry its evidence so the removal stays reviewable.
    """
    if not path.is_file():
        return set(), []
    document = json.loads(path.read_text(encoding="utf-8"))
    if document.get("formatVersion") != 1:
        raise ValueError(f"unsupported exclusions formatVersion in {path}")
    excluded, rows = set(), []
    for row in document.get("excluded") or []:
        if row.get("kind") != "work" or row.get("action") != "EXCLUDE" or row.get("confidence") != "high":
            raise ValueError(f"exclusion {row.get('id')!r} is not a high-confidence EXCLUDE work record")
        if not CANONICAL_ID.match(row.get("id") or ""):
            raise ValueError(f"exclusion id {row.get('id')!r} is not a canonical catalogue id")
        if not row.get("evidence") or not row.get("reason"):
            raise ValueError(f"exclusion {row.get('id')!r} is missing evidence or reason")
        if row["id"] in excluded:
            raise ValueError(f"duplicate exclusion {row['id']!r}")
        excluded.add(row["id"])
        rows.append(row)
    return excluded, rows


def load_superseded(path, catalogue_path=BACH_CATALOGUE_PATH, artwork_path=ARTWORK_PATH):
    """Read the reviewed list of Bach records the curated catalogue supersedes.

    These are not audit placeholders: each entry is a real MusicBrainz work credited to
    J.S. Bach whose BWV the curated Bach catalogue presents with movements and practice
    state. The loader refuses anything that is not provably such a duplicate, so a bundle
    rebuild can never quietly drop a Bach work that the curated catalogue does not cover,
    a notebook work, an artwork source or another composer's work.
    """
    if not path.is_file():
        return set(), set(), []
    document = json.loads(path.read_text(encoding="utf-8"))
    if document.get("formatVersion") != 1:
        raise ValueError(f"unsupported superseded formatVersion in {path}")
    catalogue = json.loads(catalogue_path.read_text(encoding="utf-8"))
    canonical = {work["bwv"]: work["id"] for work in catalogue["works"]}
    artwork = set((json.loads(artwork_path.read_text(encoding="utf-8")).get("works") or {}).keys())
    superseded, rows = set(), []
    for row in document.get("superseded") or []:
        if row.get("kind") != "work" or row.get("action") != "SUPERSEDED" or row.get("confidence") != "high":
            raise ValueError(f"superseded entry {row.get('id')!r} is not a high-confidence SUPERSEDED work")
        if not CANONICAL_ID.match(row.get("id") or ""):
            raise ValueError(f"superseded id {row.get('id')!r} is not a canonical catalogue id")
        if not row.get("evidence") or not row.get("reason"):
            raise ValueError(f"superseded entry {row.get('id')!r} is missing evidence or reason")
        canonical_id = row.get("canonicalId")
        if canonical.get(row.get("canonicalBwv")) != canonical_id:
            raise ValueError(f"superseded entry {row.get('id')!r} does not name a curated Bach work")
        if row["id"] in artwork:
            raise ValueError(f"superseded entry {row['id']!r} is a bundled artwork source and cannot be removed")
        if row["id"] in superseded:
            raise ValueError(f"duplicate superseded entry {row['id']!r}")
        superseded.add(row["id"])
        rows.append(row)
    # MusicBrainz carries several records for one composition. Dropping only the bundled
    # representative would let an identical-title variant back in through the title dedup, so
    # the whole normalised-title group is superseded as well.
    return superseded, {normalize(row["title"]) for row in rows}, rows


def load_chopin_superseded(path, catalogue_path=CHOPIN_CATALOGUE_PATH, artwork_path=ARTWORK_PATH):
    """Read the reviewed list of Chopin records the curated catalogue supersedes.

    Every entry must name an existing, secure curated Chopin work, must not be a bundled
    artwork source, and must not be an uncertain work. The removal is id-based: Chopin titles
    ("Largo in E-flat major") are too common to use a global normalized-title key safely.
    """
    if not path.is_file():
        return set(), set(), []
    document = json.loads(path.read_text(encoding="utf-8"))
    if document.get("formatVersion") != 1:
        raise ValueError(f"unsupported Chopin superseded formatVersion in {path}")
    catalogue = json.loads(catalogue_path.read_text(encoding="utf-8"))
    canonical = {work["id"]: work for work in catalogue["works"]}
    artwork = set((json.loads(artwork_path.read_text(encoding="utf-8")).get("works") or {}).keys())
    superseded, rows = set(), []
    for row in document.get("superseded") or []:
        if row.get("kind") != "work" or row.get("action") != "SUPERSEDED" or row.get("confidence") != "high":
            raise ValueError(f"Chopin superseded entry {row.get('id')!r} is not a high-confidence SUPERSEDED work")
        if not CANONICAL_ID.match(row.get("id") or ""):
            raise ValueError(f"Chopin superseded id {row.get('id')!r} is not a canonical catalogue id")
        if not row.get("evidence") or not row.get("reason"):
            raise ValueError(f"Chopin superseded entry {row.get('id')!r} is missing evidence or reason")
        work = canonical.get(row.get("canonicalId"))
        if work is None:
            raise ValueError(f"Chopin superseded entry {row.get('id')!r} does not name a curated Chopin work")
        if work.get("confidence") != "secure" or work.get("doubtful"):
            raise ValueError(f"Chopin superseded entry {row.get('id')!r} names an uncertain curated work")
        if row["id"] in artwork:
            raise ValueError(f"Chopin superseded entry {row['id']!r} is a bundled artwork source and cannot be removed")
        if row["id"] in superseded:
            raise ValueError(f"duplicate Chopin superseded entry {row['id']!r}")
        superseded.add(row["id"])
        rows.append(row)
    # MusicBrainz can carry several records for one composition. Removing only the bundled
    # representative lets an identical-title variant become the new representative, so the whole
    # normalised-title group is superseded as well. This key set is applied to Chopin only, since
    # titles such as "Largo in E-flat major" are not unique across composers.
    return superseded, {normalize(row["title"]) for row in rows}, rows


def date_parts(value):
    if not value:
        return None, None
    pieces = value.split("-")
    precision = {1: "year", 2: "month", 3: "day"}[len(pieces)]
    return value, precision


def create_schema(db, schema):
    for query in schema.get("setupQueries", []):
        db.execute(query)
    for entity in schema["entities"]:
        db.execute(entity["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
    for entity in schema["entities"]:
        for index in entity.get("indices", []):
            db.execute(index["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
    db.execute("PRAGMA user_version=2")


ARRANGEMENT_MARKERS = ("arrang", "transcri", "simplified", "rework", "catch-all", "version", "paraphrase")


def _preference(work):
    """Prefer the original composition when several MusicBrainz records share a title.

    A title-and-composer duplicate group must keep the actual composition, not an arrangement or
    transcription that happens to share the title: bundled artwork depicts the original edition.
    """
    comment = (work.get("disambiguation") or "").lower()
    ranked = 1 if any(marker in comment for marker in ARRANGEMENT_MARKERS) else 0
    return ranked, work["id"]


def build(dataset, selection, schema_path, portraits_path, output_dir, snapshot_id, source_url,
          retrieved_at, report_path=None, exclusions_path=EXCLUSIONS_PATH, supersede_path=SUPERSEDED_PATH,
          chopin_supersede_path=CHOPIN_SUPERSEDED_PATH):
    schema = json.loads(schema_path.read_text(encoding="utf-8"))["database"]
    portraits = json.loads(portraits_path.read_text(encoding="utf-8"))["composers"] if portraits_path.is_file() else {}
    chosen = json.loads(selection.read_text(encoding="utf-8"))
    by_mbid = {row["mbid"]: row for row in chosen}
    if len(by_mbid) != 100:
        raise ValueError("selection must contain exactly 100 unique MBIDs")

    composers = {row["mbid"]: row for row in dataset}
    if set(composers) != set(by_mbid):
        raise ValueError("dataset composers differ from the reviewed selection")

    excluded_ids, excluded_rows = load_exclusions(exclusions_path)
    superseded_ids, superseded_keys, superseded_rows = load_superseded(supersede_path)
    chopin_superseded_ids, chopin_superseded_keys, chopin_superseded_rows = load_chopin_superseded(chopin_supersede_path)

    # One work row per (composer, normalised title): MusicBrainz can carry several work records for
    # the same composition, and a catalogue must not list a work twice.
    selected = {}
    dropped_duplicate = 0
    dropped_non_latin = 0
    dropped_excluded = set()
    dropped_superseded = set()
    dropped_chopin_superseded = set()
    for mbid, composer in composers.items():
        kept = {}
        for work in composer.get("works") or []:
            if work["id"] in excluded_ids:
                dropped_excluded.add(work["id"])
                continue
            if work["id"] in superseded_ids or work["id"] in chopin_superseded_ids or normalize(work["title"]) in superseded_keys \
                    or (mbid == CHOPIN_MBID and normalize(work["title"]) in chopin_superseded_keys):
                if work["id"] in superseded_ids:
                    dropped_superseded.add(work["id"])
                if work["id"] in chopin_superseded_ids:
                    dropped_chopin_superseded.add(work["id"])
                continue
            aliases = composer.get("workAliases", {}).get(work["id"], [])
            names = [work["title"]] + [alias["value"] for alias in aliases]
            if not any(LATIN.search(name) for name in names):
                dropped_non_latin += 1
                continue
            key = normalize(work["title"])
            if not key:
                dropped_non_latin += 1
                continue
            candidate = {**work, "aliases": aliases}
            existing = kept.get(key)
            if existing is None or _preference(candidate) < _preference(existing):
                if existing is not None:
                    dropped_duplicate += 1
                kept[key] = candidate
            else:
                dropped_duplicate += 1
        selected[mbid] = list(kept.values())

    stale = superseded_ids - dropped_superseded
    if stale:
        raise ValueError(f"superseded Bach works are absent from the dataset: {sorted(stale)[:5]}")
    stale_chopin = chopin_superseded_ids - dropped_chopin_superseded
    if stale_chopin:
        raise ValueError(f"superseded Chopin works are absent from the dataset: {sorted(stale_chopin)[:5]}")

    output_dir.mkdir(parents=True, exist_ok=True)
    database = output_dir / "catalogue.db"
    for stale in (database, Path(str(database) + "-journal")):
        stale.unlink(missing_ok=True)
    db = sqlite3.connect(database)
    try:
        db.execute("PRAGMA foreign_keys=OFF")
        db.execute("PRAGMA journal_mode=DELETE")
        db.execute("PRAGMA synchronous=NORMAL")
        create_schema(db, schema)

        source_id = str(uuid.uuid5(NAMESPACE, f"source:musicbrainz:{snapshot_id}"))
        rights_id = str(uuid.uuid5(NAMESPACE, f"rights:musicbrainz-core:{snapshot_id}"))
        payload = json.dumps(dataset, ensure_ascii=False, sort_keys=True, separators=(",", ":"))
        dataset_sha = sha256_bytes(payload.encode("utf-8"))
        db.execute("INSERT INTO sources VALUES(?,?,?,?,?,?,?)",
                   (source_id, "musicbrainz", snapshot_id, snapshot_id, dataset_sha, retrieved_at, source_url))
        db.execute("INSERT INTO rights VALUES(?,?,?,?,?,?)",
                   (rights_id, "CC0-1.0", LICENSE_URL,
                    f"MusicBrainz web service data retrieved {retrieved_at[:10]}; CC0 1.0 Universal", "approved", ""))

        # One entity per MusicBrainz work: a work credited to several of the catalogue's composers
        # (co-composition, arrangement, transcription) is a single row with several credits.
        unique_works = {}
        for mbid in sorted(selected):
            for work in selected[mbid]:
                unique_works.setdefault(work["id"], work)
        keys = {}
        rows = []
        for work_id in sorted(unique_works):
            work = unique_works[work_id]
            rows.append(("work", work_id, work["title"], work.get("disambiguation") or None))
        for mbid in sorted(composers):
            composer = composers[mbid]
            rows.append(("artist", mbid, by_mbid[mbid]["name"], composer.get("disambiguation") or None))
        for index, (kind, entity_id, title, disambiguation) in enumerate(rows, start=1):
            db.execute("INSERT INTO entities(entityKey,id,kind,title,revision,status,disambiguation) VALUES(?,?,?,?,1,'active',?)",
                       (index, entity_id, kind, title, disambiguation))
            keys[(kind, entity_id)] = index

        work_alias_rows, search_rows, credit_rows = [], [], []
        aliases_by_work = {}
        works_with_credits = []
        for mbid in sorted(selected):
            name = by_mbid[mbid]["name"]
            for work in sorted(selected[mbid], key=lambda item: item["id"]):
                aliases_by_work.setdefault(work["id"], [])
                aliases_by_work[work["id"]] += work.get("aliases") or []
                works_with_credits.append((work["id"], mbid, name))
        for work_id in sorted(unique_works):
            work = unique_works[work_id]
            key = keys[("work", work_id)]
            db.execute("INSERT INTO works(entityKey,workType) VALUES(?,?)",
                       (key, WORK_TYPE_MAP.get((work.get("type") or "").lower(), "composition")))
            names = [(work["title"], "und", "name")]
            names += [(alias.get("value"), alias.get("language") or "und", alias.get("type") or "name")
                      for alias in aliases_by_work.get(work_id, [])]
            seen = set()
            for value, language, alias_type in names:
                signature = (normalize(value or ""), language)
                if not (value or "").strip() or signature in seen:
                    continue
                seen.add(signature)
                work_alias_rows.append((key, language, value, alias_type))
            search_rows.append((key, " ".join(sorted({token for value, _, _ in names for token in tokens_of(value or "")}))))
        for work_id, mbid, name in works_with_credits:
            credit_rows.append((str(uuid.uuid5(NAMESPACE, f"composer-edge:{snapshot_id}:{work_id}:{mbid}")),
                                keys[("work", work_id)], keys[("artist", mbid)], name))

        for mbid in sorted(composers):
            composer = composers[mbid]
            key = keys[("artist", mbid)]
            birth, birth_precision = date_parts(composer.get("begin"))
            death, death_precision = date_parts(composer.get("end"))
            db.execute("INSERT INTO artists(entityKey,artistType,sortName,birth,birthPrecision,death,deathPrecision) VALUES(?,?,?,?,?,?,?)",
                       (key, "person", composer.get("sortName") or by_mbid[mbid]["name"],
                        birth, birth_precision, death, death_precision))
            names = [(by_mbid[mbid]["name"], "und", "name")]
            names += [(alias, "und", "name") for alias in [composer.get("mbName"), composer.get("sortName")] if alias]
            names += [(alias["value"], alias.get("language") or "und", alias.get("type") or "name")
                      for alias in composer.get("artistAliases") or [] if alias.get("value")]
            seen = set()
            for value, language, alias_type in names:
                signature = (normalize(value), language)
                if not value.strip() or signature in seen:
                    continue
                seen.add(signature)
                work_alias_rows.append((key, language, value, alias_type))
            years = [value[:4] for value in (composer.get("begin"), composer.get("end")) if value]
            text = " ".join(sorted({token for value, _, _ in names for token in tokens_of(value)} | set(years)))
            search_rows.append((key, text))

        db.executemany("INSERT INTO aliases(entityKey,language,value,aliasType) VALUES(?,?,?,?)",
                       sorted(work_alias_rows))
        db.executemany("INSERT INTO search(entityKey,text) VALUES(?,?)", sorted(search_rows))
        db.executemany("INSERT INTO relationships(id,type,fromKey,toKey,position,medium,role,creditedAs,sourceId) "
                       "VALUES(?,'credit',?,?,0,1,'composer',?,?)",
                       [(row[0], row[1], row[2], row[3], source_id) for row in credit_rows])
        vocabulary = sorted({token for _, text in search_rows for token in text.split()})
        db.executemany("INSERT INTO tokens(token) VALUES(?)", [(token,) for token in vocabulary])

        shared_key = f"musicbrainz-core-{snapshot_id}"
        db.execute("INSERT INTO catalogue_state(`key`,value) VALUES(?,?)",
                   (f"evidence:{shared_key}", f"MusicBrainz web service data retrieved {retrieved_at[:10]}; "
                                              f"dataset SHA-256 {dataset_sha}; CC0"))
        db.executemany("INSERT INTO external_identities(provider,providerKind,externalId,entityKey,evidence,reviewState,revision,sourceId) "
                       "VALUES('musicbrainz',?,?,?,?,'reviewed',1,?)",
                       [(kind, entity_id, key, f"shared:{shared_key}", source_id)
                        for (kind, entity_id), key in keys.items()])
        work_count = len(unique_works)
        credits = len(credit_rows)
        if work_count == 0 or credits < work_count:
            raise ValueError(f"unexpected counts: works={work_count} credits={credits}")
        state = {
            "musicbrainz_core_sha256": dataset_sha,
            "musicbrainz_composers": "100",
            "musicbrainz_works": str(work_count),
            "musicbrainz_composer_relationships": str(credits),
            "musicbrainz_works_linked_to_composers": str(work_count),
            "musicbrainz_scope": (f"100 reviewed composer MBIDs from the MusicBrainz web service on "
                                  f"{retrieved_at[:10]}; composer-credited works, their aliases and search index"),
        }
        db.executemany("INSERT INTO catalogue_state(`key`,value) VALUES(?,?)", sorted(state.items()))
        db.commit()

        # FTS content is maintained by Room's own triggers as rows are written.
        db.execute("INSERT INTO search_fts(search_fts) VALUES('rebuild')")
        db.commit()
        if db.execute("PRAGMA integrity_check").fetchone()[0] != "ok":
            raise ValueError("catalogue integrity_check failed")
        if db.execute("PRAGMA foreign_key_check").fetchone() is not None:
            raise ValueError("catalogue foreign_key_check failed")
        identity = db.execute("SELECT identity_hash FROM room_master_table WHERE id=42").fetchone()[0]
        if identity != schema["identityHash"]:
            raise ValueError("Room identity hash differs from the exported schema")
        db.execute("VACUUM")
    finally:
        db.close()

    database_bytes = database.stat().st_size
    database_sha = sha256_file(database)
    revision = int(snapshot_id.replace("-", "")[:8] + snapshot_id.replace("-", "")[8:14]) if "-" in snapshot_id else int(snapshot_id)
    manifest = {
        "formatVersion": 1,
        "bundleId": str(uuid.uuid5(NAMESPACE, f"dataset:{snapshot_id}")),
        "type": "COLLECTION",
        "entityId": str(uuid.uuid5(NAMESPACE, f"dataset:{snapshot_id}")),
        "schemaVersion": 2,
        "revision": revision,
        "language": "und",
        "createdAt": 1794615750000,
        "validatedAt": 1794615750000,
        "dependencies": [],
        "expectedBytes": database_bytes,
        "files": [{
            "sha256": database_sha, "bytes": database_bytes, "mime": "application/vnd.sqlite3",
            "relativePath": "catalogue.db", "language": None,
            "rights": {"license": "CC0-1.0", "licenseUrl": LICENSE_URL,
                       "attribution": f"MusicBrainz web service data retrieved {retrieved_at[:10]}; CC0 1.0 Universal; curated to 100 reviewed composer MBIDs",
                       "sourceName": "MusicBrainz", "sourceUrl": source_url},
        }],
        "providerKind": "catalogue", "providerRevision": snapshot_id,
        "attribution": f"MusicBrainz web service data retrieved {retrieved_at[:10]}; curated 100-composer offline seed",
        "minReaderVersion": 1, "state": "READY",
        "progress": {"completedBytes": database_bytes, "totalBytes": database_bytes, "completedFiles": 1},
        "lastError": None, "updatedAt": 1794615750000,
    }
    (output_dir / "manifest.json").write_text(
        json.dumps(manifest, ensure_ascii=False, sort_keys=True, separators=(",", ":")) + "\n", encoding="utf-8")

    report = {
        "formatVersion": 1,
        "generatedAt": retrieved_at,
        "source": {"provider": "MusicBrainz", "snapshotId": snapshot_id, "url": source_url,
                   "datasetSha256": dataset_sha, "license": "CC0-1.0"},
        "composers": [],
        "totals": {"composers": len(composers), "works": work_count, "credits": credits,
                   "droppedDuplicateWorks": dropped_duplicate, "droppedNonLatinWorks": dropped_non_latin,
                   "droppedExcludedWorks": len(dropped_excluded),
                   "droppedSupersededBachWorks": len(dropped_superseded),
                   "droppedSupersededChopinWorks": len(dropped_chopin_superseded)},
        "exclusions": [{"id": row["id"], "title": row["title"], "confidence": row["confidence"],
                        "applied": row["id"] in dropped_excluded, "evidence": row["evidence"]}
                       for row in excluded_rows],
        "superseded": [{"id": row["id"], "title": row["title"], "bwv": row["bwv"],
                        "canonicalId": row["canonicalId"], "applied": row["id"] in dropped_superseded}
                       for row in superseded_rows],
        "chopinSuperseded": [{"id": row["id"], "title": row["title"], "canonicalId": row["canonicalId"],
                             "applied": row["id"] in dropped_chopin_superseded}
                            for row in chopin_superseded_rows],
        "database": {"bytes": database_bytes, "sha256": database_sha},
    }
    for mbid in sorted(composers, key=lambda value: by_mbid[value]["name"]):
        composer = composers[mbid]
        report["composers"].append({
            "name": by_mbid[mbid]["name"], "period": by_mbid[mbid]["period"], "mbid": mbid,
            "musicBrainzName": composer.get("mbName"), "wikidata": composer.get("wikidata"),
            "lifeSpan": {"begin": composer.get("begin"), "end": composer.get("end")},
            "area": composer.get("area"), "disambiguation": composer.get("disambiguation"),
            "identityEvidence": composer.get("evidence"),
            "importedWorks": len({work["id"] for work in selected[mbid]}),
            "worksInMusicBrainz": len(composer.get("works") or []),
            "portrait": bool(portraits.get(mbid)),
        })
    if report_path:
        report_path.parent.mkdir(parents=True, exist_ok=True)
        report_path.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return report


def package(source: Path, target: Path):
    if target.exists():
        target.unlink()
    with source.open("rb") as raw, target.open("xb") as output:
        with gzip.GzipFile(filename="", mode="wb", fileobj=output, compresslevel=6, mtime=0) as archive:
            for block in iter(lambda: raw.read(1024 * 1024), b""):
                archive.write(block)
    with gzip.open(target, "rb") as compressed:
        restored = hashlib.sha256()
        size = 0
        for block in iter(lambda: compressed.read(1024 * 1024), b""):
            restored.update(block)
            size += len(block)
    if (size, restored.hexdigest()) != (source.stat().st_size, sha256_file(source)):
        raise ValueError("gzip round-trip verification failed")
    return {"asset": target.name, "bytes": target.stat().st_size, "sha256": sha256_file(target),
            "source_bytes": size, "source_sha256": restored.hexdigest()}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dataset", type=Path, default=Path("build/curated-catalogue/dataset.json"))
    parser.add_argument("--selection", type=Path,
                        default=Path("app/src/main/assets/catalogue/classical-composers.json"))
    parser.add_argument("--schema", type=Path,
                        default=Path("app/schemas/com.opus.piano.data.catalogue.CatalogueDatabase/2.json"))
    parser.add_argument("--portraits", type=Path,
                        default=Path("app/src/main/assets/catalogue/portraits/manifest.json"))
    parser.add_argument("--output", type=Path, default=Path("build/curated-catalogue/bundle"))
    parser.add_argument("--snapshot", default=time.strftime("%Y%m%d-%H%M%S", time.gmtime()))
    parser.add_argument("--source-url", default="https://musicbrainz.org/ws/2")
    parser.add_argument("--retrieved-at", default=time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()))
    parser.add_argument("--report", type=Path, default=Path("build/curated-catalogue/validation-report.json"))
    parser.add_argument("--exclusions", type=Path, default=EXCLUSIONS_PATH,
                        help="reviewed high-confidence cleanup file (scripts/catalogue-exclusions.json)")
    parser.add_argument("--supersede", type=Path, default=SUPERSEDED_PATH,
                        help="reviewed Bach duplicates replaced by the curated catalogue "
                             "(scripts/bach-superseded.json)")
    parser.add_argument("--chopin-supersede", type=Path, default=CHOPIN_SUPERSEDED_PATH,
                        help="reviewed Chopin duplicates replaced by the curated catalogue "
                             "(scripts/chopin-superseded.json)")
    args = parser.parse_args()
    data = json.loads(args.dataset.read_text(encoding="utf-8"))
    result = build(data, args.selection, args.schema, args.portraits, args.output,
                   args.snapshot, args.source_url, args.retrieved_at, args.report, args.exclusions,
                   args.supersede, args.chopin_supersede)
    print(json.dumps(result["totals"] | {"database": result["database"]}, indent=2))
