package com.myplayer.app.ui.myplayer

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.myplayer.app.ui.theme.NeonLimePrimary
import com.myplayer.app.ui.theme.OnNeonLime
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

data class MyPlayerRemoteNotification(
    val id: String,
    val title: String,
    val message: String,
    val category: String,
    val buttonText: String,
    val actionUrl: String,
    val showSystemNotification: Boolean,
    val showInAppPopup: Boolean,
    val createdAtMs: Long
)

object MyPlayerRemoteNotificationManager {
    private const val FIRESTORE_PROJECT_ID = "myplayer-660ee"
    private const val FIRESTORE_RUN_QUERY_URL =
        "https://firestore.googleapis.com/v1/projects/$FIRESTORE_PROJECT_ID/databases/(default)/documents:runQuery"
    private const val FIRESTORE_NOTIFS_FALLBACK_URL =
        "https://firestore.googleapis.com/v1/projects/$FIRESTORE_PROJECT_ID/databases/(default)/documents/notifications?pageSize=100"
    private const val CHANNEL_ID = "myplayer_remote_alerts"
    private const val PREFS_NAME = "myplayer_remote_notifs_prefs"
    private const val KEY_POSTED_SYS_IDS = "posted_sys_notif_ids"
    private const val KEY_SHOWN_POPUP_IDS = "shown_popup_notif_ids"
    private const val KEY_READ_IDS = "read_notif_ids"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var pollingStarted = false
    @Volatile private var appContext: Context? = null

    var enabled by mutableStateOf(true)
    var highlightDonateSection by mutableStateOf(false)
    var pendingNavigateToSettings by mutableStateOf(false)
    var activeRemotePopup by mutableStateOf<MyPlayerRemoteNotification?>(null)
    var notificationHistory by mutableStateOf<List<MyPlayerRemoteNotification>>(emptyList())
    var unreadCount by mutableIntStateOf(0)
    var lastCheckStatus by mutableStateOf("Connected to myplayer-660ee")

    private fun getIdSet(prefs: android.content.SharedPreferences, key: String): HashSet<String> =
        HashSet(prefs.getStringSet(key, emptySet()) ?: emptySet())

    private fun addIdsToSet(prefs: android.content.SharedPreferences, key: String, ids: Collection<String>): HashSet<String> {
        val updated = getIdSet(prefs, key)
        updated.addAll(ids)
        prefs.edit().putStringSet(key, updated).apply()
        return updated
    }

    fun startAutoPolling(context: Context) {
        val appCtx = context.applicationContext
        appContext = appCtx
        ensureNotificationChannel(appCtx)
        if (pollingStarted) return
        pollingStarted = true

        scope.launch {
            while (true) {
                if (enabled) {
                    fetchNotificationsNow(appCtx, isManualCheck = false)
                }
                delay(25_000L) // Poll every 25 seconds for live updates from admin.html
            }
        }
    }

    fun checkNowFromUi(context: Context) {
        val appCtx = context.applicationContext
        appContext = appCtx
        ensureNotificationChannel(appCtx)
        scope.launch {
            fetchNotificationsNow(appCtx, isManualCheck = true)
        }
    }

    fun onNotificationPermissionGranted(context: Context) {
        val appCtx = context.applicationContext
        appContext = appCtx
        ensureNotificationChannel(appCtx)
        scope.launch {
            val history = notificationHistory
            if (history.isNotEmpty()) {
                val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val postedSysIds = getIdSet(prefs, KEY_POSTED_SYS_IDS)
                val newestUnpostedSys = history.firstOrNull { it.showSystemNotification && it.id !in postedSysIds }
                if (newestUnpostedSys != null && postAndroidSystemNotification(appCtx, newestUnpostedSys)) {
                    addIdsToSet(prefs, KEY_POSTED_SYS_IDS, listOf(newestUnpostedSys.id))
                }
            } else {
                fetchNotificationsNow(appCtx, isManualCheck = false)
            }
        }
    }

