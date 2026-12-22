import Foundation
import CryptoKit
import SQLite3

// MARK: - Models

struct CatalogueFact: Hashable {
    let label: String
    let value: String
}

/// A composer identified by a Gould Catalogue ID shared with Android.
struct CatalogueComposer: Identifiable, Hashable {
    let id: String
    let name: String
    let birth: String
    let death: String
    let period: String
    let alternateNames: [String]
    let biography: String
    let biographyLanguage: String
    let essentials: [CatalogueFact]
    let assetDir: String
    let collectionsSubtitle: String

    /// Open Opus/MusicBrainz dates frequently use January 1 as a year placeholder;
    /// only the year is ever presented. Mirrors `CatalogComposer.years` on Android.
    var years: String {
        let born = String(birth.prefix(4))
        let died = String(death.prefix(4))
        return "\(born.isEmpty ? "?" : born) – \(died.isEmpty ? "…" : died)"
    }

    init(id: String, name: String, birth: String, death: String, period: String,
         alternateNames: [String] = [], biography: String = "", biographyLanguage: String = "en",
         essentials: [CatalogueFact] = [], assetDir: String = "", collectionsSubtitle: String = "") {
        self.id = id
        self.name = name
        self.birth = birth
        self.death = death
        self.period = period
        self.alternateNames = alternateNames
        self.biography = biography
        self.biographyLanguage = biographyLanguage
        self.essentials = essentials
        self.assetDir = assetDir
        self.collectionsSubtitle = collectionsSubtitle
    }
}

/// A curated work identified by a Gould Catalogue ID shared with Android.
struct CatalogueWork: Identifiable, Hashable {
    let id: String
    let composerId: String
    let title: String
    let workType: String
    let form: String
    let genre: String
    let compositionText: String
    let musicalKey: String
    let published: String
    let instrumentation: String
    let editorialNote: String
    let catalog: String
    let identifiers: [String]
    let arrangement: Bool
    let doubtful: Bool
    let musicBrainzId: String?

    /// MusicBrainz work pages are the verified public source for these rows.
    var musicBrainzURL: URL? {
        musicBrainzId.flatMap { URL(string: "https://musicbrainz.org/work/\($0)") }
    }

    init(id: String, composerId: String, title: String, workType: String, form: String = "",
         genre: String = "", compositionText: String = "", musicalKey: String = "",
         published: String = "", instrumentation: String = "", editorialNote: String = "",
         catalog: String = "", identifiers: [String] = [], arrangement: Bool = false,
         doubtful: Bool = false, musicBrainzId: String? = nil) {
        self.id = id
        self.composerId = composerId
        self.title = title
        self.workType = workType
        self.form = form
        self.genre = genre
        self.compositionText = compositionText
        self.musicalKey = musicalKey
        self.published = published
        self.instrumentation = instrumentation
        self.editorialNote = editorialNote
        self.catalog = catalog
        self.identifiers = identifiers
        self.arrangement = arrangement
        self.doubtful = doubtful
        self.musicBrainzId = musicBrainzId
    }
}

struct CatalogueMovement: Identifiable, Hashable {
    let id: String
    let workId: String
    let title: String
    let position: Int
    let musicalKey: String

    init(id: String, workId: String, title: String, position: Int, musicalKey: String = "") {
        self.id = id
        self.workId = workId
        self.title = title
        self.position = position
        self.musicalKey = musicalKey
    }
}

struct CatalogueCollectionEntry: Identifiable, Hashable {
    let position: Int
    let number: Int?
    let workId: String?
    let title: String
    let composer: String
    let catalog: String
    let confidence: String
    var id: String { "\(position):\(workId ?? title)" }
}

struct CatalogueCollection: Identifiable, Hashable {
    let id: String
    let title: String
    let description: String
    let composerId: String?
    let collectionType: String
    let shortTitle: String
    let year: Int?
    let manuscript: String
    let sourceLabel: String
    let entries: [CatalogueCollectionEntry]

    init(id: String, title: String, description: String, composerId: String?,
         collectionType: String = "", shortTitle: String = "", year: Int? = nil,
         manuscript: String = "", sourceLabel: String = "",
         entries: [CatalogueCollectionEntry] = []) {
        self.id = id
        self.title = title
        self.description = description
        self.composerId = composerId
        self.collectionType = collectionType
        self.shortTitle = shortTitle
        self.year = year
        self.manuscript = manuscript
        self.sourceLabel = sourceLabel
        self.entries = entries
    }
}

struct CatalogueSearchResults {
    var composers: [CatalogueComposer] = []
    var works: [CatalogueWork] = []
    var collections: [CatalogueCollection] = []
    var movements: [CatalogueMovement] = []

