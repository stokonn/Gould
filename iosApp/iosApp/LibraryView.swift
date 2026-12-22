import SwiftUI

/// Library tab: the personal repertoire and the bundled catalogue in one place,
/// matching Android's `RepertoireScreen` (My repertoire / Catalogue tabs).
struct LibraryView: View {
    enum Section: String, CaseIterable, Identifiable {
        case repertoire, catalogue
        var id: String { rawValue }
        var labelKey: String { "library.section.\(rawValue)" }
    }

    @EnvironmentObject private var catalogue: CatalogueStore
    @EnvironmentObject private var library: LibraryStore
    @EnvironmentObject private var activity: ActivityStore
    @Environment(\.journal) private var journal

    @State private var section: Section = .repertoire
    @State private var sort: LibrarySort = .alphabetical
    @State private var showEditor = false
    @State private var editingPiece: LibraryPiece?
    @State private var pendingDelete: LibraryPiece?

    private var lastPracticed: [String: Int64] { activity.lastPracticeByPiece() }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                Picker(tr("library.sectionLabel"), selection: $section) {
                    ForEach(Section.allCases) { item in
                        Text(tr(item.labelKey)).tag(item)
                    }
                }
                .pickerStyle(.segmented)
                .padding(.horizontal)
                .padding(.vertical, JournalSpace.small)

                if section == .repertoire {
                    repertoireContent
                } else {
                    CatalogueBrowserView()
                }
            }
            .background(journal.background)
            .navigationTitle(tr("tab.library"))
            .navigationBarTitleDisplayMode(.large)
            .navigationDestination(for: LibraryRoute.self) { route in
                LibraryDestinationView(route: route)
            }
            .toolbar {
                ToolbarItemGroup(placement: .topBarTrailing) {
                    if section == .repertoire {
                        Menu {
                            ForEach(LibrarySort.allCases) { option in
                                Button {
                                    sort = option
                                } label: {
                                    if sort == option {
                                        Label(tr(option.labelKey), systemImage: "checkmark")
                                    } else {
                                        Text(tr(option.labelKey))
                                    }
                                }
                            }
                        } label: {
                            Image(systemName: "arrow.up.arrow.down")
                                .frame(minWidth: 40, minHeight: 40)
                        }
                        .accessibilityLabel(tr("library.sort"))
                    }
                    Button {
                        editingPiece = nil
                        showEditor = true
                    } label: {
                        Image(systemName: "plus")
                            .frame(minWidth: 40, minHeight: 40)
                    }
                    .accessibilityLabel(tr("library.addPiece"))
                }
            }
            .task { await catalogue.loadIfNeeded() }
            .sheet(isPresented: $showEditor) {
                PieceEditorView(piece: nil) { piece in
                    library.insert(piece)
                }
            }
            .sheet(item: $editingPiece) { piece in
                PieceEditorView(piece: piece) { updated in
                    library.update(updated)
                }
            }
            .alert(tr("library.deleteTitle"), isPresented: Binding(
                get: { pendingDelete != nil },
                set: { if !$0 { pendingDelete = nil } }
            )) {
                Button(tr("library.delete"), role: .destructive) {
                    if let piece = pendingDelete { library.remove(id: piece.id) }
                    pendingDelete = nil
                }
                Button(tr("common.cancel"), role: .cancel) { pendingDelete = nil }
            } message: {
                Text(tr("library.deleteMessage"))
            }
        }
    }

    // MARK: Repertoire

    private var repertoireContent: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: JournalSpace.small) {
                if let error = library.lastError {
                    Text(error)
                        .journalFont(.bodySmall)
                        .foregroundStyle(journal.error)
                }

                let pieces = library.sortedPieces(sort, lastPracticed: lastPracticed)
                if pieces.isEmpty {
                    EmptyPanel(symbol: "books.vertical",
                               title: tr("library.emptyTitle"),
                               message: tr("library.emptyMessage"))
                    Button {
                        section = .catalogue
                    } label: {
                        Text(tr("library.browseCatalogue"))
                            .journalFont(.labelLarge)
                            .frame(maxWidth: .infinity, minHeight: 48)
                    }
                    .buttonStyle(.borderedProminent)
                } else {
                    ForEach(pieces) { piece in
                        NavigationLink(value: LibraryRoute.piece(piece.id)) {
                            RepertoireRow(piece: piece,
                                          practicedMinutes: activity.practice(forPieceId: piece.id).minutes)
                        }
                        .buttonStyle(.plain)
                        .contextMenu {
                            Button(tr("library.edit")) {
                                editingPiece = piece
                            }
                            Button(tr("library.delete"), role: .destructive) {
                                pendingDelete = piece
                            }
                        }
                    }
                }
            }
            .padding()
        }
        .scrollDismissesKeyboard(.interactively)
    }
}

