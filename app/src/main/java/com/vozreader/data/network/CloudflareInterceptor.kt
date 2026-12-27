package com.vozreader.data.network

import com.vozreader.domain.error.VozException
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Detects Cloudflare Turnstile / managed challenge responses on HTTP 403/503 and raises
 * [VozException.CloudflareChallengeException].
 *
 * Performance safeguards:
 * - Never peeks response bodies on HTTP 200 or any status other than 403/503.
 * - Checks the `cf-mitigated: challenge` header before reading any bytes.
 * - Skips body inspection for non-HTML media responses (e.g. Coil image loads).
 * - Limits inspection to at most 64 KiB via `response.peekBody(64 * 1024L)`.
 */
class CloudflareInterceptor : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)

        if (response.code != HTTP_FORBIDDEN && response.code != HTTP_SERVICE_UNAVAILABLE) {
            return response
        }

        val url = request.url.toString()

        // Fast path: Cloudflare explicitly signals a challenge via header; no body peek needed.
        if (response.header(HEADER_CF_MITIGATED).equals(VALUE_CHALLENGE, ignoreCase = true)) {
            val statusCode = response.code
            response.close()
            throw VozException.CloudflareChallengeException(url = url, statusCode = statusCode)
        }

        // Skip peeking non-HTML media responses (e.g. Coil image/video downloads returning 403).
        val contentType = response.header(HEADER_CONTENT_TYPE)?.lowercase().orEmpty()
        if (isNonHtmlMedia(contentType)) {
            return response
        }

        val bodySnippet = try {
            response.peekBody(MAX_PEEK_BYTES).string()
        } catch (_: Exception) {
            return response
        }

        val hasCloudflareHeader = isCloudflareServer(response)
        if (isCloudflareChallengeBody(bodySnippet, hasCloudflareHeader)) {
            val statusCode = response.code
            response.close()
            throw VozException.CloudflareChallengeException(url = url, statusCode = statusCode)
        }

        return response
    }

    private fun isNonHtmlMedia(contentType: String): Boolean {
        if (contentType.isBlank()) return false
        return NON_HTML_PREFIXES.any { contentType.startsWith(it) }
    }

    private fun isCloudflareServer(response: Response): Boolean {
        val server = response.header(HEADER_SERVER).orEmpty()
        val cfRay = response.header(HEADER_CF_RAY)
        return server.contains("cloudflare", ignoreCase = true) || !cfRay.isNullOrBlank()
    }

    private fun isCloudflareChallengeBody(body: String, hasCloudflareHeader: Boolean): Boolean {
        if (body.isBlank()) return false
        val lower = body.lowercase()

        if (STRONG_CHALLENGE_MARKERS.any { lower.contains(it) }) {
            return true
        }
        return hasCloudflareHeader && SOFT_CHALLENGE_MARKERS.any { lower.contains(it) }
    }

    companion object {
        const val MAX_PEEK_BYTES = 64 * 1024L

        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_SERVICE_UNAVAILABLE = 503

        private const val HEADER_CF_MITIGATED = "cf-mitigated"
        private const val VALUE_CHALLENGE = "challenge"
        private const val HEADER_SERVER = "Server"
        private const val HEADER_CF_RAY = "cf-ray"
        private const val HEADER_CONTENT_TYPE = "Content-Type"

        private val NON_HTML_PREFIXES = listOf(
            "image/",
            "video/",
            "audio/",
            "font/",
            "application/octet-stream",
        )

        private val STRONG_CHALLENGE_MARKERS = listOf(
            "cf-turnstile",
            "_cf_chl_opt",
            "/cdn-cgi/challenge-platform/",
            "challenges.cloudflare.com",
            "cf-challenge-running",
        )

        private val SOFT_CHALLENGE_MARKERS = listOf(
            "just a moment...",
            "attention required! | cloudflare",
            "checking your browser",
        )
    }
}
