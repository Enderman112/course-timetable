package com.enderman112.course.core.zf

/**
 * Embedded adapter configs shared by Android and iOS.
 * The JSON source of truth lives in `shared/src/commonMain/resources/adapters`.
 */
object AdapterCatalog {
    const val HUZNU_ZF_ID = "huznu-zf"

    val huzhouZfJson: String = """
        {
          "id": "huznu-zf",
          "schoolName": "湖州师范大学",
          "systemLabel": "正方教务（新版）",
          "loginMode": "WEBVIEW_MANUAL",
          "entryUrl": "https://webvpn.huznu.edu.cn/",
          "academicEntryUrl": "https://mh.huznu.edu.cn/application-center",
          "timetablePath": "/jwglxt/kbcx/xskbcx_cxXskbcxIndex.html",
          "firstWeekStartDate": "2026-09-07",
          "timeoutSeconds": 25,
          "loginPageSelector": ".login-page",
          "allowedHttpHosts": ["huznu.edu.cn"],
          "selectors": {
            "table": "#kbgrid_table_0, #kblist_table",
            "gridTable": "#kbgrid_table_0",
            "listTable": "#kblist_table",
            "courseBlock": ".timetable_con",
            "courseTitle": ".title"
          },
          "fieldLabels": {
            "weeks": "节/周",
            "listWeeks": "周数",
            "room": "上课地点",
            "teacher": "教师",
            "note": "选课备注",
            "rescheduledPrefix": "【调】",
            "makeupPrefix": "【补】"
          }
        }
    """.trimIndent()

    val huzhouZf: ZfAdapterConfig by lazy { ZfAdapterConfigLoader.decode(huzhouZfJson) }

    val all: List<ZfAdapterConfig> by lazy { listOf(huzhouZf) }
}
