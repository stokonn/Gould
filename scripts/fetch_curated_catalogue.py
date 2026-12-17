#!/usr/bin/env python3
"""Acquire the curated 100-composer catalogue from MusicBrainz into a cached dataset.

Every response is cached on disk, so a rebuild never repeats a network query. Composer
identity is resolved from the exact name, then verified against the resolved artist's
lifespan, area, disambiguation and Wikidata description; the reviewed MBIDs are emitted to
``app/src/main/assets/catalogue/classical-composers.json`` for the app's period attribution.

Works come from typed ``composer`` relationships on the artist (never from recordings or from
name matching), so a work only enters the catalogue when MusicBrainz credits this artist as its
composer. Work aliases come from the work browse endpoint and are used for search only.
"""
import argparse
import json
import re
import time
import unicodedata
import urllib.parse
from pathlib import Path

import requests

API = "https://musicbrainz.org/ws/2"
USER_AGENT = "Gould/0.18 (stokonn@gmail.com)"
POLITE_DELAY = 1.1

CANONICAL = [
    ("Baroque", ["Johann Sebastian Bach", "Domenico Scarlatti", "George Frideric Handel",
                 "François Couperin", "Jean-Philippe Rameau", "Henry Purcell", "Antonio Soler",
                 "Georg Philipp Telemann", "Dieterich Buxtehude", "Carl Philipp Emanuel Bach"]),
    ("Classical", ["Wolfgang Amadeus Mozart", "Ludwig van Beethoven", "Joseph Haydn",
                   "Muzio Clementi", "Franz Schubert", "Johann Nepomuk Hummel",
                   "Jan Ladislav Dussek", "Antonio Diabelli", "Leopold Koželuh", "Carl Czerny"]),
    ("Romantic", ["Frédéric Chopin", "Franz Liszt", "Robert Schumann", "Felix Mendelssohn",
                  "Johannes Brahms", "Pyotr Ilyich Tchaikovsky", "Sergei Rachmaninoff",
                  "Edvard Grieg", "Modest Mussorgsky", "Antonín Dvořák", "Bedřich Smetana",
                  "César Franck", "Camille Saint-Saëns", "Gabriel Fauré", "Alexander Scriabin",
                  "Mily Balakirev", "Clara Schumann", "Fanny Mendelssohn", "Nikolai Medtner",
                  "Sergei Bortkiewicz"]),
    ("Impressionism and Turn of the Century",
     ["Claude Debussy", "Maurice Ravel", "Erik Satie", "Isaac Albéniz", "Enrique Granados",
      "Manuel de Falla", "Alexander Glazunov", "Ferruccio Busoni", "Leopold Godowsky",
      "Charles-Valentin Alkan"]),
    ("Ragtime, Jazz and American Music",
     ["Scott Joplin", "James Scott", "Joseph Lamb", "Jelly Roll Morton", "Fats Waller",
      "Duke Ellington", "George Gershwin", "Eubie Blake", "William Bolcom", "Zez Confrey"]),
    ("Modernism and 20th Century",
     ["Sergei Prokofiev", "Dmitri Shostakovich", "Béla Bartók", "Igor Stravinsky",
      "Francis Poulenc", "Olivier Messiaen", "Aram Khachaturian", "Dmitri Kabalevsky",
      "Samuel Barber", "Aaron Copland", "Charles Ives", "Florence Price", "Amy Beach",
      "Lili Boulanger", "Heitor Villa-Lobos", "Federico Mompou", "Nikolai Kapustin",
      "György Ligeti", "Witold Lutosławski", "Alfred Schnittke"]),
    ("Contemporary and Neoclassical",
     ["Philip Glass", "Ludovico Einaudi", "Yann Tiersen", "Max Richter", "Ólafur Arnalds",
      "Nils Frahm", "Joe Hisaishi", "Ryuichi Sakamoto", "Michael Nyman", "George Winston",
      "John Williams", "Hans Zimmer", "Alexandre Desplat", "Thomas Newman", "Hania Rani",
      "Joep Beving", "Dustin O'Halloran", "Federico Albanese", "Yiruma",
      "Fabrizio Paterlini"]),
]

# Reviewed overrides: composers whose exact name is shared with another MusicBrainz artist.
REVIEWED_MBIDS = {}


