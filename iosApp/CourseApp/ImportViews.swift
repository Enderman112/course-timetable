import SwiftUI
import UniformTypeIdentifiers

struct ImportRootView: View {
    @EnvironmentObject private var model: AppModel
    @State private var showFileImporter = false

    var body: some View {
        ZStack {
            ScreenBackground()
            VStack(spacing: 0) {
                BackButton(title: "导入课表") { model.pop() }
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        NoticeBanner(text: "所有来源都走同一条路：解析为草稿，然后进入校对页。只有你确认后，课程才会写入本地。预览阶段不会改动已有课程。")
                        importRow(
                            icon: "building.columns", title: "教务直连", subtitle: "先选择学校，再在应用内登录教务系统；读取的课表仍会先进入校对页。",
                        ) { model.path.append(AppRoute.importSchools) }
                        importRow(
                            icon: "doc", title: "文件导入", subtitle: "选择课表页 HTML、文本课表，或本 App 导出的 JSON 备份。",
                        ) { showFileImporter = true }
                        importRow(
                            icon: "doc.on.clipboard", title: "粘贴文本", subtitle: "粘贴可见课表文字或课程行；也可粘贴正方课表 HTML 在本机解析。",
                        ) { model.path.append(AppRoute.importPaste) }
                        importRow(
                            icon: "sparkles", title: "用户 API 识别", subtitle: "DeepSeek 或你配置的 OpenAI 兼容服务。只发送脱敏后的可见表格文本或所选截图。",
                        ) { model.path.append(AppRoute.importByo(useScreenshot: false)) }
                        importRow(
                            icon: "square.and.pencil", title: "手动添加", subtitle: "直接录入一门课程，不经过解析，也不需要确认预览。",
                        ) { model.path.append(AppRoute.courseEditor(editId: nil)) }
                        Text("隐私：HTML 与文件解析都在本机完成。用户 API 路径不会发送 Cookie、密码、完整 HTML 或网址。")
                            .font(.system(size: 12)).foregroundStyle(.secondary)
                            .padding(.horizontal, 4).padding(.top, 4)
                    }
                    .padding(.horizontal, 18).padding(.bottom, 24)
                }
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .navigationBarBackButtonHidden(true)
        .fileImporter(
            isPresented: $showFileImporter,
            allowedContentTypes: [.plainText, .html, .json],
            allowsMultipleSelection: false,
        ) { result in
            if case .success(let urls) = result, let url = urls.first {
                model.importFile(url)
            }
        }
    }

    private func importRow(icon: String, title: String, subtitle: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(alignment: .top, spacing: 14) {
                Image(systemName: icon)
                    .font(.system(size: 18, weight: .semibold))
                    .foregroundStyle(Brand.primary)
                    .frame(width: 44, height: 44)
                    .background(Brand.mint.opacity(0.75), in: Circle())
                VStack(alignment: .leading, spacing: 4) {
                    Text(title).font(.system(size: 17, weight: .semibold)).foregroundStyle(.primary)
                    Text(subtitle).font(.system(size: 12)).foregroundStyle(.secondary)
                        .multilineTextAlignment(.leading).fixedSize(horizontal: false, vertical: true)
                }
                Spacer(minLength: 4)
                Image(systemName: "chevron.right").font(.system(size: 12, weight: .semibold)).foregroundStyle(.secondary).padding(.top, 14)
            }
            .padding(14)
            .background(Color.white.opacity(0.72), in: RoundedRectangle(cornerRadius: 16))
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(Color.black.opacity(0.06)))
        }
        .buttonStyle(.plain)
    }
}

