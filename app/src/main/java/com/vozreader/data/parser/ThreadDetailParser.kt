package com.vozreader.data.parser

import com.vozreader.domain.model.BbCodeBlock
import com.vozreader.domain.model.Post
import com.vozreader.domain.model.PostAuthor
import com.vozreader.domain.model.ThreadDetailPage
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Parses XenForo 2 thread detail pages (`/t/{id}/page-{page}`) into [ThreadDetailPage]
 * with full BBCode posts, attachments, signatures, OP detection, reactions, and pagination.
 */
@Singleton
class ThreadDetailParser @Inject constructor(
    private val visitorParser: VisitorParser,
    private val bbCodeParser: BbCodeParser,
) {

    fun parse(html: String, finalUrl: String? = null): ThreadDetailPage =
        parse(Jsoup.parse(html), finalUrl)

    fun parse(document: Document, finalUrl: String? = null): ThreadDetailPage {
        val meta = visitorParser.parsePageMeta(document, finalUrl)
        val pagination = visitorParser.parsePagination(document)

        val titleEl = document.selectFirst(".p-title-value")
        val prefix = titleEl?.selectFirst(".label")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        val title = titleEl?.clone()?.apply { select(".label").remove() }
            ?.text()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: document.title().substringBefore("|").trim().ifEmpty { "Chủ đề" }

        val canonicalUrl = document.selectFirst("link[rel=canonical]")?.attr("href")
        val threadId = XenForoUrlResolver.extractThreadId(finalUrl)
            ?: XenForoUrlResolver.extractThreadId(canonicalUrl)
            ?: document.selectFirst("html")?.attr("data-content-key")?.removePrefix("thread-")?.toLongOrNull()

        val breadcrumbForumLink = document.select(".p-breadcrumbs a[href*='/f/']").lastOrNull()
        val forumId = XenForoUrlResolver.extractForumId(breadcrumbForumLink?.attr("href"))
        val forumTitle = breadcrumbForumLink?.text()?.trim()?.takeIf { it.isNotEmpty() }

        // Thread starter (OP) from XenForo `.p-description .username` (available on every page!)
        val opLink = document.selectFirst(".p-description .username")
        val opUserId = opLink?.attr("data-user-id")?.toLongOrNull()
            ?: XenForoUrlResolver.extractUserId(opLink?.attr("href"))
        val opUsername = opLink?.text()?.trim()?.takeIf { it.isNotEmpty() }

        val isLocked = document.selectFirst(".blockStatus-message--locked") != null ||
            document.select(".blockStatus-message").any { msg ->
                val text = msg.text().lowercase()
                text.contains("not open for further replies") ||
                    text.contains("closed") ||
                    text.contains("khóa") ||
                    text.contains("không mở để trả lời")
            }

        val watchButton = document.selectFirst("a[href*='/watch']")
        val isWatched = watchButton?.text()?.lowercase()?.let { text ->
            text.contains("unwatch") || text.contains("bỏ theo dõi")
        } ?: false

        val anchorPostId = XenForoUrlResolver.extractPostId(finalUrl)

        val postArticles = document.select("article.message--post, article.message[data-content^=post-]")
        val posts = postArticles.mapNotNull { article ->
            parsePost(article, opUserId = opUserId, opUsername = opUsername)
        }

        return ThreadDetailPage(
            threadId = threadId,
            title = title,
            prefix = prefix,
            forumId = forumId,
            forumTitle = forumTitle,
            posts = posts,
            pagination = pagination,
            isLocked = isLocked,
            isWatched = isWatched,
            anchorPostId = anchorPostId,
            meta = meta,
        )
    }

    private fun parsePost(
        article: Element,
        opUserId: Long?,
        opUsername: String?,
    ): Post? {
        val postId = XenForoUrlResolver.extractPostId(article.attr("data-content"))
            ?: XenForoUrlResolver.extractPostId(article.id())
            ?: XenForoUrlResolver.extractPostId(article.selectFirst(".message-attribution-main a[href]")?.attr("href"))
            ?: return null

        val authorName = article.attr("data-author").trim().takeIf { it.isNotEmpty() }
            ?: article.selectFirst(".message-name .username, .message-name")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            ?: "Ẩn danh"

        val authorLink = article.selectFirst(".message-name a.username")
        val avatarEl = article.selectFirst(".message-avatar .avatar")
        val authorId = authorLink?.attr("data-user-id")?.toLongOrNull()
            ?: avatarEl?.attr("data-user-id")?.toLongOrNull()
            ?: XenForoUrlResolver.extractUserId(authorLink?.attr("href"))

        val avatarImg = avatarEl?.selectFirst("img")
        val avatarUrl = XenForoUrlResolver.resolveUrl(
            avatarImg?.attr("data-src")?.ifBlank { avatarImg.attr("src") }
                ?: avatarImg?.attr("src"),
        )

        val userTitle = article.selectFirst(".message-userTitle")
            ?.text()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        val isStaff = article.selectFirst(".userBanner--staff") != null
        val isOp = when {
            opUserId != null && authorId != null -> opUserId == authorId
            opUsername != null -> opUsername.equals(authorName, ignoreCase = true)
            else -> article.hasClass("is-thread-starter")
        }

        val timeEl = article.selectFirst(".message-attribution-main time.u-dt, .message-attribution-main time")
        val createdAt = timeEl?.text()?.trim()?.takeIf { it.isNotEmpty() }
        val createdAtTimestamp = timeEl?.attr("data-time")?.toLongOrNull()

        val permalink = XenForoUrlResolver.resolveUrl(
            article.selectFirst(".message-attribution-main a[href]")?.attr("href"),
        )

        val numberInThread = article.select(".message-attribution-opposite a")
            .lastOrNull()
            ?.text()
            ?.trim()
            ?.removePrefix("#")
            ?.replace(",", "")
            ?.toIntOrNull()

        val bodyWrapper = article.selectFirst(".message-body .bbWrapper")
        val contentBlocks = bbCodeParser.parseElement(bodyWrapper)

        val attachments = parseAttachments(article)

        val signatureWrapper = article.selectFirst(".message-signature .bbWrapper")
        val signatureBlocks = bbCodeParser.parseElement(signatureWrapper)

        val reactionSummary = article.selectFirst(".reactionsBar-link")
            ?.text()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        val isReacted = article.selectFirst(".reaction--reacted, .has-reaction") != null
        val canEdit = article.selectFirst(".actionBar-action--edit, a[href*='/edit']") != null
        val canDelete = article.selectFirst(".actionBar-action--delete, a[href*='/delete']") != null

        return Post(
            id = postId,
            numberInThread = numberInThread,
            author = PostAuthor(
                userId = authorId,
                username = authorName,
                avatarUrl = avatarUrl,
                userTitle = userTitle,
                isOp = isOp,
                isStaff = isStaff,
            ),
            createdAt = createdAt,
            createdAtTimestamp = createdAtTimestamp,
            contentBlocks = contentBlocks,
            attachments = attachments,
            signatureBlocks = signatureBlocks,
            reactionSummary = reactionSummary,
            isReacted = isReacted,
            permalink = permalink,
            canEdit = canEdit,
            canDelete = canDelete,
        )
    }

    private fun parseAttachments(article: Element): List<BbCodeBlock.ImageBlock> {
        val attachmentItems = article.select(".message-attachments .attachmentList .file, .message-attachments .attachment")
        return attachmentItems.mapNotNull { fileEl ->
            val link = fileEl.selectFirst("a.file-preview[href], a[href*='/attachments/']")
            val img = fileEl.selectFirst("img")
            val fullUrl = XenForoUrlResolver.resolveUrl(
                link?.attr("href")?.ifBlank { img?.attr("data-src").orEmpty() }
                    ?: img?.attr("src"),
            ) ?: return@mapNotNull null

            val thumbUrl = img?.let {
                XenForoUrlResolver.resolveUrl(it.attr("data-src").ifBlank { it.attr("src") })
            }?.takeIf { it != fullUrl }

            val alt = fileEl.selectFirst(".file-name")?.text()?.trim()?.takeIf { it.isNotEmpty() }
                ?: img?.attr("alt")?.trim()?.takeIf { it.isNotEmpty() }

            BbCodeBlock.ImageBlock(
                url = fullUrl,
                thumbnailUrl = thumbUrl,
                alt = alt,
                isAttachment = true,
            )
        }
    }
}
