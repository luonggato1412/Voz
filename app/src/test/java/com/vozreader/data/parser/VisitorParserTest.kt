package com.vozreader.data.parser

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisitorParserTest {

    private val parser = VisitorParser()

    @Test
    fun parsesLoggedInVisitorCsrfFromInputAndBadges() {
        val html = FixtureLoader.load("home_logged_in.html")
        val meta = parser.parsePageMeta(html, finalUrl = "https://voz.vn/")

        // Prefers input[name=_xfToken] over data-csrf
        assertEquals("1735280000,token_from_input", meta.csrfToken)
        assertEquals("https://voz.vn/", meta.finalUrl)

        val visitor = meta.visitor
        assertTrue(visitor.isLoggedIn)
        assertEquals(12345L, visitor.userId)
        assertEquals("vozer_pro", visitor.username)
        assertEquals("https://voz.vn/data/avatars/s/12/12345.jpg", visitor.avatarUrl)
        assertEquals(5, visitor.alertsUnread)
        assertEquals(2, visitor.conversationsUnread)
    }

    @Test
    fun parsesGuestVisitorAndDataCsrfFallback() {
        val html = FixtureLoader.load("home_guest.html")
        val meta = parser.parsePageMeta(html)

        assertEquals("1735280111,guest_csrf_token", meta.csrfToken)
        assertFalse(meta.visitor.isLoggedIn)
        assertNull(meta.visitor.userId)
        assertNull(meta.visitor.username)
        assertEquals(0, meta.visitor.alertsUnread)
        assertEquals(0, meta.visitor.conversationsUnread)
    }

    @Test
    fun parsesCsrfFromInlineScriptFallback() {
        val html = """
            <html><body>
                <script>XF.extend(XF.config, { csrf: '1735289999,script_csrf' });</script>
            </body></html>
        """.trimIndent()
        val meta = parser.parsePageMeta(html)
        assertEquals("1735289999,script_csrf", meta.csrfToken)
        assertFalse(meta.visitor.isLoggedIn)
    }

    @Test
    fun parsesMultiPageAndSinglePagePagination() {
        val forumDoc = Jsoup.parse(FixtureLoader.load("forum_f17_threads.html"))
        val multi = parser.parsePagination(forumDoc)
        assertEquals(2, multi.currentPage)
        assertEquals(50, multi.totalPages)
        assertTrue(multi.hasPrev)
        assertTrue(multi.hasNext)

        val singleDoc = Jsoup.parse(FixtureLoader.load("thread_detail_guest_locked.html"))
        val single = parser.parsePagination(singleDoc)
        assertEquals(1, single.currentPage)
        assertEquals(1, single.totalPages)
        assertFalse(single.hasPrev)
        assertFalse(single.hasNext)
    }
}
