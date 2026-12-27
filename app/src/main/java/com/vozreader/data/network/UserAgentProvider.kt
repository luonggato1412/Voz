package com.vozreader.data.network

import android.content.Context
import android.webkit.WebSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

interface UserAgentProvider {
    val userAgent: String
}

/**
 * Provides a single consistent mobile User-Agent sourced directly from Android WebView
 * so OkHttp requests match WebView's User-Agent and Sec-CH-UA fingerprint for Cloudflare.
 */
@Singleton
class AndroidUserAgentProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : UserAgentProvider {

    override val userAgent: String by lazy {
        try {
            WebSettings.getDefaultUserAgent(context).takeIf { it.isNotBlank() } ?: FALLBACK_USER_AGENT
        } catch (_: Throwable) {
            FALLBACK_USER_AGENT
        }
    }

    companion object {
        const val FALLBACK_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
