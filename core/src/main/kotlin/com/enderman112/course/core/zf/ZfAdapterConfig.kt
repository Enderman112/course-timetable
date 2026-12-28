package com.enderman112.course.core.zf

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.format.DateTimeParseException

@Serializable
data class ZfSelectors(
    val table: String = "#kbgrid_table_0, #kblist_table",
    val gridTable: String = "#kbgrid_table_0",
    val listTable: String = "#kblist_table",
    val courseBlock: String = ".timetable_con",
    val courseTitle: String = ".title",
)

@Serializable
data class ZfFieldLabels(
    val weeks: String = "节/周",
    val listWeeks: String = "周数",
    val room: String = "上课地点",
    val teacher: String = "教师",
    val note: String = "选课备注",
    val rescheduledPrefix: String = "【调】",
    val makeupPrefix: String = "【补】",
)

/**
 * Everything school-specific lives here. The parser below only consumes this contract.
 * Entry URLs carry no session cookies or account credentials.
 */
@Serializable
data class ZfAdapterConfig(
    val id: String,
    val schoolName: String,
    val systemLabel: String,
    val loginMode: String,
    val entryUrl: String,
    /**
     * Optional school page opened once portal login has completed. For Huzhou Normal University
     * this is the application center where the user selects the academic system; the old
     * WebVPN timeline deep link redirected to a login page that could not complete SSO.
     */
    val academicEntryUrl: String? = null,
    val timetablePath: String,
    val firstWeekStartDate: String,
    val timeoutSeconds: Int = 25,
    /** Optional CSS selector for a school login page whose fixed-height container needs WebView correction. */
    val loginPageSelector: String? = null,
    /**
     * School-owned registrable domains (for example `huznu.edu.cn`) whose HTTP pages may be
     * loaded during WebView SSO redirects. HTTPS is always allowed; arbitrary HTTP hosts are not.
     */
    val allowedHttpHosts: List<String> = emptyList(),
    val selectors: ZfSelectors = ZfSelectors(),
    val fieldLabels: ZfFieldLabels = ZfFieldLabels(),
) {
    fun allowsHttpHost(host: String?): Boolean {
        val normalized = host?.trim()?.trimEnd('.')?.lowercase()?.takeIf { it.isNotEmpty() } ?: return false
        return allowedHttpHosts.any { allowed ->
            val domain = allowed.trim().trimStart('.').trimEnd('.').lowercase()
            domain.isNotEmpty() && (normalized == domain || normalized.endsWith(".$domain"))
        }
    }
}

object ZfAdapterConfigLoader {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun decode(raw: String): ZfAdapterConfig {
        val config = json.decodeFromString<ZfAdapterConfig>(raw)
        require(config.id.isNotBlank() && config.schoolName.isNotBlank() && config.systemLabel.isNotBlank()) {
            "适配器配置缺少 id、学校名或系统名"
        }
        require(config.loginMode.isNotBlank()) { "适配器配置缺少登录方式" }
        require(config.entryUrl.startsWith("https://") || config.entryUrl.startsWith("http://")) {
            "适配器入口地址必须是 http(s) URL"
        }
        config.academicEntryUrl?.let { url ->
            require(url.startsWith("https://") || url.startsWith("http://")) {
                "适配器教务入口地址必须是 http(s) URL"
            }
        }
        require(
            config.allowedHttpHosts.all { host ->
                host.isNotBlank() && host.none { it.isWhitespace() || it in "/:@?#\\" }
            },
        ) { "适配器 allowedHttpHosts 只能填写域名，不能包含协议、端口或路径" }
        require(config.timetablePath.isNotBlank()) { "适配器配置缺少课表页路径" }
        try {
            LocalDate.parse(config.firstWeekStartDate)
        } catch (_: DateTimeParseException) {
            throw IllegalArgumentException("适配器第一周起始日格式应为 yyyy-MM-dd")
        }
        require(config.timeoutSeconds in 5..120) { "适配器超时时间应在 5-120 秒" }
        require(config.selectors.courseBlock.isNotBlank() && config.selectors.courseTitle.isNotBlank()) {
            "适配器选择器不能为空"
        }
        require(config.fieldLabels.weeks.isNotBlank()) { "字段映射缺少周次标签" }
        return config
    }
}
