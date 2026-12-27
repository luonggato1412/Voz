package com.vozreader.data.parser

import com.vozreader.domain.model.ForumCategory
import com.vozreader.domain.model.ForumListPage
import com.vozreader.domain.model.ForumNode
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Parses the `voz.vn` forum index (`/`) into categorized [ForumCategory] and [ForumNode] items.
 */
@Singleton
class ForumListParser @Inject constructor(
    private val visitorParser: VisitorParser,
) {

    fun parse(html: String, finalUrl: String? = null): ForumListPage =
        parse(Jsoup.parse(html), finalUrl)

    fun parse(document: Document, finalUrl: String? = null): ForumListPage {
        val meta = visitorParser.parsePageMeta(document, finalUrl)
        val categories = mutableListOf<ForumCategory>()

        val categoryBlocks = document.select(".block--category")
        if (categoryBlocks.isNotEmpty()) {
            categoryBlocks.forEachIndexed { index, block ->
                val headerLink = block.selectFirst(".block-header a")
                val title = headerLink?.text()?.trim()
                    ?: block.selectFirst(".block-header")?.text()?.trim()
                    ?: "Chuyên mục ${index + 1}"

                val categoryId = XenForoUrlResolver.extractCategoryId(block.className())
                    ?: XenForoUrlResolver.extractCategoryId(headerLink?.attr("href"))
                    ?: (index + 1).toLong()

                val forums = parseForumNodes(block)
                if (forums.isNotEmpty()) {
                    categories += ForumCategory(
                        id = categoryId,
                        title = title,
                        forums = forums,
                    )
                }
            }
        } else {
            val flatForums = parseForumNodes(document)
            if (flatForums.isNotEmpty()) {
                categories += ForumCategory(
                    id = 0L,
                    title = "Diễn đàn",
                    forums = flatForums,
                )
            }
        }

        return ForumListPage(
            categories = categories,
            meta = meta,
        )
    }

    internal fun parseForumNodes(container: Element): List<ForumNode> {
        val nodes = container.select(".node--forum")
        return nodes.mapNotNull { nodeEl ->
            val titleLink = nodeEl.selectFirst(".node-title a") ?: return@mapNotNull null
            val title = titleLink.text().trim()
            if (title.isEmpty()) return@mapNotNull null

            val href = titleLink.attr("href")
            val resolvedUrl = XenForoUrlResolver.resolveUrl(href) ?: return@mapNotNull null
            val forumId = XenForoUrlResolver.extractForumId(href)
                ?: extractNodeIdFromClasses(nodeEl)
                ?: return@mapNotNull null

            val description = nodeEl.selectFirst(".node-description")
                ?.text()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            val statPairs = nodeEl.select(".node-stats dl")
            val threadCountText = statPairs.getOrNull(0)?.selectFirst("dd")?.text()?.trim()
            val messageCountText = statPairs.getOrNull(1)?.selectFirst("dd")?.text()?.trim()

            val lastPostTitle = nodeEl.selectFirst(".node-extra-title")
                ?.text()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            val lastPostAuthor = nodeEl.selectFirst(".node-extra-user .username, .node-extra-user")
                ?.text()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            val lastPostTime = nodeEl.selectFirst(".node-extra-date")
                ?.text()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            val subForums = parseSubForums(nodeEl)

            ForumNode(
                id = forumId,
                title = title,
                description = description,
                url = resolvedUrl,
                threadCountText = threadCountText,
                messageCountText = messageCountText,
                lastPostTitle = lastPostTitle,
                lastPostAuthor = lastPostAuthor,
                lastPostTime = lastPostTime,
                subForums = subForums,
            )
        }
    }

    private fun parseSubForums(nodeEl: Element): List<ForumNode> {
        val subLinks = nodeEl.select(".node-subNodeFlatList a.subNodeLink--forum, .node-subNodeFlatList a[href*='/f/']")
        return subLinks.mapNotNull { link ->
            val subTitle = link.text().trim()
            val subHref = link.attr("href")
            val subId = XenForoUrlResolver.extractForumId(subHref) ?: return@mapNotNull null
            val subUrl = XenForoUrlResolver.resolveUrl(subHref) ?: return@mapNotNull null
            if (subTitle.isEmpty()) return@mapNotNull null
            ForumNode(
                id = subId,
                title = subTitle,
                url = subUrl,
            )
        }
    }

    private fun extractNodeIdFromClasses(element: Element): Long? =
        element.classNames()
            .firstOrNull { it.startsWith("node--id") }
            ?.removePrefix("node--id")
            ?.toLongOrNull()
}
