package com.myplayer.app.data.videoart

import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

/** The song a background video is requested for. [length] is in seconds, 0 when unknown. */
data class VideoArtSong(
    val title: String,
    val artists: List<String>,
    val length: Int,
)

/** One row from YouTube Music's video search results. */
data class MusicVideoRow(
    val videoId: String,
    val title: String,
    val artist: String,
    /** `"MUSIC_VIDEO_TYPE_OMV"` for an official music video, or null when absent. */
    val musicVideoType: String?,
    val views: Long,
    /** Seconds, 0 when not shown. */
    val length: Int,
)

/** One row from regular YouTube's video search results. */
data class WebVideoRow(
    val videoId: String,
    val title: String,
    val channel: String,
    /** True when the channel has the Official Artist Channel music note badge. */
    val artistBadge: Boolean,
    /** True when the channel has a verified checkmark badge. */
    val verified: Boolean,
    val views: Long,
    /** Seconds, 0 when not shown (e.g. live stream). */
    val length: Int,
)

enum class VideoArtSource {
    /** YouTube Music's official music video from the song's own artist. */
    OFFICIAL,

    /** Everyday YouTube upload from the artist's or a trusted channel, selected by score. */
    SCORED,

    /** The artist's own lyric video, used only when no better video exists. */
    LYRIC,
}

data class VideoArtPick(
    val videoId: String,
    val title: String,
    /** Seconds, 0 when not shown. */
    val length: Int,
    val source: VideoArtSource,
    val score: Double?,
    val channel: String? = null,
)

/** Selected video (if any), plus rejection notes explaining why candidates were skipped. */
data class VideoArtResult(
    val pick: VideoArtPick?,
    val notes: List<String> = emptyList(),
)

/**
 * Pure-Kotlin text normalization and title matching helpers for [VideoArtFinder].
 * Zero Android or networking framework dependencies.
 */
object VideoArtText {
    val BAD_WORDS = listOf(
        "lyric", "lyrics", "lyrical", "slowed", "reverb", "sped up", "speed up", "8d",
        "bass boosted", "bass boost", "karaoke", "cover", "reaction", "status", "teaser",
        "trailer", "#shorts", "shorts", "jukebox", "full album", "audio", "visualizer",
        "visualiser", "remix", "live", "instrumental", "ringtone", "whatsapp", "mashup",
        "nightcore", "lofi", "lo-fi", "1 hour", "10 hours", "extended", "reply version",
        "female version", "male version", "making of", "behind the scenes", "dance cover",
        "tutorial", "guitar", "piano", "unplugged", "acoustic", "reprise", "version", "edit",
        "loop", "fanmade", "fan made", "amv", "tiktok", "trend", "challenge", "@", "festival",
        "performance", "concert", "choreography", "dance break", "dance practice", "fancam",
        "awards", "show", "stage", "clip", "8k", "4k",
    )

    val GOOD_WORDS = listOf(
        "official video", "official music video", "music video", "full video", "video song",
        "(song)", "official mv", " mv", "m/v",
    )

    val LYRIC_WORDS = setOf("lyric", "lyrics", "lyrical")

    private val foldedBad = BAD_WORDS.filter { it != "@" }.map { it to " " + fold(it).trim() + " " }
    private val foldedGood = GOOD_WORDS.map { fold(it) }

    // Unicode whitespace including no-break and thin spaces commonly seen in video titles.
    private const val WS = "[\\s\\u0085\\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\u001C-\\u001F]"
    private val BRACKETS = Regex("$WS*[(\\[].*?[)\\]]")
    private val SPACED_DASH = Regex("$WS+-$WS+")
    private val VIEWS = Regex("([0-9.,]+)$WS*([KMB]?)")
    private val DIGITS = Regex("[0-9]+")
    private val ARTIST_SEPARATORS = Regex(",|&| and ")

    private val combiningCache = ConcurrentHashMap<Int, Boolean>()

