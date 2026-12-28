import Foundation
import SwiftUI

struct PeriodTime: Codable, Identifiable, Hashable {
    let period: Int
    let startMinute: Int
    let endMinute: Int
    var id: Int { period }

    var label: String {
        "\(Self.clock(startMinute))-\(Self.clock(endMinute))"
    }

    static func clock(_ minute: Int) -> String {
        String(format: "%02d:%02d", minute / 60, minute % 60)
    }

    static let defaults: [PeriodTime] = [
        PeriodTime(period: 1, startMinute: 480, endMinute: 525),
        PeriodTime(period: 2, startMinute: 535, endMinute: 580),
        PeriodTime(period: 3, startMinute: 600, endMinute: 645),
        PeriodTime(period: 4, startMinute: 655, endMinute: 700),
        PeriodTime(period: 5, startMinute: 810, endMinute: 855),
        PeriodTime(period: 6, startMinute: 865, endMinute: 910),
        PeriodTime(period: 7, startMinute: 925, endMinute: 970),
        PeriodTime(period: 8, startMinute: 980, endMinute: 1025),
        PeriodTime(period: 9, startMinute: 1110, endMinute: 1155),
        PeriodTime(period: 10, startMinute: 1165, endMinute: 1210),
        PeriodTime(period: 11, startMinute: 1220, endMinute: 1265),
        PeriodTime(period: 12, startMinute: 1275, endMinute: 1320),
    ]
}

struct TimetableProfile: Codable, Identifiable, Hashable {
    let id: Int64
    let name: String
    let schoolName: String
    let semesterName: String
    let firstWeekStart: String
    let weekStart: Int

    var firstWeekDate: Date {
        DateUtils.parseDate(firstWeekStart) ?? Date()
    }
}

struct PeriodSchedule: Codable, Identifiable, Hashable {
    let id: Int64
    let name: String
    let periods: [PeriodTime]
}

struct AppSettings: Codable {
    let timetableVersions: [TimetableProfile]
    let activeTimetableId: Int64
    let periodSchedules: [PeriodSchedule]
    let activePeriodScheduleId: Int64
    var themeMode: String
    var apiPreset: String
    var apiBaseUrl: String
    var apiModel: String
    var timetableSpacing: String

    var activeTimetable: TimetableProfile {
        timetableVersions.first(where: { $0.id == activeTimetableId }) ?? timetableVersions[0]
    }

    var activePeriodSchedule: PeriodSchedule {
        periodSchedules.first(where: { $0.id == activePeriodScheduleId }) ?? periodSchedules[0]
    }

    var periods: [PeriodTime] { activePeriodSchedule.periods }
    var schoolName: String { activeTimetable.schoolName }
    var semesterName: String { activeTimetable.semesterName }
    var name: String { activeTimetable.name }
    var firstWeekStart: String { activeTimetable.firstWeekStart }
    var weekStart: Int { activeTimetable.weekStart }
    var spacing: TimetableSpacing { TimetableSpacing(rawValue: timetableSpacing) ?? .standard }
}

enum TimetableSpacing: String, CaseIterable, Identifiable {
    case compact = "COMPACT"
    case standard = "STANDARD"
    case relaxed = "RELAXED"
    var id: String { rawValue }
    var label: String {
        switch self {
        case .compact: "紧凑"
        case .standard: "标准"
        case .relaxed: "宽松"
        }
    }
    var rowHeight: CGFloat {
        switch self {
        case .compact: 52
        case .standard: 68
        case .relaxed: 82
        }
    }
    var columnGap: CGFloat {
        switch self {
        case .compact: 1
        case .standard: 2
        case .relaxed: 3
        }
    }
    var cardGap: CGFloat {
        switch self {
        case .compact: 1
        case .standard: 2
        case .relaxed: 3
        }
    }
    var laneGap: CGFloat {
        switch self {
        case .compact: 1
        case .standard: 1.5
        case .relaxed: 2
        }
    }
    var cornerRadius: CGFloat {
        switch self {
        case .compact: 4
        case .standard: 6
        case .relaxed: 8
        }
    }
    var nameSize: CGFloat {
        switch self {
        case .compact: 9
        case .standard: 10
        case .relaxed: 11
        }
    }
    var infoSize: CGFloat {
        switch self {
        case .compact: 7
        case .standard: 8
        case .relaxed: 9
        }
    }
    var headerHeight: CGFloat {
        switch self {
        case .compact: 42
        case .standard: 52
        case .relaxed: 56
        }
    }
}

