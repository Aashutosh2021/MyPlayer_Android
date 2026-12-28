package com.myplayer.app.data.recommendation.queue

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

enum class RecommendationHistoryState {
    RECOMMENDED,
    PLAYED,
    ACCEPTED,
    SKIPPED,
    REJECTED,
    TIMED_OUT
}

private data class PersistedHistoryEntry(
    val state: RecommendationHistoryState,
    val timestampMs: Long
)

@Singleton
class RecommendationHistory internal constructor(
    private val storageFile: File?,
    private val clock: () -> Long
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        storageFile = File(context.filesDir, FILE_NAME),
        clock = { System.currentTimeMillis() }
    )

    /** No-arg constructor for unit tests (in-memory only). */
    constructor() : this(storageFile = null, clock = { System.currentTimeMillis() })

    companion object {
        private const val FILE_NAME = "reco_history_v2.json"
        private const val MAX_ENTRIES = 2000
        internal const val SERVED_COOLDOWN_MS = 7L * 24L * 60L * 60L * 1000L
        internal const val REJECTED_COOLDOWN_MS = 14L * 24L * 60L * 60L * 1000L
    }

    private val historyMap = LinkedHashMap<String, PersistedHistoryEntry>()
    private val blacklistedTrackIds = LinkedHashSet<String>()
    private val blacklistedArtists = LinkedHashSet<String>()

    init {
        loadFromDisk()
    }

    @Synchronized
    fun recordState(videoId: String, state: RecommendationHistoryState) {
        val cleanId = videoId.removePrefix("online://").trim()
        if (cleanId.isBlank()) return
        val now = clock()
        historyMap[cleanId] = PersistedHistoryEntry(state = state, timestampMs = now)
        pruneExpiredLocked(now)
        saveToDiskLocked()
    }

    @Synchronized
    fun getState(videoId: String): RecommendationHistoryState? {
        val cleanId = videoId.removePrefix("online://").trim()
        val entry = historyMap[cleanId] ?: return null
        if (isExpired(entry, clock())) {
            historyMap.remove(cleanId)
            return null
        }
        return entry.state
    }

    @Synchronized
    fun hasBeenServed(videoId: String): Boolean {
        val state = getState(videoId) ?: return false
        return state == RecommendationHistoryState.RECOMMENDED ||
            state == RecommendationHistoryState.PLAYED ||
            state == RecommendationHistoryState.ACCEPTED
    }

    @Synchronized
    fun hasBeenRejected(videoId: String): Boolean {
        val state = getState(videoId) ?: return false
        return state == RecommendationHistoryState.REJECTED ||
            state == RecommendationHistoryState.SKIPPED
    }

    @Synchronized
    fun blacklistTrack(videoId: String) {
        val cleanId = videoId.removePrefix("online://").trim()
        if (cleanId.isBlank()) return
        blacklistedTrackIds.add(cleanId)
        historyMap[cleanId] = PersistedHistoryEntry(RecommendationHistoryState.REJECTED, clock())
        saveToDiskLocked()
    }

    @Synchronized
    fun unblacklistTrack(videoId: String) {
        val cleanId = videoId.removePrefix("online://").trim()
        if (blacklistedTrackIds.remove(cleanId)) {
            saveToDiskLocked()
        }
    }

    @Synchronized
    fun blacklistArtist(artist: String) {
        val norm = normalizeArtist(artist)
        if (norm.isBlank()) return
        blacklistedArtists.add(norm)
        saveToDiskLocked()
    }

    @Synchronized
    fun unblacklistArtist(artist: String) {
        val norm = normalizeArtist(artist)
        if (blacklistedArtists.remove(norm)) {
            saveToDiskLocked()
        }
    }

    @Synchronized
    fun isBlacklisted(videoId: String, artist: String = ""): Boolean {
        val cleanId = videoId.removePrefix("online://").trim()
        if (cleanId.isNotEmpty() && blacklistedTrackIds.contains(cleanId)) return true
        val normArtist = normalizeArtist(artist)
        if (normArtist.isNotEmpty() && blacklistedArtists.any { normArtist == it || normArtist.contains(it) }) {
            return true
        }
        return false
    }

    @Synchronized
    fun getBlacklistedArtists(): Set<String> = blacklistedArtists.toSet()

    @Synchronized
    fun getBlacklistedTrackIds(): Set<String> = blacklistedTrackIds.toSet()

    @Synchronized
    fun hasAnyHistory(): Boolean {
        pruneExpiredLocked(clock())
        return historyMap.isNotEmpty()
    }

    @Synchronized
    fun clear() {
        historyMap.clear()
        saveToDiskLocked()
    }

    @Synchronized
    fun clearAllIncludingBlacklist() {
        historyMap.clear()
        blacklistedTrackIds.clear()
        blacklistedArtists.clear()
        saveToDiskLocked()
    }

    private fun normalizeArtist(artist: String): String =
        artist.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun isExpired(entry: PersistedHistoryEntry, nowMs: Long): Boolean {
        val ttl = when (entry.state) {
            RecommendationHistoryState.REJECTED,
            RecommendationHistoryState.SKIPPED -> REJECTED_COOLDOWN_MS
            else -> SERVED_COOLDOWN_MS
        }
        return (nowMs - entry.timestampMs) > ttl
    }

    private fun pruneExpiredLocked(nowMs: Long) {
        val it = historyMap.entries.iterator()
        while (it.hasNext()) {
            if (isExpired(it.next().value, nowMs)) {
                it.remove()
            }
        }
        while (historyMap.size > MAX_ENTRIES) {
            val oldestKey = historyMap.entries.minByOrNull { it.value.timestampMs }?.key ?: break
            historyMap.remove(oldestKey)
        }
    }

    private fun loadFromDisk() {
        val file = storageFile ?: return
        if (!file.exists()) return
        runCatching {
            val root = JSONObject(file.readText())
            val now = clock()
            val entriesObj = root.optJSONObject("entries")
            if (entriesObj != null) {
                val keys = entriesObj.keys()
                while (keys.hasNext()) {
                    val id = keys.next()
                    val item = entriesObj.optJSONObject(id) ?: continue
                    val stateName = item.optString("s")
                    val ts = item.optLong("t", 0L)
                    val state = runCatching { RecommendationHistoryState.valueOf(stateName) }.getOrNull() ?: continue
                    val entry = PersistedHistoryEntry(state = state, timestampMs = ts)
                    if (!isExpired(entry, now)) {
                        historyMap[id] = entry
                    }
                }
            }
            val blTracks = root.optJSONArray("blacklisted_tracks")
            if (blTracks != null) {
                for (i in 0 until blTracks.length()) {
                    blTracks.optString(i).takeIf { it.isNotBlank() }?.let { blacklistedTrackIds.add(it) }
                }
            }
            val blArtists = root.optJSONArray("blacklisted_artists")
            if (blArtists != null) {
                for (i in 0 until blArtists.length()) {
                    blArtists.optString(i).takeIf { it.isNotBlank() }?.let { blacklistedArtists.add(it) }
                }
            }
        }
    }

    private fun saveToDiskLocked() {
        val file = storageFile ?: return
        runCatching {
            val root = JSONObject()
            val entriesObj = JSONObject()
            for ((id, entry) in historyMap) {
                entriesObj.put(id, JSONObject().apply {
                    put("s", entry.state.name)
                    put("t", entry.timestampMs)
                })
            }
            root.put("entries", entriesObj)
            root.put("blacklisted_tracks", JSONArray(blacklistedTrackIds.toList()))
            root.put("blacklisted_artists", JSONArray(blacklistedArtists.toList()))
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(root.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(root.toString())
                tmp.delete()
            }
        }
    }
}
