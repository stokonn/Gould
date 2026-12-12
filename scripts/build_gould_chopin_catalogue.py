#!/usr/bin/env python3
"""Build the reviewed Gould Chopin catalogue manifest.

The manifest is authored data, not a scrape. It is the single source for the curated Chopin
composer page, every Work detail page and the documented albums that contain Chopin pieces. It
follows the same schema and the same app pipeline as the Bach catalogue.

Catalogue identifiers follow the standard Chopin literature:
  * Op. numbers for works published with one (including posthumous opus numbers).
  * KK (Krystyna Kobylańska) for works without opus numbers.
  * B. (Maurice J. E. Brown) where a Brown number is established.
  * WN (Chopin National Edition, Wydanie Narodowe) where the edition assigns one.

Publication state is explicit: works published during Chopin's lifetime, posthumously, or without
an opus number are never conflated. Attribution confidence is explicit and doubtful works are
marked, never presented as confirmed.

Sources (checked 2026-12-10):
  * The Fryderyk Chopin Institute catalogue (chopin.nifc.pl).
  * Chopin National Edition (Wydanie Narodowe), work and catalogue numbering.
  * Krystyna Kobylańska, *Chopin: Thematisch-bibliographisches Werkverzeichnis* (KK).
  * Maurice J. E. Brown, *Chopin: An Index of His Works in Chronological Order* (B.).
  * Wikipedia, "List of compositions by Frédéric Chopin by genre" and "by opus number".
  * IMSLP first-edition and manuscript records for the bundled artwork.

Run:  python3 scripts/build_gould_chopin_catalogue.py
Check: python3 scripts/check_gould_chopin_catalogue.py
"""
import argparse
import json
import re
from pathlib import Path

OUT = Path("app/src/main/assets/chopin/chopin-catalogue.json")
ARTWORK = Path("app/src/main/assets/catalogue/artwork/manifest.json")
COMPOSER_ID = "09ff1fe8-d61c-4b98-bb82-18487c74d7b7"  # bundled MusicBrainz artist row
COMPOSER_NAME = "Frédéric Chopin"
LIFETIME = "lifetime"
POSTHUMOUS = "posthumous"
NO_OPUS = "without opus"


def _opus_number(title):
    match = re.search(r"op\.\s*(?:posth\.\s*)?(\d+)", title, re.IGNORECASE)
    return int(match.group(1)) if match else None


def artwork_index():
    """Map an opus number to bundled, provenance-verified composition artwork.

    Only artwork that already ships is referenced. A whole-publication cover is preferred over a
    single movement's cover when both mention the same opus.
    """
    if not ARTWORK.is_file():
        return {}
    entries = json.loads(ARTWORK.read_text(encoding="utf-8"))["works"]
    rows = []
    for work_id, row in entries.items():
        title = row.get("title", "")
        if "chopin" not in json.dumps(row).lower():
            continue
        number = _opus_number(title)
        if number is None:
            continue
        rows.append((bool(re.search(r"\bno\.\s*\d", title, re.IGNORECASE)), work_id))
    index = {}
    for has_movement_number, work_id in sorted(rows):
        title = entries[work_id].get("title", "")
        index.setdefault(_opus_number(title), work_id)
    return index


ARTWORK_BY_OP = artwork_index()

SETS = [
    {"id": "ballades", "title": "Ballades", "subtitle": "Four narrative works, 1835–1843"},
    {"id": "etudes", "title": "Études", "subtitle": "Op. 10, Op. 25 and the three nouvelles études"},
    {"id": "impromptus", "title": "Impromptus", "subtitle": "Op. 29, 36, 51 and the Fantaisie-Impromptu"},
    {"id": "mazurkas", "title": "Mazurkas", "subtitle": "Published sets and posthumous mazurkas"},
    {"id": "nocturnes", "title": "Nocturnes", "subtitle": "Twenty-one nocturnes, 1827–1846"},
    {"id": "polonaises", "title": "Polonaises", "subtitle": "Published polonaises and early works"},
    {"id": "preludes", "title": "Preludes", "subtitle": "Op. 28 and the separate preludes"},
    {"id": "rondos", "title": "Rondos", "subtitle": "Solo and two-piano rondos"},
    {"id": "scherzos", "title": "Scherzos", "subtitle": "Four scherzos, 1831–1843"},
    {"id": "sonatas", "title": "Piano Sonatas", "subtitle": "Three sonatas for solo piano"},
    {"id": "waltzes", "title": "Waltzes", "subtitle": "Published waltzes and posthumous waltzes"},
    {"id": "variations", "title": "Variations", "subtitle": "Independent variation sets"},
    {"id": "fantasies", "title": "Fantasies", "subtitle": "Fantasia and fantasia-like works"},
    {"id": "other-piano", "title": "Other piano works", "subtitle": "Character pieces, dances and fragments"},
    {"id": "concertos", "title": "Piano Concertos", "subtitle": "Works for piano and orchestra"},
    {"id": "concertante", "title": "Concertante works", "subtitle": "Piano with orchestra and orchestra reductions"},
    {"id": "chamber", "title": "Chamber music", "subtitle": "Works with piano and other instruments"},
    {"id": "songs", "title": "Songs", "subtitle": "Polish songs for voice and piano"},
]

works = []
errors = []


def movement(title, key=""):
    return {"title": title, "key": key}


def work(
    wid,
    catalog,
    title,
    set_id,
    movements=(),
    key="",
    work_type="",
    original="",
    confidence="secure",
    publication=LIFETIME,
    composed="",
    published="",
    note="",
    artwork=None,
    arrangement=False,
    doubtful=False,
    instrumentation="Piano",
    identifiers=(),
    catalog_number=None,
):
    if not wid.startswith("chopin-"):
        errors.append(f"{wid}: work id must start with 'chopin-'")
    movement_rows = [
        {"id": f"{wid}-m{i + 1}", "position": i + 1, "title": m["title"], "key": m["key"]}
        for i, m in enumerate(movements)
    ]
    number = catalog_number if catalog_number is not None else _opus_number(catalog)
    works.append({
        "id": wid,
        "catalog": catalog,
        "catalogNumber": number,
        "title": title,
        "originalTitle": original,
        "key": key,
        "workType": work_type,
        "set": set_id,
        "instrumentation": instrumentation,
        "confidence": confidence,
        "publication": publication,
        "composed": composed,
        "published": published,
        "arrangement": arrangement,
        "doubtful": doubtful,
        "note": note,
        "identifiers": [{"value": value} for value in identifiers] or [{"value": catalog}],
        "artworkWorkId": artwork or (ARTWORK_BY_OP.get(number) if publication == LIFETIME else None),
        "movements": movement_rows,
    })


# ---------------------------------------------------------------------------------------------
# Ballades
# ---------------------------------------------------------------------------------------------
BALLADES = [
    ("chopin-ballade-1", "Op. 23", "Ballade no. 1 in G minor", "G minor", "1835–1836"),
    ("chopin-ballade-2", "Op. 38", "Ballade no. 2 in F major", "F major", "1836–1839"),
    ("chopin-ballade-3", "Op. 47", "Ballade no. 3 in A-flat major", "A-flat major", "1841"),
    ("chopin-ballade-4", "Op. 52", "Ballade no. 4 in F minor", "F minor", "1842–1843"),
]
for wid, catalog, title, key, composed in BALLADES:
    work(wid, catalog, title, "ballades", key=key, work_type="Ballade", composed=composed,
         published=composed.split("–")[-1])

