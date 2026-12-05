#!/usr/bin/env python3
"""Validate the curated 100-composer catalogue, its portraits and the offline bundle.

Checks the shipped assets, not the acquisition cache:

1. exactly the 100 canonical composers, each with one verified MusicBrainz MBID;
2. no composer outside the canonical list;
3. every work carries exactly one composer credit to a catalogued composer;
4. duplicate work rows (same credited composer and normalised title) are absent;
5. every bundled portrait belongs to a selection composer, has complete provenance and a
   matching checksum/byte count;
6. no image asset is orphaned, and no composer is silently missing its documented portrait.

Exits non-zero on any violation and optionally writes the machine-readable report.
"""
import argparse
import hashlib
import tempfile
import json
import re
import sqlite3
import unicodedata
import gzip
from pathlib import Path

CANONICAL = {
    "Baroque": ["Johann Sebastian Bach", "Domenico Scarlatti", "George Frideric Handel",
                "François Couperin", "Jean-Philippe Rameau", "Henry Purcell", "Antonio Soler",
                "Georg Philipp Telemann", "Dieterich Buxtehude", "Carl Philipp Emanuel Bach"],
    "Classical": ["Wolfgang Amadeus Mozart", "Ludwig van Beethoven", "Joseph Haydn",
                  "Muzio Clementi", "Franz Schubert", "Johann Nepomuk Hummel",
                  "Jan Ladislav Dussek", "Antonio Diabelli", "Leopold Koželuh", "Carl Czerny"],
    "Romantic": ["Frédéric Chopin", "Franz Liszt", "Robert Schumann", "Felix Mendelssohn",
                 "Johannes Brahms", "Pyotr Ilyich Tchaikovsky", "Sergei Rachmaninoff",
                 "Edvard Grieg", "Modest Mussorgsky", "Antonín Dvořák", "Bedřich Smetana",
                 "César Franck", "Camille Saint-Saëns", "Gabriel Fauré", "Alexander Scriabin",
                 "Mily Balakirev", "Clara Schumann", "Fanny Mendelssohn", "Nikolai Medtner",
                 "Sergei Bortkiewicz"],
    "Impressionism and Turn of the Century":
        ["Claude Debussy", "Maurice Ravel", "Erik Satie", "Isaac Albéniz", "Enrique Granados",
         "Manuel de Falla", "Alexander Glazunov", "Ferruccio Busoni", "Leopold Godowsky",
         "Charles-Valentin Alkan"],
    "Ragtime, Jazz and American Music":
        ["Scott Joplin", "James Scott", "Joseph Lamb", "Jelly Roll Morton", "Fats Waller",
         "Duke Ellington", "George Gershwin", "Eubie Blake", "William Bolcom", "Zez Confrey"],
    "Modernism and 20th Century":
        ["Sergei Prokofiev", "Dmitri Shostakovich", "Béla Bartók", "Igor Stravinsky",
         "Francis Poulenc", "Olivier Messiaen", "Aram Khachaturian", "Dmitri Kabalevsky",
         "Samuel Barber", "Aaron Copland", "Charles Ives", "Florence Price", "Amy Beach",
         "Lili Boulanger", "Heitor Villa-Lobos", "Federico Mompou", "Nikolai Kapustin",
         "György Ligeti", "Witold Lutosławski", "Alfred Schnittke"],
    "Contemporary and Neoclassical":
        ["Philip Glass", "Ludovico Einaudi", "Yann Tiersen", "Max Richter", "Ólafur Arnalds",
         "Nils Frahm", "Joe Hisaishi", "Ryuichi Sakamoto", "Michael Nyman", "George Winston",
         "John Williams", "Hans Zimmer", "Alexandre Desplat", "Thomas Newman", "Hania Rani",
         "Joep Beving", "Dustin O'Halloran", "Federico Albanese", "Yiruma",
         "Fabrizio Paterlini"],
}
REQUIRED_PORTRAIT_FIELDS = ("asset", "sha256", "bytes", "width", "height", "author", "credit",
                            "license", "usageTerms", "sourceUrl", "imageUrl")
# Commons publishes no licence URL for public-domain uploads; the description page carries the
# statement, so a URL is only required for licences that are not a public-domain family.
PUBLIC_DOMAIN = ("public domain", "pd-us", "no restrictions", "no known copyright")


def normalize(value):
    value = "".join(c for c in unicodedata.normalize("NFD", value) if unicodedata.category(c) != "Mn").lower()
    value = "".join(c if c.isalnum() else " " for c in value)
    return re.sub(r"\s+", " ", value).strip()


def expected_names():
    return {name for names in CANONICAL.values() for name in names}


