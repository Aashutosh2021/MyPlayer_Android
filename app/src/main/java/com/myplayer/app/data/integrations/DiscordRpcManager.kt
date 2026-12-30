package com.myplayer.app.data.integrations

import android.content.Context
import android.util.Log
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight Discord Gateway Rich Presence (RPC) client for MyPlayer.
 * Displays live "Listening to [Song] by [Artist] on MyPlayer" status on Discord.
 */
@Singleton
class DiscordRpcManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _hasToken = MutableStateFlow(!prefs.getString(KEY_TOKEN, "").isNullOrBlank())
    val hasToken: StateFlow<Boolean> = _hasToken.asStateFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    @Volatile private var webSocket: WebSocket? = null
    @Volatile private var heartbeatJob: Job? = null
    @Volatile private var lastSeq: Int? = null
    @Volatile private var lastPresencePayload: String? = null

    fun setEnabled(isEnabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, isEnabled).apply()
        _enabled.value = isEnabled
        if (!isEnabled) {
            disconnect()
        } else if (_hasToken.value) {
            ensureConnected()
        }
    }

    fun saveToken(token: String) {
        val cleaned = token.trim().removeSurrounding("\"")
        prefs.edit().putString(KEY_TOKEN, cleaned).apply()
        _hasToken.value = cleaned.isNotBlank()
        if (cleaned.isNotBlank() && _enabled.value) {
            disconnect()
            ensureConnected()
        } else if (cleaned.isBlank()) {
            disconnect()
        }
    }

    fun clearToken() {
        prefs.edit().remove(KEY_TOKEN).putBoolean(KEY_ENABLED, false).apply()
        _hasToken.value = false
        _enabled.value = false
        disconnect()
    }

    fun updatePlaying(
        title: String,
        artist: String,
        durationMs: Long,
        positionMs: Long = 0L,
        album: String = "",
        songId: String = ""
    ) {
        if (!_enabled.value || !_hasToken.value || title.isBlank()) return
        val s = StudioRuntimeBridge.snapshot
        val now = System.currentTimeMillis()
        val startTs = (now - positionMs.coerceAtLeast(0L)).coerceAtLeast(0L)
        val endTs = if (durationMs > 0L) startTs + durationMs else null

        val safeArtist = artist.ifBlank { "Unknown Artist" }
        val safeAlbum = album.ifBlank { safeArtist }
        val activityName = if (s.discordAdvancedMode) {
            s.discordActivityName.trim().ifBlank { "MyPlayer" }
        } else {
            "MyPlayer"
        }
        val activityType = if (s.discordAdvancedMode) {
            s.discordActivityType.trim().toIntOrNull()?.coerceIn(0, 5) ?: 2
        } else {
            2
        }
        val details = if (s.discordAdvancedMode) {
            applyTemplate(s.discordDetailsTemplate.ifBlank { "{song.name}" }, title, safeArtist, safeAlbum, songId)
        } else {
            title
        }
        val state = if (s.discordAdvancedMode) {
            applyTemplate(s.discordStateTemplate.ifBlank { "{artist.name}" }, title, safeArtist, safeAlbum, songId)
        } else {
            "by $safeArtist"
        }
        val userStatus = resolveUserStatus(s.discordUserStatus)

        val activity = JSONObject().apply {
            put("name", activityName.take(128))
            put("type", activityType)
            put("details", details.take(128))
            put("state", state.take(128))
            if (endTs != null) {
                put("timestamps", JSONObject().apply {
                    put("start", startTs)
                    put("end", endTs)
                })
            }
            if (s.discordAdvancedMode) {
                val labels = JSONArray()
                val urls = JSONArray()
                if (s.discordButton1Enabled) {
                    val label = applyTemplate(s.discordButton1Label, title, safeArtist, safeAlbum, songId).trim()
                    val url = applyTemplate(s.discordButton1Url, title, safeArtist, safeAlbum, songId).trim()
                    if (label.isNotEmpty() && isValidHttpUrl(url)) {
                        labels.put(label.take(32))
                        urls.put(url)
                    }
                }
                if (s.discordButton2Enabled) {
                    val label = applyTemplate(s.discordButton2Label, title, safeArtist, safeAlbum, songId).trim()
                    val url = applyTemplate(s.discordButton2Url, title, safeArtist, safeAlbum, songId).trim()
                    if (label.isNotEmpty() && isValidHttpUrl(url)) {
                        labels.put(label.take(32))
                        urls.put(url)
                    }
                }
                if (labels.length() > 0) {
                    put("buttons", labels)
                    put("metadata", JSONObject().put("button_urls", urls))
                }
            }
        }
        val payload = JSONObject().apply {
            put("op", 3)
            put("d", JSONObject().apply {
                put("since", JSONObject.NULL)
                put("activities", JSONArray().put(activity))
                put("status", userStatus)
                put("afk", false)
            })
        }.toString()

        lastPresencePayload = payload
        val ws = webSocket
        if (ws != null && _connected.value) {
            ws.send(payload)
        } else {
            ensureConnected()
        }
    }

    fun clearPresence() {
        lastPresencePayload = null
        val ws = webSocket ?: return
        if (!_connected.value) return
        val clearPayload = JSONObject().apply {
            put("op", 3)
            put("d", JSONObject().apply {
                put("since", JSONObject.NULL)
                put("activities", JSONArray())
                put("status", resolveUserStatus(StudioRuntimeBridge.snapshot.discordUserStatus))
                put("afk", false)
            })
        }.toString()
        runCatching { ws.send(clearPayload) }
    }

    private fun applyTemplate(
        template: String,
        title: String,
        artist: String,
        album: String,
        songId: String
    ): String = template
        .replace("{song.name}", title)
        .replace("{artist.name}", artist)
        .replace("{album.name}", album)
        .replace("{song.id}", songId)

    private fun resolveUserStatus(raw: String): String {
        val normalized = raw.trim().lowercase()
        return if (normalized in VALID_STATUSES) normalized else "online"
    }

    private fun isValidHttpUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

    private fun ensureConnected() {
        val token = prefs.getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() } ?: return
        if (webSocket != null) return
        val req = Request.Builder().url(GATEWAY_URL).build()
        webSocket = okHttpClient.newWebSocket(req, object : WebSocketListener() {
            override fun onMessage(ws: WebSocket, text: String) {
                runCatching {
                    val json = JSONObject(text)
                    if (!json.isNull("s")) lastSeq = json.optInt("s")
                    when (json.optInt("op", -1)) {
                        10 -> {
                            val intervalMs = json.optJSONObject("d")?.optLong("heartbeat_interval", 41250L) ?: 41250L
                            startHeartbeat(ws, intervalMs)
                            sendIdentify(ws, token)
                        }
                        0 -> {
                            if (json.optString("t") == "READY") {
                                _connected.value = true
                                lastPresencePayload?.let { ws.send(it) }
                            }
                        }
                    }
                }.onFailure { Log.w(TAG, "Discord gateway parse error: ${it.message}") }
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                cleanupSocket()
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                Log.w(TAG, "Discord RPC socket error: ${t.message}")
                cleanupSocket()
            }
        })
    }

    private fun startHeartbeat(ws: WebSocket, intervalMs: Long) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive) {
                delay(intervalMs.coerceAtLeast(10_000L))
                val hb = JSONObject().apply {
                    put("op", 1)
                    put("d", lastSeq ?: JSONObject.NULL)
                }.toString()
                if (!ws.send(hb)) break
            }
        }
    }

    private fun sendIdentify(ws: WebSocket, token: String) {
        val identify = JSONObject().apply {
            put("op", 2)
            put("d", JSONObject().apply {
                put("token", token)
                put("properties", JSONObject().apply {
                    put("os", "Android")
                    put("browser", "MyPlayer")
                    put("device", "MyPlayer")
                })
                put("intents", 0)
            })
        }.toString()
        ws.send(identify)
    }

    private fun cleanupSocket() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        webSocket = null
        _connected.value = false
    }

    fun disconnect() {
        clearPresence()
        runCatching { webSocket?.close(1000, "User disabled") }
        cleanupSocket()
    }

    companion object {
        private const val TAG = "DiscordRpcManager"
        private const val PREFS_NAME = "myplayer_discord_rpc"
        private const val KEY_ENABLED = "discord_rpc_enabled"
        private const val KEY_TOKEN = "discord_rpc_token"
        private const val GATEWAY_URL = "wss://gateway.discord.gg/?v=10&encoding=json"
        private val VALID_STATUSES = setOf("online", "idle", "dnd", "invisible")
    }
}
