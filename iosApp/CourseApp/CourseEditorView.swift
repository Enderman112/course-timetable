import SwiftUI

struct CourseEditorView: View {
    @EnvironmentObject private var model: AppModel
    let editId: Int64?

    @State private var loaded = false
    @State private var course: Course = Course.blank()
    @State private var weeksText = "1-16"
    @State private var showDeleteConfirm = false

    private var isEditing: Bool { editId != nil }
    private var periodCount: Int { max(1, model.settings.periods.count) }
    private var conflicts: [BridgeConflict] {
        var candidate = course
        candidate.weeks = Kmp.canonicalWeeks(weeksText) ?? weeksText
        return model.findConflicts(candidate)
    }

    var body: some View {
        ZStack {
            ScreenBackground()
            VStack(spacing: 0) {
                BackButton(title: isEditing ? "编辑课程" : "添加课程") {
                    if isEditing { model.showToast("修改尚未保存") }
                    model.pop()
                }
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        CardSurface {
                            VStack(alignment: .leading, spacing: 12) {
                                InputField(title: "课程名 *", text: $course.name)
                                HStack(spacing: 10) {
                                    InputField(title: "教师", text: $course.teacher)
                                    InputField(title: "教室", text: $course.room)
                                }
                                InputField(title: "备注", text: $course.note, axis: .vertical)
                                VStack(alignment: .leading, spacing: 8) {
                                    FieldLabel(text: "课程颜色")
                                    HStack(spacing: 10) {
                                        ForEach(Array(Course.palette.enumerated()), id: \.offset) { _, argb in
                                            Button {
                                                course.colorArgb = argb
                                            } label: {
                                                Circle().fill(Color(argb: argb)).frame(width: 30, height: 30)
                                                    .overlay(Circle().stroke(Color.white, lineWidth: course.colorArgb == argb ? 2.5 : 0))
                                                    .overlay(Circle().stroke(Color.black.opacity(0.15), lineWidth: 0.6))
                                                    .frame(width: 34, height: 34)
                                            }
                                            .buttonStyle(.plain)
                                            .accessibilityLabel("选择颜色")
                                        }
                                    }
                                }
                            }
                        }

                        CardSurface {
                            VStack(alignment: .leading, spacing: 12) {
                                Text("时间安排").font(.system(size: 17, weight: .semibold))
                                FieldLabel(text: "星期几")
                                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 5), count: 7), spacing: 5) {
                                    ForEach(1...7, id: \.self) { day in
                                        Button {
                                            course.dayOfWeek = day
                                        } label: {
                                            Text(DateUtils.weekday(day))
                                                .font(.system(size: 12, weight: .semibold))
                                                .foregroundStyle(course.dayOfWeek == day ? .white : .primary)
                                                .frame(maxWidth: .infinity)
                                                .padding(.vertical, 8)
                                                .background(course.dayOfWeek == day ? Brand.primary : Color.white.opacity(0.7), in: Capsule())
                                                .overlay(Capsule().stroke(course.dayOfWeek == day ? Color.clear : Color.black.opacity(0.08)))
                                        }
                                        .buttonStyle(.plain)
                                    }
                                }
                                HStack(spacing: 10) {
                                    periodPicker(title: "开始节次", selection: $course.startPeriod)
                                    periodPicker(title: "结束节次", selection: $course.endPeriod)
                                }
                                .onChange(of: course.startPeriod) { _, newValue in
                                    if course.endPeriod < newValue { course.endPeriod = min(periodCount, newValue + 1) }
                                }
                                Text("上课时间 \(model.timeRangeLabel(start: course.startPeriod, end: course.endPeriod)) · 共 \(max(1, course.endPeriod - course.startPeriod + 1)) 节")
                                    .font(.system(size: 12)).foregroundStyle(.secondary)
                                VStack(alignment: .leading, spacing: 5) {
                                    FieldLabel(text: "上课周次 *")
                                    TextField("例如 1-8,10-16双", text: $weeksText)
                                        .textFieldStyle(.plain)
                                        .padding(.horizontal, 12).padding(.vertical, 11)
                                        .background(Color.white.opacity(0.75), in: RoundedRectangle(cornerRadius: 12))
                                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(Brand.primary.opacity(0.15)))
                                    if let canonical = Kmp.canonicalWeeks(weeksText) {
                                        Text("规范写法：\(canonical)").font(.system(size: 12)).foregroundStyle(.secondary)
                                    } else {
                                        Text("支持单周、双周与多段，例如：1-8单,10-16双 或 1-8,10-16双")
                                            .font(.system(size: 12)).foregroundStyle(Brand.red)
                                    }
                                }
                                FieldLabel(text: "课程类型")
                                HStack(spacing: 8) {
                                    ChoiceChip(title: "正常上课", selected: course.scheduleType == "REGULAR") { course.scheduleType = "REGULAR" }
                                    ChoiceChip(title: "调课", selected: course.scheduleType == "RESCHEDULED") { course.scheduleType = "RESCHEDULED" }
                                    ChoiceChip(title: "补课", selected: course.scheduleType == "MAKEUP") { course.scheduleType = "MAKEUP" }
                                }
                            }
                        }

                        if !conflicts.isEmpty {
                            VStack(alignment: .leading, spacing: 5) {
                                Text("时间冲突：与以下 \(conflicts.count) 门课程重叠").font(.system(size: 14, weight: .semibold)).foregroundStyle(Brand.red)
                                ForEach(conflicts) { conflict in
                                    Text("· \(conflict.otherCourseName)，\(DateUtils.weekday(conflict.dayOfWeek))第\(conflict.overlapStartPeriod)–\(conflict.overlapEndPeriod)节，第 \(conflict.overlapWeeks.map(String.init).joined(separator: ",")) 周")
                                        .font(.system(size: 12)).foregroundStyle(Brand.red)
                                }
                                Text("可以继续保存；冲突课程会同时显示在同一格内。").font(.system(size: 11)).foregroundStyle(.secondary)
                            }
                            .padding(12)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(Color(hex: 0xFCEDEA), in: RoundedRectangle(cornerRadius: 12))
                        }

                        if isEditing {
                            Button(role: .destructive) { showDeleteConfirm = true } label: {
                                Label("删除这门课程", systemImage: "trash")
                                    .font(.system(size: 15, weight: .semibold))
                                    .foregroundStyle(Brand.red)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 12)
                                    .background(Color.white.opacity(0.65), in: Capsule())
                                    .overlay(Capsule().stroke(Brand.red.opacity(0.2)))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal, 18)
                    .padding(.bottom, 24)
                }
            }
            VStack {
                Spacer()
                Button(action: save) { Text("保存课程") }
                    .buttonStyle(PrimaryButtonStyle())
                    .padding(.horizontal, 18).padding(.bottom, 12)
                    .background(.ultraThinMaterial)
                    .accessibilityIdentifier("save_course")
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .navigationBarBackButtonHidden(true)
        .onAppear(perform: load)
        .confirmationDialog("删除这门课程？", isPresented: $showDeleteConfirm, titleVisibility: .visible) {
            Button("删除", role: .destructive) {
                if let editId { model.deleteCourse(editId) }
                model.pop()
            }
            Button("取消", role: .cancel) {}
        } message: { Text("删除后无法恢复，桌面小组件也会更新。") }
    }

    private func periodPicker(title: String, selection: Binding<Int>) -> some View {
        VStack(alignment: .leading, spacing: 5) {
            FieldLabel(text: title)
            Menu {
                ForEach(1...periodCount, id: \.self) { p in
                    Button("第 \(p) 节") { selection.wrappedValue = p }
                }
            } label: {
                HStack {
                    Text("第 \(selection.wrappedValue) 节").foregroundStyle(.primary)
                    Spacer()
                    Image(systemName: "chevron.up.chevron.down").font(.system(size: 11)).foregroundStyle(.secondary)
                }
                .padding(.horizontal, 12).padding(.vertical, 11)
                .background(Color.white.opacity(0.75), in: RoundedRectangle(cornerRadius: 12))
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.black.opacity(0.1)))
            }
        }
    }

    private func load() {
        guard !loaded else { return }
        loaded = true
        if let existing = model.course(byId: editId) {
            course = existing
            weeksText = existing.weeks
        } else {
            let today = model.isDayView ? model.dayViewDay : DateUtils.dayOfWeek(Date())
            course = Course.blank(day: today, start: 1, periods: periodCount)
            weeksText = "1-16"
        }
    }

    private func save() {
        let cleanName = course.name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanName.isEmpty else { model.showToast("请填写课程名"); return }
        guard course.startPeriod >= 1, course.endPeriod <= periodCount, course.startPeriod <= course.endPeriod else {
            model.showToast("结束节次不能早于开始节次")
            return
        }
        guard let canonical = Kmp.canonicalWeeks(weeksText) else {
            model.showToast("周次格式无效，例如：1-8,10-16双")
            return
        }
        course.name = cleanName
        course.teacher = course.teacher.trimmingCharacters(in: .whitespacesAndNewlines)
        course.room = course.room.trimmingCharacters(in: .whitespacesAndNewlines)
        course.note = course.note.trimmingCharacters(in: .whitespacesAndNewlines)
        course.weeks = canonical
        model.upsertCourse(course)
        model.showToast("已保存")
        model.pop()
    }
}
