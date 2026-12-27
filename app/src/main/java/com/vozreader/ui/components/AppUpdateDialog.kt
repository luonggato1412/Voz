package com.vozreader.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vozreader.data.repository.AppUpdatePhase
import com.vozreader.data.repository.AppUpdateUiState
import com.vozreader.data.repository.GitHubAppUpdateRepository
import java.io.File
import java.util.Locale

@Composable
fun AppUpdateDialog(
    state: AppUpdateUiState,
    onRetryCheck: () -> Unit,
    onStartDownload: (cacheDir: File) -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var waitingForInstallPermission by remember(state.downloadedApkPath) { mutableStateOf(false) }
    var signatureMismatch by remember(state.downloadedApkPath) { mutableStateOf(false) }
    var installError by remember(state.downloadedApkPath) { mutableStateOf<String?>(null) }

    fun triggerInstall() {
        val path = state.downloadedApkPath ?: return
        val file = File(path)
        if (!file.exists()) {
            installError = "Không tìm thấy tệp APK đã tải. Vui lòng kiểm tra và tải lại."
            return
        }
        signatureMismatch = ApkInstaller.hasSignatureMismatch(context, file)
        if (signatureMismatch) {
            waitingForInstallPermission = false
            return
        }
        try {
            val launched = ApkInstaller.installApkOrRequestPermission(context, file)
            waitingForInstallPermission = !launched
            installError = null
        } catch (e: Exception) {
            installError = e.message ?: "Không thể mở trình cài đặt gói."
        }
    }

    LaunchedEffect(state.phase, state.downloadedApkPath) {
        if (state.phase == AppUpdatePhase.READY_TO_INSTALL && !state.downloadedApkPath.isNullOrBlank()) {
            triggerInstall()
        }
    }

    DisposableEffect(lifecycleOwner, waitingForInstallPermission, state.downloadedApkPath) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME &&
                waitingForInstallPermission &&
                ApkInstaller.canRequestPackageInstalls(context)
            ) {
                waitingForInstallPermission = false
                triggerInstall()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun openExternalUrl(url: String) {
        try {
            uriHandler.openUri(url)
        } catch (_: Exception) {
            // Ignore when no browser handler is available.
        }
    }

    val releasePageUrl = state.updateInfo?.releasePageUrl
        ?: GitHubAppUpdateRepository.DEFAULT_RELEASES_PAGE_URL

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            when (state.phase) {
                AppUpdatePhase.UP_TO_DATE -> Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                AppUpdatePhase.ERROR -> Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
                else -> Icon(
                    imageVector = Icons.Filled.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        },
        title = {
            Text(
                text = when (state.phase) {
                    AppUpdatePhase.CHECKING -> "Đang kiểm tra cập nhật"
                    AppUpdatePhase.UP_TO_DATE -> "Đã là bản mới nhất"
                    AppUpdatePhase.UPDATE_AVAILABLE -> "Có bản cập nhật mới"
                    AppUpdatePhase.DOWNLOADING -> "Đang tải bản cập nhật"
                    AppUpdatePhase.READY_TO_INSTALL -> "Sẵn sàng cài đặt"
                    AppUpdatePhase.ERROR -> "Kiểm tra cập nhật thất bại"
                    AppUpdatePhase.IDLE -> "Cập nhật ứng dụng"
                },
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (state.phase) {
                    AppUpdatePhase.IDLE, AppUpdatePhase.CHECKING -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                            )
                            Text(
                                text = "Đang kết nối GitHub Releases để kiểm tra phiên bản mới (hiện tại v${state.currentVersion})...",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }

                    AppUpdatePhase.UP_TO_DATE -> {
                        val info = state.updateInfo
                        Text(
                            text = "Bạn đang sử dụng phiên bản mới nhất: v${state.currentVersion}.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (info != null && info.tagName.isNotBlank()) {
                            Text(
                                text = "Bản phát hành mới nhất trên GitHub: ${info.tagName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    AppUpdatePhase.UPDATE_AVAILABLE -> {
                        val info = state.updateInfo
                        if (info != null) {
                            Text(
                                text = "v${info.currentVersion}  →  v${info.latestVersion}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (info.apkFileName != null) {
                                val sizeText = if (info.apkSizeBytes > 0L) {
                                    " (${formatFileSize(info.apkSizeBytes)})"
                                } else {
                                    ""
                                }
                                Text(
                                    text = "Tệp cài đặt: ${info.apkFileName}$sizeText",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (info.releaseNotes.isNotBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 200.dp),
                                ) {
                                    Text(
                                        text = info.releaseNotes,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier
                                            .padding(10.dp)
                                            .verticalScroll(rememberScrollState()),
                                    )
                                }
                            }
                        }
                    }

                    AppUpdatePhase.DOWNLOADING -> {
                        val info = state.updateInfo
                        Text(
                            text = "Đang tải ${info?.apkFileName ?: "VozReader APK"}...",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        val progress = state.downloadProgress
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = "${(progress * 100).toInt()}%  •  ${formatFileSize(state.downloadedBytes)} / ${formatFileSize(state.totalBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            if (state.downloadedBytes > 0L) {
                                Text(
                                    text = "Đã tải ${formatFileSize(state.downloadedBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    AppUpdatePhase.READY_TO_INSTALL -> {
                        val info = state.updateInfo
                        Text(
                            text = "Đã tải xong ${info?.apkFileName ?: "tệp cập nhật"}.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (signatureMismatch) {
                            Text(
                                text = "Bản đang cài trên máy dùng chữ ký cũ khác với bản phát hành chính thức. Vui lòng bấm \"Tải APK về máy\", gỡ bản cũ rồi cài bản mới (từ các bản sau sẽ cập nhật đè trực tiếp).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        } else if (waitingForInstallPermission) {
                            Text(
                                text = "Hãy bật quyền \"Cho phép từ nguồn này\" cho VozReader trong Cài đặt Android, ứng dụng sẽ tự mở trình cài đặt khi bạn quay lại.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        installError?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }

                    AppUpdatePhase.ERROR -> {
                        Text(
                            text = state.errorMessage ?: "Đã xảy ra lỗi khi kiểm tra cập nhật.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (state.phase) {
                AppUpdatePhase.UPDATE_AVAILABLE -> {
                    val hasApk = !state.updateInfo?.apkDownloadUrl.isNullOrBlank()
                    if (hasApk) {
                        Button(onClick = { onStartDownload(context.cacheDir) }) {
                            Text("Tải & Cài đặt")
                        }
                    } else {
                        Button(onClick = { openExternalUrl(releasePageUrl) }) {
                            Text("Mở GitHub")
                        }
                    }
                }

                AppUpdatePhase.READY_TO_INSTALL -> {
                    if (signatureMismatch) {
                        val directApkUrl = state.updateInfo?.apkDownloadUrl ?: releasePageUrl
                        Button(onClick = { openExternalUrl(directApkUrl) }) {
                            Text("Tải APK về máy")
                        }
                    } else {
                        Button(onClick = ::triggerInstall) {
                            Text("Cài đặt ngay")
                        }
                    }
                }

                AppUpdatePhase.ERROR -> {
                    Button(onClick = onRetryCheck) {
                        Text("Thử lại")
                    }
                }

                AppUpdatePhase.DOWNLOADING -> {
                    TextButton(onClick = onDismiss) {
                        Text("Chạy nền")
                    }
                }

                AppUpdatePhase.UP_TO_DATE -> {
                    TextButton(onClick = onDismiss) {
                        Text("Đóng")
                    }
                }

                AppUpdatePhase.CHECKING, AppUpdatePhase.IDLE -> {
                    TextButton(onClick = onDismiss) {
                        Text("Ẩn")
                    }
                }
            }
        },
        dismissButton = {
            when (state.phase) {
                AppUpdatePhase.UPDATE_AVAILABLE -> {
                    Row {
                        TextButton(onClick = { openExternalUrl(releasePageUrl) }) {
                            Text("GitHub")
                        }
                        Spacer(modifier = Modifier.size(4.dp))
                        TextButton(onClick = onDismiss) {
                            Text("Để sau")
                        }
                    }
                }

                AppUpdatePhase.DOWNLOADING -> {
                    TextButton(onClick = onCancelDownload) {
                        Text("Hủy tải")
                    }
                }

                AppUpdatePhase.READY_TO_INSTALL -> {
                    TextButton(onClick = onDismiss) {
                        Text("Đóng")
                    }
                }

                AppUpdatePhase.UP_TO_DATE, AppUpdatePhase.ERROR -> {
                    TextButton(onClick = { openExternalUrl(releasePageUrl) }) {
                        Text("GitHub Releases")
                    }
                }

                else -> Unit
            }
        },
    )
}

internal fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2f MB", mb)
}
