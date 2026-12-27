package com.vozreader.ui.screen.forum

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vozreader.data.repository.ForumRepository
import com.vozreader.domain.model.ForumNode
import com.vozreader.domain.model.Pagination
import com.vozreader.domain.model.ThreadItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ForumUiState(
    val forumId: Long = 0L,
    val forumTitle: String = "",
    val subForums: List<ForumNode> = emptyList(),
    val stickyThreads: List<ThreadItem> = emptyList(),
    val normalThreads: List<ThreadItem> = emptyList(),
    val pagination: Pagination = Pagination(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class ForumViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val forumRepository: ForumRepository,
) : ViewModel() {

    private val forumId: Long = checkNotNull(savedStateHandle.get<Long>("forumId"))
    private val initialTitle: String = savedStateHandle.get<String>("title").orEmpty()

    private val _uiState = MutableStateFlow(
        ForumUiState(
            forumId = forumId,
            forumTitle = initialTitle.ifBlank { "Box #$forumId" },
        ),
    )
    val uiState: StateFlow<ForumUiState> = _uiState.asStateFlow()

    init {
        loadPage(page = 1, refresh = false)
    }

    fun loadPage(page: Int, refresh: Boolean = false) {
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
                val result = forumRepository.getForumThreads(forumId = forumId, page = targetPage)
                _uiState.update {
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
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = e.message ?: "Không thể tải danh sách thớt.",
                    )
                }
            }
        }
    }

    fun refresh() {
        loadPage(page = _uiState.value.pagination.currentPage, refresh = true)
    }
}
