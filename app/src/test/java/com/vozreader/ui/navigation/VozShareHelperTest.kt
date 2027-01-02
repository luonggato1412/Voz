package com.vozreader.ui.navigation

import com.vozreader.domain.model.BbCodeBlock
import com.vozreader.domain.model.InlineSpan
import com.vozreader.domain.model.Post
import com.vozreader.domain.model.PostAuthor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VozShareHelperTest {

    @Test
    fun buildThreadAndPostUrls_followCanonicalVozPaths() {
        assertEquals("https://voz.vn/t/123456/", VozShareHelper.buildThreadUrl(123456L, page = 1))
        assertEquals("https://voz.vn/t/123456/page-5", VozShareHelper.buildThreadUrl(123456L, page = 5))
        assertEquals("https://voz.vn/p/987654/", VozShareHelper.buildPostUrl(987654L))
    }

    @Test
    fun buildThreadShareText_includesTitleAndUrl() {
        assertEquals(
            "Điểm báo hôm nay\nhttps://voz.vn/t/42/page-3",
            VozShareHelper.buildThreadShareText("  Điểm báo hôm nay  ", threadId = 42L, page = 3),
        )
        assertEquals(
            "https://voz.vn/t/42/",
            VozShareHelper.buildThreadShareText("   ", threadId = 42L, page = 1),
        )
    }

    @Test
    fun extractPlainText_formatsBlocksAndRespectsIncludeQuotesFlag() {
        val blocks = listOf(
            BbCodeBlock.QuoteBlock(
                author = "OldUser",
                blocks = listOf(
                    BbCodeBlock.TextBlock(listOf(InlineSpan.Text("Trích dẫn cũ"))),
                ),
            ),
            BbCodeBlock.TextBlock(listOf(InlineSpan.Text("Nội dung chính của bài viết."))),
            BbCodeBlock.ListBlock(
                ordered = true,
                items = listOf(
                    listOf(BbCodeBlock.TextBlock(listOf(InlineSpan.Text("Mục một")))),
                    listOf(BbCodeBlock.TextBlock(listOf(InlineSpan.Text("Mục hai")))),
                ),
            ),
            BbCodeBlock.CodeBlock(language = "kotlin", code = "val x = 42"),
            BbCodeBlock.LinkCardBlock(url = "https://vnexpress.net/bai-bao", title = "Tin nóng"),
        )

        val withoutQuotes = VozShareHelper.extractPlainText(blocks, includeQuotes = false)
        assertFalse(withoutQuotes.contains("Trích dẫn cũ"))
        assertTrue(withoutQuotes.contains("Nội dung chính của bài viết."))
        assertTrue(withoutQuotes.contains("1. Mục một\n2. Mục hai"))
        assertTrue(withoutQuotes.contains("val x = 42"))
        assertTrue(withoutQuotes.contains("Tin nóng (https://vnexpress.net/bai-bao)"))

        val withQuotes = VozShareHelper.extractPlainText(blocks, includeQuotes = true)
        assertTrue(withQuotes.contains("> OldUser viết:"))
        assertTrue(withQuotes.contains("> Trích dẫn cũ"))
    }

    @Test
    fun buildPostShareText_formatsAuthorPostNumberSnippetAndLink() {
        val post = Post(
            id = 555L,
            numberInThread = 18,
            author = PostAuthor(userId = 7L, username = "vozer_pro"),
            contentBlocks = listOf(
                BbCodeBlock.TextBlock(listOf(InlineSpan.Text("Đánh giá rất chi tiết và hữu ích."))),
            ),
        )

        val shared = VozShareHelper.buildPostShareText(post, threadTitle = "Review màn hình 4K")
        assertEquals(
            "Review màn hình 4K — vozer_pro (#18)\nĐánh giá rất chi tiết và hữu ích.\nhttps://voz.vn/p/555/",
            shared,
        )
    }
}