# ---------------------------------------------------------------------------------------------
# Études
# ---------------------------------------------------------------------------------------------
OP10_KEYS = ["C major", "A minor", "E major", "C-sharp minor", "G-flat major", "E-flat minor",
             "C major", "F major", "F minor", "A-flat major", "E-flat major", "C minor"]
OP25_KEYS = ["A-flat major", "F minor", "F major", "A minor", "E minor", "G-sharp minor",
             "C-sharp minor", "D-flat major", "G-flat major", "B minor", "A minor", "C minor"]
work("chopin-etudes-op-10", "Op. 10", "Études, Op. 10", "etudes", work_type="Étude",
     composed="1829–1832", published="1833",
     movements=[movement(f"Étude no. {i + 1} in {key}", key) for i, key in enumerate(OP10_KEYS)])
work("chopin-etudes-op-25", "Op. 25", "Études, Op. 25", "etudes", work_type="Étude",
     composed="1832–1836", published="1837",
     movements=[movement(f"Étude no. {i + 1} in {key}", key) for i, key in enumerate(OP25_KEYS)])
work("chopin-nouvelles-etudes", "B. 130", "Trois nouvelles études", "etudes", work_type="Étude",
     composed="1839", published="1839", publication=NO_OPUS,
     identifiers=["B. 130", "KK IIb/3"],
     movements=[movement("Étude no. 1 in F minor", "F minor"),
                movement("Étude no. 2 in A-flat major", "A-flat major"),
                movement("Étude no. 3 in D-flat major", "D-flat major")])

# ---------------------------------------------------------------------------------------------
# Impromptus
# ---------------------------------------------------------------------------------------------
work("chopin-impromptu-1", "Op. 29", "Impromptu no. 1 in A-flat major", "impromptus",
     key="A-flat major", work_type="Impromptu", composed="1837", published="1837")
work("chopin-impromptu-2", "Op. 36", "Impromptu no. 2 in F-sharp major", "impromptus",
     key="F-sharp major", work_type="Impromptu", composed="1839", published="1839")
work("chopin-impromptu-3", "Op. 51", "Impromptu no. 3 in G-flat major", "impromptus",
     key="G-flat major", work_type="Impromptu", composed="1843", published="1843")
work("chopin-fantaisie-impromptu", "Op. posth. 66", "Fantaisie-Impromptu in C-sharp minor",
     "impromptus", key="C-sharp minor", work_type="Impromptu", composed="1834–1835",
     published="1855", publication=POSTHUMOUS, identifiers=["Op. posth. 66", "WN 46"])

# ---------------------------------------------------------------------------------------------
# Mazurkas
# ---------------------------------------------------------------------------------------------
MAZURKA_SETS = [
    ("op-6", "Op. 6", "Four Mazurkas, Op. 6", [("F-sharp minor", "F-sharp minor"),
                                               ("C-sharp minor", "C-sharp minor"),
                                               ("E major", "E major"),
                                               ("E-flat minor", "E-flat minor")], "1830–1832", "1832"),
    ("op-7", "Op. 7", "Five Mazurkas, Op. 7", [("B-flat major", "B-flat major"),
                                               ("A minor", "A minor"), ("F minor", "F minor"),
                                               ("A-flat major", "A-flat major"),
                                               ("C major", "C major")], "1830–1832", "1832"),
    ("op-17", "Op. 17", "Four Mazurkas, Op. 17", [("B-flat major", "B-flat major"),
                                                  ("E minor", "E minor"),
                                                  ("A-flat major", "A-flat major"),
                                                  ("A minor", "A minor")], "1833", "1834"),
    ("op-24", "Op. 24", "Four Mazurkas, Op. 24", [("G minor", "G minor"), ("C major", "C major"),
                                                  ("A-flat major", "A-flat major"),
                                                  ("B-flat minor", "B-flat minor")], "1835", "1835"),
    ("op-30", "Op. 30", "Four Mazurkas, Op. 30", [("C minor", "C minor"), ("B minor", "B minor"),
                                                  ("D-flat major", "D-flat major"),
                                                  ("C-sharp minor", "C-sharp minor")], "1837", "1837"),
    ("op-33", "Op. 33", "Four Mazurkas, Op. 33", [("G-sharp minor", "G-sharp minor"),
                                                  ("D major", "D major"), ("C major", "C major"),
                                                  ("B minor", "B minor")], "1838", "1838"),
    ("op-41", "Op. 41", "Four Mazurkas, Op. 41", [("C-sharp minor", "C-sharp minor"),
                                                  ("E minor", "E minor"), ("B major", "B major"),
                                                  ("A-flat major", "A-flat major")], "1839–1840", "1840"),
    ("op-50", "Op. 50", "Three Mazurkas, Op. 50", [("G major", "G major"),
                                                   ("A-flat major", "A-flat major"),
                                                   ("C-sharp minor", "C-sharp minor")], "1842", "1842"),
    ("op-56", "Op. 56", "Three Mazurkas, Op. 56", [("B major", "B major"), ("C major", "C major"),
                                                   ("C minor", "C minor")], "1844", "1844"),
    ("op-59", "Op. 59", "Three Mazurkas, Op. 59", [("A minor", "A minor"),
                                                   ("A-flat major", "A-flat major"),
                                                   ("F-sharp minor", "F-sharp minor")], "1845–1846", "1846"),
    ("op-63", "Op. 63", "Three Mazurkas, Op. 63", [("B major", "B major"), ("F minor", "F minor"),
                                                   ("C-sharp minor", "C-sharp minor")], "1846–1847", "1847"),
    ("op-67", "Op. posth. 67", "Four Mazurkas, Op. posth. 67",
     [("G major", "G major"), ("G minor", "G minor"), ("C major", "C major"),
      ("A minor", "A minor")], "1833–1849", "1855"),
    ("op-68", "Op. posth. 68", "Four Mazurkas, Op. posth. 68",
     [("C major", "C major"), ("A minor", "A minor"), ("F major", "F major"),
      ("F minor", "F minor")], "1827–1849", "1855"),
]
for slug, catalog, title, keys, composed, published in MAZURKA_SETS:
    posthumous = "posth" in catalog
    work(f"chopin-mazurka-{slug}", catalog, title, "mazurkas", work_type="Mazurka",
         composed=composed, published=published,
         publication=POSTHUMOUS if posthumous else LIFETIME, catalog_number=_opus_number(catalog),
         movements=[movement(f"Mazurka no. {i + 1} in {name}", key)
                    for i, (name, key) in enumerate(keys)])

work("chopin-mazurka-b-16", "B. 16", "Two Mazurkas (1826)", "mazurkas", work_type="Mazurka",
     composed="1826", published="1826", publication=NO_OPUS,
     identifiers=["B. 16", "KK IIa/2–3"],
     movements=[movement("Mazurka in G major", "G major"),
                movement("Mazurka in B-flat major", "B-flat major")])
work("chopin-mazurka-b-134", "B. 134", "Mazurka in A minor, \"Notre Temps\"", "mazurkas",
     key="A minor", work_type="Mazurka", composed="1840", published="1841", publication=NO_OPUS,
     identifiers=["B. 134", "KK IIb/4"], note="Published in the album Six morceaux de salon.")
