package com.vozreader.data.repository

import com.vozreader.data.model.XenForoResponse
import com.vozreader.data.network.VozClient
import com.vozreader.data.parser.XenForoJsonParser
import com.vozreader.data.parser.XenForoUrlResolver
import com.vozreader.domain.error.VozException
import org.jsoup.Jsoup
import javax.inject.Inject
import javax.inject.Singleton

data class CreateThreadResult(
    val threadId: Long?,
    val redirectUrl: String?,
    val response: XenForoResponse,
)

data class ReactionResult(
    val reacted: Boolean,
    val reactionId: Int? = null,
    val message: String?,
    val response: XenForoResponse,
)

interface InteractionRepository {
    suspend fun replyToThread(
        threadId: Long,
        rawMessage: String,
        currentPage: Int = 1,
    ): XenForoResponse

    suspend fun fetchMultiQuote(
        threadId: Long,
        postIds: List<Long>,
        currentPage: Int = 1,
    ): String

    suspend fun createThread(
        forumId: Long,
        title: String,
        rawMessage: String,
        prefixId: Int? = null,
    ): CreateThreadResult

    suspend fun reactToPost(
        postId: Long,
        reactionId: Int = 1,
        requestUri: String = "/",
    ): ReactionResult

    suspend fun editPost(
        postId: Long,
        rawMessage: String,
        requestUri: String = "/",
    ): XenForoResponse

    suspend fun deletePost(
        postId: Long,
        reason: String = "",
        requestUri: String = "/",
    ): XenForoResponse
}

