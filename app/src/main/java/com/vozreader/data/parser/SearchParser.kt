package com.vozreader.data.parser

import com.vozreader.domain.model.SearchResultItem
import com.vozreader.domain.model.SearchResultPage
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Parses XenForo 2 search result pages (`/search/{id}/`, `/search/member?content=post`).
 */
@Singleton
class SearchParser @Inject constructor(
    private val visitorParser: VisitorParser,
) {

    fun parse(html: String, finalUrl: String? = null): SearchResultPage =
        parse(Jsoup.parse(html), finalUrl)

    fun parse(document: Document, finalUrl: String? = null): SearchResultPage {
        val meta = visitorParser.parsePageMeta(document, finalUrl)
        val pagination = visitorParser.parsePagination(document)

        val pageTitle = document.selectFirst(".p-title-value")?.text()?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "Kết quả tìm kiếm"

        val results = mutableListOf<SearchResultItem>()

        // Standard XenForo 2 search result rows (`li.block-row` with `.contentRow`)
        val rows = document.select("li.block-row.block-row--separated, .block-body li.block-row")
        rows.forEachIndexed { index, row ->
            val titleLink = row.selectFirst(".contentRow-title a[href]") ?: return@forEachIndexed
            val href = titleLink.attr("href")
            val resolvedUrl = XenForoUrlResolver.resolveUrl(href) ?: return@forEachIndexed
            val title = titleLink.text().trim()
            if (title.isEmpty()) return@forEachIndexed

            val snippet = row.selectFirst(".contentRow-snippet")
                ?.text()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            val authorName = row.selectFirst(".contentRow-minor .username, .listInline .username")
                ?.text()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            val forumLink = row.selectFirst(".contentRow-minor a[href*='/f/']")
            val forumId = XenForoUrlResolver.extractForumId(forumLink?.attr("href"))
            val forumName = forumLink?.text()?.trim()?.takeIf { it.isNotEmpty() }

            val timeText = row.selectFirst(".contentRow-minor time, time.u-dt")
                ?.text()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            val threadId = XenForoUrlResolver.extractThreadId(resolvedUrl)
            val postId = XenForoUrlResolver.extractPostId(resolvedUrl)
            val isPost = postId != null || row.selectFirst(".contentRow-minor")?.text()?.contains("Post", ignoreCase = true) == true

            results += SearchResultItem(
                id = "${threadId ?: 0}_${postId ?: 0}_$index",
                title = title,
                snippet = snippet,
                url = resolvedUrl,
                threadId = threadId,
                postId = postId,
                authorName = authorName,
                forumName = forumName,
                forumId = forumId,
                timeText = timeText,
                isPostResult = isPost,
            )
        }

        return SearchResultPage(
            title = pageTitle,
            results = results,
            pagination = pagination,
            meta = meta,
        )
    }
}
