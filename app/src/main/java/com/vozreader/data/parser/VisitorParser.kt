package com.vozreader.data.parser

import com.vozreader.domain.model.PageMeta
import com.vozreader.domain.model.Pagination
import com.vozreader.domain.model.Visitor
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Extracts XenForo 2 page-level metadata from any `voz.vn` HTML document:
 * - CSRF token (`_xfToken` / `data-csrf`)
 * - Authenticated [Visitor] profile and unread Alerts / Conversations badges
 * - [Pagination] state (`.pageNav-main`, `.pageNav-page--current`)
 */
@Singleton
class VisitorParser @Inject constructor() {

    fun parsePageMeta(html: String, finalUrl: String? = null): PageMeta =
        parsePageMeta(Jsoup.parse(html), finalUrl)

    fun parsePageMeta(document: Document, finalUrl: String? = null): PageMeta {
        return PageMeta(
            csrfToken = parseCsrfToken(document),
            visitor = parseVisitor(document),
            finalUrl = finalUrl,
        )
    }

    fun parseCsrfToken(document: Document): String? {
        // 1. Primary XenForo 2 hidden form input
        val fromInput = document.selectFirst("input[name=_xfToken]")
            ?.attr("value")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (fromInput != null) return fromInput

        // 2. HTML root or body `data-csrf` attribute
        val fromAttr = document.selectFirst("[data-csrf]")
            ?.attr("data-csrf")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (fromAttr != null) return fromAttr

        // 3. Fallback inline XF.config script (`csrf: '...'`)
        for (script in document.select("script")) {
            val match = XF_CONFIG_CSRF_REGEX.find(script.data())
            val token = match?.groupValues?.getOrNull(1)?.trim()
            if (!token.isNullOrEmpty()) return token
        }

        return null
    }

    fun parseVisitor(document: Document): Visitor {
        val memberGroup = document.selectFirst(".p-navgroup--member")
        val userLink = memberGroup?.selectFirst(".p-navgroup-link--user")
        val loggedInFlag = document.selectFirst("html")?.attr("data-logged-in")

        val isLoggedIn = when {
            userLink != null -> true
            loggedInFlag.equals("true", ignoreCase = true) -> true
            document.selectFirst(".p-navgroup--guest") != null -> false
            else -> false
        }

        if (!isLoggedIn) {
            return Visitor(isLoggedIn = false)
        }

        val username = userLink?.selectFirst(".p-navgroup-linkText")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            ?: userLink?.selectFirst("> span:last-child")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            ?: userLink?.text()?.trim()?.takeIf { it.isNotEmpty() }

        val avatarEl = userLink?.selectFirst(".avatar")
        val userId = avatarEl?.attr("data-user-id")?.toLongOrNull()
            ?: XenForoUrlResolver.extractUserId(userLink?.attr("href"))

        val avatarImg = userLink?.selectFirst("img")
        val avatarUrl = XenForoUrlResolver.resolveUrl(
            avatarImg?.attr("src")?.ifBlank { avatarImg.attr("data-src") },
        )

        val alertsBadge = parseBadge(
            memberGroup?.selectFirst(".p-navgroup-link--alerts[data-badge]")
                ?: document.selectFirst(".p-navgroup-link--alerts[data-badge]"),
        )
        val conversationsBadge = parseBadge(
            memberGroup?.selectFirst(".p-navgroup-link--conversations[data-badge]")
                ?: document.selectFirst(".p-navgroup-link--conversations[data-badge]"),
        )

        return Visitor(
            isLoggedIn = true,
            userId = userId,
            username = username,
            avatarUrl = avatarUrl,
            alertsUnread = alertsBadge,
            conversationsUnread = conversationsBadge,
        )
    }

    fun parsePagination(document: Document): Pagination {
        val pageNav = document.selectFirst(".pageNav") ?: return Pagination(
            currentPage = 1,
            totalPages = 1,
            hasNext = false,
            hasPrev = false,
        )

        val currentPage = pageNav.selectFirst(".pageNav-page--current a, .pageNav-page--current")
            ?.text()
            ?.trim()
            ?.replace(",", "")
            ?.toIntOrNull()
            ?: 1

        val pageNumbers = pageNav.select(".pageNav-main .pageNav-page a, .pageNav-main .pageNav-page")
            .mapNotNull { it.text().trim().replace(",", "").toIntOrNull() }

        val maxFromLinks = pageNumbers.maxOrNull() ?: currentPage
        val totalPages = maxOf(currentPage, maxFromLinks, 1)

        val nextLink = pageNav.selectFirst(".pageNav-jump--next")
        val prevLink = pageNav.selectFirst(".pageNav-jump--prev")
        val nextPageUrl = XenForoUrlResolver.resolveUrl(nextLink?.attr("href"))
        val prevPageUrl = XenForoUrlResolver.resolveUrl(prevLink?.attr("href"))

        val hasNext = nextLink != null || currentPage < totalPages
        val hasPrev = prevLink != null || currentPage > 1

        return Pagination(
            currentPage = currentPage,
            totalPages = totalPages,
            hasNext = hasNext,
            hasPrev = hasPrev,
            nextPageUrl = nextPageUrl,
            prevPageUrl = prevPageUrl,
        )
    }

    private fun parseBadge(element: org.jsoup.nodes.Element?): Int {
        if (element == null) return 0
        val raw = element.attr("data-badge").trim().replace(",", "").replace("+", "")
        return raw.toIntOrNull()?.coerceAtLeast(0) ?: 0
    }

    private companion object {
        val XF_CONFIG_CSRF_REGEX = Regex("""csrf\s*:\s*['"]([^'"]+)['"]""")
    }
}
