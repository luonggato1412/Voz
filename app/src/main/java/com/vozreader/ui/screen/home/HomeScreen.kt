package com.vozreader.ui.screen.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import com.vozreader.domain.model.ForumNode
import com.vozreader.ui.components.BadgePill
import com.vozreader.ui.components.EmptyView
import com.vozreader.ui.components.ErrorView
import com.vozreader.ui.components.LoadingView
import com.vozreader.ui.components.PaginationBar
import com.vozreader.ui.components.ThreadItemRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenForum: (forumId: Long, title: String) -> Unit,
    onOpenThread: (threadId: Long, title: String, unread: Boolean) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenAuth: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenConversations: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "VozReader",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        if (state.visitor.isLoggedIn && !state.visitor.username.isNullOrBlank()) {
                            Text(
                                text = state.visitor.username!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSearch) {
                        Icon(Icons.Filled.Search, contentDescription = "Tìm kiếm")
                    }
                    IconButton(onClick = onOpenLibrary) {
                        Icon(Icons.Filled.Bookmarks, contentDescription = "Bookmark & Lịch sử")
                    }
                    IconButton(onClick = onOpenAlerts) {
                        BadgedBox(
                            badge = {
                                if (state.visitor.alertsUnread > 0) {
                                    Badge {
                                        Text(
                                            text = if (state.visitor.alertsUnread > 99) "99+" else state.visitor.alertsUnread.toString(),
                                        )
                                    }
                                }
                            },
                        ) {
                            Icon(Icons.Filled.Notifications, contentDescription = "Thông báo")
                        }
                    }
                    IconButton(onClick = onOpenConversations) {
                        BadgedBox(
                            badge = {
                                if (state.visitor.conversationsUnread > 0) {
                                    Badge {
                                        Text(
                                            text = if (state.visitor.conversationsUnread > 99) "99+" else state.visitor.conversationsUnread.toString(),
                                        )
                                    }
                                }
                            },
                        ) {
                            Icon(Icons.Filled.Email, contentDescription = "Hộp thư")
                        }
                    }
                    IconButton(onClick = onOpenAuth) {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = if (state.visitor.isLoggedIn) "Tài khoản" else "Đăng nhập",
                            tint = if (state.visitor.isLoggedIn) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Cài đặt",
                        )
                    }
                },
            )
        },
        bottomBar = {
            if (state.selectedTab == HomeTab.WHATS_NEW && state.whatsNewThreads.isNotEmpty()) {
                PaginationBar(
                    pagination = state.whatsNewPagination,
                    onSelectPage = viewModel::navigateWhatsNewPage,
                    allowDirectJump = false,
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            PrimaryTabRow(selectedTabIndex = state.selectedTab.ordinal) {
                HomeTab.entries.forEach { tab ->
                    Tab(
                        selected = state.selectedTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = { Text(tab.label) },
                        icon = {
                            Icon(
                                imageVector = if (tab == HomeTab.FORUMS) Icons.Filled.Forum else Icons.Filled.Whatshot,
                                contentDescription = tab.label,
                            )
                        },
                    )
                }
            }

            when (state.selectedTab) {
                HomeTab.FORUMS -> ForumsTabContent(
                    state = state,
                    onRefresh = { viewModel.loadForums(refresh = true) },
                    onRetry = { viewModel.loadForums(refresh = false) },
                    onOpenForum = onOpenForum,
                )

                HomeTab.WHATS_NEW -> WhatsNewTabContent(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ForumsTabContent(
    state: HomeUiState,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onOpenForum: (Long, String) -> Unit,
) {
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
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                state.categories.forEach { category ->
                    item(key = "cat_${category.id}") {
                        Text(
                            text = category.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                    items(
                        items = category.forums,
                        key = { "forum_${category.id}_${it.id}" },
                    ) { forum ->
                        ForumNodeCard(
                            forum = forum,
                            onOpenForum = onOpenForum,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ForumNodeCard(
    forum: ForumNode,
    onOpenForum: (Long, String) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenForum(forum.id, forum.title) },
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = forum.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                forum.threadCountText?.let { count ->
                    BadgePill(
                        text = "$count thớt",
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            forum.description?.let { desc ->
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            forum.lastPostTitle?.let { lastTitle ->
                val meta = buildString {
                    forum.lastPostAuthor?.let { append(it) }
                    forum.lastPostTime?.let {
                        if (isNotEmpty()) append(" • ")
                        append(it)
                    }
                }
                Text(
                    text = "Mới nhất: $lastTitle" + if (meta.isNotEmpty()) " ($meta)" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (forum.subForums.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    forum.subForums.forEach { sub ->
                        AssistChip(
                            onClick = { onOpenForum(sub.id, sub.title) },
                            label = {
                                Text(
                                    text = sub.title,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WhatsNewTabContent(
    state: HomeUiState,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onOpenForum: (Long, String) -> Unit,
    onOpenThread: (Long, String, Boolean) -> Unit,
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
                    ThreadItemRow(
                        thread = thread,
                        onClick = { onOpenThread(thread.id, thread.title, thread.isUnread) },
                        onForumClick = onOpenForum,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
        }
    }
}
