package com.myplayer.app.data.repository

import com.myplayer.app.data.local.dao.DownloadedSongDao
import com.myplayer.app.data.local.dao.SongDao
import com.myplayer.app.data.local.entity.DownloadedSongEntity
import com.myplayer.app.data.local.entity.SongEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Represents a song that can be played regardless of source.
 * Kept for backwards-compatibility with existing ViewModels and UI screens.
 */
sealed class PlayableSong {
    abstract val id: String
    abstract val title: String
    abstract val artist: String
    abstract val durationMs: Long
    abstract val thumbnailUrl: String?

    data class Local(val entity: SongEntity) : PlayableSong() {
        override val id = entity.id
        override val title = entity.title
        override val artist = entity.artist
        override val durationMs = entity.duration
        override val thumbnailUrl = entity.albumArt
    }

    data class Downloaded(val entity: DownloadedSongEntity) : PlayableSong() {
        override val id = entity.id
        override val title = entity.title
        override val artist = entity.artist
        override val durationMs = entity.durationMs
        override val thumbnailUrl = entity.thumbnailUrl
    }

    data class Online(
        override val id: String,
        override val title: String,
        override val artist: String,
        override val durationMs: Long,
        override val thumbnailUrl: String?
    ) : PlayableSong()
}

@Singleton
class HybridLibraryRepository @Inject constructor(
    private val downloadedSongDao: DownloadedSongDao,
    private val songDao: SongDao
) {
    /**
     * Returns a flow of both downloaded songs and scanned local device songs,
     * deduplicated so songs present in downloads are not listed twice, sorted by title.
     */
    fun getHybridLibrary(): Flow<List<PlayableSong>> {
        return combine(
            downloadedSongDao.getAllDownloads(),
            songDao.getAllSongs()
        ) { downloadedSongs, allSongs ->
            val downloadedIds = HashSet<String>(downloadedSongs.size * 2)
            val downloadedPaths = HashSet<String>(downloadedSongs.size)
            for (d in downloadedSongs) {
                downloadedIds.add(d.id)
                if (d.localPath.isNotBlank()) {
                    downloadedPaths.add(d.localPath)
                }
            }

            val combined = ArrayList<PlayableSong>(downloadedSongs.size + allSongs.size)
            for (d in downloadedSongs) {
                combined.add(PlayableSong.Downloaded(d))
            }
            for (s in allSongs) {
                val isLocal = !s.path.startsWith("online://") &&
                    !s.path.startsWith("http") &&
                    !s.id.startsWith("spotify:")
                if (!isLocal) continue

                val isDuplicateDownload = s.id in downloadedIds ||
                    (!s.videoId.isNullOrBlank() && s.videoId in downloadedIds) ||
                    (s.path.isNotBlank() && s.path in downloadedPaths)
                if (isDuplicateDownload) continue

                combined.add(PlayableSong.Local(s))
            }
            combined.sortedBy { it.title.lowercase() }
        }
    }
}
