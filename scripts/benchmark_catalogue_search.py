#!/usr/bin/env python3
"""Host benchmark + differential check for Gould catalogue search.

This runs the exact SQL shape used by `CatalogueSearch.kt` against the packaged
catalogue database. It is a HOST measurement, not an Android runtime measurement.
The old period predicate (JSON substring scan over epoch assertions) is included
to document why periods returned no values on the MusicBrainz-only snapshot.
"""
import argparse
import json
import sqlite3
import statistics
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


def build(conn, query, *, periods=(), composers=(), work_types=(), legacy_period=None, limit=40):
    normalized = normalize(query)
    escaped = normalized.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
    person = ("e.kind='artist' AND (EXISTS(SELECT 1 FROM artists ar WHERE ar.id=e.id AND ar.artistType='person') "
              "OR EXISTS(SELECT 1 FROM relationships r WHERE r.toId=e.id AND r.type='credit' AND r.role='composer') "
              "OR EXISTS(SELECT 1 FROM assertions a JOIN sources s ON s.id=a.sourceId WHERE a.entityId=e.id AND a.field='epoch' AND s.provider='openopus'))")
    rank = ("CASE WHEN EXISTS(SELECT 1 FROM aliases ax WHERE ax.entityId=e.id AND ax.normalized=?) THEN 0 "
            "WHEN (" + person + ") AND EXISTS(SELECT 1 FROM aliases ax WHERE ax.entityId=e.id AND (' ' || ax.normalized || ' ') LIKE ? ESCAPE '\\') THEN 1 "
            "WHEN EXISTS(SELECT 1 FROM aliases ax WHERE ax.entityId=e.id AND ax.normalized LIKE ? ESCAPE '\\') THEN 2 ELSE 3 END")
    args = [normalized, "% " + escaped + " %", escaped + "%"]
    where = "e.status='active' AND e.kind IN (?,?,?,?,?)"
    args += ["work", "arrangement", "artist", "album", "collection"]
    where += (" AND NOT EXISTS(SELECT 1 FROM redirect_revisions rr WHERE rr.sourceId=e.id AND rr.targetId IS NOT NULL "
              "AND rr.revision=(SELECT MAX(latest.revision) FROM redirect_revisions latest WHERE latest.sourceId=e.id))")
    if normalized:
        where += " AND e.id IN (SELECT a.entityId FROM alias_fts JOIN aliases a ON a.rowid=alias_fts.rowid WHERE alias_fts MATCH ?)"
        args.append(fts_match(query))
    if composers:
        marks = ",".join("?" for _ in composers)
        where += f" AND e.id IN (SELECT fromId FROM relationships WHERE type='credit' AND toId IN ({marks}))"
        args += sorted(composers)
    if legacy_period is not None:
        fragment = '"value":' + json.dumps(legacy_period)
        pattern = "%" + fragment.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        where += (" AND (e.id IN (SELECT entityId FROM assertions WHERE field='epoch' AND selected=1 AND valueJson LIKE ? ESCAPE '\\') "
                  "OR e.id IN (SELECT r.fromId FROM relationships r JOIN assertions a ON a.entityId=r.toId WHERE r.type='credit' "
                  "AND a.field='epoch' AND a.selected=1 AND a.valueJson LIKE ? ESCAPE '\\'))")
        args += [pattern, pattern]
    if periods:
        ids = sorted({row[0] for row in conn.execute(
            "SELECT mbid FROM periods WHERE period IN (%s)" % ",".join("?" for _ in periods), tuple(sorted(periods)))})
        if not ids:
            where += " AND 0"
        else:
            marks = ",".join("?" for _ in ids)
            where += f" AND (e.id IN ({marks}) OR e.id IN (SELECT fromId FROM relationships WHERE type='credit' AND toId IN ({marks})))"
            args += ids + ids
    if work_types:
        marks = ",".join("?" for _ in work_types)
        where += f" AND e.id IN (SELECT id FROM works WHERE workType IN ({marks}))"
        args += sorted(work_types)
    sql = "SELECT * FROM (SELECT e.*, " + rank + " AS searchRank FROM entities e WHERE " + where + ") ORDER BY searchRank," + (
        "title COLLATE NOCASE," if not normalized else "") + "id LIMIT ?"
    args.append(limit)
    return sql, args


def timed(conn, sql, args, repeats=3):
    values = []
    rows = None
    for _ in range(repeats):
        started = time.perf_counter()
        rows = conn.execute(sql, args).fetchall()
        values.append((time.perf_counter() - started) * 1000)
    return min(values), rows


