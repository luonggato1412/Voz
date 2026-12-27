package com.vozreader.ui.screen.forum

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vozreader.ui.components.EmoticonPicker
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
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    LaunchedEffect(state.createdThreadId) {
        val newId = state.createdThreadId
        if (newId != null) {
            val newTitle = state.createdThreadTitle.orEmpty()
            viewModel.consumeCreatedThread()
            onOpenThread(newId, newTitle, false)
        }
    }

    LaunchedEffect(state.pagination.currentPage) {
        if (!state.isLoading) {
            listState.scrollToItem(0)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
        floatingActionButton = {
            if (state.visitor.isLoggedIn) {
                FloatingActionButton(onClick = viewModel::openCreateThreadDialog) {
                    Icon(Icons.Filled.Add, contentDescription = "Tạo thớt mới")
                }
            }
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

    if (state.showCreateDialog) {
        var title by remember { mutableStateOf("") }
        var message by remember { mutableStateOf("") }
        var showEmoticons by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = viewModel::dismissCreateThreadDialog,
            title = { Text("Tạo thớt mới") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Tiêu đề thớt") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        label = { Text("Nội dung") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(onClick = { showEmoticons = !showEmoticons }) {
                        Icon(Icons.Filled.EmojiEmotions, contentDescription = null)
                        Text(if (showEmoticons) " Ẩn biểu cảm" else " Chèn biểu cảm")
                    }
                    AnimatedVisibility(visible = showEmoticons) {
                        EmoticonPicker(
                            emoticonsByPack = viewModel.emoticonsByPack,
                            onSelectEmoticon = { code ->
                                message = if (message.isEmpty() || message.endsWith(" ")) {
                                    "$message$code "
                                } else {
                                    "$message $code "
                                }
                            },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.createThread(title, message) },
                    enabled = title.isNotBlank() && message.isNotBlank() && !state.isCreatingThread,
                ) {
                    Text(if (state.isCreatingThread) "Đang đăng..." else "Đăng thớt")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissCreateThreadDialog) {
                    Text("Hủy")
                }
            },
        )
    }
}
