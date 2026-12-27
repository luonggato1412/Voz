package com.vozreader.ui.components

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.vozreader.domain.model.ThreadItem

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThreadItemRow(
    thread: ThreadItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onForumClick: ((Long, String) -> Unit)? = null,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = if (thread.isSticky) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surface
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            UserAvatar(
                username = thread.authorName,
                avatarUrl = thread.authorAvatarUrl,
                sizeDp = 38,
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (thread.isSticky) {
                        StatusIconChip(
                            icon = Icons.Filled.PushPin,
                            contentDescription = "Ghim",
                            tint = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                    if (thread.isLocked) {
                        StatusIconChip(
                            icon = Icons.Filled.Lock,
                            contentDescription = "Đã khóa",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (thread.isWatched) {
                        StatusIconChip(
                            icon = Icons.Filled.Visibility,
                            contentDescription = "Đang theo dõi",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (thread.isStarred) {
                        StatusIconChip(
                            icon = Icons.Filled.Star,
                            contentDescription = "Nổi bật",
                            tint = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                    thread.prefix?.let { prefix ->
                        BadgePill(
                            text = prefix,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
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
                }

                Text(
                    text = thread.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (thread.isUnread) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val authorMeta = buildString {
                        append(thread.authorName)
                        thread.createdAt?.let { append(" • ").append(it) }
                    }
                    Text(
                        text = authorMeta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (thread.lastPage > 1) {
                        Spacer(modifier = Modifier.width(8.dp))
                        BadgePill(
                            text = "${thread.lastPage} tr.",
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val statsText = buildString {
                        thread.replyCountText?.let { append("Trả lời: ").append(it) }
                        thread.viewCountText?.let {
                            if (isNotEmpty()) append(" • ")
                            append("Xem: ").append(it)
                        }
                    }
                    if (statsText.isNotEmpty()) {
                        Text(
                            text = statsText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    val latestText = buildString {
                        thread.lastPostTime?.let { append(it) }
                        thread.lastPostAuthor?.let {
                            if (isNotEmpty()) append(" • ")
                            append(it)
                        }
                    }
                    if (latestText.isNotEmpty()) {
                        Text(
                            text = latestText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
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
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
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

@Composable
private fun StatusIconChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: androidx.compose.ui.graphics.Color,
) {
    Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = tint,
        modifier = Modifier.size(16.dp),
    )
}
