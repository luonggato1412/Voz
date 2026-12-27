package com.vozreader.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vozreader.data.local.AppearancePreferencesRepository
import com.vozreader.data.local.AppearanceSettings
import com.vozreader.data.local.DohProvider
import com.vozreader.data.local.DohSettings
import com.vozreader.data.local.NetworkPreferencesRepository
import com.vozreader.data.local.ThemeMode
import com.vozreader.data.network.CookieSyncManager
import com.vozreader.data.network.PersistentCookieJar
import com.vozreader.data.network.UserAgentProvider
import com.vozreader.data.network.VozEndpoints
import com.vozreader.data.repository.AppUpdateManager
import com.vozreader.data.repository.AppUpdateUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrl
import javax.inject.Inject

data class SettingsUiState(
    val appearance: AppearanceSettings = AppearanceSettings(),
    val dohSettings: DohSettings = DohSettings(),
    val updateState: AppUpdateUiState = AppUpdateUiState(),
    val userAgent: String = "",
    val cookieNames: List<String> = emptyList(),
    val feedbackMessage: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val appearancePreferences: AppearancePreferencesRepository,
    private val networkPreferences: NetworkPreferencesRepository,
    private val cookieJar: PersistentCookieJar,
    private val cookieSyncManager: CookieSyncManager,
    private val appUpdateManager: AppUpdateManager,
    userAgentProvider: UserAgentProvider,
) : ViewModel() {

    private val baseHttpUrl = VozEndpoints.BASE_URL.toHttpUrl()
    private val userAgent = userAgentProvider.userAgent
    private val cookieNames = MutableStateFlow(cookieJar.snapshotCookieNames(baseHttpUrl))
    private val feedbackMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        appearancePreferences.appearanceSettings,
        networkPreferences.dohSettings,
        appUpdateManager.state,
        cookieNames,
        feedbackMessage,
    ) { appearance, doh, updateState, cookies, feedback ->
        SettingsUiState(
            appearance = appearance,
            dohSettings = doh,
            updateState = updateState,
            userAgent = userAgent,
            cookieNames = cookies,
            feedbackMessage = feedback,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(userAgent = userAgent),
    )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            appearancePreferences.setThemeMode(mode)
        }
    }

    fun setFontScale(scale: Float) {
        viewModelScope.launch {
            appearancePreferences.setFontScale(scale)
        }
    }

    fun setPrefetchPages(count: Int) {
        viewModelScope.launch {
            appearancePreferences.setPrefetchPages(count)
        }
    }

    fun setDohEnabled(enabled: Boolean) {
        viewModelScope.launch {
            networkPreferences.setDohEnabled(enabled)
        }
    }

    fun setDohProvider(provider: DohProvider) {
        viewModelScope.launch {
            networkPreferences.setDohProvider(provider)
        }
    }

    fun checkForUpdate() {
        appUpdateManager.checkForUpdate(showDialog = true)
    }

    fun openUpdateDialog() {
        appUpdateManager.openDialog()
    }

    fun clearAllCookies() {
        cookieSyncManager.clearAll()
        cookieNames.value = cookieJar.snapshotCookieNames(baseHttpUrl)
        feedbackMessage.value = "Đã xóa toàn bộ cookie cục bộ & WebView."
    }
}
