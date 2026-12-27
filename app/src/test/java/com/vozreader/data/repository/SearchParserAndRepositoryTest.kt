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
import com.vozreader.data.parser.SearchParser
import com.vozreader.data.parser.ThreadDetailParser
import com.vozreader.data.parser.ThreadListParser
import com.vozreader.data.parser.VisitorParser
import com.vozreader.data.parser.VozHtmlParser
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SearchParserAndRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var authRepository: DefaultAuthRepository
    private lateinit var searchRepository: DefaultSearchRepository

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
        val cookieSync = CookieSyncManager(
            cookieJar = PersistentCookieJar(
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
            ),
            webViewBridge = object : WebViewCookieBridge {
                override fun getCookie(url: String): String? = null
                override fun setCookie(url: String, cookieHeader: String) = Unit
                override fun removeAllCookies() = Unit
                override fun flush() = Unit
            },
        )
        authRepository = DefaultAuthRepository(client, htmlParser, cookieSync)
        searchRepository = DefaultSearchRepository(client, SearchParser(visitorParser), authRepository)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun searchesKeywordsWithForumAndTitleOnlyFiltersAndParsesResults() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(FixtureLoader.load("home_logged_in.html")))
        authRepository.refreshSession()
        server.takeRequest()

        server.enqueue(MockResponse().setResponseCode(200).setBody(FixtureLoader.load("search_results.html")))

        val page = searchRepository.search(
            keywords = "bàn phím cơ",
            author = "mech_lover",
            forumId = 17L,
            titleOnly = true,
        )

        val req = server.takeRequest()
        assertEquals("/search/search", req.path)
        val body = req.body.readUtf8()
        assertTrue(body.contains("keywords="))
        assertTrue(body.contains("c%5Busers%5D=mech_lover"))
        assertTrue(body.contains("c%5Bnodes%5D%5B%5D=17"))
        assertTrue(body.contains("c%5Btitle_only%5D=1"))

        assertEquals(2, page.results.size)
        assertEquals(987654L, page.results[0].threadId)
        assertEquals(50021L, page.results[0].postId)
        assertEquals("Chuyện trò linh tinh™", page.results[0].forumName)
        assertEquals("https://voz.vn/search/12345/?page=2", page.pagination.nextPageUrl)
    }

    @Test
    fun searchesMemberPostsViaMemberEndpointWhenKeywordsBlank() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(FixtureLoader.load("search_results.html")))

        val page = searchRepository.search(keywords = "", author = "mech_lover")
        val req = server.takeRequest()
        assertEquals("/search/member?content=post&username=mech_lover", req.path)
        assertEquals(2, page.results.size)
    }
}
