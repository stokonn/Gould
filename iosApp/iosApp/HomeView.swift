import SwiftUI
import ActivityDomain

/// Home dashboard: greeting, the daily Schumann quotation, this week's goal,
/// streaks, the last seven days and the user's repertoire — the iOS counterpart
/// of Android's `BalancedHome`.
struct HomeView: View {
    @EnvironmentObject private var activity: ActivityStore
    @EnvironmentObject private var library: LibraryStore
    @EnvironmentObject private var catalogue: CatalogueStore
    @EnvironmentObject private var appearance: AppAppearance
    @EnvironmentObject private var router: AppRouter
    @Environment(\.journal) private var journal

    @State private var now = Date()
    @State private var showQuote = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: JournalSpace.medium) {
                    greeting
                    quoteCard
                    metricTiles
                    goalCard
                    weekChart
                    repertoireSection
                    favoritesSection
                }
                .padding()
            }
            .background(journal.background)
            .navigationTitle(tr("tab.home"))
            .navigationBarTitleDisplayMode(.large)
            .navigationDestination(for: LibraryRoute.self) { route in
                LibraryDestinationView(route: route)
            }
            .task { await catalogue.loadIfNeeded() }
            .task {
                while !Task.isCancelled {
                    now = Date()
                    do { try await Task.sleep(nanoseconds: 30_000_000_000) } catch { break }
                }
            }
            .alert(tr("home.quoteTitle"), isPresented: $showQuote) {
                Button(tr("common.close"), role: .cancel) {}
            } message: {
                Text(tr("quote.\(quoteIndex)") + "\n\n" + tr("quote.attribution"))
            }
        }
    }

    // MARK: Greeting

    private var greeting: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(timeOfDayGreeting)
                .journalFont(.bodyMedium)
                .foregroundStyle(journal.onSurfaceVariant)
            Text(displayName)
                .journalFont(.titleLarge)
                .foregroundStyle(journal.onSurface)
            Text(tr("home.support"))
                .journalFont(.bodySmall)
                .foregroundStyle(journal.onSurfaceVariant)
        }
    }

    private var displayName: String {
        let name = appearance.displayName.trimmingCharacters(in: .whitespacesAndNewlines)
        return name.isEmpty ? tr("home.pianist") : name
    }

    private var timeOfDayGreeting: String {
        let hour = Calendar.current.component(.hour, from: now)
        if hour >= 5 && hour < 12 { return tr("home.morning") }
        if hour >= 12 && hour < 18 { return tr("home.afternoon") }
        return tr("home.evening")
    }

    // MARK: Quote (Robert Schumann, public domain translation)

    private var quoteIndex: Int {
        let day = EpochDay.of(now)
        return Int(((day % 10) + 10) % 10)
    }

    private var quoteCard: some View {
        Button {
            showQuote = true
        } label: {
            HStack(alignment: .top, spacing: 6) {
                Image(systemName: "quote.opening")
                    .foregroundStyle(journal.primary)
                VStack(alignment: .leading, spacing: 6) {
                    Text(tr("quote.\(quoteIndex)"))
                        .journalFont(.bodySmall)
                        .foregroundStyle(journal.onSurface)
                        .multilineTextAlignment(.leading)
                        .lineLimit(4)
                    Text(tr("quote.attribution"))
                        .journalFont(.labelSmall)
                        .foregroundStyle(journal.primary)
                        .multilineTextAlignment(.leading)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .journalCard()
        }
        .buttonStyle(.plain)
        .accessibilityLabel(tr("home.readQuote"))
    }

    // MARK: Tiles

    private var metricTiles: some View {
        let weekly = activity.weeklyStreak(now: now)
        return HStack(spacing: JournalSpace.small) {
            metricTile(value: "\(activity.todayMinutes(now: now))", label: tr("home.todayPractice"), unit: tr("activity.minutesUnit"))
            metricTile(value: "\(weekly.currentStreak)", label: tr("home.weeklyStreak"), unit: nil)
            metricTile(value: "\(activity.dailyStreak(now: now))", label: tr("activity.dailyStreak"), unit: nil)
        }
    }

    private func metricTile(value: String, label: String, unit: String?) -> some View {
        VStack(spacing: 4) {
            Text(value)
                .journalFont(.title2)
                .fontWeight(.semibold)
                .monospacedDigit()
                .lineLimit(1)
                .minimumScaleFactor(0.7)
            if let unit {
                Text(unit)
                    .journalFont(.caption2)
                    .foregroundStyle(journal.onSurfaceVariant)
            }
            Text(label)
                .journalFont(.caption)
                .foregroundStyle(journal.onSurfaceVariant)
                .multilineTextAlignment(.center)
                .lineLimit(2)
        }
        .frame(maxWidth: .infinity, minHeight: 88)
        .journalCard()
        .accessibilityElement(children: .combine)
    }

    // MARK: Weekly goal

    private var goalCard: some View {
        let overview = activity.overview(now: now)
        let goalMet = ActivityDomainKt.goalMet(totals: overview.totals, goal: overview.goal)
        let sessions = Int(overview.totals.sessions)
        let required = Int(overview.goal.sessions)
        return VStack(alignment: .leading, spacing: JournalSpace.small) {
            HStack {
                JournalSectionTitle(text: tr("activity.weekGoal"))
                if goalMet {
                    Label(tr("activity.goalMet"), systemImage: "checkmark.circle.fill")
                        .journalFont(.labelLarge)
                        .foregroundStyle(JournalPalette.training)
                }
            }
            Text("\(sessions)/\(required) " + tr("activity.sessionsUnit"))
                .journalFont(.titleMedium)
                .monospacedDigit()
            ProgressView(value: min(1, Double(sessions) / Double(max(1, required))))
                .tint(journal.primary)
            if let minutesGoal = overview.goal.minutes.map({ Int(truncating: $0) }) {
                Text("\(overview.totals.minutes)/\(Int64(minutesGoal)) " + tr("activity.minutesUnit"))
                    .journalFont(.bodySmall)
                    .foregroundStyle(journal.onSurfaceVariant)
                ProgressView(value: min(1, Double(overview.totals.minutes) / Double(max(1, minutesGoal))))
                    .tint(journal.primary)
            }
            HStack(spacing: JournalSpace.small) {
                Button(tr("home.editGoal")) { router.tab = .activity }
                    .buttonStyle(.bordered)
                Button(tr("home.startPractice")) { router.tab = .activity }
                    .buttonStyle(.borderedProminent)
            }
        }
        .journalCard()
    }

    // MARK: Seven-day chart

    private var weekChart: some View {
        let days = activity.dailyMinutes(lastDays: 7, now: now)
        let peak = max(1, days.map { $0.minutes }.max() ?? 1)
        let total = days.reduce(Int64(0)) { $0 + $1.minutes }
        return VStack(alignment: .leading, spacing: JournalSpace.small) {
            HStack {
                Text(tr("home.weeklyActivity"))
                    .journalFont(.titleMedium)
                Spacer()
                Text(minutesText(total))
                    .journalFont(.labelSmall)
                    .foregroundStyle(journal.primary)
                    .monospacedDigit()
            }
            HStack(alignment: .bottom, spacing: JournalSpace.small) {
                ForEach(days) { day in
                    VStack(spacing: 6) {
                        Spacer(minLength: 0)
                        RoundedRectangle(cornerRadius: 4)
                            .fill(day.minutes > 0 ? journal.primary : journal.surfaceVariant)
                            .frame(height: day.minutes > 0
                                   ? max(4, 64 * CGFloat(day.minutes) / CGFloat(peak))
                                   : 4)
                        Text(weekdayLetter(day.epochDay))
                            .journalFont(.labelSmall)
                            .foregroundStyle(journal.onSurfaceVariant)
                    }
                    .frame(maxWidth: .infinity)
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel("\(formattedDate(EpochDay.date(day.epochDay))): \(minutesText(day.minutes))")
                }
            }
            .frame(height: 92, alignment: .bottom)
            if total == 0 {
                Text(tr("home.noPracticeWeek"))
                    .journalFont(.bodySmall)
                    .foregroundStyle(journal.onSurfaceVariant)
            }
        }
        .journalCard()
    }

    private func weekdayLetter(_ epochDay: Int64) -> String {
        var calendar = Calendar.current
        calendar.locale = appLocale()
        let index = EpochDay.mondayIndex(epochDay) // 1 = Monday
        let symbols = calendar.veryShortWeekdaySymbols
        return symbols[index % 7]
    }

    // MARK: Repertoire

    @ViewBuilder
    private var repertoireSection: some View {
        let pieces = library.sortedPieces(.recentlyPracticed, lastPracticed: activity.lastPracticeByPiece())
        VStack(alignment: .leading, spacing: JournalSpace.small) {
            HStack {
                Text(tr("home.yourRepertoire"))
                    .journalFont(.titleMedium)
                Spacer()
                Button(tr("home.seeAll")) { router.showLibrary() }
                    .journalFont(.labelLarge)
                    .frame(minHeight: 32)
            }
            if pieces.isEmpty {
                Text(tr("library.emptyMessage"))
                    .journalFont(.bodySmall)
                    .foregroundStyle(journal.onSurfaceVariant)
                Button(tr("library.browseCatalogue")) { router.showLibrary() }
                    .buttonStyle(.bordered)
            } else {
                ForEach(pieces.prefix(4)) { piece in
                    NavigationLink(value: LibraryRoute.piece(piece.id)) {
                        HStack(spacing: JournalSpace.small) {
                            if let workId = piece.catalogueWorkId {
                                CompositionArtworkView(workId: workId, height: 44, width: 38)
                            }
                            VStack(alignment: .leading, spacing: 2) {
                                Text(piece.title)
                                    .journalFont(.titleSmall)
                                    .foregroundStyle(journal.onSurface)
                                    .lineLimit(2)
                                    .multilineTextAlignment(.leading)
                                Text(piece.composer)
                                    .journalFont(.bodySmall)
                                    .foregroundStyle(journal.onSurfaceVariant)
                            }
                            Spacer(minLength: 0)
                            Image(systemName: "chevron.right")
                                .font(.caption)
                                .foregroundStyle(journal.onSurfaceVariant)
                        }
                        .frame(minHeight: 48)
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .journalCard()
    }

    @ViewBuilder
    private var favoritesSection: some View {
        let favorites = library.favoriteComposers(from: catalogue.composers, resolve: { catalogue.canonicalComposerId($0) ?? $0 })
        if !favorites.isEmpty {
            FavoriteComposerStrip(composers: favorites)
                .journalCard()
        }
    }
}

#Preview {
    HomeView()
        .environmentObject(ActivityStore())
        .environmentObject(LibraryStore(filename: UUID().uuidString + ".json"))
        .environmentObject(CatalogueStore())
        .environmentObject(AppAppearance.shared)
        .environmentObject(AppRouter())
}
