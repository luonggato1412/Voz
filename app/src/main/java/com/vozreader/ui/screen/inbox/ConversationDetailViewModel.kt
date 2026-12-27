package com.vozreader.ui.screen.inbox

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vozreader.data.local.EmoticonCatalog
import com.vozreader.data.local.EmoticonItem
import com.vozreader.data.repository.InboxRepository
import com.vozreader.domain.model.ConversationMessage
import com.vozreader.domain.model.Pagination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ConversationDetailUiState(
    val conversationId: Long = 0L,
    val title: String = "",
    val participants: List<String> = emptyList(),
    val messages: List<ConversationMessage> = emptyList(),
    val pagination: Pagination = Pagination(),
    val replyDraft: String = "",
    val isSendingReply: Boolean = false,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val snackbarMessage: String? = null,
)

@HiltViewModel
class ConversationDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val inboxRepository: InboxRepository,
    emoticonCatalog: EmoticonCatalog,
) : ViewModel() {

    private val conversationId: Long = checkNotNull(savedStateHandle.get<Long>("conversationId"))
    private val initialTitle: String = savedStateHandle.get<String>("title").orEmpty()

    val emoticonsByPack: Map<String, List<EmoticonItem>> = emoticonCatalog.emoticonsByPack

    private val _uiState = MutableStateFlow(
        ConversationDetailUiState(
            conversationId = conversationId,
            title = initialTitle.ifBlank { "Hội thoại #$conversationId" },
        ),
    )
    val uiState: StateFlow<ConversationDetailUiState> = _uiState.asStateFlow()

    init {
        loadPage(1, refresh = false)
    }

    fun loadPage(page: Int, refresh: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !refresh,
                    isRefreshing = refresh,
                    error = null,
                )
            }
            try {
                val detail = inboxRepository.getConversationDetail(
                    conversationId = conversationId,
                    page = page.coerceAtLeast(1),
                )
                _uiState.update {
                    it.copy(
                        title = detail.title.ifBlank { it.title },
                        participants = detail.participants,
                        messages = detail.messages,
                        pagination = detail.pagination,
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
                        error = e.message ?: "Không thể tải hội thoại.",
                    )
                }
            }
        }
    }

    fun refresh() = loadPage(_uiState.value.pagination.currentPage, refresh = true)

    fun updateReplyDraft(text: String) {
        _uiState.update { it.copy(replyDraft = text) }
    }

    fun appendEmoticon(code: String) {
        _uiState.update { state ->
            val prefix = if (state.replyDraft.isEmpty() || state.replyDraft.endsWith(" ") || state.replyDraft.endsWith("\n")) {
                ""
            } else {
                " "
            }
            state.copy(replyDraft = "${state.replyDraft}$prefix$code ")
        }
    }

    fun sendReply() {
        val draft = _uiState.value.replyDraft.trim()
        if (draft.isEmpty() || _uiState.value.isSendingReply) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSendingReply = true) }
            try {
                inboxRepository.replyToConversation(conversationId = conversationId, rawMessage = draft)
                _uiState.update {
                    it.copy(
                        replyDraft = "",
                        isSendingReply = false,
                        snackbarMessage = "Đã gửi tin nhắn",
                    )
                }
                loadPage(_uiState.value.pagination.totalPages.coerceAtLeast(1), refresh = true)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSendingReply = false,
                        snackbarMessage = "Gửi thất bại: ${e.message}",
                    )
                }
            }
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }
}