work("chopin-mazurka-b-140", "B. 140", "Mazurka in A minor, \"À Émile Gaillard\"", "mazurkas",
     key="A minor", work_type="Mazurka", composed="1840", published="1841", publication=NO_OPUS,
     identifiers=["B. 140", "KK IIb/5"],
     note="Published in the album Album de pianistes polonais.")
work("chopin-mazurka-b-82", "B. 82", "Mazurka in C major", "mazurkas", key="C major",
     work_type="Mazurka", composed="1833", published="1870", publication=NO_OPUS,
     identifiers=["B. 82", "KK IVb/3"])
work("chopin-mazurka-b-31", "B. 31", "Mazurka in D major (first version)", "mazurkas",
     key="D major", work_type="Mazurka", composed="1829", published="1875", publication=NO_OPUS,
     identifiers=["B. 31", "KK IVa/7"])
work("chopin-mazurka-b-71", "B. 71", "Mazurka in D major (second version)", "mazurkas",
     key="D major", work_type="Mazurka", composed="1832", published="1880", publication=NO_OPUS,
     identifiers=["B. 71", "KK IVb/2"])
work("chopin-mazurka-b-73", "B. 73", "Mazurka in B-flat major", "mazurkas", key="B-flat major",
     work_type="Mazurka", composed="1832", published="1909", publication=NO_OPUS,
     identifiers=["B. 73", "KK IVb/1", "WN 41"])
work("chopin-mazurka-b-85", "B. 85", "Mazurka in A-flat major", "mazurkas", key="A-flat major",
     work_type="Mazurka", composed="1834", published="1930", publication=NO_OPUS,
     identifiers=["B. 85", "KK IVb/4", "WN 45"])
work("chopin-mazurka-b-4", "B. 4", "Mazurka in D major", "mazurkas", key="D major",
     work_type="Mazurka", composed="c. 1820", published="1910", publication=NO_OPUS,
     confidence="doubtful", doubtful=True,
     identifiers=["B. 4", "KK Anh. Ia/1"],
     note="Attribution is doubtful; it is kept separately so the confirmed catalogue is not inflated.")

# ---------------------------------------------------------------------------------------------
# Nocturnes
# ---------------------------------------------------------------------------------------------
NOCTURNE_SETS = [
    ("op-9", "Op. 9", "Three Nocturnes, Op. 9", ["B-flat minor", "E-flat major", "B major"], "1830–1832", "1832"),
    ("op-15", "Op. 15", "Three Nocturnes, Op. 15", ["F major", "F-sharp major", "G minor"], "1830–1833", "1833"),
    ("op-27", "Op. 27", "Two Nocturnes, Op. 27", ["C-sharp minor", "D-flat major"], "1835–1836", "1836"),
    ("op-32", "Op. 32", "Two Nocturnes, Op. 32", ["B major", "A-flat major"], "1836–1837", "1837"),
    ("op-37", "Op. 37", "Two Nocturnes, Op. 37", ["G minor", "G major"], "1838–1840", "1840"),
    ("op-48", "Op. 48", "Two Nocturnes, Op. 48", ["C minor", "F-sharp minor"], "1840–1841", "1841"),
    ("op-55", "Op. 55", "Two Nocturnes, Op. 55", ["F minor", "E-flat major"], "1843–1844", "1844"),
    ("op-62", "Op. 62", "Two Nocturnes, Op. 62", ["B major", "E major"], "1846", "1846"),
]
for slug, catalog, title, keys, composed, published in NOCTURNE_SETS:
    work(f"chopin-nocturne-{slug}", catalog, title, "nocturnes", work_type="Nocturne",
         composed=composed, published=published,
         movements=[movement(f"Nocturne no. {i + 1} in {key}", key) for i, key in enumerate(keys)])

work("chopin-nocturne-op-72-1", "Op. posth. 72/1", "Nocturne in E minor, Op. posth. 72 no. 1",
     "nocturnes", key="E minor", work_type="Nocturne", composed="1827–1829", published="1855",
     publication=POSTHUMOUS, catalog_number=72, identifiers=["Op. posth. 72/1", "WN 23"])
work("chopin-nocturne-b-49", "B. 49", "Nocturne no. 20 in C-sharp minor", "nocturnes",
     key="C-sharp minor", work_type="Nocturne", composed="1830", published="1875",
     publication=NO_OPUS, identifiers=["B. 49", "KK IVa/16", "WN 37"],
     original="Lento con gran espressione")
work("chopin-nocturne-b-108", "B. 108", "Nocturne no. 21 in C minor", "nocturnes",
     key="C minor", work_type="Nocturne", composed="1837", published="1938",
     publication=NO_OPUS, identifiers=["B. 108", "KK IVb/8", "WN 62"])
work("chopin-nocturne-kk-anh-ia-6", "KK Anh. Ia/6", "Nocturne in C-sharp minor (\"Nocturne oublié\")",
     "nocturnes", key="C-sharp minor", work_type="Nocturne", publication=NO_OPUS,
     confidence="disputed", doubtful=True, identifiers=["KK Anh. Ia/6", "A. 1/6"],
     note="Spurious attribution; shown separately and never counted among the confirmed nocturnes.")

# ---------------------------------------------------------------------------------------------
# Polonaises
# ---------------------------------------------------------------------------------------------
POLONAISE_SETS = [
    ("op-26", "Op. 26", "Two Polonaises, Op. 26", ["C-sharp minor", "E-flat minor"], "1833–1836", "1836"),
    ("op-40", "Op. 40", "Two Polonaises, Op. 40", ["A major", "C minor"], "1838–1840", "1840"),
]
for slug, catalog, title, keys, composed, published in POLONAISE_SETS:
    work(f"chopin-polonaise-{slug}", catalog, title, "polonaises", work_type="Polonaise",
         composed=composed, published=published,
         movements=[movement(f"Polonaise no. {i + 1} in {key}", key) for i, key in enumerate(keys)])

work("chopin-polonaise-op-44", "Op. 44", "Polonaise in F-sharp minor", "polonaises",
     key="F-sharp minor", work_type="Polonaise", composed="1840–1841", published="1841")
work("chopin-polonaise-op-53", "Op. 53", "Polonaise in A-flat major, \"Heroic\"", "polonaises",
     key="A-flat major", work_type="Polonaise", composed="1842–1843", published="1843")
work("chopin-polonaise-fantaisie", "Op. 61", "Polonaise-Fantaisie in A-flat major", "polonaises",
     key="A-flat major", work_type="Polonaise", composed="1846", published="1846")
work("chopin-polonaise-op-71", "Op. posth. 71", "Three Polonaises, Op. posth. 71", "polonaises",
     work_type="Polonaise", composed="1825–1828", published="1855", publication=POSTHUMOUS,
     catalog_number=71,
     movements=[movement("Polonaise no. 1 in D minor", "D minor"),
                movement("Polonaise no. 2 in B-flat major", "B-flat major"),
                movement("Polonaise no. 3 in F minor", "F minor")])
