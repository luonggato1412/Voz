package com.vozreader.ui.screen.forum

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vozreader.data.local.AppearancePreferencesRepository
import com.vozreader.data.local.EmoticonCatalog
import com.vozreader.data.local.EmoticonItem
import com.vozreader.data.repository.AuthRepository
import com.vozreader.data.repository.ForumRepository
import com.vozreader.data.repository.IgnoreFilter
import com.vozreader.data.repository.InteractionRepository
import com.vozreader.data.repository.UserDataRepository
import com.vozreader.domain.model.ForumNode
import com.vozreader.domain.model.Pagination
import com.vozreader.domain.model.ThreadItem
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

enum class ForumThreadFilter(val label: String) {
    ALL("Tất cả thớt"),
    UNREAD_ONLY("Chỉ chưa đọc"),
    HIDE_LOCKED("Ẩn thớt đã khóa"),
}

data class ForumUiState(
    val forumId: Long = 0L,
    val forumTitle: String = "",
    val subForums: List<ForumNode> = emptyList(),
    val stickyThreads: List<ThreadItem> = emptyList(),
    val normalThreads: List<ThreadItem> = emptyList(),
    val readPagesByThreadId: Map<Long, Int> = emptyMap(),
    val isStickyCollapsed: Boolean = false,
    val threadFilter: ForumThreadFilter = ForumThreadFilter.ALL,
    val pagination: Pagination = Pagination(),
    val visitor: Visitor = Visitor(),
    val isCreatingThread: Boolean = false,
    val showCreateDialog: Boolean = false,
    val createdThreadId: Long? = null,
    val createdThreadTitle: String? = null,
    val snackbarMessage: String? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class ForumViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val forumRepository: ForumRepository,
    private val authRepository: AuthRepository,
    private val interactionRepository: InteractionRepository,
    private val appearancePreferences: AppearancePreferencesRepository,
    userDataRepository: UserDataRepository,
    emoticonCatalog: EmoticonCatalog,
) : ViewModel() {

    private val forumId: Long = checkNotNull(savedStateHandle.get<Long>("forumId"))
    private val initialTitle: String = savedStateHandle.get<String>("title").orEmpty()

    val emoticonsByPack: Map<String, List<EmoticonItem>> = emoticonCatalog.emoticonsByPack

    private val localState = MutableStateFlow(
        ForumUiState(
            forumId = forumId,
            forumTitle = initialTitle.ifBlank { "Box #$forumId" },
            visitor = authRepository.visitor.value,
        ),
    )

    val uiState: StateFlow<ForumUiState> = combine(
        localState,
        authRepository.visitor,
        userDataRepository.ignoreRules,
        userDataRepository.readPagesByThreadId,
    ) { state, visitor, ignoreRules, readPages ->
        val filteredNormal = state.normalThreads
            .filterNot { IgnoreFilter.shouldHideThread(it, ignoreRules) }
            .filter { thread ->
                when (state.threadFilter) {
                    ForumThreadFilter.ALL -> true
                    ForumThreadFilter.UNREAD_ONLY -> thread.isUnread
                    ForumThreadFilter.HIDE_LOCKED -> !thread.isLocked
                }
            }
        state.copy(
            visitor = visitor,
            normalThreads = filteredNormal,
            readPagesByThreadId = readPages,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = localState.value,
    )

    private var loadPageJob: kotlinx.coroutines.Job? = null
    private var prefetchJob: kotlinx.coroutines.Job? = null

    init {
        loadPage(page = 1, refresh = false)
    }

    fun loadPage(page: Int, refresh: Boolean = false) {
        val targetPage = page.coerceAtLeast(1)
        val previousPage = localState.value.pagination.currentPage
        val movingForward = targetPage >= previousPage

        loadPageJob?.cancel()
        prefetchJob?.cancel()

        if (refresh) {
            forumRepository.invalidateForumCache(forumId)
        } else {
            forumRepository.getCachedForumThreads(forumId = forumId, page = targetPage)?.let { cached ->
                localState.update {
                    it.copy(
                        forumTitle = cached.forumTitle.ifBlank { it.forumTitle },
                        subForums = cached.subForums,
                        stickyThreads = cached.stickyThreads,
                        normalThreads = cached.normalThreads,
                        pagination = cached.pagination,
                        isLoading = false,
                        isRefreshing = false,
                        error = null,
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
                val result = forumRepository.getForumThreads(
                    forumId = forumId,
                    page = targetPage,
                    forceRefresh = refresh,
                )
                localState.update {
                    it.copy(
                        forumTitle = result.forumTitle.ifBlank { it.forumTitle },
                        subForums = result.subForums,
                        stickyThreads = result.stickyThreads,
                        normalThreads = result.normalThreads,
                        pagination = result.pagination,
                        isLoading = false,
                        isRefreshing = false,
                        error = null,
                    )
                }
                scheduleAdjacentPrefetch(
                    currentPage = result.pagination.currentPage,
                    totalPages = result.pagination.totalPages,
                    movingForward = movingForward,
                )
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                localState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = e.message ?: "Không thể tải danh sách thớt.",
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
            forumRepository.prefetchForumPages(forumId = forumId, pages = targets)
        }
    }

    fun refresh() {
        loadPage(page = localState.value.pagination.currentPage, refresh = true)
    }

    fun toggleStickyCollapsed() {
        localState.update { it.copy(isStickyCollapsed = !it.isStickyCollapsed) }
    }

    fun setThreadFilter(filter: ForumThreadFilter) {
        localState.update { it.copy(threadFilter = filter) }
    }

    fun setAsDefaultForum() {
        viewModelScope.launch {
            val title = localState.value.forumTitle
            appearancePreferences.setDefaultForum(forumId = forumId, forumTitle = title)
            localState.update {
                it.copy(snackbarMessage = "Đã đặt \"$title\" làm chuyên mục mặc định khi mở app")
            }
        }
    }

    fun openCreateThreadDialog() {
        localState.update { it.copy(showCreateDialog = true) }
    }

    fun dismissCreateThreadDialog() {
        localState.update { it.copy(showCreateDialog = false) }
    }

    fun createThread(title: String, message: String) {
        if (localState.value.isCreatingThread) return
        viewModelScope.launch {
            localState.update { it.copy(isCreatingThread = true) }
            try {
                val created = interactionRepository.createThread(
                    forumId = forumId,
                    title = title,
                    rawMessage = message,
                )
                forumRepository.invalidateForumCache(forumId)
                localState.update {
                    it.copy(
                        isCreatingThread = false,
                        showCreateDialog = false,
                        createdThreadId = created.threadId,
                        createdThreadTitle = title.trim(),
                        snackbarMessage = "Đã tạo thớt mới thành công",
                    )
                }
                if (created.threadId == null) {
                    refresh()
                }
            } catch (e: Exception) {
                localState.update {
                    it.copy(
                        isCreatingThread = false,
                        snackbarMessage = "Tạo thớt thất bại: ${e.message}",
                    )
                }
            }
        }
    }

    fun consumeCreatedThread() {
        localState.update { it.copy(createdThreadId = null, createdThreadTitle = null) }
    }

    fun consumeSnackbar() {
        localState.update { it.copy(snackbarMessage = null) }
    }
}
