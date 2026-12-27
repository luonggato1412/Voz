package com.vozreader.ui.screen.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vozreader.data.repository.AuthRepository
import com.vozreader.data.repository.InboxRepository
import com.vozreader.domain.model.ConversationItem
import com.vozreader.domain.model.Pagination
import com.vozreader.domain.model.Visitor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ConversationsUiState(
    val visitor: Visitor = Visitor(),
    val conversations: List<ConversationItem> = emptyList(),
    val pagination: Pagination = Pagination(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class ConversationsViewModel @Inject constructor(
    private val inboxRepository: InboxRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConversationsUiState(visitor = authRepository.visitor.value))
    val uiState: StateFlow<ConversationsUiState> = _uiState.asStateFlow()

    init {
        loadPage(1, refresh = false)
    }

    fun loadPage(page: Int, refresh: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    visitor = authRepository.visitor.value,
                    isLoading = !refresh,
                    isRefreshing = refresh,
                    error = null,
                )
            }
            try {
                val result = inboxRepository.getConversations(page = page.coerceAtLeast(1))
                _uiState.update {
                    it.copy(
                        visitor = result.meta.visitor,
                        conversations = result.conversations,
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
                        error = e.message ?: "Không thể tải hộp thư.",
                    )
                }
            }
        }
    }

    fun refresh() = loadPage(_uiState.value.pagination.currentPage, refresh = true)
}
