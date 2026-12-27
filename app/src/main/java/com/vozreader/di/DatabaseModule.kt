package com.vozreader.di

import android.content.Context
import androidx.room.Room
import com.vozreader.data.local.db.AccountDao
import com.vozreader.data.local.db.BookmarkDao
import com.vozreader.data.local.db.HistoryDao
import com.vozreader.data.local.db.IgnoreDao
import com.vozreader.data.local.db.VozDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideVozDatabase(
        @ApplicationContext context: Context,
    ): VozDatabase = Room.databaseBuilder(
        context,
        VozDatabase::class.java,
        VozDatabase.DB_NAME,
    )
        .fallbackToDestructiveMigration()
        .build()

    @Provides
    fun provideAccountDao(db: VozDatabase): AccountDao = db.accountDao()

    @Provides
    fun provideBookmarkDao(db: VozDatabase): BookmarkDao = db.bookmarkDao()

    @Provides
    fun provideHistoryDao(db: VozDatabase): HistoryDao = db.historyDao()

    @Provides
    fun provideIgnoreDao(db: VozDatabase): IgnoreDao = db.ignoreDao()
}
