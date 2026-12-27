package com.vozreader.domain.model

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
