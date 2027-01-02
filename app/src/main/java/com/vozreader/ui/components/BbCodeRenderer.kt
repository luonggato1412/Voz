package com.vozreader.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.gif.repeatCount
import coil3.request.ImageRequest
import com.vozreader.data.model.ImgurAlbumResult
import com.vozreader.data.repository.ImgurAlbumRepository
import com.vozreader.domain.model.BbCodeBlock
import com.vozreader.domain.model.InlineSpan

val LocalImgurAlbumRepository = staticCompositionLocalOf<ImgurAlbumRepository?> { null }
val LocalPauseAnimatedImages = staticCompositionLocalOf { false }

@Composable
fun BbCodeBlocksRenderer(
    blocks: List<BbCodeBlock>,
    onOpenImage: (url: String, title: String?) -> Unit,
    onOpenUrl: (url: String) -> Unit,
    modifier: Modifier = Modifier,
    quoteDepth: Int = 0,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is BbCodeBlock.TextBlock -> RichTextBlock(
                    block = block,
                    onOpenUrl = onOpenUrl,
                )

                is BbCodeBlock.QuoteBlock -> QuoteBox(
                    block = block,
                    depth = quoteDepth,
                    onOpenImage = onOpenImage,
                    onOpenUrl = onOpenUrl,
                )

                is BbCodeBlock.SpoilerBlock -> SpoilerBox(
                    block = block,
                    quoteDepth = quoteDepth,
                    onOpenImage = onOpenImage,
                    onOpenUrl = onOpenUrl,
                )

                is BbCodeBlock.CodeBlock -> CodeBlockView(block = block)

                is BbCodeBlock.ImageBlock -> PostImageBlock(
                    block = block,
                    onClick = { onOpenImage(block.url, block.alt) },
                )

                is BbCodeBlock.ImgurEmbedBlock -> ImgurCard(
                    block = block,
                    onOpenImage = onOpenImage,
                    onOpenUrl = { onOpenUrl(block.url) },
                )

                is BbCodeBlock.YouTubeEmbedBlock -> YouTubeCard(
                    block = block,
                    onClick = { onOpenUrl(block.url) },
                )

                is BbCodeBlock.VideoBlock -> VideoCard(
                    block = block,
                    onClick = { onOpenUrl(block.url) },
                )

                is BbCodeBlock.ListBlock -> ListBlockView(
                    block = block,
                    quoteDepth = quoteDepth,
                    onOpenImage = onOpenImage,
                    onOpenUrl = onOpenUrl,
                )

                is BbCodeBlock.LinkCardBlock -> LinkCardView(
                    block = block,
                    onClick = { onOpenUrl(block.url) },
                )

                BbCodeBlock.HorizontalRuleBlock -> HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }
        }
    }
}

