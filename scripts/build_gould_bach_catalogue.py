#!/usr/bin/env python3
"""Build the reviewed Gould Bach keyboard catalogue manifest.

The manifest is the single source for the curated composer page, the work
detail page and the two Anna Magdalena notebook collections. It is authored
data, not a scrape: every work is listed explicitly with its BWV number, key,
attribution confidence and (where the work has independently trackable
sections) its movements.

Sources used for the audit (checked 2026-12-09):
  * BWV catalogue, keyboard works BWV 772-998 (Bach-Werke-Verzeichnis).
  * Wikipedia, "List of keyboard and lute compositions by J. S. Bach".
  * Wikipedia, "Notebook for Anna Magdalena Bach" (contents and attributions).
  * IMSLP / Bach-Cantatas entries for the doubtful and arranged works.

Run:  python3 scripts/build_gould_bach_catalogue.py
Check: python3 scripts/check_gould_bach_catalogue.py
"""
import argparse
import json
import re
from pathlib import Path

OUT = Path("app/src/main/assets/bach/bach-catalogue.json")
ARTWORK = Path("app/src/main/assets/catalogue/artwork/manifest.json")
COMPOSER_ID = "24f1766e-9635-4d58-a4d4-9413f9f98a4c"  # bundled MusicBrainz artist row

# Only artwork that already ships (and is provenance-verified) is referenced. The mapping is
# resolved from the artwork manifest by matching the BWV number in its verified title, so no
# artwork id is ever guessed here.
def artwork_index():
    if not ARTWORK.is_file():
        return {}
    entries = json.loads(ARTWORK.read_text(encoding="utf-8"))["works"]
    index = {}
    for work_id, row in entries.items():
        for number in re.findall(r"BWV\s*(\d{3})", row.get("title", "")):
            index.setdefault(f"BWV {number}", work_id)
    return index


ARTWORK_BY_BWV = artwork_index()

SETS = [
    {"id": "wtc1", "title": "The Well-Tempered Clavier I", "subtitle": "BWV 846–869", "artworkBwv": "BWV 846"},
    {"id": "wtc2", "title": "The Well-Tempered Clavier II", "subtitle": "BWV 870–893"},
    {"id": "english", "title": "English Suites", "subtitle": "BWV 806–811"},
    {"id": "french", "title": "French Suites", "subtitle": "BWV 812–817"},
    {"id": "partitas", "title": "Partitas", "subtitle": "BWV 825–830"},
    {"id": "inventions", "title": "Two-Part Inventions", "subtitle": "BWV 772–786"},
    {"id": "sinfonias", "title": "Three-Part Sinfonias", "subtitle": "BWV 787–801"},
    {"id": "goldberg", "title": "Goldberg Variations", "subtitle": "BWV 988", "artworkBwv": "BWV 988"},
    {"id": "clavier-ubung-ii", "title": "Clavier-Übung II", "subtitle": "Italian Concerto · French Overture"},
    {"id": "chromatic", "title": "Chromatic Fantasia", "subtitle": "BWV 903"},
    {"id": "duets", "title": "Four Duets", "subtitle": "BWV 802–805"},
    {"id": "misc-suites", "title": "Suites and suite movements", "subtitle": "BWV 818–845"},
    {"id": "preludes-fugues", "title": "Preludes, fugues and fantasias", "subtitle": "BWV 894–956"},
    {"id": "transcriptions", "title": "Concerto transcriptions", "subtitle": "BWV 972–987"},
    {"id": "variations", "title": "Variations and capriccios", "subtitle": "BWV 989–994"},
    {"id": "lute", "title": "Lute works", "subtitle": "BWV 995–998"},
]

TITLES = {
    "major": "major", "minor": "minor",
}
KEYS_WTC = [
    ("C", "C major"), ("c", "C minor"), ("C#", "C-sharp major"), ("c#", "C-sharp minor"),
    ("D", "D major"), ("d", "D minor"), ("Eb", "E-flat major"), ("eb", "E-flat minor"),
    ("E", "E major"), ("e", "E minor"), ("F", "F major"), ("f", "F minor"),
    ("F#", "F-sharp major"), ("f#", "F-sharp minor"), ("G", "G major"), ("g", "G minor"),
    ("Ab", "A-flat major"), ("g#", "G-sharp minor"), ("A", "A major"), ("a", "A minor"),
    ("Bb", "B-flat major"), ("bb", "B-flat minor"), ("B", "B major"), ("b", "B minor"),
]

works = []


def movement(work_id, position, title):
    return {"id": f"{work_id}-m{position}", "position": position, "title": title}