    var isEmpty: Bool { composers.isEmpty && works.isEmpty && collections.isEmpty && movements.isEmpty }
}

enum CatalogueError: LocalizedError {
    case unavailable
    case queryFailed(String)

    var errorDescription: String? {
        switch self {
        case .unavailable:
            return tr("catalogue.error.unavailable")
        case .queryFailed(let message):
            return message
        }
    }
}

// MARK: - Query text

enum CatalogueText {
    /// Folds diacritics and splits a query into normalized tokens. Search ignores
    /// accents, so "Dvorak" finds "Dvořák" — the same behaviour as Android's `catalogText`.
    static func tokens(_ value: String) -> [String] {
        let folded = value.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: Locale(identifier: "en_US_POSIX"))
        return folded
            .split(whereSeparator: { !$0.isLetter && !$0.isNumber })
            .map { String($0).lowercased() }
    }

    static func normalized(_ value: String) -> String {
        tokens(value).joined(separator: " ")
    }

    static func ftsExpression(_ query: String) -> String? {
        let tokens = Array(tokens(query).prefix(8))
        guard !tokens.isEmpty else { return nil }
        // FTS4 implicit-AND between quoted prefix tokens (explicit AND with quoted prefixes fails).
        return tokens.map { "\"\($0.replacingOccurrences(of: "\"", with: ""))\"*" }.joined(separator: " ")
    }
}

// MARK: - SQLite reader

private let sqliteTransient = unsafeBitCast(-1, to: sqlite3_destructor_type.self)

private func columnText(_ statement: OpaquePointer, _ index: Int32) -> String {
    guard let pointer = sqlite3_column_text(statement, index) else { return "" }
    return String(cString: pointer)
}

/// Read-only access to the Gould Catalogue 2.0 database that ships with the application.
/// Every call is serialised on one private queue, never on the main thread.
final class CatalogueDatabase {
    private var handle: OpaquePointer?
    private let queue = DispatchQueue(label: "com.opus.piano.catalogue.database")

    init(url: URL) throws {
        var database: OpaquePointer?
        let status = sqlite3_open_v2(url.path, &database, SQLITE_OPEN_READONLY, nil)
        guard status == SQLITE_OK, let database else {
            if let database { sqlite3_close(database) }
            throw CatalogueError.unavailable
        }
        sqlite3_busy_timeout(database, 3_000)
        handle = database
        do {
            // Fail closed on a truncated, unreadable or mismatched generation.
            guard try scalarInt("SELECT COUNT(*) FROM catalogue_entity") == 1_032,
                  try scalarInt("SELECT COUNT(*) FROM catalogue_entity WHERE kind='composer'") == 100,
                  try scalarInt("SELECT COUNT(*) FROM catalogue_entity WHERE kind='work'") == 324,
                  try scalarInt("SELECT COUNT(*) FROM catalogue_entity WHERE kind='movement'") == 602,
                  try scalarInt("SELECT COUNT(*) FROM catalogue_entity WHERE kind='collection'") == 6,
                  try scalarInt("SELECT COUNT(*) FROM catalogue_fts") == 1_032 else {
                throw CatalogueError.unavailable
            }
        } catch {
            sqlite3_close(database)
            handle = nil
            throw error
        }
    }

    deinit {
        if let handle { sqlite3_close(handle) }
    }

    // MARK: Composer reads

    func composers() throws -> [CatalogueComposer] {
        let names = try read("SELECT cid,name,name_type FROM composer_name ORDER BY cid, CASE name_type WHEN 'primary' THEN 0 ELSE 1 END, name") { statement in
            (columnText(statement, 0), columnText(statement, 1))
        }
        var namesByCid: [String: [String]] = [:]
        for (cid, name) in names { namesByCid[cid, default: []].append(name) }
        let facts = try read("SELECT composer_cid,label,value FROM composer_fact ORDER BY composer_cid,position") { statement in
            (columnText(statement, 0), CatalogueFact(label: columnText(statement, 1), value: columnText(statement, 2)))
        }
        var factsByCid: [String: [CatalogueFact]] = [:]
        for (cid, fact) in facts { factsByCid[cid, default: []].append(fact) }
        let editorial = try read("SELECT entity_cid,field,language,text FROM editorial_text ORDER BY id") { statement in
            (columnText(statement, 0), columnText(statement, 1), columnText(statement, 2), columnText(statement, 3))
        }
        var biography: [String: (String, String)] = [:]
        for (cid, field, language, text) in editorial where field == "biography" {
            if biography[cid] == nil { biography[cid] = (text, language) }
        }
        var meta: [String: String] = [:]
        for row in try read("SELECT key,value FROM catalogue_meta") { statement in
            (columnText(statement, 0), columnText(statement, 1))
        } { meta[row.0] = row.1 }

        return try read("""
            SELECT c.cid,COALESCE(c.birth,''),COALESCE(c.death,''),COALESCE(c.period,''),COALESCE(c.sort_name,''),c.rowid
            FROM composer c JOIN catalogue_entity e ON e.cid=c.cid WHERE e.status='active'
            ORDER BY c.sort_name COLLATE NOCASE, c.cid
            """) { statement in
            let id = columnText(statement, 0)
            let allNames = namesByCid[id] ?? []
            let primary = allNames.first ?? (columnText(statement, 4).isEmpty ? id : columnText(statement, 4))
            let bio = biography[id] ?? ("", "en")
            return CatalogueComposer(id: id,
                                     name: primary,
                                     birth: columnText(statement, 1),
                                     death: columnText(statement, 2),
                                     period: columnText(statement, 3),
                                     alternateNames: Array(allNames.dropFirst()),
                                     biography: bio.0,
                                     biographyLanguage: bio.1,
                                     essentials: factsByCid[id] ?? [],
                                     assetDir: meta["asset_dir:\(id)"] ?? "",
                                     collectionsSubtitle: meta["collections_subtitle:\(id)"] ?? "")
        }
    }