@Composable
private fun RichTextBlock(
    block: BbCodeBlock.TextBlock,
    onOpenUrl: (String) -> Unit,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val codeBackground = MaterialTheme.colorScheme.surfaceContainerHigh
    val mentionColor = MaterialTheme.colorScheme.tertiary

    val inlineContentMap = remember(block) { mutableMapOf<String, InlineTextContent>() }
    val annotated = buildAnnotatedString {
        var emoticonIndex = 0
        block.spans.forEach { span ->
            when (span) {
                is InlineSpan.Text -> {
                    val textDecorations = buildList {
                        if (span.underline) add(TextDecoration.Underline)
                        if (span.strikethrough) add(TextDecoration.LineThrough)
                    }
                    val decoration = when (textDecorations.size) {
                        0 -> null
                        1 -> textDecorations.first()
                        else -> TextDecoration.combine(textDecorations)
                    }
                    withStyle(
                        SpanStyle(
                            fontWeight = if (span.bold) FontWeight.Bold else null,
                            fontStyle = if (span.italic) FontStyle.Italic else null,
                            textDecoration = decoration,
                            fontFamily = if (span.code) FontFamily.Monospace else null,
                            background = if (span.code) codeBackground else Color.Unspecified,
                            color = parseOptionalColor(span.colorHex) ?: Color.Unspecified,
                        ),
                    ) {
                        append(span.text)
                    }
                }

                is InlineSpan.Link -> {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = "url",
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = primaryColor,
                                    textDecoration = TextDecoration.Underline,
                                ),
                            ),
                            linkInteractionListener = { onOpenUrl(span.url) },
                        ),
                    ) {
                        append(span.text)
                    }
                }

                is InlineSpan.Mention -> {
                    val label = if (span.username.startsWith("@")) span.username else "@${span.username}"
                    withStyle(
                        SpanStyle(
                            color = mentionColor,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    ) {
                        append(label)
                    }
                }

                is InlineSpan.Emoticon -> {
                    if (!span.imageUrl.isNullOrBlank()) {
                        val id = "emo_${emoticonIndex++}"
                        inlineContentMap[id] = InlineTextContent(
                            placeholder = Placeholder(
                                width = 22.sp,
                                height = 22.sp,
                                placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                            ),
                        ) {
                            AsyncImage(
                                model = span.imageUrl,
                                contentDescription = span.code ?: span.alt,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        appendInlineContent(id, span.code ?: span.alt ?: " ")
                    } else {
                        append(span.code ?: span.alt.orEmpty())
                    }
                }

                InlineSpan.LineBreak -> append('\n')
            }
        }
    }

    if (annotated.text.isNotEmpty()) {
        Text(
            text = annotated,
            inlineContent = inlineContentMap,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun QuoteBox(
    block: BbCodeBlock.QuoteBlock,
    depth: Int,
    onOpenImage: (url: String, title: String?) -> Unit,
    onOpenUrl: (url: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (depth % 2 == 0) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
    }
    val accentColor = if (depth % 2 == 0) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.tertiary
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = containerColor,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(accentColor),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                val header = block.author?.let { "$it đã nói:" } ?: "Trích dẫn:"
                Text(
                    text = header,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor,
                )
                BbCodeBlocksRenderer(
                    blocks = block.blocks,
                    onOpenImage = onOpenImage,
                    onOpenUrl = onOpenUrl,
                    quoteDepth = depth + 1,
                )
            }
        }
    }
}

