package com.vozreader.data.parser

import com.vozreader.domain.model.ThreadItem
import com.vozreader.domain.model.ThreadListPage
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Parses XenForo 2 thread listing pages (`/f/{id}/page-{page}`, `/whats-new/posts/`) into
 * sticky & normal [ThreadItem] lists, sub-forums, pagination, and page metadata.
 */
@Singleton
class ThreadListParser @Inject constructor(
    private val visitorParser: VisitorParser,
    private val forumListParser: ForumListParser,
) {

    fun parse(html: String, finalUrl: String? = null): ThreadListPage =
        parse(Jsoup.parse(html), finalUrl)

    fun parse(document: Document, finalUrl: String? = null): ThreadListPage {
        val meta = visitorParser.parsePageMeta(document, finalUrl)
        val pagination = visitorParser.parsePagination(document)

        val forumTitle = document.selectFirst(".p-title-value")
            ?.text()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: document.title().substringBefore("|").trim().ifEmpty { "Chuyên mục" }

        val canonicalUrl = document.selectFirst("link[rel=canonical]")?.attr("href")
        val forumId = XenForoUrlResolver.extractForumId(finalUrl)
            ?: XenForoUrlResolver.extractForumId(canonicalUrl)
            ?: document.selectFirst("html")?.attr("data-container-key")?.removePrefix("node-")?.toLongOrNull()

        val subForums = forumListParser.parseForumNodes(document)

        val stickyThreads = mutableListOf<ThreadItem>()
        val normalThreads = mutableListOf<ThreadItem>()

        val structItems = document.select(".structItem")
        for (itemEl in structItems) {
            val inStickyGroup = itemEl.parents().any { it.hasClass("structItemContainer-group--sticky") }
            val parsed = parseThreadItem(itemEl, forceSticky = inStickyGroup) ?: continue
            if (parsed.isSticky) {
                stickyThreads += parsed
            } else {
                normalThreads += parsed
            }
        }

        return ThreadListPage(
            forumId = forumId,
            forumTitle = forumTitle,
            stickyThreads = stickyThreads,
            normalThreads = normalThreads,
            subForums = subForums,
            pagination = pagination,
            meta = meta,
        )
    }

    private fun parseThreadItem(itemEl: Element, forceSticky: Boolean): ThreadItem? {
        val titleContainer = itemEl.selectFirst(".structItem-title") ?: return null
        val threadLink = titleContainer.select("a[href*='/t/']")
            .firstOrNull { !it.hasClass("labelLink") }
            ?: titleContainer.selectFirst("a[href]")
            ?: return null

        val rawHref = threadLink.attr("href")
        val resolvedUrl = XenForoUrlResolver.resolveUrl(rawHref) ?: return null
        val threadId = XenForoUrlResolver.extractThreadId(rawHref) ?: return null

        val prefix = titleContainer.selectFirst(".label")
            ?.text()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        val title = threadLink.text().trim()
        if (title.isEmpty()) return null

        val authorAttr = itemEl.attr("data-author").trim().takeIf { it.isNotEmpty() }
        val authorLink = itemEl.selectFirst(".structItem-parts .username, .structItem-minor .username")
        val authorName = authorAttr
            ?: authorLink?.text()?.trim()?.takeIf { it.isNotEmpty() }
            ?: "Ẩn danh"

        val avatarEl = itemEl.selectFirst(".structItem-cell--icon .avatar")
        val authorId = authorLink?.attr("data-user-id")?.toLongOrNull()
            ?: avatarEl?.attr("data-user-id")?.toLongOrNull()
            ?: XenForoUrlResolver.extractUserId(authorLink?.attr("href"))

        val avatarImg = avatarEl?.selectFirst("img")
        val authorAvatarUrl = XenForoUrlResolver.resolveUrl(
            avatarImg?.attr("data-src")?.ifBlank { avatarImg.attr("src") }
                ?: avatarImg?.attr("src"),
        )

        val createdAt = itemEl.selectFirst(".structItem-startDate time")
            ?.text()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        val metaDls = itemEl.select(".structItem-cell--meta dl")
        val replyCountText = metaDls.getOrNull(0)?.selectFirst("dd")?.text()?.trim()
        val viewCountText = metaDls.getOrNull(1)?.selectFirst("dd")?.text()?.trim()

        val latestCell = itemEl.selectFirst(".structItem-cell--latest")
        val lastPostTime = latestCell?.selectFirst("time")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        val lastPostAuthor = latestCell?.selectFirst(".username, .structItem-minor a")
            ?.text()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        val isSticky = forceSticky || itemEl.selectFirst(".structItem-status--sticky") != null
        val isLocked = itemEl.selectFirst(".structItem-status--locked") != null
        val isWatched = itemEl.selectFirst(".structItem-status--watched") != null
        val isStarred = itemEl.selectFirst(".structItem-status--starred") != null
        val isUnread = itemEl.hasClass("is-unread")

        val pageJumpNumbers = itemEl.select(".structItem-pageJump a")
            .mapNotNull { it.text().trim().replace(",", "").toIntOrNull() }
        val lastPage = pageJumpNumbers.maxOrNull()?.coerceAtLeast(1) ?: 1

        val itemForumLink = itemEl.selectFirst(".structItem-parts a[href*='/f/']")
        val itemForumId = XenForoUrlResolver.extractForumId(itemForumLink?.attr("href"))
        val itemForumName = itemForumLink?.text()?.trim()?.takeIf { it.isNotEmpty() }

        return ThreadItem(
            id = threadId,
            title = title,
            url = resolvedUrl,
            prefix = prefix,
            authorName = authorName,
            authorId = authorId,
            authorAvatarUrl = authorAvatarUrl,
            createdAt = createdAt,
            replyCountText = replyCountText,
            viewCountText = viewCountText,
            lastPostTime = lastPostTime,
            lastPostAuthor = lastPostAuthor,
            isSticky = isSticky,
            isLocked = isLocked,
            isWatched = isWatched,
            isStarred = isStarred,
            isUnread = isUnread,
            lastPage = lastPage,
            forumId = itemForumId,
            forumName = itemForumName,
        )
    }
}
