package com.vozreader.data.repository

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class AppUpdateRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun versionComparator_handlesSemanticAndMultiDigitVersions() {
        assertTrue(AppVersionComparator.isNewer("v0.3.0", "0.2.0"))
        assertTrue(AppVersionComparator.isNewer("v0.10.0", "v0.2.9"))
        assertTrue(AppVersionComparator.isNewer("1.0.0", "0.9.9"))
        assertTrue(AppVersionComparator.isNewer("0.3.0", "0.3.0-beta1"))
        assertTrue(AppVersionComparator.isNewer("0.3.0-beta2", "0.3.0-beta1"))

        assertFalse(AppVersionComparator.isNewer("v0.3.0", "0.3.0"))
        assertFalse(AppVersionComparator.isNewer("0.2.0", "0.3.0"))
        assertFalse(AppVersionComparator.isNewer("0.3.0-rc1", "0.3.0"))
    }

    @Test
    fun checkForUpdate_parsesNewerReleaseAndPrefersReleaseApkAsset() = runTest {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody(
                    """
                    {
                      "tag_name": "v0.4.0",
                      "name": "VozReader v0.4.0",
                      "body": "### Có gì mới\n- Thêm nút cập nhật",
                      "html_url": "https://github.com/luonggato1412/Voz/releases/tag/v0.4.0",
                      "published_at": "2026-12-27T11:00:00Z",
                      "draft": false,
                      "prerelease": false,
                      "assets": [
                        {
                          "name": "checksums.txt",
                          "browser_download_url": "https://example.com/checksums.txt",
                          "size": 128
                        },
                        {
                          "name": "VozReader-v0.4.0-debug.apk",
                          "browser_download_url": "https://example.com/VozReader-v0.4.0-debug.apk",
                          "size": 5000000
                        },
                        {
                          "name": "VozReader-v0.4.0-release.apk",
                          "browser_download_url": "https://example.com/VozReader-v0.4.0-release.apk",
                          "size": 4100000
                        }
                      ]
                    }
                    """.trimIndent(),
                ),
        )
        server.start()
        try {
            val repo = GitHubAppUpdateRepository(
                okHttpClient = OkHttpClient(),
                latestReleaseUrl = server.url("/repos/luonggato1412/Voz/releases/latest").toString(),
            )
            val info = repo.checkForUpdate(currentVersion = "0.3.0")

            assertTrue(info.hasUpdate)
            assertEquals("0.3.0", info.currentVersion)
            assertEquals("0.4.0", info.latestVersion)
            assertEquals("v0.4.0", info.tagName)
            assertEquals("VozReader-v0.4.0-release.apk", info.apkFileName)
            assertEquals("https://example.com/VozReader-v0.4.0-release.apk", info.apkDownloadUrl)
            assertEquals(4100000L, info.apkSizeBytes)
            assertTrue(info.releaseNotes.contains("Thêm nút cập nhật"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun checkForUpdate_returnsUpToDateWhenVersionsMatch() = runTest {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "tag_name": "v0.3.0",
                      "name": "VozReader v0.3.0",
                      "html_url": "https://github.com/luonggato1412/Voz/releases/tag/v0.3.0",
                      "assets": []
                    }
                    """.trimIndent(),
                ),
        )
        server.start()
        try {
            val repo = GitHubAppUpdateRepository(
                okHttpClient = OkHttpClient(),
                latestReleaseUrl = server.url("/releases/latest").toString(),
            )
            val info = repo.checkForUpdate(currentVersion = "0.3.0")

            assertFalse(info.hasUpdate)
            assertEquals("0.3.0", info.latestVersion)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun checkForUpdate_throwsDescriptiveErrorOnRateLimit() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(403))
        server.start()
        try {
            val repo = GitHubAppUpdateRepository(
                okHttpClient = OkHttpClient(),
                latestReleaseUrl = server.url("/releases/latest").toString(),
            )
            var thrown: IOException? = null
            try {
                repo.checkForUpdate("0.3.0")
            } catch (e: IOException) {
                thrown = e
            }
            assertNotNull(thrown)
            assertTrue(thrown!!.message!!.contains("GitHub API"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun downloadApk_streamsContentAndReportsProgress() = runTest {
        val payload = ByteArray(40 * 1024) { idx -> (idx % 251).toByte() }
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(okio.Buffer().write(payload)),
        )
        server.start()
        try {
            val repo = GitHubAppUpdateRepository(okHttpClient = OkHttpClient())
            val dest = File(tempFolder.newFolder("updates"), "VozReader-v0.4.0-release.apk")
            var lastDownloaded = 0L
            var lastTotal = 0L

            val saved = repo.downloadApk(
                url = server.url("/VozReader-v0.4.0-release.apk").toString(),
                destinationFile = dest,
                onProgress = { downloaded, total ->
                    lastDownloaded = downloaded
                    lastTotal = total
                },
            )

            assertTrue(saved.exists())
            assertEquals(payload.size.toLong(), saved.length())
            assertEquals(payload.size.toLong(), lastDownloaded)
            assertEquals(payload.size.toLong(), lastTotal)
            assertFalse(File(dest.parentFile, "${dest.name}.download").exists())
        } finally {
            server.shutdown()
        }
    }
}
