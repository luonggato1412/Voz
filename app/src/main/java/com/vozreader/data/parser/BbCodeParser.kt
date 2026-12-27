package com.vozreader.data.parser

import com.vozreader.domain.model.BbCodeBlock
import com.vozreader.domain.model.InlineSpan
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Recursive XenForo 2 `.bbWrapper` DOM parser producing structured [BbCodeBlock] elements.
 *
 * Supports:
 * - Nested quotes (`blockquote.bbCodeBlock--quote`)
 * - Block spoilers (`div.bbCodeSpoiler`, `div.bbCodeBlock--spoiler`) & inline spoilers (`span.bbCodeInlineSpoiler`)
 * - Code blocks (`div.bbCodeBlock--code`, `<pre><code>`)
 * - Images (`img.bbImage`, `.lbContainer`, lazy `data-src`) & emoticons (`img.smilie`, `[data-shortname]`)
 * - Imgur album/gallery links & embeds (`imgur.com/a/...`, `imgur.com/gallery/...`, s9e Imgur embeds)
 * - YouTube embeds (`data-s9e-mediaembed="youtube"`, `iframe`) & direct links (`youtube.com`, `youtu.be`)
 * - Native `<video>` tags, ordered/unordered lists, `<hr>`, unfurl link cards, mentions, and inline formatting.
 */
@Singleton
class BbCodeParser @Inject constructor() {

    private data class InlineStyle(
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val strikethrough: Boolean = false,
        val code: Boolean = false,
        val colorHex: String? = null,
    )

    fun parseHtml(htmlFragment: String): List<BbCodeBlock> {
        if (htmlFragment.isBlank()) return emptyList()
        val body = Jsoup.parseBodyFragment(htmlFragment).body()
        val wrapper = body.selectFirst(".bbWrapper") ?: body
        return parseElement(wrapper)
    }

