package com.myplayer.app.data.`import`

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

enum class PlaylistSourceType(val label: String) {
    SPOTIFY("Spotify"),
    APPLE_MUSIC("Apple Music"),
    JIOSAAVN("JioSaavn"),
    DEEZER("Deezer"),
    GAANA("Gaana"),
    M3U("M3U"),
    CSV("CSV"),
}

data class ImportedSourceTrack(
    val title: String,
    val artist: String,
    val durationSec: Int? = null,
    val thumbnailUrl: String? = null,
)

data class ImportedPlaylistResult(
    val source: PlaylistSourceType,
    val name: String,
    val tracks: List<ImportedSourceTrack>,
    val truncated: Boolean = false,
)

/**
 * Anonymous playlist/album importers ported from Studio using OkHttp + org.json only.
 * Reads public share pages or open APIs without API keys or user login.
 */
object MultiSourcePlaylistImporter {

    private const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
    private const val SPOTIFY_PAGE_LIMIT = 100
    private const val APPLE_PAGE_LIMIT = 100
    private const val SAAVN_MAX_PAGES = 20
    private const val DEEZER_MAX_PAGES = 100

    private val SPOTIFY_LINK =
        Regex("""(?:open\.spotify\.com/(?:intl-[a-z-]+/)?|spotify:)(playlist|album)[:/]([A-Za-z0-9]+)""")
    private val SPOTIFY_SHORT =
        Regex("""https?://(spotify\.link|spoti\.fi)/\S+""")
    private val APPLE_LINK =
        Regex("""music\.apple\.com/([a-z]{2})/(playlist|album)/[^/?#]+/((?:pl\.)?[A-Za-z0-9.\-]+)""")
    private val SAAVN_LINK =
        Regex("""jiosaavn\.com/(featured|s/playlist|album)/[^?#]*?/([A-Za-z0-9_,\-]+)(?:[/?#]|$)""")
    private val DEEZER_LINK =
        Regex("""deezer\.com/(?:[a-z]{2}/)?(playlist|album)/(\d+)""")
    private val DEEZER_SHORT =
        Regex("""https?://(link\.deezer\.com|deezer\.page\.link|dzr\.page\.link)/\S+""")
    private val GAANA_LINK =
        Regex("""gaana\.com/(playlist|album)/([A-Za-z0-9_\-]+)""")

