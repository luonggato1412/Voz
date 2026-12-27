package com.vozreader.ui.screen.gallery

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Downloads images through the app's shared [OkHttpClient] (preserving DoH, User-Agent, and
 * voz.vn session/Cloudflare cookies) and stores them into `Pictures/VozReader` via Scoped Storage
 * (`MediaStore`, Android 10+ / API 29+).
 */
@Singleton
class ImageSaver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
) {

    suspend fun saveToGallery(imageUrl: String, suggestedName: String? = null): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder().url(imageUrl).get().build()
                val (bytes, mimeType) = okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Không thể tải ảnh (HTTP ${response.code})")
                    }
                    val bodyBytes = response.body?.bytes()
                        ?: throw IOException("Dữ liệu ảnh trống")
                    val detectedMime = response.header("Content-Type")
                        ?.substringBefore(';')
                        ?.trim()
                        ?.takeIf { it.startsWith("image/", ignoreCase = true) }
                        ?: guessMimeType(imageUrl)
                    bodyBytes to detectedMime
                }

                val extension = mimeToExtension(mimeType)
                val baseName = sanitizeBaseName(suggestedName)
                    ?: "voz_${System.currentTimeMillis()}"
                val fileName = if (baseName.endsWith(".$extension", ignoreCase = true)) {
                    baseName
                } else {
                    "$baseName.$extension"
                }

                val resolver = context.contentResolver
                val contentValues = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/VozReader",
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }

                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                    ?: throw IOException("Không thể tạo tệp trong thư viện ảnh")

                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                    } ?: throw IOException("Không thể ghi dữ liệu ảnh")

                    val completeValues = ContentValues().apply {
                        put(MediaStore.Images.Media.IS_PENDING, 0)
                    }
                    resolver.update(uri, completeValues, null, null)
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    throw e
                }

                fileName
            }
        }

    private fun guessMimeType(url: String): String {
        val lower = url.substringBefore('?').lowercase()
        return when {
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".webp") -> "image/webp"
            lower.endsWith(".gif") -> "image/gif"
            else -> "image/jpeg"
        }
    }

    private fun mimeToExtension(mime: String): String = when (mime.lowercase()) {
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/gif" -> "gif"
        else -> "jpg"
    }

    private fun sanitizeBaseName(name: String?): String? {
        val cleaned = name?.trim()
            ?.replace(Regex("""[^A-Za-z0-9._-]"""), "_")
            ?.trim('_')
            ?.take(48)
        return cleaned?.takeIf { it.isNotEmpty() }
    }
}
