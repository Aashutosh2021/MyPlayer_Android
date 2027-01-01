package com.myplayer.app.ui.screens.settings.studio

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeMute
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.myplayer.app.data.alarm.MusicAlarmEntry
import com.myplayer.app.data.alarm.MusicAlarmScheduler
import com.myplayer.app.data.alarm.MusicAlarmStore
import com.myplayer.app.data.local.dao.DownloadedSongDao
import com.myplayer.app.data.local.dao.PlaylistDao
import com.myplayer.app.data.network.NetworkRouteDns
import com.myplayer.app.data.preferences.StudioCatalogs
import com.myplayer.app.data.preferences.StudioLoudnessLevel
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import com.myplayer.app.data.preferences.StudioSecureDns
import com.myplayer.app.data.preferences.StudioSettingsSnapshot
import com.myplayer.app.data.preferences.StudioSettingsStore
import com.myplayer.app.data.preferences.StudioSpatialSound
import com.myplayer.app.data.repository.DownloadRepository
import com.myplayer.app.ui.theme.ThemeState
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

@EntryPoint
@InstallIn(SingletonComponent::class)
interface StudioSubScreenEntryPoint {
    fun playlistDao(): PlaylistDao
    fun downloadedSongDao(): DownloadedSongDao
    fun downloadRepository(): DownloadRepository
    fun studioSettingsStore(): StudioSettingsStore
}

// ─── 1. Connection Settings (Proxy + Secure DNS + Live Test) ─────────────────

private sealed interface ConnectionTestState {
    data object Idle : ConnectionTestState
    data object Testing : ConnectionTestState
    data class Success(val latencyMs: Long) : ConnectionTestState
    data class Failure(val message: String) : ConnectionTestState
}