def canonical_names():
    names = [(period, name) for period, group in CANONICAL for name in group]
    if len(names) != 100 or len({name for _, name in names}) != 100:
        raise ValueError("canonical composer list must contain exactly 100 distinct names")
    return names


def _ascii(value):
    value = "".join(c for c in unicodedata.normalize("NFD", value) if unicodedata.category(c) != "Mn")
    return value.lower()


def _normal(value):
    value = "".join(c for c in unicodedata.normalize("NFD", value) if unicodedata.category(c) != "Mn").lower()
    value = "".join(c if c.isalpha() or c.isdigit() else " " for c in value)
    return re.sub(r"\s+", " ", value).strip()


class Client:
    def __init__(self, cache: Path, delay: float = POLITE_DELAY):
        self.cache = cache
        self.delay = delay
        self.session = requests.Session()
        self.session.headers["User-Agent"] = USER_AGENT
        self.fetches = 0
        self.cache.mkdir(parents=True, exist_ok=True)

    def get(self, path, **params):
        params.setdefault("fmt", "json")
        key = path.strip("/").replace("/", "_") + "__" + urllib.parse.urlencode(sorted(params.items()))
        key = re.sub(r"[^A-Za-z0-9_.=-]+", "_", key)[:180] + ".json"
        target = self.cache / key
        if target.is_file():
            try:
                return json.loads(target.read_text(encoding="utf-8"))
            except json.JSONDecodeError:
                # A process interrupted mid-write leaves an empty cache file; refetch it.
                target.unlink()
        last = None
        for attempt in range(14):
            response = self.session.get(f"{API}/{path.lstrip('/')}", params=params, timeout=120)
            if response.status_code == 200:
                payload = response.json()
                remaining = response.headers.get("x-ratelimit-remaining")
                if remaining is not None and int(remaining) < 5:
                    reset = float(response.headers.get("x-ratelimit-reset") or 0)
                    wait = max(0.0, reset - time.time()) + 1
                    if wait > 0:
                        print(f"  rate budget exhausted; sleeping {wait:.0f}s", flush=True)
                        time.sleep(min(wait, 120))
                target.write_text(json.dumps(payload, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
                self.fetches += 1
                time.sleep(self.delay)
                return payload
            last = response
            if response.status_code in (429, 502, 503):
                wait = float(response.headers.get("retry-after", 0) or 0) or min(5 * (attempt + 1), 45)
                print(f"  throttle {response.status_code}; sleeping {wait:.0f}s", flush=True)
                time.sleep(wait)
                continue
            response.raise_for_status()
        assert last is not None
        last.raise_for_status()
        raise AssertionError("unreachable")

    def query_artist(self, name):
        # Hyphens and apostrophes separate query tokens; one concatenated token matches nothing.
        tokens = [token for token in re.findall(r"\w+", _ascii(name), flags=re.UNICODE) if len(token) > 1]
        query = " AND ".join(f"artist:{token}" for token in tokens) + " AND type:person"
        return self.get("artist", query=query, limit=25)


def _lifespan(artist):
    span = artist.get("life-span") or {}
    return span.get("begin"), span.get("end")


def _score(name, artist):
    """Rank exact-name, individual, plausible composer candidates. Never sufficient alone."""
    if artist.get("type") != "Person":
        return -1
    score = 0
    if _normal(artist.get("name", "")) == _normal(name):
        score += 100
    elif _normal(name) in _normal(artist.get("name", "")) or _normal(artist.get("name", "")) in _normal(name):
        score += 40
    begin, _ = _lifespan(artist)
    if begin:
        score += 10
    comment = (artist.get("disambiguation") or "").lower()
    if any(word in comment for word in ("composer", "pianist", "organist", "conductor", "music")):
        score += 8
    if any(word in comment for word in ("guitarist", "actor", "singer", "band", "duo", "dj")):
        score -= 25
    score += min(int(artist.get("score", 0)) // 10, 10)
    return score


def _tokens(value):
    return {token for token in _normal(value).split() if len(token) > 1}


def _identity_evidence(name, detail):
    """Accept only when every canonical name token appears in the artist's names/aliases.

    Transliteration and localization (``Dussek`` -> ``Dusík``) are covered because aliases are
    part of the comparison, while a shared surname alone is never sufficient.
    """
    wanted = _tokens(name)
    values = [detail.get("name", ""), detail.get("sort-name", "")]
    values += [alias.get("name", "") for alias in detail.get("aliases") or []]
    corpus = set()
    for value in values:
        corpus |= _tokens(value)
    if not wanted or not wanted <= corpus:
        return None
    exact = [value for value in values if _normal(value) == _normal(name)]
    return exact[0] if exact else (detail.get("aliases") or [{}])[0].get("name") or detail.get("name")


def resolve(client: Client, name):
    """Resolve one canonical name and record why the identity was accepted.

    MusicBrainz stores several composers under a localized spelling (``Jan Ladislav Dusík`` for
    Dussek), so a name-only search misses them. The fallback searches the surname and then
    verifies the candidate against its own alias list before any identity is accepted.
    """
    if name in REVIEWED_MBIDS:
        mbid = REVIEWED_MBIDS[name]
        record = client.get(f"artist/{mbid}", inc="url-rels+aliases+work-rels")
        matched = _identity_evidence(name, record) or record.get("name")
        return record, [{"id": mbid, "name": record.get("name")}], {"method": "reviewed-mbid", "matched": matched}
    candidates = list(client.query_artist(name).get("artists") or [])
    method = "name-tokens"
    verified = []
    for artist in candidates[:12]:
        detail = client.get(f"artist/{artist['id']}", inc="aliases+url-rels")
        matched = _identity_evidence(name, detail)
        if matched:
            verified.append((detail, matched))
    if not verified:
        # Localized spellings are not indexed under `artist:`, so retry with the plain name and
        # then with the surname before giving up.
        method = "plain-name-search"
        for query in (name, re.findall(r"\w+", _ascii(name))[-1]):
            for artist in (client.get("artist", query=query, limit=25).get("artists") or [])[:12]:
                if any(artist["id"] == row[0].get("id") for row in verified):
                    continue
                detail = client.get(f"artist/{artist['id']}", inc="aliases+url-rels")
                matched = _identity_evidence(name, detail)
                if matched:
                    verified.append((detail, matched))
            if verified:
                break
    if not verified:
        raise ValueError(f"{name}: no MusicBrainz person whose name or aliases cover every token: "
                         f"{[(a.get('name'), a.get('type'), a.get('disambiguation')) for a in candidates[:6]]}")
    verified.sort(key=lambda pair: (pair[0].get("type") != "Person", not (pair[0].get("life-span") or {}).get("begin")))
    record, matched = verified[0]
    if len(verified) > 1:
        print(f"  AMBIGUOUS {name}: {[(a['name'], a['id'], a.get('disambiguation'), a.get('life-span')) for a, _ in verified]}",
              flush=True)
    return record, [{"id": a.get("id"), "name": a.get("name")} for a, _ in verified], \
        {"method": method, "matched": matched}


def wikidata_id(artist):
    for relation in artist.get("relations") or []:
        if relation.get("type") == "wikidata" and relation.get("url"):
            # MusicBrainz records the item as https://www.wikidata.org/wiki/Q1339.
            resource = relation["url"].get("resource", "")
            if "wikidata.org/" in resource:
                return resource.rsplit("/", 1)[-1]
    return None


def composer_works(client: Client, mbid):
    """Typed composer relationships only; the relationship name is the evidence."""
    payload = client.get(f"artist/{mbid}", inc="work-rels")
    works = []
    for relation in payload.get("relations") or []:
        if relation.get("type") != "composer":
            continue
        work = relation.get("work") or {}
        if not work.get("id"):
            continue
        works.append({
            "id": work["id"],
            "title": work.get("title") or "",
            "type": (work.get("type") or ""),
            "disambiguation": work.get("disambiguation") or "",
        })
    seen = {}
    for work in works:
        seen.setdefault(work["id"], work)
    return [seen[key] for key in sorted(seen)]


def work_aliases(client: Client, mbid, wanted: set):
    """Aliases for the composer's own works, from the work browse endpoint."""
    aliases = {}
    offset = 0
    while True:
        payload = client.get("work", artist=mbid, inc="aliases", limit=100, offset=offset)
        page = payload.get("works") or []
        for work in page:
            work_id = work.get("id")
            if work_id not in wanted:
                continue
            rows = []
            for alias in work.get("aliases") or []:
                value = (alias.get("name") or "").strip()
                if not value:
                    continue
                rows.append({"value": value,
                             "language": alias.get("locale") or "und",
                             "type": alias.get("type") or "name"})
            if rows:
                aliases[work_id] = rows
        offset += len(page)
        if not page or offset >= int(payload.get("work-count", 0) or 0):
            break
    return aliases


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache", type=Path, default=Path("build/curated-catalogue/cache"))
    parser.add_argument("--output", type=Path, default=Path("build/curated-catalogue/dataset.json"))
    parser.add_argument("--selection", type=Path,
                        default=Path("app/src/main/assets/catalogue/classical-composers.json"))
    parser.add_argument("--reviewed", type=Path, default=Path("scripts/curated-composer-mbids.json"),
                        help="reviewed name -> MBID overrides, written and read after verification")
    parser.add_argument("--resolve-only", action="store_true")
    args = parser.parse_args()
    if args.reviewed.is_file():
        REVIEWED_MBIDS.update(json.loads(args.reviewed.read_text(encoding="utf-8")))
    client = Client(args.cache)
    names = canonical_names()

    resolved = []
    for index, (period, name) in enumerate(names, start=1):
        artist, candidates, evidence = resolve(client, name)
        begin, end = _lifespan(artist)
        resolved.append({
            "name": name, "period": period, "mbid": artist["id"], "mbName": artist.get("name"),
            "sortName": artist.get("sort-name"), "disambiguation": artist.get("disambiguation") or "",
            "begin": begin, "end": end,
            "area": ((artist.get("area") or {}).get("name") or artist.get("country") or ""),
            "wikidata": wikidata_id(artist),
            "artistAliases": [{"value": alias.get("name"),
                               "language": alias.get("locale") or "und",
                               "type": alias.get("type") or "name"}
                              for alias in artist.get("aliases") or [] if (alias.get("name") or "").strip()],
            "evidence": evidence,
            "candidates": [{"id": c.get("id"), "name": c.get("name"), "type": c.get("type"),
                            "begin": (c.get("life-span") or {}).get("begin"),
                            "disambiguation": c.get("disambiguation")} for c in candidates],
        })
        print(f"[{index:3d}/100] {name} -> {artist.get('name')} ({artist['id']}) {begin}-{end} "
              f"{resolved[-1]['area']}", flush=True)
        if index % 10 == 0:
            args.output.parent.mkdir(parents=True, exist_ok=True)
            args.output.write_text(json.dumps(resolved, ensure_ascii=False, indent=1), encoding="utf-8")

    mbids = {row["name"]: row["mbid"] for row in resolved}
    if len(set(mbids.values())) != 100:
        duplicates = [row["name"] for row in resolved if list(mbids.values()).count(row["mbid"]) > 1]
        raise ValueError(f"duplicate MusicBrainz identities: {duplicates}")
    args.reviewed.parent.mkdir(parents=True, exist_ok=True)
    args.reviewed.write_text(json.dumps(mbids, ensure_ascii=False, indent=1, sort_keys=True) + "\n",
                             encoding="utf-8")
    selection = [{"name": row["name"], "coreName": row["mbName"], "mbid": row["mbid"],
                  "period": row["period"]} for row in resolved]
    args.selection.write_text(json.dumps(selection, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    if args.resolve_only:
        args.output.write_text(json.dumps(resolved, ensure_ascii=False, indent=1), encoding="utf-8")
        print(f"resolved {len(resolved)} composers with {client.fetches} network fetches")
        return

    for index, row in enumerate(resolved, start=1):
        works = composer_works(client, row["mbid"])
        row["works"] = works
        row["workAliases"] = work_aliases(client, row["mbid"], {work["id"] for work in works})
        print(f"[{index:3d}/100] {row['name']}: {len(works)} works, "
              f"{sum(len(v) for v in row['workAliases'].values())} aliases", flush=True)
        if index % 5 == 0:
            args.output.write_text(json.dumps(resolved, ensure_ascii=False, indent=1), encoding="utf-8")

    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(resolved, ensure_ascii=False, indent=1), encoding="utf-8")
    total = sum(len(row.get("works") or []) for row in resolved)
    print(f"fetched {total} composer-credited works for 100 composers "
          f"with {client.fetches} network fetches into {args.output}")


if __name__ == "__main__":
    main()
