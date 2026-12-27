package com.vozreader.data.network

import com.vozreader.data.local.CookieStorage
import com.vozreader.data.local.CryptoManager
import com.vozreader.data.local.DecryptResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Serializable
internal data class StoredCookie(
    val name: String,
    val value: String,
    val expiresAt: Long,
    val domain: String,
    val path: String,
    val secure: Boolean,
    val httpOnly: Boolean,
    val hostOnly: Boolean,
    val persistent: Boolean,
) {
    fun toOkHttpCookie(): Cookie? {
        return try {
            val builder = Cookie.Builder()
                .name(name)
                .value(value)
                .expiresAt(expiresAt)
                .path(path)
            if (hostOnly) {
                builder.hostOnlyDomain(domain)
            } else {
                builder.domain(domain)
            }
            if (secure) builder.secure()
            if (httpOnly) builder.httpOnly()
            builder.build()
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    companion object {
        fun from(cookie: Cookie): StoredCookie = StoredCookie(
            name = cookie.name,
            value = cookie.value,
            expiresAt = cookie.expiresAt,
            domain = cookie.domain,
            path = cookie.path,
            secure = cookie.secure,
            httpOnly = cookie.httpOnly,
            hostOnly = cookie.hostOnly,
            persistent = cookie.persistent,
        )
    }
}

/**
 * Persistent OkHttp [CookieJar] backed by [CookieStorage] and encrypted via [CryptoManager].
 *
 * If persisted cookies fail Keystore decryption or JSON decoding (for example, after an OS key
 * invalidation or corrupted payload), storage is automatically purged and an empty session is used
 * rather than crashing.
 */
class PersistentCookieJar(
    private val storage: CookieStorage,
    private val cryptoManager: CryptoManager,
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val persistenceScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val json: Json = Json { ignoreUnknownKeys = true },
) : CookieJar {

    private val lock = Any()
    private val cookies = ConcurrentHashMap<String, StoredCookie>()

    @Volatile
    private var loaded: Boolean = false

    @Volatile
    var onCookiesSaved: ((HttpUrl, List<Cookie>) -> Unit)? = null

    suspend fun warmup() {
        if (loaded) return
        val encrypted = storage.readEncryptedPayload()
        var needsStoragePurge = false

        synchronized(lock) {
            if (loaded) return
            if (!encrypted.isNullOrBlank()) {
                when (val result = cryptoManager.decrypt(encrypted)) {
                    is DecryptResult.Success -> {
                        try {
                            val restored = json.decodeFromString<List<StoredCookie>>(result.plainText)
                            val now = clockMillis()
                            restored.filter { it.expiresAt > now }.forEach { stored ->
                                cookies[cookieKey(stored.domain, stored.path, stored.name)] = stored
                            }
                        } catch (_: SerializationException) {
                            cookies.clear()
                            needsStoragePurge = true
                        }
                    }
                    DecryptResult.Corrupted -> {
                        cookies.clear()
                        needsStoragePurge = true
                    }
                }
            }
            loaded = true
        }

        if (needsStoragePurge) {
            cryptoManager.resetKey()
            storage.clear()
        }
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        ensureLoaded()
        if (cookies.isEmpty()) return

        val now = clockMillis()
        val changed = mutableListOf<Cookie>()
        synchronized(lock) {
            for (cookie in cookies) {
                val key = cookieKey(cookie.domain, cookie.path, cookie.name)
                if (cookie.expiresAt <= now || cookie.value.isEmpty()) {
                    this.cookies.remove(key)
                } else {
                    this.cookies[key] = StoredCookie.from(cookie)
                }
                changed += cookie
            }
        }
        persistAsync()
        onCookiesSaved?.invoke(url, changed)
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        ensureLoaded()
        val now = clockMillis()
        var removedExpired = false
        val matched = mutableListOf<Cookie>()

        synchronized(lock) {
            val iterator = cookies.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                val stored = entry.value
                if (stored.expiresAt <= now) {
                    iterator.remove()
                    removedExpired = true
                    continue
                }
                val okHttpCookie = stored.toOkHttpCookie()
                if (okHttpCookie == null) {
                    iterator.remove()
                    removedExpired = true
                    continue
                }
                if (okHttpCookie.matches(url)) {
                    matched += okHttpCookie
                }
            }
        }

        if (removedExpired) {
            persistAsync()
        }
        return matched
    }

    /**
     * Imports a raw `CookieManager.getCookie(url)` header string (`name=value; name2=value2`)
     * into the jar with normalized domain and default expiration.
     */
    fun upsertFromWebViewHeader(url: HttpUrl, rawCookieHeader: String) {
        ensureLoaded()
        if (rawCookieHeader.isBlank()) return

        val defaultExpiry = clockMillis() + TimeUnit.DAYS.toMillis(DEFAULT_WEBVIEW_COOKIE_TTL_DAYS)
        val normalizedDomain = url.host.lowercase()
        val parsed = rawCookieHeader.split(";")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { pair ->
                val eqIndex = pair.indexOf('=')
                if (eqIndex <= 0) return@mapNotNull null
                val name = pair.substring(0, eqIndex).trim()
                val value = pair.substring(eqIndex + 1).trim()
                if (name.isEmpty()) return@mapNotNull null
                StoredCookie(
                    name = name,
                    value = value,
                    expiresAt = defaultExpiry,
                    domain = normalizedDomain,
                    path = "/",
                    secure = url.isHttps,
                    httpOnly = false,
                    hostOnly = false,
                    persistent = true,
                )
            }

        if (parsed.isEmpty()) return

        synchronized(lock) {
            for (stored in parsed) {
                // Remove stale hostOnly duplicates for the same domain/path/name before upserting.
                val key = cookieKey(stored.domain, stored.path, stored.name)
                if (stored.value.isEmpty()) {
                    cookies.remove(key)
                } else {
                    cookies[key] = stored
                }
            }
        }
        persistAsync()
    }

    fun getCookieValue(url: HttpUrl, name: String): String? =
        loadForRequest(url).firstOrNull { it.name.equals(name, ignoreCase = true) }?.value

    fun removeCookie(host: String, name: String) {
        ensureLoaded()
        val normalizedHost = host.lowercase().removePrefix(".")
        var removed = false
        synchronized(lock) {
            val iterator = cookies.entries.iterator()
            while (iterator.hasNext()) {
                val stored = iterator.next().value
                val storedDomain = stored.domain.lowercase().removePrefix(".")
                val domainMatches = storedDomain == normalizedHost || normalizedHost.endsWith(".$storedDomain")
                if (domainMatches && stored.name.equals(name, ignoreCase = true)) {
                    iterator.remove()
                    removed = true
                }
            }
        }
        if (removed) {
            persistAsync()
        }
    }

    fun snapshotCookieNames(url: HttpUrl): List<String> =
        loadForRequest(url).map { it.name }.distinct().sorted()

    fun clearAll() {
        synchronized(lock) {
            cookies.clear()
            loaded = true
        }
        persistenceScope.launch {
            storage.clear()
        }
    }

    private fun ensureLoaded() {
        if (!loaded) {
            runBlocking { warmup() }
        }
    }

    private fun persistAsync() {
        val snapshot = synchronized(lock) { cookies.values.toList() }
        persistenceScope.launch {
            persistSnapshot(snapshot)
        }
    }

    internal suspend fun persistNow() {
        val snapshot = synchronized(lock) { cookies.values.toList() }
        persistSnapshot(snapshot)
    }

    private suspend fun persistSnapshot(snapshot: List<StoredCookie>) {
        if (snapshot.isEmpty()) {
            storage.clear()
            return
        }
        val rawJson = json.encodeToString(snapshot)
        val encrypted = cryptoManager.encrypt(rawJson)
        if (encrypted != null) {
            storage.writeEncryptedPayload(encrypted)
        }
    }

    private fun cookieKey(domain: String, path: String, name: String): String =
        "${domain.lowercase().removePrefix(".")}|$path|$name"

    private companion object {
        const val DEFAULT_WEBVIEW_COOKIE_TTL_DAYS = 30L
    }
}
