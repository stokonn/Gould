#!/usr/bin/env python3
"""Acquire verified composer portraits from Wikidata/Commons for the curated catalogue.

A portrait is only used when the artist's verified MusicBrainz record links to Wikidata, that item
carries a Commons image, and the Commons file declares a reusable licence. The bundled image is a
hero-resolution WebP (long side >= 1000 px wherever the source allows it, never upscaled) used for
the full-width composer profile header and sampled down for small avatars; provenance (author,
credit, licence, URLs, original and stored dimensions, checksum) is recorded per composer.
Composers without such an image keep the neutral placeholder and are listed as missing instead of
receiving an unverified picture.
"""
import argparse
import hashlib
import html
import io
import json
import re
import time
from pathlib import Path

import requests
from PIL import Image, ImageOps

USER_AGENT = "Gould/0.18 (stokonn@gmail.com)"
ALLOWED = ("public domain", "pd-us", "cc0", "cc by", "no restrictions", "no known copyright")
# Full-width hero on a modern phone needs roughly 1200 px across; taller originals keep their
# aspect ratio, so the long side is comfortably above 1000 px. Small originals are stored at their
# native size (never upscaled) and are reported as such instead of being presented as high-res.
HERO_WIDTH = 1000
QUALITY = 70
# Reviewed manual selections: where Wikidata has no P18 image, the P18 file is a low-resolution
# scan although Commons holds a clearly better portrait of the same person, or P18 names an
# unrelated namesake. Every file below was checked against the composer's name, description and
# licence before being recorded here. ``crop`` is a fractional box (left, top, right, bottom)
# around the composer in a group photo.
OVERRIDES = {
    "Federico Mompou": {"file": "Frederic Mompou i Carme Bravo 1943.jpg",
                        "crop": (0.0, 0.16, 0.47, 0.63)},
    "Nils Frahm": {"file": "Nils Frahm - Haldern Pop Festival 2018-1.jpg", "crop": None},
    "Gabriel Fauré": {"file": "Portrait de Gabriel Fauré (1845-1924), compositeur. P2651.jpg"},
    "Isaac Albéniz": {"file": "Isaac Albéniz - btv1b10026436s (1 of 2).jpg"},
    "Manuel de Falla": {"file": "Manuel de Falla con bastón (cropped).jpg"},
    "Franz Liszt": {"file": "Liszt (Lehmann portrait) crop-waist-slim.jpg"},
    "Jelly Roll Morton": {"file": "Jelly Roll Morton (publicity photo, Bloom photographic studio, c. 1927).jpg"},
    "Camille Saint-Saëns": {"file": "Camille Saint-Saens b Meurisse 1921.jpg"},
    "Mily Balakirev": {"file": "Mily Balakirev.jpg"},
    "Dmitri Shostakovich": {"file": "Dmitri Shostakovich credit Deutsche Fotothek adjusted.jpg"},
    "Alexander Glazunov": {"file": "Alexander Glazunov by Feodor Chaliapin.jpg"},
    "Francis Poulenc": {"file": "Jacques-Émile Blanche - Portrait de Francis Poulenc - PPP3772 - Musée des Beaux-Arts de la ville de Paris.jpg"},
    "Charles-Valentin Alkan": {"file": "Charles-Henri-Valentin Morhange dit Alkan - btv1b8415331g.jpg"},
    "César Franck": {"file": "Portrait de César Franck. G.12664 (1 of 2).jpg"},
    "Georg Philipp Telemann": {"file": "Georg Philipp Telemann.jpg"},
    "Heitor Villa-Lobos": {"file": "Heitor Villa-lobos, 1936.tif"},
    "Scott Joplin": {"file": "Scott Joplin portrait photo highres.jpg"},
    "Jean-Philippe Rameau": {"file": "Jean-Philippe Rameau by Jacques Aved.jpg"},
    "Modest Mussorgsky": {"file": "Modest Musorgskiy 1876 (cropped).jpg"},
    "Olivier Messiaen": {"file": "Olivier Messiaen (1986).jpg"},
    "Fanny Mendelssohn": {"file": "Fanny Hensel 1842.jpg"},
    "Enrique Granados": {"file": "Enric Granados 1900.jpg"},
    "Lili Boulanger": {"file": "Portrait de Lili Boulanger.jpg"},
    "Leopold Godowsky": {"file": "L. Godowsky LCCN2014700525.jpg"},
    "Carl Philipp Emanuel Bach": {"file": "Carl Philipp Emanuel Bach by Lips.jpg"},
    "Franz Schubert": {"file": "Franz Schubert by Wilhelm August Rieder 1875.jpg"},
    "Béla Bartók": {"file": "Béla Bartók WDL11594.png"},
    "Samuel Barber": {"file": "Portrait of Samuel Barber LCCN2004662567.tif"},
    "Joe Hisaishi": {"file": "Joe Hisaishi in Krakow.JPG"},
    "Ólafur Arnalds": {"file": "Olafur Arnalds Rudolstadt 01.jpg"},
    "Hans Zimmer": {"file": "Hans Zimmer (44901041201).jpg"},
    "Federico Albanese": {"file": "F A portugal.jpg"},
    "Witold Lutosławski": {"file": "Witold Lutosławski.jpg"},
    "Ludovico Einaudi": {"file": "Ludovico Einaudi Antarktisbotschafter.jpg"},
    "Alfred Schnittke": {"file": "2934 Alfred Schnittke.jpg"},
    "Aaron Copland": {"file": "Aaron Copland, 1930.jpg"},
    "John Williams": {"file": "John Williams Portrait 2008.JPG"},
}


