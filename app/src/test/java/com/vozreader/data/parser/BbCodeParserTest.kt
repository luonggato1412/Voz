package com.vozreader.data.parser

import com.vozreader.domain.model.BbCodeBlock
import com.vozreader.domain.model.InlineSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BbCodeParserTest {

    private val parser = BbCodeParser()

    @Test
    fun parsesNestedQuotesPreservingAuthorSourceAndIgnoringExpandLink() {
        val html = """
            <div class="bbWrapper">
                <blockquote class="bbCodeBlock bbCodeBlock--quote" data-quote="OuterUser" data-source="post: 200">
                    <div class="bbCodeBlock-title">
                        <a href="/goto/post?id=200" class="bbCodeBlock-sourceJump">OuterUser said:</a>
                    </div>
                    <div class="bbCodeBlock-content">
                        <div class="bbCodeBlock-expandContent">
                            <blockquote class="bbCodeBlock bbCodeBlock--quote" data-quote="InnerUser" data-source="post: 100">
                                <div class="bbCodeBlock-title">
                                    <a href="/goto/post?id=100" class="bbCodeBlock-sourceJump">InnerUser said:</a>
                                </div>
                                <div class="bbCodeBlock-content">
                                    <div class="bbCodeBlock-expandContent">Nội dung gốc cấp 2</div>
                                    <div class="bbCodeBlock-expandLink"><a>Click to expand...</a></div>
                                </div>
                            </blockquote>
                            Phản hồi cấp 1
                        </div>
                        <div class="bbCodeBlock-expandLink"><a>Click to expand...</a></div>
                    </div>
                </blockquote>
                Trả lời của mình
            </div>
        """.trimIndent()

        val blocks = parser.parseHtml(html)
        assertEquals(2, blocks.size)

        val outerQuote = blocks[0] as BbCodeBlock.QuoteBlock
        assertEquals("OuterUser", outerQuote.author)
        assertEquals(200L, outerQuote.sourcePostId)
        assertEquals("https://voz.vn/goto/post?id=200", outerQuote.sourceUrl)
        assertEquals(2, outerQuote.blocks.size)

        val innerQuote = outerQuote.blocks[0] as BbCodeBlock.QuoteBlock
        assertEquals("InnerUser", innerQuote.author)
        assertEquals(100L, innerQuote.sourcePostId)
        val innerText = (innerQuote.blocks[0] as BbCodeBlock.TextBlock).plainText()
        assertEquals("Nội dung gốc cấp 2", innerText)
        assertFalse(innerText.contains("Click to expand"))

        val outerReplyText = (outerQuote.blocks[1] as BbCodeBlock.TextBlock).plainText()
        assertEquals("Phản hồi cấp 1", outerReplyText)

        val topText = (blocks[1] as BbCodeBlock.TextBlock).plainText()
        assertEquals("Trả lời của mình", topText)
    }

    @Test
    fun parsesBlockSpoilerAndInlineSpoiler() {
        val html = """
            <div class="bbWrapper">
                Trước spoiler <span class="bbCodeInlineSpoiler">ẩn nội tuyến</span> sau spoiler.
                <div class="bbCodeSpoiler">
                    <button type="button" class="bbCodeSpoiler-button">
                        <span class="button-text"><span>Spoiler: <span class="bbCodeSpoiler-button-title">Kết quả</span></span></span>
                    </button>
                    <div class="bbCodeSpoiler-content">
                        <div class="bbCodeBlock bbCodeBlock--spoiler">
                            <div class="bbCodeBlock-content">Bí mật bên trong</div>
                        </div>
                    </div>
                </div>
            </div>
        """.trimIndent()

        val blocks = parser.parseHtml(html)
        val inlineSpoiler = blocks.filterIsInstance<BbCodeBlock.SpoilerBlock>().first { it.isInline }
        assertEquals("ẩn nội tuyến", (inlineSpoiler.blocks.first() as BbCodeBlock.TextBlock).plainText())

        val blockSpoiler = blocks.filterIsInstance<BbCodeBlock.SpoilerBlock>().first { !it.isInline }
        assertEquals("Kết quả", blockSpoiler.title)
        assertEquals("Bí mật bên trong", (blockSpoiler.blocks.first() as BbCodeBlock.TextBlock).plainText())
    }

    @Test
    fun parsesCodeBlockImagesImgurYouTubeAndInlineStyles() {
        val html = """
            <div class="bbWrapper">
                <b>Đậm</b> <i>Nghiêng</i> <u>Gạch chân</u> <s>Gạch ngang</s> <code>val x = 1</code>
                <img class="smilie" data-shortname=":brick:" alt=":brick:" src="/styles/smilies/brick.png" />
                <div class="bbCodeBlock bbCodeBlock--code">
                    <div class="bbCodeBlock-title">Kotlin:</div>
                    <div class="bbCodeBlock-content">
                        <pre><code class="language-kotlin">fun main() {
    println("voz")
}</code></pre>
                    </div>
                </div>
                <img class="bbImage" data-src="https://i.imgur.com/directPic.png" alt="Demo" />
                <a href="https://imgur.com/a/AbCdE99">https://imgur.com/a/AbCdE99</a>
                <a href="https://www.youtube.com/watch?v=dQw4w9WgXcQ">YouTube Video</a>
            </div>
        """.trimIndent()

        val blocks = parser.parseHtml(html)

        val textBlock = blocks[0] as BbCodeBlock.TextBlock
        assertTrue(textBlock.spans.any { it is InlineSpan.Text && it.bold && it.text.contains("Đậm") })
        assertTrue(textBlock.spans.any { it is InlineSpan.Text && it.italic && it.text.contains("Nghiêng") })
        assertTrue(textBlock.spans.any { it is InlineSpan.Text && it.underline && it.text.contains("Gạch chân") })
        assertTrue(textBlock.spans.any { it is InlineSpan.Text && it.strikethrough && it.text.contains("Gạch ngang") })
        assertTrue(textBlock.spans.any { it is InlineSpan.Text && it.code && it.text.contains("val x = 1") })
        val emoticon = textBlock.spans.filterIsInstance<InlineSpan.Emoticon>().single()
        assertEquals(":brick:", emoticon.code)
        assertEquals("https://voz.vn/styles/smilies/brick.png", emoticon.imageUrl)

        val codeBlock = blocks.filterIsInstance<BbCodeBlock.CodeBlock>().single()
        assertEquals("kotlin", codeBlock.language)
        assertTrue(codeBlock.code.contains("println(\"voz\")"))

        val imageBlock = blocks.filterIsInstance<BbCodeBlock.ImageBlock>().single()
        assertEquals("https://i.imgur.com/directPic.png", imageBlock.url)
        assertEquals("Demo", imageBlock.alt)

        val imgurBlock = blocks.filterIsInstance<BbCodeBlock.ImgurEmbedBlock>().single()
        assertEquals("AbCdE99", imgurBlock.albumId)
        assertTrue(imgurBlock.isAlbum)

        val ytBlock = blocks.filterIsInstance<BbCodeBlock.YouTubeEmbedBlock>().single()
        assertEquals("dQw4w9WgXcQ", ytBlock.videoId)
    }
}
