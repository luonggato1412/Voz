package com.vozreader.ui.screen.inbox

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vozreader.ui.components.EmptyView
import com.vozreader.ui.components.ErrorView
import com.vozreader.ui.components.LoadingView
import com.vozreader.ui.components.PaginationBar
import com.vozreader.ui.components.UserAvatar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationsScreen(
    onBack: () -> Unit,
    onOpenConversation: (conversationId: Long, title: String) -> Unit,
    onOpenAuth: () -> Unit,
    viewModel: ConversationsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                title = { Text("Hộp thư") },
                actions = {
                    IconButton(onClick = viewModel::refresh) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Làm mới")
                    }
                },
            )
        },
        bottomBar = {
            if (state.conversations.isNotEmpty() && state.pagination.totalPages > 1) {
                PaginationBar(
                    pagination = state.pagination,
                    onSelectPage = { page -> viewModel.loadPage(page) },
                )
            }
        },
    ) { innerPadding ->
        when {
            state.isLoading && state.conversations.isEmpty() -> LoadingView(
                message = "Đang tải hộp thư...",
                modifier = Modifier.padding(innerPadding),
            )

            !state.visitor.isLoggedIn && state.conversations.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "Vui lòng đăng nhập để xem hộp thư của bạn.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(
                        onClick = onOpenAuth,
                        modifier = Modifier.padding(top = 12.dp),
                    ) {
                        Text("Đăng nhập VOZ")
                    }
                }
            }

            state.error != null && state.conversations.isEmpty() -> ErrorView(
                message = state.error!!,
                onRetry = viewModel::refresh,
                modifier = Modifier.padding(innerPadding),
            )

            state.conversations.isEmpty() -> EmptyView(
                message = "Hộp thư trống.",
                modifier = Modifier.padding(innerPadding),
            )

            else -> PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(
                        items = state.conversations,
                        key = { "conv_${it.id}" },
                    ) { conv ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenConversation(conv.id, conv.title) },
                            color = if (conv.isUnread) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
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
                                    username = conv.starterName,
                                    avatarUrl = conv.starterAvatarUrl,
                                    sizeDp = 40,
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = conv.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (conv.isUnread) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val participants = conv.participants.ifEmpty { listOf(conv.starterName) }.joinToString(", ")
                                    Text(
                                        text = participants,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        conv.replyCountText?.let { replies ->
                                            Text(
                                                text = "Tin nhắn: $replies",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        val latest = buildString {
                                            conv.lastReplyTime?.let { append(it) }
                                            conv.lastReplyAuthor?.let {
                                                if (isNotEmpty()) append(" • ")
                                                append(it)
                                            }
                                        }
                                        if (latest.isNotEmpty()) {
                                            Text(
                                                text = latest,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}
