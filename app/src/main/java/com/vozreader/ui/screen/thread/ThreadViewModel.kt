package com.vozreader.ui.screen.thread

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vozreader.data.local.EmoticonCatalog
import com.vozreader.data.local.EmoticonItem
import com.vozreader.data.repository.AuthRepository
import com.vozreader.data.repository.ForumRepository
import com.vozreader.data.repository.IgnoreFilter
import com.vozreader.data.repository.InteractionRepository
import com.vozreader.data.repository.UserDataRepository
import com.vozreader.domain.model.BbCodeBlock
import com.vozreader.domain.model.Pagination
import com.vozreader.domain.model.Post
import com.vozreader.domain.model.Visitor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ThreadUiState(
    val threadId: Long = 0L,
    val title: String = "",
    val prefix: String? = null,
    val forumTitle: String? = null,
    val posts: List<Post> = emptyList(),
    val visiblePosts: List<Post> = emptyList(),
    val hiddenByIgnoreCount: Int = 0,
    val onlyOpFilter: Boolean = false,
    val isBookmarked: Boolean = false,
    val pagination: Pagination = Pagination(),
    val currentPagePath: String? = null,
    val isLocked: Boolean = false,
    val isWatched: Boolean = false,
    val anchorPostId: Long? = null,
    val scrollEventId: Long = 0L,
    val visitor: Visitor = Visitor(),
    val replyDraft: String = "",
    val selectedMultiQuoteIds: Set<Long> = emptySet(),
    val isSendingReply: Boolean = false,
    val isFetchingMultiQuote: Boolean = false,
    val isMutatingPost: Boolean = false,
    val editingPost: Post? = null,
    val deletingPost: Post? = null,
    val reactionsDialogPost: Post? = null,
    val isLoadingReactions: Boolean = false,
    val reactionsDetail: com.vozreader.domain.model.PostReactionsDetail? = null,
    val reactionsError: String? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val snackbarMessage: String? = null,
)

