package com.vozreader.data.repository

import com.vozreader.data.model.ImgurAlbumApiResponse
import com.vozreader.data.model.ImgurAlbumResult
import com.vozreader.data.model.ImgurMediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

interface ImgurAlbumRepository {
    suspend fun fetchAlbum(albumId: String): ImgurAlbumResult?

    fun getCachedAlbum(albumId: String): ImgurAlbumResult? = null
}

/**
 * Fetches Imgur album media via `https://api.imgur.com/post/v1/albums/{albumId}?include=media`
 * using the app's shared [OkHttpClient] (inheriting DoH).
 *
 * Safely returns `null` (falling back to a clickable link card) if Imgur rate-limits (429),
 * blocks access (401/403), or returns malformed data.
 */
class DefaultImgurAlbumRepository(
    private val okHttpClient: OkHttpClient,
    private val apiBaseUrl: String = DEFAULT_IMGUR_API_BASE,
    private val clientId: String? = null,
) : ImgurAlbumRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private sealed interface CacheEntry {
        data class Loaded(val result: ImgurAlbumResult) : CacheEntry
        data class Failed(val failedAtMillis: Long) : CacheEntry
    }

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    override fun getCachedAlbum(albumId: String): ImgurAlbumResult? {
        val cleanId = albumId.trim()
        if (cleanId.isEmpty()) return null
        return (cache[cleanId] as? CacheEntry.Loaded)?.result
    }

    override suspend fun fetchAlbum(albumId: String): ImgurAlbumResult? {
        val cleanId = albumId.trim()
        if (cleanId.isEmpty()) return null

        val cached = cache[cleanId]
        when (cached) {
            is CacheEntry.Loaded -> return cached.result
            is CacheEntry.Failed -> {
                if (System.currentTimeMillis() - cached.failedAtMillis < FAILURE_COOLDOWN_MS) {
                    return null
                }
            }
            null -> Unit
        }

        return withContext(Dispatchers.IO) {
            try {
                val url = "${apiBaseUrl.trimEnd('/')}/post/v1/albums/$cleanId?include=media"
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                if (!clientId.isNullOrBlank()) {
                    reqBuilder.header("Authorization", "Client-ID $clientId")
                }

                okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        cache[cleanId] = CacheEntry.Failed(System.currentTimeMillis())
                        return@withContext null
                    }
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) {
                        cache[cleanId] = CacheEntry.Failed(System.currentTimeMillis())
                        return@withContext null
                    }

                    val dto = json.decodeFromString<ImgurAlbumApiResponse>(body)
                    val items = dto.media.mapIndexedNotNull { idx, media ->
                        val imageUrl = media.url?.takeIf { it.isNotBlank() }
                            ?: media.link?.takeIf { it.isNotBlank() }
                            ?: return@mapIndexedNotNull null
                        val isImage = media.type.equals("image", ignoreCase = true) ||
                            media.mimeType.orEmpty().startsWith("image/", ignoreCase = true) ||
                            imageUrl.endsWith(".jpg", true) ||
                            imageUrl.endsWith(".jpeg", true) ||
                            imageUrl.endsWith(".png", true) ||
                            imageUrl.endsWith(".gif", true) ||
                            imageUrl.endsWith(".webp", true)
                        if (!isImage) return@mapIndexedNotNull null

                        ImgurMediaItem(
                            id = media.id ?: "${cleanId}_$idx",
                            imageUrl = imageUrl,
                            title = media.metadata?.title ?: media.name,
                            isAnimated = media.metadata?.isAnimated == true ||
                                media.mimeType.equals("image/gif", ignoreCase = true),
                        )
                    }

                    if (items.isEmpty()) {
                        cache[cleanId] = CacheEntry.Failed(System.currentTimeMillis())
                        return@withContext null
                    }

                    val result = ImgurAlbumResult(
                        albumId = dto.id ?: cleanId,
                        title = dto.title?.takeIf { it.isNotBlank() },
                        items = items,
                    )
                    cache[cleanId] = CacheEntry.Loaded(result)
                    result
                }
            } catch (_: Exception) {
                cache[cleanId] = CacheEntry.Failed(System.currentTimeMillis())
                null
            }
        }
    }

    companion object {
        const val DEFAULT_IMGUR_API_BASE = "https://api.imgur.com"
        private const val FAILURE_COOLDOWN_MS = 2 * 60 * 1000L
    }
}
