import SwiftUI

struct RootView: View {
    @EnvironmentObject private var appearance: AppAppearance
    @EnvironmentObject private var router: AppRouter
    @Environment(\.colorScheme) private var systemColorScheme

    var body: some View {
        let dark = appearance.isDark(systemDark: systemColorScheme == .dark)
        TabView(selection: $router.tab) {
            HomeView()
                .tabItem {
                    Label(tr("tab.home"), systemImage: "house")
                }
                .tag(AppRouter.Tab.home)
            LibraryView()
                .tabItem {
                    Label(tr("tab.library"), systemImage: "books.vertical")
                }
                .tag(AppRouter.Tab.library)
            ActivityView()
                .tabItem {
                    Label(tr("tab.activity"), systemImage: "figure.run.circle")
                }
                .tag(AppRouter.Tab.activity)
            ProfileView()
                .tabItem {
                    Label(tr("tab.profile"), systemImage: "person.crop.circle")
                }
                .tag(AppRouter.Tab.profile)
            SettingsView()
                .tabItem {
                    Label(tr("tab.settings"), systemImage: "gearshape")
                }
                .tag(AppRouter.Tab.settings)
        }
        .environment(\.journal, appearance.colors(systemDark: systemColorScheme == .dark))
        .environment(\.journalCards, appearance.cards)
        .environment(\.journalTypography, appearance.typography)
        .environment(\.locale, Locale(identifier: appearance.localeOverride.isEmpty ? Locale.current.identifier : appearance.localeOverride))
        .font(.body)
        .tint(appearance.colors(systemDark: systemColorScheme == .dark).primary)
        .background(appearance.colors(systemDark: systemColorScheme == .dark).background.ignoresSafeArea())
        .preferredColorScheme(appearance.theme == "System" ? nil : (dark ? .dark : .light))
        .alert(tr("library.pendingSessionTitle"), isPresented: Binding(
            get: { router.notice != nil },
            set: { if !$0 { router.clearNotice() } }
        )) {
            Button(tr("common.close"), role: .cancel) { router.clearNotice() }
        } message: {
            Text(router.notice ?? "")
        }
    }
}

#Preview {
    RootView()
        .environmentObject(ActivityStore())
        .environmentObject(LibraryStore(filename: UUID().uuidString + ".json"))
        .environmentObject(CatalogueStore())
        .environmentObject(AppAppearance.shared)
        .environmentObject(ReminderSettings.shared)
        .environmentObject(AppRouter())
}
