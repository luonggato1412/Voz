package com.vozreader.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vozreader.data.local.DohProvider
import com.vozreader.data.local.FontScalePreset
import com.vozreader.data.local.ThemeMode
import com.vozreader.data.repository.AppUpdatePhase
import com.vozreader.data.repository.GitHubAppUpdateRepository
import com.vozreader.ui.theme.LocalVozColors
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenIgnoreList: () -> Unit,
    onOpenLibrary: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val vozColors = LocalVozColors.current
    val uriHandler = LocalUriHandler.current

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = vozColors.headerBg,
                    titleContentColor = vozColors.onHeader,
                    navigationIconContentColor = vozColors.onHeader,
                    actionIconContentColor = vozColors.onHeader,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                title = { Text("Cài đặt") },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // App Update Section
            Card(modifier = Modifier.fillMaxWidth()) {
                val update = state.updateState
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Phiên bản & Cập nhật",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Phiên bản hiện tại: v${update.currentVersion}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    val statusText = when (update.phase) {
                        AppUpdatePhase.CHECKING -> "Đang kiểm tra bản phát hành mới trên GitHub..."
                        AppUpdatePhase.UP_TO_DATE -> "Bạn đang dùng phiên bản mới nhất."
                        AppUpdatePhase.UPDATE_AVAILABLE -> "Có bản cập nhật mới: v${update.updateInfo?.latestVersion.orEmpty()}"
                        AppUpdatePhase.DOWNLOADING -> {
                            val pct = update.downloadProgress?.let { "${(it * 100).toInt()}%" } ?: "..."
                            "Đang tải bản cập nhật ($pct)..."
                        }
                        AppUpdatePhase.READY_TO_INSTALL -> "Đã tải xong bản cập nhật, bấm để cài đặt."
                        AppUpdatePhase.ERROR -> update.errorMessage ?: "Không thể kiểm tra cập nhật."
                        AppUpdatePhase.IDLE -> "Kiểm tra và tải trực tiếp APK mới nhất từ GitHub Releases."
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = when (update.phase) {
                            AppUpdatePhase.UPDATE_AVAILABLE, AppUpdatePhase.READY_TO_INSTALL ->
                                MaterialTheme.colorScheme.primary
                            AppUpdatePhase.ERROR -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                if (update.phase == AppUpdatePhase.DOWNLOADING ||
                                    update.phase == AppUpdatePhase.READY_TO_INSTALL
                                ) {
                                    viewModel.openUpdateDialog()
                                } else {
                                    viewModel.checkForUpdate()
                                }
                            },
                            enabled = update.phase != AppUpdatePhase.CHECKING,
                        ) {
                            if (update.phase == AppUpdatePhase.CHECKING) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.SystemUpdate,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when (update.phase) {
                                    AppUpdatePhase.UPDATE_AVAILABLE -> "Cập nhật ngay"
                                    AppUpdatePhase.DOWNLOADING -> "Xem tiến trình"
                                    AppUpdatePhase.READY_TO_INSTALL -> "Cài đặt ngay"
                                    else -> "Kiểm tra cập nhật"
                                },
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                try {
                                    uriHandler.openUri(
                                        update.updateInfo?.releasePageUrl
                                            ?: GitHubAppUpdateRepository.DEFAULT_RELEASES_PAGE_URL,
                                    )
                                } catch (_: Exception) {
                                    // Ignore when no browser is available.
                                }
                            },
                        ) {
                            Text("GitHub Releases")
                        }
                    }
                }
            }

            // Theme Selection
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Giao diện (Theme)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.appearance.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(mode.displayName) },
                            )
                        }
                    }
                }
            }

            // Font Size Scaling
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Cỡ chữ bài viết (${(state.appearance.fontScale * 100).toInt()}%)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FontScalePreset.entries.forEach { preset ->
                            FilterChip(
                                selected = abs(state.appearance.fontScale - preset.scale) < 0.03f,
                                onClick = { viewModel.setFontScale(preset.scale) },
                                label = { Text(preset.label) },
                            )
                        }
                    }
                    Text(
                        text = "Xem trước: Đây là cỡ chữ hiển thị khi đọc bài viết trên diễn đàn voz.vn.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Page Prefetching (0 / 1 / 2 pages)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Tải trước trang (Prefetch)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(
                            0 to "Tắt",
                            1 to "1 trang",
                            2 to "2 trang",
                        ).forEach { (count, label) ->
                            FilterChip(
                                selected = state.appearance.prefetchPages == count,
                                onClick = { viewModel.setPrefetchPages(count) },
                                label = { Text(label) },
                            )
                        }
                    }
                    Text(
                        text = "Tải ngầm sẵn 1–2 trang kế tiếp trong chuyên mục và thớt để vuốt sang trang tức thì.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // DNS-over-HTTPS
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DNS-over-HTTPS (DoH)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Đang dùng: ${state.dohSettings.effectiveProvider.displayName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.dohSettings.enabled,
                            onCheckedChange = viewModel::setDohEnabled,
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(DohProvider.CLOUDFLARE, DohProvider.GOOGLE).forEach { provider ->
                            FilterChip(
                                selected = state.dohSettings.enabled && state.dohSettings.provider == provider,
                                onClick = { viewModel.setDohProvider(provider) },
                                label = { Text(provider.displayName) },
                            )
                        }
                    }
                }
            }

            // Ignore List & Library
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Bộ lọc & Dữ liệu cục bộ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenIgnoreList) {
                            Text("Danh sách chặn")
                        }
                        OutlinedButton(onClick = onOpenLibrary) {
                            Text("Bookmark & Lịch sử")
                        }
                    }
                }
            }

            // Session & Cookie Diagnostics
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Phiên & Cookie (Mã hóa Keystore)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Cookies đang lưu: " +
                            if (state.cookieNames.isEmpty()) "(trống)" else state.cookieNames.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    state.feedbackMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    OutlinedButton(onClick = viewModel::clearAllCookies) {
                        Text("Xóa toàn bộ Cookie")
                    }
                    Text(
                        text = "User-Agent: ${state.userAgent}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
