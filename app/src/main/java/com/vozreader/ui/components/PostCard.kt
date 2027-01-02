package com.vozreader.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.vozreader.domain.model.Post
import com.vozreader.domain.model.PostReaction
import com.vozreader.domain.model.VozReactionType

private val HeartReactionColor = Color(0xFFEF4444)
private val BrickReactionColor = Color(0xFFD84315)
private val BrickMortarColor = Color(0xFFFFE5DB)

@Composable
fun VozReactionIcon(
    type: VozReactionType,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    imageUrl: String? = null,
    active: Boolean = true,
) {
    when (type) {
        VozReactionType.HEART -> {
            Icon(
                imageVector = if (active) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = type.label,
                tint = if (active) HeartReactionColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = modifier.size(size),
            )
        }

        VozReactionType.BRICK -> {
            val fillColor = if (active) BrickReactionColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
            val mortarColor = if (active) BrickMortarColor else MaterialTheme.colorScheme.surface
            Canvas(modifier = modifier.size(size)) {
                val w = this.size.width
                val h = this.size.height
                val top = h * 0.14f
                val brickH = h * 0.72f
                val corner = CornerRadius(w * 0.14f, w * 0.14f)

                if (active) {
                    drawRoundRect(
                        color = fillColor,
                        topLeft = Offset(0f, top),
                        size = Size(w, brickH),
                        cornerRadius = corner,
                    )
                } else {
                    drawRoundRect(
                        color = fillColor,
                        topLeft = Offset(w * 0.04f, top + h * 0.02f),
                        size = Size(w * 0.92f, brickH - h * 0.04f),
                        cornerRadius = corner,
                        style = Stroke(width = w * 0.09f),
                    )
                }

                val strokeW = (h * 0.085f).coerceAtLeast(1f)
                val lineColor = if (active) mortarColor else fillColor
                val row1Y = top + brickH / 3f
                val row2Y = top + (brickH * 2f) / 3f

                // Horizontal mortar lines
                drawLine(lineColor, Offset(w * 0.04f, row1Y), Offset(w * 0.96f, row1Y), strokeWidth = strokeW)
                drawLine(lineColor, Offset(w * 0.04f, row2Y), Offset(w * 0.96f, row2Y), strokeWidth = strokeW)

                // Staggered vertical mortar joints
                drawLine(lineColor, Offset(w * 0.50f, top + h * 0.02f), Offset(w * 0.50f, row1Y), strokeWidth = strokeW)
                drawLine(lineColor, Offset(w * 0.28f, row1Y), Offset(w * 0.28f, row2Y), strokeWidth = strokeW)
                drawLine(lineColor, Offset(w * 0.72f, row1Y), Offset(w * 0.72f, row2Y), strokeWidth = strokeW)
                drawLine(lineColor, Offset(w * 0.50f, row2Y), Offset(w * 0.50f, top + brickH - h * 0.02f), strokeWidth = strokeW)
            }
        }

        VozReactionType.OTHER -> {
            if (!imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = type.label,
                    contentScale = ContentScale.Fit,
                    modifier = modifier.size(size),
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.ThumbUp,
                    contentDescription = type.label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = modifier.size(size),
                )
            }
        }
    }
}

@Composable
private fun ReactionSummaryBadge(reaction: PostReaction) {
    val badgeBg = when (reaction.type) {
        VozReactionType.HEART -> HeartReactionColor.copy(alpha = 0.16f)
        VozReactionType.BRICK -> BrickReactionColor.copy(alpha = 0.18f)
        VozReactionType.OTHER -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    }
    Box(
        modifier = Modifier
            .size(19.dp)
            .clip(CircleShape)
            .background(badgeBg),
        contentAlignment = Alignment.Center,
    ) {
        VozReactionIcon(
            type = reaction.type,
            size = 12.dp,
            imageUrl = reaction.imageUrl,
            active = true,
        )
    }
}

