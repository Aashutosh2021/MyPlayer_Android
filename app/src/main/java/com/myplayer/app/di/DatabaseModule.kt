package com.myplayer.app.di

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.myplayer.app.data.local.AppDatabase
import com.myplayer.app.data.local.dao.*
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
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "myplayer_db"
        )
        .addMigrations(
            AppDatabase.MIGRATION_1_2,
            AppDatabase.MIGRATION_2_3,
            AppDatabase.MIGRATION_3_4,
            AppDatabase.MIGRATION_4_5,
            AppDatabase.MIGRATION_5_6,
            AppDatabase.MIGRATION_6_7,
            AppDatabase.MIGRATION_7_8
        )
        .addCallback(object : RoomDatabase.Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                // Safe WAL tuning: avoids full fsync on every history/playlist/lyrics write
                runCatching { db.query("PRAGMA synchronous = NORMAL").use { it.moveToFirst() } }
                runCatching { db.query("PRAGMA temp_store = MEMORY").use { it.moveToFirst() } }
                runCatching { db.query("PRAGMA cache_size = -16000").use { it.moveToFirst() } }
            }
        })
        .build()
    }

    @Provides fun provideSongDao(db: AppDatabase): SongDao = db.songDao()
    @Provides fun providePlaylistDao(db: AppDatabase): PlaylistDao = db.playlistDao()
    @Provides fun providePlaylistTransitionDao(db: AppDatabase): PlaylistTransitionDao = db.playlistTransitionDao()
    @Provides fun provideFavoriteDao(db: AppDatabase): FavoriteDao = db.favoriteDao()
    @Provides fun provideFolderDao(db: AppDatabase): FolderDao = db.folderDao()
    @Provides fun provideRecentHistoryDao(db: AppDatabase): RecentHistoryDao = db.recentHistoryDao()
    @Provides fun provideDownloadedSongDao(db: AppDatabase): DownloadedSongDao = db.downloadedSongDao()
    @Provides fun provideRecentSearchDao(db: AppDatabase): RecentSearchDao = db.recentSearchDao()
    @Provides @Singleton fun provideCachedLyricsDao(db: AppDatabase): com.myplayer.app.data.local.dao.CachedLyricsDao = db.cachedLyricsDao()
    @Provides @Singleton fun provideCachedRecommendationDao(db: AppDatabase): com.myplayer.app.data.local.dao.CachedRecommendationDao = db.cachedRecommendationDao()
    @Provides @Singleton fun providePlayedSongHistoryDao(db: AppDatabase): PlayedSongHistoryDao = db.playedSongHistoryDao()
}
