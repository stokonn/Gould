import Foundation
import SQLite3

// MARK: - Models

/// A curated composer from the bundled MusicBrainz catalogue.
/// The identifier is the canonical MusicBrainz artist MBID — the same value the
/// Android application and its backups use, so repertoire and favourites keep
/// their identity across platforms.
struct CatalogueComposer: Identifiable, Hashable {
    let id: String
    let name: String
    let birth: String
    let death: String
    let period: String

    /// Open Opus/MusicBrainz dates frequently use January 1 as a year placeholder;
    /// only the year is ever presented. Mirrors `CatalogComposer.years` on Android.
    var years: String {
        let born = String(birth.prefix(4))
        let died = String(death.prefix(4))
        return "\(born.isEmpty ? "?" : born) – \(died.isEmpty ? "…" : died)"
    }
}

/// A composition (work) from the bundled catalogue.
struct CatalogueWork: Identifiable, Hashable {
    let id: String
    let composerId: String
    let title: String
    let workType: String

    /// MusicBrainz work pages are the verified public source for these rows.
    var musicBrainzURL: URL? {
        URL(string: "https://musicbrainz.org/work/\(id)")
    }
}

struct CatalogueSearchResults {
    var composers: [CatalogueComposer] = []
    var works: [CatalogueWork] = []

    var isEmpty: Bool { composers.isEmpty && works.isEmpty }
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
    /// Folds diacritics and splits a query into the normalized tokens stored in
    /// the catalogue `search` table. Search ignores accents, so "Dvorak" finds
    /// "Dvořák" — the same behaviour as Android's `catalogText`.
    static func tokens(_ value: String) -> [String] {
        let folded = value.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: Locale(identifier: "en_US_POSIX"))
        return folded
            .split(whereSeparator: { !$0.isLetter && !$0.isNumber })
            .map { String($0).lowercased() }
    }

    static func normalized(_ value: String) -> String {
        tokens(value).joined(separator: " ")
    }
}

// MARK: - SQLite reader

private let sqliteTransient = unsafeBitCast(-1, to: sqlite3_destructor_type.self)

private func columnText(_ statement: OpaquePointer, _ index: Int32) -> String {
    guard let pointer = sqlite3_column_text(statement, index) else { return "" }
    return String(cString: pointer)
}

/// Read-only access to the catalogue database that ships with the application.
/// Every call is serialised on one private queue, never on the main thread.
final class CatalogueDatabase {
    private var handle: OpaquePointer?
    private let queue = DispatchQueue(label: "com.opus.piano.catalogue.database")
    private let periodByComposer: [String: String]

    init(url: URL, periods: [String: String]) throws {
        periodByComposer = periods
        var database: OpaquePointer?
        let status = sqlite3_open_v2(url.path, &database, SQLITE_OPEN_READONLY, nil)
        guard status == SQLITE_OK, let database else {
            if let database { sqlite3_close(database) }
            throw CatalogueError.unavailable
        }
        sqlite3_busy_timeout(database, 3_000)
        handle = database
        // Fail closed on a truncated or unreadable generation rather than serving
        // a half-written catalogue.
        do {
            _ = try scalarInt("SELECT COUNT(*) FROM entities")
        } catch {
            sqlite3_close(database)
            handle = nil
            throw error
        }
    }

    deinit {
        if let handle { sqlite3_close(handle) }
    }

    // MARK: Public reads

    func composers() throws -> [CatalogueComposer] {
        try read("""
            SELECT e.id, e.title, a.birth, a.death
            FROM entities e
            JOIN artists a ON a.entityKey = e.entityKey
            WHERE e.kind = 'artist' AND e.status = 'active'
            ORDER BY e.title COLLATE NOCASE
            """) { statement in
            let id = columnText(statement, 0)
            return CatalogueComposer(id: id,
                                     name: columnText(statement, 1),
                                     birth: columnText(statement, 2),
                                     death: columnText(statement, 3),
                                     period: periodByComposer[id] ?? "")
        }
    }