    func composer(id: String) throws -> CatalogueComposer? {
        try composers().first { $0.id == id }
    }

    // MARK: Work reads

    func works(composerId: String) throws -> [CatalogueWork] {
        let numbers = try numbersByWork()
        let external = try externalWorkIds()
        return try read("""
            SELECT w.cid,w.composer_cid,w.primary_title,COALESCE(w.form,''),COALESCE(w.genre,''),
              COALESCE(w.composition_text,''),COALESCE(w.musical_key,''),COALESCE(w.published_text,''),
              COALESCE(w.arrangement,0),COALESCE(w.doubtful,0),COALESCE(w.editorial_note,''),
              COALESCE((SELECT GROUP_CONCAT(i.instrument, ', ') FROM work_instrument i WHERE i.work_cid=w.cid),'')
            FROM work w JOIN catalogue_entity e ON e.cid=w.cid
            WHERE w.composer_cid=?1 AND e.status='active'
            ORDER BY w.rowid
            """, binds: [composerId]) { statement -> CatalogueWork in
            let id = columnText(statement, 0)
            let list = numbers[id] ?? []
            return CatalogueWork(id: id,
                                 composerId: columnText(statement, 1),
                                 title: columnText(statement, 2),
                                 workType: columnText(statement, 3),
                                 form: columnText(statement, 3),
                                 genre: columnText(statement, 4),
                                 compositionText: columnText(statement, 5),
                                 musicalKey: columnText(statement, 6),
                                 published: columnText(statement, 7),
                                 instrumentation: columnText(statement, 11),
                                 editorialNote: columnText(statement, 10),
                                 catalog: list.first ?? "",
                                 identifiers: list,
                                 arrangement: sqlite3_column_int(statement, 8) != 0,
                                 doubtful: sqlite3_column_int(statement, 9) != 0,
                                 musicBrainzId: external[id])
        }
    }

    func work(id: String) throws -> CatalogueWork? {
        let numbers = try numbersByWork()
        let external = try externalWorkIds()
        return try read("""
            SELECT w.cid,w.composer_cid,w.primary_title,COALESCE(w.form,''),COALESCE(w.genre,''),
              COALESCE(w.composition_text,''),COALESCE(w.musical_key,''),COALESCE(w.published_text,''),
              COALESCE(w.arrangement,0),COALESCE(w.doubtful,0),COALESCE(w.editorial_note,''),
              COALESCE((SELECT GROUP_CONCAT(i.instrument, ', ') FROM work_instrument i WHERE i.work_cid=w.cid),'')
            FROM work w JOIN catalogue_entity e ON e.cid=w.cid
            WHERE w.cid=?1 AND e.status='active'
            """, binds: [id]) { statement -> CatalogueWork in
            let cid = columnText(statement, 0)
            let list = numbers[cid] ?? []
            return CatalogueWork(id: cid,
                                 composerId: columnText(statement, 1),
                                 title: columnText(statement, 2),
                                 workType: columnText(statement, 3),
                                 form: columnText(statement, 3),
                                 genre: columnText(statement, 4),
                                 compositionText: columnText(statement, 5),
                                 musicalKey: columnText(statement, 6),
                                 published: columnText(statement, 7),
                                 instrumentation: columnText(statement, 11),
                                 editorialNote: columnText(statement, 10),
                                 catalog: list.first ?? "",
                                 identifiers: list,
                                 arrangement: sqlite3_column_int(statement, 8) != 0,
                                 doubtful: sqlite3_column_int(statement, 9) != 0,
                                 musicBrainzId: external[cid])
        }.first
    }

