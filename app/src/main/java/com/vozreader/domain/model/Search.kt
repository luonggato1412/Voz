package com.vozreader.domain.model

data class SearchResultItem(
    val id: String,
    val title: String,
    val snippet: String? = null,
    val url: String,
    val threadId: Long? = null,
    val postId: Long? = null,
    val authorName: String? = null,
    val forumName: String? = null,
    val forumId: Long? = null,
    val timeText: String? = null,
    val isPostResult: Boolean = false,
)

data class SearchResultPage(
    val title: String = "Kết quả tìm kiếm",
    val results: List<SearchResultItem> = emptyList(),
    val pagination: Pagination = Pagination(),
    val meta: PageMeta = PageMeta(),
)
