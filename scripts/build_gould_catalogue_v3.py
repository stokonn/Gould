#!/usr/bin/env python3
"""Initialize the stable Gould CID registry and build the normalized v3 SQLite catalogue."""
from __future__ import annotations

import argparse
import hashlib
import json
import sqlite3
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CATALOGUE_DIR = ROOT / "app/src/main/assets/catalogue/gould-catalogue-v3"
MANIFEST = CATALOGUE_DIR / "identity-manifest.json"
DATABASE = CATALOGUE_DIR / "catalogue.db"
LOCK = CATALOGUE_DIR / "identity-lock.sha256"
COMPOSERS = ROOT / "app/src/main/assets/catalogue/classical-composers.json"
COMPOSER_METADATA = CATALOGUE_DIR / "verified-composer-metadata.json"
CURATED = {
    "bach": ROOT / "app/src/main/assets/bach/bach-catalogue.json",
    "chopin": ROOT / "app/src/main/assets/chopin/chopin-catalogue.json",
}
SUPERSEDED = {"bach": ROOT / "scripts/bach-superseded.json", "chopin": ROOT / "scripts/chopin-superseded.json"}
PORTRAITS = ROOT / "app/src/main/assets/catalogue/portraits/manifest.json"
ARTWORK = ROOT / "app/src/main/assets/catalogue/artwork/manifest.json"


def load_json(path: Path):
    return json.loads(path.read_text(encoding="utf-8"))


def identity_digest(manifest):
    stable={"entities":sorted((e["key"],e["kind"],e["cid"]) for e in manifest["entities"]),
            "aliases":sorted((a["namespace"],a["kind"],a["legacyId"],a["entityKey"]) for a in manifest["aliases"]),
            "relationships":sorted((r["type"],r["fromCid"],r["toCid"],r["position"]) for r in manifest["relationships"])}
    return hashlib.sha256(json.dumps(stable,separators=(",",":"),sort_keys=True).encode()).hexdigest()


def source_entities():
    entities = []
    aliases = []
    relations = []
    groups = []
    composers = load_json(COMPOSERS)
    verified = {r["mbid"]: r for r in load_json(COMPOSER_METADATA)["records"]}
    if len(composers) != 100:
        raise ValueError(f"expected 100 composers, got {len(composers)}")
    composer_ids = {}
    for row in composers:
        key = f"composer:{row['mbid']}"
        composer_ids[row["name"]] = key
        entities.append({"key": key, "kind": "composer", "legacyId": row["mbid"], "name": row["name"],
                         "coreName": row.get("coreName", row["name"]), "period": row.get("period", ""),
                         "verifiedMetadata": verified[row["mbid"]]})
        aliases.append({"namespace": "musicbrainz", "kind": "composer", "legacyId": row["mbid"],
                        "entityKey": key, "status": "verified", "evidence": "checked-in reviewed classical-composers.json MBID"})
    for composer_slug, path in CURATED.items():
        data = load_json(path)
        comp = data["composer"]
        comp_key = f"composer:{comp['id']}"
        if comp_key not in {e["key"] for e in entities}:
            raise ValueError(f"curated composer missing from 100 composer source: {composer_slug}")
        for work in data["works"]:
            key = f"{composer_slug}:work:{work['id']}"
            entities.append({"key": key, "kind": "work", "legacyId": work["id"], "composerKey": comp_key,
                             "title": work["title"], "source": composer_slug, "record": work})
            aliases.append({"namespace": f"curated-{composer_slug}", "kind": "work", "legacyId": work["id"],
                            "entityKey": key, "status": "verified", "evidence": f"exact ID in reviewed {path.relative_to(ROOT)}"})
            relations.append({"type": "composer-work", "from": key, "to": comp_key, "position": 0})
            for movement in work.get("movements", []):
                movement_key = f"{composer_slug}:movement:{movement['id']}"
                entities.append({"key": movement_key, "kind": "movement", "legacyId": movement["id"],
                                 "workKey": key, "position": movement["position"], "record": movement})
                aliases.append({"namespace": f"curated-{composer_slug}", "kind": "movement", "legacyId": movement["id"],
                                "entityKey": movement_key, "status": "verified", "evidence": f"exact ID in reviewed {path.relative_to(ROOT)}"})
                relations.append({"type": "work-movement", "from": key, "to": movement_key, "position": movement["position"]})
        works_by_old_id = {w["id"]: f"{composer_slug}:work:{w['id']}" for w in data["works"]}
        for group in data.get("sets", []):
            group_key=f"{composer_slug}:set:{group['id']}"
            members=[]
            for pos, work in enumerate(data["works"], 1):
                if work.get("set")==group["id"]:
                    members.append({"workKey":works_by_old_id[work["id"]],"position":pos})
            groups.append({"key":group_key,"composerKey":comp_key,"id":group["id"],"title":group["title"],"subtitle":group.get("subtitle",""),"members":members})
        for collection in data["collections"]:
            key = f"{composer_slug}:collection:{collection['id']}"
            entities.append({"key": key, "kind": "collection", "legacyId": collection["id"], "composerKey": comp_key,
                             "title": collection.get("fullTitle", collection["title"]), "source": composer_slug, "record": collection})
            aliases.append({"namespace": f"curated-{composer_slug}", "kind": "collection", "legacyId": collection["id"],
                            "entityKey": key, "status": "verified", "evidence": f"exact ID in reviewed {path.relative_to(ROOT)}"})
            for pos, entry in enumerate(collection.get("entries", []), 1):
                target = works_by_old_id.get(entry.get("workId"))
                if target:
                    relations.append({"type": "collection-work", "from": key, "to": target, "position": pos,
                                     "confidence": entry.get("confidence", "unknown")})
        for row in load_json(SUPERSEDED[composer_slug])["superseded"]:
            key=works_by_old_id.get(row["canonicalId"])
            if not key or row.get("confidence")!="high" or row.get("action")!="SUPERSEDED":
                raise ValueError(f"unverified retired MBID mapping: {row}")
            aliases.append({"namespace":"musicbrainz","kind":"work","legacyId":row["id"],"entityKey":key,
                            "status":"verified","evidence":row["evidence"],"confidence":row["confidence"]})
        # Only explicitly curated artwork IDs are accepted as verified work MBID aliases.
        for work in data["works"]:
            mbid = work.get("artworkWorkId")
            if mbid:
                key = f"{composer_slug}:work:{work['id']}"
                aliases.append({"namespace": "musicbrainz", "kind": "work", "legacyId": mbid,
                                "entityKey": key, "status": "verified", "evidence": "curated artworkWorkId retained by Bach/Chopin source audit"})
    known={(a["namespace"],a["kind"],a["legacyId"]) for a in aliases}
    for mbid in load_json(ARTWORK)["works"]:
        if ("musicbrainz","work",mbid) not in known:
            aliases.append({"namespace":"musicbrainz","kind":"work","legacyId":mbid,"entityKey":None,
                            "status":"unresolved","evidence":"licensed artwork asset retained; source work is outside curated scope and no exact reviewed Gould mapping exists"})
    return entities, aliases, relations, groups


