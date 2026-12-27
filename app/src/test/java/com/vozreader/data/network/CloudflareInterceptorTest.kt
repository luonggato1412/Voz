package com.vozreader.data.network

import com.vozreader.domain.error.VozException
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class CloudflareInterceptorTest {

    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = OkHttpClient.Builder()
            .addInterceptor(CloudflareInterceptor())
            .build()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun passesThroughHttp200EvenIfBodyContainsCloudflareKeywords() {
        val body = "<html><title>Just a moment...</title><div>cf-turnstile discussion</div></html>"
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("Server", "cloudflare")
                .addHeader("Content-Type", "text/html; charset=utf-8")
                .setBody(body),
        )

        val request = Request.Builder().url(server.url("/t/123/")).build()
        client.newCall(request).execute().use { response ->
            assertEquals(200, response.code)
            assertEquals(body, response.body?.string())
        }
    }

    @Test
    fun throwsImmediatelyOnCfMitigatedChallengeHeader() {
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .addHeader("Server", "cloudflare")
                .addHeader("cf-mitigated", "challenge")
                .setBody(""),
        )

        val request = Request.Builder().url(server.url("/f/17/")).build()
        try {
            client.newCall(request).execute()
            fail("Expected CloudflareChallengeException")
        } catch (e: VozException.CloudflareChallengeException) {
            assertEquals(403, e.statusCode)
            assertTrue(e.url.endsWith("/f/17/"))
        }
    }

    @Test
    fun throwsOn403WithTurnstileHtmlBody() {
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .addHeader("Server", "cloudflare")
                .addHeader("Content-Type", "text/html")
                .setBody("<html><head><title>Just a moment...</title></head><body><div class=\"cf-turnstile\"></div></body></html>"),
        )

        val request = Request.Builder().url(server.url("/")).build()
        try {
            client.newCall(request).execute()
            fail("Expected CloudflareChallengeException")
        } catch (e: VozException.CloudflareChallengeException) {
            assertEquals(403, e.statusCode)
        }
    }

    @Test
    fun throwsOn503WithCloudflareRayAndJustAMomentBody() {
        server.enqueue(
            MockResponse()
                .setResponseCode(503)
                .addHeader("cf-ray", "9012abcd-SGN")
                .addHeader("Content-Type", "text/html")
                .setBody("<html><title>Just a moment...</title></html>"),
        )

        val request = Request.Builder().url(server.url("/whats-new/posts/")).build()
        try {
            client.newCall(request).execute()
            fail("Expected CloudflareChallengeException")
        } catch (e: VozException.CloudflareChallengeException) {
            assertEquals(503, e.statusCode)
        }
    }

    @Test
    fun skipsNonHtmlImageResponsesOn403() {
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .addHeader("Server", "cloudflare")
                .addHeader("Content-Type", "image/png")
                .setBody("cf-turnstile-raw-bytes"),
        )

        val request = Request.Builder().url(server.url("/attachments/123.png")).build()
        client.newCall(request).execute().use { response ->
            assertEquals(403, response.code)
        }
    }

    @Test
    fun doesNotMisclassifyNonCloudflare403() {
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .addHeader("Server", "nginx")
                .addHeader("Content-Type", "text/html")
                .setBody("<html><title>403 Forbidden</title><body>Access denied</body></html>"),
        )

        val request = Request.Builder().url(server.url("/private/")).build()
        client.newCall(request).execute().use { response ->
            assertEquals(403, response.code)
        }
    }
}