@Composable
fun StudioConnectionSettingsScreen(
    snapshot: StudioSettingsSnapshot,
    store: StudioSettingsStore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme

    var testState by remember { mutableStateOf<ConnectionTestState>(ConnectionTestState.Idle) }
    var showProxyTypeDialog by remember { mutableStateOf(false) }
    var showProxyUrlDialog by remember { mutableStateOf(false) }
    var showUsernameDialog by remember { mutableStateOf(false) }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var showDnsDialog by remember { mutableStateOf(false) }

    val routeActive = snapshot.proxyEnabled || snapshot.secureDns != StudioSecureDns.OFF
    val statusContainerColor by animateColorAsState(
        targetValue = when (testState) {
            is ConnectionTestState.Success -> cs.primaryContainer
            is ConnectionTestState.Failure -> cs.errorContainer
            else -> if (routeActive) cs.secondaryContainer else cs.surfaceContainerHigh
        },
        label = "connection_status_bg"
    )
    val statusContentColor by animateColorAsState(
        targetValue = when (testState) {
            is ConnectionTestState.Success -> cs.onPrimaryContainer
            is ConnectionTestState.Failure -> cs.onErrorContainer
            else -> if (routeActive) cs.onSecondaryContainer else cs.onSurface
        },
        label = "connection_status_fg"
    )

    StudioSubScreenScaffold(
        title = "Connection",
        onBack = onBack,
        modifier = modifier
    ) {
        item {
            Surface(
                shape = subScreenShape(22.dp, isCrimson),
                color = statusContainerColor,
                border = subScreenCrimsonBorder(1.5.dp),
                tonalElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val icon = when (testState) {
                            is ConnectionTestState.Success -> Icons.Rounded.CheckCircle
                            is ConnectionTestState.Failure -> Icons.Rounded.ErrorOutline
                            else -> Icons.Rounded.NetworkCheck
                        }
                        if (testState is ConnectionTestState.Testing) {
                            CircularProgressIndicator(
                                color = statusContentColor,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(24.dp)
                            )
                        } else {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = statusContentColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (val state = testState) {
                                    ConnectionTestState.Idle -> if (routeActive) "Custom routing active" else "Direct connection"
                                    ConnectionTestState.Testing -> "Testing connection…"
                                    is ConnectionTestState.Success -> "Connected (${state.latencyMs} ms)"
                                    is ConnectionTestState.Failure -> "Connection failed"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = statusContentColor
                            )
                            Text(
                                text = when (val state = testState) {
                                    is ConnectionTestState.Failure -> state.message
                                    else -> buildString {
                                        if (snapshot.proxyEnabled && snapshot.proxyUrl.isNotBlank()) {
                                            append("${snapshot.proxyType}: ${snapshot.proxyUrl}")
                                        } else {
                                            append("No proxy")
                                        }
                                        append(" • DNS: ${snapshot.secureDns.label}")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = statusContentColor.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = {
                            if (testState is ConnectionTestState.Testing) return@Button
                            testState = ConnectionTestState.Testing
                            scope.launch {
                                val client = NetworkRouteDns.applyProxyAndDns(
                                    builder = OkHttpClient.Builder()
                                        .connectTimeout(10, TimeUnit.SECONDS)
                                        .readTimeout(10, TimeUnit.SECONDS),
                                    proxyEnabled = snapshot.proxyEnabled,
                                    proxyType = snapshot.proxyType,
                                    proxyUrl = snapshot.proxyUrl,
                                    proxyUsername = snapshot.proxyUsername,
                                    proxyPassword = snapshot.proxyPassword,
                                    secureDnsMode = snapshot.secureDns.name
                                ).build()
                                val result = NetworkRouteDns.testConnection(client)
                                testState = result.fold(
                                    onSuccess = { ConnectionTestState.Success(it) },
                                    onFailure = { ConnectionTestState.Failure(it.message ?: "Unable to reach endpoint") }
                                )
                            }
                        },
                        enabled = testState !is ConnectionTestState.Testing,
                        shape = subScreenShape(14.dp, isCrimson),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cs.primary,
                            contentColor = cs.onPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NetworkCheck,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = if (testState is ConnectionTestState.Testing) "Testing…" else "Test connection")
                    }
                }
            }
        }

        item {
            StudioExpressiveGroup(
                title = "Proxy",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.VpnLock,
                        title = "Use proxy",
                        subtitle = "Route streaming and API traffic through a custom proxy",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.proxyEnabled,
                                onCheckedChange = {
                                    testState = ConnectionTestState.Idle
                                    scope.launch { store.setProxyEnabled(it) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Layers,
                        title = "Proxy type",
                        subtitle = snapshot.proxyType,
                        enabled = snapshot.proxyEnabled,
                        onClick = { showProxyTypeDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Link,
                        title = "Proxy host:port",
                        subtitle = snapshot.proxyUrl.ifBlank { "e.g. 127.0.0.1:8080" },
                        enabled = snapshot.proxyEnabled,
                        onClick = { showProxyUrlDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Person,
                        title = "Username",
                        subtitle = snapshot.proxyUsername.ifBlank { "Optional" },
                        enabled = snapshot.proxyEnabled,
                        onClick = { showUsernameDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Key,
                        title = "Password",
                        subtitle = if (snapshot.proxyPassword.isBlank()) "Optional" else "••••••••",
                        enabled = snapshot.proxyEnabled,
                        onClick = { showPasswordDialog = true },
                        trailing = { StudioChevron() }
                    )
                )
            )
        }

        item {
            StudioExpressiveGroup(
                title = "Secure DNS",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Dns,
                        title = "DNS over HTTPS",
                        subtitle = snapshot.secureDns.label,
                        onClick = { showDnsDialog = true },
                        trailing = { StudioChevron() }
                    )
                )
            )
        }

        item {
            StudioNoteBanner(
                text = "Secure DNS resolves hostnames directly over HTTPS via Cloudflare (1.1.1.1) or Google (8.8.8.8), with automatic fallback to system DNS if unreachable."
            )
        }
    }

    if (showProxyTypeDialog) {
        StudioRadioPickerDialog(
            title = "Proxy type",
            options = StudioCatalogs.ProxyTypes.map { it to it },
            selected = snapshot.proxyType,
            onSelect = {
                testState = ConnectionTestState.Idle
                scope.launch { store.setProxyType(it) }
            },
            onDismiss = { showProxyTypeDialog = false }
        )
    }

    if (showProxyUrlDialog) {
        StudioTextInputDialog(
            title = "Proxy host:port",
            initialValue = snapshot.proxyUrl,
            placeholder = "127.0.0.1:8080",
            helperText = "Include host and port (optional scheme such as http:// or socks5://).",
            onConfirm = {
                testState = ConnectionTestState.Idle
                scope.launch { store.setProxyUrl(it) }
            },
            onDismiss = { showProxyUrlDialog = false }
        )
    }

    if (showUsernameDialog) {
        StudioTextInputDialog(
            title = "Proxy username",
            initialValue = snapshot.proxyUsername,
            placeholder = "Optional",
            onConfirm = {
                testState = ConnectionTestState.Idle
                scope.launch { store.setProxyUsername(it) }
            },
            onDismiss = { showUsernameDialog = false }
        )
    }

    if (showPasswordDialog) {
        StudioTextInputDialog(
            title = "Proxy password",
            initialValue = snapshot.proxyPassword,
            placeholder = "Optional",
            isSecret = true,
            onConfirm = {
                testState = ConnectionTestState.Idle
                scope.launch { store.setProxyPassword(it) }
            },
            onDismiss = { showPasswordDialog = false }
        )
    }

    if (showDnsDialog) {
        StudioRadioPickerDialog(
            title = "Secure DNS",
            options = StudioSecureDns.entries.map { it to it.label },
            selected = snapshot.secureDns,
            onSelect = {
                testState = ConnectionTestState.Idle
                scope.launch { store.setSecureDns(it) }
            },
            onDismiss = { showDnsDialog = false }
        )
    }
}

// ─── 2. Android Auto Settings ────────────────────────────────────────────────

private fun androidAutoSectionLabel(key: String): Pair<String, String> = when (key) {
    "foryou" -> "For You" to "Personalized mixes and quick picks"
    "liked" -> "Liked" to "Your liked songs collection"
    "songs" -> "Songs" to "Saved and library tracks"
    "artists" -> "Artists" to "Subscribed and library artists"
    "albums" -> "Albums" to "Saved albums"
    "playlists" -> "Playlists" to "Your custom and saved playlists"
    else -> key.replaceFirstChar { it.uppercase() } to "Android Auto library section"
}

@Composable
fun StudioAndroidAutoSettingsScreen(
    snapshot: StudioSettingsSnapshot,
    store: StudioSettingsStore,
    onBack: () -> Unit,
    availablePlaylists: List<Pair<String, String>> = listOf(
        "auto" to "Auto (Last used)",
        "liked" to "Liked Songs",
        "favorites" to "Favorites"
    ),
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    var showTargetPlaylistDialog by remember { mutableStateOf(false) }

    val selectedPlaylistLabel = availablePlaylists
        .firstOrNull { it.first == snapshot.androidAutoTargetPlaylist }
        ?.second ?: snapshot.androidAutoTargetPlaylist

    StudioSubScreenScaffold(
        title = "Android Auto",
        onBack = onBack,
        modifier = modifier
    ) {
        item {
            val sections = snapshot.androidAutoSections
            StudioExpressiveGroup(
                title = "Visible sections & order",
                items = sections.mapIndexed { index, (key, enabled) ->
                    val (label, desc) = androidAutoSectionLabel(key)
                    StudioExpressiveItem(
                        icon = Icons.Rounded.DirectionsCar,
                        title = label,
                        subtitle = desc,
                        enabled = enabled,
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = { scope.launch { store.moveAndroidAutoSection(index, index - 1) } },
                                    enabled = index > 0,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowUpward,
                                        contentDescription = "Move up",
                                        tint = if (index > 0) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.3f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { scope.launch { store.moveAndroidAutoSection(index, index + 1) } },
                                    enabled = index < sections.lastIndex,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDownward,
                                        contentDescription = "Move down",
                                        tint = if (index < sections.lastIndex) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.3f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(2.dp))
                                StudioSwitch(
                                    checked = enabled,
                                    onCheckedChange = { isOn ->
                                        scope.launch { store.setAndroidAutoSectionEnabled(key, isOn) }
                                    }
                                )
                            }
                        }
                    )
                }
            )
        }

        item {
            StudioExpressiveGroup(
                title = "Car controls",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.PlaylistAdd,
                        title = "Quick-add destination playlist",
                        subtitle = selectedPlaylistLabel,
                        onClick = { showTargetPlaylistDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.LibraryMusic,
                        title = "Show YouTube suggested playlists",
                        subtitle = "Include online suggested playlists while browsing on head unit",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.androidAutoYoutubePlaylists,
                                onCheckedChange = { scope.launch { store.setAndroidAutoYoutubePlaylists(it) } }
                            )
                        }
                    )
                )
            )
        }
    }

    if (showTargetPlaylistDialog) {
        StudioRadioPickerDialog(
            title = "Quick-add destination playlist",
            options = availablePlaylists,
            selected = snapshot.androidAutoTargetPlaylist,
            onSelect = { scope.launch { store.setAndroidAutoTargetPlaylist(it) } },
            onDismiss = { showTargetPlaylistDialog = false }
        )
    }
}

// ─── 3. Privacy Settings ─────────────────────────────────────────────────────

