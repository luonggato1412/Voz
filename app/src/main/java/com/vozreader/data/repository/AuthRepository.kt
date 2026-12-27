package com.vozreader.data.repository

import com.vozreader.data.model.XenForoVisitorCounts
import com.vozreader.data.network.CookieSyncManager
import com.vozreader.data.network.VozClient
import com.vozreader.data.parser.VozHtmlParser
import com.vozreader.domain.error.VozException
import com.vozreader.domain.model.PageMeta
import com.vozreader.domain.model.Visitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

interface AuthRepository {
    val visitor: StateFlow<Visitor>
    val csrfToken: StateFlow<String?>

    fun updateFromPageMeta(meta: PageMeta)
    fun applyVisitorCounts(counts: XenForoVisitorCounts?)
    suspend fun refreshSession(): Visitor
    suspend fun requireCsrfToken(): String
    suspend fun logout()
}

@Singleton
class DefaultAuthRepository @Inject constructor(
    private val vozClient: VozClient,
    private val htmlParser: VozHtmlParser,
    private val cookieSyncManager: CookieSyncManager,
) : AuthRepository {

    private val _visitor = MutableStateFlow(Visitor())
    override val visitor: StateFlow<Visitor> = _visitor.asStateFlow()

    private val _csrfToken = MutableStateFlow<String?>(null)
    override val csrfToken: StateFlow<String?> = _csrfToken.asStateFlow()

    override fun updateFromPageMeta(meta: PageMeta) {
        if (!meta.csrfToken.isNullOrBlank()) {
            _csrfToken.value = meta.csrfToken
        }
        _visitor.value = meta.visitor
    }

    override fun applyVisitorCounts(counts: XenForoVisitorCounts?) {
        if (counts == null) return
        _visitor.update { current ->
            current.copy(
                alertsUnread = counts.alertsUnread ?: current.alertsUnread,
                conversationsUnread = counts.conversationsUnread ?: current.conversationsUnread,
            )
        }
    }

    override suspend fun refreshSession(): Visitor {
        val response = vozClient.get("/")
        if (response.statusCode !in 200..299) {
            throw VozException.ForumError(
                errors = listOf("Không thể đồng bộ phiên đăng nhập (HTTP ${response.statusCode})"),
                statusCode = response.statusCode,
            )
        }
        val meta = withContext(Dispatchers.Default) {
            htmlParser.parsePageMeta(response.body, finalUrl = response.finalUrl)
        }
        updateFromPageMeta(meta)
        return meta.visitor
    }

    override suspend fun requireCsrfToken(): String {
        _csrfToken.value?.takeIf { it.isNotBlank() }?.let { return it }
        refreshSession()
        return _csrfToken.value?.takeIf { it.isNotBlank() }
            ?: throw VozException.SessionExpiredException("Không tìm thấy mã CSRF (_xfToken). Vui lòng tải lại hoặc đăng nhập lại.")
    }

    override suspend fun logout() {
        val token = _csrfToken.value
        if (!token.isNullOrBlank()) {
            try {
                val encoded = URLEncoder.encode(token, Charsets.UTF_8.name())
                vozClient.get("/logout/?t=$encoded")
            } catch (_: Exception) {
                // Best-effort server logout; always clear local cookies below.
            }
        }
        cookieSyncManager.clearAll()
        _visitor.value = Visitor(isLoggedIn = false)
        _csrfToken.value = null
    }
}
