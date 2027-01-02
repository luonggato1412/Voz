package com.vozreader.ui.screen.thread

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vozreader.domain.model.VozReactionType
import com.vozreader.ui.components.BadgePill
import com.vozreader.ui.components.EmoticonPicker
import com.vozreader.ui.components.EmptyView
import com.vozreader.ui.components.ErrorView
import com.vozreader.ui.components.LoadingView
import com.vozreader.ui.components.LocalImgurAlbumRepository
import com.vozreader.ui.components.LocalPauseAnimatedImages
import com.vozreader.ui.components.NavyPaginationStrip
import com.vozreader.ui.components.PostCard
import com.vozreader.ui.components.SwipePageContainer
import com.vozreader.ui.components.UserAvatar
import com.vozreader.ui.components.VozReactionIcon
import com.vozreader.ui.navigation.ExternalBrowserHelper
import com.vozreader.ui.navigation.VozShareHelper
import com.vozreader.ui.screen.gallery.GalleryImageItem
import com.vozreader.ui.screen.gallery.ThreadImageExtractor
import com.vozreader.ui.theme.LocalVozColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ThreadScreen(
    onBack: () -> Unit,
    onOpenImage: (url: String, title: String?, galleryItems: List<GalleryImageItem>) -> Unit,
    onOpenUrl: (url: String) -> Unit,
    viewModel: ThreadViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val vozColors = LocalVozColors.current
    val context = LocalContext.current
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val imgurRepository = LocalImgurAlbumRepository.current
    val listState = rememberLazyListState()
    val pullToRefreshState = rememberPullToRefreshState()
    val snackbarHostState = remember { SnackbarHostState() }

    var showEmoticons by remember { mutableStateOf(false) }
    var threadOverflowExpanded by remember { mutableStateOf(false) }
    var isComposerExpanded by rememberSaveable { mutableStateOf(false) }
    var wasSendingReply by remember { mutableStateOf(false) }
    var isHeaderVisible by rememberSaveable { mutableStateOf(true) }
    var headerHeightPx by remember { mutableIntStateOf(0) }
    var scrollAccumulatedPx by remember { mutableFloatStateOf(0f) }
    var lastHandledScrollEventId by rememberSaveable { mutableLongStateOf(0L) }

    val canReply = state.visitor.isLoggedIn && !state.isLocked && state.posts.isNotEmpty()
    val headerHeightDp = with(density) { headerHeightPx.toDp() }

    // Back gesture collapses expanded reply composer first before leaving the thread
    BackHandler(enabled = isComposerExpanded) {
        isComposerExpanded = false
        showEmoticons = false
    }

    // Collapse composer automatically after a reply finishes sending cleanly
    LaunchedEffect(state.isSendingReply, state.replyDraft) {
        if (wasSendingReply && !state.isSendingReply && state.replyDraft.isBlank()) {
            isComposerExpanded = false
            showEmoticons = false
        }
        wasSendingReply = state.isSendingReply
    }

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
            isHeaderVisible = true
            scrollAccumulatedPx = 0f
            val anchorIdx = state.anchorPostId?.let { targetId ->
                state.visiblePosts.indexOfFirst { it.id == targetId }
            } ?: -1
            if (anchorIdx >= 0) {
                val hasHeaderItem = state.pagination.currentPage == 1
                val hasFilterBanner = state.onlyOpFilter || state.hiddenByIgnoreCount > 0
                val extraOffset = (if (hasHeaderItem) 1 else 0) + (if (hasFilterBanner) 1 else 0)
                listState.scrollToItem(anchorIdx + extraOffset)
            } else {
                listState.scrollToItem(0)
            }
        }
    }

    val headerScrollConnection = remember(listState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy == 0f) return Offset.Zero

                // Always keep header visible near the very top of the page
                if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 40) {
                    if (!isHeaderVisible) isHeaderVisible = true
                    scrollAccumulatedPx = 0f
                    return Offset.Zero
                }

                // Reset accumulator when scroll direction reverses
                if ((dy < 0f && scrollAccumulatedPx > 0f) || (dy > 0f && scrollAccumulatedPx < 0f)) {
                    scrollAccumulatedPx = 0f
                }
                scrollAccumulatedPx += dy

                if (scrollAccumulatedPx < -32f && isHeaderVisible) {
                    isHeaderVisible = false
                    scrollAccumulatedPx = 0f
                } else if (scrollAccumulatedPx > 24f && !isHeaderVisible) {
                    isHeaderVisible = true
                    scrollAccumulatedPx = 0f
                }
                return Offset.Zero
            }
        }
    }

    val formattedTopTitle = remember(state.prefix, state.title) {
        val cleanTitle = state.title.trim()
        val prefix = state.prefix?.trim()?.takeIf { it.isNotEmpty() }
        if (prefix != null && !cleanTitle.startsWith("[")) {
            "[$prefix] $cleanTitle"
        } else {
            cleanTitle
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(headerScrollConnection),
        ) {
            // Main thread body
            when {
                state.isLoading && state.posts.isEmpty() -> LoadingView(
                    message = "Đang tải bài viết...",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = headerHeightDp),
                )

                state.error != null && state.posts.isEmpty() -> ErrorView(
                    message = state.error!!,
                    onRetry = { viewModel.loadPage(state.pagination.currentPage) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = headerHeightDp),
                )

                state.posts.isEmpty() -> EmptyView(
                    message = "Không có bài viết nào trên trang này.",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = headerHeightDp),
                )

                else -> SwipePageContainer(
                    pagination = state.pagination,
                    onPrevPage = { viewModel.loadPage(page = state.pagination.currentPage - 1, unread = false) },
                    onNextPage = { viewModel.loadPage(page = state.pagination.currentPage + 1, unread = false) },
                    enabled = !state.isLoading && !state.isRefreshing,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    PullToRefreshBox(
                        isRefreshing = state.isRefreshing,
                        onRefresh = viewModel::refresh,
                        state = pullToRefreshState,
                        indicator = {
                            PullToRefreshDefaults.Indicator(
                                state = pullToRefreshState,
                                isRefreshing = state.isRefreshing,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = headerHeightDp),
                            )
                        },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        CompositionLocalProvider(
                            LocalPauseAnimatedImages provides listState.isScrollInProgress,
                        ) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 10.dp,
                                    end = 10.dp,
                                    top = headerHeightDp + 10.dp,
                                    bottom = if (canReply) 88.dp else 24.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                // Full thread title header card on page 1 so long titles are never truncated
                                if (state.pagination.currentPage == 1) {
                                    item(key = "thread_title_card") {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(
                                                0.5.dp,
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                            ),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    state.prefix?.takeIf { it.isNotBlank() }?.let { prefix ->
                                                        BadgePill(
                                                            text = prefix,
                                                            containerColor = vozColors.prefixAccent.copy(alpha = 0.14f),
                                                            contentColor = vozColors.prefixAccent,
                                                        )
                                                    }
                                                    state.forumTitle?.takeIf { it.isNotBlank() }?.let { forumName ->
                                                        Text(
                                                            text = forumName,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f, fill = false),
                                                        )
                                                    }
                                                    if (state.isLocked) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Lock,
                                                            contentDescription = "Thớt đã khóa",
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(13.dp),
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = state.title,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                            }
                                        }
                                    }
                                }

                                if (state.onlyOpFilter || state.hiddenByIgnoreCount > 0) {
                                    item(key = "filter_banner") {
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                            shape = RoundedCornerShape(10.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 6.dp),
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
                                            onOpenImage = { url, title ->
                                                val pageImages = ThreadImageExtractor.extractFromPosts(
                                                    posts = state.visiblePosts,
                                                    cachedImgurAlbum = { albumId -> imgurRepository?.getCachedAlbum(albumId) },
                                                )
                                                onOpenImage(url, title, pageImages)
                                            },
                                            onOpenUrl = onOpenUrl,
                                            isHighlighted = state.anchorPostId == post.id,
                                            isLoggedIn = state.visitor.isLoggedIn,
                                            isOwnPost = isOwnPost,
                                            isMultiQuoteSelected = state.selectedMultiQuoteIds.contains(post.id),
                                            onReact = { reactionId -> viewModel.reactToPost(post, reactionId) },
                                            onOpenReactions = { viewModel.openPostReactions(post) },
                                            onQuote = if (!state.isLocked) {
                                                {
                                                    viewModel.quotePost(post)
                                                    isComposerExpanded = true
                                                }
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
                                            onCopyText = {
                                                val plain = VozShareHelper.extractPlainText(
                                                    blocks = post.contentBlocks,
                                                    includeQuotes = false,
                                                ).ifBlank {
                                                    VozShareHelper.extractPlainText(
                                                        blocks = post.contentBlocks,
                                                        includeQuotes = true,
                                                    )
                                                }
                                                if (plain.isNotBlank()) {
                                                    ExternalBrowserHelper.copyToClipboard(
                                                        context = context,
                                                        label = "Nội dung bài viết",
                                                        text = plain,
                                                    )
                                                    scope.launch {
                                                        snackbarHostState.showSnackbar("Đã sao chép nội dung bài viết.")
                                                    }
                                                } else {
                                                    scope.launch {
                                                        snackbarHostState.showSnackbar("Bài viết không có văn bản để sao chép.")
                                                    }
                                                }
                                            },
                                            onCopyLink = {
                                                val postUrl = VozShareHelper.buildPostUrl(post.id)
                                                ExternalBrowserHelper.copyToClipboard(
                                                    context = context,
                                                    label = "Link bài viết",
                                                    text = postUrl,
                                                )
                                                scope.launch {
                                                    snackbarHostState.showSnackbar("Đã sao chép liên kết bài viết.")
                                                }
                                            },
                                            onSharePost = {
                                                val sharePayload = VozShareHelper.buildPostShareText(
                                                    post = post,
                                                    threadTitle = state.title,
                                                )
                                                ExternalBrowserHelper.shareText(
                                                    context = context,
                                                    text = sharePayload,
                                                    chooserTitle = "Chia sẻ bài viết",
                                                )
                                            },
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
                                .padding(top = if (isHeaderVisible) headerHeightDp else 0.dp)
                                .height(2.dp)
                                .align(Alignment.TopCenter),
                        )
                    }
                }
            }

            // Subtle status-bar scrim while header is hidden so system icons stay legible
            if (!isHeaderVisible && state.posts.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.88f)),
                )
            }

            // Auto-hiding Top Header (TopAppBar + Compact NavyPaginationStrip)
            AnimatedVisibility(
                visible = isHeaderVisible || state.posts.isEmpty(),
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onSizeChanged { if (it.height > 0) headerHeightPx = it.height },
            ) {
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
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    if (state.isLocked) {
                                        Icon(
                                            imageVector = Icons.Filled.Lock,
                                            contentDescription = "Thớt đã khóa",
                                            tint = vozColors.onHeader,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                    Text(
                                        text = formattedTopTitle,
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
                                        color = vozColors.onHeader.copy(alpha = 0.82f),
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
                            Box {
                                IconButton(onClick = { threadOverflowExpanded = true }) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = "Tùy chọn thớt")
                                }
                                DropdownMenu(
                                    expanded = threadOverflowExpanded,
                                    onDismissRequest = { threadOverflowExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Làm mới") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Refresh,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = {
                                            threadOverflowExpanded = false
                                            viewModel.refresh()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Chia sẻ thớt") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Share,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = {
                                            threadOverflowExpanded = false
                                            ExternalBrowserHelper.shareText(
                                                context = context,
                                                text = VozShareHelper.buildThreadShareText(
                                                    title = state.title,
                                                    threadId = state.threadId,
                                                    page = state.pagination.currentPage,
                                                ),
                                                chooserTitle = "Chia sẻ thớt",
                                            )
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Sao chép liên kết thớt") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Link,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = {
                                            threadOverflowExpanded = false
                                            val threadUrl = VozShareHelper.buildThreadUrl(
                                                threadId = state.threadId,
                                                page = state.pagination.currentPage,
                                            )
                                            ExternalBrowserHelper.copyToClipboard(
                                                context = context,
                                                label = "Link thớt",
                                                text = threadUrl,
                                            )
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Đã sao chép liên kết thớt.")
                                            }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Mở trên trình duyệt") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        onClick = {
                                            threadOverflowExpanded = false
                                            val threadUrl = VozShareHelper.buildThreadUrl(
                                                threadId = state.threadId,
                                                page = state.pagination.currentPage,
                                            )
                                            ExternalBrowserHelper.openUrl(
                                                context = context,
                                                url = threadUrl,
                                                toolbarColorArgb = vozColors.headerBg.toArgb(),
                                                isDarkTheme = isDarkTheme,
                                            )
                                        },
                                    )
                                }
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
            }

            // Compact Corner Reply Button (FAB) when composer is collapsed
            AnimatedVisibility(
                visible = canReply && !isComposerExpanded,
                enter = scaleIn() + fadeIn(),
                exit = scaleOut() + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 16.dp),
            ) {
                Box {
                    FloatingActionButton(
                        onClick = { isComposerExpanded = true },
                        shape = RoundedCornerShape(16.dp),
                        containerColor = vozColors.fabContainer,
                        contentColor = vozColors.onFab,
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                        modifier = Modifier.size(52.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Reply,
                            contentDescription = "Trả lời nhanh",
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    // Badge for pending Multi-Quote selection or unsaved draft
                    val mqCount = state.selectedMultiQuoteIds.size
                    if (mqCount > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                            shape = CircleShape,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(20.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (mqCount > 9) "9+" else mqCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    } else if (state.replyDraft.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(2.dp)
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.tertiary),
                        )
                    }
                }
            }

            // Expandable Modern Pill Quick-Reply Composer
            AnimatedVisibility(
                visible = canReply && isComposerExpanded,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .imePadding(),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                    tonalElevation = 4.dp,
                    shadowElevation = 8.dp,
                    border = BorderStroke(
                        0.5.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Trả lời nhanh",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (state.selectedMultiQuoteIds.isNotEmpty()) {
                                    AssistChip(
                                        onClick = viewModel::insertMultiQuotes,
                                        enabled = !state.isFetchingMultiQuote,
                                        leadingIcon = {
                                            Icon(
                                                Icons.Filled.FormatQuote,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = if (state.isFetchingMultiQuote) {
                                                    "Đang chèn..."
                                                } else {
                                                    "Chèn MQ (${state.selectedMultiQuoteIds.size})"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        },
                                        modifier = Modifier.height(28.dp),
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        isComposerExpanded = false
                                        showEmoticons = false
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "Thu nhỏ khung trả lời",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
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
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (showEmoticons) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                    )
                                    .clickable { showEmoticons = !showEmoticons },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.EmojiEmotions,
                                    contentDescription = "Chọn emoticon",
                                    tint = if (showEmoticons) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(20.dp),
                                )
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 38.dp, max = 120.dp)
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (state.replyDraft.isEmpty()) {
                                        Text(
                                            text = "Viết trả lời...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                        )
                                    }
                                    BasicTextField(
                                        value = state.replyDraft,
                                        onValueChange = viewModel::updateReplyDraft,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        maxLines = 5,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }

                            val sendEnabled = state.replyDraft.isNotBlank() && !state.isSendingReply
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (sendEnabled) {
                                            vozColors.fabContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHighest
                                        },
                                    )
                                    .clickable(enabled = sendEnabled, onClick = viewModel::sendReply),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (state.isSendingReply) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Gửi trả lời",
                                        tint = if (sendEnabled) {
                                            vozColors.onFab
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                        },
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Snackbar positioned cleanly above FAB / bottom bar
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = if (isComposerExpanded) 112.dp else 76.dp),
            )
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
