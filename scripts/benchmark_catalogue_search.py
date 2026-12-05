#!/usr/bin/env python3
"""Host benchmark + invariant check for Gould catalogue search.

This runs the exact SQL shape used by `CatalogueSearch.kt` (`searchPage` and
`suggestions`) against the packaged schema-v2 catalogue database. It is a HOST
measurement, not an Android runtime measurement.

Schema v2 replaced the v1 `aliases.normalized`/`alias_fts` index with a single
`search` table plus the `search_fts` FTS4 index (joined on rowid, resolving the
entity through `search.entityKey`). Any change here must stay in step with
`app/src/main/java/com/opus/piano/data/catalogue/CatalogueSearch.kt`.
"""
import argparse
import json
import sqlite3
import time
from pathlib import Path

CORPUS = [
    "Mozart", "moon", "allegro", "Moonlight Sonata",
    "Toccata and Fugue BWV 565", "Bach Goldberg", "zzzz-no-such-work",
]


def normalize(value):
    import re
    import unicodedata
    value = "".join(c for c in unicodedata.normalize("NFD", value) if unicodedata.category(c) != "Mn").lower()
    value = "".join(c if c.isalnum() else " " for c in value)
    return re.sub(r"\s+", " ", re.sub(r"([a-z])([0-9])", r"\1 \2", value)).strip()


def fts_match(value):
    return " ".join('"%s*"' % token for token in normalize(value).split() if token)


FTS_IN = ("e.entityKey IN (SELECT s.entityKey FROM search_fts f JOIN search s ON s.rowid=f.rowid "
          "WHERE f.search_fts MATCH ?)")


def build(conn, query, *, periods=(), composers=(), work_types=(), limit=40):
    """Mirror CatalogueSearchStore.searchPage for the first page (no cursor)."""
    normalized = normalize(query)
    match = fts_match(query)
    has_query = bool(match)
    args = []
    rank = f"CASE WHEN {FTS_IN} THEN 0 ELSE 1 END"
    if has_query:
        args.append(match)
    where = "e.status='active' AND e.kind IN (?,?,?,?,?)"
    args += ["work", "arrangement", "artist", "album", "collection"]
    where += (" AND NOT EXISTS(SELECT 1 FROM redirect_revisions rr WHERE rr.sourceKey=e.entityKey "
              "AND rr.targetKey IS NOT NULL AND rr.revision="
              "(SELECT MAX(latest.revision) FROM redirect_revisions latest WHERE latest.sourceKey=e.entityKey))")
    direct_ids = []
    if has_query:
        # Direct text matches OR works credited to a composer that matched.
        where += f" AND ({FTS_IN} OR e.entityKey IN (SELECT r.fromKey FROM relationships r WHERE r.type='credit' AND r.toKey IN (SELECT s.entityKey FROM search_fts f JOIN search s ON s.rowid=f.rowid WHERE f.search_fts MATCH ?)))"
        args += [match, match]
        # Direct hits that survive the same active/kind/redirect filters production applies.
        direct_ids = [row[0] for row in conn.execute(
            "SELECT e.id FROM entities e WHERE e.status='active' "
            "AND e.kind IN ('work','arrangement','artist','album','collection')"
            " AND NOT EXISTS(SELECT 1 FROM redirect_revisions rr WHERE rr.sourceKey=e.entityKey "
            "AND rr.targetKey IS NOT NULL AND rr.revision="
            "(SELECT MAX(latest.revision) FROM redirect_revisions latest WHERE latest.sourceKey=e.entityKey))"
            f" AND ({FTS_IN})", (match,))]
    if composers:
        marks = ",".join("?" for _ in composers)
        where += f" AND e.id IN (SELECT ef.id FROM relationships r JOIN entities ef ON ef.entityKey=r.fromKey JOIN entities et ON et.entityKey=r.toKey WHERE r.type='credit' AND et.id IN ({marks}))"
        args += sorted(composers)
    if periods:
        ids = sorted({row[0] for row in conn.execute(
            "SELECT mbid FROM periods WHERE period IN (%s)" % ",".join("?" for _ in periods),
            tuple(sorted(periods)))})
        if not ids:
            where += " AND 0"
        else:
            marks = ",".join("?" for _ in ids)
            where += f" AND (e.id IN ({marks}) OR e.id IN (SELECT ef.id FROM relationships r JOIN entities ef ON ef.entityKey=r.fromKey JOIN entities et ON et.entityKey=r.toKey WHERE r.type='credit' AND et.id IN ({marks})))"
            args += ids + ids
    if work_types:
        marks = ",".join("?" for _ in work_types)
        where += f" AND e.id IN (SELECT e2.id FROM works w JOIN entities e2 ON e2.entityKey=w.entityKey WHERE w.workType IN ({marks}))"
        args += sorted(work_types)
    sql = ("SELECT * FROM (SELECT e.*, " + rank + " AS searchRank FROM entities e WHERE " + where + ")"
           + " ORDER BY searchRank, title COLLATE NOCASE, id LIMIT ?")
    args.append(limit)
    return sql, args, direct_ids