def validate_manifest(manifest):
    entities = manifest["entities"]
    aliases = manifest["aliases"]
    cids = [e["cid"] for e in entities]
    if len(cids) != len(set(cids)):
        raise ValueError("duplicate canonical CIDs")
    by_key = {e["key"]: e for e in entities}
    if len(by_key) != len(entities):
        raise ValueError("duplicate manifest entity keys")
    for e in entities:
        cid = e["cid"]
        parts = cid.split(":")
        if len(parts) != 3 or parts[:2] != ["gould", e["kind"]]:
            raise ValueError(f"invalid or wrong-kind CID: {cid}")
        try:
            parsed = uuid.UUID(parts[2])
        except ValueError as exc:
            raise ValueError(f"invalid UUID: {cid}") from exc
        if str(parsed) != parts[2] or parsed.version != 4:
            raise ValueError(f"CID must use canonical lowercase UUIDv4: {cid}")
        if e["kind"] == "work" and e["composerKey"] not in by_key:
            raise ValueError(f"missing work composer: {e['key']}")
        if e["kind"] == "movement" and e["workKey"] not in by_key:
            raise ValueError(f"missing movement work: {e['key']}")
    alias_keys = [(a["namespace"], a["kind"], a["legacyId"]) for a in aliases]
    if len(alias_keys) != len(set(alias_keys)):
        raise ValueError("alias collision: same namespace/kind/legacyId is mapped more than once")
    for a in aliases:
        target = by_key.get(a["entityKey"]) if a["entityKey"] else None
        if a["status"]=="unresolved":
            if target is not None or not a.get("evidence"): raise ValueError(f"invalid unresolved legacy identity: {a}")
        elif target is None or target["kind"] != a["kind"]:
            raise ValueError(f"alias target missing or wrong-kind: {a}")
    for rel in manifest["relationships"]:
        if rel["from"] not in by_key or rel["to"] not in by_key:
            raise ValueError(f"relationship has missing endpoint: {rel}")
    for group in manifest.get("groups",[]):
        if group["composerKey"] not in by_key or group["kind"]!="set": raise ValueError(f"invalid work set: {group}")
        if any(m["workKey"] not in by_key for m in group["members"]): raise ValueError(f"work set has unknown member: {group}")
    counts = {kind: sum(e["kind"] == kind for e in entities) for kind in ("composer", "work", "movement", "collection")}
    expected = {"composer": 100, "work": 324, "movement": 602, "collection": 6}
    if counts != expected:
        raise ValueError(f"entity counts differ: {counts}, expected {expected}")


