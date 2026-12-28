package com.myplayer.app.data.lyrics

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * OkHttp + org.json port of the modern Studio Paxsenix lyrics provider.
 * Scrapes Apple Music's web JWT token (cached behind a [Mutex] with 401 refresh),
 * searches Apple Music's catalog API, and fetches lyrics from lyrics.paxsenix.org.
 *
 * Priority: `ttmlContent` (via [EnhancedTTMLParser]) -> `elrcMultiPerson` -> `elrc` -> `plain` -> `content`.
 */
class PaxsenixLyricsProvider(
    okHttpClient: OkHttpClient,
    private val userAgent: String = "MyPlayer/7.5",
) {
    private val client: OkHttpClient = okHttpClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    private val tokenManager = AppleTokenManager(client)

    private data class SearchResult(
        val id: String,
        val trackName: String?,
        val artistName: String?,
        val albumName: String?,
        val durationMs: Long?,
        val artwork: String?,
    ) {
        val displayName: String get() = trackName.orEmpty()
        val displayArtist: String get() = artistName.orEmpty()
    }

    private data class LyricText(
        val text: String,
        val timestamp: Long,
        val endtime: Long,
        val duration: Long,
        val part: Boolean = false,
    )

    private data class LyricsContent(
        val timestamp: Long,
        val endtime: Long,
        val duration: Long,
        val structure: String?,
        val text: List<LyricText>,
        val background: Boolean,
        val backgroundText: List<LyricText>,
        val oppositeTurn: Boolean,
    )

    private data class LyricsResponse(
        val type: String?,
        val content: List<LyricsContent>,
        val elrc: String?,
        val elrcMultiPerson: String?,
        val ttmlContent: String?,
        val plain: String?,
    )

    private class HttpStatusException(val statusCode: Int, message: String) : IOException(message)

    suspend fun getLyrics(
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanedTitle = cleanTitle(title)
            val cleanedArtist = cleanArtist(artist)

            Log.d(TAG, "getLyrics: title='$title', artist='$artist', durationMs=$durationMs, album=$album")

            val searchQueries = buildList {
                add("$cleanedTitle $cleanedArtist".trim())
                add(cleanedTitle)
                if (!album.isNullOrBlank()) {
                    add("$cleanedTitle $cleanedArtist $album".trim())
                }
            }.filter { it.isNotBlank() }.distinct()

            var allResults: List<Pair<SearchResult, Double>> = emptyList()
            for (query in searchQueries) {
                if (allResults.isEmpty()) {
                    Log.d(TAG, "Trying search query: $query")
                    val searchResults = search(query)
                    if (searchResults.isNotEmpty()) {
                        allResults = scoreAndFilterResults(searchResults, title, artist, durationMs)
                    }
                }
            }

            if (allResults.isEmpty()) {
                Log.w(TAG, "No tracks found for any query")
                return@withContext Result.failure(IllegalStateException("No tracks found on Paxsenix"))
            }

            var bestLyrics: String? = null
            var bestQuality = 0

            for ((result, score) in allResults.take(10)) {
                Log.d(TAG, "Trying: ${result.displayName} (ID: ${result.id}, durMs: ${result.durationMs}, score: $score)")
                val lrc = fetchLyricsForTrack(result.id).getOrNull() ?: continue
                if (lrc.isEmpty()) continue

                val quality = getQuality(lrc)
                Log.d(TAG, "Got lyrics, quality=$quality")

                if (quality > bestQuality) {
                    bestQuality = quality
                    bestLyrics = lrc
                }

                if (bestQuality == 3) break
            }

            if (bestLyrics != null) {
                Log.d(TAG, "Using Paxsenix lyrics with quality $bestQuality")
                Result.success(bestLyrics)
            } else {
                Log.w(TAG, "No lyrics content from Paxsenix for matched tracks")
                Result.failure(IllegalStateException("No lyrics available from Paxsenix"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "getLyrics failed", e)
            Result.failure(e)
        }
    }

    suspend fun getAllLyrics(
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
        callback: (String) -> Unit,
    ) = withContext(Dispatchers.IO) {
        try {
            val cleanedTitle = cleanTitle(title)
            val cleanedArtist = cleanArtist(artist)

            val searchQueries = buildList {
                add("$cleanedTitle $cleanedArtist".trim())
                add(cleanedTitle)
                if (!album.isNullOrBlank()) {
                    add("$cleanedTitle $cleanedArtist $album".trim())
                }
            }.filter { it.isNotBlank() }.distinct()

            var scoredResults: List<Pair<SearchResult, Double>> = emptyList()
            for (query in searchQueries) {
                val results = search(query)
                if (results.isEmpty()) continue

                val filtered = scoreAndFilterResults(results, title, artist, durationMs)
                if (filtered.isNotEmpty()) {
                    scoredResults = filtered
                    break
                }
            }

            val collectedLyrics = mutableListOf<Pair<String, Int>>()
            for ((result, _) in scoredResults.take(5)) {
                Log.d(TAG, "Trying lyrics for: ${result.displayName}")
                val lrc = fetchLyricsForTrack(result.id).getOrNull() ?: continue
                if (lrc.isNotEmpty()) {
                    val quality = getQuality(lrc)
                    collectedLyrics.add(lrc to quality)
                    if (quality == 3) break
                }
            }

            collectedLyrics.sortedByDescending { it.second }.forEach { (lrc, _) ->
                callback(lrc)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "getAllLyrics failed", e)
        }
    }

    private suspend fun search(query: String): List<SearchResult> {
        return try {
            Log.d(TAG, "Searching Apple Music for: $query")
            val token = tokenManager.getToken()
            searchWithToken(token, query)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpStatusException) {
            if (e.statusCode == 401) {
                tokenManager.clearToken()
                try {
                    val newToken = tokenManager.getToken()
                    searchWithToken(newToken, query)
                } catch (e2: CancellationException) {
                    throw e2
                } catch (e2: Exception) {
                    Log.e(TAG, "Search retry error: ${e2.message}", e2)
                    emptyList()
                }
            } else {
                Log.e(TAG, "Search HTTP error: ${e.statusCode}", e)
                emptyList()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Search error: ${e.message}", e)
            emptyList()
        }
    }

    private fun searchWithToken(token: String, query: String): List<SearchResult> {
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val url = "$APPLE_MUSIC_API_BASE/search?term=$encodedQuery&types=songs&limit=25&l=en-US&platform=web&format[resources]=map&include[songs]=artists&extend=artistUrl"

        val request = Request.Builder()
            .url(url)
            .get()
            .header("Authorization", "Bearer $token")
            .header("Origin", "https://music.apple.com")
            .header("Referer", "https://music.apple.com/")
            .header("User-Agent", APPLE_WEB_USER_AGENT)
            .header("Accept", "application/json")
            .header("Accept-Language", "en-US,en;q=0.5")
            .header("x-apple-renewal", "true")
            .build()

        val bodyText = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw HttpStatusException(response.code, "Apple Music search HTTP ${response.code}")
            }
            response.body?.string().orEmpty()
        }

        if (bodyText.isBlank()) return emptyList()

        return try {
            val root = JSONObject(bodyText)
            val songsArray = root.optJSONObject("results")
                ?.optJSONObject("songs")
                ?.optJSONArray("data")
                ?: return emptyList()
            val resourceSongs = root.optJSONObject("resources")?.optJSONObject("songs") ?: return emptyList()

            val results = mutableListOf<SearchResult>()
            for (i in 0 until songsArray.length()) {
                val songObj = songsArray.optJSONObject(i) ?: continue
                val id = songObj.optNullableString("id") ?: continue
                val attr = resourceSongs.optJSONObject(id)?.optJSONObject("attributes") ?: continue
                val artworkUrl = attr.optJSONObject("artwork")
                    ?.optNullableString("url")
                    ?.replace("{w}", "100")
                    ?.replace("{h}", "100")
                    ?.replace("{f}", "png")
                val durationMs = if (attr.has("durationInMillis") && !attr.isNull("durationInMillis")) {
                    attr.optLong("durationInMillis", -1L).takeIf { it > 0L }
                } else {
                    null
                }
                results.add(
                    SearchResult(
                        id = id,
                        trackName = attr.optNullableString("name"),
                        artistName = attr.optNullableString("artistName"),
                        albumName = attr.optNullableString("albumName"),
                        durationMs = durationMs,
                        artwork = artworkUrl,
                    ),
                )
            }
            Log.d(TAG, "Apple Music search results count: ${results.size}")
            results
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse Apple Music search response", e)
            emptyList()
        }
    }

    private fun fetchLyricsForTrack(id: String): Result<String> = runCatching {
        Log.d(TAG, "Fetching lyrics for track ID: $id")

        val url = "$PAXSENIX_BASE_URL/apple-music/lyrics".toHttpUrl().newBuilder()
            .addQueryParameter("id", id)
            .build()

        val request = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", userAgent)
            .header("Accept", "application/json")
            .build()

        val bodyText = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw HttpStatusException(response.code, "Paxsenix lyrics HTTP ${response.code}")
            }
            response.body?.string().orEmpty()
        }

        val response = parseLyricsResponse(bodyText)
        Log.d(TAG, "Lyrics response: type=${response.type}")

        // 1. Prioritize ttmlContent using EnhancedTTMLParser
        if (!response.ttmlContent.isNullOrBlank()) {
            val lrc = convertTTMLToAppFormat(response.ttmlContent)
            if (lrc.isNotEmpty()) {
                Log.d(TAG, "Generated LRC from ttmlContent using EnhancedTTMLParser")
                return@runCatching lrc
            }
        }

        // 2. Fallback to elrcMultiPerson
        if (!response.elrcMultiPerson.isNullOrBlank()) {
            Log.d(TAG, "Using elrcMultiPerson as fallback")
            return@runCatching response.elrcMultiPerson
        }

        // 3. Fallback to elrc
        if (!response.elrc.isNullOrBlank()) {
            Log.d(TAG, "Using elrc as fallback")
            return@runCatching response.elrc
        }

        // 4. Fallback to plain lyrics field
        if (!response.plain.isNullOrBlank()) {
            Log.d(TAG, "Using plain lyrics field")
            return@runCatching response.plain
        }

        // 5. Fallback to content array
        if (response.content.isEmpty()) {
            throw IllegalStateException("No lyrics found")
        }

        val hasWordLevel = response.type == "Syllable"
        Log.d(TAG, "Using content array as source, hasWordLevel=$hasWordLevel")

        if (!hasWordLevel) {
            val plain = response.content
                .map { line -> line.text.joinToString(" ") { it.text } }
                .filter { it.isNotBlank() }
                .joinToString("\n")
            Log.d(TAG, "Generated plain (non-synced) lyrics: ${response.content.size} lines")
            return@runCatching plain
        }

        val lrc = buildString {
            response.content.forEach { line ->
                val timeMs = line.timestamp.coerceAtLeast(0L)
                val minutes = timeMs / 1000 / 60
                val seconds = (timeMs / 1000) % 60
                val centiseconds = (timeMs % 1000) / 10

                val agent = when {
                    line.background -> "{bg}"
                    line.oppositeTurn -> "{agent:v2}"
                    else -> "{agent:v1}"
                }

                val lineText = line.text.joinToString(" ") { it.text }
                if (lineText.isNotBlank()) {
                    appendLine(
                        String.format(
                            Locale.US,
                            "[%02d:%02d.%02d]%s%s",
                            minutes,
                            seconds,
                            centiseconds,
                            agent,
                            lineText,
                        ),
                    )
                    if (line.text.isNotEmpty()) {
                        val wordsData = line.text.joinToString("|") { word ->
                            "${word.text}:${word.timestamp.toDouble() / 1000}:${word.endtime.toDouble() / 1000}"
                        }
                        if (wordsData.isNotEmpty()) {
                            appendLine("<$wordsData>")
                        }
                    }
                }
            }
        }

        Log.d(TAG, "Generated ${response.content.size} lines from content array")
        lrc
    }

    private fun parseLyricsResponse(jsonText: String): LyricsResponse {
        val root = JSONObject(jsonText)
        val contentArray = root.optJSONArray("content")
        val contentList = mutableListOf<LyricsContent>()

        if (contentArray != null) {
            for (i in 0 until contentArray.length()) {
                val item = contentArray.optJSONObject(i) ?: continue
                contentList.add(
                    LyricsContent(
                        timestamp = item.optLong("timestamp", 0L),
                        endtime = item.optLong("endtime", 0L),
                        duration = item.optLong("duration", 0L),
                        structure = item.optNullableString("structure"),
                        text = parseLyricTextArray(item.optJSONArray("text")),
                        background = item.optBoolean("background", false),
                        backgroundText = parseLyricTextArray(item.optJSONArray("backgroundText")),
                        oppositeTurn = item.optBoolean("oppositeTurn", false),
                    ),
                )
            }
        }

        return LyricsResponse(
            type = root.optNullableString("type"),
            content = contentList,
            elrc = root.optNullableString("elrc"),
            elrcMultiPerson = root.optNullableString("elrcMultiPerson"),
            ttmlContent = root.optNullableString("ttmlContent"),
            plain = root.optNullableString("plain"),
        )
    }

    private fun parseLyricTextArray(array: org.json.JSONArray?): List<LyricText> {
        if (array == null) return emptyList()
        val list = mutableListOf<LyricText>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            list.add(
                LyricText(
                    text = obj.optString("text", ""),
                    timestamp = obj.optLong("timestamp", 0L),
                    endtime = obj.optLong("endtime", 0L),
                    duration = obj.optLong("duration", 0L),
                    part = obj.optBoolean("part", false),
                ),
            )
        }
        return list
    }

    private fun getQuality(lrc: String): Int {
        if (lrc.isBlank()) return 0
        val hasWordTimings = (lrc.contains('<') && lrc.contains('>') && (lrc.contains('|') || lrc.contains(':'))) ||
            WORD_TIMING_REGEX.containsMatchIn(lrc)
        if (hasWordTimings) return 3

        val hasLineTimings = LINE_TIMING_REGEX.containsMatchIn(lrc) ||
            BG_LINE_REGEX.containsMatchIn(lrc)
        if (hasLineTimings) return 2

        return 1
    }

    private fun scoreAndFilterResults(
        results: List<SearchResult>,
        title: String,
        artist: String,
        durationMs: Long,
    ): List<Pair<SearchResult, Double>> {
        val cleanedTitle = title.replace(BRACKET_CLEANUP_REGEX, "").lowercase(Locale.ROOT).trim()
        val cleanedArtist = cleanArtist(artist).lowercase(Locale.ROOT)

        val targetIsMixed = title.contains("mixed", ignoreCase = true)
        val targetIsRemix = title.contains("remix", ignoreCase = true)

        return results.map { result ->
            var score = 0.0

            val resultTitle = result.displayName
            val resultArtist = result.displayArtist

            if (durationMs > 0L) {
                result.durationMs?.let { d ->
                    val diff = abs(d - durationMs)
                    when {
                        diff <= 2000L -> score += 100
                        diff <= 5000L -> score += 50
                        diff <= 10000L -> score += 10
                        else -> score -= 50
                    }
                }
            }

            val resultTitleCleaned = resultTitle.replace(BRACKET_CLEANUP_REGEX, "").lowercase(Locale.ROOT).trim()
            when {
                resultTitleCleaned == cleanedTitle -> score += 80
                cleanedTitle.isNotEmpty() &&
                    (resultTitleCleaned.contains(cleanedTitle) || cleanedTitle.contains(resultTitleCleaned)) -> score += 40
            }

            val resultIsMixed = resultTitle.contains("mixed", ignoreCase = true)
            val resultIsRemix = resultTitle.contains("remix", ignoreCase = true)
            if (resultIsMixed && !targetIsMixed) score -= 60
            if (resultIsRemix && !targetIsRemix) score -= 40

            val resultArtistLower = resultArtist.lowercase(Locale.ROOT)
            if (cleanedArtist.isNotEmpty()) {
                if (resultArtistLower.contains(cleanedArtist)) {
                    score += 50
                } else {
                    val artistWords = cleanedArtist.split(WHITESPACE_REGEX).filter { it.length > 2 }
                    if (artistWords.any { resultArtistLower.contains(it) }) {
                        score += 25
                    }
                }
            }

            result to score
        }.sortedByDescending { it.second }.filter { it.second > 0 }.take(10)
    }

    private fun cleanTitle(title: String): String {
        var cleaned = title.trim()
        for (pattern in TITLE_CLEANUP_PATTERNS) {
            cleaned = cleaned.replace(pattern, "")
        }
        return cleaned.trim()
    }

    private fun cleanArtist(artist: String): String {
        var cleaned = artist.trim()
        for (separator in ARTIST_SEPARATORS) {
            if (cleaned.contains(separator, ignoreCase = true)) {
                cleaned = cleaned.split(separator, ignoreCase = true, limit = 2)[0]
                break
            }
        }
        return cleaned.trim()
    }

    private fun convertTTMLToAppFormat(ttml: String): String {
        return try {
            val parsedLines = EnhancedTTMLParser.parseTTML(ttml)
            EnhancedTTMLParser.toLRC(parsedLines)
        } catch (e: Exception) {
            Log.e(TAG, "TTML conversion failed: ${e.message}", e)
            ""
        }
    }

    private class AppleTokenManager(private val httpClient: OkHttpClient) {
        @Volatile
        private var cachedToken: String? = null
        private val mutex = Mutex()

        suspend fun getToken(): String = mutex.withLock {
            cachedToken?.let { return it }

            try {
                val mainPageBody = executeGetText("https://beta.music.apple.com")
                val indexJsMatch = INDEX_JS_REGEX.find(mainPageBody)
                    ?: throw IOException("Could not find Apple Music index JS URL")

                val indexJsBody = executeGetText("https://beta.music.apple.com${indexJsMatch.value}")
                val tokenMatch = JWT_TOKEN_REGEX.find(indexJsBody)
                    ?: throw IOException("Could not find Apple Music bearer token")

                val token = tokenMatch.value
                cachedToken = token
                Log.d(TAG, "Fetched new Apple Music token")
                token
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching Apple Music token", e)
                throw IOException("Error fetching Apple Music token: ${e.message}", e)
            }
        }

        fun clearToken() {
            cachedToken = null
            Log.d(TAG, "Cleared cached Apple Music token")
        }

        private fun executeGetText(url: String): String {
            val request = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", APPLE_WEB_USER_AGENT)
                .build()
            return httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw HttpStatusException(response.code, "HTTP ${response.code} for $url")
                }
                response.body?.string().orEmpty()
            }
        }
    }

    companion object {
        private const val TAG = "PaxsenixLyricsProvider"
        private const val PAXSENIX_BASE_URL = "https://lyrics.paxsenix.org"
        private const val APPLE_MUSIC_API_BASE = "https://amp-api.music.apple.com/v1/catalog/us"
        private const val APPLE_WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:95.0) Gecko/20100101 Firefox/95.0"

        private val INDEX_JS_REGEX = Regex("""/assets/index~[^/]+\.js""")
        private val JWT_TOKEN_REGEX = Regex("""eyJ[A-Za-z0-9\-_=]+\.[A-Za-z0-9\-_=]+\.[A-Za-z0-9\-_=]+""")
        private val BRACKET_CLEANUP_REGEX = Regex("""\s*\(.*?\)|\s*\[.*?\]""")
        private val WHITESPACE_REGEX = Regex("""\s+""")
        private val WORD_TIMING_REGEX = Regex("""<\d{1,2}:\d{2}\.\d{2,3}>""")
        private val LINE_TIMING_REGEX = Regex("""\[\d\d:\d\d\.\d{2,3}\]""")
        private val BG_LINE_REGEX = Regex("""^\[bg:.*\]""", RegexOption.MULTILINE)

        private val TITLE_CLEANUP_PATTERNS = listOf(
            Regex("""\s*\(.*?(official|video|audio|lyrics|lyric|visualizer|hd|hq|4k|remaster|remix|live|acoustic|version|edit|extended|radio|clean|explicit).*?\)""", RegexOption.IGNORE_CASE),
            Regex("""\s*\[.*?(official|video|audio|lyrics|lyric|visualizer|hd|hq|4k|remaster|remix|live|acoustic|version|edit|extended|radio|clean|explicit).*?\]""", RegexOption.IGNORE_CASE),
            Regex("""\s*【.*?】"""),
            Regex("""\s*\|.*$"""),
            Regex("""\s*-\s*(official|video|audio|lyrics|lyric|visualizer).*$""", RegexOption.IGNORE_CASE),
            Regex("""\s*\(feat\..*?\)""", RegexOption.IGNORE_CASE),
            Regex("""\s*\(ft\..*?\)""", RegexOption.IGNORE_CASE),
            Regex("""\s*feat\..*$""", RegexOption.IGNORE_CASE),
            Regex("""\s*ft\..*$""", RegexOption.IGNORE_CASE),
            Regex("""\s*\([^)]*\d{4}[^)]*\)""", RegexOption.IGNORE_CASE),
        )

        private val ARTIST_SEPARATORS = listOf(
            " & ", " and ", ", ", " x ", " X ", " feat. ", " feat ", " ft. ", " ft ", " featuring ", " with ",
        )

        private fun JSONObject.optNullableString(key: String): String? {
            if (!has(key) || isNull(key)) return null
            return optString(key).takeIf { it.isNotBlank() }
        }
    }
}
