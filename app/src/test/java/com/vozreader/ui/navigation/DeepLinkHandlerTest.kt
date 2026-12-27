package com.vozreader.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepLinkHandlerTest {

    @Test
    fun parsesThreadForumAndPostDeepLinks() {
        val threadTarget = DeepLinkHandler.parse("https://voz.vn/t/review-ban-phim-co.987654/page-3#post-50022")
        assertEquals(
            DeepLinkTarget.Thread(threadId = 987654L, page = 3, unread = false, postId = 50022L),
            threadTarget,
        )

        val unreadTarget = DeepLinkHandler.parse("https://voz.vn/t/987654/unread")
        assertTrue(unreadTarget is DeepLinkTarget.Thread && unreadTarget.unread && unreadTarget.threadId == 987654L)

        val forumTarget = DeepLinkHandler.parse("https://voz.vn/f/chuyen-tro-linh-tinh.17/page-2")
        assertEquals(DeepLinkTarget.Forum(forumId = 17L, page = 2), forumTarget)

        val postTarget = DeepLinkHandler.parse("https://voz.vn/p/50022/")
        assertEquals(DeepLinkTarget.PostRedirect(postId = 50022L), postTarget)
    }

    @Test
    fun ignoresNonVozUrls() {
        assertNull(DeepLinkHandler.parse("https://example.com/t/123/"))
        assertNull(DeepLinkHandler.parse("https://voz.vn/"))
        assertNull(DeepLinkHandler.parse(null))
    }
}
