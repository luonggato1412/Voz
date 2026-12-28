package com.vozreader.data.parser

import com.vozreader.data.model.XenForoHtmlPayload
import com.vozreader.data.model.XenForoResponse
import com.vozreader.data.model.XenForoVisitorCounts
import com.vozreader.domain.error.VozException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import org.jsoup.Jsoup
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Resilient parser for XenForo 2 JSON responses (`_xfResponseType=json`).
 *
 * Handles XenForo quirks such as:
 * - `errors` being either a JSON array of strings or a field-keyed JSON object.
 * - `visitor.alerts_unread` / `conversations_unread` formatted as strings (`"1,234"`) or integers.
 * - `html` being either an object `{ "content": "...", "title": "..." }` or a plain string.
 */
@Singleton
class XenForoJsonParser @Inject constructor() {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parse(rawJson: String): XenForoResponse {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            throw VozException.ParseError("Empty JSON response from XenForo")
        }

        if (trimmed.startsWith("<")) {
            val doc = Jsoup.parse(trimmed)
            val isLoginPage = doc.selectFirst("form[action*='/login/login'], input[name='password']") != null
            if (isLoginPage) {
                throw VozException.SessionExpiredException("Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.")
            }
            val blockMsg = doc.selectFirst(".blockMessage--error, .blockMessage")?.text()?.trim()
            if (!blockMsg.isNullOrBlank()) {
                return XenForoResponse(status = "error", errors = listOf(blockMsg))
            }
        }

        val root = try {
            json.parseToJsonElement(trimmed).jsonObject
        } catch (e: Exception) {
            throw VozException.ParseError("Invalid XenForo JSON payload", e)
        }

        val status = root["status"].asStringOrNull() ?: "ok"
        val errors = parseErrors(root["errors"])
        val html = parseHtmlPayload(root["html"])
        val visitor = parseVisitor(root["visitor"])
        val redirect = root["redirect"].asStringOrNull()
        val message = root["message"].asStringOrNull()
        val quote = root["quote"].asStringOrNull()
        val quoteHtml = root["quoteHtml"].asStringOrNull()
        val reactionId = root["reactionId"].asFlexibleIntOrNull()
        val reacted = parseReacted(root)

        return XenForoResponse(
            status = status,
            errors = errors,
            html = html,
            visitor = visitor,
            redirect = redirect,
            message = message,
            quote = quote,
            quoteHtml = quoteHtml,
            reacted = reacted,
            reactionId = reactionId,
        )
    }

    /**
     * Parses and validates a XenForo JSON response, throwing [VozException.ForumError]
     * if `status != "ok"` or `errors` is non-empty.
     */
    fun parseOrThrow(rawJson: String, statusCode: Int? = null): XenForoResponse {
        val parsed = parse(rawJson)
        if (!parsed.isOk) {
            val errorList = parsed.errors.ifEmpty {
                listOf(parsed.message ?: "XenForo trả về trạng thái lỗi (${parsed.status})")
            }
            throw VozException.ForumError(errors = errorList, statusCode = statusCode)
        }
        return parsed
    }

    private fun parseErrors(element: JsonElement?): List<String> {
        if (element == null) return emptyList()
        return when (element) {
            is JsonArray -> element.mapNotNull { cleanHtmlText(it.asStringOrNull()) }
            is JsonObject -> element.values.mapNotNull { cleanHtmlText(it.asStringOrNull()) }
            is JsonPrimitive -> listOfNotNull(cleanHtmlText(element.contentOrNull))
        }
    }

    private fun parseHtmlPayload(element: JsonElement?): XenForoHtmlPayload? {
        if (element == null) return null
        return when (element) {
            is JsonObject -> {
                val content = element["content"].asStringOrNull().orEmpty()
                val title = element["title"].asStringOrNull() ?: element["h1"].asStringOrNull()
                XenForoHtmlPayload(content = content, title = title)
            }
            is JsonPrimitive -> {
                val content = element.contentOrNull.orEmpty()
                if (content.isNotEmpty()) XenForoHtmlPayload(content = content) else null
            }
            else -> null
        }
    }

    private fun parseVisitor(element: JsonElement?): XenForoVisitorCounts? {
        val obj = element as? JsonObject ?: return null
        val alerts = obj["alerts_unread"].asFlexibleIntOrNull()
        val conversations = obj["conversations_unread"].asFlexibleIntOrNull()
        if (alerts == null && conversations == null) return null
        return XenForoVisitorCounts(
            alertsUnread = alerts,
            conversationsUnread = conversations,
        )
    }

    private fun parseReacted(root: JsonObject): Boolean? {
        if (root.containsKey("reactionId")) {
            val reactionId = root["reactionId"].asFlexibleIntOrNull()
            return reactionId != null && reactionId > 0
        }
        val reaction = root["reaction"]
        if (reaction is JsonPrimitive) {
            return reaction.booleanOrNull
        }
        return null
    }

    private fun cleanHtmlText(raw: String?): String? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return Jsoup.parseBodyFragment(value).text().trim().takeIf { it.isNotEmpty() }
    }

    private fun JsonElement?.asStringOrNull(): String? =
        (this as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }

    private fun JsonElement?.asFlexibleIntOrNull(): Int? {
        val raw = (this as? JsonPrimitive)?.contentOrNull?.trim() ?: return null
        return raw.replace(",", "").replace("+", "").toIntOrNull()
    }
}
