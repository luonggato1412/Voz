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

    @Test
    fun parsesHeartAndBrickReactionsSummaryFragmentAndDetail() {
        val richHtml = FixtureLoader.load("thread_detail_rich.html")
        val page = facade.parseThreadDetail(richHtml)
        val post21 = page.posts[0]

        assertEquals(2, post21.reactions.size)
        assertEquals(com.vozreader.domain.model.VozReactionType.HEART, post21.reactions[0].type)
        assertEquals(1, post21.reactions[0].id)
        assertEquals("Ưng", post21.reactions[0].label)
        assertEquals(null, post21.reactions[0].imageUrl)
        assertEquals(com.vozreader.domain.model.VozReactionType.BRICK, post21.reactions[1].type)
        assertEquals(2, post21.reactions[1].id)
        assertEquals("Gạch", post21.reactions[1].label)
        assertEquals("https://voz.vn/posts/50021/reactions", post21.reactionsUrl)
        assertEquals("https://voz.vn/p/50021/react", post21.reactUrl)
        assertEquals(1, post21.myReactionId)

        // Fragment returned by /p/{id}/react
        val fragment = """
            <div class="reactionsBar is-active">
                <ul class="reactionSummary">
                    <li><span class="reaction reaction--small reaction--2"><img src="data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7" class="reaction-sprite" alt="Gạch" /></span></li>
                </ul>
                <a class="reactionsBar-link" href="/p/50021/reactions">tungtukuvavivo</a>
            </div>
        """.trimIndent()
        val (summary, parsedReactions) = facade.parseReactionsBarFragment(fragment)
        assertEquals("tungtukuvavivo", summary)
        assertEquals(1, parsedReactions.size)
        assertEquals(com.vozreader.domain.model.VozReactionType.BRICK, parsedReactions[0].type)

        // Detail page /p/{id}/reactions
        val detailHtml = """
            <html><body>
                <div class="tabs">
                    <a class="tabs-tab" href="/p/50021/reactions?reaction_id=0">Tất cả (11)</a>
                    <a class="tabs-tab" href="/p/50021/reactions?reaction_id=1"><span class="reaction reaction--1"><img alt="Ưng" class="reaction-sprite" /></span> Ưng (8)</a>
                    <a class="tabs-tab" href="/p/50021/reactions?reaction_id=2"><span class="reaction reaction--2"><img alt="Gạch" class="reaction-sprite" /></span> Gạch (3)</a>
                </div>
                <ol class="block-body">
                    <li class="block-row">
                        <a class="username" data-user-id="101" href="/u/azuree.101/">azuree.mizu</a>
                        <span class="reaction reaction--1" data-reaction-id="1"><img alt="Ưng" class="reaction-sprite" /></span>
                    </li>
                    <li class="block-row">
                        <a class="username" data-user-id="202" href="/u/tung.202/">tungtukuvavivo</a>
                        <span class="reaction reaction--2" data-reaction-id="2"><img alt="Gạch" class="reaction-sprite" /></span>
                    </li>
                </ol>
            </body></html>
        """.trimIndent()
        val detail = facade.parseReactionsDetail(detailHtml)
        assertEquals(8, detail.countsByType[com.vozreader.domain.model.VozReactionType.HEART])
        assertEquals(3, detail.countsByType[com.vozreader.domain.model.VozReactionType.BRICK])
        assertEquals(2, detail.users.size)
        assertEquals("azuree.mizu", detail.users[0].username)
        assertEquals(com.vozreader.domain.model.VozReactionType.HEART, detail.users[0].reaction.type)
        assertEquals("tungtukuvavivo", detail.users[1].username)
        assertEquals(com.vozreader.domain.model.VozReactionType.BRICK, detail.users[1].reaction.type)
    }
}
