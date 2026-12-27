package com.vozreader.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadListParserTest {

    private val visitorParser = VisitorParser()
    private val forumListParser = ForumListParser(visitorParser)
    private val parser = ThreadListParser(visitorParser, forumListParser)

    @Test
    fun parsesStickyLockedNormalThreadsSubForumsAndPagination() {
        val html = FixtureLoader.load("forum_f17_threads.html")
        val page = parser.parse(html, finalUrl = "https://voz.vn/f/chuyen-tro-linh-tinh.17/page-2")

        assertEquals(17L, page.forumId)
        assertEquals("Chuyện trò linh tinh™", page.forumTitle)
        assertEquals(2, page.pagination.currentPage)
        assertEquals(50, page.pagination.totalPages)
        assertTrue(page.pagination.hasPrev)
        assertTrue(page.pagination.hasNext)
        assertEquals(1, page.meta.visitor.alertsUnread)
        assertEquals(0, page.meta.visitor.conversationsUnread)

        // Sub-forum inside box
        assertEquals(1, page.subForums.size)
        assertEquals(33L, page.subForums[0].id)
        assertEquals("Điểm báo", page.subForums[0].title)

        // Sticky & locked thread
        assertEquals(1, page.stickyThreads.size)
        val sticky = page.stickyThreads[0]
        assertEquals(10001L, sticky.id)
        assertEquals("Thông báo", sticky.prefix)
        assertEquals("Nội quy box Chuyện trò linh tinh (đọc kỹ trước khi post)", sticky.title)
        assertEquals("AdminVoz", sticky.authorName)
        assertEquals(1L, sticky.authorId)
        assertTrue(sticky.isSticky)
        assertTrue(sticky.isLocked)
        assertFalse(sticky.isUnread)
        assertEquals("0", sticky.replyCountText)
        assertEquals("150K", sticky.viewCountText)
        assertEquals(1, sticky.lastPage)

        // Normal threads
        assertEquals(2, page.normalThreads.size)

        val watchedThread = page.normalThreads[0]
        assertEquals(987654L, watchedThread.id)
        assertEquals("Thảo luận", watchedThread.prefix)
        assertEquals("Review bàn phím cơ custom dưới 2 triệu năm 2026", watchedThread.title)
        assertEquals("https://voz.vn/t/review-ban-phim-co.987654/unread", watchedThread.url)
        assertEquals("mech_lover", watchedThread.authorName)
        assertEquals(555L, watchedThread.authorId)
        assertEquals("https://voz.vn/data/avatars/s/0/555.jpg", watchedThread.authorAvatarUrl)
        assertFalse(watchedThread.isSticky)
        assertFalse(watchedThread.isLocked)
        assertTrue(watchedThread.isWatched)
        assertTrue(watchedThread.isStarred)
        assertTrue(watchedThread.isUnread)
        assertEquals(12, watchedThread.lastPage)
        assertEquals("234", watchedThread.replyCountText)
        assertEquals("12K", watchedThread.viewCountText)
        assertEquals("5 phút trước", watchedThread.lastPostTime)
        assertEquals("keycap_fan", watchedThread.lastPostAuthor)

        val plainThread = page.normalThreads[1]
        assertEquals(987700L, plainThread.id)
        assertNull(plainThread.prefix)
        assertEquals("Góc làm việc tại nhà mùa mưa", plainThread.title)
        assertFalse(plainThread.isUnread)
        assertEquals(1, plainThread.lastPage)
    }

    @Test
    fun parsesWhatsNewPostsWithPerItemForumInfoAndNextPageUrl() {
        val html = FixtureLoader.load("whats_new_posts.html")
        val page = parser.parse(html, finalUrl = "https://voz.vn/whats-new/posts/991122/")

        assertNull(page.forumId)
        assertEquals("New posts", page.forumTitle)
        assertEquals(1, page.pagination.currentPage)
        assertEquals(10, page.pagination.totalPages)
        assertEquals("https://voz.vn/whats-new/posts/991122/page-2", page.pagination.nextPageUrl)
        assertNull(page.pagination.prevPageUrl)

        assertEquals(2, page.normalThreads.size)

        val first = page.normalThreads[0]
        assertEquals(777001L, first.id)
        assertEquals(24L, first.forumId)
        assertEquals("Tư vấn cấu hình", first.forumName)
        assertEquals("Tư vấn", first.prefix)
        assertTrue(first.isUnread)

        val second = page.normalThreads[1]
        assertEquals(777002L, second.id)
        assertEquals(34L, second.forumId)
        assertEquals("Ẩm thực - Du lịch", second.forumName)
    }
}
