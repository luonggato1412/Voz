package com.vozreader.domain.model

data class Visitor(
    val isLoggedIn: Boolean = false,
    val userId: Long? = null,
    val username: String? = null,
    val avatarUrl: String? = null,
    val alertsUnread: Int = 0,
    val conversationsUnread: Int = 0,
)

data class PageMeta(
    val csrfToken: String? = null,
    val visitor: Visitor = Visitor(),
    val finalUrl: String? = null,
)

data class Pagination(
    val currentPage: Int = 1,
    val totalPages: Int = 1,
    val hasNext: Boolean = currentPage < totalPages,
    val hasPrev: Boolean = currentPage > 1,
    val nextPageUrl: String? = null,
    val prevPageUrl: String? = null,
)
