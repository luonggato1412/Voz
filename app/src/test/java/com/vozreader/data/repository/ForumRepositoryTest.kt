package com.vozreader.data.repository

import com.vozreader.data.local.CookieStorage
import com.vozreader.data.local.CryptoManager
import com.vozreader.data.local.DecryptResult
import com.vozreader.data.network.CloudflareChallengeCoordinator
import com.vozreader.data.network.CookieSyncManager
import com.vozreader.data.network.PersistentCookieJar
import com.vozreader.data.network.VozClient
import com.vozreader.data.network.WebViewCookieBridge
import com.vozreader.data.parser.BbCodeParser
import com.vozreader.data.parser.FixtureLoader
import com.vozreader.data.parser.ForumListParser
import com.vozreader.data.parser.ThreadDetailParser
import com.vozreader.data.parser.ThreadListParser
import com.vozreader.data.parser.VisitorParser
import com.vozreader.data.parser.VozHtmlParser
import com.vozreader.domain.error.VozException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class ForumRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var authRepository: DefaultAuthRepository
    private lateinit var repository: DefaultForumRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()

        val client = VozClient(
            okHttpClient = OkHttpClient(),
            challengeCoordinator = CloudflareChallengeCoordinator(),
            baseUrl = server.url("/").toString().trimEnd('/'),
        )
        val visitorParser = VisitorParser()
        val forumListParser = ForumListParser(visitorParser)
        val htmlParser = VozHtmlParser(
            visitorParser = visitorParser,
            forumListParser = forumListParser,
            threadListParser = ThreadListParser(visitorParser, forumListParser),
            threadDetailParser = ThreadDetailParser(visitorParser, BbCodeParser()),
            bbCodeParser = BbCodeParser(),
        )
        val cookieJar = PersistentCookieJar(
            storage = object : CookieStorage {
                override suspend fun readEncryptedPayload(): String? = null
                override suspend fun writeEncryptedPayload(payload: String) = Unit
                override suspend fun clear() = Unit
            },
            cryptoManager = object : CryptoManager {
                override fun encrypt(plainText: String): String = plainText
                override fun decrypt(payload: String): DecryptResult = DecryptResult.Success(payload)
                override fun resetKey() = Unit
            },
        )
        val cookieSync = CookieSyncManager(
            cookieJar = cookieJar,
            webViewBridge = object : WebViewCookieBridge {
                override fun getCookie(url: String): String? = null
                override fun setCookie(url: String, cookieHeader: String) = Unit
                override fun removeAllCookies() = Unit
                override fun flush() = Unit
            },
        )
        authRepository = DefaultAuthRepository(client, htmlParser, cookieSync)
        repository = DefaultForumRepository(client, htmlParser, authRepository)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun loadsForumListAndUpdatesLastPageMeta() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(FixtureLoader.load("home_logged_in.html")))

        val page = repository.getForumList()
        assertEquals(2, page.categories.size)
        assertEquals("/", server.takeRequest().path)
        assertTrue(repository.lastPageMeta.value.visitor.isLoggedIn)
        assertEquals(5, repository.lastPageMeta.value.visitor.alertsUnread)
    }

    @Test
    fun loadsWhatsNewPostsWithPerItemForumMetadata() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(FixtureLoader.load("whats_new_posts.html")))

        val page = repository.getWhatsNewPosts()
        assertEquals("/whats-new/posts/", server.takeRequest().path)
        assertNull(page.forumId)
        assertEquals(2, page.normalThreads.size)
        assertEquals(24L, page.normalThreads[0].forumId)
        assertEquals("Tư vấn cấu hình", page.normalThreads[0].forumName)
    }

    @Test
    fun loadsForumThreadsAndThreadDetailWithCorrectPaths() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(FixtureLoader.load("forum_f17_threads.html")))
        server.enqueue(MockResponse().setResponseCode(200).setBody(FixtureLoader.load("thread_detail_rich.html")))

        val forumPage = repository.getForumThreads(forumId = 17L, page = 2)
        assertEquals("/f/17/page-2", server.takeRequest().path)
        assertEquals(1, forumPage.stickyThreads.size)

        val threadPage = repository.getThreadDetail(threadId = 987654L, page = 2)
        assertEquals("/t/987654/page-2", server.takeRequest().path)
        assertEquals(3, threadPage.posts.size)
    }

    @Test
    fun throwsForumErrorOnHttp404() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404).setBody("Not found"))

        try {
            repository.getForumThreads(forumId = 999999L, page = 1)
            fail("Expected ForumError")
        } catch (e: VozException.ForumError) {
            assertEquals(404, e.statusCode)
        }
    }

    @Test
    fun pagePrefetchPlannerComputesForwardBackwardAndBoundaryPages() {
        // Page 1 / 50 forward -> [2, 3]
        assertEquals(
            listOf(2, 3),
            PagePrefetchPlanner.computeTargetPages(currentPage = 1, totalPages = 50, prefetchCount = 2, movingForward = true),
        )
        // Page 1 / 50 with count=1 -> [2]
        assertEquals(
            listOf(2),
            PagePrefetchPlanner.computeTargetPages(currentPage = 1, totalPages = 50, prefetchCount = 1, movingForward = true),
        )
        // Page 10 / 50 backward -> [9, 8]
        assertEquals(
            listOf(9, 8),
            PagePrefetchPlanner.computeTargetPages(currentPage = 10, totalPages = 50, prefetchCount = 2, movingForward = false),
        )
        // Last page 50 / 50 forward -> falls back to [49, 48]
        assertEquals(
            listOf(49, 48),
            PagePrefetchPlanner.computeTargetPages(currentPage = 50, totalPages = 50, prefetchCount = 2, movingForward = true),
        )
        // Single page -> empty
        assertEquals(
            emptyList<Int>(),
            PagePrefetchPlanner.computeTargetPages(currentPage = 1, totalPages = 1, prefetchCount = 2, movingForward = true),
        )
        // Disabled (0) -> empty
        assertEquals(
            emptyList<Int>(),
            PagePrefetchPlanner.computeTargetPages(currentPage = 3, totalPages = 20, prefetchCount = 0, movingForward = true),
        )
    }

    @Test
    fun prefetchedForumAndThreadPagesServeFromCacheWithoutExtraNetworkCalls() = runBlocking {
        val forumHtml = FixtureLoader.load("forum_f17_threads.html")
        val threadHtml = FixtureLoader.load("thread_detail_rich.html")

        // Prefetch forum pages 2 and 3
        server.enqueue(MockResponse().setResponseCode(200).setBody(forumHtml))
        server.enqueue(MockResponse().setResponseCode(200).setBody(forumHtml))
        repository.prefetchForumPages(forumId = 17L, pages = listOf(2, 3))
        assertEquals(2, server.requestCount)
        assertEquals("/f/17/page-2", server.takeRequest().path)
        assertEquals("/f/17/page-3", server.takeRequest().path)

        // Navigating to page 2 hits cache with zero new HTTP requests
        val cachedForum = repository.getCachedForumThreads(forumId = 17L, page = 2)
        assertTrue(cachedForum != null)
        val fetchedForum = repository.getForumThreads(forumId = 17L, page = 2, forceRefresh = false)
        assertEquals(cachedForum?.forumTitle, fetchedForum.forumTitle)
        assertEquals(2, server.requestCount)

        // Prefetch thread page 2, then read from cache and test forceRefresh invalidation
        server.enqueue(MockResponse().setResponseCode(200).setBody(threadHtml))
        repository.prefetchThreadPages(threadId = 987654L, pages = listOf(2))
        assertEquals(3, server.requestCount)
        assertEquals("/t/987654/page-2", server.takeRequest().path)

        val cachedThread = repository.getThreadDetail(threadId = 987654L, page = 2, forceRefresh = false)
        assertEquals(3, cachedThread.posts.size)
        assertEquals(3, server.requestCount)

        // forceRefresh bypasses cache and fetches fresh data
        server.enqueue(MockResponse().setResponseCode(200).setBody(threadHtml))
        repository.getThreadDetail(threadId = 987654L, page = 2, forceRefresh = true)
        assertEquals(4, server.requestCount)
    }
}