    func composer(id: String) throws -> CatalogueComposer? {
        try read("""
            SELECT e.id, e.title, a.birth, a.death
            FROM entities e
            JOIN artists a ON a.entityKey = e.entityKey
            WHERE e.id = ?1 AND e.kind = 'artist'
            """, binds: [id]) { statement in
            let value = columnText(statement, 0)
            return CatalogueComposer(id: value,
                                     name: columnText(statement, 1),
                                     birth: columnText(statement, 2),
                                     death: columnText(statement, 3),
                                     period: periodByComposer[value] ?? "")
        }.first
    }

    func works(composerId: String) throws -> [CatalogueWork] {
        try read("""
            SELECT e.id, e.title, w.workType
            FROM relationships r
            JOIN entities e ON e.entityKey = r.fromKey
            JOIN works w ON w.entityKey = e.entityKey
            WHERE r.toKey = (SELECT entityKey FROM entities WHERE id = ?1 AND kind = 'artist')
              AND r.type = 'credit'
            ORDER BY e.title COLLATE NOCASE
            """, binds: [composerId]) { statement in
            CatalogueWork(id: columnText(statement, 0),
                          composerId: composerId,
                          title: columnText(statement, 1),
                          workType: columnText(statement, 2))
        }
    }

    func work(id: String) throws -> CatalogueWork? {
        try read("""
            SELECT e.id, e.title, w.workType,
                COALESCE((SELECT a.id FROM relationships r
                          JOIN entities a ON a.entityKey = r.toKey
                          WHERE r.fromKey = e.entityKey AND r.type = 'credit'
                          LIMIT 1), '')
            FROM entities e
            JOIN works w ON w.entityKey = e.entityKey
            WHERE e.id = ?1
            """, binds: [id]) { statement in
            CatalogueWork(id: columnText(statement, 0),
                          composerId: columnText(statement, 3),
                          title: columnText(statement, 1),
                          workType: columnText(statement, 2))
        }.first
    }

    func workCount(composerId: String) throws -> Int {
        try scalarInt("""
            SELECT COUNT(*) FROM relationships r
            WHERE r.toKey = (SELECT entityKey FROM entities WHERE id = ?1 AND kind = 'artist')
              AND r.type = 'credit'
            """, binds: [composerId])
    }

    /// Accent-insensitive multi-token search over the bundled entities.
    /// Works are matched on their title/alias document, composers on theirs.
    func search(_ query: String, limit: Int = 60) throws -> CatalogueSearchResults {
        let tokens = CatalogueText.tokens(query)
        guard !tokens.isEmpty else { return CatalogueSearchResults() }
        let clause = tokens.enumerated().map { "s.text LIKE ?\($0.offset + 1)" }.joined(separator: " AND ")
        let binds = tokens.map { "%\($0)%" }

        let composers = try read("""
            SELECT e.id, e.title, a.birth, a.death
            FROM search s
            JOIN entities e ON e.entityKey = s.entityKey
            JOIN artists a ON a.entityKey = e.entityKey
            WHERE \(clause) AND e.status = 'active'
            ORDER BY e.title COLLATE NOCASE
            LIMIT \(limit)
            """, binds: binds) { statement in
            let id = columnText(statement, 0)
            return CatalogueComposer(id: id,
                                     name: columnText(statement, 1),
                                     birth: columnText(statement, 2),
                                     death: columnText(statement, 3),
                                     period: self.periodByComposer[id] ?? "")
        }

        let works = try read("""
            SELECT e.id, e.title, w.workType,
                COALESCE((SELECT a.id FROM relationships r
                          JOIN entities a ON a.entityKey = r.toKey
                          WHERE r.fromKey = e.entityKey AND r.type = 'credit'
                          LIMIT 1), '')
            FROM search s
            JOIN entities e ON e.entityKey = s.entityKey
            JOIN works w ON w.entityKey = e.entityKey
            WHERE \(clause) AND e.status = 'active'
            ORDER BY e.title COLLATE NOCASE
            LIMIT \(limit)
            """, binds: binds) { statement in
            CatalogueWork(id: columnText(statement, 0),
                          composerId: columnText(statement, 3),
                          title: columnText(statement, 1),
                          workType: columnText(statement, 2))
        }

        return CatalogueSearchResults(composers: composers, works: works)
    }

    // MARK: Internals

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
}

enum CatalogueAssets {
    private struct PortraitManifest: Decodable {
        let composers: [String: PortraitCredit]
    }