@Composable
fun StudioPrivacySettingsScreen(
    snapshot: StudioSettingsSnapshot,
    store: StudioSettingsStore,
    onBack: () -> Unit,
    onClearListenHistory: () -> Unit = {},
    onClearSearchHistory: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var confirmClearListen by remember { mutableStateOf(false) }
    var confirmClearSearch by remember { mutableStateOf(false) }

    StudioSubScreenScaffold(
        title = "Privacy",
        onBack = onBack,
        modifier = modifier
    ) {
        item {
            StudioExpressiveGroup(
                title = "Listen history",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.History,
                        title = "Pause listen history",
                        subtitle = "Stop recording songs you play to your local history",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.pauseListenHistory,
                                onCheckedChange = { scope.launch { store.setPauseListenHistory(it) } }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.DeleteOutline,
                        title = "Clear listen history",
                        subtitle = "Permanently remove saved playback history",
                        onClick = { confirmClearListen = true },
                        trailing = { StudioChevron() }
                    )
                )
            )
        }

        item {
            StudioExpressiveGroup(
                title = "Search history",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.SearchOff,
                        title = "Pause search history",
                        subtitle = "Stop saving recent search queries on this device",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.pauseSearchHistory,
                                onCheckedChange = { scope.launch { store.setPauseSearchHistory(it) } }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.DeleteOutline,
                        title = "Clear search history",
                        subtitle = "Permanently remove all saved search queries",
                        onClick = { confirmClearSearch = true },
                        trailing = { StudioChevron() }
                    )
                )
            )
        }

        item {
            StudioExpressiveGroup(
                title = "Screen privacy",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Screenshot,
                        title = "Disable screenshot",
                        subtitle = "Apply FLAG_SECURE to block screenshots and recents previews",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.disableScreenshot,
                                onCheckedChange = { scope.launch { store.setDisableScreenshot(it) } }
                            )
                        }
                    )
                )
            )
        }
    }

    if (confirmClearListen) {
        StudioConfirmDialog(
            title = "Clear listen history?",
            message = "This removes your local playback history and resets personalized recents.",
            confirmLabel = "Clear",
            onConfirm = onClearListenHistory,
            onDismiss = { confirmClearListen = false }
        )
    }

    if (confirmClearSearch) {
        StudioConfirmDialog(
            title = "Clear search history?",
            message = "All saved search terms on this device will be deleted.",
            confirmLabel = "Clear",
            onConfirm = onClearSearchHistory,
            onDismiss = { confirmClearSearch = false }
        )
    }
}

// ─── 4. Storage Settings ─────────────────────────────────────────────────────

private fun formatBytesCompact(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.1f MB", mb)
    }
}

private fun formatCacheCapMb(mb: Int): String = when {
    mb >= 8192 -> "Unlimited"
    mb >= 1024 -> {
        val gb = mb / 1024f
        if (gb % 1f == 0f) "${gb.toInt()} GB" else String.format(Locale.US, "%.1f GB", gb)
    }
    else -> "$mb MB"
}

private fun dirSizeBytes(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    var total = 0L
    runCatching {
        dir.walkTopDown().forEach { file ->
            if (file.isFile) total += file.length()
        }
    }
    return total
}

private fun measureDownloadedBytes(context: Context): Long {
    val seenPaths = HashSet<String>()
    var total = 0L

    fun countDir(dir: File?) {
        if (dir == null || !dir.exists()) return
        runCatching {
            dir.walkTopDown().forEach { file ->
                if (file.isFile) {
                    val key = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                    if (seenPaths.add(key)) {
                        total += file.length()
                    }
                }
            }
        }
    }

    countDir(File(context.filesDir, "downloads"))
    countDir(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC))

    runCatching {
        val dao = EntryPointAccessors.fromApplication(
            context.applicationContext,
            StudioSubScreenEntryPoint::class.java
        ).downloadedSongDao()
        dao.getAllDownloadsSync().forEach { entity ->
            val path = entity.localPath
            if (path.isNotBlank() && !path.startsWith("content://")) {
                val file = File(path)
                if (file.exists() && file.isFile) {
                    val key = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                    if (seenPaths.add(key)) {
                        total += file.length()
                    }
                }
            }
        }
    }
    return total
}