def work(bwv, title, key, work_type, set_id, movements=(), original="", confidence="secure",
         arrangement=False, doubtful=False, instrumentation="Keyboard", artwork=None, note=""):
    number = int(re.match(r"BWV\s*(\d+)", bwv).group(1))
    wid = f"bach-bwv-{number}"
    movements = [movement(wid, i + 1, m) for i, m in enumerate(movements)]
    works.append({
        "id": wid,
        "bwv": bwv,
        "bwvNumber": number,
        "title": title,
        "originalTitle": original,
        "key": key,
        "workType": work_type,
        "set": set_id,
        "instrumentation": instrumentation,
        "confidence": confidence,
        "arrangement": arrangement,
        "doubtful": doubtful,
        "note": note,
        "artworkWorkId": artwork or ARTWORK_BY_BWV.get(bwv),
        "movements": movements,
    })


def wtc(book, first, set_id):
    for i, (_, key_name) in enumerate(KEYS_WTC):
        bwv = f"BWV {first + i}"
        work(bwv, f"Prelude and Fugue in {key_name}", key_name, "Prelude and fugue", set_id,
             ["Prelude", "Fugue"],
             original=f"Praeludium und Fuga {key_name.replace('-', ' ').replace(' major', '-Dur').replace(' minor', '-moll')}")


SUITES = {
    "english": [
        ("BWV 806", "A major", ["Prélude", "Allemande", "Courante I", "Courante II", "Sarabande", "Bourrée I", "Bourrée II", "Gigue"]),
        ("BWV 807", "A minor", ["Prélude", "Allemande", "Courante", "Sarabande", "Bourrée I", "Bourrée II", "Gigue"]),
        ("BWV 808", "G minor", ["Prélude", "Allemande", "Courante", "Sarabande", "Gavotte I", "Gavotte II", "Gigue"]),
        ("BWV 809", "F major", ["Prélude", "Allemande", "Courante", "Sarabande", "Menuet I", "Menuet II", "Gigue"]),
        ("BWV 810", "E minor", ["Prélude", "Allemande", "Courante", "Sarabande", "Passepied I", "Passepied II", "Gigue"]),
        ("BWV 811", "D minor", ["Prélude", "Allemande", "Courante", "Sarabande", "Bourrée I", "Bourrée II", "Gigue"]),
    ],
    "french": [
        ("BWV 812", "D minor", ["Allemande", "Courante", "Sarabande", "Menuet I", "Menuet II", "Gigue"]),
        ("BWV 813", "C minor", ["Allemande", "Courante", "Sarabande", "Air", "Menuet I", "Menuet II", "Gigue"]),
        ("BWV 814", "B minor", ["Allemande", "Courante", "Sarabande", "Gavotte", "Polonaise", "Menuet", "Bourrée", "Gigue"]),
        ("BWV 815", "E-flat major", ["Allemande", "Courante", "Sarabande", "Gavotte", "Air", "Menuet", "Gigue"]),
        ("BWV 816", "G major", ["Allemande", "Courante", "Sarabande", "Gavotte", "Bourrée", "Loure", "Gigue"]),
        ("BWV 817", "E major", ["Allemande", "Courante", "Sarabande", "Anglaise", "Polonaise", "Bourrée", "Gigue"]),
    ],
}

PARTITAS = [
    ("BWV 825", "B-flat major", ["Praeludium", "Allemande", "Corrente", "Sarabande", "Menuet I", "Menuet II", "Giga"]),
    ("BWV 826", "C minor", ["Sinfonia", "Allemande", "Corrente", "Sarabande", "Rondeaux", "Capriccio"]),
    ("BWV 827", "A minor", ["Fantasia", "Allemande", "Corrente", "Sarabande", "Burlesca", "Scherzo", "Gigue"]),
    ("BWV 828", "D major", ["Ouverture", "Allemande", "Courante", "Aria", "Sarabande", "Menuet", "Gigue"]),
    ("BWV 829", "G major", ["Praeambulum", "Allemande", "Corrente", "Sarabande", "Tempo di Minuetto", "Passepied", "Gigue"]),
    ("BWV 830", "E minor", ["Toccata", "Allemande", "Courante", "Air", "Sarabande", "Tempo di Gavotta", "Gigue"]),
]

INVENTION_KEYS = ["C major", "C minor", "D major", "D minor", "E-flat major", "E major", "E minor",
                  "F major", "F minor", "G major", "G minor", "A major", "A minor", "B-flat major", "B minor"]

# --- Inventions and Sinfonias -------------------------------------------------
for i, key in enumerate(INVENTION_KEYS):
    work(f"BWV {772 + i}", f"Invention no. {i + 1} in {key}", key, "Invention", "inventions")
for i, key in enumerate(INVENTION_KEYS):
    work(f"BWV {787 + i}", f"Sinfonia no. {i + 1} in {key}", key, "Sinfonia", "sinfonias")

# --- Well-Tempered Clavier ----------------------------------------------------
wtc(1, 846, "wtc1")
wtc(2, 870, "wtc2")

# --- Suites and partitas ------------------------------------------------------
for set_id, rows in SUITES.items():
    label = "English" if set_id == "english" else "French"
    for index, (number, key, movements) in enumerate(rows):
        work(number, f"{label} Suite no. {index + 1} in {key}", key, "Suite", set_id, movements)
