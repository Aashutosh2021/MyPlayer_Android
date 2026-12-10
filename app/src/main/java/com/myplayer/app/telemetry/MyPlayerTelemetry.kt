package com.myplayer.app.telemetry

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import com.myplayer.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Self-hosted Crash & Non-Fatal Telemetry + User Registry client for MyPlayer.
 * Posts directly to your Vercel + Neon PostgreSQL backend with zero third-party SDK lock-in:
 * - Captures fatal uncaught crashes synchronously to disk and flushes on next launch.
 * - Captures non-fatal exceptions via [recordException] with exact file:line, device model,
 *   Android version, active screen, and user email.
 * - Registers unique installs and onboarding emails via [registerUser].
 */
object MyPlayerTelemetry {

    private const val TAG = "MyPlayerTelemetry"
    private const val PREFS_NAME = "myplayer_telemetry_prefs"
    private const val KEY_INSTALL_ID = "install_id"
    private const val KEY_USER_EMAIL = "user_email"
    private const val KEY_USER_NAME = "user_name"
    private const val PENDING_FILE_NAME = "pending_telemetry_logs.jsonl"
    private const val MAX_PENDING_LOGS = 50
    private const val DEDUPE_WINDOW_MS = 15_000L

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.%-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val initialized = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recentFingerprints = ConcurrentHashMap<String, Long>()
    private val fileLock = Any()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var activeScreen: String = "Launch"

    @Volatile
    private var cachedInstallId: String = ""

    @Volatile
    private var cachedUserEmail: String? = null

    private val _userEmail = MutableStateFlow<String?>(null)
    val userEmail: StateFlow<String?> = _userEmail.asStateFlow()

    @Volatile
    private var cachedUserName: String? = null

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private fun baseUrl(): String =
        BuildConfig.TELEMETRY_BASE_URL.trim().trimEnd('/')

    private fun apiKey(): String =
        BuildConfig.TELEMETRY_API_KEY.trim()

    private fun isConfigured(): Boolean {
        val url = baseUrl()
        return url.startsWith("https://") && !url.contains("your-myplayer-telemetry")
    }

    /**
     * Call once from [com.myplayer.app.MyPlayerApplication.onCreate].
     */
    fun init(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val ctx = context.applicationContext
        appContext = ctx
        val sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp

        val existingId = sp.getString(KEY_INSTALL_ID, null)
        cachedInstallId = if (!existingId.isNullOrBlank()) {
            existingId
        } else {
            UUID.randomUUID().toString().also {
                sp.edit().putString(KEY_INSTALL_ID, it).apply()
            }
        }
        cachedUserEmail = sp.getString(KEY_USER_EMAIL, null)
        _userEmail.value = cachedUserEmail
        cachedUserName = sp.getString(KEY_USER_NAME, null)

        installUncaughtCrashHandler()

        scope.launch {
            flushPendingLogs()
            syncUserToBackend(cachedUserName, cachedUserEmail)
        }
    }

    fun setActiveScreen(screenName: String?) {
        val cleaned = screenName?.trim().orEmpty()
        if (cleaned.isNotEmpty()) {
            activeScreen = cleaned
        }
    }

    fun getSavedUserEmail(): String? = cachedUserEmail

    fun hasSavedUserEmail(): Boolean = !cachedUserEmail.isNullOrBlank()

    fun isValidEmail(email: String?): Boolean {
        val trimmed = email?.trim().orEmpty()
        return trimmed.isNotEmpty() && EMAIL_REGEX.matches(trimmed)
    }

    /**
     * Persists the user's onboarding name & email locally and syncs to Neon `app_users`.
     */
    fun registerUser(name: String?, email: String?) {
        val cleanName = name?.trim()?.takeIf { it.isNotEmpty() }
        val cleanEmail = email?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

        if (cleanName != null) cachedUserName = cleanName
        if (cleanEmail != null) {
            cachedUserEmail = cleanEmail
            _userEmail.value = cleanEmail
        }

        prefs?.edit()?.apply {
            if (cleanName != null) putString(KEY_USER_NAME, cleanName)
            if (cleanEmail != null) putString(KEY_USER_EMAIL, cleanEmail)
            apply()
        }

        scope.launch {
            syncUserToBackend(cachedUserName, cachedUserEmail)
        }
    }

    /**
     * Records a non-fatal exception with exact file/line, device info, Android version,
     * and active screen — direct replacement for FirebaseCrashlytics.recordException(e).
     */
    fun recordException(
        throwable: Throwable,
        tag: String = "App",
        extra: Map<String, String> = emptyMap()
    ) {
        runCatching {
            val payload = buildLogPayload(
                throwable = throwable,
                isFatal = false,
                tag = tag,
                extra = extra
            )
            val fp = "${payload.optString("error_type")}:${payload.optString("source_file")}:${payload.optInt("line_number")}"
            val now = System.currentTimeMillis()
            val prev = recentFingerprints[fp]
            if (prev != null && now - prev < DEDUPE_WINDOW_MS) {
                return
            }
            recentFingerprints[fp] = now
            if (recentFingerprints.size > 100) {
                recentFingerprints.clear()
            }

            scope.launch {
                val sent = postLogsBatch(listOf(payload))
                if (!sent) {
                    appendPendingLog(payload)
                }
            }
        }
    }