@Composable
fun SpoilerBox(
    block: BbCodeBlock.SpoilerBlock,
    quoteDepth: Int,
    onOpenImage: (url: String, title: String?) -> Unit,
    onOpenUrl: (url: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember(block) { mutableStateOf(false) }
    val buttonLabel = buildString {
        append(if (expanded) "Ẩn spoiler" else "Hiện spoiler")
        block.title?.takeIf { it.isNotBlank() }?.let { append(": ").append(it) }
        if (block.isInline && block.title.isNullOrBlank()) {
            append(" (nội tuyến)")
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OutlinedButton(
            onClick = { expanded = !expanded },
            shape = RoundedCornerShape(8.dp),
        ) {
            Icon(
                imageVector = if (expanded) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = buttonLabel,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        AnimatedVisibility(visible = expanded) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                BbCodeBlocksRenderer(
                    blocks = block.blocks,
                    onOpenImage = onOpenImage,
                    onOpenUrl = onOpenUrl,
                    quoteDepth = quoteDepth,
                    modifier = Modifier.padding(10.dp),
                )
            }
        }
    }
}

@Composable
private fun CodeBlockView(block: BbCodeBlock.CodeBlock) {
    val context = LocalContext.current
    var copied by remember(block.code) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            kotlinx.coroutines.delay(1_800L)
            copied = false
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val label = block.language?.uppercase() ?: "CODE"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = if (copied) "Đã chép ✓" else "Sao chép",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (copied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable {
                            com.vozreader.ui.navigation.ExternalBrowserHelper.copyToClipboard(
                                context = context,
                                label = label,
                                text = block.code,
                            )
                            copied = true
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(10.dp),
            ) {
                Text(
                    text = block.code,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun PostImageBlock(
    block: BbCodeBlock.ImageBlock,
    onClick: () -> Unit,
) {
    val displayModel = block.thumbnailUrl ?: block.url
    val context = LocalContext.current
    val pauseAnimated = LocalPauseAnimatedImages.current
    val request = remember(displayModel, pauseAnimated) {
        ImageRequest.Builder(context)
            .data(displayModel)
            .apply {
                if (pauseAnimated) {
                    repeatCount(0)
                }
            }
            .build()
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(8.dp),
    ) {
        AsyncImage(
            model = request,
            contentDescription = block.alt ?: "Hình ảnh bài viết",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = 420.dp),
        )
    }
}

@Composable
private fun ImgurCard(
    block: BbCodeBlock.ImgurEmbedBlock,
    onOpenImage: (url: String, title: String?) -> Unit,
    onOpenUrl: () -> Unit,
) {
    val imgurRepository = LocalImgurAlbumRepository.current
    var expandedAlbum by remember(block.albumId) { mutableStateOf<ImgurAlbumResult?>(null) }

    LaunchedEffect(block.albumId, block.isAlbum, imgurRepository) {
        val albumId = block.albumId
        if (block.isAlbum && !albumId.isNullOrBlank() && imgurRepository != null) {
            expandedAlbum = imgurRepository.fetchAlbum(albumId)
        }
    }

    val album = expandedAlbum
    if (album != null && album.items.isNotEmpty()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenUrl),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Collections,
                            contentDescription = "Imgur",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = album.title ?: "Album Imgur (${album.items.size} ảnh)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Mở trên Imgur",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }

                album.items.forEach { media ->
                    AsyncImage(
                        model = media.imageUrl,
                        contentDescription = media.title ?: "Ảnh Imgur",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 380.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenImage(media.imageUrl, media.title) },
                    )
                }
            }
        }
        return
    }

    // Safe fallback clickable card when Imgur API is rate-limited or unavailable
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenUrl),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Collections,
                contentDescription = "Imgur",
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (block.isAlbum) {
                        "Album Imgur (${block.albumId ?: "album"})"
                    } else {
                        "Ảnh Imgur"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = block.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = "Mở liên kết",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun YouTubeCard(
    block: BbCodeBlock.YouTubeEmbedBlock,
    onClick: () -> Unit,
) {
    val thumbUrl = "https://img.youtube.com/vi/${block.videoId}/hqdefault.jpg"
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        color = Color.Black,
        shape = RoundedCornerShape(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = thumbUrl,
                contentDescription = "YouTube Video",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Xem YouTube",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp),
                )
            }
            BadgePill(
                text = "YouTube",
                containerColor = Color(0xCCFF0000),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
            )
        }
    }
}

@Composable
private fun VideoCard(
    block: BbCodeBlock.VideoBlock,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (!block.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = block.posterUrl,
                    contentDescription = "Video",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Phát video",
                    tint = Color.White,
                )
                Text(
                    text = "Mở video",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
private fun ListBlockView(
    block: BbCodeBlock.ListBlock,
    quoteDepth: Int,
    onOpenImage: (url: String, title: String?) -> Unit,
    onOpenUrl: (url: String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        block.items.forEachIndexed { idx, itemBlocks ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = if (block.ordered) "${idx + 1}." else "•",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.width(22.dp),
                )
                BbCodeBlocksRenderer(
                    blocks = itemBlocks,
                    onOpenImage = onOpenImage,
                    onOpenUrl = onOpenUrl,
                    quoteDepth = quoteDepth,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun LinkCardView(
    block: BbCodeBlock.LinkCardBlock,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!block.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = block.thumbnailUrl,
                    contentDescription = block.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(6.dp)),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = block.title ?: block.url,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                block.description?.let { desc ->
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = block.url,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun parseOptionalColor(raw: String?): Color? {
    val hex = raw?.trim()?.takeIf { it.startsWith("#") } ?: return null
    return try {
        val parsed = android.graphics.Color.parseColor(hex)
        Color(parsed)
    } catch (_: IllegalArgumentException) {
        null
    }
}