for index, (number, key, movements) in enumerate(PARTITAS):
    work(number, f"Partita no. {index + 1} in {key}", key, "Partita", "partitas", movements)

# --- Goldberg, Clavier-Übung II, Duets ---------------------------------------
goldberg_movements = ["Aria"] + [f"Variatio {i}" for i in range(1, 31)]
work("BWV 988", "Goldberg Variations", "G major", "Variations", "goldberg", goldberg_movements,
     original="Aria mit verschiedenen Veraenderungen vors Clavicimbal mit 2 Manualen")
work("BWV 971", "Italian Concerto", "F major", "Concerto", "clavier-ubung-ii",
     ["I. Allegro", "II. Andante", "III. Presto"])
work("BWV 831", "French Overture", "B minor", "Overture", "clavier-ubung-ii",
     ["Ouverture", "Courante", "Gavotte I", "Gavotte II", "Passepied I", "Passepied II",
      "Sarabande", "Bourrée I", "Bourrée II", "Gigue", "Echo"],
     original="Ouverture nach Französischer Art")
work("BWV 903", "Chromatic Fantasia and Fugue", "D minor", "Fantasia and fugue", "chromatic",
     ["Fantasia", "Fugue"])
for i, key in enumerate(["E minor", "F major", "G major", "A minor"]):
    work(f"BWV {802 + i}", f"Duet no. {i + 1} in {key}", key, "Duet", "duets")

# --- Miscellaneous suites and suite movements --------------------------------
work("BWV 818", "Suite in A minor", "A minor", "Suite", "misc-suites",
     ["Allemande", "Courante", "Sarabande", "Gigue"])
work("BWV 819", "Suite in E-flat major", "E-flat major", "Suite", "misc-suites",
     ["Allemande", "Courante", "Sarabande", "Bourrée", "Menuet"])
work("BWV 820", "Overture (Suite) in F major", "F major", "Overture", "misc-suites",
     ["Ouverture", "Entrée", "Bourrée", "Gigue"])
work("BWV 822", "Suite in G minor", "G minor", "Suite", "misc-suites")
work("BWV 832", "Suite in A major", "A major", "Suite", "misc-suites")
work("BWV 833", "Prelude and Partita in F major", "F major", "Prelude and partita", "misc-suites",
     confidence="attributed")
work("BWV 834", "Allemande in C minor", "C minor", "Allemande", "misc-suites",
     confidence="doubtful", doubtful=True)
work("BWV 841", "Minuet in G major", "G major", "Minuet", "misc-suites")
work("BWV 842", "Minuet in G minor", "G minor", "Minuet", "misc-suites")
work("BWV 843", "Minuet in G major", "G major", "Minuet", "misc-suites")
work("BWV 844", "Scherzo in D minor", "D minor", "Scherzo", "misc-suites",
     confidence="doubtful", doubtful=True)
work("BWV 845", "Gigue in F minor", "F minor", "Gigue", "misc-suites",
     confidence="doubtful", doubtful=True)