    private fun parseFirestoreDocument(docObj: JSONObject, index: Int): MyPlayerRemoteNotification? {
        val fullName = docObj.optString("name", "")
        val docId = fullName.substringAfterLast("/").ifBlank { "notif_$index" }
        val fields = docObj.optJSONObject("fields") ?: return null

        val title = fields.optJSONObject("title")?.optString("stringValue", "").orEmpty()
        val message = fields.optJSONObject("message")?.optString("stringValue", "").orEmpty()
        if (title.isBlank() && message.isBlank()) return null

        val category = fields.optJSONObject("category")?.optString("stringValue", "UPDATE 🚀") ?: "UPDATE 🚀"
        val buttonText = fields.optJSONObject("buttonText")?.optString("stringValue", "Check It Out 🔥") ?: "Check It Out 🔥"
        val actionUrl = fields.optJSONObject("actionUrl")?.optString("stringValue", "").orEmpty()
        val showSys = fields.optJSONObject("showSystemNotification")?.optBoolean("booleanValue", true) ?: true
        val showPopup = fields.optJSONObject("showInAppPopup")?.optBoolean("booleanValue", true) ?: true
        val createdMs = fields.optJSONObject("createdAtMs")?.optString("integerValue")?.toLongOrNull()
            ?: fields.optJSONObject("createdAtMs")?.optDouble("doubleValue")?.toLong()
            ?: System.currentTimeMillis()

        return MyPlayerRemoteNotification(
            id = docId,
            title = title,
            message = message,
            category = category,
            buttonText = buttonText,
            actionUrl = actionUrl,
            showSystemNotification = showSys,
            showInAppPopup = showPopup,
            createdAtMs = createdMs
        )
    }

