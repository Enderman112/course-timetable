import SwiftUI

struct PeriodEditorView: View {
    @EnvironmentObject private var model: AppModel
    let sourceId: Int64?
    let editId: Int64?

    @State private var loaded = false
    @State private var name = ""
    @State private var periods: [PeriodTime] = []
    @State private var sourceForCopy: PeriodSchedule?
    @State private var editingIndex: Int?
    @State private var editingIsStart = true
    @State private var pickedTime = Date()

    private var isEditing: Bool { editId != nil }
    private var title: String {
        if isEditing { return "编辑作息" }
        if sourceId != nil { return "复制作息" }
        return "新建作息"
    }
    private var noticeText: String {
        if let sourceForCopy {
            return "将从《\(sourceForCopy.name)》复制 \(sourceForCopy.periods.count) 节时间，保存后立即切换为当前作息。"
        }
        if isEditing {
            return "正在编辑《\(name)》。至少保留 10 节，最多 16 节；每节结束时间必须晚于开始时间。保存后立即生效。"
        }
        return "新建一套独立作息。至少 10 节，最多 16 节；保存后立即切换为当前作息。"
    }

    private var showTimeSheet: Binding<Bool> {
        Binding(
            get: { editingIndex != nil },
            set: { if !$0 { editingIndex = nil } },
        )
    }

