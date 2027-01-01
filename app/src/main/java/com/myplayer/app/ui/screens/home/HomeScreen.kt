package com.myplayer.app.ui.screens.home

import com.myplayer.app.ui.myplayer.DeveloperPlaylistHomeSection
import com.myplayer.app.ui.myplayer.DeveloperPlaylistModalSheet
import com.myplayer.app.ui.myplayer.MyPlayerDeveloperPlaylistManager

import com.myplayer.app.ui.theme.liquidGlassDialogSurface
import com.myplayer.app.ui.theme.liquidGlassIfActive
import com.myplayer.app.ui.theme.liquidGlassPill
import com.myplayer.app.ui.theme.liquidGlassSurface

import android.widget.Toast
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.SkipNext
import java.util.Calendar
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Nightlight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myplayer.app.R
import com.myplayer.app.data.local.entity.SongEntity
import com.myplayer.app.data.preferences.StudioGridSize
import com.myplayer.app.data.preferences.StudioQuickPicksMode
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import com.myplayer.app.data.recommendation.model.RecommendationSong
import com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter
import com.myplayer.app.ui.common.AlbumArtImage
import com.myplayer.app.ui.opentune.OpenTuneDaylistHeroCard
import com.myplayer.app.ui.opentune.OpenTuneMadeForYouMixesShelf
import com.myplayer.app.ui.opentune.OpenTuneQuickPicksSection
import com.myplayer.app.ui.opentune.OpenTuneRecentsBottomSheet
import com.myplayer.app.ui.opentune.OpenTuneRecognizeDialog
import com.myplayer.app.ui.opentune.OpenTuneSpeedDialFullDialog
import com.myplayer.app.ui.opentune.OpenTuneSpeedDialItem
import com.myplayer.app.ui.opentune.OpenTuneSpeedDialSection
import com.myplayer.app.ui.opentune.OpenTuneUiPrefs
import com.myplayer.app.ui.theme.ThemeState
import com.myplayer.app.ui.theme.CrimsonDayInk
import com.myplayer.app.ui.theme.CrimsonGold
import com.myplayer.app.ui.theme.brutalistShadow
import com.myplayer.app.ui.theme.crimsonPosterBand
import com.myplayer.app.ui.theme.crimsonPosterBlock
import com.myplayer.app.ui.theme.themeCircleOrSquare
import com.myplayer.app.ui.theme.themeShape
import com.myplayer.app.ui.theme.bouncyPopClick
import com.myplayer.app.ui.theme.carouselSlidePop
import com.myplayer.app.ui.theme.slidePopIn

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToNowPlaying: () -> Unit,
    onNavigateToSettings: () -> Unit = {},
    bottomPadding: Dp = 100.dp,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        OpenTuneUiPrefs.load(context)
    }

    val studioSnap = StudioRuntimeBridge.snapshot
    val topLimit = studioSnap.topSize.coerceIn(10, 500)
    val isSmallGrid = studioSnap.gridSize == StudioGridSize.SMALL
    val hiddenSongIds = studioSnap.hiddenSongIds
    val blockedArtists = studioSnap.blockedArtists
    val hideExplicit = studioSnap.hideExplicit
    val hideVideoSongs = studioSnap.hideVideoSongs
    val hideYoutubeShorts = studioSnap.hideYoutubeShorts

    val rawRecentSongs by viewModel.recentSongs.collectAsStateWithLifecycle()
    val rawMostPlayed by viewModel.mostPlayed.collectAsStateWithLifecycle()
    val rawFavoriteSongs by viewModel.favoriteSongs.collectAsStateWithLifecycle()
    val rawAllSongs by viewModel.allSongs.collectAsStateWithLifecycle()
    val rawDeviceLocalSongs by viewModel.deviceLocalSongs.collectAsStateWithLifecycle()
    val currentSong by viewModel.currentSong.collectAsStateWithLifecycle()
    val userName by viewModel.userName.collectAsStateWithLifecycle()
    val rawRecommendations by viewModel.recommendations.collectAsStateWithLifecycle()
    val rawHotlistSongs by viewModel.hotlistSongs.collectAsStateWithLifecycle()
    val isLoadingRecommendations by viewModel.isLoadingRecommendations.collectAsStateWithLifecycle()
    val feedGeneration by viewModel.feedGeneration.collectAsStateWithLifecycle()

    val recentSongs = remember(rawRecentSongs, hiddenSongIds, blockedArtists, hideExplicit, hideVideoSongs, hideYoutubeShorts) {
        rawRecentSongs.filter { s ->
            !StudioRuntimeBridge.isTrackBlocked(
                id = s.videoId ?: s.id,
                artist = s.artist,
                durationSec = if (s.duration > 0L) (s.duration / 1000L).toInt() else null,
                state = studioSnap
            )
        }
    }
    val mostPlayed = remember(rawMostPlayed, hiddenSongIds, blockedArtists, hideExplicit, hideVideoSongs, hideYoutubeShorts, topLimit) {
        rawMostPlayed.filter { s ->
            !StudioRuntimeBridge.isTrackBlocked(
                id = s.videoId ?: s.id,
                artist = s.artist,
                durationSec = if (s.duration > 0L) (s.duration / 1000L).toInt() else null,
                state = studioSnap
            )
        }.take(topLimit)
    }
    val favoriteSongs = remember(rawFavoriteSongs, hiddenSongIds, blockedArtists, hideExplicit, hideVideoSongs, hideYoutubeShorts) {
        rawFavoriteSongs.filter { s ->
            !StudioRuntimeBridge.isTrackBlocked(
                id = s.videoId ?: s.id,
                artist = s.artist,
                durationSec = if (s.duration > 0L) (s.duration / 1000L).toInt() else null,
                state = studioSnap
            )
        }
    }
    val allSongs = remember(rawAllSongs, hiddenSongIds, blockedArtists, hideExplicit, hideVideoSongs, hideYoutubeShorts) {
        rawAllSongs.filter { s ->
            !StudioRuntimeBridge.isTrackBlocked(
                id = s.videoId ?: s.id,
                artist = s.artist,
                durationSec = if (s.duration > 0L) (s.duration / 1000L).toInt() else null,
                state = studioSnap
            )
        }
    }
    val deviceLocalSongs = remember(rawDeviceLocalSongs, hiddenSongIds, blockedArtists, hideExplicit, hideVideoSongs, hideYoutubeShorts) {
        rawDeviceLocalSongs.filter { s ->
            !StudioRuntimeBridge.isTrackBlocked(
                id = s.videoId ?: s.id,
                artist = s.artist,
                durationSec = if (s.duration > 0L) (s.duration / 1000L).toInt() else null,
                state = studioSnap
            )
        }
    }
    val recommendations = remember(rawRecommendations, hiddenSongIds, blockedArtists, hideExplicit, hideVideoSongs, hideYoutubeShorts, topLimit) {
        rawRecommendations.filter { r ->
            !StudioRuntimeBridge.isTrackBlocked(
                id = r.videoId,
                artist = r.artist,
                isExplicit = r.metadata["isExplicit"] == "true",
                isVideo = r.metadata["isVideo"] == "true",
                durationSec = if (r.durationMs > 0L) (r.durationMs / 1000L).toInt() else null,
                state = studioSnap
            )
        }.take(topLimit)
    }
    val hotlistSongs = remember(rawHotlistSongs, hiddenSongIds, blockedArtists, hideExplicit, hideVideoSongs, hideYoutubeShorts, topLimit) {
        rawHotlistSongs.filter { r ->
            !StudioRuntimeBridge.isTrackBlocked(
                id = r.videoId,
                artist = r.artist,
                isExplicit = r.metadata["isExplicit"] == "true",
                isVideo = r.metadata["isVideo"] == "true",
                durationSec = if (r.durationMs > 0L) (r.durationMs / 1000L).toInt() else null,
                state = studioSnap
            )
        }.take(topLimit)
    }

    val offlineHomePool = remember(
        recentSongs,
        allSongs,
        deviceLocalSongs,
        studioSnap.offlineHomeCached,
        studioSnap.offlineHomeDownloaded,
        studioSnap.offlineHomeDevice
    ) {
        buildList {
            if (studioSnap.offlineHomeCached) {
                addAll(recentSongs.filter { it.path.startsWith("online://") || it.album.equals("Online", ignoreCase = true) })
            }
            if (studioSnap.offlineHomeDownloaded) {
                addAll(allSongs)
            }
            if (studioSnap.offlineHomeDevice) {
                addAll(deviceLocalSongs)
            }
        }.distinctBy { it.id }
    }

    val popularPool = remember(mostPlayed, recentSongs, offlineHomePool) {
        (mostPlayed.ifEmpty { recentSongs.ifEmpty { offlineHomePool } }).take(8)
    }

    val showTasteOnboarding by viewModel.showTasteOnboarding.collectAsStateWithLifecycle()
    val selectedLanguages by viewModel.selectedLanguages.collectAsStateWithLifecycle()
    val selectedGenres by viewModel.selectedGenres.collectAsStateWithLifecycle()
    val selectedArtists by viewModel.selectedArtists.collectAsStateWithLifecycle()

    var showEditNameDialog by remember { mutableStateOf(false) }
    var nameInput by remember { mutableStateOf("") }
    var showSpeedDialAll by remember { mutableStateOf(false) }
    var showRecentsSheet by remember { mutableStateOf(false) }
    var showRecognizeDialog by remember { mutableStateOf(false) }

    val pendingHomeAction = com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.pendingHomeAction
    LaunchedEffect(pendingHomeAction) {
        when (com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.consumeHomeAction()) {
            "REFRESH" -> viewModel.refreshHomeFeed()
            "TASTE" -> viewModel.openTasteSelector()
            "SPEEDDIAL" -> showSpeedDialAll = true
            "RECENTS" -> showRecentsSheet = true
            "EDITNAME" -> showEditNameDialog = true
            "RECOGNIZE" -> showRecognizeDialog = true
        }
    }

    if (showTasteOnboarding) {
        TasteOnboardingDialog(
            initialLanguages = selectedLanguages,
            initialGenres = selectedGenres,
            initialArtists = selectedArtists,
            onDismiss = { viewModel.dismissTasteSelector() },
            onSave = { langs, genres, artists ->
                viewModel.saveUserTastePreferences(langs, genres, artists)
            }
        )
    }

    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    BackHandler(enabled = selectedCategory != "All") {
        viewModel.selectCategory("All")
    }
    val rawDisplayedDownloadedSongs by viewModel.displayedDownloadedSongs.collectAsStateWithLifecycle()
    val displayedDownloadedSongs = remember(rawDisplayedDownloadedSongs, hiddenSongIds, blockedArtists, hideExplicit, hideVideoSongs, hideYoutubeShorts) {
        rawDisplayedDownloadedSongs.filter { s ->
            !StudioRuntimeBridge.isTrackBlocked(
                id = s.videoId ?: s.id,
                artist = s.artist,
                durationSec = if (s.duration > 0L) (s.duration / 1000L).toInt() else null,
                state = studioSnap
            )
        }
    }
    val categories = remember {
        listOf(
            "All",
            "Energize",
            "Relax",
            "Workout",
            "Focus",
            "Party",
            "Romance",
            "Sad",
            "Sleep",
            "Deep Focus",
            "Acoustic Chill",
            "Late Night",
            "Discoveries",
            "Hip Hop",
            "Chill",
            "Pop"
        )
    }

    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..20 -> "Good evening"
            else -> "Late night"
        }
    }

    // Build unified OpenTune Speed Dial items: 3 local anchors + 2:1 interleaved fresh AI recos vs local
    val speedDialItems = remember(mostPlayed, favoriteSongs, recentSongs, recommendations, feedGeneration) {
        val localCombined = (mostPlayed + favoriteSongs + recentSongs).distinctBy { it.id }
        val localDial = localCombined.mapIndexed { idx, song ->
            OpenTuneSpeedDialItem(
                id = "local_${song.id}",
                title = song.title,
                subtitle = song.artist,
                thumbnailUrl = song.albumArt,
                onPlay = {
                    viewModel.playSong(localCombined, idx)
                    onNavigateToNowPlaying()
                }
            )
        }
        val onlineDial = recommendations.mapIndexed { idx, reco ->
            OpenTuneSpeedDialItem(
                id = "reco_${reco.videoId}",
                title = reco.title,
                subtitle = reco.artist,
                thumbnailUrl = reco.thumbnailUrl,
                onPlay = {
                    viewModel.playRecommendedSongs(recommendations, idx)
                    onNavigateToNowPlaying()
                }
            )
        }
        val anchors = localDial.take(3)
        val remainingLocal = localDial.drop(3).let { rest ->
            if (rest.size > 1 && feedGeneration > 0) {
                val shift = feedGeneration % rest.size
                rest.drop(shift) + rest.take(shift)
            } else {
                rest
            }
        }
        val rotatedOnline = onlineDial.let { recos ->
            if (recos.size > 1 && feedGeneration > 0) {
                val shift = (feedGeneration * 3) % recos.size
                recos.drop(shift) + recos.take(shift)
            } else {
                recos
            }
        }
        val interleaved = mutableListOf<OpenTuneSpeedDialItem>()
        interleaved.addAll(anchors)
        var oi = 0
        var li = 0
        while (interleaved.size < 27 && (oi < rotatedOnline.size || li < remainingLocal.size)) {
            repeat(2) {
                if (oi < rotatedOnline.size && interleaved.size < 27) {
                    interleaved.add(rotatedOnline[oi++])
                }
            }
            if (li < remainingLocal.size && interleaved.size < 27) {
                interleaved.add(remainingLocal[li++])
            }
        }
        interleaved.distinctBy { "${it.title.lowercase()}_${it.subtitle.lowercase()}" }.take(27)
    }

    if (showSpeedDialAll) {
        OpenTuneSpeedDialFullDialog(
            items = speedDialItems,
            onDismiss = { showSpeedDialAll = false }
        )
    }

    if (showRecentsSheet) {
        val recentsPool = remember(recentSongs, mostPlayed, allSongs) {
            (recentSongs + mostPlayed + allSongs).distinctBy { it.id }
        }
        OpenTuneRecentsBottomSheet(
            recentSongs = recentsPool,
            onPlaySongAt = { idx ->
                viewModel.playSong(recentsPool, idx)
                onNavigateToNowPlaying()
            },
            onDismiss = { showRecentsSheet = false }
        )
    }

    if (com.myplayer.app.BuildConfig.DEBUG && showRecognizeDialog) {
        OpenTuneRecognizeDialog(
            shazamRecognizer = viewModel.shazamRecognizer,
            onPlayMatchedSong = { title, artist, coverUrl ->
                viewModel.playRecognizedSong(title, artist, coverUrl) {
                    onNavigateToNowPlaying()
                }
            },
            onDismiss = { showRecognizeDialog = false }
        )
    }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            icon = { Icon(Icons.Filled.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Set Display Name", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Enter your name to personalize your player experience:")
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            cursorColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Your Name", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (nameInput.isNotBlank()) {
                            viewModel.setUserName(nameInput.trim())
                        }
                        showEditNameDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditNameDialog = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    var showDevPlaylistSheet by remember { mutableStateOf(false) }
    val devPlaylist = MyPlayerDeveloperPlaylistManager.playlist
    val isDevPlaylistLoading = MyPlayerDeveloperPlaylistManager.isLoading

    LaunchedEffect(Unit) {
        MyPlayerDeveloperPlaylistManager.fetchIfNeeded(context)
    }

    if (showDevPlaylistSheet && devPlaylist != null) {
        DeveloperPlaylistModalSheet(
            playlist = devPlaylist,
            isLoading = isDevPlaylistLoading,
            onDismiss = { showDevPlaylistSheet = false },
            onRefresh = { MyPlayerDeveloperPlaylistManager.fetchIfNeeded(context, force = true) },
            onPlayTrack = { songs, idx ->
                viewModel.playDeveloperPlaylist(songs, idx)
                onNavigateToNowPlaying()
            }
        )
    }

    val jumpBackInSongs = remember(offlineHomePool, popularPool, studioSnap.offlineHomeCached, studioSnap.offlineHomeDownloaded, studioSnap.offlineHomeDevice) {
        if (!studioSnap.offlineHomeCached && !studioSnap.offlineHomeDownloaded && !studioSnap.offlineHomeDevice) {
            emptyList()
        } else {
            (offlineHomePool.ifEmpty { popularPool }).take(8)
        }
    }

    val useLastListen = studioSnap.quickPicksMode == StudioQuickPicksMode.LAST_LISTEN && recentSongs.isNotEmpty()
    val quickPicksSource = remember(useLastListen, recentSongs, recommendations) {
        if (useLastListen) {
            recentSongs.take(20).map { s ->
                RecommendationSong(
                    videoId = s.videoId ?: s.id,
                    title = s.title,
                    artist = s.artist,
                    album = s.album,
                    durationMs = s.duration,
                    thumbnailUrl = s.albumArt.orEmpty()
                )
            }
        } else {
            recommendations
        }
    }
    val orderedSectionIds = remember(studioSnap.randomizeHomeOrder, feedGeneration) {
        val base = listOf("speed_dial", "daylist", "dev_playlist", "quick_picks", "mixes", "jump_back_in")
        if (studioSnap.randomizeHomeOrder) {
            base.shuffled(kotlin.random.Random(feedGeneration.toLong() + 17L))
        } else {
            base
        }
    }

    PullToRefreshBox(
        isRefreshing = isLoadingRecommendations,
        onRefresh = {
            viewModel.refreshHomeFeed()
            MyPlayerDeveloperPlaylistManager.fetchIfNeeded(context, force = true)
        },
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPadding + 28.dp)
    ) {
        // ── OpenTune + MyPlayer Merged Greeting & Top Action Bar ─────────────
        item(key = "home_top_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            nameInput = userName
                            showEditNameDialog = true
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.inside_logo),
                        contentDescription = null,
                        modifier = Modifier.size(42.dp)
                    )
                    Column {
                        if (studioSnap.showHomeGreeting) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = greeting,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (studioSnap.festivalTouches) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = Color(0xFFF59E0B),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = userName.ifBlank { "MyPlayer" },
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Right Action Glass Buttons: Listen Together | Shazam Recognize | Refresh | Theme
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isLiquidGlassTop = ThemeState.isLiquidGlassTheme
                    if (studioSnap.listenTogetherInTopBar) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .then(
                                    if (isLiquidGlassTop) {
                                        Modifier.liquidGlassSurface(
                                            borderRadius = 20.dp,
                                            shape = CircleShape,
                                            tintColor = Color(0x4D0C1710),
                                            refractionStrength = 1.25f,
                                            dispersionStrength = 1.20f,
                                            elevation = 12.dp
                                        )
                                    } else {
                                        Modifier
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .then(
                                                if (ThemeState.isCrimsonTheme) Modifier.border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), CircleShape)
                                                else Modifier
                                            )
                                    }
                                )
                                .clickable { MyPlayerDeepLinkRouter.dispatch("myplayer://syncplay") },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Groups,
                                contentDescription = "Listen together",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    // 1. Shazam Recognize ("What's this song?") - debug only
                    if (com.myplayer.app.BuildConfig.DEBUG) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .then(
                                    if (isLiquidGlassTop) {
                                        Modifier.liquidGlassSurface(
                                            borderRadius = 20.dp,
                                            shape = CircleShape,
                                            tintColor = Color(0x4D0C1710),
                                            refractionStrength = 1.25f,
                                            dispersionStrength = 1.20f,
                                            elevation = 12.dp
                                        )
                                    } else {
                                        Modifier
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .then(
                                                if (ThemeState.isCrimsonTheme) Modifier.border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), CircleShape)
                                                else Modifier
                                            )
                                    }
                                )
                                .clickable { showRecognizeDialog = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = "Recognize song nearby",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    
                    // 2. Refresh Home Feed button
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .then(
                                if (isLiquidGlassTop) {
                                    Modifier.liquidGlassSurface(
                                        borderRadius = 20.dp,
                                        shape = CircleShape,
                                        tintColor = Color(0x4D0C1710),
                                        refractionStrength = 1.25f,
                                        dispersionStrength = 1.20f,
                                        elevation = 12.dp
                                    )
                                } else {
                                    Modifier
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .then(
                                            if (ThemeState.isCrimsonTheme) Modifier.border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), CircleShape)
                                            else Modifier
                                        )
                                }
                            )
                            .clickable(enabled = !isLoadingRecommendations) { viewModel.refreshHomeFeed() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLoadingRecommendations) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh Home Feed",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // 3. Day / Night Theme Switcher (Original UI only — Crimson UI is Light Mode only)
                    if (!ThemeState.isCrimsonTheme) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .then(
                                    if (isLiquidGlassTop) {
                                        Modifier.liquidGlassSurface(
                                            borderRadius = 20.dp,
                                            shape = CircleShape,
                                            tintColor = Color(0x4D0C1710),
                                            refractionStrength = 1.25f,
                                            dispersionStrength = 1.20f,
                                            elevation = 12.dp
                                        )
                                    } else {
                                        Modifier
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .then(
                                                if (ThemeState.isCrimsonTheme) Modifier.border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), CircleShape)
                                                else Modifier
                                            )
                                    }
                                )
                                .clickable { ThemeState.toggle() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (ThemeState.isDarkMode) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                contentDescription = "Switch Theme",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }                    
                }
            }
        }

        // ── Studio Home Search Bar ───────────────────────────────────────────
        if (studioSnap.showHomeSearchBar) {
            item(key = "home_search_bar") {
                val searchShape = themeShape(24.dp)
                val isLiquidGlassSearch = ThemeState.isLiquidGlassTheme
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                        .liquidGlassIfActive(borderRadius = 24.dp, shape = searchShape)
                        .clip(searchShape)
                        .background(if (isLiquidGlassSearch) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .then(
                            if (isLiquidGlassSearch || !ThemeState.isCrimsonTheme) Modifier
                            else Modifier.border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), searchShape)
                        )
                        .clickable { MyPlayerDeepLinkRouter.dispatch("myplayer://search") }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Search songs, artists, albums...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // ── OpenTune Streak & Quick Stats Pill Row ───────────────────────────
        if (OpenTuneUiPrefs.showStreakPill) {
            item(key = "home_streak_row") {
                val isCrimsonStreak = ThemeState.isCrimsonTheme
                val streakBlock = if (isCrimsonStreak) crimsonPosterBlock(3) else null
                val streakShape = themeShape(18.dp)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = if (isCrimsonStreak) 10.dp else 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .crimsonPosterBand(0, topBorder = true, bottomBorder = false)
                        .padding(bottom = 4.dp)
                ) {
                    item {
                        val isLiquidGlassStreak = ThemeState.isLiquidGlassTheme
                        Surface(
                            shape = streakShape,
                            color = if (isLiquidGlassStreak) Color.Transparent else (streakBlock?.bg ?: MaterialTheme.colorScheme.surfaceContainerHigh),
                            border = if (isLiquidGlassStreak || !isCrimsonStreak) null else BorderStroke(
                                2.dp,
                                streakBlock?.border ?: MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = if (isLiquidGlassStreak) {
                                Modifier.liquidGlassSurface(
                                    borderRadius = 18.dp,
                                    shape = streakShape,
                                    tintColor = Color(0x500C1710),
                                    refractionStrength = 1.15f,
                                    dispersionStrength = 1.10f,
                                    elevation = 10.dp
                                )
                            } else {
                                Modifier.brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = if (streakBlock != null) streakBlock.fg else Color(0xFFF97316),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Daily Listening Streak Active",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = streakBlock?.fg ?: MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // ── Category & Mood Filter Pills ─────────────────────────────────────
        item(key = "home_category_pills") {
            val isCrimson = ThemeState.isCrimsonTheme
            val chipShape = themeShape(24.dp)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = if (isCrimson) 12.dp else 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .crimsonPosterBand(0, topBorder = false, bottomBorder = true)
            ) {
                item {
                    val tasteBlock = if (isCrimson) crimsonPosterBlock(3) else null
                    val isLiquidGlassChip = ThemeState.isLiquidGlassTheme
                    AssistChip(
                        onClick = { viewModel.openTasteSelector() },
                        label = { Text("Music Taste", fontWeight = if (isCrimson) FontWeight.ExtraBold else FontWeight.SemiBold) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.AutoAwesome,
                                contentDescription = "Customize Music Taste",
                                tint = tasteBlock?.fg ?: MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (isLiquidGlassChip) Color.Transparent else (tasteBlock?.bg ?: MaterialTheme.colorScheme.surfaceContainerHigh),
                            labelColor = tasteBlock?.fg ?: MaterialTheme.colorScheme.onSurface
                        ),
                        border = if (isLiquidGlassChip || !isCrimson) null else BorderStroke(
                            2.dp,
                            tasteBlock?.border ?: MaterialTheme.colorScheme.outlineVariant
                        ),
                        shape = chipShape,
                        modifier = if (isLiquidGlassChip) {
                            Modifier.liquidGlassSurface(
                                borderRadius = 24.dp,
                                shape = chipShape,
                                tintColor = Color(0x4D0C1710),
                                refractionStrength = 1.15f,
                                dispersionStrength = 1.10f,
                                elevation = 10.dp
                            )
                        } else {
                            Modifier.brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
                        }
                    )
                }

                itemsIndexed(categories) { catIdx, category ->
                    val isSelected = category == selectedCategory
                    val catBlock = if (isCrimson) crimsonPosterBlock(catIdx + 1) else null
                    val pillBg by animateColorAsState(
                        targetValue = when {
                            catBlock != null && isSelected -> CrimsonGold
                            catBlock != null -> Color.White
                            isSelected -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        label = "pillBg_$category"
                    )
                    val textTint by animateColorAsState(
                        targetValue = when {
                            catBlock != null -> CrimsonDayInk
                            isSelected -> MaterialTheme.colorScheme.onPrimary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        label = "textTint_$category"
                    )

                    val isLiquidGlassPill = ThemeState.isLiquidGlassTheme
                    Box(
                        modifier = Modifier
                            .then(
                                if (isLiquidGlassPill && !isSelected) {
                                    Modifier.liquidGlassSurface(
                                        borderRadius = 24.dp,
                                        shape = chipShape,
                                        tintColor = Color(0x4D0C1710),
                                        refractionStrength = 1.15f,
                                        dispersionStrength = 1.10f,
                                        elevation = 10.dp
                                    )
                                } else {
                                    Modifier
                                        .brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
                                        .clip(chipShape)
                                        .background(pillBg)
                                        .then(
                                            when {
                                                isCrimson -> Modifier.border(
                                                    BorderStroke(2.dp, CrimsonDayInk),
                                                    chipShape
                                                )
                                                else -> Modifier
                                            }
                                        )
                                }
                            )
                            .bouncyPopClick { viewModel.selectCategory(category) }
                            .padding(horizontal = 18.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = category,
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = textTint
                        )
                    }
                }
            }
        }

        if (selectedCategory == "All") {
            if (studioSnap.showWrappedCard) {
                item(key = "studio_wrapped_card") {
                    val cardShape = themeShape(22.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                            .clip(cardShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF5E1C5C), Color(0xFF15558A))
                                )
                            )
                            .clickable { MyPlayerDeepLinkRouter.dispatch("myplayer://library/replay") }
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "YOUR REPLAY & WRAPPED",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp
                                ),
                                color = Color.White.copy(alpha = 0.82f)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "See your top tracks & listening stats",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = Color.White
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            for (sectionId in orderedSectionIds) {
                when (sectionId) {
                    "speed_dial" -> {
                        // ── 1. Speed Dial (3x3 Paged Square Grid) ───────────────
                        if (OpenTuneUiPrefs.showSpeedDialOnHome && speedDialItems.isNotEmpty()) {
                            item(key = "opentune_speed_dial") {
                                OpenTuneSpeedDialSection(
                                    items = speedDialItems,
                                    userName = userName,
                                    onOpenAll = { showSpeedDialAll = true },
                                    isRefreshing = isLoadingRecommendations,
                                    onRefresh = { viewModel.refreshHomeFeed() }
                                )
                            }
                        }
                    }

                    "daylist" -> {
                        // ── 2. Daylist Hero Banner ──────────────────────────────
                        if (OpenTuneUiPrefs.showDaylistOnHome && recommendations.isNotEmpty()) {
                            item(key = "opentune_daylist_hero") {
                                OpenTuneDaylistHeroCard(
                                    songs = recommendations,
                                    onPlayMix = {
                                        viewModel.playRecommendedSongs(recommendations, 0)
                                        onNavigateToNowPlaying()
                                    }
                                )
                            }
                        }
                    }

                    "dev_playlist" -> {
                        // ── 2.5. Live Developer's Playlist (Vercel /api/developer-playlist) ──
                        if (devPlaylist != null || isDevPlaylistLoading) {
                            item(key = "developer_playlist_section") {
                                DeveloperPlaylistHomeSection(
                                    playlist = devPlaylist,
                                    isLoading = isDevPlaylistLoading,
                                    onPlayTrack = { songs, idx ->
                                        viewModel.playDeveloperPlaylist(songs, idx)
                                        onNavigateToNowPlaying()
                                    },
                                    onOpenAll = { showDevPlaylistSheet = true },
                                    onRefresh = { MyPlayerDeveloperPlaylistManager.fetchIfNeeded(context, force = true) }
                                )
                            }
                        }
                    }

                    "quick_picks" -> {
                        // ── 3. Quick Picks / Last Listen (4-Row Horizontal Pager) ──
                        if (OpenTuneUiPrefs.showQuickPicksOnHome && quickPicksSource.isNotEmpty()) {
                            item(key = "opentune_quick_picks") {
                                OpenTuneQuickPicksSection(
                                    songs = quickPicksSource,
                                    currentPlayingId = currentSong?.videoId ?: currentSong?.id,
                                    onPlaySongAt = { index ->
                                        if (useLastListen) {
                                            viewModel.playSong(recentSongs.take(20), index)
                                        } else {
                                            viewModel.playRecommendedSongs(recommendations, index)
                                        }
                                        onNavigateToNowPlaying()
                                    },
                                    onOpenRecents = { showRecentsSheet = true },
                                    onPlayAll = {
                                        if (useLastListen) {
                                            viewModel.playSong(recentSongs.take(20), 0)
                                        } else {
                                            viewModel.playRecommendedSongs(recommendations, 0)
                                        }
                                        onNavigateToNowPlaying()
                                    }
                                )
                            }
                        }
                    }

                    "mixes" -> {
                        // ── 4. "Made For You Today" Mixes Shelf ─────────────────
                        if (OpenTuneUiPrefs.showMixesOnHome && (recommendations.isNotEmpty() || hotlistSongs.isNotEmpty())) {
                            item(key = "opentune_made_for_you_mixes") {
                                OpenTuneMadeForYouMixesShelf(
                                    recommendations = recommendations,
                                    hotlistSongs = hotlistSongs,
                                    onPlayMix = { mixSongs ->
                                        viewModel.playRecommendedSongs(mixSongs, 0)
                                        onNavigateToNowPlaying()
                                    }
                                )
                            }
                        }
                    }

                    "jump_back_in" -> {
                        // ── 5. MyPlayer Preserved: Jump Back In (Horizontal Scroll) ──────
                        if (jumpBackInSongs.isNotEmpty()) {
                            item(key = "jump_back_in_header") {
                                val isCrimsonJbi = ThemeState.isCrimsonTheme
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .crimsonPosterBand(4, topBorder = true, bottomBorder = false)
                                        .padding(horizontal = 20.dp, vertical = if (isCrimsonJbi) 12.dp else 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Jump Back In",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = if (isCrimsonJbi) FontWeight.ExtraBold else FontWeight.Bold
                                        ),
                                        color = if (isCrimsonJbi) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            item(key = "jump_back_in_row") {
                                val isCrimsonJbi = ThemeState.isCrimsonTheme
                                val jumpBackInListState = rememberLazyListState()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .crimsonPosterBand(4, topBorder = false, bottomBorder = true)
                                ) {
                                    LazyRow(
                                        state = jumpBackInListState,
                                        contentPadding = PaddingValues(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(if (isSmallGrid) 12.dp else 16.dp),
                                        modifier = Modifier.padding(vertical = if (isCrimsonJbi) 12.dp else 8.dp)
                                    ) {
                                        itemsIndexed(jumpBackInSongs, key = { index, song -> "jbi_${song.id}_$index" }) { index, song ->
                                            JumpBackInCard(
                                                song = song,
                                                isPlaying = currentSong?.id == song.id,
                                                posterBlockIndex = index,
                                                compact = isSmallGrid,
                                                modifier = Modifier.carouselSlidePop(jumpBackInListState, index),
                                                onClick = {
                                                    viewModel.playSong(jumpBackInSongs, index)
                                                    onNavigateToNowPlaying()
                                                }
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                }
                            }
                        }
                    }
                }
            }

            // ── 6. MyPlayer Preserved: Your Quick Mixes (2x2 Bento Tiles) ────
            // ── 7. MyPlayer Preserved: Recommended For You Track List ────────
            item(key = "recommended_for_you_header") {
                val isCrimsonRec = ThemeState.isCrimsonTheme
                val recBtnBlock = if (isCrimsonRec) crimsonPosterBlock(2) else null
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recommended For You",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = if (isCrimsonRec) FontWeight.ExtraBold else FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Button(
                        onClick = {
                            if (recommendations.isNotEmpty()) {
                                viewModel.playRecommendedSongs(recommendations, 0)
                                onNavigateToNowPlaying()
                            } else if (allSongs.isNotEmpty()) {
                                viewModel.playSong(allSongs, 0)
                                onNavigateToNowPlaying()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (ThemeState.isLiquidGlassTheme) Color.Transparent else recBtnBlock?.bg ?: MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (ThemeState.isLiquidGlassTheme) Color.White else recBtnBlock?.fg ?: MaterialTheme.colorScheme.onSurface
                        ),
                        border = if (ThemeState.isLiquidGlassTheme) null else recBtnBlock?.let { BorderStroke(2.dp, it.border) },
                        shape = themeShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(36.dp)
                            .brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
                            .liquidGlassPill(
                                shape = themeShape(20.dp),
                                borderRadius = 20.dp,
                                accentColor = ThemeState.liquidGlassBackdrop.primaryAccent,
                                active = true
                            )
                    ) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (ThemeState.isLiquidGlassTheme) Color.White else recBtnBlock?.fg ?: MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Play all", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (recommendations.isNotEmpty()) {
                itemsIndexed(recommendations.take(12), key = { index, reco -> "${reco.videoId}_$index" }) { index, reco ->
                    val isPlaying = currentSong?.videoId == reco.videoId || currentSong?.id == reco.videoId
                    StitchTrackRow(
                        title = reco.title,
                        artist = reco.artist,
                        album = reco.album,
                        artUri = reco.thumbnailUrl,
                        durationMs = reco.durationMs,
                        isPlaying = isPlaying,
                        posterBlockIndex = index,
                        modifier = Modifier.padding(horizontal = 12.dp).slidePopIn(index),
                        onPlayNext = {
                            viewModel.playRecommendedSongNext(reco)
                            Toast.makeText(context, "Playing next: ${reco.title}", Toast.LENGTH_SHORT).show()
                        },
                        onAddToQueue = {
                            viewModel.addRecommendedSongToQueue(reco)
                            Toast.makeText(context, "Added to queue: ${reco.title}", Toast.LENGTH_SHORT).show()
                        },
                        onClick = {
                            viewModel.playRecommendedSongs(recommendations, index)
                            onNavigateToNowPlaying()
                        }
                    )
                }
            } else if (allSongs.isNotEmpty()) {
                itemsIndexed(allSongs.take(12), key = { index, s -> "all_${s.id}_$index" }) { index, s ->
                    val isPlaying = currentSong?.id == s.id
                    StitchTrackRow(
                        title = s.title,
                        artist = s.artist,
                        album = s.album,
                        artUri = s.albumArt,
                        durationMs = s.duration,
                        isPlaying = isPlaying,
                        posterBlockIndex = index,
                        modifier = Modifier.padding(horizontal = 12.dp).slidePopIn(index),
                        onPlayNext = {
                            viewModel.playSongNext(s)
                            Toast.makeText(context, "Playing next: ${s.title}", Toast.LENGTH_SHORT).show()
                        },
                        onAddToQueue = {
                            viewModel.addSongToQueue(s)
                            Toast.makeText(context, "Added to queue: ${s.title}", Toast.LENGTH_SHORT).show()
                        },
                        onClick = {
                            viewModel.playSong(allSongs, index)
                            onNavigateToNowPlaying()
                        }
                    )
                }
            }
        } else {
            // ── Category Specific Mode (Energize, Relax, Workout, Deep Focus, etc.) ─
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .liquidGlassPill(shape = CircleShape)
                                .clip(CircleShape)
                                .background(if (ThemeState.isLiquidGlassTheme) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { viewModel.selectCategory("All") },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to All",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = selectedCategory,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (recommendations.isNotEmpty()) {
                        Button(
                            onClick = {
                                viewModel.playCategoryRecommendations(recommendations, 0, selectedCategory)
                                onNavigateToNowPlaying()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MaterialTheme.colorScheme.primary,
                                contentColor = if (ThemeState.isLiquidGlassTheme) Color.White else MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .liquidGlassPill(
                                    shape = RoundedCornerShape(20.dp),
                                    borderRadius = 20.dp,
                                    accentColor = ThemeState.liquidGlassBackdrop.primaryAccent,
                                    active = true
                                )
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (ThemeState.isLiquidGlassTheme) Color.White else MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Play Mix",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (ThemeState.isLiquidGlassTheme) Color.White else MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }

            if (displayedDownloadedSongs.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Downloaded",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${displayedDownloadedSongs.size} songs",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                item {
                    val downloadedState = rememberLazyListState()
                    LazyRow(
                        state = downloadedState,
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (isSmallGrid) 12.dp else 16.dp),
                        modifier = Modifier.padding(vertical = 10.dp)
                    ) {
                        itemsIndexed(displayedDownloadedSongs, key = { index, song -> "dl_${song.id}_$index" }) { index, song ->
                            PopularSongCard(
                                song = song,
                                isPlaying = currentSong?.id == song.id,
                                compact = isSmallGrid,
                                modifier = Modifier.carouselSlidePop(downloadedState, index),
                                onClick = {
                                    viewModel.playSong(displayedDownloadedSongs, index)
                                    onNavigateToNowPlaying()
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            } else {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                            .liquidGlassIfActive(borderRadius = 18.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (ThemeState.isLiquidGlassTheme) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer)
                            .then(
                                if (ThemeState.isLiquidGlassTheme || !ThemeState.isCrimsonTheme) Modifier
                                else Modifier.border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(16.dp))
                            )
                            .padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "No downloaded $selectedCategory songs",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Stream from 30+ $selectedCategory recommendations below",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }

            if (recommendations.isEmpty() && isLoadingRecommendations) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Loading $selectedCategory tracks...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$selectedCategory Recommendations",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (recommendations.isNotEmpty()) {
                        Text(
                            text = "${recommendations.size} tracks",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item {
                val catRecoState = rememberLazyListState()
                LazyRow(
                    state = catRecoState,
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (isSmallGrid) 12.dp else 16.dp)
                ) {
                    if (recommendations.isNotEmpty()) {
                        itemsIndexed(recommendations.take(10), key = { index, reco -> "${reco.videoId}_$index" }) { index, reco ->
                            RecommendedSongCard(
                                song = reco,
                                isPlaying = currentSong?.videoId == reco.videoId || currentSong?.id == reco.videoId,
                                compact = isSmallGrid,
                                modifier = Modifier.carouselSlidePop(catRecoState, index),
                                onClick = {
                                    viewModel.playCategoryRecommendations(recommendations, index, selectedCategory)
                                    onNavigateToNowPlaying()
                                }
                            )
                        }
                    } else {
                        items(4) {
                            RecommendationPlaceholderCard(compact = isSmallGrid)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            if (recommendations.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "All $selectedCategory Tracks (${recommendations.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                itemsIndexed(recommendations, key = { index, s -> "${s.videoId}_$index" }) { index, reco ->
                    DarkRecommendationListItem(
                        index = index,
                        song = reco,
                        isPlaying = currentSong?.videoId == reco.videoId || currentSong?.id == reco.videoId,
                        onClick = {
                            viewModel.playCategoryRecommendations(recommendations, index, selectedCategory)
                            onNavigateToNowPlaying()
                        }
                    )
                }
                item {
                    Spacer(Modifier.height(16.dp))
                }
            }
        }

        if (allSongs.isEmpty() && recentSongs.isEmpty() && recommendations.isEmpty()) {
            item { DarkEmptyState() }
        }
    }
    }
}

@Composable
private fun RecommendationPlaceholderCard(compact: Boolean = false) {
    val cardW = if (compact) 126.dp else 156.dp
    val artS = if (compact) 102.dp else 132.dp
    Box(
        modifier = Modifier
            .width(cardW)
            .liquidGlassIfActive(borderRadius = 20.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (ThemeState.isLiquidGlassTheme) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer)
            .then(
                if (ThemeState.isLiquidGlassTheme || !ThemeState.isCrimsonTheme) Modifier
                else Modifier.border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(20.dp))
            )
            .padding(12.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .size(artS)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .width(90.dp)
                    .height(14.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
            )
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .width(60.dp)
                    .height(10.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
            )
        }
    }
}

@Composable
private fun RecommendedSongCard(
    song: RecommendationSong,
    isPlaying: Boolean,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isLiquidGlass = ThemeState.isLiquidGlassTheme
    val cardW = if (compact) 126.dp else 156.dp
    val artS = if (compact) 102.dp else 132.dp
    Box(
        modifier = modifier
            .width(cardW)
            .liquidGlassIfActive(
                borderRadius = 20.dp,
                tintColor = if (isPlaying) ThemeState.liquidGlassBackdrop.primaryAccent.copy(alpha = 0.24f) else Color(0x520B150E)
            )
            .clip(RoundedCornerShape(20.dp))
            .background(if (isLiquidGlass) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer)
            .then(
                when {
                    isLiquidGlass -> Modifier
                    isPlaying -> Modifier.border(
                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                        RoundedCornerShape(20.dp)
                    )
                    ThemeState.isCrimsonTheme -> Modifier.border(
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        RoundedCornerShape(20.dp)
                    )
                    else -> Modifier
                }
            )
            .bouncyPopClick(onClick = onClick)
            .padding(12.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .size(artS)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
                contentAlignment = Alignment.Center
            ) {
                AlbumArtImage(
                    uri = song.thumbnailUrl,
                    title = song.title,
                    artist = song.artist,
                    size = artS,
                    shape = RoundedCornerShape(14.dp),
                    iconSize = 44.dp
                )

                if (isPlaying) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedEqualizerBars(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = song.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(2.dp))

            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DarkRecommendationListItem(
    index: Int = 0,
    song: RecommendationSong,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    val durSec = (song.durationMs / 1000).coerceAtLeast(0L)
    val durText = if (durSec > 0) " • %d:%02d".format(durSec / 60, durSec % 60) else ""

    val isLiquidGlass = ThemeState.isLiquidGlassTheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .slidePopIn(index)
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .liquidGlassIfActive(
                borderRadius = 16.dp,
                tintColor = if (isPlaying) ThemeState.liquidGlassBackdrop.primaryAccent.copy(alpha = 0.22f) else Color(0x460B150E),
                elevation = if (isPlaying) 12.dp else 6.dp
            )
            .clip(RoundedCornerShape(16.dp))
            .background(if (isLiquidGlass) Color.Transparent else if (isPlaying) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
            .bouncyPopClick(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.width(34.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (isPlaying) {
                Icon(
                    Icons.Filled.Equalizer,
                    contentDescription = "Playing",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Text(
                    text = "%02d".format(index + 1),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${song.artist}$durText",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            Icons.Filled.MoreHoriz,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun PopularSongCard(
    song: SongEntity,
    isPlaying: Boolean,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isLiquidGlass = ThemeState.isLiquidGlassTheme
    val cardW = if (compact) 126.dp else 156.dp
    val artS = if (compact) 102.dp else 132.dp
    Box(
        modifier = modifier
            .width(cardW)
            .liquidGlassIfActive(
                borderRadius = 20.dp,
                tintColor = if (isPlaying) ThemeState.liquidGlassBackdrop.primaryAccent.copy(alpha = 0.24f) else Color(0x520B150E)
            )
            .clip(RoundedCornerShape(20.dp))
            .background(if (isLiquidGlass) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer)
            .then(
                when {
                    isLiquidGlass -> Modifier
                    isPlaying -> Modifier.border(
                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                        RoundedCornerShape(20.dp)
                    )
                    ThemeState.isCrimsonTheme -> Modifier.border(
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        RoundedCornerShape(20.dp)
                    )
                    else -> Modifier
                }
            )
            .bouncyPopClick(onClick = onClick)
            .padding(12.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .size(artS)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
                contentAlignment = Alignment.Center
            ) {
                AlbumArtImage(
                    uri = song.albumArt,
                    title = song.title,
                    artist = song.artist,
                    size = artS,
                    shape = RoundedCornerShape(14.dp),
                    iconSize = 44.dp
                )

                if (isPlaying) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedEqualizerBars(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(2.dp))

            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DarkEmptyState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(60.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .then(
                    if (ThemeState.isCrimsonTheme) Modifier.border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), CircleShape)
                    else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.LibraryMusic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
        }
        Spacer(Modifier.height(20.dp))
        Text("No music yet", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Text(
            "Search online to stream or download songs",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun AnimatedEqualizerBars(
    modifier: Modifier = Modifier.size(18.dp),
    color: Color = MaterialTheme.colorScheme.primary
) {
    val transition = rememberInfiniteTransition(label = "eqBars")
    val bar1 by transition.animateFloat(
        initialValue = 0.25f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "b1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.85f, targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(340), RepeatMode.Reverse), label = "b2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.4f, targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "b3"
    )

    Canvas(modifier = modifier) {
        val barWidth = size.width / 5f
        val maxH = size.height
        val heights = floatArrayOf(bar1, bar2, bar3)
        for (i in 0..2) {
            val h = (heights[i] * maxH).coerceAtLeast(barWidth)
            val x = i * (barWidth * 1.8f) + barWidth / 2f
            drawLine(
                color = color,
                start = Offset(x, maxH - (maxH - h) / 2f),
                end = Offset(x, (maxH - h) / 2f),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun JumpBackInCard(
    song: SongEntity,
    isPlaying: Boolean,
    posterBlockIndex: Int = 0,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isCrimson = ThemeState.isCrimsonTheme
    val block = if (isCrimson) crimsonPosterBlock(posterBlockIndex) else null
    val cardShape = themeShape(16.dp)
    val playShape = themeCircleOrSquare()
    val badgeShape = themeShape(12.dp)
    val jbiSize = if (compact) 118.dp else 144.dp
    Column(
        modifier = modifier
            .width(jbiSize)
            .bouncyPopClick(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(jbiSize)
                .then(
                    if (isCrimson) {
                        Modifier.brutalistShadow(offsetX = 4.dp, offsetY = 4.dp, enabled = true)
                    } else {
                        Modifier.shadow(10.dp, cardShape, spotColor = Color(0x20171C26))
                    }
                )
                .clip(cardShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .then(
                    if (isCrimson) {
                        Modifier.border(BorderStroke(2.5.dp, CrimsonDayInk), cardShape)
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            AlbumArtImage(
                uri = song.albumArt,
                title = song.title,
                artist = song.artist,
                size = jbiSize,
                shape = cardShape,
                iconSize = 52.dp
            )

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .then(
                        when {
                            ThemeState.isLiquidGlassTheme -> Modifier.liquidGlassPill(
                                shape = playShape,
                                accentColor = ThemeState.liquidGlassBackdrop.primaryAccent,
                                active = true
                            )
                            isCrimson -> Modifier.brutalistShadow(offsetX = 3.dp, offsetY = 3.dp, enabled = true)
                            else -> Modifier.shadow(6.dp, playShape, spotColor = Color(0x33000000))
                        }
                    )
                    .clip(playShape)
                    .background(
                        when {
                            ThemeState.isLiquidGlassTheme -> Color.Transparent
                            isCrimson -> CrimsonGold
                            else -> MaterialTheme.colorScheme.primary
                        }
                    )
                    .then(if (isCrimson) Modifier.border(BorderStroke(2.dp, CrimsonDayInk), playShape) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = if (ThemeState.isLiquidGlassTheme) Color.White else if (isCrimson) CrimsonDayInk else MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .liquidGlassPill(shape = badgeShape, borderRadius = 12.dp)
                    .clip(badgeShape)
                    .background(if (ThemeState.isLiquidGlassTheme) Color.Transparent else block?.badgeBg ?: MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f))
                    .then(if (isCrimson) Modifier.border(BorderStroke(1.5.dp, CrimsonDayInk), badgeShape) else Modifier)
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(themeCircleOrSquare())
                        .background(block?.badgeFg ?: MaterialTheme.colorScheme.primary)
                )
                Text(
                    text = "Recent",
                    fontSize = 10.sp,
                    fontWeight = if (isCrimson) FontWeight.ExtraBold else FontWeight.Medium,
                    color = block?.badgeFg ?: MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Text(
            text = song.title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (isCrimson) FontWeight.ExtraBold else FontWeight.SemiBold),
            color = if (isCrimson) Color.White else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = song.artist,
            style = MaterialTheme.typography.bodySmall,
            color = if (isCrimson) Color.White.copy(alpha = 0.88f) else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StitchTrackRow(
    title: String,
    artist: String,
    album: String?,
    artUri: String?,
    durationMs: Long,
    isPlaying: Boolean,
    posterBlockIndex: Int = 0,
    modifier: Modifier = Modifier,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val isCrimsonRow = ThemeState.isCrimsonTheme
    val isLiquidGlassRow = ThemeState.isLiquidGlassTheme
    val block = if (isCrimsonRow) crimsonPosterBlock(posterBlockIndex) else null
    val rowShape = themeShape(14.dp)
    val artShape = themeShape(10.dp)
    val rowBg = when {
        isLiquidGlassRow -> Color.Transparent
        block != null && isPlaying -> block.bg
        block != null -> Color.White
        isPlaying -> MaterialTheme.colorScheme.surfaceVariant
        else -> Color.Transparent
    }
    val titleColor = if (block != null && isPlaying) block.fg else MaterialTheme.colorScheme.onSurface
    val subColor = if (block != null && isPlaying) block.mutedFg else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = if (isCrimsonRow || isLiquidGlassRow) 4.dp else 0.dp)
            .brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
            .liquidGlassIfActive(
                borderRadius = 16.dp,
                shape = rowShape,
                tintColor = if (isPlaying) ThemeState.liquidGlassBackdrop.primaryAccent.copy(alpha = 0.24f) else Color(0x460B150E),
                elevation = if (isPlaying) 12.dp else 6.dp
            )
            .clip(rowShape)
            .background(rowBg)
            .then(
                if (isCrimsonRow) {
                    Modifier.border(BorderStroke(2.dp, CrimsonDayInk), rowShape)
                } else Modifier
            )
            .bouncyPopClick(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(artShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .then(if (isCrimsonRow) Modifier.border(BorderStroke(1.5.dp, CrimsonDayInk), artShape) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            AlbumArtImage(
                uri = artUri,
                title = title,
                artist = artist,
                size = 48.dp,
                shape = artShape,
                iconSize = 22.dp
            )

            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedEqualizerBars(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.SemiBold
                    ),
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isPlaying) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(block?.badgeBg ?: MaterialTheme.colorScheme.primary)
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = "$artist${if (!album.isNullOrBlank()) " • $album" else ""}",
                style = MaterialTheme.typography.bodySmall,
                color = subColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (durationMs > 0) {
            val minutes = (durationMs / 1000) / 60
            val seconds = (durationMs / 1000) % 60
            Text(
                text = String.format("%d:%02d", minutes, seconds),
                style = MaterialTheme.typography.labelSmall,
                color = subColor,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }

        Box {
            IconButton(
                onClick = { showMenu = true },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "More",
                    tint = subColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (showMenu) {
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    containerColor = if (isLiquidGlassRow) Color.Transparent else MaterialTheme.colorScheme.surface,
                    modifier = Modifier.liquidGlassDialogSurface(borderRadius = 16.dp)
                ) {
                    if (onPlayNext != null) {
                        DropdownMenuItem(
                            text = { Text("Play Next", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold) },
                            leadingIcon = { Icon(Icons.Filled.SkipNext, null, tint = MaterialTheme.colorScheme.primary) },
                            onClick = { showMenu = false; onPlayNext() }
                        )
                    }
                    if (onAddToQueue != null) {
                        DropdownMenuItem(
                            text = { Text("Add to Queue", color = MaterialTheme.colorScheme.onSurface) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                            onClick = { showMenu = false; onAddToQueue() }
                        )
                    }
                }
            }
        }
    }
}