# --- Preludes, fugues, fantasias, toccatas -----------------------------------
PF = [
    ("BWV 894", "Prelude and Fugue in A minor", "A minor", ["Prelude", "Fugue"]),
    ("BWV 895", "Prelude and Fugue in A minor", "A minor", ["Prelude", "Fugue"]),
    ("BWV 896", "Prelude and Fugue in A major", "A major", ["Prelude", "Fugue"]),
    ("BWV 897", "Prelude and Fugue in A minor", "A minor", ["Prelude", "Fugue"]),
    ("BWV 898", "Prelude and Fugue in B-flat major on B-A-C-H", "B-flat major", ["Prelude", "Fugue"]),
    ("BWV 899", "Prelude and Fughetta in D minor", "D minor", ["Prelude", "Fughetta"]),
    ("BWV 900", "Prelude and Fughetta in E minor", "E minor", ["Prelude", "Fughetta"]),
    ("BWV 901", "Prelude and Fughetta in F major", "F major", ["Prelude", "Fughetta"]),
    ("BWV 902", "Prelude and Fughetta in G major", "G major", ["Prelude", "Fughetta"]),
    ("BWV 904", "Fantasia and Fugue in A minor", "A minor", ["Fantasia", "Fugue"]),
    ("BWV 905", "Fantasia and Fugue in D minor", "D minor", ["Fantasia", "Fugue"]),
    ("BWV 906", "Fantasia and Fugue in C minor", "C minor", ["Fantasia", "Fugue"]),
    ("BWV 907", "Fantasia and Fughetta in B-flat major", "B-flat major", ["Fantasia", "Fughetta"]),
    ("BWV 908", "Fantasia and Fughetta in D major", "D major", ["Fantasia", "Fughetta"]),
    ("BWV 909", "Concerto and Fugue in C minor", "C minor", ["Concerto", "Fugue"]),
    ("BWV 910", "Toccata in F-sharp minor", "F-sharp minor", []),
    ("BWV 911", "Toccata in C minor", "C minor", []),
    ("BWV 912", "Toccata in D major", "D major", []),
    ("BWV 913", "Toccata in D minor", "D minor", []),
    ("BWV 914", "Toccata in E minor", "E minor", []),
    ("BWV 915", "Toccata in G minor", "G minor", []),
    ("BWV 916", "Toccata in G major", "G major", []),
    ("BWV 917", "Fantasia in G minor", "G minor", []),
    ("BWV 919", "Fantasia in C minor", "C minor", []),
    ("BWV 920", "Fantasia in G minor", "G minor", []),
    ("BWV 921", "Prelude in C minor", "C minor", []),
    ("BWV 922", "Prelude (Fantasia) in A minor", "A minor", []),
    ("BWV 923", "Prelude in B minor", "B minor", []),
    ("BWV 924", "Prelude in C major", "C major", []),
    ("BWV 925", "Prelude in D major", "D major", []),
    ("BWV 926", "Prelude in D minor", "D minor", []),
    ("BWV 927", "Prelude in F major", "F major", []),
    ("BWV 930", "Prelude in G minor", "G minor", []),
    ("BWV 931", "Prelude in A minor", "A minor", []),
    ("BWV 932", "Prelude in E minor", "E minor", []),
    ("BWV 933", "Little Prelude in C major", "C major", []),
    ("BWV 934", "Little Prelude in C minor", "C minor", []),
    ("BWV 935", "Little Prelude in D minor", "D minor", []),
    ("BWV 936", "Little Prelude in D major", "D major", []),
    ("BWV 937", "Little Prelude in E major", "E major", []),
    ("BWV 938", "Little Prelude in E minor", "E minor", []),
    ("BWV 939", "Little Prelude in C major", "C major", []),
    ("BWV 940", "Little Prelude in D minor", "D minor", []),
    ("BWV 941", "Little Prelude in E minor", "E minor", []),
    ("BWV 942", "Little Prelude in A minor", "A minor", []),
    ("BWV 943", "Little Prelude in C major", "C major", []),
    ("BWV 944", "Fantasia and Fugue in A minor", "A minor", ["Fantasia", "Fugue"]),
    ("BWV 946", "Fugue in C major", "C major", []),
    ("BWV 947", "Fugue in A minor", "A minor", []),
    ("BWV 948", "Fugue (Fughetta) in D minor", "D minor", []),
    ("BWV 949", "Fugue in A major", "A major", []),
    ("BWV 950", "Fugue in A major on a theme by Albinoni", "A major", []),
    ("BWV 951", "Fugue in B minor on a theme by Albinoni", "B minor", []),
    ("BWV 952", "Fugue in C major", "C major", []),
    ("BWV 953", "Fugue in C major", "C major", []),
    ("BWV 954", "Fugue in B-flat major after Reincken", "B-flat major", []),
    ("BWV 955", "Fugue in B-flat major", "B-flat major", []),
    ("BWV 956", "Fugue in E minor", "E minor", []),
]
DOUBTFUL = {"BWV 897", "BWV 898", "BWV 899", "BWV 905", "BWV 907", "BWV 908", "BWV 909",
            "BWV 919", "BWV 920", "BWV 923", "BWV 956"}
for bwv, title, key, movements in PF:
    doubts = bwv in DOUBTFUL
    work(bwv, title, key, "Prelude" if "Prelude" in title else
         "Fugue" if "Fugue" in title else
         "Fantasia" if "Fantasia" in title else
         "Toccata" if "Toccata" in title else "Concerto",
         "preludes-fugues", movements,
         confidence="doubtful" if doubts else "secure", doubtful=doubts)

# --- Concerto transcriptions --------------------------------------------------
TRANSCRIPTIONS = [
    ("BWV 972", "Concerto in D major", "D major", "after Vivaldi, Op. 3 no. 9 (RV 230)"),
    ("BWV 973", "Concerto in G major", "G major", "after Vivaldi, Op. 7 no. 8 (RV 299)"),
    ("BWV 974", "Concerto in D minor", "D minor", "after Alessandro Marcello's oboe concerto"),
    ("BWV 975", "Concerto in G minor", "G minor", "after Vivaldi, Op. 4 no. 6 (RV 316a)"),
    ("BWV 976", "Concerto in C major", "C major", "after Vivaldi, Op. 3 no. 12 (RV 265)"),
    ("BWV 977", "Concerto in C major", "C major", "source unknown"),
    ("BWV 978", "Concerto in F major", "F major", "after Vivaldi, Op. 3 no. 3 (RV 310)"),
    ("BWV 979", "Concerto in B minor", "B minor", "after Vivaldi (RV 813)"),
    ("BWV 980", "Concerto in G major", "G major", "after Vivaldi's violin concerto RV 381"),
    ("BWV 981", "Concerto in C minor", "C minor", "possibly after Benedetto Marcello"),
    ("BWV 982", "Concerto in B-flat major", "B-flat major", "after Prince Johann Ernst, Op. 1 no. 1"),
    ("BWV 983", "Concerto in G minor", "G minor", "source unknown"),
    ("BWV 984", "Concerto in C major", "C major", "after Prince Johann Ernst"),
    ("BWV 985", "Concerto in G minor", "G minor", "after Telemann's violin concerto"),
    ("BWV 986", "Concerto in G major", "G major", "after a concerto attributed to Telemann"),
    ("BWV 987", "Concerto in D minor", "D minor", "after Prince Johann Ernst, Op. 1 no. 4"),
]
for bwv, title, key, note in TRANSCRIPTIONS:
    work(bwv, title, key, "Concerto transcription", "transcriptions",
         ["I. Allegro", "II. Adagio", "III. Allegro"],
         confidence="secure", arrangement=True, note=note)

