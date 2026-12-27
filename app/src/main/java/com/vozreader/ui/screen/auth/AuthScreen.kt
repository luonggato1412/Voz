package com.vozreader.ui.screen.auth

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vozreader.data.network.VozEndpoints
import com.vozreader.ui.components.UserAvatar
import java.util.concurrent.atomic.AtomicBoolean

private const val VOZ_LOGIN_URL = "${VozEndpoints.BASE_URL}/login/"

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AuthScreen(
    onBack: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var progress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val autoSyncTriggered = remember { AtomicBoolean(false) }

    LaunchedEffect(state.loginCompletedEvent) {
        if (state.loginCompletedEvent) {
            viewModel.consumeLoginCompleted()
            onBack()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                title = {
                    Text(if (state.visitor.isLoggedIn) "Tài khoản VOZ" else "Đăng nhập & 2FA")
                },
                actions = {
                    if (!state.visitor.isLoggedIn) {
                        IconButton(onClick = { webViewRef?.reload() }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Tải lại trang")
                        }
                        IconButton(
                            onClick = {
                                viewModel.syncSessionFromWebView(
                                    url = webViewRef?.url ?: VozEndpoints.BASE_URL,
                                    navigateOnSuccess = true,
                                )
                            },
                            enabled = !state.isSyncing,
                        ) {
                            Icon(Icons.Filled.Sync, contentDescription = "Đồng bộ phiên")
                        }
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
            if (state.isSyncing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else if (progress in 1..99 && !state.visitor.isLoggedIn) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            state.statusMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            if (state.visitor.isLoggedIn) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                UserAvatar(
                                    username = state.visitor.username ?: "V",
                                    avatarUrl = state.visitor.avatarUrl,
                                    sizeDp = 52,
                                )
                                Column {
                                    Text(
                                        text = state.visitor.username ?: "Thành viên",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    state.visitor.userId?.let { uid ->
                                        Text(
                                            text = "User ID: #$uid",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = "Thông báo chưa đọc: ${state.visitor.alertsUnread} • Hộp thư: ${state.visitor.conversationsUnread}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { viewModel.syncSessionFromWebView(navigateOnSuccess = false) },
                                    enabled = !state.isSyncing,
                                ) {
                                    Text("Làm mới phiên")
                                }
                                OutlinedButton(
                                    onClick = viewModel::logout,
                                    enabled = !state.isSyncing,
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Logout,
                                        contentDescription = null,
                                    )
                                    Text(" Đăng xuất")
                                }
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "Đăng nhập trực tiếp qua voz.vn (hỗ trợ đầy đủ Cloudflare & xác thực 2 bước 2FA). Sau khi hoàn tất, phiên sẽ tự động đồng bộ vào ứng dụng.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )

                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        viewModel.cookieSyncManager.syncToWebView(VozEndpoints.BASE_URL)
                        WebView(context).apply {
                            webViewRef = this
                            val cookieManager = CookieManager.getInstance()
                            cookieManager.setAcceptCookie(true)
                            cookieManager.setAcceptThirdPartyCookies(this, true)

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                userAgentString = viewModel.userAgentProvider.userAgent
                                useWideViewPort = true
                                loadWithOverviewMode = true
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean = false

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    val finishedUrl = url ?: return
                                    val isOnVoz = finishedUrl.startsWith(VozEndpoints.BASE_URL, ignoreCase = true)
                                    val isAuthPath = finishedUrl.contains("/login", ignoreCase = true) ||
                                        finishedUrl.contains("/two-step", ignoreCase = true) ||
                                        finishedUrl.contains("/register", ignoreCase = true)

                                    val hasXfUser = !viewModel.cookieSyncManager
                                        .getWebViewCookieValue(VozEndpoints.BASE_URL, "xf_user")
                                        .isNullOrBlank()

                                    if (isOnVoz && (!isAuthPath || hasXfUser)) {
                                        if (hasXfUser && autoSyncTriggered.compareAndSet(false, true)) {
                                            viewModel.syncSessionFromWebView(
                                                url = finishedUrl,
                                                navigateOnSuccess = true,
                                            )
                                        }
                                    }
                                }
                            }

                            loadUrl(VOZ_LOGIN_URL)
                        }
                    },
                )
            }
        }
    }
}
