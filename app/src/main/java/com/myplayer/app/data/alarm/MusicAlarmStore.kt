package com.myplayer.app.data.alarm

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Scheduled music alarm configuration.
 *
 * [daysMask] is a 7-bit weekday bitmask where bit `0` = Sunday through bit `6` = Saturday
 * (`0` indicates a one-time alarm, [ALL_DAYS_MASK] indicates every day).
 */
data class MusicAlarmEntry(
    val id: String = UUID.randomUUID().toString(),
    val hour: Int = 7,
    val minute: Int = 0,
    val daysMask: Int = 0,
    val playlistId: String = "",
    val playlistName: String = "",
    val randomSong: Boolean = false,
    val enabled: Boolean = true,
) {
    /**
     * Checks whether this alarm is scheduled for [calendarDayOfWeek]
     * (using `java.util.Calendar.SUNDAY` = 1 .. `Calendar.SATURDAY` = 7).
     * Always returns true for one-time alarms ([daysMask] == 0).
     */
    fun isScheduledForDay(calendarDayOfWeek: Int): Boolean {
        if (daysMask == 0) return true
        val bitIndex = calendarDayOfWeek - 1
        if (bitIndex !in 0..6) return false
        return (daysMask and (1 shl bitIndex)) != 0
    }

    companion object {
        const val ALL_DAYS_MASK = 0b111_1111 // 127
    }
}

/**
 * CRUD persistence store for music alarms using `org.json` inside
 * `SharedPreferences("myplayer_music_alarms")`.
 */
object MusicAlarmStore {
    const val PREFS_NAME = "myplayer_music_alarms"
    private const val KEY_ALARMS = "alarms"

    private val lock = Any()

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Loads all alarms sorted chronologically by `(hour, minute)`. */
    fun loadAll(context: Context): List<MusicAlarmEntry> = synchronized(lock) {
        parse(prefs(context).getString(KEY_ALARMS, null))
            .sortedWith(compareBy<MusicAlarmEntry> { it.hour }.thenBy { it.minute })
    }

    /** Returns the alarm matching [id], or null if not found. */
    fun getById(context: Context, id: String): MusicAlarmEntry? = synchronized(lock) {
        parse(prefs(context).getString(KEY_ALARMS, null)).firstOrNull { it.id == id }
    }

    /** Creates or updates [entry] (matched by [MusicAlarmEntry.id]) and returns the sorted list. */
    fun upsert(context: Context, entry: MusicAlarmEntry): List<MusicAlarmEntry> = synchronized(lock) {
        val sanitized = entry.sanitized()
        val updated = (parse(prefs(context).getString(KEY_ALARMS, null))
            .filterNot { it.id == sanitized.id } + sanitized)
            .sortedWith(compareBy<MusicAlarmEntry> { it.hour }.thenBy { it.minute })
        prefs(context).edit()
            .putString(KEY_ALARMS, serialize(updated))
            .apply()
        updated
    }

    /** Enables or disables the alarm with [id] and returns the updated sorted list. */
    fun setEnabled(context: Context, id: String, enabled: Boolean): List<MusicAlarmEntry> = synchronized(lock) {
        val current = parse(prefs(context).getString(KEY_ALARMS, null))
        val updated = current
            .map { if (it.id == id) it.copy(enabled = enabled) else it }
            .sortedWith(compareBy<MusicAlarmEntry> { it.hour }.thenBy { it.minute })
        prefs(context).edit()
            .putString(KEY_ALARMS, serialize(updated))
            .apply()
        updated
    }

    /** Deletes the alarm matching [id] and returns the remaining sorted list. */
    fun delete(context: Context, id: String): List<MusicAlarmEntry> = synchronized(lock) {
        val updated = parse(prefs(context).getString(KEY_ALARMS, null))
            .filterNot { it.id == id }
            .sortedWith(compareBy<MusicAlarmEntry> { it.hour }.thenBy { it.minute })
        prefs(context).edit()
            .putString(KEY_ALARMS, serialize(updated))
            .apply()
        updated
    }

    /** Replaces all stored alarms atomically. */
    fun saveAll(context: Context, entries: List<MusicAlarmEntry>) = synchronized(lock) {
        val sanitized = entries
            .map { it.sanitized() }
            .sortedWith(compareBy<MusicAlarmEntry> { it.hour }.thenBy { it.minute })
        prefs(context).edit()
            .putString(KEY_ALARMS, serialize(sanitized))
            .apply()
    }

    /** Removes all stored alarms. */
    fun clear(context: Context) = synchronized(lock) {
        prefs(context).edit().remove(KEY_ALARMS).apply()
    }

    /** Returns a new blank alarm entry with a fresh UUID. */
    fun createEmpty(hour: Int = 7, minute: Int = 0): MusicAlarmEntry =
        MusicAlarmEntry(
            id = UUID.randomUUID().toString(),
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            daysMask = 0,
            playlistId = "",
            playlistName = "",
            randomSong = false,
            enabled = true,
        )

    private fun MusicAlarmEntry.sanitized(): MusicAlarmEntry = copy(
        id = id.ifBlank { UUID.randomUUID().toString() },
        hour = hour.coerceIn(0, 23),
        minute = minute.coerceIn(0, 59),
        daysMask = daysMask and MusicAlarmEntry.ALL_DAYS_MASK,
    )

    internal fun serialize(entries: List<MusicAlarmEntry>): String {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("hour", entry.hour)
                    .put("minute", entry.minute)
                    .put("daysMask", entry.daysMask)
                    .put("playlistId", entry.playlistId)
                    .put("playlistName", entry.playlistName)
                    .put("randomSong", entry.randomSong)
                    .put("enabled", entry.enabled)
            )
        }
        return array.toString()
    }

    internal fun parse(raw: String?): List<MusicAlarmEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    add(
                        MusicAlarmEntry(
                            id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                            hour = item.optInt("hour", 7).coerceIn(0, 23),
                            minute = item.optInt("minute", 0).coerceIn(0, 59),
                            daysMask = item.optInt("daysMask", 0) and MusicAlarmEntry.ALL_DAYS_MASK,
                            playlistId = item.optString("playlistId"),
                            playlistName = item.optString("playlistName"),
                            randomSong = item.optBoolean("randomSong", false),
                            enabled = item.optBoolean("enabled", true),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
