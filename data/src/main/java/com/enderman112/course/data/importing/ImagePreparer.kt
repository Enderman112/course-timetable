package com.enderman112.course.data.importing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

/** Reads only the user-selected screenshot and downsizes it before BYO upload. */
@Singleton
class ImagePreparer @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun prepare(uri: Uri): Result<ByteArray> = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: error("无法读取所选截图")
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "所选文件不是有效图片" }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_DIMENSION * 2) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("无法解码所选截图")
        val scaled = if (max(decoded.width, decoded.height) > MAX_DIMENSION) {
            val ratio = MAX_DIMENSION.toFloat() / max(decoded.width, decoded.height)
            Bitmap.createScaledBitmap(decoded, (decoded.width * ratio).toInt(), (decoded.height * ratio).toInt(), true)
                .also { if (it !== decoded) decoded.recycle() }
        } else {
            decoded
        }
        try {
            val output = ByteArrayOutputStream()
            check(scaled.compress(Bitmap.CompressFormat.JPEG, 82, output)) { "截图压缩失败" }
            val bytes = output.toByteArray()
            require(bytes.size <= MAX_BYTES) { "截图压缩后仍过大，请换一张更小的截图" }
            bytes
        } finally {
            scaled.recycle()
        }
    }

    private companion object {
        const val MAX_DIMENSION = 1600
        const val MAX_BYTES = 4 * 1024 * 1024
    }
}