    func workCount(composerId: String) throws -> Int {
        try scalarInt("""
            SELECT COUNT(*) FROM work w JOIN catalogue_entity e ON e.cid=w.cid
            WHERE w.composer_cid=?1 AND e.status='active'
            """, binds: [composerId])
    }

    func movements(workId: String) throws -> [CatalogueMovement] {
        try read("""
            SELECT m.cid,m.work_cid,m.primary_title,m.position,COALESCE(m.musical_key,'')
            FROM movement m JOIN catalogue_entity e ON e.cid=m.cid
            WHERE m.work_cid=?1 AND e.status='active'
            ORDER BY m.position, m.cid
            """, binds: [workId]) { statement in
            CatalogueMovement(id: columnText(statement, 0),
                              workId: columnText(statement, 1),
                              title: columnText(statement, 2),
                              position: Int(sqlite3_column_int(statement, 3)),
                              musicalKey: columnText(statement, 4))
        }
    }

    // MARK: Collection reads

    func collections() throws -> [CatalogueCollection] {
        let entries = try read("""
            SELECT collection_cid,position,number,work_cid,title,COALESCE(composer_name,''),COALESCE(catalogue_number,''),COALESCE(confidence,'')
            FROM collection_entry ORDER BY collection_cid,position
            """) { statement -> (String, CatalogueCollectionEntry) in
            let number = sqlite3_column_type(statement, 2) == SQLITE_NULL ? nil : Int(sqlite3_column_int(statement, 2))
            let workId = sqlite3_column_type(statement, 3) == SQLITE_NULL ? nil : columnText(statement, 3)
            return (columnText(statement, 0), CatalogueCollectionEntry(position: Int(sqlite3_column_int(statement, 1)),
                                                                        number: number,
                                                                        workId: workId,
                                                                        title: columnText(statement, 4),
                                                                        composer: columnText(statement, 5),
                                                                        catalog: columnText(statement, 6),
                                                                        confidence: columnText(statement, 7)))
        }
        var entriesByCollection: [String: [CatalogueCollectionEntry]] = [:]
        for (cid, entry) in entries { entriesByCollection[cid, default: []].append(entry) }
        return try read("""
            SELECT c.cid,COALESCE(c.composer_cid,''),c.title,COALESCE(c.description,''),COALESCE(c.collection_type,''),
              COALESCE(c.short_title,''),c.year,COALESCE(c.manuscript,''),COALESCE(c.source_label,'')
            FROM collection c JOIN catalogue_entity e ON e.cid=c.cid WHERE e.status='active'
            ORDER BY c.rowid, c.cid
            """) { statement in
            let id = columnText(statement, 0)
            let composerId = columnText(statement, 1)
            let year = sqlite3_column_type(statement, 6) == SQLITE_NULL ? nil : Int(sqlite3_column_int(statement, 6))
            return CatalogueCollection(id: id,
                                       title: columnText(statement, 2),
                                       description: columnText(statement, 3),
                                       composerId: composerId.isEmpty ? nil : composerId,
                                       collectionType: columnText(statement, 4),
                                       shortTitle: columnText(statement, 5),
                                       year: year,
                                       manuscript: columnText(statement, 7),
                                       sourceLabel: columnText(statement, 8),
                                       entries: entriesByCollection[id] ?? [])
        }
    }

    func collections(composerId: String) throws -> [CatalogueCollection] {
        try collections().filter { $0.composerId == composerId }
    }

    func collection(id: String) throws -> CatalogueCollection? {
        try collections().first { $0.id == id }
    }

    /// Verified legacy identifier -> canonical CID mappings for boundary resolution.
    func aliases() throws -> (composer: [String: String], work: [String: String], collection: [String: String], movement: [String: String]) {
        let rows = try read("SELECT entity_kind,legacy_id,entity_cid FROM legacy_identity WHERE resolution_status='verified' AND entity_cid IS NOT NULL") { statement in
            (columnText(statement, 0), columnText(statement, 1), columnText(statement, 2))
        }
        var composer: [String: String] = [:]
        var work: [String: String] = [:]
        var collection: [String: String] = [:]
        var movement: [String: String] = [:]
        for (kind, legacyId, cid) in rows {
            switch kind {
            case "composer": if composer[legacyId] == nil { composer[legacyId] = cid }
            case "work": if work[legacyId] == nil { work[legacyId] = cid }
            case "collection": if collection[legacyId] == nil { collection[legacyId] = cid }
            case "movement": if movement[legacyId] == nil { movement[legacyId] = cid }
            default: break
            }
        }
        return (composer, work, collection, movement)
    }

    // MARK: Search (SQLite FTS4 over the v3 database)

