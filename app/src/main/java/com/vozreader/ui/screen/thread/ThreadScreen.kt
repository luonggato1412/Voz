package com.vozreader.ui.screen.thread

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vozreader.domain.model.VozReactionType
import com.vozreader.ui.components.EmoticonPicker
import com.vozreader.ui.components.EmptyView
import com.vozreader.ui.components.ErrorView
import com.vozreader.ui.components.LoadingView
import com.vozreader.ui.components.LocalPauseAnimatedImages
import com.vozreader.ui.components.NavyPaginationStrip
import com.vozreader.ui.components.PostCard
import com.vozreader.ui.components.SwipePageContainer
import com.vozreader.ui.components.UserAvatar
import com.vozreader.ui.components.VozReactionIcon
import com.vozreader.ui.theme.LocalVozColors
import androidx.compose.material3.TopAppBarDefaults

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ThreadScreen(
    onBack: () -> Unit,
    onOpenImage: (url: String, title: String?) -> Unit,
    onOpenUrl: (url: String) -> Unit,
    viewModel: ThreadViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val vozColors = LocalVozColors.current
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showEmoticons by remember { mutableStateOf(false) }
    var lastHandledScrollEventId by rememberSaveable { mutableLongStateOf(0L) }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    LaunchedEffect(state.scrollEventId) {
        if (state.scrollEventId > 0L &&
            state.scrollEventId != lastHandledScrollEventId &&
            state.visiblePosts.isNotEmpty()
        ) {
            lastHandledScrollEventId = state.scrollEventId
            val anchorIdx = state.anchorPostId?.let { targetId ->
                state.visiblePosts.indexOfFirst { it.id == targetId }
            } ?: -1
            if (anchorIdx >= 0) {
                listState.scrollToItem(anchorIdx)
            } else {
                listState.scrollToItem(0)
            }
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
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (state.isLocked) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = "Thớt đã khóa",
                                        tint = vozColors.onHeader,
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
                                if (state.onlyOpFilter) {
                                    if (isNotEmpty()) append(" • ")
                                    append("Chỉ OP")
                                }
                            }
                            if (sub.isNotEmpty()) {
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = vozColors.onHeader.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = viewModel::toggleOpFilter) {
                            Icon(
                                imageVector = Icons.Filled.FilterAlt,
                                contentDescription = "Chỉ xem bài chủ thớt (OP)",
                                tint = if (state.onlyOpFilter) {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                } else {
                                    vozColors.onHeader
                                },
                            )
                        }
                        IconButton(onClick = viewModel::toggleBookmark) {
                            Icon(
                                imageVector = if (state.isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                contentDescription = "Lưu Bookmark",
                                tint = vozColors.onHeader,
                            )
                        }
                        IconButton(onClick = viewModel::refresh) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Làm mới")
                        }
                    },
                )

                if (state.posts.isNotEmpty()) {
                    NavyPaginationStrip(
                        pagination = state.pagination,
                        onSelectPage = { page -> viewModel.loadPage(page = page, unread = false) },
                    )
                }
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding(),
            ) {
                if (state.visitor.isLoggedIn && !state.isLocked && state.posts.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 2.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            if (state.selectedMultiQuoteIds.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    AssistChip(
                                        onClick = viewModel::insertMultiQuotes,
                                        enabled = !state.isFetchingMultiQuote,
                                        leadingIcon = {
                                            Icon(
                                                Icons.Filled.FormatQuote,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        },
                                        label = {
                                            Text(
                                                if (state.isFetchingMultiQuote) {
                                                    "Đang lấy Multi-quote..."
                                                } else {
                                                    "Chèn Multi-quote (${state.selectedMultiQuoteIds.size})"
                                                },
                                            )
                                        },
                                    )
                                }
                            }

                            AnimatedVisibility(visible = showEmoticons) {
                                EmoticonPicker(
                                    emoticonsByPack = viewModel.emoticonsByPack,
                                    onSelectEmoticon = viewModel::appendEmoticon,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(onClick = { showEmoticons = !showEmoticons }) {
                                    Icon(
                                        imageVector = Icons.Filled.EmojiEmotions,
                                        contentDescription = "Chọn emoticon",
                                    )
                                }
                                OutlinedTextField(
                                    value = state.replyDraft,
                                    onValueChange = viewModel::updateReplyDraft,
                                    placeholder = { Text("Trả lời nhanh...") },
                                    maxLines = 4,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                if (state.isSendingReply) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    IconButton(
                                        onClick = viewModel::sendReply,
                                        enabled = state.replyDraft.isNotBlank(),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = "Gửi trả lời",
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.navigationBarsPadding())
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

            else -> SwipePageContainer(
                pagination = state.pagination,
                onPrevPage = { viewModel.loadPage(page = state.pagination.currentPage - 1, unread = false) },
                onNextPage = { viewModel.loadPage(page = state.pagination.currentPage + 1, unread = false) },
                enabled = !state.isLoading && !state.isRefreshing,
                modifier = Modifier.padding(innerPadding),
            ) {
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                CompositionLocalProvider(
                    LocalPauseAnimatedImages provides listState.isScrollInProgress,
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (state.onlyOpFilter || state.hiddenByIgnoreCount > 0) {
                            item(key = "filter_banner") {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                    shape = MaterialTheme.shapes.small,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        val info = buildString {
                                            if (state.onlyOpFilter) {
                                                append("Đang lọc bài chủ thớt (OP)")
                                            }
                                            if (state.hiddenByIgnoreCount > 0) {
                                                if (isNotEmpty()) append(" • ")
                                                append("Đã ẩn ${state.hiddenByIgnoreCount} bài theo danh sách chặn")
                                            }
                                        }
                                        Text(
                                            text = info,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (state.onlyOpFilter) {
                                            TextButton(onClick = viewModel::toggleOpFilter) {
                                                Text("Hiện tất cả", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (state.visiblePosts.isEmpty()) {
                            item(key = "filtered_empty") {
                                Text(
                                    text = if (state.onlyOpFilter) {
                                        "Không có bài viết nào của chủ thớt (OP) trên trang này."
                                    } else {
                                        "Tất cả bài viết trên trang này đã bị ẩn theo danh sách chặn."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(24.dp),
                                )
                            }
                        } else {
                            items(
                                items = state.visiblePosts,
                                key = { "post_${it.id}" },
                            ) { post ->
                                val isOwnPost = state.visitor.isLoggedIn &&
                                    state.visitor.userId != null &&
                                    state.visitor.userId == post.author.userId
                                PostCard(
                                    post = post,
                                    onOpenImage = onOpenImage,
                                    onOpenUrl = onOpenUrl,
                                    isHighlighted = state.anchorPostId == post.id,
                                    isLoggedIn = state.visitor.isLoggedIn,
                                    isOwnPost = isOwnPost,
                                    isMultiQuoteSelected = state.selectedMultiQuoteIds.contains(post.id),
                                    onReact = { reactionId -> viewModel.reactToPost(post, reactionId) },
                                    onOpenReactions = { viewModel.openPostReactions(post) },
                                    onQuote = if (!state.isLocked) {
                                        { viewModel.quotePost(post) }
                                    } else {
                                        null
                                    },
                                    onToggleMultiQuote = if (!state.isLocked) {
                                        { viewModel.toggleMultiQuote(post.id) }
                                    } else {
                                        null
                                    },
                                    onEdit = { viewModel.startEditPost(post) },
                                    onDelete = { viewModel.startDeletePost(post) },
                                    onIgnoreUser = { viewModel.ignoreAuthor(post) },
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

    state.editingPost?.let { postToEdit ->
        var editedText by remember(postToEdit.id) {
            mutableStateOf(viewModel.extractPlainPostText(postToEdit))
        }
        AlertDialog(
            onDismissRequest = viewModel::dismissEditPost,
            title = { Text("Sửa bài viết #${postToEdit.numberInThread ?: postToEdit.id}") },
            text = {
                OutlinedTextField(
                    value = editedText,
                    onValueChange = { editedText = it },
                    label = { Text("Nội dung mới") },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.submitEditPost(postToEdit, editedText) },
                    enabled = editedText.isNotBlank() && !state.isMutatingPost,
                ) {
                    Text(if (state.isMutatingPost) "Đang lưu..." else "Lưu")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissEditPost) {
                    Text("Hủy")
                }
            },
        )
    }

    state.deletingPost?.let { postToDelete ->
        var reason by remember(postToDelete.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = viewModel::dismissDeletePost,
            title = { Text("Xóa bài viết #${postToDelete.numberInThread ?: postToDelete.id}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Bạn có chắc muốn xóa bài viết này không?")
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Lý do (không bắt buộc)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.confirmDeletePost(postToDelete, reason) },
                    enabled = !state.isMutatingPost,
                ) {
                    Text(
                        text = if (state.isMutatingPost) "Đang xóa..." else "Xóa",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDeletePost) {
                    Text("Hủy")
                }
            },
        )
    }

    state.reactionsDialogPost?.let { targetPost ->
        var selectedFilter by remember(targetPost.id) { mutableStateOf<VozReactionType?>(null) }
        AlertDialog(
            onDismissRequest = viewModel::dismissPostReactions,
            title = { Text("Cảm xúc bài #${targetPost.numberInThread ?: targetPost.id}") },
            text = {
                when {
                    state.isLoadingReactions -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            Text("Đang tải danh sách cảm xúc...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    state.reactionsError != null -> {
                        Text(
                            text = state.reactionsError!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    else -> {
                        val detail = state.reactionsDetail
                        val allUsers = detail?.users.orEmpty()
                        val filteredUsers = if (selectedFilter == null) {
                            allUsers
                        } else {
                            allUsers.filter { it.reaction.type == selectedFilter }
                        }
                        val heartCount = detail?.countsByType?.get(VozReactionType.HEART)
                            ?: allUsers.count { it.reaction.type == VozReactionType.HEART }
                        val brickCount = detail?.countsByType?.get(VozReactionType.BRICK)
                            ?: allUsers.count { it.reaction.type == VozReactionType.BRICK }
                        val totalCount = detail?.countsByType?.values?.sum()?.takeIf { it > 0 }
                            ?: allUsers.size

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (totalCount > 0) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    FilterChip(
                                        selected = selectedFilter == null,
                                        onClick = { selectedFilter = null },
                                        label = { Text("Tất cả ($totalCount)", style = MaterialTheme.typography.labelSmall) },
                                    )
                                    if (heartCount > 0) {
                                        FilterChip(
                                            selected = selectedFilter == VozReactionType.HEART,
                                            onClick = { selectedFilter = VozReactionType.HEART },
                                            leadingIcon = {
                                                VozReactionIcon(type = VozReactionType.HEART, size = 14.dp)
                                            },
                                            label = { Text("Ưng ($heartCount)", style = MaterialTheme.typography.labelSmall) },
                                        )
                                    }
                                    if (brickCount > 0) {
                                        FilterChip(
                                            selected = selectedFilter == VozReactionType.BRICK,
                                            onClick = { selectedFilter = VozReactionType.BRICK },
                                            leadingIcon = {
                                                VozReactionIcon(type = VozReactionType.BRICK, size = 14.dp)
                                            },
                                            label = { Text("Gạch ($brickCount)", style = MaterialTheme.typography.labelSmall) },
                                        )
                                    }
                                }
                            }

                            if (filteredUsers.isEmpty()) {
                                Text(
                                    text = targetPost.reactionSummary ?: "Chưa có dữ liệu cảm xúc chi tiết.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 280.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(
                                        items = filteredUsers,
                                        key = { "${it.username}_${it.reaction.id}" },
                                    ) { entry ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                UserAvatar(
                                                    username = entry.username,
                                                    avatarUrl = entry.avatarUrl,
                                                    sizeDp = 28,
                                                )
                                                Text(
                                                    text = entry.username,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            VozReactionIcon(
                                                type = entry.reaction.type,
                                                size = 16.dp,
                                                imageUrl = entry.reaction.imageUrl,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissPostReactions) {
                    Text("Đóng")
                }
            },
        )
    }
}
