import Foundation
import Shared

enum BridgeError: LocalizedError {
    case invalidData
    case failed(String)

    var errorDescription: String? {
        switch self {
        case .invalidData: "共享模块返回了无法解析的数据"
        case .failed(let message): message
        }
    }
}

enum AppInfo {
    static var version: String {
        Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "未知"
    }
}

/// Thin Swift facade over the shared Kotlin JSON bridge. All course / week / conflict /
/// import review / version rules stay in `shared`; only storage and UI live in Swift.
enum Kmp {
    private static let bridge = SharedBridge.shared

    private static func encode<T: Encodable>(_ value: T) -> String {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.withoutEscapingSlashes]
        let data = try! encoder.encode(value)
        return String(decoding: data, as: UTF8.self)
    }

    private static func decode<T: Decodable>(_ type: T.Type, _ raw: String) -> T {
        do {
            let data = Data(raw.utf8)
            return try JSONDecoder().decode(type, from: data)
        } catch {
            fatalError("无法解析共享模块数据：\(error)")
        }
    }

    private static func decodeOptional<T: Decodable>(_ type: T.Type, _ raw: String) -> T? {
        try? JSONDecoder().decode(type, from: Data(raw.utf8))
    }

    static func defaultSettings() -> AppSettings {
        decode(AppSettings.self, bridge.defaultSettings(firstWeekStart: nil))
    }

    static func adapterConfigs() -> [AdapterConfig] {
        (try? JSONDecoder().decode(
            [AdapterConfig].self,
            from: Data(bridge.adapterConfigsJson().utf8),
        )) ?? []
    }

    static func defaultAdapter() -> AdapterConfig? { adapterConfigs().first }

    static func createTimetable(
        settings: AppSettings,
        id: Int64,
        name: String,
        schoolName: String,
        semesterName: String,
        firstWeekStart: String,
        weekStart: Int,
        activate: Bool,
    ) throws -> AppSettings {
        decode(
            AppSettings.self,
            try bridge.createTimetable(
                settingsJson: encode(settings), id: id, name: name, schoolName: schoolName,
                semesterName: semesterName, firstWeekStart: firstWeekStart,
                weekStart: Int32(weekStart), activate: activate,
            ),
        )
    }

    static func updateTimetable(
        settings: AppSettings,
        id: Int64,
        name: String,
        schoolName: String,
        semesterName: String,
        firstWeekStart: String,
        weekStart: Int,
    ) throws -> AppSettings {
        decode(
            AppSettings.self,
            try bridge.updateTimetable(
                settingsJson: encode(settings), id: id, name: name, schoolName: schoolName,
                semesterName: semesterName, firstWeekStart: firstWeekStart,
                weekStart: Int32(weekStart),
            ),
        )
    }

    static func switchTimetable(settings: AppSettings, id: Int64) throws -> AppSettings {
        decode(AppSettings.self, try bridge.switchTimetable(settingsJson: encode(settings), id: id))
    }

    static func deleteTimetable(settings: AppSettings, id: Int64) throws -> AppSettings {
        decode(AppSettings.self, try bridge.deleteTimetable(settingsJson: encode(settings), id: id))
    }

    static func createPeriodSchedule(
        settings: AppSettings,
        id: Int64,
        name: String,
        periods: [PeriodTime],
        activate: Bool,
    ) throws -> AppSettings {
        decode(
            AppSettings.self,
            try bridge.createPeriodSchedule(
                settingsJson: encode(settings), id: id, name: name,
                periodsJson: encode(periods), activate: activate,
            ),
        )
    }

    static func updatePeriodSchedule(
        settings: AppSettings,
        id: Int64,
        name: String,
        periods: [PeriodTime],
    ) throws -> AppSettings {
        decode(
            AppSettings.self,
            try bridge.updatePeriodSchedule(
                settingsJson: encode(settings), id: id, name: name, periodsJson: encode(periods),
            ),
        )
    }

    static func updatePeriods(settings: AppSettings, periods: [PeriodTime]) throws -> AppSettings {
        decode(
            AppSettings.self,
            try bridge.updatePeriods(settingsJson: encode(settings), periodsJson: encode(periods)),
        )
    }

    static func switchPeriodSchedule(settings: AppSettings, id: Int64) throws -> AppSettings {
        decode(AppSettings.self, try bridge.switchPeriodSchedule(settingsJson: encode(settings), id: id))
    }

    static func deletePeriodSchedule(
        settings: AppSettings,
        id: Int64,
        replacementId: Int64,
    ) throws -> AppSettings {
        decode(
            AppSettings.self,
            try bridge.deletePeriodSchedule(
                settingsJson: encode(settings), id: id, replacementId: replacementId,
            ),
        )
    }

    static func uniqueName(base: String, existing: [String]) -> String {
        bridge.uniqueName(base: base, existing: existing)
    }

    static func canonicalWeeks(_ raw: String) -> String? {
        bridge.canonicalWeeks(raw: raw)
    }

    static func courseInWeek(_ weeks: String, week: Int) -> Bool {
        bridge.courseInWeek(weeks: weeks, week: Int32(week))
    }

    static func weekRangesOverlap(_ first: String, _ second: String) -> Bool {
        bridge.weekRangesOverlap(firstRaw: first, secondRaw: second)
    }

    static func weekOfDate(firstWeekStart: String, weekStart: Int, date: String) -> Int {
        Int(bridge.weekOfDate(firstWeekStart: firstWeekStart, weekStart: Int32(weekStart), dateIso: date))
    }

    static func weekDates(week: Int, firstWeekStart: String, weekStart: Int) -> [String] {
        let raw = bridge.weekDates(week: Int32(week), firstWeekStart: firstWeekStart, weekStart: Int32(weekStart))
        return decodeOptional([String].self, raw) ?? []
    }

    static func orderedDays(weekStart: Int) -> [Int] {
        let raw = bridge.orderedDays(weekStart: Int32(weekStart))
        return (decodeOptional([Int32].self, raw) ?? []).map(Int.init)
    }

    static func parsePastedText(_ text: String) -> ImportDraft? {
        decodeOptional(ImportDraft.self, bridge.parsePastedText(text: text))
    }

    static func parseZfHtml(_ html: String, config: AdapterConfig) throws -> ImportDraft {
        decode(
            ImportDraft.self,
            try bridge.parseZfHtml(html: html, configJson: encode(config)),
        )
    }

    static func review(
        draft: ImportDraft,
        existing: [Course],
        periodCount: Int,
    ) -> BridgeReview {
        guard let raw = try? bridge.reviewDraft(
                draftJson: encode(draft), existingCoursesJson: encode(existing),
                periodCount: Int32(periodCount),
            ) else { return BridgeReview(entries: [], issues: []) }
        return decodeOptional(BridgeReview.self, raw) ?? BridgeReview(entries: [], issues: [])
    }

    static func findConflicts(existing: [Course], candidate: Course) -> [BridgeConflict] {
        let raw = bridge.findConflicts(coursesJson: encode(existing), candidateJson: encode(candidate))
        return decodeOptional([BridgeConflict].self, raw) ?? []
    }

    static func encodeBackup(courses: [Course], exportedAt: Date = Date()) throws -> String {
        let raw = bridge.encodeBackup(coursesJson: encode(courses), exportedAtEpochMs: Int64(exportedAt.timeIntervalSince1970 * 1000))
        guard !raw.isEmpty else { throw BridgeError.invalidData }
        return raw
    }

    static func decodeBackup(_ text: String) throws -> [Course] {
        decode([Course].self, try bridge.decodeBackup(text: text))
    }

    static func encodeWidgetSnapshot(
        settings: AppSettings,
        courses: [Course],
        savedAt: Date = Date(),
    ) -> String? {
        try? bridge.encodeWidgetSnapshot(
            settingsJson: encode(settings), coursesJson: encode(courses),
            savedAtEpochMs: Int64(savedAt.timeIntervalSince1970 * 1000),
        )
    }

    static func resolveWidget(snapshotJson: String, now: Date) -> WidgetStateDTO {
        let raw = bridge.resolveWidget(snapshotJson: snapshotJson, nowIso: DateUtils.localDateTimeString(now))
        return decodeOptional(WidgetStateDTO.self, raw) ?? WidgetStateDTO(current: [], next: nil, week: nil)
    }

    static func nextWidgetUpdate(snapshotJson: String, now: Date) -> Date? {
        guard let raw = bridge.nextWidgetUpdateLocal(snapshotJson: snapshotJson, nowIso: DateUtils.localDateTimeString(now)) else {
            return nil
        }
        return DateUtils.parseLocalDateTime(raw)
    }

    static func prepareByoText(_ raw: String) -> String {
        bridge.prepareByoText(raw: raw)
    }

    static func byoSystemPrompt() -> String { bridge.byoSystemPrompt() }
    static func defaultByoBaseUrl() -> String { bridge.defaultByoBaseUrl() }
    static func defaultByoModel() -> String { bridge.defaultByoModel() }

    static func parseByoResponse(body: String, imageSource: Bool) -> ByoResultDTO {
        decode(
            ByoResultDTO.self,
            bridge.parseByoResponse(body: body, imageSource: imageSource),
        )
    }

    static func buildAdaptationReport(
        systemType: String,
        description: String,
        html: String?,
        screenshotIncluded: Bool,
        nowText: String,
    ) -> String {
        bridge.buildAdaptationReport(
            systemType: systemType, description: description, html: html,
            screenshotIncluded: screenshotIncluded, appVersion: AppInfo.version, nowText: nowText,
        )
    }
}
