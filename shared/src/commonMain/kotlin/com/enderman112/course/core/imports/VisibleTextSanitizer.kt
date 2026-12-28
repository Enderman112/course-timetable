package com.enderman112.course.core.imports

import com.fleeksoft.ksoup.Ksoup

/**
 * Produces the only text that may leave the device for BYO API recognition:
 * visible cells of a timetable table, with HTML structure, scripts, forms and links removed.
 */
object VisibleTextSanitizer {
    private const val MAX_CHARS = 12_000
    private val URL_REGEX = Regex("""(?i)\bhttps?://[^\s"'<>]+""")
    private val SPACE_REGEX = Regex("""[ \t\u00A0]+""")
    private val NEWLINE_REGEX = Regex("""\s*\n\s*""")

    fun forByoApi(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val visible = if (trimmed.contains('<')) {
            val document = Ksoup.parse(trimmed)
            document.select("script, style, noscript, iframe, object, embed, form, input, button, select, textarea, link, meta").remove()
            val table = document.selectFirst("table") ?: return ""
            table.text()
        } else {
            trimmed
                .replace('\u00A0', ' ')
                .lines()
                .joinToString("\n") { line -> SPACE_REGEX.replace(line, " ").trim() }
                .replace(NEWLINE_REGEX, "\n")
        }
        val redacted = URL_REGEX.replace(visible, "[链接已移除]").trim()
        return redacted.take(MAX_CHARS)
    }
}