    var body: some View {
        ZStack {
            ScreenBackground()
            VStack(spacing: 0) {
                BackButton(title: title) { model.pop() }
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        NoticeBanner(text: noticeText)
                        CardSurface {
                            InputField(title: "作息名称 *", text: $name)
                        }
                        ForEach(Array(periods.enumerated()), id: \.offset) { index, period in
                            HStack(spacing: 10) {
                                Text("\(index + 1)")
                                    .font(.system(size: 16, weight: .semibold, design: .serif))
                                    .frame(width: 34, height: 34)
                                    .background(Brand.mint.opacity(0.9), in: Circle())
                                timeButton(title: "开始", minute: period.startMinute) {
                                    openTimeEditor(index: index, isStart: true)
                                }
                                Text("至").font(.system(size: 12)).foregroundStyle(.secondary)
                                timeButton(title: "结束", minute: period.endMinute) {
                                    openTimeEditor(index: index, isStart: false)
                                }
                                Spacer(minLength: 0)
                                Button {
                                    removePeriod(at: index)
                                } label: {
                                    Image(systemName: "trash")
                                        .font(.system(size: 15))
                                        .foregroundStyle(periods.count > 10 ? Brand.red : .gray)
                                        .frame(width: 32, height: 32)
                                }
                                .buttonStyle(.plain)
                                .disabled(periods.count <= 10)
                                .accessibilityLabel("删除第\(index + 1)节")
                            }
                            .padding(.horizontal, 12)
                            .padding(.vertical, 9)
                            .background(Color.white.opacity(0.72), in: RoundedRectangle(cornerRadius: 14))
                            .overlay(RoundedRectangle(cornerRadius: 14).stroke(Color.black.opacity(0.07)))
                        }
                        Button {
                            addPeriod()
                        } label: {
                            Label(periods.count >= 16 ? "最多 16 节" : "添加一节", systemImage: "plus")
                                .font(.system(size: 14, weight: .semibold))
                                .foregroundStyle(periods.count >= 16 ? .secondary : Brand.primary)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background(Color.white.opacity(0.65), in: Capsule())
                                .overlay(Capsule().stroke(Brand.primary.opacity(0.18), lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                        .disabled(periods.count >= 16)
                        Text("修改节次时间不会改动课程和节次编号；请按需检查已有课程是否仍在对应节次内。")
                            .font(.system(size: 12)).foregroundStyle(.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .padding(.horizontal, 18)
                    .padding(.bottom, 24)
                }
            }
            VStack {
                Spacer()
                Button(action: save) { Text(isEditing ? "保存修改" : "保存并启用") }
                    .buttonStyle(PrimaryButtonStyle())
                    .padding(.horizontal, 18)
                    .padding(.bottom, 12)
                    .background(.ultraThinMaterial)
                    .accessibilityIdentifier("save_period_version")
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .navigationBarBackButtonHidden(true)
        .onAppear(perform: load)
        .sheet(isPresented: showTimeSheet) {
            NavigationStack {
                VStack(spacing: 12) {
                    if let editingIndex {
                        Text("第 \(editingIndex + 1) 节 · \(editingIsStart ? "开始时间" : "结束时间")")
                            .font(.system(size: 18, weight: .semibold))
                            .padding(.top, 10)
                    }
                    DatePicker(
                        "时间",
                        selection: $pickedTime,
                        displayedComponents: .hourAndMinute,
                    )
                    .datePickerStyle(.wheel)
                    .labelsHidden()
                    .environment(\.locale, Locale(identifier: "zh_CN"))
                    Spacer()
                }
                .padding(.horizontal, 18)
                .navigationTitle("选择时间")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("取消") { editingIndex = nil }
                    }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("确定") { applyPickedTime() }
                    }
                }
            }
            .presentationDetents([.medium, .large])
        }
    }

    private func timeButton(title: String, minute: Int, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.system(size: 10)).foregroundStyle(.secondary)
                Text(PeriodTime.clock(minute)).font(.system(size: 15, weight: .semibold)).foregroundStyle(Brand.primaryDark)
            }
            .frame(width: 72, alignment: .leading)
            .padding(.horizontal, 10)
            .padding(.vertical, 7)
            .background(Color.white.opacity(0.85), in: RoundedRectangle(cornerRadius: 10))
            .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color.black.opacity(0.1), lineWidth: 1))
        }
        .buttonStyle(.plain)
    }

    private func load() {
        guard !loaded else { return }
        loaded = true
        if let editId, let schedule = model.settings.periodSchedules.first(where: { $0.id == editId }) {
            name = schedule.name
            periods = schedule.periods
        } else if let sourceId, let schedule = model.settings.periodSchedules.first(where: { $0.id == sourceId }) {
            sourceForCopy = schedule
            name = "\(schedule.name) 副本"
            periods = schedule.periods
        } else {
            name = "新作息"
            periods = PeriodTime.defaults
        }
    }

    private func openTimeEditor(index: Int, isStart: Bool) {
        guard periods.indices.contains(index) else { return }
        editingIndex = index
        editingIsStart = isStart
        let minute = isStart ? periods[index].startMinute : periods[index].endMinute
        let calendar = Calendar(identifier: .gregorian)
        let startOfDay = calendar.startOfDay(for: Date())
        pickedTime = calendar.date(byAdding: .minute, value: minute, to: startOfDay) ?? Date()
    }

    private func applyPickedTime() {
        guard let index = editingIndex, periods.indices.contains(index) else {
            editingIndex = nil
            return
        }
        let minute = min(1439, max(0, DateUtils.minutesOfDay(pickedTime)))
        var updated = periods[index]
        let newStart = editingIsStart ? minute : updated.startMinute
        let newEnd = editingIsStart ? updated.endMinute : minute
        guard newEnd > newStart else {
            model.showToast("每节结束时间必须晚于开始时间")
            return
        }
        updated = PeriodTime(period: updated.period, startMinute: newStart, endMinute: newEnd)
        periods[index] = updated
        editingIndex = nil
    }

    private func addPeriod() {
        guard periods.count < 16 else {
            model.showToast("最多支持 16 节")
            return
        }
        let lastEnd = periods.last?.endMinute ?? 480
        let start = lastEnd + 5
        let end = start + 45
        guard end <= 1439 else {
            model.showToast("当天剩余时间不足，无法再添加一节")
            return
        }
        periods.append(PeriodTime(period: periods.count + 1, startMinute: start, endMinute: end))
    }

    private func removePeriod(at index: Int) {
        guard periods.count > 10, periods.indices.contains(index) else {
            model.showToast("至少保留 10 节")
            return
        }
        periods.remove(at: index)
        periods = periods.enumerated().map { offset, period in
            PeriodTime(period: offset + 1, startMinute: period.startMinute, endMinute: period.endMinute)
        }
    }

    private func save() {
        let cleanName = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanName.isEmpty else { model.showToast("作息名称不能为空"); return }
        let error: String?
        if let editId {
            error = model.updatePeriodSchedule(id: editId, name: cleanName, periods: periods)
        } else {
            error = model.createPeriodSchedule(name: cleanName, periods: periods, activate: true)
        }
        if let error {
            model.showToast(error)
        } else {
            model.showToast(isEditing ? "作息已保存并生效" : "已新建并切换到《\(cleanName)》")
            model.pop()
        }
    }
}