def initialize():
    if MANIFEST.exists():
        raise ValueError(f"refusing to regenerate existing identity manifest: {MANIFEST}")
    entities, aliases, relations, groups = source_entities()
    for entity in entities:
        entity["cid"] = f"gould:{entity['kind']}:{uuid.uuid4()}"
    key_to_cid = {e["key"]: e["cid"] for e in entities}
    manifest = {
        "formatVersion": 1,
        "cidFormat": "gould:<composer|work|collection|movement>:<lowercase-uuidv4>",
        "sourceFiles": {"composers": str(COMPOSERS.relative_to(ROOT)), "verifiedComposerMetadata":str(COMPOSER_METADATA.relative_to(ROOT)), **{k: str(v.relative_to(ROOT)) for k, v in CURATED.items()}},
        "entities": entities,
        "aliases": aliases,
        "relationships": [{**r, "fromCid": key_to_cid[r["from"]], "toCid": key_to_cid[r["to"]]} for r in relations],
        "groups": [{"kind":"set",**g,"composerCid":key_to_cid[g["composerKey"]],
                    "members":[{**m,"workCid":key_to_cid[m["workKey"]]} for m in g["members"]]} for g in groups],
    }
    validate_manifest(manifest)
    CATALOGUE_DIR.mkdir(parents=True, exist_ok=True)
    MANIFEST.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    LOCK.write_text(identity_digest(manifest)+"\n",encoding="ascii")
    print(f"initialized {len(entities)} identities at {MANIFEST.relative_to(ROOT)}")


def extend_manifest():
    """Refresh source-derived reviewed aliases and ordered group membership, preserving every CID."""
    manifest=load_json(MANIFEST)
    entities,aliases,relations,groups=source_entities()
    old={e["key"]:e for e in manifest["entities"]}
    if set(old)!={e["key"] for e in entities}: raise ValueError("entity set changed; refusing extension")
    key_to_cid={k:e["cid"] for k,e in old.items()}
    manifest["aliases"]=aliases
    manifest["relationships"]=[{**r,"fromCid":key_to_cid[r["from"]],"toCid":key_to_cid[r["to"]]} for r in relations]
    manifest["sourceFiles"]={"composers":str(COMPOSERS.relative_to(ROOT)),"verifiedComposerMetadata":str(COMPOSER_METADATA.relative_to(ROOT)),**{k:str(v.relative_to(ROOT)) for k,v in CURATED.items()}}
    manifest["groups"]=[{"kind":"set",**g,"composerCid":key_to_cid[g["composerKey"]],
                         "members":[{**m,"workCid":key_to_cid[m["workKey"]]} for m in g["members"]]} for g in groups]
    validate_manifest(manifest)
    MANIFEST.write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    LOCK.write_text(identity_digest(manifest)+"\n",encoding="ascii")
    print(f"updated reviewed aliases and groups; kept {len(old)} CIDs unchanged")


