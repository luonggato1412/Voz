package com.vozreader.ui.screen.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vozreader.ui.components.BadgePill
import com.vozreader.ui.components.EmptyView
import com.vozreader.ui.theme.LocalVozColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    initialTab: Int = 0,
    onBack: () -> Unit,
    onOpenThreadAtPage: (threadId: Long, page: Int, title: String) -> Unit,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val vozColors = LocalVozColors.current
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }

    Scaffold(
        topBar = {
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
                title = { Text("Bookmark & Lịch sử") },
                actions = {
                    if (selectedTab == 1 && state.history.isNotEmpty()) {
                        TextButton(onClick = viewModel::clearAllHistory) {
                            Text("Xóa lịch sử", color = vozColors.onHeader)
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Bookmark (${state.bookmarks.size})") },
                    icon = { Icon(Icons.Filled.Bookmark, contentDescription = null) },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Lịch sử (${state.history.size})") },
                    icon = { Icon(Icons.Filled.History, contentDescription = null) },
                )
            }

            if (selectedTab == 0) {
                if (state.bookmarks.isEmpty()) {
                    EmptyView("Chưa có thớt nào được đánh dấu Bookmark.")
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(state.bookmarks, key = { "bm_${it.threadId}" }) { item ->
                            SavedThreadRow(
                                title = item.title,
                                forumName = item.forumName,
                                lastPage = item.lastPage,
                                onClick = { onOpenThreadAtPage(item.threadId, item.lastPage, item.title) },
                                onDelete = { viewModel.removeBookmark(item.threadId) },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            } else {
                if (state.history.isEmpty()) {
                    EmptyView("Lịch sử đọc trống (tự động lưu trong 30 ngày).")
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(state.history, key = { "hist_${it.threadId}" }) { item ->
                            SavedThreadRow(
                                title = item.title,
                                forumName = item.forumName,
                                lastPage = item.lastPage,
                                onClick = { onOpenThreadAtPage(item.threadId, item.lastPage, item.title) },
                                onDelete = { viewModel.removeHistory(item.threadId) },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedThreadRow(
    title: String,
    forumName: String?,
    lastPage: Int,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BadgePill(
                        text = "Đọc tới trang $lastPage",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    forumName?.let { fname ->
                        BadgePill(
                            text = fname,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Xóa",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
