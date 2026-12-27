package com.vozreader.ui.screen.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vozreader.data.network.CookieSyncManager
import com.vozreader.data.network.UserAgentProvider
import com.vozreader.data.network.VozEndpoints
import com.vozreader.data.repository.AuthRepository
import com.vozreader.domain.model.Visitor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AuthUiState(
    val visitor: Visitor = Visitor(),
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
    val loginCompletedEvent: Boolean = false,
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    val cookieSyncManager: CookieSyncManager,
    val userAgentProvider: UserAgentProvider,
) : ViewModel() {

    private val isSyncing = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val loginCompletedEvent = MutableStateFlow(false)

    val uiState: StateFlow<AuthUiState> = combine(
        authRepository.visitor,
        isSyncing,
        statusMessage,
        loginCompletedEvent,
    ) { visitor, syncing, message, completed ->
        AuthUiState(
            visitor = visitor,
            isSyncing = syncing,
            statusMessage = message,
            loginCompletedEvent = completed,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AuthUiState(visitor = authRepository.visitor.value),
    )

    fun syncSessionFromWebView(url: String = VozEndpoints.BASE_URL, navigateOnSuccess: Boolean = true) {
        if (isSyncing.value) return
        viewModelScope.launch {
            isSyncing.value = true
            statusMessage.value = "Đang đồng bộ phiên đăng nhập..."
            try {
                cookieSyncManager.syncFromWebView(VozEndpoints.BASE_URL)
                if (url != VozEndpoints.BASE_URL) {
                    cookieSyncManager.syncFromWebView(url)
                }
                val visitor = authRepository.refreshSession()
                if (visitor.isLoggedIn) {
                    statusMessage.value = "Đã đăng nhập với tài khoản ${visitor.username ?: "thành viên"}"
                    if (navigateOnSuccess) {
                        loginCompletedEvent.value = true
                    }
                } else {
                    statusMessage.value = "Chưa phát hiện phiên đăng nhập hợp lệ. Hãy hoàn tất đăng nhập / 2FA."
                }
            } catch (e: Exception) {
                statusMessage.value = "Lỗi đồng bộ phiên: ${e.message}"
            } finally {
                isSyncing.value = false
            }
        }
    }

    fun logout() {
        if (isSyncing.value) return
        viewModelScope.launch {
            isSyncing.value = true
            try {
                authRepository.logout()
                statusMessage.value = "Đã đăng xuất và xóa toàn bộ cookie phiên."
            } catch (e: Exception) {
                statusMessage.value = "Lỗi đăng xuất: ${e.message}"
            } finally {
                isSyncing.value = false
            }
        }
    }

    fun consumeLoginCompleted() {
        loginCompletedEvent.value = false
    }
}
