package com.vozreader.ui.screen.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vozreader.data.repository.ForumRepository
import com.vozreader.domain.model.ForumCategory
import com.vozreader.domain.model.Pagination
import com.vozreader.domain.model.ThreadItem
import com.vozreader.domain.model.Visitor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class HomeTab(val label: String) {
    FORUMS("Chuyên mục"),
    WHATS_NEW("Bài mới"),
}

data class HomeUiState(
    val selectedTab: HomeTab = HomeTab.FORUMS,
    val visitor: Visitor = Visitor(),
    val categories: List<ForumCategory> = emptyList(),
    val isLoadingForums: Boolean = false,
    val isRefreshingForums: Boolean = false,
    val forumsError: String? = null,
    val whatsNewThreads: List<ThreadItem> = emptyList(),
    val whatsNewPagination: Pagination = Pagination(),
    val isLoadingWhatsNew: Boolean = false,
    val isRefreshingWhatsNew: Boolean = false,
    val whatsNewError: String? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val forumRepository: ForumRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var hasLoadedWhatsNew = false

    init {
        loadForums(refresh = false)
    }

    fun selectTab(tab: HomeTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        if (tab == HomeTab.WHATS_NEW && !hasLoadedWhatsNew && !_uiState.value.isLoadingWhatsNew) {
            loadWhatsNew(pageUrl = null, refresh = false)
        }
    }

    fun loadForums(refresh: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingForums = !refresh && it.categories.isEmpty(),
                    isRefreshingForums = refresh,
                    forumsError = null,
                )
            }
            try {
                val page = forumRepository.getForumList()
                _uiState.update {
                    it.copy(
                        categories = page.categories,
                        visitor = page.meta.visitor,
                        isLoadingForums = false,
                        isRefreshingForums = false,
                        forumsError = null,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingForums = false,
                        isRefreshingForums = false,
                        forumsError = e.message ?: "Không thể tải danh sách chuyên mục.",
                    )
                }
            }
        }
    }

    fun loadWhatsNew(pageUrl: String? = null, refresh: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingWhatsNew = !refresh && (it.whatsNewThreads.isEmpty() || pageUrl != null),
                    isRefreshingWhatsNew = refresh,
                    whatsNewError = null,
                )
            }
            try {
                val page = forumRepository.getWhatsNewPosts(pageUrl = pageUrl)
                hasLoadedWhatsNew = true
                _uiState.update {
                    it.copy(
                        whatsNewThreads = page.stickyThreads + page.normalThreads,
                        whatsNewPagination = page.pagination,
                        visitor = page.meta.visitor,
                        isLoadingWhatsNew = false,
                        isRefreshingWhatsNew = false,
                        whatsNewError = null,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingWhatsNew = false,
                        isRefreshingWhatsNew = false,
                        whatsNewError = e.message ?: "Không thể tải danh sách bài mới.",
                    )
                }
            }
        }
    }

    fun navigateWhatsNewPage(targetPage: Int) {
        val pagination = _uiState.value.whatsNewPagination
        val url = when {
            targetPage > pagination.currentPage -> pagination.nextPageUrl
            targetPage < pagination.currentPage -> pagination.prevPageUrl
            else -> null
        }
        loadWhatsNew(pageUrl = url, refresh = false)
    }
}