# --- Variations and capriccios ----------------------------------------------
work("BWV 989", "Aria variata alla maniera italiana", "A minor", "Aria and variations", "variations",
     ["Aria"] + [f"Variation {i}" for i in range(1, 11)])
work("BWV 990", "Sarabande con Partite", "C major", "Sarabande and variations", "variations",
     confidence="doubtful", doubtful=True, note="Loosely adapted from Lully's Bellérophon (1679)")
work("BWV 991", "Air with variations", "C minor", "Air and variations", "variations",
     confidence="attributed", note="Unfinished fragment from the 1722 Notebook")
work("BWV 992", "Capriccio sopra la lontananza del suo fratello dilettissimo", "B-flat major",
     "Capriccio", "variations",
     ["Arioso", "Andante", "Adagissimo", "Aria di Postiglione", "Fugue all'imitatione di posta"],
     original="Capriccio sopra la lontananza del suo fratello dilettissimo")
work("BWV 993", "Capriccio in E major", "E major", "Capriccio", "variations")
work("BWV 994", "Applicatio in C major", "C major", "Applicatio", "variations")

# --- Lute works ---------------------------------------------------------------
work("BWV 995", "Suite in G minor", "G minor", "Suite", "lute",
     ["Prélude", "Allemande", "Courante", "Sarabande", "Gavotte I", "Gavotte II", "Gigue"],
     instrumentation="Lute", note="After the Cello Suite no. 5, BWV 1011")
work("BWV 996", "Suite in E minor", "E minor", "Suite", "lute",
     ["Praeludio", "Passaggio", "Allemande", "Courante", "Sarabande", "Bourrée", "Gigue"],
     instrumentation="Lute")
work("BWV 997", "Suite in C minor", "C minor", "Suite", "lute",
     ["Prelude", "Fuga", "Sarabande", "Gigue", "Double"], instrumentation="Lute")
work("BWV 998", "Prelude, Fugue and Allegro in E-flat major", "E-flat major",
     "Prelude, fugue and allegro", "lute", ["Prelude", "Fugue", "Allegro"],
     instrumentation="Lute or harpsichord")

# --- Anna Magdalena notebooks -------------------------------------------------
NOTEBOOK_1722 = {
    "id": "amb-1722",
    "title": "Notebook 1722",
    "fullTitle": "Clavier-Büchlein vor Anna Magdalena Bachin, ANNO 1722",
    "year": 1722,
    "description": "The first notebook, begun in 1722. Its surviving 25 sheets hold early versions of five French Suites "
                   "together with a handful of organ and keyboard pieces, most in Johann Sebastian's own hand. "
                   "Roughly two thirds of the original booklet is lost.",
    "manuscript": "D-B Mus. ms. Bach P 224, Staatsbibliothek zu Berlin",
    "image": {
        "asset": "bach/amb-1722.jpg",
        "sourceUrl": "https://commons.wikimedia.org/wiki/File:Anna-magdalena-bach-noteboo.jpg",
        "license": "Public domain",
        "attribution": "Title page of the 1722 notebook, Wikimedia Commons",
    },
    "entries": [
        {"title": "French Suite no. 1 in D minor (early version)", "composer": "Johann Sebastian Bach",
         "bwv": "BWV 812", "confidence": "secure", "workId": "bach-bwv-812"},
        {"title": "French Suite no. 2 in C minor (early version)", "composer": "Johann Sebastian Bach",
         "bwv": "BWV 813", "confidence": "secure", "workId": "bach-bwv-813"},
        {"title": "French Suite no. 3 in B minor (early version)", "composer": "Johann Sebastian Bach",
         "bwv": "BWV 814", "confidence": "secure", "workId": "bach-bwv-814"},
        {"title": "French Suite no. 4 in E-flat major", "composer": "Johann Sebastian Bach",
         "bwv": "BWV 815", "confidence": "secure", "workId": "bach-bwv-815"},
        {"title": "French Suite no. 5 in G major", "composer": "Johann Sebastian Bach",
         "bwv": "BWV 816", "confidence": "secure", "workId": "bach-bwv-816"},
        {"title": "Fantasia pro organo (unfinished)", "composer": "Johann Sebastian Bach",
         "bwv": "BWV 573", "confidence": "secure"},
        {"title": "Air with variations (unfinished)", "composer": "Johann Sebastian Bach",
         "bwv": "BWV 991", "confidence": "attributed", "workId": "bach-bwv-991"},
        {"title": "Chorale setting \"Jesus, meine Zuversicht\"", "composer": "Johann Sebastian Bach",
         "bwv": "BWV 728", "confidence": "secure"},
        {"title": "Minuet in G major", "composer": "Johann Sebastian Bach",
         "bwv": "BWV 841", "confidence": "secure", "workId": "bach-bwv-841"},
    ],
}