class Client:
    def __init__(self, cache: Path, delay: float = 0.4):
        self.cache = cache
        self.delay = delay
        self.session = requests.Session()
        self.session.headers["User-Agent"] = USER_AGENT
        cache.mkdir(parents=True, exist_ok=True)

    def get(self, url, **params):
        params.setdefault("format", "json")
        if "musicbrainz.org" in url:
            params.setdefault("fmt", "json")
        key = hashlib.sha256((url + json.dumps(sorted(params.items()))).encode()).hexdigest()[:32] + ".json"
        target = self.cache / key
        if target.is_file():
            return json.loads(target.read_text(encoding="utf-8"))
        for attempt in range(6):
            response = self.session.get(url, params=params, timeout=60)
            if response.status_code == 200:
                payload = response.json()
                target.write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")
                time.sleep(self.delay)
                return payload
            time.sleep(2 * (attempt + 1))
        response.raise_for_status()
        raise AssertionError("unreachable")

    def download(self, url):
        key = hashlib.sha256(url.encode()).hexdigest()[:32] + ".bin"
        target = self.cache / key
        if target.is_file():
            return target.read_bytes()
        last = None
        for attempt in range(6):
            try:
                response = self.session.get(url, timeout=120)
                if response.status_code == 200:
                    target.write_bytes(response.content)
                    time.sleep(self.delay)
                    return response.content
                last = RuntimeError(f"HTTP {response.status_code}")
            except requests.RequestException as error:  # transient connection resets are retried
                last = error
            time.sleep(2 * (attempt + 1))
        raise last or AssertionError("unreachable")


def _clean(value):
    if not value:
        return ""
    text = str(value)
    # Drop elements that are hidden from the rendered page (Commons uses a hidden
    # duplicate of "Unknown author" inside a display:none span).
    text = re.sub(r"<[^>]*display\s*:\s*none[^>]*>.*?</[^>]+>", "", text, flags=re.S | re.I)
    text = re.sub(r"<[^>]+>", " ", text)
    text = html.unescape(text)
    text = " ".join(text.split())
    # Collapse a duplicated leading phrase (e.g. "Unknown authorUnknown author").
    match = re.match(r"^(.+?)\1(?:\s|$)", text)
    if match:
        phrase = match.group(1).strip()
        rest = text[match.end(1):].strip()
        text = phrase + (" " + rest if rest and rest != phrase else "")
        text = " ".join(text.split())
    return text


def _license_allowed(short_name):
    value = (short_name or "").lower()
    return any(marker in value for marker in ALLOWED)


def _license_url_required(short_name):
    """Public-domain templates have no licence URL; their Commons file page is the statement."""
    value = (short_name or "").lower()
    return not any(marker in value for marker in ("public domain", "pd-us", "no restrictions",
                                                  "no known copyright"))


def linked_wikidata(client, mbid, known):
    """Fall back to the artist's own MusicBrainz record when the dataset predates the fix."""
    if known:
        return known
    payload = client.get(f"https://musicbrainz.org/ws/2/artist/{mbid}", inc="url-rels")
    for relation in payload.get("relations") or []:
        if relation.get("type") == "wikidata":
            resource = (relation.get("url") or {}).get("resource", "")
            if "wikidata.org/" in resource:
                return resource.rsplit("/", 1)[-1]
    return None


def wikidata_image(client, qid):
    payload = client.get("https://www.wikidata.org/w/api.php", action="wbgetentities", ids=qid,
                         props="claims|labels|descriptions|sitelinks", languages="en")
    entity = (payload.get("entities") or {}).get(qid) or {}
    for claim in (entity.get("claims") or {}).get("P18", []):
        value = ((claim.get("mainsnak") or {}).get("datavalue") or {}).get("value")
        if isinstance(value, str) and value.strip():
            return value.strip(), entity
    return None, entity


