package com.enderman112.course.data.importing

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class ImportFile(val name: String, val text: String)

@Singleton
class ImportFileReader @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun readText(uri: Uri): Result<ImportFile> = runCatching {
        val name = displayName(uri) ?: uri.lastPathSegment ?: "导入文件"
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8_192)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                require(total <= MAX_BYTES) { "文件过大，请选择不超过 5 MB 的文本或 HTML 文件" }
                output.write(buffer, 0, read)
            }
            output.toByteArray()
        } ?: error("无法读取所选文件")
        ImportFile(name, bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF"))
    }

    fun writeText(uri: Uri, text: String): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri, "wt")?.use { output ->
            output.write(text.toByteArray(Charsets.UTF_8))
        } ?: error("无法写入所选文件")
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    private companion object {
        const val MAX_BYTES = 5 * 1024 * 1024
    }
}