    fun parseElement(root: Element?): List<BbCodeBlock> {
        if (root == null) return emptyList()
        val blocks = mutableListOf<BbCodeBlock>()
        val inlineBuffer = mutableListOf<InlineSpan>()

        fun flushInline() {
            val cleaned = trimInlineSpans(inlineBuffer)
            if (cleaned.isNotEmpty()) {
                blocks += BbCodeBlock.TextBlock(cleaned)
            }
            inlineBuffer.clear()
        }

        fun visitNode(node: Node, style: InlineStyle) {
            fun traverseChildren(parent: Element, childStyle: InlineStyle) {
                for (child in parent.childNodes()) {
                    visitNode(child, childStyle)
                }
            }

            when (node) {
                is TextNode -> {
                    val text = normalizeText(node.wholeText)
                    if (text.isNotEmpty()) {
                        appendTextSpan(inlineBuffer, text, style)
                    }
                }

                is Element -> {
                    if (shouldIgnoreElement(node)) return

                    // 1. Quotes (supports arbitrary nesting)
                    if (isQuoteElement(node)) {
                        flushInline()
                        blocks += parseQuote(node)
                        return
                    }

                    // 2. Spoilers (block & inline)
                    if (isBlockSpoiler(node)) {
                        flushInline()
                        blocks += parseBlockSpoiler(node)
                        return
                    }
                    if (node.hasClass("bbCodeInlineSpoiler")) {
                        flushInline()
                        blocks += BbCodeBlock.SpoilerBlock(
                            title = null,
                            isInline = true,
                            blocks = parseElement(node),
                        )
                        return
                    }

                    // 3. Code blocks
                    if (isCodeBlock(node)) {
                        flushInline()
                        parseCodeBlock(node)?.let { blocks += it }
                        return
                    }

                    // 4. Unfurl link cards (detects Imgur & YouTube too)
                    if (node.hasClass("bbCodeBlock--unfurl")) {
                        flushInline()
                        parseUnfurlCard(node)?.let { blocks += it }
                        return
                    }

                    // 5. XenForo s9e MediaEmbed (YouTube / Imgur / generic iframe)
                    if (node.hasAttr("data-s9e-mediaembed")) {
                        flushInline()
                        parseMediaEmbed(node)?.let { blocks += it }
                        return
                    }

                    // 6. Standard iframe (YouTube / Imgur)
                    if (node.tagName().equals("iframe", ignoreCase = true)) {
                        flushInline()
                        parseIframe(node)?.let { blocks += it }
                        return
                    }

                    // 7. Native HTML5 video
                    if (node.tagName().equals("video", ignoreCase = true)) {
                        flushInline()
                        parseVideo(node)?.let { blocks += it }
                        return
                    }

                    // 8. Lists
                    if (node.tagName().equals("ul", ignoreCase = true) ||
                        node.tagName().equals("ol", ignoreCase = true)
                    ) {
                        flushInline()
                        val items = node.children()
                            .filter { it.tagName().equals("li", ignoreCase = true) }
                            .map { parseElement(it) }
                            .filter { it.isNotEmpty() }
                        if (items.isNotEmpty()) {
                            blocks += BbCodeBlock.ListBlock(
                                ordered = node.tagName().equals("ol", ignoreCase = true),
                                items = items,
                            )
                        }
                        return
                    }

                    // 9. Horizontal rule
                    if (node.tagName().equals("hr", ignoreCase = true)) {
                        flushInline()
                        blocks += BbCodeBlock.HorizontalRuleBlock
                        return
                    }

                    // 10. Images & Lightbox wrappers vs Emoticons
                    if (node.tagName().equals("img", ignoreCase = true)) {
                        if (isEmoticon(node)) {
                            inlineBuffer += parseEmoticon(node)
                        } else {
                            flushInline()
                            parseImage(node)?.let { blocks += it }
                        }
                        return
                    }

                    if (isImageContainer(node)) {
                        flushInline()
                        parseImageContainer(node)?.let { blocks += it }
                        return
                    }

                    // 11. Anchor links (Mentions, Lightbox image links, Imgur/YouTube embeds, normal links)
                    if (node.tagName().equals("a", ignoreCase = true)) {
                        handleAnchor(node, blocks, inlineBuffer, ::flushInline)
                        return
                    }

                    // 12. Line breaks & structural wrappers
                    when (node.tagName().lowercase()) {
                        "br" -> inlineBuffer += InlineSpan.LineBreak
                        "b", "strong" -> traverseChildren(node, style.copy(bold = true))
                        "i", "em" -> traverseChildren(node, style.copy(italic = true))
                        "u" -> traverseChildren(node, style.copy(underline = true))
                        "s", "del", "strike" -> traverseChildren(node, style.copy(strikethrough = true))
                        "code" -> traverseChildren(node, style.copy(code = true))
                        "span" -> {
                            val color = extractColorFromStyle(node.attr("style"))
                            traverseChildren(node, style.copy(colorHex = color ?: style.colorHex))
                        }
                        "p", "div", "section", "article", "h1", "h2", "h3", "h4", "h5", "h6" -> {
                            val hasContentBefore = inlineBuffer.isNotEmpty()
                            if (hasContentBefore && inlineBuffer.lastOrNull() != InlineSpan.LineBreak) {
                                inlineBuffer += InlineSpan.LineBreak
                            }
                            traverseChildren(node, style)
                            if (inlineBuffer.isNotEmpty() && inlineBuffer.lastOrNull() != InlineSpan.LineBreak) {
                                inlineBuffer += InlineSpan.LineBreak
                            }
                        }
                        else -> traverseChildren(node, style)
                    }
                }
            }
        }

        for (child in root.childNodes()) {
            visitNode(child, InlineStyle())
        }
        flushInline()
        return blocks
    }

    private fun shouldIgnoreElement(element: Element): Boolean {
        val tag = element.tagName().lowercase()
        if (tag in IGNORED_TAGS) return true
        if (element.hasClass("bbCodeBlock-expandLink") || element.hasClass("js-expandLink")) return true
        return false
    }

