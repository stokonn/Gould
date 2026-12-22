import SwiftUI
import ActivityDomain

// MARK: - Composer profile

/// Artist profile: hero portrait, favourite toggle, repertoire statistics,
/// the complete work list with filtering, and attribution for every asset.
struct ComposerDetailView: View {
    let composerId: String

    enum Tab: String, CaseIterable, Identifiable {
        case overview, works, about
        var id: String { rawValue }
        var labelKey: String { "composer.tab.\(rawValue)" }
    }

    enum WorkSort: String, CaseIterable, Identifiable {
        case az, za
        var id: String { rawValue }
        var labelKey: String { "composer.sort.\(rawValue)" }
    }

    @EnvironmentObject private var catalogue: CatalogueStore
    @EnvironmentObject private var library: LibraryStore
    @EnvironmentObject private var activity: ActivityStore
    @EnvironmentObject private var router: AppRouter
    @Environment(\.journal) private var journal

    @State private var works: [CatalogueWork] = []
    @State private var collections: [CatalogueCollection] = []
    @State private var workCount = 0
    @State private var loading = true
    @State private var tab: Tab = .overview
    @State private var query = ""
    @State private var sort: WorkSort = .az
    @State private var limit = 40
    @State private var notice: String?

    private var composer: CatalogueComposer? { catalogue.composer(id: composerId) }

    private var personalPieces: [LibraryPiece] {
        guard let composer else { return [] }
        return library.pieces.filter { piece in
            if let id = piece.composerId {
                return (catalogue.canonicalComposerId(id) ?? id) == composer.id
            }
            return piece.composer == composer.name
        }
    }

    private var practicedMinutes: Int64 {
        personalPieces.reduce(Int64(0)) { $0 + activity.practice(forPieceId: $1.id).minutes }
    }