    /**
     * Lowercases [text], strips combining accents, maps `$` -> `s` and `&` -> ` and `,
     * and replaces punctuation with spaces.
     */
    fun fold(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFKD)
        val out = StringBuilder(decomposed.length + 8)
        var i = 0
        while (i < decomposed.length) {
            val cp = decomposed.codePointAt(i)
            i += Character.charCount(cp)
            if (isCombining(cp)) continue
            when {
                cp == '$'.code -> out.append('s')
                cp == '&'.code -> out.append(" and ")
                isWordChar(cp) || isSpace(cp) -> out.appendCodePoint(cp)
                else -> out.append(' ')
            }
        }
        return out.toString()
    }

    /** Returns the folded words of [text] in order. */
    fun words(text: String): List<String> {
        val folded = fold(text)
        val out = ArrayList<String>()
        var start = -1
        var i = 0
        while (i < folded.length) {
            val cp = folded.codePointAt(i)
            if (isSpace(cp)) {
                if (start >= 0) out += folded.substring(start, i)
                start = -1
            } else if (start < 0) {
                start = i
            }
            i += Character.charCount(cp)
        }
        if (start >= 0) out += folded.substring(start)
        return out
    }

    /** Strips parenthetical/bracketed tags and trailing ` - Remastered` style suffixes. */
    fun coreTitle(title: String): String {
        val noBrackets = BRACKETS.replace(title, "")
        val beforeDash = noBrackets.split(SPACED_DASH)[0]
        return beforeDash.trim().ifEmpty { title }
    }

    /** Fraction of [needle]'s words that appear in [hay], in `[0.0, 1.0]`. */
    fun containsWords(needle: String, hay: String): Double {
        val wanted = words(needle)
        if (wanted.isEmpty()) return 0.0
        val have = words(hay).toHashSet()
        return wanted.count { it in have }.toDouble() / wanted.size
    }

    /** True if every word of [needle] appears in [hay]. */
    fun contains(needle: String, hay: String): Boolean = containsWords(needle, hay) >= 0.99

    /** First disallowed modifier word present in [videoTitle] but not in [songTitle], or null. */
    fun badWord(videoTitle: String, songTitle: String): String? {
        if ('@' in videoTitle && '@' !in songTitle) return "@"
        val video = " " + fold(videoTitle) + " "
        val song = " " + fold(songTitle) + " "
        for ((word, folded) in foldedBad) {
            if (folded in video && folded !in song) return word
        }
        return null
    }

    /** True when [videoTitle] contains a phrase indicating an official music video. */
    fun hasGoodWord(videoTitle: String): Boolean {
        val video = " " + fold(videoTitle) + " "
        return foldedGood.any { it in video }
    }

    /** Parses view counts such as `"2.1B views"` or `"641,356,248 views"`. Returns 0 if absent. */
    fun parseViews(text: String?): Long {
        val match = VIEWS.find(text.orEmpty().replace(",", "")) ?: return 0L
        val number = match.groupValues[1].toDoubleOrNull() ?: return 0L
        val scale = when (match.groupValues[2]) {
            "K" -> 1e3
            "M" -> 1e6
            "B" -> 1e9
            else -> 1.0
        }
        return (number * scale).toLong()
    }

    /** Parses durations such as `"3:44"` or `"1:02:03"` into total seconds. */
    fun parseSeconds(text: String?): Int {
        var total = 0L
        for (part in DIGITS.findAll(text.orEmpty())) {
            val value = part.value.toLongOrNull() ?: return 0
            total = (total * 60 + value).coerceAtMost(Int.MAX_VALUE.toLong())
        }
        return total.toInt()
    }

    /** Splits combined artist credit strings (`"A & B"`, `"A, B"`) into individual names. */
    fun splitArtists(names: List<String>): List<String> =
        names.flatMap { name -> ARTIST_SEPARATORS.split(name).map { it.trim() } }.filter { it.isNotEmpty() }

    private fun isWordChar(cp: Int): Boolean {
        if (cp == '_'.code || Character.isLetter(cp)) return true
        return when (Character.getType(cp).toByte()) {
            Character.DECIMAL_DIGIT_NUMBER,
            Character.LETTER_NUMBER,
            Character.OTHER_NUMBER,
            -> true
            else -> false
        }
    }

    private fun isSpace(cp: Int): Boolean =
        Character.isWhitespace(cp) || Character.isSpaceChar(cp) || cp == 0x85

    /**
     * Distinguishes reorderable accents/diacritics (dropped) from spacing/script vowel signs
     * (like most Devanagari matras, turned into spaces) via Unicode canonical reordering.
     */
    private fun isCombining(cp: Int): Boolean {
        when (Character.getType(cp).toByte()) {
            Character.NON_SPACING_MARK,
            Character.COMBINING_SPACING_MARK,
            Character.ENCLOSING_MARK,
            -> Unit
            else -> return false
        }
        return combiningCache.getOrPut(cp) {
            val mark = String(Character.toChars(cp))
            val above = mark + "\u0334"
            val one = "\u0301" + mark
            Normalizer.normalize(above, Normalizer.Form.NFD) != above ||
                Normalizer.normalize(one, Normalizer.Form.NFD) != one
        }
    }
}