EARLY_POLONAISES = [
    ("chopin-polonaise-b-1", "B. 1", "Polonaise in G minor", "G minor", "1817", "1817", "KK IIa/1", "WN 2"),
    ("chopin-polonaise-kk-iva-3", "KK IVa/3", "Polonaise in G-sharp minor", "G-sharp minor", "1822", "1864", "WN 4", ""),
    ("chopin-polonaise-kk-iva-8", "KK IVa/8", "Polonaise in G-flat major", "G-flat major", "1829", "1870", "WN 35", ""),
    ("chopin-polonaise-kk-iva-5", "KK IVa/5", "Polonaise in B-flat minor, \"Adieu à Guillaume Kolberg\"",
     "B-flat minor", "1826", "1879", "WN 10", ""),
    ("chopin-polonaise-kk-iva-2", "KK IVa/2", "Polonaise in A-flat major", "A-flat major", "1821", "1902", "WN 3", ""),
    ("chopin-polonaise-kk-iva-1", "KK IVa/1", "Polonaise in B-flat major", "B-flat major", "1817", "1910", "WN 1", ""),
]
for wid, catalog, title, key, composed, published, extra, extra2 in EARLY_POLONAISES:
    ids = [catalog, extra] + ([extra2] if extra2 else [])
    work(wid, catalog, title, "polonaises", key=key, work_type="Polonaise", composed=composed,
         published=published, publication=NO_OPUS, identifiers=ids)

# ---------------------------------------------------------------------------------------------
# Preludes
# ---------------------------------------------------------------------------------------------
PRELUDE_KEYS = ["C major", "A minor", "G major", "E minor", "D major", "B minor", "A major",
                "F-sharp minor", "E major", "C-sharp minor", "B major", "G-sharp minor",
                "F-sharp major", "E-flat minor", "D-flat major", "B-flat minor", "A-flat major",
                "F minor", "E-flat major", "C minor", "B-flat major", "G minor", "F major",
                "D minor"]
work("chopin-preludes-op-28", "Op. 28", "24 Preludes, Op. 28", "preludes", work_type="Prelude",
     composed="1836–1839", published="1839",
     movements=[movement(f"Prelude no. {i + 1} in {key}", key) for i, key in enumerate(PRELUDE_KEYS)])
work("chopin-prelude-op-45", "Op. 45", "Prelude in C-sharp minor", "preludes",
     key="C-sharp minor", work_type="Prelude", composed="1841", published="1841")
work("chopin-prelude-b-86", "B. 86", "Prelude no. 26 in A-flat major", "preludes",
     key="A-flat major", work_type="Prelude", composed="1834", published="1918",
     publication=NO_OPUS, identifiers=["B. 86", "KK IVb/7", "WN 44"],
     original="Presto con leggierezza")
work("chopin-prelude-devil", "KK Anh. Ia/7", "Prelude in E-flat minor (\"The Devil's Trill\")",
     "preludes", key="E-flat minor", work_type="Prelude", composed="1838–1839", publication=NO_OPUS,
     confidence="uncertain", doubtful=True, identifiers=["KK Anh. Ia/7"],
     note="An unfinished sketch; the completion is by Jeffrey Kallberg and is labelled as such.")

# ---------------------------------------------------------------------------------------------
# Rondos
# ---------------------------------------------------------------------------------------------
work("chopin-rondo-op-1", "Op. 1", "Rondo in C minor", "rondos", key="C minor",
     work_type="Rondo", composed="1825", published="1825")
work("chopin-rondo-a-la-mazur", "Op. 5", "Rondo à la mazur in F major", "rondos",
     key="F major", work_type="Rondo", composed="1826", published="1826")
work("chopin-rondo-op-16", "Op. 16", "Rondo in E-flat major", "rondos", key="E-flat major",
     work_type="Rondo", composed="1833", published="1833")
work("chopin-rondo-op-73", "Op. posth. 73", "Rondo in C major for two pianos", "rondos",
     key="C major", work_type="Rondo", composed="1828", published="1855", publication=POSTHUMOUS,
     catalog_number=73, instrumentation="Two pianos")

# ---------------------------------------------------------------------------------------------
# Scherzos and Sonatas
# ---------------------------------------------------------------------------------------------
work("chopin-scherzo-1", "Op. 20", "Scherzo no. 1 in B minor", "scherzos", key="B minor",
     work_type="Scherzo", composed="1831–1835", published="1835")
work("chopin-scherzo-2", "Op. 31", "Scherzo no. 2 in B-flat minor", "scherzos", key="B-flat minor",
     work_type="Scherzo", composed="1836–1837", published="1837")
work("chopin-scherzo-3", "Op. 39", "Scherzo no. 3 in C-sharp minor", "scherzos", key="C-sharp minor",
     work_type="Scherzo", composed="1839–1840", published="1840")
work("chopin-scherzo-4", "Op. 54", "Scherzo no. 4 in E major", "scherzos", key="E major",
     work_type="Scherzo", composed="1842–1843", published="1843")

work("chopin-sonata-1", "Op. posth. 4", "Piano Sonata no. 1 in C minor", "sonatas", key="C minor",
     work_type="Sonata", composed="1827–1828", published="1851", publication=POSTHUMOUS,
     catalog_number=4,
     movements=[movement("I. Allegro maestoso", "C minor"), movement("II. Menuetto", "C minor"),
                movement("III. Larghetto", "A-flat major"),
                movement("IV. Finale: Presto", "C minor")])
work("chopin-sonata-2", "Op. 35", "Piano Sonata no. 2 in B-flat minor, \"Funeral March\"", "sonatas",
     key="B-flat minor", work_type="Sonata", composed="1839–1840", published="1840",
     movements=[movement("I. Grave – Doppio movimento", "B-flat minor"),
                movement("II. Scherzo", "E-flat minor"),
                movement("III. Marche funèbre: Lento", "B-flat minor"),
                movement("IV. Finale: Presto", "B-flat minor")])
work("chopin-sonata-3", "Op. 58", "Piano Sonata no. 3 in B minor", "sonatas", key="B minor",
     work_type="Sonata", composed="1844–1845", published="1845",
     movements=[movement("I. Allegro maestoso", "B minor"),
                movement("II. Scherzo: Molto vivace", "E-flat major"),
                movement("III. Largo", "B major"),
                movement("IV. Finale: Presto non tanto", "B minor")])

# ---------------------------------------------------------------------------------------------
# Waltzes
# ---------------------------------------------------------------------------------------------
work("chopin-waltz-op-18", "Op. 18", "Grande valse brillante in E-flat major", "waltzes",
     key="E-flat major", work_type="Waltz", composed="1833", published="1834")
work("chopin-waltz-op-34", "Op. 34", "Trois grandes valses brillantes, Op. 34", "waltzes",
     work_type="Waltz", composed="1831–1838", published="1838",
     movements=[movement("Waltz no. 1 in A-flat major", "A-flat major"),
                movement("Waltz no. 2 in A minor", "A minor"),
                movement("Waltz no. 3 in F major", "F major")])
work("chopin-waltz-op-42", "Op. 42", "Waltz in A-flat major", "waltzes", key="A-flat major",
     work_type="Waltz", composed="1840", published="1840")
work("chopin-waltz-op-64", "Op. 64", "Three Waltzes, Op. 64", "waltzes", work_type="Waltz",
     composed="1846–1847", published="1847",
     movements=[movement("Waltz no. 1 in D-flat major, \"Minute\"", "D-flat major"),
                movement("Waltz no. 2 in C-sharp minor", "C-sharp minor"),
                movement("Waltz no. 3 in A-flat major", "A-flat major")])
