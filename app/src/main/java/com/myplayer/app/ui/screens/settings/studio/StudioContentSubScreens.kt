package com.myplayer.app.ui.screens.settings.studio

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Explicit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.myplayer.app.data.preferences.StudioCatalogs
import com.myplayer.app.data.preferences.StudioDensityScale
import com.myplayer.app.data.preferences.StudioPlayerBgStyle
import com.myplayer.app.data.preferences.StudioPlayerButtonsStyle
import com.myplayer.app.data.preferences.StudioQuickPicksMode
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import com.myplayer.app.data.preferences.StudioSettingsSnapshot
import com.myplayer.app.data.preferences.StudioSettingsStore
import com.myplayer.app.ui.theme.ThemeState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ─── 1. Content Settings ─────────────────────────────────────────────────────

@Composable
fun StudioContentSettingsScreen(
    snapshot: StudioSettingsSnapshot,
    store: StudioSettingsStore,
    onBack: () -> Unit,
    onOpenPlaylistImport: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showContentLangDialog by remember { mutableStateOf(false) }
    var showContentCountryDialog by remember { mutableStateOf(false) }
    var showAppLangDialog by remember { mutableStateOf(false) }
    var showHiddenSongsDialog by remember { mutableStateOf(false) }
    var showBlockedArtistsDialog by remember { mutableStateOf(false) }
    var showTopSizeDialog by remember { mutableStateOf(false) }
    var showQuickPicksDialog by remember { mutableStateOf(false) }

    val contentLangLabel = StudioCatalogs.LanguageOptions[snapshot.contentLanguage] ?: snapshot.contentLanguage
    val contentCountryLabel = StudioCatalogs.CountryOptions[snapshot.contentCountry] ?: snapshot.contentCountry
    val appLangLabel = StudioCatalogs.LanguageOptions[snapshot.appLanguage] ?: snapshot.appLanguage
    val openAppLanguage = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val opened = runCatching {
                val intent = Intent(Settings.ACTION_APP_LOCALE_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
                context.startActivity(intent)
            }.isSuccess
            if (!opened) showAppLangDialog = true
        } else {
            showAppLangDialog = true
        }
    }

    StudioSubScreenScaffold(
        title = "Content",
        onBack = onBack,
        modifier = modifier
    ) {
        item {
            StudioExpressiveGroup(
                title = "Region & language",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Language,
                        title = "Content language",
                        subtitle = contentLangLabel,
                        onClick = { showContentLangDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Public,
                        title = "Content country",
                        subtitle = contentCountryLabel,
                        onClick = { showContentCountryDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Language,
                        title = "App language",
                        subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            "$appLangLabel • System app language"
                        } else {
                            appLangLabel
                        },
                        onClick = openAppLanguage,
                        trailing = { StudioChevron() }
                    )
                )
            )
        }

        item {
            StudioExpressiveGroup(
                title = "Filters & moderation",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Explicit,
                        title = "Hide explicit content",
                        subtitle = "Skip tracks flagged as explicit in feeds and search",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.hideExplicit,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(hideExplicit = enabled)
                                    )
                                    scope.launch { store.setHideExplicit(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.VideocamOff,
                        title = "Hide video songs",
                        subtitle = "Prefer audio-only versions where available",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.hideVideoSongs,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(hideVideoSongs = enabled)
                                    )
                                    scope.launch { store.setHideVideoSongs(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.VideocamOff,
                        title = "Hide YouTube Shorts",
                        subtitle = "Exclude short-form vertical clips from recommendations",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.hideYoutubeShorts,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(hideYoutubeShorts = enabled)
                                    )
                                    scope.launch { store.setHideYoutubeShorts(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.VisibilityOff,
                        title = "Hidden songs",
                        subtitle = if (snapshot.hiddenSongIds.isEmpty()) {
                            "No hidden songs"
                        } else {
                            "${snapshot.hiddenSongIds.size} hidden — tap to manage"
                        },
                        onClick = { showHiddenSongsDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Block,
                        title = "Blocked artists",
                        subtitle = if (snapshot.blockedArtists.isEmpty()) {
                            "No blocked artists"
                        } else {
                            "${snapshot.blockedArtists.size} blocked — tap to manage"
                        },
                        onClick = { showBlockedArtistsDialog = true },
                        trailing = { StudioChevron() }
                    )
                )
            )
        }

        item {
            StudioExpressiveGroup(
                title = "Playlists & import",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.PlaylistAdd,
                        title = "Add new songs to top",
                        subtitle = "Insert newly added tracks at the beginning of playlists",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.addToPlaylistAtTop,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(addToPlaylistAtTop = enabled)
                                    )
                                    scope.launch { store.setAddToPlaylistAtTop(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.LibraryMusic,
                        title = "Multi-source playlist import",
                        subtitle = "Spotify / Apple Music / JioSaavn / Deezer / Gaana",
                        isHighlighted = true,
                        onClick = onOpenPlaylistImport,
                        trailing = { StudioChevron() }
                    )
                )
            )
        }

        item {
            StudioExpressiveGroup(
                title = "Artist pages",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Person,
                        title = "Description",
                        subtitle = "Show artist biography on artist detail screens",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.showArtistDescription,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(showArtistDescription = enabled)
                                    )
                                    scope.launch { store.setShowArtistDescription(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Group,
                        title = "Subscriber count",
                        subtitle = "Display subscriber totals below the artist header",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.showArtistSubscriberCount,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(showArtistSubscriberCount = enabled)
                                    )
                                    scope.launch { store.setShowArtistSubscriberCount(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.TrendingUp,
                        title = "Monthly listeners",
                        subtitle = "Show monthly listener estimates when provided",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.showMonthlyListeners,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(showMonthlyListeners = enabled)
                                    )
                                    scope.launch { store.setShowMonthlyListeners(enabled) }
                                }
                            )
                        }
                    )
                )
            )
        }

        item {
            StudioExpressiveGroup(
                title = "Stats & recap",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Analytics,
                        title = "Weekly & Monthly Most",
                        subtitle = "Show dynamic most-played playlists in Library",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.showMostStatsPlaylists,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(showMostStatsPlaylists = enabled)
                                    )
                                    scope.launch { store.setShowMostStatsPlaylists(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Wrapped card",
                        subtitle = "Highlight your listening recap card on Home",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.showWrappedCard,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(showWrappedCard = enabled)
                                    )
                                    scope.launch { store.setShowWrappedCard(enabled) }
                                }
                            )
                        }
                    )
                )
            )
        }

        item {
            StudioExpressiveGroup(
                title = "Home & misc",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Similar content",
                        subtitle = "Include related tracks and artists in mixes and recommendations",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.similarContent,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(similarContent = enabled)
                                    )
                                    scope.launch { store.setSimilarContent(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Shuffle,
                        title = "Randomize home order",
                        subtitle = "Shuffle shelves on Home each time you refresh",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.randomizeHomeOrder,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(randomizeHomeOrder = enabled)
                                    )
                                    scope.launch { store.setRandomizeHomeOrder(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.FormatListNumbered,
                        title = "Top length",
                        subtitle = "Top ${snapshot.topSize} tracks",
                        onClick = { showTopSizeDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.QueueMusic,
                        title = "Quick picks source",
                        subtitle = snapshot.quickPicksMode.label,
                        onClick = { showQuickPicksDialog = true },
                        trailing = { StudioChevron() }
                    )
                )
            )
        }

        item {
            StudioExpressiveGroup(
                title = "Offline home sections",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Cached,
                        title = "Cached",
                        subtitle = "Show cached tracks when offline",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.offlineHomeCached,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(offlineHomeCached = enabled)
                                    )
                                    scope.launch { store.setOfflineHomeCached(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.DownloadDone,
                        title = "Downloaded",
                        subtitle = "Show downloaded songs and albums when offline",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.offlineHomeDownloaded,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(offlineHomeDownloaded = enabled)
                                    )
                                    scope.launch { store.setOfflineHomeDownloaded(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.PhoneAndroid,
                        title = "Device",
                        subtitle = "Show local files stored on your device when offline",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.offlineHomeDevice,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(offlineHomeDevice = enabled)
                                    )
                                    scope.launch { store.setOfflineHomeDevice(enabled) }
                                }
                            )
                        }
                    )
                )
            )
        }
    }

    if (showContentLangDialog) {
        StudioRadioPickerDialog(
            title = "Content language",
            options = StudioCatalogs.LanguageOptions.entries.map { it.key to it.value },
            selected = snapshot.contentLanguage,
            onSelect = { lang ->
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(contentLanguage = lang)
                )
                scope.launch { store.setContentLanguage(lang) }
            },
            onDismiss = { showContentLangDialog = false }
        )
    }

    if (showContentCountryDialog) {
        StudioRadioPickerDialog(
            title = "Content country",
            options = StudioCatalogs.CountryOptions.entries.map { it.key to it.value },
            selected = snapshot.contentCountry,
            onSelect = { country ->
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(contentCountry = country)
                )
                scope.launch { store.setContentCountry(country) }
            },
            onDismiss = { showContentCountryDialog = false }
        )
    }

    if (showAppLangDialog) {
        StudioRadioPickerDialog(
            title = "App language",
            options = StudioCatalogs.LanguageOptions.entries.map { it.key to it.value },
            selected = snapshot.appLanguage,
            onSelect = { lang ->
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(appLanguage = lang)
                )
                scope.launch { store.setAppLanguage(lang) }
            },
            onDismiss = { showAppLangDialog = false }
        )
    }

    if (showHiddenSongsDialog) {
        StudioManagedSetDialog(
            title = "Hidden songs",
            emptyMessage = "No hidden songs yet. Songs you hide from recommendations will appear here.",
            actionLabel = "Unhide",
            addPlaceholder = "Song ID or title",
            items = snapshot.hiddenSongIds.sorted(),
            onAdd = { id ->
                val cleaned = id.trim()
                if (cleaned.isNotEmpty()) {
                    val next = StudioRuntimeBridge.snapshot.hiddenSongIds + cleaned
                    StudioRuntimeBridge.syncSnapshot(
                        context,
                        StudioRuntimeBridge.snapshot.copy(hiddenSongIds = next)
                    )
                    scope.launch { store.addHiddenSongId(cleaned) }
                }
            },
            onRemove = { id ->
                val next = StudioRuntimeBridge.snapshot.hiddenSongIds - id
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(hiddenSongIds = next)
                )
                scope.launch { store.removeHiddenSongId(id) }
            },
            onDismiss = { showHiddenSongsDialog = false }
        )
    }

    if (showBlockedArtistsDialog) {
        StudioManagedSetDialog(
            title = "Blocked artists",
            emptyMessage = "No blocked artists yet. Blocked artists are filtered out of mixes and search.",
            actionLabel = "Unblock",
            addPlaceholder = "Artist name",
            items = snapshot.blockedArtists.sorted(),
            onAdd = { artist ->
                val cleaned = artist.trim()
                if (cleaned.isNotEmpty()) {
                    val next = StudioRuntimeBridge.snapshot.blockedArtists + cleaned
                    StudioRuntimeBridge.syncSnapshot(
                        context,
                        StudioRuntimeBridge.snapshot.copy(blockedArtists = next)
                    )
                    scope.launch { store.addBlockedArtist(cleaned) }
                }
            },
            onRemove = { artist ->
                val next = StudioRuntimeBridge.snapshot.blockedArtists - artist
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(blockedArtists = next)
                )
                scope.launch { store.removeBlockedArtist(artist) }
            },
            onDismiss = { showBlockedArtistsDialog = false }
        )
    }

    if (showTopSizeDialog) {
        StudioSliderDialog(
            title = "Top length",
            value = snapshot.topSize.coerceIn(10, 100).toFloat(),
            range = 10f..100f,
            steps = 17,
            valueLabel = { "${it.roundToInt()} tracks" },
            onReset = {
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(topSize = 50)
                )
                scope.launch { store.setTopSize(50) }
            },
            onConfirm = { v ->
                val size = v.roundToInt()
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(topSize = size)
                )
                scope.launch { store.setTopSize(size) }
            },
            onDismiss = { showTopSizeDialog = false }
        )
    }

    if (showQuickPicksDialog) {
        StudioRadioPickerDialog(
            title = "Quick picks source",
            options = StudioQuickPicksMode.entries.map { it to it.label },
            selected = snapshot.quickPicksMode,
            onSelect = { mode ->
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(quickPicksMode = mode)
                )
                scope.launch { store.setQuickPicksMode(mode) }
            },
            onDismiss = { showQuickPicksDialog = false }
        )
    }
}

