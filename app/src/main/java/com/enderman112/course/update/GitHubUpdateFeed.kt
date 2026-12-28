package com.enderman112.course.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Reads the newest public GitHub Release and downloads its APK.
 * Pure JVM code (no Android Context) so the release metadata, version comparison,
 * download and SHA-256 checks can be tested with MockWebServer.
 */
class GitHubUpdateFeed(
    private val client: OkHttpClient = defaultHttpClient(),
    apiBaseUrl: String = "https://api.github.com",
    private val owner: String = "Enderman112",
    private val repo: String = "course-timetable-releases",
    private val userAgent: String = "CourseTimetable-Android",
) {
    private val apiBase = apiBaseUrl.trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun latestUpdate(currentVersion: String): AvailableUpdate? = withContext(Dispatchers.IO) {
        val current = parseUpdateVersion(currentVersion)
            ?: throw UpdateException("当前版本号格式无效")
        val url = "$apiBase/repos/$owner/$repo/releases/latest"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw UpdateException(
                    if (response.code == 404) "尚未发布可用版本" else "更新检查失败（HTTP ${response.code}）",
                )
            }
            val release = try {
                json.decodeFromString<GitHubReleaseDto>(response.body.string())
            } catch (_: SerializationException) {
                throw UpdateException("更新服务器返回的数据无法解析")
            }
            if (release.draft || release.prerelease) return@use null
            val remoteVersion = parseUpdateVersion(release.tagName) ?: return@use null
            if (!remoteVersion.isNewerThan(current)) return@use null

            val versionName = remoteVersion.toString()
            val apk = release.assets.firstOrNull {
                it.name.equals("course-timetable-$versionName.apk", ignoreCase = true)
            } ?: release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                ?: throw UpdateException("最新发布中没有可用的 APK 安装包")
            if (apk.browserDownloadUrl.isBlank()) throw UpdateException("安装包下载地址为空")
            val checksumAsset = release.assets.firstOrNull {
                it.name.equals("${apk.name}.sha256", ignoreCase = true) ||
                    it.name.equals("course-timetable-$versionName.apk.sha256", ignoreCase = true)
            }
            val sha256 = apk.digest?.let(::extractSha256)
                ?: checksumAsset?.let { fetchSha256(it.browserDownloadUrl) }
                ?: throw UpdateException("发布缺少 SHA-256 校验值，已取消更新")
            AvailableUpdate(
                versionName = versionName,
                tagName = release.tagName,
                title = release.name.ifBlank { "v$versionName" },
                notes = release.body.trim(),
                releaseUrl = release.htmlUrl,
                apkUrl = apk.browserDownloadUrl,
                apkSizeBytes = apk.size,
                sha256 = sha256,
            )
        }
    }

    suspend fun downloadAndVerifyApk(
        update: AvailableUpdate,
        target: File,
        onProgress: (Int?) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val parent = target.parentFile ?: throw UpdateException("更新缓存目录无效")
        parent.mkdirs()
        val part = File(parent, "${target.name}.part")
        part.delete()
        var succeeded = false
        try {
            val request = Request.Builder()
                .url(update.apkUrl)
                .header("User-Agent", userAgent)
                .build()
            val call = client.newCall(request)
            val cancelHandle = currentCoroutineContext().job.invokeOnCompletion { cause ->
                if (cause != null) call.cancel()
            }
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw UpdateException("安装包下载失败（HTTP ${response.code}）")
                    }
                    val body = response.body
                    val contentLength = body.contentLength().takeIf { it > 0 } ?: update.apkSizeBytes
                    var downloaded = 0L
                    var lastPercent = -1
                    body.byteStream().use { input ->
                        part.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (contentLength > 0) {
                                    val percent = ((downloaded * 100) / contentLength).toInt().coerceIn(0, 100)
                                    if (percent != lastPercent) {
                                        lastPercent = percent
                                        onProgress(percent)
                                    }
                                }
                            }
                        }
                    }
                    if (contentLength > 0 && downloaded != contentLength) {
                        throw UpdateException("安装包下载不完整，请重试")
                    }
                }
            } finally {
                cancelHandle.dispose()
            }
            val actual = sha256(part)
            if (!actual.equals(update.sha256, ignoreCase = true)) {
                throw UpdateException("安装包校验失败，文件可能不完整，请重试")
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            onProgress(100)
            succeeded = true
        } catch (error: UpdateException) {
            throw error
        } catch (error: IOException) {
            if (!currentCoroutineContext().isActive) throw CancellationException("更新已取消", error)
            throw UpdateException("下载失败，请检查网络后重试")
        } finally {
            if (!succeeded) part.delete()
        }
    }

    private fun fetchSha256(url: String): String {
        if (url.isBlank()) throw UpdateException("发布校验值地址为空")
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw UpdateException("读取安装包校验值失败（HTTP ${response.code}）")
            return extractSha256(response.body.string())
                ?: throw UpdateException("发布校验值格式无效")
        }
    }

    private fun extractSha256(input: String): String? {
        val normalized = input.trim().removePrefix("sha256:").removePrefix("SHA256:")
        return Regex("""[a-fA-F0-9]{64}""").find(normalized)?.value?.lowercase()
    }

    companion object {
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.MINUTES)
            .build()

        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
