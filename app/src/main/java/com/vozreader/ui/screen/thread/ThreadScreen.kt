package com.vozreader.ui.screen.thread

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.vozreader.ui.components.PostCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadScreen(
    onBack: () -> Unit,
    onOpenImage: (url: String, title: String?) -> Unit,
    onOpenUrl: (url: String) -> Unit,
    viewModel: ThreadViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    // Scroll to anchor post (from /unread or #post-xxx) or top when page changes
    LaunchedEffect(state.pagination.currentPage, state.posts, state.anchorPostId) {
        if (state.posts.isNotEmpty() && !state.isLoading) {
            val anchorIdx = state.anchorPostId?.let { targetId ->
                state.posts.indexOfFirst { it.id == targetId }
            } ?: -1
            if (anchorIdx >= 0) {
                listState.scrollToItem(anchorIdx)
            } else {
                listState.scrollToItem(0)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (state.isLocked) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = "Thớt đã khóa",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Text(
                                text = buildString {
                                    state.prefix?.let { append("[").append(it).append("] ") }
                                    append(state.title)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val sub = buildString {
                            state.forumTitle?.let { append(it) }
                            if (state.pagination.totalPages > 0) {
                                if (isNotEmpty()) append(" • ")
                                append("Trang ${state.pagination.currentPage}/${state.pagination.totalPages}")
                            }
                        }
                        if (sub.isNotEmpty()) {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::refresh) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Làm mới")
                    }
                },
            )
        },
        bottomBar = {
            if (state.posts.isNotEmpty()) {
                PaginationBar(
                    pagination = state.pagination,
                    onSelectPage = { page -> viewModel.loadPage(page = page, unread = false) },
                )
            }
        },
    ) { innerPadding ->
        when {
            state.isLoading && state.posts.isEmpty() -> LoadingView(
                message = "Đang tải bài viết...",
                modifier = Modifier.padding(innerPadding),
            )

            state.error != null && state.posts.isEmpty() -> ErrorView(
                message = state.error!!,
                onRetry = { viewModel.loadPage(state.pagination.currentPage) },
                modifier = Modifier.padding(innerPadding),
            )

            state.posts.isEmpty() -> EmptyView(
                message = "Không có bài viết nào trên trang này.",
                modifier = Modifier.padding(innerPadding),
            )

            else -> PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(
                        items = state.posts,
                        key = { "post_${it.id}" },
                    ) { post ->
                        PostCard(
                            post = post,
                            onOpenImage = onOpenImage,
                            onOpenUrl = onOpenUrl,
                            isHighlighted = state.anchorPostId == post.id,
                        )
                    }
                }
            }
        }
    }
}