work("chopin-waltz-op-69", "Op. posth. 69", "Two Waltzes, Op. posth. 69", "waltzes",
     work_type="Waltz", composed="1829–1835", published="1855", publication=POSTHUMOUS,
     catalog_number=69,
     movements=[movement("Waltz no. 1 in A-flat major, \"L'Adieu\"", "A-flat major"),
                movement("Waltz no. 2 in B minor", "B minor")])
work("chopin-waltz-op-70", "Op. posth. 70", "Three Waltzes, Op. posth. 70", "waltzes",
     work_type="Waltz", composed="1829–1841", published="1855", publication=POSTHUMOUS,
     catalog_number=70,
     movements=[movement("Waltz no. 1 in G-flat major", "G-flat major"),
                movement("Waltz no. 2 in F minor", "F minor"),
                movement("Waltz no. 3 in D-flat major", "D-flat major")])
INDIVIDUAL_WALTZES = [
    ("chopin-waltz-b-56", "B. 56", "Waltz in E minor", "E minor", "1830", "1868", ["B. 56", "KK IVa/15", "WN 29"]),
    ("chopin-waltz-b-44", "B. 44", "Waltz in E major", "E major", "c. 1830", "1871–1872", ["B. 44", "KK IVa/12", "WN 18"]),
    ("chopin-waltz-b-21", "B. 21", "Waltz in A-flat major", "A-flat major", "1827", "1902", ["B. 21", "KK IVa/13", "WN 28"]),
    ("chopin-waltz-b-46", "B. 46", "Waltz in E-flat major", "E-flat major", "1827", "1902", ["B. 46", "KK IVa/14"]),
    ("chopin-waltz-b-133", "B. 133", "Sostenuto in E-flat major (Waltz)", "E-flat major", "1840", "1955", ["B. 133", "KK IVb/10", "WN 53"]),
    ("chopin-waltz-b-150", "B. 150", "Waltz in A minor", "A minor", "1843", "1955", ["B. 150", "KK IVb/11", "WN 63"]),
]
for wid, catalog, title, key, composed, published, ids in INDIVIDUAL_WALTZES:
    work(wid, catalog, title, "waltzes", key=key, work_type="Waltz", composed=composed,
         published=published, publication=NO_OPUS, identifiers=ids,
         note="Sostenuto is usually classed as a waltz; it is labelled both ways." if "Sostenuto" in title else "")

# ---------------------------------------------------------------------------------------------
# Variations and fantasies
# ---------------------------------------------------------------------------------------------
work("chopin-variations-op-12", "Op. 12", "Variations brillantes in B-flat major, Op. 12", "variations",
     key="B-flat major", work_type="Variations", composed="1833", published="1833",
     original="on \"Je vends des scapulaires\" from Hérold's Ludovic")
work("chopin-hexameron", "B. 113", "Variation in E major for Hexameron", "variations",
     key="E major", work_type="Variation", composed="1837", published="1839", publication=NO_OPUS,
     identifiers=["B. 113", "KK IIb/2"],
     note="Variation no. 6 in the collaborative Hexameron on Bellini's march from I Puritani.")
work("chopin-variations-irish", "KK IVa/6", "Variations on an Irish National Air (incomplete)",
     "variations", key="D minor", work_type="Variations", composed="1826", publication=NO_OPUS,
     confidence="uncertain", instrumentation="Two pianos", identifiers=["KK IVa/6"],
     note="Pages for the second pianist are lost; the surviving music is not presented as complete.")
work("chopin-fantaisie-op-49", "Op. 49", "Fantaisie in F minor", "fantasies", key="F minor",
     work_type="Fantasy", composed="1841", published="1841")

# ---------------------------------------------------------------------------------------------
# Other solo piano works
# ---------------------------------------------------------------------------------------------
work("chopin-bolero", "Op. 19", "Boléro in A minor", "other-piano", key="A minor",
     work_type="Boléro", composed="1833", published="1834")
work("chopin-tarantelle", "Op. 43", "Tarantelle in A-flat major", "other-piano",
     key="A-flat major", work_type="Tarantelle", composed="1841", published="1841")
work("chopin-allegro-de-concert", "Op. 46", "Allegro de concert in A major", "other-piano",
     key="A major", work_type="Concert allegro", composed="1832–1841", published="1841")
work("chopin-berceuse", "Op. 57", "Berceuse in D-flat major", "other-piano", key="D-flat major",
     work_type="Berceuse", composed="1844", published="1844")
work("chopin-barcarolle", "Op. 60", "Barcarolle in F-sharp major", "other-piano",
     key="F-sharp major", work_type="Barcarolle", composed="1845–1846", published="1846")
work("chopin-marche-funebre", "Op. posth. 72/2", "Marche funèbre in C minor", "other-piano",
     key="C minor", work_type="Funeral march", composed="1827", published="1855",
     publication=POSTHUMOUS, catalog_number=72, identifiers=["Op. posth. 72/2", "B. 20", "WN 9"])
work("chopin-ecossaises", "Op. posth. 72/3", "Three Écossaises, Op. posth. 72 no. 3", "other-piano",
     work_type="Écossaise", composed="1826", published="1855", publication=POSTHUMOUS,
     catalog_number=72, identifiers=["Op. posth. 72/3", "B. 12", "WN 13"],
     movements=[movement("Écossaise no. 1 in D major", "D major"),
                movement("Écossaise no. 2 in G major", "G major"),
                movement("Écossaise no. 3 in D-flat major", "D-flat major")])
work("chopin-album-leaf", "B. 151", "Album Leaf (Moderato) in E major", "other-piano",
     key="E major", work_type="Album leaf", composed="1843", published="1843", publication=NO_OPUS,
     identifiers=["B. 151", "KK IVb/12", "WN 56"])
work("chopin-cantabile", "B. 84", "Cantabile in B-flat major", "other-piano", key="B-flat major",
     work_type="Character piece", composed="1834", published="1834", publication=NO_OPUS,
     identifiers=["B. 84", "KK IVb/6", "WN 43"])
work("chopin-largo", "B. 109", "Largo in E-flat major", "other-piano", key="E-flat major",
     work_type="Character piece", composed="1837", published="1837", publication=NO_OPUS,
     identifiers=["B. 109", "KK IVb/5"],
     note="An arrangement of the Polish song Boże, coś Polskę.")
work("chopin-fugue-b-144", "B. 144", "Fugue in A minor", "other-piano", key="A minor",
     work_type="Fugue", composed="1841", published="1841", publication=NO_OPUS,
     identifiers=["B. 144", "KK IVc/2"])
work("chopin-canon-b-129b", "B. 129b", "Canon in F minor (unfinished)", "other-piano",
     key="F minor", work_type="Canon", composed="1839", publication=NO_OPUS,
     confidence="uncertain", doubtful=True, identifiers=["B. 129b", "KK IVc/1"],
     note="An unfinished fragment; it is never presented as a completed work.")
work("chopin-galopp", "KK IVb/13", "Galopp in A-flat major, \"Galop Marquis\"", "other-piano",
     key="A-flat major", work_type="Galop", composed="1846", published="1846", publication=NO_OPUS,
     identifiers=["KK IVb/13", "WN 59"])
