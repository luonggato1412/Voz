package com.vozreader.ui.screen.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.vozreader.ui.components.ErrorView
import com.vozreader.ui.components.LoadingView
import com.vozreader.ui.components.PaginationBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var forumDropdownExpanded by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                title = { Text("Tìm kiếm VOZ") },
            )
        },
        bottomBar = {
            if (state.results.isNotEmpty() && state.pagination.totalPages > 1) {
                PaginationBar(
                    pagination = state.pagination,
                    onSelectPage = viewModel::navigatePage,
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = state.keywords,
                    onValueChange = viewModel::updateKeywords,
                    label = { Text("Từ khóa") },
                    placeholder = { Text("Nhập nội dung cần tìm...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = state.author,
                        onValueChange = viewModel::updateAuthor,
                        label = { Text("Thành viên") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )

                    Box {
                        OutlinedButton(onClick = { forumDropdownExpanded = true }) {
                            Text(
                                text = state.selectedForum?.title ?: "Tất cả box",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                        }
                        DropdownMenu(
                            expanded = forumDropdownExpanded,
                            onDismissRequest = { forumDropdownExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Tất cả chuyên mục") },
                                onClick = {
                                    viewModel.selectForum(null)
                                    forumDropdownExpanded = false
                                },
                            )
                            state.availableForums.forEach { forum ->
                                DropdownMenuItem(
                                    text = { Text(forum.title) },
                                    onClick = {
                                        viewModel.selectForum(forum)
                                        forumDropdownExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { viewModel.setTitleOnly(!state.titleOnly) },
                    ) {
                        Checkbox(
                            checked = state.titleOnly,
                            onCheckedChange = viewModel::setTitleOnly,
                        )
                        Text("Chỉ tìm tiêu đề", style = MaterialTheme.typography.bodySmall)
                    }

                    Button(
                        onClick = { viewModel.submitSearch() },
                        enabled = !state.isLoading,
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null)
                        Text(" Tìm kiếm")
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            when {
                state.isLoading -> LoadingView("Đang tìm kiếm...")
                state.error != null -> ErrorView(
                    message = state.error!!,
                    onRetry = { viewModel.submitSearch() },
                )
                state.hasSearched && state.results.isEmpty() -> EmptyView("Không tìm thấy kết quả phù hợp.")
                !state.hasSearched -> EmptyView("Nhập từ khóa hoặc tên thành viên rồi nhấn Tìm kiếm.")
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(
                        items = state.results,
                        key = { it.id },
                    ) { item ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenUrl(item.url) },
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                item.snippet?.let { snippet ->
                                    Text(
                                        text = snippet,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    item.forumName?.let { fname ->
                                        BadgePill(
                                            text = fname,
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                    }
                                    val meta = buildString {
                                        item.authorName?.let { append(it) }
                                        item.timeText?.let {
                                            if (isNotEmpty()) append(" • ")
                                            append(it)
                                        }
                                    }
                                    if (meta.isNotEmpty()) {
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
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
