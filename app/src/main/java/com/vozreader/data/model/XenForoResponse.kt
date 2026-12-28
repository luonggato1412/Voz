package com.vozreader.data.model

data class XenForoHtmlPayload(
    val content: String = "",
    val title: String? = null,
)

data class XenForoVisitorCounts(
    val alertsUnread: Int? = null,
    val conversationsUnread: Int? = null,
)

/**
 * Normalized representation of XenForo 2 JSON responses returned when sending
 * `_xfResponseType=json` and `_xfWithData=1`.
 */
data class XenForoResponse(
    val status: String,
    val errors: List<String> = emptyList(),
    val html: XenForoHtmlPayload? = null,
    val visitor: XenForoVisitorCounts? = null,
    val redirect: String? = null,
    val message: String? = null,
    val quote: String? = null,
    val quoteHtml: String? = null,
    val reacted: Boolean? = null,
    val reactionId: Int? = null,
) {
    val isOk: Boolean
        get() = status.equals("ok", ignoreCase = true) && errors.isEmpty()
}
