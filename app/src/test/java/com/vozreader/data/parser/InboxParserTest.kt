package com.vozreader.data.parser

import com.vozreader.domain.model.BbCodeBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxParserTest {

    private val parser = InboxParser(VisitorParser(), BbCodeParser())

    @Test
    fun parsesAlertsPageWithUnreadActorTargetAndMeta() {
        val html = FixtureLoader.load("alerts_page.html")
        val page = parser.parseAlerts(html, finalUrl = "https://voz.vn/account/alerts")

        assertEquals("1735281111,alerts_csrf", page.meta.csrfToken)
        assertEquals(1, page.meta.visitor.alertsUnread)
        assertEquals(2, page.alerts.size)

        val unread = page.alerts[0]
        assertEquals(9001L, unread.id)
        assertEquals("mech_lover", unread.actorName)
        assertEquals("https://voz.vn/data/avatars/s/0/555.jpg", unread.actorAvatarUrl)
        assertTrue(unread.summaryText.contains("quoted your post"))
        assertEquals("https://voz.vn/t/review-ban-phim-co.987654/post-50022", unread.targetUrl)
        assertEquals("5 phút trước", unread.timeText)
        assertTrue(unread.isUnread)

        val read = page.alerts[1]
        assertFalse(read.isUnread)
        assertEquals("keycap_fan", read.actorName)
    }

    @Test
    fun parsesConversationsListAndDetail() {
        val listHtml = FixtureLoader.load("conversations_list.html")
        val listPage = parser.parseConversations(listHtml)

        assertEquals(1, listPage.meta.visitor.conversationsUnread)
        assertEquals(1, listPage.pagination.currentPage)
        assertEquals(2, listPage.pagination.totalPages)
        assertEquals(1, listPage.conversations.size)

        val item = listPage.conversations[0]
        assertEquals(44001L, item.id)
        assertEquals("Trao đổi bộ keycap PBT", item.title)
        assertEquals("mech_lover", item.starterName)
        assertEquals(listOf("mech_lover", "vozer_pro"), item.participants)
        assertEquals("6", item.replyCountText)
        assertTrue(item.isUnread)

        val detailHtml = FixtureLoader.load("conversation_detail.html")
        val detailPage = parser.parseConversationDetail(detailHtml)

        assertEquals(44001L, detailPage.conversationId)
        assertEquals("Trao đổi bộ keycap PBT", detailPage.title)
        assertEquals(listOf("mech_lover", "vozer_pro"), detailPage.participants)
        assertEquals(1, detailPage.messages.size)
        assertEquals(8801L, detailPage.messages[0].id)
        assertEquals("mech_lover", detailPage.messages[0].author.username)
        assertEquals(
            "Bác còn bộ keycap màu retro không ạ?",
            (detailPage.messages[0].contentBlocks[0] as BbCodeBlock.TextBlock).plainText(),
        )
    }
}
