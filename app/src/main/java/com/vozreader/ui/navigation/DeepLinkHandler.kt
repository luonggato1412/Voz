package com.vozreader.ui.navigation

import com.vozreader.data.parser.XenForoUrlResolver

sealed interface DeepLinkTarget {
    data class Thread(
        val threadId: Long,
        val page: Int = 1,
        val unread: Boolean = false,
        val postId: Long? = null,
    ) : DeepLinkTarget

    data class Forum(
        val forumId: Long,
        val page: Int = 1,
    ) : DeepLinkTarget

    data class PostRedirect(
        val postId: Long,
    ) : DeepLinkTarget
}

/**
 * Pure URL parser converting `https://voz.vn/t/...`, `/f/...`, and `/p/...` links
 * into structured [DeepLinkTarget] navigation intents.
 */
object DeepLinkHandler {

    fun parse(rawUrl: String?): DeepLinkTarget? {
        val url = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val isVozHost = url.startsWith("https://voz.vn/", ignoreCase = true) ||
            url.startsWith("http://voz.vn/", ignoreCase = true) ||
            url.startsWith("https://www.voz.vn/", ignoreCase = true) ||
            url.startsWith("http://www.voz.vn/", ignoreCase = true)
        if (!isVozHost) return null

        XenForoUrlResolver.extractThreadId(url)?.let { threadId ->
            val page = XenForoUrlResolver.extractPageNumber(url) ?: 1
            val unread = url.contains("/unread", ignoreCase = true)
            val postId = XenForoUrlResolver.extractPostId(url)
            return DeepLinkTarget.Thread(
                threadId = threadId,
                page = page,
                unread = unread,
                postId = postId,
            )
        }

        XenForoUrlResolver.extractForumId(url)?.let { forumId ->
            val page = XenForoUrlResolver.extractPageNumber(url) ?: 1
            return DeepLinkTarget.Forum(forumId = forumId, page = page)
        }

        if (url.contains("/p/", ignoreCase = true)) {
            XenForoUrlResolver.extractPostId(url)?.let { postId ->
                return DeepLinkTarget.PostRedirect(postId = postId)
            }
        }

        return null
    }
}
