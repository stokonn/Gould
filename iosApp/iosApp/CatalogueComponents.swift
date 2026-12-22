import SwiftUI
import UIKit

// MARK: - Routes

/// Every catalogue and repertoire destination. Routes carry Gould CIDs (or a
/// legacy identifier resolved through the v3 alias table), never display names,
/// so two composers with the same name stay distinct.
enum LibraryRoute: Hashable {
    case composer(String)
    case work(String)
    case collection(String)
    case piece(String)
}

struct LibraryDestinationView: View {
    let route: LibraryRoute

    var body: some View {
        switch route {
        case .composer(let id):
            ComposerDetailView(composerId: id)
        case .work(let id):
            CompositionDetailView(workId: id)
        case .collection(let id):
            CollectionDetailView(collectionId: id)
        case .piece(let id):
            PieceDetailView(pieceId: id)
        }
    }
}

// MARK: - Image loading

final class CatalogueImageCache {
    static let shared = CatalogueImageCache()
    private let cache = NSCache<NSURL, UIImage>()

    private init() {
        cache.countLimit = 240
    }

    func image(for url: URL) -> UIImage? {
        cache.object(forKey: url as NSURL)
    }

    func store(_ image: UIImage, for url: URL) {
        cache.setObject(image, forKey: url as NSURL)
    }
}

/// Loads a bundled portrait or artwork off the main thread and keeps decoded
/// images in an in-memory cache. Bundled assets only — nothing is downloaded.
struct CatalogueImage: View {
    let url: URL?
    var symbol: String = "music.note"

    @Environment(\.journal) private var journal
    @State private var image: UIImage?

