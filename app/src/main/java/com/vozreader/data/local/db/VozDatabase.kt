package com.vozreader.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        AccountEntity::class,
        BookmarkEntity::class,
        HistoryEntity::class,
        IgnoreEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class VozDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun historyDao(): HistoryDao
    abstract fun ignoreDao(): IgnoreDao

    companion object {
        const val DB_NAME = "vozreader.db"
    }
}