struct ImportSchoolsView: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        ZStack {
            ScreenBackground()
            VStack(spacing: 0) {
                BackButton(title: "选择学校") { model.pop() }
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        Text("先选择你的学校。登录方式、入口地址与课表页字段由各自学校的适配器配置决定。")
                            .font(.system(size: 13)).foregroundStyle(.secondary)
                        NoticeBanner(text: "在应用内登录并打开个人课表查询页面。读取课表后仍会进入校对页，只有确认后才会写入本地。")
                        SectionLabel(text: "已适配学校")
                        ForEach(model.adapters) { adapter in
                            Button {
                                model.path.append(AppRoute.zhengWeb(adapterId: adapter.id))
                            } label: {
                                HStack(alignment: .top, spacing: 12) {
                                    Image(systemName: "graduationcap.fill")
                                        .foregroundStyle(Brand.primary)
                                        .frame(width: 40, height: 40)
                                        .background(Brand.mint.opacity(0.75), in: Circle())
                                    VStack(alignment: .leading, spacing: 4) {
                                        HStack(spacing: 6) {
                                            Text(adapter.schoolName).font(.system(size: 17, weight: .semibold))
                                            Pill(text: "已适配", foreground: Brand.green, background: Brand.green.opacity(0.14))
                                        }
                                        Text(adapter.systemLabel).font(.system(size: 13)).foregroundStyle(.secondary)
                                        Text("第一周起始 \(adapter.firstWeekStartDate ?? "未设置") · 应用内登录后打开个人课表查询")
                                            .font(.system(size: 12)).foregroundStyle(.secondary)
                                            .multilineTextAlignment(.leading)
                                    }
                                    Spacer(minLength: 0)
                                    Image(systemName: "chevron.right").foregroundStyle(.secondary).padding(.top, 8)
                                }
                                .padding(14)
                                .background(Color.white.opacity(0.72), in: RoundedRectangle(cornerRadius: 16))
                                .overlay(RoundedRectangle(cornerRadius: 16).stroke(Color.black.opacity(0.06)))
                            }
                            .buttonStyle(.plain)
                        }
                        SectionLabel(text: "没有找到你的学校？")
                        fallbackRow(icon: "questionmark.circle", title: "其他学校（未适配）", subtitle: "提交脱敏后的课表页 HTML 或截图，帮助我们补充适配。") {
                            model.path.append(AppRoute.adaptHelp)
                        }
                        fallbackRow(icon: "sparkles", title: "用户 API 识别", subtitle: "作为教务直连失败或未适配时的回退路径，只发送脱敏表格文字或你选择的截图。") {
                            model.path.append(AppRoute.importByo(useScreenshot: false))
                        }
                        Text("也可以使用文件导入、粘贴文本或手动添加。所有导入结果都会先进入同一个校对页。")
                            .font(.system(size: 12)).foregroundStyle(.secondary).padding(.horizontal, 4)
                    }
                    .padding(.horizontal, 18).padding(.bottom, 24)
                }
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .navigationBarBackButtonHidden(true)
    }

    private func fallbackRow(icon: String, title: String, subtitle: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: icon).font(.system(size: 17)).foregroundStyle(Brand.primary)
                    .frame(width: 38, height: 38).background(Brand.mint.opacity(0.7), in: Circle())
                VStack(alignment: .leading, spacing: 3) {
                    Text(title).font(.system(size: 15, weight: .semibold))
                    Text(subtitle).font(.system(size: 12)).foregroundStyle(.secondary).multilineTextAlignment(.leading)
                }
                Spacer(minLength: 0)
                Image(systemName: "chevron.right").font(.system(size: 12)).foregroundStyle(.secondary)
            }
            .padding(12)
            .background(Color.white.opacity(0.72), in: RoundedRectangle(cornerRadius: 14))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(Color.black.opacity(0.06)))
        }
        .buttonStyle(.plain)
    }
}

struct ImportPasteView: View {
    @EnvironmentObject private var model: AppModel
    @State private var text = ""

    var body: some View {
        ZStack {
            ScreenBackground()
            VStack(spacing: 0) {
                BackButton(title: "粘贴文本") { model.pop() }
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        NoticeBanner(text: "支持纯文本课程行，也支持粘贴正方课表页 HTML（只在本机解析）。不会在这里调用任何外部 API。")
                        ZStack(alignment: .topLeading) {
                            TextEditor(text: $text)
                                .font(.system(size: 14))
                                .frame(minHeight: 240)
                                .scrollContentBackground(.hidden)
                                .padding(6)
                                .background(Color.white.opacity(0.72), in: RoundedRectangle(cornerRadius: 14))
                                .overlay(RoundedRectangle(cornerRadius: 14).stroke(Color.black.opacity(0.12)))
                                .accessibilityIdentifier("import_paste_text")
                            if text.isEmpty {
                                Text("例如：高等数学 @A101，周一 1-2节，1-16周，张老师")
                                    .font(.system(size: 13)).foregroundStyle(.secondary).padding(.horizontal, 16).padding(.vertical, 16)
                                    .allowsHitTesting(false)
                            }
                        }
                        Text("生成预览不会保存课程。请勿粘贴账号、密码或 Cookie。")
                            .font(.system(size: 12)).foregroundStyle(.secondary).padding(.horizontal, 4)
                    }
                    .padding(.horizontal, 18).padding(.bottom, 24)
                }
                Button {
                    model.importPasted(text)
                } label: {
                    Text("生成校对预览")
                }
                .buttonStyle(PrimaryButtonStyle())
                .disabled(text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                .opacity(text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? 0.4 : 1)
                .padding(.horizontal, 18).padding(.bottom, 12)
                .accessibilityIdentifier("import_paste_generate")
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .navigationBarBackButtonHidden(true)
    }
}

struct ImportReviewView: View {
    @EnvironmentObject private var model: AppModel
    @State private var editingEntry: BridgeEntry?
    @State private var showReplaceConfirm = false