def build():
    if not MANIFEST.exists():
        raise ValueError("identity manifest missing; run --initialize once")
    manifest = load_json(MANIFEST)
    # Detect source identity changes without ever allocating replacement CIDs.
    current_entities, current_aliases, current_relations, current_groups = source_entities()
    registered = {e["key"]: e for e in manifest["entities"]}
    if set(registered) != {e["key"] for e in current_entities}:
        raise ValueError("retained entity set changed; review and explicitly update identity manifest")
    for e in current_entities:
        old = registered[e["key"]]
        if old["kind"] != e["kind"] or old["legacyId"] != e["legacyId"]:
            raise ValueError(f"registered identity changed: {e['key']}")
    if not LOCK.exists() or LOCK.read_text(encoding="ascii").strip()!=identity_digest(manifest):
        raise ValueError("identity manifest differs from its reviewed identity-lock.sha256")
    current_aliases_set={(a["namespace"],a["kind"],a["legacyId"],a["entityKey"]) for a in current_aliases}
    manifest_aliases_set={(a["namespace"],a["kind"],a["legacyId"],a["entityKey"]) for a in manifest["aliases"]}
    if current_aliases_set != manifest_aliases_set:
        raise ValueError("verified legacy aliases changed; review and explicitly extend the identity manifest")
    current_rel={(r["type"],r["from"],r["to"],r["position"],r.get("confidence","")) for r in current_relations}
    manifest_rel={(r["type"],r["from"],r["to"],r["position"],r.get("confidence","")) for r in manifest["relationships"]}
    if current_rel!=manifest_rel: raise ValueError("curated relationship/order changed; review and explicitly extend the identity manifest")
    current_groups=json.dumps(current_groups,sort_keys=True,ensure_ascii=False)
    registered_groups=json.dumps([{k:v for k,v in g.items() if k in {"kind","key","composerKey","id","title","subtitle"} or k=="members"} for g in manifest.get("groups",[])],sort_keys=True,ensure_ascii=False)
    current_groups=json.loads(current_groups)
    registered_groups=json.loads(registered_groups)
    for group in registered_groups:
        group["members"]=[{"workKey":m["workKey"],"position":m["position"]} for m in group["members"]]
    # Current source group records do not carry the validation kind tag.
    registered_groups=[{k:v for k,v in g.items() if k!="kind"} for g in registered_groups]
    if current_groups!=registered_groups: raise ValueError("curated group membership changed; review and explicitly extend the identity manifest")
    validate_manifest(manifest)
    key_to_cid = {e["key"]: e["cid"] for e in manifest["entities"]}
    # Preserve the reviewed CIDs while refreshing editable source payloads into a temporary view.
    source_by_key = {e["key"]: e for e in current_entities}
    entities = [{**source_by_key[e["key"]], "cid": e["cid"]} for e in manifest["entities"]]
    aliases = manifest["aliases"]
    rels = manifest["relationships"]
    tmp = DATABASE.with_suffix(".tmp")
    tmp.unlink(missing_ok=True)
    db = sqlite3.connect(tmp)
    db.execute("PRAGMA foreign_keys=ON")
    db.executescript(SCHEMA)
    db.execute("INSERT INTO catalogue_meta VALUES ('schema_version','3')")
    db.execute("INSERT INTO catalogue_meta VALUES ('content_version','2')")
    by_key = {e["key"]: e for e in entities}
    for e in entities:
        db.execute("INSERT INTO catalogue_entity(cid,kind,status) VALUES(?,?, 'active')", (e["cid"], e["kind"]))
        if e["kind"] == "composer":
            metadata=e.get("verifiedMetadata") or {}
            db.execute("INSERT INTO composer(cid,period,birth,death,birth_precision,death_precision,sort_name,disambiguation) VALUES(?,?,?,?,?,?,?,?)",
                       (e["cid"],e.get("period",""),metadata.get("birth"),metadata.get("death"),metadata.get("birthPrecision"),metadata.get("deathPrecision"),metadata.get("sortName",""),metadata.get("disambiguation")))
            names = [e["name"]]
            if e.get("coreName") and e["coreName"] != e["name"]: names.append(e["coreName"])
            names += [n for n in metadata.get("aliases",[]) if n not in names]
            for n in dict.fromkeys(names): db.execute("INSERT INTO composer_name(cid,language,name,name_type) VALUES(?,?,?,?)", (e["cid"],"und",n,"primary" if n==e["name"] else "alias"))
            sid=f"musicbrainz-artist:{e['legacyId']}"
            db.execute("INSERT INTO source(source_id,title,url,citation) VALUES(?,?,?,?)",(sid,e["name"],f"https://musicbrainz.org/artist/{e['legacyId']}","MusicBrainz artist metadata, 2026-12-05 snapshot; CC0 1.0"))
            db.execute("INSERT INTO entity_source(entity_cid,source_id,field,relationship,position) VALUES(?,?,?,?,0)",(e["cid"],sid,"composer_profile","verified_snapshot"))
        elif e["kind"] == "work":
            r=e["record"]
            db.execute("INSERT INTO work(cid,composer_cid,primary_title,genre,form,composition_text,editorial_status,musical_key,publication_status,published_text,arrangement,doubtful,editorial_note) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
                       (e["cid"],key_to_cid[e["composerKey"]],r["title"],r.get("workType",""),r.get("workType",""),r.get("composed"),r.get("confidence",""),r.get("key",""),r.get("publication",""),r.get("published",""),int(r.get("arrangement",False)),int(r.get("doubtful",False)),r.get("note","")))
            for val,typ in [(r.get("title"),"primary"),(r.get("originalTitle"),"original")]:
                if val: db.execute("INSERT INTO work_title(cid,language,title,title_type) VALUES(?,?,?,?)",(e["cid"],"und",val,typ))
            for number in [r.get("catalog"),r.get("bwv"),r.get("publication"),*(x.get("value") for x in r.get("identifiers",[]))]:
                if number:
                    scheme="BWV" if str(number).startswith("BWV") else ("Opus" if str(number).startswith("Op.") else "curated")
                    db.execute("INSERT OR IGNORE INTO catalogue_number(work_cid,scheme,number) VALUES(?,?,?)",(e["cid"],scheme,number))
            if r.get("instrumentation"):
                db.execute("INSERT INTO work_instrument(work_cid,instrument,role,position) VALUES(?,?,?,0)",(e["cid"],r["instrumentation"],"primary"))
        elif e["kind"] == "movement":
            r=e["record"]
            db.execute("INSERT INTO movement(cid,work_cid,primary_title,position,musical_key) VALUES(?,?,?,?,?)",(e["cid"],key_to_cid[e["workKey"]],r["title"],r["position"],r.get("key","")))
            db.execute("INSERT INTO movement_title(cid,language,title,title_type) VALUES(?,?,?,?)",(e["cid"],"und",r["title"],"primary"))
        elif e["kind"] == "collection":
            r=e["record"]
            db.execute("INSERT INTO collection(cid,composer_cid,title,description,collection_type,short_title,year,manuscript,source_label) VALUES(?,?,?,?,?,?,?,?,?)",
                       (e["cid"],key_to_cid[e["composerKey"]],r.get("fullTitle",r["title"]),r.get("description",""),"curated",r["title"],r.get("year"),r.get("manuscript",""),r.get("sourceLabel","")))
            if r.get("image"):
                im=r["image"]
                db.execute("INSERT INTO collection_image(collection_cid,asset,source_url,license,attribution) VALUES(?,?,?,?,?)",(e["cid"],im.get("asset",""),im.get("sourceUrl",""),im.get("license",""),im.get("attribution","")))
            for position,entry in enumerate(r.get("entries",[]),1):
                target=next((x for x in entities if x["kind"]=="work" and x["legacyId"]==entry.get("workId") and x.get("source")==e.get("source")),None)
                db.execute("INSERT INTO collection_entry(collection_cid,position,number,work_cid,title,composer_name,catalogue_number,confidence) VALUES(?,?,?,?,?,?,?,?)",
                           (e["cid"],position,entry.get("number"),target["cid"] if target else None,entry.get("title",""),entry.get("composer",""),entry.get("catalog",entry.get("bwv","")),entry.get("confidence","unknown")))
    for a in aliases:
        target=by_key.get(a["entityKey"]) if a["entityKey"] else None
        db.execute("INSERT INTO legacy_identity(namespace,entity_kind,legacy_id,entity_cid,resolution_status,evidence) VALUES(?,?,?,?,?,?)",
                   (a["namespace"],a["kind"],a["legacyId"],target["cid"] if target else None,a["status"],a["evidence"]))
        if target and a["namespace"] in ("musicbrainz","openopus"):
            db.execute("INSERT INTO external_identity(provider,entity_kind,external_id,entity_cid,evidence,verification_status) VALUES(?,?,?,?,?,?)",
                       (a["namespace"],a["kind"],a["legacyId"],target["cid"],a["evidence"],a["status"]))
    for rel in rels:
        if rel["type"] == "collection-work":
            db.execute("INSERT INTO collection_member(collection_cid,work_cid,position,confidence) VALUES(?,?,?,?)",(rel["fromCid"],rel["toCid"],rel["position"],rel.get("confidence","unknown")))
    for group in manifest.get("groups",[]):
        db.execute("INSERT INTO work_set(set_id,composer_cid,title,subtitle) VALUES(?,?,?,?)",(group["key"],group["composerCid"],group["title"],group["subtitle"]))
        for member in group["members"]:
            db.execute("INSERT INTO work_set_member(set_id,work_cid,position) VALUES(?,?,?)",(group["key"],member["workCid"],member["position"]))
    # Composer biography/editorial content is taken from the reviewed Bach/Chopin records.
    for slug,path in CURATED.items():
        data=load_json(path); compkey=f"composer:{data['composer']['id']}"; cid=key_to_cid[compkey]
        c=data["composer"]
        # Presentation metadata shared by Android and iOS; derived from the same curated source.
        db.execute("INSERT OR REPLACE INTO catalogue_meta VALUES(?,?)",(f"asset_dir:{cid}",data.get("assetDir",slug)))
        db.execute("INSERT OR REPLACE INTO catalogue_meta VALUES(?,?)",(f"collections_subtitle:{cid}",data.get("collectionsSubtitle","")))
        db.execute("UPDATE composer SET birth=?,death=? WHERE cid=?",(c.get("birth"),c.get("death"),cid))
        db.execute("INSERT INTO editorial_text(entity_cid,field,language,text,editorial_status) VALUES(?,?,?,?,?)",(cid,"biography",c.get("biographyLanguage","en"),c.get("biography",""),"reviewed"))
        for pos,fact in enumerate(c.get("essentials",[])):
            db.execute("INSERT INTO composer_fact(composer_cid,label,value,position) VALUES(?,?,?,?)",(cid,fact["label"],fact["value"],pos))
        source_ids=[]
        for i,source in enumerate(data.get("sources",[])):
            title=source if isinstance(source,str) else source.get("title",source.get("name","Source"))
            url="" if isinstance(source,str) else source.get("url","")
            citation=source if isinstance(source,str) else json.dumps(source,ensure_ascii=False,sort_keys=True)
            sid=f"{slug}:{i}"
            source_ids.append(sid)
            db.execute("INSERT INTO source(source_id,title,url,citation) VALUES(?,?,?,?)",(sid,title,url,citation))
            db.execute("INSERT INTO entity_source(entity_cid,source_id,field,relationship,position) VALUES(?,?,?,?,?)",(cid,sid,"editorial","cited",i))
        for entity in entities:
            if entity.get("source") != slug or entity["kind"] != "work": continue
            r=entity["record"]
            for sid in source_ids:
                db.execute("INSERT INTO entity_source(entity_cid,source_id,field,relationship,position) VALUES(?,?,?,?,?)",(entity["cid"],sid,"curated_work","listed_source",0))
            if r.get("note"):
                db.execute("INSERT INTO editorial_text(entity_cid,field,language,text,editorial_status) VALUES(?,?,?,?,?)",(entity["cid"],"editorial_note","en",r["note"],r.get("confidence","unreviewed")))
    db.commit()
    fk=list(db.execute("PRAGMA foreign_key_check"))
    integ=db.execute("PRAGMA integrity_check").fetchone()[0]
    if fk or integ!="ok": raise ValueError(f"database invalid: fk={fk}, integrity={integ}")
    # Search documents and FTS are derived deterministically from the normalized tables.
    db.execute("CREATE VIRTUAL TABLE catalogue_fts USING fts4(cid,kind,text,tokenize=unicode61)")
    docs=[]
    for cid,kind in db.execute("SELECT cid,kind FROM catalogue_entity ORDER BY cid"):
        texts=[]
        for table,col in (("composer_name","name"),("work_title","title"),("movement_title","title")):
            if table=="composer_name" and kind=="composer": texts += [x[0] for x in db.execute("SELECT name FROM composer_name WHERE cid=?",(cid,))]
            if table=="work_title" and kind=="work": texts += [x[0] for x in db.execute("SELECT title FROM work_title WHERE cid=?",(cid,))]
            if table=="movement_title" and kind=="movement": texts += [x[0] for x in db.execute("SELECT title FROM movement_title WHERE cid=?",(cid,))]
        if kind=="work": texts += [x[0] for x in db.execute("SELECT number FROM catalogue_number WHERE work_cid=?",(cid,))]
        if kind=="collection": texts += [db.execute("SELECT title FROM collection WHERE cid=?",(cid,)).fetchone()[0]]
        if kind=="movement": texts += [db.execute("SELECT primary_title FROM movement WHERE cid=?",(cid,)).fetchone()[0]]
        docs.append((cid,kind," ".join(texts)))
    db.executemany("INSERT INTO catalogue_fts(cid,kind,text) VALUES(?,?,?)",docs)
    db.commit(); db.close()
    tmp.replace(DATABASE)
    digest=hashlib.sha256(DATABASE.read_bytes()).hexdigest()
    report={"formatVersion":1,"schemaVersion":3,"contentVersion":2,"database":"catalogue.db","sha256":digest,
            "counts":{"composers":100,"works":324,"movements":602,"collections":6}}
    (CATALOGUE_DIR/"manifest.json").write_text(json.dumps(report,indent=2)+"\n",encoding="utf-8")
    build_asset_manifests(manifest)
    print(json.dumps(report,indent=2))