    /// Accent-insensitive multi-token search over composers (and alternate names), works,
    /// catalogue numbers, collections and movements. Searching a composer also exposes their
    /// works, matching Android `GouldCatalogueStore.searchRaw` + repository expansion.
    func search(_ query: String, limit: Int = 60) throws -> CatalogueSearchResults {
        guard let expression = CatalogueText.ftsExpression(query) else { return CatalogueSearchResults() }
        let binds = [expression]

        let composers = try read("""
            SELECT c.cid,n.name,COALESCE(c.birth,''),COALESCE(c.death,''),COALESCE(c.period,'')
            FROM catalogue_fts f JOIN catalogue_entity e ON e.cid=f.cid AND e.kind='composer'
            JOIN composer c ON c.cid=f.cid
            LEFT JOIN composer_name n ON n.cid=c.cid AND n.name_type='primary'
            WHERE f.text MATCH ?1 AND f.kind='composer' AND e.status='active'
            ORDER BY c.sort_name COLLATE NOCASE, n.name COLLATE NOCASE
            LIMIT \(limit)
            """, binds: binds) { statement in
            CatalogueComposer(id: columnText(statement, 0),
                              name: columnText(statement, 1),
                              birth: columnText(statement, 2),
                              death: columnText(statement, 3),
                              period: columnText(statement, 4))
        }

        return try searchWithComposerExpansion(expression: expression, composers: composers, limit: limit)
    }

    private func searchWithComposerExpansion(expression: String, composers: [CatalogueComposer], limit: Int) throws -> CatalogueSearchResults {
        let binds = [expression]
        let numbers = try numbersByWork()
        let external = try externalWorkIds()
        let workRows = try read("""
            SELECT w.cid,w.composer_cid,w.primary_title,COALESCE(w.form,''),COALESCE(w.genre,''),
              COALESCE(w.musical_key,''),COALESCE(w.published_text,''),COALESCE(w.arrangement,0),COALESCE(w.doubtful,0)
            FROM catalogue_fts f JOIN catalogue_entity e ON e.cid=f.cid AND e.kind='work'
            JOIN work w ON w.cid=f.cid
            WHERE f.text MATCH ?1 AND f.kind='work' AND e.status='active'
            ORDER BY w.primary_title COLLATE NOCASE, w.cid
            LIMIT \(limit)
            """, binds: binds) { statement -> CatalogueWork in
            let cid = columnText(statement, 0)
            let list = numbers[cid] ?? []
            return CatalogueWork(id: cid,
                                 composerId: columnText(statement, 1),
                                 title: columnText(statement, 2),
                                 workType: columnText(statement, 3),
                                 form: columnText(statement, 3),
                                 genre: columnText(statement, 4),
                                 musicalKey: columnText(statement, 5),
                                 published: columnText(statement, 6),
                                 catalog: list.first ?? "",
                                 identifiers: list,
                                 arrangement: sqlite3_column_int(statement, 7) != 0,
                                 doubtful: sqlite3_column_int(statement, 8) != 0,
                                 musicBrainzId: external[cid])
        }
        var works = workRows
        var seen = Set(works.map { $0.id })
        // Composer -> work expansion for composers not already matched via their own text.
        for composer in composers where works.count < limit {
            let extra = try read("""
                SELECT w.cid,w.composer_cid,w.primary_title,COALESCE(w.form,''),COALESCE(w.genre,''),
                  COALESCE(w.musical_key,''),COALESCE(w.published_text,''),COALESCE(w.arrangement,0),COALESCE(w.doubtful,0)
                FROM work w JOIN catalogue_entity e ON e.cid=w.cid
                WHERE w.composer_cid=?1 AND e.status='active'
                ORDER BY w.rowid LIMIT \(limit)
                """, binds: [composer.id]) { statement -> CatalogueWork in
                let cid = columnText(statement, 0)
                let list = numbers[cid] ?? []
                return CatalogueWork(id: cid,
                                     composerId: columnText(statement, 1),
                                     title: columnText(statement, 2),
                                     workType: columnText(statement, 3),
                                     form: columnText(statement, 3),
                                     genre: columnText(statement, 4),
                                     musicalKey: columnText(statement, 5),
                                     published: columnText(statement, 6),
                                     catalog: list.first ?? "",
                                     identifiers: list,
                                     arrangement: sqlite3_column_int(statement, 7) != 0,
                                     doubtful: sqlite3_column_int(statement, 8) != 0,
                                     musicBrainzId: external[cid])
            }
            for work in extra where !seen.contains(work.id) {
                seen.insert(work.id)
                works.append(work)
                if works.count >= limit { break }
            }
        }

        let collections = try read("""
            SELECT c.cid,c.composer_cid,c.title,COALESCE(c.description,''),COALESCE(c.collection_type,''),
              COALESCE(c.short_title,''),c.year,COALESCE(c.manuscript,''),COALESCE(c.source_label,'')
            FROM catalogue_fts f JOIN catalogue_entity e ON e.cid=f.cid AND e.kind='collection'
            JOIN collection c ON c.cid=f.cid
            WHERE f.text MATCH ?1 AND f.kind='collection' AND e.status='active'
            ORDER BY c.title COLLATE NOCASE LIMIT \(limit)
            """, binds: binds) { statement in
            let year = sqlite3_column_type(statement, 6) == SQLITE_NULL ? nil : Int(sqlite3_column_int(statement, 6))
            return CatalogueCollection(id: columnText(statement, 0),
                                       title: columnText(statement, 2),
                                       description: columnText(statement, 3),
                                       composerId: columnText(statement, 1),
                                       collectionType: columnText(statement, 4),
                                       shortTitle: columnText(statement, 5),
                                       year: year,
                                       manuscript: columnText(statement, 7),
                                       sourceLabel: columnText(statement, 8))
        }

        let movements = try read("""
            SELECT m.cid,m.work_cid,m.primary_title,m.position,COALESCE(m.musical_key,'')
            FROM catalogue_fts f JOIN catalogue_entity e ON e.cid=f.cid AND e.kind='movement'
            JOIN movement m ON m.cid=f.cid
            WHERE f.text MATCH ?1 AND f.kind='movement' AND e.status='active'
            ORDER BY m.work_cid, m.position LIMIT \(limit)
            """, binds: binds) { statement in
            CatalogueMovement(id: columnText(statement, 0),
                              workId: columnText(statement, 1),
                              title: columnText(statement, 2),
                              position: Int(sqlite3_column_int(statement, 3)),
                              musicalKey: columnText(statement, 4))
        }

        return CatalogueSearchResults(composers: composers, works: works, collections: collections, movements: movements)
    }

