package com.vozreader.data.network

import com.vozreader.data.local.CookieStorage
import com.vozreader.data.local.CryptoManager
import com.vozreader.data.local.DecryptResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemoryCookieStorage(initial: String? = null) : CookieStorage {
    var payload: String? = initial
    var clearCount: Int = 0

    override suspend fun readEncryptedPayload(): String? = payload

    override suspend fun writeEncryptedPayload(payload: String) {
        this.payload = payload
    }

    override suspend fun clear() {
        clearCount++
        payload = null
    }
}

private class FakeCryptoManager(
    private val forceCorruptedDecrypt: Boolean = false,
) : CryptoManager {
    var resetCount: Int = 0

    override fun encrypt(plainText: String): String = "enc:$plainText"

    override fun decrypt(payload: String): DecryptResult {
        if (forceCorruptedDecrypt) return DecryptResult.Corrupted
        return if (payload.startsWith("enc:")) {
            DecryptResult.Success(payload.removePrefix("enc:"))
        } else {
            DecryptResult.Corrupted
        }
    }

    override fun resetKey() {
        resetCount++
    }
}

private class FakeWebViewCookieBridge : WebViewCookieBridge {
    val cookieHeaders = mutableMapOf<String, String>()
    val setHistory = mutableListOf<Pair<String, String>>()
    var flushCount: Int = 0
    var removeAllCount: Int = 0

    override fun getCookie(url: String): String? = cookieHeaders[url]

    override fun setCookie(url: String, cookieHeader: String) {
        setHistory += url to cookieHeader
    }

    override fun removeAllCookies() {
        removeAllCount++
        cookieHeaders.clear()
    }

    override fun flush() {
        flushCount++
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PersistentCookieJarTest {

    private val vozUrl = "https://voz.vn/f/17/".toHttpUrl()
    private val otherUrl = "https://example.com/".toHttpUrl()

    @Test
    fun savesLoadsPersistsAndRestoresCookies() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val storage = InMemoryCookieStorage()
        val crypto = FakeCryptoManager()
        var now = 1_000_000L

        val jar = PersistentCookieJar(
            storage = storage,
            cryptoManager = crypto,
            clockMillis = { now },
            persistenceScope = scope,
        )

        val cookie = Cookie.Builder()
            .name("xf_session")
            .value("abc123")
            .domain("voz.vn")
            .path("/")
            .expiresAt(now + 60_000L)
            .secure()
            .httpOnly()
            .build()

        jar.saveFromResponse(vozUrl, listOf(cookie))
        jar.persistNow()

        assertEquals("abc123", jar.getCookieValue(vozUrl, "xf_session"))
        assertTrue(jar.loadForRequest(otherUrl).isEmpty())

        // Restore into a fresh jar instance from encrypted storage
        val restoredJar = PersistentCookieJar(
            storage = storage,
            cryptoManager = crypto,
            clockMillis = { now },
            persistenceScope = scope,
        )
        restoredJar.warmup()

        assertEquals("abc123", restoredJar.getCookieValue(vozUrl, "xf_session"))

        // Advance time past expiry -> cookie should be evicted
        now += 120_000L
        assertNull(restoredJar.getCookieValue(vozUrl, "xf_session"))
        scope.advanceUntilIdle()
    }

    @Test
    fun corruptedKeystorePayloadPurgesStorageAndFallsBackCleanly() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val storage = InMemoryCookieStorage(initial = "v1:invalid:ciphertext")
        val crypto = FakeCryptoManager(forceCorruptedDecrypt = true)

        val jar = PersistentCookieJar(
            storage = storage,
            cryptoManager = crypto,
            persistenceScope = scope,
        )
        jar.warmup()

        assertTrue(jar.loadForRequest(vozUrl).isEmpty())
        assertEquals(1, storage.clearCount)
        assertEquals(1, crypto.resetCount)
        assertNull(storage.payload)
    }

    @Test
    fun corruptedJsonPayloadPurgesStorageCleanly() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val storage = InMemoryCookieStorage(initial = "enc:{not-a-json-array}")
        val crypto = FakeCryptoManager()

        val jar = PersistentCookieJar(
            storage = storage,
            cryptoManager = crypto,
            persistenceScope = scope,
        )
        jar.warmup()

        assertTrue(jar.loadForRequest(vozUrl).isEmpty())
        assertEquals(1, storage.clearCount)
        assertNull(storage.payload)
    }

    @Test
    fun cookieSyncManagerSyncsBidirectionallyAndClearsStaleCfClearance() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val storage = InMemoryCookieStorage()
        val crypto = FakeCryptoManager()
        val bridge = FakeWebViewCookieBridge()
        val jar = PersistentCookieJar(
            storage = storage,
            cryptoManager = crypto,
            persistenceScope = scope,
        )
        val syncManager = CookieSyncManager(jar, bridge)

        // Simulate WebView holding cf_clearance and xf_csrf
        bridge.cookieHeaders[VozEndpoints.BASE_URL] = "cf_clearance=new_token_456; xf_csrf=csrf_999"
        assertTrue(syncManager.syncFromWebView(VozEndpoints.BASE_URL))
        assertEquals("new_token_456", syncManager.getOkHttpCookieValue(VozEndpoints.BASE_URL, "cf_clearance"))
        assertEquals("csrf_999", syncManager.getOkHttpCookieValue(VozEndpoints.BASE_URL, "xf_csrf"))
        assertTrue(bridge.flushCount >= 1)

        // Clear stale cf_clearance across both OkHttp and WebView
        syncManager.clearCookie(VozEndpoints.BASE_URL, VozEndpoints.CF_CLEARANCE_COOKIE)
        assertNull(syncManager.getOkHttpCookieValue(VozEndpoints.BASE_URL, "cf_clearance"))
        assertTrue(bridge.setHistory.any { it.second.startsWith("cf_clearance=; Max-Age=0") })

        // Saving a new OkHttp cookie automatically pushes it to WebView for voz.vn
        val newSession = Cookie.Builder()
            .name("xf_user")
            .value("42,secret")
            .domain("voz.vn")
            .path("/")
            .expiresAt(System.currentTimeMillis() + 60_000L)
            .build()
        jar.saveFromResponse(vozUrl, listOf(newSession))
        assertTrue(bridge.setHistory.any { it.second.contains("xf_user=42,secret") })

        // clearAll removes everything
        syncManager.clearAll()
        scope.advanceUntilIdle()
        assertFalse(jar.snapshotCookieNames(vozUrl).isNotEmpty())
        assertEquals(1, bridge.removeAllCount)
    }
}
