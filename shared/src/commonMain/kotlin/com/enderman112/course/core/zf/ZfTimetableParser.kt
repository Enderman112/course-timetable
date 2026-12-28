package com.enderman112.course.core.zf

import com.enderman112.course.core.imports.DraftCourse
import com.enderman112.course.core.imports.DraftIssue
import com.enderman112.course.core.imports.ImportDraft
import com.enderman112.course.core.imports.ImportSource
import com.enderman112.course.core.model.Course
import com.enderman112.course.core.model.CoursePalette
import com.enderman112.course.core.model.ScheduleType
import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Document
import com.fleeksoft.ksoup.nodes.Element

internal data class ZfTableMatch(val table: Element, val isGrid: Boolean)

internal object ZfTableLocator {
    fun find(document: Document, config: ZfAdapterConfig): ZfTableMatch? {
        val blockSelector = config.selectors.courseBlock
        val grid = config.selectors.gridTable.takeIf { it.isNotBlank() }?.let(document::selectFirst)
        if (grid != null && grid.selectFirst(blockSelector) != null) return ZfTableMatch(grid, true)
        val list = config.selectors.listTable.takeIf { it.isNotBlank() }?.let(document::selectFirst)
        if (list != null && list.selectFirst(blockSelector) != null) return ZfTableMatch(list, false)
        val fallback = config.selectors.table.takeIf { it.isNotBlank() }?.let(document::selectFirst) ?: return null
        return ZfTableMatch(fallback, fallback == grid)
    }
}

/**
 * Parser for the unified 正方 timetable HTML shape. It knows nothing about cookies, login,
 * WebVPN tokens or school-specific URLs; those stay in ZfAdapterConfig and the app layer.
 */
object ZfTimetableParser {
    private val SECTION_REGEX = Regex("""[\(（]\s*(\d+)\s*(?:-\s*(\d+))?\s*节\s*[\)）]""")
    private val TYPE_SUFFIX_REGEX = Regex("""[★☆〇■◆\s]+$""")
    private val SPACES = Regex("""\s+""")
    private val LIST_LABELS = listOf(
        "周数", "校区", "上课地点", "教师", "教学班", "教学班组成", "考核方式", "选课备注",
        "课程学时组成", "周学时", "总学时", "学分", "是否必修", "课程性质", "课程类别",
    )

    fun parse(html: String, config: ZfAdapterConfig): ImportDraft {
        val document = Ksoup.parse(html)
        val match = ZfTableLocator.find(document, config)
            ?: return ImportDraft(
                source = ImportSource.FILE_HTML,
                sourceLabel = config.schoolName,
                institutionName = config.schoolName,
                issues = listOf(DraftIssue("未找到课表表格，请确认已登录并打开个人课表页")),
            )
        val blocks = match.table.select(config.selectors.courseBlock)
        if (blocks.isEmpty()) {
            return ImportDraft(
                source = ImportSource.FILE_HTML,
                sourceLabel = config.schoolName,
                institutionName = config.schoolName,
                issues = listOf(DraftIssue("课表表格已找到，但没有课程块")),
            )
        }
        val courses = mutableListOf<DraftCourse>()
        val issues = mutableListOf<DraftIssue>()
        blocks.forEachIndexed { index, block ->
            val rawText = clean(block.text())
            val title = clean(block.selectFirst(config.selectors.courseTitle)?.text().orEmpty())
            val parsed = if (match.isGrid) parseGridBlock(block, title, rawText, index, config, issues)
            else parseListBlock(block, title, rawText, index, config, issues)
            if (parsed != null) courses += parsed
        }
        return ImportDraft(
            source = ImportSource.FILE_HTML,
            sourceLabel = "${config.schoolName} · ${config.systemLabel}",
            institutionName = config.schoolName,
            courses = courses,
            issues = issues,
        )
    }

