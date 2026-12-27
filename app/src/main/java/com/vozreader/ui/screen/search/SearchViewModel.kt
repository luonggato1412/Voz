package com.vozreader.ui.screen.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vozreader.data.repository.ForumRepository
import com.vozreader.data.repository.SearchRepository
import com.vozreader.domain.model.ForumNode
import com.vozreader.domain.model.Pagination
import com.vozreader.domain.model.SearchResultItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SearchUiState(
    val keywords: String = "",
    val author: String = "",
    val selectedForum: ForumNode? = null,
    val availableForums: List<ForumNode> = emptyList(),
    val titleOnly: Boolean = false,
    val results: List<SearchResultItem> = emptyList(),
    val pagination: Pagination = Pagination(),
    val hasSearched: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val searchRepository: SearchRepository,
    private val forumRepository: ForumRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    init {
        loadAvailableForums()
    }

    private fun loadAvailableForums() {
        viewModelScope.launch {
            try {
                val forums = forumRepository.getForumList().categories.flatMap { it.forums }
                _uiState.update { it.copy(availableForums = forums) }
            } catch (_: Exception) {
                // Optional filter list; search still works without preloaded forum dropdown.
            }
        }
    }

    fun updateKeywords(value: String) {
        _uiState.update { it.copy(keywords = value) }
    }

    fun updateAuthor(value: String) {
        _uiState.update { it.copy(author = value) }
    }

    fun selectForum(forum: ForumNode?) {
        _uiState.update { it.copy(selectedForum = forum) }
    }

    fun setTitleOnly(enabled: Boolean) {
        _uiState.update { it.copy(titleOnly = enabled) }
    }

    fun submitSearch(pageUrl: String? = null) {
        val current = _uiState.value
        if (pageUrl == null && current.keywords.isBlank() && current.author.isBlank()) {
            _uiState.update { it.copy(error = "Hãy nhập từ khóa hoặc tên thành viên để tìm kiếm.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                val page = searchRepository.search(
                    keywords = current.keywords,
                    author = current.author,
                    forumId = current.selectedForum?.id,
                    titleOnly = current.titleOnly,
                    pageUrl = pageUrl,
                )
                _uiState.update {
                    it.copy(
                        results = page.results,
                        pagination = page.pagination,
                        hasSearched = true,
                        isLoading = false,
                        error = null,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        hasSearched = true,
                        error = e.message ?: "Tìm kiếm thất bại.",
                    )
                }
            }
        }
    }

    fun navigatePage(targetPage: Int) {
        val pagination = _uiState.value.pagination
        val url = when {
            targetPage > pagination.currentPage -> pagination.nextPageUrl
            targetPage < pagination.currentPage -> pagination.prevPageUrl
            else -> null
        } ?: return
        submitSearch(pageUrl = url)
    }
}
