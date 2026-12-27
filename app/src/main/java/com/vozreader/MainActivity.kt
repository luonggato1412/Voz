package com.vozreader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vozreader.data.local.AppearancePreferencesRepository
import com.vozreader.data.network.CloudflareChallengeCoordinator
import com.vozreader.data.network.CookieSyncManager
import com.vozreader.data.network.UserAgentProvider
import com.vozreader.ui.components.CloudflareWebViewDialog
import com.vozreader.ui.navigation.AppNavHost
import com.vozreader.ui.theme.VozReaderTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var appearancePreferences: AppearancePreferencesRepository

    @Inject
    lateinit var challengeCoordinator: CloudflareChallengeCoordinator

    @Inject
    lateinit var userAgentProvider: UserAgentProvider

    @Inject
    lateinit var cookieSyncManager: CookieSyncManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val appearance by appearancePreferences.appearanceSettings.collectAsStateWithLifecycle()
            val activeChallenge by challengeCoordinator.activeChallenge.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()

            VozReaderTheme(
                themeMode = appearance.themeMode,
                fontScale = appearance.fontScale,
            ) {
                AppNavHost()

                activeChallenge?.let { request ->
                    CloudflareWebViewDialog(
                        request = request,
                        userAgentProvider = userAgentProvider,
                        cookieSyncManager = cookieSyncManager,
                        onResult = { succeeded ->
                            scope.launch {
                                challengeCoordinator.resolveChallenge(request.id, succeeded)
                            }
                        },
                    )
                }
            }
        }
    }
}