def commons_image(client, filename):
    payload = client.get("https://commons.wikimedia.org/w/api.php", action="query", titles=f"File:{filename}",
                         prop="imageinfo", iiprop="url|extmetadata|size", iiurlwidth=HERO_WIDTH)
    pages = (payload.get("query") or {}).get("pages") or {}
    page = next(iter(pages.values()), {})
    if page.get("missing") is not None or not page.get("imageinfo"):
        return None
    info = (page.get("imageinfo") or [{}])[0]
    metadata = info.get("extmetadata") or {}
    width = int(info.get("width") or 0)
    height = int(info.get("height") or 0)
    if width <= 0 or height <= 0:
        return None
    # Never upscale: a small original is downloaded at its native size.
    download = info.get("url") if width <= HERO_WIDTH else (info.get("thumburl") or info.get("url"))
    return {
        "downloadUrl": download,
        "thumbUrl": info.get("thumburl") or info.get("url"),
        "imageUrl": info.get("url"),
        "descriptionUrl": info.get("descriptionurl"),
        "originalWidth": width,
        "originalHeight": height,
        "license": _clean((metadata.get("LicenseShortName") or {}).get("value")),
        "licenseUrl": _clean((metadata.get("LicenseUrl") or {}).get("value")),
        "author": (_clean((metadata.get("Artist") or {}).get("value")) or "Unknown author"),
        "credit": _clean((metadata.get("Credit") or {}).get("value")),
        "usageTerms": _clean((metadata.get("UsageTerms") or {}).get("value")),
    }


def hero(raw, crop=None):
    """Store the largest honest rendition: no upscaling, no square avatar crop for the hero."""
    image = Image.open(io.BytesIO(raw)).convert("RGB")
    width, height = image.size
    if crop:
        left, top, right, bottom = crop
        image = image.crop((int(width * left), int(height * top), int(width * right), int(height * bottom)))
    elif width > HERO_WIDTH:
        image = image.resize((HERO_WIDTH, round(height * HERO_WIDTH / width)), Image.LANCZOS)
    buffer = io.BytesIO()
    image.save(buffer, format="WEBP", quality=QUALITY, method=6)
    return buffer.getvalue(), image.size


