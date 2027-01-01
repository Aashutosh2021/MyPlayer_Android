package com.myplayer.app.data.integrations

import android.content.Context
import android.util.Log
import com.myplayer.app.BuildConfig
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.TreeMap
import javax.inject.Inject
import javax.inject.Singleton

data class PendingScrobble(
    val title: String,
    val artist: String,
    val album: String,
    val timestampSec: Long,
    val durationSec: Int
)

/**
 * Dual scrobbler supporting Last.fm (API v2.0 with MD5 signatures) and
 * ListenBrainz (Token API) with a persistent offline retry queue.
 */
@Singleton
class ScrobbleManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueLock = Any()
    private val queueFile: File by lazy { File(context.filesDir, "scrobble_queue.json") }

    private val _lastFmEnabled = MutableStateFlow(prefs.getBoolean(KEY_LFM_ENABLED, false))
    val lastFmEnabled: StateFlow<Boolean> = _lastFmEnabled.asStateFlow()

    private val _lastFmUsername = MutableStateFlow(prefs.getString(KEY_LFM_USER, null))
    val lastFmUsername: StateFlow<String?> = _lastFmUsername.asStateFlow()

    private val _listenBrainzEnabled = MutableStateFlow(prefs.getBoolean(KEY_LB_ENABLED, false))
    val listenBrainzEnabled: StateFlow<Boolean> = _listenBrainzEnabled.asStateFlow()

    private val _listenBrainzHasToken = MutableStateFlow(!prefs.getString(KEY_LB_TOKEN, "").isNullOrBlank())
    val listenBrainzHasToken: StateFlow<Boolean> = _listenBrainzHasToken.asStateFlow()

    private val _pendingQueueCount = MutableStateFlow(0)
    val pendingQueueCount: StateFlow<Int> = _pendingQueueCount.asStateFlow()

    @Volatile private var activeTrackKey: String? = null
    @Volatile private var activeTrackTitle: String = ""
    @Volatile private var activeTrackArtist: String = ""
    @Volatile private var activeTrackDurationMs: Long = 0L
    @Volatile private var activeTrackStartedSec: Long = 0L
    @Volatile private var activeTrackScrobbled: Boolean = false

    init {
        StudioRuntimeBridge.initFromPrefs(context)
        scope.launch {
            _pendingQueueCount.value = loadQueue().size
        }
    }

    fun setLastFmEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LFM_ENABLED, enabled).apply()
        _lastFmEnabled.value = enabled
    }

    fun saveLastFmSession(username: String, sessionKey: String, apiKey: String, apiSecret: String) {
        prefs.edit()
            .putString(KEY_LFM_USER, username.trim())
            .putString(KEY_LFM_SESSION, sessionKey.trim())
            .putString(KEY_LFM_API_KEY, apiKey.trim())
            .putString(KEY_LFM_API_SECRET, apiSecret.trim())
            .putBoolean(KEY_LFM_ENABLED, true)
            .apply()
        _lastFmUsername.value = username.trim()
        _lastFmEnabled.value = true
    }

    fun disconnectLastFm() {
        prefs.edit()
            .remove(KEY_LFM_USER)
            .remove(KEY_LFM_SESSION)
            .putBoolean(KEY_LFM_ENABLED, false)
            .apply()
        _lastFmUsername.value = null
        _lastFmEnabled.value = false
    }

    fun setListenBrainzEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LB_ENABLED, enabled).apply()
        _listenBrainzEnabled.value = enabled
        if (enabled) scope.launch { flushOfflineQueue() }
    }

    fun saveListenBrainzToken(token: String) {
        val cleaned = token.trim()
        prefs.edit()
            .putString(KEY_LB_TOKEN, cleaned)
            .putBoolean(KEY_LB_ENABLED, cleaned.isNotBlank())
            .apply()
        _listenBrainzHasToken.value = cleaned.isNotBlank()
        _listenBrainzEnabled.value = cleaned.isNotBlank()
        if (cleaned.isNotBlank()) scope.launch { flushOfflineQueue() }
    }

    fun disconnectListenBrainz() {
        prefs.edit()
            .remove(KEY_LB_TOKEN)
            .putBoolean(KEY_LB_ENABLED, false)
            .apply()
        _listenBrainzHasToken.value = false
        _listenBrainzEnabled.value = false
    }

    fun onTrackStarted(songId: String, title: String, artist: String, durationMs: Long) {
        if (title.isBlank()) return
        val cleanArtist = artist.ifBlank { "Unknown Artist" }
        activeTrackKey = songId
        activeTrackTitle = title
        activeTrackArtist = cleanArtist
        activeTrackDurationMs = durationMs
        activeTrackStartedSec = System.currentTimeMillis() / 1000L
        activeTrackScrobbled = false

        if (!_lastFmEnabled.value && !_listenBrainzEnabled.value) return
        scope.launch {
            sendNowPlaying(title, cleanArtist, (durationMs / 1000L).toInt())
            flushOfflineQueue()
        }
    }

    fun onPlaybackProgress(positionMs: Long) {
        if (activeTrackScrobbled || activeTrackKey == null) return
        if (!_lastFmEnabled.value && !_listenBrainzEnabled.value) return
        val dur = activeTrackDurationMs
        val thresholdMs = StudioRuntimeBridge.computeScrobbleThresholdMs(dur) ?: return
        if (positionMs >= thresholdMs) {
            activeTrackScrobbled = true
            val scrobble = PendingScrobble(
                title = activeTrackTitle,
                artist = activeTrackArtist,
                album = "",
                timestampSec = activeTrackStartedSec,
                durationSec = (dur / 1000L).toInt().coerceAtLeast(1)
            )
            scope.launch {
                val ok = submitScrobble(scrobble)
                if (!ok) enqueueOffline(scrobble)
            }
        }
    }

    private fun resolveLastFmCredentials(
        fallbackApiKey: String? = prefs.getString(KEY_LFM_API_KEY, null),
        fallbackApiSecret: String? = prefs.getString(KEY_LFM_API_SECRET, null)
    ): Pair<String, String>? {
        val customKey = StudioRuntimeBridge.snapshot.lastfmCustomApiKey.trim()
        val customSecret = StudioRuntimeBridge.snapshot.lastfmCustomApiSecret.trim()
        if (customKey.isNotBlank() && customSecret.isNotBlank()) {
            return customKey to customSecret
        }
        val key = fallbackApiKey?.trim().orEmpty().ifBlank { BuildConfig.LASTFM_API_KEY.trim() }
        val secret = fallbackApiSecret?.trim().orEmpty()
        if (key.isBlank() || secret.isBlank()) return null
        return key to secret
    }

    fun loveTrack(title: String, artist: String, unlove: Boolean = false) {
        if (title.isBlank()) return
        if (!_lastFmEnabled.value || !StudioRuntimeBridge.snapshot.lastfmUseSendLikes) return
        val sk = prefs.getString(KEY_LFM_SESSION, null)
        val (key, secret) = resolveLastFmCredentials() ?: return
        if (sk.isNullOrBlank()) return
        val cleanArtist = artist.ifBlank { "Unknown Artist" }
        scope.launch {
            runCatching {
                val params = mapOf(
                    "method" to if (unlove) "track.unlove" else "track.love",
                    "artist" to cleanArtist,
                    "track" to title,
                    "api_key" to key,
                    "sk" to sk
                )
                postLastFmSigned(params, secret)
            }.onFailure {
                Log.w(TAG, "Last.fm loveTrack failed: ${it.message}")
            }
        }
    }

    suspend fun authenticateLastFm(
        username: String,
        password: String,
        apiKey: String,
        apiSecret: String
    ): Result<String> = runCatching {
        val (effectiveKey, effectiveSecret) = resolveLastFmCredentials(apiKey, apiSecret)
            ?: throw IllegalStateException("Missing Last.fm API key or secret")
        val params = mapOf(
            "method" to "auth.getMobileSession",
            "username" to username.trim(),
            "password" to password,
            "api_key" to effectiveKey
        )
        val sig = buildLastFmSignature(params, effectiveSecret)
        val form = FormBody.Builder()
            .apply {
                params.forEach { (k, v) -> add(k, v) }
                add("api_sig", sig)
                add("format", "json")
            }
            .build()
        val req = Request.Builder().url(LASTFM_API_URL).post(form).build()
        okHttpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            val json = JSONObject(body)
            val session = json.optJSONObject("session")
                ?: throw IllegalStateException(json.optString("message", "Last.fm login failed (HTTP ${resp.code})"))
            val key = session.optString("key")
            val name = session.optString("name", username.trim())
            if (key.isBlank()) throw IllegalStateException("Missing Last.fm session key")
            saveLastFmSession(name, key, effectiveKey, effectiveSecret)
            name
        }
    }

    private fun sendNowPlaying(title: String, artist: String, durationSec: Int) {
        if (_listenBrainzEnabled.value) {
            val token = prefs.getString(KEY_LB_TOKEN, null)
            if (!token.isNullOrBlank()) {
                runCatching { postListenBrainz(token, "playing_now", title, artist, null, durationSec) }
            }
        }
        if (_lastFmEnabled.value && StudioRuntimeBridge.snapshot.lastfmUseNowPlaying) {
            val sk = prefs.getString(KEY_LFM_SESSION, null)
            val creds = resolveLastFmCredentials()
            if (!sk.isNullOrBlank() && creds != null) {
                val (key, secret) = creds
                runCatching {
                    val params = mutableMapOf(
                        "method" to "track.updateNowPlaying",
                        "artist" to artist,
                        "track" to title,
                        "api_key" to key,
                        "sk" to sk
                    )
                    if (durationSec > 0) params["duration"] = durationSec.toString()
                    postLastFmSigned(params, secret)
                }
            }
        }
    }

    private fun submitScrobble(item: PendingScrobble): Boolean {
        var allOk = true
        if (_listenBrainzEnabled.value) {
            val token = prefs.getString(KEY_LB_TOKEN, null)
            if (!token.isNullOrBlank()) {
                val ok = runCatching {
                    postListenBrainz(token, "single", item.title, item.artist, item.timestampSec, item.durationSec)
                }.getOrDefault(false)
                if (!ok) allOk = false
            }
        }
        if (_lastFmEnabled.value && StudioRuntimeBridge.snapshot.lastfmUseNowPlaying) {
            val sk = prefs.getString(KEY_LFM_SESSION, null)
            val creds = resolveLastFmCredentials()
            if (!sk.isNullOrBlank() && creds != null) {
                val (key, secret) = creds
                val ok = runCatching {
                    val params = mapOf(
                        "method" to "track.scrobble",
                        "artist" to item.artist,
                        "track" to item.title,
                        "timestamp" to item.timestampSec.toString(),
                        "api_key" to key,
                        "sk" to sk
                    )
                    postLastFmSigned(params, secret)
                }.getOrDefault(false)
                if (!ok) allOk = false
            }
        }
        return allOk
    }

    private fun postListenBrainz(
        token: String,
        listenType: String,
        title: String,
        artist: String,
        listenedAtSec: Long?,
        durationSec: Int
    ): Boolean {
        val payloadObj = JSONObject().apply {
            if (listenedAtSec != null) put("listened_at", listenedAtSec)
            put("track_metadata", JSONObject().apply {
                put("artist_name", artist)
                put("track_name", title)
                put("additional_info", JSONObject().apply {
                    put("media_player", "MyPlayer")
                    if (durationSec > 0) put("duration_ms", durationSec * 1000L)
                })
            })
        }
        val body = JSONObject().apply {
            put("listen_type", listenType)
            put("payload", JSONArray().put(payloadObj))
        }.toString().toRequestBody("application/json; charset=utf-8".toMediaType())

        val req = Request.Builder()
            .url(LISTENBRAINZ_SUBMIT_URL)
            .addHeader("Authorization", "Token $token")
            .post(body)
            .build()
        return okHttpClient.newCall(req).execute().use { it.isSuccessful }
    }

    private fun postLastFmSigned(params: Map<String, String>, secret: String): Boolean {
        val sig = buildLastFmSignature(params, secret)
        val form = FormBody.Builder()
            .apply {
                params.forEach { (k, v) -> add(k, v) }
                add("api_sig", sig)
                add("format", "json")
            }
            .build()
        val req = Request.Builder().url(LASTFM_API_URL).post(form).build()
        return okHttpClient.newCall(req).execute().use { it.isSuccessful }
    }

    fun flushOfflineQueue() {
        val items = loadQueue()
        if (items.isEmpty()) return
        val remaining = mutableListOf<PendingScrobble>()
        for (item in items) {
            if (!submitScrobble(item)) {
                remaining.add(item)
            }
        }
        saveQueue(remaining)
    }

    private fun enqueueOffline(item: PendingScrobble) {
        synchronized(queueLock) {
            val current = loadQueue().toMutableList()
            current.add(item)
            val trimmed = if (current.size > MAX_QUEUE_SIZE) current.takeLast(MAX_QUEUE_SIZE) else current
            saveQueue(trimmed)
        }
    }

    private fun loadQueue(): List<PendingScrobble> = synchronized(queueLock) {
        if (!queueFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(queueFile.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                PendingScrobble(
                    title = o.optString("title"),
                    artist = o.optString("artist"),
                    album = o.optString("album"),
                    timestampSec = o.optLong("ts"),
                    durationSec = o.optInt("dur", 180)
                )
            }
        }.getOrElse {
            Log.w(TAG, "Failed to read scrobble queue: ${it.message}")
            emptyList()
        }
    }

    private fun saveQueue(items: List<PendingScrobble>) = synchronized(queueLock) {
        runCatching {
            val arr = JSONArray()
            for (item in items) {
                arr.put(JSONObject().apply {
                    put("title", item.title)
                    put("artist", item.artist)
                    put("album", item.album)
                    put("ts", item.timestampSec)
                    put("dur", item.durationSec)
                })
            }
            queueFile.writeText(arr.toString())
        }
        _pendingQueueCount.value = items.size
    }

    companion object {
        private const val TAG = "ScrobbleManager"
        private const val PREFS_NAME = "myplayer_scrobbling"
        private const val KEY_LFM_ENABLED = "lastfm_enabled"
        private const val KEY_LFM_USER = "lastfm_username"
        private const val KEY_LFM_SESSION = "lastfm_session_key"
        private const val KEY_LFM_API_KEY = "lastfm_api_key"
        private const val KEY_LFM_API_SECRET = "lastfm_api_secret"
        private const val KEY_LB_ENABLED = "listenbrainz_enabled"
        private const val KEY_LB_TOKEN = "listenbrainz_token"
        private const val LASTFM_API_URL = "https://ws.audioscrobbler.com/2.0/"
        private const val LISTENBRAINZ_SUBMIT_URL = "https://api.listenbrainz.org/1/submit-listens"
        private const val MAX_QUEUE_SIZE = 500

        fun buildLastFmSignature(params: Map<String, String>, secret: String): String {
            val sorted = TreeMap(params)
            val sb = StringBuilder()
            for ((k, v) in sorted) {
                if (k == "format" || k == "callback") continue
                sb.append(k).append(v)
            }
            sb.append(secret)
            val digest = MessageDigest.getInstance("MD5").digest(sb.toString().toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
