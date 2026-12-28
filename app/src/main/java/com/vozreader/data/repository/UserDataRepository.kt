package com.vozreader.data.repository

import com.vozreader.data.local.db.AccountDao
import com.vozreader.data.local.db.AccountEntity
import com.vozreader.data.local.db.BookmarkDao
import com.vozreader.data.local.db.BookmarkEntity
import com.vozreader.data.local.db.HistoryDao
import com.vozreader.data.local.db.HistoryEntity
import com.vozreader.data.local.db.IgnoreDao
import com.vozreader.data.local.db.IgnoreEntity
import com.vozreader.data.local.db.IgnoreRuleType
import com.vozreader.domain.model.BbCodeBlock
import com.vozreader.domain.model.Post
import com.vozreader.domain.model.ThreadItem
import com.vozreader.domain.model.Visitor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pure client-side filtering helper for user and keyword ignore rules.
 */
object IgnoreFilter {

    fun shouldHidePost(post: Post, rules: List<IgnoreEntity>): Boolean {
        if (rules.isEmpty()) return false
        val postTextLower by lazy { collectPostText(post.contentBlocks).lowercase() }
        val authorLower = post.author.username.lowercase()

        return rules.any { rule ->
            when (rule.type) {
                IgnoreRuleType.USER -> {
                    val matchId = rule.userId != null && post.author.userId != null && rule.userId == post.author.userId
                    val matchName = !rule.username.isNullOrBlank() && rule.username.equals(post.author.username, ignoreCase = true)
                    matchId || matchName
                }
                IgnoreRuleType.KEYWORD -> {
                    val kw = rule.keyword?.trim()?.lowercase().orEmpty()
                    kw.isNotEmpty() && (postTextLower.contains(kw) || authorLower.contains(kw))
                }
                else -> false
            }
        }
    }

    fun shouldHideThread(thread: ThreadItem, rules: List<IgnoreEntity>): Boolean {
        if (rules.isEmpty()) return false
        val titleLower = thread.title.lowercase()

        return rules.any { rule ->
            when (rule.type) {
                IgnoreRuleType.USER -> {
                    val matchId = rule.userId != null && thread.authorId != null && rule.userId == thread.authorId
                    val matchName = !rule.username.isNullOrBlank() && rule.username.equals(thread.authorName, ignoreCase = true)
                    matchId || matchName
                }
                IgnoreRuleType.KEYWORD -> {
                    val kw = rule.keyword?.trim()?.lowercase().orEmpty()
                    kw.isNotEmpty() && titleLower.contains(kw)
                }
                else -> false
            }
        }
    }

    private fun collectPostText(blocks: List<BbCodeBlock>): String = buildString {
        blocks.forEach { block ->
            when (block) {
                is BbCodeBlock.TextBlock -> {
                    append(block.plainText())
                    append(' ')
                }
                is BbCodeBlock.QuoteBlock -> {
                    append(collectPostText(block.blocks))
                    append(' ')
                }
                is BbCodeBlock.SpoilerBlock -> {
                    append(collectPostText(block.blocks))
                    append(' ')
                }
                is BbCodeBlock.CodeBlock -> {
                    append(block.code)
                    append(' ')
                }
                is BbCodeBlock.ListBlock -> {
                    block.items.forEach { item -> append(collectPostText(item)).append(' ') }
                }
                else -> Unit
            }
        }
    }
}

interface UserDataRepository {
    val bookmarks: Flow<List<BookmarkEntity>>
    val history: Flow<List<HistoryEntity>>
    val ignoreRules: Flow<List<IgnoreEntity>>
    val readPagesByThreadId: Flow<Map<Long, Int>>

    fun observeBookmark(threadId: Long): Flow<BookmarkEntity?>
    suspend fun toggleBookmark(
        threadId: Long,
        title: String,
        forumName: String?,
        lastPage: Int,
        lastPostId: Long?,
    ): Boolean

    suspend fun recordThreadVisit(
        threadId: Long,
        title: String,
        forumName: String?,
        lastPage: Int,
        lastPostId: Long?,
    )

    suspend fun removeBookmark(threadId: Long)
    suspend fun removeHistory(threadId: Long)
    suspend fun clearHistory()
    suspend fun pruneExpiredHistory(nowMillis: Long = System.currentTimeMillis()): Int

    suspend fun ignoreUser(userId: Long?, username: String)
    suspend fun ignoreKeyword(keyword: String)
    suspend fun removeIgnoreRule(id: Long)
    suspend fun syncAccountMetadata(visitor: Visitor)
}

