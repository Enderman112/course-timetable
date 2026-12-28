package com.enderman112.course.importing

import com.enderman112.course.core.imports.DraftCourse
import com.enderman112.course.core.imports.DraftIssue
import com.enderman112.course.core.imports.ImportDraft
import com.enderman112.course.core.imports.ImportSource
import com.enderman112.course.core.model.Course
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ByoImportFlowTest {
    private val config = ByoApiConfig("https://api.deepseek.com", "sk-test", "deepseek-flash")

    @Test
    fun `api failure returns manual fallback and never writes courses`() = runTest {
        var writeCalls = 0
        val recognizer = object : ByoRecognizer {
            override suspend fun recognizeText(text: String, config: ByoApiConfig): Result<ImportDraft> {
                writeCalls++
                return Result.failure(IllegalStateException("API 调用失败，请检查网络与配置"))
            }

            override suspend fun recognizeImage(imageBytes: ByteArray, mimeType: String, config: ByoApiConfig): Result<ImportDraft> =
                Result.failure(IllegalStateException("vision unsupported"))
        }
        val flow = ByoImportFlow(recognizer)

        val outcome = flow.recognizeText("高等数学\n周一 1-2节 1-16周", config)

        val fallback = assertIs<ByoOutcome.NeedsManualFallback>(outcome)
        assertTrue(fallback.canRetry)
        assertTrue(fallback.message.contains("API 调用失败"))
        assertEquals(1, writeCalls)
        assertEquals(0, DatabaseWrites.count)
    }

    @Test
    fun `empty recognition result falls back to manual editing`() = runTest {
        val recognizer = fakeRecognizer(
            Result.success(ImportDraft(source = ImportSource.BYO_TEXT, issues = listOf(DraftIssue("图片中没有可读课表")))),
        )
        val outcome = ByoImportFlow(recognizer).recognizeText("xx", config)
        val fallback = assertIs<ByoOutcome.NeedsManualFallback>(outcome)
        assertTrue(fallback.message.contains("没有可读课表"))
        assertTrue(fallback.canRetry)
    }

    @Test
    fun `missing api key falls back without calling network`() = runTest {
        var calls = 0
        val recognizer = object : ByoRecognizer {
            override suspend fun recognizeText(text: String, config: ByoApiConfig): Result<ImportDraft> {
                calls++
                return Result.failure(IllegalStateException("must not be called"))
            }

            override suspend fun recognizeImage(imageBytes: ByteArray, mimeType: String, config: ByoApiConfig): Result<ImportDraft> {
                calls++
                return Result.failure(IllegalStateException("must not be called"))
            }
        }
        val outcome = ByoImportFlow(recognizer).recognizeText("高数", config.copy(apiKey = ""))
        val fallback = assertIs<ByoOutcome.NeedsManualFallback>(outcome)
        assertFalse(fallback.canRetry)
        assertEquals(0, calls)
    }

    @Test
    fun `html pasted as text is reduced to visible table before reaching recognizer`() = runTest {
        var sent = ""
        val recognizer = object : ByoRecognizer {
            override suspend fun recognizeText(text: String, config: ByoApiConfig): Result<ImportDraft> {
                sent = text
                return Result.success(
                    ImportDraft(
                        source = ImportSource.BYO_TEXT,
                        courses = listOf(DraftCourse("byo-text-1", Course(name = "高数", dayOfWeek = 1, startPeriod = 1, endPeriod = 2, weeks = "1-16"))),
                    ),
                )
            }

            override suspend fun recognizeImage(imageBytes: ByteArray, mimeType: String, config: ByoApiConfig): Result<ImportDraft> =
                Result.failure(IllegalStateException("unused"))
        }
        val raw = "<html><body><script>secret()</script><table><tr><td>高等数学</td><td>1-16周</td></tr></table></body></html>"
        val outcome = ByoImportFlow(recognizer).recognizeText(raw, config)
        assertIs<ByoOutcome.Ready>(outcome)
        assertTrue(sent.contains("高等数学"))
        assertFalse(sent.contains("<"))
        assertFalse(sent.contains("secret"))
    }

    @Test
    fun `image failure also falls back`() = runTest {
        val flow = ByoImportFlow(fakeRecognizer(Result.failure(IllegalStateException("HTTP 400"))))
        val outcome = flow.recognizeImage(byteArrayOf(1, 2, 3), config)
        val fallback = assertIs<ByoOutcome.NeedsManualFallback>(outcome)
        assertTrue(fallback.message.contains("HTTP 400"))
    }

    private fun fakeRecognizer(result: Result<ImportDraft>) = object : ByoRecognizer {
        override suspend fun recognizeText(text: String, config: ByoApiConfig): Result<ImportDraft> = result
        override suspend fun recognizeImage(imageBytes: ByteArray, mimeType: String, config: ByoApiConfig): Result<ImportDraft> = result
    }

    private object DatabaseWrites {
        var count: Int = 0
    }
}