NOTEBOOK_1725 = {
    "id": "amb-1725",
    "title": "Notebook 1725",
    "fullTitle": "Notenbüchlein für Anna Magdalena Bach, 1725",
    "year": 1725,
    "description": "The larger second notebook is a family album: Johann Sebastian's own music stands beside pieces by "
                   "his sons, Christian Petzold, François Couperin, Georg Böhm and Stölzel, and several songs whose "
                   "composers remain unknown. The entries are listed here in manuscript order, with the attribution "
                   "given by current research rather than the attributions of the 18th century.",
    "manuscript": "D-B Mus. ms. Bach P 225, Staatsbibliothek zu Berlin",
    "image": {
        "asset": "bach/amb-1725.jpg",
        "sourceUrl": "https://commons.wikimedia.org/wiki/File:Anna_Magdalena_Bach%27s_Notebook_1725.jpg",
        "license": "Public domain",
        "attribution": "Cover of the 1725 notebook, Wikimedia Commons",
    },
    "entries": [
        {"number": 1, "title": "Partita no. 3 in A minor", "composer": "Johann Sebastian Bach",
         "bwv": "BWV 827", "confidence": "secure", "workId": "bach-bwv-827"},
        {"number": 2, "title": "Partita no. 6 in E minor", "composer": "Johann Sebastian Bach",
         "bwv": "BWV 830", "confidence": "secure", "workId": "bach-bwv-830"},
        {"number": 3, "title": "Minuet in F major", "composer": "Unknown", "bwv": "BWV Anh. 113",
         "confidence": "doubtful"},
        {"number": 4, "title": "Minuet in G major", "composer": "Christian Petzold", "bwv": "BWV Anh. 114",
         "confidence": "attributed"},
        {"number": 5, "title": "Minuet in G minor", "composer": "Christian Petzold", "bwv": "BWV Anh. 115",
         "confidence": "attributed"},
        {"number": 6, "title": "Rondeau in B-flat major (\"Les Bergeries\")", "composer": "François Couperin",
         "bwv": "BWV Anh. 183", "confidence": "secure"},
        {"number": 7, "title": "Minuet in G major", "composer": "Unknown", "bwv": "BWV Anh. 116",
         "confidence": "doubtful"},
        {"number": 8, "title": "Polonaise in F major", "composer": "Unknown", "bwv": "BWV Anh. 117a",
         "confidence": "doubtful"},
        {"number": 9, "title": "Minuet in B-flat major", "composer": "Unknown", "bwv": "BWV Anh. 118",
         "confidence": "doubtful"},
        {"number": 10, "title": "Polonaise in G minor", "composer": "Unknown", "bwv": "BWV Anh. 119",
         "confidence": "doubtful"},
        {"number": 11, "title": "Chorale prelude \"Wer nur den lieben Gott lässt walten\"",
         "composer": "Johann Sebastian Bach", "bwv": "BWV 691", "confidence": "secure"},
        {"number": 12, "title": "Chorale \"Gib dich zufrieden und sei stille\" (F major)",
         "composer": "Johann Sebastian Bach", "bwv": "BWV 510", "confidence": "secure"},
        {"number": 13, "title": "Chorale \"Gib dich zufrieden und sei stille\" (G minor)",
         "composer": "Johann Sebastian Bach", "bwv": "BWV 511", "confidence": "secure"},
        {"number": 13, "title": "Chorale \"Gib dich zufrieden und sei stille\" (E minor)",
         "composer": "Johann Sebastian Bach", "bwv": "BWV 512", "confidence": "secure"},
        {"number": 14, "title": "Minuet in A minor", "composer": "Unknown", "bwv": "BWV Anh. 120",
         "confidence": "doubtful"},
        {"number": 15, "title": "Minuet in C minor", "composer": "Unknown", "bwv": "BWV Anh. 121",
         "confidence": "doubtful"},
        {"number": 16, "title": "March in D major", "composer": "Carl Philipp Emanuel Bach",
         "bwv": "BWV Anh. 122", "confidence": "attributed"},
        {"number": 17, "title": "Polonaise in G minor", "composer": "Carl Philipp Emanuel Bach",
         "bwv": "BWV Anh. 123", "confidence": "attributed"},
        {"number": 18, "title": "March in G major", "composer": "Carl Philipp Emanuel Bach",
         "bwv": "BWV Anh. 124", "confidence": "attributed"},
        {"number": 19, "title": "Polonaise in G minor", "composer": "Carl Philipp Emanuel Bach",
         "bwv": "BWV Anh. 125", "confidence": "attributed"},
        {"number": 20, "title": "Aria \"So oft ich meine Tobackspfeife\" (D minor)",
         "composer": "Johann Sebastian Bach", "bwv": "BWV 515", "confidence": "secure"},
        {"number": 20, "title": "Aria \"So oft ich meine Tobackspfeife\" (G minor)",
         "composer": "Johann Sebastian Bach", "bwv": "BWV 515a", "confidence": "secure"},
        {"number": 21, "title": "Menuet fait par Mons. Böhm", "composer": "Georg Böhm",
         "bwv": "", "confidence": "attributed"},
        {"number": 22, "title": "Musette in D major", "composer": "Unknown", "bwv": "BWV Anh. 126",
         "confidence": "doubtful"},
        {"number": 23, "title": "March in E-flat major", "composer": "Unknown", "bwv": "BWV Anh. 127",
         "confidence": "doubtful"},
        {"number": 24, "title": "Polonaise in D minor", "composer": "Unknown", "bwv": "BWV Anh. 128",
         "confidence": "doubtful"},
        {"number": 25, "title": "Aria \"Bist du bei mir\"", "composer": "Gottfried Heinrich Stölzel",
         "bwv": "BWV 508", "confidence": "attributed"},
        {"number": 26, "title": "Aria from the Goldberg Variations", "composer": "Johann Sebastian Bach",
         "bwv": "BWV 988/1", "confidence": "secure", "workId": "bach-bwv-988"},
        {"number": 27, "title": "Solo per il cembalo in E-flat major", "composer": "Carl Philipp Emanuel Bach",
         "bwv": "BWV Anh. 129", "confidence": "attributed"},
        {"number": 28, "title": "Polonaise in G major", "composer": "Johann Adolph Hasse",
         "bwv": "BWV Anh. 130", "confidence": "attributed"},
        {"number": 29, "title": "Prelude in C major (short version)", "composer": "Johann Sebastian Bach",
         "bwv": "BWV 846/1", "confidence": "secure", "workId": "bach-bwv-846"},
        {"number": 30, "title": "French Suite no. 1 in D minor", "composer": "Johann Sebastian Bach",
         "bwv": "BWV 812", "confidence": "secure", "workId": "bach-bwv-812"},
        {"number": 31, "title": "French Suite no. 2 in C minor (incomplete)", "composer": "Johann Sebastian Bach",
         "bwv": "BWV 813", "confidence": "secure", "workId": "bach-bwv-813"},
        {"number": 32, "title": "Movement in F major", "composer": "Johann Christian Bach",
         "bwv": "BWV Anh. 131", "confidence": "attributed"},
        {"number": 33, "title": "Aria \"Warum betrübst du dich\"", "composer": "Johann Sebastian Bach",
         "bwv": "BWV 516", "confidence": "secure"},
        {"number": 34, "title": "Recitative \"Ich habe genug\" and aria \"Schlummert ein, ihr matten Augen\"",
         "composer": "Johann Sebastian Bach", "bwv": "BWV 82/2–3", "confidence": "secure"},
        {"number": 35, "title": "Chorale \"Schaff's mit mir, Gott\"", "composer": "Johann Sebastian Bach",
         "bwv": "BWV 514", "confidence": "secure"},
        {"number": 36, "title": "Minuet in D minor", "composer": "Unknown", "bwv": "BWV Anh. 132",
         "confidence": "doubtful"},
        {"number": 37, "title": "Aria \"Willst du dein Herz mir schenken\" (Aria di Giovannini)",
         "composer": "Unknown", "bwv": "BWV 518", "confidence": "doubtful"},
        {"number": 38, "title": "Aria \"Schlummert ein, ihr matten Augen\" (unfinished)",
         "composer": "Johann Sebastian Bach", "bwv": "BWV 82/3", "confidence": "secure"},
        {"number": 39, "title": "Chorale \"Dir, dir Jehova, will ich singen\" (choir and solo)",
         "composer": "Johann Sebastian Bach", "bwv": "BWV 299", "confidence": "secure"},
        {"number": 40, "title": "Song \"Wie wohl ist mir, o Freund der Seelen\"",
         "composer": "Johann Sebastian Bach", "bwv": "BWV 517", "confidence": "secure"},
        {"number": 41, "title": "Aria \"Gedenke doch, mein Geist, zurücke\"",
         "composer": "Johann Sebastian Bach", "bwv": "BWV 509", "confidence": "secure"},
        {"number": 42, "title": "Chorale \"O Ewigkeit, du Donnerwort\"", "composer": "Johann Sebastian Bach",
         "bwv": "BWV 513", "confidence": "secure"},
    ],
}

