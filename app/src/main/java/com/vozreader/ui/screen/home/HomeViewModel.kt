package com.vozreader.ui.screen.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vozreader.data.local.AppearancePreferencesRepository
import com.vozreader.data.repository.AuthRepository
import com.vozreader.data.repository.ForumRepository
import com.vozreader.data.repository.UserDataRepository
import com.vozreader.domain.model.ForumCategory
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

enum class HomeTab(val label: String) {
    FORUMS("Chuyên mục"),
    WHATS_NEW("Bài mới"),
}

data class HomeUiState(
    val selectedTab: HomeTab = HomeTab.FORUMS,
    val visitor: Visitor = Visitor(),
    val categories: List<ForumCategory> = emptyList(),
    val collapsedCategoryIds: Set<Long> = emptySet(),
    val isLoadingForums: Boolean = false,
    val isRefreshingForums: Boolean = false,
    val forumsError: String? = null,
    val whatsNewThreads: List<ThreadItem> = emptyList(),
    val readPagesByThreadId: Map<Long, Int> = emptyMap(),
    val whatsNewPagination: Pagination = Pagination(),
    val isLoadingWhatsNew: Boolean = false,
    val isRefreshingWhatsNew: Boolean = false,
    val whatsNewError: String? = null,
    val snackbarMessage: String? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val forumRepository: ForumRepository,
    private val authRepository: AuthRepository,
    private val appearancePreferences: AppearancePreferencesRepository,
    userDataRepository: UserDataRepository,
) : ViewModel() {

    private val localState = MutableStateFlow(HomeUiState(visitor = authRepository.visitor.value))
    val uiState: StateFlow<HomeUiState> = combine(
        localState,
        authRepository.visitor,
        userDataRepository.readPagesByThreadId,
    ) { state, visitor, readPages ->
        state.copy(
            visitor = visitor,
            readPagesByThreadId = readPages,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = localState.value,
    )

    private var hasLoadedWhatsNew = false

    init {
        loadForums(refresh = false)
    }

    fun selectTab(tab: HomeTab) {
        localState.update { it.copy(selectedTab = tab) }
        if (tab == HomeTab.WHATS_NEW && !hasLoadedWhatsNew && !localState.value.isLoadingWhatsNew) {
            loadWhatsNew(pageUrl = null, refresh = false)
        }
    }

    fun toggleCategoryCollapsed(categoryId: Long) {
        localState.update { state ->
            val updated = state.collapsedCategoryIds.toMutableSet()
            if (!updated.add(categoryId)) {
                updated.remove(categoryId)
            }
            state.copy(collapsedCategoryIds = updated)
        }
    }

    fun loadForums(refresh: Boolean = false) {
        viewModelScope.launch {
            localState.update {
                it.copy(
                    isLoadingForums = !refresh && it.categories.isEmpty(),
                    isRefreshingForums = refresh,
                    forumsError = null,
                )
            }
            try {
                val page = forumRepository.getForumList()
                localState.update {
                    it.copy(
                        categories = page.categories,
                        isLoadingForums = false,
                        isRefreshingForums = false,
                        forumsError = null,
                    )
                }
            } catch (e: Exception) {
                localState.update {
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
            localState.update {
                it.copy(
                    isLoadingWhatsNew = !refresh && (it.whatsNewThreads.isEmpty() || pageUrl != null),
                    isRefreshingWhatsNew = refresh,
                    whatsNewError = null,
                )
            }
            try {
                val page = forumRepository.getWhatsNewPosts(pageUrl = pageUrl)
                hasLoadedWhatsNew = true
                localState.update {
                    it.copy(
                        whatsNewThreads = page.stickyThreads + page.normalThreads,
                        whatsNewPagination = page.pagination,
                        isLoadingWhatsNew = false,
                        isRefreshingWhatsNew = false,
                        whatsNewError = null,
                    )
                }
            } catch (e: Exception) {
                localState.update {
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
        val pagination = localState.value.whatsNewPagination
        val url = when {
            targetPage > pagination.currentPage -> pagination.nextPageUrl
            targetPage < pagination.currentPage -> pagination.prevPageUrl
            else -> null
        }
        loadWhatsNew(pageUrl = url, refresh = false)
    }

    fun setHomeAsDefault() {
        viewModelScope.launch {
            appearancePreferences.clearDefaultForum()
            localState.update { it.copy(snackbarMessage = "Đã đặt Trang chủ làm màn hình mặc định") }
        }
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
            localState.update { it.copy(snackbarMessage = "Đã đăng xuất tài khoản") }
        }
    }

    fun consumeSnackbar() {
        localState.update { it.copy(snackbarMessage = null) }
    }
}
