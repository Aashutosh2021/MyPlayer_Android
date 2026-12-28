package com.myplayer.app.data.lyrics

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * Port of the modern Studio BetterLyricsClient for the Better Lyrics aggregator API
 * (`lyrics.api.dacubeking.com`), using OkHttp + `org.json` + Android WebView + SharedPreferences.
 *
 * The API streams results from Musixmatch, Better Lyrics, BiniLyrics, Portato/Legato, and LRCLib
 * over SSE (`POST /v2/lyrics`), authenticated with a short-lived JWT obtained from the API's own
 * `/challenge` page and exchanged at `/verify-turnstile`.
 */
object BetterLyricsV2Client {
    private const val TAG = "BetterLyricsV2Client"
    private const val API_BASE = "https://lyrics.api.dacubeking.com/"
    private const val CHALLENGE_URL = API_BASE + "challenge"
    private const val VERIFY_TURNSTILE_URL = API_BASE + "verify-turnstile"
    private const val LYRICS_V2_URL = API_BASE + "v2/lyrics"

    private const val PREFS_NAME = "better_lyrics_v2_prefs"
    private const val KEY_JWT = "better_lyrics_jwt"
    private const val JS_BRIDGE_NAME = "MyPlayerBridge"

    private const val SOLVE_TIMEOUT_MS = 45_000L
    private const val STREAM_BUDGET_MS = 10_000L
    private const val SOLVE_BACKOFF_MS = 120_000L
    private const val EXPIRY_LEEWAY_SECONDS = 60L
    private const val MIN_PLAIN_LYRICS_LENGTH = 40

    private val JSON_MEDIA_TYPE = "application/json".toMediaType()
    private val LRC_TIME_REGEX = Regex("""\[\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?\]""")
    private val PAXSENIX_AGENT_LINE_REGEX = Regex("""\[\d{1,2}:\d{2}\.\d{2,3}\]v\d+:\s*.*""")
    private val PAXSENIX_BG_LINE_REGEX = Regex("""^\[bg:\s*.*\]$""")

    private val PRIORITY_ORDER = listOf(
        "rich:musixmatch",
        "sync:musixmatch",
        "sync:blyrics",
        "sync:binimum",
        "sync:portato",
        "sync:legato",
        "sync:lrclib",
    )

    private val jwtMutex = Mutex()

    @Volatile
    private var lastSolveFailureAt = 0L

    private val defaultHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Returns true if a non-expired JWT is currently cached in SharedPreferences. */
    fun hasValidJwt(context: Context): Boolean = getCachedJwt(context) != null

    /** Clears the cached JWT from SharedPreferences. */
    fun clearJwt(context: Context) {
        prefs(context).edit().remove(KEY_JWT).apply()
    }

    /**
     * Optional warm-up helper that checks the cached JWT and, if missing/expired, runs the API's
     * `/challenge` Turnstile page in a hidden WebView and exchanges the token at `/verify-turnstile`.
     * Gracefully returns `null` when WebView is unavailable, verification fails, or backoff is active.
     */
    suspend fun warmUp(
        context: Context,
        okHttpClient: OkHttpClient = defaultHttp,
    ): String? = getOrSolveJwt(context, okHttpClient)

