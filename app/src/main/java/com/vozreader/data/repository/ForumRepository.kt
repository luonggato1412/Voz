package com.vozreader.data.repository

import com.vozreader.data.network.VozClient
import com.vozreader.data.parser.VozHtmlParser
import com.vozreader.domain.error.VozException
import com.vozreader.domain.model.ForumListPage
import com.vozreader.domain.model.PageMeta
import com.vozreader.domain.model.ThreadDetailPage
import com.vozreader.domain.model.ThreadListPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pure planner that selects up to [prefetchCount] (0..2) adjacent pages around [currentPage]
 * within `1..totalPages`, prioritizing the user's [movingForward] direction first and
 * automatically falling back to the opposite direction at boundaries (e.g. on the last page).
 */
object PagePrefetchPlanner {

    const val DEFAULT_PREFETCH_PAGES = 2
    const val MAX_PREFETCH_PAGES = 2

    fun computeTargetPages(
        currentPage: Int,
        totalPages: Int,
        prefetchCount: Int,
        movingForward: Boolean = true,
    ): List<Int> {
        val count = prefetchCount.coerceIn(0, MAX_PREFETCH_PAGES)
        if (count == 0 || totalPages <= 1) return emptyList()

        val validRange = 1..totalPages
        val candidates = if (movingForward) {
            listOf(
                currentPage + 1,
                currentPage + 2,
                currentPage - 1,
                currentPage - 2,
            )
        } else {
            listOf(
                currentPage - 1,
                currentPage - 2,
                currentPage + 1,
                currentPage + 2,
            )
        }

        return candidates
            .filter { it in validRange && it != currentPage }
            .distinct()
            .take(count)
    }
}

interface ForumRepository {
    val lastPageMeta: StateFlow<PageMeta>

    suspend fun getForumList(): ForumListPage

    suspend fun getWhatsNewPosts(pageUrl: String? = null): ThreadListPage

    suspend fun getForumThreads(
        forumId: Long,
        page: Int = 1,
        forceRefresh: Boolean = false,
    ): ThreadListPage

    fun getCachedForumThreads(forumId: Long, page: Int): ThreadListPage?

    suspend fun prefetchForumPages(forumId: Long, pages: List<Int>)

    fun invalidateForumCache(forumId: Long? = null)

    suspend fun getThreadDetail(
        threadId: Long,
        page: Int = 1,
        unread: Boolean = false,
        forceRefresh: Boolean = false,
    ): ThreadDetailPage

    fun getCachedThreadDetail(threadId: Long, page: Int): ThreadDetailPage?

    suspend fun prefetchThreadPages(threadId: Long, pages: List<Int>)

    fun invalidateThreadCache(threadId: Long? = null)

    suspend fun getPostReactions(
        postId: Long,
        reactionsUrl: String? = null,
    ): com.vozreader.domain.model.PostReactionsDetail

    fun parseReactionsBarFragment(
        htmlFragment: String,
    ): Pair<String?, List<com.vozreader.domain.model.PostReaction>>

    suspend fun resolvePostUrl(postId: Long): String
}

