import SwiftUI
import UniformTypeIdentifiers
import UIKit

struct ShareItem: Identifiable {
    let id = UUID()
    let url: URL
}

struct ActivitySheet: UIViewControllerRepresentable {
    let items: [Any]

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }

    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}

struct SettingsRowView: View {
    let icon: String
    let title: String
    let subtitle: String
    var trailingText: String? = nil
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(alignment: .center, spacing: 12) {
                Image(systemName: icon)
                    .font(.system(size: 17, weight: .medium))
                    .foregroundStyle(Brand.primaryDark)
                    .frame(width: 38, height: 38)
                    .background(Brand.mint.opacity(0.8), in: Circle())
                VStack(alignment: .leading, spacing: 3) {
                    Text(title).font(.system(size: 16, weight: .semibold)).foregroundStyle(.primary)
                    Text(subtitle)
                        .font(.system(size: 12))
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.leading)
                        .fixedSize(horizontal: false, vertical: true)
                }
                Spacer(minLength: 4)
                if let trailingText {
                    Text(trailingText).font(.system(size: 12, weight: .semibold)).foregroundStyle(Brand.primary)
                }
                Image(systemName: "chevron.right").font(.system(size: 12, weight: .semibold)).foregroundStyle(.secondary)
            }
            .padding(.vertical, 11)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

private struct CardDivider: View {
    var body: some View {
        Rectangle().fill(Color.black.opacity(0.06)).frame(height: 1)
    }
}

struct SettingsHomeView: View {
    @EnvironmentObject private var model: AppModel
    @State private var showImportPicker = false
    @State private var shareItem: ShareItem?

    private var themeMode: String { model.settings.themeMode.uppercased() }

