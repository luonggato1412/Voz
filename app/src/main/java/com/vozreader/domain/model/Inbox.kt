package com.vozreader.domain.model

data class AlertItem(
    val id: Long,
    val actorName: String?,
    val actorAvatarUrl: String?,
    val summaryText: String,
    val targetUrl: String?,
    val timeText: String?,
    val isUnread: Boolean = false,
)

data class AlertsPage(
    val alerts: List<AlertItem>,
    val pagination: Pagination = Pagination(),
    val meta: PageMeta = PageMeta(),
)

data class ConversationItem(
    val id: Long,
    val title: String,
    val url: String,
    val starterName: String,
    val starterAvatarUrl: String?,
    val participants: List<String> = emptyList(),
    val replyCountText: String? = null,
    val lastReplyTime: String? = null,
    val lastReplyAuthor: String? = null,
    val isUnread: Boolean = false,
)

data class ConversationsPage(
    val conversations: List<ConversationItem>,
    val pagination: Pagination = Pagination(),
    val meta: PageMeta = PageMeta(),
)

data class ConversationMessage(
    val id: Long,
    val author: PostAuthor,
    val createdAt: String? = null,
    val contentBlocks: List<BbCodeBlock> = emptyList(),
)

data class ConversationDetailPage(
    val conversationId: Long,
    val title: String,
    val participants: List<String> = emptyList(),
    val messages: List<ConversationMessage>,
    val pagination: Pagination = Pagination(),
    val meta: PageMeta = PageMeta(),
)
