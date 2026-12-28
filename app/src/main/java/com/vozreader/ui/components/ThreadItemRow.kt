package com.vozreader.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.vozreader.domain.model.ThreadItem
import com.vozreader.ui.theme.LocalVozColors

/**
 * Full-width, high-density VOZ thread item matching vozFApp NEXT:
 * - Line 1: Colored `[Prefix]` inline with thread title (sticky titles highlighted in red).
 * - Line 2: `author | lastPostTime by lastPostAuthor`.
 * - Bottom-right: optional Lock icon, comment count (`💬`), and view count (`👁`).
 */
@Composable
fun ThreadItemRow(
    thread: ThreadItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    lastReadPage: Int? = null,
    onForumClick: ((Long, String) -> Unit)? = null,
) {
    val vozColors = LocalVozColors.current
    val validReadPage = lastReadPage?.takeIf { it > 0 }
    val hasNewerPages = validReadPage != null && thread.lastPage > validReadPage
    val isCaughtUp = validReadPage != null && !hasNewerPages && !thread.isUnread
    val baseTitleColor = if (thread.isSticky) vozColors.stickyTitleText else vozColors.forumTitleText
    val titleColor = if (isCaughtUp && !thread.isSticky) baseTitleColor.copy(alpha = 0.68f) else baseTitleColor

    val annotatedTitle = buildAnnotatedString {
        if (!thread.prefix.isNullOrBlank()) {
            withStyle(
                SpanStyle(
                    color = if (isCaughtUp && !thread.isSticky) {
                        vozColors.prefixAccent.copy(alpha = 0.72f)
                    } else {
                        vozColors.prefixAccent
                    },
                    fontWeight = if (thread.isUnread || thread.isSticky) FontWeight.SemiBold else FontWeight.Medium,
                ),
            ) {
                append("[${thread.prefix}] ")
            }
        }
        withStyle(
            SpanStyle(
                color = titleColor,
                fontWeight = if (thread.isUnread || hasNewerPages) FontWeight.SemiBold else FontWeight.Normal,
            ),
        ) {
            append(thread.title)
        }
    }

    val metaLine = buildString {
        append(thread.authorName)
        val timePart = thread.lastPostTime ?: thread.createdAt
        if (!timePart.isNullOrBlank()) {
            append(" | ").append(timePart)
        }
        if (!thread.lastPostAuthor.isNullOrBlank()) {
            append(" by ").append(thread.lastPostAuthor)
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = annotatedTitle,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = metaLine,
                style = MaterialTheme.typography.bodySmall,
                color = vozColors.metaText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Left side: forum tag (on What's New), reading progress badge, or total page count
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    if (thread.forumId != null && !thread.forumName.isNullOrBlank()) {
                        BadgePill(
                            text = thread.forumName,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = if (onForumClick != null) {
                                Modifier.clickable { onForumClick(thread.forumId, thread.forumName) }
                            } else {
                                Modifier
                            },
                        )
                    }
                    if (validReadPage != null) {
                        val readLabel = when {
                            thread.lastPage > 1 && hasNewerPages -> "Đọc tới tr. $validReadPage/${thread.lastPage}"
                            thread.lastPage > 1 -> "Đã đọc tr. $validReadPage/${thread.lastPage}"
                            validReadPage > 1 -> "Đọc tới tr. $validReadPage"
                            else -> "Đã đọc"
                        }
                        BadgePill(
                            text = readLabel,
                            containerColor = if (hasNewerPages) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = if (hasNewerPages) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    } else if (thread.lastPage > 1) {
                        Text(
                            text = "${thread.lastPage} tr.",
                            style = MaterialTheme.typography.labelSmall,
                            color = vozColors.metaText,
                        )
                    }
                    if (thread.isStarred) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = "Nổi bật",
                            tint = vozColors.prefixAccent,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                // Right side: Lock + Comment count + View count
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (thread.isLocked) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Đã khóa",
                            tint = vozColors.metaText,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    thread.replyCountText?.takeIf { it.isNotBlank() }?.let { replies ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ChatBubble,
                                contentDescription = "Trả lời",
                                tint = vozColors.metaText,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = replies,
                                style = MaterialTheme.typography.labelSmall,
                                color = vozColors.metaText,
                            )
                        }
                    }
                    thread.viewCountText?.takeIf { it.isNotBlank() }?.let { views ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Visibility,
                                contentDescription = "Lượt xem",
                                tint = vozColors.metaText,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = views,
                                style = MaterialTheme.typography.labelSmall,
                                color = vozColors.metaText,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UserAvatar(
    username: String,
    avatarUrl: String?,
    sizeDp: Int,
    modifier: Modifier = Modifier,
) {
    val initial = username.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontWeight = FontWeight.SemiBold,
        )
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = username,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(sizeDp.dp)
                    .clip(CircleShape),
            )
        }
    }
}

@Composable
fun BadgePill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
