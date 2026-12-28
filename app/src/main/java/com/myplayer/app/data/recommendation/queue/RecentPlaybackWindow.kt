package com.myplayer.app.data.recommendation.queue

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RecentPlaybackWindow internal constructor(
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
        private const val FILE_NAME = "recent_playback_window_v2.json"
        private const val MAX_SIZE = 60
        internal const val WINDOW_TTL_MS = 7L * 24L * 60L * 60L * 1000L
    }

    private val recentVideoMap = LinkedHashMap<String, Long>()

    init {
        loadFromDisk()
    }

    @Synchronized
    fun add(videoId: String) {
        val cleanId = videoId.removePrefix("online://").trim()
        if (cleanId.isBlank()) return
        val now = clock()
        recentVideoMap.remove(cleanId)
        recentVideoMap[cleanId] = now
        pruneLocked(now)
        saveToDiskLocked()
    }

    @Synchronized
    fun contains(videoId: String): Boolean {
        val cleanId = videoId.removePrefix("online://").trim()
        val ts = recentVideoMap[cleanId] ?: return false
        if ((clock() - ts) > WINDOW_TTL_MS) {
            recentVideoMap.remove(cleanId)
            return false
        }
        return true
    }

    @Synchronized
    fun recentIds(): List<String> {
        pruneLocked(clock())
        return recentVideoMap.keys.toList()
    }

    @Synchronized
    fun clear() {
        recentVideoMap.clear()
        saveToDiskLocked()
    }

    private fun pruneLocked(nowMs: Long) {
        val it = recentVideoMap.entries.iterator()
        while (it.hasNext()) {
            if ((nowMs - it.next().value) > WINDOW_TTL_MS) {
                it.remove()
            }
        }
        while (recentVideoMap.size > MAX_SIZE) {
            val firstKey = recentVideoMap.keys.firstOrNull() ?: break
            recentVideoMap.remove(firstKey)
        }
    }

    private fun loadFromDisk() {
        val file = storageFile ?: return
        if (!file.exists()) return
        runCatching {
            val arr = JSONArray(file.readText())
            val now = clock()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val ts = obj.optLong("t", 0L)
                if (id.isNotBlank() && (now - ts) <= WINDOW_TTL_MS) {
                    recentVideoMap[id] = ts
                }
            }
            pruneLocked(now)
        }
    }

    private fun saveToDiskLocked() {
        val file = storageFile ?: return
        runCatching {
            val arr = JSONArray()
            for ((id, ts) in recentVideoMap) {
                arr.put(JSONObject().apply {
                    put("id", id)
                    put("t", ts)
                })
            }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(arr.toString())
                tmp.delete()
            }
        }
    }
}