    var body: some View {
        ZStack {
            ScreenBackground()
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    BackButton(title: "设置") { model.pop() }
                    VStack(alignment: .leading, spacing: 10) {
                        SectionLabel(text: "学期与课表")
                        CardSurface(padding: 14) {
                            VStack(spacing: 0) {
                                SettingsRowView(
                                    icon: "square.stack.3d.up.fill",
                                    title: "课表版本",
                                    subtitle: "当前《\(model.settings.name)》 · 每版独立保存学校、学期、周次和课程",
                                    trailingText: "\(model.settings.timetableVersions.count) 版",
                                ) { model.path.append(AppRoute.timetables) }
                                CardDivider()
                                SettingsRowView(
                                    icon: "calendar",
                                    title: "编辑当前课表",
                                    subtitle: "\(model.settings.semesterName) · 第一周 \(model.settings.firstWeekStart) · 每周从\(DateUtils.weekday(model.settings.weekStart))开始",
                                    trailingText: "编辑",
                                ) {
                                    model.path.append(AppRoute.timetableEditor(sourceId: nil, editId: model.settings.activeTimetableId))
                                }
                            }
                        }

                        SectionLabel(text: "外观")
                        CardSurface {
                            VStack(alignment: .leading, spacing: 12) {
                                Text("主题").font(.system(size: 16, weight: .semibold))
                                HStack(spacing: 8) {
                                    themeChip("跟随系统", value: "SYSTEM")
                                    themeChip("浅色", value: "LIGHT")
                                    themeChip("深色", value: "DARK")
                                }
                                Divider()
                                Text("课表间距").font(.system(size: 16, weight: .semibold))
                                Text("周视图始终一屏显示周一到周日，可调整行高、列间距与卡片留白。")
                                    .font(.system(size: 12)).foregroundStyle(.secondary)
                                HStack(spacing: 8) {
                                    ForEach(TimetableSpacing.allCases) { spacing in
                                        ChoiceChip(title: spacing.label, selected: model.settings.spacing == spacing) {
                                            model.updateSpacing(spacing)
                                        }
                                    }
                                }
                            }
                        }

                        SectionLabel(text: "时间与节次")
                        CardSurface(padding: 14) {
                            VStack(spacing: 0) {
                                SettingsRowView(
                                    icon: "clock.fill",
                                    title: "作息版本",
                                    subtitle: "当前《\(model.settings.activePeriodSchedule.name)》 · 多套节次时间可切换",
                                    trailingText: "\(model.settings.periodSchedules.count) 套",
                                ) { model.path.append(AppRoute.periodSchedules) }
                                CardDivider()
                                SettingsRowView(
                                    icon: "clock",
                                    title: "编辑当前作息",
                                    subtitle: periodSummary,
                                    trailingText: "\(model.settings.periods.count) 节",
                                ) {
                                    model.path.append(AppRoute.periodEditor(sourceId: nil, editId: model.settings.activePeriodSchedule.id))
                                }
                            }
                        }

                        SectionLabel(text: "识别、数据与帮助")
                        CardSurface(padding: 14) {
                            VStack(spacing: 0) {
                                SettingsRowView(
                                    icon: "key.fill",
                                    title: "用户 API 识别",
                                    subtitle: "\(model.settings.apiPreset == "CUSTOM" ? "自定义兼容服务" : "DeepSeek") · \(model.settings.apiModel)",
                                    trailingText: model.apiKeyConfigured ? "已配置 Key" : "未配置 Key",
                                ) { model.path.append(AppRoute.byo) }
                                CardDivider()
                                Button {
                                    if let url = model.exportBackupURL() {
                                        shareItem = ShareItem(url: url)
                                    } else {
                                        model.showToast("暂时无法导出备份，请检查课程数据")
                                    }
                                } label: {
                                    SettingsRowLabel(icon: "square.and.arrow.up", title: "导出课表备份", subtitle: "保存为 JSON 文件，可分享或稍后再次导入")
                                }.buttonStyle(.plain)
                                CardDivider()
                                Button { showImportPicker = true } label: {
                                    SettingsRowLabel(icon: "square.and.arrow.down", title: "导入 JSON 备份", subtitle: "同样先进入校对页，确认后才会写入")
                                }.buttonStyle(.plain)
                                CardDivider()
                                SettingsRowView(
                                    icon: "questionmark.circle",
                                    title: "适配帮助",
                                    subtitle: "未适配学校？准备脱敏 HTML 或截图并提交反馈",
                                ) { model.path.append(AppRoute.adaptHelp) }
                            }
                        }

                        SectionLabel(text: "关于")
                        CardSurface {
                            VStack(alignment: .leading, spacing: 5) {
                                Text("课表 · 基础版").font(.system(size: 17, weight: .semibold))
                                Text("版本 \(AppInfo.version) · 离线优先、本地存储").font(.system(size: 12)).foregroundStyle(.secondary)
                                Text("已加载教务适配器：\(model.adapters.first?.schoolName ?? "暂无") · \(model.adapters.first?.systemLabel ?? "")。解析结果一律先校对再入库。")
                                    .font(.system(size: 12)).foregroundStyle(.secondary)
                                    .fixedSize(horizontal: false, vertical: true)
                            }
                        }
                    }
                    .padding(.horizontal, 18)
                    .padding(.bottom, 30)
                }
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .navigationBarBackButtonHidden(true)
        .fileImporter(isPresented: $showImportPicker, allowedContentTypes: [.json]) { result in
            guard case .success(let url) = result else { return }
            Task { @MainActor in model.importFile(url) }
        }
        .sheet(item: $shareItem) { item in
            ActivitySheet(items: [item.url])
        }
    }

    private var periodSummary: String {
        let periods = model.settings.periods
        guard let first = periods.first, let last = periods.last else { return "未设置节次" }
        return "共 \(periods.count) 节 · \(PeriodTime.clock(first.startMinute))–\(PeriodTime.clock(last.endMinute))"
    }

    private func themeChip(_ title: String, value: String) -> some View {
        ChoiceChip(title: title, selected: themeMode == value) {
            model.updateTheme(value)
        }
    }
}

