package com.myplayer.app.data.analytics

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

enum class AnalyticsTimeRange(val label: String, val days: Int?) {
    WEEK("7D", 7),
    MONTH("30D", 30),
    QUARTER("90D", 90),
    YEAR("1Y", 365),
    ALL("All", null)
}

data class ListeningEvent(
    val songId: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val playedAtMs: Long,
    val isOnline: Boolean
)

data class RankedTrackStat(
    val songId: String,
    val title: String,
    val artist: String,
    val playCount: Int,
    val totalMinutes: Int,
    val durationMs: Long,
    val isOnline: Boolean
)

data class RankedArtistStat(
    val artist: String,
    val playCount: Int,
    val totalMinutes: Int
)

data class AnalyticsSnapshot(
    val range: AnalyticsTimeRange,
    val totalPlays: Int = 0,
    val totalMinutes: Int = 0,
    val uniqueTracks: Int = 0,
    val uniqueArtists: Int = 0,
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val hourlyDistribution: List<Int> = List(24) { 0 },
    val peakHour: Int = 0,
    val peakHourLabel: String = "No data yet",
    val biggestDayLabel: String = "—",
    val biggestDayMinutes: Int = 0,
    val topTracks: List<RankedTrackStat> = emptyList(),
    val topArtists: List<RankedArtistStat> = emptyList()
)