def timed(conn, sql, args, repeats=3):
    values = []
    rows = None
    for _ in range(repeats):
        started = time.perf_counter()
        rows = conn.execute(sql, args).fetchall()
        values.append((time.perf_counter() - started) * 1000)
    return min(values), rows


def suggestions(conn, query, limit=7):
    """Mirror CatalogueSearchStore.suggestions."""
    match = fts_match(query)
    if len(normalize(query)) < 2 or not match:
        return []
    rows = conn.execute("""
        SELECT e.* FROM entities e
        JOIN search s ON s.entityKey=e.entityKey
        JOIN search_fts ON search_fts.rowid=s.rowid
        WHERE search_fts MATCH ? AND e.status='active'
          AND e.kind IN ('artist','work','arrangement')
          AND NOT EXISTS(SELECT 1 FROM redirect_revisions rr WHERE rr.sourceKey=e.entityKey AND rr.targetKey IS NOT NULL
              AND rr.revision=(SELECT MAX(latest.revision) FROM redirect_revisions latest WHERE latest.sourceKey=e.entityKey))
        GROUP BY e.id
        ORDER BY CASE WHEN e.kind='artist' THEN 0 ELSE 1 END, e.title COLLATE NOCASE, e.id
        LIMIT ?
    """, (match, limit)).fetchall()
    extras = []
    composer_ids = [row[0] for row in rows if row[2] == "artist"]
    if composer_ids:
        extras = conn.execute("""
            SELECT e.* FROM entities e
            JOIN relationships r ON r.fromKey=e.entityKey
            JOIN entities a ON a.entityKey=r.toKey
            WHERE r.type='credit' AND a.id IN (%s)
              AND e.status='active' AND e.kind IN ('work','arrangement')
            ORDER BY e.title COLLATE NOCASE, e.id LIMIT ?
        """ % ",".join("?" for _ in composer_ids), (*composer_ids, limit)).fetchall()
    seen, unique = set(), []
    for row in [*rows, *extras]:
        if row[0] not in seen:
            seen.add(row[0])
            unique.append(row)
    return unique[:limit]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("database", type=Path)
    parser.add_argument("--periods", type=Path, default=Path("app/src/main/assets/catalogue/classical-composers.json"))
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    conn = sqlite3.connect(f"file:{args.database}?mode=ro", uri=True)
    conn.execute("CREATE TEMP TABLE periods(mbid TEXT, period TEXT)")
    for row in json.loads(args.periods.read_text(encoding="utf-8")):
        conn.execute("INSERT INTO periods VALUES(?,?)", (row["mbid"], row["period"]))
    report = {"environment": "host Python sqlite3; NOT an Android runtime measurement",
              "schema": 2, "database": str(args.database), "queries": {}, "invariants": {},
              "filters": {}, "suggestions": {}, "counts": {}}
    report["counts"]["entities"] = conn.execute("SELECT count(*) FROM entities").fetchone()[0]
    report["counts"]["works"] = conn.execute("SELECT count(*) FROM works").fetchone()[0]
    report["counts"]["search_rows"] = conn.execute("SELECT count(*) FROM search").fetchone()[0]

    for query in CORPUS:
        sql, sql_args, direct = build(conn, query)
        elapsed, rows = timed(conn, sql, sql_args)
        # entities columns: entityKey, id, kind, title, ... (SELECT e.* keeps that order).
        ids = [row[1] for row in rows]
        report["queries"][query] = {"ranked_ms": round(elapsed, 2), "results": len(rows),
                                    "direct_fts_hits": len(direct)}
        # Rank 0 is every direct text match, so a first page must be filled by direct hits
        # first; anything beyond that must be a work credited to a matched composer.
        if direct:
            expected_direct = min(40, len(direct))
            credited = {row[0] for row in conn.execute(
                "SELECT r.fromKey, ef.id FROM relationships r JOIN entities ef ON ef.entityKey=r.fromKey "
                "WHERE r.type='credit' AND r.toKey IN (SELECT s.entityKey FROM search_fts f JOIN search s ON s.rowid=f.rowid "
                "WHERE f.search_fts MATCH ?)", (fts_match(query),))}
            report["invariants"][query] = (
                len(set(ids) & set(direct)) == expected_direct
                and all(i in direct or i in credited for i in ids))
        else:
            report["invariants"][query] = not ids

    # Period filtering is curated from classical-composers.json, not the snapshot epoch field.
    for label in ("Baroque", "Classical", "Romantic"):
        sql, sql_args, _ = build(conn, "sonata", periods=(label,))
        elapsed, rows = timed(conn, sql, sql_args)
        report["filters"][f"sonata+{label}"] = {"results": len(rows), "ms": round(elapsed, 2)}
    sql, sql_args, _ = build(conn, "moon", work_types=("composition",))
    elapsed, rows = timed(conn, sql, sql_args)
    report["filters"]["moon+Type:composition"] = {"results": len(rows), "ms": round(elapsed, 2),
                                                  "kinds": sorted({r[2] for r in rows})}
    composers = [row[0] for row in conn.execute("SELECT DISTINCT toKey FROM relationships WHERE type='credit' LIMIT 2")]
    if composers:
        sql, sql_args, _ = build(conn, "sonata", periods=("Baroque",), composers=composers[:1])
        elapsed, rows = timed(conn, sql, sql_args)
        report["filters"]["sonata+Baroque+composer"] = {"results": len(rows), "ms": round(elapsed, 2)}

    # Where does the per-query cost come from? Same predicate, pieces removed in turn.
    base = "e.status='active' AND e.kind IN ('work','arrangement','artist','album','collection')"
    redirect = (" AND NOT EXISTS(SELECT 1 FROM redirect_revisions rr WHERE rr.sourceKey=e.entityKey "
                "AND rr.targetKey IS NOT NULL AND rr.revision="
                "(SELECT MAX(latest.revision) FROM redirect_revisions latest WHERE latest.sourceKey=e.entityKey))")
    text_pred = (f" AND ({FTS_IN} OR e.entityKey IN (SELECT r.fromKey FROM relationships r WHERE r.type='credit' "
                 "AND r.toKey IN (SELECT s.entityKey FROM search_fts f JOIN search s ON s.rowid=f.rowid "
                 "WHERE f.search_fts MATCH ?)))")
    no_hit = fts_match("zzzz-no-such-work")
    breakdown = {}
    for label, where, bound in (("status_and_kind_only", base, ()),
                                ("plus_redirect_check", base + redirect, ()),
                                ("plus_text_predicate_zero_hit", base + redirect + text_pred, (no_hit, no_hit))):
        elapsed, _ = timed(conn, f"SELECT count(*) FROM entities e WHERE {where}", bound)
        breakdown[label] = round(elapsed, 2)
    report["cost_breakdown_ms"] = breakdown

    for query in ("Mo", "Moz", "Bach Goldberg", "zzzz"):
        best, rows = 1e9, None
        for _ in range(3):
            started = time.perf_counter()
            rows = suggestions(conn, query)
            best = min(best, time.perf_counter() - started)
        report["suggestions"][query] = {"results": [(r[3], r[2]) for r in rows],
                                        "ms": round(best * 1000, 2)}

    text = json.dumps(report, indent=2, ensure_ascii=False) + "\n"
    if args.output:
        args.output.write_text(text, encoding="utf-8")
    print(text)
    conn.close()
    # A violated invariant means the benchmark no longer mirrors production, not a ranking change.
    raise SystemExit(0 if all(report["invariants"].values()) else 3)


if __name__ == "__main__":
    main()
