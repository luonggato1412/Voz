package com.vozreader.data.network

import com.vozreader.domain.error.VozException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

data class VozHttpResponse(
    val finalUrl: String,
    val statusCode: Int,
    val body: String,
    val headers: Map<String, List<String>>,
) {
    fun headerIgnoreCase(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.firstOrNull()
}

/**
 * High-level XenForo 2 HTTP client wrapping [OkHttpClient].
 *
 * Responsibilities:
 * - Resolves relative paths against [baseUrl] (`https://voz.vn`).
 * - Attaches XenForo 2 AJAX parameters (`_xfToken`, `_xfResponseType=json`, `_xfWithData=1`,
 *   `_xfRequestUri`, `X-Requested-With: XMLHttpRequest`) when requested.
 * - Preserves final resolved URLs including `#fragment` anchors across redirects (e.g. `/unread`).
 * - Coordinates Cloudflare verification via [CloudflareChallengeCoordinator] with at most 1 retry.
 */
class VozClient(
    private val okHttpClient: OkHttpClient,
    private val challengeCoordinator: CloudflareChallengeCoordinator,
    private val cookieSyncManager: CookieSyncManager? = null,
    private val baseUrl: String = VozEndpoints.BASE_URL,
) {

    suspend fun get(
        pathOrUrl: String,
        headers: Map<String, String> = emptyMap(),
        ajaxJson: Boolean = false,
        xfToken: String? = null,
        requestUri: String? = null,
        allowCloudflarePrompt: Boolean = true,
    ): VozHttpResponse {
        val url = resolveUrl(pathOrUrl, ajaxJson = ajaxJson, xfToken = xfToken, requestUri = requestUri)
        val requestBuilder = Request.Builder()
            .url(url)
            .get()

        requestBuilder.header("Sec-Fetch-Site", "same-origin")
        if (ajaxJson) {
            requestBuilder.header(VozEndpoints.HEADER_X_REQUESTED_WITH, VozEndpoints.VALUE_XML_HTTP_REQUEST)
            requestBuilder.header("Accept", ACCEPT_AJAX_JSON)
            requestBuilder.header("Sec-Fetch-Mode", "cors")
            requestBuilder.header("Sec-Fetch-Dest", "empty")
            if (!requestUri.isNullOrBlank()) {
                requestBuilder.header(
                    "Referer",
                    resolveUrl(requestUri, ajaxJson = false, xfToken = null, requestUri = null),
                )
            }
        } else {
            requestBuilder.header("Accept", ACCEPT_HTML_DOCUMENT)
            requestBuilder.header("Sec-Fetch-Mode", "navigate")
            requestBuilder.header("Sec-Fetch-Dest", "document")
        }
        headers.forEach { (k, v) -> requestBuilder.header(k, v) }

        return executeWithCloudflareRetry(
            request = requestBuilder.build(),
            allowCloudflarePrompt = allowCloudflarePrompt,
        )
    }

    suspend fun postForm(
        pathOrUrl: String,
        formFields: Map<String, String>,
        headers: Map<String, String> = emptyMap(),
        ajaxJson: Boolean = true,
        xfToken: String? = null,
        requestUri: String? = null,
    ): VozHttpResponse {
        val url = resolveUrl(pathOrUrl, ajaxJson = false, xfToken = null, requestUri = null)
        val formBuilder = FormBody.Builder()
        formFields.forEach { (k, v) -> formBuilder.add(k, v) }

        if (ajaxJson) {
            if (!formFields.containsKey(PARAM_XF_RESPONSE_TYPE)) {
                formBuilder.add(PARAM_XF_RESPONSE_TYPE, "json")
            }
            if (!formFields.containsKey(PARAM_XF_WITH_DATA)) {
                formBuilder.add(PARAM_XF_WITH_DATA, "1")
            }
        }
        if (!xfToken.isNullOrBlank() && !formFields.containsKey(PARAM_XF_TOKEN)) {
            formBuilder.add(PARAM_XF_TOKEN, xfToken)
        }
        if (!requestUri.isNullOrBlank() && !formFields.containsKey(PARAM_XF_REQUEST_URI)) {
            formBuilder.add(PARAM_XF_REQUEST_URI, requestUri)
        }

        val requestBuilder = Request.Builder()
            .url(url)
            .post(formBuilder.build())

        val origin = extractOrigin(baseUrl)
        if (origin != null) {
            requestBuilder.header("Origin", origin)
        }
        val referer = if (!requestUri.isNullOrBlank()) {
            resolveUrl(requestUri, ajaxJson = false, xfToken = null, requestUri = null)
        } else {
            "${baseUrl.trimEnd('/')}/"
        }
        requestBuilder.header("Referer", referer)

        requestBuilder.header("Sec-Fetch-Site", "same-origin")
        if (ajaxJson) {
            requestBuilder.header(VozEndpoints.HEADER_X_REQUESTED_WITH, VozEndpoints.VALUE_XML_HTTP_REQUEST)
            requestBuilder.header("Accept", ACCEPT_AJAX_JSON)
            requestBuilder.header("Sec-Fetch-Mode", "cors")
            requestBuilder.header("Sec-Fetch-Dest", "empty")
        } else {
            requestBuilder.header("Accept", ACCEPT_HTML_DOCUMENT)
            requestBuilder.header("Sec-Fetch-Mode", "navigate")
            requestBuilder.header("Sec-Fetch-Dest", "document")
        }
        headers.forEach { (k, v) -> requestBuilder.header(k, v) }

        return executeWithCloudflareRetry(requestBuilder.build())
    }

    private suspend fun executeWithCloudflareRetry(
        request: Request,
        allowCloudflarePrompt: Boolean = true,
    ): VozHttpResponse {
        var attempt = 0
        while (true) {
            try {
                return executeOnce(request)
            } catch (cfException: VozException.CloudflareChallengeException) {
                if (!allowCloudflarePrompt || attempt >= MAX_CLOUDFLARE_RETRIES) {
                    throw cfException
                }
                val previousClearance = cookieSyncManager?.getOkHttpCookieValue(
                    url = cfException.url,
                    cookieName = VozEndpoints.CF_CLEARANCE_COOKIE,
                )
                cookieSyncManager?.syncToWebView(cfException.url)

                val verified = challengeCoordinator.requestVerification(
                    url = cfException.url,
                    previousCfClearance = previousClearance,
                )
                if (!verified) {
                    throw cfException
                }
                attempt++
            }
        }
    }

    private suspend fun executeOnce(request: Request): VozHttpResponse = withContext(Dispatchers.IO) {
        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (response.code == HTTP_TOO_MANY_REQUESTS) {
                    val retryAfter = response.header("Retry-After")?.toLongOrNull()
                    throw VozException.RateLimitException(retryAfterSeconds = retryAfter)
                }

                val bodyString = response.body?.string().orEmpty()
                val finalUrl = resolveFinalUrlWithFragment(response)

                VozHttpResponse(
                    finalUrl = finalUrl,
                    statusCode = response.code,
                    body = bodyString,
                    headers = response.headers.toMultimap(),
                )
            }
        } catch (e: VozException) {
            throw e
        } catch (e: IOException) {
            throw VozException.NetworkError(e.message ?: "Network request failed", e)
        }
    }

    private fun resolveUrl(
        pathOrUrl: String,
        ajaxJson: Boolean,
        xfToken: String?,
        requestUri: String?,
    ): String {
        val absolute = if (pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://")) {
            pathOrUrl
        } else {
            val cleanBase = baseUrl.trimEnd('/')
            val cleanPath = if (pathOrUrl.startsWith("/")) pathOrUrl else "/$pathOrUrl"
            "$cleanBase$cleanPath"
        }

        if (!ajaxJson && xfToken.isNullOrBlank() && requestUri.isNullOrBlank()) {
            return absolute
        }

        val parsed = absolute.toHttpUrl()
        val builder = parsed.newBuilder()
        if (ajaxJson) {
            builder.setQueryParameter(PARAM_XF_RESPONSE_TYPE, "json")
            builder.setQueryParameter(PARAM_XF_WITH_DATA, "1")
        }
        if (!xfToken.isNullOrBlank()) {
            builder.setQueryParameter(PARAM_XF_TOKEN, xfToken)
        }
        if (!requestUri.isNullOrBlank()) {
            builder.setQueryParameter(PARAM_XF_REQUEST_URI, requestUri)
        }
        return builder.build().toString()
    }

    /**
     * OkHttp strips `#fragment` anchors when following redirects; inspect the redirect chain's
     * `Location` headers so URLs like `/t/123/unread` -> `/t/slug.123/page-4#post-999` retain
     * their fragment.
     */
    private fun resolveFinalUrlWithFragment(response: Response): String {
        val baseFinalUrl = response.request.url.toString()
        if (response.request.url.fragment != null) {
            return baseFinalUrl
        }

        var cursor = response.priorResponse
        var capturedFragment: String? = null
        while (cursor != null) {
            val location = cursor.header("Location")
            val hashIndex = location?.indexOf('#') ?: -1
            if (location != null && hashIndex >= 0 && hashIndex < location.lastIndex) {
                capturedFragment = location.substring(hashIndex + 1)
                break
            }
            cursor = cursor.priorResponse
        }

        return if (capturedFragment != null) {
            "$baseFinalUrl#$capturedFragment"
        } else {
            baseFinalUrl
        }
    }

    private fun extractOrigin(rawUrl: String): String? {
        return try {
            val parsed = rawUrl.toHttpUrl()
            val defaultPort = (parsed.scheme == "https" && parsed.port == 443) ||
                (parsed.scheme == "http" && parsed.port == 80)
            if (defaultPort) {
                "${parsed.scheme}://${parsed.host}"
            } else {
                "${parsed.scheme}://${parsed.host}:${parsed.port}"
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val MAX_CLOUDFLARE_RETRIES = 1
        private const val HTTP_TOO_MANY_REQUESTS = 429

        const val PARAM_XF_TOKEN = "_xfToken"
        const val PARAM_XF_RESPONSE_TYPE = "_xfResponseType"
        const val PARAM_XF_WITH_DATA = "_xfWithData"
        const val PARAM_XF_REQUEST_URI = "_xfRequestUri"

        private const val ACCEPT_AJAX_JSON = "application/json, text/javascript, */*; q=0.01"
        private const val ACCEPT_HTML_DOCUMENT = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
    }
}
