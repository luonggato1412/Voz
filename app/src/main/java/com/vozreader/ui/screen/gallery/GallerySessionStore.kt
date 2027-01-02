package com.vozreader.ui.screen.gallery

import com.vozreader.data.model.ImgurAlbumResult
import com.vozreader.domain.model.BbCodeBlock
import com.vozreader.domain.model.ConversationMessage
import com.vozreader.domain.model.Post
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class GalleryImageItem(
    val url: String,
    val title: String? = null,
    val subtitle: String? = null,
)

data class GallerySession(
    val id: String,
    val items: List<GalleryImageItem>,
    val initialIndex: Int,
)

/**
 * In-memory session store for passing ordered multi-image lists into [GalleryScreen]
 * without hitting Compose Navigation URI length limits.
 */
@Singleton
class GallerySessionStore @Inject constructor() {

    private val lock = Any()
    private val sessions = LinkedHashMap<String, GallerySession>(MAX_SESSIONS + 1, 0.75f, false)

    fun createSession(
        items: List<GalleryImageItem>,
        selectedUrl: String,
        selectedTitle: String? = null,
    ): GallerySession {
        val normalizedSelected = selectedUrl.trim()
        val deduped = LinkedHashMap<String, GalleryImageItem>()
        items.forEach { item ->
            val cleanUrl = item.url.trim()
            if (cleanUrl.isNotEmpty() && !deduped.containsKey(cleanUrl)) {
                deduped[cleanUrl] = item.copy(url = cleanUrl)
            }
        }

        if (normalizedSelected.isNotEmpty() && !deduped.containsKey(normalizedSelected)) {
            deduped[normalizedSelected] = GalleryImageItem(
                url = normalizedSelected,
                title = selectedTitle?.takeIf { it.isNotBlank() },
            )
        }

        val finalItems = deduped.values.toList()
        val initialIndex = finalItems
            .indexOfFirst { it.url == normalizedSelected }
            .coerceAtLeast(0)

        val session = GallerySession(
            id = UUID.randomUUID().toString(),
            items = finalItems,
            initialIndex = initialIndex,
        )

        synchronized(lock) {
            sessions[session.id] = session
            while (sessions.size > MAX_SESSIONS) {
                val oldestKey = sessions.entries.firstOrNull()?.key ?: break
                sessions.remove(oldestKey)
            }
        }
        return session
    }

    fun getSession(sessionId: String): GallerySession? = synchronized(lock) {
        sessions[sessionId]
    }

    companion object {
        private const val MAX_SESSIONS = 6
    }
}

/**
 * Extracts viewable images in reading order from posts or conversation messages,
 * including nested quotes, spoilers, lists, and cached expanded Imgur albums.
 */
object ThreadImageExtractor {

    fun extractFromPosts(
        posts: List<Post>,
        cachedImgurAlbum: (albumId: String) -> ImgurAlbumResult? = { null },
    ): List<GalleryImageItem> {
        val result = ArrayList<GalleryImageItem>()
        val seenUrls = HashSet<String>()

        posts.forEach { post ->
            val postSubtitle = buildString {
                append(post.author.username)
                post.numberInThread?.let { num ->
                    append(" • #")
                    append(num)
                }
            }
            collectFromBlocks(
                blocks = post.contentBlocks,
                subtitle = postSubtitle,
                cachedImgurAlbum = cachedImgurAlbum,
                seenUrls = seenUrls,
                output = result,
            )
            collectFromBlocks(
                blocks = post.attachments,
                subtitle = postSubtitle,
                cachedImgurAlbum = cachedImgurAlbum,
                seenUrls = seenUrls,
                output = result,
            )
        }
        return result
    }

    fun extractFromMessages(
        messages: List<ConversationMessage>,
        cachedImgurAlbum: (albumId: String) -> ImgurAlbumResult? = { null },
    ): List<GalleryImageItem> {
        val result = ArrayList<GalleryImageItem>()
        val seenUrls = HashSet<String>()

        messages.forEach { msg ->
            collectFromBlocks(
                blocks = msg.contentBlocks,
                subtitle = msg.author.username,
                cachedImgurAlbum = cachedImgurAlbum,
                seenUrls = seenUrls,
                output = result,
            )
        }
        return result
    }

    fun extractFromBlocks(
        blocks: List<BbCodeBlock>,
        subtitle: String? = null,
        cachedImgurAlbum: (albumId: String) -> ImgurAlbumResult? = { null },
    ): List<GalleryImageItem> {
        val result = ArrayList<GalleryImageItem>()
        collectFromBlocks(
            blocks = blocks,
            subtitle = subtitle,
            cachedImgurAlbum = cachedImgurAlbum,
            seenUrls = HashSet(),
            output = result,
        )
        return result
    }

    private fun collectFromBlocks(
        blocks: List<BbCodeBlock>,
        subtitle: String?,
        cachedImgurAlbum: (albumId: String) -> ImgurAlbumResult?,
        seenUrls: MutableSet<String>,
        output: MutableList<GalleryImageItem>,
    ) {
        blocks.forEach { block ->
            when (block) {
                is BbCodeBlock.ImageBlock -> {
                    val cleanUrl = block.url.trim()
                    if (cleanUrl.isNotEmpty() && seenUrls.add(cleanUrl)) {
                        output.add(
                            GalleryImageItem(
                                url = cleanUrl,
                                title = block.alt?.takeIf { it.isNotBlank() },
                                subtitle = subtitle,
                            ),
                        )
                    }
                }

                is BbCodeBlock.ImgurEmbedBlock -> {
                    val albumId = block.albumId?.takeIf { it.isNotBlank() }
                    if (block.isAlbum && albumId != null) {
                        val album = cachedImgurAlbum(albumId)
                        album?.items?.forEach { media ->
                            val cleanUrl = media.imageUrl.trim()
                            if (cleanUrl.isNotEmpty() && seenUrls.add(cleanUrl)) {
                                val albumLabel = album.title?.takeIf { it.isNotBlank() }
                                val combinedSubtitle = listOfNotNull(subtitle, albumLabel)
                                    .joinToString(" • ")
                                    .ifBlank { null }
                                output.add(
                                    GalleryImageItem(
                                        url = cleanUrl,
                                        title = media.title?.takeIf { it.isNotBlank() } ?: albumLabel,
                                        subtitle = combinedSubtitle,
                                    ),
                                )
                            }
                        }
                    }
                }

                is BbCodeBlock.QuoteBlock -> {
                    collectFromBlocks(
                        blocks = block.blocks,
                        subtitle = subtitle,
                        cachedImgurAlbum = cachedImgurAlbum,
                        seenUrls = seenUrls,
                        output = output,
                    )
                }

                is BbCodeBlock.SpoilerBlock -> {
                    collectFromBlocks(
                        blocks = block.blocks,
                        subtitle = subtitle,
                        cachedImgurAlbum = cachedImgurAlbum,
                        seenUrls = seenUrls,
                        output = output,
                    )
                }

                is BbCodeBlock.ListBlock -> {
                    block.items.forEach { itemBlocks ->
                        collectFromBlocks(
                            blocks = itemBlocks,
                            subtitle = subtitle,
                            cachedImgurAlbum = cachedImgurAlbum,
                            seenUrls = seenUrls,
                            output = output,
                        )
                    }
                }

                else -> Unit
            }
        }
    }
}
