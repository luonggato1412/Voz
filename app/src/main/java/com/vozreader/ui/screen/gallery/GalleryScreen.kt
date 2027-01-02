package com.vozreader.ui.screen.gallery

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    onBack: () -> Unit,
    viewModel: GalleryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    var chromeVisible by remember { mutableStateOf(true) }
    var isCurrentPageZoomed by remember { mutableStateOf(false) }
    var overflowExpanded by remember { mutableStateOf(false) }

    val totalCount = state.items.size
    val pagerState = rememberPagerState(
        initialPage = state.initialIndex.coerceIn(0, (totalCount - 1).coerceAtLeast(0)),
        pageCount = { totalCount.coerceAtLeast(1) },
    )
    val thumbListState = rememberLazyListState()

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page ->
                isCurrentPageZoomed = false
                viewModel.onPageChanged(page)
            }
    }

    LaunchedEffect(state.currentIndex, totalCount) {
        if (totalCount > 1 && state.currentIndex in 0 until totalCount) {
            thumbListState.animateScrollToItem(state.currentIndex)
        }
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeStatusMessage()
        }
    }

    fun shareCurrentImageUrl() {
        val url = state.currentItem?.url ?: return
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
        try {
            context.startActivity(Intent.createChooser(shareIntent, "Chia sẻ liên kết ảnh"))
        } catch (_: Exception) {
            // Ignore when no share target exists.
        }
    }

    Scaffold(
        containerColor = Color.Black,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            if (state.items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Không có hình ảnh để hiển thị.",
                        color = Color.White.copy(alpha = 0.8f),
                    )
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    userScrollEnabled = !isCurrentPageZoomed,
                    modifier = Modifier.fillMaxSize(),
                ) { pageIndex ->
                    val item = state.items[pageIndex]
                    val isActivePage = pagerState.currentPage == pageIndex
                    ZoomableGalleryPage(
                        imageUrl = item.url,
                        contentDescription = item.title ?: "Hình ảnh ${pageIndex + 1}",
                        isActivePage = isActivePage,
                        onZoomChanged = { zoomed ->
                            if (isActivePage) {
                                isCurrentPageZoomed = zoomed
                            }
                        },
                        onToggleChrome = { chromeVisible = !chromeVisible },
                    )
                }
            }

            // Overlay TopAppBar (auto-hides on single tap)
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                val activeItem = state.currentItem
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Black.copy(alpha = 0.72f),
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White,
                        actionIconContentColor = Color.White,
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Đóng")
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = if (totalCount > 1) {
                                    "${state.currentIndex + 1} / $totalCount"
                                } else {
                                    activeItem?.title ?: "Xem ảnh"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val subText = if (totalCount > 1) {
                                activeItem?.subtitle ?: activeItem?.title
                            } else {
                                activeItem?.subtitle
                            }
                            if (!subText.isNullOrBlank()) {
                                Text(
                                    text = subText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    actions = {
                        if (state.isSaving) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 10.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                                if (state.isBatchSaving) {
                                    Text(
                                        text = "${state.batchSaveCurrent}/${state.batchSaveTotal}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                    )
                                }
                            }
                        } else {
                            IconButton(onClick = viewModel::saveCurrentImage) {
                                Icon(Icons.Filled.Download, contentDescription = "Lưu ảnh về máy")
                            }
                        }

                        if (totalCount == 1) {
                            IconButton(onClick = ::shareCurrentImageUrl) {
                                Icon(Icons.Filled.Share, contentDescription = "Chia sẻ liên kết ảnh")
                            }
                        } else if (totalCount > 1) {
                            Box {
                                IconButton(onClick = { overflowExpanded = true }) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = "Tùy chọn")
                                }
                                DropdownMenu(
                                    expanded = overflowExpanded,
                                    onDismissRequest = { overflowExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Tải tất cả ($totalCount ảnh)") },
                                        enabled = !state.isSaving,
                                        onClick = {
                                            overflowExpanded = false
                                            viewModel.saveAllImages()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Chia sẻ liên kết ảnh") },
                                        onClick = {
                                            overflowExpanded = false
                                            shareCurrentImageUrl()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Mở ảnh trong trình duyệt") },
                                        onClick = {
                                            overflowExpanded = false
                                            val url = state.currentItem?.url ?: return@DropdownMenuItem
                                            try {
                                                uriHandler.openUri(url)
                                            } catch (_: Exception) {
                                                // Ignore when no browser handler is available.
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    },
                )
            }

            // Bottom Caption + Thumbnail Strip (when chrome is visible)
            val activeCaption = state.currentItem?.title
                ?.takeIf { it.isNotBlank() && totalCount > 1 }
            AnimatedVisibility(
                visible = chromeVisible && (totalCount > 1 || activeCaption != null),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.72f))
                        .navigationBarsPadding()
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (activeCaption != null) {
                        Text(
                            text = activeCaption,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.9f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 14.dp),
                        )
                    }

                    if (totalCount > 1) {
                        LazyRow(
                            state = thumbListState,
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            itemsIndexed(
                                items = state.items,
                                key = { idx, item -> "${idx}_${item.url}" },
                            ) { idx, item ->
                                val selected = idx == state.currentIndex
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFF1E1E1E),
                                    border = if (selected) {
                                        BorderStroke(2.dp, Color.White)
                                    } else {
                                        BorderStroke(0.5.dp, Color.White.copy(alpha = 0.25f))
                                    },
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            scope.launch {
                                                pagerState.animateScrollToPage(idx)
                                            }
                                        },
                                ) {
                                    AsyncImage(
                                        model = item.url,
                                        contentDescription = "Ảnh ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                alpha = if (selected) 1f else 0.58f
                                            },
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

@Composable
private fun ZoomableGalleryPage(
    imageUrl: String,
    contentDescription: String,
    isActivePage: Boolean,
    onZoomChanged: (Boolean) -> Unit,
    onToggleChrome: () -> Unit,
) {
    var scale by remember(imageUrl) { mutableFloatStateOf(1f) }
    var offset by remember(imageUrl) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var loadState by remember(imageUrl) { mutableIntStateOf(LOAD_STATE_LOADING) }

    LaunchedEffect(isActivePage) {
        if (!isActivePage) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    LaunchedEffect(scale, isActivePage) {
        if (isActivePage) {
            onZoomChanged(scale > 1.02f)
        }
    }

    fun clampOffset(raw: Offset, currentScale: Float): Offset {
        if (currentScale <= 1f || containerSize.width <= 0 || containerSize.height <= 0) {
            return Offset.Zero
        }
        val maxX = (containerSize.width * (currentScale - 1f)) / 2f
        val maxY = (containerSize.height * (currentScale - 1f)) / 2f
        return Offset(
            x = raw.x.coerceIn(-maxX, maxX),
            y = raw.y.coerceIn(-maxY, maxY),
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(imageUrl) {
                detectTapGestures(
                    onTap = { onToggleChrome() },
                    onDoubleTap = { tapPos ->
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            val targetScale = 2.5f
                            val centerX = containerSize.width / 2f
                            val centerY = containerSize.height / 2f
                            val rawOffset = Offset(
                                x = (centerX - tapPos.x) * (targetScale - 1f),
                                y = (centerY - tapPos.y) * (targetScale - 1f),
                            )
                            scale = targetScale
                            offset = clampOffset(rawOffset, targetScale)
                        }
                    },
                )
            }
            .pointerInput(imageUrl) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val isMultiTouch = pressedCount >= 2

                        if (isMultiTouch || scale > 1.02f) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()

                            if (isMultiTouch || panChange != Offset.Zero) {
                                val newScale = (scale * zoomChange).coerceIn(1f, 5f)
                                scale = newScale
                                offset = if (newScale > 1.02f) {
                                    clampOffset(offset + panChange, newScale)
                                } else {
                                    Offset.Zero
                                }
                                event.changes.forEach { change ->
                                    if (change.pressed) {
                                        change.consume()
                                    }
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = imageUrl,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            onState = { painterState ->
                loadState = when (painterState) {
                    is AsyncImagePainter.State.Loading -> LOAD_STATE_LOADING
                    is AsyncImagePainter.State.Success -> LOAD_STATE_SUCCESS
                    is AsyncImagePainter.State.Error -> LOAD_STATE_ERROR
                    AsyncImagePainter.State.Empty -> LOAD_STATE_LOADING
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y,
                ),
        )

        when (loadState) {
            LOAD_STATE_LOADING -> {
                CircularProgressIndicator(
                    color = Color.White.copy(alpha = 0.85f),
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(34.dp),
                )
            }
            LOAD_STATE_ERROR -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.BrokenImage,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(40.dp),
                    )
                    Text(
                        text = "Không tải được ảnh",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.78f),
                    )
                }
            }
        }
    }
}

private const val LOAD_STATE_LOADING = 0
private const val LOAD_STATE_SUCCESS = 1
private const val LOAD_STATE_ERROR = 2
