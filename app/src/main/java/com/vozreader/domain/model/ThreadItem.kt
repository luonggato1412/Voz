package com.vozreader.domain.model

data class ThreadItem(
    val id: Long,
    val title: String,
    val url: String,
    val prefix: String? = null,
    val authorName: String,
    val authorId: Long? = null,
    val authorAvatarUrl: String? = null,
    val createdAt: String? = null,
    val replyCountText: String? = null,
    val viewCountText: String? = null,
    val lastPostTime: String? = null,
    val lastPostAuthor: String? = null,
    val isSticky: Boolean = false,
    val isLocked: Boolean = false,
    val isWatched: Boolean = false,
    val isStarred: Boolean = false,
    val isUnread: Boolean = false,
    val lastPage: Int = 1,
    val forumId: Long? = null,
    val forumName: String? = null,
)

data class ThreadListPage(
    val forumId: Long? = null,
    val forumTitle: String,
    val stickyThreads: List<ThreadItem>,
    val normalThreads: List<ThreadItem>,
    val subForums: List<ForumNode> = emptyList(),
    val pagination: Pagination = Pagination(),
    val meta: PageMeta = PageMeta(),
)