    /**
     * Fetch lyrics for the exact YouTube video id from `POST /v2/lyrics` over SSE.
     *
     * By default this uses only an already-cached JWT and returns `null` immediately if none is
     * cached yet (call [warmUp] first or pass `solveIfMissing = true` to trigger WebView solving).
     */
    suspend fun getLyrics(
        context: Context,
        videoId: String,
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
        okHttpClient: OkHttpClient = defaultHttp,
        solveIfMissing: Boolean = false,
    ): String? = withContext(Dispatchers.IO) {
        val jwt = if (solveIfMissing) {
            getOrSolveJwt(context, okHttpClient)
        } else {
            getCachedJwt(context)
        } ?: return@withContext null

        val form = FormBody.Builder()
            .add("videoId", videoId)
            .add("song", title)
            .add("artist", artist)
            .apply {
                if (duration > 0) add("duration", duration.toString())
                if (!album.isNullOrBlank()) add("album", album)
            }
            .add("alwaysFetchMetadata", "false")
            .add("token", jwt)
            .build()

        val request = Request.Builder()
            .url(LYRICS_V2_URL)
            .post(form)
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (response.code == 401 || response.code == 403) {
                    Log.w(TAG, "JWT rejected (${response.code}); clearing cached token")
                    clearJwt(context)
                    return@withContext null
                }
                if (!response.isSuccessful) {
                    Log.w(TAG, "v2/lyrics failed: ${response.code}")
                    return@withContext null
                }
                val source = response.body?.source() ?: return@withContext null

                // SSE parsing: "event: provider" + "data: {...}" blocks, blank-line separated.
                val results = LinkedHashMap<String, String>()
                var event = ""
                val data = StringBuilder()
                val deadline = System.currentTimeMillis() + STREAM_BUDGET_MS

                fun JSONObject.lyricsField(key: String): String? {
                    if (!has(key) || isNull(key)) return null
                    return optString(key).takeIf { it.isNotBlank() && it != "null" }
                }

                fun flushBlock() {
                    val payload = data.toString()
                    data.setLength(0)
                    if (payload.isBlank() || payload == "[DONE]") return
                    if (event != "provider") return
                    try {
                        val json = JSONObject(payload)
                        val provider = json.optString("provider")
                        val res = json.optJSONObject("results") ?: return
                        res.lyricsField("wordByWord")?.let { results["rich:$provider"] = it }
                        res.lyricsField("synced")?.let { results["sync:$provider"] = it }
                        res.lyricsField("plainLyrics")?.let { results["plain:$provider"] = it }
                        res.lyricsField("plain")?.let { results["plain:$provider"] = it }
                    } catch (e: Exception) {
                        Log.w(TAG, "Bad SSE payload: ${e.message}")
                    }
                }

                while (!source.exhausted() && System.currentTimeMillis() < deadline) {
                    val line = source.readUtf8Line() ?: break
                    when {
                        line.startsWith("event:") -> event = line.substringAfter(':').trim()
                        line.startsWith("data:") -> data.append(line.substringAfter(':').trim())
                        line.isBlank() -> {
                            flushBlock()
                            // Musixmatch word-synced is the best possible — stop early.
                            if (results.containsKey("rich:musixmatch")) break
                            event = ""
                        }
                    }
                }
                flushBlock()

                if (results.isNotEmpty()) {
                    Log.i(TAG, "Stream results: ${results.keys.joinToString()}")
                }
                pickBest(results)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Stream error: ${e.message}")
            null
        }
    }

    internal fun pickBest(results: Map<String, String>): String? {
        for (key in PRIORITY_ORDER) {
            results[key]?.let { if (parsesSynced(it)) return it }
        }
        results.entries
            .firstOrNull { it.key.startsWith("sync:") && parsesSynced(it.value) }
            ?.let { return it.value }
        return results.entries
            .firstOrNull { it.key.startsWith("plain:") && it.value.length > MIN_PLAIN_LYRICS_LENGTH }
            ?.value
    }

    internal fun parsesSynced(lyrics: String): Boolean {
        if (lyrics.isBlank()) return false
        return lyrics.lineSequence().any { rawLine ->
            val line = rawLine.trim()
            LRC_TIME_REGEX.containsMatchIn(line) ||
                PAXSENIX_AGENT_LINE_REGEX.matches(line) ||
                PAXSENIX_BG_LINE_REGEX.matches(line)
        }
    }

    /* ---------------- JWT management ---------------- */

    private fun getCachedJwt(context: Context): String? {
        val cached = try {
            prefs(context).getString(KEY_JWT, null)
        } catch (e: Exception) {
            Log.w(TAG, "SharedPreferences read error: ${e.message}")
            return null
        }
        return cached?.takeIf { !isJwtExpired(it) }
    }

    private suspend fun getOrSolveJwt(
        context: Context,
        okHttpClient: OkHttpClient,
    ): String? = jwtMutex.withLock {
        getCachedJwt(context)?.let { return@withLock it }

        val elapsedSinceFailure = System.currentTimeMillis() - lastSolveFailureAt
        if (lastSolveFailureAt > 0L && elapsedSinceFailure in 0 until SOLVE_BACKOFF_MS) {
            return@withLock null
        }

        val turnstileToken = solveTurnstile(context)
        if (turnstileToken == null) {
            lastSolveFailureAt = System.currentTimeMillis()
            return@withLock null
        }

        val jwt = withContext(Dispatchers.IO) {
            exchangeToken(turnstileToken, okHttpClient)
        }
        if (jwt == null) {
            lastSolveFailureAt = System.currentTimeMillis()
            return@withLock null
        }

        try {
            prefs(context).edit().putString(KEY_JWT, jwt).apply()
            lastSolveFailureAt = 0L
            Log.i(TAG, "Obtained fresh JWT")
        } catch (e: Exception) {
            Log.w(TAG, "SharedPreferences write error: ${e.message}")
        }
        jwt
    }

    internal fun isJwtExpired(token: String): Boolean {
        return try {
            val parts = token.split('.')
            if (parts.size < 2) return true
            val decoded = String(
                Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP),
                Charsets.UTF_8,
            )
            val exp = JSONObject(decoded).optLong("exp", 0L)
            exp <= 0L || System.currentTimeMillis() / 1000L > exp - EXPIRY_LEEWAY_SECONDS
        } catch (_: Exception) {
            true
        }
    }

    private fun exchangeToken(
        turnstileToken: String,
        okHttpClient: OkHttpClient,
    ): String? =
        try {
            val body = JSONObject()
                .put("token", turnstileToken)
                .toString()
                .toRequestBody(JSON_MEDIA_TYPE)
            val request = Request.Builder()
                .url(VERIFY_TURNSTILE_URL)
                .post(body)
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "verify-turnstile failed: ${response.code}")
                    null
                } else {
                    val raw = response.body?.string().orEmpty()
                    JSONObject(raw).optString("jwt").takeIf { it.isNotBlank() && it != "null" }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "verify-turnstile error: ${e.message}")
            null
        }

    /**
     * Loads the API's own `/challenge` page in a hidden WebView and forwards the
     * `{type: "turnstile-token", token}` `postMessage` payload back through the JS bridge.
     * Gracefully returns `null` if WebView is unavailable on the device.
     */
    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun solveTurnstile(context: Context): String? = try {
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                val resumed = AtomicBoolean(false)
                var webView: WebView? = null
                val handler = Handler(Looper.getMainLooper())
                lateinit var timeoutRunnable: Runnable

                fun finish(token: String?) {
                    if (resumed.compareAndSet(false, true)) {
                        handler.removeCallbacks(timeoutRunnable)
                        handler.post {
                            try {
                                webView?.stopLoading()
                                webView?.removeJavascriptInterface(JS_BRIDGE_NAME)
                                webView?.destroy()
                            } catch (_: Throwable) {
                            }
                            webView = null
                        }
                        if (cont.isActive) {
                            cont.resume(token)
                        }
                    }
                }

                timeoutRunnable = Runnable {
                    Log.w(TAG, "Turnstile solve timed out")
                    finish(null)
                }

                try {
                    val wv = WebView(context.applicationContext)
                    webView = wv
                    wv.settings.javaScriptEnabled = true
                    wv.settings.domStorageEnabled = true
                    wv.settings.allowFileAccess = false
                    wv.settings.allowContentAccess = false
                    wv.addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun onMessage(raw: String) {
                                try {
                                    val json = JSONObject(raw)
                                    when (json.optString("type")) {
                                        "turnstile-token" -> {
                                            Log.i(TAG, "Turnstile solved")
                                            finish(
                                                json.optString("token")
                                                    .takeIf { it.isNotBlank() && it != "null" },
                                            )
                                        }
                                        "turnstile-error", "turnstile-timeout" -> {
                                            Log.w(TAG, "Turnstile failed: ${json.optString("error")}")
                                            finish(null)
                                        }
                                    }
                                } catch (_: Exception) {
                                }
                            }
                        },
                        JS_BRIDGE_NAME,
                    )
                    wv.webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            view?.evaluateJavascript(
                                """
                                window.addEventListener('message', function(e) {
                                    try { $JS_BRIDGE_NAME.onMessage(JSON.stringify(e.data)); } catch (err) {}
                                });
                                """.trimIndent(),
                                null,
                            )
                        }
                    }
                    wv.loadUrl(CHALLENGE_URL)
                    handler.postDelayed(timeoutRunnable, SOLVE_TIMEOUT_MS)
                    cont.invokeOnCancellation { finish(null) }
                } catch (t: Throwable) {
                    Log.w(TAG, "WebView unavailable or error: ${t.message}")
                    finish(null)
                }
            }
        }
    } catch (t: Throwable) {
        Log.w(TAG, "Turnstile solver failed: ${t.message}")
        null
    }
}
