import Foundation
import Combine

// MARK: - Models

/// One saved piece in the user's personal repertoire.
///
/// New rows store Gould Catalogue 2.0 CIDs (`gould:work:...`, `gould:composer:...`).
/// Existing rows may still carry a verified legacy identifier; views resolve it through
/// the bundled v3 alias table at read time and preserve unknown identifiers unchanged.
struct LibraryPiece: Codable, Identifiable, Hashable {
    enum Status: String, Codable, CaseIterable, Identifiable {
        case planned, learning, polishing, ready
        var id: String { rawValue }
        var labelKey: String { "status.\(rawValue)" }
        /// Learning-stage progress, mirroring Android's `LearningStatus` ladder.
        var progress: Double {
            switch self {
            case .planned: return 0
            case .learning: return 0.33
            case .polishing: return 0.67
            case .ready: return 1
            }
        }
    }

    enum Difficulty: String, Codable, CaseIterable, Identifiable {
        case beginner, intermediate, advanced
        var id: String { rawValue }
        var labelKey: String { "difficulty.\(rawValue)" }
    }

    let id: String
    var title: String
    var composer: String
    var composerId: String?
    var catalogueWorkId: String?
    var status: Status
    var difficulty: Difficulty
    var notes: String
    var instrument: String
    var genre: String
    var era: String
    var createdAtMillis: Int64

    init(id: String = UUID().uuidString,
         title: String,
         composer: String,
         composerId: String? = nil,
         catalogueWorkId: String? = nil,
         status: Status = .learning,
         difficulty: Difficulty = .intermediate,
         notes: String = "",
         instrument: String = "",
         genre: String = "",
         era: String = "",
         createdAtMillis: Int64 = Int64(Date().timeIntervalSince1970 * 1_000)) {
        self.id = id
        self.title = title
        self.composer = composer
        self.composerId = composerId
        self.catalogueWorkId = catalogueWorkId
        self.status = status
        self.difficulty = difficulty
        self.notes = notes
        self.instrument = instrument
        self.genre = genre
        self.era = era
        self.createdAtMillis = createdAtMillis
    }
}

struct StoredFavoriteComposer: Codable, Identifiable, Hashable {
    let composerId: String
    let addedAtMillis: Int64
    var id: String { composerId }
}

enum LibrarySort: String, CaseIterable, Identifiable {
    case alphabetical, composer, recentlyAdded, recentlyPracticed
    var id: String { rawValue }
    var labelKey: String { "library.sort.\(rawValue)" }
}

// MARK: - Persistence

private struct LibraryPayload: Codable {
    var version: Int
    var pieces: [LibraryPiece]
    var favorites: [StoredFavoriteComposer]

    init(pieces: [LibraryPiece], favorites: [StoredFavoriteComposer]) {
        version = 1
        self.pieces = pieces
        self.favorites = favorites
    }
}

private enum LibraryStoreError: Error { case unreadable }

/// Local repertoire and favourite composers.
///
/// Personal data is stored separately from activity so a failed library write can
/// never damage practice history and vice versa. The original `opus.db` and its
/// backups are never touched: this store only owns `gould-library.json`.
@MainActor
final class LibraryStore: ObservableObject {
    @Published private(set) var pieces: [LibraryPiece] = []
    @Published private(set) var favorites: [StoredFavoriteComposer] = []
    @Published var lastError: String?

    private let fileURL: URL
    private var unreadableExistingFile = false