/**
 * Pure-Kotlin scorer that picks the best official music video, trusted web video,
 * or artist lyric video for a song.
 *
 * Priority order:
 * 1. [VideoArtSource.OFFICIAL] — YouTube Music `MUSIC_VIDEO_TYPE_OMV` from the song's own artist.
 * 2. [VideoArtSource.SCORED] — Regular YouTube upload from an official/verified/VEVO channel scoring >= [MIN_SCORE].
 * 3. [VideoArtSource.LYRIC] — Artist's own lyric video when nothing better is available.
 */
object VideoArtFinder {
    const val MUSIC_CANDIDATES = 10
    const val WEB_CANDIDATES = 15
    const val MIN_SCORE = 5.5

    /** YouTube Music "Videos" search filter params. */
    const val MUSIC_VIDEO_PARAMS = "EgWKAQIQAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"

    private const val OMV = "MUSIC_VIDEO_TYPE_OMV"

    /**
     * Runs [musicSearch] first, only falling back to [webSearch] if no non-lyric official
     * music video was found.
     */
    suspend fun find(
        song: VideoArtSong,
        musicSearch: suspend (String) -> List<MusicVideoRow>,
        webSearch: suspend (String) -> List<WebVideoRow>,
        musicCandidates: Int = MUSIC_CANDIDATES,
        webCandidates: Int = WEB_CANDIDATES,
    ): VideoArtResult {
        val mainArtist = song.artists.firstOrNull().orEmpty()
        val official = pickOfficial(song, musicSearch("${song.title} $mainArtist".trim()).take(musicCandidates))
        if (official != null && official.source == VideoArtSource.OFFICIAL) {
            return VideoArtResult(official)
        }
        val scored = pickScored(song, webSearch("${VideoArtText.coreTitle(song.title)} $mainArtist".trim()).take(webCandidates))
        if (scored.pick != null) return scored
        if (official != null) return VideoArtResult(official)
        return VideoArtResult(null, scored.notes.take(6))
    }

    /**
     * Selects the best official music video from YouTube Music [rows].
     * Returns [VideoArtSource.OFFICIAL] for a true music video, [VideoArtSource.LYRIC] when only
     * the artist's lyric video matches, or null if no row qualifies.
     */
    fun pickOfficial(song: VideoArtSong, rows: List<MusicVideoRow>): VideoArtPick? {
        val core = VideoArtText.coreTitle(song.title)
        val artists = song.artists.filter { it.isNotEmpty() }

        fun isOwnArtist(row: MusicVideoRow): Boolean =
            artists.any { VideoArtText.contains(it, row.artist) || VideoArtText.contains(row.artist, it) }

        fun isLyricOnly(row: MusicVideoRow): Boolean =
            VideoArtText.badWord(row.title, song.title) in VideoArtText.LYRIC_WORDS

        val candidates = rows.filter { row ->
            row.musicVideoType == OMV &&
                isOwnArtist(row) &&
                VideoArtText.contains(core, row.title) &&
                (VideoArtText.badWord(row.title, song.title) == null || isLyricOnly(row))
        }

        fun score(row: MusicVideoRow): Double {
            val lengthPenalty = if (song.length != 0 && row.length != 0) {
                min(abs(row.length - song.length) / 60.0, 2.0)
            } else {
                0.0
            }
            val lyricPenalty = if (isLyricOnly(row)) 100.0 else 0.0
            return 0.8 * log10(max(row.views, 1L).toDouble()) - lengthPenalty - lyricPenalty
        }

        val best = candidates.maxByOrNull(::score) ?: return null
        return VideoArtPick(
            videoId = best.videoId,
            title = best.title,
            length = best.length,
            source = if (isLyricOnly(best)) VideoArtSource.LYRIC else VideoArtSource.OFFICIAL,
            score = score(best),
        )
    }

