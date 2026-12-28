package com.vozreader.ui.screen.home

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vozreader.domain.model.ForumNode
import com.vozreader.ui.components.EmptyView
import com.vozreader.ui.components.ErrorView
import com.vozreader.ui.components.LoadingView
import com.vozreader.ui.components.NavyPaginationStrip
import com.vozreader.ui.components.ThreadItemRow
import com.vozreader.ui.components.VozNavigationDrawerContent
import com.vozreader.ui.theme.LocalVozColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenForum: (forumId: Long, title: String) -> Unit,
    onOpenThread: (threadId: Long, title: String, unread: Boolean, startPage: Int) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenLibrary: (initialTab: Int) -> Unit,
    onOpenAuth: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenConversations: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenIgnoreList: () -> Unit,
    onCheckUpdate: () -> Unit = {},
    hasUpdateAvailable: Boolean = false,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val vozColors = LocalVozColors.current
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var overflowExpanded by remember { mutableStateOf(false) }
    var showQuickJumpDialog by remember { mutableStateOf(false) }
    val lastDrawerActionAt = remember { longArrayOf(0L) }

    fun canTriggerDrawerAction(minIntervalMs: Long = 300L): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now - lastDrawerActionAt[0] < minIntervalMs) return false
        lastDrawerActionAt[0] = now
        return true
    }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        if (!drawerState.isAnimationRunning) {
            scope.launch { drawerState.close() }
        }
    }

    fun openDrawerSafely() {
        if (!canTriggerDrawerAction()) return
        if (drawerState.currentValue == DrawerValue.Closed &&
            drawerState.targetValue == DrawerValue.Closed &&
            !drawerState.isAnimationRunning
        ) {
            scope.launch {
                drawerState.open()
            }
        }
    }

    fun closeDrawerAnd(action: () -> Unit) {
        if (!canTriggerDrawerAction()) return
        scope.launch {
            if (drawerState.isOpen || drawerState.isAnimationRunning) {
                drawerState.close()
            }
            action()
        }
    }

    val totalUnread = state.visitor.alertsUnread + state.visitor.conversationsUnread

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            VozNavigationDrawerContent(
                visitor = state.visitor,
                onSelectHome = { closeDrawerAnd { viewModel.selectTab(HomeTab.FORUMS) } },
                onSelectWhatsNew = { closeDrawerAnd { viewModel.selectTab(HomeTab.WHATS_NEW) } },
                onOpenQuickJump = { closeDrawerAnd { showQuickJumpDialog = true } },
                onOpenSearch = { closeDrawerAnd(onOpenSearch) },
                onOpenBookmarks = { closeDrawerAnd { onOpenLibrary(0) } },
                onOpenHistory = { closeDrawerAnd { onOpenLibrary(1) } },
                onOpenAlerts = { closeDrawerAnd(onOpenAlerts) },
                onOpenConversations = { closeDrawerAnd(onOpenConversations) },
                onOpenAuth = { closeDrawerAnd(onOpenAuth) },
                onLogout = { closeDrawerAnd(viewModel::logout) },
                onOpenSettings = { closeDrawerAnd(onOpenSettings) },
                onOpenIgnoreList = { closeDrawerAnd(onOpenIgnoreList) },
                onCheckUpdate = { closeDrawerAnd(onCheckUpdate) },
                hasUpdateAvailable = hasUpdateAvailable,
            )
        },
    ) {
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
                            IconButton(onClick = ::openDrawerSafely) {
                                BadgedBox(
                                    badge = {
                                        if (totalUnread > 0 || hasUpdateAvailable) {
                                            Badge()
                                        }
                                    },
                                ) {
                                    Icon(Icons.Filled.Menu, contentDescription = "Mở menu")
                                }
                            }
                        },
                        title = {
                            Text(
                                text = if (state.selectedTab == HomeTab.FORUMS) "VozReader" else "Bài viết mới",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        actions = {
                            Box {
                                IconButton(onClick = { overflowExpanded = true }) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = "Tùy chọn")
                                }
                                DropdownMenu(
                                    expanded = overflowExpanded,
                                    onDismissRequest = { overflowExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Làm mới") },
                                        onClick = {
                                            overflowExpanded = false
                                            if (state.selectedTab == HomeTab.FORUMS) {
                                                viewModel.loadForums(refresh = true)
                                            } else {
                                                viewModel.loadWhatsNew(pageUrl = null, refresh = true)
                                            }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (state.selectedTab == HomeTab.FORUMS) "Xem bài mới" else "Danh sách chuyên mục",
                                            )
                                        },
                                        onClick = {
                                            overflowExpanded = false
                                            viewModel.selectTab(
                                                if (state.selectedTab == HomeTab.FORUMS) HomeTab.WHATS_NEW else HomeTab.FORUMS,
                                            )
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Đặt làm chuyên mục mặc định") },
                                        onClick = {
                                            overflowExpanded = false
                                            viewModel.setHomeAsDefault()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Tìm kiếm") },
                                        onClick = {
                                            overflowExpanded = false
                                            onOpenSearch()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Kiểm tra cập nhật") },
                                        onClick = {
                                            overflowExpanded = false
                                            onCheckUpdate()
                                        },
                                    )
                                }
                            }
                        },
                    )

                    if (state.selectedTab == HomeTab.WHATS_NEW && state.whatsNewThreads.isNotEmpty()) {
                        NavyPaginationStrip(
                            pagination = state.whatsNewPagination,
                            onSelectPage = viewModel::navigateWhatsNewPage,
                            allowDirectJump = false,
                        )
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                when (state.selectedTab) {
                    HomeTab.FORUMS -> ForumsAccordionContent(
                        state = state,
                        onToggleCategory = viewModel::toggleCategoryCollapsed,
                        onRefresh = { viewModel.loadForums(refresh = true) },
                        onRetry = { viewModel.loadForums(refresh = false) },
                        onOpenForum = onOpenForum,
                    )

                    HomeTab.WHATS_NEW -> WhatsNewContent(
                        state = state,
                        onRefresh = { viewModel.loadWhatsNew(pageUrl = null, refresh = true) },
                        onRetry = { viewModel.loadWhatsNew(pageUrl = null, refresh = false) },
                        onOpenForum = onOpenForum,
                        onOpenThread = onOpenThread,
                    )
                }
            }
        }
    }

    if (showQuickJumpDialog) {
        QuickJumpDialog(
            onDismiss = { showQuickJumpDialog = false },
            onNavigate = { target ->
                showQuickJumpDialog = false
                when {
                    target.startsWith("http://", true) || target.startsWith("https://", true) -> {
                        onOpenUrl(target)
                    }
                    target.startsWith("f", true) -> {
                        target.drop(1).toLongOrNull()?.let { id -> onOpenForum(id, "Box #$id") }
                    }
                    target.startsWith("t", true) -> {
                        target.drop(1).toLongOrNull()?.let { id ->
                            val savedPage = state.readPagesByThreadId[id] ?: 1
                            onOpenThread(id, "Thớt #$id", false, savedPage)
                        }
                    }
                    target.toLongOrNull() != null -> {
                        val id = target.toLong()
                        onOpenForum(id, "Box #$id")
                    }
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ForumsAccordionContent(
    state: HomeUiState,
    onToggleCategory: (Long) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onOpenForum: (Long, String) -> Unit,
) {
    val vozColors = LocalVozColors.current

    when {
        state.isLoadingForums -> LoadingView("Đang tải chuyên mục...")
        state.forumsError != null && state.categories.isEmpty() -> ErrorView(
            message = state.forumsError,
            onRetry = onRetry,
        )
        state.categories.isEmpty() -> EmptyView("Không có chuyên mục nào.")
        else -> PullToRefreshBox(
            isRefreshing = state.isRefreshingForums,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item(key = "top_gap") {
                    Spacer(modifier = Modifier.height(2.dp))
                }
                state.categories.forEach { category ->
                    val isCollapsed = state.collapsedCategoryIds.contains(category.id)
                    item(key = "cat_header_${category.id}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(vozColors.sectionBarBg)
                                .clickable { onToggleCategory(category.id) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = category.title.uppercase(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = vozColors.onSectionBar,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = if (isCollapsed) {
                                    Icons.Filled.KeyboardArrowDown
                                } else {
                                    Icons.Filled.KeyboardArrowUp
                                },
                                contentDescription = if (isCollapsed) "Mở rộng" else "Thu gọn",
                                tint = vozColors.onSectionBar,
                            )
                        }
                    }

                    if (!isCollapsed) {
                        items(
                            items = category.forums,
                            key = { "forum_${category.id}_${it.id}" },
                        ) { forum ->
                            FlatForumRow(
                                forum = forum,
                                onOpenForum = onOpenForum,
                            )
                        }
                    } else {
                        item(key = "cat_sep_${category.id}") {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.surface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FlatForumRow(
    forum: ForumNode,
    onOpenForum: (Long, String) -> Unit,
) {
    val vozColors = LocalVozColors.current

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenForum(forum.id, forum.title) }
                .padding(start = 28.dp, end = 16.dp, top = 13.dp, bottom = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = forum.title,
                style = MaterialTheme.typography.bodyLarge,
                color = vozColors.forumTitleText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (forum.subForums.isNotEmpty()) {
            forum.subForums.forEach { sub ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenForum(sub.id, sub.title) }
                        .padding(start = 46.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "• ${sub.title}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = vozColors.metaText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WhatsNewContent(
    state: HomeUiState,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onOpenForum: (Long, String) -> Unit,
    onOpenThread: (Long, String, Boolean, Int) -> Unit,
) {
    when {
        state.isLoadingWhatsNew -> LoadingView("Đang tải bài viết mới...")
        state.whatsNewError != null && state.whatsNewThreads.isEmpty() -> ErrorView(
            message = state.whatsNewError,
            onRetry = onRetry,
        )
        state.whatsNewThreads.isEmpty() -> EmptyView("Chưa có bài viết mới.")
        else -> PullToRefreshBox(
            isRefreshing = state.isRefreshingWhatsNew,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(
                    items = state.whatsNewThreads,
                    key = { "wn_${it.id}" },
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
                        onForumClick = onOpenForum,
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

@Composable
private fun QuickJumpDialog(
    onDismiss: () -> Unit,
    onNavigate: (String) -> Unit,
) {
    var input by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chuyển đến nhanh") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Nhập ID Box (ví dụ: f17, f33), ID Thớt (ví dụ: t987654), hoặc dán link https://voz.vn/...",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("f17 hoặc https://voz.vn/t/...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onNavigate(input.trim()) },
                enabled = input.isNotBlank(),
            ) {
                Text("Đi tới")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        },
    )
}
