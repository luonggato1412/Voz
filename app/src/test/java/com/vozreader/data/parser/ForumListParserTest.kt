package com.vozreader.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForumListParserTest {

    private val visitorParser = VisitorParser()
    private val parser = ForumListParser(visitorParser)

    @Test
    fun parsesCategoriesForumsSubForumsStatsAndLastPost() {
        val html = FixtureLoader.load("home_logged_in.html")
        val page = parser.parse(html, finalUrl = "https://voz.vn/")

        assertTrue(page.meta.visitor.isLoggedIn)
        assertEquals(2, page.categories.size)

        val firstCategory = page.categories[0]
        assertEquals(1L, firstCategory.id)
        assertEquals("Đại sảnh", firstCategory.title)
        assertEquals(1, firstCategory.forums.size)

        val announcements = firstCategory.forums[0]
        assertEquals(2L, announcements.id)
        assertEquals("Thông báo", announcements.title)
        assertEquals("https://voz.vn/f/thong-bao.2/", announcements.url)
        assertEquals("128", announcements.threadCountText)
        assertEquals("4.5K", announcements.messageCountText)
        assertEquals("Nội quy diễn đàn theNEXTvoz", announcements.lastPostTitle)
        assertEquals("fRzzy", announcements.lastPostAuthor)
        assertEquals("Hôm qua lúc 20:00", announcements.lastPostTime)

        val entertainment = page.categories[1]
        assertEquals(16L, entertainment.id)
        assertEquals("Khu vui chơi giải trí", entertainment.title)

        val f17 = entertainment.forums[0]
        assertEquals(17L, f17.id)
        assertEquals("Chuyện trò linh tinh™", f17.title)
        assertEquals("245.1K", f17.threadCountText)
        assertEquals("12.8M", f17.messageCountText)
        assertEquals(2, f17.subForums.size)
        assertEquals(33L, f17.subForums[0].id)
        assertEquals("Điểm báo", f17.subForums[0].title)
        assertEquals("https://voz.vn/f/diem-bao.33/", f17.subForums[0].url)
        assertEquals(34L, f17.subForums[1].id)
        assertEquals("Ẩm thực - Du lịch", f17.subForums[1].title)
    }

    @Test
    fun parsesGuestHomepageCleanly() {
        val html = FixtureLoader.load("home_guest.html")
        val page = parser.parse(html)

        assertFalse(page.meta.visitor.isLoggedIn)
        assertEquals("1735280111,guest_csrf_token", page.meta.csrfToken)
        assertEquals(1, page.categories.size)
        assertEquals("Máy tính", page.categories[0].title)
        assertEquals(24L, page.categories[0].forums[0].id)
        assertEquals("Tư vấn cấu hình", page.categories[0].forums[0].title)
    }
}