@HiltViewModel
class ThreadViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val forumRepository: ForumRepository,
    private val authRepository: AuthRepository,
    private val interactionRepository: InteractionRepository,
    private val userDataRepository: UserDataRepository,
    private val appearancePreferences: com.vozreader.data.local.AppearancePreferencesRepository,
    emoticonCatalog: EmoticonCatalog,
) : ViewModel() {

    private val threadId: Long = checkNotNull(savedStateHandle.get<Long>("threadId"))
    private val initialPage: Int = savedStateHandle.get<Int>("page") ?: 1
    private val openUnread: Boolean = savedStateHandle.get<Boolean>("unread") ?: false
    private val initialTitle: String = savedStateHandle.get<String>("title").orEmpty()

    val emoticonsByPack: Map<String, List<EmoticonItem>> = emoticonCatalog.emoticonsByPack

    private val localState = MutableStateFlow(
        ThreadUiState(
            threadId = threadId,
            title = initialTitle.ifBlank { "Thớt #$threadId" },
            visitor = authRepository.visitor.value,
        ),
    )

    val uiState: StateFlow<ThreadUiState> = combine(
        localState,
        authRepository.visitor,
        userDataRepository.observeBookmark(threadId),
        userDataRepository.ignoreRules,
    ) { state, visitor, bookmark, ignoreRules ->
        val afterIgnore = state.posts.filterNot { IgnoreFilter.shouldHidePost(it, ignoreRules) }
        val hiddenIgnored = state.posts.size - afterIgnore.size
        val finalVisible = if (state.onlyOpFilter) {
            afterIgnore.filter { it.author.isOp }
        } else {
            afterIgnore
        }
        state.copy(
            visitor = visitor,
            isBookmarked = bookmark != null,
            visiblePosts = finalVisible,
            hiddenByIgnoreCount = hiddenIgnored,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = localState.value,
    )

    private var loadPageJob: kotlinx.coroutines.Job? = null
    private var prefetchJob: kotlinx.coroutines.Job? = null

    init {
        loadPage(page = initialPage, unread = openUnread, refresh = false)
    }

    fun loadPage(page: Int, unread: Boolean = false, refresh: Boolean = false) {
        val targetPage = page.coerceAtLeast(1)
        val previousPage = localState.value.pagination.currentPage
        val hadPostsBefore = localState.value.posts.isNotEmpty()
        val movingForward = unread || targetPage >= previousPage

        loadPageJob?.cancel()
        prefetchJob?.cancel()

        if (refresh) {
            forumRepository.invalidateThreadCache(threadId)
        } else if (!unread) {
            forumRepository.getCachedThreadDetail(threadId = threadId, page = targetPage)?.let { cached ->
                val resolvedTitle = cached.title.ifBlank { localState.value.title }
                val shouldScroll = !hadPostsBefore || cached.pagination.currentPage != previousPage
                localState.update {
                    it.copy(
                        title = resolvedTitle,
                        prefix = cached.prefix,
                        forumTitle = cached.forumTitle,
                        posts = cached.posts,
                        pagination = cached.pagination,
                        currentPagePath = extractRequestPath(cached.meta.finalUrl) ?: it.currentPagePath,
                        isLocked = cached.isLocked,
                        isWatched = cached.isWatched,
                        anchorPostId = cached.anchorPostId,
                        scrollEventId = if (shouldScroll) it.scrollEventId + 1L else it.scrollEventId,
                        isLoading = false,
                        isRefreshing = false,
                        error = null,
                    )
                }
                viewModelScope.launch {
                    userDataRepository.recordThreadVisit(
                        threadId = threadId,
                        title = resolvedTitle,
                        forumName = cached.forumTitle,
                        lastPage = cached.pagination.currentPage,
                        lastPostId = cached.anchorPostId ?: cached.posts.lastOrNull()?.id,
                    )
                }
                scheduleAdjacentPrefetch(
                    currentPage = cached.pagination.currentPage,
                    totalPages = cached.pagination.totalPages,
                    movingForward = movingForward,
                )
                return
            }
        }

        loadPageJob = viewModelScope.launch {
            localState.update {
                it.copy(
                    isLoading = !refresh,
                    isRefreshing = refresh,
                    error = null,
                )
            }
            try {
                val detail = forumRepository.getThreadDetail(
                    threadId = threadId,
                    page = targetPage,
                    unread = unread,
                    forceRefresh = refresh,
                )
                val resolvedTitle = detail.title.ifBlank { localState.value.title }
                val shouldScroll = !hadPostsBefore || unread || detail.pagination.currentPage != previousPage
                localState.update {
                    it.copy(
                        title = resolvedTitle,
                        prefix = detail.prefix,
                        forumTitle = detail.forumTitle,
                        posts = detail.posts,
                        pagination = detail.pagination,
                        currentPagePath = extractRequestPath(detail.meta.finalUrl) ?: it.currentPagePath,
                        isLocked = detail.isLocked,
                        isWatched = detail.isWatched,
                        anchorPostId = detail.anchorPostId,
                        scrollEventId = if (shouldScroll) it.scrollEventId + 1L else it.scrollEventId,
                        isLoading = false,
                        isRefreshing = false,
                        error = null,
                    )
                }
                userDataRepository.recordThreadVisit(
                    threadId = threadId,
                    title = resolvedTitle,
                    forumName = detail.forumTitle,
                    lastPage = detail.pagination.currentPage,
                    lastPostId = detail.anchorPostId ?: detail.posts.lastOrNull()?.id,
                )
                scheduleAdjacentPrefetch(
                    currentPage = detail.pagination.currentPage,
                    totalPages = detail.pagination.totalPages,
                    movingForward = movingForward,
                )
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                localState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = e.message ?: "Không thể tải nội dung thớt.",
                    )
                }
            }
        }
    }

    private fun scheduleAdjacentPrefetch(
        currentPage: Int,
        totalPages: Int,
        movingForward: Boolean,
    ) {
        val prefetchCount = appearancePreferences.appearanceSettings.value.prefetchPages
        val targets = com.vozreader.data.repository.PagePrefetchPlanner.computeTargetPages(
            currentPage = currentPage,
            totalPages = totalPages,
            prefetchCount = prefetchCount,
            movingForward = movingForward,
        )
        if (targets.isEmpty()) return

        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch {
            forumRepository.prefetchThreadPages(threadId = threadId, pages = targets)
        }
    }

    fun refresh() {
        loadPage(page = localState.value.pagination.currentPage, unread = false, refresh = true)
    }

    fun toggleOpFilter() {
        localState.update { state ->
            val next = !state.onlyOpFilter
            state.copy(
                onlyOpFilter = next,
                snackbarMessage = if (next) "Đang lọc: Chỉ xem bài chủ thớt (OP)" else "Đã tắt lọc chủ thớt",
            )
        }
    }

    fun toggleBookmark() {
        viewModelScope.launch {
            val state = localState.value
            val saved = userDataRepository.toggleBookmark(
                threadId = threadId,
                title = state.title,
                forumName = state.forumTitle,
                lastPage = state.pagination.currentPage,
                lastPostId = state.posts.lastOrNull()?.id,
            )
            localState.update {
                it.copy(
                    snackbarMessage = if (saved) {
                        "Đã lưu Bookmark (Trang ${state.pagination.currentPage})"
                    } else {
                        "Đã bỏ Bookmark thớt này"
                    },
                )
            }
        }
    }

    fun ignoreAuthor(post: Post) {
        viewModelScope.launch {
            userDataRepository.ignoreUser(post.author.userId, post.author.username)
            localState.update {
                it.copy(snackbarMessage = "Đã thêm ${post.author.username} vào danh sách chặn")
            }
        }
    }

    fun updateReplyDraft(text: String) {
        localState.update { it.copy(replyDraft = text) }
    }

    fun appendEmoticon(code: String) {
        localState.update { state ->
            val sep = if (state.replyDraft.isEmpty() || state.replyDraft.endsWith(" ") || state.replyDraft.endsWith("\n")) {
                ""
            } else {
                " "
            }
            state.copy(replyDraft = "${state.replyDraft}$sep$code ")
        }
    }

    fun quotePost(post: Post) {
        val snippet = extractPlainPostText(post)
        val quoteTag = buildQuoteBbCode(post, snippet)
        localState.update { state ->
            val prefix = if (state.replyDraft.isBlank()) "" else "${state.replyDraft.trimEnd()}\n\n"
            state.copy(replyDraft = "$prefix$quoteTag\n")
        }
    }

    fun toggleMultiQuote(postId: Long) {
        localState.update { state ->
            val updated = state.selectedMultiQuoteIds.toMutableSet()
            if (!updated.add(postId)) {
                updated.remove(postId)
            }
            state.copy(selectedMultiQuoteIds = updated)
        }
    }

    fun insertMultiQuotes() {
        val ids = localState.value.selectedMultiQuoteIds.toList()
        if (ids.isEmpty() || localState.value.isFetchingMultiQuote) return

        viewModelScope.launch {
            localState.update { it.copy(isFetchingMultiQuote = true) }
            try {
                val fetched = interactionRepository.fetchMultiQuote(
                    threadId = threadId,
                    postIds = ids,
                    currentPage = localState.value.pagination.currentPage,
                )
                val inserted = fetched.ifBlank {
                    val postMap = localState.value.posts.associateBy { it.id }
                    ids.mapNotNull { id -> postMap[id]?.let { buildQuoteBbCode(it, extractPlainPostText(it)) } }
                        .joinToString("\n\n")
                }
                localState.update { state ->
                    val prefix = if (state.replyDraft.isBlank()) "" else "${state.replyDraft.trimEnd()}\n\n"
                    state.copy(
                        replyDraft = if (inserted.isNotBlank()) "$prefix$inserted\n" else state.replyDraft,
                        selectedMultiQuoteIds = emptySet(),
                        isFetchingMultiQuote = false,
                        snackbarMessage = "Đã chèn ${ids.size} trích dẫn (Multi-quote)",
                    )
                }
            } catch (e: Exception) {
                localState.update {
                    it.copy(
                        isFetchingMultiQuote = false,
                        snackbarMessage = "Lỗi lấy Multi-quote: ${e.message}",
                    )
                }
            }
        }
    }

    fun sendReply() {
        val draft = localState.value.replyDraft.trim()
        if (draft.isEmpty() || localState.value.isSendingReply) return

        viewModelScope.launch {
            localState.update { it.copy(isSendingReply = true) }
            try {
                interactionRepository.replyToThread(
                    threadId = threadId,
                    rawMessage = draft,
                    currentPage = localState.value.pagination.currentPage,
                    requestUri = currentRequestUri(),
                )
                localState.update {
                    it.copy(
                        replyDraft = "",
                        selectedMultiQuoteIds = emptySet(),
                        isSendingReply = false,
                        snackbarMessage = "Đã gửi trả lời thành công",
                    )
                }
                loadPage(page = localState.value.pagination.totalPages.coerceAtLeast(1), unread = false, refresh = true)
            } catch (e: Exception) {
                localState.update {
                    it.copy(
                        isSendingReply = false,
                        snackbarMessage = "Gửi trả lời thất bại: ${e.message}",
                    )
                }
            }
        }
    }

    fun reactToPost(post: Post, reactionId: Int = com.vozreader.domain.model.VozReactionType.HEART.id) {
        viewModelScope.launch {
            try {
                val result = interactionRepository.reactToPost(
                    postId = post.id,
                    reactionId = reactionId,
                    requestUri = currentRequestUri(),
                    reactUrl = post.reactUrl,
                )
                val updatedFragmentHtml = result.response.html?.content?.takeIf { it.isNotBlank() }
                val parsedBar = updatedFragmentHtml?.let { html ->
                    runCatching { forumRepository.parseReactionsBarFragment(html) }.getOrNull()
                }
                val reactionLabel = com.vozreader.domain.model.VozReactionType
                    .fromIdOrLabel(reactionId, null)
                    .label
                    .lowercase()

                forumRepository.invalidateThreadCache(threadId)
                localState.update { state ->
                    val updatedPosts = state.posts.map { p ->
                        if (p.id == post.id) {
                            p.copy(
                                isReacted = result.reacted,
                                myReactionId = result.reactionId,
                                reactionSummary = if (parsedBar != null) parsedBar.first else p.reactionSummary,
                                reactions = if (parsedBar != null) parsedBar.second else p.reactions,
                            )
                        } else {
                            p
                        }
                    }
                    state.copy(
                        posts = updatedPosts,
                        snackbarMessage = result.message
                            ?: if (result.reacted) {
                                "Đã $reactionLabel bài #${post.numberInThread ?: post.id}"
                            } else {
                                "Đã bỏ cảm xúc"
                            },
                    )
                }
            } catch (e: Exception) {
                localState.update { it.copy(snackbarMessage = "Thả cảm xúc thất bại: ${e.message}") }
            }
        }
    }

    fun openPostReactions(post: Post) {
        localState.update {
            it.copy(
                reactionsDialogPost = post,
                isLoadingReactions = true,
                reactionsDetail = null,
                reactionsError = null,
            )
        }
        viewModelScope.launch {
            try {
                val detail = forumRepository.getPostReactions(
                    postId = post.id,
                    reactionsUrl = post.reactionsUrl,
                )
                localState.update {
                    if (it.reactionsDialogPost?.id != post.id) it
                    else it.copy(
                        isLoadingReactions = false,
                        reactionsDetail = detail,
                        reactionsError = null,
                    )
                }
            } catch (e: Exception) {
                localState.update {
                    if (it.reactionsDialogPost?.id != post.id) it
                    else it.copy(
                        isLoadingReactions = false,
                        reactionsError = e.message ?: "Không thể tải danh sách cảm xúc.",
                    )
                }
            }
        }
    }

    fun dismissPostReactions() {
        localState.update {
            it.copy(
                reactionsDialogPost = null,
                isLoadingReactions = false,
                reactionsDetail = null,
                reactionsError = null,
            )
        }
    }

    fun startEditPost(post: Post) {
        localState.update { it.copy(editingPost = post) }
    }

    fun dismissEditPost() {
        localState.update { it.copy(editingPost = null) }
    }

    fun submitEditPost(post: Post, newContent: String) {
        if (localState.value.isMutatingPost) return
        viewModelScope.launch {
            localState.update { it.copy(isMutatingPost = true) }
            try {
                interactionRepository.editPost(
                    postId = post.id,
                    rawMessage = newContent,
                    requestUri = currentRequestUri(),
                )
                localState.update {
                    it.copy(
                        isMutatingPost = false,
                        editingPost = null,
                        snackbarMessage = "Đã cập nhật bài viết",
                    )
                }
                refresh()
            } catch (e: Exception) {
                localState.update {
                    it.copy(
                        isMutatingPost = false,
                        snackbarMessage = "Sửa bài thất bại: ${e.message}",
                    )
                }
            }
        }
    }

    fun startDeletePost(post: Post) {
        localState.update { it.copy(deletingPost = post) }
    }

    fun dismissDeletePost() {
        localState.update { it.copy(deletingPost = null) }
    }

    fun confirmDeletePost(post: Post, reason: String) {
        if (localState.value.isMutatingPost) return
        viewModelScope.launch {
            localState.update { it.copy(isMutatingPost = true) }
            try {
                interactionRepository.deletePost(
                    postId = post.id,
                    reason = reason,
                    requestUri = currentRequestUri(),
                )
                localState.update {
                    it.copy(
                        isMutatingPost = false,
                        deletingPost = null,
                        snackbarMessage = "Đã xóa bài viết",
                    )
                }
                refresh()
            } catch (e: Exception) {
                localState.update {
                    it.copy(
                        isMutatingPost = false,
                        snackbarMessage = "Xóa bài thất bại: ${e.message}",
                    )
                }
            }
        }
    }

    fun consumeSnackbar() {
        localState.update { it.copy(snackbarMessage = null) }
    }

    fun extractPlainPostText(post: Post): String {
        return post.contentBlocks
            .filterIsInstance<BbCodeBlock.TextBlock>()
            .joinToString("\n") { it.plainText() }
            .trim()
    }

    private fun buildQuoteBbCode(post: Post, body: String): String {
        val memberPart = post.author.userId?.let { ", member: $it" }.orEmpty()
        return "[QUOTE=\"${post.author.username}, post: ${post.id}$memberPart\"]$body[/QUOTE]"
    }

    private fun currentRequestUri(): String {
        localState.value.currentPagePath?.takeIf { it.startsWith("/") }?.let { return it }
        val page = localState.value.pagination.currentPage
        return if (page <= 1) "/t/$threadId/" else "/t/$threadId/page-$page"
    }

    private fun extractRequestPath(finalUrl: String?): String? {
        val raw = finalUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching {
            val uri = java.net.URI(raw)
            val path = uri.rawPath?.takeIf { it.startsWith("/") } ?: return null
            val query = uri.rawQuery?.takeIf { it.isNotEmpty() }
            if (query != null) "$path?$query" else path
        }.getOrNull()
    }
}
