import SwiftUI

struct RootView: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        NavigationStack(path: $model.path) {
            HomeView()
                .navigationDestination(for: AppRoute.self) { route in
                    RouteDestination(route: route)
                }
        }
        .tint(Brand.primary)
        .courseAppOverlay()
    }
}

struct HomeView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.colorScheme) private var scheme

    private var title: String {
        let school = model.settings.schoolName.trimmingCharacters(in: .whitespacesAndNewlines)
        return school.isEmpty ? "课表" : "\(school) 课表"
    }

    private var titleSize: CGFloat {
        if title.count <= 6 { return 34 }
        if title.count <= 15 { return 28 }
        return 23
    }

    var body: some View {
        ZStack {
            ScreenBackground()
            VStack(spacing: 0) {
                HStack(alignment: .top) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(title)
                            .font(.system(size: titleSize, weight: .bold, design: .serif))
                            .lineLimit(1)
                            .minimumScaleFactor(0.78)
                            .accessibilityIdentifier("home_title")
                        Text("\(model.settings.name) · \(model.settings.semesterName)")
                            .font(.system(size: 13))
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                    }
                    Spacer(minLength: 8)
                    Button { model.path.append(AppRoute.settings) } label: {
                        Image(systemName: "gearshape.fill")
                            .font(.system(size: 22))
                            .foregroundStyle(Brand.primaryDark)
                            .frame(width: 42, height: 42)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("设置")
                }
                .padding(.horizontal, 22)
                .padding(.top, 8)

                weekNavigator
                    .padding(.top, 6)

                HStack(spacing: 8) {
                    ChoiceChip(title: "周视图", selected: !model.isDayView) { model.isDayView = false }
                    ChoiceChip(title: "日视图", selected: model.isDayView) {
                        model.dayViewDay = DateUtils.dayOfWeek(Date())
                        model.isDayView = true
                    }
                    Spacer()
                    Menu {
                        ForEach(TimetableSpacing.allCases) { spacing in
                            Button {
                                model.updateSpacing(spacing)
                            } label: {
                                if spacing == model.settings.spacing {
                                    Label(spacing.label, systemImage: "checkmark")
                                } else {
                                    Text(spacing.label)
                                }
                            }
                        }
                    } label: {
                        Text("间距 · \(model.settings.spacing.label)")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(Brand.primaryDark)
                    }
                    .accessibilityIdentifier("spacing_menu")
                }
                .padding(.horizontal, 22)
                .padding(.top, 10)

                if model.isDayView {
                    DayScheduleView()
                } else {
                    WeekGridView()
                }

                bottomBar
            }
        }
        .toolbar(.hidden, for: .navigationBar)
    }

    private var weekNavigator: some View {
        VStack(spacing: 4) {
            HStack {
                Button { model.changeWeek(-1) } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 18, weight: .semibold))
                        .frame(width: 42, height: 42)
                }
                .accessibilityLabel("上一周")
                .accessibilityIdentifier("previous_week")
                Spacer()
                HStack(spacing: 6) {
                    Text("第 \(model.effectiveWeek) 周")
                        .font(.system(size: 26, weight: .bold, design: .serif))
                    if model.effectiveWeek == model.currentWeek {
                        Pill(text: "本周")
                    }
                }
                Spacer()
                Button { model.changeWeek(1) } label: {
                    Image(systemName: "chevron.right")
                        .font(.system(size: 18, weight: .semibold))
                        .frame(width: 42, height: 42)
                }
                .accessibilityLabel("下一周")
                .accessibilityIdentifier("next_week")
            }
            HStack(spacing: 12) {
                Text(model.weekRangeLabel())
                    .font(.system(size: 13, weight: .medium))
                    .foregroundStyle(.secondary)
                if model.effectiveWeek != model.currentWeek {
                    Button("回到本周") { model.backToCurrentWeek() }
                        .font(.system(size: 13, weight: .semibold))
                }
            }
        }
        .padding(.horizontal, 22)
    }

    private var bottomBar: some View {
        HStack(spacing: 10) {
            Button {
                model.path.append(AppRoute.courseEditor(editId: nil))
            } label: {
                Label("手动添加", systemImage: "plus")
            }
            .buttonStyle(SecondaryButtonStyle())
            .accessibilityIdentifier("manual_add")
            Button {
                model.path.append(AppRoute.importRoot)
            } label: {
                Label("导入课表", systemImage: "arrow.down.to.line")
            }
            .buttonStyle(PrimaryButtonStyle())
            .accessibilityIdentifier("import_timetable")
        }
        .padding(.horizontal, 16)
        .padding(.top, 8)
        .padding(.bottom, 8)
        .background(.ultraThinMaterial)
    }
}