    private fun fetchViaRunQuery(): List<MyPlayerRemoteNotification>? {
        val conn = (URL(FIRESTORE_RUN_QUERY_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8000
            readTimeout = 8000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val queryPayload =
                """{"structuredQuery":{"from":[{"collectionId":"notifications"}],"orderBy":[{"field":{"fieldPath":"createdAtMs"},"direction":"DESCENDING"}],"limit":30}}"""
            conn.outputStream.bufferedWriter().use { it.write(queryPayload) }
            if (conn.responseCode !in 200..299) return null

            val bodyText = conn.inputStream.bufferedReader().use { it.readText() }
            val entries = JSONArray(bodyText)
            val parsedList = mutableListOf<MyPlayerRemoteNotification>()
            for (i in 0 until entries.length()) {
                val entry = entries.optJSONObject(i) ?: continue
                val docObj = entry.optJSONObject("document") ?: continue
                parseFirestoreDocument(docObj, i)?.let { parsedList.add(it) }
            }
            parsedList
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchViaFallbackGet(): Pair<Int, List<MyPlayerRemoteNotification>> {
        val conn = (URL(FIRESTORE_NOTIFS_FALLBACK_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) return code to emptyList()

            val bodyText = conn.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(bodyText)
            val docs = root.optJSONArray("documents")
            val parsedList = mutableListOf<MyPlayerRemoteNotification>()
            if (docs != null) {
                for (i in 0 until docs.length()) {
                    val docObj = docs.optJSONObject(i) ?: continue
                    parseFirestoreDocument(docObj, i)?.let { parsedList.add(it) }
                }
            }
            code to parsedList
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetchNotificationsNow(context: Context, isManualCheck: Boolean = false) {
        val appCtx = context.applicationContext
        appContext = appCtx
        try {
            val parsedList = fetchViaRunQuery() ?: run {
                val (fallbackCode, fallbackList) = fetchViaFallbackGet()
                if (fallbackCode !in 200..299) {
                    withContext(Dispatchers.Main) {
                        lastCheckStatus = "Sync status: HTTP $fallbackCode"
                    }
                    return
                }
                fallbackList
            }

            val sorted = parsedList.sortedByDescending { it.createdAtMs }
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val postedSysIds = getIdSet(prefs, KEY_POSTED_SYS_IDS)
            val shownPopupIds = getIdSet(prefs, KEY_SHOWN_POPUP_IDS)
            val readIds = getIdSet(prefs, KEY_READ_IDS)

            val newestUnpostedSys = sorted.firstOrNull { it.showSystemNotification && it.id !in postedSysIds }
            if (newestUnpostedSys != null && postAndroidSystemNotification(appCtx, newestUnpostedSys)) {
                addIdsToSet(prefs, KEY_POSTED_SYS_IDS, listOf(newestUnpostedSys.id))
            }

            val newestUnshownPopup = sorted.firstOrNull { it.showInAppPopup && it.id !in shownPopupIds }

            withContext(Dispatchers.Main) {
                notificationHistory = sorted
                unreadCount = sorted.count { it.id !in readIds }
                val timeStr = SimpleDateFormat("hh:mm:ss a", Locale.getDefault()).format(Date())
                lastCheckStatus = "Synced $timeStr • ${sorted.size} notification(s)"

                if (newestUnshownPopup != null && activeRemotePopup == null) {
                    activeRemotePopup = newestUnshownPopup
                } else if (isManualCheck && sorted.isNotEmpty()) {
                    // When user manually taps "Check Now" in Settings, preview the latest notification
                    activeRemotePopup = sorted.first()
                }
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                lastCheckStatus = "Offline / waiting for connection"
            }
        }
    }

    fun requestNotificationPermissionIfNeeded(activity: Activity?) {
        if (activity == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                activity,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                ActivityCompat.requestPermissions(
                    activity,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    9021
                )
            }
        }
    }

    private fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "MyPlayer Updates & Announcements",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Live announcements, app updates, and music drops from MyPlayer"
                enableVibration(true)
            }
            mgr.createNotificationChannel(channel)
        }
    }

    fun postAndroidSystemNotification(context: Context, notif: MyPlayerRemoteNotification): Boolean {
        return try {
            ensureNotificationChannel(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val hasPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasPerm) return false
            }

            val isDonate = notif.actionUrl.contains("donate", ignoreCase = true) ||
                    notif.actionUrl.contains("coffee", ignoreCase = true) ||
                    notif.category.contains("COFFEE", ignoreCase = true) ||
                    notif.category.contains("SUPPORT", ignoreCase = true) ||
                    notif.title.contains("coffee", ignoreCase = true)

            val intent = if (notif.actionUrl.startsWith("http://", ignoreCase = true) || notif.actionUrl.startsWith("https://", ignoreCase = true)) {
                Intent(Intent.ACTION_VIEW, Uri.parse(notif.actionUrl)).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            } else {
                context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    if (isDonate) {
                        putExtra("open_donate", true)
                    }
                } ?: Intent()
            }

            val pendingIntent = PendingIntent.getActivity(
                context,
                notif.id.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(notif.title)
                .setContentText(notif.message)
                .setSubText(notif.category)
                .setStyle(NotificationCompat.BigTextStyle().bigText(notif.message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)

            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return false
            mgr.notify(notif.id.hashCode(), builder.build())
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun dismissActivePopup(context: Context? = appContext) {
        val current = activeRemotePopup
        activeRemotePopup = null
        if (current != null && context != null) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            addIdsToSet(prefs, KEY_SHOWN_POPUP_IDS, listOf(current.id))
            val readIds = addIdsToSet(prefs, KEY_READ_IDS, listOf(current.id))
            unreadCount = notificationHistory.count { it.id !in readIds }
        }
    }

    fun markAllAsRead(context: Context) {
        val appCtx = context.applicationContext
        appContext = appCtx
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        addIdsToSet(prefs, KEY_READ_IDS, notificationHistory.map { it.id })
        unreadCount = 0
    }
}

@Composable
fun MyPlayerRemoteNotificationPopupDialog(
    notification: MyPlayerRemoteNotification,
    onDismiss: () -> Unit,
    onNavigateToSettings: () -> Unit = {}
) {
    val context = LocalContext.current

    // Force user to read: Cannot dismiss by clicking outside or pressing back button!
    Dialog(
        onDismissRequest = { /* Forced read: cannot dismiss outside without tapping action button */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .wrapContentHeight()
                .shadow(24.dp, RoundedCornerShape(28.dp)),
            shape = RoundedCornerShape(28.dp),
            color = MyPlayerBlack,
            border = BorderStroke(
                width = 1.6.dp,
                brush = Brush.linearGradient(listOf(MyPlayerAccentGreen, NeonLimePrimary))
            )
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                NeonLimePrimary.copy(alpha = 0.16f),
                                MyPlayerBlack,
                                MyPlayerBlack
                            )
                        )
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = MyPlayerAccentGreen.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, MyPlayerAccentGreen.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = notification.category,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MyPlayerAccentGreen,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                    )
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = notification.title,
                    fontSize = 21.sp,
                    lineHeight = 27.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MyPlayerTextPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(10.dp))

