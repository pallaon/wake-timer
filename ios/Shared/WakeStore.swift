import Foundation

enum WakeStore {
    static var defaults: UserDefaults {
        guard let name = Bundle.main.object(forInfoDictionaryKey: "WakeAppGroup") as? String,
              let shared = UserDefaults(suiteName: name) else {
            return .standard
        }
        return shared
    }

    static let timerKey = "wakeTimer"
    static let widgetKind = "WakeWidget"

    static var interval: WakeInterval? {
        guard let raw = defaults.string(forKey: timerKey) else { return nil }
        return try? JSONDecoder().decode(WakeInterval.self, from: Data(raw.utf8))
    }
}

struct WakeInterval: Decodable {
    let start: Double
    let end: Double?

    var startDate: Date { Date(timeIntervalSince1970: start / 1_000) }

    var finishedText: String {
        let seconds = Int(max(0, ((end ?? start) - start) / 1_000))
        return String(format: "%02d:%02d:%02d", seconds / 3_600, seconds / 60 % 60, seconds % 60)
    }
}