private struct SettingsRowLabel: View {
    let icon: String
    let title: String
    let subtitle: String
    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: icon)
                .font(.system(size: 17, weight: .medium))
                .foregroundStyle(Brand.primaryDark)
                .frame(width: 38, height: 38)
                .background(Brand.mint.opacity(0.8), in: Circle())
            VStack(alignment: .leading, spacing: 3) {
                Text(title).font(.system(size: 16, weight: .semibold)).foregroundStyle(.primary)
                Text(subtitle).font(.system(size: 12)).foregroundStyle(.secondary).fixedSize(horizontal: false, vertical: true)
            }
            Spacer(minLength: 4)
            Image(systemName: "chevron.right").font(.system(size: 12, weight: .semibold)).foregroundStyle(.secondary)
        }
        .padding(.vertical, 11)
        .contentShape(Rectangle())
    }
}

struct TimetableVersionsView: View {
    @EnvironmentObject private var model: AppModel
    @State private var pendingDelete: TimetableProfile?

    var body: some View {
        ZStack {
            ScreenBackground()
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    BackButton(title: "课表版本") { model.pop() }
                    NoticeBanner(text: "每个课表版本独立保存学校、年级学期、周起始日、第一周起始日和全部课程。切换版本只改变当前显示的课表，不会互相覆盖。")
                    Button {
                        model.path.append(AppRoute.timetableEditor(sourceId: nil, editId: nil))
                    } label: { Label("新建空白课表", systemImage: "plus") }
                    .buttonStyle(PrimaryButtonStyle())

                    ForEach(model.settings.timetableVersions) { profile in
                        let active = profile.id == model.settings.activeTimetableId
                        CardSurface {
                            VStack(alignment: .leading, spacing: 7) {
                                HStack(alignment: .firstTextBaseline) {
                                    Text(profile.name).font(.system(size: 20, weight: .bold))
                                    if active { Pill(text: "当前", foreground: Brand.red, background: Brand.peach) }
                                    Spacer()
                                    Text("\(model.courseCount(forTimetable: profile.id)) 门课")
                                        .font(.system(size: 13, weight: .semibold)).foregroundStyle(Brand.primary)
                                }
                                if !profile.schoolName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                                    Text("学校：\(profile.schoolName)").font(.system(size: 13)).foregroundStyle(.secondary)
                                }
                                Text(profile.semesterName).font(.system(size: 13)).foregroundStyle(.secondary)
                                Text("第一周 \(profile.firstWeekStart) · 每周从\(DateUtils.weekday(profile.weekStart))开始")
                                    .font(.system(size: 12)).foregroundStyle(.secondary)
                                HStack(spacing: 8) {
                                    if !active {
                                        Button("使用") { model.switchTimetable(profile.id) }
                                            .font(.system(size: 14, weight: .semibold)).foregroundStyle(Brand.primary)
                                    }
                                    smallButton("复制") { model.path.append(AppRoute.timetableEditor(sourceId: profile.id, editId: nil)) }
                                    smallButton("编辑") { model.path.append(AppRoute.timetableEditor(sourceId: nil, editId: profile.id)) }
                                    Button("删除") { pendingDelete = profile }
                                        .font(.system(size: 14, weight: .semibold))
                                        .foregroundStyle(model.settings.timetableVersions.count > 1 ? Brand.red : .gray)
                                        .disabled(model.settings.timetableVersions.count <= 1)
                                        .padding(.horizontal, 8).padding(.vertical, 7)
                                    Spacer()
                                }
                                .padding(.top, 4)
                            }
                        }
                    }
                }
                .padding(.horizontal, 18)
                .padding(.bottom, 28)
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .navigationBarBackButtonHidden(true)
        .confirmationDialog(
            "删除课表版本",
            isPresented: Binding(get: { pendingDelete != nil }, set: { if !$0 { pendingDelete = nil } }),
            titleVisibility: .visible,
        ) {
            Button("删除《\(pendingDelete?.name ?? "")》", role: .destructive) {
                if let id = pendingDelete?.id { model.deleteTimetable(id) }
                pendingDelete = nil
            }
            Button("取消", role: .cancel) { pendingDelete = nil }
        } message: {
            Text("只删除此版本的设置与课程，其他版本不受影响。至少会保留一个版本。")
        }
    }

    private func smallButton(_ title: String, action: @escaping () -> Void) -> some View {
        Button(title, action: action)
            .font(.system(size: 14, weight: .semibold)).foregroundStyle(Brand.primary)
            .padding(.horizontal, 15).padding(.vertical, 7)
            .background(Color.white.opacity(0.75), in: Capsule())
            .overlay(Capsule().stroke(Color.black.opacity(0.1), lineWidth: 1))
    }
}