private struct RepertoireRow: View {
    @EnvironmentObject private var library: LibraryStore
    @EnvironmentObject private var catalogue: CatalogueStore
    @Environment(\.journal) private var journal
    let piece: LibraryPiece
    let practicedMinutes: Int64

    private var composer: CatalogueComposer? {
        if let id = piece.composerId { return catalogue.composer(id: id) }
        return catalogue.composers.first { $0.name == piece.composer }
    }

    var body: some View {
        HStack(alignment: .top, spacing: JournalSpace.small) {
            if let workId = piece.catalogueWorkId {
                CompositionArtworkView(workId: catalogue.canonicalWorkId(workId) ?? workId, height: 64, width: 54)
            } else if let composer {
                ComposerPortraitView(composer: composer, width: 54, height: 64)
            } else {
                CatalogueImage(url: nil, symbol: "music.note")
                    .frame(width: 54, height: 64)
                    .clipShape(RoundedRectangle(cornerRadius: JournalRadius.small))
            }

            VStack(alignment: .leading, spacing: 4) {
                Text(piece.title)
                    .journalFont(.titleMedium)
                    .foregroundStyle(journal.onSurface)
                    .multilineTextAlignment(.leading)
                    .lineLimit(3)
                Text(piece.composer)
                    .journalFont(.bodyMedium)
                    .foregroundStyle(journal.onSurfaceVariant)
                HStack(spacing: 6) {
                    Text(tr(piece.status.labelKey))
                        .journalFont(.labelMedium)
                        .foregroundStyle(journal.primary)
                    if practicedMinutes > 0 {
                        Text("· \(minutesText(practicedMinutes))")
                            .journalFont(.labelMedium)
                            .foregroundStyle(journal.onSurfaceVariant)
                    }
                }
                ProgressView(value: piece.status.progress)
                    .tint(journal.primary)
            }
            Spacer(minLength: 0)
            Image(systemName: "chevron.right")
                .font(.caption)
                .foregroundStyle(journal.onSurfaceVariant)
                .padding(.top, 6)
        }
        .journalCard()
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(piece.title), \(piece.composer), \(tr(piece.status.labelKey))")
    }
}

// MARK: - Catalogue browser

struct CatalogueBrowserView: View {
    @EnvironmentObject private var catalogue: CatalogueStore
    @EnvironmentObject private var library: LibraryStore
    @Environment(\.journal) private var journal

    @State private var query = ""
    @State private var results = CatalogueSearchResults()
    @State private var searching = false
    @State private var searchError: String?
    @State private var showAllComposers = false

