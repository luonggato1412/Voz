package com.vozreader.domain.model

data class ForumCategory(
    val id: Long,
    val title: String,
    val forums: List<ForumNode>,
)

data class ForumNode(
    val id: Long,
    val title: String,
    val description: String? = null,
    val url: String,
    val threadCountText: String? = null,
    val messageCountText: String? = null,
    val lastPostTitle: String? = null,
    val lastPostAuthor: String? = null,
    val lastPostTime: String? = null,
    val subForums: List<ForumNode> = emptyList(),
)

data class ForumListPage(
    val categories: List<ForumCategory>,
    val meta: PageMeta,
)
