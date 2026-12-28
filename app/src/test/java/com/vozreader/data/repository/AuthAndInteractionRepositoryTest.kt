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
import com.vozreader.data.parser.InboxParser
import com.vozreader.data.parser.ThreadDetailParser
import com.vozreader.data.parser.ThreadListParser
import com.vozreader.data.parser.VisitorParser
import com.vozreader.data.parser.VozHtmlParser
import com.vozreader.data.parser.XenForoJsonParser
import com.vozreader.domain.error.VozException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class AuthAndInteractionRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var authRepository: DefaultAuthRepository
    private lateinit var interactionRepository: DefaultInteractionRepository
    private lateinit var inboxRepository: DefaultInboxRepository
    private var webViewRemovedAllCount = 0

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        webViewRemovedAllCount = 0

        val client = VozClient(
            okHttpClient = OkHttpClient(),
            challengeCoordinator = CloudflareChallengeCoordinator(),
            baseUrl = server.url("/").toString().trimEnd('/'),
        )
        val visitorParser = VisitorParser()
        val forumListParser = ForumListParser(visitorParser)
        val bbCodeParser = BbCodeParser()
        val htmlParser = VozHtmlParser(
            visitorParser = visitorParser,
            forumListParser = forumListParser,
            threadListParser = ThreadListParser(visitorParser, forumListParser),
            threadDetailParser = ThreadDetailParser(visitorParser, bbCodeParser),
            bbCodeParser = bbCodeParser,
        )
        val jsonParser = XenForoJsonParser()
        val inboxParser = InboxParser(visitorParser, bbCodeParser)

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
                override fun removeAllCookies() {
                    webViewRemovedAllCount++
                }
                override fun flush() = Unit
            },
        )

        authRepository = DefaultAuthRepository(client, htmlParser, cookieSync)
        interactionRepository = DefaultInteractionRepository(client, authRepository, jsonParser)
        inboxRepository = DefaultInboxRepository(client, inboxParser, jsonParser, authRepository)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun authRepositoryRefreshesSessionAndLogsOutCleanly() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(FixtureLoader.load("home_logged_in.html")))

        val visitor = authRepository.refreshSession()
        assertTrue(visitor.isLoggedIn)
        assertEquals("vozer_pro", visitor.username)
        assertEquals(5, visitor.alertsUnread)
        assertEquals("1735280000,token_from_input", authRepository.csrfToken.value)

        // Logout sends /logout/?t=... and clears local + WebView cookies
        server.enqueue(MockResponse().setResponseCode(200).setBody("OK"))
        authRepository.logout()

        assertFalse(authRepository.visitor.value.isLoggedIn)
        assertNull(authRepository.csrfToken.value)
        assertEquals(1, webViewRemovedAllCount)

        // Consume first "/" request and inspect logout request
        server.takeRequest()
        val logoutReq = server.takeRequest()
        assertTrue(logoutReq.path.orEmpty().startsWith("/logout/?t="))
    }

    @Test
    fun replyMultiQuoteAndCreateThreadSendXenForoJsonParamsAndUpdateBadges() = runBlocking {
        // Seed CSRF token via refreshSession
        server.enqueue(MockResponse().setResponseCode(200).setBody(FixtureLoader.load("home_logged_in.html")))
        authRepository.refreshSession()
        server.takeRequest()

        // 1. Reply to thread
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"status":"ok","visitor":{"alerts_unread":"7","conversations_unread":"4"}}""",
            ),
        )
        val replyRes = interactionRepository.replyToThread(
            threadId = 987654L,
            rawMessage = "Cảm ơn bác :adore:",
            currentPage = 2,
        )
        assertTrue(replyRes.isOk)
        assertEquals(7, authRepository.visitor.value.alertsUnread)
        assertEquals(4, authRepository.visitor.value.conversationsUnread)

        val replyReq = server.takeRequest()
        assertEquals("/t/987654/add-reply", replyReq.path)
        assertEquals("XMLHttpRequest", replyReq.getHeader("X-Requested-With"))
        val replyBody = replyReq.body.readUtf8()
        assertTrue(replyBody.contains("_xfResponseType=json"))
        assertTrue(replyBody.contains("_xfWithData=1"))
        assertTrue(replyBody.contains("_xfToken="))
        assertTrue(replyBody.contains("_xfRequestUri=%2Ft%2F987654%2Fpage-2"))

        // 2. Multi-quote
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"status":"ok","quote":"[QUOTE=\"A, post: 1\"]Hi[/QUOTE]\n[QUOTE=\"B, post: 2\"]Hello[/QUOTE]"}""",
            ),
        )
        val quotes = interactionRepository.fetchMultiQuote(987654L, listOf(1L, 2L), currentPage = 2)
        assertTrue(quotes.contains("[QUOTE=\"A, post: 1\"]Hi[/QUOTE]"))
        val mqReq = server.takeRequest()
        assertEquals("/t/987654/multi-quote", mqReq.path)

        // 3. Create thread
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"status":"ok","redirect":"https://voz.vn/t/thot-moi-tao.555888/"}""",
            ),
        )
        val created = interactionRepository.createThread(
            forumId = 17L,
            title = "Thớt mới tạo",
            rawMessage = "Nội dung mở đầu",
        )
        assertEquals(555888L, created.threadId)
        val createReq = server.takeRequest()
        assertEquals("/f/17/post-thread", createReq.path)
    }

    @Test
    fun reactEditDeleteAndErrorResponsesWorkCorrectly() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(FixtureLoader.load("home_logged_in.html")))
        authRepository.refreshSession()
        server.takeRequest()

        // React (Heart = 1)
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"ok","reactionId":1,"message":"Đã ưng"}"""))
        val react = interactionRepository.reactToPost(postId = 50021L, reactionId = 1, requestUri = "/t/987654/")
        assertTrue(react.reacted)
        assertEquals(1, react.reactionId)
        val reactReq = server.takeRequest()
        assertEquals("/p/50021/react?reaction_id=1", reactReq.path)
        assertTrue(!reactReq.getHeader("Origin").isNullOrBlank())
        assertTrue(reactReq.getHeader("Referer").orEmpty().endsWith("/t/987654/"))
        assertTrue(reactReq.getHeader("Accept").orEmpty().contains("application/json"))
        assertEquals("same-origin", reactReq.getHeader("Sec-Fetch-Site"))
        assertEquals("cors", reactReq.getHeader("Sec-Fetch-Mode"))
        assertEquals("empty", reactReq.getHeader("Sec-Fetch-Dest"))
        val reactBody = reactReq.body.readUtf8()
        assertFalse(reactBody.contains("reaction_id="))
        assertTrue(reactBody.contains("_xfToken="))

        // React fallback to /posts/{id}/react when /p/{id}/react returns empty body, plus un-react (reactionId: null)
        server.enqueue(MockResponse().setResponseCode(200).setBody(""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"ok","reactionId":null,"linkReactionId":1}"""))
        val unreact = interactionRepository.reactToPost(postId = 50021L, reactionId = 2, requestUri = "/t/987654/")
        assertFalse(unreact.reacted)
        assertNull(unreact.reactionId)
        assertEquals("/p/50021/react?reaction_id=2", server.takeRequest().path)
        assertEquals("/posts/50021/react?reaction_id=2", server.takeRequest().path)

        // Empty-body 403 includes server/cf-ray diagnostics in error message
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .addHeader("Server", "cloudflare")
                .addHeader("cf-ray", "90abc123-SGN")
                .setBody(""),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .addHeader("Server", "cloudflare")
                .addHeader("cf-ray", "90abc124-SGN")
                .setBody(""),
        )
        try {
            interactionRepository.reactToPost(postId = 50021L, reactionId = 1, requestUri = "/t/987654/")
            fail("Expected ForumError on empty 403")
        } catch (e: VozException.ForumError) {
            assertEquals(403, e.statusCode)
            assertTrue(e.message.orEmpty().contains("srv=cloudflare"))
            assertTrue(e.message.orEmpty().contains("ray=90abc123-SGN"))
            assertTrue(e.message.orEmpty().contains("/p/50021/react"))
        }
        server.takeRequest()
        server.takeRequest()

        // Edit
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"ok"}"""))
        assertTrue(interactionRepository.editPost(50021L, "Nội dung đã sửa", "/t/987654/").isOk)
        assertEquals("/p/50021/edit", server.takeRequest().path)

        // Delete
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"ok"}"""))
        assertTrue(interactionRepository.deletePost(50021L, "Gõ nhầm", "/t/987654/").isOk)
        assertEquals("/p/50021/delete", server.takeRequest().path)

        // Error JSON throws ForumError
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"error","errors":["Không đủ quyền xóa bài"]}"""))
        try {
            interactionRepository.deletePost(50021L)
            fail("Expected ForumError")
        } catch (e: VozException.ForumError) {
            assertEquals("Không đủ quyền xóa bài", e.errors.first())
        }
    }

    @Test
    fun inboxRepositoryLoadsAlertsConversationsAndSendsReply() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(FixtureLoader.load("alerts_page.html")))
        val alertsPage = inboxRepository.getAlerts()
        assertEquals(2, alertsPage.alerts.size)
        assertEquals("/account/alerts", server.takeRequest().path)

        server.enqueue(MockResponse().setResponseCode(200).setBody(FixtureLoader.load("conversations_list.html")))
        val convsPage = inboxRepository.getConversations(page = 2)
        assertEquals(1, convsPage.conversations.size)
        assertEquals("/conversations/page-2", server.takeRequest().path)

        server.enqueue(MockResponse().setResponseCode(200).setBody(FixtureLoader.load("conversation_detail.html")))
        val detailPage = inboxRepository.getConversationDetail(44001L)
        assertEquals(1, detailPage.messages.size)
        assertEquals("/conversations/44001/", server.takeRequest().path)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"status":"ok","visitor":{"conversations_unread":"0"}}""",
            ),
        )
        val reply = inboxRepository.replyToConversation(44001L, "Còn bác nhé!")
        assertTrue(reply.isOk)
        assertEquals(0, authRepository.visitor.value.conversationsUnread)
        val replyReq = server.takeRequest()
        assertEquals("/conversations/44001/add-reply", replyReq.path)
        assertEquals("XMLHttpRequest", replyReq.getHeader("X-Requested-With"))
    }
}
