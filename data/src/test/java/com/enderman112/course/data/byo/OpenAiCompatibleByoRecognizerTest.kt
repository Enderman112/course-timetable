package com.enderman112.course.data.byo

import com.enderman112.course.core.byo.ByoApiConfig
import com.enderman112.course.core.imports.ImportSource
import com.enderman112.course.core.model.ScheduleType
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpenAiCompatibleByoRecognizerTest {
    private lateinit var server: MockWebServer
    private val recognizer = OpenAiCompatibleByoRecognizer(OkHttpClient.Builder().build())
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `text request uses chat completions model auth and returns a review draft`() = runTest {
        val modelContent = """
            ```json
            {"courses":[
              {"name":"高等数学","teacher":"张老师","room":"32-304","note":"","dayOfWeek":1,"startPeriod":1,"endPeriod":2,"weeks":"1-16","scheduleType":"REGULAR"},
              {"name":"大学英语","teacher":"王老师","room":"32-307","note":"","dayOfWeek":4,"startPeriod":1,"endPeriod":2,"weeks":"1-9,11-17","scheduleType":"RESCHEDULED"}
            ],"issues":[{"message":"有一门课待确认","rawText":""}]}
            ```
        """.trimIndent()
        server.enqueue(chatResponse(modelContent))
        val config = ByoApiConfig(server.url("/v1").toString().trimEnd('/'), "sk-secret-key", "deepseek-flash")
        val raw = "<html><body><table><tr><td>高等数学</td><td>周一 1-2节 1-16周</td></tr></table>" +
            "<a href=\"https://webvpn.school/secret\">link</a></body></html>"

        val result = recognizer.recognizeText(raw, config).getOrThrow()

        assertEquals(ImportSource.BYO_TEXT, result.source)
        assertEquals(2, result.courses.size)
        assertEquals("高等数学", result.courses[0].course.name)
        assertEquals(ScheduleType.RESCHEDULED, result.courses[1].course.scheduleType)
        assertEquals(1, result.issues.size)

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v1/chat/completions", request.url.encodedPath)
        assertEquals("Bearer sk-secret-key", request.headers["Authorization"])
        val body = json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("deepseek-flash", body["model"]!!.jsonPrimitive.content)
        val messages = body["messages"]!!.jsonArray
        val userText = messages[1].jsonObject["content"]!!.jsonPrimitive.content
        assertTrue(userText.contains("高等数学"))
        assertFalse(userText.contains("<table"))
        assertFalse(userText.contains("webvpn.school"))
        assertFalse(userText.contains("Cookie"))
        assertFalse(request.body!!.utf8().contains("Cookie"))
    }

    @Test
    fun `http error becomes failure without leaking body or key`() = runTest {
        server.enqueue(MockResponse(code = 401, body = "{\"error\":\"invalid key sk-secret-key\"}"))
        val config = ByoApiConfig(server.url("/v1").toString().trimEnd('/'), "sk-secret-key", "deepseek-flash")

        val error = recognizer.recognizeText("高等数学 周一 1-2节 1-16周", config).exceptionOrNull()

        assertTrue(error != null)
        assertTrue(error.message!!.contains("HTTP 401"))
        assertFalse(error.message!!.contains("sk-secret-key"))
        assertFalse(error.message!!.contains("invalid key"))
    }

    @Test
    fun `malformed or non-json model output fails cleanly`() = runTest {
        server.enqueue(chatResponse("抱歉，我无法读取这张图片"))
        val config = ByoApiConfig(server.url("/v1").toString().trimEnd('/'), "sk-test", "deepseek-flash")

        val error = recognizer.recognizeText("高等数学", config).exceptionOrNull()
        assertTrue(error != null)
        assertTrue(error.message!!.contains("JSON"))
    }

    @Test
    fun `image request sends selected screenshot as data url only`() = runTest {
        server.enqueue(chatResponse("""{"courses":[{"name":"线性代数","dayOfWeek":2,"startPeriod":3,"endPeriod":4,"weeks":"1-16"}],"issues":[]}"""))
        val config = ByoApiConfig(server.url("").toString().trimEnd('/'), "sk-test", "vision-model")

        val result = recognizer.recognizeImage(byteArrayOf(1, 2, 3, 4), "image/jpeg", config).getOrThrow()

        assertEquals(ImportSource.BYO_IMAGE, result.source)
        assertEquals("线性代数", result.courses.single().course.name)
        val request = server.takeRequest()
        assertEquals("/chat/completions", request.url.encodedPath)
        val body = json.parseToJsonElement(request.body!!.utf8()).jsonObject
        val content = body["messages"]!!.jsonArray[1].jsonObject["content"]!!.jsonArray
        val imageUrl = content[1].jsonObject["image_url"]!!.jsonObject["url"]!!.jsonPrimitive.content
        assertTrue(imageUrl.startsWith("data:image/jpeg;base64,"))
    }

    @Test
    fun `missing api key fails before network`() = runTest {
        val config = ByoApiConfig("https://api.deepseek.com", "", "deepseek-flash")
        val result = recognizer.recognizeText("高等数学", config)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("API Key"))
        assertEquals(0, server.requestCount)
    }

    private fun chatResponse(content: String): MockResponse {
        val body = buildString {
            append("{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":")
            append(kotlinx.serialization.json.JsonPrimitive(content).toString())
            append("}}]}")
        }
        return MockResponse.Builder().code(200).addHeader("Content-Type", "application/json").body(body).build()
    }
}
