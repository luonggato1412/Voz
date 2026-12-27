package com.vozreader.domain.model

sealed interface InlineSpan {
    data class Text(
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val strikethrough: Boolean = false,
        val code: Boolean = false,
        val colorHex: String? = null,
    ) : InlineSpan

    data class Link(
        val text: String,
        val url: String,
    ) : InlineSpan

    data class Mention(
        val username: String,
        val userId: Long? = null,
        val url: String? = null,
    ) : InlineSpan

    data class Emoticon(
        val code: String?,
        val alt: String?,
        val imageUrl: String?,
    ) : InlineSpan

    data object LineBreak : InlineSpan
}

sealed interface BbCodeBlock {
    data class TextBlock(
        val spans: List<InlineSpan>,
    ) : BbCodeBlock {
        fun plainText(): String = buildString {
            spans.forEach { span ->
                when (span) {
                    is InlineSpan.Text -> append(span.text)
                    is InlineSpan.Link -> append(span.text)
                    is InlineSpan.Mention -> append(span.username)
                    is InlineSpan.Emoticon -> append(span.code ?: span.alt.orEmpty())
                    InlineSpan.LineBreak -> append('\n')
                }
            }
        }
    }

    data class QuoteBlock(
        val author: String? = null,
        val sourcePostId: Long? = null,
        val sourceUrl: String? = null,
        val blocks: List<BbCodeBlock> = emptyList(),
    ) : BbCodeBlock

    data class SpoilerBlock(
        val title: String? = null,
        val isInline: Boolean = false,
        val blocks: List<BbCodeBlock> = emptyList(),
    ) : BbCodeBlock

    data class CodeBlock(
        val language: String? = null,
        val code: String,
    ) : BbCodeBlock

    data class ImageBlock(
        val url: String,
        val thumbnailUrl: String? = null,
        val alt: String? = null,
        val isAttachment: Boolean = false,
    ) : BbCodeBlock

    data class ImgurEmbedBlock(
        val albumId: String?,
        val url: String,
        val isAlbum: Boolean,
    ) : BbCodeBlock

    data class YouTubeEmbedBlock(
        val videoId: String,
        val url: String,
    ) : BbCodeBlock

    data class VideoBlock(
        val url: String,
        val posterUrl: String? = null,
    ) : BbCodeBlock

    data class ListBlock(
        val ordered: Boolean,
        val items: List<List<BbCodeBlock>>,
    ) : BbCodeBlock

    data class LinkCardBlock(
        val url: String,
        val title: String? = null,
        val description: String? = null,
        val thumbnailUrl: String? = null,
    ) : BbCodeBlock

    data object HorizontalRuleBlock : BbCodeBlock
}
