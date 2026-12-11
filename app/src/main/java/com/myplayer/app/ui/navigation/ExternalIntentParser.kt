package com.myplayer.app.ui.navigation

import android.content.Intent
import android.net.Uri
import android.os.Build
import java.net.URI
import java.net.URLDecoder

sealed interface ParsedExternalIntent {
    data class MyPlayerDeepLink(val url: String) : ParsedExternalIntent
    data class YouTubeVideo(val videoId: String) : ParsedExternalIntent
    data class YouTubePlaylist(val playlistId: String) : ParsedExternalIntent
    data class SearchQuery(val query: String) : ParsedExternalIntent
    data class LocalAudioFile(val uriString: String, val mimeType: String?) : ParsedExternalIntent
}

object ExternalIntentParser {
    const val EXTRA_CONSUMED = "com.myplayer.app.EXTRA_EXTERNAL_INTENT_CONSUMED"

    private val AUDIO_EXT_REGEX = Regex("\\.(mp3|m4a|aac|flac|wav|ogg|opus|wma|alac|aiff)$", RegexOption.IGNORE_CASE)
    private val URL_IN_TEXT_REGEX = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)
    private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")

    private val YOUTUBE_HOSTS = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtu.be",
        "www.youtu.be"
    )

    @Suppress("DEPRECATION")
    fun parseIntent(intent: Intent?): ParsedExternalIntent? {
        if (intent == null) return null
        if (intent.getBooleanExtra(EXTRA_CONSUMED, false)) return null

        val action = intent.action
        val type = intent.type
        val dataUri: Uri? = intent.data

        val actionUrlExtra = intent.getStringExtra("action_url")?.trim()
        if (!actionUrlExtra.isNullOrBlank() && actionUrlExtra.startsWith("myplayer://", ignoreCase = true)) {
            return ParsedExternalIntent.MyPlayerDeepLink(actionUrlExtra)
        }

        if (dataUri != null) {
            val dataStr = dataUri.toString().trim()
            if (dataStr.startsWith("myplayer://", ignoreCase = true)) {
                return ParsedExternalIntent.MyPlayerDeepLink(dataStr)
            }

            if (isAudioUriOrMime(dataStr, type)) {
                return ParsedExternalIntent.LocalAudioFile(dataStr, type)
            }

            parseYouTubeUrlOrShareText(dataStr)?.let { return it }
        }

        if (action == Intent.ACTION_SEND) {
            val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            if (streamUri != null && (type?.startsWith("audio/") == true || isAudioUriOrMime(streamUri.toString(), type))) {
                return ParsedExternalIntent.LocalAudioFile(streamUri.toString(), type)
            }

            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            if (!sharedText.isNullOrBlank()) {
                parseYouTubeUrlOrShareText(sharedText)?.let { return it }
                return ParsedExternalIntent.SearchQuery(sharedText.take(140))
            }
        }

        return null
    }

    fun markConsumed(intent: Intent?) {
        intent?.putExtra(EXTRA_CONSUMED, true)
    }

    internal fun isAudioUriOrMime(uriString: String?, mimeType: String?): Boolean {
        if (mimeType?.lowercase()?.startsWith("audio/") == true) return true
        if (uriString.isNullOrBlank()) return false
        val lower = uriString.lowercase()
        if (lower.startsWith("content://") && mimeType.isNullOrBlank()) {
            // Audio content providers typically supply audio MIME type; allow extension match as fallback
            return AUDIO_EXT_REGEX.containsMatchIn(lower)
        }
        return AUDIO_EXT_REGEX.containsMatchIn(lower.substringBefore('?').substringBefore('#'))
    }

    /**
     * Pure Kotlin parser for YouTube / YouTube Music URLs and share text payloads (JVM testable).
     */
    fun parseYouTubeUrlOrShareText(rawText: String?): ParsedExternalIntent? {
        val text = rawText?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (text.startsWith("myplayer://", ignoreCase = true)) {
            return ParsedExternalIntent.MyPlayerDeepLink(text)
        }

        val urlCandidate = URL_IN_TEXT_REGEX.find(text)?.value ?: text
        val uri = runCatching { URI(urlCandidate) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (host !in YOUTUBE_HOSTS) return null

        val params = parseQueryParams(uri.rawQuery)
        val pathSegments = (uri.rawPath ?: "").split('/').filter { it.isNotBlank() }

        if (host == "youtu.be" || host == "www.youtu.be") {
            val shortId = pathSegments.firstOrNull().orEmpty().trim()
            if (VIDEO_ID_REGEX.matches(shortId)) {
                return ParsedExternalIntent.YouTubeVideo(shortId)
            }
        }

        params["v"]?.trim()?.takeIf { VIDEO_ID_REGEX.matches(it) }?.let {
            return ParsedExternalIntent.YouTubeVideo(it)
        }

        val seg0 = pathSegments.getOrNull(0)?.lowercase().orEmpty()
        val seg1 = pathSegments.getOrNull(1).orEmpty().trim()

        if (seg0 in setOf("shorts", "live", "embed", "v") && VIDEO_ID_REGEX.matches(seg1)) {
            return ParsedExternalIntent.YouTubeVideo(seg1)
        }

        val listParam = params["list"]?.trim()?.takeIf { it.isNotEmpty() }
        if ((seg0 == "playlist" || listParam != null) && !listParam.isNullOrBlank()) {
            return ParsedExternalIntent.YouTubePlaylist(listParam)
        }

        if (seg0 == "browse" && seg1.startsWith("VL", ignoreCase = true) && seg1.length > 2) {
            return ParsedExternalIntent.YouTubePlaylist(seg1.substring(2))
        }

        val searchQuery = (params["q"] ?: params["search_query"])?.trim()?.takeIf { it.isNotEmpty() }
        if (searchQuery != null) {
            return ParsedExternalIntent.SearchQuery(searchQuery)
        }

        return null
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        rawQuery.split('&').forEach { pair ->
            if (pair.isBlank()) return@forEach
            val idx = pair.indexOf('=')
            val key = decodeUtf8(if (idx >= 0) pair.substring(0, idx) else pair)
            val value = if (idx >= 0) decodeUtf8(pair.substring(idx + 1)) else ""
            if (key.isNotBlank()) map[key] = value
        }
        return map
    }

    private fun decodeUtf8(value: String): String {
        return runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
    }
}
