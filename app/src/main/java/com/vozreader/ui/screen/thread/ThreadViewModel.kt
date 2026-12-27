package com.vozreader.ui.screen.thread

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vozreader.data.repository.ForumRepository
import com.vozreader.domain.model.Pagination
import com.vozreader.domain.model.Post
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ThreadUiState(
    val threadId: Long = 0L,
    val title: String = "",
    val prefix: String? = null,
    val forumTitle: String? = null,
    val posts: List<Post> = emptyList(),
    val pagination: Pagination = Pagination(),
    val isLocked: Boolean = false,
    val isWatched: Boolean = false,
    val anchorPostId: Long? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class ThreadViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val forumRepository: ForumRepository,
) : ViewModel() {

    private val threadId: Long = checkNotNull(savedStateHandle.get<Long>("threadId"))
    private val initialPage: Int = savedStateHandle.get<Int>("page") ?: 1
    private val openUnread: Boolean = savedStateHandle.get<Boolean>("unread") ?: false
    private val initialTitle: String = savedStateHandle.get<String>("title").orEmpty()

    private val _uiState = MutableStateFlow(
        ThreadUiState(
            threadId = threadId,
            title = initialTitle.ifBlank { "Thớt #$threadId" },
        ),
    )
    val uiState: StateFlow<ThreadUiState> = _uiState.asStateFlow()

    init {
        loadPage(page = initialPage, unread = openUnread, refresh = false)
    }

    fun loadPage(page: Int, unread: Boolean = false, refresh: Boolean = false) {
        val targetPage = page.coerceAtLeast(1)
        viewModelScope.launch {
            _uiState.update {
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
                )
                _uiState.update {
                    it.copy(
                        title = detail.title.ifBlank { it.title },
                        prefix = detail.prefix,
                        forumTitle = detail.forumTitle,
                        posts = detail.posts,
                        pagination = detail.pagination,
                        isLocked = detail.isLocked,
                        isWatched = detail.isWatched,
                        anchorPostId = detail.anchorPostId,
                        isLoading = false,
                        isRefreshing = false,
                        error = null,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = e.message ?: "Không thể tải nội dung thớt.",
                    )
                }
            }
        }
    }

    fun refresh() {
        loadPage(page = _uiState.value.pagination.currentPage, unread = false, refresh = true)
    }
}
