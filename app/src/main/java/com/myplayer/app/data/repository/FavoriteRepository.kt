package com.myplayer.app.data.repository

import com.myplayer.app.data.integrations.ScrobbleManager
import com.myplayer.app.data.local.dao.FavoriteDao
import com.myplayer.app.data.local.dao.SongDao
import com.myplayer.app.data.local.entity.FavoriteEntity
import com.myplayer.app.data.local.entity.SongEntity
import com.myplayer.app.data.model.toSongEntity
import com.myplayer.app.data.online.InnertubeApi
import com.myplayer.app.data.online.model.OnlineSong
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository owning User Favorites addition, deletion, and checks.
 * Standardizes Dispatchers.IO for SQLite transactions and structured error handling.
 * Consolidates mapping functions by invoking mapped extension helpers.
 *
 * Introduced in Phase R8 — Data Layer Consolidation.
 */
@Singleton
class FavoriteRepository @Inject constructor(
    private val favoriteDao: FavoriteDao,
    private val songDao: SongDao,
    private val scrobbleManager: Lazy<ScrobbleManager>,
    private val downloadRepository: Lazy<DownloadRepository>,
    private val innertubeApi: Lazy<InnertubeApi>
) {
    fun getFavoriteSongs(): Flow<List<SongEntity>> = favoriteDao.getFavoriteSongs()
    
    fun isFavorite(songId: String): Flow<Boolean> = favoriteDao.isFavorite(songId)

    suspend fun toggleFavorite(song: PlayableSong, isCurrentlyFavorite: Boolean) = withContext(Dispatchers.IO) {
        try {
            val songId = song.id
            if (isCurrentlyFavorite) {
                favoriteDao.removeFavorite(songId)
                if (song is PlayableSong.Local) {
                    song.entity.videoId?.takeIf { it.isNotBlank() && it != songId }?.let { vid ->
                        favoriteDao.removeFavorite(vid)
                    }
                }
            } else {
                val entityToPersist: SongEntity = when (song) {
                    is PlayableSong.Online -> song.toSongEntity()
                    is PlayableSong.Downloaded -> song.toSongEntity()
                    is PlayableSong.Local -> {
                        // Online tracks playing from queue are often wrapped as PlayableSong.Local
                        // without ever being inserted into the Room `songs` table. Ensure the row
                        // exists (OnConflictStrategy.IGNORE preserves existing playCount/metadata)
                        // and never persist expiring HTTP stream URLs as the song path.
                        val e = song.entity
                        val vid = e.videoId?.takeIf { it.isNotBlank() }
                        val safePath = if ((e.path.startsWith("http://") || e.path.startsWith("https://")) && vid != null) {
                            "online://$vid"
                        } else {
                            e.path
                        }
                        e.copy(path = safePath)
                    }
                }
                // Ensure a complete SongEntity row exists in Room so FavoriteDao's join always resolves metadata
                val existing = songDao.getSongById(entityToPersist.id)
                if (existing == null || existing.title.isBlank() || existing.title == "Unknown Title") {
                    songDao.insertSong(
                        entityToPersist.copy(playCount = existing?.playCount ?: entityToPersist.playCount)
                    )
                } else {
                    songDao.insertSongs(listOf(entityToPersist))
                }
                favoriteDao.addFavorite(FavoriteEntity(songId))

                val studio = StudioRuntimeBridge.snapshot
                if (studio.lastfmUseSendLikes) {
                    runCatching { scrobbleManager.get().loveTrack(entityToPersist.title, entityToPersist.artist) }
                }
                if (studio.autoDownloadOnLike) {
                    triggerAutoDownloadOnLike(song, entityToPersist)
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("FavoriteRepository", "Failed to toggle favorite for ${song.id}", e)
        }
    }

    private suspend fun triggerAutoDownloadOnLike(song: PlayableSong, entity: SongEntity) {
        runCatching {
            val videoId = when (song) {
                is PlayableSong.Online -> song.id
                is PlayableSong.Downloaded -> return
                is PlayableSong.Local -> {
                    val e = song.entity
                    e.videoId?.takeIf { it.isNotBlank() }
                        ?: if (e.path.startsWith("online://")) e.path.removePrefix("online://").takeIf { it.isNotBlank() } else null
                        ?: e.id.takeIf { it.matches(YOUTUBE_ID_REGEX) }
                }
            }?.removePrefix("online://")?.trim() ?: return

            if (!videoId.matches(YOUTUBE_ID_REGEX)) return
            val dlRepo = downloadRepository.get()
            if (dlRepo.isDownloaded(videoId) || dlRepo.isDownloading(videoId)) return

            val api = innertubeApi.get()
            val streamUrl = api.getCachedStreamUrl(videoId) ?: api.getStreamUrl(videoId) ?: return
            dlRepo.startDownload(
                OnlineSong(
                    videoId = videoId,
                    title = entity.title,
                    artist = entity.artist,
                    thumbnailUrl = entity.albumArt.orEmpty(),
                    durationMs = entity.duration,
                    streamUrl = streamUrl
                )
            )
        }
    }

    private companion object {
        val YOUTUBE_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")
    }
}
