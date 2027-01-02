package com.vozreader.ui.screen.inbox

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.vozreader.ui.components.BbCodeBlocksRenderer
import com.vozreader.ui.components.EmoticonPicker
import com.vozreader.ui.components.EmptyView
import com.vozreader.ui.components.ErrorView
import com.vozreader.ui.components.LoadingView
import com.vozreader.ui.components.LocalImgurAlbumRepository
import com.vozreader.ui.components.PaginationBar
import com.vozreader.ui.components.UserAvatar
import com.vozreader.ui.screen.gallery.GalleryImageItem
import com.vozreader.ui.screen.gallery.ThreadImageExtractor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationDetailScreen(
    onBack: () -> Unit,
    onOpenImage: (url: String, title: String?, galleryItems: List<GalleryImageItem>) -> Unit,
    onOpenUrl: (url: String) -> Unit,
    viewModel: ConversationDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val imgurRepository = LocalImgurAlbumRepository.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showEmoticons by remember { mutableStateOf(false) }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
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
                            text = state.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (state.participants.isNotEmpty()) {
                            Text(
                                text = state.participants.joinToString(", "),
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding(),
            ) {
                if (state.pagination.totalPages > 1) {
                    PaginationBar(
                        pagination = state.pagination,
                        onSelectPage = { page -> viewModel.loadPage(page) },
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 2.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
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
                                Icon(Icons.Filled.EmojiEmotions, contentDescription = "Biểu cảm")
                            }
                            OutlinedTextField(
                                value = state.replyDraft,
                                onValueChange = viewModel::updateReplyDraft,
                                placeholder = { Text("Trả lời tin nhắn...") },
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
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Gửi")
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        when {
            state.isLoading && state.messages.isEmpty() -> LoadingView(
                message = "Đang tải hội thoại...",
                modifier = Modifier.padding(innerPadding),
            )

            state.error != null && state.messages.isEmpty() -> ErrorView(
                message = state.error!!,
                onRetry = viewModel::refresh,
                modifier = Modifier.padding(innerPadding),
            )

            state.messages.isEmpty() -> EmptyView(
                message = "Chưa có tin nhắn nào.",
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
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(
                        items = state.messages,
                        key = { "cmsg_${it.id}" },
                    ) { msg ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            tonalElevation = 1.dp,
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    UserAvatar(
                                        username = msg.author.username,
                                        avatarUrl = msg.author.avatarUrl,
                                        sizeDp = 34,
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = msg.author.username,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        msg.createdAt?.let { time ->
                                            Text(
                                                text = time,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                androidx.compose.foundation.text.selection.SelectionContainer {
                                    BbCodeBlocksRenderer(
                                        blocks = msg.contentBlocks,
                                        onOpenImage = { url, title ->
                                            val items = ThreadImageExtractor.extractFromMessages(
                                                messages = state.messages,
                                                cachedImgurAlbum = { albumId -> imgurRepository?.getCachedAlbum(albumId) },
                                            )
                                            onOpenImage(url, title, items)
                                        },
                                        onOpenUrl = onOpenUrl,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
