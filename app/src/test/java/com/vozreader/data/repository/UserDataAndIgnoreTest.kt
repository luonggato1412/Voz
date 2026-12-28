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
import com.vozreader.domain.model.InlineSpan
import com.vozreader.domain.model.Post
import com.vozreader.domain.model.PostAuthor
import com.vozreader.domain.model.ThreadItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

private class FakeAccountDao : AccountDao {
    private val state = MutableStateFlow<AccountEntity?>(null)
    override fun observeCurrentAccount(): Flow<AccountEntity?> = state
    override suspend fun upsert(account: AccountEntity) { state.value = account }
    override suspend fun clearAll() { state.value = null }
}

private class FakeBookmarkDao : BookmarkDao {
    private val items = MutableStateFlow<Map<Long, BookmarkEntity>>(emptyMap())
    override fun observeAll(): Flow<List<BookmarkEntity>> = items.map { it.values.sortedByDescending { b -> b.updatedAt } }
    override fun observeByThreadId(threadId: Long): Flow<BookmarkEntity?> = items.map { it[threadId] }
    override suspend fun getByThreadId(threadId: Long): BookmarkEntity? = items.value[threadId]
    override suspend fun upsert(bookmark: BookmarkEntity) {
        items.value = items.value + (bookmark.threadId to bookmark)
    }
    override suspend fun deleteByThreadId(threadId: Long) {
        items.value = items.value - threadId
    }
}

private class FakeHistoryDao : HistoryDao {
    val items = MutableStateFlow<Map<Long, HistoryEntity>>(emptyMap())
    override fun observeAll(): Flow<List<HistoryEntity>> = items.map { it.values.sortedByDescending { h -> h.visitedAt } }
    override suspend fun upsert(history: HistoryEntity) {
        items.value = items.value + (history.threadId to history)
    }
    override suspend fun deleteByThreadId(threadId: Long) {
        items.value = items.value - threadId
    }
    override suspend fun deleteOlderThan(cutoffMillis: Long): Int {
        val before = items.value.size
        items.value = items.value.filterValues { it.visitedAt >= cutoffMillis }
        return before - items.value.size
    }
    override suspend fun clearAll() {
        items.value = emptyMap()
    }
}

private class FakeIgnoreDao : IgnoreDao {
    private var nextId = 1L
    private val items = MutableStateFlow<List<IgnoreEntity>>(emptyList())
    override fun observeAll(): Flow<List<IgnoreEntity>> = items
    override suspend fun insert(rule: IgnoreEntity): Long {
        val assigned = if (rule.id == 0L) nextId++ else rule.id
        items.value = listOf(rule.copy(id = assigned)) + items.value
        return assigned
    }
    override suspend fun deleteById(id: Long) {
        items.value = items.value.filterNot { it.id == id }
    }
    override suspend fun deleteByUserId(userId: Long) {
        items.value = items.value.filterNot { it.type == IgnoreRuleType.USER && it.userId == userId }
    }
    override suspend fun clearAll() {
        items.value = emptyList()
    }
}

class UserDataAndIgnoreTest {

