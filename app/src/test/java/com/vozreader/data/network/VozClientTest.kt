package com.vozreader.data.network

import com.vozreader.data.local.DohProvider
import com.vozreader.data.local.DohSettings
import com.vozreader.data.local.NetworkPreferencesRepository
import com.vozreader.domain.error.VozException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

class VozClientTest {

    private lateinit var server: MockWebServer
    private lateinit var coordinator: CloudflareChallengeCoordinator
    private lateinit var client: VozClient

    private val testUserAgent = "TestVozMobileUA/1.0"

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        coordinator = CloudflareChallengeCoordinator()

        val okHttp = OkHttpClient.Builder()
            .addInterceptor(UserAgentInterceptor(object : UserAgentProvider {
                override val userAgent: String = testUserAgent
            }))
            .addInterceptor(CloudflareInterceptor())
            .build()

        client = VozClient(
            okHttpClient = okHttp,
            challengeCoordinator = coordinator,
            baseUrl = server.url("/").toString().trimEnd('/'),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun getAttachesUnifiedUserAgentAndAcceptLanguage() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html>ok</html>"))

        val response = client.get("/f/17/")
        assertEquals(200, response.statusCode)
        assertEquals("<html>ok</html>", response.body)

        val recorded = server.takeRequest()
        assertEquals(testUserAgent, recorded.getHeader("User-Agent"))
        assertTrue(recorded.getHeader("Accept-Language").orEmpty().contains("vi-VN"))
    }

    @Test
    fun postFormAttachesXenForo2AjaxParametersAndHeader() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"ok"}"""))

        val response = client.postForm(
            pathOrUrl = "/t/123456/add-reply",
            formFields = mapOf("message_html" to "<p>Hello voz</p>"),
            ajaxJson = true,
            xfToken = "1700000,abcdef",
            requestUri = "/t/123456/",
        )

        assertEquals(200, response.statusCode)
        val recorded = server.takeRequest()
        assertEquals("XMLHttpRequest", recorded.getHeader("X-Requested-With"))

        val body = recorded.body.readUtf8()
        assertTrue(body.contains("_xfResponseType=json"))
        assertTrue(body.contains("_xfWithData=1"))
        assertTrue(body.contains("_xfToken=1700000%2Cabcdef"))
        assertTrue(body.contains("_xfRequestUri=%2Ft%2F123456%2F"))
    }

    @Test
    fun followsRedirectAndPreservesFragmentInFinalUrl() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(303)
                .addHeader("Location", "/t/sample-thread.123456/page-4#post-987654"),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("<html>page 4</html>"),
        )

        val response = client.get("/t/123456/unread")
        assertEquals(200, response.statusCode)
        assertTrue(response.finalUrl.endsWith("/t/sample-thread.123456/page-4#post-987654"))
    }

    @Test
    fun retriesOnceWhenCloudflareVerificationSucceeds() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .addHeader("cf-mitigated", "challenge")
                .setBody("challenge"),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("<html>forum content</html>"),
        )

        val resolverJob = launch {
            while (coordinator.activeChallenge.value == null) {
                delay(10)
            }
            val active = coordinator.activeChallenge.value!!
            coordinator.resolveChallenge(active.id, succeeded = true)
        }

        val response = client.get("/f/17/")
        resolverJob.join()

        assertEquals(200, response.statusCode)
        assertEquals("<html>forum content</html>", response.body)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun stopsAfterSingleRetryWhenCloudflarePersists() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .addHeader("cf-mitigated", "challenge"),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .addHeader("cf-mitigated", "challenge"),
        )

        val resolverJob = launch {
            while (coordinator.activeChallenge.value == null) {
                delay(10)
            }
            coordinator.resolveChallenge(coordinator.activeChallenge.value!!.id, succeeded = true)
        }

        try {
            client.get("/f/17/")
            fail("Expected CloudflareChallengeException after max retry")
        } catch (e: VozException.CloudflareChallengeException) {
            assertEquals(403, e.statusCode)
        }
        resolverJob.join()
        assertEquals(2, server.requestCount)
    }

    @Test
    fun mapsHttp429ToRateLimitException() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(429)
                .addHeader("Retry-After", "30"),
        )

        try {
            client.get("/search/search")
            fail("Expected RateLimitException")
        } catch (e: VozException.RateLimitException) {
            assertEquals(30L, e.retryAfterSeconds)
        }
    }

    @Test
    fun dynamicDnsSwitchesProvidersLiveAndFallsBackToSystemDns() {
        val prefs = FakeNetworkPreferencesRepository()
        val cfIp = InetAddress.getByAddress(byteArrayOf(1, 1, 1, 1))
        val googleIp = InetAddress.getByAddress(byteArrayOf(8, 8, 8, 8))
        val systemIp = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))

        fun fixedDns(ip: InetAddress) = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = listOf(ip)
        }

        val dynamicDns = DynamicDns(
            preferencesRepository = prefs,
            cloudflareDns = fixedDns(cfIp),
            googleDns = fixedDns(googleIp),
            systemDns = fixedDns(systemIp),
        )

        // Default is Cloudflare DoH
        assertEquals(listOf(cfIp), dynamicDns.lookup("voz.vn"))

        // Switch live to Google DoH
        prefs.state.value = DohSettings(enabled = true, provider = DohProvider.GOOGLE)
        assertEquals(listOf(googleIp), dynamicDns.lookup("voz.vn"))

        // Disable DoH -> uses System DNS
        prefs.state.value = DohSettings(enabled = false, provider = DohProvider.GOOGLE)
        assertEquals(listOf(systemIp), dynamicDns.lookup("voz.vn"))

        // If DoH fails with UnknownHostException, fall back cleanly to System DNS
        val failingDohDns = DynamicDns(
            preferencesRepository = FakeNetworkPreferencesRepository(),
            cloudflareDns = object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    throw UnknownHostException("DoH unreachable")
                }
            },
            googleDns = fixedDns(googleIp),
            systemDns = fixedDns(systemIp),
        )
        assertEquals(listOf(systemIp), failingDohDns.lookup("voz.vn"))
    }
}

private class FakeNetworkPreferencesRepository : NetworkPreferencesRepository {
    val state = MutableStateFlow(DohSettings())
    override val dohSettings: StateFlow<DohSettings> = state

    override suspend fun setDohEnabled(enabled: Boolean) {
        state.value = state.value.copy(enabled = enabled)
    }

    override suspend fun setDohProvider(provider: DohProvider) {
        state.value = DohSettings(enabled = provider != DohProvider.SYSTEM, provider = provider)
    }
}