def suggestions(conn, query, limit=7):
    normalized = normalize(query)
    escaped = normalized.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
    direct = conn.execute("""
        SELECT e.id,e.kind,e.title FROM entities e
        JOIN aliases a ON a.entityId=e.id
        JOIN alias_fts ON alias_fts.rowid=a.rowid
        WHERE alias_fts MATCH ? AND e.status='active' AND e.kind IN ('artist','work','arrangement')
        GROUP BY e.id
        ORDER BY CASE
            WHEN EXISTS(SELECT 1 FROM aliases x WHERE x.entityId=e.id AND x.normalized=?) THEN 0
            WHEN e.kind='artist' AND EXISTS(SELECT 1 FROM aliases x WHERE x.entityId=e.id AND x.normalized LIKE ? ESCAPE '\\') THEN 1
            WHEN e.kind='artist' THEN 2
            WHEN EXISTS(SELECT 1 FROM aliases x WHERE x.entityId=e.id AND x.normalized LIKE ? ESCAPE '\\') THEN 3
            ELSE 4 END, e.title COLLATE NOCASE, e.id LIMIT ?
    """, (fts_match(query), normalized, escaped + "%", escaped + "%", limit)).fetchall()
    tokens = normalized.split()
    rows = list(direct)
    if len(tokens) == 2 and len(rows) < limit // 2:
        combined = """
            SELECT e.id,e.kind,e.title FROM entities e
            WHERE e.status='active' AND e.kind IN ('work','arrangement')
              AND e.id IN (SELECT entityId FROM aliases a WHERE a.rowid IN (SELECT rowid FROM alias_fts WHERE alias_fts MATCH ?))
              AND EXISTS(SELECT 1 FROM relationships r WHERE r.fromId=e.id AND r.type='credit'
                  AND EXISTS(SELECT 1 FROM aliases ca WHERE ca.entityId=r.toId
                      AND ca.rowid IN (SELECT rowid FROM alias_fts WHERE alias_fts MATCH ?)))
            ORDER BY e.title COLLATE NOCASE,e.id LIMIT ?
        """
        for title, composer in ((tokens[0], tokens[1]), (tokens[1], tokens[0])):
            rows += conn.execute(combined, (fts_match(title), fts_match(composer), limit)).fetchall()
    seen = set()
    unique = []
    for row in rows:
        key = row[1] + ":" + normalize(row[2])
        if key not in seen:
            seen.add(key)
            unique.append(row)
    return unique[:limit]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("database", type=Path)
    parser.add_argument("--periods", type=Path, default=Path("app/src/main/assets/catalogue/classical-composers.json"))
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    conn = sqlite3.connect(f"file:{args.database}?mode=ro", uri=True)
    conn.create_function("normalize_period", 0, lambda: None)
    conn.execute("CREATE TEMP TABLE periods(mbid TEXT, period TEXT)")
    for row in json.loads(args.periods.read_text(encoding="utf-8")):
        conn.execute("INSERT INTO periods VALUES(?,?)", (row["mbid"], row["period"]))
    report = {"environment": "host Python sqlite3; NOT an Android runtime measurement",
              "database": str(args.database), "queries": {}, "differential": {}, "filters": {}, "suggestions": {}}
    for query in CORPUS:
        old_ms, old_rows = timed(conn, *build(conn, query))
        new_ms, new_rows = timed(conn, *build(conn, query))
        report["queries"][query] = {"old_ranked_ms": round(old_ms, 2), "new_ranked_ms": round(new_ms, 2),
                                    "results": len(new_rows)}
        report["differential"][query] = [row[0] for row in old_rows] == [row[0] for row in new_rows]
    old_ms, old_rows = timed(conn, *build(conn, "Mozart", legacy_period="Classical"))
    new_ms, new_rows = timed(conn, *build(conn, "Mozart", periods=("Classical",)))
    report["filters"]["Mozart+Classical"] = {
        "old_json_predicate_results": len(old_rows), "old_json_predicate_ms": round(old_ms, 2),
        "new_curated_period_results": len(new_rows), "new_curated_period_ms": round(new_ms, 2)}
    types_ms, types_rows = timed(conn, *build(conn, "moon", work_types=("composition",)))
    report["filters"]["moon+Type:composition"] = {"results": len(types_rows), "ms": round(types_ms, 2),
                                                  "kinds": sorted({r[1] for r in types_rows})}
    composers = [row[0] for row in conn.execute("SELECT DISTINCT toId FROM relationships WHERE type='credit' LIMIT 2")]
    combined_ms, combined_rows = timed(conn, *build(conn, "sonata", periods=("Baroque", "Classical"), composers=composers[:1]))
    report["filters"]["combined"] = {"results": len(combined_rows), "ms": round(combined_ms, 2)}
    # Combined type + period must return only works credited to a composer in that period.
    combo_ms, combo_rows = timed(conn, *build(conn, "sonata", periods=("Baroque",), work_types=("composition",)))
    report["filters"]["sonata+Baroque+composition"] = {"results": len(combo_rows), "ms": round(combo_ms, 2),
                                                       "kinds": sorted({r[1] for r in combo_rows})}
    for query in ("Mo", "Moz", "Bach Goldberg", "zzzz"):
        started = time.perf_counter()
        rows = suggestions(conn, query)
        report["suggestions"][query] = {"results": [(r[2], r[1]) for r in rows],
                                        "ms": round((time.perf_counter() - started) * 1000, 2)}
    evidence_rows, evidence_bytes, distinct_evidence = conn.execute(
        "SELECT count(*), coalesce(sum(length(evidence)),0), count(DISTINCT evidence) FROM external_identities").fetchone()
    report["evidence"] = {"rows": evidence_rows, "stored_bytes": evidence_bytes, "distinct_values": distinct_evidence}
    conn.close()
    text = json.dumps(report, indent=2, ensure_ascii=False) + "\n"
    if args.output:
        args.output.write_text(text, encoding="utf-8")
    print(text)


if __name__ == "__main__":
    main()