work("chopin-andantino-b-117", "B. 117", "Andantino in G minor", "other-piano", key="G minor",
     work_type="Character piece", composed="1837", publication=NO_OPUS, arrangement=True,
     identifiers=["B. 117", "WN 52a"],
     note="A piano arrangement of the song Wiosna; marked as an arrangement, not an original piece.")
work("chopin-mazurek-dabrowskiego", "KK Ve/4", "Mazurek Dąbrowskiego: harmonization",
     "other-piano", key="B-flat major", work_type="Harmonization", composed="1835",
     publication=NO_OPUS, confidence="uncertain", identifiers=["KK Ve/4"],
     note="Only the refrain survives; it is presented as a fragment, never as a complete setting.")
work("chopin-allegretto-mazurek", "KK VIIb/7–8", "Allegretto and Mazurka", "other-piano",
     work_type="Folk setting", publication=NO_OPUS, confidence="uncertain",
     identifiers=["KK VIIb/7–8"], note="Folk-tune settings of uncertain status.",
     movements=[movement("Allegretto in A major", "A major"),
                movement("Mazurka in D minor", "D minor")])
work("chopin-prelude-andantino", "KK Anh. Ia/2–3", "Prelude and Andantino animato", "other-piano",
     work_type="Fragment", publication=NO_OPUS, confidence="doubtful", doubtful=True,
     identifiers=["KK Anh. Ia/2–3"],
     note="Doubtful fragments; kept separately so they never inflate the confirmed catalogue.",
     movements=[movement("Prelude in F major", "F major"),
                movement("Andantino animato in D minor", "D minor")])
work("chopin-bourrees", "B. 160b", "Two Bourrées", "other-piano", work_type="Bourrée",
     composed="1846–1848", publication=NO_OPUS, identifiers=["B. 160b", "KK VIIb/1–2"],
     movements=[movement("Bourrée in G major", "G major"),
                movement("Bourrée in A major", "A major")])
work("chopin-contredanse", "B. 17", "Contredanse in G-flat major", "other-piano",
     key="G-flat major", work_type="Contredanse", composed="1827", publication=NO_OPUS,
     confidence="doubtful", doubtful=True, identifiers=["B. 17", "KK Anh. Ia/4", "WN 27"],
     note="Attribution is doubtful; kept separately from the confirmed works.")
work("chopin-casta-diva", "KK VIIa/1", "Casta Diva: transcription of Bellini's aria", "other-piano",
     key="F major", work_type="Transcription", composed="1831", publication=NO_OPUS,
     confidence="uncertain", arrangement=True, identifiers=["KK VIIa/1"],
     note="A transcription of Bellini's aria; it is marked as an arrangement, not an original composition.")
work("chopin-three-fugues", "KK VIIa/2", "Three Fugues after Cherubini", "other-piano",
     work_type="Fugue", publication=NO_OPUS, confidence="uncertain", arrangement=True,
     identifiers=["KK VIIa/2"],
     note="Counterpoint exercises after Cherubini's Cours de contrepoint et de fugue; marked as arrangements.")

# ---------------------------------------------------------------------------------------------
# Piano and orchestra
# ---------------------------------------------------------------------------------------------
work("chopin-concerto-1", "Op. 11", "Piano Concerto no. 1 in E minor", "concertos", key="E minor",
     work_type="Concerto", composed="1830", published="1833", instrumentation="Piano and orchestra",
     movements=[movement("I. Allegro maestoso", "E minor"), movement("II. Romance: Larghetto", "E major"),
                movement("III. Rondo: Vivace", "E major")])
work("chopin-concerto-2", "Op. 21", "Piano Concerto no. 2 in F minor", "concertos", key="F minor",
     work_type="Concerto", composed="1829–1830", published="1836", instrumentation="Piano and orchestra",
     movements=[movement("I. Maestoso", "F minor"), movement("II. Larghetto", "A-flat major"),
                movement("III. Allegretto vivace", "F minor")])
work("chopin-variations-op-2", "Op. 2", "Variations on \"Là ci darem la mano\" in B-flat major",
     "concertante", key="B-flat major", work_type="Variations", composed="1827", published="1830",
     instrumentation="Piano and orchestra", original="on Mozart's Don Giovanni",
     movements=[movement("Introduction"), movement("Theme"), movement("Variation I"),
                movement("Variation II"), movement("Variation III"), movement("Variation IV"),
                movement("Variation V"), movement("Alla polacca")])
work("chopin-fantasy-polish-airs", "Op. 13", "Fantasy on Polish Airs in A major", "concertante",
     key="A major", work_type="Fantasy", composed="1828", published="1834",
     instrumentation="Piano and orchestra")
work("chopin-krakowiak", "Op. 14", "Rondo à la Krakowiak in F major", "concertante", key="F major",
     work_type="Rondo", composed="1828", published="1834", instrumentation="Piano and orchestra")
work("chopin-andante-spianato", "Op. 22", "Andante spianato and Grande polonaise brillante",
     "concertante", key="E-flat major", work_type="Concertante", composed="1830–1834",
     published="1836", instrumentation="Piano and orchestra",
     movements=[movement("Andante spianato", "G major"),
                movement("Grande polonaise brillante", "E-flat major")])

# ---------------------------------------------------------------------------------------------
# Chamber music
# ---------------------------------------------------------------------------------------------
work("chopin-introduction-polonaise", "Op. 3", "Introduction and Polonaise brillante in C major",
     "chamber", key="C major", work_type="Chamber work", composed="1829–1830", published="1831",
     instrumentation="Cello and piano",
     movements=[movement("Introduction", "C major"), movement("Polonaise brillante", "C major")])
work("chopin-piano-trio", "Op. 8", "Piano Trio in G minor", "chamber", key="G minor",
     work_type="Chamber work", composed="1829", published="1830",
     instrumentation="Violin, cello and piano",
     movements=[movement("I. Allegro con fuoco", "G minor"),
                movement("II. Scherzo: Con moto", "G minor"),
                movement("III. Adagio sostenuto", "E-flat major"),
                movement("IV. Finale: Allegretto", "G minor")])
work("chopin-cello-sonata", "Op. 65", "Cello Sonata in G minor", "chamber", key="G minor",
     work_type="Chamber work", composed="1845–1846", published="1847",
     instrumentation="Cello and piano",
     movements=[movement("I. Allegro moderato", "G minor"),
                movement("II. Scherzo: Allegro con brio", "G minor"),
                movement("III. Largo", "B-flat major"),
                movement("IV. Finale: Allegro", "G minor")])
work("chopin-grand-duo", "B. 70", "Grand Duo concertant in E major", "chamber", key="E major",
     work_type="Chamber work", composed="1832", published="1833", publication=NO_OPUS,
     instrumentation="Cello and piano", identifiers=["B. 70", "KK IIb/1"],
     note="Written jointly with Auguste Franchomme on themes from Meyerbeer's Robert le diable.")
work("chopin-flute-variations", "B. 9", "Variations in E major on \"Non più mesta\"", "chamber",
     key="E major", work_type="Chamber work", composed="1824", published="1955",
     publication=NO_OPUS, confidence="probable", instrumentation="Flute and piano",
     identifiers=["B. 9", "KK Anh. Ia/5"],
     note="A youthful work on Rossini's La Cenerentola, published only in 1955.")