private struct LaidOutCourse: Identifiable {
    let course: Course
    let lane: Int
    let laneCount: Int
    var id: Int64 { course.id }
}

private struct DragPreview {
    let course: Course
    let targetDay: Int
    let targetStart: Int
}

private func layoutLanes(_ courses: [Course]) -> [LaidOutCourse] {
    let sorted = courses.sorted {
        ($0.startPeriod, $0.endPeriod, $0.name) < ($1.startPeriod, $1.endPeriod, $1.name)
    }
    var result: [LaidOutCourse] = []
    var index = 0
    while index < sorted.count {
        var cluster: [Course] = [sorted[index]]
        var clusterEnd = sorted[index].endPeriod
        var next = index + 1
        while next < sorted.count, sorted[next].startPeriod <= clusterEnd {
            cluster.append(sorted[next])
            clusterEnd = max(clusterEnd, sorted[next].endPeriod)
            next += 1
        }
        var laneEnds: [Int] = []
        var placements: [(Course, Int)] = []
        for course in cluster {
            if let lane = laneEnds.firstIndex(where: { $0 < course.startPeriod }) {
                laneEnds[lane] = course.endPeriod
                placements.append((course, lane))
            } else {
                laneEnds.append(course.endPeriod)
                placements.append((course, laneEnds.count - 1))
            }
        }
        let laneCount = max(1, laneEnds.count)
        result.append(contentsOf: placements.map { LaidOutCourse(course: $0.0, lane: $0.1, laneCount: laneCount) })
        index = next
    }
    return result
}