    private fun isQuoteElement(element: Element): Boolean =
        element.hasClass("bbCodeBlock--quote") ||
            (element.tagName().equals("blockquote", ignoreCase = true) && element.hasClass("bbCodeBlock"))

    private fun parseQuote(quoteElement: Element): BbCodeBlock.QuoteBlock {
        val rawQuoteAttr = quoteElement.attr("data-quote").trim().takeIf { it.isNotEmpty() }
        val titleLink = quoteElement.selectFirst("> .bbCodeBlock-title a")
        val titleText = quoteElement.selectFirst("> .bbCodeBlock-title")?.text()?.trim()

        val author = rawQuoteAttr
            ?: titleLink?.text()?.let(::cleanQuoteAuthor)
            ?: titleText?.let(::cleanQuoteAuthor)

        val sourceUrl = XenForoUrlResolver.resolveUrl(titleLink?.attr("href"))
        val sourcePostId = XenForoUrlResolver.extractPostId(quoteElement.attr("data-source"))
            ?: XenForoUrlResolver.extractPostId(sourceUrl)

        val contentRoot = quoteElement.selectFirst("> .bbCodeBlock-content > .bbCodeBlock-expandContent")
            ?: quoteElement.selectFirst("> .bbCodeBlock-content")
            ?: quoteElement

        val nestedBlocks = parseElement(contentRoot)

        return BbCodeBlock.QuoteBlock(
            author = author,
            sourcePostId = sourcePostId,
            sourceUrl = sourceUrl,
            blocks = nestedBlocks,
        )
    }

    private fun cleanQuoteAuthor(raw: String): String? {
        val cleaned = raw
            .replace(QUOTE_SUFFIX_REGEX, "")
            .trim()
        return cleaned.takeIf { it.isNotEmpty() }
    }

    private fun isBlockSpoiler(element: Element): Boolean =
        element.hasClass("bbCodeSpoiler") || element.hasClass("bbCodeBlock--spoiler")

    private fun parseBlockSpoiler(element: Element): BbCodeBlock.SpoilerBlock {
        val customTitle = element.selectFirst(".bbCodeSpoiler-button-title")
            ?.text()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: element.selectFirst("> .bbCodeBlock-title")
                ?.text()
                ?.trim()
                ?.removePrefix("Spoiler:")
                ?.removePrefix("Spoiler")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

        // Avoid double-wrapping when XenForo 2.2 nests `.bbCodeBlock--spoiler` inside `.bbCodeSpoiler-content`
        val contentRoot = element.selectFirst("> .bbCodeSpoiler-content > .bbCodeBlock--spoiler > .bbCodeBlock-content")
            ?: element.selectFirst("> .bbCodeSpoiler-content")
            ?: element.selectFirst("> .bbCodeBlock-content")
            ?: element

        return BbCodeBlock.SpoilerBlock(
            title = customTitle,
            isInline = false,
            blocks = parseElement(contentRoot),
        )
    }

    private fun isCodeBlock(element: Element): Boolean =
        element.hasClass("bbCodeBlock--code") || element.tagName().equals("pre", ignoreCase = true)

    private fun parseCodeBlock(element: Element): BbCodeBlock.CodeBlock? {
        val codeEl = element.selectFirst("pre > code")
            ?: element.selectFirst("code")
            ?: element.selectFirst("pre")
            ?: element

        val rawCode = codeEl.wholeText().trim('\r', '\n')
        if (rawCode.isEmpty()) return null

        val langFromClass = codeEl.classNames()
            .firstOrNull { it.startsWith("language-") }
            ?.removePrefix("language-")
            ?.takeIf { it.isNotBlank() && !it.equals("generic", ignoreCase = true) }

        val langFromTitle = element.selectFirst(".bbCodeBlock-title")
            ?.text()
            ?.trim()
            ?.removeSuffix(":")
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("Code", ignoreCase = true) }

