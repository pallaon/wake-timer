import SwiftUI
import WidgetKit

struct StopwatchReading: Decodable {
    let since: Double
    let accumulated: Double

    static var current: StopwatchReading? {
        guard let json = WakeStore.defaults.string(forKey: "stopwatch") else { return nil }
        return try? JSONDecoder().decode(Self.self, from: Data(json.utf8))
    }
}

struct WakeEntry: TimelineEntry {
    let stopwatch = StopwatchReading.current
    let date: Date
    let interval: WakeInterval?
}

struct WakeProvider: TimelineProvider {
    func placeholder(in context: Context) -> WakeEntry {
        WakeEntry(date: .now, interval: nil)
    }

    func getSnapshot(in context: Context, completion: @escaping (WakeEntry) -> Void) {
        completion(WakeEntry(date: .now, interval: WakeStore.interval))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<WakeEntry>) -> Void) {
        let entry = WakeEntry(date: .now, interval: WakeStore.interval)
        completion(Timeline(entries: [entry], policy: .never))
    }
}

struct WakeWidgetView: View {
    let entry: WakeEntry

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Image(systemName: entry.stopwatch == nil ? "sun.horizon" : "stopwatch")
                .foregroundStyle(.orange)
                .font(.title2)
            if let reading = entry.stopwatch {
                Text(reading.since > 0 ? "스톱워치" : "일시정지").font(.caption)
                Group {
                    if reading.since > 0 {
                        Text(Date(timeIntervalSince1970: (reading.since - reading.accumulated) / 1000), style: .timer)
                    } else {
                        let seconds = Int(reading.accumulated / 1000)
                        Text(String(format: "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60))
                    }
                }
                .font(.title2.bold().monospacedDigit())
                .lineLimit(1)
                .minimumScaleFactor(0.55)
            } else if let interval = entry.interval {
                Text(interval.end == nil ? "기상 후" : "마지막 측정")
                    .font(.caption)
                Group {
                    if interval.end == nil {
                        Text(interval.startDate, style: .timer)
                    } else {
                        Text(interval.finishedText)
                    }
                }
                .font(.title2.bold().monospacedDigit())
                .lineLimit(1)
                .minimumScaleFactor(0.55)
            } else {
                Text("기상 타이머").font(.caption)
                Text("측정 시작").font(.headline)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        .containerBackground(Color(red: 1, green: 0.976, blue: 0.937), for: .widget)
    }
}

@main
struct WakeWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: WakeStore.widgetKind, provider: WakeProvider()) { entry in
            WakeWidgetView(entry: entry)
        }
        .configurationDisplayName("기상 타이머")
        .description("스톱워치와 기상 후 경과 시간를 표시합니다.")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}
