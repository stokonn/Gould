#!/usr/bin/env python3
"""Acquire verified composer portraits from Wikidata/Commons for the curated catalogue.

A portrait is only used when the artist's verified MusicBrainz record links to Wikidata, that item
carries a Commons image, and the Commons file declares a reusable licence. The bundled image is a
128x128 WebP avatar derived from the Commons original; provenance (author, credit, licence, URLs,
checksum) is recorded per composer. Composers without such an image keep the neutral placeholder
and are listed as missing instead of receiving an unverified picture.
"""
import argparse
import hashlib
import io
import json
import time
from pathlib import Path

import requests
from PIL import Image, ImageOps

USER_AGENT = "Gould/0.18 (stokonn@gmail.com)"
ALLOWED = ("public domain", "pd-us", "cc0", "cc by", "no restrictions", "no known copyright")
SIZE = 128
# Reviewed manual selections where Wikidata has no P18 image or the P18 file is unsuitable.
# ``crop`` is a fractional box (left, top, right, bottom) around the composer in a group photo.
OVERRIDES = {
    "Federico Mompou": {"file": "Frederic Mompou i Carme Bravo 1943.jpg",
                        "crop": (0.0, 0.16, 0.47, 0.63)},
    "Nils Frahm": {"file": "Nils-frahm-20141111-sf.jpg", "crop": None},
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
        for attempt in range(6):
            response = self.session.get(url, timeout=120)
            if response.status_code == 200:
                target.write_bytes(response.content)
                time.sleep(self.delay)
                return response.content
            time.sleep(2 * (attempt + 1))
        response.raise_for_status()
        raise AssertionError("unreachable")


def _clean(value):
    if not value:
        return ""
    text = str(value)
    while "<" in text and ">" in text:
        start = text.index("<")
        end = text.index(">", start) + 1
        text = text[:start] + text[end:]
    return " ".join(text.split())


def _license_allowed(short_name):
    value = (short_name or "").lower()
    return any(marker in value for marker in ALLOWED)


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
                         prop="imageinfo", iiprop="url|extmetadata|size", iiurlwidth=512)
    pages = (payload.get("query") or {}).get("pages") or {}
    page = next(iter(pages.values()), {})
    if page.get("missing") is not None:
        return None
    info = (page.get("imageinfo") or [{}])[0]
    metadata = info.get("extmetadata") or {}
    return {
        "thumbUrl": info.get("thumburl") or info.get("url"),
        "imageUrl": info.get("url"),
        "descriptionUrl": info.get("descriptionurl"),
        "license": _clean((metadata.get("LicenseShortName") or {}).get("value")),
        "licenseUrl": _clean((metadata.get("LicenseUrl") or {}).get("value")),
        "author": _clean((metadata.get("Artist") or {}).get("value")),
        "credit": _clean((metadata.get("Credit") or {}).get("value")),
        "usageTerms": _clean((metadata.get("UsageTerms") or {}).get("value")),
    }


def avatar(raw, crop=None):
    image = Image.open(io.BytesIO(raw)).convert("RGB")
    if crop:
        width, height = image.size
        left, top, right, bottom = crop
        image = image.crop((int(width * left), int(height * top), int(width * right), int(height * bottom)))
        fitted = ImageOps.fit(image, (SIZE, SIZE), method=Image.LANCZOS)
    else:
        fitted = ImageOps.fit(image, (SIZE, SIZE), method=Image.LANCZOS, centering=(0.5, 0.35))
    buffer = io.BytesIO()
    fitted.save(buffer, format="WEBP", quality=82, method=6)
    return buffer.getvalue()


