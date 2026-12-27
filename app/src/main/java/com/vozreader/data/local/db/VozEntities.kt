package com.vozreader.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey
    val userId: Long,
    val username: String,
    val avatarUrl: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey
    val threadId: Long,
    val title: String,
    val forumName: String? = null,
    val lastPage: Int = 1,
    val lastPostId: Long? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey
    val threadId: Long,
    val title: String,
    val forumName: String? = null,
    val lastPage: Int = 1,
    val lastPostId: Long? = null,
    val visitedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "ignore_rules")
data class IgnoreEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val type: String, // IgnoreRuleType.USER or IgnoreRuleType.KEYWORD
    val userId: Long? = null,
    val username: String? = null,
    val keyword: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

object IgnoreRuleType {
    const val USER = "USER"
    const val KEYWORD = "KEYWORD"
}