struct WeekGridView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.colorScheme) private var scheme
    @State private var dragPreview: DragPreview?

    private let axisWidth: CGFloat = 30
    private let minimumDayWidth: CGFloat = 34

    var body: some View {
        let spacing = model.settings.spacing
        let periods = model.settings.periods
        let days = model.orderedDays()
        let dates = model.weekDateStrings()
        let week = model.effectiveWeek
        let weekCourses = model.courses(inWeek: week)
        let today = DateUtils.dayOfWeek(Date())
        let todayString = DateUtils.todayString()
        let todayOrderedDay = todayOrderedDay(for: todayString, days: days, dates: dates) ?? today

        GeometryReader { geo in
            let available = geo.size.width - 28
            let stride = max(minimumDayWidth + spacing.columnGap, (available - axisWidth - spacing.columnGap) / 7)
            let dayWidth = stride - spacing.columnGap
            let rowHeight = spacing.rowHeight
            let totalHeight = spacing.headerHeight + rowHeight * CGFloat(max(periods.count, 1))

            ScrollView(.vertical, showsIndicators: false) {
                VStack(spacing: 0) {
                    weekHeader(days: days, dates: dates, today: todayString, dayWidth: dayWidth, stride: stride, spacing: spacing)
                    ZStack(alignment: .topLeading) {
                        weekGridCanvas(
                            days: days,
                            todayDay: todayOrderedDay,
                            periodCount: periods.count,
                            dayWidth: dayWidth,
                            stride: stride,
                            rowHeight: rowHeight,
                            spacing: spacing,
                        )
                        periodAxis(periods: periods, rowHeight: rowHeight)
                        courseLayer(
                            courses: weekCourses,
                            days: days,
                            dates: dates,
                            today: todayString,
                            dayWidth: dayWidth,
                            stride: stride,
                            rowHeight: rowHeight,
                            spacing: spacing,
                            periodCount: periods.count,
                        )
                        if let preview = dragPreview {
                            targetPreview(preview, days: days, dayWidth: dayWidth, stride: stride, rowHeight: rowHeight, spacing: spacing, periodCount: periods.count)
                        }
                    }
                    .frame(width: available, height: totalHeight - spacing.headerHeight, alignment: .topLeading)
                    .coordinateSpace(name: "weekGrid")
                    if weekCourses.isEmpty {
                        VStack(spacing: 8) {
                            Image(systemName: "calendar").font(.system(size: 30)).foregroundStyle(.secondary)
                            Text("第 \(week) 周没有排课").font(.system(size: 17, weight: .semibold))
                            Text("切换周次看看，或回到本周添加课程。").font(.system(size: 13)).foregroundStyle(.secondary)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 24)
                    }
                }
                .padding(10)
                .background(
                    (scheme == .dark ? Color.white.opacity(0.05) : Color.white.opacity(0.72)),
                    in: RoundedRectangle(cornerRadius: 20, style: .continuous),
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 20, style: .continuous)
                        .stroke(Color.black.opacity(scheme == .dark ? 0.0 : 0.07), lineWidth: 1),
                )
                .padding(.horizontal, 14)
                .padding(.top, 12)
                .padding(.bottom, 12)
            }
        }
    }

    private func todayOrderedDay(for today: String, days: [Int], dates: [String]) -> Int? {
        guard let idx = dates.firstIndex(of: today), let day = days[safe: idx] else { return nil }
        return day
    }

    @ViewBuilder
    private func weekHeader(days: [Int], dates: [String], today: String, dayWidth: CGFloat, stride: CGFloat, spacing: TimetableSpacing) -> some View {
        HStack(spacing: 0) {
            Text("节次")
                .font(.system(size: 10))
                .foregroundStyle(.secondary)
                .frame(width: axisWidth, height: spacing.headerHeight)
            ForEach(Array(days.enumerated()), id: \.element) { idx, day in
                let iso = dates[safe: idx]
                let isToday = iso == today
                VStack(spacing: 2) {
                    HStack(spacing: 3) {
                        Text(DateUtils.weekday(day))
                            .font(.system(size: spacing == .compact ? 11 : 12, weight: .semibold))
                        if isToday && spacing != .compact {
                            Text("今天").font(.system(size: 8, weight: .bold)).foregroundStyle(.white)
                                .padding(.horizontal, 4).padding(.vertical, 1)
                                .background(Brand.primary, in: Capsule())
                        }
                    }
                    if let iso {
                        Text(DateUtils.shortDate(iso))
                            .font(.system(size: spacing == .compact ? 8 : 9))
                            .foregroundStyle(isToday ? Brand.primaryDark : .secondary)
                    }
                }
                .frame(width: dayWidth, height: spacing.headerHeight)
                .background(isToday ? Brand.mint.opacity(0.8) : Color.clear)
                if idx < days.count - 1 { Spacer().frame(width: spacing.columnGap) }
            }
        }
        .frame(width: axisWidth + stride * 7 - spacing.columnGap, alignment: .leading)
    }

    @ViewBuilder
    private func weekGridCanvas(
        days: [Int],
        todayDay: Int,
        periodCount: Int,
        dayWidth: CGFloat,
        stride: CGFloat,
        rowHeight: CGFloat,
        spacing: TimetableSpacing,
    ) -> some View {
        Canvas { context, size in
            let divider = Color.gray.opacity(0.18)
            if let todayIndex = days.firstIndex(of: todayDay) {
                let x = axisWidth + spacing.columnGap + stride * CGFloat(todayIndex)
                context.fill(
                    Path(CGRect(x: x, y: 0, width: dayWidth, height: size.height)),
                    with: .color(Brand.primary.opacity(0.055)),
                )
            }
            for row in 0...max(periodCount, 1) {
                let y = rowHeight * CGFloat(row)
                var path = Path()
                path.move(to: CGPoint(x: 0, y: y))
                path.addLine(to: CGPoint(x: size.width, y: y))
                context.stroke(path, with: .color(divider), lineWidth: 0.8)
            }
            for idx in 0...7 {
                let x = min(size.width, axisWidth + stride * CGFloat(idx) - (idx == 7 ? spacing.columnGap : 0))
                var path = Path()
                path.move(to: CGPoint(x: x, y: 0))
                path.addLine(to: CGPoint(x: x, y: size.height))
                context.stroke(path, with: .color(divider), lineWidth: 0.8)
            }
        }
        .frame(height: rowHeight * CGFloat(max(periodCount, 1)))
    }

    @ViewBuilder
    private func periodAxis(periods: [PeriodTime], rowHeight: CGFloat) -> some View {
        VStack(spacing: 0) {
            ForEach(1...max(periods.count, 1), id: \.self) { number in
                let period = periods.first(where: { $0.period == number })
                VStack(spacing: 1) {
                    Text("\(number)")
                        .font(.system(size: 14, weight: .semibold, design: .serif))
                    if let period {
                        Text(PeriodTime.clock(period.startMinute))
                            .font(.system(size: 8))
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.65)
                    }
                }
                .frame(width: axisWidth, height: rowHeight)
            }
        }
        .frame(width: axisWidth, alignment: .top)
    }

    @ViewBuilder
    private func courseLayer(
        courses: [Course],
        days: [Int],
        dates: [String],
        today: String,
        dayWidth: CGFloat,
        stride: CGFloat,
        rowHeight: CGFloat,
        spacing: TimetableSpacing,
        periodCount: Int,
    ) -> some View {
        ForEach(Array(days.enumerated()), id: \.element) { dayIndex, day in
            let laidOut = layoutLanes(courses.filter { $0.dayOfWeek == day })
            let columnX = axisWidth + spacing.columnGap + stride * CGFloat(dayIndex)
            ForEach(laidOut) { item in
                let innerWidth = max(10, dayWidth - spacing.cardGap * 2)
                let gapTotal = spacing.laneGap * CGFloat(max(item.laneCount - 1, 0))
                let cardWidth = max(8, (innerWidth - gapTotal) / CGFloat(item.laneCount))
                let x = columnX + spacing.cardGap + (cardWidth + spacing.laneGap) * CGFloat(item.lane)
                let y = rowHeight * CGFloat(max(item.course.startPeriod - 1, 0)) + spacing.cardGap
                let span = max(1, item.course.endPeriod - item.course.startPeriod + 1)
                let cardHeight = max(18, rowHeight * CGFloat(span) - spacing.cardGap * 2)
                DraggableCourseCard(
                    course: item.course,
                    dayWidth: dayWidth,
                    columnX: columnX,
                    x: x,
                    y: y,
                    width: cardWidth,
                    rowHeight: rowHeight,
                    spacing: spacing,
                    periodCount: periodCount,
                    narrow: item.laneCount > 1,
                    onTap: { model.path.append(AppRoute.courseEditor(editId: item.course.id)) },
                    onDragChanged: { translation in
                        updateDragPreview(
                            course: item.course, translation: translation, days: days, stride: stride,
                            rowHeight: rowHeight, spacing: spacing, periodCount: periodCount,
                        )
                    },
                    onDragEnded: { translation in
                        finishDrag(
                            course: item.course, translation: translation, days: days, stride: stride,
                            rowHeight: rowHeight, spacing: spacing, periodCount: periodCount,
                        )
                    },
                )
                .position(x: x + cardWidth / 2, y: y + cardHeight / 2)
            }
        }
    }

    private func updateDragPreview(
        course: Course,
        translation: CGSize,
        days: [Int],
        stride: CGFloat,
        rowHeight: CGFloat,
        spacing: TimetableSpacing,
        periodCount: Int,
    ) {
        let target = targetCell(
            course: course, translation: translation, days: days, stride: stride,
            rowHeight: rowHeight, spacing: spacing, periodCount: periodCount,
        )
        dragPreview = DragPreview(course: course, targetDay: target.day, targetStart: target.start)
    }

    private func finishDrag(
        course: Course,
        translation: CGSize,
        days: [Int],
        stride: CGFloat,
        rowHeight: CGFloat,
        spacing: TimetableSpacing,
        periodCount: Int,
    ) {
        let target = targetCell(
            course: course, translation: translation, days: days, stride: stride,
            rowHeight: rowHeight, spacing: spacing, periodCount: periodCount,
        )
        dragPreview = nil
        if target.day != course.dayOfWeek || target.start != course.startPeriod {
            if let error = model.requestMove(course, toDay: target.day, start: target.start) {
                model.showToast(error)
            }
        }
    }

    private func targetCell(course: Course, translation: CGSize, days: [Int], stride: CGFloat, rowHeight: CGFloat, spacing: TimetableSpacing, periodCount: Int) -> (day: Int, start: Int) {
        let dayIndex = Int(((translation.width + stride / 2) / stride).rounded(.down))
        let clampedDayIndex = min(max(dayIndex, 0), max(0, days.count - 1))
        let span = max(1, course.endPeriod - course.startPeriod + 1)
        let rawStart = Int(((translation.height + rowHeight / 2) / rowHeight).rounded(.down)) + course.startPeriod
        let maxStart = max(1, periodCount - span + 1)
        let start = min(max(rawStart, 1), maxStart)
        return (days[safe: clampedDayIndex] ?? course.dayOfWeek, start)
    }

    @ViewBuilder
    private func targetPreview(_ preview: DragPreview, days: [Int], dayWidth: CGFloat, stride: CGFloat, rowHeight: CGFloat, spacing: TimetableSpacing, periodCount: Int) -> some View {
        if let idx = days.firstIndex(of: preview.targetDay) {
            let span = max(1, preview.course.endPeriod - preview.course.startPeriod + 1)
            let x = axisWidth + spacing.columnGap + stride * CGFloat(idx) + spacing.cardGap
            let y = rowHeight * CGFloat(max(preview.targetStart - 1, 0)) + spacing.cardGap
            RoundedRectangle(cornerRadius: spacing.cornerRadius)
                .fill(Brand.primary.opacity(0.14))
                .overlay(RoundedRectangle(cornerRadius: spacing.cornerRadius).stroke(Brand.primary, lineWidth: 1.5))
                .frame(width: max(8, dayWidth - spacing.cardGap * 2), height: max(18, rowHeight * CGFloat(span) - spacing.cardGap * 2))
                .position(x: x + max(8, dayWidth - spacing.cardGap * 2) / 2, y: y + max(18, rowHeight * CGFloat(span) - spacing.cardGap * 2) / 2)
                .allowsHitTesting(false)
        }
    }
}