def build_asset_manifests(manifest):
    aliases={(a["kind"],a["legacyId"]):next((e["cid"] for e in manifest["entities"] if e["key"]==a["entityKey"]),None)
             for a in manifest["aliases"]}
    portraits=load_json(PORTRAITS); p={}; pa={}
    for old,entry in portraits["composers"].items():
        cid=aliases.get(("composer",old),old)
        p[cid]=entry
        if cid!=old: pa[old]=cid
    artwork=load_json(ARTWORK); w={}; wa={}
    for old,entry in artwork["works"].items():
        cid=aliases.get(("work",old),old) or old
        w[cid]=entry
        if cid!=old: wa[old]=cid
    (CATALOGUE_DIR/"portrait-manifest.json").write_text(json.dumps({"assetVersion":portraits.get("assetVersion",1),"composers":p,"aliases":pa},ensure_ascii=False,sort_keys=True,indent=2)+"\n",encoding="utf-8")
    (CATALOGUE_DIR/"artwork-manifest.json").write_text(json.dumps({"assetVersion":artwork.get("assetVersion",1),"works":w,"aliases":wa},ensure_ascii=False,sort_keys=True,indent=2)+"\n",encoding="utf-8")


SCHEMA = """
CREATE TABLE catalogue_entity(cid TEXT PRIMARY KEY NOT NULL, kind TEXT NOT NULL CHECK(kind IN ('composer','work','collection','movement')), status TEXT NOT NULL DEFAULT 'active', CHECK(substr(cid,1,6)='gould:'), UNIQUE(cid,kind));
CREATE TABLE composer(cid TEXT PRIMARY KEY REFERENCES catalogue_entity(cid), period TEXT NOT NULL DEFAULT '', birth TEXT, death TEXT, birth_precision TEXT, death_precision TEXT, sort_name TEXT NOT NULL DEFAULT '', disambiguation TEXT);
CREATE TABLE composer_name(cid TEXT NOT NULL REFERENCES composer(cid), language TEXT NOT NULL, name TEXT NOT NULL, name_type TEXT NOT NULL, PRIMARY KEY(cid,language,name,name_type));
CREATE TABLE work(cid TEXT PRIMARY KEY REFERENCES catalogue_entity(cid), composer_cid TEXT NOT NULL REFERENCES composer(cid), primary_title TEXT NOT NULL, genre TEXT NOT NULL DEFAULT '', form TEXT NOT NULL DEFAULT '', composition_text TEXT, editorial_status TEXT NOT NULL DEFAULT 'unreviewed', musical_key TEXT NOT NULL DEFAULT '', publication_status TEXT NOT NULL DEFAULT '', published_text TEXT NOT NULL DEFAULT '', arrangement INTEGER NOT NULL DEFAULT 0, doubtful INTEGER NOT NULL DEFAULT 0, editorial_note TEXT NOT NULL DEFAULT '');
CREATE TABLE work_title(cid TEXT NOT NULL REFERENCES work(cid), language TEXT NOT NULL, title TEXT NOT NULL, title_type TEXT NOT NULL, PRIMARY KEY(cid,language,title,title_type));
CREATE TABLE catalogue_number(id INTEGER PRIMARY KEY, work_cid TEXT NOT NULL REFERENCES work(cid), scheme TEXT NOT NULL, number TEXT NOT NULL, qualifier TEXT, UNIQUE(work_cid,scheme,number));
CREATE TABLE work_instrument(work_cid TEXT NOT NULL REFERENCES work(cid), instrument TEXT NOT NULL, role TEXT NOT NULL, position INTEGER NOT NULL, PRIMARY KEY(work_cid,instrument,role));
CREATE TABLE collection(cid TEXT PRIMARY KEY REFERENCES catalogue_entity(cid), composer_cid TEXT REFERENCES composer(cid), title TEXT NOT NULL, description TEXT NOT NULL DEFAULT '', collection_type TEXT NOT NULL, short_title TEXT NOT NULL DEFAULT '', year INTEGER, manuscript TEXT NOT NULL DEFAULT '', source_label TEXT NOT NULL DEFAULT '');
CREATE TABLE collection_member(collection_cid TEXT NOT NULL REFERENCES collection(cid), work_cid TEXT NOT NULL REFERENCES work(cid), position INTEGER NOT NULL, confidence TEXT NOT NULL DEFAULT 'unknown', PRIMARY KEY(collection_cid,work_cid));
CREATE TABLE collection_entry(collection_cid TEXT NOT NULL REFERENCES collection(cid), position INTEGER NOT NULL, number INTEGER, work_cid TEXT REFERENCES work(cid), title TEXT NOT NULL, composer_name TEXT NOT NULL DEFAULT '', catalogue_number TEXT NOT NULL DEFAULT '', confidence TEXT NOT NULL DEFAULT 'unknown', PRIMARY KEY(collection_cid,position));
CREATE TABLE collection_image(collection_cid TEXT PRIMARY KEY REFERENCES collection(cid), asset TEXT NOT NULL, source_url TEXT NOT NULL, license TEXT NOT NULL, attribution TEXT NOT NULL);
CREATE TABLE work_set(set_id TEXT PRIMARY KEY, composer_cid TEXT NOT NULL REFERENCES composer(cid), title TEXT NOT NULL, subtitle TEXT NOT NULL DEFAULT '');
CREATE TABLE work_set_member(set_id TEXT NOT NULL REFERENCES work_set(set_id), work_cid TEXT NOT NULL REFERENCES work(cid), position INTEGER NOT NULL, PRIMARY KEY(set_id,work_cid), UNIQUE(set_id,position));
CREATE TABLE composer_fact(composer_cid TEXT NOT NULL REFERENCES composer(cid),label TEXT NOT NULL,value TEXT NOT NULL,position INTEGER NOT NULL,PRIMARY KEY(composer_cid,position));
CREATE TABLE movement(cid TEXT PRIMARY KEY REFERENCES catalogue_entity(cid), work_cid TEXT NOT NULL REFERENCES work(cid), primary_title TEXT NOT NULL, position INTEGER NOT NULL, musical_key TEXT NOT NULL DEFAULT '', UNIQUE(work_cid,position));
CREATE TABLE movement_title(cid TEXT NOT NULL REFERENCES movement(cid), language TEXT NOT NULL, title TEXT NOT NULL, title_type TEXT NOT NULL, PRIMARY KEY(cid,language,title,title_type));
CREATE TABLE editorial_text(id INTEGER PRIMARY KEY, entity_cid TEXT NOT NULL REFERENCES catalogue_entity(cid), field TEXT NOT NULL, language TEXT NOT NULL, text TEXT NOT NULL, editorial_status TEXT NOT NULL);
CREATE TABLE source(source_id TEXT PRIMARY KEY, title TEXT NOT NULL, url TEXT NOT NULL, citation TEXT NOT NULL DEFAULT '');
CREATE TABLE entity_source(entity_cid TEXT NOT NULL REFERENCES catalogue_entity(cid), source_id TEXT NOT NULL REFERENCES source(source_id), field TEXT NOT NULL, relationship TEXT NOT NULL, position INTEGER NOT NULL, PRIMARY KEY(entity_cid,source_id,field,relationship));
CREATE TABLE rights(rights_id TEXT PRIMARY KEY, license TEXT NOT NULL, license_url TEXT NOT NULL DEFAULT '', attribution TEXT NOT NULL DEFAULT '');
CREATE TABLE editorial_assertion(assertion_id INTEGER PRIMARY KEY, entity_cid TEXT NOT NULL REFERENCES catalogue_entity(cid), field TEXT NOT NULL, value TEXT NOT NULL, source_id TEXT REFERENCES source(source_id), rights_id TEXT REFERENCES rights(rights_id), verification_status TEXT NOT NULL, confidence TEXT NOT NULL DEFAULT 'unknown');
CREATE TABLE external_identity(provider TEXT NOT NULL, entity_kind TEXT NOT NULL, external_id TEXT NOT NULL, entity_cid TEXT NOT NULL REFERENCES catalogue_entity(cid), evidence TEXT NOT NULL, verification_status TEXT NOT NULL, PRIMARY KEY(provider,entity_kind,external_id));
CREATE TABLE legacy_identity(namespace TEXT NOT NULL, entity_kind TEXT NOT NULL, legacy_id TEXT NOT NULL, entity_cid TEXT REFERENCES catalogue_entity(cid), resolution_status TEXT NOT NULL, evidence TEXT NOT NULL, PRIMARY KEY(namespace,entity_kind,legacy_id));
CREATE TABLE catalogue_meta(key TEXT PRIMARY KEY, value TEXT NOT NULL);
CREATE INDEX work_composer_idx ON work(composer_cid);
CREATE INDEX movement_work_idx ON movement(work_cid,position);
CREATE INDEX number_lookup_idx ON catalogue_number(scheme,number);
CREATE INDEX alias_target_idx ON legacy_identity(entity_cid);
"""


def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("--initialize",action="store_true",help="allocate UUIDv4 CIDs once; refuses to overwrite an existing manifest")
    parser.add_argument("--extend-reviewed-mappings",action="store_true",help="add current explicit reviewed mappings without changing CIDs")
    args=parser.parse_args()
    if args.initialize: initialize()
    elif args.extend_reviewed_mappings: extend_manifest()
    else: build()

if __name__ == "__main__":
    main()
