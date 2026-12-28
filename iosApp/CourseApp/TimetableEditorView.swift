import SwiftUI

struct TimetableEditorView: View {
    @EnvironmentObject private var model: AppModel
    let sourceId: Int64?
    let editId: Int64?

    @State private var loaded = false
    @State private var name = ""
    @State private var schoolName = ""
    @State private var semesterName = ""
    @State private var firstWeekStart = ""
    @State private var weekStart = 1
    @State private var sourceForCopy: TimetableProfile?

    private var isEditing: Bool { editId != nil }
    private var title: String {
        if isEditing { return "编辑课表版本" }
        if sourceId != nil { return "复制课表版本" }
        return "新建课表版本"
    }

    private var firstWeekDateBinding: Binding<Date> {
        Binding(
            get: { DateUtils.parseDate(firstWeekStart) ?? Date() },
            set: { firstWeekStart = DateUtils.iso($0) },
        )
    }

    var body: some View {
        ZStack {
            ScreenBackground()
            VStack(spacing: 0) {
                BackButton(title: title) { model.pop() }
                ScrollView {
                    VStack(alignment: .leading, spacing: 14) {
                        NoticeBanner(text: noticeText)
                        CardSurface {
                            VStack(alignment: .leading, spacing: 14) {
                                InputField(title: "课表名称 *", text: $name)
                                InputField(title: "学校名称", text: $schoolName)
                                Text("显示在首页标题，例如“湖州师范大学 课表”；留空时只显示“课表”。")
                                    .font(.system(size: 12)).foregroundStyle(.secondary)
                                InputField(title: "学期名称", text: $semesterName)
                                VStack(alignment: .leading, spacing: 4) {
                                    DatePicker("第一周起始日", selection: firstWeekDateBinding, displayedComponents: .date)
                                        .font(.system(size: 15, weight: .medium))
                                    Text("第 1 周包含这一天，格式：yyyy-MM-dd").font(.system(size: 12)).foregroundStyle(.secondary)
                                }
                                Divider()
                                Text("每周起始日").font(.system(size: 15, weight: .semibold))
                                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: 7), spacing: 6) {
                                    ForEach(1...7, id: \.self) { day in
                                        Button {
                                            weekStart = day
                                        } label: {
                                            Text(DateUtils.weekday(day))
                                                .font(.system(size: 12, weight: .semibold))
                                                .foregroundStyle(weekStart == day ? .white : .primary)
                                                .frame(maxWidth: .infinity)
                                                .padding(.vertical, 8)
                                                .background(weekStart == day ? Brand.primary : Color.white.opacity(0.7), in: Capsule())
                                        }
                                        .buttonStyle(.plain)
                                    }
                                }
                            }
                        }
                    }
                    .padding(.horizontal, 18)
                    .padding(.bottom, 24)
                }
            }
            VStack {
                Spacer()
                Button(action: save) {
                    Text(primaryActionTitle)
                }
                .buttonStyle(PrimaryButtonStyle())
                .padding(.horizontal, 18)
                .padding(.bottom, 12)
                .background(.ultraThinMaterial)
                .accessibilityIdentifier("save_timetable_version")
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .navigationBarBackButtonHidden(true)
        .onAppear(perform: load)
    }

    private var noticeText: String {
        if let sourceForCopy {
            return "将从《\(sourceForCopy.name)》复制 \(model.courseCount(forTimetable: sourceForCopy.id)) 门课程，保存后立即切换为当前课表；原课表保持不变。"
        }
        if isEditing {
            return "正在编辑《\(name)》。修改名称或学校不会改动该版本的课程，修改周次后请检查已有课程。"
        }
        return "新建一个空白课表版本，独立保存学校、学期、周次和课程；保存后立即切换为当前课表。"
    }

    private var primaryActionTitle: String {
        isEditing ? "保存修改" : (sourceId != nil ? "创建副本并启用" : "创建并启用")
    }

    private func load() {
        guard !loaded else { return }
        loaded = true
        if let editId, let profile = model.settings.timetableVersions.first(where: { $0.id == editId }) {
            name = profile.name
            schoolName = profile.schoolName
            semesterName = profile.semesterName
            firstWeekStart = profile.firstWeekStart
            weekStart = profile.weekStart
        } else if let sourceId, let profile = model.settings.timetableVersions.first(where: { $0.id == sourceId }) {
            sourceForCopy = profile
            name = "\(profile.name) 副本"
            schoolName = profile.schoolName
            semesterName = profile.semesterName
            firstWeekStart = profile.firstWeekStart
            weekStart = profile.weekStart
        } else {
            name = model.settings.name
            schoolName = ""
            semesterName = model.settings.semesterName
            firstWeekStart = model.settings.firstWeekStart
            weekStart = model.settings.weekStart
        }
    }

    private func save() {
        let cleanName = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanSchool = schoolName.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanSemester = semesterName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanName.isEmpty else { model.showToast("课表名称不能为空"); return }
        guard !cleanSemester.isEmpty else { model.showToast("学期名称不能为空"); return }
        guard let date = DateUtils.parseDate(firstWeekStart) else { model.showToast("第一周起始日格式应为 yyyy-MM-dd"); return }
        let iso = DateUtils.iso(date)

        if let editId {
            if let error = model.updateTimetable(
                id: editId, name: cleanName, schoolName: cleanSchool, semesterName: cleanSemester,
                firstWeekStart: iso, weekStart: weekStart,
            ) {
                model.showToast(error)
            } else {
                model.showToast("课表信息已保存")
                model.pop()
            }
            return
        }

        let copies = sourceId.map { model.loadCourses(forTimetable: $0) } ?? []
        if let error = model.createTimetable(
            name: cleanName, schoolName: cleanSchool, semesterName: cleanSemester,
            firstWeekStart: iso, weekStart: weekStart, activate: true,
        ) {
            model.showToast(error)
            return
        }
        if !copies.isEmpty {
            let base = copies.map(\.id).max() ?? 0
            model.courses = copies.enumerated().map { index, course in
                var copy = course
                copy.id = base + Int64(index) + 1
                return copy
            }
            model.persistCurrentCourses()
        }
        model.showToast("已复制并切换到《\(cleanName)》，共 \(copies.count) 门课程")
        model.pop()
    }
}
