package com.vozreader.ui.screen.forum

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.vozreader.ui.components.NavyPaginationStrip
import com.vozreader.ui.components.PageJumpDialog
import com.vozreader.ui.components.SwipePageContainer
import com.vozreader.ui.components.ThreadItemRow
import com.vozreader.ui.theme.LocalVozColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ForumScreen(
    onBack: () -> Unit,
    onOpenSubForum: (forumId: Long, title: String) -> Unit,
    onOpenThread: (threadId: Long, title: String, unread: Boolean, startPage: Int) -> Unit,
    viewModel: ForumViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val vozColors = LocalVozColors.current
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var filterMenuExpanded by remember { mutableStateOf(false) }
    var overflowMenuExpanded by remember { mutableStateOf(false) }
    var fabMenuExpanded by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var lastScrolledPage by rememberSaveable { mutableIntStateOf(state.pagination.currentPage) }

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
            onOpenThread(newId, newTitle, false, 1)
        }
    }

    LaunchedEffect(state.pagination.currentPage) {
        if (!state.isLoading && state.pagination.currentPage != lastScrolledPage) {
            lastScrolledPage = state.pagination.currentPage
            listState.scrollToItem(0)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = vozColors.headerBg,
                        titleContentColor = vozColors.onHeader,
                        navigationIconContentColor = vozColors.onHeader,
                        actionIconContentColor = vozColors.onHeader,
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                        }
                    },
                    title = {
                        Text(
                            text = state.forumTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        Box {
                            IconButton(onClick = { filterMenuExpanded = true }) {
                                Icon(Icons.Filled.FilterList, contentDescription = "Lọc thớt")
                            }
                            DropdownMenu(
                                expanded = filterMenuExpanded,
                                onDismissRequest = { filterMenuExpanded = false },
                            ) {
                                ForumThreadFilter.entries.forEach { filter ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (state.threadFilter == filter) "✓ ${filter.label}" else filter.label,
                                                fontWeight = if (state.threadFilter == filter) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        },
                                        onClick = {
                                            filterMenuExpanded = false
                                            viewModel.setThreadFilter(filter)
                                        },
                                    )
                                }
                            }
                        }

                        Box {
                            IconButton(onClick = { overflowMenuExpanded = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "Tùy chọn")
                            }
                            DropdownMenu(
                                expanded = overflowMenuExpanded,
                                onDismissRequest = { overflowMenuExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Làm mới") },
                                    onClick = {
                                        overflowMenuExpanded = false
                                        viewModel.refresh()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Đặt làm chuyên mục mặc định") },
                                    onClick = {
                                        overflowMenuExpanded = false
                                        viewModel.setAsDefaultForum()
                                    },
                                )
                                if (state.visitor.isLoggedIn) {
                                    DropdownMenuItem(
                                        text = { Text("Tạo thớt mới") },
                                        onClick = {
                                            overflowMenuExpanded = false
                                            viewModel.openCreateThreadDialog()
                                        },
                                    )
                                }
                            }
                        }
                    },
                )

                // Tier 2: Integrated VOZ Navy Pagination Strip (`|<  <  [ 1 / 1747 ]  >  >|`)
                NavyPaginationStrip(
                    pagination = state.pagination,
                    onSelectPage = { page -> viewModel.loadPage(page) },
                )
            }
        },
        floatingActionButton = {
            Box {
                FloatingActionButton(
                    onClick = { fabMenuExpanded = true },
                    shape = CircleShape,
                    containerColor = vozColors.fabContainer,
                    contentColor = vozColors.onFab,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                        contentDescription = "Thao tác nhanh",
                    )
                }
                DropdownMenu(
                    expanded = fabMenuExpanded,
                    onDismissRequest = { fabMenuExpanded = false },
                ) {
                    if (state.visitor.isLoggedIn) {
                        DropdownMenuItem(
                            text = { Text("Tạo thớt mới") },
                            onClick = {
                                fabMenuExpanded = false
                                viewModel.openCreateThreadDialog()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Đi tới trang...") },
                        onClick = {
                            fabMenuExpanded = false
                            showJumpDialog = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Lên đầu trang") },
                        onClick = {
                            fabMenuExpanded = false
                            scope.launch { listState.animateScrollToItem(0) }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Làm mới") },
                        onClick = {
                            fabMenuExpanded = false
                            viewModel.refresh()
                        },
                    )
                }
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

            else -> SwipePageContainer(
                pagination = state.pagination,
                onPrevPage = { viewModel.loadPage(state.pagination.currentPage - 1) },
                onNextPage = { viewModel.loadPage(state.pagination.currentPage + 1) },
                enabled = !state.isLoading && !state.isRefreshing,
                modifier = Modifier.padding(innerPadding),
            ) {
            if (!hasAnyThreads && state.subForums.isEmpty()) {
                EmptyView(
                    message = "Không có thớt nào phù hợp.",
                )
            } else {
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (state.subForums.isNotEmpty()) {
                        item(key = "subforums_section") {
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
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
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                    }

                    // Collapsible "CHỦ ĐỀ QUAN TRỌNG" bar (matching Screenshot 4)
                    if (state.stickyThreads.isNotEmpty()) {
                        item(key = "sticky_header_bar") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(vozColors.sectionBarBg)
                                    .clickable(onClick = viewModel::toggleStickyCollapsed)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.Flag,
                                        contentDescription = null,
                                        tint = vozColors.onSectionBar,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "CHỦ ĐỀ QUAN TRỌNG",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = vozColors.onSectionBar,
                                    )
                                }
                                Icon(
                                    imageVector = if (state.isStickyCollapsed) {
                                        Icons.Filled.KeyboardArrowDown
                                    } else {
                                        Icons.Filled.KeyboardArrowUp
                                    },
                                    contentDescription = if (state.isStickyCollapsed) "Mở rộng" else "Thu gọn",
                                    tint = vozColors.onSectionBar,
                                )
                            }
                        }

                        if (!state.isStickyCollapsed) {
                            items(
                                items = state.stickyThreads,
                                key = { "sticky_${it.id}" },
                            ) { thread ->
                                val savedPage = state.readPagesByThreadId[thread.id]
                                ThreadItemRow(
                                    thread = thread,
                                    lastReadPage = savedPage,
                                    onClick = {
                                        if (savedPage != null) {
                                            onOpenThread(thread.id, thread.title, false, savedPage)
                                        } else {
                                            onOpenThread(thread.id, thread.title, thread.isUnread, 1)
                                        }
                                    },
                                )
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                        }
                    }

                    if (state.normalThreads.isNotEmpty()) {
                        items(
                            items = state.normalThreads,
                            key = { "thread_${it.id}" },
                        ) { thread ->
                            val savedPage = state.readPagesByThreadId[thread.id]
                            ThreadItemRow(
                                thread = thread,
                                lastReadPage = savedPage,
                                onClick = {
                                    if (savedPage != null) {
                                        onOpenThread(thread.id, thread.title, false, savedPage)
                                    } else {
                                        onOpenThread(thread.id, thread.title, thread.isUnread, 1)
                                    }
                                },
                            )
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                    }
                }
            }
            }
                if (state.isLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .align(Alignment.TopCenter),
                    )
                }
            }
        }
    }

    if (showJumpDialog) {
        PageJumpDialog(
            currentPage = state.pagination.currentPage,
            totalPages = state.pagination.totalPages,
            onDismiss = { showJumpDialog = false },
            onConfirm = { page ->
                showJumpDialog = false
                viewModel.loadPage(page)
            },
        )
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