    private var tokens: [String] { CatalogueText.tokens(query) }
    private var isSearchingQuery: Bool { !tokens.isEmpty }
    private var queryTooShort: Bool { tokens.count > 0 && CatalogueText.normalized(query).count < 2 }

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: JournalSpace.medium) {
                searchField

                if catalogue.phase == .loading {
                    HStack(spacing: JournalSpace.small) {
                        ProgressView()
                        Text(tr("catalogue.loading"))
                            .journalFont(.bodySmall)
                            .foregroundStyle(journal.onSurfaceVariant)
                    }
                }

                if catalogue.phase == .failed {
                    EmptyPanel(symbol: "externaldrive.badge.exclamationmark",
                               title: tr("catalogue.error.title"),
                               message: catalogue.errorMessage ?? tr("catalogue.error.unavailable"))
                    Button(tr("catalogue.retry")) {
                        Task { await catalogue.loadIfNeeded() }
                    }
                    .buttonStyle(.bordered)
                }

                if catalogue.phase == .ready {
                    FavoriteComposerStrip(composers: library.favoriteComposers(from: catalogue.composers, resolve: { catalogue.canonicalComposerId($0) ?? $0 }))

                    if isSearchingQuery {
                        searchResults
                    } else {
                        composerDirectory
                    }
                }
            }
            .padding()
        }
        .scrollDismissesKeyboard(.interactively)
        .task(id: query) { await runSearch() }
        .task { await catalogue.loadIfNeeded() }
    }

    private var searchField: some View {
        HStack(spacing: JournalSpace.small) {
            Image(systemName: "magnifyingglass")
                .foregroundStyle(journal.onSurfaceVariant)
            TextField(tr("catalogue.searchPlaceholder"), text: $query)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .submitLabel(.search)
            if !query.isEmpty {
                Button {
                    query = ""
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .foregroundStyle(journal.onSurfaceVariant)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(tr("catalogue.clearSearch"))
            }
        }
        .padding(JournalSpace.small + 2)
        .background(journal.surfaceVariant, in: RoundedRectangle(cornerRadius: JournalRadius.small))
    }

    @ViewBuilder
    private var composerDirectory: some View {
        Text(tr("catalogue.allComposers").uppercased())
            .journalFont(.labelSmall)
            .foregroundStyle(journal.primary)
        Text(tr("catalogue.searchHint"))
            .journalFont(.bodySmall)
            .foregroundStyle(journal.onSurfaceVariant)

        let visible = showAllComposers ? catalogue.composers : Array(catalogue.composers.prefix(40))
        ForEach(visible) { composer in
            ComposerRow(composer: composer)
                .journalCard()
        }
        if catalogue.composers.count > 40 && !showAllComposers {
            Button(tr("catalogue.showAllComposers")) {
                showAllComposers = true
            }
            .frame(minHeight: 44)
        }
    }

    @ViewBuilder
    private var searchResults: some View {
        if searching {
            HStack(spacing: JournalSpace.small) {
                ProgressView()
                Text(tr("catalogue.searching"))
                    .journalFont(.bodySmall)
                    .foregroundStyle(journal.onSurfaceVariant)
            }
        }

        if let searchError {
            Text(searchError)
                .journalFont(.bodySmall)
                .foregroundStyle(journal.error)
        }

        if queryTooShort {
            Text(tr("catalogue.minimumQuery"))
                .journalFont(.bodyMedium)
                .foregroundStyle(journal.onSurfaceVariant)
        } else if !searching {
            if !results.composers.isEmpty {
                Text(tr("catalogue.composers").uppercased())
                    .journalFont(.labelSmall)
                    .foregroundStyle(journal.primary)
                ForEach(results.composers) { composer in
                    ComposerRow(composer: composer)
                        .journalCard()
                }
            }

            if !results.works.isEmpty {
                Text(tr("catalogue.works").uppercased())
                    .journalFont(.labelSmall)
                    .foregroundStyle(journal.primary)
                ForEach(results.works) { work in
                    let composer = catalogue.composer(id: work.composerId)
                    CatalogueWorkRow(work: work,
                                     composerName: composer?.name ?? "",
                                     isAdded: library.contains(work: work, composerName: composer?.name ?? "", resolveWork: { catalogue.canonicalWorkId($0) ?? $0 }),
                                     onAdd: {
                                         if let composer {
                                             _ = library.add(work: work, composer: composer,
                                                             resolveWork: { catalogue.canonicalWorkId($0) ?? $0 },
                                                             resolveComposer: { catalogue.canonicalComposerId($0) ?? $0 })
                                         }
                                     })
                        .journalCard()
                }
            }

            if !results.collections.isEmpty {
                Text(tr("catalogue.collections").uppercased())
                    .journalFont(.labelSmall)
                    .foregroundStyle(journal.primary)
                ForEach(results.collections) { collection in
                    NavigationLink(value: LibraryRoute.collection(collection.id)) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(collection.title)
                                .journalFont(.titleSmall)
                                .foregroundStyle(journal.onSurface)
                                .multilineTextAlignment(.leading)
                            if !collection.description.isEmpty {
                                Text(collection.description)
                                    .journalFont(.bodySmall)
                                    .foregroundStyle(journal.onSurfaceVariant)
                                    .lineLimit(2)
                                    .multilineTextAlignment(.leading)
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .journalCard()
                    }
                    .buttonStyle(.plain)
                }
            }

            if !results.movements.isEmpty {
                Text(tr("catalogue.movements").uppercased())
                    .journalFont(.labelSmall)
                    .foregroundStyle(journal.primary)
                ForEach(results.movements) { movement in
                    NavigationLink(value: LibraryRoute.work(movement.workId)) {
                        HStack(spacing: JournalSpace.small) {
                            Text("\(movement.position).")
                                .journalFont(.bodySmall)
                                .foregroundStyle(journal.onSurfaceVariant)
                                .frame(width: 28, alignment: .trailing)
                            Text(movement.title)
                                .journalFont(.bodyMedium)
                                .foregroundStyle(journal.onSurface)
                                .multilineTextAlignment(.leading)
                            Spacer(minLength: 0)
                            Image(systemName: "chevron.right")
                                .font(.caption)
                                .foregroundStyle(journal.onSurfaceVariant)
                        }
                        .journalCard()
                    }
                    .buttonStyle(.plain)
                }
            }

            if results.isEmpty && !queryTooShort {
                EmptyPanel(symbol: "magnifyingglass",
                           title: tr("catalogue.noMatches"),
                           message: tr("catalogue.noMatchesHint"))
            }
        }
    }

    private func runSearch() async {
        let value = query
        let normalized = CatalogueText.normalized(value)
        guard tokens.count > 0 else {
            results = CatalogueSearchResults()
            searching = false
            searchError = nil
            return
        }
        guard normalized.count >= 2 else {
            results = CatalogueSearchResults()
            searching = false
            searchError = nil
            return
        }
        searching = true
        searchError = nil
        // Same debounce as Android (≈350 ms) and cancellation of obsolete queries.
        do { try await Task.sleep(nanoseconds: 350_000_000) } catch { return }
        if value != query { return }
        do {
            let found = try await catalogue.search(value)
            if !Task.isCancelled && value == query {
                results = found
            }
        } catch {
            if value == query { searchError = error.localizedDescription }
        }
        if value == query { searching = false }
    }
}

