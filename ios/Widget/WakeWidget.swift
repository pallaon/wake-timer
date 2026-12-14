import SwiftUI
import WidgetKit

struct WakeEntry: TimelineEntry {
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
            Image(systemName: "sun.horizon")
                .foregroundStyle(.orange)
                .font(.title2)
            if let interval = entry.interval {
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
        .description("기상 후 경과 시간과 마지막 측정 결과를 표시합니다.")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}