@Singleton
class ListeningAnalyticsStore @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val eventsFile: File by lazy { File(context.filesDir, "listening_analytics.jsonl") }

    private val _events = MutableStateFlow<List<ListeningEvent>>(emptyList())
    val events: StateFlow<List<ListeningEvent>> = _events.asStateFlow()

    init {
        scope.launch { loadFromDisk() }
    }

    private fun loadFromDisk() {
        val loaded = synchronized(lock) {
            if (!eventsFile.exists()) return@synchronized emptyList()
            val list = mutableListOf<ListeningEvent>()
            runCatching {
                eventsFile.forEachLine { line ->
                    val trimmed = line.trim()
                    if (trimmed.isNotEmpty()) {
                        runCatching {
                            val obj = JSONObject(trimmed)
                            list.add(
                                ListeningEvent(
                                    songId = obj.optString("id"),
                                    title = obj.optString("title"),
                                    artist = obj.optString("artist"),
                                    durationMs = obj.optLong("dur", 180_000L),
                                    playedAtMs = obj.optLong("ts", 0L),
                                    isOnline = obj.optBoolean("online", true)
                                )
                            )
                        }
                    }
                }
            }.onFailure { Log.w(TAG, "Failed to read analytics file: ${it.message}") }
            if (list.size > MAX_EVENTS) list.takeLast(MAX_EVENTS) else list
        }
        _events.value = loaded
    }

    fun recordPlay(
        songId: String,
        title: String,
        artist: String,
        durationMs: Long,
        isOnline: Boolean,
        playedAtMs: Long = System.currentTimeMillis()
    ) {
        if (songId.isBlank() || title.isBlank()) return
        val normalizedDuration = if (durationMs > 10_000L) durationMs else 180_000L
        val event = ListeningEvent(
            songId = songId,
            title = title.trim(),
            artist = artist.ifBlank { "Unknown Artist" }.trim(),
            durationMs = normalizedDuration,
            playedAtMs = playedAtMs,
            isOnline = isOnline
        )
        scope.launch {
            synchronized(lock) {
                val updated = (_events.value + event).let {
                    if (it.size > MAX_EVENTS) it.takeLast(MAX_EVENTS) else it
                }
                _events.value = updated
                runCatching {
                    val obj = JSONObject().apply {
                        put("id", event.songId)
                        put("title", event.title)
                        put("artist", event.artist)
                        put("dur", event.durationMs)
                        put("ts", event.playedAtMs)
                        put("online", event.isOnline)
                    }
                    eventsFile.appendText(obj.toString() + "\n")
                }.onFailure { Log.w(TAG, "Failed to append analytics event: ${it.message}") }
            }
        }
    }

    fun getTopOnlineSongIds(limit: Int = 25): List<RankedTrackStat> {
        return computeSnapshot(_events.value, AnalyticsTimeRange.QUARTER)
            .topTracks
            .filter { it.isOnline }
            .take(limit)
    }

    fun snapshot(range: AnalyticsTimeRange, nowMs: Long = System.currentTimeMillis()): AnalyticsSnapshot {
        return computeSnapshot(_events.value, range, nowMs)
    }

    companion object {
        private const val TAG = "ListeningAnalytics"
        private const val MAX_EVENTS = 50_000
        private const val DAY_MS = 86_400_000L

        fun computeSnapshot(
            allEvents: List<ListeningEvent>,
            range: AnalyticsTimeRange,
            nowMs: Long = System.currentTimeMillis()
        ): AnalyticsSnapshot {
            val cutoff = range.days?.let { nowMs - it.toLong() * DAY_MS } ?: 0L
            val filtered = allEvents.filter { it.playedAtMs >= cutoff }
            if (filtered.isEmpty()) {
                return AnalyticsSnapshot(range = range)
            }

            val totalPlays = filtered.size
            val totalMinutes = (filtered.sumOf { it.durationMs.coerceAtLeast(30_000L) } / 60_000L).toInt()
            val uniqueTracks = filtered.map { it.songId }.distinct().size
            val uniqueArtists = filtered.map { it.artist.lowercase(Locale.ROOT) }.distinct().size

            val hours = IntArray(24)
            val cal = Calendar.getInstance()
            val dayMinutes = LinkedHashMap<String, Long>()
            val dayEpochs = HashSet<Long>()
            val dayFmt = SimpleDateFormat("MMM d, yyyy", Locale.US)

            for (e in filtered) {
                cal.timeInMillis = e.playedAtMs
                val h = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
                hours[h]++
                val dayKey = dayFmt.format(Date(e.playedAtMs))
                dayMinutes[dayKey] = (dayMinutes[dayKey] ?: 0L) + e.durationMs
                dayEpochs.add(e.playedAtMs / DAY_MS)
            }

            val peakHour = hours.indices.maxByOrNull { hours[it] } ?: 0
            val peakHourLabel = formatPeakHourPersona(peakHour)

            val biggestDayEntry = dayMinutes.maxByOrNull { it.value }
            val biggestDayLabel = biggestDayEntry?.key ?: "—"
            val biggestDayMinutes = ((biggestDayEntry?.value ?: 0L) / 60_000L).toInt()

            val sortedDays = dayEpochs.sorted()
            var longestStreak = 0
            var run = 0
            var prev = Long.MIN_VALUE
            for (d in sortedDays) {
                run = if (d == prev + 1L) run + 1 else 1
                if (run > longestStreak) longestStreak = run
                prev = d
            }
            val todayEpoch = nowMs / DAY_MS
            var currentStreak = 0
            var probe = if (dayEpochs.contains(todayEpoch)) todayEpoch else todayEpoch - 1L
            while (dayEpochs.contains(probe)) {
                currentStreak++
                probe--
            }

            val topTracks = filtered
                .groupBy { it.songId }
                .values
                .map { group ->
                    val first = group.last()
                    RankedTrackStat(
                        songId = first.songId,
                        title = first.title,
                        artist = first.artist,
                        playCount = group.size,
                        totalMinutes = (group.sumOf { it.durationMs } / 60_000L).toInt().coerceAtLeast(1),
                        durationMs = first.durationMs,
                        isOnline = first.isOnline
                    )
                }
                .sortedWith(compareByDescending<RankedTrackStat> { it.playCount }.thenByDescending { it.totalMinutes })
                .take(25)

            val topArtists = filtered
                .groupBy { it.artist.lowercase(Locale.ROOT) }
                .values
                .map { group ->
                    RankedArtistStat(
                        artist = group.last().artist,
                        playCount = group.size,
                        totalMinutes = (group.sumOf { it.durationMs } / 60_000L).toInt().coerceAtLeast(1)
                    )
                }
                .sortedWith(compareByDescending<RankedArtistStat> { it.playCount }.thenByDescending { it.totalMinutes })
                .take(15)

            return AnalyticsSnapshot(
                range = range,
                totalPlays = totalPlays,
                totalMinutes = totalMinutes,
                uniqueTracks = uniqueTracks,
                uniqueArtists = uniqueArtists,
                currentStreakDays = currentStreak,
                longestStreakDays = longestStreak,
                hourlyDistribution = hours.toList(),
                peakHour = peakHour,
                peakHourLabel = peakHourLabel,
                biggestDayLabel = biggestDayLabel,
                biggestDayMinutes = biggestDayMinutes,
                topTracks = topTracks,
                topArtists = topArtists
            )
        }

        private fun formatPeakHourPersona(hour: Int): String {
            val h12 = when {
                hour == 0 -> "12 AM"
                hour < 12 -> "$hour AM"
                hour == 12 -> "12 PM"
                else -> "${hour - 12} PM"
            }
            val persona = when (hour) {
                in 5..11 -> "Morning Listener"
                in 12..16 -> "Afternoon Groover"
                in 17..20 -> "Evening Cruiser"
                else -> "Night Owl"
            }
            return "$persona ($h12)"
        }
    }
}
