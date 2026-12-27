package com.vozreader.data.repository

import com.vozreader.data.network.VozClient
import com.vozreader.data.parser.VozHtmlParser
import com.vozreader.domain.error.VozException
import com.vozreader.domain.model.ForumListPage
import com.vozreader.domain.model.PageMeta
import com.vozreader.domain.model.ThreadDetailPage
import com.vozreader.domain.model.ThreadListPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

interface ForumRepository {
    val lastPageMeta: StateFlow<PageMeta>

    suspend fun getForumList(): ForumListPage

    suspend fun getWhatsNewPosts(pageUrl: String? = null): ThreadListPage

    suspend fun getForumThreads(forumId: Long, page: Int = 1): ThreadListPage

    suspend fun getThreadDetail(
        threadId: Long,
        page: Int = 1,
        unread: Boolean = false,
    ): ThreadDetailPage

    suspend fun resolvePostUrl(postId: Long): String
}

@Singleton
class DefaultForumRepository @Inject constructor(
    private val vozClient: VozClient,
    private val htmlParser: VozHtmlParser,
    private val authRepository: AuthRepository,
) : ForumRepository {

    private val _lastPageMeta = MutableStateFlow(PageMeta())
    override val lastPageMeta: StateFlow<PageMeta> = _lastPageMeta.asStateFlow()

    override suspend fun getForumList(): ForumListPage {
        val response = vozClient.get("/")
        ensureSuccess(response.statusCode)
        val parsed = withContext(Dispatchers.Default) {
            htmlParser.parseForumList(response.body, finalUrl = response.finalUrl)
        }
        recordMeta(parsed.meta)
        return parsed
    }

    override suspend fun getWhatsNewPosts(pageUrl: String?): ThreadListPage {
        val target = pageUrl?.takeIf { it.isNotBlank() } ?: "/whats-new/posts/"
        val response = vozClient.get(target)
        ensureSuccess(response.statusCode)
        val parsed = withContext(Dispatchers.Default) {
            htmlParser.parseThreadList(response.body, finalUrl = response.finalUrl)
        }
        recordMeta(parsed.meta)
        return parsed
    }

    override suspend fun getForumThreads(forumId: Long, page: Int): ThreadListPage {
        val path = if (page <= 1) "/f/$forumId/" else "/f/$forumId/page-$page"
        val response = vozClient.get(path)
        ensureSuccess(response.statusCode)
        val parsed = withContext(Dispatchers.Default) {
            htmlParser.parseThreadList(response.body, finalUrl = response.finalUrl)
        }
        recordMeta(parsed.meta)
        return parsed
    }

    override suspend fun getThreadDetail(
        threadId: Long,
        page: Int,
        unread: Boolean,
    ): ThreadDetailPage {
        val path = when {
            unread -> "/t/$threadId/unread"
            page <= 1 -> "/t/$threadId/"
            else -> "/t/$threadId/page-$page"
        }
        val response = vozClient.get(path)
        ensureSuccess(response.statusCode)
        val parsed = withContext(Dispatchers.Default) {
            htmlParser.parseThreadDetail(response.body, finalUrl = response.finalUrl)
        }
        recordMeta(parsed.meta)
        return parsed
    }

    override suspend fun resolvePostUrl(postId: Long): String {
        val response = vozClient.get("/p/$postId/")
        ensureSuccess(response.statusCode)
        return response.finalUrl
    }

    private fun recordMeta(meta: PageMeta) {
        _lastPageMeta.value = meta
        authRepository.updateFromPageMeta(meta)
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
