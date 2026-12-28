package com.myplayer.app.data.lyrics

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * OkHttp + org.json port of the modern Studio LyricsPlusProvider.
 * Queries Binimum's TTML API first (by ISRC or metadata) and falls back to / races
 * 4 LyricsPlus v2 JSON mirrors while remembering the last working server.
 *
 * Converts both TTML (via [EnhancedTTMLParser]) and LyricsPlus `syllabus` word-sync JSON
 * into extended LRC (`[mm:ss.cc]{agent:v1}...` / `{bg}` / `<word:startSec:endSec|...>`).
 */
class LyricsPlusEnhancedProvider(
    okHttpClient: OkHttpClient,
    private val userAgent: String = "MyPlayer/7.5",
) {
    private val client: OkHttpClient = okHttpClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var lastWorkingServer: String? = null

    private data class LyricWord(
        val time: Long,
        val duration: Long,
        val text: String,
        val isBackground: Boolean,
    )

    private data class LineElement(
        val key: String?,
        val singer: String?,
        val songPartIndex: Int?,
    )

    private data class LyricLine(
        val time: Long,
        val duration: Long,
        val text: String,
        val syllabus: List<LyricWord>?,
        val element: LineElement?,
    )

    private data class LyricsPlusResponse(
        val type: String?,
        val lyrics: List<LyricLine>,
    )

    private data class BinimumLyricsResult(
        val timingType: String?,
        val lyricsUrl: String?,
    )

    private data class BinimumLyricsFetchResult(
        val lrc: String,
        val isWordSync: Boolean,
    )

    private fun getPrioritizedServers(): List<String> {
        val last = lastWorkingServer
        return if (last != null && last in BASE_URLS) {
            listOf(last) + BASE_URLS.filter { it != last }
        } else {
            BASE_URLS
        }
    }

    suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val binimumResult = fetchBinimumLyricsApi(id, title, artist, durationMs, album)
            if (binimumResult?.isWordSync == true) {
                return@withContext Result.success(binimumResult.lrc)
            }

            val response = fetchLyrics(title, artist, durationMs, album)
            val lyricsPlusLrc = convertToLrc(response)
            val resolved = resolveLyricsWithFallback(binimumResult, response, lyricsPlusLrc)
            if (resolved != null) {
                Result.success(resolved)
            } else {
                Result.failure(IllegalStateException("Lyrics unavailable"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "getLyrics failed", e)
            Result.failure(e)
        }
    }

    suspend fun getAllLyrics(
        id: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
        callback: (String) -> Unit,
    ) {
        getLyrics(id, title, artist, durationMs, album).onSuccess { callback(it) }
    }

    private fun resolveLyricsWithFallback(
        binimumResult: BinimumLyricsFetchResult?,
        lyricsPlusResponse: LyricsPlusResponse?,
        lyricsPlusLrc: String?,
    ): String? {
        if (binimumResult?.isWordSync == false) {
            val hasWordSyncFromLyricsPlus = lyricsPlusResponse?.type.equals("Word", ignoreCase = true)
            return if (hasWordSyncFromLyricsPlus && !lyricsPlusLrc.isNullOrBlank()) {
                lyricsPlusLrc
            } else {
                binimumResult.lrc
            }
        }
        return lyricsPlusLrc
    }

    private fun fetchLyrics(
        title: String,
        artist: String,
        durationMs: Long,
        album: String?,
    ): LyricsPlusResponse? {
        if (title.isBlank() || artist.isBlank()) {
            Log.d(TAG, "Skipping fetch: missing title or artist")
            return null
        }

        for (baseUrl in getPrioritizedServers()) {
            try {
                val result = fetchFromUrl(baseUrl, title, artist, durationMs, album)
                if (result != null && result.lyrics.isNotEmpty()) {
                    lastWorkingServer = baseUrl
                    return result
                }
            } catch (e: Exception) {
                Log.d(TAG, "Failed to fetch from $baseUrl", e)
            }
        }
        return null
    }

    private fun fetchFromUrl(
        baseUrl: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String?,
    ): LyricsPlusResponse? {
        val urlBuilder = "$baseUrl/v2/lyrics/get".toHttpUrlOrNull()?.newBuilder() ?: return null
        urlBuilder.addQueryParameter("title", title)
        urlBuilder.addQueryParameter("artist", artist)
        // LyricsPlus expects duration in seconds.
        if (durationMs > 0L) {
            urlBuilder.addQueryParameter("duration", (durationMs / 1000L).toString())
        }
        if (!album.isNullOrBlank()) {
            urlBuilder.addQueryParameter("album", album)
        }

        val request = Request.Builder()
            .url(urlBuilder.build())
            .get()
            .header("User-Agent", userAgent)
            .header("Accept", "application/json")
            .build()

        val bodyText = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.string().orEmpty()
        }
        if (bodyText.isBlank()) return null

        return runCatching { parseLyricsPlusResponse(bodyText) }.getOrNull()
    }

    private fun parseLyricsPlusResponse(jsonText: String): LyricsPlusResponse {
        val root = JSONObject(jsonText)
        val type = root.optNullableString("type")
        val lyricsArray = root.optJSONArray("lyrics")
        val lines = mutableListOf<LyricLine>()

        if (lyricsArray != null) {
            for (i in 0 until lyricsArray.length()) {
                val lineObj = lyricsArray.optJSONObject(i) ?: continue
                val syllabus = parseSyllabus(lineObj.optJSONArray("syllabus"))
                val element = lineObj.optJSONObject("element")?.let { elObj ->
                    LineElement(
                        key = elObj.optNullableString("key"),
                        singer = elObj.optNullableString("singer"),
                        songPartIndex = if (elObj.has("songPartIndex") && !elObj.isNull("songPartIndex")) {
                            elObj.optInt("songPartIndex")
                        } else {
                            null
                        },
                    )
                }
                lines.add(
                    LyricLine(
                        time = lineObj.optLong("time", 0L),
                        duration = lineObj.optLong("duration", 0L),
                        text = lineObj.optString("text", ""),
                        syllabus = syllabus,
                        element = element,
                    ),
                )
            }
        }

        return LyricsPlusResponse(type = type, lyrics = lines)
    }

    private fun parseSyllabus(array: JSONArray?): List<LyricWord>? {
        if (array == null) return null
        val words = mutableListOf<LyricWord>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            words.add(
                LyricWord(
                    time = obj.optLong("time", 0L),
                    duration = obj.optLong("duration", 0L),
                    text = obj.optString("text", ""),
                    isBackground = obj.optBoolean("isBackground", false),
                ),
            )
        }
        return words
    }

    private fun fetchBinimumLyricsApi(
        id: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String?,
    ): BinimumLyricsFetchResult? {
        val normalizedIsrc = id.trim().uppercase()
        val canUseIsrc = ISRC_REGEX.matches(normalizedIsrc)
        val hasMetadata = title.isNotBlank() && artist.isNotBlank()
        if (!canUseIsrc && !hasMetadata) return null

        fun requestByTrackMetadata(): String? {
            val urlBuilder = BINIMUM_API_BASE_URL.toHttpUrlOrNull()?.newBuilder() ?: return null
            urlBuilder.addQueryParameter("track", title)
            urlBuilder.addQueryParameter("artist", artist)
            if (!album.isNullOrBlank()) urlBuilder.addQueryParameter("album", album)
            if (durationMs > 0L) urlBuilder.addQueryParameter("duration", durationMs.toString())
            return executeGetIfSuccessful(urlBuilder.build().toString(), "application/json")
        }

        fun requestByIsrc(): String? {
            val urlBuilder = BINIMUM_API_BASE_URL.toHttpUrlOrNull()?.newBuilder() ?: return null
            urlBuilder.addQueryParameter("isrc", normalizedIsrc)
            return executeGetIfSuccessful(urlBuilder.build().toString(), "application/json")
        }

        val payloadText = if (canUseIsrc) {
            requestByIsrc() ?: if (hasMetadata) requestByTrackMetadata() else null
        } else {
            requestByTrackMetadata()
        } ?: run {
            Log.w(TAG, "Binimum API request failed (canUseIsrc=$canUseIsrc, hasMetadata=$hasMetadata)")
            return null
        }

        val selectedResult = parseBinimumFirstResultWithUrl(payloadText) ?: return null
        val lyricsUrl = selectedResult.lyricsUrl ?: return null

        val ttml = executeGetIfSuccessful(lyricsUrl, "*/*") ?: return null
        val parsedLines = runCatching { EnhancedTTMLParser.parseTTML(ttml) }
            .onFailure { Log.w(TAG, "Failed parsing binimum TTML", it) }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() } ?: return null
        val lrc = runCatching { EnhancedTTMLParser.toLRC(parsedLines).trim() }
            .getOrNull()
            ?.takeIf { it.isNotBlank() } ?: return null

        return BinimumLyricsFetchResult(
            lrc = lrc,
            isWordSync = selectedResult.timingType.equals("word", ignoreCase = true),
        )
    }

    private fun parseBinimumFirstResultWithUrl(jsonText: String): BinimumLyricsResult? {
        return runCatching {
            val root = JSONObject(jsonText)
            val results = root.optJSONArray("results") ?: return@runCatching null
            for (i in 0 until results.length()) {
                val obj = results.optJSONObject(i) ?: continue
                val lyricsUrl = obj.optNullableString("lyricsUrl")
                if (!lyricsUrl.isNullOrBlank()) {
                    return@runCatching BinimumLyricsResult(
                        timingType = obj.optNullableString("timing_type"),
                        lyricsUrl = lyricsUrl,
                    )
                }
            }
            null
        }.getOrNull()
    }

    private fun executeGetIfSuccessful(url: String, accept: String): String? {
        return runCatching {
            val request = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", userAgent)
                .header("Accept", accept)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                response.body?.string()?.takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    /**
     * Converts a LyricsPlus JSON response to extended LRC:
     *   [mm:ss.cc]{agent:v1}line text
     *   <word:startSec:endSec|word:...>
     *   [mm:ss.cc]{bg}bg vocal text
     *   <word:startSec:endSec|...>
     */
    private fun convertToLrc(response: LyricsPlusResponse?): String? {
        val lyrics = response?.lyrics?.takeIf { it.isNotEmpty() } ?: return null
        val isWordSync = response.type.equals("Word", ignoreCase = true)

        val agentMap = linkedMapOf<String, String>()
        lyrics.forEach { line ->
            val raw = line.element?.singer?.lowercase() ?: return@forEach
            if (raw !in agentMap) {
                agentMap[raw] = when {
                    raw == "v1" || raw == "v2" || raw == "v1000" -> raw
                    else -> {
                        val taken = agentMap.values.toSet()
                        listOf("v1", "v2").firstOrNull { it !in taken } ?: "v1"
                    }
                }
            }
        }
        val isMultiAgent = agentMap.size > 1 ||
            (agentMap.size == 1 && !agentMap.containsKey("v1"))

        val sb = StringBuilder(lyrics.size * 128)
        var lastWasBg = false

        for (line in lyrics) {
            val mainWords = line.syllabus?.filter { !it.isBackground } ?: emptyList()
            val bgWords = line.syllabus?.filter { it.isBackground } ?: emptyList()

            val isFullBgLine = line.syllabus != null && mainWords.isEmpty() && bgWords.isNotEmpty()

            val mainText = when {
                isWordSync && mainWords.isNotEmpty() -> buildText(mainWords)
                isFullBgLine -> ""
                else -> line.text.trim()
            }

            if (mainText.isNotBlank()) {
                lastWasBg = false
                val agentId = agentMap[line.element?.singer?.lowercase()]
                val agentTag = if (isMultiAgent && agentId != null) "{agent:$agentId}" else ""
                sb.appendLrcLine(line.time, agentTag, mainText)
                if (isWordSync && mainWords.isNotEmpty()) sb.appendWordBlock(mainWords)
            }

            if (bgWords.isNotEmpty()) {
                val bgText = if (isWordSync) buildText(bgWords) else line.text.trim()
                if (bgText.isNotBlank()) {
                    val bgTime = bgWords.minOf { it.time }
                    val bgTag = if (lastWasBg) "" else "{bg}"
                    sb.appendLrcLine(bgTime, bgTag, bgText)
                    lastWasBg = true
                    if (isWordSync) sb.appendWordBlock(bgWords)
                }
            }
        }

        return sb.toString().trimEnd().ifBlank { null }
    }

    private fun buildText(words: List<LyricWord>): String =
        words.joinToString("") { it.text }.trim()

    private fun StringBuilder.appendLrcLine(timeMs: Long, tag: String, text: String) {
        append(formatLrcTime(timeMs))
        append(tag)
        append(text)
        append('\n')
    }

    private fun StringBuilder.appendWordBlock(words: List<LyricWord>) {
        val valid = words.filter { it.text.isNotBlank() }
        if (valid.isEmpty()) return
        append('<')
        valid.forEachIndexed { i, w ->
            val startSec = w.time / 1000.0
            val endSec = (w.time + w.duration) / 1000.0
            append(w.text.trim())
            append(':').append(startSec)
            append(':').append(endSec)
            if (i < valid.lastIndex) append('|')
        }
        append(">\n")
    }

    private fun formatLrcTime(timeMs: Long): String {
        val clamped = timeMs.coerceAtLeast(0L)
        val m = clamped / 60000
        val s = (clamped % 60000) / 1000
        val c = (clamped % 1000) / 10
        return buildString(10) {
            append('[')
            if (m < 10) append('0')
            append(m).append(':')
            if (s < 10) append('0')
            append(s).append('.')
            if (c < 10) append('0')
            append(c).append(']')
        }
    }

    companion object {
        private const val TAG = "LyricsPlusEnhanced"
        private const val BINIMUM_API_BASE_URL = "https://lyrics-api.binimum.org/"
        private val ISRC_REGEX = Regex("^[A-Z]{2}[A-Z0-9]{3}\\d{2}\\d{5}$")

        private val BASE_URLS = listOf(
            "https://lyricsplus.binimum.org",
            "https://lyricsplus.atomix.one",
            "https://lyricsplus.prjktla.my.id",
            "https://lyricsplus-seven.vercel.app",
        )

        private fun JSONObject.optNullableString(key: String): String? {
            if (!has(key) || isNull(key)) return null
            return optString(key).takeIf { it.isNotBlank() }
        }
    }
}
