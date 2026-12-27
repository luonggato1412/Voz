package com.vozreader.data.parser

import com.vozreader.domain.model.AlertItem
import com.vozreader.domain.model.AlertsPage
import com.vozreader.domain.model.ConversationDetailPage
import com.vozreader.domain.model.ConversationItem
import com.vozreader.domain.model.ConversationMessage
import com.vozreader.domain.model.ConversationsPage
import com.vozreader.domain.model.PostAuthor
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Parses XenForo 2 `/account/alerts`, `/conversations/page-{page}`, and `/conversations/{id}/` pages.
 */
@Singleton
class InboxParser @Inject constructor(
    private val visitorParser: VisitorParser,
    private val bbCodeParser: BbCodeParser,
) {

    fun parseAlerts(html: String, finalUrl: String? = null): AlertsPage =
        parseAlerts(Jsoup.parse(html), finalUrl)

    fun parseAlerts(document: Document, finalUrl: String? = null): AlertsPage {
        val meta = visitorParser.parsePageMeta(document, finalUrl)
        val pagination = visitorParser.parsePagination(document)

        val alertEls = document.select("li.alert, .alert.js-alert, .block-row.alert")
        val alerts = alertEls.mapIndexedNotNull { index, el ->
            val id = el.attr("data-alert-id").toLongOrNull() ?: (index + 1).toLong()
            val actorEl = el.selectFirst(".contentRow-figure .avatar")
            val actorName = el.selectFirst(".contentRow-main a.username")?.text()?.trim()
                ?: actorEl?.selectFirst("img")?.attr("alt")?.trim()?.takeIf { it.isNotEmpty() }
            val avatarImg = actorEl?.selectFirst("img")
            val actorAvatarUrl = XenForoUrlResolver.resolveUrl(
                avatarImg?.attr("data-src")?.ifBlank { avatarImg.attr("src") } ?: avatarImg?.attr("src"),
            )

            val mainEl = el.selectFirst(".contentRow-main") ?: el
            val targetLink = mainEl.selectFirst("a.fauxBlockLink-blockLink[href]")
                ?: mainEl.select("a[href]").firstOrNull { !it.hasClass("username") }
            val targetUrl = XenForoUrlResolver.resolveUrl(targetLink?.attr("href"))

            val timeText = el.selectFirst(".contentRow-minor time, time.u-dt")
                ?.text()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            val summaryText = mainEl.clone()
                .apply { select(".contentRow-minor, .contentRow-extra").remove() }
                .text()
                .trim()
            if (summaryText.isEmpty()) return@mapIndexedNotNull null

            val isUnread = el.hasClass("is-unread")

            AlertItem(
                id = id,
                actorName = actorName,
                actorAvatarUrl = actorAvatarUrl,
                summaryText = summaryText,
                targetUrl = targetUrl,
                timeText = timeText,
                isUnread = isUnread,
            )
        }

        return AlertsPage(
            alerts = alerts,
            pagination = pagination,
            meta = meta,
        )
    }

    fun parseConversations(html: String, finalUrl: String? = null): ConversationsPage =
        parseConversations(Jsoup.parse(html), finalUrl)

    fun parseConversations(document: Document, finalUrl: String? = null): ConversationsPage {
        val meta = visitorParser.parsePageMeta(document, finalUrl)
        val pagination = visitorParser.parsePagination(document)

        val items = document.select(".structItem--conversation, .structItem").mapNotNull { itemEl ->
            val titleLink = itemEl.selectFirst(".structItem-title a[href*='/conversations/']")
                ?: return@mapNotNull null
            val href = titleLink.attr("href")
            val id = CONVERSATION_ID_REGEX.find(href)?.groupValues?.getOrNull(1)?.toLongOrNull()
                ?: return@mapNotNull null
            val resolvedUrl = XenForoUrlResolver.resolveUrl(href) ?: return@mapNotNull null
            val title = titleLink.text().trim()
            if (title.isEmpty()) return@mapNotNull null

            val avatarEl = itemEl.selectFirst(".structItem-cell--icon .avatar")
            val avatarImg = avatarEl?.selectFirst("img")
            val starterAvatarUrl = XenForoUrlResolver.resolveUrl(
                avatarImg?.attr("data-src")?.ifBlank { avatarImg.attr("src") } ?: avatarImg?.attr("src"),
            )

            val participants = itemEl.select(".structItem-parts .username")
                .map { it.text().trim() }
                .filter { it.isNotEmpty() }
                .distinct()

            val starterName = itemEl.attr("data-author").trim().takeIf { it.isNotEmpty() }
                ?: participants.firstOrNull()
                ?: "Thành viên"

            val replyCountText = itemEl.selectFirst(".structItem-cell--meta dl dd")?.text()?.trim()
            val latestCell = itemEl.selectFirst(".structItem-cell--latest")
            val lastReplyTime = latestCell?.selectFirst("time")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            val lastReplyAuthor = latestCell?.selectFirst(".username, .structItem-minor a")
                ?.text()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            ConversationItem(
                id = id,
                title = title,
                url = resolvedUrl,
                starterName = starterName,
                starterAvatarUrl = starterAvatarUrl,
                participants = participants,
                replyCountText = replyCountText,
                lastReplyTime = lastReplyTime,
                lastReplyAuthor = lastReplyAuthor,
                isUnread = itemEl.hasClass("is-unread"),
            )
        }

        return ConversationsPage(
            conversations = items,
            pagination = pagination,
            meta = meta,
        )
    }

    fun parseConversationDetail(
        html: String,
        conversationIdFallback: Long = 0L,
        finalUrl: String? = null,
    ): ConversationDetailPage = parseConversationDetail(
        document = Jsoup.parse(html),
        conversationIdFallback = conversationIdFallback,
        finalUrl = finalUrl,
    )

    fun parseConversationDetail(
        document: Document,
        conversationIdFallback: Long = 0L,
        finalUrl: String? = null,
    ): ConversationDetailPage {
        val meta = visitorParser.parsePageMeta(document, finalUrl)
        val pagination = visitorParser.parsePagination(document)

        val title = document.selectFirst(".p-title-value")?.text()?.trim()
            ?: document.title().substringBefore("|").trim().ifEmpty { "Hội thoại" }

        val canonical = document.selectFirst("link[rel=canonical]")?.attr("href")
        val conversationId = CONVERSATION_ID_REGEX.find(finalUrl.orEmpty())?.groupValues?.getOrNull(1)?.toLongOrNull()
            ?: CONVERSATION_ID_REGEX.find(canonical.orEmpty())?.groupValues?.getOrNull(1)?.toLongOrNull()
            ?: conversationIdFallback

        val participants = document.select(".p-description .username, .block-body--recipients .username")
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        val messageArticles = document.select("article.message--conversationMessage, article.message[data-content^=message-]")
        val messages = messageArticles.mapIndexedNotNull { index, article ->
            val msgId = CONVERSATION_MSG_ID_REGEX.find(article.attr("data-content"))
                ?.groupValues?.getOrNull(1)?.toLongOrNull()
                ?: CONVERSATION_MSG_ID_REGEX.find(article.id())?.groupValues?.getOrNull(1)?.toLongOrNull()
                ?: (index + 1).toLong()

            val authorName = article.attr("data-author").trim().takeIf { it.isNotEmpty() }
                ?: article.selectFirst(".message-name .username, .message-name")?.text()?.trim()
                ?: "Thành viên"
            val authorLink = article.selectFirst(".message-name a.username")
            val avatarEl = article.selectFirst(".message-avatar .avatar")
            val authorId = authorLink?.attr("data-user-id")?.toLongOrNull()
                ?: avatarEl?.attr("data-user-id")?.toLongOrNull()
                ?: XenForoUrlResolver.extractUserId(authorLink?.attr("href"))
            val avatarImg = avatarEl?.selectFirst("img")
            val avatarUrl = XenForoUrlResolver.resolveUrl(
                avatarImg?.attr("data-src")?.ifBlank { avatarImg.attr("src") } ?: avatarImg?.attr("src"),
            )
            val createdAt = article.selectFirst(".message-attribution-main time")
                ?.text()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            val contentBlocks = bbCodeParser.parseElement(article.selectFirst(".message-body .bbWrapper"))

            ConversationMessage(
                id = msgId,
                author = PostAuthor(
                    userId = authorId,
                    username = authorName,
                    avatarUrl = avatarUrl,
                ),
                createdAt = createdAt,
                contentBlocks = contentBlocks,
            )
        }

        return ConversationDetailPage(
            conversationId = conversationId,
            title = title,
            participants = participants,
            messages = messages,
            pagination = pagination,
            meta = meta,
        )
    }

    private companion object {
        val CONVERSATION_ID_REGEX = Regex("""/conversations/(?:[^/?#]+\.)?(\d+)(?:/|$|\?|#)""")
        val CONVERSATION_MSG_ID_REGEX = Regex("""(?:message-|convMessage-)(\d+)""")
    }
}
