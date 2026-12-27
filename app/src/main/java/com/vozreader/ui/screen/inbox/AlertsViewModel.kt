package com.vozreader.ui.screen.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vozreader.data.repository.AuthRepository
import com.vozreader.data.repository.InboxRepository
import com.vozreader.domain.model.AlertItem
import com.vozreader.domain.model.Pagination
import com.vozreader.domain.model.Visitor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AlertsUiState(
    val visitor: Visitor = Visitor(),
    val alerts: List<AlertItem> = emptyList(),
    val pagination: Pagination = Pagination(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class AlertsViewModel @Inject constructor(
    private val inboxRepository: InboxRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AlertsUiState(visitor = authRepository.visitor.value))
    val uiState: StateFlow<AlertsUiState> = _uiState.asStateFlow()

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
                val result = inboxRepository.getAlerts(page = page.coerceAtLeast(1))
                _uiState.update {
                    it.copy(
                        visitor = result.meta.visitor,
                        alerts = result.alerts,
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
                        error = e.message ?: "Không thể tải thông báo.",
                    )
                }
            }
        }
    }

    fun refresh() = loadPage(_uiState.value.pagination.currentPage, refresh = true)
}