@Singleton
class DefaultForumRepository @Inject constructor(
    private val vozClient: VozClient,
    private val htmlParser: VozHtmlParser,
    private val authRepository: AuthRepository,
) : ForumRepository {

    private data class ForumCacheKey(
        val forumId: Long,
        val page: Int,
        val visitorKey: String,
    )

    private data class ThreadCacheKey(
        val threadId: Long,
        val page: Int,
        val visitorKey: String,
    )

    private data class CacheEntry<T>(
        val data: T,
        val cachedAtMs: Long,
    )

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cacheLock = Any()

    private val forumCache = object : LinkedHashMap<ForumCacheKey, CacheEntry<ThreadListPage>>(
        MAX_CACHED_FORUM_PAGES + 4,
        0.75f,
        true,
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<ForumCacheKey, CacheEntry<ThreadListPage>>?,
        ): Boolean = size > MAX_CACHED_FORUM_PAGES
    }

    private val threadCache = object : LinkedHashMap<ThreadCacheKey, CacheEntry<ThreadDetailPage>>(
        MAX_CACHED_THREAD_PAGES + 4,
        0.75f,
        true,
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<ThreadCacheKey, CacheEntry<ThreadDetailPage>>?,
        ): Boolean = size > MAX_CACHED_THREAD_PAGES
    }

    private val inFlightForumLoads = HashMap<ForumCacheKey, Deferred<ThreadListPage>>()
    private val inFlightThreadLoads = HashMap<ThreadCacheKey, Deferred<ThreadDetailPage>>()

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

    override fun getCachedForumThreads(forumId: Long, page: Int): ThreadListPage? {
        val normalizedPage = page.coerceAtLeast(1)
        val key = ForumCacheKey(forumId, normalizedPage, currentVisitorKey())
        return readValidCache(cacheLock, forumCache, key)
    }

    override suspend fun getForumThreads(
        forumId: Long,
        page: Int,
        forceRefresh: Boolean,
    ): ThreadListPage {
        val normalizedPage = page.coerceAtLeast(1)
        if (!forceRefresh) {
            getCachedForumThreads(forumId, normalizedPage)?.let { cached ->
                recordMeta(cached.meta)
                return cached
            }
        }

        val key = ForumCacheKey(forumId, normalizedPage, currentVisitorKey())
        return try {
            val result = awaitOrLaunchForumFetch(
                key = key,
                forceRefresh = forceRefresh,
                allowCloudflarePrompt = true,
            )
            recordMeta(result.meta)
            result
        } catch (cf: VozException.CloudflareChallengeException) {
            // If we joined a background prefetch that failed silently on Cloudflare, retry once with prompt allowed.
            val retried = fetchForumPageNetwork(forumId, normalizedPage, allowCloudflarePrompt = true)
            putForumCache(ForumCacheKey(forumId, retried.pagination.currentPage.coerceAtLeast(1), currentVisitorKey()), retried)
            recordMeta(retried.meta)
            retried
        }
    }

    override suspend fun prefetchForumPages(forumId: Long, pages: List<Int>) {
        for (rawPage in pages) {
            currentCoroutineContext().ensureActive()
            val targetPage = rawPage.coerceAtLeast(1)
            if (getCachedForumThreads(forumId, targetPage) != null) continue

            val key = ForumCacheKey(forumId, targetPage, currentVisitorKey())
            try {
                awaitOrLaunchForumFetch(
                    key = key,
                    forceRefresh = false,
                    allowCloudflarePrompt = false,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: VozException.CloudflareChallengeException) {
                // Stop prefetching quietly until the user triggers interactive verification.
                break
            } catch (_: VozException.RateLimitException) {
                // Back off immediately if the server signals rate limiting.
                break
            } catch (_: Exception) {
                // Best-effort background prefetch: ignore transient errors.
            }
        }
    }

    override fun invalidateForumCache(forumId: Long?) {
        synchronized(cacheLock) {
            if (forumId == null) {
                forumCache.clear()
            } else {
                forumCache.keys.removeAll { it.forumId == forumId }
            }
        }
    }

    override fun getCachedThreadDetail(threadId: Long, page: Int): ThreadDetailPage? {
        val normalizedPage = page.coerceAtLeast(1)
        val key = ThreadCacheKey(threadId, normalizedPage, currentVisitorKey())
        return readValidCache(cacheLock, threadCache, key)
    }

    override suspend fun getThreadDetail(
        threadId: Long,
        page: Int,
        unread: Boolean,
        forceRefresh: Boolean,
    ): ThreadDetailPage {
        val normalizedPage = page.coerceAtLeast(1)
        if (unread) {
            val response = vozClient.get("/t/$threadId/unread")
            ensureSuccess(response.statusCode)
            val parsed = withContext(Dispatchers.Default) {
                htmlParser.parseThreadDetail(response.body, finalUrl = response.finalUrl)
            }
            recordMeta(parsed.meta)
            val resolvedPage = parsed.pagination.currentPage.coerceAtLeast(1)
            putThreadCache(
                key = ThreadCacheKey(threadId, resolvedPage, currentVisitorKey()),
                value = parsed.copy(anchorPostId = null),
            )
            return parsed
        }

        if (!forceRefresh) {
            getCachedThreadDetail(threadId, normalizedPage)?.let { cached ->
                recordMeta(cached.meta)
                return cached
            }
        }

        val key = ThreadCacheKey(threadId, normalizedPage, currentVisitorKey())
        return try {
            val result = awaitOrLaunchThreadFetch(
                key = key,
                forceRefresh = forceRefresh,
                allowCloudflarePrompt = true,
            )
            recordMeta(result.meta)
            result
        } catch (cf: VozException.CloudflareChallengeException) {
            val retried = fetchThreadPageNetwork(threadId, normalizedPage, allowCloudflarePrompt = true)
            putThreadCache(
                key = ThreadCacheKey(threadId, retried.pagination.currentPage.coerceAtLeast(1), currentVisitorKey()),
                value = retried.copy(anchorPostId = null),
            )
            recordMeta(retried.meta)
            retried
        }
    }

    override suspend fun prefetchThreadPages(threadId: Long, pages: List<Int>) {
        for (rawPage in pages) {
            currentCoroutineContext().ensureActive()
            val targetPage = rawPage.coerceAtLeast(1)
            if (getCachedThreadDetail(threadId, targetPage) != null) continue

            val key = ThreadCacheKey(threadId, targetPage, currentVisitorKey())
            try {
                awaitOrLaunchThreadFetch(
                    key = key,
                    forceRefresh = false,
                    allowCloudflarePrompt = false,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: VozException.CloudflareChallengeException) {
                break
            } catch (_: VozException.RateLimitException) {
                break
            } catch (_: Exception) {
                // Best-effort background prefetch: ignore transient errors.
            }
        }
    }

    override fun invalidateThreadCache(threadId: Long?) {
        synchronized(cacheLock) {
            if (threadId == null) {
                threadCache.clear()
            } else {
                threadCache.keys.removeAll { it.threadId == threadId }
            }
        }
    }

    override suspend fun getPostReactions(
        postId: Long,
        reactionsUrl: String?,
    ): com.vozreader.domain.model.PostReactionsDetail {
        val target = reactionsUrl?.takeIf { it.isNotBlank() } ?: "/p/$postId/reactions"
        val response = vozClient.get(target)
        ensureSuccess(response.statusCode)
        return withContext(Dispatchers.Default) {
            htmlParser.parseReactionsDetail(response.body)
        }
    }

    override fun parseReactionsBarFragment(
        htmlFragment: String,
    ): Pair<String?, List<com.vozreader.domain.model.PostReaction>> =
        htmlParser.parseReactionsBarFragment(htmlFragment)

    override suspend fun resolvePostUrl(postId: Long): String {
        val response = vozClient.get("/p/$postId/")
        ensureSuccess(response.statusCode)
        return response.finalUrl
    }

    private suspend fun awaitOrLaunchForumFetch(
        key: ForumCacheKey,
        forceRefresh: Boolean,
        allowCloudflarePrompt: Boolean,
    ): ThreadListPage {
        val deferred = synchronized(cacheLock) {
            if (!forceRefresh) {
                inFlightForumLoads[key]?.takeIf { it.isActive }?.let { return@synchronized it }
            }
            val job = repoScope.async {
                try {
                    val fetched = fetchForumPageNetwork(
                        forumId = key.forumId,
                        page = key.page,
                        allowCloudflarePrompt = allowCloudflarePrompt,
                    )
                    recordMeta(fetched.meta)
                    val actualPage = fetched.pagination.currentPage.coerceAtLeast(1)
                    val resolvedVisitorKey = visitorKeyOf(fetched.meta.visitor)
                    putForumCache(ForumCacheKey(key.forumId, actualPage, resolvedVisitorKey), fetched)
                    if (actualPage != key.page && fetched.meta.finalUrl?.contains("/page-${key.page}") == true) {
                        putForumCache(ForumCacheKey(key.forumId, key.page, resolvedVisitorKey), fetched)
                    }
                    fetched
                } finally {
                    synchronized(cacheLock) {
                        inFlightForumLoads.remove(key)
                    }
                }
            }
            inFlightForumLoads[key] = job
            job
        }
        return deferred.await()
    }

    private suspend fun awaitOrLaunchThreadFetch(
        key: ThreadCacheKey,
        forceRefresh: Boolean,
        allowCloudflarePrompt: Boolean,
    ): ThreadDetailPage {
        val deferred = synchronized(cacheLock) {
            if (!forceRefresh) {
                inFlightThreadLoads[key]?.takeIf { it.isActive }?.let { return@synchronized it }
            }
            val job = repoScope.async {
                try {
                    val fetched = fetchThreadPageNetwork(
                        threadId = key.threadId,
                        page = key.page,
                        allowCloudflarePrompt = allowCloudflarePrompt,
                    )
                    recordMeta(fetched.meta)
                    val cleanForCache = fetched.copy(anchorPostId = null)
                    val actualPage = fetched.pagination.currentPage.coerceAtLeast(1)
                    val resolvedVisitorKey = visitorKeyOf(fetched.meta.visitor)
                    putThreadCache(ThreadCacheKey(key.threadId, actualPage, resolvedVisitorKey), cleanForCache)
                    if (actualPage != key.page && fetched.meta.finalUrl?.contains("/page-${key.page}") == true) {
                        putThreadCache(ThreadCacheKey(key.threadId, key.page, resolvedVisitorKey), cleanForCache)
                    }
                    fetched
                } finally {
                    synchronized(cacheLock) {
                        inFlightThreadLoads.remove(key)
                    }
                }
            }
            inFlightThreadLoads[key] = job
            job
        }
        return deferred.await()
    }

    private suspend fun fetchForumPageNetwork(
        forumId: Long,
        page: Int,
        allowCloudflarePrompt: Boolean,
    ): ThreadListPage {
        val path = if (page <= 1) "/f/$forumId/" else "/f/$forumId/page-$page"
        val response = vozClient.get(path, allowCloudflarePrompt = allowCloudflarePrompt)
        ensureSuccess(response.statusCode)
        return withContext(Dispatchers.Default) {
            htmlParser.parseThreadList(response.body, finalUrl = response.finalUrl)
        }
    }

    private suspend fun fetchThreadPageNetwork(
        threadId: Long,
        page: Int,
        allowCloudflarePrompt: Boolean,
    ): ThreadDetailPage {
        val path = if (page <= 1) "/t/$threadId/" else "/t/$threadId/page-$page"
        val response = vozClient.get(path, allowCloudflarePrompt = allowCloudflarePrompt)
        ensureSuccess(response.statusCode)
        return withContext(Dispatchers.Default) {
            htmlParser.parseThreadDetail(response.body, finalUrl = response.finalUrl)
        }
    }

    private fun putForumCache(key: ForumCacheKey, value: ThreadListPage) {
        synchronized(cacheLock) {
            forumCache[key] = CacheEntry(value, System.currentTimeMillis())
        }
    }

    private fun putThreadCache(key: ThreadCacheKey, value: ThreadDetailPage) {
        synchronized(cacheLock) {
            threadCache[key] = CacheEntry(value, System.currentTimeMillis())
        }
    }

    private fun <K, V> readValidCache(
        lock: Any,
        map: MutableMap<K, CacheEntry<V>>,
        key: K,
    ): V? = synchronized(lock) {
        val entry = map[key] ?: return null
        val ageMs = System.currentTimeMillis() - entry.cachedAtMs
        if (ageMs > CACHE_TTL_MS) {
            map.remove(key)
            null
        } else {
            entry.data
        }
    }

    private fun currentVisitorKey(): String = visitorKeyOf(authRepository.visitor.value)

    private fun visitorKeyOf(visitor: com.vozreader.domain.model.Visitor): String =
        "${visitor.isLoggedIn}:${visitor.userId ?: 0L}"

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

    companion object {
        const val CACHE_TTL_MS = 3 * 60 * 1000L
        const val MAX_CACHED_FORUM_PAGES = 20
        const val MAX_CACHED_THREAD_PAGES = 25
    }
}
