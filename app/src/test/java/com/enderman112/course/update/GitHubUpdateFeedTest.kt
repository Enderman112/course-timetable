package com.enderman112.course.update

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GitHubUpdateFeedTest {
    private lateinit var server: MockWebServer
    private val client = OkHttpClient.Builder().build()
    private val sampleSha = "a".repeat(64)
    private val sampleApk = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 1, 2, 3, 4, 5)

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun feed() = GitHubUpdateFeed(
        client = client,
        apiBaseUrl = server.url("/").toString().trimEnd('/'),
        userAgent = "CourseTimetable-Android/1.0.1",
    )

    @Test
    fun `version parser compares semantic versions numerically`() {
        assertEquals(UpdateVersion(1, 0, 1), parseUpdateVersion("v1.0.1"))
        assertEquals(UpdateVersion(2, 10, 0), parseUpdateVersion("2.10.0"))
        assertTrue(parseUpdateVersion("1.0.10")!!.isNewerThan(parseUpdateVersion("1.0.9")!!))
        assertTrue(parseUpdateVersion("1.0.1")!!.isNewerThan(parseUpdateVersion("1.0.0")!!))
        assertFalse(parseUpdateVersion("1.0.0")!!.isNewerThan(parseUpdateVersion("1.0.0")!!))
        assertFalse(parseUpdateVersion("0.9.9")!!.isNewerThan(parseUpdateVersion("1.0.0")!!))
        assertNull(parseUpdateVersion("latest"))
        assertNull(parseUpdateVersion("1.0"))
    }

    @Test
    fun `newer stable release is returned with asset digest and request headers`() = runTest {
        server.enqueue(releaseResponse(tag = "v1.0.2", name = "课表 1.0.2", body = "更新说明", digest = "sha256:$sampleSha"))

        val update = feed().latestUpdate("1.0.1")

        assertNotNull(update)
        assertEquals("1.0.2", update.versionName)
        assertEquals("v1.0.2", update.tagName)
        assertEquals("课表 1.0.2", update.title)
        assertEquals("更新说明", update.notes)
        assertEquals(sampleSha, update.sha256)
        assertTrue(update.apkUrl.endsWith("/download/course-timetable-1.0.2.apk"))
        val request = server.takeRequest()
        assertEquals("/repos/Enderman112/course-timetable-releases/releases/latest", request.url.encodedPath)
        assertEquals("CourseTimetable-Android/1.0.1", request.headers["User-Agent"])
        assertEquals("application/vnd.github+json", request.headers["Accept"])
    }

    @Test
    fun `same or older release returns null`() = runTest {
        server.enqueue(releaseResponse(tag = "v1.0.1", digest = "sha256:$sampleSha"))
        assertNull(feed().latestUpdate("1.0.1"))

        server.enqueue(releaseResponse(tag = "v1.0.0", digest = "sha256:$sampleSha"))
        assertNull(feed().latestUpdate("1.0.1"))
    }

    @Test
    fun `pre-release and draft are ignored`() = runTest {
        server.enqueue(releaseResponse(tag = "v9.0.0", digest = "sha256:$sampleSha", prerelease = true))
        assertNull(feed().latestUpdate("1.0.1"))

        server.enqueue(releaseResponse(tag = "v9.0.0", digest = "sha256:$sampleSha", draft = true))
        assertNull(feed().latestUpdate("1.0.1"))
    }

    @Test
    fun `checksum falls back to sha256 release asset`() = runTest {
        server.enqueue(releaseResponse(tag = "v1.0.2", digest = null, withChecksumAsset = true))
        server.enqueue(MockResponse.Builder().code(200).body("$sampleSha  course-timetable-1.0.2.apk\n").build())

        val update = feed().latestUpdate("1.0.1")

        assertEquals(sampleSha, update?.sha256)
        assertEquals(2, server.requestCount)
        assertEquals("/repos/Enderman112/course-timetable-releases/releases/latest", server.takeRequest().url.encodedPath)
        assertEquals("/download/course-timetable-1.0.2.apk.sha256", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `missing apk or checksum is rejected`() = runTest {
        server.enqueue(releaseResponse(tag = "v1.0.2", digest = null, includeApk = false))
        assertFailsWith<UpdateException> { feed().latestUpdate("1.0.1") }

        server.enqueue(releaseResponse(tag = "v1.0.2", digest = null, withChecksumAsset = false))
        assertFailsWith<UpdateException> { feed().latestUpdate("1.0.1") }
    }

    @Test
    fun `api error is surfaced without response body`() = runTest {
        server.enqueue(MockResponse.Builder().code(403).body("rate limited: secret-body").build())
        val error = assertFailsWith<UpdateException> { feed().latestUpdate("1.0.1") }
        assertTrue(error.message!!.contains("HTTP 403"))
        assertFalse(error.message!!.contains("secret-body"))
    }

    @Test
    fun `download verifies sha256 and removes mismatched file`() = runTest {
        val directory = Files.createTempDirectory("course-update-test").toFile()
        try {
            val update = sampleUpdate("http://127.0.0.1:${server.port}/download/course-timetable-1.0.2.apk")
            val target = File(directory, "update.apk")
            server.enqueue(MockResponse.Builder().code(200).body(String(sampleApk)).build())
            val progress = mutableListOf<Int?>()

            feed().downloadAndVerifyApk(update.copy(sha256 = sha256Of(sampleApk)), target) { progress += it }

            assertTrue(target.isFile)
            assertTrue(sampleApk.contentEquals(target.readBytes()))
            assertTrue(progress.contains(100))
            assertFalse(File(directory, "update.apk.part").exists())

            val badTarget = File(directory, "bad.apk")
            server.enqueue(MockResponse.Builder().code(200).body(String(sampleApk)).build())
            assertFailsWith<UpdateException> {
                feed().downloadAndVerifyApk(update.copy(sha256 = "b".repeat(64)), badTarget) { }
            }
            assertFalse(badTarget.exists())
            assertFalse(File(directory, "bad.apk.part").exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun `download rejects truncated response`() = runTest {
        val directory = Files.createTempDirectory("course-update-test").toFile()
        try {
            val update = sampleUpdate("http://127.0.0.1:${server.port}/download/course-timetable-1.0.2.apk")
                .copy(apkSizeBytes = sampleApk.size.toLong(), sha256 = sha256Of(sampleApk))
            val target = File(directory, "update.apk")
            server.enqueue(
                MockResponse.Builder()
                    .code(200)
                    .addHeader("Content-Length", sampleApk.size.toString())
                    .body(String(sampleApk.copyOf(sampleApk.size - 2)))
                    .build(),
            )
            assertFailsWith<UpdateException> {
                feed().downloadAndVerifyApk(update, target) { }
            }
            assertFalse(target.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun sampleUpdate(url: String) = AvailableUpdate(
        versionName = "1.0.2",
        tagName = "v1.0.2",
        title = "v1.0.2",
        notes = "",
        releaseUrl = "https://github.com/Enderman112/course-timetable-releases/releases/tag/v1.0.2",
        apkUrl = url,
        apkSizeBytes = sampleApk.size.toLong(),
        sha256 = sampleSha,
    )

    private fun sha256Of(bytes: ByteArray): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun releaseResponse(
        tag: String,
        name: String = "",
        body: String = "",
        digest: String? = null,
        prerelease: Boolean = false,
        draft: Boolean = false,
        includeApk: Boolean = true,
        withChecksumAsset: Boolean = false,
    ): MockResponse {
        val version = tag.removePrefix("v")
        val base = server.url("/download").toString().trimEnd('/')
        val apk = """{"name":"course-timetable-$version.apk","browser_download_url":"$base/course-timetable-$version.apk","size":${sampleApk.size},"digest":${digest?.let { "\"$it\"" } ?: "null"}}"""
        val checksum = if (withChecksumAsset) {
            """{"name":"course-timetable-$version.apk.sha256","browser_download_url":"$base/course-timetable-$version.apk.sha256","size":64,"digest":null}"""
        } else null
        val assets = listOfNotNull(apk.takeIf { includeApk }, checksum).joinToString(",")
        val json = """{"tag_name":"$tag","name":"$name","body":"$body","html_url":"https://github.com/Enderman112/course-timetable-releases/releases/tag/$tag","draft":$draft,"prerelease":$prerelease,"assets":[$assets]}"""
        return MockResponse.Builder().code(200).addHeader("Content-Type", "application/json").body(json).build()
    }
}