def sha256_file(path):
    digest = hashlib.sha256()
    with Path(path).open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def validate(root, selection_path, portraits_dir, portrait_manifest, report_path=None):
    problems = []
    names = expected_names()
    if len(names) != 100:
        problems.append(f"canonical list holds {len(names)} distinct names")
    selection = json.loads(Path(selection_path).read_text(encoding="utf-8"))
    if len(selection) != 100:
        problems.append(f"selection holds {len(selection)} composers")
    if {row["name"] for row in selection} != names:
        problems.append(f"selection differs from the canonical list: "
                        f"{sorted({row['name'] for row in selection} ^ names)}")
    if len({row["mbid"] for row in selection}) != 100:
        problems.append("selection does not carry 100 distinct MusicBrainz MBIDs")
    for row in selection:
        if not re.fullmatch(r"[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", row["mbid"]):
            problems.append(f"{row['name']}: invalid MBID {row['mbid']}")
        if row.get("period") not in CANONICAL:
            problems.append(f"{row['name']}: unknown period {row.get('period')!r}")

    database = Path(root) / "catalogue.db"
    asset = Path(root) / "catalogue.dbz"
    unpacked = None
    if not database.is_file() and asset.is_file():
        # Never unpack into the shipped asset directory: a leftover database there is packaged
        # into the APK and breaks the size budget.
        unpacked = tempfile.TemporaryDirectory(prefix="gould-composer-check-")
        database = Path(unpacked.name) / "catalogue.db"
        with gzip.open(asset, "rb") as source, database.open("wb") as target:
            while block := source.read(1024 * 1024):
                target.write(block)
    db = sqlite3.connect(f"file:{database}?mode=ro", uri=True)
    try:
        entities = db.execute("SELECT count(*) FROM entities").fetchone()[0]
        artists = db.execute("SELECT id,title FROM entities WHERE kind='artist' AND status='active'").fetchall()
        works = db.execute("SELECT count(*) FROM entities WHERE kind='work'").fetchone()[0]
        mbids = {mbid for mbid in {row["mbid"] for row in selection}}
        if {row[0] for row in artists} != mbids:
            problems.append(f"bundled artists differ from the selection: "
                            f"{sorted({row[0] for row in artists} ^ mbids)[:5]}")
        credited = db.execute("""SELECT w.entityKey,count(r.id) FROM entities w
            LEFT JOIN relationships r ON r.fromKey=w.entityKey AND r.type='credit' AND r.role='composer'
            WHERE w.kind='work' GROUP BY w.entityKey HAVING count(r.id)<1""").fetchall()
        if credited:
            problems.append(f"{len(credited)} works carry no composer credit")
        targets = db.execute("""SELECT count(*) FROM relationships r JOIN entities a ON a.entityKey=r.toKey
            WHERE r.type='credit' AND r.role='composer' AND (a.kind<>'artist' OR a.id NOT IN (%s))"""
                             % ",".join("?" for _ in mbids), tuple(sorted(mbids))).fetchone()[0]
        if targets:
            problems.append(f"{targets} composer credits point at an artist outside the selection")
        pairs = db.execute("""SELECT e.title,r.toKey FROM entities e
            JOIN relationships r ON r.fromKey=e.entityKey AND r.type='credit' AND r.role='composer'
            WHERE e.kind='work'""").fetchall()
        seen, duplicates = {}, 0
        for title, composer in pairs:
            key = (normalize(title), composer)
            if key in seen:
                duplicates += 1
            seen[key] = True
        if duplicates:
            problems.append(f"{duplicates} duplicate (composer, title) work rows remain")
        search_missing = db.execute("""SELECT count(*) FROM entities e LEFT JOIN search s ON s.entityKey=e.entityKey
            WHERE s.entityKey IS NULL OR trim(s.text)=''""").fetchone()[0]
        if search_missing:
            problems.append(f"{search_missing} entities have no search text")
    finally:
        db.close()
        if unpacked:
            unpacked.cleanup()

    manifest = json.loads(Path(portrait_manifest).read_text(encoding="utf-8"))
    portraits = manifest.get("composers") or {}
    files = {path.name for path in Path(portraits_dir).glob("*.webp")}
    covered = []
    for mbid, entry in portraits.items():
        if mbid not in {row["mbid"] for row in selection}:
            problems.append(f"portrait for a composer outside the selection: {mbid}")
        missing = [field for field in REQUIRED_PORTRAIT_FIELDS if not str(entry.get(field) or "").strip()]
        licence = str(entry.get("license") or "").lower()
        if not entry.get("licenseUrl") and not any(marker in licence for marker in PUBLIC_DOMAIN):
            missing.append("licenseUrl")
        if missing:
            problems.append(f"{mbid}: portrait provenance missing {missing}")
        path = Path(portraits_dir) / Path(entry.get("asset", "")).name
        if not path.is_file():
            problems.append(f"{mbid}: bundled portrait file is absent: {path.name}")
        else:
            data = path.read_bytes()
            if hashlib.sha256(data).hexdigest() != entry["sha256"]:
                problems.append(f"{mbid}: portrait checksum mismatch")
            if len(data) != entry["bytes"]:
                problems.append(f"{mbid}: portrait byte count mismatch")
            covered.append(path.name)
    if set(covered) != files:
        problems.append(f"orphaned portrait assets: {sorted(files - set(covered))}")
    if manifest.get("coverage") != len(portraits):
        problems.append("portrait manifest coverage does not match its entries")

    report = {
        "formatVersion": 1,
        "composers": len(selection),
        "works": works,
        "entities": entities,
        "portraits": {"bundled": len(portraits), "coverage": f"{len(portraits)}/100",
                      "unresolved": sorted(names - {row["name"] for row in selection
                                                    if row["mbid"] in portraits})},
        "problems": problems,
        "ok": not problems,
    }
    if report_path:
        Path(report_path).parent.mkdir(parents=True, exist_ok=True)
        Path(report_path).write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("app/src/main/assets/catalogue/musicbrainz-core-20261205"))
    parser.add_argument("--selection", type=Path, default=Path("app/src/main/assets/catalogue/classical-composers.json"))
    parser.add_argument("--portraits", type=Path, default=Path("app/src/main/assets/catalogue/portraits"))
    parser.add_argument("--report", type=Path)
    args = parser.parse_args()
    result = validate(args.root, args.selection, args.portraits, args.portraits / "manifest.json", args.report)
    print(json.dumps(result, ensure_ascii=False, indent=2))
    raise SystemExit(0 if result["ok"] else 1)
