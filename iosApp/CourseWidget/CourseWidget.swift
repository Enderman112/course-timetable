import WidgetKit
import SwiftUI
import Shared

private let appGroup = "group.com.enderman112.course"
private let snapshotKey = "widget_snapshot_json"

struct WCourse: Decodable {
    let id: Int64
    let name: String
    let teacher: String
    let room: String
    let note: String
    let colorArgb: Int64
    let dayOfWeek: Int
    let startPeriod: Int
    let endPeriod: Int
    let weeks: String
    let scheduleType: String
}

struct WClass: Decodable {
    let course: WCourse
    let date: String
    let week: Int
    let startTime: String
    let endTime: String
}

struct WState: Decodable {
    let current: [WClass]
    let next: [WClass]?
    let week: Int?
}

struct CourseEntry: TimelineEntry {
    let date: Date
    let state: WState?
    let hasSnapshot: Bool
}

private enum WidgetDate {
    static let formatter: DateFormatter = {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "yyyy-MM-dd'T'HH:mm:ss"
        return f
    }()

    static func iso(_ date: Date) -> String { formatter.string(from: date) }
    static func parse(_ raw: String) -> Date? { formatter.date(from: raw) }
}

private enum SnapshotLoader {
    static func loadState(now: Date) -> (WState?, Bool) {
        guard let defaults = UserDefaults(suiteName: appGroup),
              let raw = defaults.string(forKey: snapshotKey), !raw.isEmpty else {
            return (nil, false)
        }
        let json = SharedBridge.shared.resolveWidget(snapshotJson: raw, nowIso: WidgetDate.iso(now))
        let state = try? JSONDecoder().decode(WState.self, from: Data(json.utf8))
        return (state, true)
    }

    static func nextBoundary(after now: Date) -> Date? {
        guard let defaults = UserDefaults(suiteName: appGroup),
              let raw = defaults.string(forKey: snapshotKey), !raw.isEmpty else { return nil }
        guard let nextIso = SharedBridge.shared.nextWidgetUpdateLocal(snapshotJson: raw, nowIso: WidgetDate.iso(now)) else {
            return nil
        }
        return WidgetDate.parse(nextIso)
    }
}

struct Provider: TimelineProvider {
    func placeholder(in context: Context) -> CourseEntry {
        CourseEntry(date: Date(), state: WState(current: [], next: nil, week: 1), hasSnapshot: false)
    }

    func getSnapshot(in context: Context, completion: @escaping (CourseEntry) -> Void) {
        let now = Date()
        let loaded = SnapshotLoader.loadState(now: now)
        completion(CourseEntry(date: now, state: loaded.0, hasSnapshot: loaded.1))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<CourseEntry>) -> Void) {
        let now = Date()
        let loaded = SnapshotLoader.loadState(now: now)
        var entries = [CourseEntry(date: now, state: loaded.0, hasSnapshot: loaded.1)]
        var nextRefresh = Calendar.current.date(byAdding: .minute, value: 15, to: now) ?? now.addingTimeInterval(900)
        if let boundary = SnapshotLoader.nextBoundary(after: now), boundary > now {
            if let state = SnapshotLoader.loadState(now: boundary).0 {
                entries.append(CourseEntry(date: boundary, state: state, hasSnapshot: loaded.1))
            }
            if boundary < nextRefresh { nextRefresh = boundary }
        }
        completion(Timeline(entries: entries, policy: .after(nextRefresh)))
    }
}

private extension Color {
    init(argb: Int64) {
        let value = UInt64(bitPattern: argb)
        self.init(
            red: Double((value >> 16) & 0xFF) / 255,
            green: Double((value >> 8) & 0xFF) / 255,
            blue: Double(value & 0xFF) / 255,
        )
    }
}