    @Test
    fun bookmarkTracksLastReadPageAndHistoryPrunesEntriesOlderThan30Days() = runTest {
        val historyDao = FakeHistoryDao()
        val repo = DefaultUserDataRepository(
            accountDao = FakeAccountDao(),
            bookmarkDao = FakeBookmarkDao(),
            historyDao = historyDao,
            ignoreDao = FakeIgnoreDao(),
        )

        // Seed an old history record (35 days ago)
        val now = System.currentTimeMillis()
        val thirtyFiveDaysAgo = now - TimeUnit.DAYS.toMillis(35)
        historyDao.upsert(
            HistoryEntity(
                threadId = 111L,
                title = "Old thread",
                lastPage = 1,
                visitedAt = thirtyFiveDaysAgo,
            ),
        )

        // Toggle bookmark on thread 987654 at page 2
        val added = repo.toggleBookmark(
            threadId = 987654L,
            title = "Review phím cơ",
            forumName = "f17",
            lastPage = 2,
            lastPostId = 50021L,
        )
        assertTrue(added)
        assertEquals(2, repo.observeBookmark(987654L).first()?.lastPage)

        // Visiting page 5 updates both history and bookmark progress, and prunes 35-day-old history!
        repo.recordThreadVisit(
            threadId = 987654L,
            title = "Review phím cơ",
            forumName = "f17",
            lastPage = 5,
            lastPostId = 50099L,
        )

        assertEquals(5, repo.observeBookmark(987654L).first()?.lastPage)
        assertEquals(50099L, repo.observeBookmark(987654L).first()?.lastPostId)

        val history = repo.history.first()
        assertEquals(1, history.size)
        assertEquals(987654L, history[0].threadId)
        assertEquals(mapOf(987654L to 5), repo.readPagesByThreadId.first())

        // Recording another thread adds it to the live readPagesByThreadId map
        repo.recordThreadVisit(
            threadId = 222333L,
            title = "Thớt mới",
            forumName = "f33",
            lastPage = 3,
            lastPostId = null,
        )
        assertEquals(mapOf(987654L to 5, 222333L to 3), repo.readPagesByThreadId.first())

        // Clearing history still retains bookmarked thread reading progress
        repo.clearHistory()
        assertEquals(mapOf(987654L to 5), repo.readPagesByThreadId.first())

        // Toggling bookmark again removes it
        val stillBookmarked = repo.toggleBookmark(987654L, "Review phím cơ", "f17", 5, 50099L)
        assertFalse(stillBookmarked)
        assertTrue(repo.bookmarks.first().isEmpty())
        assertTrue(repo.readPagesByThreadId.first().isEmpty())
    }

    @Test
    fun ignoreFilterHidesMatchingUsersAndKeywordsCaseInsensitively() = runTest {
        val repo = DefaultUserDataRepository(
            accountDao = FakeAccountDao(),
            bookmarkDao = FakeBookmarkDao(),
            historyDao = FakeHistoryDao(),
            ignoreDao = FakeIgnoreDao(),
        )

        repo.ignoreUser(userId = 777L, username = "spammer_vn")
        repo.ignoreKeyword("Quảng Cáo")
        val rules = repo.ignoreRules.first()

        val blockedUserPost = Post(
            id = 1L,
            author = PostAuthor(userId = 777L, username = "spammer_vn"),
            contentBlocks = listOf(BbCodeBlock.TextBlock(listOf(InlineSpan.Text("Hello")))),
        )
        val blockedKeywordPost = Post(
            id = 2L,
            author = PostAuthor(userId = 100L, username = "normal_user"),
            contentBlocks = listOf(BbCodeBlock.TextBlock(listOf(InlineSpan.Text("Bài viết quảng cáo giá rẻ")))),
        )
        val normalPost = Post(
            id = 3L,
            author = PostAuthor(userId = 101L, username = "good_vozer"),
            contentBlocks = listOf(BbCodeBlock.TextBlock(listOf(InlineSpan.Text("Chia sẻ kỹ thuật Android")))),
        )

        assertTrue(IgnoreFilter.shouldHidePost(blockedUserPost, rules))
        assertTrue(IgnoreFilter.shouldHidePost(blockedKeywordPost, rules))
        assertFalse(IgnoreFilter.shouldHidePost(normalPost, rules))

        val blockedThread = ThreadItem(
            id = 10L,
            title = "Tin QUẢNG CÁO cuối tuần",
            url = "https://voz.vn/t/10/",
            authorName = "someone",
        )
        val cleanThread = ThreadItem(
            id = 11L,
            title = "Thảo luận Kotlin Compose",
            url = "https://voz.vn/t/11/",
            authorName = "dev",
        )
        assertTrue(IgnoreFilter.shouldHideThread(blockedThread, rules))
        assertFalse(IgnoreFilter.shouldHideThread(cleanThread, rules))
    }
}
