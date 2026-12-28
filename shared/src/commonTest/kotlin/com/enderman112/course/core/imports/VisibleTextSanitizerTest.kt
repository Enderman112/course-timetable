package com.enderman112.course.core.imports

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VisibleTextSanitizerTest {
    @Test
    fun `html input becomes table text without tags scripts or links`() {
        val html = """
            <html><head><script>stealToken()</script></head>
            <body><form><input value="secret"></form>
            <table><tr><td>课程</td><td>高数</td></tr>
            <tr><td>周次</td><td>1-16周</td></tr></table>
            <a href="https://webvpn.example/token">out</a></body></html>
        """.trimIndent()

        val result = VisibleTextSanitizer.forByoApi(html)

        assertTrue(result.contains("高数"))
        assertTrue(result.contains("1-16周"))
        assertFalse(result.contains("<"))
        assertFalse(result.contains("stealToken"))
        assertFalse(result.contains("https://"))
        assertFalse(result.contains("out"))
    }

    @Test
    fun `html without a table is rejected instead of sending page chrome`() {
        val result = VisibleTextSanitizer.forByoApi("<html><body><h1>登录</h1><form>password</form></body></html>")
        assertTrue(result.isEmpty())
    }

    @Test
    fun `plain table text is preserved with urls redacted`() {
        val result = VisibleTextSanitizer.forByoApi("高等数学\n周一 1-2节 1-16周\nhttps://example.com/token?x=1")
        assertTrue(result.contains("高等数学"))
        assertTrue(result.contains("周一 1-2节 1-16周"))
        assertFalse(result.contains("https://"))
        assertTrue(result.contains("[链接已移除]"))
    }
}