private struct DraggableCourseCard: View {
    @Environment(\.colorScheme) private var scheme
    let course: Course
    let dayWidth: CGFloat
    let columnX: CGFloat
    let x: CGFloat
    let y: CGFloat
    let width: CGFloat
    let rowHeight: CGFloat
    let spacing: TimetableSpacing
    let periodCount: Int
    let narrow: Bool
    let onTap: () -> Void
    let onDragChanged: (CGSize) -> Void
    let onDragEnded: (CGSize) -> Void
    @State private var translation: CGSize = .zero
    @State private var dragging = false
    @State private var isPressing = false

    var body: some View {
        let base = Color(argb: course.colorArgb)
        let container = base.opacity(scheme == .dark ? 0.32 : 0.17)
            .overlay((scheme == .dark ? Color(hex: 0x17232B) : Color(hex: 0xFFFCF7)).opacity(scheme == .dark ? 0.55 : 0.62))
        VStack(alignment: .leading, spacing: 1) {
            Text(course.name.isEmpty ? "未命名课程" : course.name)
                .font(.system(size: narrow ? max(8, spacing.nameSize - 1) : spacing.nameSize, weight: .bold))
                .foregroundStyle(.primary)
                .fixedSize(horizontal: false, vertical: true)
                .frame(maxWidth: .infinity, alignment: .leading)
            if !course.room.isEmpty {
                Text("@\(course.room)")
                    .font(.system(size: max(7, spacing.infoSize)))
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            if !course.note.isEmpty {
                Text(course.note)
                    .font(.system(size: max(7, spacing.infoSize)))
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            if !narrow {
                if !course.weeks.isEmpty {
                    Text(course.weeks)
                        .font(.system(size: max(7, spacing.infoSize)))
                        .foregroundStyle(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
                if course.endPeriod - course.startPeriod + 1 >= 3, !course.teacher.isEmpty {
                    Text(course.teacher)
                        .font(.system(size: max(7, spacing.infoSize)))
                        .foregroundStyle(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, max(2, spacing.cardGap + 1))
        .frame(width: width, alignment: .topLeading)
        .frame(minHeight: max(18, rowHeight * CGFloat(max(1, course.endPeriod - course.startPeriod + 1)) - spacing.cardGap * 2), alignment: .topLeading)
        .background(container)
        .clipShape(RoundedRectangle(cornerRadius: spacing.cornerRadius, style: .continuous))
        .overlay(alignment: .leading) {
            Rectangle().fill(base).frame(width: 3)
        }
        .overlay(
            RoundedRectangle(cornerRadius: spacing.cornerRadius, style: .continuous)
                .stroke(base.opacity(0.45), lineWidth: 0.8),
        )
        .shadow(color: dragging ? Color.black.opacity(0.18) : .clear, radius: dragging ? 8 : 0, y: 4)
        .scaleEffect(dragging ? 1.03 : 1)
        .opacity(dragging ? 0.94 : 1)
        .offset(x: translation.width, y: translation.height)
        .zIndex(dragging ? 20 : 1)
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(course.name)，\(DateUtils.weekday(course.dayOfWeek))第\(course.startPeriod)到\(course.endPeriod)节")
        .onTapGesture(perform: onTap)
        .gesture(
            LongPressGesture(minimumDuration: 0.35)
                .sequenced(before: DragGesture(minimumDistance: 3, coordinateSpace: .named("weekGrid")))
                .onChanged { value in
                    switch value {
                    case .first(true):
                        isPressing = true
                    case .second(true, let drag):
                        if let drag {
                            dragging = true
                            translation = drag.translation
                            onDragChanged(drag.translation)
                        }
                    default:
                        break
                    }
                }
                .onEnded { value in
                    if case .second(true, let drag?) = value {
                        onDragEnded(drag.translation)
                    }
                    dragging = false
                    isPressing = false
                    translation = .zero
                },
        )
        .simultaneousGesture(
            LongPressGesture(minimumDuration: 0.35)
                .onEnded { _ in onTap() },
        )
    }
}

struct DayScheduleView: View {
    @EnvironmentObject private var model: AppModel
    @State private var selectedDay: Int = DateUtils.dayOfWeek(Date())

    var body: some View {
        let days = model.orderedDays()
        let dates = model.weekDateStrings()
        let week = model.effectiveWeek
        let dayCourses = model.periodsForDay(selectedDay, week: week)
        let selectedDate = model.dateForDay(selectedDay, week: week)
        let today = DateUtils.todayString()
        let isToday = selectedDate == today
        let nowMinutes = DateUtils.minutesOfDay(Date())

        VStack(spacing: 0) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(Array(days.enumerated()), id: \.element) { idx, day in
                        let iso = dates[safe: idx]
                        let selected = day == selectedDay
                        Button { selectedDay = day } label: {
                            VStack(spacing: 2) {
                                Text(DateUtils.weekday(day)).font(.system(size: 13, weight: .semibold))
                                Text(iso.map(DateUtils.shortDate) ?? "").font(.system(size: 10))
                            }
                            .foregroundStyle(selected ? .white : .primary)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 8)
                            .background(selected ? Brand.primary : Color.white.opacity(0.65), in: RoundedRectangle(cornerRadius: 14))
                            .overlay(RoundedRectangle(cornerRadius: 14).stroke(selected ? Color.clear : Color.black.opacity(0.08)))
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 10)
            }

            ScrollView {
                VStack(spacing: 10) {
                    if dayCourses.isEmpty {
                        VStack(spacing: 8) {
                            Image(systemName: "cup.and.saucer").font(.system(size: 31)).foregroundStyle(.secondary)
                            Text("\(DateUtils.weekday(selectedDay))没有课").font(.system(size: 17, weight: .semibold))
                            Text("可以切换到其他日期，或添加一门课程。").font(.system(size: 13)).foregroundStyle(.secondary)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 60)
                    }
                    ForEach(dayCourses) { course in
                        let range = timeRange(for: course)
                        let current = isToday && range.map { nowMinutes >= $0.0 && nowMinutes < $0.1 } == true
                        let next = isToday && range.map { $0.0 > nowMinutes } == true
                        Button { model.path.append(AppRoute.courseEditor(editId: course.id)) } label: {
                            HStack(alignment: .top, spacing: 12) {
                                RoundedRectangle(cornerRadius: 3).fill(course.color).frame(width: 4)
                                VStack(alignment: .leading, spacing: 4) {
                                    HStack(spacing: 6) {
                                        Text(course.name.isEmpty ? "未命名课程" : course.name)
                                            .font(.system(size: 17, weight: .semibold))
                                            .foregroundStyle(.primary)
                                        if current { Pill(text: "正在上", foreground: .white, background: Brand.primary) }
                                        else if next { Pill(text: "下一节") }
                                    }
                                    Text("第 \(course.startPeriod)–\(course.endPeriod) 节 · \(model.timeRangeLabel(start: course.startPeriod, end: course.endPeriod))")
                                        .font(.system(size: 13))
                                        .foregroundStyle(.secondary)
                                    if !course.room.isEmpty {
                                        Label(course.room, systemImage: "mappin.and.ellipse").font(.system(size: 13)).foregroundStyle(.secondary)
                                    }
                                    if !course.teacher.isEmpty {
                                        Label(course.teacher, systemImage: "person").font(.system(size: 13)).foregroundStyle(.secondary)
                                    }
                                    if !course.note.isEmpty {
                                        Text(course.note).font(.system(size: 13)).foregroundStyle(.secondary).fixedSize(horizontal: false, vertical: true)
                                    }
                                    HStack(spacing: 6) {
                                        if course.scheduleType != "REGULAR" { Pill(text: course.scheduleLabel) }
                                        if !course.weeks.isEmpty { Text(course.weeks).font(.system(size: 12)).foregroundStyle(.secondary) }
                                    }
                                }
                                Spacer(minLength: 0)
                            }
                            .padding(14)
                            .background(Color.white.opacity(0.72), in: RoundedRectangle(cornerRadius: 16))
                            .overlay(RoundedRectangle(cornerRadius: 16).stroke(Color.black.opacity(0.07)))
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 18)
            }
        }
        .onAppear { selectedDay = DateUtils.dayOfWeek(Date()) }
    }

    private func timeRange(for course: Course) -> (Int, Int)? {
        guard let s = model.periodTime(course.startPeriod), let e = model.periodTime(course.endPeriod) else { return nil }
        return (s.startMinute, e.endMinute)
    }
}