struct Course: Codable, Identifiable, Hashable {
    var id: Int64
    var name: String
    var teacher: String
    var room: String
    var note: String
    var colorArgb: Int64
    var dayOfWeek: Int
    var startPeriod: Int
    var endPeriod: Int
    var weeks: String
    var scheduleType: String
    var originCourseId: Int64?
    var originWeek: Int?
    var originDayOfWeek: Int?
    var originStartPeriod: Int?
    var originEndPeriod: Int?

    static let palette: [Int64] = [
        0xFF4F7CAC, 0xFFD17A5E, 0xFF5F9E74, 0xFF8B6FA8,
        0xFFC49A3A, 0xFF4E9AA5, 0xFFB8647A, 0xFF7A8F49,
    ]

    static func blank(day: Int = 1, start: Int = 1, periods: Int = 12) -> Course {
        Course(
            id: 0, name: "", teacher: "", room: "", note: "",
            colorArgb: palette[0], dayOfWeek: day, startPeriod: start,
            endPeriod: min(start + 1, max(1, periods)), weeks: "1-16",
            scheduleType: "REGULAR", originCourseId: nil, originWeek: nil,
            originDayOfWeek: nil, originStartPeriod: nil, originEndPeriod: nil,
        )
    }

    var scheduleLabel: String {
        switch scheduleType {
        case "RESCHEDULED": "调课"
        case "MAKEUP": "补课"
        default: "正常上课"
        }
    }

    var color: Color { Color(argb: colorArgb) }
}

struct ImportDraft: Codable {
    var source: String
    var sourceLabel: String
    var institutionName: String?
    var courses: [DraftCourse]
    var issues: [DraftIssue]
}

struct DraftCourse: Codable, Identifiable {
    var draftId: String
    var course: Course
    var rawText: String?
    var id: String { draftId }
}

struct DraftIssue: Codable, Identifiable {
    var message: String
    var rawText: String
    var id: String { message + rawText }
}

struct BridgeEntry: Codable, Identifiable {
    let draftId: String
    let original: Course
    let normalized: Course?
    let errors: [String]
    let duplicates: [String]
    let conflicts: [String]
    let valid: Bool
    let hasWarnings: Bool
    var id: String { draftId }
}

struct BridgeReview: Codable {
    let entries: [BridgeEntry]
    let issues: [DraftIssue]
}

struct BridgeConflict: Codable, Identifiable {
    let otherCourseId: Int64
    let otherCourseName: String
    let dayOfWeek: Int
    let overlapStartPeriod: Int
    let overlapEndPeriod: Int
    let overlapWeeks: [Int]
    var id: String { "\(otherCourseId)-\(dayOfWeek)-\(overlapStartPeriod)-\(overlapEndPeriod)" }
}

struct AdapterConfig: Codable, Identifiable, Hashable {
    let id: String
    let schoolName: String
    let systemLabel: String
    let loginMode: String
    let entryUrl: String
    let academicEntryUrl: String?
    let timetablePath: String
    let firstWeekStartDate: String?
    let timeoutSeconds: Int?
    let loginPageSelector: String?
    let allowedHttpHosts: [String]?
    let selectors: AdapterSelectors?
    let fieldLabels: AdapterFieldLabels?

    func allowsHttp(host: String?) -> Bool {
        guard let host = host?.lowercased() else { return false }
        return (allowedHttpHosts ?? []).contains { raw in
            let allowed = raw.lowercased()
            return !allowed.isEmpty && (host == allowed || host.hasSuffix("." + allowed))
        }
    }
}