def load_manifest(path):
    if not path.is_file():
        return {"assetVersion": 1, "coverage": 0, "composers": {}}
    return json.loads(path.read_text(encoding="utf-8"))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dataset", type=Path, default=Path("build/curated-018/dataset.json"))
    parser.add_argument("--portraits", type=Path, default=Path("app/src/main/assets/catalogue/portraits"))
    parser.add_argument("--manifest", type=Path,
                        default=Path("app/src/main/assets/catalogue/portraits/manifest.json"))
    parser.add_argument("--cache", type=Path, default=Path("build/curated-018/portrait-cache"))
    parser.add_argument("--report", type=Path, default=Path("build/curated-018/portrait-report.json"))
    args = parser.parse_args()

    dataset = json.loads(args.dataset.read_text(encoding="utf-8"))
    manifest = load_manifest(args.manifest)
    existing = dict(manifest.get("composers") or {})
    args.portraits.mkdir(parents=True, exist_ok=True)
    client = Client(args.cache)
    reported, missing = [], []
    for row in sorted(dataset, key=lambda item: item["name"]):
        mbid = row["mbid"]
        if mbid in existing:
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
            if not _license_allowed(info["license"]) or not info.get("licenseUrl"):
                missing.append({"name": row["name"], "mbid": mbid,
                                "reason": f"licence not verifiably reusable: {info['license']}"})
                continue
            try:
                data = avatar(client.download(info["thumbUrl"]), override.get("crop"))
            except Exception as error:  # noqa: BLE001
                missing.append({"name": row["name"], "mbid": mbid, "reason": f"image decode failed: {error}"})
                continue
            (args.portraits / f"{mbid}.webp").write_bytes(data)
            existing[mbid] = {
                "asset": f"portraits/{mbid}.webp", "sha256": hashlib.sha256(data).hexdigest(),
                "bytes": len(data), "width": SIZE, "height": SIZE,
                "author": info["author"], "credit": info["credit"] or f"[{row['name']} portrait]",
                "license": info["license"], "licenseUrl": info["licenseUrl"],
                "usageTerms": info["usageTerms"], "sourceUrl": info["descriptionUrl"],
                "imageUrl": info["thumbUrl"], "name": row["name"],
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
        if not info or not info.get("thumbUrl"):
            missing.append({"name": row["name"], "mbid": mbid, "reason": f"Commons file unavailable: {filename}"})
            continue
        if not _license_allowed(info["license"]):
            missing.append({"name": row["name"], "mbid": mbid,
                            "reason": f"licence not reusable: {info['license'] or 'unknown'} ({filename})"})
            continue
        try:
            data = avatar(client.download(info["thumbUrl"]))
        except Exception as error:  # noqa: BLE001 - a broken file must not abort 100 composers
            missing.append({"name": row["name"], "mbid": mbid, "reason": f"image decode failed: {error}"})
            continue
        (args.portraits / f"{mbid}.webp").write_bytes(data)
        entry = {
            "asset": f"portraits/{mbid}.webp", "sha256": hashlib.sha256(data).hexdigest(),
            "bytes": len(data), "width": SIZE, "height": SIZE,
            "author": info["author"], "credit": info["credit"] or f"[{row['name']} portrait]",
            "license": info["license"], "licenseUrl": info["licenseUrl"],
            "usageTerms": info["usageTerms"], "sourceUrl": info["descriptionUrl"],
            "imageUrl": info["thumbUrl"], "name": row["name"],
        }
        existing[mbid] = entry
        reported.append({"name": row["name"], "mbid": mbid, "portrait": "acquired", "license": info["license"]})
        print(f"[{len(reported):3d}] {row['name']}: {info['license']} {filename}", flush=True)

    ordered = {mbid: existing[mbid] for mbid in sorted(existing) if mbid in {row["mbid"] for row in dataset}}
    manifest = {"assetVersion": 1, "coverage": len(ordered), "composers": ordered}
    args.manifest.write_text(json.dumps(manifest, ensure_ascii=False, indent=1, sort_keys=True) + "\n",
                             encoding="utf-8")
    report = {"coverage": len(ordered), "composers": reported, "missing": missing}
    args.report.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"portraits: {len(ordered)}/100 available, {len(missing)} missing")
    for row in missing:
        print(f"  MISSING {row['name']}: {row['reason']}")


if __name__ == "__main__":
    main()