    var body: some View {
        ZStack {
            ScreenBackground()
            if let review = model.review, let draft = model.importDraft {
                VStack(spacing: 0) {
                    BackButton(title: "校对预览") { model.pop() }
                    ScrollView {
                        VStack(alignment: .leading, spacing: 12) {
                            NoticeBanner(text: "还没有写入本地。请检查课程信息、无效项、重复项与冲突；逐项修改后，确认时才会保存。来源：\(draft.sourceLabel)。")
                            reviewSummary(review)
                            ForEach(review.entries) { entry in
                                entryCard(entry)
                            }
                            if !review.issues.isEmpty {
                                SectionLabel(text: "解析提示")
                                ForEach(review.issues) { issue in
                                    VStack(alignment: .leading, spacing: 4) {
                                        Text(issue.message).font(.system(size: 13, weight: .semibold)).foregroundStyle(Brand.red)
                                        if !issue.rawText.isEmpty {
                                            Text(issue.rawText).font(.system(size: 11)).foregroundStyle(.secondary).textSelection(.enabled)
                                        }
                                    }
                                    .padding(12).frame(maxWidth: .infinity, alignment: .leading)
                                    .background(Color(hex: 0xFCEDEA), in: RoundedRectangle(cornerRadius: 12))
                                }
                            }
                        }
                        .padding(.horizontal, 18).padding(.bottom, 20)
                    }
                    bottomBar
                }
            } else {
                VStack(spacing: 12) {
                    BackButton(title: "校对预览") { model.pop() }
                    Spacer()
                    Text("没有待校对的导入").foregroundStyle(.secondary)
                    Spacer()
                }
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .navigationBarBackButtonHidden(true)
        .sheet(item: $editingEntry) { entry in
            ReviewEntryEditorView(entry: entry) { updated in
                model.updateImportEntry(entry.draftId, course: updated)
            }
        }
        .confirmationDialog("替换当前课表？", isPresented: $showReplaceConfirm, titleVisibility: .visible) {
            Button("替换并保存", role: .destructive) {
                _ = model.confirmImport(replaceExisting: true)
            }
            Button("取消", role: .cancel) {}
        } message: {
            Text("当前课表的全部课程会被替换为本次勾选的导入结果；其他课表版本不受影响。")
        }
    }

    private var bottomBar: some View {
        VStack(spacing: 8) {
            HStack(spacing: 10) {
                Button {
                    if let error = model.confirmImport(replaceExisting: false) { model.showToast(error) }
                } label: {
                    Text("追加到当前课表")
                        .font(.system(size: 15, weight: .semibold))
                        .frame(maxWidth: .infinity).padding(.vertical, 13)
                        .foregroundStyle(Brand.primary)
                        .background(Color.white.opacity(0.85), in: Capsule())
                        .overlay(Capsule().stroke(Brand.primary.opacity(0.25)))
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("review_confirm_append")

                Button {
                    showReplaceConfirm = true
                } label: {
                    Text("替换当前课表")
                        .font(.system(size: 15, weight: .semibold))
                        .frame(maxWidth: .infinity).padding(.vertical, 13)
                        .foregroundStyle(.white)
                        .background(Brand.primary, in: Capsule())
                }
                .buttonStyle(.plain)
                .disabled(model.selectedDraftIds.isEmpty)
                .opacity(model.selectedDraftIds.isEmpty ? 0.45 : 1)
            }
            Button("放弃本次导入") {
                model.discardImport()
                model.pop()
            }
            .font(.system(size: 12, weight: .medium))
            .foregroundStyle(.secondary)
        }
        .padding(.horizontal, 18).padding(.top, 10).padding(.bottom, 8)
        .background(.ultraThinMaterial)
    }

    private func reviewSummary(_ review: BridgeReview) -> some View {
        let valid = review.entries.filter(\.valid).count
        let invalid = review.entries.count - valid
        let duplicates = review.entries.filter { !$0.duplicates.isEmpty }.count
        let conflicts = review.entries.filter { !$0.conflicts.isEmpty }.count
        return HStack(spacing: 8) {
            Pill(text: "有效 \(valid)", foreground: Brand.green, background: Brand.green.opacity(0.14))
            Pill(text: "无效 \(invalid)", foreground: Brand.red, background: Brand.red.opacity(0.12))
            Pill(text: "重复 \(duplicates)", foreground: Brand.amber, background: Brand.amber.opacity(0.14))
            Pill(text: "冲突 \(conflicts)", foreground: Brand.amber, background: Brand.amber.opacity(0.14))
            Spacer(minLength: 0)
        }
    }

    private func entryCard(_ entry: BridgeEntry) -> some View {
        let course = entry.normalized ?? entry.original
        let selected = model.selectedDraftIds.contains(entry.draftId)
        return VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .top, spacing: 10) {
                Button {
                    model.toggleImportSelection(entry.draftId)
                } label: {
                    Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                        .font(.system(size: 22))
                        .foregroundStyle(entry.valid ? (selected ? Brand.primary : .secondary) : .gray.opacity(0.45))
                }
                .buttonStyle(.plain)
                .disabled(!entry.valid)
                .accessibilityLabel(selected ? "取消勾选" : "勾选")

                VStack(alignment: .leading, spacing: 4) {
                    Text(course.name.isEmpty ? "未命名课程" : course.name)
                        .font(.system(size: 16, weight: .semibold))
                    if !course.teacher.isEmpty || !course.room.isEmpty {
                        Text([course.teacher, course.room].filter { !$0.isEmpty }.joined(separator: " · "))
                            .font(.system(size: 12)).foregroundStyle(.secondary)
                    }
                    Text("\(DateUtils.weekday(course.dayOfWeek)) 第\(course.startPeriod)–\(course.endPeriod)节 · \(course.weeks)")
                        .font(.system(size: 12)).foregroundStyle(.secondary)
                    if !course.note.isEmpty {
                        Text(course.note).font(.system(size: 12)).foregroundStyle(.secondary)
                    }
                }
                Spacer(minLength: 0)
                VStack(spacing: 8) {
                    Button("修改") { editingEntry = entry }
                        .font(.system(size: 12, weight: .semibold)).foregroundStyle(Brand.primary)
                    Button("删除") {
                        model.deleteImportEntry(entry.draftId)
                    }
                    .font(.system(size: 12, weight: .semibold)).foregroundStyle(Brand.red)
                }
            }
            if entry.valid && !entry.hasWarnings && entry.errors.isEmpty {
                EmptyView()
            } else {
                VStack(alignment: .leading, spacing: 3) {
                    ForEach(entry.errors, id: \.self) { Text("· \($0)").font(.system(size: 12)).foregroundStyle(Brand.red) }
                    ForEach(entry.duplicates, id: \.self) { Text("· \($0)").font(.system(size: 12)).foregroundStyle(Brand.amber) }
                    ForEach(entry.conflicts, id: \.self) { Text("· \($0)").font(.system(size: 12)).foregroundStyle(Brand.amber) }
                }
            }
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color.white.opacity(0.74), in: RoundedRectangle(cornerRadius: 14))
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(Color.black.opacity(0.07)))
    }
}

struct ReviewEntryEditorView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.dismiss) private var dismiss
    let entry: BridgeEntry
    let onSave: (Course) -> Void

    @State private var course: Course
    @State private var weeksText: String

    init(entry: BridgeEntry, onSave: @escaping (Course) -> Void) {
        self.entry = entry
        self.onSave = onSave
        let base = entry.normalized ?? entry.original
        _course = State(initialValue: base)
        _weeksText = State(initialValue: base.weeks)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("课程") {
                    TextField("课程名 *", text: $course.name)
                    TextField("教师", text: $course.teacher)
                    TextField("教室", text: $course.room)
                    TextField("备注", text: $course.note, axis: .vertical)
                }
                Section("时间安排") {
                    Picker("星期几", selection: $course.dayOfWeek) {
                        ForEach(1...7, id: \.self) { Text(DateUtils.weekday($0)).tag($0) }
                    }
                    Stepper("开始节次：第 \(course.startPeriod) 节", value: $course.startPeriod, in: 1...max(1, model.settings.periods.count))
                    Stepper("结束节次：第 \(course.endPeriod) 节", value: $course.endPeriod, in: 1...max(1, model.settings.periods.count))
                    TextField("周次（如 1-8,10-16双）", text: $weeksText)
                    if let canonical = Kmp.canonicalWeeks(weeksText) {
                        Text("规范写法：\(canonical)").font(.caption).foregroundStyle(.secondary)
                    } else {
                        Text("周次格式无效").font(.caption).foregroundStyle(Brand.red)
                    }
                }
                Section("类型") {
                    Picker("课程类型", selection: $course.scheduleType) {
                        Text("正常上课").tag("REGULAR")
                        Text("调课").tag("RESCHEDULED")
                        Text("补课").tag("MAKEUP")
                    }
                }
            }
            .navigationTitle("修改导入项")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("取消") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") {
                        guard let canonical = Kmp.canonicalWeeks(weeksText) else {
                            model.showToast("周次格式无效"); return
                        }
                        guard course.startPeriod <= course.endPeriod else {
                            model.showToast("结束节次不能早于开始节次"); return
                        }
                        course.weeks = canonical
                        course.name = course.name.trimmingCharacters(in: .whitespacesAndNewlines)
                        onSave(course)
                        dismiss()
                    }
                }
            }
        }
    }
}