struct AdapterSelectors: Codable, Hashable {
    let table: String?
    let gridTable: String?
    let listTable: String?
    let courseBlock: String?
    let courseTitle: String?
}

struct AdapterFieldLabels: Codable, Hashable {
    let weeks: String?
    let listWeeks: String?
    let room: String?
    let teacher: String?
    let note: String?
    let rescheduledPrefix: String?
    let makeupPrefix: String?
}

struct WidgetClassDTO: Codable, Identifiable {
    let course: Course
    let date: String
    let week: Int
    let startTime: String
    let endTime: String
    var id: String { "\(course.id)-\(date)-\(startTime)" }
}

struct WidgetStateDTO: Codable {
    let current: [WidgetClassDTO]
    let next: [WidgetClassDTO]?
    let week: Int?
}

struct ByoResultDTO: Codable {
    let ok: Bool
    let draftJson: String?
    let error: String?
}

enum AppRoute: Hashable {
    case settings
    case timetables
    case timetableEditor(sourceId: Int64?, editId: Int64?)
    case periodSchedules
    case periodEditor(sourceId: Int64?, editId: Int64?)
    case byo
    case adaptHelp
    case importRoot
    case importSchools
    case importPaste
    case importByo(useScreenshot: Bool)
    case importReview
    case courseEditor(editId: Int64?)
    case zhengWeb(adapterId: String)
}

enum DateUtils {
    private static let formatter: DateFormatter = {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "yyyy-MM-dd"
        return f
    }()

    static func parseDate(_ raw: String) -> Date? { formatter.date(from: raw) }
    static func iso(_ date: Date) -> String { formatter.string(from: date) }

    static func parseLocalDateTime(_ raw: String) -> Date? {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = raw.count > 16 ? "yyyy-MM-dd'T'HH:mm:ss" : "yyyy-MM-dd'T'HH:mm"
        return f.date(from: raw)
    }

    static func localDateTimeString(_ date: Date) -> String {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "yyyy-MM-dd'T'HH:mm"
        return f.string(from: date)
    }

    static func todayString() -> String {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "yyyy-MM-dd"
        return f.string(from: Date())
    }

    static func weekday(_ isoDay: Int) -> String {
        let names = [1: "周一", 2: "周二", 3: "周三", 4: "周四", 5: "周五", 6: "周六", 7: "周日"]
        return names[isoDay] ?? "未知"
    }

    static func shortDay(_ isoDay: Int) -> String {
        ["", "一", "二", "三", "四", "五", "六", "日"][safe: isoDay] ?? "?"
    }

    static func dayOfWeek(_ date: Date) -> Int {
        let weekday = Calendar(identifier: .gregorian).component(.weekday, from: date)
        return weekday == 1 ? 7 : weekday - 1
    }
}

extension Array {
    subscript(safe index: Int) -> Element? {
        indices.contains(index) ? self[index] : nil
    }
}

extension Color {
    init(argb: Int64) {
        let value = UInt32(truncatingIfNeeded: argb)
        let r = Double((value >> 16) & 0xFF) / 255.0
        let g = Double((value >> 8) & 0xFF) / 255.0
        let b = Double(value & 0xFF) / 255.0
        self.init(red: r, green: g, blue: b)
    }

    init(hex: UInt32) {
        self.init(argb: Int64(0xFF000000) | Int64(hex))
    }
}

enum ThemeColors {
    static let accent = Color(hex: 0x2E6078)
    static let lightBackground = Color(hex: 0xF8F5EF)
    static let lightSurface = Color(hex: 0xFFFCF7)
    static let darkBackground = Color(hex: 0x111A1C)
    static let darkSurface = Color(hex: 0x1B292E)
    static let danger = Color(hex: 0xB3432B)
    static let positive = Color(hex: 0x4C7252)
}

extension View {
    @ViewBuilder
    func cardStyle(dark: Bool) -> some View {
        self
            .padding(14)
            .background(dark ? ThemeColors.darkSurface : ThemeColors.lightSurface)
            .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .stroke((dark ? Color.white : Color.black).opacity(0.08), lineWidth: 1)
            )
    }
}
