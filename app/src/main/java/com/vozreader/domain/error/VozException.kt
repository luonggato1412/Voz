package com.vozreader.domain.error

import java.io.IOException

/**
 * Base exception hierarchy for all network, Cloudflare, authentication, forum, and parser errors.
 *
 * Extends [IOException] so subclasses can be safely thrown from OkHttp interceptors without
 * crashing OkHttp's internal call dispatcher.
 */
sealed class VozException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause) {

    class CloudflareChallengeException(
        val url: String,
        val statusCode: Int,
        message: String = "Cloudflare verification required (HTTP $statusCode) for $url",
    ) : VozException(message)

    class CaptchaError(
        message: String = "CAPTCHA verification required",
    ) : VozException(message)

    class TwoStepAuthenticationError(
        val redirectUrl: String? = null,
        message: String = "Two-step authentication required",
    ) : VozException(message)

    class SessionExpiredException(
        message: String = "Session has expired. Please sign in again.",
    ) : VozException(message)

    class RateLimitException(
        val retryAfterSeconds: Long? = null,
        message: String = "Too many requests (HTTP 429)",
    ) : VozException(message)

    class ForumError(
        val errors: List<String>,
        val statusCode: Int? = null,
        message: String = errors.joinToString("; ").ifBlank { "Forum returned an error" },
    ) : VozException(message)

    class ParseError(
        message: String,
        cause: Throwable? = null,
    ) : VozException(message, cause)

    class NetworkError(
        message: String,
        cause: Throwable? = null,
    ) : VozException(message, cause)
}