    // MARK: Internals

    private func numbersByWork() throws -> [String: [String]] {
        let rows = try read("SELECT work_cid,number FROM catalogue_number ORDER BY work_cid,id") { statement in
            (columnText(statement, 0), columnText(statement, 1))
        }
        var out: [String: [String]] = [:]
        for (cid, number) in rows { out[cid, default: []].append(number) }
        return out
    }

    private func externalWorkIds() throws -> [String: String] {
        let rows = try read("SELECT entity_cid,external_id FROM external_identity WHERE provider='musicbrainz' AND entity_kind='work'") { statement in
            (columnText(statement, 0), columnText(statement, 1))
        }
        var out: [String: String] = [:]
        for (cid, external) in rows where out[cid] == nil { out[cid] = external }
        return out
    }

    private func scalarInt(_ sql: String, binds: [String] = []) throws -> Int {
        try read(sql, binds: binds) { statement in
            Int(sqlite3_column_int64(statement, 0))
        }.first ?? 0
    }

    private func read<T>(_ sql: String, binds: [String] = [],
                         map: (OpaquePointer) -> T) throws -> [T] {
        try queue.sync {
            guard let handle else { throw CatalogueError.unavailable }
            var statement: OpaquePointer?
            guard sqlite3_prepare_v2(handle, sql, -1, &statement, nil) == SQLITE_OK,
                  let statement else {
                throw CatalogueError.queryFailed(String(cString: sqlite3_errmsg(handle)))
            }
            defer { sqlite3_finalize(statement) }
            for (index, value) in binds.enumerated() {
                guard sqlite3_bind_text(statement, Int32(index + 1), value, -1, sqliteTransient) == SQLITE_OK else {
                    throw CatalogueError.queryFailed(String(cString: sqlite3_errmsg(handle)))
                }
            }
            var rows: [T] = []
            while true {
                let step = sqlite3_step(statement)
                if step == SQLITE_ROW {
                    rows.append(map(statement))
                } else if step == SQLITE_DONE {
                    break
                } else {
                    throw CatalogueError.queryFailed(String(cString: sqlite3_errmsg(handle)))
                }
            }
            return rows
        }
    }
}

// MARK: - Bundled assets

/// Attribution retained with the bundled Commons/Wikimedia assets.
struct PortraitCredit: Decodable, Hashable {
    let asset: String?
    let author: String?
    let credit: String?
    let license: String?
    let licenseUrl: String?
    let sourceUrl: String?
    let name: String?
}

struct ArtworkCredit: Decodable, Hashable {
    let asset: String?
    let author: String?
    let credit: String?
    let license: String?
    let licenseUrl: String?
    let sourceUrl: String?
    let title: String?
}

enum CatalogueAssets {
    private struct PortraitManifest: Decodable {
        let composers: [String: PortraitCredit]
        let aliases: [String: String]?
    }

