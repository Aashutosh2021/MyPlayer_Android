package com.myplayer.app.ui.screens.settings.studio

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastForward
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
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.myplayer.app.data.alarm.MusicAlarmEntry
import com.myplayer.app.data.alarm.MusicAlarmStore
import com.myplayer.app.data.network.NetworkRouteDns
import com.myplayer.app.data.preferences.StudioCatalogs
import com.myplayer.app.data.preferences.StudioLoudnessLevel
import com.myplayer.app.data.preferences.StudioSecureDns
import com.myplayer.app.data.preferences.StudioSettingsSnapshot
import com.myplayer.app.data.preferences.StudioSettingsStore
import com.myplayer.app.data.preferences.StudioSpatialSound
import com.myplayer.app.ui.theme.ThemeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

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

@Composable
fun StudioStorageSettingsScreen(
    snapshot: StudioSettingsSnapshot,
    store: StudioSettingsStore,
    onBack: () -> Unit,
    songCacheUsedBytes: Long? = null,
    imageCacheUsedBytes: Long? = null,
    onClearSongCache: (() -> Unit)? = null,
    onClearImageCache: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isCrimson = ThemeState.isCrimsonTheme

    var measuredSongBytes by remember { mutableLongStateOf(0L) }
    var measuredImageBytes by remember { mutableLongStateOf(0L) }

    var showMinDurationDialog by remember { mutableStateOf(false) }
    var showMinSizeDialog by remember { mutableStateOf(false) }
    var showSongCacheSizeDialog by remember { mutableStateOf(false) }
    var showImageCacheSizeDialog by remember { mutableStateOf(false) }
    var confirmClearSongCache by remember { mutableStateOf(false) }
    var confirmClearImageCache by remember { mutableStateOf(false) }

    LaunchedEffect(songCacheUsedBytes, imageCacheUsedBytes) {
        if (songCacheUsedBytes == null || imageCacheUsedBytes == null) {
            withContext(Dispatchers.IO) {
                if (songCacheUsedBytes == null) {
                    measuredSongBytes = dirSizeBytes(File(context.cacheDir, "exoplayer")) +
                        dirSizeBytes(File(context.cacheDir, "audio_cache"))
                }
                if (imageCacheUsedBytes == null) {
                    measuredImageBytes = dirSizeBytes(File(context.cacheDir, "image_cache")) +
                        dirSizeBytes(File(context.cacheDir, "coil_cache"))
                }
            }
        }
    }

    val displayedSongBytes = songCacheUsedBytes ?: measuredSongBytes
    val displayedImageBytes = imageCacheUsedBytes ?: measuredImageBytes
    val songCacheCapBytes = if (snapshot.maxSongCacheSizeMb >= 8192) {
        Long.MAX_VALUE
    } else {
        snapshot.maxSongCacheSizeMb.toLong() * 1024L * 1024L
    }
    val imageCacheCapBytes = snapshot.maxImageCacheSizeMb.toLong() * 1024L * 1024L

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
            Spacer(modifier = Modifier.height(8.dp))
            StudioExpressiveGroup(
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Cached,
                        title = "Enable song cache",
                        subtitle = "Keep recently streamed songs cached for instant replay",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.enableSongCache,
                                onCheckedChange = { scope.launch { store.setEnableSongCache(it) } }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Storage,
                        title = "Max song cache size",
                        subtitle = formatCacheCapMb(snapshot.maxSongCacheSizeMb),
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
                        subtitle = formatCacheCapMb(snapshot.maxImageCacheSizeMb),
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
            onReset = { scope.launch { store.setLocalMusicMinDurationSec(0) } },
            onConfirm = { scope.launch { store.setLocalMusicMinDurationSec(it.roundToInt()) } },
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
            onReset = { scope.launch { store.setLocalMusicMinSizeKb(0) } },
            onConfirm = { scope.launch { store.setLocalMusicMinSizeKb(it.roundToInt()) } },
            onDismiss = { showMinSizeDialog = false }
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
            onReset = { scope.launch { store.setMaxSongCacheSizeMb(1024) } },
            onConfirm = { idx ->
                val mb = stops[idx.roundToInt().coerceIn(0, stops.lastIndex)]
                scope.launch { store.setMaxSongCacheSizeMb(mb) }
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
            onReset = { scope.launch { store.setMaxImageCacheSizeMb(512) } },
            onConfirm = { idx ->
                val mb = stops[idx.roundToInt().coerceIn(0, stops.lastIndex)]
                scope.launch { store.setMaxImageCacheSizeMb(mb) }
            },
            onDismiss = { showImageCacheSizeDialog = false }
        )
    }

    if (confirmClearSongCache) {
        StudioConfirmDialog(
            title = "Clear song cache?",
            message = "Cached streams will be deleted. Downloaded offline tracks are not affected.",
            confirmLabel = "Clear",
            onConfirm = {
                if (onClearSongCache != null) {
                    onClearSongCache()
                } else {
                    scope.launch(Dispatchers.IO) {
                        File(context.cacheDir, "exoplayer").deleteRecursively()
                        File(context.cacheDir, "audio_cache").deleteRecursively()
                        measuredSongBytes = 0L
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
                        File(context.cacheDir, "image_cache").deleteRecursively()
                        File(context.cacheDir, "coil_cache").deleteRecursively()
                        measuredImageBytes = 0L
                    }
                }
            },
            onDismiss = { confirmClearImageCache = false }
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
    val scope = rememberCoroutineScope()

    var showLoudnessDialog by remember { mutableStateOf(false) }
    var showSpatialDialog by remember { mutableStateOf(false) }
    var showSeekDialog by remember { mutableStateOf(false) }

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
                    subtitle = "Use hardware DSP offload for lower battery usage",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.audioOffload,
                            onCheckedChange = { scope.launch { store.setAudioOffload(it) } }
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
                            onCheckedChange = { scope.launch { store.setIgnoreAudioFocus(it) } }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.Speed,
                    title = "Varispeed",
                    subtitle = "Link pitch with playback speed for tape-style tempo",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.varispeed,
                            onCheckedChange = { scope.launch { store.setVarispeed(it) } }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.Memory,
                    title = "Hardware AudioTrack params",
                    subtitle = "Use native AudioTrack playback parameters when supported",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.audioTrackPlaybackParams,
                            onCheckedChange = { scope.launch { store.setAudioTrackPlaybackParams(it) } }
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
                    icon = Icons.Rounded.ScreenLockPortrait,
                    title = "Keep screen on",
                    subtitle = "Prevent the display from sleeping while player is visible",
                    trailing = {
                        StudioSwitch(
                            checked = snapshot.keepScreenOn,
                            onCheckedChange = { scope.launch { store.setKeepScreenOn(it) } }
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
            onSelect = { scope.launch { store.setLoudnessLevel(it) } },
            onDismiss = { showLoudnessDialog = false }
        )
    }

    if (showSpatialDialog) {
        StudioRadioPickerDialog(
            title = "3D sound mode",
            options = StudioSpatialSound.entries.map { it to it.label },
            selected = snapshot.spatialSound,
            onSelect = { scope.launch { store.setSpatialSound(it) } },
            onDismiss = { showSpatialDialog = false }
        )
    }

    if (showSeekDialog) {
        StudioRadioPickerDialog(
            title = "Seek amount",
            options = listOf(5, 10, 15, 30).map { it to "$it seconds" },
            selected = snapshot.seekAmountSeconds,
            onSelect = { scope.launch { store.setSeekAmountSeconds(it) } },
            onDismiss = { showSeekDialog = false }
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

@Composable
fun StudioAlarmSection(
    modifier: Modifier = Modifier,
    onAlarmsChanged: (List<MusicAlarmEntry>) -> Unit = {}
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme

    var alarms by remember { mutableStateOf(MusicAlarmStore.loadAll(context)) }
    var editingAlarm by remember { mutableStateOf<MusicAlarmEntry?>(null) }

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
                                        if (alarm.randomSong) append(" • Random song")
                                        else if (alarm.playlistName.isNotBlank()) append(" • ${alarm.playlistName}")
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
            onSave = { saved ->
                val updated = MusicAlarmStore.upsert(context, saved)
                alarms = updated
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
}