    private val NEXT_DATA_REGEX =
        Regex("""<script id="__NEXT_DATA__" type="application/json"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
    private val APPLE_SERVER_DATA_REGEX =
        Regex("""id="serialized-server-data"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
    private val APPLE_TITLE_REGEX =
        Regex(""""@type"\s*:\s*"Music(?:Playlist|Album)"\s*,\s*"name"\s*:\s*"((?:[^"\\]|\\.)*)"""")
    private val LD_JSON_REGEX =
        Regex("""<script[^>]*application/ld\+json[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
    private val ISO_DURATION_REGEX =
        Regex("""PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?""")

    /** Detects which supported service owns [url], or null if unrecognized. */
    fun detectSource(url: String): PlaylistSourceType? {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return null
        return PlaylistSourceType.entries.firstOrNull { parse(it, trimmed) != null }
    }

    /** Extracts `(kind, idOrUrl)` for [source], or null if [url] does not belong to it. */
    fun parse(source: PlaylistSourceType, url: String): Pair<String, String>? {
        val trimmed = url.trim()
        return when (source) {
            PlaylistSourceType.SPOTIFY ->
                SPOTIFY_LINK.find(trimmed)?.let { it.groupValues[1] to it.groupValues[2] }
                    ?: SPOTIFY_SHORT.find(trimmed)?.let { "short" to it.value }

            PlaylistSourceType.APPLE_MUSIC ->
                APPLE_LINK.find(trimmed)?.let { it.groupValues[2] to it.value }

            PlaylistSourceType.JIOSAAVN ->
                SAAVN_LINK.find(trimmed)?.let {
                    val kind = if (it.groupValues[1] == "album") "album" else "playlist"
                    kind to it.groupValues[2]
                }

            PlaylistSourceType.DEEZER ->
                DEEZER_LINK.find(trimmed)?.let { it.groupValues[1] to it.groupValues[2] }
                    ?: DEEZER_SHORT.find(trimmed)?.let { "short" to it.value }

            PlaylistSourceType.GAANA ->
                GAANA_LINK.find(trimmed)?.let { it.groupValues[1] to it.groupValues[2] }

            PlaylistSourceType.M3U,
            PlaylistSourceType.CSV -> null
        }
    }

    /** Reads a public playlist or album from [source] using [client]. */
    suspend fun read(
        source: PlaylistSourceType,
        url: String,
        client: OkHttpClient,
    ): Result<ImportedPlaylistResult> = withContext(Dispatchers.IO) {
        try {
            if (source == PlaylistSourceType.M3U || source == PlaylistSourceType.CSV) {
                throw IllegalArgumentException("Use parseM3u() or parseCsv() for ${source.label} file content")
            }
            val trimmed = url.trim()
            val (kind, id) = parse(source, trimmed)
                ?: throw IllegalArgumentException("Not a valid ${source.label} playlist or album link")

            val result = when (source) {
                PlaylistSourceType.SPOTIFY -> readSpotify(kind, id, client)
                PlaylistSourceType.APPLE_MUSIC -> readAppleMusic(id, client)
                PlaylistSourceType.JIOSAAVN -> readJioSaavn(kind, id, client)
                PlaylistSourceType.DEEZER -> readDeezer(kind, id, client)
                PlaylistSourceType.GAANA -> readGaana(kind, id, client)
                PlaylistSourceType.M3U,
                PlaylistSourceType.CSV -> error("Handled above")
            }
            if (result.tracks.isEmpty()) {
                throw IllegalStateException("No songs found in the ${source.label} list")
            }
            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    /**
     * Parses an M3U / M3U8 playlist text into [ImportedPlaylistResult].
     * Supports `#EXTM3U`, `#PLAYLIST:`, and `#EXTINF:<sec>,Artist - Title`.
     * Skips comments and blank lines, falling back to the filename stem when no `#EXTINF` precedes a path.
     */
    fun parseM3u(text: String, fallbackName: String = "Imported M3U"): ImportedPlaylistResult {
        val cleaned = text.removePrefix("\uFEFF")
        var playlistName = fallbackName.trim().ifBlank { "Imported M3U" }
        val tracks = mutableListOf<ImportedSourceTrack>()

        var pendingTitle: String? = null
        var pendingArtist = ""
        var pendingDurationSec: Int? = null

        for (rawLine in cleaned.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            when {
                line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                    val parsedName = line.substringAfter(':', "").trim()
                    if (parsedName.isNotEmpty()) playlistName = parsedName
                }

                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val body = line.substringAfter(':', "")
                    val durationPart = body.substringBefore(',').trim().substringBefore(' ')
                    pendingDurationSec = durationPart.toIntOrNull()?.takeIf { it > 0 }
                    val display = if (',' in body) body.substringAfter(',').trim() else ""
                    if (display.isNotEmpty()) {
                        val (artist, title) = splitArtistAndTitle(display)
                        pendingArtist = artist
                        pendingTitle = title
                    } else {
                        pendingArtist = ""
                        pendingTitle = null
                    }
                }

                line.startsWith("#") -> continue

                else -> {
                    val title = pendingTitle
                    if (!title.isNullOrBlank()) {
                        tracks.add(
                            ImportedSourceTrack(
                                title = title,
                                artist = pendingArtist,
                                durationSec = pendingDurationSec,
                            )
                        )
                    } else {
                        val stem = extractFilenameStem(line)
                        if (stem.isNotEmpty()) {
                            val (artist, fallbackTitle) = splitArtistAndTitle(stem)
                            tracks.add(
                                ImportedSourceTrack(
                                    title = fallbackTitle,
                                    artist = artist,
                                    durationSec = pendingDurationSec,
                                )
                            )
                        }
                    }
                    pendingTitle = null
                    pendingArtist = ""
                    pendingDurationSec = null
                }
            }
        }

        return ImportedPlaylistResult(
            source = PlaylistSourceType.M3U,
            name = playlistName,
            tracks = tracks,
        )
    }

    /**
     * Parses RFC-4180 CSV playlist text into [ImportedPlaylistResult].
     * Auto-detects common headers such as `Track Name` / `Title` / `Song` and
     * `Artist Name(s)` / `Artist` / `Artists` when [titleCol] or [artistCol] is negative.
     */
    fun parseCsv(
        text: String,
        fallbackName: String = "Imported CSV",
        titleCol: Int = -1,
        artistCol: Int = -1,
    ): ImportedPlaylistResult {
        val safeName = fallbackName.trim().ifBlank { "Imported CSV" }
        val rows = parseCsvRows(text)
        if (rows.isEmpty()) {
            return ImportedPlaylistResult(
                source = PlaylistSourceType.CSV,
                name = safeName,
                tracks = emptyList(),
            )
        }

        val headerNormalized = rows.first().map { it.trim().lowercase() }
        val titleAliases = listOf("track name", "title", "song", "song name", "track", "name")
        val artistAliases = listOf("artist name(s)", "artist names", "artists", "artist name", "artist")
        val durationAliases = listOf("duration (ms)", "duration_ms", "durationms", "duration", "length")

        val detectedTitle = findHeaderIndex(headerNormalized, titleAliases)
        val detectedArtist = findHeaderIndex(headerNormalized, artistAliases)
        val detectedDuration = findHeaderIndex(headerNormalized, durationAliases)
        val looksLikeHeader = detectedTitle >= 0 || detectedArtist >= 0

        val resolvedTitleCol = when {
            titleCol >= 0 -> titleCol
            detectedTitle >= 0 -> detectedTitle
            else -> 0
        }
        val resolvedArtistCol = when {
            artistCol >= 0 -> artistCol
            detectedArtist >= 0 -> detectedArtist
            !looksLikeHeader -> 1
            else -> -1
        }
        val startRow = if (looksLikeHeader) 1 else 0
        val durationIsMs = detectedDuration >= 0 && headerNormalized[detectedDuration].contains("ms")

        val tracks = mutableListOf<ImportedSourceTrack>()
        for (i in startRow until rows.size) {
            val row = rows[i]
            val title = row.getOrNull(resolvedTitleCol)?.trim().orEmpty()
            if (title.isEmpty()) continue
            val artist = if (resolvedArtistCol >= 0) {
                row.getOrNull(resolvedArtistCol)?.trim().orEmpty()
            } else {
                ""
            }
            val durationSec = if (detectedDuration >= 0) {
                parseCsvDurationSec(row.getOrNull(detectedDuration), durationIsMs)
            } else {
                null
            }
            tracks.add(
                ImportedSourceTrack(
                    title = title,
                    artist = artist,
                    durationSec = durationSec,
                )
            )
        }

        return ImportedPlaylistResult(
            source = PlaylistSourceType.CSV,
            name = safeName,
            tracks = tracks,
        )
    }

    internal fun parseCsvRows(text: String): List<List<String>> {
        val input = text.removePrefix("\uFEFF")
        if (input.isEmpty()) return emptyList()

        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < input.length) {
            val ch = input[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < input.length && input[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        row.add(field.toString())
                        field.setLength(0)
                    }
                    '\r', '\n' -> {
                        if (ch == '\r' && i + 1 < input.length && input[i + 1] == '\n') {
                            i++
                        }
                        row.add(field.toString())
                        field.setLength(0)
                        if (row.any { it.isNotBlank() }) {
                            rows.add(row)
                        }
                        row = mutableListOf()
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }

        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString())
            if (row.any { it.isNotBlank() }) {
                rows.add(row)
            }
        }
        return rows
    }

    private fun findHeaderIndex(headers: List<String>, aliases: List<String>): Int {
        for (alias in aliases) {
            val idx = headers.indexOfFirst { it == alias }
            if (idx >= 0) return idx
        }
        return -1
    }

    private fun parseCsvDurationSec(raw: String?, isMs: Boolean): Int? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        if (':' in value) {
            val parts = value.split(':').map { it.trim().toIntOrNull() ?: return null }
            return when (parts.size) {
                2 -> (parts[0] * 60 + parts[1]).takeIf { it > 0 }
                3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]).takeIf { it > 0 }
                else -> null
            }
        }
        val num = value.toLongOrNull() ?: return null
        val sec = if (isMs) (num / 1000L).toInt() else num.toInt()
        return sec.takeIf { it > 0 }
    }

    private fun splitArtistAndTitle(display: String): Pair<String, String> {
        val idx = display.indexOf(" - ")
        return if (idx > 0) {
            display.substring(0, idx).trim() to display.substring(idx + 3).trim()
        } else {
            "" to display.trim()
        }
    }

    private fun extractFilenameStem(location: String): String {
        val withoutQuery = location.substringBefore('?').substringBefore('#')
        val lastSegment = withoutQuery.substringAfterLast('/').substringAfterLast('\\').trim()
        if (lastSegment.isEmpty()) return ""
        val dotIdx = lastSegment.lastIndexOf('.')
        return if (dotIdx > 0) lastSegment.substring(0, dotIdx).trim() else lastSegment
    }

    private fun readSpotify(
        kind: String,
        id: String,
        client: OkHttpClient,
    ): ImportedPlaylistResult {
        val (resolvedKind, resolvedId) = if (kind == "short") {
            val expanded = resolveFinalUrl(client, id)
            SPOTIFY_LINK.find(expanded)?.let { it.groupValues[1] to it.groupValues[2] }
                ?: throw IllegalArgumentException("Spotify short link did not resolve to a playlist or album")
        } else {
            kind to id
        }
        val html = fetchText(client, "https://open.spotify.com/embed/$resolvedKind/$resolvedId")
        return parseSpotifyHtml(html)
    }

    internal fun parseSpotifyHtml(html: String): ImportedPlaylistResult {
        val data = NEXT_DATA_REGEX.find(html)?.groupValues?.get(1)
            ?: throw IllegalStateException("No track list found on Spotify embed page")
        val entity = JSONObject(data)
            .getJSONObject("props")
            .getJSONObject("pageProps")
            .getJSONObject("state")
            .getJSONObject("data")
            .getJSONObject("entity")

        val coverUrl = entity.optJSONObject("coverArt")
            ?.optJSONArray("sources")
            ?.optJSONObject(0)
            ?.optCleanString("url")

        val trackList = entity.optJSONArray("trackList") ?: JSONArray()
        val tracks = ArrayList<ImportedSourceTrack>(trackList.length())
        for (i in 0 until trackList.length()) {
            val item = trackList.optJSONObject(i) ?: continue
            val title = item.optCleanString("title")?.trim().orEmpty()
            if (title.isEmpty()) continue
            val artist = item.optCleanString("subtitle")?.trim().orEmpty()
            val durationMs = item.optLongOrNull("duration")
            val durationSec = durationMs?.let { (it / 1000L).toInt() }?.takeIf { it > 0 }
            tracks.add(
                ImportedSourceTrack(
                    title = title,
                    artist = artist,
                    durationSec = durationSec,
                    thumbnailUrl = coverUrl,
                ),
            )
        }
        val name = entity.optCleanString("name")?.trim()?.takeIf { it.isNotEmpty() } ?: "Spotify playlist"
        return ImportedPlaylistResult(
            source = PlaylistSourceType.SPOTIFY,
            name = name,
            tracks = tracks,
            truncated = trackList.length() >= SPOTIFY_PAGE_LIMIT,
        )
    }

    private fun readAppleMusic(
        matchedPath: String,
        client: OkHttpClient,
    ): ImportedPlaylistResult {
        val html = fetchText(client, "https://$matchedPath")
        return parseAppleMusicHtml(html, fallbackName = "Apple Music playlist")
    }

    internal fun parseAppleMusicHtml(
        html: String,
        fallbackName: String,
    ): ImportedPlaylistResult {
        val data = APPLE_SERVER_DATA_REGEX.find(html)?.groupValues?.get(1)
            ?: throw IllegalStateException("No track list found on Apple Music page")

        val tracks = mutableListOf<ImportedSourceTrack>()
        fun walk(node: Any?) {
            when (node) {
                is JSONObject -> {
                    val title = node.optCleanString("title")
                    val artist = node.optCleanString("artistName")
                    val durationMs = node.optLongOrNull("duration")
                    if (title != null && artist != null && durationMs != null) {
                        val thumb = extractAppleArtworkUrl(node)
                        tracks.add(
                            ImportedSourceTrack(
                                title = title.trim(),
                                artist = artist.trim(),
                                durationSec = (durationMs / 1000L).toInt().takeIf { it > 0 },
                                thumbnailUrl = thumb,
                            ),
                        )
                    } else {
                        val keys = node.keys()
                        while (keys.hasNext()) {
                            walk(node.opt(keys.next()))
                        }
                    }
                }

                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        walk(node.opt(i))
                    }
                }
            }
        }
        walk(JSONTokener(data).nextValue())

        val rawTitle = APPLE_TITLE_REGEX.find(html)?.groupValues?.get(1)
        val name = rawTitle?.let(::unescapeJsonString)?.takeIf { it.isNotBlank() } ?: fallbackName
        val distinctTracks = tracks.distinct()
        return ImportedPlaylistResult(
            source = PlaylistSourceType.APPLE_MUSIC,
            name = name,
            tracks = distinctTracks,
            truncated = tracks.size >= APPLE_PAGE_LIMIT,
        )
    }

    private fun extractAppleArtworkUrl(node: JSONObject): String? {
        val template = node.optJSONObject("artwork")
            ?.optJSONObject("dictionary")
            ?.optCleanString("url")
            ?: return null
        if (!template.startsWith("http")) return null
        return template
            .replace("{w}", "300")
            .replace("{h}", "300")
            .replace("{f}", "jpg")
    }

    private fun readJioSaavn(
        kind: String,
        token: String,
        client: OkHttpClient,
    ): ImportedPlaylistResult {
        val tracks = mutableListOf<ImportedSourceTrack>()
        var name = "JioSaavn playlist"
        var total = Int.MAX_VALUE
        var page = 1

        while (tracks.size < total && page <= SAAVN_MAX_PAGES) {
            val apiUrl =
                "https://www.jiosaavn.com/api.php?__call=webapi.get&token=$token&type=$kind&p=$page&n=100" +
                    "&includeMetaTags=0&ctx=web6dot0&api_version=4&_format=json&_marker=0"
            val root = JSONObject(fetchText(client, apiUrl))
            if (page == 1) {
                name = root.optCleanString("title")?.let(::unescapeHtml)?.takeIf { it.isNotEmpty() } ?: name
                total = root.optCleanString("list_count")?.toIntOrNull() ?: 0
            }
            val list = root.optJSONArray("list") ?: break
            if (list.length() == 0) break

            for (i in 0 until list.length()) {
                val item = list.optJSONObject(i) ?: continue
                val title = item.optCleanString("title")?.let(::unescapeHtml)?.takeIf { it.isNotEmpty() } ?: continue
                val info = item.optJSONObject("more_info")
                val primaryArtists = info?.optJSONObject("artistMap")
                    ?.optJSONArray("primary_artists")
                    ?.let { arr ->
                        buildList {
                            for (j in 0 until arr.length()) {
                                val artistName = arr.optJSONObject(j)?.optCleanString("name")?.let(::unescapeHtml)
                                if (!artistName.isNullOrEmpty()) add(artistName)
                            }
                        }
                    }
                    ?.takeIf { it.isNotEmpty() }
                    ?.joinToString(", ")

                val artist = primaryArtists
                    ?: item.optCleanString("subtitle")?.substringBefore(" - ")?.let(::unescapeHtml).orEmpty()
                val durationSec = info?.optCleanString("duration")?.toIntOrNull()?.takeIf { it > 0 }
                val thumb = item.optCleanString("image")?.takeIf { it.startsWith("http") }

                tracks.add(
                    ImportedSourceTrack(
                        title = title,
                        artist = artist,
                        durationSec = durationSec,
                        thumbnailUrl = thumb,
                    ),
                )
            }
            page++
        }

        return ImportedPlaylistResult(
            source = PlaylistSourceType.JIOSAAVN,
            name = name,
            tracks = tracks,
            truncated = total > tracks.size && page > SAAVN_MAX_PAGES,
        )
    }

    private fun readDeezer(
        kind: String,
        id: String,
        client: OkHttpClient,
    ): ImportedPlaylistResult {
        val (resolvedKind, resolvedId) = if (kind == "short") {
            val expanded = resolveFinalUrl(client, id)
            DEEZER_LINK.find(expanded)?.let { it.groupValues[1] to it.groupValues[2] }
                ?: throw IllegalArgumentException("Deezer short link did not resolve to a playlist or album")
        } else {
            kind to id
        }

        val head = JSONObject(fetchText(client, "https://api.deezer.com/$resolvedKind/$resolvedId"))
        if (head.has("error") && !head.isNull("error")) {
            throw IllegalStateException("Deezer API error: ${head.opt("error")}")
        }
        val name = head.optCleanString("title")?.takeIf { it.isNotBlank() } ?: "Deezer playlist"
        val albumArtist = head.optJSONObject("artist")?.optCleanString("name")
        val albumCover = head.optCleanString("cover_medium")
            ?: head.optCleanString("cover_big")
            ?: head.optCleanString("cover")

        val tracks = mutableListOf<ImportedSourceTrack>()
        var nextUrl: String? = "https://api.deezer.com/$resolvedKind/$resolvedId/tracks?limit=100"
        var rounds = 0

        while (nextUrl != null && rounds++ < DEEZER_MAX_PAGES) {
            val body = JSONObject(fetchText(client, nextUrl))
            val data = body.optJSONArray("data") ?: JSONArray()
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val title = item.optCleanString("title")?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                val artist = item.optJSONObject("artist")?.optCleanString("name")?.trim()
                    ?: albumArtist?.trim().orEmpty()
                val durationSec = item.optInt("duration", 0).takeIf { it > 0 }
                val thumb = item.optJSONObject("album")?.optCleanString("cover_medium") ?: albumCover
                tracks.add(
                    ImportedSourceTrack(
                        title = title,
                        artist = artist,
                        durationSec = durationSec,
                        thumbnailUrl = thumb,
                    ),
                )
            }
            nextUrl = body.optCleanString("next")
        }

        return ImportedPlaylistResult(
            source = PlaylistSourceType.DEEZER,
            name = name,
            tracks = tracks,
            truncated = nextUrl != null,
        )
    }

    private fun readGaana(
        kind: String,
        id: String,
        client: OkHttpClient,
    ): ImportedPlaylistResult {
        val html = fetchText(client, "https://gaana.com/$kind/$id")
        return parseGaanaHtml(html)
    }

    internal fun parseGaanaHtml(html: String): ImportedPlaylistResult {
        val block = LD_JSON_REGEX.findAll(html)
            .map { it.groupValues[1] }
            .firstOrNull { "MusicRecording" in it }
            ?: throw IllegalStateException("No track list found on Gaana page")

        val root = JSONObject(block)
        val list = root.optJSONArray("track") ?: root.optJSONArray("tracks") ?: JSONArray()
        val tracks = ArrayList<ImportedSourceTrack>(list.length())

        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val title = item.optCleanString("name")?.let(::unescapeHtml)?.takeIf { it.isNotEmpty() } ?: continue
            val artist = when (val byArtist = item.opt("byArtist")) {
                is JSONObject -> byArtist.optCleanString("name")
                is JSONArray -> buildList {
                    for (j in 0 until byArtist.length()) {
                        val artistName = byArtist.optJSONObject(j)?.optCleanString("name")
                        if (!artistName.isNullOrBlank()) add(artistName)
                    }
                }.joinToString(", ")
                else -> null
            }?.let(::unescapeHtml).orEmpty()

            val durationSec = isoSeconds(item.optCleanString("duration")).takeIf { it > 0 }
            val thumb = item.optCleanString("image")?.takeIf { it.startsWith("http") }

            tracks.add(
                ImportedSourceTrack(
                    title = title,
                    artist = artist,
                    durationSec = durationSec,
                    thumbnailUrl = thumb,
                ),
            )
        }

        val total = if (!root.isNull("numTracks")) root.optInt("numTracks", tracks.size) else tracks.size
        val name = root.optCleanString("name")?.let(::unescapeHtml)?.takeIf { it.isNotEmpty() } ?: "Gaana playlist"
        return ImportedPlaylistResult(
            source = PlaylistSourceType.GAANA,
            name = name,
            tracks = tracks,
            truncated = total > tracks.size,
        )
    }

    private fun fetchText(client: OkHttpClient, url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept-Language", "en")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} fetching $url")
            }
            return response.body?.string().orEmpty()
        }
    }

    private fun resolveFinalUrl(client: OkHttpClient, url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .build()
        client.newCall(request).execute().use { response ->
            return response.request.url.toString()
        }
    }

    /** Converts ISO-8601 duration strings such as `"PT02M54S"` to seconds. */
    internal fun isoSeconds(text: String?): Int {
        val match = ISO_DURATION_REGEX.find(text ?: return 0) ?: return 0
        val (h, min, s) = match.destructured
        return (h.toIntOrNull() ?: 0) * 3600 + (min.toIntOrNull() ?: 0) * 60 + (s.toIntOrNull() ?: 0)
    }

    private fun unescapeHtml(text: String): String =
        text
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
            .trim()

    private fun unescapeJsonString(raw: String): String =
        runCatching {
            JSONObject("{\"v\":\"$raw\"}").optCleanString("v")
        }.getOrNull() ?: raw

    private fun JSONObject.optCleanString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key) as? String ?: return null
        return value.takeIf { it.isNotEmpty() }
    }

    private fun JSONObject.optLongOrNull(key: String): Long? {
        if (!has(key) || isNull(key)) return null
        return when (val value = opt(key)) {
            is Number -> value.toLong()
            is String -> value.toLongOrNull()
            else -> null
        }
    }
}
