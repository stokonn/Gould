import Foundation

/// One portable file for the personal data this iOS app owns: activity history,
/// weekly goals, rewards, repertoire and favourite composers.
///
/// The envelope is additive: an older activity-only backup (plain object with
/// `workouts`/`goals`) still imports, and a library-less import only replaces
/// activity. The Android `opus.db` and its backups are never opened or written.
enum GouldBackup {
    static let format = "gould-ios-backup"
    static let version = 1

    static func merged(activity: Data, library: Data?) -> Data? {
        guard let activityObject = try? JSONSerialization.jsonObject(with: activity),
              JSONSerialization.isValidJSONObject(activityObject) else {
            return nil
        }
        var root: [String: Any] = [
            "format": format,
            "version": version,
            "activity": activityObject
        ]
        if let library,
           let libraryObject = try? JSONSerialization.jsonObject(with: library),
           JSONSerialization.isValidJSONObject(libraryObject) {
            root["library"] = libraryObject
        }
        return try? JSONSerialization.data(withJSONObject: root, options: [.sortedKeys])
    }

    static func split(_ data: Data) -> (activity: Data?, library: Data?) {
        guard let object = try? JSONSerialization.jsonObject(with: data),
              let root = object as? [String: Any],
              root["format"] as? String == format else {
            // Legacy: the whole document is the activity payload.
            return (data, nil)
        }
        let activity = root["activity"].flatMap { value -> Data? in
            guard JSONSerialization.isValidJSONObject(value) else { return nil }
            return try? JSONSerialization.data(withJSONObject: value)
        }
        let library = root["library"].flatMap { value -> Data? in
            guard JSONSerialization.isValidJSONObject(value) else { return nil }
            return try? JSONSerialization.data(withJSONObject: value)
        }
        return (activity, library)
    }
}