struct CourseWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: CourseEntry

    var body: some View {
        Group {
            if !entry.hasSnapshot {
                emptyView
            } else if family == .systemSmall {
                smallView
            } else {
                mediumView
            }
        }
        .widgetURL(URL(string: "courseapp://home"))
        .containerBackground(for: .widget) {
            Color(red: 0.984, green: 0.973, blue: 0.95)
        }
    }

    private var emptyView: some View {
        VStack(alignment: .leading, spacing: 8) {
            Label("课表", systemImage: "calendar")
                .font(.system(size: 17, weight: .bold))
                .foregroundStyle(Color(red: 0.18, green: 0.37, blue: 0.48))
            Spacer()
            Text("打开课表 App").font(.system(size: 15, weight: .semibold))
            Text("保存或导入课表后，这里会离线显示当前与下一节课。")
                .font(.system(size: 11)).foregroundStyle(.secondary)
        }
        .padding(4)
    }

    private var weekLine: some View {
        Text(entry.state?.week.map { "第\($0)周 · 今天" } ?? "今天")
            .font(.system(size: 11, weight: .semibold))
            .foregroundStyle(Color(red: 0.18, green: 0.37, blue: 0.48))
            .lineLimit(1)
    }

    private var smallView: some View {
        VStack(alignment: .leading, spacing: 6) {
            weekLine
            if let current = entry.state?.current.first {
                classBlock(current, title: "现在", compact: true)
            } else {
                Text("现在无课").font(.system(size: 13, weight: .semibold)).foregroundStyle(.secondary)
            }
            Spacer(minLength: 2)
            if let next = entry.state?.next?.first {
                VStack(alignment: .leading, spacing: 2) {
                    Text("下一节").font(.system(size: 10, weight: .semibold)).foregroundStyle(.secondary)
                    Text(next.course.name.isEmpty ? "未命名课程" : next.course.name)
                        .font(.system(size: 13, weight: .semibold)).lineLimit(1)
                    Text("\(next.startTime)–\(next.endTime)").font(.system(size: 10)).foregroundStyle(.secondary)
                }
            } else if entry.state?.current.isEmpty == false {
                Text("今天没有更多课程").font(.system(size: 10)).foregroundStyle(.secondary)
            }
        }
    }

    private var mediumView: some View {
        VStack(alignment: .leading, spacing: 8) {
            weekLine
            if entry.state?.current.isEmpty ?? true {
                Text("现在没有课程").font(.system(size: 16, weight: .semibold)).foregroundStyle(.secondary)
            } else {
                ForEach(entry.state?.current ?? [], id: \.course.id) { item in
                    classBlock(item, title: "现在", compact: false)
                }
            }
            Divider().opacity(0.35)
            if let next = entry.state?.next?.first {
                HStack(alignment: .top, spacing: 8) {
                    Text("下一节").font(.system(size: 11, weight: .semibold)).foregroundStyle(.secondary)
                        .frame(width: 40, alignment: .leading)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(next.course.name.isEmpty ? "未命名课程" : next.course.name)
                            .font(.system(size: 15, weight: .semibold)).lineLimit(1)
                        Text([next.startTime + "–" + next.endTime, next.course.room].filter { !$0.isEmpty }.joined(separator: " · "))
                            .font(.system(size: 11)).foregroundStyle(.secondary).lineLimit(1)
                    }
                }
            } else {
                Text("今天没有更多课程").font(.system(size: 12)).foregroundStyle(.secondary)
            }
            Spacer(minLength: 0)
        }
    }

    private func classBlock(_ item: WClass, title: String, compact: Bool) -> some View {
        HStack(alignment: .top, spacing: 8) {
            RoundedRectangle(cornerRadius: 2)
                .fill(Color(argb: item.course.colorArgb))
                .frame(width: 3)
            VStack(alignment: .leading, spacing: 2) {
                Text("\(title) · \(item.startTime)–\(item.endTime)")
                    .font(.system(size: 10, weight: .semibold))
                    .foregroundStyle(Color(red: 0.18, green: 0.37, blue: 0.48))
                    .lineLimit(1)
                Text(item.course.name.isEmpty ? "未命名课程" : item.course.name)
                    .font(.system(size: compact ? 14 : 16, weight: .semibold))
                    .lineLimit(1)
                if !item.course.room.isEmpty {
                    Text(item.course.room).font(.system(size: 11)).foregroundStyle(.secondary).lineLimit(1)
                }
            }
        }
        .padding(.horizontal, 8).padding(.vertical, 5)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(argb: item.course.colorArgb).opacity(0.14), in: RoundedRectangle(cornerRadius: 8))
    }
}

@main
struct CourseWidgetBundle: WidgetBundle {
    var body: some Widget {
        CourseNowNextWidget()
    }
}

struct CourseNowNextWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "CourseNowNextWidget", provider: Provider()) { entry in
            CourseWidgetView(entry: entry)
        }
        .configurationDisplayName("课表 · 现在/下一节")
        .description("离线显示当前和下一节课，时间来自本地快照。")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}