@Singleton
class DefaultUserDataRepository @Inject constructor(
    private val accountDao: AccountDao,
    private val bookmarkDao: BookmarkDao,
    private val historyDao: HistoryDao,
    private val ignoreDao: IgnoreDao,
) : UserDataRepository {

    override val bookmarks: Flow<List<BookmarkEntity>> = bookmarkDao.observeAll()
    override val history: Flow<List<HistoryEntity>> = historyDao.observeAll()
    override val ignoreRules: Flow<List<IgnoreEntity>> = ignoreDao.observeAll()
    override val readPagesByThreadId: Flow<Map<Long, Int>> = combine(
        bookmarks,
        history,
    ) { savedBookmarks, savedHistory ->
        buildMap {
            savedBookmarks.forEach { bm ->
                put(bm.threadId, bm.lastPage.coerceAtLeast(1))
            }
            savedHistory.forEach { hist ->
                put(hist.threadId, hist.lastPage.coerceAtLeast(1))
            }
        }
    }

    override fun observeBookmark(threadId: Long): Flow<BookmarkEntity?> =
        bookmarkDao.observeByThreadId(threadId)

    override suspend fun toggleBookmark(
        threadId: Long,
        title: String,
        forumName: String?,
        lastPage: Int,
        lastPostId: Long?,
    ): Boolean {
        val existing = bookmarkDao.getByThreadId(threadId)
        return if (existing != null) {
            bookmarkDao.deleteByThreadId(threadId)
            false
        } else {
            bookmarkDao.upsert(
                BookmarkEntity(
                    threadId = threadId,
                    title = title,
                    forumName = forumName,
                    lastPage = lastPage.coerceAtLeast(1),
                    lastPostId = lastPostId,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            true
        }
    }

    override suspend fun recordThreadVisit(
        threadId: Long,
        title: String,
        forumName: String?,
        lastPage: Int,
        lastPostId: Long?,
    ) {
        val now = System.currentTimeMillis()
        val safePage = lastPage.coerceAtLeast(1)

        historyDao.upsert(
            HistoryEntity(
                threadId = threadId,
                title = title,
                forumName = forumName,
                lastPage = safePage,
                lastPostId = lastPostId,
                visitedAt = now,
            ),
        )
        // Automatically update reading progress if the thread is bookmarked
        val existingBookmark = bookmarkDao.getByThreadId(threadId)
        if (existingBookmark != null) {
            bookmarkDao.upsert(
                existingBookmark.copy(
                    title = title.ifBlank { existingBookmark.title },
                    forumName = forumName ?: existingBookmark.forumName,
                    lastPage = safePage,
                    lastPostId = lastPostId ?: existingBookmark.lastPostId,
                    updatedAt = now,
                ),
            )
        }
        pruneExpiredHistory(now)
    }

    override suspend fun removeBookmark(threadId: Long) {
        bookmarkDao.deleteByThreadId(threadId)
    }

    override suspend fun removeHistory(threadId: Long) {
        historyDao.deleteByThreadId(threadId)
    }

    override suspend fun clearHistory() {
        historyDao.clearAll()
    }

    override suspend fun pruneExpiredHistory(nowMillis: Long): Int {
        val cutoff = nowMillis - TimeUnit.DAYS.toMillis(HISTORY_RETENTION_DAYS)
        return historyDao.deleteOlderThan(cutoff)
    }

    override suspend fun ignoreUser(userId: Long?, username: String) {
        val cleanName = username.trim()
        if (userId == null && cleanName.isEmpty()) return
        if (userId != null) {
            ignoreDao.deleteByUserId(userId)
        }
        ignoreDao.insert(
            IgnoreEntity(
                type = IgnoreRuleType.USER,
                userId = userId,
                username = cleanName.takeIf { it.isNotEmpty() },
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun ignoreKeyword(keyword: String) {
        val clean = keyword.trim()
        if (clean.isEmpty()) return
        ignoreDao.insert(
            IgnoreEntity(
                type = IgnoreRuleType.KEYWORD,
                keyword = clean,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun removeIgnoreRule(id: Long) {
        ignoreDao.deleteById(id)
    }

    override suspend fun syncAccountMetadata(visitor: Visitor) {
        if (visitor.isLoggedIn && visitor.userId != null && !visitor.username.isNullOrBlank()) {
            accountDao.upsert(
                AccountEntity(
                    userId = visitor.userId,
                    username = visitor.username,
                    avatarUrl = visitor.avatarUrl,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        } else if (!visitor.isLoggedIn) {
            accountDao.clearAll()
        }
    }

    companion object {
        const val HISTORY_RETENTION_DAYS = 30L
    }
}