    private struct ArtworkManifest: Decodable {
        let works: [String: ArtworkCredit]
    }

    /// The manifests are small and read once; every portrait/artwork is a licensed
    /// Commons asset whose credit must remain visible in the composer/work screens.
    private static let portraitCredits: [String: PortraitCredit] = {
        guard let url = Bundle.main.url(forResource: "manifest", withExtension: "json", subdirectory: "portraits"),
              let data = try? Data(contentsOf: url),
              let manifest = try? JSONDecoder().decode(PortraitManifest.self, from: data) else { return [:] }
        return manifest.composers
    }()

    private static let artworkCredits: [String: ArtworkCredit] = {
        guard let url = Bundle.main.url(forResource: "manifest", withExtension: "json", subdirectory: "artwork"),
              let data = try? Data(contentsOf: url),
              let manifest = try? JSONDecoder().decode(ArtworkManifest.self, from: data) else { return [:] }
        return manifest.works
    }()

    static func portraitURL(_ composerId: String) -> URL? {
        Bundle.main.url(forResource: composerId, withExtension: "webp", subdirectory: "portraits")
    }

    static func artworkURL(_ workId: String) -> URL? {
        Bundle.main.url(forResource: workId, withExtension: "webp", subdirectory: "artwork")
    }

    static func portraitCredit(_ composerId: String) -> PortraitCredit? {
        portraitCredits[composerId]
    }

    static func artworkCredit(_ workId: String) -> ArtworkCredit? {
        artworkCredits[workId]
    }

    static func periods() -> [String: String] {
        struct Curated: Decodable {
            let mbid: String
            let period: String
        }
        guard let url = Bundle.main.url(forResource: "classical-composers", withExtension: "json"),
              let data = try? Data(contentsOf: url),
              let entries = try? JSONDecoder().decode([Curated].self, from: data) else {
            return [:]
        }
        return Dictionary(entries.map { ($0.mbid, $0.period) }, uniquingKeysWith: { first, _ in first })
    }
}

// MARK: - Observable store

/// Owns the bundled catalogue and exposes asynchronous, off-main-thread reads.
/// Personal data (repertoire, favourites, practice) never enters this store.
@MainActor
final class CatalogueStore: ObservableObject {
    enum Phase: Equatable { case loading, ready, failed }

    @Published private(set) var phase: Phase = .loading
    @Published private(set) var composers: [CatalogueComposer] = []
    @Published private(set) var errorMessage: String?

    private var database: CatalogueDatabase?

    var isReady: Bool { phase == .ready }

    func composer(id: String) -> CatalogueComposer? {
        composers.first { $0.id == id }
    }

    func loadIfNeeded() async {
        guard database == nil, phase != .ready else { return }
        phase = .loading
        do {
            guard let url = Bundle.main.url(forResource: "catalogue", withExtension: "db") else {
                throw CatalogueError.unavailable
            }
            let periods = CatalogueAssets.periods()
            let opened = try await Task.detached(priority: .userInitiated) {
                try CatalogueDatabase(url: url, periods: periods)
            }.value
            let composers = try await Task.detached(priority: .userInitiated) {
                try opened.composers()
            }.value
            database = opened
            self.composers = composers
            errorMessage = nil
            phase = .ready
        } catch {
            errorMessage = error.localizedDescription
            phase = .failed
        }
    }

    func works(for composerId: String) async -> [CatalogueWork] {
        guard let database else { return [] }
        return (try? await Task.detached(priority: .userInitiated) {
            try database.works(composerId: composerId)
        }.value) ?? []
    }

    func work(id: String) async -> CatalogueWork? {
        guard let database else { return nil }
        return (try? await Task.detached(priority: .userInitiated) {
            try database.work(id: id)
        }.value) ?? nil
    }

    func workCount(for composerId: String) async -> Int {
        guard let database else { return 0 }
        return (try? await Task.detached(priority: .userInitiated) {
            try database.workCount(composerId: composerId)
        }.value) ?? 0
    }

    func search(_ query: String) async throws -> CatalogueSearchResults {
        guard let database else { throw CatalogueError.unavailable }
        return try await Task.detached(priority: .userInitiated) {
            try database.search(query)
        }.value
    }
}