def load_manifest(path):
    if not path.is_file():
        return {"assetVersion": 1, "coverage": 0, "composers": {}}
    return json.loads(path.read_text(encoding="utf-8"))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dataset", type=Path, default=Path("build/curated-catalogue/dataset.json"))
    parser.add_argument("--portraits", type=Path, default=Path("app/src/main/assets/catalogue/portraits"))
    parser.add_argument("--manifest", type=Path,
                        default=Path("app/src/main/assets/catalogue/portraits/manifest.json"))
    parser.add_argument("--cache", type=Path, default=Path("build/curated-catalogue/portrait-cache"))
    parser.add_argument("--report", type=Path, default=Path("build/curated-catalogue/portrait-report.json"))
    parser.add_argument("--refresh", action="store_true",
                        help="re-fetch every composer even when the bundled file still matches")
    args = parser.parse_args()

    dataset = json.loads(args.dataset.read_text(encoding="utf-8"))
    manifest = load_manifest(args.manifest)
    existing = dict(manifest.get("composers") or {})
    args.portraits.mkdir(parents=True, exist_ok=True)
    client = Client(args.cache)
    reported, missing = [], []
    for row in sorted(dataset, key=lambda item: item["name"]):
        mbid = row["mbid"]
        if mbid in existing and not args.refresh:
            entry = existing[mbid]
            asset = args.portraits / f"{mbid}.webp"
            if asset.is_file() and hashlib.sha256(asset.read_bytes()).hexdigest() == entry["sha256"]:
                reported.append({"name": row["name"], "mbid": mbid, "portrait": "reused",
                                 "license": entry["license"]})
                continue
        override = OVERRIDES.get(row["name"])
        if override:
            info = commons_image(client, override["file"])
            if not info or not info.get("thumbUrl"):
                missing.append({"name": row["name"], "mbid": mbid,
                                "reason": f"reviewed Commons file unavailable: {override['file']}"})
                continue
            if not _license_allowed(info["license"]):
                missing.append({"name": row["name"], "mbid": mbid,
                                "reason": f"licence not verifiably reusable: {info['license']}"})
                continue
            if _license_url_required(info["license"]) and not info.get("licenseUrl"):
                missing.append({"name": row["name"], "mbid": mbid,
                                "reason": f"licence URL missing: {info['license']}"})
                continue
            try:
                data, size = hero(client.download(info["downloadUrl"]), override.get("crop"))
            except Exception as error:  # noqa: BLE001
                missing.append({"name": row["name"], "mbid": mbid, "reason": f"image decode failed: {error}"})
                continue
            (args.portraits / f"{mbid}.webp").write_bytes(data)
            existing[mbid] = {
                "asset": f"portraits/{mbid}.webp", "sha256": hashlib.sha256(data).hexdigest(),
                "bytes": len(data), "width": size[0], "height": size[1],
                "originalWidth": info["originalWidth"], "originalHeight": info["originalHeight"],
                "author": info["author"] or "Unknown author", "credit": info["credit"] or f"[{row['name']} portrait]",
                "license": info["license"], "licenseUrl": info["licenseUrl"] or info["descriptionUrl"],
                "usageTerms": info["usageTerms"], "sourceUrl": info["descriptionUrl"],
                "imageUrl": info["downloadUrl"], "name": row["name"],
                "reviewedCrop": list(override["crop"]) if override.get("crop") else None,
            }
            reported.append({"name": row["name"], "mbid": mbid, "portrait": "acquired-override",
                             "license": info["license"]})
            print(f"[{len(reported):3d}] {row['name']}: {info['license']} {override['file']}", flush=True)
            continue
        try:
            qid = linked_wikidata(client, mbid, row.get("wikidata"))
        except Exception as error:  # noqa: BLE001 - a service hiccup must not abort the batch
            missing.append({"name": row["name"], "mbid": mbid, "reason": f"lookup failed: {error}"})
            continue
        if not qid:
            missing.append({"name": row["name"], "mbid": mbid, "reason": "no Wikidata identity linked"})
            continue
        filename, entity = wikidata_image(client, qid)
        if not filename:
            missing.append({"name": row["name"], "mbid": mbid, "reason": "Wikidata item has no P18 image"})
            continue
        info = commons_image(client, filename)
        if not info or not info.get("downloadUrl"):
            missing.append({"name": row["name"], "mbid": mbid, "reason": f"Commons file unavailable: {filename}"})
            continue
        if not _license_allowed(info["license"]):
            missing.append({"name": row["name"], "mbid": mbid,
                            "reason": f"licence not reusable: {info['license'] or 'unknown'} ({filename})"})
            continue
        if _license_url_required(info["license"]) and not info.get("licenseUrl"):
            missing.append({"name": row["name"], "mbid": mbid,
                            "reason": f"licence URL missing: {info['license']} ({filename})"})
            continue
        try:
            data, size = hero(client.download(info["downloadUrl"]))
        except Exception as error:  # noqa: BLE001 - a broken file must not abort 100 composers
            missing.append({"name": row["name"], "mbid": mbid, "reason": f"image decode failed: {error}"})
            continue
        (args.portraits / f"{mbid}.webp").write_bytes(data)
        entry = {
            "asset": f"portraits/{mbid}.webp", "sha256": hashlib.sha256(data).hexdigest(),
            "bytes": len(data), "width": size[0], "height": size[1],
            "originalWidth": info["originalWidth"], "originalHeight": info["originalHeight"],
            "author": info["author"], "credit": info["credit"] or f"[{row['name']} portrait]",
            "license": info["license"], "licenseUrl": info["licenseUrl"] or info["descriptionUrl"],
            "usageTerms": info["usageTerms"], "sourceUrl": info["descriptionUrl"],
            "imageUrl": info["downloadUrl"], "name": row["name"],
        }
        existing[mbid] = entry
        reported.append({"name": row["name"], "mbid": mbid, "portrait": "acquired", "license": info["license"]})
        print(f"[{len(reported):3d}] {row['name']}: {info['license']} {filename}", flush=True)

    ordered = {mbid: existing[mbid] for mbid in sorted(existing) if mbid in {row["mbid"] for row in dataset}}
    sharp = sum(1 for e in ordered.values() if max(e.get("originalWidth", 0), e.get("originalHeight", 0)) >= 1000)
    manifest = {"assetVersion": 2, "coverage": len(ordered), "heroWidth": HERO_WIDTH,
                "originalsAtLeast1000px": sharp, "composers": ordered}
    args.manifest.write_text(json.dumps(manifest, ensure_ascii=False, indent=1, sort_keys=True) + "\n",
                             encoding="utf-8")
    report = {"coverage": len(ordered), "heroWidth": HERO_WIDTH, "originalsAtLeast1000px": sharp,
              "composers": reported, "missing": missing}
    args.report.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"portraits: {len(ordered)}/100 available, {len(missing)} missing")
    for row in missing:
        print(f"  MISSING {row['name']}: {row['reason']}")


if __name__ == "__main__":
    main()
