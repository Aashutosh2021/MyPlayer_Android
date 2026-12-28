package com.myplayer.app.data.recommendation.api

import android.content.Context
import android.util.Log
import com.myplayer.app.data.online.InnertubeApi
import com.myplayer.app.data.online.model.OnlineSong
import com.myplayer.app.data.recommendation.model.RecommendationSeed
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class DiscoveryTrackHint(
    val title: String,
    val artist: String,
    val sourceTag: String
)

/**
 * Stash-inspired collaborative filtering & music graph discovery source:
 * 1. ListenBrainz Weekly Exploration & Weekly Jams playlists (when user has ListenBrainz configured).
 * 2. ListenBrainz public LB-Radio collaborative artist/track graph (zero login required).
 * 3. Real Last.fm track.getSimilar & artist.getSimilar graph (when Last.fm API key is configured).
 *
 * Discovered (title, artist) hints are resolved to playable YouTube Music tracks via InnertubeApi
 * with bounded concurrency, strict timeouts, and a 30-minute in-memory cache.
 */
@Singleton
open class CollaborativeDiscoverySource @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val innertubeApi: InnertubeApi
) : RecommendationSource {

    companion object {
        private const val TAG = "CollabDiscoverySource"
        private const val SCROBBLE_PREFS = "myplayer_scrobbling"
        private const val KEY_LFM_API_KEY = "lastfm_api_key"
        private const val KEY_LB_TOKEN = "listenbrainz_token"
        private const val KEY_LB_USERNAME = "listenbrainz_cached_username"
        private const val LASTFM_API_URL = "https://ws.audioscrobbler.com/2.0/"
        private const val LB_VALIDATE_URL = "https://api.listenbrainz.org/1/validate-token"
        private const val LB_PLAYLISTS_URL = "https://api.listenbrainz.org/1/user/%s/playlists/createdfor?count=10"
        private const val LB_PLAYLIST_DETAIL_URL = "https://api.listenbrainz.org/1/playlist/%s"
        private const val LB_RADIO_URL = "https://api.listenbrainz.org/1/explore/lb-radio"
        private const val CACHE_TTL_MS = 30L * 60L * 1000L
        private const val MAX_RESOLVE_CANDIDATES = 10

        internal fun parseLastFmSimilarTracksJson(rawJson: String): List<DiscoveryTrackHint> {
            val out = mutableListOf<DiscoveryTrackHint>()
            runCatching {
                val root = JSONObject(rawJson)
                val tracks = root.optJSONObject("similartracks")?.optJSONArray("track") ?: return out
                for (i in 0 until tracks.length()) {
                    val item = tracks.optJSONObject(i) ?: continue
                    val title = item.optString("name").trim()
                    val artist = item.optJSONObject("artist")?.optString("name")?.trim()
                        ?: item.optString("artist").trim()
                    if (title.isNotBlank() && artist.isNotBlank()) {
                        out.add(DiscoveryTrackHint(title = title, artist = artist, sourceTag = "LastFmSimilar"))
                    }
                }
            }
            return out
        }

        internal fun parseLastFmTopTracksJson(rawJson: String): List<DiscoveryTrackHint> {
            val out = mutableListOf<DiscoveryTrackHint>()
            runCatching {
                val root = JSONObject(rawJson)
                val tracks = root.optJSONObject("toptracks")?.optJSONArray("track") ?: return out
                for (i in 0 until tracks.length()) {
                    val item = tracks.optJSONObject(i) ?: continue
                    val title = item.optString("name").trim()
                    val artist = item.optJSONObject("artist")?.optString("name")?.trim() ?: ""
                    if (title.isNotBlank() && artist.isNotBlank()) {
                        out.add(DiscoveryTrackHint(title = title, artist = artist, sourceTag = "LastFmArtistGraph"))
                    }
                }
            }
            return out
        }

        internal fun parseListenBrainzPlaylistIds(rawJson: String): List<String> {
            val ids = mutableListOf<String>()
            runCatching {
                val root = JSONObject(rawJson)
                val playlists = root.optJSONArray("playlists") ?: return ids
                for (i in 0 until playlists.length()) {
                    val wrapper = playlists.optJSONObject(i) ?: continue
                    val pl = wrapper.optJSONObject("playlist") ?: continue
                    val title = pl.optString("title", "").lowercase()
                    val identifier = pl.optString("identifier", "")
                    val mbid = identifier.substringAfterLast("/").trim()
                    if (mbid.isNotBlank() && (title.contains("exploration") || title.contains("jams"))) {
                        ids.add(mbid)
                    }
                }
            }
            return ids
        }

        internal fun parseListenBrainzJspfTracks(rawJson: String, sourceTag: String = "ListenBrainzWeekly"): List<DiscoveryTrackHint> {
            val out = mutableListOf<DiscoveryTrackHint>()
            runCatching {
                val root = JSONObject(rawJson)
                val pl = root.optJSONObject("playlist") ?: root
                val tracks = pl.optJSONArray("track") ?: return out
                for (i in 0 until tracks.length()) {
                    val item = tracks.optJSONObject(i) ?: continue
                    val title = item.optString("title").trim()
                    val artist = item.optString("creator").trim()
                    if (title.isNotBlank() && artist.isNotBlank()) {
                        out.add(DiscoveryTrackHint(title = title, artist = artist, sourceTag = sourceTag))
                    }
                }
            }
            return out
        }

        internal fun parseListenBrainzRadioJson(rawJson: String): List<DiscoveryTrackHint> {
            val out = mutableListOf<DiscoveryTrackHint>()
            runCatching {
                val root = JSONObject(rawJson)
                val payload = root.optJSONObject("payload") ?: root
                val jspf = payload.optJSONObject("jspf")
                if (jspf != null) {
                    return parseListenBrainzJspfTracks(jspf.toString(), "ListenBrainzRadio")
                }
                val tracks = payload.optJSONArray("tracks") ?: JSONArray()
                for (i in 0 until tracks.length()) {
                    val item = tracks.optJSONObject(i) ?: continue
                    val title = item.optString("title").ifBlank { item.optString("recording_name") }.trim()
                    val artist = item.optString("creator").ifBlank { item.optString("artist_name") }.trim()
                    if (title.isNotBlank() && artist.isNotBlank()) {
                        out.add(DiscoveryTrackHint(title = title, artist = artist, sourceTag = "ListenBrainzRadio"))
                    }
                }
            }
            return out
        }
    }

    override val sourceName: String = "CollaborativeDiscoverySource"

    private data class CacheEntry(val songs: List<OnlineSong>, val timestampMs: Long)
    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private val resolveSemaphore = Semaphore(3)

    override suspend fun fetchRawRecommendations(seed: RecommendationSeed): List<OnlineSong> = withContext(Dispatchers.IO) {
        val cacheKey = "${seed.artist.trim().lowercase()}|${seed.title.trim().lowercase()}"
        val now = System.currentTimeMillis()
        cache[cacheKey]?.let { cached ->
            if ((now - cached.timestampMs) < CACHE_TTL_MS && cached.songs.isNotEmpty()) {
                return@withContext cached.songs
            }
        }

        val prefs = context.getSharedPreferences(SCROBBLE_PREFS, Context.MODE_PRIVATE)
        val lastFmKey = prefs.getString(KEY_LFM_API_KEY, "")?.trim().orEmpty()
        val lbToken = prefs.getString(KEY_LB_TOKEN, "")?.trim().orEmpty()

        val hints = coroutineScope {
            val lastFmDeferred = async {
                if (lastFmKey.isNotBlank() && seed.artist.isNotBlank()) {
                    withTimeoutOrNull(3500L) { fetchLastFmSimilar(seed, lastFmKey) }.orEmpty()
                } else {
                    emptyList()
                }
            }
            val lbWeeklyDeferred = async {
                if (lbToken.isNotBlank()) {
                    withTimeoutOrNull(4000L) { fetchListenBrainzWeekly(lbToken, prefs) }.orEmpty()
                } else {
                    emptyList()
                }
            }
            val lbRadioDeferred = async {
                if (seed.artist.isNotBlank()) {
                    withTimeoutOrNull(3500L) { fetchListenBrainzPublicRadio(seed.artist) }.orEmpty()
                } else {
                    emptyList()
                }
            }
            val combined = mutableListOf<DiscoveryTrackHint>()
            combined.addAll(lbWeeklyDeferred.await().take(6))
            combined.addAll(lastFmDeferred.await().take(8))
            combined.addAll(lbRadioDeferred.await().take(8))
            combined
        }

        if (hints.isEmpty()) return@withContext emptyList()

        val dedupedHints = LinkedHashMap<String, DiscoveryTrackHint>()
        val seedKey = "${seed.title.trim().lowercase()}|${seed.artist.trim().lowercase()}"
        for (h in hints) {
            val k = "${h.title.lowercase()}|${h.artist.lowercase()}"
            if (k != seedKey && !dedupedHints.containsKey(k)) {
                dedupedHints[k] = h
            }
        }

        val resolved = resolveHintsToOnlineSongs(dedupedHints.values.take(MAX_RESOLVE_CANDIDATES))
        if (resolved.isNotEmpty()) {
            cache[cacheKey] = CacheEntry(resolved, now)
        }
        resolved
    }

    private fun fetchLastFmSimilar(seed: RecommendationSeed, apiKey: String): List<DiscoveryTrackHint> {
        val encArtist = URLEncoder.encode(seed.artist.trim(), "UTF-8")
        val results = mutableListOf<DiscoveryTrackHint>()
        if (seed.title.isNotBlank()) {
            val encTrack = URLEncoder.encode(seed.title.trim(), "UTF-8")
            val url = "$LASTFM_API_URL?method=track.getsimilar&artist=$encArtist&track=$encTrack&api_key=$apiKey&format=json&limit=12&autocorrect=1"
            executeGet(url)?.let { results.addAll(parseLastFmSimilarTracksJson(it)) }
        }
        if (results.size < 4) {
            val url = "$LASTFM_API_URL?method=artist.gettoptracks&artist=$encArtist&api_key=$apiKey&format=json&limit=8&autocorrect=1"
            executeGet(url)?.let { results.addAll(parseLastFmTopTracksJson(it)) }
        }
        return results
    }

    private fun fetchListenBrainzWeekly(
        token: String,
        prefs: android.content.SharedPreferences
    ): List<DiscoveryTrackHint> {
        var username = prefs.getString(KEY_LB_USERNAME, "")?.trim().orEmpty()
        if (username.isBlank()) {
            val validateJson = executeGet(LB_VALIDATE_URL, authHeader = "Token $token") ?: return emptyList()
            username = runCatching { JSONObject(validateJson).optString("user_name", "").trim() }.getOrDefault("")
            if (username.isNotBlank()) {
                prefs.edit().putString(KEY_LB_USERNAME, username).apply()
            }
        }
        if (username.isBlank()) return emptyList()

        val encUser = URLEncoder.encode(username, "UTF-8")
        val listJson = executeGet(LB_PLAYLISTS_URL.format(encUser), authHeader = "Token $token") ?: return emptyList()
        val playlistIds = parseListenBrainzPlaylistIds(listJson).take(2)
        val tracks = mutableListOf<DiscoveryTrackHint>()
        for (mbid in playlistIds) {
            val detailJson = executeGet(LB_PLAYLIST_DETAIL_URL.format(mbid), authHeader = "Token $token") ?: continue
            tracks.addAll(parseListenBrainzJspfTracks(detailJson))
        }
        return tracks
    }

    private fun fetchListenBrainzPublicRadio(artist: String): List<DiscoveryTrackHint> {
        val cleanArtist = artist.split(",", "&", "feat.", "ft.", "x", ignoreCase = true).firstOrNull()?.trim().orEmpty()
        if (cleanArtist.length < 2) return emptyList()
        val prompt = URLEncoder.encode("artist:($cleanArtist)", "UTF-8")
        val url = "$LB_RADIO_URL?prompt=$prompt&mode=easy"
        val body = executeGet(url) ?: return emptyList()
        return parseListenBrainzRadioJson(body)
    }

    private fun executeGet(url: String, authHeader: String? = null): String? {
        return runCatching {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", "MyPlayerAndroid/7.5 (CollaborativeDiscovery)")
                .get()
            if (!authHeader.isNullOrBlank()) {
                reqBuilder.header("Authorization", authHeader)
            }
            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        }.onFailure {
            Log.d(TAG, "Discovery HTTP request failed ($url): ${it.message}")
        }.getOrNull()
    }

    private suspend fun resolveHintsToOnlineSongs(hints: List<DiscoveryTrackHint>): List<OnlineSong> = coroutineScope {
        hints.map { hint ->
            async(Dispatchers.IO) {
                resolveSemaphore.withPermit {
                    withTimeoutOrNull(2800L) {
                        val page = innertubeApi.search(
                            query = "${hint.title} ${hint.artist}",
                            filtered = true
                        )
                        page.songs.firstOrNull { it.videoId.isNotBlank() }
                    }
                }
            }
        }.awaitAll().filterNotNull().distinctBy { it.videoId }
    }
}
