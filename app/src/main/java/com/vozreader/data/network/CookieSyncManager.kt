package com.vozreader.data.network

import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Abstraction over [android.webkit.CookieManager] so cookie synchronization can be unit tested
 * on the JVM without requiring an Android WebView runtime.
 */
interface WebViewCookieBridge {
    fun getCookie(url: String): String?
    fun setCookie(url: String, cookieHeader: String)
    fun removeAllCookies()
    fun flush()
}

class AndroidWebViewCookieBridge : WebViewCookieBridge {
    private val cookieManager: CookieManager?
        get() = try {
            CookieManager.getInstance()
        } catch (_: Throwable) {
            null
        }

    override fun getCookie(url: String): String? = cookieManager?.getCookie(url)

    override fun setCookie(url: String, cookieHeader: String) {
        cookieManager?.setCookie(url, cookieHeader)
    }

    override fun removeAllCookies() {
        cookieManager?.removeAllCookies(null)
    }

    override fun flush() {
        cookieManager?.flush()
    }
}

/**
 * Synchronizes cookies bidirectionally between OkHttp's [PersistentCookieJar] and Android's
 * [CookieManager] for voz.vn.
 */
class CookieSyncManager(
    private val cookieJar: PersistentCookieJar,
    private val webViewBridge: WebViewCookieBridge = AndroidWebViewCookieBridge(),
) {

    init {
        cookieJar.onCookiesSaved = { url, savedCookies ->
            if (url.host.equals(VozEndpoints.HOST, ignoreCase = true) ||
                url.host.endsWith(".${VozEndpoints.HOST}", ignoreCase = true)
            ) {
                pushCookiesToWebView(url.toString(), savedCookies)
            }
        }
    }

    fun getWebViewCookieValue(url: String = VozEndpoints.BASE_URL, cookieName: String): String? {
        val raw = webViewBridge.getCookie(url) ?: return null
        return extractCookieValue(raw, cookieName)
    }

    fun getOkHttpCookieValue(url: String = VozEndpoints.BASE_URL, cookieName: String): String? {
        val httpUrl = url.toHttpUrlOrNull() ?: return null
        return cookieJar.getCookieValue(httpUrl, cookieName)
    }

    /**
     * Expires a specific cookie (e.g. stale `cf_clearance`) in both WebView and OkHttp before
     * loading a Cloudflare verification page so stale values cannot satisfy the completion check.
     */
    fun clearCookie(url: String = VozEndpoints.BASE_URL, cookieName: String) {
        val httpUrl = url.toHttpUrlOrNull() ?: return
        cookieJar.removeCookie(httpUrl.host, cookieName)
        webViewBridge.setCookie(url, "$cookieName=; Max-Age=0; Path=/")
        webViewBridge.setCookie(url, "$cookieName=; Max-Age=0; Path=/; Domain=.${httpUrl.host}")
        webViewBridge.flush()
    }

    fun syncFromWebView(url: String = VozEndpoints.BASE_URL): Boolean {
        val httpUrl = url.toHttpUrlOrNull() ?: return false
        webViewBridge.flush()
        val rawCookieHeader = webViewBridge.getCookie(url)?.takeIf { it.isNotBlank() } ?: return false
        cookieJar.upsertFromWebViewHeader(httpUrl, rawCookieHeader)
        return true
    }

    fun syncToWebView(url: String = VozEndpoints.BASE_URL) {
        val httpUrl = url.toHttpUrlOrNull() ?: return
        val okHttpCookies = cookieJar.loadForRequest(httpUrl)
        if (okHttpCookies.isEmpty()) return
        pushCookiesToWebView(url, okHttpCookies)
    }

    fun clearAll() {
        cookieJar.clearAll()
        webViewBridge.removeAllCookies()
        webViewBridge.flush()
    }

    private fun pushCookiesToWebView(url: String, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        for (cookie in cookies) {
            webViewBridge.setCookie(url, cookie.toString())
        }
        webViewBridge.flush()
    }

    companion object {
        fun extractCookieValue(rawCookieHeader: String, cookieName: String): String? {
            return rawCookieHeader.split(";")
                .asSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .mapNotNull { segment ->
                    val eqIdx = segment.indexOf('=')
                    if (eqIdx <= 0) return@mapNotNull null
                    val name = segment.substring(0, eqIdx).trim()
                    val value = segment.substring(eqIdx + 1).trim()
                    if (name.equals(cookieName, ignoreCase = true)) value else null
                }
                .firstOrNull { it.isNotEmpty() }
        }
    }
}
