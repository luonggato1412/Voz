package com.vozreader.data.parser

import com.vozreader.domain.model.BbCodeBlock
import com.vozreader.domain.model.InlineSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadDetailParserTest {

    private val visitorParser = VisitorParser()
    private val bbCodeParser = BbCodeParser()
    private val parser = ThreadDetailParser(visitorParser, bbCodeParser)
    private val facade = VozHtmlParser(
        visitorParser = visitorParser,
        forumListParser = ForumListParser(visitorParser),
        threadListParser = ThreadListParser(visitorParser, ForumListParser(visitorParser)),
        threadDetailParser = parser,
        bbCodeParser = bbCodeParser,
    )

    @Test
    fun parsesRichThreadDetailWithOpNestedQuotesSpoilersImgurYoutubeAndPagination() {
        val html = FixtureLoader.load("thread_detail_rich.html")
        val finalUrl = "https://voz.vn/t/review-ban-phim-co.987654/page-2#post-50022"
        val page = facade.parseThreadDetail(html, finalUrl = finalUrl)

        assertEquals(987654L, page.threadId)
        assertEquals("Thảo luận", page.prefix)
        assertEquals("Review bàn phím cơ custom dưới 2 triệu năm 2026", page.title)
        assertEquals(17L, page.forumId)
        assertEquals("Chuyện trò linh tinh™", page.forumTitle)
        assertFalse(page.isLocked)
        assertTrue(page.isWatched)
        assertEquals(50022L, page.anchorPostId)
        assertEquals(2, page.pagination.currentPage)
        assertEquals(12, page.pagination.totalPages)
        assertEquals("1735280333,thread_csrf_xyz", page.meta.csrfToken)
        assertEquals(3, page.meta.visitor.alertsUnread)
        assertEquals(1, page.meta.visitor.conversationsUnread)

        assertEquals(3, page.posts.size)

        // Post #21 (OP)
        val post21 = page.posts[0]
        assertEquals(50021L, post21.id)
        assertEquals(21, post21.numberInThread)
        assertEquals("mech_lover", post21.author.username)
        assertEquals(555L, post21.author.userId)
        assertTrue(post21.author.isOp)
        assertFalse(post21.author.isStaff)
        assertEquals(1735270000L, post21.createdAtTimestamp)
        assertEquals("You, keycap_fan and 14 others", post21.reactionSummary)
        assertTrue(post21.isReacted)

        val firstTextBlock = post21.contentBlocks.filterIsInstance<BbCodeBlock.TextBlock>().first()
        assertTrue(firstTextBlock.spans.any { it is InlineSpan.Mention && it.userId == 12345L })
        assertTrue(firstTextBlock.spans.any { it is InlineSpan.Emoticon && it.code == ":adore:" })

        val spoilers = post21.contentBlocks.filterIsInstance<BbCodeBlock.SpoilerBlock>()
        assertEquals(2, spoilers.size)
        assertTrue(spoilers.any { it.isInline })
        assertTrue(spoilers.any { !it.isInline && it.title == "Cấu hình chi tiết" })

        val codeBlock = post21.contentBlocks.filterIsInstance<BbCodeBlock.CodeBlock>().single()
        assertEquals("json", codeBlock.language)
        assertTrue(codeBlock.code.contains("\"layout\": \"75%\""))

        val inlineImg = post21.contentBlocks.filterIsInstance<BbCodeBlock.ImageBlock>().single()
        assertEquals("https://i.imgur.com/sampleFull.jpg", inlineImg.url)
        assertEquals("https://i.imgur.com/sampleThumb.jpg", inlineImg.thumbnailUrl)

        assertEquals(1, post21.attachments.size)
        assertEquals("https://voz.vn/attachments/soundtest-jpg.777111/", post21.attachments[0].url)
        assertTrue(post21.attachments[0].isAttachment)

        assertEquals(1, post21.signatureBlocks.size)
        assertEquals(
            "Gõ phím mỗi ngày, vui vẻ cả tuần.",
            (post21.signatureBlocks[0] as BbCodeBlock.TextBlock).plainText(),
        )

        // Post #22 (Staff, 2-level nested quote, Imgur album, 2 YouTube embeds)
        val post22 = page.posts[1]
        assertEquals(50022L, post22.id)
        assertEquals(22, post22.numberInThread)
        assertFalse(post22.author.isOp)
        assertTrue(post22.author.isStaff)

        val outerQuote = post22.contentBlocks.filterIsInstance<BbCodeBlock.QuoteBlock>().single()
        assertEquals("mech_lover", outerQuote.author)
        assertEquals(50021L, outerQuote.sourcePostId)
        val innerQuote = outerQuote.blocks.filterIsInstance<BbCodeBlock.QuoteBlock>().single()
        assertEquals("old_member", innerQuote.author)
        assertEquals(50001L, innerQuote.sourcePostId)

        val imgurAlbum = post22.contentBlocks.filterIsInstance<BbCodeBlock.ImgurEmbedBlock>().single()
        assertEquals("XyZ1234", imgurAlbum.albumId)
        assertTrue(imgurAlbum.isAlbum)

        val youtubeEmbeds = post22.contentBlocks.filterIsInstance<BbCodeBlock.YouTubeEmbedBlock>()
        assertEquals(2, youtubeEmbeds.size)
        assertEquals("dQw4w9WgXcQ", youtubeEmbeds[0].videoId)
        assertEquals("9bZkp7q19f0", youtubeEmbeds[1].videoId)

        // Post #23 (List, HR, Video)
        val post23 = page.posts[2]
        assertEquals(50023L, post23.id)
        val listBlock = post23.contentBlocks.filterIsInstance<BbCodeBlock.ListBlock>().single()
        assertFalse(listBlock.ordered)
        assertEquals(2, listBlock.items.size)
        assertTrue(post23.contentBlocks.any { it is BbCodeBlock.HorizontalRuleBlock })
        val videoBlock = post23.contentBlocks.filterIsInstance<BbCodeBlock.VideoBlock>().single()
        assertEquals("https://voz.vn/data/video/clip.mp4", videoBlock.url)
        assertEquals("https://voz.vn/data/video/poster.jpg", videoBlock.posterUrl)
    }

    @Test
    fun parsesGuestLockedSinglePageThread() {
        val html = FixtureLoader.load("thread_detail_guest_locked.html")
        val page = parser.parse(html)

        assertFalse(page.meta.visitor.isLoggedIn)
        assertEquals("1735280444,guest_thread_csrf", page.meta.csrfToken)
        assertEquals(10001L, page.threadId)
        assertEquals("Thông báo", page.prefix)
        assertEquals("Nội quy box Chuyện trò linh tinh", page.title)
        assertTrue(page.isLocked)
        assertFalse(page.isWatched)
        assertEquals(1, page.pagination.currentPage)
        assertEquals(1, page.pagination.totalPages)
        assertEquals(1, page.posts.size)
        assertTrue(page.posts[0].author.isOp)
        assertTrue(page.posts[0].author.isStaff)
        assertEquals(1, page.posts[0].numberInThread)
    }
}