# ---------------------------------------------------------------------------------------------
# Songs
# ---------------------------------------------------------------------------------------------
SONGS_OP74 = [
    ("Życzenie", "The Wish"), ("Wiosna", "Spring"), ("Smutna rzeka", "The Sad River"),
    ("Hulanka", "Merrymaking"), ("Gdzie lubi", "What She Likes"),
    ("Precz z moich oczu!", "Out of My Sight!"), ("Poseł", "The Messenger"),
    ("Śliczny chłopiec", "Handsome Lad"),
    ("Z gór, gdzie dźwigali strasznych krzyżów brzemię", "From the Mountains"),
    ("Wojak", "The Warrior"), ("Dwojaki koniec", "The Double-End"),
    ("Moja pieszczotka", "My Darling"), ("Nie ma czego trzeba", "I Want What I Have Not"),
    ("Pierścień", "The Ring"), ("Narzeczony", "The Bridegroom"),
    ("Piosnka litewska", "Lithuanian Song"),
    ("Śpiew z mogiłki", "Leaves are Falling, Hymn from the Tomb"),
]
work("chopin-songs-op-74", "Op. posth. 74", "17 Polish Songs, Op. posth. 74", "songs",
     work_type="Song", composed="1829–1847", published="1857", publication=POSTHUMOUS,
     catalog_number=74, instrumentation="Voice and piano",
     movements=[movement(f"{i + 1}. {pl} ({en})") for i, (pl, en) in enumerate(SONGS_OP74)])
work("chopin-song-jakiez-kwiaty", "B. 39", "Jakież kwiaty, jakie wianki (Mazur)", "songs",
     key="G major", work_type="Song", composed="1829", published="1856", publication=NO_OPUS,
     confidence="uncertain", instrumentation="Voice and piano",
     identifiers=["B. 39", "KK IVa/9", "WN 17a"],
     note="Only the voice part survives; no completion is presented as Chopin's.")
work("chopin-song-czary", "B. 51", "Czary (Enchantment)", "songs", work_type="Song",
     composed="1830", published="1910", publication=NO_OPUS,
     identifiers=["B. 51", "KK IVa/11", "WN 31"], instrumentation="Voice and piano")
work("chopin-song-dumka", "B. 132", "Dumka (Reverie)", "songs", work_type="Song", composed="1840",
     published="1910", publication=NO_OPUS, identifiers=["B. 132", "KK IVb/9"],
     instrumentation="Voice and piano")

# ---------------------------------------------------------------------------------------------
# Composer, collections and manifest
# ---------------------------------------------------------------------------------------------
COMPOSER = {
    "id": COMPOSER_ID,
    "name": COMPOSER_NAME,
    "birth": "1810-03-01",
    "death": "1849-10-17",
    "epoch": "Romantic",
    "biography": "Frédéric Chopin was born in Żelazowa Wola in 1810 and died in Paris in 1849. He left "
                 "Warsaw at twenty and made Paris his home, where the piano became the centre of a "
                 "compact but endlessly refined output: ballades, nocturnes, mazurkas, polonaises, "
                 "études, preludes and waltzes, together with two piano concertos and a small body of "
                 "chamber music. His music joins Polish dance and song to a French salon idiom and a "
                 "highly individual harmonic language, and it remains the core of the Romantic piano "
                 "repertoire.",
    "biographyLanguage": "en",
    "essentials": [
        {"label": "Born", "value": "1 March 1810, Żelazowa Wola"},
        {"label": "Died", "value": "17 October 1849, Paris"},
        {"label": "Period", "value": "Romantic"},
        {"label": "Main areas", "value": "Solo piano, piano with orchestra, chamber music, songs"},
        {"label": "Centres", "value": "Warsaw, Vienna, Paris"},
    ],
}

HEXAMERON = {
    "id": "hexameron",
    "title": "Hexameron",
    "fullTitle": "Hexaméron: Morceau de concert on the march from Bellini's I Puritani (1839)",
    "year": 1839,
    "description": "A collaborative concert piece: six composers each contributed a variation on "
                   "Bellini's march, framed by Liszt. Chopin wrote the sixth variation, a study in "
                   "chromatic runs and bravura that stands on its own in recital.",
    "manuscript": "Published by Maurice Schlesinger, Paris, 1839.",
    "sourceLabel": "Source",
    "entries": [
        {"number": 1, "title": "Introduction and Variation I", "composer": "Franz Liszt",
         "catalog": "Hexameron", "confidence": "secure"},
        {"number": 2, "title": "Variation II", "composer": "Sigismond Thalberg",
         "catalog": "Hexameron", "confidence": "secure"},
        {"number": 3, "title": "Variation III", "composer": "Johann Peter Pixis",
         "catalog": "Hexameron", "confidence": "secure"},
        {"number": 4, "title": "Variation IV", "composer": "Henri Herz",
         "catalog": "Hexameron", "confidence": "secure"},
        {"number": 5, "title": "Variation V", "composer": "Carl Czerny",
         "catalog": "Hexameron", "confidence": "secure"},
        {"number": 6, "title": "Variation VI", "composer": "Frédéric Chopin",
         "catalog": "B. 113", "confidence": "secure", "workId": "chopin-hexameron"},
    ],
}

ALBUM_POLONAIS = {
    "id": "album-polish",
    "title": "Album de pianistes polonais",
    "fullTitle": "Album de pianistes polonais (Paris, 1841)",
    "year": 1841,
    "description": "An album of Polish pianists published in Paris, containing Chopin's Mazurka in "
                   "A minor dedicated to Émile Gaillard alongside works by other Polish composers.",
    "manuscript": "First edition, Paris, 1841.",
    "sourceLabel": "Source",
    "entries": [
        {"number": 1, "title": "Mazurka in A minor, \"À Émile Gaillard\"",
         "composer": "Frédéric Chopin", "catalog": "B. 140", "confidence": "secure",
         "workId": "chopin-mazurka-b-140"},
    ],
}

SIX_MORCEAUX = {
    "id": "six-morceaux",
    "title": "Six morceaux de salon",
    "fullTitle": "Six morceaux de salon (Paris, 1841)",
    "year": 1841,
    "description": "A Parisian salon album of six pieces; Chopin's contribution is the Mazurka in "
                   "A minor known as Notre Temps.",
    "manuscript": "First edition, Paris, 1841.",
    "sourceLabel": "Source",
    "entries": [
        {"number": 1, "title": "Mazurka in A minor, \"Notre Temps\"",
         "composer": "Frédéric Chopin", "catalog": "B. 134", "confidence": "secure",
         "workId": "chopin-mazurka-b-134"},
    ],
}

