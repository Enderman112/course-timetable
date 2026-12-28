package com.enderman112.course.core.zf

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.safety.Cleaner
import org.jsoup.safety.Safelist

/**
 * Builds a privacy-reduced report for an unsupported school page.
 * Only the timetable table is kept; scripts, forms, links, meta tags, and title headers are removed.
 */
object AdaptationReportBuilder {
    private const val MAX_HTML_CHARS = 60_000
    private const val MAX_DESCRIPTION_CHARS = 2_000

    private val URL_REGEX = Regex("""(?i)\bhttps?://[^\s"'<>]+""")
    private val QUERY_REGEX = Regex("""\?[A-Za-z0-9_=&%./:-]{6,}""")
    private val STUDENT_ID_REGEX = Regex("""(学号|工号|考号|账号)\s*[:：]?\s*[A-Za-z0-9]{6,}""")
    private val LONG_TOKEN_REGEX = Regex("""\b[A-Za-z0-9_-]{32,}\b""")
    private val NAME_COURSE_REGEX = Regex("""[\u4e00-\u9fa5·]{2,8}的课表""")

    fun build(
        systemType: String,
        description: String,
        html: String?,
        screenshotIncluded: Boolean = false,
        appVersion: String = "1.0.0",
        nowText: String = "",
    ): String {
        val cleanDescription = redactText(description.trim()).take(MAX_DESCRIPTION_CHARS)
        val sanitizedHtml = if (html.isNullOrBlank()) {
            if (screenshotIncluded) "（使用截图，不在文本报告中重复上传页面 HTML）" else "（未提供 HTML）"
        } else {
            sanitizeTimetableHtml(html) ?: "（未能从提供的 HTML 中提取课表表格，请提供课表页截图或表格 HTML）"
        }
        return buildString {
            appendLine("# 课表适配反馈")
            appendLine()
            appendLine("- 系统类型：${redactText(systemType.trim()).ifBlank { "未填写" }}")
            appendLine("- App 版本：$appVersion")
            if (nowText.isNotBlank()) appendLine("- 生成时间：${redactText(nowText)}")
            appendLine("- 是否附截图：${if (screenshotIncluded) "是（另行上传）" else "否"}")
            appendLine()
            appendLine("## 页面说明")
            appendLine(cleanDescription.ifBlank { "（未填写）" })
            appendLine()
            appendLine("## 脱敏课表 HTML")
            appendLine("```html")
            appendLine(sanitizedHtml)
            appendLine("```")
            appendLine()
            appendLine("> 报告由 App 生成：已移除页面地址、脚本、表单、元数据与课表标题个人信息；请发送前再检查一次说明文字和截图。")
            appendLine("> 请勿在说明或截图中提供 Cookie、密码、完整敏感 URL、学号或姓名。")
        }
    }

    fun sanitizeTimetableHtml(rawHtml: String): String? {
        val source = Jsoup.parse(rawHtml)
        val table = source.selectFirst("#kbgrid_table_0")
            ?: source.selectFirst("#kblist_table")
            ?: source.selectFirst("table")
            ?: return null
        val tableClone = table.clone()
        // Header contains student name/ID and term banners; it is not needed for adapter work.
        tableClone.select(".timetable_title, .pull-right, h1, h2, h3, h4, h5, h6").remove()
        tableClone.select("[style]").removeAttr("style")
        tableClone.select("[onclick], [onchange], [onload], [onerror]").removeAttr("onclick")
        val safelist = Safelist.none()
            .addTags(
                "table", "thead", "tbody", "tfoot", "tr", "td", "th", "caption",
                "div", "span", "p", "u", "b", "i", "font", "br", "center",
            )
            .addAttributes(":all", "class", "id", "title", "colspan", "rowspan")
        val dirty = Document("https://redacted.invalid/")
        dirty.outputSettings(Document.OutputSettings().prettyPrint(false))
        dirty.body().appendChild(tableClone)
        val clean = Cleaner(safelist).clean(dirty)
        val body = clean.body().html()
        val redacted = redactText(body)
        return if (redacted.length > MAX_HTML_CHARS) {
            redacted.take(MAX_HTML_CHARS) + "\n<!-- 内容过长，已截断 -->"
        } else {
            redacted
        }
    }

    fun redactText(raw: String): String {
        var text = raw
        text = URL_REGEX.replace(text, "[URL已移除]")
        text = QUERY_REGEX.replace(text, "?[参数已移除]")
        text = STUDENT_ID_REGEX.replace(text) { match ->
            val key = match.groupValues[1]
            "$key：[已移除]"
        }
        text = NAME_COURSE_REGEX.replace(text, "[姓名已移除]的课表")
        text = LONG_TOKEN_REGEX.replace(text, "[长标识已移除]")
        return text
    }
}
