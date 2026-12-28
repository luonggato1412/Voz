package com.vozreader.data.parser

import com.vozreader.domain.model.BbCodeBlock
import com.vozreader.domain.model.Post
import com.vozreader.domain.model.PostAuthor
import com.vozreader.domain.model.PostReaction
import com.vozreader.domain.model.PostReactionUser
import com.vozreader.domain.model.PostReactionsDetail
import com.vozreader.domain.model.ThreadDetailPage
import com.vozreader.domain.model.VozReactionType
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

    /**
     * Parses a `.reactionsBar` HTML fragment (e.g. returned in XenForo JSON `html.content`
     * after `/p/{postId}/react`) into a pair of `(reactionSummary, reactions)`.
     */
    fun parseReactionsBarFragment(htmlFragment: String): Pair<String?, List<PostReaction>> {
        if (htmlFragment.isBlank()) return null to emptyList()
        val fragment = Jsoup.parseBodyFragment(htmlFragment)
        val bar = fragment.selectFirst(".reactionsBar") ?: fragment.body()
        val summary = bar.selectFirst(".reactionsBar-link")
            ?.text()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        val reactions = parseReactionsFromBar(bar)
        return summary to reactions
    }

    /**
     * Parses the XenForo `/p/{postId}/reactions` overlay/page into per-type counts and user list.
     */
    fun parseReactionsDetail(html: String): PostReactionsDetail {
        if (html.isBlank()) return PostReactionsDetail()
        val doc = Jsoup.parse(html)

        val countsByType = linkedMapOf<VozReactionType, Int>()

        // Parse tab counts if present (e.g. `<a class="tabs-tab" href="...reaction_id=1">Ưng (12)</a>`)
        for (tab in doc.select(".tabs-tab, .hScroller-scroll a[href*='reaction_id']")) {
            val href = tab.attr("href")
            val idFromHref = REACTION_ID_QUERY_REGEX.find(href)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (idFromHref == null || idFromHref <= 0) continue

            val reactionEl = tab.selectFirst(".reaction")
            val parsedReaction = reactionEl?.let { parseSingleReaction(it) }
            val labelText = parsedReaction?.label ?: tab.text()
            val type = parsedReaction?.type ?: VozReactionType.fromIdOrLabel(idFromHref, labelText)
            val count = PAREN_COUNT_REGEX.find(tab.text())?.groupValues?.getOrNull(1)
                ?.replace(",", "")
                ?.replace(".", "")
                ?.toIntOrNull()
            if (count != null && count > 0) {
                countsByType[type] = count
            }
        }

        // Parse individual reacted members (`li.block-row`)
        val users = mutableListOf<PostReactionUser>()
        for (row in doc.select("li.block-row, .block-row--separated")) {
            val usernameEl = row.selectFirst("a.username, .username, .contentRow-header a") ?: continue
            val username = usernameEl.text().trim().takeIf { it.isNotEmpty() } ?: continue
            val userId = usernameEl.attr("data-user-id").toLongOrNull()
                ?: XenForoUrlResolver.extractUserId(usernameEl.attr("href"))

            val avatarImg = row.selectFirst(".avatar img, .contentRow-figure img")
            val avatarUrl = XenForoUrlResolver.resolveUrl(
                avatarImg?.attr("data-src")?.ifBlank { avatarImg.attr("src") }
                    ?: avatarImg?.attr("src"),
            )

            val reactionEl = row.selectFirst(".reaction, .contentRow-extra .reaction")
            val reaction = reactionEl?.let { parseSingleReaction(it) }
                ?: PostReaction(id = VozReactionType.HEART.id, type = VozReactionType.HEART)

            users += PostReactionUser(
                username = username,
                userId = userId,
                avatarUrl = avatarUrl,
                reaction = reaction,
            )
        }

        if (countsByType.isEmpty() && users.isNotEmpty()) {
            users.groupingBy { it.reaction.type }.eachCount().forEach { (type, count) ->
                countsByType[type] = count
            }
        }

        return PostReactionsDetail(
            countsByType = countsByType,
            users = users,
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

        val reactionsBar = article.selectFirst(".reactionsBar")
        val reactionsLink = reactionsBar?.selectFirst(".reactionsBar-link")
            ?: article.selectFirst(".reactionsBar-link")
        val reactionSummary = reactionsLink
            ?.text()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        val reactionsUrl = XenForoUrlResolver.resolveUrl(reactionsLink?.attr("href"))
        val reactions = parseReactionsFromBar(reactionsBar)

        val reactLinkEl = article.select(
            ".actionBar a[href*='/react'], " +
                "a.actionBar-action--reaction[href], " +
                "a.reaction[href*='/react']",
        ).firstOrNull { el ->
            val path = el.attr("href").substringBefore('?').substringBefore('#').trimEnd('/')
            path.endsWith("/react")
        }
        val reactUrl = normalizeReactBaseUrl(XenForoUrlResolver.resolveUrl(reactLinkEl?.attr("href")))

        val activeReactionEl = article.selectFirst(
            ".actionBar .reaction.has-reaction, " +
                ".actionBar .reaction.reaction--reacted, " +
                ".actionBar-action--reaction.has-reaction, " +
                ".actionBar-action--reaction.is-active, " +
                ".reaction--reacted, " +
                ".has-reaction",
        )
        val myReactionId = parseMyReactionId(activeReactionEl)
        val isReacted = myReactionId != null || activeReactionEl != null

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
            reactions = reactions,
            reactionsUrl = reactionsUrl,
            reactUrl = reactUrl,
            myReactionId = myReactionId,
            isReacted = isReacted,
            permalink = permalink,
            canEdit = canEdit,
            canDelete = canDelete,
        )
    }

    private fun parseReactionsFromBar(reactionsBar: Element?): List<PostReaction> {
        if (reactionsBar == null) return emptyList()
        val elements = reactionsBar.select(".reactionSummary .reaction, .reaction")
        if (elements.isEmpty()) return emptyList()

        val seen = LinkedHashSet<Pair<VozReactionType, Int>>()
        val result = mutableListOf<PostReaction>()
        for (el in elements) {
            val parsed = parseSingleReaction(el) ?: continue
            if (seen.add(parsed.type to parsed.id)) {
                result += parsed
            }
        }
        return result
    }

    private fun parseSingleReaction(element: Element): PostReaction? {
        val rawId = extractReactionId(element)
        val img = element.selectFirst("img")
        val rawLabel = img?.attr("alt")?.trim()?.takeIf { it.isNotEmpty() }
            ?: img?.attr("title")?.trim()?.takeIf { it.isNotEmpty() }
            ?: element.attr("title").trim().takeIf { it.isNotEmpty() }
            ?: element.selectFirst(".reaction-text")?.text()?.trim()?.takeIf { it.isNotEmpty() }

        val type = VozReactionType.fromIdOrLabel(rawId, rawLabel)
        val resolvedId = rawId ?: type.id
        if (resolvedId == 0 && rawLabel.isNullOrBlank()) return null

        val rawImgSrc = img?.takeUnless { it.hasClass("reaction-sprite") }
            ?.let { it.attr("data-src").ifBlank { it.attr("src") } }
            ?.trim()
            ?.takeIf { it.isNotEmpty() && !it.startsWith("data:", ignoreCase = true) }
        val resolvedImageUrl = XenForoUrlResolver.resolveUrl(rawImgSrc)

        return PostReaction(
            id = resolvedId,
            type = type,
            label = rawLabel ?: type.label,
            imageUrl = resolvedImageUrl,
        )
    }

    private fun parseMyReactionId(activeEl: Element?): Int? {
        if (activeEl == null) return null
        extractReactionId(activeEl)?.let { return it }

        val href = activeEl.attr("href")
        REACTION_ID_QUERY_REGEX.find(href)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?.takeIf { it > 0 }
            ?.let { return it }

        val label = listOf(
            activeEl.selectFirst(".reaction-text")?.text(),
            activeEl.selectFirst("img")?.attr("alt"),
            activeEl.attr("title"),
            activeEl.text(),
        ).firstNotNullOfOrNull { it?.trim()?.takeIf { value -> value.isNotEmpty() } }

        val type = VozReactionType.fromIdOrLabel(null, label)
        return type.id.takeIf { it > 0 }
    }

    private fun extractReactionId(element: Element): Int? {
        element.attr("data-reaction-id").trim().toIntOrNull()?.takeIf { it > 0 }?.let { return it }
        element.attr("data-reaction").trim().toIntOrNull()?.takeIf { it > 0 }?.let { return it }

        val classMatch = REACTION_CLASS_ID_REGEX.find(element.className())
        classMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }?.let { return it }

        val nestedReaction = element.selectFirst("[data-reaction-id], .reaction")
        if (nestedReaction != null && nestedReaction !== element) {
            nestedReaction.attr("data-reaction-id").trim().toIntOrNull()?.takeIf { it > 0 }?.let { return it }
            REACTION_CLASS_ID_REGEX.find(nestedReaction.className())
                ?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }?.let { return it }
        }
        return null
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

    private fun normalizeReactBaseUrl(resolvedUrl: String?): String? {
        val url = resolvedUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return url.substringBefore('?').substringBefore('#')
    }

    private companion object {
        val REACTION_CLASS_ID_REGEX = Regex("""\breaction--(\d+)\b""")
        val REACTION_ID_QUERY_REGEX = Regex("""[?&]reaction_id=(\d+)""")
        val PAREN_COUNT_REGEX = Regex("""\((\d[\d.,]*)\)""")
    }
}