COMPOSER = {
    "id": COMPOSER_ID,
    "name": "Johann Sebastian Bach",
    "birth": "1685-03-31",
    "death": "1750-07-28",
    "epoch": "Baroque",
    "biography": "Johann Sebastian Bach was born in Eisenach in 1685 and died in Leipzig in 1750, where he had "
                 "served as Thomaskantor since 1723. His keyboard music runs from the teaching pieces of the "
                 "Klavierbüchlein to the encyclopaedic Well-Tempered Clavier and the Goldberg Variations, and it "
                 "remains the core of the pianist's Baroque repertoire.",
    "biographyLanguage": "en",
    "essentials": [
        {"label": "Born", "value": "31 March 1685, Eisenach"},
        {"label": "Died", "value": "28 July 1750, Leipzig"},
        {"label": "Period", "value": "Baroque"},
        {"label": "Main areas", "value": "Keyboard, sacred vocal music, organ, chamber and orchestral music"},
        {"label": "Posts", "value": "Weimar court organist, Köthen Kapellmeister, Leipzig Thomaskantor"},
    ],
}

MANIFEST = {
    "schemaVersion": 1,
    "reviewedOn": "2026-12-09",
    "scope": "Bach keyboard works BWV 772–998, excluding organ chorales, cantatas and vocal works",
    "composer": COMPOSER,
    "sets": SETS,
    "works": works,
    "collections": [NOTEBOOK_1722, NOTEBOOK_1725],
    "sources": [
        "Bach-Werke-Verzeichnis (BWV), keyboard works BWV 772–998",
        "Wikipedia: List of keyboard and lute compositions by Johann Sebastian Bach",
        "Wikipedia: Notebook for Anna Magdalena Bach",
        "IMSLP and Bach-Cantatas entries for doubtful, spurious and arranged works",
    ],
    "notes": [
        "Arrangements are marked arrangement=true and name their model; they are never presented as original compositions.",
        "Doubtful or disputed attributions carry confidence='doubtful' and doubtful=true; the provenance is not hidden.",
        "Lute works BWV 995–998 are included as a separate group and marked with their instrumentation.",
        "The notebooks are collections, not works: their entries keep their own composers and link to catalogue works only where the same work exists.",
    ],
}


