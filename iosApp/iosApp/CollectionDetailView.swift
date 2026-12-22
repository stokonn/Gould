import SwiftUI

/// A curated collection from Gould Catalogue 2.0 (for example a notebook, cycle or opus group).
/// Entries link to canonical works; the collection identity is the shared Gould CID.
struct CollectionDetailView: View {
    let collectionId: String

    @EnvironmentObject private var catalogue: CatalogueStore
    @EnvironmentObject private var library: LibraryStore
    @Environment(\.journal) private var journal

    @State private var collection: CatalogueCollection?
    @State private var loading = true

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: JournalSpace.medium) {
                if let collection {
                    VStack(alignment: .leading, spacing: 6) {
                        Text(collection.title)
                            .journalFont(.title2)
                            .multilineTextAlignment(.leading)
                        let facts = [
                            collection.year.map { String($0) } ?? "",
                            collection.manuscript,
                            collection.sourceLabel
                        ].filter { !$0.isEmpty }
                        if !facts.isEmpty {
                            Text(facts.joined(separator: " · "))
                                .journalFont(.bodySmall)
                                .foregroundStyle(journal.onSurfaceVariant)
                        }
                        if !collection.description.isEmpty {
                            Text(collection.description)
                                .journalFont(.bodyMedium)
                                .foregroundStyle(journal.onSurface)
                        }
                    }
                    .journalCard()

                    if !collection.entries.isEmpty {
                        Text(tr("catalogue.entries").uppercased())
                            .journalFont(.labelSmall)
                            .foregroundStyle(journal.primary)
                        ForEach(collection.entries) { entry in
                            if let workId = entry.workId {
                                NavigationLink(value: LibraryRoute.work(workId)) {
                                    entryRow(entry)
                                }
                                .buttonStyle(.plain)
                            } else {
                                entryRow(entry)
                            }
                        }
                    }
                } else if loading || catalogue.phase == .loading {
                    HStack(spacing: JournalSpace.small) {
                        ProgressView()
                        Text(tr("catalogue.loading"))
                            .journalFont(.bodySmall)
                            .foregroundStyle(journal.onSurfaceVariant)
                    }
                } else {
                    EmptyPanel(symbol: "books.vertical",
                               title: tr("catalogue.noMatches"),
                               message: tr("catalogue.noMatchesHint"))
                }
            }
            .padding()
        }
        .background(journal.background)
        .navigationTitle(navigationTitle)
        .navigationBarTitleDisplayMode(.inline)
        .task(id: collectionId) {
            await catalogue.loadIfNeeded()
            loading = true
            collection = await catalogue.collection(id: collectionId)
            loading = false
        }
    }

    private var navigationTitle: String {
        if let collection, !collection.shortTitle.isEmpty { return collection.shortTitle }
        return tr("catalogue.collections")
    }

    private func entryRow(_ entry: CatalogueCollectionEntry) -> some View {
        HStack(alignment: .top, spacing: JournalSpace.small) {
            Text(entry.number.map { String($0) } ?? "\(entry.position).")
                .journalFont(.bodySmall)
                .foregroundStyle(journal.onSurfaceVariant)
                .frame(width: 32, alignment: .trailing)
            VStack(alignment: .leading, spacing: 2) {
                Text(entry.title)
                    .journalFont(.titleSmall)
                    .foregroundStyle(journal.onSurface)
                    .multilineTextAlignment(.leading)
                let line = [entry.composer, entry.catalog].filter { !$0.isEmpty }.joined(separator: " · ")
                if !line.isEmpty {
                    Text(line)
                        .journalFont(.bodySmall)
                        .foregroundStyle(journal.onSurfaceVariant)
                }
            }
            Spacer(minLength: 0)
            if entry.workId != nil {
                Image(systemName: "chevron.right")
                    .font(.caption)
                    .foregroundStyle(journal.onSurfaceVariant)
                    .padding(.top, 4)
            }
        }
        .journalCard()
    }
}
