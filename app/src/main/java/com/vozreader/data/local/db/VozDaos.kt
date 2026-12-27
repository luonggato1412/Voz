package com.vozreader.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY updatedAt DESC LIMIT 1")
    fun observeCurrentAccount(): Flow<AccountEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: AccountEntity)

    @Query("DELETE FROM accounts")
    suspend fun clearAll()
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE threadId = :threadId LIMIT 1")
    fun observeByThreadId(threadId: Long): Flow<BookmarkEntity?>

    @Query("SELECT * FROM bookmarks WHERE threadId = :threadId LIMIT 1")
    suspend fun getByThreadId(threadId: Long): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE threadId = :threadId")
    suspend fun deleteByThreadId(threadId: Long)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY visitedAt DESC")
    fun observeAll(): Flow<List<HistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(history: HistoryEntity)

    @Query("DELETE FROM history WHERE threadId = :threadId")
    suspend fun deleteByThreadId(threadId: Long)

    @Query("DELETE FROM history WHERE visitedAt < :cutoffMillis")
    suspend fun deleteOlderThan(cutoffMillis: Long): Int

    @Query("DELETE FROM history")
    suspend fun clearAll()
}

@Dao
interface IgnoreDao {
    @Query("SELECT * FROM ignore_rules ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<IgnoreEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: IgnoreEntity): Long

    @Query("DELETE FROM ignore_rules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM ignore_rules WHERE type = 'USER' AND userId = :userId")
    suspend fun deleteByUserId(userId: Long)

    @Query("DELETE FROM ignore_rules")
    suspend fun clearAll()
}