    private struct ArtworkManifest: Decodable {
        let works: [String: ArtworkCredit]
        let aliases: [String: String]?
    }

    private static let packageDirectory = "gould-catalogue-v3"

    private static let portraitManifest: (entries: [String: PortraitCredit], aliases: [String: String]) = {
        guard let url = Bundle.main.url(forResource: "portrait-manifest", withExtension: "json", subdirectory: packageDirectory),
              let data = try? Data(contentsOf: url),
              let manifest = try? JSONDecoder().decode(PortraitManifest.self, from: data) else { return ([:], [:]) }
        return (manifest.composers, manifest.aliases ?? [:])
    }()

    private static let artworkManifest: (entries: [String: ArtworkCredit], aliases: [String: String]) = {
        guard let url = Bundle.main.url(forResource: "artwork-manifest", withExtension: "json", subdirectory: packageDirectory),
              let data = try? Data(contentsOf: url),
              let manifest = try? JSONDecoder().decode(ArtworkManifest.self, from: data) else { return ([:], [:]) }
        return (manifest.works, manifest.aliases ?? [:])
    }()

    private static func bundleURL(for assetPath: String?) -> URL? {
        guard let assetPath, !assetPath.isEmpty else { return nil }
        let fileURL = URL(fileURLWithPath: assetPath)
        let directory = fileURL.deletingLastPathComponent().lastPathComponent
        let filename = fileURL.lastPathComponent
        let ext = fileURL.pathExtension
        let stem = (filename as NSString).deletingPathExtension
        if let url = Bundle.main.url(forResource: stem, withExtension: ext.isEmpty ? nil : ext, subdirectory: directory.isEmpty ? nil : directory) {
            return url
        }
        let direct = Bundle.main.bundleURL.appendingPathComponent(assetPath)
        return FileManager.default.fileExists(atPath: direct.path) ? direct : nil
    }

    static func portraitEntry(_ composerId: String) -> PortraitCredit? {
        if let entry = portraitManifest.entries[composerId] { return entry }
        if let cid = portraitManifest.aliases[composerId] { return portraitManifest.entries[cid] }
        return nil
    }

    static func artworkEntry(_ workId: String) -> ArtworkCredit? {
        if let entry = artworkManifest.entries[workId] { return entry }
        if let cid = artworkManifest.aliases[workId] { return artworkManifest.entries[cid] }
        return nil
    }

    static func portraitURL(_ composerId: String) -> URL? {
        if let entry = portraitManifest.entries[composerId], let url = bundleURL(for: entry.asset) { return url }
        if let cid = portraitManifest.aliases[composerId], let entry = portraitManifest.entries[cid], let url = bundleURL(for: entry.asset) { return url }
        return nil
    }

    static func artworkURL(_ workId: String) -> URL? {
        if let entry = artworkManifest.entries[workId], let url = bundleURL(for: entry.asset) { return url }
        if let cid = artworkManifest.aliases[workId], let entry = artworkManifest.entries[cid], let url = bundleURL(for: entry.asset) { return url }
        return nil
    }

    static func portraitCredit(_ composerId: String) -> PortraitCredit? { portraitEntry(composerId) }
    static func artworkCredit(_ workId: String) -> ArtworkCredit? { artworkEntry(workId) }
}

// MARK: - Observable store

/// Owns the bundled Gould Catalogue 2.0 package and exposes asynchronous, off-main-thread reads.
/// Personal data (repertoire, favourites, practice) never enters this store.
@MainActor
final class CatalogueStore: ObservableObject {
    enum Phase: Equatable { case loading, ready, failed }

    @Published private(set) var phase: Phase = .loading
    @Published private(set) var composers: [CatalogueComposer] = []
    @Published private(set) var errorMessage: String?

    private var database: CatalogueDatabase?
    private var composerAliases: [String: String] = [:]
    private var workAliases: [String: String] = [:]
    private var collectionAliases: [String: String] = [:]
    private var movementAliases: [String: String] = [:]

    var isReady: Bool { phase == .ready }

    // MARK: Alias-aware synchronous lookups (personal rows may carry legacy IDs)

    func canonicalComposerId(_ id: String?) -> String? {
        guard let id, !id.isEmpty else { return nil }
        if id.hasPrefix("gould:composer:") { return id }
        return composerAliases[id] ?? id
    }

    func canonicalWorkId(_ id: String?) -> String? {
        guard let id, !id.isEmpty else { return nil }
        if id.hasPrefix("gould:work:") { return id }
        return workAliases[id] ?? id
    }

    func canonicalCollectionId(_ id: String?) -> String? {
        guard let id, !id.isEmpty else { return nil }
        if id.hasPrefix("gould:collection:") { return id }
        return collectionAliases[id] ?? id
    }