                Text(
                    text = notification.message,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = MyPlayerTextPrimary.copy(alpha = 0.86f),
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(22.dp))

                Button(
                    onClick = {
                        val url = notification.actionUrl.trim()
                        val isDonate = url.contains("donate", ignoreCase = true) ||
                                url.contains("coffee", ignoreCase = true) ||
                                url.contains("setting", ignoreCase = true) ||
                                notification.category.contains("COFFEE", ignoreCase = true) ||
                                notification.category.contains("SUPPORT", ignoreCase = true) ||
                                notification.title.contains("coffee", ignoreCase = true)

                        onDismiss()

                        if (isDonate) {
                            MyPlayerRemoteNotificationManager.highlightDonateSection = true
                            onNavigateToSettings()
                        } else if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                                context.startActivity(intent)
                            }
                        }
                    },
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MyPlayerAccentGreen,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(
                        text = notification.buttonText.ifBlank { "OK, Got It! 👍" },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}


@Composable
fun MyPlayerRemoteNotificationsCenterScreen(
    myplayerState: MyPlayerUiStateHolder? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val history = MyPlayerRemoteNotificationManager.notificationHistory

    LaunchedEffect(history) {
        if (history.isNotEmpty()) {
            MyPlayerRemoteNotificationManager.markAllAsRead(context)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = MaterialTheme.colorScheme.onSurface)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Remote\nNotifications",
                fontSize = 32.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Connected to https://myplayer-660ee.web.app • ${MyPlayerRemoteNotificationManager.lastCheckStatus}",
                fontSize = 12.sp,
                color = MyPlayerAccentGreen
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Receive Remote Push Notifications",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "Fetch live updates, music drops & announcements from myplayer-660ee.web.app",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = myplayerState?.remoteNotificationsEnabled ?: MyPlayerRemoteNotificationManager.enabled,
                            onCheckedChange = {
                                myplayerState?.remoteNotificationsEnabled = it
                                MyPlayerRemoteNotificationManager.enabled = it
                            }
                        )
                    }

                    Button(
                        onClick = {
                            MyPlayerRemoteNotificationManager.requestNotificationPermissionIfNeeded(context as? Activity)
                            MyPlayerRemoteNotificationManager.checkNowFromUi(context)
                        },
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MyPlayerAccentGreen,
                            contentColor = Color.Black
                        ),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sync & Preview Latest Notification Now", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }
                }
            }
        }

        item {
            Text(
                text = "RECEIVED NOTIFICATIONS (${history.size})",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (history.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("🔔", fontSize = 32.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "No remote notifications yet",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Push a notification from https://myplayer-660ee.web.app/admin.html and it will appear here and in your Android status bar automatically!",
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(history, key = { it.id }) { item ->
                val dateText = remember(item.createdAtMs) {
                    SimpleDateFormat("MMM dd, hh:mm a", Locale.getDefault()).format(Date(item.createdAtMs))
                }
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            MyPlayerRemoteNotificationManager.activeRemotePopup = item
                        }
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = MyPlayerAccentGreen.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = item.category,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MyPlayerAccentGreen,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Text(dateText, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(item.title, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(4.dp))
                        Text(item.message, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        if (item.actionUrl.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "${item.buttonText} →",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MyPlayerAccentGreen,
                                modifier = Modifier.clickable {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(item.actionUrl)).apply {
                                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                        }
                                        context.startActivity(intent)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(90.dp)) }
    }
}