    /**
     * Scores everyday YouTube search [rows] (in search order) and returns the highest-scoring
     * trusted candidate if it meets [MIN_SCORE].
     */
    fun pickScored(song: VideoArtSong, rows: List<WebVideoRow>): VideoArtResult {
        val core = VideoArtText.coreTitle(song.title)
        val songLength = song.length
        val artists = song.artists.filter { it.isNotEmpty() }
        // Labels often abbreviate multi-word names ("Arijit S, Shilpa R"); allow first names >= 4 chars.
        val firstNames = song.artists
            .mapNotNull { VideoArtText.words(it).firstOrNull() }
            .filter { it.codePointCount(0, it.length) >= 4 }

        val notes = ArrayList<String>()
        val kept = ArrayList<Pair<Double, WebVideoRow>>()

        rows.forEachIndexed { rank, row ->
            if (!VideoArtText.contains(core, row.title)) return@forEachIndexed

            val bad = VideoArtText.badWord(row.title, song.title)
            if (bad != null) {
                notes += "x ${row.title.take(40)} ($bad)"
                return@forEachIndexed
            }

            if (row.length != 0 &&
                (row.length < 60 || (songLength != 0 && row.length > max(songLength * 2, songLength + 240)))
            ) {
                notes += "x ${row.title.take(40)} (length ${row.length})"
                return@forEachIndexed
            }

            val byArtist = artists.any { VideoArtText.contains(it, row.channel) }
            val titleWords = VideoArtText.words(row.title).toHashSet()
            val named = artists.any { VideoArtText.contains(it, row.title) } || firstNames.any { it in titleWords }
            if (!(byArtist || named)) {
                notes += "x ${row.title.take(40)} (no artist)"
                return@forEachIndexed
            }

            if (row.artistBadge && !byArtist) {
                notes += "x ${row.title.take(40)} (another artist ${row.channel})"
                return@forEachIndexed
            }

            val trusted = row.artistBadge || row.verified || "vevo" in VideoArtText.fold(row.channel)
            if (!trusted) {
                notes += "x ${row.title.take(40)} (unverified ${row.channel})"
                return@forEachIndexed
            }

            var score = 0.0
            score += if (row.artistBadge) 4.0 else 2.0
            score += if (byArtist) 3.0 else 0.0
            score += if (VideoArtText.hasGoodWord(row.title)) 2.0 else 0.0
            score += 0.6 * log10(max(row.views, 1L).toDouble())
            if (songLength != 0 && row.length != 0) {
                score -= min(abs(row.length - songLength) / 60.0, 3.0)
            }
            score -= 0.05 * rank
            kept += score to row
        }

        if (kept.isEmpty()) return VideoArtResult(null, notes)

        val topViews = kept.maxOf { it.second.views }
        val (bestScore, best) = kept
            .map { (score, row) -> (score + if (row.views == topViews) 1.5 else 0.0) to row }
            .maxBy { it.first }

        if (bestScore < MIN_SCORE) return VideoArtResult(null, notes)

        return VideoArtResult(
            pick = VideoArtPick(
                videoId = best.videoId,
                title = best.title,
                length = best.length,
                source = VideoArtSource.SCORED,
                score = bestScore,
                channel = best.channel,
            ),
            notes = notes,
        )
    }
}
