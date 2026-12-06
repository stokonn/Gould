import SwiftUI

/// Gould iOS application entry point.
/// Shared weekly activity rules come from the Kotlin `ActivityDomain` framework;
/// persistence, the bundled catalogue and UI stay platform-side, mirroring the
/// Android boundary.
@main
struct GouldApp: App {
    @StateObject private var store = ActivityStore()
    @StateObject private var library = LibraryStore()
    @StateObject private var catalogue = CatalogueStore()
    @StateObject private var appearance = AppAppearance.shared
    @StateObject private var reminders = ReminderSettings.shared
    @StateObject private var router = AppRouter()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(store)
                .environmentObject(library)
                .environmentObject(catalogue)
                .environmentObject(appearance)
                .environmentObject(reminders)
                .environmentObject(router)
                .task { await reminders.restoreSchedule() }
        }
    }
}
