package com.myplayer.app.telemetry

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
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
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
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
 * - Uses a deterministic SHA-256 hash of [Settings.Secure.ANDROID_ID] as the install ID so
 *   the same device is never counted twice across reinstalls or Clear Data.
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
    private const val INVALID_ANDROID_ID = "9774d56d682e549c"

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

    internal fun isValidEndpointUrl(url: String): Boolean {
        val cleaned = url.trim().trimEnd('/')
        return cleaned.startsWith("https://") && !cleaned.contains("your-myplayer-telemetry")
    }

    private fun isConfigured(): Boolean = isValidEndpointUrl(baseUrl())

    /**
     * Derives a stable, privacy-safe device ID from Settings.Secure.ANDROID_ID (SHA-256 hashed).
     * Persists across uninstall/reinstall and Clear Data on Android 8+ (minSdk 28), preventing
     * the same physical device from being counted twice in Neon `app_users`.
     */
    private fun resolveStableDeviceId(context: Context, sp: SharedPreferences): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)?.trim()
        }.getOrNull()

        if (!androidId.isNullOrBlank() && !androidId.equals(INVALID_ANDROID_ID, ignoreCase = true)) {
            val hashed = runCatching {
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest("myplayer_device_v1:$androidId".toByteArray(Charsets.UTF_8))
                "and_" + digest.joinToString("") { "%02x".format(it) }.take(32)
            }.getOrNull()
            if (!hashed.isNullOrBlank()) {
                if (sp.getString(KEY_INSTALL_ID, null) != hashed) {
                    sp.edit().putString(KEY_INSTALL_ID, hashed).apply()
                }
                return hashed
            }
        }

        val existingId = sp.getString(KEY_INSTALL_ID, null)
        return if (!existingId.isNullOrBlank()) {
            existingId
        } else {
            UUID.randomUUID().toString().also {
                sp.edit().putString(KEY_INSTALL_ID, it).apply()
            }
        }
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

        cachedInstallId = resolveStableDeviceId(ctx, sp)
        cachedUserEmail = sp.getString(KEY_USER_EMAIL, null)
            ?.trim()
            ?.lowercase()
            ?.takeIf { isValidEmail(it) }
        _userEmail.value = cachedUserEmail
        cachedUserName = sp.getString(KEY_USER_NAME, null)

        if (apiKey().isEmpty()) {
            Log.w(TAG, "TELEMETRY_API_KEY is blank; /api/logs and /api/users require X-API-Key header.")
        }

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

    fun hasSavedUserEmail(): Boolean = isValidEmail(cachedUserEmail)

    fun isValidEmail(email: String?): Boolean {
        val trimmed = email?.trim().orEmpty()
        return trimmed.isNotEmpty() && EMAIL_REGEX.matches(trimmed)
    }

    /**
     * Persists the user's onboarding name & valid email locally and syncs to Neon `app_users`.
     */
    fun registerUser(name: String?, email: String?) {
        val cleanName = name?.trim()?.takeIf { it.isNotEmpty() }
        val cleanEmail = email?.trim()?.lowercase()?.takeIf { isValidEmail(it) }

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

        if (initialized.get() && appContext != null) {
            scope.launch {
                syncUserToBackend(cachedUserName, cachedUserEmail)
            }
        }
    }

    /**
     * Records a non-fatal exception with exact file/line, device info, Android version,
     * and active screen — direct replacement for FirebaseCrashlytics.recordException(e).
     */
    /**
     * Returns true if the device currently reports a validated internet-capable network.
     * Defaults to true if ConnectivityManager cannot be queried (e.g. unit tests).
     */
    fun isDeviceOnline(): Boolean {
        val ctx = appContext ?: return true
        return runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching true
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrDefault(true)
    }

    internal fun isTransientNetworkError(throwable: Throwable): Boolean {
        var curr: Throwable? = throwable
        var depth = 0
        while (curr != null && depth < 6) {
            if (curr is UnknownHostException ||
                curr is ConnectException ||
                curr is SocketTimeoutException ||
                curr is SocketException ||
                curr is NoRouteToHostException ||
                curr is InterruptedIOException
            ) {
                return true
            }
            curr = curr.cause
            depth++
        }
        return false
    }

    fun recordException(
        throwable: Throwable,
        tag: String = "App",
        extra: Map<String, String> = emptyMap()
    ) {
        if (throwable is kotlinx.coroutines.CancellationException) return
        // Skip local JVM unit tests where init(context) was never called (avoids `unknown unknown` / API 0 noise).
        if (!initialized.get() || appContext == null) return
        // Do not flood telemetry with expected user-offline / mobile-handoff network drops.
        if (isTransientNetworkError(throwable)) return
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
            if (isValidEmail(cachedUserEmail)) put("user_email", cachedUserEmail)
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
        appendPendingLineInternal(file, payload.toString())
    }

    internal fun appendPendingLineInternal(file: File, line: String) {
        if (line.isBlank()) return
        synchronized(fileLock) {
            runCatching {
                val existingLines = if (file.exists()) {
                    file.readLines().filter { it.isNotBlank() }
                } else {
                    emptyList()
                }
                val trimmed = (existingLines + line).takeLast(MAX_PENDING_LOGS)
                file.writeText(trimmed.joinToString("\n") + "\n")
            }
        }
    }

    /**
     * Atomically snapshots pending lines into an `.inflight` file before network upload so
     * any new crash or non-fatal log appended during upload is preserved in [file] and never dropped.
     * If upload fails (or the process dies mid-upload), unsent lines are merged back ahead of newer entries.
     */
    internal fun flushPendingLinesInternal(
        file: File,
        uploader: (List<String>) -> Boolean
    ): Boolean {
        val inFlightFile = File(file.parentFile, "${file.name}.inflight")
        val snapshotLines = synchronized(fileLock) {
            val recovered = if (inFlightFile.exists()) {
                runCatching { inFlightFile.readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val current = if (file.exists()) {
                runCatching { file.readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val combined = (recovered + current).takeLast(MAX_PENDING_LOGS)
            if (combined.isEmpty()) {
                runCatching { inFlightFile.delete() }
                runCatching { file.delete() }
                return false
            }
            runCatching {
                inFlightFile.writeText(combined.joinToString("\n") + "\n")
                file.delete()
            }
            combined
        }

        val uploaded = runCatching { uploader(snapshotLines) }.getOrDefault(false)

        synchronized(fileLock) {
            if (uploaded) {
                runCatching { inFlightFile.delete() }
            } else {
                runCatching {
                    val newlyAppended = if (file.exists()) {
                        file.readLines().filter { it.isNotBlank() }
                    } else {
                        emptyList()
                    }
                    val merged = (snapshotLines + newlyAppended).takeLast(MAX_PENDING_LOGS)
                    file.writeText(merged.joinToString("\n") + "\n")
                    inFlightFile.delete()
                }
            }
        }
        return uploaded
    }

    private fun flushPendingLogs() {
        if (!isConfigured()) return
        val file = pendingFile() ?: return
        repeat(2) {
            val uploaded = flushPendingLinesInternal(file) { lines ->
                val payloads = lines.mapNotNull { line -> runCatching { JSONObject(line) }.getOrNull() }
                if (payloads.isEmpty()) true else postLogsBatch(payloads)
            }
            val hasMore = synchronized(fileLock) { file.exists() && file.length() > 0L }
            if (!uploaded || !hasMore) return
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
                if (!resp.isSuccessful) {
                    val hint = if (resp.code == 401 || resp.code == 403) {
                        " Unauthorized (check TELEMETRY_API_KEY in local.properties)"
                    } else {
                        " ${resp.message}"
                    }
                    Log.w(TAG, "Telemetry /api/logs rejected: HTTP ${resp.code}$hint")
                }
                resp.isSuccessful
            }
        }.getOrElse { e ->
            Log.w(TAG, "Telemetry upload deferred: ${e.message}")
            false
        }
    }

    private fun syncUserToBackend(name: String?, email: String?) {
        if (!initialized.get() || appContext == null || !isConfigured() || cachedInstallId.isBlank()) return
        runCatching {
            val body = JSONObject().apply {
                put("install_id", cachedInstallId)
                if (isValidEmail(email)) put("email", email)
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

            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val hint = if (resp.code == 401 || resp.code == 403) {
                        " Unauthorized (check TELEMETRY_API_KEY in local.properties)"
                    } else {
                        " ${resp.message}"
                    }
                    Log.w(TAG, "Telemetry /api/users failed: HTTP ${resp.code}$hint")
                }
            }
        }.onFailure { e ->
            Log.w(TAG, "Telemetry user sync failed: ${e.message}")
        }
    }
}