    var body: some View {
        Group {
            if let image {
                Image(uiImage: image)
                    .resizable()
                    .scaledToFill()
            } else {
                ZStack {
                    journal.surfaceVariant
                    Image(systemName: symbol)
                        .font(.title3)
                        .foregroundStyle(journal.onSurfaceVariant.opacity(0.7))
                }
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .clipped()
        .task(id: url) {
            guard let url else {
                image = nil
                return
            }
            if let cached = CatalogueImageCache.shared.image(for: url) {
                image = cached
                return
            }
            let loaded = await Task.detached(priority: .utility) {
                UIImage(contentsOfFile: url.path)
            }.value
            if let loaded {
                CatalogueImageCache.shared.store(loaded, for: url)
            }
            image = loaded
        }
        .accessibilityHidden(true)
    }
}

struct ComposerPortraitView: View {
    let composer: CatalogueComposer
    var width: CGFloat = 56
    var height: CGFloat = 72

    var body: some View {
        CatalogueImage(url: CatalogueAssets.portraitURL(composer.id), symbol: "person.crop.rectangle")
            .frame(width: width, height: height)
            .clipShape(RoundedRectangle(cornerRadius: JournalRadius.small))
    }
}

struct CompositionArtworkView: View {
    let workId: String
    var height: CGFloat = 56
    var width: CGFloat = 76

    var body: some View {
        CatalogueImage(url: CatalogueAssets.artworkURL(workId), symbol: "music.note")
            .frame(width: width, height: height)
            .clipShape(RoundedRectangle(cornerRadius: JournalRadius.small))
    }
}

// MARK: - Shared rows

struct ComposerRow: View {
    @EnvironmentObject private var library: LibraryStore
    @EnvironmentObject private var catalogue: CatalogueStore
    @Environment(\.journal) private var journal
    let composer: CatalogueComposer

    private var isFavorite: Bool { library.isFavorite(composerId: composer.id, resolve: { catalogue.canonicalComposerId($0) ?? $0 }) }

    var body: some View {
        HStack(spacing: JournalSpace.small) {
            NavigationLink(value: LibraryRoute.composer(composer.id)) {
                HStack(spacing: JournalSpace.medium) {
                    ComposerPortraitView(composer: composer)
                    VStack(alignment: .leading, spacing: 4) {
                        Text(composer.name)
                            .journalFont(.titleMedium)
                            .foregroundStyle(journal.onSurface)
                            .multilineTextAlignment(.leading)
                        let details = [composer.years, composer.period]
                            .filter { !$0.isEmpty }
                            .joined(separator: " · ")
                        if !details.isEmpty {
                            Text(details)
                                .journalFont(.bodySmall)
                                .foregroundStyle(journal.onSurfaceVariant)
                        }
                    }
                    Spacer(minLength: JournalSpace.tiny)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            Button {
                library.toggleFavorite(composerId: composer.id, resolve: { catalogue.canonicalComposerId($0) ?? $0 })
            } label: {
                Image(systemName: isFavorite ? "star.fill" : "star")
                    .foregroundStyle(journal.primary)
                    .frame(minWidth: 44, minHeight: 44)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(tr(isFavorite ? "catalogue.unpinComposer" : "catalogue.pinComposer", composer.name))
        }
    }
}

struct CatalogueWorkRow: View {
    @Environment(\.journal) private var journal
    let work: CatalogueWork
    let composerName: String
    let isAdded: Bool
    let onAdd: () -> Void

    var body: some View {
        HStack(spacing: JournalSpace.small) {
            NavigationLink(value: LibraryRoute.work(work.id)) {
                HStack(spacing: JournalSpace.medium) {
                    CompositionArtworkView(workId: work.id)
                    VStack(alignment: .leading, spacing: 4) {
                        Text(work.title)
                            .journalFont(.titleMedium)
                            .foregroundStyle(journal.onSurface)
                            .multilineTextAlignment(.leading)
                            .lineLimit(3)
                        if !composerName.isEmpty {
                            Text(composerName)
                                .journalFont(.bodyMedium)
                                .foregroundStyle(journal.onSurfaceVariant)
                                .lineLimit(2)
                        }
                    }
                    Spacer(minLength: JournalSpace.tiny)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            Button(action: onAdd) {
                Image(systemName: isAdded ? "checkmark.circle.fill" : "plus.circle")
                    .font(.title3)
                    .foregroundStyle(isAdded ? journal.onSurfaceVariant : journal.primary)
                    .frame(minWidth: 44, minHeight: 44)
            }
            .buttonStyle(.plain)
            .disabled(isAdded)
            .accessibilityLabel(tr(isAdded ? "catalogue.inRepertoire" : "catalogue.addToRepertoire", work.title))
        }
    }
}

struct FavoriteComposerStrip: View {
    @EnvironmentObject private var library: LibraryStore
    @Environment(\.journal) private var journal
    let composers: [CatalogueComposer]

    var body: some View {
        if !composers.isEmpty {
            VStack(alignment: .leading, spacing: JournalSpace.small) {
                Text(tr("catalogue.favoriteComposers").uppercased())
                    .journalFont(.labelSmall)
                    .foregroundStyle(journal.primary)
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: JournalSpace.small) {
                        ForEach(composers) { composer in
                            NavigationLink(value: LibraryRoute.composer(composer.id)) {
                                VStack(alignment: .leading, spacing: 6) {
                                    ComposerPortraitView(composer: composer, width: 72, height: 88)
                                    Text(composer.name)
                                        .journalFont(.labelLarge)
                                        .foregroundStyle(journal.onSurface)
                                        .lineLimit(2)
                                        .multilineTextAlignment(.leading)
                                        .frame(width: 104, alignment: .leading)
                                }
                                .padding(8)
                                .background(journal.surface, in: RoundedRectangle(cornerRadius: JournalRadius.medium))
                                .overlay {
                                    RoundedRectangle(cornerRadius: JournalRadius.medium)
                                        .stroke(journal.outlineVariant, lineWidth: 1)
                                }
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.vertical, 2)
                }
            }
        }
    }
}

// MARK: - Small building blocks

struct JournalSectionTitle: View {
    let text: String

    var body: some View {
        Text(text)
            .journalFont(.titleLarge)
            .frame(maxWidth: .infinity, alignment: .leading)
    }
}

struct EmptyPanel: View {
    @Environment(\.journal) private var journal
    let symbol: String
    let title: String
    let message: String

    var body: some View {
        VStack(alignment: .leading, spacing: JournalSpace.small) {
            Image(systemName: symbol)
                .font(.title2)
                .foregroundStyle(journal.primary)
            JournalSectionTitle(text: title)
            Text(message)
                .journalFont(.bodyMedium)
                .foregroundStyle(journal.onSurfaceVariant)
        }
        .journalCard()
    }
}

struct SourceLinkRow: View {
    @Environment(\.journal) private var journal
    let label: String
    let urlString: String

    var body: some View {
        if let url = URL(string: urlString), urlString.hasPrefix("https://") {
            Link(destination: url) {
                HStack(spacing: 6) {
                    Image(systemName: "arrow.up.right.square")
                    Text(label)
                        .multilineTextAlignment(.leading)
                }
                .journalFont(.labelLarge)
                .foregroundStyle(journal.primary)
                .frame(minHeight: 32)
            }
        }
    }
}

/// Attribution required for a bundled Commons portrait.
struct PortraitCreditView: View {
    @Environment(\.journal) private var journal
    let composerId: String

    var body: some View {
        if let credit = CatalogueAssets.portraitCredit(composerId) {
            VStack(alignment: .leading, spacing: 4) {
                if let creditText = credit.credit, !creditText.isEmpty {
                    Text(creditText)
                        .journalFont(.bodySmall)
                        .foregroundStyle(journal.onSurfaceVariant)
                }
                if let author = credit.author, !author.isEmpty {
                    Text(author)
                        .journalFont(.bodySmall)
                        .foregroundStyle(journal.onSurfaceVariant)
                }
                if let source = credit.sourceUrl, !source.isEmpty {
                    SourceLinkRow(label: tr("catalogue.commonsSource"), urlString: source)
                }
                if let license = credit.license, !license.isEmpty {
                    if let licenseUrl = credit.licenseUrl, !licenseUrl.isEmpty {
                        SourceLinkRow(label: license, urlString: licenseUrl)
                    } else {
                        Text(license)
                            .journalFont(.bodySmall)
                            .foregroundStyle(journal.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// MARK: - Formatting

func practiceDurationText(_ milliseconds: Int64) -> String {
    let totalSeconds = max(0, milliseconds / 1_000)
    return String(format: "%02lld:%02lld:%02lld", totalSeconds / 3_600,
                  (totalSeconds / 60) % 60, totalSeconds % 60)
}

func minutesText(_ minutes: Int64) -> String {
    tr("catalogue.minutesFormat", minutes)
}

func dateFromMillis(_ millis: Int64) -> Date {
    Date(timeIntervalSince1970: TimeInterval(millis) / 1_000)
}