    private fun parseGridBlock(
        block: Element,
        rawTitle: String,
        rawText: String,
        index: Int,
        config: ZfAdapterConfig,
        issues: MutableList<DraftIssue>,
    ): DraftCourse? {
        if (rawTitle.isBlank()) {
            issues += DraftIssue("第 ${index + 1} 个课程块缺少课程名", rawText = rawText)
            return null
        }
        val cell = block.parents().firstOrNull { it.tagName() == "td" && it.id().isNotBlank() }
        val idParts = cell?.id()?.split("-")
        val cellDay = idParts?.getOrNull(0)?.toIntOrNull()?.takeIf { it in 1..7 } ?: 0
        val cellPeriod = idParts?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..30 } ?: 0

        val fields = mutableMapOf<String, String>()
        for (p in block.select("p")) {
            val label = p.selectFirst("span[title]")?.attr("title")?.trim().orEmpty()
            if (label.isBlank()) continue
            val clone = p.clone()
            clone.select("span[title]").remove()
            val value = clean(clone.text())
            if (value.isNotBlank()) fields[label] = value
        }
        val weekValue = fields[config.fieldLabels.weeks].orEmpty()
        val section = SECTION_REGEX.find(weekValue)
        val start = section?.groupValues?.get(1)?.toIntOrNull() ?: cellPeriod
        val end = section?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() }?.toIntOrNull() ?: start
        val weeks = weekValue.replace(section?.value.orEmpty(), "").trim()
        return buildDraftCourse(
            draftId = "zf-grid-$index",
            rawTitle = rawTitle,
            rawText = rawText,
            day = cellDay,
            start = start,
            end = end,
            weeks = weeks,
            teacher = fields[config.fieldLabels.teacher].orEmpty(),
            room = fields[config.fieldLabels.room].orEmpty(),
            note = fields[config.fieldLabels.note].orEmpty(),
            index = index,
            config = config,
        )
    }

    private fun parseListBlock(
        block: Element,
        rawTitle: String,
        rawText: String,
        index: Int,
        config: ZfAdapterConfig,
        issues: MutableList<DraftIssue>,
    ): DraftCourse? {
        if (rawTitle.isBlank()) {
            issues += DraftIssue("第 ${index + 1} 个课程块缺少课程名", rawText = rawText)
            return null
        }
        val parents = generateSequence(block.parent()) { it.parent() }.toList()
        val day = parents.firstNotNullOfOrNull { element ->
            val id = element.id()
            when {
                element.tagName() == "tbody" && id.startsWith("xq_") -> id.removePrefix("xq_").toIntOrNull()
                id.startsWith("xq_rowspan_") -> id.removePrefix("xq_rowspan_").toIntOrNull()
                else -> null
            }
        }?.takeIf { it in 1..7 } ?: 0
        // In the list table the period cell is a sibling of the course cell, not an ancestor.
        val row = parents.firstOrNull { it.tagName() == "tr" }
        val jcId = row?.selectFirst("td[id^=jc_]")?.id().orEmpty()
        val jcParts = jcId.removePrefix("jc_").split("-")
        val fallbackStart = jcParts.getOrNull(1)?.toIntOrNull() ?: 0
        val fallbackEnd = jcParts.getOrNull(2)?.toIntOrNull() ?: fallbackStart
        val paragraphs = block.select("p")
        val sourceText = if (paragraphs.isNotEmpty()) paragraphs.joinToString(" ") { it.text() } else block.text()
        val fields = extractListFields(sourceText, config)
        val weekValue = fields[config.fieldLabels.weeks] ?: fields[config.fieldLabels.listWeeks].orEmpty()
        val section = SECTION_REGEX.find(weekValue)
        val start = section?.groupValues?.get(1)?.toIntOrNull() ?: fallbackStart
        val end = if (section != null) {
            section.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }?.toIntOrNull() ?: start
        } else {
            fallbackEnd
        }
        val weeks = weekValue.replace(section?.value.orEmpty(), "").trim()
        return buildDraftCourse(
            draftId = "zf-list-$index",
            rawTitle = rawTitle,
            rawText = rawText,
            day = day,
            start = start,
            end = end,
            weeks = weeks,
            teacher = fields[config.fieldLabels.teacher].orEmpty(),
            room = fields[config.fieldLabels.room].orEmpty(),
            note = fields[config.fieldLabels.note].orEmpty(),
            index = index,
            config = config,
        )
    }

    private fun extractListFields(source: String, config: ZfAdapterConfig): Map<String, String> {
        val text = clean(source)
        val labels = (LIST_LABELS + listOf(
            config.fieldLabels.weeks, config.fieldLabels.listWeeks, config.fieldLabels.room,
            config.fieldLabels.teacher, config.fieldLabels.note,
        )).map { it.trim() }.filter { it.isNotEmpty() }.distinct().sortedByDescending { it.length }
        val alt = labels.joinToString("|") { Regex.escape(it) }
        val regex = Regex("""(?:$alt)\s*[:：]\s*(.*?)(?=\s*(?:$alt)\s*[:：]|$)""")
        val result = mutableMapOf<String, String>()
        for (match in regex.findAll(text)) {
            val label = labels.firstOrNull { match.value.startsWith(it) } ?: continue
            val value = match.value.removePrefix(label).dropWhile { it == ' ' || it == ':' || it == '：' }.trim()
            if (value.isNotBlank() && label !in result) result[label] = value
        }
        return result
    }

    private fun buildDraftCourse(
        draftId: String,
        rawTitle: String,
        rawText: String,
        day: Int,
        start: Int,
        end: Int,
        weeks: String,
        teacher: String,
        room: String,
        note: String,
        index: Int,
        config: ZfAdapterConfig,
    ): DraftCourse {
        var title = rawTitle
        var scheduleType = ScheduleType.REGULAR
        val reschedule = config.fieldLabels.rescheduledPrefix
        val makeup = config.fieldLabels.makeupPrefix
        when {
            reschedule.isNotBlank() && title.startsWith(reschedule) -> {
                scheduleType = ScheduleType.RESCHEDULED
                title = title.removePrefix(reschedule)
            }
            makeup.isNotBlank() && title.startsWith(makeup) -> {
                scheduleType = ScheduleType.MAKEUP
                title = title.removePrefix(makeup)
            }
        }
        val name = title.replace(TYPE_SUFFIX_REGEX, "").trim()
        val course = Course(
            id = 0,
            name = name,
            teacher = clean(teacher),
            room = clean(room),
            note = clean(note).takeUnless { it == "无" }.orEmpty(),
            colorArgb = CoursePalette[index % CoursePalette.size],
            dayOfWeek = day,
            startPeriod = start,
            endPeriod = end,
            weeks = weeks.replace(SPACES, ""),
            scheduleType = scheduleType,
        )
        return DraftCourse(draftId = draftId, course = course, rawText = rawText)
    }

    private fun clean(raw: String): String = raw.replace('\u00A0', ' ').replace(SPACES, " ").trim()
}

/**
 * Only course blocks' visible text leave the device for BYO recognition.
 * Never pass raw HTML, cookies, passwords, or page URLs to this extractor.
 */
object VisibleTableTextExtractor {
    private const val MAX_CHARS = 12_000
    private val SPACES = Regex("""\s+""")

    fun extract(html: String, config: ZfAdapterConfig): String {
        val document = Ksoup.parse(html)
        val match = ZfTableLocator.find(document, config) ?: return ""
        val blocks = match.table.select(config.selectors.courseBlock)
        if (blocks.isEmpty()) return ""
        val builder = StringBuilder()
        blocks.forEachIndexed { index, block ->
            val line = block.text().replace('\u00A0', ' ').replace(SPACES, " ").trim()
            if (line.isEmpty()) return@forEachIndexed
            if (builder.isNotEmpty()) builder.append('\n')
            builder.append("- ").append(line)
            if (builder.length > MAX_CHARS) {
                return builder.substring(0, MAX_CHARS).trimEnd() + "\n…（已截断）"
            }
        }
        return builder.toString().trim()
    }
}
