package com.vozreader.data.network

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Ensures all OkHttp requests share the exact mobile User-Agent used by WebView
 * along with Vietnamese locale preferences.
 */
class UserAgentInterceptor(
    private val userAgentProvider: UserAgentProvider,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val builder = original.newBuilder()

        if (original.header(HEADER_USER_AGENT) == null) {
            builder.header(HEADER_USER_AGENT, userAgentProvider.userAgent)
        }
        if (original.header(HEADER_ACCEPT_LANGUAGE) == null) {
            builder.header(HEADER_ACCEPT_LANGUAGE, DEFAULT_ACCEPT_LANGUAGE)
        }

        return chain.proceed(builder.build())
    }

    private companion object {
        const val HEADER_USER_AGENT = "User-Agent"
        const val HEADER_ACCEPT_LANGUAGE = "Accept-Language"
        const val DEFAULT_ACCEPT_LANGUAGE = "vi-VN,vi;q=0.9,en-US;q=0.8,en;q=0.7"
    }
}
