package com.enderman112.course.core.byo

import com.enderman112.course.core.imports.ImportDraft
import com.enderman112.course.core.imports.ImportSource
import com.enderman112.course.core.imports.VisibleTextSanitizer

object ByoDefaults {
    const val DEEPSEEK_BASE_URL = "https://api.deepseek.com"
    const val DEEPSEEK_MODEL = "deepseek-flash"
}

data class ByoApiConfig(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
)

interface ByoRecognizer {
    suspend fun recognizeText(text: String, config: ByoApiConfig): Result<ImportDraft>
    suspend fun recognizeImage(imageBytes: ByteArray, mimeType: String, config: ByoApiConfig): Result<ImportDraft>
}

sealed interface ByoOutcome {
    data class Ready(val draft: ImportDraft) : ByoOutcome
    data class NeedsManualFallback(val message: String, val canRetry: Boolean = true) : ByoOutcome
}

/**
 * BYO recognition is deliberately an import source, never a writer:
 * it returns a draft for review, or a fallback signal that keeps manual editing available.
 */
class ByoImportFlow(private val recognizer: ByoRecognizer) {
    suspend fun recognizeText(text: String, config: ByoApiConfig): ByoOutcome {
        val missing = missingConfig(config) ?: if (text.isBlank()) "请先粘贴课表表格文本" else null
        if (missing != null) return ByoOutcome.NeedsManualFallback(missing, canRetry = false)
        val visibleText = VisibleTextSanitizer.forByoApi(text)
        if (visibleText.isBlank()) {
            return ByoOutcome.NeedsManualFallback("未找到可见的课表表格文本，请粘贴表格内容或改用手动添加")
        }
        return toOutcome(recognizer.recognizeText(visibleText, config))
    }

    suspend fun recognizeImage(imageBytes: ByteArray, config: ByoApiConfig): ByoOutcome {
        val missing = missingConfig(config) ?: if (imageBytes.isEmpty()) "所选截图为空" else null
        if (missing != null) return ByoOutcome.NeedsManualFallback(missing, canRetry = false)
        return toOutcome(recognizer.recognizeImage(imageBytes, "image/jpeg", config))
    }

    private fun missingConfig(config: ByoApiConfig): String? = when {
        config.baseUrl.isBlank() -> "请先配置 API 地址"
        config.model.isBlank() -> "请先配置模型名称"
        config.apiKey.isBlank() -> "尚未配置 API Key"
        else -> null
    }

    private fun toOutcome(result: Result<ImportDraft>): ByoOutcome = result.fold(
        onSuccess = { draft ->
            if (draft.courses.isEmpty()) {
                val detail = draft.issues.firstOrNull()?.message
                ByoOutcome.NeedsManualFallback(detail ?: "未识别到课程，请检查内容或手动添加")
            } else {
                ByoOutcome.Ready(draft)
            }
        },
        onFailure = { error ->
            ByoOutcome.NeedsManualFallback(error.message ?: "识别失败，请手动添加课程")
        },
    )
}