    init(filename: String = "gould-library.json") {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
            ?? FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: base, withIntermediateDirectories: true)
        fileURL = base.appendingPathComponent(filename)
        load()
    }

    // MARK: Loading / saving

    private func load() {
        guard FileManager.default.fileExists(atPath: fileURL.path) else { return }
        guard let data = try? Data(contentsOf: fileURL),
              let payload = try? JSONDecoder().decode(LibraryPayload.self, from: data),
              Self.isValid(payload) else {
            unreadableExistingFile = true
            lastError = tr("library.loadFailed")
            return
        }
        pieces = payload.pieces
        favorites = payload.favorites
    }

    private func persist(_ payload: LibraryPayload) throws {
        guard !unreadableExistingFile else { throw LibraryStoreError.unreadable }
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.sortedKeys]
        try encoder.encode(payload).write(to: fileURL, options: .atomic)
    }

    private func currentPayload() -> LibraryPayload {
        LibraryPayload(pieces: pieces, favorites: favorites)
    }

    private static func isValid(_ payload: LibraryPayload) -> Bool {
        let ids = Set(payload.pieces.map { $0.id })
        guard ids.count == payload.pieces.count else { return false }
        guard Set(payload.favorites.map { $0.composerId }).count == payload.favorites.count else { return false }
        return payload.pieces.allSatisfy { piece in
            !piece.id.isEmpty
                && !piece.title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                && !piece.composer.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                && piece.createdAtMillis > 0
                && piece.notes.count <= 8_192
        }
    }

    // MARK: Repertoire

    var isEmpty: Bool { pieces.isEmpty }

    /// Resolves stored legacy identifiers through the v3 catalogue aliases at the boundary.
    /// Unknown IDs resolve to themselves, so personal rows are never bulk-rewritten or lost.
    func contains(workId: String, resolveWork: (String) -> String = { $0 }) -> Bool {
        let canonical = resolveWork(workId)
        return pieces.contains { piece in
            guard let linked = piece.catalogueWorkId else { return false }
            return resolveWork(linked) == canonical
        }
    }

    /// Mirrors Android `alreadyAdded`: a work is present when its catalogue ID is
    /// linked (directly or through a legacy alias), or when legacy rows share the
    /// normalized title and composer name.
    func contains(work: CatalogueWork, composerName: String, resolveWork: (String) -> String = { $0 }) -> Bool {
        let canonical = resolveWork(work.id)
        if pieces.contains(where: { piece in
            guard let linked = piece.catalogueWorkId else { return false }
            return resolveWork(linked) == canonical
        }) { return true }
        let title = CatalogueText.normalized(work.title)
        let composer = CatalogueText.normalized(composerName)
        return pieces.contains {
            $0.catalogueWorkId == nil
                && CatalogueText.normalized($0.title) == title
                && CatalogueText.normalized($0.composer) == composer
        }
    }

    func piece(forWorkId workId: String, resolveWork: (String) -> String = { $0 }) -> LibraryPiece? {
        let canonical = resolveWork(workId)
        return pieces.first { piece in
            guard let linked = piece.catalogueWorkId else { return false }
            return resolveWork(linked) == canonical
        }
    }

    func piece(id: String) -> LibraryPiece? {
        pieces.first { $0.id == id }
    }

    /// Adds a catalogue work to the repertoire. Returns `false` when it is already
    /// present or the write failed, and never modifies an existing piece.
    @discardableResult
    func add(work: CatalogueWork, composer: CatalogueComposer,
             resolveWork: (String) -> String = { $0 },
             resolveComposer: (String) -> String = { $0 }) -> Bool {
        guard !contains(work: work, composerName: composer.name, resolveWork: resolveWork) else {
            lastError = tr("library.alreadyAdded")
            return false
        }
        let piece = LibraryPiece(title: work.title,
                                 composer: composer.name,
                                 composerId: resolveComposer(composer.id),
                                 catalogueWorkId: resolveWork(work.id),
                                 status: .planned,
                                 difficulty: .intermediate,
                                 genre: "",
                                 era: composer.period)
        var next = pieces
        next.append(piece)
        do {
            try persist(LibraryPayload(pieces: next, favorites: favorites))
            pieces = next
            lastError = nil
            return true
        } catch {
            lastError = tr("library.saveFailed")
            return false
        }
    }

    /// Inserts a complete piece (custom entries and edited catalogue copies).
    @discardableResult
    func insert(_ piece: LibraryPiece) -> Bool {
        guard !piece.title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              !piece.composer.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            lastError = tr("library.titleRequired")
            return false
        }
        var next = pieces
        next.append(piece)
        do {
            try persist(LibraryPayload(pieces: next, favorites: favorites))
            pieces = next
            lastError = nil
            return true
        } catch {
            lastError = tr("library.saveFailed")
            return false
        }
    }

    @discardableResult
    func addCustom(title: String, composer: String) -> Bool {
        let trimmedTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let trimmedComposer = composer.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedTitle.isEmpty, !trimmedComposer.isEmpty else {
            lastError = tr("library.titleRequired")
            return false
        }
        var next = pieces
        next.append(LibraryPiece(title: trimmedTitle, composer: trimmedComposer))
        do {
            try persist(LibraryPayload(pieces: next, favorites: favorites))
            pieces = next
            lastError = nil
            return true
        } catch {
            lastError = tr("library.saveFailed")
            return false
        }
    }

    @discardableResult
    func update(_ piece: LibraryPiece) -> Bool {
        guard let index = pieces.firstIndex(where: { $0.id == piece.id }) else { return false }
        var next = pieces
        next[index] = piece
        do {
            try persist(LibraryPayload(pieces: next, favorites: favorites))
            pieces = next
            lastError = nil
            return true
        } catch {
            lastError = tr("library.saveFailed")
            return false
        }
    }

    /// Removing a piece never removes practice history; sessions keep their own
    /// snapshot of the piece title and remain in Activity.
    @discardableResult
    func remove(id: String) -> Bool {
        guard pieces.contains(where: { $0.id == id }) else { return false }
        let next = pieces.filter { $0.id != id }
        do {
            try persist(LibraryPayload(pieces: next, favorites: favorites))
            pieces = next
            lastError = nil
            return true
        } catch {
            lastError = tr("library.saveFailed")
            return false
        }
    }

    // MARK: Favourites

    func isFavorite(composerId: String, resolve: (String) -> String = { $0 }) -> Bool {
        let canonical = resolve(composerId)
        return favorites.contains { resolve($0.composerId) == canonical }
    }

    /// Existing favorites may hold a verified legacy composer ID; they resolve through the v3
    /// aliases for display. New favorites are stored with the canonical CID.
    func favoriteComposers(from catalogue: [CatalogueComposer], resolve: (String) -> String = { $0 }) -> [CatalogueComposer] {
        let byId = Dictionary(catalogue.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        return favorites.compactMap { favorite in byId[resolve(favorite.composerId)] }
    }

    @discardableResult
    func toggleFavorite(composerId: String, resolve: (String) -> String = { $0 }) -> Bool {
        let canonical = resolve(composerId)
        let exists = isFavorite(composerId: composerId, resolve: resolve)
        let next = exists
            ? favorites.filter { resolve($0.composerId) != canonical }
            : favorites + [StoredFavoriteComposer(composerId: canonical,
                                                  addedAtMillis: Int64(Date().timeIntervalSince1970 * 1_000))]
        do {
            try persist(LibraryPayload(pieces: pieces, favorites: next))
            favorites = next
            lastError = nil
            return !exists
        } catch {
            lastError = tr("library.saveFailed")
            return exists
        }
    }

    // MARK: Sorting

    func sortedPieces(_ sort: LibrarySort,
                      lastPracticed: [String: Int64] = [:]) -> [LibraryPiece] {
        switch sort {
        case .alphabetical:
            return pieces.sorted { CatalogueText.normalized($0.title) < CatalogueText.normalized($1.title) }
        case .composer:
            return pieces.sorted {
                let left = CatalogueText.normalized($0.composer)
                let right = CatalogueText.normalized($1.composer)
                return left == right ? CatalogueText.normalized($0.title) < CatalogueText.normalized($1.title) : left < right
            }
        case .recentlyAdded:
            return pieces.sorted { $0.createdAtMillis > $1.createdAtMillis }
        case .recentlyPracticed:
            return pieces.sorted {
                let left = lastPracticed[$0.id] ?? 0
                let right = lastPracticed[$1.id] ?? 0
                if left == right { return $0.createdAtMillis > $1.createdAtMillis }
                return left > right
            }
        }
    }

    // MARK: Backup

    func backupData() -> Data? {
        guard !unreadableExistingFile else { return nil }
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.sortedKeys]
        return try? encoder.encode(currentPayload())
    }

    /// Restores repertoire and favourites from an iOS library backup. Existing
    /// data is replaced only after the payload validates completely.
    @discardableResult
    func restoreBackup(_ data: Data) -> Bool {
        guard data.count <= 16 * 1_024 * 1_024,
              let payload = try? JSONDecoder().decode(LibraryPayload.self, from: data),
              Self.isValid(payload) else {
            lastError = tr("library.loadFailed")
            return false
        }
        do {
            let encoder = JSONEncoder()
            encoder.outputFormatting = [.sortedKeys]
            try encoder.encode(payload).write(to: fileURL, options: .atomic)
            unreadableExistingFile = false
            pieces = payload.pieces
            favorites = payload.favorites
            lastError = nil
            return true
        } catch {
            lastError = tr("library.saveFailed")
            return false
        }
    }
}
