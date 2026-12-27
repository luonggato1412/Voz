package com.vozreader.data.repository

import com.vozreader.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name")
    val tagName: String = "",
    val name: String? = null,
    val body: String? = null,
    @SerialName("html_url")
    val htmlUrl: String = "",
    @SerialName("published_at")
    val publishedAt: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url")
    val browserDownloadUrl: String = "",
    val size: Long = 0L,
    @SerialName("content_type")
    val contentType: String = "",
)

data class AppUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val tagName: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val publishedAt: String?,
    val hasUpdate: Boolean,
)

object AppVersionComparator {

    fun normalize(raw: String): String = raw.trim().removePrefix("v").removePrefix("V")

    /**
     * Returns true when [latest] represents a strictly newer semantic version than [current].
     * Supports tags like "v0.3.0", "0.10.1", and prerelease suffixes like "0.3.0-beta1".
     */
    fun isNewer(latest: String, current: String): Boolean = compare(latest, current) > 0

    fun compare(a: String, b: String): Int {
        val parsedA = parse(a)
        val parsedB = parse(b)

        val maxLen = maxOf(parsedA.numbers.size, parsedB.numbers.size)
        for (i in 0 until maxLen) {
            val numA = parsedA.numbers.getOrElse(i) { 0 }
            val numB = parsedB.numbers.getOrElse(i) { 0 }
            if (numA != numB) return numA.compareTo(numB)
        }

        // Stable release > prerelease when numeric parts match (e.g., 0.3.0 > 0.3.0-rc1).
        val preA = parsedA.preRelease
        val preB = parsedB.preRelease
        return when {
            preA == null && preB == null -> 0
            preA == null -> 1
            preB == null -> -1
            else -> preA.compareTo(preB, ignoreCase = true)
        }
    }

    private data class ParsedVersion(
        val numbers: List<Int>,
        val preRelease: String?,
    )

    private fun parse(raw: String): ParsedVersion {
        val clean = normalize(raw).substringBefore('+')
        val dashIdx = clean.indexOf('-')
        val core = if (dashIdx >= 0) clean.substring(0, dashIdx) else clean
        val pre = if (dashIdx >= 0) clean.substring(dashIdx + 1).ifBlank { null } else null

        val numbers = core.split('.')
            .mapNotNull { part -> part.takeWhile { it.isDigit() }.toIntOrNull() }
            .ifEmpty { listOf(0) }

        return ParsedVersion(numbers = numbers, preRelease = pre)
    }
}

interface AppUpdateRepository {
    suspend fun checkForUpdate(currentVersion: String = BuildConfig.VERSION_NAME): AppUpdateInfo

    suspend fun downloadApk(
        url: String,
        destinationFile: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): File
}

class GitHubAppUpdateRepository(
    private val okHttpClient: OkHttpClient,
    private val latestReleaseUrl: String = DEFAULT_LATEST_RELEASE_URL,
    private val releasesPageUrl: String = DEFAULT_RELEASES_PAGE_URL,
) : AppUpdateRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    override suspend fun checkForUpdate(currentVersion: String): AppUpdateInfo = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(latestReleaseUrl)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "VozReader/$currentVersion")
            .get()
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            when {
                response.code == 404 -> {
                    throw IOException("Chưa tìm thấy bản phát hành nào trên GitHub.")
                }
                response.code == 403 -> {
                    throw IOException("GitHub API tạm giới hạn lượt truy cập. Vui lòng thử lại sau hoặc mở trực tiếp trang Releases.")
                }
                !response.isSuccessful -> {
                    throw IOException("Không thể kiểm tra cập nhật (HTTP ${response.code}).")
                }
            }

            val body = response.body?.string().orEmpty()
            if (body.isBlank()) {
                throw IOException("Phản hồi từ GitHub bị trống.")
            }

            parseReleaseJson(
                rawJson = body,
                currentVersion = currentVersion,
                fallbackReleasesPageUrl = releasesPageUrl,
            )
        }
    }

    internal fun parseReleaseJson(
        rawJson: String,
        currentVersion: String,
        fallbackReleasesPageUrl: String = DEFAULT_RELEASES_PAGE_URL,
    ): AppUpdateInfo {
        val dto = json.decodeFromString<GitHubReleaseDto>(rawJson)
        val tagName = dto.tagName.trim()
        if (tagName.isBlank()) {
            throw IOException("Dữ liệu phiên bản phát hành không hợp lệ.")
        }

        val normalizedCurrent = AppVersionComparator.normalize(currentVersion)
        val normalizedLatest = AppVersionComparator.normalize(tagName)
        val apkAsset = selectApkAsset(dto.assets)
        val hasUpdate = !dto.draft && AppVersionComparator.isNewer(normalizedLatest, normalizedCurrent)

        return AppUpdateInfo(
            currentVersion = normalizedCurrent,
            latestVersion = normalizedLatest,
            tagName = tagName,
            releaseTitle = dto.name?.takeIf { it.isNotBlank() } ?: "VozReader $tagName",
            releaseNotes = dto.body?.trim().orEmpty(),
            releasePageUrl = dto.htmlUrl.takeIf { it.isNotBlank() } ?: fallbackReleasesPageUrl,
            apkDownloadUrl = apkAsset?.browserDownloadUrl?.takeIf { it.isNotBlank() },
            apkFileName = apkAsset?.name?.takeIf { it.isNotBlank() },
            apkSizeBytes = apkAsset?.size ?: 0L,
            publishedAt = dto.publishedAt,
            hasUpdate = hasUpdate,
        )
    }

    override suspend fun downloadApk(
        url: String,
        destinationFile: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        destinationFile.parentFile?.mkdirs()
        val tempFile = File(destinationFile.parentFile, "${destinationFile.name}.download")
        if (tempFile.exists()) {
            tempFile.delete()
        }

        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/octet-stream")
            .header("User-Agent", "VozReader/${BuildConfig.VERSION_NAME}")
            .get()
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Tải tệp APK thất bại (HTTP ${response.code}).")
                }

                val body = response.body ?: throw IOException("Không nhận được dữ liệu tệp APK.")
                val totalBytes = body.contentLength()
                var downloadedBytes = 0L
                var lastEmitAt = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read

                            val now = System.currentTimeMillis()
                            if (now - lastEmitAt >= 120L || (totalBytes > 0L && downloadedBytes >= totalBytes)) {
                                lastEmitAt = now
                                onProgress(downloadedBytes, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }

                if (downloadedBytes <= 0L) {
                    throw IOException("Tệp APK tải về bị rỗng.")
                }

                onProgress(downloadedBytes, if (totalBytes > 0L) totalBytes else downloadedBytes)
            }

            if (destinationFile.exists()) {
                destinationFile.delete()
            }
            if (!tempFile.renameTo(destinationFile)) {
                tempFile.copyTo(destinationFile, overwrite = true)
                tempFile.delete()
            }
            destinationFile
        } catch (t: Throwable) {
            if (tempFile.exists()) {
                tempFile.delete()
            }
            throw t
        }
    }

    private fun selectApkAsset(assets: List<GitHubAssetDto>): GitHubAssetDto? {
        val apkAssets = assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
        }
        return apkAssets.firstOrNull { it.name.contains("release", ignoreCase = true) }
            ?: apkAssets.firstOrNull()
    }

    companion object {
        const val GITHUB_OWNER = "luonggato1412"
        const val GITHUB_REPO = "Voz"
        const val DEFAULT_LATEST_RELEASE_URL =
            "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
        const val DEFAULT_RELEASES_PAGE_URL =
            "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases"
    }
}