        return BbCodeBlock.CodeBlock(
            language = langFromClass ?: langFromTitle,
            code = rawCode,
        )
    }

    private fun parseUnfurlCard(element: Element): BbCodeBlock? {
        val url = XenForoUrlResolver.resolveUrl(
            element.attr("data-url").ifBlank { element.selectFirst("a[href]")?.attr("href") },
        ) ?: return null

        XenForoUrlResolver.extractImgurEmbed(url)?.let { (albumId, isAlbum) ->
            return BbCodeBlock.ImgurEmbedBlock(albumId = albumId, url = url, isAlbum = isAlbum)
        }
        XenForoUrlResolver.extractYouTubeVideoId(url)?.let { videoId ->
            return BbCodeBlock.YouTubeEmbedBlock(videoId = videoId, url = url)
        }

        val title = element.selectFirst(".contentRow-header a, .contentRow-header")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        val description = element.selectFirst(".contentRow-snippet")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        val thumb = element.selectFirst(".contentRow-figure img")?.let { img ->
            XenForoUrlResolver.resolveUrl(img.attr("data-src").ifBlank { img.attr("src") })
        }

        return BbCodeBlock.LinkCardBlock(
            url = url,
            title = title,
            description = description,
            thumbnailUrl = thumb,
        )
    }

    private fun parseMediaEmbed(element: Element): BbCodeBlock? {
        val provider = element.attr("data-s9e-mediaembed").lowercase()
        val iframe = element.selectFirst("iframe")
        val iframeSrc = XenForoUrlResolver.resolveUrl(
            iframe?.attr("src")?.ifBlank { iframe.attr("data-src") },
        )
        val fallbackUrl = iframeSrc ?: XenForoUrlResolver.resolveUrl(element.selectFirst("a[href]")?.attr("href"))

        return when (provider) {
            "youtube" -> {
                val videoId = XenForoUrlResolver.extractYouTubeVideoId(fallbackUrl) ?: return null
                BbCodeBlock.YouTubeEmbedBlock(
                    videoId = videoId,
                    url = "https://www.youtube.com/watch?v=$videoId",
                )
            }
            "imgur" -> {
                val url = fallbackUrl ?: return null
                val (albumId, isAlbum) = XenForoUrlResolver.extractImgurEmbed(url) ?: (null to false)
                BbCodeBlock.ImgurEmbedBlock(albumId = albumId, url = url, isAlbum = isAlbum)
            }
            else -> iframe?.let(::parseIframe)
        }
    }

    private fun parseIframe(iframe: Element): BbCodeBlock? {
        val src = XenForoUrlResolver.resolveUrl(
            iframe.attr("src").ifBlank { iframe.attr("data-src") },
        ) ?: return null

        XenForoUrlResolver.extractYouTubeVideoId(src)?.let { videoId ->
            return BbCodeBlock.YouTubeEmbedBlock(
                videoId = videoId,
                url = "https://www.youtube.com/watch?v=$videoId",
            )
        }
        XenForoUrlResolver.extractImgurEmbed(src)?.let { (albumId, isAlbum) ->
            return BbCodeBlock.ImgurEmbedBlock(albumId = albumId, url = src, isAlbum = isAlbum)
        }
        return BbCodeBlock.LinkCardBlock(url = src, title = iframe.attr("title").takeIf { it.isNotBlank() })
    }

    private fun parseVideo(video: Element): BbCodeBlock.VideoBlock? {
        val sourceUrl = XenForoUrlResolver.resolveUrl(
            video.selectFirst("source[src]")?.attr("src")
                ?.ifBlank { video.attr("src") }
                ?: video.attr("src"),
        ) ?: return null
        val posterUrl = XenForoUrlResolver.resolveUrl(video.attr("poster"))
        return BbCodeBlock.VideoBlock(url = sourceUrl, posterUrl = posterUrl)
    }

    private fun isEmoticon(img: Element): Boolean {
        if (img.hasClass("smilie") || img.hasAttr("data-shortname")) return true
        val src = img.attr("src").lowercase()
        return src.contains("/smilies/") || src.contains("/emoticons/") || src.contains("cdn.jsdelivr.net/joypixels")
    }

    private fun parseEmoticon(img: Element): InlineSpan.Emoticon {
        val code = img.attr("data-shortname").trim().takeIf { it.isNotEmpty() }
            ?: img.attr("alt").trim().takeIf { it.isNotEmpty() }
        val alt = img.attr("alt").trim().takeIf { it.isNotEmpty() }
            ?: img.attr("title").trim().takeIf { it.isNotEmpty() }
        val imageUrl = XenForoUrlResolver.resolveUrl(
            img.attr("data-src").ifBlank { img.attr("src") },
        )
        return InlineSpan.Emoticon(code = code, alt = alt, imageUrl = imageUrl)
    }

    private fun parseImage(img: Element, linkHref: String? = null): BbCodeBlock.ImageBlock? {
        val primaryUrl = XenForoUrlResolver.resolveUrl(
            img.attr("data-url")
                .ifBlank { linkHref.orEmpty() }
                .ifBlank { img.attr("data-src") }
                .ifBlank { img.attr("src") },
        ) ?: return null

        val thumbUrl = XenForoUrlResolver.resolveUrl(
            img.attr("data-src").ifBlank { img.attr("src") },
        )?.takeIf { it != primaryUrl }

        val alt = img.attr("alt").trim().takeIf { it.isNotEmpty() }
            ?: img.attr("title").trim().takeIf { it.isNotEmpty() }

        return BbCodeBlock.ImageBlock(
            url = primaryUrl,
            thumbnailUrl = thumbUrl,
            alt = alt,
            isAttachment = primaryUrl.contains("/attachments/", ignoreCase = true),
        )
    }

    private fun isImageContainer(element: Element): Boolean {
        if (element.hasClass("bbImageWrapper") || element.hasClass("lbContainer")) {
            return element.selectFirst("img") != null
        }
        return false
    }

    private fun parseImageContainer(container: Element): BbCodeBlock.ImageBlock? {
        val img = container.selectFirst("img") ?: return null
        if (isEmoticon(img)) return null
        val linkHref = container.attr("data-src")
            .ifBlank { container.selectFirst("a[href]")?.attr("href").orEmpty() }
            .takeIf { it.isNotBlank() }
        return parseImage(img, linkHref = linkHref)
    }

    private fun handleAnchor(
        anchor: Element,
        blocks: MutableList<BbCodeBlock>,
        inlineBuffer: MutableList<InlineSpan>,
        flushInline: () -> Unit,
    ) {
        val href = XenForoUrlResolver.resolveUrl(anchor.attr("href"))

        // Lightbox or image-only anchor `<a href="full.jpg"><img src="thumb.jpg"/></a>`
        val innerImg = anchor.selectFirst("img")
        if (innerImg != null && !isEmoticon(innerImg) && anchor.text().isBlank()) {
            flushInline()
            parseImage(innerImg, linkHref = href)?.let { blocks += it }
            return
        }

        // User @mention
        if (anchor.hasClass("username") || anchor.hasAttr("data-user-id")) {
            val username = anchor.text().trim()
            if (username.isNotEmpty()) {
                val userId = anchor.attr("data-user-id").toLongOrNull()
                    ?: XenForoUrlResolver.extractUserId(href)
                inlineBuffer += InlineSpan.Mention(
                    username = username,
                    userId = userId,
                    url = href,
                )
            }
            return
        }

        // Direct Imgur album / YouTube links -> promote to rich embed blocks
        if (href != null) {
            XenForoUrlResolver.extractImgurEmbed(href)?.let { (albumId, isAlbum) ->
                flushInline()
                blocks += BbCodeBlock.ImgurEmbedBlock(albumId = albumId, url = href, isAlbum = isAlbum)
                return
            }
            XenForoUrlResolver.extractYouTubeVideoId(href)?.let { videoId ->
                flushInline()
                blocks += BbCodeBlock.YouTubeEmbedBlock(
                    videoId = videoId,
                    url = "https://www.youtube.com/watch?v=$videoId",
                )
                return
            }
        }

        val linkText = anchor.text().trim().ifEmpty { href.orEmpty() }
        if (href != null && linkText.isNotEmpty()) {
            inlineBuffer += InlineSpan.Link(text = linkText, url = href)
        } else if (linkText.isNotEmpty()) {
            appendTextSpan(inlineBuffer, linkText, InlineStyle())
        }
    }

    private fun normalizeText(raw: String): String {
        if (raw.isEmpty()) return ""
        val collapsed = raw.replace(WHITESPACE_REGEX, " ")
        return if (collapsed == " ") " " else collapsed
    }

    private fun appendTextSpan(buffer: MutableList<InlineSpan>, text: String, style: InlineStyle) {
        if (text == " " && (buffer.isEmpty() || buffer.last() == InlineSpan.LineBreak)) {
            return
        }
        val previous = buffer.lastOrNull() as? InlineSpan.Text
        if (previous != null &&
            previous.bold == style.bold &&
            previous.italic == style.italic &&
            previous.underline == style.underline &&
            previous.strikethrough == style.strikethrough &&
            previous.code == style.code &&
            previous.colorHex == style.colorHex
        ) {
            val merged = (previous.text + text).replace(MULTI_SPACE_REGEX, " ")
            buffer[buffer.lastIndex] = previous.copy(text = merged)
        } else {
            buffer += InlineSpan.Text(
                text = text,
                bold = style.bold,
                italic = style.italic,
                underline = style.underline,
                strikethrough = style.strikethrough,
                code = style.code,
                colorHex = style.colorHex,
            )
        }
    }

    private fun trimInlineSpans(spans: List<InlineSpan>): List<InlineSpan> {
        if (spans.isEmpty()) return emptyList()
        val result = spans.toMutableList()

        // Strip leading line breaks and blank text spans
        while (result.isNotEmpty()) {
            val first = result.first()
            if (first == InlineSpan.LineBreak) {
                result.removeAt(0)
            } else if (first is InlineSpan.Text) {
                val trimmed = first.text.trimStart()
                if (trimmed.isEmpty()) {
                    result.removeAt(0)
                } else {
                    result[0] = first.copy(text = trimmed)
                    break
                }
            } else {
                break
            }
        }

        // Strip trailing line breaks and blank text spans
        while (result.isNotEmpty()) {
            val last = result.last()
            if (last == InlineSpan.LineBreak) {
                result.removeAt(result.lastIndex)
            } else if (last is InlineSpan.Text) {
                val trimmed = last.text.trimEnd()
                if (trimmed.isEmpty()) {
                    result.removeAt(result.lastIndex)
                } else {
                    result[result.lastIndex] = last.copy(text = trimmed)
                    break
                }
            } else {
                break
            }
        }

        return result
    }

    private fun extractColorFromStyle(styleAttr: String): String? {
        if (styleAttr.isBlank()) return null
        return COLOR_STYLE_REGEX.find(styleAttr)?.groupValues?.getOrNull(1)?.trim()
    }

    private companion object {
        val IGNORED_TAGS = setOf("script", "style", "noscript", "svg")
        val WHITESPACE_REGEX = Regex("""[\r\n\t ]+""")
        val MULTI_SPACE_REGEX = Regex(""" {2,}""")
        val QUOTE_SUFFIX_REGEX = Regex("""\s*(?:said|đã nói|wrote)\s*:?\s*$""", RegexOption.IGNORE_CASE)
        val COLOR_STYLE_REGEX = Regex("""(?:^|;)\s*color\s*:\s*([^;]+)""", RegexOption.IGNORE_CASE)
    }
}