    private var filteredWorks: [CatalogueWork] {
        let tokens = CatalogueText.tokens(query)
        let matched = tokens.isEmpty
            ? works
            : works.filter { work in
                let text = CatalogueText.normalized(work.title)
                return tokens.allSatisfy { text.contains($0) }
            }
        return sort == .az ? matched : Array(matched.reversed())
    }

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: JournalSpace.medium) {
                if let composer {
                    hero(composer)
                    tabPicker
                    switch tab {
                    case .overview:
                        overview(composer)
                    case .works:
                        worksSection(composer)
                    case .about:
                        aboutSection(composer)
                    }
                } else if catalogue.phase == .loading || loading {
                    HStack(spacing: JournalSpace.small) {
                        ProgressView()
                        Text(tr("catalogue.loading"))
                            .journalFont(.bodySmall)
                            .foregroundStyle(journal.onSurfaceVariant)
                    }
                } else {
                    EmptyPanel(symbol: "person.crop.circle.badge.questionmark",
                               title: tr("composer.unavailableTitle"),
                               message: tr("composer.unavailableMessage"))
                }

                if let notice {
                    Text(notice)
                        .journalFont(.bodySmall)
                        .foregroundStyle(journal.error)
                }
            }
            .padding()
        }
        .background(journal.background)
        .navigationTitle(composer?.name ?? tr("composer.title"))
        .navigationBarTitleDisplayMode(.inline)
        .task(id: composerId) { await load() }
    }

    private func load() async {
        await catalogue.loadIfNeeded()
        loading = true
        let canonicalId = catalogue.canonicalComposerId(composerId) ?? composerId
        works = await catalogue.works(for: canonicalId)
        collections = await catalogue.collections(for: canonicalId)
        workCount = await catalogue.workCount(for: canonicalId)
        loading = false
    }

    // MARK: Hero

    @ViewBuilder
    private func hero(_ composer: CatalogueComposer) -> some View {
        let resolveComposer = { (id: String) in catalogue.canonicalComposerId(id) ?? id }
        let favorite = library.isFavorite(composerId: composer.id, resolve: resolveComposer)
        if CatalogueAssets.portraitURL(composer.id) != nil {
            ZStack(alignment: .bottomLeading) {
                CatalogueImage(url: CatalogueAssets.portraitURL(composer.id), symbol: "person.crop.rectangle")
                    .frame(height: 250)
                LinearGradient(colors: [.clear, .black.opacity(0.75)],
                               startPoint: .center, endPoint: .bottom)
                VStack(alignment: .leading, spacing: 4) {
                    Text(composer.name)
                        .journalFont(.title2)
                        .foregroundStyle(.white)
                        .lineLimit(3)
                    Text([composer.period, composer.years].filter { !$0.isEmpty }.joined(separator: " · "))
                        .journalFont(.bodySmall)
                        .foregroundStyle(.white.opacity(0.9))
                    favoriteButton(composer, favorite: favorite, tint: .white)
                }
                .padding(JournalSpace.medium)
            }
            .frame(height: 250)
            .clipShape(RoundedRectangle(cornerRadius: JournalRadius.large))
            .accessibilityElement(children: .contain)
        } else {
            HStack(alignment: .top, spacing: JournalSpace.medium) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(composer.name)
                        .journalFont(.title2)
                        .lineLimit(3)
                    Text([composer.period, composer.years].filter { !$0.isEmpty }.joined(separator: " · "))
                        .journalFont(.bodySmall)
                        .foregroundStyle(journal.onSurfaceVariant)
                    favoriteButton(composer, favorite: favorite, tint: nil)
                }
                Spacer(minLength: 0)
                Image(systemName: "person.crop.rectangle")
                    .font(.system(size: 56))
                    .foregroundStyle(journal.primary.opacity(0.4))
            }
            .journalCard()
        }
    }

    private func favoriteButton(_ composer: CatalogueComposer, favorite: Bool, tint: Color?) -> some View {
        Button {
            library.toggleFavorite(composerId: composer.id, resolve: { catalogue.canonicalComposerId($0) ?? $0 })
        } label: {
            Label(tr(favorite ? "catalogue.unpinComposer" : "catalogue.pinComposer", composer.name),
                  systemImage: favorite ? "star.fill" : "star")
                .journalFont(.labelLarge)
                .foregroundStyle(tint ?? journal.primary)
                .frame(minHeight: 44)
        }
        .buttonStyle(.plain)
    }

    private var tabPicker: some View {
        Picker(tr("composer.tabPicker"), selection: $tab) {
            ForEach(Tab.allCases) { item in
                Text(tr(item.labelKey)).tag(item)
            }
        }
        .pickerStyle(.segmented)
    }

    // MARK: Overview

    private func overview(_ composer: CatalogueComposer) -> some View {
        let readyCount = personalPieces.filter { $0.status == .ready }.count
        return VStack(alignment: .leading, spacing: JournalSpace.medium) {
        HStack(alignment: .top, spacing: JournalSpace.medium) {
            statistic("\(max(workCount, works.count))", tr("composer.cataloguedWorks"))
            statistic("\(personalPieces.count)", tr("composer.inRepertoire"))
            statistic("\(readyCount)", tr("composer.mastered"))
        }
        Text(minutesText(practicedMinutes))
            .journalFont(.labelLarge)
            .foregroundStyle(journal.primary)

        JournalSectionTitle(text: tr("composer.lifeInMusic"))
        if composer.biography.isEmpty {
            Text(tr("composer.biographyUnavailable"))
                .journalFont(.bodyMedium)
                .foregroundStyle(journal.onSurfaceVariant)
        } else {
            Text(composer.biography)
                .journalFont(.bodyMedium)
                .foregroundStyle(journal.onSurface)
        }
        if !composer.essentials.isEmpty {
            VStack(alignment: .leading, spacing: 4) {
                ForEach(composer.essentials, id: \.self) { fact in
                    HStack(alignment: .top) {
                        Text(fact.label)
                            .journalFont(.bodySmall)
                            .foregroundStyle(journal.onSurfaceVariant)
                            .frame(width: 100, alignment: .leading)
                        Text(fact.value)
                            .journalFont(.bodyMedium)
                        Spacer(minLength: 0)
                    }
                }
            }
            .journalCard()
        }
        if !collections.isEmpty {
            Text((composer.collectionsSubtitle.isEmpty ? tr("catalogue.collections") : composer.collectionsSubtitle).uppercased())
                .journalFont(.labelSmall)
                .foregroundStyle(journal.primary)
            ForEach(collections) { collection in
                NavigationLink(value: LibraryRoute.collection(collection.id)) {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(collection.title)
                                .journalFont(.titleSmall)
                                .foregroundStyle(journal.onSurface)
                                .multilineTextAlignment(.leading)
                            if !collection.description.isEmpty {
                                Text(collection.description)
                                    .journalFont(.bodySmall)
                                    .foregroundStyle(journal.onSurfaceVariant)
                                    .lineLimit(3)
                                    .multilineTextAlignment(.leading)
                            }
                        }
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

        if !personalPieces.isEmpty {
            Text(tr("composer.fromYourRepertoire").uppercased())
                .journalFont(.labelSmall)
                .foregroundStyle(journal.primary)
            ForEach(personalPieces.prefix(4)) { piece in
                NavigationLink(value: LibraryRoute.piece(piece.id)) {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(piece.title)
                                .journalFont(.titleSmall)
                                .foregroundStyle(journal.onSurface)
                                .lineLimit(2)
                                .multilineTextAlignment(.leading)
                            Text(tr(piece.status.labelKey))
                                .journalFont(.bodySmall)
                                .foregroundStyle(journal.primary)
                        }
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

        if !works.isEmpty {
            JournalSectionTitle(text: tr("composer.worksPreview"))
            ForEach(Array(works.prefix(4))) { work in
                CatalogueWorkRow(work: work,
                                 composerName: composer.name,
                                 isAdded: library.contains(work: work, composerName: composer.name, resolveWork: { catalogue.canonicalWorkId($0) ?? $0 }),
                                 onAdd: { add(work, composer) })
                    .journalCard()
            }
            Button(tr("composer.exploreAllWorks", works.count)) {
                tab = .works
            }
            .frame(minHeight: 44)
        }
        }
    }

    private func statistic(_ value: String, _ label: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(value)
                .journalFont(.titleMedium)
                .monospacedDigit()
                .foregroundStyle(journal.primary)
            Text(label)
                .journalFont(.bodySmall)
                .foregroundStyle(journal.onSurfaceVariant)
                .lineLimit(2)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
    }

    // MARK: Works

    @ViewBuilder
    private func worksSection(_ composer: CatalogueComposer) -> some View {
        HStack(spacing: JournalSpace.small) {
            Image(systemName: "magnifyingglass")
                .foregroundStyle(journal.onSurfaceVariant)
            TextField(tr("composer.findWork"), text: $query)
                .autocorrectionDisabled()
            if !query.isEmpty {
                Button {
                    query = ""
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .foregroundStyle(journal.onSurfaceVariant)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(JournalSpace.small + 2)
        .background(journal.surfaceVariant, in: RoundedRectangle(cornerRadius: JournalRadius.small))

        Picker(tr("composer.sortLabel"), selection: $sort) {
            ForEach(WorkSort.allCases) { item in
                Text(tr(item.labelKey)).tag(item)
            }
        }
        .pickerStyle(.segmented)
        .onChange(of: sort) { _, _ in limit = 40 }
        .onChange(of: query) { _, _ in limit = 40 }

        if loading {
            ProgressView().frame(maxWidth: .infinity)
        } else if filteredWorks.isEmpty {
            Text(tr("composer.noWorksMatch"))
                .journalFont(.bodyMedium)
                .foregroundStyle(journal.onSurfaceVariant)
        } else {
            ForEach(Array(filteredWorks.prefix(limit))) { work in
                CatalogueWorkRow(work: work,
                                 composerName: composer.name,
                                 isAdded: library.contains(work: work, composerName: composer.name, resolveWork: { catalogue.canonicalWorkId($0) ?? $0 }),
                                 onAdd: { add(work, composer) })
                    .journalCard()
            }
            if filteredWorks.count > limit {
                Button(tr("composer.showMoreWorks", filteredWorks.count - limit)) {
                    limit += 40
                }
                .frame(minHeight: 44)
            }
        }
    }

    // MARK: About

    @ViewBuilder
    private func aboutSection(_ composer: CatalogueComposer) -> some View {
        JournalSectionTitle(text: tr("composer.historicalDetails"))
        VStack(alignment: .leading, spacing: 6) {
            detailLine(tr("composer.period"), composer.period)
            detailLine(tr("composer.born"), composer.birth)
            detailLine(tr("composer.died"), composer.death)
        }
        .journalCard()

        JournalSectionTitle(text: tr("composer.sources"))
        VStack(alignment: .leading, spacing: JournalSpace.small) {
            Text(tr("composer.catalogueNote"))
                .journalFont(.bodySmall)
                .foregroundStyle(journal.onSurfaceVariant)
            PortraitCreditView(composerId: composer.id)
        }
        .journalCard()
    }

    private func detailLine(_ label: String, _ value: String) -> some View {
        HStack(alignment: .top) {
            Text(label)
                .journalFont(.bodySmall)
                .foregroundStyle(journal.onSurfaceVariant)
                .frame(width: 100, alignment: .leading)
            Text(value.isEmpty ? tr("composer.notSupplied") : value)
                .journalFont(.bodyMedium)
            Spacer(minLength: 0)
        }
    }

    private func add(_ work: CatalogueWork, _ composer: CatalogueComposer) {
        notice = library.add(work: work, composer: composer,
                             resolveWork: { catalogue.canonicalWorkId($0) ?? $0 },
                             resolveComposer: { catalogue.canonicalComposerId($0) ?? $0 })
            ? tr("catalogue.addedToRepertoire")
            : tr("catalogue.alreadyInRepertoire")
    }
}

// MARK: - Composition detail

struct CompositionDetailView: View {
    let workId: String

    @EnvironmentObject private var catalogue: CatalogueStore
    @EnvironmentObject private var library: LibraryStore
    @EnvironmentObject private var activity: ActivityStore
    @EnvironmentObject private var router: AppRouter
    @Environment(\.journal) private var journal

    @State private var work: CatalogueWork?
    @State private var movements: [CatalogueMovement] = []
    @State private var loading = true
    @State private var notice: String?

    private var composer: CatalogueComposer? {
        guard let work else { return nil }
        return catalogue.composer(id: work.composerId)
    }

    private var piece: LibraryPiece? {
        library.piece(forWorkId: work?.id ?? workId, resolveWork: { catalogue.canonicalWorkId($0) ?? $0 })
    }

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: JournalSpace.medium) {
                if let work {
                    CatalogueImage(url: CatalogueAssets.artworkURL(work.id), symbol: "music.note.list")
                        .frame(height: 200)
                        .clipShape(RoundedRectangle(cornerRadius: JournalRadius.large))

                    VStack(alignment: .leading, spacing: 4) {
                        Text(work.title)
                            .journalFont(.title2)
                            .multilineTextAlignment(.leading)
                        if let composer {
                            NavigationLink(value: LibraryRoute.composer(composer.id)) {
                                Text(composer.name)
                                    .journalFont(.titleMedium)
                                    .foregroundStyle(journal.primary)
                            }
                            .buttonStyle(.plain)
                        }
                        let details = [work.workType, work.form, work.catalog, work.musicalKey, work.published]
                            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                            .filter { !$0.isEmpty }
                        if !details.isEmpty {
                            Text(Array(Set(details)).sorted().joined(separator: " · "))
                                .journalFont(.bodySmall)
                                .foregroundStyle(journal.onSurfaceVariant)
                        }
                        if work.identifiers.count > 1 {
                            Text(work.identifiers.joined(separator: " · "))
                                .journalFont(.bodySmall)
                                .foregroundStyle(journal.onSurfaceVariant)
                        }
                    }

                    actionBlock(work)

                    if !work.compositionText.isEmpty || !work.editorialNote.isEmpty {
                        VStack(alignment: .leading, spacing: 6) {
                            if !work.compositionText.isEmpty {
                                Text(work.compositionText)
                                    .journalFont(.bodyMedium)
                            }
                            if !work.editorialNote.isEmpty {
                                Text(work.editorialNote)
                                    .journalFont(.bodySmall)
                                    .foregroundStyle(journal.onSurfaceVariant)
                            }
                            if !work.instrumentation.isEmpty {
                                Text(work.instrumentation)
                                    .journalFont(.bodySmall)
                                    .foregroundStyle(journal.onSurfaceVariant)
                            }
                        }
                        .journalCard()
                    }

                    if !movements.isEmpty {
                        VStack(alignment: .leading, spacing: 6) {
                            Text(tr("catalogue.movements"))
                                .journalFont(.titleMedium)
                            ForEach(movements) { movement in
                                HStack(alignment: .top, spacing: JournalSpace.small) {
                                    Text("\(movement.position).")
                                        .journalFont(.bodySmall)
                                        .foregroundStyle(journal.onSurfaceVariant)
                                        .frame(width: 26, alignment: .trailing)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(movement.title)
                                            .journalFont(.bodyMedium)
                                            .foregroundStyle(journal.onSurface)
                                        if !movement.musicalKey.isEmpty {
                                            Text(movement.musicalKey)
                                                .journalFont(.bodySmall)
                                                .foregroundStyle(journal.onSurfaceVariant)
                                        }
                                    }
                                    Spacer(minLength: 0)
                                }
                            }
                        }
                        .journalCard()
                    }

                    if let piece {
                        practiceSummary(piece)
                        if !piece.notes.isEmpty {
                            Text(piece.notes)
                                .journalFont(.bodyMedium)
                        }
                        sessionSection(piece)
                    }

                    VStack(alignment: .leading, spacing: JournalSpace.small) {
                        Text(tr("composer.sources"))
                            .journalFont(.titleMedium)
                        SourceLinkRow(label: tr("composer.musicBrainz"),
                                      urlString: work.musicBrainzURL?.absoluteString ?? "")
                        if let credit = CatalogueAssets.artworkCredit(work.id) {
                            if let creditText = credit.credit, !creditText.isEmpty {
                                Text(creditText)
                                    .journalFont(.bodySmall)
                                    .foregroundStyle(journal.onSurfaceVariant)
                            }
                            if let license = credit.license, !license.isEmpty {
                                if let url = credit.licenseUrl, !url.isEmpty {
                                    SourceLinkRow(label: license, urlString: url)
                                } else {
                                    Text(license)
                                        .journalFont(.bodySmall)
                                        .foregroundStyle(journal.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    .journalCard()
                } else if loading || catalogue.phase == .loading {
                    HStack(spacing: JournalSpace.small) {
                        ProgressView()
                        Text(tr("catalogue.loading"))
                            .journalFont(.bodySmall)
                            .foregroundStyle(journal.onSurfaceVariant)
                    }
                } else {
                    EmptyPanel(symbol: "music.note.list",
                               title: tr("composition.unavailableTitle"),
                               message: tr("composition.unavailableMessage"))
                }

                if let notice {
                    Text(notice)
                        .journalFont(.bodySmall)
                        .foregroundStyle(journal.error)
                }
            }
            .padding()
        }
        .background(journal.background)
        .navigationTitle(tr("composition.title"))
        .navigationBarTitleDisplayMode(.inline)
        .task(id: workId) { await load() }
    }

    private func load() async {
        await catalogue.loadIfNeeded()
        loading = true
        let loadedWork = await catalogue.work(id: workId)
        work = loadedWork
        if let loadedWork {
            movements = await catalogue.movements(for: loadedWork.id)
        } else {
            movements = []
        }
        loading = false
    }

    @ViewBuilder
    private func actionBlock(_ work: CatalogueWork) -> some View {
        if let piece {
            VStack(alignment: .leading, spacing: 6) {
                Text(tr(piece.status.labelKey))
                    .journalFont(.labelLarge)
                    .foregroundStyle(journal.primary)
                Button {
                    router.openPractice(for: piece, activity: activity)
                } label: {
                    Text(tr("composition.selectInPractice"))
                        .frame(maxWidth: .infinity, minHeight: 48)
                }
                .buttonStyle(.borderedProminent)
                NavigationLink(value: LibraryRoute.piece(piece.id)) {
                    Text(tr("composition.openRepertoireEntry"))
                        .frame(maxWidth: .infinity, minHeight: 44)
                }
                .buttonStyle(.bordered)
            }
        } else if let composer {
            let added = library.contains(work: work, composerName: composer.name, resolveWork: { catalogue.canonicalWorkId($0) ?? $0 })
            VStack(alignment: .leading, spacing: 6) {
                Button {
                    notice = library.add(work: work, composer: composer,
                                         resolveWork: { catalogue.canonicalWorkId($0) ?? $0 },
                                         resolveComposer: { catalogue.canonicalComposerId($0) ?? $0 })
                        ? tr("catalogue.addedToRepertoire")
                        : tr("catalogue.alreadyInRepertoire")
                } label: {
                    Text(tr(added ? "catalogue.alreadyInRepertoire" : "catalogue.addToRepertoire"))
                        .frame(maxWidth: .infinity, minHeight: 48)
                }
                .buttonStyle(.borderedProminent)
                .disabled(added)
                Text(tr("composition.duplicateNote"))
                    .journalFont(.bodySmall)
                    .foregroundStyle(journal.onSurfaceVariant)
            }
        }
    }

    private func practiceSummary(_ piece: LibraryPiece) -> some View {
        let stats = activity.practice(forPieceId: piece.id)
        return HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(tr("composition.myPractice"))
                    .journalFont(.titleSmall)
                Text("\(minutesText(stats.minutes)) · \(tr("catalogue.sessionsCount", stats.sessions))")
                    .journalFont(.bodySmall)
                    .foregroundStyle(journal.primary)
                if let last = stats.lastCompletedAtMillis {
                    Text(formattedDate(dateFromMillis(last), dateStyle: .medium, timeStyle: .short))
                        .journalFont(.bodySmall)
                        .foregroundStyle(journal.onSurfaceVariant)
                }
            }
            Spacer(minLength: 0)
        }
        .journalCard()
    }

    @ViewBuilder
    private func sessionSection(_ piece: LibraryPiece) -> some View {
        let sessions = activity.sessions(forPieceId: piece.id)
        if !sessions.isEmpty {
            JournalSectionTitle(text: tr("composition.history"))
            ForEach(sessions.prefix(5)) { session in
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(formattedDate(EpochDay.date(session.epochDay)))
                            .journalFont(.titleSmall)
                        Text(tr("composition.sessionSource"))
                            .journalFont(.bodySmall)
                            .foregroundStyle(journal.onSurfaceVariant)
                    }
                    Spacer()
                    Text(practiceDurationText(session.durationMillis))
                        .journalFont(.labelLarge)
                        .foregroundStyle(journal.primary)
                        .monospacedDigit()
                }
                .journalCard()
            }
        }
    }
}

// MARK: - Repertoire piece detail

struct PieceDetailView: View {
    let pieceId: String

    @EnvironmentObject private var library: LibraryStore
    @EnvironmentObject private var activity: ActivityStore
    @EnvironmentObject private var catalogue: CatalogueStore
    @EnvironmentObject private var router: AppRouter
    @Environment(\.journal) private var journal
    @Environment(\.dismiss) private var dismiss

    @State private var editing = false
    @State private var confirmDelete = false

    private var piece: LibraryPiece? { library.piece(id: pieceId) }

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: JournalSpace.medium) {
                if let piece {
                    header(piece)
                    actions(piece)
                    progressSection(piece)
                    practiceStats(piece)
                    if !piece.notes.isEmpty {
                        VStack(alignment: .leading, spacing: 6) {
                            Text(tr("library.notesLabel"))
                                .journalFont(.titleSmall)
                            Text(piece.notes)
                                .journalFont(.bodyMedium)
                        }
                        .journalCard()
                    }
                    metadata(piece)
                    sessionSection(piece)
                    if let composerId = catalogue.canonicalComposerId(piece.composerId) {
                        NavigationLink(value: LibraryRoute.composer(composerId)) {
                            Text(tr("composition.openComposer"))
                                .frame(maxWidth: .infinity, minHeight: 44)
                        }
                        .buttonStyle(.bordered)
                    }
                } else {
                    EmptyPanel(symbol: "books.vertical",
                               title: tr("library.pieceUnavailable"),
                               message: tr("library.pieceUnavailableMessage"))
                }
            }
            .padding()
        }
        .background(journal.background)
        .navigationTitle(piece?.title ?? tr("library.pieceTitle"))
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Menu {
                    Button(tr("library.edit")) { editing = true }
                    Button(tr("library.delete"), role: .destructive) { confirmDelete = true }
                } label: {
                    Image(systemName: "ellipsis.circle")
                        .frame(minWidth: 40, minHeight: 40)
                }
                .accessibilityLabel(tr("library.pieceActions"))
            }
        }
        .sheet(isPresented: $editing) {
            if let piece {
                PieceEditorView(piece: piece) { updated in
                    library.update(updated)
                }
            }
        }
        .alert(tr("library.deleteTitle"), isPresented: $confirmDelete) {
            Button(tr("library.delete"), role: .destructive) {
                library.remove(id: pieceId)
                dismiss()
            }
            Button(tr("common.cancel"), role: .cancel) {}
        } message: {
            Text(tr("library.deleteMessage"))
        }
    }

    @ViewBuilder
    private func header(_ piece: LibraryPiece) -> some View {
        if let workId = piece.catalogueWorkId {
            CatalogueImage(url: CatalogueAssets.artworkURL(catalogue.canonicalWorkId(workId) ?? workId), symbol: "music.note.list")
                .frame(height: 200)
                .clipShape(RoundedRectangle(cornerRadius: JournalRadius.large))
        } else if let composerId = piece.composerId,
                  let composer = catalogue.composer(id: composerId) {
            ComposerPortraitView(composer: composer, width: 120, height: 150)
        }
        VStack(alignment: .leading, spacing: 4) {
            Text(piece.title)
                .journalFont(.title2)
                .multilineTextAlignment(.leading)
            Text(piece.composer)
                .journalFont(.titleMedium)
                .foregroundStyle(journal.primary)
        }
    }

    private func actions(_ piece: LibraryPiece) -> some View {
        VStack(spacing: JournalSpace.small) {
            Button {
                router.openPractice(for: piece, activity: activity)
            } label: {
                Text(tr("composition.selectInPractice"))
                    .frame(maxWidth: .infinity, minHeight: 48)
            }
            .buttonStyle(.borderedProminent)
            if let notice = router.notice {
                Text(notice)
                    .journalFont(.bodySmall)
                    .foregroundStyle(journal.error)
            }
        }
    }

    private func progressSection(_ piece: LibraryPiece) -> some View {
        let binding = Binding<LibraryPiece.Status>(
            get: { library.piece(id: pieceId)?.status ?? piece.status },
            set: { newValue in
                guard var current = library.piece(id: pieceId) else { return }
                current.status = newValue
                library.update(current)
            }
        )
        return VStack(alignment: .leading, spacing: JournalSpace.small) {
            Text(tr("library.learningStage"))
                .journalFont(.labelSmall)
                .foregroundStyle(journal.primary)
            Picker(tr("library.statusLabel"), selection: binding) {
                ForEach(LibraryPiece.Status.allCases) { status in
                    Text(tr(status.labelKey)).tag(status)
                }
            }
            .pickerStyle(.segmented)
            ProgressView(value: binding.wrappedValue.progress)
                .tint(journal.primary)
            Text(tr("library.difficultyFormat", tr(piece.difficulty.labelKey)))
                .journalFont(.bodySmall)
                .foregroundStyle(journal.onSurfaceVariant)
        }
        .journalCard()
    }

    private func practiceStats(_ piece: LibraryPiece) -> some View {
        let stats = activity.practice(forPieceId: piece.id)
        return HStack(spacing: JournalSpace.medium) {
            VStack(alignment: .leading, spacing: 2) {
                Text(minutesText(stats.minutes))
                    .journalFont(.titleMedium)
                    .monospacedDigit()
                Text(tr("library.practicedTime"))
                    .journalFont(.caption)
                    .foregroundStyle(journal.onSurfaceVariant)
            }
            VStack(alignment: .leading, spacing: 2) {
                Text("\(stats.sessions)")
                    .journalFont(.titleMedium)
                    .monospacedDigit()
                Text(tr("library.sessions"))
                    .journalFont(.caption)
                    .foregroundStyle(journal.onSurfaceVariant)
            }
            Spacer(minLength: 0)
            if let last = stats.lastCompletedAtMillis {
                Text(formattedDate(dateFromMillis(last), dateStyle: .medium, timeStyle: .none))
                    .journalFont(.bodySmall)
                    .foregroundStyle(journal.onSurfaceVariant)
            }
        }
        .journalCard()
    }

    @ViewBuilder
    private func metadata(_ piece: LibraryPiece) -> some View {
        let rows: [(String, String)] = [
            (tr("library.instrumentLabel"), piece.instrument),
            (tr("library.genreLabel"), piece.genre),
            (tr("library.eraLabel"), piece.era)
        ].filter { !$0.1.isEmpty }
        if !rows.isEmpty {
            VStack(alignment: .leading, spacing: 4) {
                ForEach(rows.indices, id: \.self) { index in
                    HStack(alignment: .top) {
                        Text(rows[index].0)
                            .journalFont(.bodySmall)
                            .foregroundStyle(journal.onSurfaceVariant)
                            .frame(width: 100, alignment: .leading)
                        Text(rows[index].1)
                            .journalFont(.bodyMedium)
                        Spacer(minLength: 0)
                    }
                }
            }
            .journalCard()
        }
    }

    @ViewBuilder
    private func sessionSection(_ piece: LibraryPiece) -> some View {
        let sessions = activity.sessions(forPieceId: piece.id)
        if !sessions.isEmpty {
            JournalSectionTitle(text: tr("composition.history"))
            ForEach(sessions.prefix(8)) { session in
                HStack {
                    Text(formattedDate(EpochDay.date(session.epochDay)))
                        .journalFont(.titleSmall)
                    Spacer()
                    Text(practiceDurationText(session.durationMillis))
                        .journalFont(.labelLarge)
                        .foregroundStyle(journal.primary)
                        .monospacedDigit()
                }
                .journalCard()
            }
        }
    }
}
