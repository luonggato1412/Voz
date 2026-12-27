package com.vozreader.data.repository

import com.vozreader.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

enum class AppUpdatePhase {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    ERROR,
}

data class AppUpdateUiState(
    val currentVersion: String = BuildConfig.VERSION_NAME,
    val dialogVisible: Boolean = false,
    val phase: AppUpdatePhase = AppUpdatePhase.IDLE,
    val updateInfo: AppUpdateInfo? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val downloadedApkPath: String? = null,
    val errorMessage: String? = null,
) {
    val downloadProgress: Float?
        get() = if (totalBytes > 0L) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
}

@Singleton
class AppUpdateManager @Inject constructor(
    private val updateRepository: AppUpdateRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(AppUpdateUiState())
    val state: StateFlow<AppUpdateUiState> = _state.asStateFlow()

    private var activeJob: Job? = null

    fun checkForUpdate(showDialog: Boolean = true) {
        val current = _state.value
        if (current.phase == AppUpdatePhase.DOWNLOADING) {
            if (showDialog) {
                _state.update { it.copy(dialogVisible = true) }
            }
            return
        }

        activeJob?.cancel()
        _state.update {
            it.copy(
                dialogVisible = showDialog || it.dialogVisible,
                phase = AppUpdatePhase.CHECKING,
                errorMessage = null,
            )
        }

        activeJob = scope.launch {
            try {
                val info = updateRepository.checkForUpdate(BuildConfig.VERSION_NAME)
                _state.update {
                    it.copy(
                        updateInfo = info,
                        phase = if (info.hasUpdate) {
                            AppUpdatePhase.UPDATE_AVAILABLE
                        } else {
                            AppUpdatePhase.UP_TO_DATE
                        },
                        errorMessage = null,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        phase = AppUpdatePhase.ERROR,
                        errorMessage = e.message ?: "Không thể kiểm tra cập nhật lúc này.",
                    )
                }
            }
        }
    }

    fun startDownload(cacheDir: File) {
        val info = _state.value.updateInfo ?: return
        val downloadUrl = info.apkDownloadUrl
        if (downloadUrl.isNullOrBlank()) {
            _state.update {
                it.copy(
                    phase = AppUpdatePhase.ERROR,
                    errorMessage = "Bản phát hành này chưa có tệp APK để tải trực tiếp.",
                )
            }
            return
        }

        val updatesDir = File(cacheDir, "updates").apply { mkdirs() }
        // Clean stale APK files from older update attempts before downloading a new one.
        updatesDir.listFiles()?.forEach { file ->
            if (file.isFile && (file.name.endsWith(".apk") || file.name.endsWith(".download"))) {
                file.delete()
            }
        }

        val safeName = (info.apkFileName ?: "VozReader-${info.tagName}.apk")
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
        val destination = File(updatesDir, safeName)

        activeJob?.cancel()
        _state.update {
            it.copy(
                dialogVisible = true,
                phase = AppUpdatePhase.DOWNLOADING,
                downloadedBytes = 0L,
                totalBytes = info.apkSizeBytes.takeIf { size -> size > 0L } ?: -1L,
                downloadedApkPath = null,
                errorMessage = null,
            )
        }

        activeJob = scope.launch {
            try {
                val downloaded = updateRepository.downloadApk(
                    url = downloadUrl,
                    destinationFile = destination,
                    onProgress = { downloadedBytes, totalBytes ->
                        _state.update { current ->
                            current.copy(
                                downloadedBytes = downloadedBytes,
                                totalBytes = if (totalBytes > 0L) totalBytes else current.totalBytes,
                            )
                        }
                    },
                )
                _state.update {
                    it.copy(
                        phase = AppUpdatePhase.READY_TO_INSTALL,
                        downloadedApkPath = downloaded.absolutePath,
                        errorMessage = null,
                    )
                }
            } catch (ce: CancellationException) {
                _state.update {
                    it.copy(
                        phase = AppUpdatePhase.UPDATE_AVAILABLE,
                        downloadedBytes = 0L,
                    )
                }
                throw ce
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        phase = AppUpdatePhase.ERROR,
                        errorMessage = e.message ?: "Tải tệp cập nhật thất bại.",
                    )
                }
            }
        }
    }

    fun cancelDownload() {
        if (_state.value.phase == AppUpdatePhase.DOWNLOADING) {
            activeJob?.cancel()
            activeJob = null
            _state.update {
                it.copy(
                    phase = AppUpdatePhase.UPDATE_AVAILABLE,
                    downloadedBytes = 0L,
                )
            }
        }
    }

    fun openDialog() {
        _state.update { it.copy(dialogVisible = true) }
    }

    fun dismissDialog() {
        _state.update { it.copy(dialogVisible = false) }
    }
}
