package com.vozreader.ui.screen.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vozreader.data.local.DohProvider
import com.vozreader.data.local.DohSettings
import com.vozreader.data.local.NetworkPreferencesRepository
import com.vozreader.data.network.CookieSyncManager
import com.vozreader.data.network.PersistentCookieJar
import com.vozreader.data.network.UserAgentProvider
import com.vozreader.data.network.VozClient
import com.vozreader.data.network.VozEndpoints
import com.vozreader.domain.error.VozException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrl
import javax.inject.Inject

data class NetworkDiagnosticsUiState(
    val dohSettings: DohSettings = DohSettings(),
    val userAgent: String = "",
    val cookieNames: List<String> = emptyList(),
    val isTesting: Boolean = false,
    val lastResultSummary: String? = null,
)

@HiltViewModel
class NetworkDiagnosticsViewModel @Inject constructor(
    private val preferencesRepository: NetworkPreferencesRepository,
    private val vozClient: VozClient,
    private val cookieJar: PersistentCookieJar,
    private val cookieSyncManager: CookieSyncManager,
    userAgentProvider: UserAgentProvider,
) : ViewModel() {

    private val baseHttpUrl = VozEndpoints.BASE_URL.toHttpUrl()
    private val userAgent = userAgentProvider.userAgent

    private val isTesting = MutableStateFlow(false)
    private val lastResultSummary = MutableStateFlow<String?>(null)
    private val cookieNames = MutableStateFlow(cookieJar.snapshotCookieNames(baseHttpUrl))

    val uiState: StateFlow<NetworkDiagnosticsUiState> = combine(
        preferencesRepository.dohSettings,
        isTesting,
        lastResultSummary,
        cookieNames,
    ) { doh, testing, summary, names ->
        NetworkDiagnosticsUiState(
            dohSettings = doh,
            userAgent = userAgent,
            cookieNames = names,
            isTesting = testing,
            lastResultSummary = summary,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NetworkDiagnosticsUiState(userAgent = userAgent),
    )

    fun setDohEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDohEnabled(enabled)
        }
    }

    fun selectDohProvider(provider: DohProvider) {
        viewModelScope.launch {
            preferencesRepository.setDohProvider(provider)
        }
    }

    fun testConnection() {
        if (isTesting.value) return
        viewModelScope.launch {
            isTesting.value = true
            lastResultSummary.value = "Đang kết nối tới ${VozEndpoints.BASE_URL}..."
            try {
                val response = vozClient.get("/")
                refreshCookies()
                lastResultSummary.value =
                    "HTTP ${response.statusCode} • ${response.body.length} ký tự • URL: ${response.finalUrl}"
            } catch (e: VozException) {
                refreshCookies()
                lastResultSummary.value = "Lỗi (${e::class.simpleName}): ${e.message}"
            } finally {
                isTesting.value = false
            }
        }
    }

    fun clearAllCookies() {
        cookieSyncManager.clearAll()
        refreshCookies()
        lastResultSummary.value = "Đã xóa toàn bộ cookie cục bộ & WebView."
    }

    private fun refreshCookies() {
        cookieNames.value = cookieJar.snapshotCookieNames(baseHttpUrl)
    }
}
