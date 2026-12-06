import Foundation
import XCTest
@testable import Gould

final class LibraryStoreTests: XCTestCase {
    private func filename() -> String { UUID().uuidString + ".json" }

    private let composer = CatalogueComposer(id: "composer-1", name: "Test Composer",
                                             birth: "1800-01-01", death: "1850-01-01", period: "Romantic")
    private var work: CatalogueWork {
        CatalogueWork(id: "work-1", composerId: "composer-1", title: "Sonata in C", workType: "composition")
    }

    @MainActor
    func testAddingWorkPersistsCanonicalIdentifiersAndRejectsDuplicates() {
        let name = filename()
        let store = LibraryStore(filename: name)
        XCTAssertTrue(store.add(work: work, composer: composer))
        XCTAssertFalse(store.add(work: work, composer: composer))
        XCTAssertEqual(store.pieces.count, 1)

        let reloaded = LibraryStore(filename: name)
        XCTAssertEqual(reloaded.pieces.count, 1)
        XCTAssertEqual(reloaded.pieces.first?.catalogueWorkId, "work-1")
        XCTAssertEqual(reloaded.pieces.first?.composerId, "composer-1")
        XCTAssertEqual(reloaded.pieces.first?.composer, "Test Composer")
    }

    @MainActor
    func testUpdatingStatusAndRemovingPieceKeepsBackupHistory() {
        let name = filename()
        let store = LibraryStore(filename: name)
        XCTAssertTrue(store.add(work: work, composer: composer))
        var piece = try! XCTUnwrap(store.pieces.first)
        piece.status = .ready
        piece.notes = "Pedal carefully"
        XCTAssertTrue(store.update(piece))

        let reloaded = LibraryStore(filename: name)
        XCTAssertEqual(reloaded.pieces.first?.status, .ready)

        XCTAssertTrue(reloaded.remove(id: piece.id))
        XCTAssertTrue(reloaded.pieces.isEmpty)
        let empty = LibraryStore(filename: name)
        XCTAssertTrue(empty.pieces.isEmpty)
    }

    @MainActor
    func testFavoriteTogglePersists() {
        let name = filename()
        let store = LibraryStore(filename: name)
        XCTAssertTrue(store.toggleFavorite(composerId: "composer-1"))
        XCTAssertTrue(store.isFavorite(composerId: "composer-1"))

        let reloaded = LibraryStore(filename: name)
        XCTAssertTrue(reloaded.isFavorite(composerId: "composer-1"))
        XCTAssertFalse(reloaded.toggleFavorite(composerId: "composer-1"))
        XCTAssertTrue(reloaded.favorites.isEmpty)
    }

    @MainActor
    func testInvalidRestoreLeavesExistingRepertoireUntouched() {
        let name = filename()
        let store = LibraryStore(filename: name)
        XCTAssertTrue(store.add(work: work, composer: composer))
        let before = try! XCTUnwrap(store.backupData())

        XCTAssertFalse(store.restoreBackup(Data("{not-json".utf8)))
        XCTAssertEqual(store.pieces.count, 1)
        XCTAssertEqual(try! XCTUnwrap(store.backupData()), before)
    }

    @MainActor
    func testLibraryBackupRoundTrips() {
        let name = filename()
        let store = LibraryStore(filename: name)
        XCTAssertTrue(store.add(work: work, composer: composer))
        XCTAssertTrue(store.toggleFavorite(composerId: "composer-1"))
        let backup = try! XCTUnwrap(store.backupData())

        let destinationName = filename()
        let destination = LibraryStore(filename: destinationName)
        XCTAssertTrue(destination.restoreBackup(backup))
        XCTAssertEqual(destination.pieces.count, 1)
        XCTAssertEqual(destination.favorites.count, 1)
    }

    func testBackupEnvelopeSplitsBothStoresAndAcceptsLegacyActivityFiles() throws {
        let activity = try JSONSerialization.data(withJSONObject: [
            "firstUseDay": 20_000, "workouts": [], "goals": []
        ])
        let library = try JSONSerialization.data(withJSONObject: [
            "version": 1, "pieces": [], "favorites": []
        ])
        let merged = try XCTUnwrap(GouldBackup.merged(activity: activity, library: library))
        let parts = GouldBackup.split(merged)
        XCTAssertNotNil(parts.activity)
        XCTAssertNotNil(parts.library)

        // A pre-repertoire activity-only backup must still import as activity data.
        let legacy = GouldBackup.split(activity)
        XCTAssertNotNil(legacy.activity)
        XCTAssertNil(legacy.library)
    }
}
