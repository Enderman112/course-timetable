import Foundation
import SwiftUI
import WidgetKit

struct PendingMove: Identifiable {
    let id = UUID()
    let moved: Course
    let conflicts: [BridgeConflict]
}

@MainActor
final class AppModel: ObservableObject {
    @Published var settings: AppSettings
    @Published var courses: [Course]
    @Published var adapters: [AdapterConfig]
    @Published var selectedWeek: Int?
    @Published var selectedDay: Int?
    @Published var isDayView = false
    @Published var dayViewDay: Int = 1
    @Published var path = NavigationPath()
    @Published var importDraft: ImportDraft?
    @Published var review: BridgeReview?
    @Published var selectedDraftIds: Set<String> = []
    @Published var toast: String?
    @Published var pendingMove: PendingMove?
    @Published var apiKeyConfigured = false
    @Published var byoPrefill: String?
    @Published var byoTemplateMode: String?

    private let settingsKey = "course_settings_json"
    private let snapshotKey = "widget_snapshot_json"
    private let appGroup = "group.com.enderman112.course"
    private var toastTask: Task<Void, Never>?

    init() {
        adapters = Kmp.adapterConfigs()
        let loadedSettings: AppSettings
        if let data = UserDefaults.standard.data(forKey: "course_settings_json"),
           let stored = try? JSONDecoder().decode(AppSettings.self, from: data) {
            loadedSettings = stored
        } else {
            loadedSettings = Kmp.defaultSettings()
        }
        settings = loadedSettings
        let activeId = loadedSettings.activeTimetableId
        if let data = try? Data(contentsOf: Self.coursesURL(timetableId: activeId)),
           let decoded = try? JSONDecoder().decode([Course].self, from: data) {
            courses = decoded
        } else if let legacy = UserDefaults.standard.data(forKey: "course_legacy_courses_json"),
                  let decoded = try? JSONDecoder().decode([Course].self, from: legacy) {
            courses = decoded
        } else {
            courses = []
        }
        apiKeyConfigured = KeychainStore.hasKey()
        let today = DateUtils.dayOfWeek(Date())
        dayViewDay = today
        persistSnapshot()
    }

    private static func coursesURL(timetableId: Int64) -> URL {
        coursesDirectory().appendingPathComponent("\(timetableId).json")
    }

    // MARK: - Persistence

    private func saveAll() {
        if let data = try? JSONEncoder().encode(settings) {
            UserDefaults.standard.set(data, forKey: settingsKey)
        }
        if let data = try? JSONEncoder().encode(courses) {
            try? data.write(to: Self.coursesURL(timetableId: settings.activeTimetableId), options: .atomic)
        }
        persistSnapshot()
    }

    func persistCurrentCourses() {
        saveAll()
    }

    private func persistSnapshot() {
        guard let snapshot = Kmp.encodeWidgetSnapshot(settings: settings, courses: courses) else { return }
        let group = UserDefaults(suiteName: appGroup) ?? .standard
        group.set(snapshot, forKey: snapshotKey)
        WidgetCenter.shared.reloadAllTimelines()
    }

