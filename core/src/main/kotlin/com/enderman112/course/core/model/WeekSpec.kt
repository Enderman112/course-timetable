package com.enderman112.course.core.model

enum class WeekParity(val label: String) {
    ALL(""),
    ODD("单"),
    EVEN("双"),
}

data class WeekRange(
    val start: Int,
    val end: Int,
    val parity: WeekParity = WeekParity.ALL,
) {
    init {
        require(start in 1..MAX_WEEK && end in 1..MAX_WEEK) { "周次必须在 1-$MAX_WEEK 之间" }
        require(start <= end) { "周次范围起点不能大于终点" }
    }
}

const val MAX_WEEK: Int = 60

data class WeekSpec(val ranges: List<WeekRange>) {
    init {
        require(ranges.isNotEmpty()) { "周次不能为空" }
    }

    fun contains(week: Int): Boolean {
        if (week !in 1..MAX_WEEK) return false
        return ranges.any { range ->
            week in range.start..range.end && when (range.parity) {
                WeekParity.ALL -> true
                WeekParity.ODD -> week % 2 == 1
                WeekParity.EVEN -> week % 2 == 0
            }
        }
    }

    fun weeks(): List<Int> = (1..MAX_WEEK).filter(::contains)

    fun overlap(other: WeekSpec): List<Int> = weeks().filter(other::contains)

    /**
     * 1-8,10-16双,1-3周(单),4-6周,第10周
     */
    fun canonical(): String = ranges.joinToString(",") { range ->
        val base = if (range.start == range.end) "${range.start}" else "${range.start}-${range.end}"
        base + range.parity.label
    }

    companion object {
        fun parse(raw: String): WeekSpec {
            val normalized = raw
                .replace('，', ',')
                .replace('、', ',')
                .replace('；', ',')
                .replace(';', ',')
                .replace('（', '(')
                .replace('）', ')')
                .replace('－', '-')
                .replace('—', '-')
                .replace('–', '-')
                .replace('~', '-')
                .replace('～', '-')
                .replace(" ", "")
                .trim()
            if (normalized.isBlank()) throw IllegalArgumentException("周次不能为空")
            var body = normalized
            // "1-2节" is a section prefix, not part of the weeks.
            body = body.replace(Regex("""^\(?\d+(?:-\d+)?节\)?"""), "")
            if (body.isBlank()) throw IllegalArgumentException("未找到周次")

            val ranges = body.split(',').filter { it.isNotBlank() }.map { part ->
                var token = part.removePrefix("第").trim()
                var parity = WeekParity.ALL
                if (token.contains('单') && token.contains('双')) {
                    throw IllegalArgumentException("单双周不能同时出现：$part")
                }
                if (token.contains('单')) parity = WeekParity.ODD
                if (token.contains('双')) parity = WeekParity.EVEN
                token = token
                    .replace("单", "")
                    .replace("双", "")
                    .removeSuffix("周")
                    .replace("(", "")
                    .replace(")", "")
                    .removeSuffix("周")
                    .trim()
                val match = Regex("""^(\d+)(?:-(\d+))?$""").matchEntire(token)
                    ?: throw IllegalArgumentException("无法识别的周次：$part")
                val start = match.groupValues[1].toInt()
                val end = match.groupValues.getOrNull(2).takeUnless { it.isNullOrEmpty() }?.toInt() ?: start
                WeekRange(start, end, parity)
            }
            require(ranges.isNotEmpty()) { "周次不能为空" }
            return WeekSpec(ranges)
        }
    }
}
