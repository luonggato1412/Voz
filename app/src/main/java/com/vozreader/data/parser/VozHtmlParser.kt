package com.vozreader.data.parser

import com.vozreader.domain.error.VozException
import com.vozreader.domain.model.BbCodeBlock
import com.vozreader.domain.model.ForumListPage
import com.vozreader.domain.model.PageMeta
import com.vozreader.domain.model.PostReaction
import com.vozreader.domain.model.PostReactionsDetail
import com.vozreader.domain.model.ThreadDetailPage
import com.vozreader.domain.model.ThreadListPage
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Unified facade for all XenForo 2 HTML parsing in `data.parser`.
 *
 * Keeps all Jsoup CSS selectors isolated from Repositories, ViewModels, and Composables,
 * and translates unexpected parser failures into [VozException.ParseError].
 */
@Singleton
class VozHtmlParser @Inject constructor(
    private val visitorParser: VisitorParser,
    private val forumListParser: ForumListParser,
    private val threadListParser: ThreadListParser,
    private val threadDetailParser: ThreadDetailParser,
    private val bbCodeParser: BbCodeParser,
) {

    fun parsePageMeta(html: String, finalUrl: String? = null): PageMeta =
        runParse("Failed to parse page metadata") {
            visitorParser.parsePageMeta(html, finalUrl)
        }

    fun parseForumList(html: String, finalUrl: String? = null): ForumListPage =
        runParse("Failed to parse forum list page") {
            forumListParser.parse(html, finalUrl)
        }

    fun parseThreadList(html: String, finalUrl: String? = null): ThreadListPage =
        runParse("Failed to parse thread list page") {
            threadListParser.parse(html, finalUrl)
        }

    fun parseThreadDetail(html: String, finalUrl: String? = null): ThreadDetailPage =
        runParse("Failed to parse thread detail page") {
            threadDetailParser.parse(html, finalUrl)
        }

    fun parseReactionsBarFragment(htmlFragment: String): Pair<String?, List<PostReaction>> =
        runParse("Failed to parse reaction summary fragment") {
            threadDetailParser.parseReactionsBarFragment(htmlFragment)
        }

    fun parseReactionsDetail(html: String): PostReactionsDetail =
        runParse("Failed to parse post reactions detail") {
            threadDetailParser.parseReactionsDetail(html)
        }

    fun parseBbCodeFragment(htmlFragment: String): List<BbCodeBlock> =
        runParse("Failed to parse BBCode HTML fragment") {
            bbCodeParser.parseHtml(htmlFragment)
        }

    private inline fun <T> runParse(errorMessage: String, block: () -> T): T {
        return try {
            block()
        } catch (e: VozException) {
            throw e
        } catch (e: Exception) {
            throw VozException.ParseError(errorMessage, e)
        }
    }
}
