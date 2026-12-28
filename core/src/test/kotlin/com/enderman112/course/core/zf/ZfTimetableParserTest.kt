package com.enderman112.course.core.zf

import com.enderman112.course.core.imports.ImportReviewer
import com.enderman112.course.core.model.ScheduleType
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ZfTimetableParserTest {
    private val config = ZfAdapterConfigLoader.decode(
        File("../app/src/main/assets/adapters/huznu_zf.json").readText(),
    )

    private val gridHtml = """
        <html><head><title>个人课表查询</title></head><body>
        <div>Cookie: JSESSIONID=do-not-leak</div>
        <table id="kbgrid_table_0"><tbody>
        <tr><td colspan="9"><div class="timetable_title">2026-2027学年第1学期 张三的课表 学号：2025000001</div></td></tr>
        <tr><td rowspan="2">上午</td><td>1</td>
          <td rowspan="2" id="1-1" class="td_wrap">
            <div class="timetable_con text-left">
              <span class="title"><font color="blue">生物化学与分子生物学★</font></span>
              <p><span data-toggle="tooltip" title="节/周"><font><span class="glyphicon glyphicon-time"></span></font></span><font> (1-2节)1-16周</font></p>
              <p><span data-toggle="tooltip" title="上课地点"><font><span class="glyphicon glyphicon-map-marker"></span></font></span><font> 本部 32号楼32-304</font></p>
              <p><span data-toggle="tooltip" title="教师 "><font><span class="glyphicon glyphicon-user"></span></font></span><font> 张老师,李老师</font></p>
              <p><span data-toggle="tooltip" title="选课备注"><font><span></span></font></span><font> 带实验报告</font></p>
            </div>
          </td>
          <td rowspan="2" id="2-1" class="td_wrap">
            <div class="timetable_con text-left">
              <u class="title showJxbtkjl"><font color="blue">【调】大学生职业发展与就业指导（1）★</font></u>
              <p><span data-toggle="tooltip" title="节/周"><font></font></span><font> (1-2节)1-3周(单),4-6周</font></p>
              <p><span data-toggle="tooltip" title="上课地点"><font></font></span><font> 本部 32号楼32-504</font></p>
              <p><span data-toggle="tooltip" title="教师 "><font></font></span><font> 王老师</font></p>
            </div>
          </td>
          <td id="3-1"></td>
          <td rowspan="2" id="4-1" class="td_wrap">
            <div class="timetable_con text-left">
              <span class="title"><font color="blue">大学英语（3）★</font></span>
              <p><span data-toggle="tooltip" title="节/周"><font></font></span><font> (1-2节)1-9周,11-17周</font></p>
              <p><span data-toggle="tooltip" title="上课地点"><font></font></span><font> 32号楼32-307</font></p>
              <p><span data-toggle="tooltip" title="教师 "><font></font></span><font> 赵老师</font></p>
            </div>
          </td>
        </tr></tbody></table>
        <table id="kblist_table"><tbody id="xq_1"><tr><td id="xq_rowspan_1">星期一</td></tr>
          <tr><td id="jc_1-3-4">3-4</td><td><div class="timetable_con"><span class="title">列表里的课★</span><p><font>周数：1-8周 上课地点：A101 教师 ：钱老师 选课备注： </font></p></div></td></tr>
        </tbody></table>
        </body></html>
    """.trimIndent()

    private val listOnlyHtml = """
        <html><body>
        <table id="kblist_table"><tbody>
          <tr class="tbody_head"><td>星期</td><td>节次</td><td>课表信息</td></tr>
        </tbody><tbody id="xq_1">
          <tr><td id="xq_rowspan_1" rowspan="2">星期一</td></tr>
          <tr><td id="jc_1-1-2">1-2</td><td><div class="timetable_con"><span class="title">测试课程★</span>
          <p><font>周数：1-16周 校区:本部 上课地点：32号楼32-304 教师 ：孙老师 教学班：某班 选课备注：无</font></p></div></td></tr>
        </tbody>
        <tbody id="xq_3">
          <tr><td id="xq_rowspan_3" rowspan="1">星期三</td></tr>
          <tr><td id="jc_3-5-6">5-6</td><td><div class="timetable_con"><span class="title">【补】实验课☆</span>
          <p><font>周数：2-8双,10-12周 上课地点：实验楼201 教师 ：周老师</font></p></div></td></tr>
        </tbody></table>
        </body></html>
    """.trimIndent()

    @Test
    fun parsesRealGridShapeAndPrefersGridTable() {
        val draft = ZfTimetableParser.parse(gridHtml, config)
        assertEquals(3, draft.courses.size)
        assertTrue(draft.issues.isEmpty())
        val first = draft.courses[0].course
        assertEquals("生物化学与分子生物学", first.name)
        assertEquals(1, first.dayOfWeek)
        assertEquals(1, first.startPeriod)
        assertEquals(2, first.endPeriod)
        assertEquals("1-16周", first.weeks)
        assertEquals("张老师,李老师", first.teacher)
        assertEquals("本部 32号楼32-304", first.room)
        assertEquals("带实验报告", first.note)
        assertEquals(ScheduleType.REGULAR, first.scheduleType)

        val second = draft.courses[1].course
        assertEquals("大学生职业发展与就业指导（1）", second.name)
        assertEquals(ScheduleType.RESCHEDULED, second.scheduleType)
        assertEquals(2, second.dayOfWeek)
        assertEquals("1-3周(单),4-6周", second.weeks)
        assertEquals("32号楼32-504", second.room.substringAfter(" "))
        assertTrue(draft.courses.none { it.course.name.contains("列表里的课") })

        val third = draft.courses[2].course
        assertEquals(4, third.dayOfWeek)
        assertEquals("1-9周,11-17周", third.weeks)
        val review = ImportReviewer.review(draft, emptyList(), 12)
        assertEquals(3, review.validEntries.size)
        assertEquals("1-16", review.validEntries[0].normalized?.weeks)
        assertEquals("1-3单,4-6", review.validEntries[1].normalized?.weeks)
    }

    @Test
    fun parsesListTableAndMakeupType() {
        val draft = ZfTimetableParser.parse(listOnlyHtml, config)
        assertEquals(2, draft.courses.size)
        assertTrue(draft.issues.isEmpty())
        val first = draft.courses[0].course
        assertEquals("测试课程", first.name)
        assertEquals(1, first.dayOfWeek)
        assertEquals(1, first.startPeriod)
        assertEquals(2, first.endPeriod)
        assertEquals("1-16周", first.weeks)
        assertEquals("32号楼32-304", first.room)
        assertEquals("孙老师", first.teacher)
        assertEquals("", first.note)
        val second = draft.courses[1].course
        assertEquals("实验课", second.name)
        assertEquals(ScheduleType.MAKEUP, second.scheduleType)
        assertEquals(3, second.dayOfWeek)
        assertEquals(5, second.startPeriod)
        assertEquals(6, second.endPeriod)
        assertEquals("2-8双,10-12周", second.weeks)
        assertTrue(ImportReviewer.review(draft, emptyList(), 12).entries.all { it.valid })
    }

    @Test
    fun missingTableBecomesAnIssueInsteadOfCrashing() {
        val draft = ZfTimetableParser.parse("<html><body><div>请先登录</div></body></html>", config)
        assertTrue(draft.courses.isEmpty())
        assertEquals(1, draft.issues.size)
        assertTrue(draft.issues.first().message.contains("未找到课表表格"))
    }

    @Test
    fun malformedValuesAreKeptAsDraftsWithValidationErrors() {
        val html = """<table id="kbgrid_table_0"><tr><td id="1-1"><div class="timetable_con"><span class="title">坏数据★</span><p><span title="节/周"></span><font> (1-2节)abc周</font></p></div></td></tr></table>"""
        val draft = ZfTimetableParser.parse(html, config)
        assertEquals(1, draft.courses.size)
        val review = ImportReviewer.review(draft, emptyList(), 12)
        assertFalse(review.entries.first().valid)
        assertTrue(review.entries.first().errors.any { it.contains("周次") })
    }

    @Test
    fun visibleTextContainsOnlyCourseBlocksNoHtmlCookieOrUrl() {
        val text = VisibleTableTextExtractor.extract(gridHtml, config)
        assertTrue(text.contains("生物化学与分子生物学"))
        assertFalse(text.contains("<"))
        assertFalse(text.contains("Cookie", ignoreCase = true))
        assertFalse(text.contains("JSESSIONID"))
        assertFalse(text.contains("http", ignoreCase = true))
        assertFalse(text.contains("列表里的课"))
        assertEquals("", VisibleTableTextExtractor.extract("<html><body>login</body></html>", config))
    }

    @Test
    fun configIsLoadedFromSchoolAssetAndRejectsBadDates() {
        assertEquals("湖州师范大学", config.schoolName)
        assertEquals("WEBVIEW_MANUAL", config.loginMode)
        assertEquals("/jwglxt/kbcx/xskbcx_cxXskbcxIndex.html", config.timetablePath)
        assertNotNull(config.academicEntryUrl)
        assertTrue(config.academicEntryUrl!!.startsWith("https://webvpn.huznu.edu.cn/http/"))
        assertTrue(config.academicEntryUrl!!.contains("/jwglxt/kbcx/xskbcx_cxXskbcxIndex.html"))
        assertTrue(config.allowsHttpHost("syjw.huznu.edu.cn"))
        val broken = """{"id":"x","schoolName":"x","systemLabel":"x","loginMode":"WEBVIEW_MANUAL","entryUrl":"https://example.com","timetablePath":"/","firstWeekStartDate":"2026-13-40"}"""
        kotlin.test.assertFailsWith<IllegalArgumentException> { ZfAdapterConfigLoader.decode(broken) }
    }

    @Test
    fun academicEntryUrlIsOptionalButMustBeHttp() {
        val minimal = """{"id":"x","schoolName":"x","systemLabel":"x","loginMode":"WEBVIEW_MANUAL","entryUrl":"https://example.com","timetablePath":"/","firstWeekStartDate":"2026-09-07"}"""
        assertNull(ZfAdapterConfigLoader.decode(minimal).academicEntryUrl)
        val unsafe = minimal.replace("}", ""","academicEntryUrl":"javascript:alert(1)"}""")
        kotlin.test.assertFailsWith<IllegalArgumentException> { ZfAdapterConfigLoader.decode(unsafe) }
    }

    @Test
    fun httpAllowlistMatchesOnlySchoolDomainAndSubdomains() {
        val minimal = """{"id":"x","schoolName":"x","systemLabel":"x","loginMode":"WEBVIEW_MANUAL","entryUrl":"https://example.com","timetablePath":"/","firstWeekStartDate":"2026-09-07","allowedHttpHosts":["School.Example.EDU"]}"""
        val loaded = ZfAdapterConfigLoader.decode(minimal)
        assertTrue(loaded.allowsHttpHost("school.example.edu"))
        assertTrue(loaded.allowsHttpHost("jwglxt.school.example.edu"))
        assertFalse(loaded.allowsHttpHost("evil-school.example.edu"))
        assertFalse(loaded.allowsHttpHost("school.example.edu.evil.com"))
        assertFalse(loaded.allowsHttpHost("example.com"))
        assertFalse(loaded.allowsHttpHost(null))
    }

    @Test
    fun httpAllowlistRejectsSchemesPortsAndPaths() {
        val minimal = """{"id":"x","schoolName":"x","systemLabel":"x","loginMode":"WEBVIEW_MANUAL","entryUrl":"https://example.com","timetablePath":"/","firstWeekStartDate":"2026-09-07","allowedHttpHosts":["http://school.example.edu"]}"""
        kotlin.test.assertFailsWith<IllegalArgumentException> { ZfAdapterConfigLoader.decode(minimal) }
        kotlin.test.assertFailsWith<IllegalArgumentException> {
            ZfAdapterConfigLoader.decode(minimal.replace("http://school.example.edu", "school.example.edu:8080"))
        }
    }

    @Test
    fun adaptationReportRedactsPrivateContent() {
        val html = """
            <html><head>
              <meta name="csrf" content="CSRF-SECRET">
              <script>var token = "SCRIPT-SECRET";</script>
              <link rel="stylesheet" href="https://webvpn.huznu.edu.cn/secret.css">
            </head><body>
              <a href="https://webvpn.huznu.edu.cn/http/webvpn-TOKEN/jwglxt/x?token=SECRET">个人课表</a>
              <form action="/login"><input name="password" value="PASSWORD-SECRET"></form>
              <table id="kbgrid_table_0"><tr><td colspan="2">
                <div class="timetable_title">2026-2027学年第1学期 张三的课表 学号：2025000001</div>
              </td></tr>
              <tr><td id="1-1"><div class="timetable_con" onclick="evil()">
                <span class="title">测试课程★</span>
                <p><span title="节/周">time</span><font> (1-2节)1-16周</font></p>
                <p><span title="上课地点">pin</span><font> 32号楼32-304</font></p>
              </div></td></tr></table>
            </body></html>
        """.trimIndent()
        val report = AdaptationReportBuilder.build(
            systemType = "正方教务",
            description = "课表页不识别，地址 https://webvpn.huznu.edu.cn/?token=SECRET ，Cookie=abc",
            html = html,
            screenshotIncluded = false,
            appVersion = "1.0.0",
            nowText = "2026-12-28",
        )
        assertTrue(report.contains("```html"))
        assertTrue(report.contains("<table"))
        assertTrue(report.contains("测试课程"))
        assertTrue(report.contains("title=\"节/周\""))
        assertFalse(report.contains("CSRF-SECRET"))
        assertFalse(report.contains("SCRIPT-SECRET"))
        assertFalse(report.contains("PASSWORD-SECRET"))
        assertFalse(report.contains("webvpn-TOKEN"))
        assertFalse(report.contains("2025000001"))
        assertFalse(report.contains("张三"))
        assertFalse(report.contains("onclick"))
        assertFalse(report.contains("<meta"))
        assertFalse(report.contains("<script"))
        assertFalse(report.contains("<input"))
        assertFalse(report.contains("token=SECRET"))
        assertFalse(report.contains("https://"))
        val screenshotReport = AdaptationReportBuilder.build("未知系统", "只提供截图", null, screenshotIncluded = true)
        assertTrue(screenshotReport.contains("是否附截图：是"))
        assertTrue(screenshotReport.contains("使用截图"))
    }
}