@Singleton
class DefaultInteractionRepository @Inject constructor(
    private val vozClient: VozClient,
    private val authRepository: AuthRepository,
    private val jsonParser: XenForoJsonParser,
) : InteractionRepository {

    override suspend fun replyToThread(
        threadId: Long,
        rawMessage: String,
        currentPage: Int,
    ): XenForoResponse {
        val message = rawMessage.trim()
        if (message.isEmpty()) {
            throw VozException.ForumError(listOf("Nội dung trả lời không được để trống"))
        }
        val token = authRepository.requireCsrfToken()
        val requestUri = if (currentPage <= 1) "/t/$threadId/" else "/t/$threadId/page-$currentPage"

        val httpResponse = vozClient.postForm(
            pathOrUrl = "/t/$threadId/add-reply",
            formFields = mapOf(
                "message_html" to formatMessageHtml(message),
                "message" to message,
            ),
            ajaxJson = true,
            xfToken = token,
            requestUri = requestUri,
        )
        return parseAndSync(httpResponse.body, httpResponse.statusCode)
    }

    override suspend fun fetchMultiQuote(
        threadId: Long,
        postIds: List<Long>,
        currentPage: Int,
    ): String {
        if (postIds.isEmpty()) return ""
        val token = authRepository.requireCsrfToken()
        val requestUri = if (currentPage <= 1) "/t/$threadId/" else "/t/$threadId/page-$currentPage"

        val fields = linkedMapOf<String, String>()
        val quotesJson = postIds.joinToString(prefix = "{", postfix = "}") { "\"$it\":true" }
        fields["quotes"] = quotesJson
        postIds.forEachIndexed { idx, postId ->
            fields["insert[$idx][id]"] = postId.toString()
            fields["insert[$idx][value]"] = "true"
        }

        val httpResponse = vozClient.postForm(
            pathOrUrl = "/t/$threadId/multi-quote",
            formFields = fields,
            ajaxJson = true,
            xfToken = token,
            requestUri = requestUri,
        )
        val parsed = parseAndSync(httpResponse.body, httpResponse.statusCode)

        val directQuote = parsed.quote?.takeIf { it.isNotBlank() }
        if (directQuote != null) return directQuote

        val quoteHtml = parsed.quoteHtml?.takeIf { it.isNotBlank() }
            ?: parsed.html?.content?.takeIf { it.isNotBlank() }
            ?: return ""

        return Jsoup.parseBodyFragment(quoteHtml).wholeText().trim()
    }

    override suspend fun createThread(
        forumId: Long,
        title: String,
        rawMessage: String,
        prefixId: Int?,
    ): CreateThreadResult {
        val cleanTitle = title.trim()
        val cleanMessage = rawMessage.trim()
        if (cleanTitle.isEmpty()) {
            throw VozException.ForumError(listOf("Tiêu đề thớt không được để trống"))
        }
        if (cleanMessage.isEmpty()) {
            throw VozException.ForumError(listOf("Nội dung bài viết không được để trống"))
        }
        val token = authRepository.requireCsrfToken()
        val fields = linkedMapOf(
            "title" to cleanTitle,
            "message_html" to formatMessageHtml(cleanMessage),
            "message" to cleanMessage,
        )
        if (prefixId != null && prefixId > 0) {
            fields["prefix_id"] = prefixId.toString()
        }

        val httpResponse = vozClient.postForm(
            pathOrUrl = "/f/$forumId/post-thread",
            formFields = fields,
            ajaxJson = true,
            xfToken = token,
            requestUri = "/f/$forumId/",
        )
        val parsed = parseAndSync(httpResponse.body, httpResponse.statusCode)
        val redirectUrl = parsed.redirect ?: httpResponse.finalUrl
        val createdThreadId = XenForoUrlResolver.extractThreadId(redirectUrl)
        return CreateThreadResult(
            threadId = createdThreadId,
            redirectUrl = redirectUrl,
            response = parsed,
        )
    }

    override suspend fun reactToPost(
        postId: Long,
        reactionId: Int,
        requestUri: String,
    ): ReactionResult {
        val token = authRepository.requireCsrfToken()
        val httpResponse = vozClient.postForm(
            pathOrUrl = "/p/$postId/react",
            formFields = mapOf("reaction_id" to reactionId.toString()),
            ajaxJson = true,
            xfToken = token,
            requestUri = requestUri,
        )
        val parsed = parseAndSync(httpResponse.body, httpResponse.statusCode)
        val reacted = parsed.reacted ?: true
        val resolvedReactionId = when {
            !reacted -> null
            parsed.reactionId != null && parsed.reactionId > 0 -> parsed.reactionId
            else -> reactionId
        }
        return ReactionResult(
            reacted = reacted,
            reactionId = resolvedReactionId,
            message = parsed.message,
            response = parsed,
        )
    }

    override suspend fun editPost(
        postId: Long,
        rawMessage: String,
        requestUri: String,
    ): XenForoResponse {
        val message = rawMessage.trim()
        if (message.isEmpty()) {
            throw VozException.ForumError(listOf("Nội dung bài viết không được để trống"))
        }
        val token = authRepository.requireCsrfToken()
        val httpResponse = vozClient.postForm(
            pathOrUrl = "/p/$postId/edit",
            formFields = mapOf(
                "message_html" to formatMessageHtml(message),
                "message" to message,
            ),
            ajaxJson = true,
            xfToken = token,
            requestUri = requestUri,
        )
        return parseAndSync(httpResponse.body, httpResponse.statusCode)
    }

    override suspend fun deletePost(
        postId: Long,
        reason: String,
        requestUri: String,
    ): XenForoResponse {
        val token = authRepository.requireCsrfToken()
        val httpResponse = vozClient.postForm(
            pathOrUrl = "/p/$postId/delete",
            formFields = mapOf(
                "reason" to reason.trim(),
                "hard_delete" to "0",
            ),
            ajaxJson = true,
            xfToken = token,
            requestUri = requestUri,
        )
        return parseAndSync(httpResponse.body, httpResponse.statusCode)
    }

    private fun parseAndSync(body: String, statusCode: Int): XenForoResponse {
        val parsed = jsonParser.parseOrThrow(body, statusCode = statusCode)
        authRepository.applyVisitorCounts(parsed.visitor)
        return parsed
    }

    companion object {
        /**
         * Escapes HTML meta-characters and converts plain/BBCode text lines into XenForo 2
         * `message_html` paragraphs while preserving BBCode tags (`[QUOTE]`, `:emoticon:`).
         */
        fun formatMessageHtml(rawText: String): String {
            val escaped = rawText
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
            return escaped.split("\n").joinToString(separator = "") { line ->
                if (line.isEmpty()) "<p><br></p>" else "<p>$line</p>"
            }
        }
    }
}