    func canonicalMovementId(_ id: String?) -> String? {
        guard let id, !id.isEmpty else { return nil }
        if id.hasPrefix("gould:movement:") { return id }
        return movementAliases[id] ?? id
    }

    func composer(id: String) -> CatalogueComposer? {
        let canonical = canonicalComposerId(id) ?? id
        return composers.first { $0.id == canonical }
    }

    // MARK: Loading

    func loadIfNeeded() async {
        guard database == nil, phase != .ready else { return }
        phase = .loading
        do {
            guard let url = Bundle.main.url(forResource: "catalogue", withExtension: "db", subdirectory: "gould-catalogue-v3") else {
                throw CatalogueError.unavailable
            }
            let opened = try await Task.detached(priority: .userInitiated) {
                try CatalogueStore.validateManifest(databaseURL: url)
                return try CatalogueDatabase(url: url)
            }.value
            let loaded = try await Task.detached(priority: .userInitiated) { () -> ([CatalogueComposer], [String: String], [String: String], [String: String], [String: String]) in
                let composers = try opened.composers()
                let aliases = try opened.aliases()
                return (composers, aliases.composer, aliases.work, aliases.collection, aliases.movement)
            }.value
            database = opened
            self.composers = loaded.0
            self.composerAliases = loaded.1
            self.workAliases = loaded.2
            self.collectionAliases = loaded.3
            self.movementAliases = loaded.4
            errorMessage = nil
            phase = .ready
        } catch {
            errorMessage = error.localizedDescription
            phase = .failed
        }
    }

    /// Validates the bundled database digest against the package manifest before opening it.
    nonisolated private static func validateManifest(databaseURL: URL) throws {
        let directory = databaseURL.deletingLastPathComponent()
        let manifestURL = directory.appendingPathComponent("manifest.json")
        guard let data = try? Data(contentsOf: manifestURL),
              let manifest = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              manifest["formatVersion"] as? Int == 1,
              manifest["schemaVersion"] as? Int == 3,
              manifest["database"] as? String == "catalogue.db",
              let expected = manifest["sha256"] as? String, expected.count == 64,
              let counts = manifest["counts"] as? [String: Any],
              (counts["composers"] as? Int) == 100, (counts["works"] as? Int) == 324,
              (counts["movements"] as? Int) == 602, (counts["collections"] as? Int) == 6 else {
            throw CatalogueError.unavailable
        }
        var hasher = SHA256()
        let handle = try FileHandle(forReadingFrom: databaseURL)
        defer { try? handle.close() }
        while let chunk = try handle.read(upToCount: 65_536), !chunk.isEmpty {
            hasher.update(data: chunk)
        }
        let digest = hasher.finalize().map { String(format: "%02x", $0) }.joined()
        guard digest == expected else { throw CatalogueError.unavailable }
    }

    // MARK: Reads

    func works(for composerId: String) async -> [CatalogueWork] {
        guard let database else { return [] }
        let canonical = canonicalComposerId(composerId) ?? composerId
        return (try? await Task.detached(priority: .userInitiated) {
            try database.works(composerId: canonical)
        }.value) ?? []
    }

    func work(id: String) async -> CatalogueWork? {
        guard let database else { return nil }
        let canonical = canonicalWorkId(id) ?? id
        return (try? await Task.detached(priority: .userInitiated) {
            try database.work(id: canonical)
        }.value) ?? nil
    }

    func workCount(for composerId: String) async -> Int {
        guard let database else { return 0 }
        let canonical = canonicalComposerId(composerId) ?? composerId
        return (try? await Task.detached(priority: .userInitiated) {
            try database.workCount(composerId: canonical)
        }.value) ?? 0
    }

    func movements(for workId: String) async -> [CatalogueMovement] {
        guard let database else { return [] }
        let canonical = canonicalWorkId(workId) ?? workId
        return (try? await Task.detached(priority: .userInitiated) {
            try database.movements(workId: canonical)
        }.value) ?? []
    }

    func collections(for composerId: String) async -> [CatalogueCollection] {
        guard let database else { return [] }
        let canonical = canonicalComposerId(composerId) ?? composerId
        return (try? await Task.detached(priority: .userInitiated) {
            try database.collections(composerId: canonical)
        }.value) ?? []
    }

    func collection(id: String) async -> CatalogueCollection? {
        guard let database else { return nil }
        let canonical = canonicalCollectionId(id) ?? id
        return (try? await Task.detached(priority: .userInitiated) {
            try database.collection(id: canonical)
        }.value) ?? nil
    }

    func search(_ query: String) async throws -> CatalogueSearchResults {
        guard let database else { throw CatalogueError.unavailable }
        return try await Task.detached(priority: .userInitiated) {
            try database.search(query)
        }.value
    }
}