    func showToast(_ message: String) {
        toast = message
        toastTask?.cancel()
        toastTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 2_600_000_000)
            guard !Task.isCancelled else { return }
            await MainActor.run { self?.toast = nil }
        }
    }

    func pop() {
        if !path.isEmpty { path.removeLast() }
    }

    func courseCount(forTimetable id: Int64) -> Int {
        if id == settings.activeTimetableId { return courses.count }
        return loadCourses(forTimetable: id).count
    }

    // MARK: - Week / schedule helpers

    var currentWeek: Int {
        let raw = Kmp.weekOfDate(
            firstWeekStart: settings.firstWeekStart,
            weekStart: settings.weekStart,
            date: DateUtils.todayString(),
        )
        return min(60, max(1, raw))
    }

    var effectiveWeek: Int { min(60, max(1, selectedWeek ?? currentWeek)) }

    func changeWeek(_ delta: Int) {
        selectedWeek = min(60, max(1, effectiveWeek + delta))
    }

    func backToCurrentWeek() { selectedWeek = nil }

    func orderedDays() -> [Int] {
        let days = Kmp.orderedDays(weekStart: settings.weekStart)
        return days.isEmpty ? [1, 2, 3, 4, 5, 6, 7] : days
    }

    func weekDateStrings(_ week: Int? = nil) -> [String] {
        Kmp.weekDates(week: week ?? effectiveWeek, firstWeekStart: settings.firstWeekStart, weekStart: settings.weekStart)
    }

    func dateForDay(_ day: Int, week: Int? = nil) -> String? {
        let days = orderedDays()
        let dates = weekDateStrings(week)
        guard let idx = days.firstIndex(of: day), let value = dates[safe: idx] else { return nil }
        return value
    }

    func weekRangeLabel(_ week: Int? = nil) -> String {
        let rawDates = weekDateStrings(week)
        let dates = rawDates.compactMap(DateUtils.parseDate)
        guard let first = dates.first, let last = dates.last else { return "" }
        let cal = Calendar(identifier: .gregorian)
        let fm = cal.component(.month, from: first)
        let lm = cal.component(.month, from: last)
        let fd = cal.component(.day, from: first)
        let ld = cal.component(.day, from: last)
        let ly = cal.component(.year, from: last)
        if fm == lm { return "\(fm)月\(fd)日 – \(ld)日" }
        let fy = cal.component(.year, from: first)
        if fy != ly { return "\(fy)年\(fm)月\(fd)日 – \(ly)年\(lm)月\(ld)日" }
        return "\(fm)月\(fd)日 – \(lm)月\(ld)日"
    }

    func courses(inWeek week: Int) -> [Course] {
        courses.filter { Kmp.courseInWeek($0.weeks, week: week) }
    }

    func periodsForDay(_ day: Int, week: Int? = nil) -> [Course] {
        courses(inWeek: week ?? effectiveWeek)
            .filter { $0.dayOfWeek == day }
            .sorted { ($0.startPeriod, $0.name) < ($1.startPeriod, $1.name) }
    }

    func periodTime(_ period: Int) -> PeriodTime? {
        settings.periods.first(where: { $0.period == period })
    }

    func timeRangeLabel(start: Int, end: Int) -> String {
        guard let s = periodTime(start), let e = periodTime(end) else { return "节次未配置" }
        return "\(PeriodTime.clock(s.startMinute))–\(PeriodTime.clock(e.endMinute))"
    }

    func course(byId id: Int64?) -> Course? {
        guard let id else { return nil }
        return courses.first(where: { $0.id == id })
    }

    func defaultWeekStartForNew() -> Int { settings.weekStart }

    func defaultFirstWeekForNew() -> String { settings.firstWeekStart }

    func defaultSemesterForNew() -> String { settings.semesterName }

    private func nextId(_ used: [Int64]) -> Int64 {
        let millis = Int64(Date().timeIntervalSince1970 * 1000)
        var id = max((used.max() ?? 0) + 1, millis)
        while used.contains(id) { id += 1 }
        return id
    }

    // MARK: - Course CRUD / conflict detection

    func findConflicts(_ candidate: Course) -> [BridgeConflict] {
        Kmp.findConflicts(existing: courses, candidate: candidate)
    }

    func upsertCourse(_ input: Course) {
        var updated = input
        if updated.id == 0 {
            updated.id = nextId(courses.map(\.id))
            courses.append(updated)
        } else if let idx = courses.firstIndex(where: { $0.id == updated.id }) {
            courses[idx] = updated
        } else {
            courses.append(updated)
        }
        saveAll()
    }

    func deleteCourse(_ id: Int64) {
        courses.removeAll(where: { $0.id == id })
        saveAll()
    }

    func requestMove(_ course: Course, toDay day: Int, start: Int) -> String? {
        let count = settings.periods.count
        let span = max(1, course.endPeriod - course.startPeriod + 1)
        guard (1...7).contains(day), start >= 1, start + span - 1 <= count else {
            return "目标位置超出当前作息节次范围"
        }
        var moved = course
        moved.dayOfWeek = day
        moved.startPeriod = start
        moved.endPeriod = start + span - 1
        let conflicts = findConflicts(moved)
        if conflicts.isEmpty {
            upsertCourse(moved)
            showToast("已移动到\(DateUtils.weekday(day))第\(start)节")
        } else {
            pendingMove = PendingMove(moved: moved, conflicts: conflicts)
        }
        return nil
    }

    func confirmPendingMove() {
        guard let pending = pendingMove else { return }
        pendingMove = nil
        upsertCourse(pending.moved)
        showToast("已移动并保留冲突提示")
    }

    func dismissPendingMove() { pendingMove = nil }

    // MARK: - Settings versions

    @discardableResult
    func createTimetable(name: String, schoolName: String, semesterName: String, firstWeekStart: String, weekStart: Int, activate: Bool) -> String? {
        do {
            let id = nextId(settings.timetableVersions.map(\.id))
            settings = try Kmp.createTimetable(
                settings: settings, id: id, name: name, schoolName: schoolName,
                semesterName: semesterName, firstWeekStart: firstWeekStart,
                weekStart: weekStart, activate: activate,
            )
            if activate { courses = [] }
            selectedWeek = nil
            saveAll()
            return nil
        } catch { return error.localizedDescription }
    }

    @discardableResult
    func updateTimetable(id: Int64, name: String, schoolName: String, semesterName: String, firstWeekStart: String, weekStart: Int) -> String? {
        do {
            settings = try Kmp.updateTimetable(
                settings: settings, id: id, name: name, schoolName: schoolName,
                semesterName: semesterName, firstWeekStart: firstWeekStart, weekStart: weekStart,
            )
            saveAll()
            return nil
        } catch { return error.localizedDescription }
    }

    func switchTimetable(_ id: Int64) {
        do {
            let switched = try Kmp.switchTimetable(settings: settings, id: id)
            settings = switched
            courses = loadCourses(forTimetable: switched.activeTimetableId)
            selectedWeek = nil
            saveAll()
        } catch { showToast("切换课表失败：\(error.localizedDescription)") }
    }

    func deleteTimetable(_ id: Int64) {
        do {
            let oldActive = settings.activeTimetableId
            let next = try Kmp.deleteTimetable(settings: settings, id: id)
            settings = next
            if oldActive == id { courses = loadCourses(forTimetable: next.activeTimetableId) }
            selectedWeek = nil
            saveAll()
        } catch { showToast(error.localizedDescription) }
    }

    @discardableResult
    func createPeriodSchedule(name: String, periods: [PeriodTime], activate: Bool) -> String? {
        do {
            let id = nextId(settings.periodSchedules.map(\.id))
            settings = try Kmp.createPeriodSchedule(settings: settings, id: id, name: name, periods: periods, activate: activate)
            saveAll()
            return nil
        } catch { return error.localizedDescription }
    }

    @discardableResult
    func updatePeriodSchedule(id: Int64, name: String, periods: [PeriodTime]) -> String? {
        do {
            settings = try Kmp.updatePeriodSchedule(settings: settings, id: id, name: name, periods: periods)
            saveAll()
            return nil
        } catch { return error.localizedDescription }
    }

    func switchPeriodSchedule(_ id: Int64) {
        do {
            settings = try Kmp.switchPeriodSchedule(settings: settings, id: id)
            saveAll()
        } catch { showToast(error.localizedDescription) }
    }

    func deletePeriodSchedule(_ id: Int64, replacementId: Int64) {
        do {
            settings = try Kmp.deletePeriodSchedule(settings: settings, id: id, replacementId: replacementId)
            saveAll()
        } catch { showToast(error.localizedDescription) }
    }

    @discardableResult
    func updateSemester(_ name: String) -> String? {
        let clean = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return "学期名称不能为空" }
        let active = settings.activeTimetable
        return updateTimetable(id: active.id, name: active.name, schoolName: active.schoolName, semesterName: clean, firstWeekStart: active.firstWeekStart, weekStart: active.weekStart)
    }

    @discardableResult
    func updateFirstWeekStart(_ iso: String) -> String? {
        guard !iso.isEmpty else { return "日期格式应为 yyyy-MM-dd" }
        let active = settings.activeTimetable
        return updateTimetable(id: active.id, name: active.name, schoolName: active.schoolName, semesterName: active.semesterName, firstWeekStart: iso, weekStart: active.weekStart)
    }

    func updateWeekStart(_ day: Int) {
        let active = settings.activeTimetable
        _ = updateTimetable(id: active.id, name: active.name, schoolName: active.schoolName, semesterName: active.semesterName, firstWeekStart: active.firstWeekStart, weekStart: day)
    }

    func updateSpacing(_ spacing: TimetableSpacing) {
        settings.timetableSpacing = spacing.rawValue
        saveAll()
    }

    func updateTheme(_ mode: String) {
        settings.themeMode = mode
        saveAll()
    }

    @discardableResult
    func saveApiConfig(preset: String, baseUrl: String, model: String, newKey: String) -> String? {
        let isCustom = preset == "CUSTOM"
        let cleanBase = isCustom ? baseUrl.trimmingCharacters(in: .whitespacesAndNewlines).trimmingCharacters(in: CharacterSet(charactersIn: "/")) : Kmp.defaultByoBaseUrl()
        let cleanModel = model.trimmingCharacters(in: .whitespacesAndNewlines)
        if cleanModel.isEmpty { return "请填写模型名称" }
        if isCustom {
            guard let url = URL(string: cleanBase), let scheme = url.scheme?.lowercased(), scheme == "https" || scheme == "http", let host = url.host, !host.isEmpty else {
                return "Base URL 必须以 http:// 或 https:// 开头"
            }
        }
        let oldEndpoint = settings.apiBaseUrl
        let newKeyClean = newKey.trimmingCharacters(in: .whitespacesAndNewlines)
        if !newKeyClean.isEmpty {
            do { try KeychainStore.saveKey(newKeyClean) } catch { return "API Key 无法写入钥匙串" }
        } else if KeychainStore.hasKey(), oldEndpoint != cleanBase {
            return "更换服务地址时请重新输入 API Key"
        }
        settings.apiPreset = preset
        settings.apiBaseUrl = cleanBase
        settings.apiModel = cleanModel
        apiKeyConfigured = KeychainStore.hasKey()
        saveAll()
        return nil
    }

    func clearApiKey() {
        KeychainStore.deleteKey()
        apiKeyConfigured = false
    }

    // MARK: - Import: preview -> review -> commit

    func openReview(_ draft: ImportDraft) {
        importDraft = draft
        let r = Kmp.review(draft: draft, existing: courses, periodCount: settings.periods.count)
        review = r
        selectedDraftIds = Set(r.entries.filter(\.valid).map(\.draftId))
        path.append(AppRoute.importReview)
    }

    func refreshReview(selectionMode: ReviewSelection = .keep) {
        guard let draft = importDraft else {
            review = nil
            return
        }
        let r = Kmp.review(draft: draft, existing: courses, periodCount: settings.periods.count)
        review = r
        let validIds = Set(r.entries.filter(\.valid).map(\.draftId))
        switch selectionMode {
        case .allValid: selectedDraftIds = validIds
        case .keep: selectedDraftIds = selectedDraftIds.intersection(validIds)
        }
    }

    enum ReviewSelection { case keep, allValid }

    func updateImportEntry(_ draftId: String, course: Course) {
        guard var draft = importDraft, let idx = draft.courses.firstIndex(where: { $0.id == draftId }) else { return }
        let old = draft.courses[idx]
        draft.courses[idx] = DraftCourse(draftId: draftId, course: course, rawText: old.rawText)
        importDraft = draft
        selectedDraftIds.insert(draftId)
        refreshReview()
    }

    func deleteImportEntry(_ draftId: String) {
        guard var draft = importDraft else { return }
        draft.courses.removeAll(where: { $0.id == draftId })
        selectedDraftIds.remove(draftId)
        importDraft = draft
        refreshReview()
    }

    func toggleImportSelection(_ draftId: String) {
        if selectedDraftIds.contains(draftId) { selectedDraftIds.remove(draftId) } else { selectedDraftIds.insert(draftId) }
    }

    func discardImport() {
        importDraft = nil
        review = nil
        selectedDraftIds = []
    }

    @discardableResult
    func confirmImport(replaceExisting: Bool) -> String? {
        guard let draft = importDraft else { return "没有待确认的导入草稿" }
        let latest = Kmp.review(draft: draft, existing: courses, periodCount: settings.periods.count)
        var imported: [Course] = []
        var usedIds = replaceExisting ? [] : courses.map(\.id)
        for entry in latest.entries where selectedDraftIds.contains(entry.draftId) {
            guard entry.valid, var course = entry.normalized else { continue }
            course.id = nextId(usedIds)
            usedIds.append(course.id)
            imported.append(course)
        }
        guard !imported.isEmpty else { return "请至少勾选一门有效课程" }
        if replaceExisting { courses = imported } else { courses.append(contentsOf: imported) }
        if let school = draft.institutionName?.trimmingCharacters(in: .whitespacesAndNewlines), !school.isEmpty,
           school != settings.schoolName {
            let active = settings.activeTimetable
            if let next = try? Kmp.updateTimetable(
                settings: settings, id: active.id, name: active.name, schoolName: school,
                semesterName: active.semesterName, firstWeekStart: active.firstWeekStart, weekStart: active.weekStart,
            ) { settings = next }
        }
        saveAll()
        importDraft = nil
        review = nil
        selectedDraftIds = []
        path = NavigationPath()
        showToast("已导入 \(imported.count) 门课程")
        return nil
    }

    func importPasted(_ raw: String) {
        let text = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return }
        if text.range(of: "(?i)<table|timetable_con|kbgrid_table", options: .regularExpression) != nil {
            guard let adapter = adapters.first else { showToast("缺少学校适配器配置"); return }
            do {
                let draft = try Kmp.parseZfHtml(text, config: adapter)
                openReview(draft)
            } catch { showToast("未能解析课表页 HTML，可改用可见文本或手动添加") }
        } else if let draft = Kmp.parsePastedText(text) {
            openReview(draft)
        } else {
            showToast("没有解析出课程行")
        }
    }

    func importFile(_ url: URL) {
        let accessed = url.startAccessingSecurityScopedResource()
        defer { if accessed { url.stopAccessingSecurityScopedResource() } }
        guard let data = try? Data(contentsOf: url) else { showToast("无法读取文件"); return }
        let ext = url.pathExtension.lowercased()
        guard let text = String(data: data, encoding: .utf8) else { showToast("文件不是 UTF-8 文本"); return }
        if ext == "json" {
            importBackupText(text)
        } else if ext == "html" || ext == "htm" {
            guard let adapter = adapters.first else { showToast("缺少学校适配器配置"); return }
            do {
                openReview(try Kmp.parseZfHtml(text, config: adapter))
            } catch { showToast("文件里没有找到可识别的课表表格") }
        } else {
            importPasted(text)
        }
    }

    func importBackupText(_ text: String) {
        do {
            let decoded = try Kmp.decodeBackup(text)
            let courses = decoded.enumerated().map { idx, course in
                DraftCourse(draftId: "backup-\(idx)-\(course.name)", course: course, rawText: "")
            }
            let draft = ImportDraft(source: "BACKUP_JSON", sourceLabel: "JSON 备份", institutionName: nil, courses: courses, issues: [])
            openReview(draft)
        } catch { showToast("JSON 备份无法解析") }
    }

    func exportBackupURL() -> URL? {
        do {
            let text = try Kmp.encodeBackup(courses: courses)
            let f = DateFormatter()
            f.dateFormat = "yyyyMMdd-HHmm"
            let url = FileManager.default.temporaryDirectory
                .appendingPathComponent("course-timetable-\(f.string(from: Date())).json")
            try text.write(to: url, atomically: true, encoding: .utf8)
            return url
        } catch {
            showToast("导出备份失败")
            return nil
        }
    }

    // MARK: - BYO recognition

    func startByoText(_ text: String) {
        byoPrefill = Kmp.prepareByoText(text)
        path.append(AppRoute.importByo(useScreenshot: false))
    }

    func finishByoResponse(_ body: String, imageSource: Bool, failure: String? = nil) {
        if let failure {
            showByoFailure(failure)
            return
        }
        let result = Kmp.parseByoResponse(body: body, imageSource: imageSource)
        if result.ok, let draftJson = result.draftJson,
           let draft = try? JSONDecoder().decode(ImportDraft.self, from: Data(draftJson.utf8)) {
            byoPrefill = nil
            openReview(draft)
        } else {
            showByoFailure(result.error ?? "识别失败")
        }
    }

    private func showByoFailure(_ message: String) {
        byoErrorMessage = message
        showToast(message)
    }

    @Published var byoErrorMessage: String?

    func loadCourses(forTimetable id: Int64) -> [Course] {
        let dir = Self.coursesDirectory()
        let url = dir.appendingPathComponent("\(id).json")
        guard let data = try? Data(contentsOf: url),
              let decoded = try? JSONDecoder().decode([Course].self, from: data) else { return [] }
        return decoded
    }

    private static func coursesDirectory() -> URL {
        let base = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        let dir = base.appendingPathComponent("Courses", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }
}
