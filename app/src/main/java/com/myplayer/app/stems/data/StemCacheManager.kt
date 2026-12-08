package com.myplayer.app.stems.data

import android.content.Context
import com.myplayer.app.stems.model.SeparatedStemTrack
import com.myplayer.app.stems.model.StemType
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persistent disk storage for separated 4-stem tracks under `filesDir/stems/<hash>/`
 * (never auto-cleared by Android's cache cleaner when the app runs in background).
 *
 * Also checks legacy `cacheDir/stems/` on read so previously separated tracks keep working,
 * and supports matching by `trackId` OR normalized `(title, artist)` so re-selecting a song
 * from Now Playing, Library, or File Picker loads all 4 stems instantly without re-separating.
 */
@Singleton
class StemCacheManager @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    companion object {
        private const val STEMS_DIR = "stems"
        private const val META_FILE = "meta.json"
        private const val PREFS_NAME = "myplayer_stems_prefs"
        private const val KEY_LAST_TRACK_ID = "last_completed_track_id"
        private const val PIPELINE_VERSION = 2
        private const val MAX_STORAGE_BYTES = 2048L * 1024L * 1024L // 2 GB persistent cap
    }

    /** Primary persistent directory (survives backgrounding, process death, and OS cache sweeps). */
    private val rootDir: File
        get() = File(context.filesDir, STEMS_DIR).apply { mkdirs() }

    /** Legacy cache directory checked only on read/clear for backward compatibility. */
    private val legacyCacheDir: File
        get() = File(context.cacheDir, STEMS_DIR)

    private val prefs
        get() = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun trackDir(trackId: String): File {
        val hash = md5Hex(trackId).take(20)
        return File(rootDir, hash).apply { mkdirs() }
    }

    fun getLastCompletedTrackId(): String? =
        prefs.getString(KEY_LAST_TRACK_ID, null)?.takeIf { it.isNotBlank() }

    fun setLastCompletedTrackId(trackId: String?) {
        prefs.edit().apply {
            if (trackId.isNullOrBlank()) remove(KEY_LAST_TRACK_ID) else putString(KEY_LAST_TRACK_ID, trackId)
        }.apply()
    }

    fun getCachedTrack(trackId: String): SeparatedStemTrack? {
        if (trackId.isBlank()) return null
        val hash = md5Hex(trackId).take(20)
        readTrackFromDir(File(rootDir, hash), trackId)?.let { return it }
        // Backward compatibility: check legacy cacheDir if present
        if (legacyCacheDir.exists()) {
            readTrackFromDir(File(legacyCacheDir, hash), trackId)?.let { return it }
        }
        return null
    }

    /**
     * Finds a previously separated track by exact [trackId] first, then falls back to
     * matching normalized [title] (and [artist] when non-generic) across all permanently saved stems.
     */
    fun findCachedTrack(
        trackId: String,
        title: String = "",
        artist: String = ""
    ): SeparatedStemTrack? {
        getCachedTrack(trackId)?.let { return it }
        val normTitle = normalizeKey(title)
        if (normTitle.isBlank() || normTitle == "no song selected" || normTitle == "track") return null
        val normArtist = normalizeKey(artist)
        val genericArtists = setOf("", "local artist", "device audio", "unknown", "unknown artist")

        val allSaved = getAllSavedTracks()
        // 1. Prefer exact title + artist match
        if (normArtist !in genericArtists) {
            allSaved.firstOrNull {
                normalizeKey(it.title) == normTitle && normalizeKey(it.artist) == normArtist
            }?.let { return it }
        }
        // 2. Fallback to exact normalized title match (handles Pick Song File vs Now Playing ID differences)
        return allSaved.firstOrNull { normalizeKey(it.title) == normTitle }
    }

    /** Returns all permanently saved separated 4-stem tracks sorted newest-first. */
    fun getAllSavedTracks(): List<SeparatedStemTrack> {
        val seenIds = HashSet<String>()
        val results = mutableListOf<Pair<Long, SeparatedStemTrack>>()
        val roots = listOfNotNull(rootDir, legacyCacheDir.takeIf { it.exists() })
        for (base in roots) {
            val dirs = base.listFiles()?.filter { it.isDirectory } ?: continue
            for (dir in dirs) {
                val track = readTrackFromDir(dir, fallbackTrackId = dir.name) ?: continue
                if (seenIds.add(track.trackId)) {
                    val ts = File(dir, META_FILE).lastModified().takeIf { it > 0L } ?: dir.lastModified()
                    results.add(ts to track)
                }
            }
        }
        return results.sortedByDescending { it.first }.map { it.second }
    }

    private fun readTrackFromDir(dir: File, fallbackTrackId: String): SeparatedStemTrack? {
        val metaFile = File(dir, META_FILE)
        if (!dir.exists() || !metaFile.exists()) return null

        return runCatching {
            val json = JSONObject(metaFile.readText())
            if (json.optInt("pipelineVersion", 1) < PIPELINE_VERSION) {
                dir.deleteRecursively()
                return null
            }
            val files = StemType.ORDERED.associateWith { File(dir, it.fileName) }
            val track = SeparatedStemTrack(
                trackId = json.optString("trackId", fallbackTrackId),
                title = json.optString("title", "Track"),
                artist = json.optString("artist", ""),
                durationMs = json.optLong("durationMs", 0L),
                sampleRateHz = json.optInt("sampleRateHz", 44100),
                stemFiles = files
            )
            if (track.allFilesExist()) {
                metaFile.setLastModified(System.currentTimeMillis())
                track
            } else {
                null
            }
        }.getOrNull()
    }

    fun saveMetadata(track: SeparatedStemTrack) {
        val dir = trackDir(track.trackId)
        val meta = JSONObject().apply {
            put("pipelineVersion", PIPELINE_VERSION)
            put("trackId", track.trackId)
            put("title", track.title)
            put("artist", track.artist)
            put("durationMs", track.durationMs)
            put("sampleRateHz", track.sampleRateHz)
            put("updatedAt", System.currentTimeMillis())
        }
        File(dir, META_FILE).writeText(meta.toString())
        setLastCompletedTrackId(track.trackId)
        enforceLruLimit(preserveTrackId = track.trackId)
    }

    fun deleteTrackCache(trackId: String) {
        val hash = md5Hex(trackId).take(20)
        File(rootDir, hash).takeIf { it.exists() }?.deleteRecursively()
        File(legacyCacheDir, hash).takeIf { it.exists() }?.deleteRecursively()
        if (getLastCompletedTrackId() == trackId) {
            setLastCompletedTrackId(null)
        }
    }

    fun clearAll() {
        rootDir.listFiles()?.forEach { it.deleteRecursively() }
        if (legacyCacheDir.exists()) {
            legacyCacheDir.listFiles()?.forEach { it.deleteRecursively() }
        }
        setLastCompletedTrackId(null)
    }

    fun totalCacheBytes(): Long {
        val primary = rootDir.listFiles()?.sumOf { dirSize(it) } ?: 0L
        val legacy = if (legacyCacheDir.exists()) legacyCacheDir.listFiles()?.sumOf { dirSize(it) } ?: 0L else 0L
        return primary + legacy
    }

    private fun enforceLruLimit(preserveTrackId: String? = null) {
        val preserveHash = preserveTrackId?.let { md5Hex(it).take(20) }
        val dirs = rootDir.listFiles()?.filter { it.isDirectory } ?: return
        var total = dirs.sumOf { dirSize(it) }
        if (total <= MAX_STORAGE_BYTES) return

        val sortedOldestFirst = dirs.sortedBy { d ->
            val meta = File(d, META_FILE)
            if (meta.exists()) meta.lastModified() else d.lastModified()
        }
        for (dir in sortedOldestFirst) {
            if (total <= MAX_STORAGE_BYTES) break
            if (dir.name == preserveHash) continue
            val size = dirSize(dir)
            if (dir.deleteRecursively()) {
                total -= size
            }
        }
    }

    private fun dirSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }

    private fun normalizeKey(raw: String): String =
        raw.lowercase().replace(Regex("[^a-z0-9\\u0900-\\u097F]+"), " ").trim()

    private fun md5Hex(input: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
