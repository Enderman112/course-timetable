package com.enderman112.course.data.byo

import com.enderman112.course.core.byo.ByoApiConfig
import com.enderman112.course.core.byo.ByoRecognizer
import com.enderman112.course.core.imports.DraftCourse
import com.enderman112.course.core.imports.DraftIssue
import com.enderman112.course.core.imports.ImportDraft
import com.enderman112.course.core.imports.ImportSource
import com.enderman112.course.core.model.Course
import com.enderman112.course.core.model.CoursePalette
import com.enderman112.course.core.model.ScheduleType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * Minimal OpenAI-compatible Chat Completions client dedicated to BYO recognition.
 * It has no logging interceptor and sends only user-supplied table text or a selected screenshot.
 */
class OpenAiCompatibleByoRecognizer(
    private val client: OkHttpClient = defaultClient(),
    private val json: Json = defaultJson(),
) : ByoRecognizer {
    override suspend fun recognizeText(text: String, config: ByoApiConfig): Result<ImportDraft> {
        val visible = com.enderman112.course.core.imports.VisibleTextSanitizer.forByoApi(text)
        if (visible.isBlank()) {
            return Result.failure(IOException("未找到可见的课表表格文本"))
        }
        return request(
            config = config,
            userContent = JsonPrimitive("以下是课表页可见表格文本：\n$visible"),
            source = ImportSource.BYO_TEXT,
        )
    }

    override suspend fun recognizeImage(imageBytes: ByteArray, mimeType: String, config: ByoApiConfig): Result<ImportDraft> {
        if (imageBytes.isEmpty()) return Result.failure(IOException("截图为空"))
        val safeMime = mimeType.takeIf { it in setOf("image/jpeg", "image/png", "image/webp") } ?: "image/jpeg"
        val dataUrl = "data:$safeMime;base64,${Base64.getEncoder().encodeToString(imageBytes)}"
        val content = buildJsonArray {
            add(buildJsonObject {
                put("type", "text")
                put("text", "请识别这张课表截图中所有可见课程，并按系统要求仅输出 JSON。")
            })
            add(buildJsonObject {
                put("type", "image_url")
                putJsonObject("image_url") { put("url", dataUrl) }
            })
        }
        return request(config = config, userContent = content, source = ImportSource.BYO_IMAGE)
    }

    private suspend fun request(
        config: ByoApiConfig,
        userContent: JsonElement,
        source: ImportSource,
    ): Result<ImportDraft> {
        if (config.apiKey.isBlank()) return Result.failure(IOException("尚未配置 API Key"))
        if (config.model.isBlank()) return Result.failure(IOException("尚未配置模型名称"))
        val endpoint = runCatching { endpointUrl(config.baseUrl) }.getOrElse {
            return Result.failure(IOException("API 地址无效，请填写 http(s) 开头的 baseUrl"))
        }
        val payload = buildJsonObject {
            put("model", config.model.trim())
            put("temperature", 0)
            put("stream", false)
            putJsonArray("messages") {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", SYSTEM_PROMPT)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", userContent)
                })
            }
        }
        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer ${config.apiKey.trim()}")
            .header("Accept", "application/json")
            .post(json.encodeToString<JsonElement>(payload).toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return withContext(Dispatchers.IO) {
            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(IOException("API 请求失败（HTTP ${response.code}）"))
                    }
                    val body = response.body.string()
                    if (body.isBlank()) return@withContext Result.failure(IOException("API 返回了空响应"))
                    parseResponse(body, source)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Deliberately avoid echoing exception text that might contain URL or request details.
                Result.failure(IOException("API 调用失败，请检查网络与配置"))
            }
        }
    }

    private fun parseResponse(body: String, source: ImportSource): Result<ImportDraft> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrElse {
            return Result.failure(IOException("API 响应格式不是 JSON"))
        }
        val content = runCatching {
            root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
        }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IOException("API 响应中没有可读的识别结果"))
        val jsonCandidate = extractJsonObject(content)
            ?: return Result.failure(IOException("API 未返回课表 JSON，请更换模型后重试"))
        val payload = runCatching { json.decodeFromString<ByoPayload>(jsonCandidate) }.getOrElse {
            return Result.failure(IOException("API 返回的课表结构不符合约定，请手动添加或重试"))
        }
        val label = when (source) {
            ImportSource.BYO_IMAGE -> "用户 API 识别 · 截图"
            else -> "用户 API 识别 · 表格文本"
        }
        val prefix = if (source == ImportSource.BYO_IMAGE) "byo-image" else "byo-text"
        val drafts = payload.courses.mapIndexed { index, item ->
            DraftCourse(
                draftId = "$prefix-${index + 1}",
                course = Course(
                    id = 0,
                    name = item.name.trim(),
                    teacher = item.teacher.trim(),
                    room = item.room.trim(),
                    note = item.note.trim(),
                    colorArgb = CoursePalette[index % CoursePalette.size],
                    dayOfWeek = item.dayOfWeek,
                    startPeriod = item.startPeriod,
                    endPeriod = item.endPeriod,
                    weeks = item.weeks.trim(),
                    scheduleType = parseScheduleType(item.scheduleType),
                ),
                rawText = item.rawText.orEmpty(),
            )
        }
        val issues = payload.issues.map { item ->
            DraftIssue(message = item.message.ifBlank { "AI 识别提示" }, rawText = item.rawText.orEmpty())
        }
        return Result.success(ImportDraft(source = source, sourceLabel = label, courses = drafts, issues = issues))
    }

    private fun endpointUrl(baseUrl: String) =
        baseUrl.trim().trimEnd('/').let { raw ->
            require(raw.startsWith("https://", ignoreCase = true) || raw.startsWith("http://", ignoreCase = true)) {
                "unsupported scheme"
            }
            val url = if (raw.endsWith("/chat/completions", ignoreCase = true)) raw else "$raw/chat/completions"
            url.toHttpUrlOrNull() ?: error("invalid url")
        }

    private fun extractJsonObject(content: String): String? {
        val unwrapped = content.trim().removePrefix("```json").removePrefix("```JSON").removePrefix("```").removeSuffix("```").trim()
        val start = unwrapped.indexOf('{')
        val end = unwrapped.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return unwrapped.substring(start, end + 1)
    }

    private fun parseScheduleType(raw: String?): ScheduleType = when (raw?.trim()?.uppercase()) {
        "RESCHEDULED", "调课" -> ScheduleType.RESCHEDULED
        "MAKEUP", "补课" -> ScheduleType.MAKEUP
        else -> ScheduleType.REGULAR
    }

    @Serializable
    private data class ByoPayload(
        val courses: List<ByoCourse> = emptyList(),
        val issues: List<ByoIssue> = emptyList(),
    )

    @Serializable
    private data class ByoCourse(
        val name: String = "",
        val teacher: String = "",
        val room: String = "",
        val note: String = "",
        val dayOfWeek: Int = 0,
        val startPeriod: Int = 0,
        val endPeriod: Int = 0,
        val weeks: String = "",
        val scheduleType: String? = null,
        val rawText: String? = null,
    )

    @Serializable
    private data class ByoIssue(
        val message: String = "",
        val rawText: String = "",
    )

    private companion object {
        const val SYSTEM_PROMPT =
            "你是课表信息抽取器。输入是课表表格的可见文本或一张课表截图。只输出一个 JSON 对象，不要 markdown，不要解释。" +
                "提取每门课程：name 课程名、teacher 教师、room 教室、note 备注、dayOfWeek(周一=1..周日=7)、" +
                "startPeriod 开始节次、endPeriod 结束节次、weeks 周次(保持中文周次语义，如 \"1-8,10-16双\")、" +
                "scheduleType(REGULAR/RESCHEDULED/MAKEUP)。同一时间格内多门课拆成多条；" +
                "不确定或无法读取的字段留空并在 issues 说明，不要编造。输出格式：" +
                "{\"courses\":[{\"name\":\"\",\"teacher\":\"\",\"room\":\"\",\"note\":\"\",\"dayOfWeek\":1," +
                "\"startPeriod\":1,\"endPeriod\":2,\"weeks\":\"1-16\",\"scheduleType\":\"REGULAR\"}]," +
                "\"issues\":[{\"message\":\"\",\"rawText\":\"\"}]}"

        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultJson() = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