@Composable
private fun StudioManagedSetDialog(
    title: String,
    emptyMessage: String,
    actionLabel: String,
    addPlaceholder: String,
    items: List<String>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme
    var showAddDialog by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = subScreenShape(24.dp, isCrimson),
            color = cs.surfaceContainerHigh,
            border = subScreenCrimsonBorder(2.dp),
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(top = 20.dp, bottom = 12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add entry",
                            tint = cs.primary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (items.isEmpty()) {
                    Text(
                        text = emptyMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                    )
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp)
                    ) {
                        items.forEach { item ->
                            Surface(
                                shape = subScreenShape(14.dp, isCrimson),
                                color = cs.surfaceContainer,
                                border = subScreenCrimsonBorder(1.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                                ) {
                                    Text(
                                        text = item,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { onRemove(item) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = actionLabel,
                                            tint = cs.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = " $actionLabel",
                                            color = cs.error,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(text = "Done", color = cs.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        StudioTextInputDialog(
            title = "Add to $title",
            initialValue = "",
            placeholder = addPlaceholder,
            onConfirm = { if (it.isNotBlank()) onAdd(it) },
            onDismiss = { showAddDialog = false }
        )
    }
}

// ─── 2. Appearance Sub-Screen ────────────────────────────────────────────────

@Composable
fun StudioAppearanceSubScreen(
    snapshot: StudioSettingsSnapshot,
    store: StudioSettingsStore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var showPlayerBgDialog by remember { mutableStateOf(false) }
    var showButtonsStyleDialog by remember { mutableStateOf(false) }
    var showSwipeSensitivityDialog by remember { mutableStateOf(false) }
    var showDensityDialog by remember { mutableStateOf(false) }

    StudioSubScreenScaffold(
        title = "Appearance",
        onBack = onBack,
        modifier = modifier
    ) {
        item {
            StudioExpressiveGroup(
                title = "Display & theme",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Speed,
                        title = "High refresh rate",
                        subtitle = "Prefer 90 Hz / 120 Hz rendering when supported",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.enableHighRefreshRate,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(enableHighRefreshRate = enabled)
                                    )
                                    scope.launch { store.setEnableHighRefreshRate(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.ScreenRotation,
                        title = "Landscape scaling",
                        subtitle = "Adjust spacing and player scale in landscape mode",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.enableLandscapeScaling,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(enableLandscapeScaling = enabled)
                                    )
                                    scope.launch { store.setEnableLandscapeScaling(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Palette,
                        title = "Dynamic theme",
                        subtitle = "Adapt accent colors from album artwork and wallpaper",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.dynamicTheme,
                                onCheckedChange = { enabled ->
                                    val argb = if (enabled) 0 else StudioRuntimeBridge.snapshot.selectedThemeColorArgb
                                    StudioRuntimeBridge.applyThemeColor(context, argb, dynamic = enabled)
                                    scope.launch { store.setThemeColor(dynamic = enabled, argb = argb) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Animation,
                        title = "Display density",
                        subtitle = snapshot.densityScale.label,
                        onClick = { showDensityDialog = true },
                        trailing = { StudioChevron() }
                    )
                )
            )
        }

        item {
            StudioExpressiveGroup(
                title = "Player visuals",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Wallpaper,
                        title = "Player background style",
                        subtitle = snapshot.playerBgStyle.label,
                        onClick = { showPlayerBgDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.HideImage,
                        title = "Hide player thumbnail",
                        subtitle = "Show a minimal typography-focused player screen",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.hidePlayerThumbnail,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(hidePlayerThumbnail = enabled)
                                    )
                                    scope.launch { store.setHidePlayerThumbnail(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Crop,
                        title = "Crop album art",
                        subtitle = "Fill artwork frame cleanly to a 1:1 square",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.cropAlbumArt,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(cropAlbumArt = enabled)
                                    )
                                    scope.launch { store.setCropAlbumArt(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Palette,
                        title = "Player button colors",
                        subtitle = snapshot.playerButtonsStyle.label,
                        onClick = { showButtonsStyleDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Sync,
                        title = "SyncPlay in top bar",
                        subtitle = "Keep the group listening shortcut visible in the header",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.listenTogetherInTopBar,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(listenTogetherInTopBar = enabled)
                                    )
                                    scope.launch { store.setListenTogetherInTopBar(enabled) }
                                }
                            )
                        }
                    )
                )
            )
        }

        item {
            StudioExpressiveGroup(
                title = "Gestures",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Swipe,
                        title = "Swipe to change song",
                        subtitle = "Swipe horizontally on album art to skip or go back",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.swipeThumbnail,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(swipeThumbnail = enabled)
                                    )
                                    scope.launch { store.setSwipeThumbnail(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Speed,
                        title = "Swipe sensitivity",
                        subtitle = "${(snapshot.swipeSensitivity * 100f).roundToInt()}%",
                        enabled = snapshot.swipeThumbnail,
                        onClick = { showSwipeSensitivityDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Swipe,
                        title = "Swipe MiniPlayer to skip",
                        subtitle = "Swipe horizontally on the MiniPlayer to skip to next or previous track",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.swipeToSong,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(swipeToSong = enabled)
                                    )
                                    scope.launch { store.setSwipeToSong(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.DeleteOutline,
                        title = "Swipe to remove from playlist",
                        subtitle = "Allow swipe gestures to remove tracks inside playlists",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.swipeToRemoveSong,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(swipeToRemoveSong = enabled)
                                    )
                                    scope.launch { store.setSwipeToRemoveSong(enabled) }
                                }
                            )
                        }
                    )
                )
            )
        }

        item {
            StudioExpressiveGroup(
                title = "Auto-playlist cards",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Favorite,
                        title = "Liked",
                        subtitle = "Show Liked Songs smart card in Library",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.showLikedPlaylist,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(showLikedPlaylist = enabled)
                                    )
                                    scope.launch { store.setShowLikedPlaylist(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.DownloadDone,
                        title = "Downloaded",
                        subtitle = "Show Downloaded smart card in Library",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.showDownloadedPlaylist,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(showDownloadedPlaylist = enabled)
                                    )
                                    scope.launch { store.setShowDownloadedPlaylist(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.TrendingUp,
                        title = "Top",
                        subtitle = "Show Top Played smart card in Library",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.showTopPlaylist,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(showTopPlaylist = enabled)
                                    )
                                    scope.launch { store.setShowTopPlaylist(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Cached,
                        title = "Cached",
                        subtitle = "Show Cached Songs smart card in Library",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.showCachedPlaylist,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(showCachedPlaylist = enabled)
                                    )
                                    scope.launch { store.setShowCachedPlaylist(enabled) }
                                }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.CloudUpload,
                        title = "Uploaded",
                        subtitle = "Show Uploaded Music smart card in Library",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.showUploadedPlaylist,
                                onCheckedChange = { enabled ->
                                    StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        StudioRuntimeBridge.snapshot.copy(showUploadedPlaylist = enabled)
                                    )
                                    scope.launch { store.setShowUploadedPlaylist(enabled) }
                                }
                            )
                        }
                    )
                )
            )
        }
    }

    if (showPlayerBgDialog) {
        StudioRadioPickerDialog(
            title = "Player background style",
            options = StudioPlayerBgStyle.entries.map { it to it.label },
            selected = snapshot.playerBgStyle,
            onSelect = { style ->
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(playerBgStyle = style)
                )
                scope.launch { store.setPlayerBgStyle(style) }
            },
            onDismiss = { showPlayerBgDialog = false }
        )
    }

    if (showButtonsStyleDialog) {
        StudioRadioPickerDialog(
            title = "Player button colors",
            options = StudioPlayerButtonsStyle.entries.map { it to it.label },
            selected = snapshot.playerButtonsStyle,
            onSelect = { style ->
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(playerButtonsStyle = style)
                )
                scope.launch { store.setPlayerButtonsStyle(style) }
            },
            onDismiss = { showButtonsStyleDialog = false }
        )
    }

    if (showSwipeSensitivityDialog) {
        StudioSliderDialog(
            title = "Swipe sensitivity",
            value = snapshot.swipeSensitivity.coerceIn(0.1f, 1.0f),
            range = 0.1f..1.0f,
            steps = 17,
            valueLabel = { "${(it * 100f).roundToInt()}%" },
            onReset = {
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(swipeSensitivity = 0.73f)
                )
                scope.launch { store.setSwipeSensitivity(0.73f) }
            },
            onConfirm = { v ->
                val clamped = v.coerceIn(0.1f, 1.0f)
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(swipeSensitivity = clamped)
                )
                scope.launch { store.setSwipeSensitivity(clamped) }
            },
            onDismiss = { showSwipeSensitivityDialog = false }
        )
    }

    if (showDensityDialog) {
        StudioRadioPickerDialog(
            title = "Display density",
            options = StudioDensityScale.entries.map { it to it.label },
            selected = snapshot.densityScale,
            onSelect = { scale ->
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(densityScale = scale)
                )
                scope.launch { store.setDensityScale(scale) }
            },
            onDismiss = { showDensityDialog = false }
        )
    }
}
