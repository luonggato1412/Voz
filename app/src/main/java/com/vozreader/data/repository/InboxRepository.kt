package com.vozreader.data.repository

import com.vozreader.data.model.XenForoResponse
import com.vozreader.data.network.VozClient
import com.vozreader.data.parser.InboxParser
import com.vozreader.data.parser.XenForoJsonParser
import com.vozreader.domain.error.VozException
import com.vozreader.domain.model.AlertsPage
import com.vozreader.domain.model.ConversationDetailPage
import com.vozreader.domain.model.ConversationsPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

interface InboxRepository {
    suspend fun getAlerts(page: Int = 1): AlertsPage
    suspend fun getConversations(page: Int = 1): ConversationsPage
    suspend fun getConversationDetail(conversationId: Long, page: Int = 1): ConversationDetailPage
    suspend fun replyToConversation(conversationId: Long, rawMessage: String): XenForoResponse
}

@Singleton
class DefaultInboxRepository @Inject constructor(
    private val vozClient: VozClient,
    private val inboxParser: InboxParser,
    private val jsonParser: XenForoJsonParser,
    private val authRepository: AuthRepository,
) : InboxRepository {

    override suspend fun getAlerts(page: Int): AlertsPage {
        val path = if (page <= 1) "/account/alerts" else "/account/alerts?page=$page"
        val response = vozClient.get(path)
        ensureSuccess(response.statusCode)
        val parsed = withContext(Dispatchers.Default) {
            inboxParser.parseAlerts(response.body, finalUrl = response.finalUrl)
        }
        authRepository.updateFromPageMeta(parsed.meta)
        return parsed
    }

    override suspend fun getConversations(page: Int): ConversationsPage {
        val path = if (page <= 1) "/conversations/" else "/conversations/page-$page"
        val response = vozClient.get(path)
        ensureSuccess(response.statusCode)
        val parsed = withContext(Dispatchers.Default) {
            inboxParser.parseConversations(response.body, finalUrl = response.finalUrl)
        }
        authRepository.updateFromPageMeta(parsed.meta)
        return parsed
    }

    override suspend fun getConversationDetail(
        conversationId: Long,
        page: Int,
    ): ConversationDetailPage {
        val path = if (page <= 1) {
            "/conversations/$conversationId/"
        } else {
            "/conversations/$conversationId/page-$page"
        }
        val response = vozClient.get(path)
        ensureSuccess(response.statusCode)
        val parsed = withContext(Dispatchers.Default) {
            inboxParser.parseConversationDetail(
                html = response.body,
                conversationIdFallback = conversationId,
                finalUrl = response.finalUrl,
            )
        }
        authRepository.updateFromPageMeta(parsed.meta)
        return parsed
    }

    override suspend fun replyToConversation(
        conversationId: Long,
        rawMessage: String,
    ): XenForoResponse {
        val message = rawMessage.trim()
        if (message.isEmpty()) {
            throw VozException.ForumError(listOf("Nội dung tin nhắn không được để trống"))
        }
        val token = authRepository.requireCsrfToken()
        val httpResponse = vozClient.postForm(
            pathOrUrl = "/conversations/$conversationId/add-reply",
            formFields = mapOf(
                "message_html" to DefaultInteractionRepository.formatMessageHtml(message),
                "message" to message,
            ),
            ajaxJson = true,
            xfToken = token,
            requestUri = "/conversations/$conversationId/",
        )
        val parsed = jsonParser.parseOrThrow(httpResponse.body, statusCode = httpResponse.statusCode)
        authRepository.applyVisitorCounts(parsed.visitor)
        return parsed
    }

    private fun ensureSuccess(statusCode: Int) {
        if (statusCode !in 200..299) {
            throw VozException.ForumError(
                errors = listOf("Máy chủ trả về mã lỗi HTTP $statusCode"),
                statusCode = statusCode,
            )
        }
    }
}