POSTHUMOUS_EDITIONS = {
    "id": "posthumous-first-editions",
    "title": "Posthumous first editions",
    "fullTitle": "Works first published after Chopin's death (1855 and later)",
    "year": 1855,
    "description": "Works Chopin left unpublished, issued after his death. Their posthumous status is "
                   "recorded on every entry and on the work page; they are never mixed into the "
                   "lifetime publications.",
    "manuscript": "First editions by Julian Fontana and later publishers.",
    "sourceLabel": "Source",
    "entries": [
        {"number": 1, "title": "Fantaisie-Impromptu in C-sharp minor",
         "composer": "Frédéric Chopin", "catalog": "Op. posth. 66", "confidence": "secure",
         "workId": "chopin-fantaisie-impromptu"},
        {"number": 2, "title": "Nocturne in E minor, Op. posth. 72 no. 1",
         "composer": "Frédéric Chopin", "catalog": "Op. posth. 72/1", "confidence": "secure",
         "workId": "chopin-nocturne-op-72-1"},
        {"number": 3, "title": "Marche funèbre in C minor",
         "composer": "Frédéric Chopin", "catalog": "Op. posth. 72/2", "confidence": "secure",
         "workId": "chopin-marche-funebre"},
        {"number": 4, "title": "Three Écossaises, Op. posth. 72 no. 3",
         "composer": "Frédéric Chopin", "catalog": "Op. posth. 72/3", "confidence": "secure",
         "workId": "chopin-ecossaises"},
        {"number": 5, "title": "Mazurka in G major, Op. posth. 67 no. 1",
         "composer": "Frédéric Chopin", "catalog": "Op. posth. 67", "confidence": "secure",
         "workId": "chopin-mazurka-op-67"},
        {"number": 6, "title": "Polonaise in D minor, Op. posth. 71 no. 1",
         "composer": "Frédéric Chopin", "catalog": "Op. posth. 71", "confidence": "secure",
         "workId": "chopin-polonaise-op-71"},
    ],
}

# A collection card may show a verified scan already bundled for one of its works. The image is
# never decorative filler: it is the first-edition page of a work the collection actually lists.
def collection_image(work_id):
    if not ARTWORK.is_file():
        return None
    row = json.loads(ARTWORK.read_text(encoding="utf-8"))["works"].get(work_id)
    if not row:
        return None
    return {
        # The app's asset manager path for bundled artwork is catalogue/<asset>.
        "asset": f"catalogue/{row['asset']}",
        "sourceUrl": row.get("sourceUrl", ""),
        "license": row.get("license", ""),
        "attribution": row.get("author") or row.get("credit", ""),
    }


POSTHUMOUS_EDITIONS["image"] = collection_image("3fdac4f1-9077-3e58-a704-994e6ce3562a")

COLLECTIONS = [HEXAMERON, ALBUM_POLONAIS, SIX_MORCEAUX, POSTHUMOUS_EDITIONS]

MANIFEST = {
    "schemaVersion": 1,
    "reviewedOn": "2026-12-10",
    "assetDir": "chopin",
    "collectionsSubtitle": "Manuscripts, first editions and albums",
    "scope": "Documented works by Frédéric Chopin: solo piano, piano with orchestra, chamber music "
             "and songs, with posthumous and doubtful attributions marked separately",
    "composer": COMPOSER,
    "sets": SETS,
    "works": works,
    "collections": COLLECTIONS,
    "sources": [
        "The Fryderyk Chopin Institute catalogue (chopin.nifc.pl)",
        "Chopin National Edition (Wydanie Narodowe) and its WN numbering",
        "Krystyna Kobylańska, Chopin: Thematisch-bibliographisches Werkverzeichnis (KK)",
        "Maurice J. E. Brown, Chopin: An Index of His Works in Chronological Order (B.)",
        "Wikipedia: List of compositions by Frédéric Chopin by genre and by opus number",
        "IMSLP first-edition and manuscript records for the bundled artwork",
    ],
    "notes": [
        "Publication state is explicit: lifetime, posthumous or without opus number.",
        "Doubtful or disputed attributions carry confidence='doubtful'/'disputed' and doubtful=true.",
        "Arrangements and transcriptions are marked arrangement=true and name their model.",
        "Lost works are not invented as catalogue entries; only documented surviving music is listed.",
        "A published opus set is one Work with its pieces as movements (for example the 24 Preludes).",
    ],
}

CONFIDENCE = {"secure", "probable", "uncertain", "doubtful", "disputed"}


def validate(manifest):
    problems = list(errors)
    rows = manifest["works"]
    ids = [w["id"] for w in rows]
    if len(set(ids)) != len(ids):
        problems.append("duplicate work ids")
    catalogs = [w["catalog"] for w in rows]
    if len(set(catalogs)) != len(catalogs):
        problems.append("duplicate catalogue identifiers")
    sets = {s["id"] for s in manifest["sets"]}
    for w in rows:
        label = w["id"]
        if w["set"] not in sets:
            problems.append(f"{label}: unknown set {w['set']}")
        if not w["title"].strip():
            problems.append(f"{label}: empty title")
        if w["confidence"] not in CONFIDENCE:
            problems.append(f"{label}: invalid confidence {w['confidence']}")
        if w["doubtful"] and w["confidence"] not in {"uncertain", "doubtful", "disputed"}:
            problems.append(f"{label}: doubtful flag without an uncertain or doubtful attribution")
        if w["publication"] not in {LIFETIME, POSTHUMOUS, NO_OPUS}:
            problems.append(f"{label}: invalid publication state")
        if w["arrangement"] and not w["note"].strip():
            problems.append(f"{label}: arrangement without its model")
        if not 0 <= len(w["movements"]) <= 40:
            problems.append(f"{label}: implausible movement count")
        positions = [m["position"] for m in w["movements"]]
        if positions != list(range(1, len(positions) + 1)):
            problems.append(f"{label}: movements are not numbered 1..n")
    movement_ids = [m["id"] for w in rows for m in w["movements"]]
    if len(set(movement_ids)) != len(movement_ids):
        problems.append("duplicate movement ids")
    work_ids = set(ids)
    for collection in manifest["collections"]:
        if not collection["entries"]:
            problems.append(f"{collection['id']}: no entries")
        for entry in collection["entries"]:
            if not entry.get("composer"):
                problems.append(f"{collection['id']}: entry without attribution")
            if entry.get("workId") and entry["workId"] not in work_ids:
                problems.append(f"{collection['id']}: link to unknown work {entry['workId']}")
    if manifest["composer"]["id"] != COMPOSER_ID:
        problems.append("composer id changed")
    required_sets = {"etudes", "mazurkas", "nocturnes", "polonaises", "preludes", "ballades",
                     "scherzos", "impromptus", "sonatas", "rondos", "variations", "fantasies",
                     "other-piano", "concertos", "concertante", "chamber", "songs", "waltzes"}
    missing = required_sets - sets
    if missing:
        problems.append(f"missing categories: {sorted(missing)}")
    if not any(w["doubtful"] for w in rows):
        problems.append("doubtful works must remain separately identifiable")
    if not any(w["publication"] == POSTHUMOUS for w in rows):
        problems.append("posthumous works must be represented")
    if not any(w["instrumentation"] not in {"Piano", "Two pianos", ""} for w in rows):
        problems.append("the catalogue must not silently omit ensemble works")
    if len(rows) < 100:
        problems.append(f"implausibly small catalogue: {len(rows)} works")
    return problems


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", type=Path, default=OUT)
    args = parser.parse_args()
    problems = validate(MANIFEST)
    if problems:
        raise SystemExit("invalid Chopin catalogue:\n  " + "\n  ".join(problems))
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(MANIFEST, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    parts = sum(len(w["movements"]) for w in MANIFEST["works"])
    print(f"wrote {args.output}: {len(MANIFEST['works'])} works, {parts} movements, "
          f"{len(MANIFEST['collections'])} collections, "
          f"{len(MANIFEST['collections']) and sum(len(c['entries']) for c in MANIFEST['collections'])} entries")


if __name__ == "__main__":
    main()
