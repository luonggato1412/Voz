package com.vozreader

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vozreader.data.local.AppearancePreferencesRepository
import com.vozreader.data.network.CloudflareChallengeCoordinator
import com.vozreader.data.network.CookieSyncManager
import com.vozreader.data.network.UserAgentProvider
import com.vozreader.data.repository.AppUpdateManager
import com.vozreader.data.repository.AppUpdatePhase
import com.vozreader.data.repository.ForumRepository
import com.vozreader.data.repository.ImgurAlbumRepository
import com.vozreader.ui.components.AppUpdateDialog
import com.vozreader.ui.components.CloudflareWebViewDialog
import com.vozreader.ui.components.LocalImgurAlbumRepository
import com.vozreader.ui.navigation.AppNavHost
import com.vozreader.ui.screen.gallery.GallerySessionStore
import com.vozreader.ui.theme.VozReaderTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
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

    @Inject
    lateinit var forumRepository: ForumRepository

    @Inject
    lateinit var imgurAlbumRepository: ImgurAlbumRepository

    @Inject
    lateinit var appUpdateManager: AppUpdateManager

    @Inject
    lateinit var gallerySessionStore: GallerySessionStore

    private val pendingDeepLink = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        captureDeepLink(intent)

        setContent {
            val appearance by appearancePreferences.appearanceSettings.collectAsStateWithLifecycle()
            val activeChallenge by challengeCoordinator.activeChallenge.collectAsStateWithLifecycle()
            val updateState by appUpdateManager.state.collectAsStateWithLifecycle()
            val deepLinkUrl by pendingDeepLink.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()

            VozReaderTheme(
                themeMode = appearance.themeMode,
                fontScale = appearance.fontScale,
            ) {
                CompositionLocalProvider(
                    LocalImgurAlbumRepository provides imgurAlbumRepository,
                ) {
                    AppNavHost(
                        forumRepository = forumRepository,
                        gallerySessionStore = gallerySessionStore,
                        defaultForumId = appearance.defaultForumId,
                        defaultForumTitle = appearance.defaultForumTitle,
                        pendingDeepLinkUrl = deepLinkUrl,
                        onDeepLinkConsumed = { pendingDeepLink.value = null },
                        onCheckUpdate = { appUpdateManager.checkForUpdate(showDialog = true) },
                        hasUpdateAvailable = updateState.phase == AppUpdatePhase.UPDATE_AVAILABLE ||
                            updateState.phase == AppUpdatePhase.READY_TO_INSTALL,
                    )
                }

                if (updateState.dialogVisible) {
                    AppUpdateDialog(
                        state = updateState,
                        onRetryCheck = { appUpdateManager.checkForUpdate(showDialog = true) },
                        onStartDownload = { cacheDir -> appUpdateManager.startDownload(cacheDir) },
                        onCancelDownload = { appUpdateManager.cancelDownload() },
                        onDismiss = { appUpdateManager.dismissDialog() },
                    )
                }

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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureDeepLink(intent)
    }

    private fun captureDeepLink(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val url = intent.dataString
            if (!url.isNullOrBlank()) {
                pendingDeepLink.value = url
            }
        }
    }
}
