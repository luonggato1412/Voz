package com.vozreader.data.parser

import com.vozreader.data.network.VozEndpoints

/**
 * Pure URL normalization and identifier extraction utilities for XenForo 2 (`voz.vn`),
 * Imgur albums/galleries, and YouTube links/embeds.
 */
internal object XenForoUrlResolver {

    private val FORUM_ID_REGEX = Regex("""/f/(?:[^/?#]+\.)?(\d+)(?:/|$|\?|#)""")
    private val CATEGORY_ID_REGEX = Regex("""(?:/categories/(?:[^/?#]+\.)?|block--category)(\d+)""")
    private val THREAD_ID_REGEX = Regex("""/t/(?:[^/?#]+\.)?(\d+)(?:/|$|\?|#)""")
    private val POST_ID_REGEX = Regex("""(?:#post-|post-|post:\s*|/p/|goto/post\?id=)(\d+)""")
    private val USER_ID_REGEX = Regex("""/u/(?:[^/?#]+\.)?(\d+)(?:/|$|\?|#)""")
    private val PAGE_NUMBER_REGEX = Regex("""/page-(\d+)""")

    private val IMGUR_ALBUM_REGEX = Regex(
        """https?://(?:www\.|m\.)?imgur\.com/(?:a|gallery)/(?:[A-Za-z0-9_-]*-)?([A-Za-z0-9]{5,12})(?:/|\?|#|$)""",
        RegexOption.IGNORE_CASE,
    )
    private val IMGUR_SINGLE_REGEX = Regex(
        """https?://(?:www\.|m\.)?imgur\.com/([A-Za-z0-9]{5,12})(?:\?|#|$)""",
        RegexOption.IGNORE_CASE,
    )

    private val YOUTUBE_PATTERNS = listOf(
        Regex("""https?://(?:www\.|m\.)?youtube\.com/watch\?[^#]*\bv=([A-Za-z0-9_-]{11})""", RegexOption.IGNORE_CASE),
        Regex("""https?://(?:www\.|m\.)?youtube(?:-nocookie)?\.com/(?:embed|shorts|live)/([A-Za-z0-9_-]{11})""", RegexOption.IGNORE_CASE),
        Regex("""https?://youtu\.be/([A-Za-z0-9_-]{11})""", RegexOption.IGNORE_CASE),
    )

    fun resolveUrl(rawUrl: String?, baseUrl: String = VozEndpoints.BASE_URL): String? {
        val trimmed = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (trimmed.startsWith("javascript:", ignoreCase = true) || trimmed.startsWith("data:", ignoreCase = true)) {
            return null
        }
        return when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "${baseUrl.trimEnd('/')}$trimmed"
            else -> "${baseUrl.trimEnd('/')}/$trimmed"
        }
    }

    fun extractForumId(urlOrClass: String?): Long? =
        urlOrClass?.let { FORUM_ID_REGEX.find(it)?.groupValues?.getOrNull(1)?.toLongOrNull() }

    fun extractCategoryId(urlOrClass: String?): Long? =
        urlOrClass?.let { CATEGORY_ID_REGEX.find(it)?.groupValues?.getOrNull(1)?.toLongOrNull() }

    fun extractThreadId(url: String?): Long? =
        url?.let { THREAD_ID_REGEX.find(it)?.groupValues?.getOrNull(1)?.toLongOrNull() }

    fun extractPostId(raw: String?): Long? =
        raw?.let { POST_ID_REGEX.find(it)?.groupValues?.getOrNull(1)?.toLongOrNull() }

    fun extractUserId(url: String?): Long? =
        url?.let { USER_ID_REGEX.find(it)?.groupValues?.getOrNull(1)?.toLongOrNull() }

    fun extractPageNumber(url: String?): Int? =
        url?.let { PAGE_NUMBER_REGEX.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }

    /**
     * Returns `(albumId, isAlbum)` when [url] points to an Imgur album/gallery or single Imgur post page
     * (excluding direct image URLs like `i.imgur.com/abc.jpg`, which should be rendered as [BbCodeBlock.ImageBlock]).
     */
    fun extractImgurEmbed(url: String?): Pair<String, Boolean>? {
        val target = url?.trim() ?: return null
        IMGUR_ALBUM_REGEX.find(target)?.groupValues?.getOrNull(1)?.let { albumId ->
            return albumId to true
        }
        IMGUR_SINGLE_REGEX.find(target)?.groupValues?.getOrNull(1)?.let { postId ->
            // Avoid matching Imgur UI routes like /signin, /upload, /about
            if (postId.lowercase() !in IMGUR_RESERVED_PATHS) {
                return postId to false
            }
        }
        return null
    }

    fun extractYouTubeVideoId(url: String?): String? {
        val target = url?.trim() ?: return null
        for (pattern in YOUTUBE_PATTERNS) {
            val id = pattern.find(target)?.groupValues?.getOrNull(1)
            if (!id.isNullOrBlank()) return id
        }
        return null
    }

    private val IMGUR_RESERVED_PATHS = setOf(
        "signin",
        "register",
        "upload",
        "about",
        "search",
        "gallery",
        "account",
        "tos",
        "privacy",
    )
}