    /**
     * Records a custom non-fatal diagnostic error event without needing a caught Throwable.
     */
    fun recordMessage(
        tag: String,
        message: String,
        extra: Map<String, String> = emptyMap()
    ) {
        recordException(
            throwable = RuntimeException(message),
            tag = tag,
            extra = extra
        )
    }

    private fun installUncaughtCrashHandler() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val payload = buildLogPayload(
                    throwable = throwable,
                    isFatal = true,
                    tag = "UncaughtCrash:${thread.name}",
                    extra = mapOf("thread" to thread.name)
                )
                // Write synchronously to disk so the crash is guaranteed to survive process death
                // and upload on the very next app launch.
                appendPendingLog(payload)
            } catch (_: Throwable) {
                // Never interfere with default crash handling
            } finally {
                defaultHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    private fun extractSourceLocation(throwable: Throwable): Pair<String?, Int?> {
        val frames = throwable.stackTrace ?: return null to null
        val appFrame = frames.firstOrNull { frame ->
            frame.className.startsWith("com.myplayer.app") &&
                !frame.className.startsWith("com.myplayer.app.telemetry")
        } ?: frames.firstOrNull()
        return appFrame?.fileName to appFrame?.lineNumber?.takeIf { it > 0 }
    }

    private fun buildLogPayload(
        throwable: Throwable,
        isFatal: Boolean,
        tag: String,
        extra: Map<String, String>
    ): JSONObject {
        val (sourceFile, lineNumber) = extractSourceLocation(throwable)
        val extraObj = JSONObject()
        extra.forEach { (k, v) -> extraObj.put(k, v) }

        return JSONObject().apply {
            put("is_fatal", isFatal)
            put("error_type", throwable.javaClass.name)
            put("message", throwable.message ?: throwable.localizedMessage ?: "")
            put("stack_trace", throwable.stackTraceToString().take(15_000))
            if (sourceFile != null) put("source_file", sourceFile)
            if (lineNumber != null) put("line_number", lineNumber)
            put("active_screen", activeScreen)
            put("tag", tag)
            if (!cachedUserEmail.isNullOrBlank()) put("user_email", cachedUserEmail)
            put("install_id", cachedInstallId)
            put("app_version", BuildConfig.VERSION_NAME)
            put("version_code", BuildConfig.VERSION_CODE)
            put("android_version", Build.VERSION.RELEASE ?: "unknown")
            put("api_level", Build.VERSION.SDK_INT)
            put("device_manufacturer", Build.MANUFACTURER ?: "unknown")
            put("device_model", Build.MODEL ?: "unknown")
            put("extra", extraObj)
        }
    }

    private fun pendingFile(): File? = appContext?.let { File(it.filesDir, PENDING_FILE_NAME) }

    private fun appendPendingLog(payload: JSONObject) {
        val file = pendingFile() ?: return
        synchronized(fileLock) {
            runCatching {
                val existingLines = if (file.exists()) file.readLines() else emptyList()
                val trimmed = (existingLines + payload.toString()).takeLast(MAX_PENDING_LOGS)
                file.writeText(trimmed.joinToString("\n") + "\n")
            }
        }
    }

    private fun flushPendingLogs() {
        if (!isConfigured()) return
        val file = pendingFile() ?: return
        val payloads = synchronized(fileLock) {
            if (!file.exists()) return
            val lines = file.readLines().filter { it.isNotBlank() }
            if (lines.isEmpty()) return
            lines.mapNotNull { line -> runCatching { JSONObject(line) }.getOrNull() }
        }
        if (payloads.isEmpty()) return

        if (postLogsBatch(payloads)) {
            synchronized(fileLock) {
                runCatching { file.delete() }
            }
        }
    }

    private fun postLogsBatch(payloads: List<JSONObject>): Boolean {
        if (!isConfigured() || payloads.isEmpty()) return false
        return runCatching {
            val wrapper = JSONObject().apply {
                val arr = JSONArray()
                payloads.forEach { arr.put(it) }
                put("logs", arr)
            }
            val request = Request.Builder()
                .url("${baseUrl()}/api/logs")
                .addHeader("Content-Type", "application/json")
                .apply {
                    val key = apiKey()
                    if (key.isNotEmpty()) addHeader("X-API-Key", key)
                }
                .post(wrapper.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(request).execute().use { resp ->
                resp.isSuccessful
            }
        }.getOrElse { e ->
            if (BuildConfig.DEBUG) Log.d(TAG, "Telemetry upload deferred: ${e.message}")
            false
        }
    }

    private fun syncUserToBackend(name: String?, email: String?) {
        if (!isConfigured() || cachedInstallId.isBlank()) return
        runCatching {
            val body = JSONObject().apply {
                put("install_id", cachedInstallId)
                if (!email.isNullOrBlank()) put("email", email)
                if (!name.isNullOrBlank()) put("user_name", name)
                put("app_version", BuildConfig.VERSION_NAME)
                put("version_code", BuildConfig.VERSION_CODE)
                put("android_version", Build.VERSION.RELEASE ?: "unknown")
                put("api_level", Build.VERSION.SDK_INT)
                put("device_manufacturer", Build.MANUFACTURER ?: "unknown")
                put("device_model", Build.MODEL ?: "unknown")
            }
            val request = Request.Builder()
                .url("${baseUrl()}/api/users")
                .addHeader("Content-Type", "application/json")
                .apply {
                    val key = apiKey()
                    if (key.isNotEmpty()) addHeader("X-API-Key", key)
                }
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(request).execute().use { /* fire-and-forget */ }
        }
    }
}
