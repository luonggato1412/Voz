package com.vozreader.domain.model

enum class VozReactionType(
    val id: Int,
    val label: String,
) {
    HEART(id = 1, label = "Ưng"),
    BRICK(id = 2, label = "Gạch"),
    OTHER(id = 0, label = "Cảm xúc"),
    ;

    companion object {
        fun fromIdOrLabel(id: Int?, label: String?): VozReactionType {
            val normalized = label?.trim()?.lowercase().orEmpty()
            return when {
                normalized.contains("gạch") ||
                    normalized.contains("gach") ||
                    normalized.contains("brick") ||
                    normalized.contains("dislike") ||
                    normalized.contains("unlike") ||
                    normalized.contains("ưng không nổi") -> BRICK

                normalized.contains("ưng") ||
                    normalized.contains("ung") ||
                    normalized.contains("tim") ||
                    normalized.contains("heart") ||
                    normalized.contains("love") ||
                    normalized.contains("thích") ||
                    normalized.contains("like") -> HEART

                id == 1 -> HEART
                id == 2 -> BRICK
                else -> OTHER
            }
        }
    }
}

data class PostReaction(
    val id: Int,
    val type: VozReactionType,
    val label: String = type.label,
    val imageUrl: String? = null,
)

data class PostReactionUser(
    val username: String,
    val userId: Long? = null,
    val avatarUrl: String? = null,
    val reaction: PostReaction,
)

data class PostReactionsDetail(
    val countsByType: Map<VozReactionType, Int> = emptyMap(),
    val users: List<PostReactionUser> = emptyList(),
)

data class PostAuthor(
    val userId: Long? = null,
    val username: String,
    val avatarUrl: String? = null,
    val userTitle: String? = null,
    val isOp: Boolean = false,
    val isStaff: Boolean = false,
)

data class Post(
    val id: Long,
    val numberInThread: Int? = null,
    val author: PostAuthor,
    val createdAt: String? = null,
    val createdAtTimestamp: Long? = null,
    val contentBlocks: List<BbCodeBlock> = emptyList(),
    val attachments: List<BbCodeBlock.ImageBlock> = emptyList(),
    val signatureBlocks: List<BbCodeBlock> = emptyList(),
    val reactionSummary: String? = null,
    val reactions: List<PostReaction> = emptyList(),
    val reactionsUrl: String? = null,
    val reactUrl: String? = null,
    val myReactionId: Int? = null,
    val isReacted: Boolean = false,
    val permalink: String? = null,
    val canEdit: Boolean = false,
    val canDelete: Boolean = false,
)

data class ThreadDetailPage(
    val threadId: Long? = null,
    val title: String,
    val prefix: String? = null,
    val forumId: Long? = null,
    val forumTitle: String? = null,
    val posts: List<Post>,
    val pagination: Pagination = Pagination(),
    val isLocked: Boolean = false,
    val isWatched: Boolean = false,
    val anchorPostId: Long? = null,
    val meta: PageMeta = PageMeta(),
)
