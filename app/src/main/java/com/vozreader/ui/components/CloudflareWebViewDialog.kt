package com.vozreader.ui.components

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vozreader.data.network.CloudflareChallengeRequest
import com.vozreader.data.network.CookieSyncManager
import com.vozreader.data.network.UserAgentProvider
import com.vozreader.data.network.VozEndpoints
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure verification predicate used by [CloudflareWebViewDialog] and covered by JVM unit tests.
 *
 * Completion requires BOTH:
 * 1. A non-blank `cf_clearance` cookie strictly different from [previousCfClearance].
 * 2. A non-blank page title that is no longer a Cloudflare interstitial ("Just a moment...").
 */
object CloudflareVerificationEvaluator {

    private val CHALLENGE_TITLE_MARKERS = listOf(
        "just a moment",
        "attention required",
        "checking your browser",
        "one more step",
    )

    fun isChallengeTitle(title: String?): Boolean {
        if (title.isNullOrBlank()) return true
        val normalized = title.trim().lowercase()
        return CHALLENGE_TITLE_MARKERS.any { normalized.contains(it) }
    }

    fun isVerified(
        currentCfClearance: String?,
        previousCfClearance: String?,
        pageTitle: String?,
    ): Boolean {
        if (currentCfClearance.isNullOrBlank()) return false
        if (!previousCfClearance.isNullOrBlank() && currentCfClearance == previousCfClearance) {
            return false
        }
        return !isChallengeTitle(pageTitle)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CloudflareWebViewDialog(
    request: CloudflareChallengeRequest,
    userAgentProvider: UserAgentProvider,
    cookieSyncManager: CookieSyncManager,
    onResult: (Boolean) -> Unit,
) {
    var progress by remember(request.id) { mutableIntStateOf(0) }
    var webViewRef by remember(request.id) { mutableStateOf<WebView?>(null) }
    val completed = remember(request.id) { AtomicBoolean(false) }

    // Capture the old cf_clearance and clear any expired value before loading so a stale cookie
    // cannot falsely trigger completion.
    val previousCfClearance = remember(request.id) {
        val existing = request.previousCfClearance
            ?: cookieSyncManager.getWebViewCookieValue(request.url, VozEndpoints.CF_CLEARANCE_COOKIE)
            ?: cookieSyncManager.getWebViewCookieValue(VozEndpoints.BASE_URL, VozEndpoints.CF_CLEARANCE_COOKIE)
        cookieSyncManager.clearCookie(request.url, VozEndpoints.CF_CLEARANCE_COOKIE)
        existing
    }

    fun tryCompleteIfVerified(view: WebView?, titleCandidate: String?) {
        if (completed.get()) return
        val currentUrl = view?.url?.takeIf { it.isNotBlank() } ?: request.url
        val currentCfClearance = cookieSyncManager.getWebViewCookieValue(currentUrl, VozEndpoints.CF_CLEARANCE_COOKIE)
            ?: cookieSyncManager.getWebViewCookieValue(VozEndpoints.BASE_URL, VozEndpoints.CF_CLEARANCE_COOKIE)

        if (CloudflareVerificationEvaluator.isVerified(
                currentCfClearance = currentCfClearance,
                previousCfClearance = previousCfClearance,
                pageTitle = titleCandidate ?: view?.title,
            )
        ) {
            if (completed.compareAndSet(false, true)) {
                cookieSyncManager.syncFromWebView(VozEndpoints.BASE_URL)
                if (currentUrl != VozEndpoints.BASE_URL) {
                    cookieSyncManager.syncFromWebView(currentUrl)
                }
                onResult(true)
            }
        }
    }

    DisposableEffect(request.id) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = {
            if (completed.compareAndSet(false, true)) {
                onResult(false)
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "Xác minh Cloudflare",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    },
                    navigationIcon = {
                        TextButton(
                            onClick = {
                                if (completed.compareAndSet(false, true)) {
                                    onResult(false)
                                }
                            },
                        ) {
                            Text("Đóng")
                        }
                    },
                    actions = {
                        TextButton(onClick = { webViewRef?.reload() }) {
                            Text("Tải lại")
                        }
                    },
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        WebView(context).apply {
                            webViewRef = this
                            val cookieManager = CookieManager.getInstance()
                            cookieManager.setAcceptCookie(true)
                            cookieManager.setAcceptThirdPartyCookies(this, true)

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                userAgentString = userAgentProvider.userAgent
                                useWideViewPort = true
                                loadWithOverviewMode = true
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }

                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    tryCompleteIfVerified(view, title)
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    webRequest: WebResourceRequest?,
                                ): Boolean = false

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    tryCompleteIfVerified(view, view?.title)
                                }
                            }

                            loadUrl(request.url)
                        }
                    },
                )
            }
        }
    }
}
