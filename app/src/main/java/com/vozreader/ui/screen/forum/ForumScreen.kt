package com.vozreader.ui.screen.forum

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import com.vozreader.ui.components.ThreadItemRow

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ForumScreen(
    onBack: () -> Unit,
    onOpenSubForum: (forumId: Long, title: String) -> Unit,
    onOpenThread: (threadId: Long, title: String, unread: Boolean) -> Unit,
    viewModel: ForumViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    LaunchedEffect(state.pagination.currentPage) {
        if (!state.isLoading) {
            listState.scrollToItem(0)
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
                        Text(
                            text = state.forumTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (state.pagination.totalPages > 1) {
                            Text(
                                text = "Trang ${state.pagination.currentPage} / ${state.pagination.totalPages}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            if (state.stickyThreads.isNotEmpty() || state.normalThreads.isNotEmpty()) {
                PaginationBar(
                    pagination = state.pagination,
                    onSelectPage = { page -> viewModel.loadPage(page) },
                )
            }
        },
    ) { innerPadding ->
        val hasAnyThreads = state.stickyThreads.isNotEmpty() || state.normalThreads.isNotEmpty()
        when {
            state.isLoading && !hasAnyThreads -> LoadingView(
                message = "Đang tải danh sách thớt...",
                modifier = Modifier.padding(innerPadding),
            )

            state.error != null && !hasAnyThreads -> ErrorView(
                message = state.error!!,
                onRetry = { viewModel.loadPage(state.pagination.currentPage) },
                modifier = Modifier.padding(innerPadding),
            )

            !hasAnyThreads && state.subForums.isEmpty() -> EmptyView(
                message = "Không có thớt nào trong chuyên mục này.",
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
                ) {
                    if (state.subForums.isNotEmpty()) {
                        item(key = "subforums_section") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "Chuyên mục con",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    state.subForums.forEach { sub ->
                                        AssistChip(
                                            onClick = { onOpenSubForum(sub.id, sub.title) },
                                            label = { Text(sub.title) },
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }

                    if (state.stickyThreads.isNotEmpty()) {
                        item(key = "sticky_header") {
                            Text(
                                text = "Thớt ghim",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                        items(
                            items = state.stickyThreads,
                            key = { "sticky_${it.id}" },
                        ) { thread ->
                            ThreadItemRow(
                                thread = thread,
                                onClick = { onOpenThread(thread.id, thread.title, thread.isUnread) },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }

                    if (state.normalThreads.isNotEmpty()) {
                        if (state.stickyThreads.isNotEmpty()) {
                            item(key = "normal_header") {
                                Text(
                                    text = "Thớt thường",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }
                        items(
                            items = state.normalThreads,
                            key = { "thread_${it.id}" },
                        ) { thread ->
                            ThreadItemRow(
                                thread = thread,
                                onClick = { onOpenThread(thread.id, thread.title, thread.isUnread) },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }
    }
}
