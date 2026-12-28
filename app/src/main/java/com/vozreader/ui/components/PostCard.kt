package com.vozreader.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
            .size(20.dp)
            .clip(CircleShape)
            .background(badgeBg),
        contentAlignment = Alignment.Center,
    ) {
        VozReactionIcon(
            type = reaction.type,
            size = 13.dp,
            imageUrl = reaction.imageUrl,
            active = true,
        )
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
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = if (isHighlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Author Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UserAvatar(
                    username = post.author.username,
                    avatarUrl = post.author.avatarUrl,
                    sizeDp = 38,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = post.author.username,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                post.numberInThread?.let { number ->
                    Text(
                        text = "#$number",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            // Post Body BBCode Blocks
            BbCodeBlocksRenderer(
                blocks = post.contentBlocks,
                onOpenImage = onOpenImage,
                onOpenUrl = onOpenUrl,
            )

            // Attachments
            if (post.attachments.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Tệp đính kèm (${post.attachments.size})",
                        style = MaterialTheme.typography.labelMedium,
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
                                    .size(96.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onOpenImage(attachment.url, attachment.alt) },
                            )
                        }
                    }
                }
            }

            // Signature
            if (post.signatureBlocks.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Column(modifier = Modifier.alpha(0.75f)) {
                    BbCodeBlocksRenderer(
                        blocks = post.signatureBlocks,
                        onOpenImage = onOpenImage,
                        onOpenUrl = onOpenUrl,
                    )
                }
            }

            // Reactions Summary Bar (Heart / Brick icons + member names)
            if (post.reactionSummary != null || post.reactions.isNotEmpty()) {
                val reactionShape = RoundedCornerShape(8.dp)
                Surface(
                    color = if (post.isReacted) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    shape = reactionShape,
                    modifier = Modifier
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
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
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
                            )
                        }
                    }
                }
            }

            // Interactive Action Bar
            if (isLoggedIn || (!isOwnPost && onIgnoreUser != null)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (isLoggedIn && onReact != null) {
                        val isHearted = post.myReactionId == VozReactionType.HEART.id ||
                            (post.isReacted && post.myReactionId == null)
                        val isBricked = post.myReactionId == VozReactionType.BRICK.id

                        TextButton(
                            onClick = { onReact(VozReactionType.HEART.id) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            VozReactionIcon(
                                type = VozReactionType.HEART,
                                size = 16.dp,
                                active = isHearted,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isHearted) "Đã ưng" else "Ưng",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isHearted) HeartReactionColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (isHearted) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }

                        TextButton(
                            onClick = { onReact(VozReactionType.BRICK.id) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            VozReactionIcon(
                                type = VozReactionType.BRICK,
                                size = 16.dp,
                                active = isBricked,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isBricked) "Đã gạch" else "Gạch",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isBricked) BrickReactionColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (isBricked) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }

                    if (isLoggedIn && onQuote != null) {
                        TextButton(
                            onClick = onQuote,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FormatQuote,
                                contentDescription = "Quote",
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Quote", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    if (isLoggedIn && onToggleMultiQuote != null) {
                        TextButton(
                            onClick = onToggleMultiQuote,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = if (isMultiQuoteSelected) Icons.Filled.Check else Icons.Filled.AddComment,
                                contentDescription = "Multi-quote",
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isMultiQuoteSelected) "Đã chọn MQ" else "+MQ",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }

                    if (isLoggedIn && (post.canEdit || isOwnPost) && onEdit != null) {
                        TextButton(
                            onClick = onEdit,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Sửa",
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sửa", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    if (isLoggedIn && (post.canDelete || isOwnPost) && onDelete != null) {
                        TextButton(
                            onClick = onDelete,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Xóa",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Xóa",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }

                    if (!isOwnPost && onIgnoreUser != null) {
                        TextButton(
                            onClick = onIgnoreUser,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Block,
                                contentDescription = "Chặn người dùng",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Chặn",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