private fun deleteDirContents(dir: File?) {
    if (dir == null || !dir.exists()) return
    runCatching {
        dir.listFiles()?.forEach { child -> child.deleteRecursively() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioStorageSettingsScreen(
    snapshot: StudioSettingsSnapshot,
    store: StudioSettingsStore,
    onBack: () -> Unit,
    songCacheUsedBytes: Long? = null,
    imageCacheUsedBytes: Long? = null,
    downloadedSizeBytes: Long? = null,
    onClearSongCache: (() -> Unit)? = null,
    onClearImageCache: (() -> Unit)? = null,
    onClearAllDownloads: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme

    var measuredSongBytes by remember { mutableLongStateOf(0L) }
    var measuredImageBytes by remember { mutableLongStateOf(0L) }
    var measuredDownloadBytes by remember { mutableLongStateOf(0L) }

    var showMinDurationDialog by remember { mutableStateOf(false) }
    var showMinSizeDialog by remember { mutableStateOf(false) }
    var showSongCacheSizeDialog by remember { mutableStateOf(false) }
    var showImageCacheSizeDialog by remember { mutableStateOf(false) }
    var showAddFolderDialog by remember { mutableStateOf(false) }
    var confirmClearSongCache by remember { mutableStateOf(false) }
    var confirmClearImageCache by remember { mutableStateOf(false) }
    var confirmClearDownloads by remember { mutableStateOf(false) }

    LaunchedEffect(songCacheUsedBytes, imageCacheUsedBytes, downloadedSizeBytes) {
        if (songCacheUsedBytes == null || imageCacheUsedBytes == null || downloadedSizeBytes == null) {
            withContext(Dispatchers.IO) {
                if (songCacheUsedBytes == null) {
                    measuredSongBytes = dirSizeBytes(File(context.cacheDir, "audio_streams"))
                }
                if (imageCacheUsedBytes == null) {
                    measuredImageBytes = dirSizeBytes(File(context.cacheDir, "image_cache"))
                }
                if (downloadedSizeBytes == null) {
                    measuredDownloadBytes = measureDownloadedBytes(context)
                }
            }
        }
    }

    val displayedSongBytes = songCacheUsedBytes ?: measuredSongBytes
    val displayedImageBytes = imageCacheUsedBytes ?: measuredImageBytes
    val displayedDownloadBytes = downloadedSizeBytes ?: measuredDownloadBytes
    val songCacheCapBytes = if (snapshot.maxSongCacheSizeMb >= 8192) {
        Long.MAX_VALUE
    } else {
        snapshot.maxSongCacheSizeMb.toLong() * 1024L * 1024L
    }
    val imageCacheCapBytes = snapshot.maxImageCacheSizeMb.toLong() * 1024L * 1024L
    val isSongCacheOverLimit = snapshot.enableSongCache &&
        songCacheCapBytes != Long.MAX_VALUE &&
        displayedSongBytes > songCacheCapBytes
    val sortedFolders = remember(snapshot.localMusicFolders) {
        snapshot.localMusicFolders.sorted()
    }

    StudioSubScreenScaffold(
        title = "Storage",
        onBack = onBack,
        modifier = modifier
    ) {
        item {
            StudioExpressiveGroup(
                title = "Local music filters",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Timer,
                        title = "Minimum duration",
                        subtitle = if (snapshot.localMusicMinDurationSec == 0) {
                            "No minimum"
                        } else {
                            "${snapshot.localMusicMinDurationSec} seconds"
                        },
                        onClick = { showMinDurationDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Storage,
                        title = "Minimum file size",
                        subtitle = if (snapshot.localMusicMinSizeKb == 0) {
                            "No minimum"
                        } else {
                            "${snapshot.localMusicMinSizeKb} KB"
                        },
                        onClick = { showMinSizeDialog = true },
                        trailing = { StudioChevron() }
                    )
                )
            )
        }

        item {
            Surface(
                shape = subScreenShape(20.dp, isCrimson),
                color = cs.surfaceContainerHigh,
                border = subScreenCrimsonBorder(1.dp),
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Folder,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Local music folders",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface
                            )
                            Text(
                                text = if (sortedFolders.isEmpty()) {
                                    "Scanning all default device music folders"
                                } else {
                                    "${sortedFolders.size} custom folder${if (sortedFolders.size == 1) "" else "s"} configured"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { showAddFolderDialog = true }) {
                            Icon(
                                imageVector = Icons.Rounded.CreateNewFolder,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Add",
                                color = cs.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (sortedFolders.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            sortedFolders.forEach { folder ->
                                InputChip(
                                    selected = false,
                                    onClick = {
                                        val next = StudioRuntimeBridge.snapshot.localMusicFolders - folder
                                        StudioRuntimeBridge.syncSnapshot(
                                            context,
                                            StudioRuntimeBridge.snapshot.copy(localMusicFolders = next)
                                        )
                                        scope.launch { store.removeLocalMusicFolder(folder) }
                                    },
                                    label = {
                                        Text(
                                            text = folder,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove folder",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    shape = subScreenShape(12.dp, isCrimson),
                                    colors = InputChipDefaults.inputChipColors(
                                        containerColor = cs.surfaceContainer,
                                        labelColor = cs.onSurface,
                                        trailingIconColor = cs.onSurfaceVariant
                                    )
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Tip: Rescan your local library after adding or removing folders.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Surface(
                shape = subScreenShape(20.dp, isCrimson),
                color = cs.surfaceContainerHigh,
                border = subScreenCrimsonBorder(1.dp),
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Downloaded songs",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface
                        )
                        Text(
                            text = "${formatBytesCompact(displayedDownloadBytes)} stored offline",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = { confirmClearDownloads = true },
                        enabled = displayedDownloadBytes > 0L || onClearAllDownloads != null
                    ) {
                        Text(
                            text = "Clear all",
                            color = if (displayedDownloadBytes > 0L || onClearAllDownloads != null) {
                                cs.error
                            } else {
                                cs.onSurfaceVariant.copy(alpha = 0.45f)
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        item {
            StudioCacheProgressCard(
                title = "Song cache",
                usedBytes = displayedSongBytes,
                capLabel = formatCacheCapMb(snapshot.maxSongCacheSizeMb),
                progress = if (songCacheCapBytes == Long.MAX_VALUE) {
                    if (displayedSongBytes > 0L) 0.15f else 0f
                } else {
                    (displayedSongBytes.toFloat() / songCacheCapBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                },
                onClear = { confirmClearSongCache = true }
            )
            if (isSongCacheOverLimit) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = subScreenShape(14.dp, isCrimson),
                    color = Color(0xFF4A3100).copy(alpha = 0.14f),
                    border = subScreenCrimsonBorder(1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = Color(0xFFD97706),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Current song cache (${formatBytesCompact(displayedSongBytes)}) is larger than the ${formatCacheCapMb(snapshot.maxSongCacheSizeMb)} limit. Excess files will trim on next restart or after clearing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurface
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            StudioExpressiveGroup(
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Cached,
                        title = "Enable song cache",
                        subtitle = "Keep recently streamed songs cached • Applies on next restart",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.enableSongCache,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(enableSongCache = enabled)
                                    )
                                    scope.launch { store.setEnableSongCache(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Storage,
                        title = "Max song cache size",
                        subtitle = "${formatCacheCapMb(snapshot.maxSongCacheSizeMb)} • Applies on next restart",
                        enabled = snapshot.enableSongCache,
                        onClick = { showSongCacheSizeDialog = true },
                        trailing = { StudioChevron() }
                    )
                )
            )
        }

        item {
            StudioCacheProgressCard(
                title = "Image cache",
                usedBytes = displayedImageBytes,
                capLabel = formatCacheCapMb(snapshot.maxImageCacheSizeMb),
                progress = (displayedImageBytes.toFloat() / imageCacheCapBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f),
                onClear = { confirmClearImageCache = true }
            )
            Spacer(modifier = Modifier.height(8.dp))
            StudioExpressiveGroup(
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Image,
                        title = "Max image cache size",
                        subtitle = "${formatCacheCapMb(snapshot.maxImageCacheSizeMb)} • Applies on next restart",
                        onClick = { showImageCacheSizeDialog = true },
                        trailing = { StudioChevron() }
                    )
                )
            )
        }

        if (isCrimson) {
            item { Spacer(modifier = Modifier.height(4.dp)) }
        }
    }

    if (showMinDurationDialog) {
        StudioSliderDialog(
            title = "Minimum duration",
            value = snapshot.localMusicMinDurationSec.coerceIn(0, 120).toFloat(),
            range = 0f..120f,
            steps = 23,
            valueLabel = { sec ->
                val v = sec.roundToInt()
                if (v == 0) "Off" else "$v s"
            },
            onReset = {
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(localMusicMinDurationSec = 0)
                )
                scope.launch { store.setLocalMusicMinDurationSec(0) }
            },
            onConfirm = {
                val sec = it.roundToInt()
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(localMusicMinDurationSec = sec)
                )
                scope.launch { store.setLocalMusicMinDurationSec(sec) }
            },
            onDismiss = { showMinDurationDialog = false }
        )
    }

    if (showMinSizeDialog) {
        StudioSliderDialog(
            title = "Minimum file size",
            value = snapshot.localMusicMinSizeKb.coerceIn(0, 2048).toFloat(),
            range = 0f..2048f,
            steps = 15,
            valueLabel = { kb ->
                val v = kb.roundToInt()
                if (v == 0) "Off" else "$v KB"
            },
            onReset = {
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(localMusicMinSizeKb = 0)
                )
                scope.launch { store.setLocalMusicMinSizeKb(0) }
            },
            onConfirm = {
                val kb = it.roundToInt()
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(localMusicMinSizeKb = kb)
                )
                scope.launch { store.setLocalMusicMinSizeKb(kb) }
            },
            onDismiss = { showMinSizeDialog = false }
        )
    }

    if (showAddFolderDialog) {
        StudioTextInputDialog(
            title = "Add local music folder",
            initialValue = "",
            placeholder = "/storage/emulated/0/Music",
            helperText = "Enter a folder path containing audio files. Rescan your local library after updating folders.",
            onConfirm = { raw ->
                val cleaned = raw.trim()
                if (cleaned.isNotEmpty()) {
                    val next = StudioRuntimeBridge.snapshot.localMusicFolders + cleaned
                    StudioRuntimeBridge.syncSnapshot(
                        context,
                        StudioRuntimeBridge.snapshot.copy(localMusicFolders = next)
                    )
                    scope.launch { store.addLocalMusicFolder(cleaned) }
                }
            },
            onDismiss = { showAddFolderDialog = false }
        )
    }

    if (showSongCacheSizeDialog) {
        val stops = listOf(128, 256, 512, 1024, 2048, 4096, 8192)
        val initialIdx = stops.indexOfFirst { it >= snapshot.maxSongCacheSizeMb }.let { if (it < 0) stops.lastIndex else it }
        StudioSliderDialog(
            title = "Max song cache size",
            value = initialIdx.toFloat(),
            range = 0f..stops.lastIndex.toFloat(),
            steps = stops.size - 2,
            valueLabel = { idx -> formatCacheCapMb(stops[idx.roundToInt().coerceIn(0, stops.lastIndex)]) },
            onReset = {
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(maxSongCacheSizeMb = 1024)
                )
                scope.launch { store.setMaxSongCacheSizeMb(1024) }
            },
            onConfirm = { idx ->
                val mb = stops[idx.roundToInt().coerceIn(0, stops.lastIndex)]
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(maxSongCacheSizeMb = mb)
                )
                scope.launch { store.setMaxSongCacheSizeMb(mb) }
                if (mb < 8192 && displayedSongBytes > mb.toLong() * 1024L * 1024L) {
                    Toast.makeText(
                        context,
                        "Limit is below current cache (${formatBytesCompact(displayedSongBytes)}). Takes effect on next restart or clear.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            },
            onDismiss = { showSongCacheSizeDialog = false }
        )
    }

    if (showImageCacheSizeDialog) {
        val stops = listOf(64, 128, 256, 512, 1024, 2048)
        val initialIdx = stops.indexOfFirst { it >= snapshot.maxImageCacheSizeMb }.let { if (it < 0) stops.lastIndex else it }
        StudioSliderDialog(
            title = "Max image cache size",
            value = initialIdx.toFloat(),
            range = 0f..stops.lastIndex.toFloat(),
            steps = stops.size - 2,
            valueLabel = { idx -> formatCacheCapMb(stops[idx.roundToInt().coerceIn(0, stops.lastIndex)]) },
            onReset = {
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(maxImageCacheSizeMb = 512)
                )
                scope.launch { store.setMaxImageCacheSizeMb(512) }
            },
            onConfirm = { idx ->
                val mb = stops[idx.roundToInt().coerceIn(0, stops.lastIndex)]
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(maxImageCacheSizeMb = mb)
                )
                scope.launch { store.setMaxImageCacheSizeMb(mb) }
            },
            onDismiss = { showImageCacheSizeDialog = false }
        )
    }

    if (confirmClearSongCache) {
        StudioConfirmDialog(
            title = "Clear song cache?",
            message = "Cached streams in audio_streams will be deleted. Downloaded offline tracks are not affected.",
            confirmLabel = "Clear",
            onConfirm = {
                if (onClearSongCache != null) {
                    onClearSongCache()
                } else {
                    scope.launch(Dispatchers.IO) {
                        val cacheDir = File(context.cacheDir, "audio_streams")
                        deleteDirContents(cacheDir)
                        val remaining = dirSizeBytes(cacheDir)
                        withContext(Dispatchers.Main) {
                            measuredSongBytes = remaining
                            Toast.makeText(context, "Song cache cleared", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            onDismiss = { confirmClearSongCache = false }
        )
    }

    if (confirmClearImageCache) {
        StudioConfirmDialog(
            title = "Clear image cache?",
            message = "Cached album covers and artist thumbnails will be downloaded again when needed.",
            confirmLabel = "Clear",
            onConfirm = {
                if (onClearImageCache != null) {
                    onClearImageCache()
                } else {
                    scope.launch(Dispatchers.IO) {
                        val cacheDir = File(context.cacheDir, "image_cache")
                        deleteDirContents(cacheDir)
                        val remaining = dirSizeBytes(cacheDir)
                        withContext(Dispatchers.Main) {
                            measuredImageBytes = remaining
                            Toast.makeText(context, "Image cache cleared", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            onDismiss = { confirmClearImageCache = false }
        )
    }

    if (confirmClearDownloads) {
        StudioConfirmDialog(
            title = "Clear all downloads?",
            message = "This permanently deletes all downloaded offline songs (${formatBytesCompact(displayedDownloadBytes)}) from this device.",
            confirmLabel = "Clear all",
            onConfirm = {
                if (onClearAllDownloads != null) {
                    onClearAllDownloads()
                } else {
                    scope.launch(Dispatchers.IO) {
                        runCatching {
                            val entry = EntryPointAccessors.fromApplication(
                                context.applicationContext,
                                StudioSubScreenEntryPoint::class.java
                            )
                            val repo = entry.downloadRepository()
                            entry.downloadedSongDao().getAllDownloadsSync().forEach { song ->
                                runCatching { repo.deleteDownload(song) }
                            }
                        }
                        deleteDirContents(File(context.filesDir, "downloads"))
                        deleteDirContents(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC))
                        val remaining = measureDownloadedBytes(context)
                        withContext(Dispatchers.Main) {
                            measuredDownloadBytes = remaining
                            Toast.makeText(context, "All downloads cleared", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            onDismiss = { confirmClearDownloads = false }
        )
    }
}

@Composable
private fun StudioCacheProgressCard(
    title: String,
    usedBytes: Long,
    capLabel: String,
    progress: Float,
    onClear: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme
    Surface(
        shape = subScreenShape(20.dp, isCrimson),
        color = cs.surfaceContainerHigh,
        border = subScreenCrimsonBorder(1.dp),
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface
                    )
                    Text(
                        text = "${formatBytesCompact(usedBytes)} / $capLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                TextButton(onClick = onClear) {
                    Text(
                        text = "Clear",
                        color = cs.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { progress },
                color = cs.primary,
                trackColor = cs.surfaceContainerHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(if (isCrimson) RectangleShape else CircleShape)
            )
        }
    }
}

// ─── 5. Reusable Playback Extras Section ─────────────────────────────────────

@Composable
fun StudioPlaybackExtrasSection(
    snapshot: StudioSettingsSnapshot,
    store: StudioSettingsStore,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showLoudnessDialog by remember { mutableStateOf(false) }
    var showSpatialDialog by remember { mutableStateOf(false) }
    var showSeekDialog by remember { mutableStateOf(false) }
    var showHistoryDurationDialog by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        StudioExpressiveGroup(
            title = "Network & quality",
            items = listOf(
                StudioExpressiveItem(
                    icon = Icons.Rounded.DataSaverOn,
                    title = "Save data on mobile",
                    subtitle = "Use lower-bitrate streams when on cellular data",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.saveDataOnMobile,
                            onCheckedChange = { scope.launch { store.setSaveDataOnMobile(it) } }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.Videocam,
                    title = "Play videos on mobile",
                    subtitle = "Allow music video playback over cellular connections",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.videoOnMobile,
                            onCheckedChange = { scope.launch { store.setVideoOnMobile(it) } }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.Download,
                    title = "Auto download on like",
                    subtitle = "Automatically save tracks offline when you like them",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.autoDownloadOnLike,
                            onCheckedChange = { scope.launch { store.setAutoDownloadOnLike(it) } }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.Wifi,
                    title = "Download on Wi-Fi only",
                    subtitle = "Pause automatic downloads on metered networks",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.downloadOnWifiOnly,
                            onCheckedChange = { scope.launch { store.setDownloadOnWifiOnly(it) } }
                        )
                    }
                )
            )
        )

        StudioExpressiveGroup(
            title = "Audio engine extras",
            items = listOf(
                StudioExpressiveItem(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Crossfade gapless",
                    subtitle = "Smooth transitions between tracks with zero dead air",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.crossfadeGapless,
                            onCheckedChange = { scope.launch { store.setCrossfadeGapless(it) } }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.FastForward,
                    title = "Instant skip silence",
                    subtitle = "Skip silent intros, outros, and pauses immediately",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.skipSilenceInstant,
                            onCheckedChange = { scope.launch { store.setSkipSilenceInstant(it) } }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.VolumeUp,
                    title = "Loudness level",
                    subtitle = snapshot.loudnessLevel.label,
                    onClick = { showLoudnessDialog = true },
                    trailing = { StudioChevron() }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.SurroundSound,
                    title = "3D sound mode",
                    subtitle = snapshot.spatialSound.label,
                    onClick = { showSpatialDialog = true },
                    trailing = { StudioChevron() }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.BatterySaver,
                    title = "Audio offload",
                    subtitle = "Use hardware DSP offload for lower battery usage • Applies on next restart",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.audioOffload,
                            onCheckedChange = { enabled ->
                                StudioRuntimeBridge.syncSnapshot(
                                    context,
                                    StudioRuntimeBridge.snapshot.copy(audioOffload = enabled)
                                )
                                scope.launch { store.setAudioOffload(enabled) }
                            }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.VolumeOff,
                    title = "Ignore audio focus",
                    subtitle = "Keep playing even when other apps request audio focus",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.ignoreAudioFocus,
                            onCheckedChange = { enabled ->
                                StudioRuntimeBridge.syncSnapshot(
                                    context,
                                    StudioRuntimeBridge.snapshot.copy(ignoreAudioFocus = enabled)
                                )
                                scope.launch { store.setIgnoreAudioFocus(enabled) }
                            }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.Speed,
                    title = "Varispeed",
                    subtitle = "Link pitch with playback speed for tape-style tempo • Applies on next restart",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.varispeed,
                            onCheckedChange = { enabled ->
                                StudioRuntimeBridge.syncSnapshot(
                                    context,
                                    StudioRuntimeBridge.snapshot.copy(varispeed = enabled)
                                )
                                scope.launch { store.setVarispeed(enabled) }
                            }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.Memory,
                    title = "Hardware AudioTrack params",
                    subtitle = "Use native AudioTrack playback parameters • Applies on next restart",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.audioTrackPlaybackParams,
                            onCheckedChange = { enabled ->
                                StudioRuntimeBridge.syncSnapshot(
                                    context,
                                    StudioRuntimeBridge.snapshot.copy(audioTrackPlaybackParams = enabled)
                                )
                                scope.launch { store.setAudioTrackPlaybackParams(enabled) }
                            }
                        )
                    }
                )
            )
        )

        StudioExpressiveGroup(
            title = "Seeking & controls",
            items = listOf(
                StudioExpressiveItem(
                    icon = Icons.Rounded.Timer,
                    title = "Seek amount",
                    subtitle = "${snapshot.seekAmountSeconds} seconds",
                    onClick = { showSeekDialog = true },
                    trailing = { StudioChevron() }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.FastForward,
                    title = "Progressive seek",
                    subtitle = "Double-tap repeatedly to accelerate seek jumps",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.seekExtraSeconds,
                            onCheckedChange = { scope.launch { store.setSeekExtraSeconds(it) } }
                        )
                    }
                )
            )
        )

        StudioExpressiveGroup(
            title = "Queue & shuffle",
            items = listOf(
                StudioExpressiveItem(
                    icon = Icons.Rounded.QueueMusic,
                    title = "Persistent queue",
                    subtitle = "Restore your current queue across app restarts",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.persistentQueue,
                            onCheckedChange = { scope.launch { store.setPersistentQueue(it) } }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.PlaylistPlay,
                    title = "Auto load more",
                    subtitle = "Automatically fetch related songs as queue runs low",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.autoLoadMore,
                            onCheckedChange = { scope.launch { store.setAutoLoadMore(it) } }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Auto radio queue",
                    subtitle = "Start a similar-song radio when playback reaches the end",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.autoRadioQueue,
                            onCheckedChange = { scope.launch { store.setAutoRadioQueue(it) } }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.Repeat,
                    title = "Disable load more on repeat all",
                    subtitle = "Keep repeating the current queue without appending songs",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.disableLoadMoreWhenRepeatAll,
                            onCheckedChange = { scope.launch { store.setDisableLoadMoreWhenRepeatAll(it) } }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.Shuffle,
                    title = "Persistent shuffle",
                    subtitle = "Keep shuffle enabled when starting new queues",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.persistentShuffle,
                            onCheckedChange = { scope.launch { store.setPersistentShuffle(it) } }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.Repeat,
                    title = "Remember shuffle & repeat",
                    subtitle = "Restore last used shuffle and repeat modes on launch",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.rememberShuffleRepeat,
                            onCheckedChange = { scope.launch { store.setRememberShuffleRepeat(it) } }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.LibraryMusic,
                    title = "Shuffle playlist first",
                    subtitle = "Randomize the starting track when tapping Shuffle Play",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.shufflePlaylistFirst,
                            onCheckedChange = { scope.launch { store.setShufflePlaylistFirst(it) } }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.Layers,
                    title = "Prevent duplicate tracks",
                    subtitle = "Avoid adding songs already present in the queue",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.preventDuplicateTracks,
                            onCheckedChange = { scope.launch { store.setPreventDuplicateTracks(it) } }
                        )
                    }
                )
            )
        )

        StudioExpressiveGroup(
            title = "Playback behavior",
            items = listOf(
                StudioExpressiveItem(
                    icon = Icons.Rounded.SkipNext,
                    title = "Auto skip next on error",
                    subtitle = "Move to the next track automatically if streaming fails",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.autoSkipNextOnError,
                            onCheckedChange = { scope.launch { store.setAutoSkipNextOnError(it) } }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.StopCircle,
                    title = "Stop music on task clear",
                    subtitle = "End playback when swiping the app away from recents",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.stopMusicOnTaskClear,
                            onCheckedChange = { scope.launch { store.setStopMusicOnTaskClear(it) } }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.VolumeMute,
                    title = "Pause on mute",
                    subtitle = "Pause playback automatically when media volume hits zero",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.pauseOnMute,
                            onCheckedChange = { scope.launch { store.setPauseOnMute(it) } }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.History,
                    title = "History duration",
                    subtitle = if (snapshot.historyDuration <= 0f) {
                        "Record immediately (0s)"
                    } else {
                        "Log track to history after ${snapshot.historyDuration.roundToInt()} seconds"
                    },
                    onClick = { showHistoryDurationDialog = true },
                    trailing = { StudioChevron() }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.ScreenLockPortrait,
                    title = "Keep screen on",
                    subtitle = "Prevent the display from sleeping while player is visible",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.keepScreenOn,
                            onCheckedChange = { enabled ->
                                StudioRuntimeBridge.syncSnapshot(
                                    context,
                                    StudioRuntimeBridge.snapshot.copy(keepScreenOn = enabled)
                                )
                                scope.launch { store.setKeepScreenOn(enabled) }
                            }
                        )
                    }
                )
            )
        )
    }

    if (showLoudnessDialog) {
        StudioRadioPickerDialog(
            title = "Loudness level",
            options = StudioLoudnessLevel.entries.map { it to it.label },
            selected = snapshot.loudnessLevel,
            onSelect = { level ->
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(loudnessLevel = level)
                )
                scope.launch { store.setLoudnessLevel(level) }
            },
            onDismiss = { showLoudnessDialog = false }
        )
    }

    if (showSpatialDialog) {
        StudioRadioPickerDialog(
            title = "3D sound mode",
            options = StudioSpatialSound.entries.map { it to it.label },
            selected = snapshot.spatialSound,
            onSelect = { mode ->
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(spatialSound = mode)
                )
                scope.launch { store.setSpatialSound(mode) }
            },
            onDismiss = { showSpatialDialog = false }
        )
    }

    if (showSeekDialog) {
        StudioRadioPickerDialog(
            title = "Seek amount",
            options = listOf(5, 10, 15, 30).map { it to "$it seconds" },
            selected = snapshot.seekAmountSeconds,
            onSelect = { sec ->
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(seekAmountSeconds = sec)
                )
                scope.launch { store.setSeekAmountSeconds(sec) }
            },
            onDismiss = { showSeekDialog = false }
        )
    }

    if (showHistoryDurationDialog) {
        StudioSliderDialog(
            title = "History duration",
            value = snapshot.historyDuration.coerceIn(0f, 120f),
            range = 0f..120f,
            steps = 23,
            valueLabel = { sec ->
                val v = sec.roundToInt()
                if (v == 0) "Immediate (0s)" else "$v s"
            },
            onReset = {
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(historyDuration = 30f)
                )
                scope.launch { store.setHistoryDuration(30f) }
            },
            onConfirm = { sec ->
                val snapped = sec.roundToInt().toFloat().coerceIn(0f, 120f)
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(historyDuration = snapped)
                )
                scope.launch { store.setHistoryDuration(snapped) }
            },
            onDismiss = { showHistoryDurationDialog = false }
        )
    }
}

// ─── 6. Music Alarm Section ──────────────────────────────────────────────────

private val alarmDayLabels = listOf(
    0 to "S", // Sunday
    1 to "M", // Monday
    2 to "T", // Tuesday
    3 to "W", // Wednesday
    4 to "T", // Thursday
    5 to "F", // Friday
    6 to "S"  // Saturday
)

private fun formatAlarmTime(hour: Int, minute: Int): String =
    String.format(Locale.US, "%02d:%02d", hour, minute)

private fun formatAlarmDays(mask: Int): String = when (mask) {
    0 -> "Once"
    MusicAlarmEntry.ALL_DAYS_MASK -> "Every day"
    else -> {
        val names = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        names.filterIndexed { idx, _ -> (mask and (1 shl idx)) != 0 }.joinToString(", ")
    }
}

private fun canScheduleExactAlarmsCompat(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return true
    return runCatching { am.canScheduleExactAlarms() }.getOrDefault(true)
}

private fun isIgnoringBatteryOptimizationsCompat(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
    return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(true)
}

@Composable
fun StudioAlarmSection(
    modifier: Modifier = Modifier,
    availablePlaylists: List<Pair<String, String>> = emptyList(),
    onAlarmsChanged: (List<MusicAlarmEntry>) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme

    var alarms by remember { mutableStateOf(MusicAlarmStore.loadAll(context)) }
    var editingAlarm by remember { mutableStateOf<MusicAlarmEntry?>(null) }
    var canScheduleExact by remember { mutableStateOf(canScheduleExactAlarmsCompat(context)) }
    var ignoringBatteryOpt by remember { mutableStateOf(isIgnoringBatteryOptimizationsCompat(context)) }
    var loadedPlaylists by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canScheduleExact = canScheduleExactAlarmsCompat(context)
                ignoringBatteryOpt = isIgnoringBatteryOptimizationsCompat(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(availablePlaylists) {
        if (availablePlaylists.isEmpty()) {
            loadedPlaylists = withContext(Dispatchers.IO) {
                runCatching {
                    val dao = EntryPointAccessors.fromApplication(
                        context.applicationContext,
                        StudioSubScreenEntryPoint::class.java
                    ).playlistDao()
                    dao.getAllPlaylists().firstOrNull().orEmpty()
                        .map { it.id.toString() to it.name }
                }.getOrDefault(emptyList())
            }
        }
    }

    val resolvedPlaylists = if (availablePlaylists.isNotEmpty()) availablePlaylists else loadedPlaylists

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp)
        ) {
            Text(
                text = "Music alarms",
                style = MaterialTheme.typography.labelLarge,
                color = cs.primary,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { editingAlarm = MusicAlarmStore.createEmpty() }) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Add alarm",
                    color = cs.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canScheduleExact) {
            Surface(
                shape = subScreenShape(18.dp, isCrimson),
                color = cs.errorContainer.copy(alpha = 0.72f),
                border = subScreenCrimsonBorder(1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = cs.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Exact alarm permission needed",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onErrorContainer
                            )
                            Text(
                                text = "Grant Alarms & reminders access so music alarms fire on time.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onErrorContainer.copy(alpha = 0.88f)
                            )
                        }
                    }
                    Button(
                        onClick = {
                            runCatching {
                                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                }
                                context.startActivity(intent)
                            }.onFailure {
                                Toast.makeText(context, "Unable to open alarm settings", Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = subScreenShape(12.dp, isCrimson),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cs.error,
                            contentColor = cs.onError
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Allow exact alarms")
                    }
                }
            }
        }

        if (!ignoringBatteryOpt) {
            Surface(
                shape = subScreenShape(16.dp, isCrimson),
                color = cs.surfaceContainerHigh,
                border = subScreenCrimsonBorder(1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BatterySaver,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Tip: Set battery usage to Unrestricted for reliable alarms.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }.onFailure {
                                Toast.makeText(context, "Unable to open battery settings", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Text("Settings", color = cs.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (alarms.isEmpty()) {
            Surface(
                shape = subScreenShape(20.dp, isCrimson),
                color = cs.surfaceContainer,
                border = subScreenCrimsonBorder(1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Alarm,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "No alarms set",
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurface
                        )
                        Text(
                            text = "Wake up to a random track or your favorite playlist",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                alarms.forEach { alarm ->
                    Surface(
                        shape = subScreenShape(20.dp, isCrimson),
                        color = cs.surfaceContainer,
                        border = subScreenCrimsonBorder(1.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingAlarm = alarm }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = formatAlarmTime(alarm.hour, alarm.minute),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (alarm.enabled) cs.onSurface else cs.onSurfaceVariant
                                )
                                Text(
                                    text = buildString {
                                        append(formatAlarmDays(alarm.daysMask))
                                        when {
                                            alarm.randomSong -> append(" • Random song")
                                            alarm.playlistName.isNotBlank() -> append(" • ${alarm.playlistName}")
                                            alarm.playlistId.isNotBlank() -> append(" • Playlist ${alarm.playlistId}")
                                            else -> append(" • Resume Last Queue")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    val updated = MusicAlarmStore.delete(context, alarm.id)
                                    alarms = updated
                                    MusicAlarmScheduler.syncAll(context)
                                    onAlarmsChanged(updated)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete alarm",
                                    tint = cs.error
                                )
                            }
                            StudioSwitch(
                                checked = alarm.enabled,
                                onCheckedChange = { enabled ->
                                    val updated = MusicAlarmStore.setEnabled(context, alarm.id, enabled)
                                    alarms = updated
                                    MusicAlarmScheduler.syncAll(context)
                                    onAlarmsChanged(updated)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    editingAlarm?.let { entry ->
        StudioAlarmEditorDialog(
            initialEntry = entry,
            availablePlaylists = resolvedPlaylists,
            onSave = { saved ->
                val updated = MusicAlarmStore.upsert(context, saved)
                alarms = updated
                MusicAlarmScheduler.syncAll(context)
                onAlarmsChanged(updated)
                editingAlarm = null
            },
            onDismiss = { editingAlarm = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudioAlarmEditorDialog(
    initialEntry: MusicAlarmEntry,
    availablePlaylists: List<Pair<String, String>>,
    onSave: (MusicAlarmEntry) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme
    val timePickerState = rememberTimePickerState(
        initialHour = initialEntry.hour,
        initialMinute = initialEntry.minute,
        is24Hour = true
    )
    var daysMask by remember(initialEntry.id) { mutableIntStateOf(initialEntry.daysMask) }
    var randomSong by remember(initialEntry.id) { mutableStateOf(initialEntry.randomSong) }
    var playlistId by remember(initialEntry.id) { mutableStateOf(initialEntry.playlistId) }
    var playlistName by remember(initialEntry.id) { mutableStateOf(initialEntry.playlistName) }
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var showManualPlaylistDialog by remember { mutableStateOf(false) }

    val selectedPlaylistLabel = when {
        playlistId.isBlank() && playlistName.isBlank() -> "Resume Last Queue"
        playlistName.isNotBlank() -> playlistName
        else -> availablePlaylists.firstOrNull { it.first == playlistId }?.second ?: playlistId
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = subScreenShape(24.dp, isCrimson),
            color = cs.surfaceContainerHigh,
            border = subScreenCrimsonBorder(2.dp),
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Text(
                    text = "Set music alarm",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                TimePicker(state = timePickerState)
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    alarmDayLabels.forEach { (bit, label) ->
                        val active = (daysMask and (1 shl bit)) != 0
                        val chipShape = subScreenShape(10.dp, isCrimson)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(chipShape)
                                .background(
                                    if (active) cs.primary else cs.surfaceContainer,
                                    chipShape
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (active) cs.primary else cs.outlineVariant,
                                    shape = chipShape
                                )
                                .clickable { daysMask = daysMask xor (1 shl bit) }
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) cs.onPrimary else cs.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { randomSong = !randomSong }
                        .padding(vertical = 4.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Random song",
                            style = MaterialTheme.typography.titleSmall,
                            color = cs.onSurface
                        )
                        Text(
                            text = "Pick a random track from your library when alarm rings",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    StudioSwitch(checked = randomSong, onCheckedChange = { randomSong = it })
                }

                if (!randomSong) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = subScreenShape(14.dp, isCrimson),
                        color = cs.surfaceContainer,
                        border = subScreenCrimsonBorder(1.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPlaylistPicker = true }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlaylistPlay,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Wake-up source",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = cs.onSurfaceVariant
                                )
                                Text(
                                    text = selectedPlaylistLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StudioChevron()
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(text = "Cancel", color = cs.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    TextButton(onClick = {
                        onSave(
                            initialEntry.copy(
                                hour = timePickerState.hour,
                                minute = timePickerState.minute,
                                daysMask = daysMask,
                                playlistId = if (randomSong) "" else playlistId,
                                playlistName = if (randomSong) "" else playlistName,
                                randomSong = randomSong,
                                enabled = true
                            )
                        )
                    }) {
                        Text(text = "Save", color = cs.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showPlaylistPicker) {
        val manualToken = "__manual__"
        val options = buildList {
            add("" to "Resume Last Queue")
            availablePlaylists.forEach { add(it) }
            add(manualToken to "Enter playlist ID / name manually…")
        }
        StudioRadioPickerDialog(
            title = "Wake-up playlist",
            options = options,
            selected = if (playlistId.isBlank() && playlistName.isBlank()) "" else playlistId,
            onSelect = { selected ->
                when (selected) {
                    "" -> {
                        playlistId = ""
                        playlistName = ""
                    }
                    manualToken -> {
                        showManualPlaylistDialog = true
                    }
                    else -> {
                        playlistId = selected
                        playlistName = availablePlaylists.firstOrNull { it.first == selected }?.second ?: selected
                    }
                }
            },
            onDismiss = { showPlaylistPicker = false }
        )
    }

    if (showManualPlaylistDialog) {
        StudioTextInputDialog(
            title = "Playlist ID or name",
            initialValue = playlistName.ifBlank { playlistId },
            placeholder = "e.g. Morning Vibes or 42",
            helperText = "Enter a saved playlist ID or exact playlist name. Leave blank to resume the last queue.",
            onConfirm = { input ->
                val trimmed = input.trim()
                playlistId = trimmed
                playlistName = trimmed
            },
            onDismiss = { showManualPlaylistDialog = false }
        )
    }
}