struct PeriodSchedulesView: View {
    @EnvironmentObject private var model: AppModel
    @State private var pendingDelete: PeriodSchedule?

    var body: some View {
        ZStack {
            ScreenBackground()
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    BackButton(title: "作息版本") { model.pop() }
                    NoticeBanner(text: "每套作息独立保存每节课的起止时间。切换作息只改变当前节次时间，不会改动其他作息或课程。")
                    Button {
                        model.path.append(AppRoute.periodEditor(sourceId: nil, editId: nil))
                    } label: { Label("新建空白作息", systemImage: "plus") }
                    .buttonStyle(PrimaryButtonStyle())

                    ForEach(model.settings.periodSchedules) { schedule in
                        let active = schedule.id == model.settings.activePeriodScheduleId
                        CardSurface {
                            VStack(alignment: .leading, spacing: 7) {
                                HStack {
                                    Text(schedule.name).font(.system(size: 20, weight: .bold))
                                    if active { Pill(text: "当前", foreground: Brand.red, background: Brand.peach) }
                                    Spacer()
                                    Text("\(schedule.periods.count) 节").font(.system(size: 13, weight: .semibold)).foregroundStyle(Brand.primary)
                                }
                                if let first = schedule.periods.first, let last = schedule.periods.last {
                                    Text("\(schedule.periods.count) 节 · \(PeriodTime.clock(first.startMinute))–\(PeriodTime.clock(last.endMinute))")
                                        .font(.system(size: 13)).foregroundStyle(.secondary)
                                }
                                HStack(spacing: 8) {
                                    if !active {
                                        Button("使用") { model.switchPeriodSchedule(schedule.id) }
                                            .font(.system(size: 14, weight: .semibold)).foregroundStyle(Brand.primary)
                                    }
                                    smallButton("复制") { model.path.append(AppRoute.periodEditor(sourceId: schedule.id, editId: nil)) }
                                    smallButton("编辑") { model.path.append(AppRoute.periodEditor(sourceId: nil, editId: schedule.id)) }
                                    Button("删除") { pendingDelete = schedule }
                                        .font(.system(size: 14, weight: .semibold))
                                        .foregroundStyle(model.settings.periodSchedules.count > 1 ? Brand.red : .gray)
                                        .disabled(model.settings.periodSchedules.count <= 1)
                                        .padding(.horizontal, 8).padding(.vertical, 7)
                                    Spacer()
                                }
                                .padding(.top, 4)
                            }
                        }
                    }
                }
                .padding(.horizontal, 18)
                .padding(.bottom, 28)
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .navigationBarBackButtonHidden(true)
        .confirmationDialog(
            "删除作息版本",
            isPresented: Binding(get: { pendingDelete != nil }, set: { if !$0 { pendingDelete = nil } }),
            titleVisibility: .visible,
        ) {
            Button("删除《\(pendingDelete?.name ?? "")》", role: .destructive) {
                if let schedule = pendingDelete {
                    let replacement = model.settings.activePeriodScheduleId == schedule.id
                        ? model.settings.periodSchedules.first(where: { $0.id != schedule.id })?.id
                        : model.settings.activePeriodScheduleId
                    if let replacement { model.deletePeriodSchedule(schedule.id, replacementId: replacement) }
                }
                pendingDelete = nil
            }
            Button("取消", role: .cancel) { pendingDelete = nil }
        } message: {
            Text("其他作息不受影响，至少会保留一套作息。")
        }
    }

    private func smallButton(_ title: String, action: @escaping () -> Void) -> some View {
        Button(title, action: action)
            .font(.system(size: 14, weight: .semibold)).foregroundStyle(Brand.primary)
            .padding(.horizontal, 15).padding(.vertical, 7)
            .background(Color.white.opacity(0.75), in: Capsule())
            .overlay(Capsule().stroke(Color.black.opacity(0.1), lineWidth: 1))
    }
}