def validate(manifest):
    problems = []
    ws = manifest["works"]
    if len(ws) != 200:
        problems.append(f"expected 200 works, found {len(ws)}")
    ids = [w["id"] for w in ws]
    if len(set(ids)) != len(ids):
        problems.append("duplicate work ids")
    bwvs = [w["bwv"] for w in ws]
    if len(set(bwvs)) != len(bwvs):
        problems.append("duplicate BWV numbers")
    sets = {s["id"] for s in manifest["sets"]}
    for w in ws:
        if w["bwvNumber"] < 772 or w["bwvNumber"] > 998:
            problems.append(f"{w['bwv']} outside the keyboard/lute scope")
        if w["set"] not in sets:
            problems.append(f"{w['bwv']} has unknown set {w['set']}")
        if not w["title"].strip():
            problems.append(f"{w['bwv']} has no title")
        if w["arrangement"] and not w["note"]:
            problems.append(f"{w['bwv']} is an arrangement without its model")
    movement_ids = [m["id"] for w in ws for m in w["movements"]]
    if len(set(movement_ids)) != len(movement_ids):
        problems.append("duplicate movement ids")
    for w in ws:
        positions = [m["position"] for m in w["movements"]]
        if positions != list(range(1, len(positions) + 1)):
            problems.append(f"{w['bwv']} movements are not numbered 1..n")
    if [c["id"] for c in manifest["collections"]] != ["amb-1722", "amb-1725"]:
        problems.append("expected exactly the 1722 and 1725 notebooks")
    work_ids = set(ids)
    for c in manifest["collections"]:
        if not c["entries"]:
            problems.append(f"{c['id']} has no entries")
        for e in c["entries"]:
            if e.get("workId") and e["workId"] not in work_ids:
                problems.append(f"{c['id']} entry links missing work {e['workId']}")
            if not e.get("composer"):
                problems.append(f"{c['id']} entry without attribution")
    if not any(e["composer"] != "Johann Sebastian Bach" for e in manifest["collections"][1]["entries"]):
        problems.append("the 1725 notebook must not attribute every entry to Bach")
    if manifest["composer"]["id"] != COMPOSER_ID:
        problems.append("composer id changed")
    return problems


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", type=Path, default=OUT)
    args = parser.parse_args()
    problems = validate(MANIFEST)
    if problems:
        raise SystemExit("invalid catalogue:\n  " + "\n  ".join(problems))
    for row in MANIFEST["sets"]:
        if row.get("artworkBwv"):
            row["artworkWorkId"] = ARTWORK_BY_BWV.get(row["artworkBwv"])
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(MANIFEST, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    parts = sum(len(w["movements"]) for w in MANIFEST["works"])
    print(f"wrote {args.output}: {len(MANIFEST['works'])} works, {parts} movements, "
          f"{len(MANIFEST['collections'])} collections, "
          f"{sum(len(c['entries']) for c in MANIFEST['collections'])} collection entries")


if __name__ == "__main__":
    main()