@Composable
private fun PostActionPill(
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = shape,
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PostCard(
    post: Post,
    onOpenImage: (url: String, title: String?) -> Unit,
    onOpenUrl: (url: String) -> Unit,
    modifier: Modifier = Modifier,
    isHighlighted: Boolean = false,
    isLoggedIn: Boolean = false,
    isOwnPost: Boolean = false,
    isMultiQuoteSelected: Boolean = false,
    onReact: ((reactionId: Int) -> Unit)? = null,
    onOpenReactions: (() -> Unit)? = null,
    onQuote: (() -> Unit)? = null,
    onToggleMultiQuote: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onIgnoreUser: (() -> Unit)? = null,
    onCopyText: (() -> Unit)? = null,
    onCopyLink: (() -> Unit)? = null,
    onSharePost: (() -> Unit)? = null,
) {
    var showOverflowMenu by remember(post.id) { mutableStateOf(false) }

    val canCopyTextAction = onCopyText != null
    val canCopyLinkAction = onCopyLink != null
    val canShareAction = onSharePost != null
    val canEditAction = isLoggedIn && (post.canEdit || isOwnPost) && onEdit != null
    val canDeleteAction = isLoggedIn && (post.canDelete || isOwnPost) && onDelete != null
    val canIgnoreAction = !isOwnPost && onIgnoreUser != null
    val hasGeneralActions = canCopyTextAction || canCopyLinkAction || canShareAction
    val hasModActions = canEditAction || canDeleteAction || canIgnoreAction
    val hasOverflowActions = hasGeneralActions || hasModActions

    val hasPrimaryBar = isLoggedIn && (onReact != null || onQuote != null || onToggleMultiQuote != null)

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = if (isHighlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (isHighlighted) 1.dp else 0.5.dp,
            color = if (isHighlighted) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            },
        ),
        tonalElevation = if (isHighlighted) 2.dp else 0.5.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            // Compact Author Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UserAvatar(
                    username = post.author.username,
                    avatarUrl = post.author.avatarUrl,
                    sizeDp = 36,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = post.author.username,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (post.author.isOp) {
                            BadgePill(
                                text = "OP",
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                        if (post.author.isStaff) {
                            BadgePill(
                                text = "Staff",
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary,
                            )
                        }
                    }

                    val subtitle = buildString {
                        post.author.userTitle?.let { append(it) }
                        post.createdAt?.let {
                            if (isNotEmpty()) append(" • ")
                            append(it)
                        }
                    }
                    if (subtitle.isNotEmpty()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                post.numberInThread?.let { number ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = "#$number",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                if (hasOverflowActions) {
                    Box {
                        Box(
                            modifier = Modifier
                                .padding(start = 2.dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable { showOverflowMenu = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "Tùy chọn bài viết",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                        ) {
                            if (canCopyTextAction) {
                                DropdownMenuItem(
                                    text = { Text("Sao chép nội dung") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        onCopyText?.invoke()
                                    },
                                )
                            }
                            if (canCopyLinkAction) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            post.numberInThread?.let { "Sao chép link bài #$it" }
                                                ?: "Sao chép link bài viết",
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Link,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        onCopyLink?.invoke()
                                    },
                                )
                            }
                            if (canShareAction) {
                                DropdownMenuItem(
                                    text = { Text("Chia sẻ bài viết") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Share,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        onSharePost?.invoke()
                                    },
                                )
                            }
                            if (hasGeneralActions && hasModActions) {
                                HorizontalDivider()
                            }
                            if (canEditAction) {
                                DropdownMenuItem(
                                    text = { Text("Sửa bài viết") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Edit,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        onEdit?.invoke()
                                    },
                                )
                            }
                            if (canDeleteAction) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Xóa bài viết",
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        onDelete?.invoke()
                                    },
                                )
                            }
                            if (canIgnoreAction) {
                                DropdownMenuItem(
                                    text = { Text("Chặn ${post.author.username}") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Block,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        onIgnoreUser?.invoke()
                                    },
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Post Body BBCode Blocks (long-press anywhere to select & copy text)
            SelectionContainer {
                BbCodeBlocksRenderer(
                    blocks = post.contentBlocks,
                    onOpenImage = onOpenImage,
                    onOpenUrl = onOpenUrl,
                )
            }

            // Attachments
            if (post.attachments.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Tệp đính kèm (${post.attachments.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        post.attachments.forEach { attachment ->
                            AsyncImage(
                                model = attachment.thumbnailUrl ?: attachment.url,
                                contentDescription = attachment.alt ?: "Ảnh đính kèm",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(92.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onOpenImage(attachment.url, attachment.alt) },
                            )
                        }
                    }
                }
            }

            // Signature
            if (post.signatureBlocks.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Column(modifier = Modifier.alpha(0.72f)) {
                    BbCodeBlocksRenderer(
                        blocks = post.signatureBlocks,
                        onOpenImage = onOpenImage,
                        onOpenUrl = onOpenUrl,
                    )
                }
            }

            // Reactions Summary Bar (Heart / Brick icons + member names)
            if (post.reactionSummary != null || post.reactions.isNotEmpty()) {
                val reactionShape = RoundedCornerShape(10.dp)
                Surface(
                    color = if (post.isReacted) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    shape = reactionShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(reactionShape)
                        .then(
                            if (onOpenReactions != null) {
                                Modifier.clickable(onClick = onOpenReactions)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (post.reactions.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                post.reactions.forEach { reaction ->
                                    ReactionSummaryBadge(reaction = reaction)
                                }
                            }
                        }
                        post.reactionSummary?.let { summaryText ->
                            Text(
                                text = summaryText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (post.isReacted) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        } ?: Spacer(modifier = Modifier.weight(1f))
                        if (onOpenReactions != null) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            // Sleek Single-Row Action Bar (Left: Reactions | Right: Quote & Multi-Quote)
            if (hasPrimaryBar) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (onReact != null) {
                        val isHearted = post.myReactionId == VozReactionType.HEART.id ||
                            (post.isReacted && post.myReactionId == null)
                        val isBricked = post.myReactionId == VozReactionType.BRICK.id

                        PostActionPill(
                            onClick = { onReact(VozReactionType.HEART.id) },
                            containerColor = if (isHearted) {
                                HeartReactionColor.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            contentColor = if (isHearted) {
                                HeartReactionColor
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        ) {
                            VozReactionIcon(
                                type = VozReactionType.HEART,
                                size = 14.dp,
                                active = isHearted,
                            )
                            Text(
                                text = if (isHearted) "Đã ưng" else "Ưng",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isHearted) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }

                        PostActionPill(
                            onClick = { onReact(VozReactionType.BRICK.id) },
                            containerColor = if (isBricked) {
                                BrickReactionColor.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            contentColor = if (isBricked) {
                                BrickReactionColor
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        ) {
                            VozReactionIcon(
                                type = VozReactionType.BRICK,
                                size = 14.dp,
                                active = isBricked,
                            )
                            Text(
                                text = if (isBricked) "Đã gạch" else "Gạch",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isBricked) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    if (onQuote != null) {
                        PostActionPill(
                            onClick = onQuote,
                            containerColor = Color.Transparent,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FormatQuote,
                                contentDescription = "Quote",
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "Quote",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }

                    if (onToggleMultiQuote != null) {
                        PostActionPill(
                            onClick = onToggleMultiQuote,
                            containerColor = if (isMultiQuoteSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Transparent
                            },
                            contentColor = if (isMultiQuoteSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        ) {
                            Icon(
                                imageVector = if (isMultiQuoteSelected) Icons.Filled.Check else Icons.Filled.AddComment,
                                contentDescription = "Multi-quote",
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (isMultiQuoteSelected) "MQ" else "+MQ",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isMultiQuoteSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