// MARK: - Piece editor

struct PieceEditorView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.journal) private var journal
    let original: LibraryPiece?
    let onSave: (LibraryPiece) -> Bool

    @State private var title: String
    @State private var composer: String
    @State private var status: LibraryPiece.Status
    @State private var difficulty: LibraryPiece.Difficulty
    @State private var notes: String
    @State private var instrument: String
    @State private var genre: String
    @State private var era: String

    init(piece: LibraryPiece?, onSave: @escaping (LibraryPiece) -> Bool) {
        original = piece
        self.onSave = onSave
        _title = State(initialValue: piece?.title ?? "")
        _composer = State(initialValue: piece?.composer ?? "")
        _status = State(initialValue: piece?.status ?? .learning)
        _difficulty = State(initialValue: piece?.difficulty ?? .intermediate)
        _notes = State(initialValue: piece?.notes ?? "")
        _instrument = State(initialValue: piece?.instrument ?? "")
        _genre = State(initialValue: piece?.genre ?? "")
        _era = State(initialValue: piece?.era ?? "")
    }

    private var canSave: Bool {
        !title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            && !composer.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    var body: some View {
        NavigationStack {
            Form {
                Section(tr("library.editorDetails")) {
                    TextField(tr("library.titleLabel"), text: $title)
                    TextField(tr("library.composerLabel"), text: $composer)
                }
                Section(tr("library.editorProgress")) {
                    Picker(tr("library.statusLabel"), selection: $status) {
                        ForEach(LibraryPiece.Status.allCases) { item in
                            Text(tr(item.labelKey)).tag(item)
                        }
                    }
                    Picker(tr("library.difficultyLabel"), selection: $difficulty) {
                        ForEach(LibraryPiece.Difficulty.allCases) { item in
                            Text(tr(item.labelKey)).tag(item)
                        }
                    }
                }
                Section(tr("library.notesLabel")) {
                    TextEditor(text: $notes)
                        .frame(minHeight: 90)
                }
                Section(tr("library.metadataLabel")) {
                    TextField(tr("library.instrumentLabel"), text: $instrument)
                    TextField(tr("library.genreLabel"), text: $genre)
                    TextField(tr("library.eraLabel"), text: $era)
                }
            }
            .navigationTitle(tr(original == nil ? "library.newPiece" : "library.editPiece"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(tr("common.cancel")) { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(tr("common.save")) {
                        var piece = original ?? LibraryPiece(title: title, composer: composer)
                        piece.title = title.trimmingCharacters(in: .whitespacesAndNewlines)
                        piece.composer = composer.trimmingCharacters(in: .whitespacesAndNewlines)
                        piece.status = status
                        piece.difficulty = difficulty
                        piece.notes = notes
                        piece.instrument = instrument
                        piece.genre = genre
                        piece.era = era
                        if original == nil {
                            piece = LibraryPiece(id: piece.id,
                                                 title: piece.title,
                                                 composer: piece.composer,
                                                 composerId: piece.composerId,
                                                 catalogueWorkId: piece.catalogueWorkId,
                                                 status: status,
                                                 difficulty: difficulty,
                                                 notes: notes,
                                                 instrument: instrument,
                                                 genre: genre,
                                                 era: era)
                        }
                        if onSave(piece) { dismiss() }
                    }
                    .disabled(!canSave)
                }
            }
        }
    }
}
