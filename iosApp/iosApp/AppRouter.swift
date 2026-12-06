import SwiftUI

/// Top-level navigation state. Kept in one observable object so a detail screen
/// can move the user to the Activity tab with the chosen piece, exactly like the
/// Android "Select in practice" → Studio flow.
@MainActor
final class AppRouter: ObservableObject {
    enum Tab: Hashable {
        case home, library, activity, profile, settings
    }

    @Published var tab: Tab = .home
    @Published private(set) var notice: String?

    func showLibrary() {
        tab = .library
    }

    /// Selects a repertoire piece and opens Activity. Returns `false` when a
    /// session is already in progress, in which case the pending draft is kept.
    @discardableResult
    func openPractice(for piece: LibraryPiece, activity: ActivityStore) -> Bool {
        guard activity.selectPracticePiece(id: piece.id, title: piece.title) else {
            notice = activity.lastError
            return false
        }
        tab = .activity
        return true
    }

    func clearNotice() {
        notice = nil
    }
}
