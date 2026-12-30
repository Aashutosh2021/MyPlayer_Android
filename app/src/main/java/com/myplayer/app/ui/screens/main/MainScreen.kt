package com.myplayer.app.ui.screens.main

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.widget.Toast
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import com.myplayer.app.ui.components.WhatsNewDialog
import com.myplayer.app.ui.components.WhatsNewRepository
import com.myplayer.app.ui.theme.DualUiInteractiveTourOverlay
import com.myplayer.app.ui.theme.DualUiTourPrefs
import androidx.navigation.compose.rememberNavController
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.myplayer.app.ui.components.MorphingBottomChrome
import com.myplayer.app.ui.components.rememberChromeScroll
import com.myplayer.app.ui.navigation.Screen
import com.myplayer.app.ui.screens.home.HomeScreen
import com.myplayer.app.ui.screens.library.LibraryScreen
import com.myplayer.app.ui.screens.library.PlaylistDetailScreen
import com.myplayer.app.ui.screens.nowplaying.NowPlayingScreen
import com.myplayer.app.ui.screens.search.SearchScreen
import com.myplayer.app.ui.screens.settings.SettingsScreen
import com.myplayer.app.ui.theme.CloudBlueBackground
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.myplayer.app.ui.myplayer.*

@Composable
fun MainScreen(viewModel: MainViewModel = hiltViewModel()) {
    val homeViewModel: com.myplayer.app.ui.screens.home.HomeViewModel = hiltViewModel()
    val myplayerState = rememberMyPlayerUiStateHolder()
    // Audio Lab -> real DSP for the whole UI lifetime (restores saved settings at app start).
    MyPlayerAudioLabEngineSync(myplayerState)
    val context = LocalContext.current
    var showStylePicker by remember { mutableStateOf(false) }
    var showWhatsNew by remember { mutableStateOf(false) }
    var showSeparateSoundDialog by remember { mutableStateOf(false) }
    var showMiniAddToPlaylist by remember { mutableStateOf(false) }
    var showDualUiTour by remember { mutableStateOf(DualUiTourPrefs.shouldShow(context)) }
    val miniArtistPrefs = remember(context) {
        context.applicationContext.getSharedPreferences("studio_mini_artist_prefs", android.content.Context.MODE_PRIVATE)
    }
    var subscribedArtists by remember {
        mutableStateOf(miniArtistPrefs.getStringSet("subscribed_artists", emptySet())?.toSet().orEmpty())
    }
    val savedUserEmail by com.myplayer.app.telemetry.MyPlayerTelemetry.userEmail.collectAsStateWithLifecycle()
    val accountDisplayName by homeViewModel.userName.collectAsStateWithLifecycle()
    var missingEmailInput by rememberSaveable { mutableStateOf("") }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val currentRoute = currentDestination?.route

    val currentSong by viewModel.currentSong.collectAsStateWithLifecycle()
    val currentOnlineSong by viewModel.currentOnlineSong.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    // NOTE: currentPosition is intentionally NOT collected here at the top of MainScreen!
    // Keeping currentPosition isolated prevents 500ms whole-screen recomposition passes
    // (Scaffold, NavHost, HomeScreen, FloatingNavBar).

    // Surface one-shot playback errors (e.g. a downloaded file that is no longer on disk).
    val playbackError by viewModel.playbackError.collectAsStateWithLifecycle()
    LaunchedEffect(playbackError) {
        playbackError?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearPlaybackError()
        }
    }

    val downloadError by viewModel.downloadError.collectAsStateWithLifecycle()
    LaunchedEffect(downloadError) {
        downloadError?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearDownloadError()
        }
    }

    val hasAnySong = currentSong != null || currentOnlineSong != null
    val displayTitle = currentSong?.title ?: currentOnlineSong?.title
    val displayArtist = currentSong?.artist ?: currentOnlineSong?.artist
    val displayArt = currentSong?.albumArt ?: currentOnlineSong?.thumbnailUrl

    // Firebase Remote Notifications auto-polling
    LaunchedEffect(Unit) {
        com.myplayer.app.ui.myplayer.MyPlayerRemoteNotificationManager.startAutoPolling(context)
    }

    // Funny mood / vibe-check streak tracker
    LaunchedEffect(displayTitle, displayArtist, isPlaying) {
        val title = displayTitle ?: ""
        val artist = displayArtist ?: ""
        val album = currentSong?.album ?: ""
        if (isPlaying && title.isNotBlank()) {
            viewModel.currentPosition.collect {
                com.myplayer.app.ui.myplayer.MyPlayerVibeCheckManager.onPlaybackTick(title, artist, album, isPlaying)
            }
        } else {
            com.myplayer.app.ui.myplayer.MyPlayerVibeCheckManager.onPlaybackTick(title, artist, album, isPlaying)
        }
    }

    val isOnNowPlaying = currentRoute == Screen.NowPlaying.route

    // Routes where the nav bar should be hidden
    val hideNavRoutes = setOf(Screen.NowPlaying.route, Screen.DualBud.route, Screen.SyncPlay.route, Screen.AudioPlayback.route, Screen.MyPlayerAudioLab.route, Screen.MyPlayerEqualizer.route, Screen.MyPlayerAppearance.route, Screen.RemoteNotifications.route, Screen.StemStudio.route, "playlist_detail/{playlistId}")
    val showNav = currentRoute != null && !hideNavRoutes.any { currentRoute.startsWith(it.split("{")[0]) }

    // Unified top-level tab navigation without saveState/restoreState sub-stack hijacking
    // (fixes clicking Library redirecting to Settings when Settings was opened from Library).
    val navigateToBottomTab: (String) -> Unit = remember(navController) {
        { route ->
            val activeRoute = navController.currentBackStackEntry?.destination?.route
            if (route != activeRoute) {
                if (route == Screen.Home.route) {
                    if (!navController.popBackStack(Screen.Home.route, inclusive = false)) {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                inclusive = true
                                saveState = false
                            }
                            launchSingleTop = true
                            restoreState = false
                        }
                    }
                } else {
                    navController.navigate(route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            inclusive = false
                            saveState = false
                        }
                        launchSingleTop = true
                        restoreState = false
                    }
                }
            }
        }
    }

    if (!myplayerState.onboardingDone) {
        MyPlayerOnboardingFlow(
            myplayerState = myplayerState,
            spotifyManager = homeViewModel.spotifyManager,
            youtubeManager = homeViewModel.youtubeManager,
            onComplete = { username, selectedArtists ->
                myplayerState.completeOnboarding(username, selectedArtists)
                homeViewModel.setUserName(username)
                homeViewModel.saveUserTastePreferences(
                    setOf("Hindi", "Punjabi"),
                    setOf("Bollywood", "Pop"),
                    selectedArtists
                )
                // What's New greets the user right after onboarding, never during it.
                if (WhatsNewRepository.shouldShow(context)) showWhatsNew = true
            }
        )
        return
    }

    // Strict mandatory email gate for existing users updating to this version.
    // Blocks Home, What's New, Dual UI Tour, and deep links until a valid email is saved.
    if (!com.myplayer.app.telemetry.MyPlayerTelemetry.isValidEmail(savedUserEmail)) {
        MyPlayerExistingUserEmailGateScreen(
            initialName = accountDisplayName.ifBlank { myplayerState.username },
            email = missingEmailInput,
            onEmailChange = { missingEmailInput = it },
            onSubmit = { validEmail ->
                com.myplayer.app.telemetry.MyPlayerTelemetry.registerUser(
                    name = accountDisplayName.ifBlank { myplayerState.username },
                    email = validEmail
                )
                Toast.makeText(context, "Email saved to Account", Toast.LENGTH_SHORT).show()
            }
        )
        return
    }

    if (showSeparateSoundDialog && com.myplayer.app.playback.AudioOutputRouterManager.MULTI_OUTPUT_ENABLED) {
        com.myplayer.app.ui.opentune.OpenTuneMultiOutputStudioDialog(
            onDismiss = { showSeparateSoundDialog = false }
        )
    }

    if (showWhatsNew) {
        WhatsNewDialog(
            onDismiss = {
                showWhatsNew = false
                WhatsNewRepository.markSeen(context)
            }
        )
    }

    if (!showWhatsNew && showDualUiTour) {
        Dialog(
            onDismissRequest = { /* Strictly click-gated until walkthrough completes */ },
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false
            )
        ) {
            DualUiInteractiveTourOverlay(
                onComplete = {
                    DualUiTourPrefs.markCompleted(context)
                    showDualUiTour = false
                }
            )
        }
    }

    if (showStylePicker) {
        Dialog(
            onDismissRequest = { showStylePicker = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            MyPlayerPlayerStylesPickerScreen(
                myplayerState = myplayerState,
                previewTitle = displayTitle ?: "Khat",
                previewArtist = displayArtist ?: "Navjot Ahuja",
                previewArtUri = displayArt,
                onBack = { showStylePicker = false }
            )
        }
    }

    // Remote push notification handling & deep redirect to settings
    LaunchedEffect(com.myplayer.app.ui.myplayer.MyPlayerRemoteNotificationManager.pendingNavigateToSettings) {
        if (com.myplayer.app.ui.myplayer.MyPlayerRemoteNotificationManager.pendingNavigateToSettings) {
            com.myplayer.app.ui.myplayer.MyPlayerRemoteNotificationManager.pendingNavigateToSettings = false
            navigateToBottomTab(Screen.Settings.route)
        }
    }

    // Universal myplayer:// Deep Link Router (Push Notifications, Popups & External Links)
    val pendingDeepLink = com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.pendingDeepLink
    LaunchedEffect(pendingDeepLink) {
        val url = com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.consume()
        if (!url.isNullOrBlank()) {
            com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.execute(
                rawUrl = url,
                context = context,
                navController = navController,
                myplayerState = myplayerState,
                navigateToBottomTab = { route -> navigateToBottomTab(route) },
                onOpenStylePicker = { showStylePicker = true },
                onReplayTour = { showDualUiTour = true },
                onOpenWhatsNew = { showWhatsNew = true },
                onOpenSeparateSound = {
                    if (com.myplayer.app.playback.AudioOutputRouterManager.MULTI_OUTPUT_ENABLED) {
                        showSeparateSoundDialog = true
                    }
                }
            )
        }
    }

    val pendingPlaybackAction = com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.pendingPlaybackAction
    LaunchedEffect(pendingPlaybackAction) {
        val action = com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.consumePlaybackAction()
        if (!action.isNullOrBlank()) {
            when {
                action == "PLAYPAUSE" -> viewModel.playPause()
                action == "NEXT" -> viewModel.skipToNext()
                action == "PREV" -> viewModel.skipToPrevious()
                action.startsWith("PLAY:") -> {
                    val parts = action.removePrefix("PLAY:").split("|", limit = 3)
                    viewModel.playOnlineTrackById(
                        videoId = parts.getOrNull(0).orEmpty(),
                        title = parts.getOrNull(1),
                        artist = parts.getOrNull(2)
                    )
                }
                action.startsWith("PLAY_PLAYLIST:") -> {
                    val playlistId = action.removePrefix("PLAY_PLAYLIST:")
                    viewModel.playExternalYouTubePlaylist(playlistId)
                    navController.navigate(Screen.NowPlaying.route) { launchSingleTop = true }
                }
                action.startsWith("PLAY_QUERY:") -> {
                    val query = action.removePrefix("PLAY_QUERY:")
                    viewModel.searchAndPlayExternalQuery(query)
                    navController.navigate(Screen.NowPlaying.route) { launchSingleTop = true }
                }
                action.startsWith("LOCAL_URI:") -> {
                    val uriStr = action.removePrefix("LOCAL_URI:")
                    viewModel.playLocalAudioUri(context, uriStr)
                    navController.navigate(Screen.NowPlaying.route) { launchSingleTop = true }
                }
            }
        }
    }

    com.myplayer.app.ui.myplayer.MyPlayerRemoteNotificationManager.activeRemotePopup?.let { remoteNotif ->
        com.myplayer.app.ui.myplayer.MyPlayerRemoteNotificationPopupDialog(
            notification = remoteNotif,
            onDismiss = {
                com.myplayer.app.ui.myplayer.MyPlayerRemoteNotificationManager.dismissActivePopup(context)
            },
            onNavigateToSettings = {
                com.myplayer.app.ui.myplayer.MyPlayerRemoteNotificationManager.dismissActivePopup(context)
                navigateToBottomTab(Screen.Settings.route)
            }
        )
    }

    com.myplayer.app.ui.myplayer.MyPlayerVibeCheckManager.activePopup?.let { event ->
        com.myplayer.app.ui.myplayer.MyPlayerVibeCheckPopupDialog(
            event = event,
            onDismiss = { com.myplayer.app.ui.myplayer.MyPlayerVibeCheckManager.dismissPopup() },
            onSwitchVibeClick = { viewModel.switchVibeFromPopup(event.category) }
        )
    }

    // Content draws behind the transparent miniplayer + navbar; screens get the bar height as list padding.
    val density = androidx.compose.ui.platform.LocalDensity.current
    var barHeight by remember { mutableStateOf(0.dp) }
    val chromeScroll = rememberChromeScroll()

    val currentArtistName = displayArtist?.trim().orEmpty()
    val isCurrentArtistSubscribed = currentArtistName.isNotBlank() &&
        subscribedArtists.any { it.equals(currentArtistName, ignoreCase = true) }

    if (showMiniAddToPlaylist) {
        val libraryVm: com.myplayer.app.ui.screens.library.LibraryViewModel = hiltViewModel()
        val playlists by libraryVm.playlists.collectAsStateWithLifecycle()
        AlertDialog(
            onDismissRequest = { showMiniAddToPlaylist = false },
            title = { Text("Add to Playlist") },
            text = {
                if (playlists.isEmpty()) {
                    Text(
                        text = "No playlists yet. Open Library to create your first playlist.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                    ) {
                        items(playlists, key = { it.id }) { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val local = currentSong
                                        val online = currentOnlineSong
                                        val isLocalDeviceFile = local != null && (
                                            local.path.startsWith("/") ||
                                                local.path.startsWith("content://") ||
                                                local.path.startsWith("file://")
                                            )
                                        val playable = when {
                                            isLocalDeviceFile && local != null ->
                                                com.myplayer.app.data.repository.PlayableSong.Local(local)
                                            online != null && online.videoId.isNotBlank() ->
                                                com.myplayer.app.data.repository.PlayableSong.Online(
                                                    id = online.videoId,
                                                    title = online.title.ifBlank { local?.title ?: "Unknown Title" },
                                                    artist = online.artist.ifBlank { local?.artist ?: "Unknown Artist" },
                                                    durationMs = online.durationMs.takeIf { it > 0L } ?: (local?.duration ?: 0L),
                                                    thumbnailUrl = online.thumbnailUrl.ifBlank { local?.albumArt }
                                                )
                                            local != null ->
                                                com.myplayer.app.data.repository.PlayableSong.Local(local)
                                            else -> null
                                        }
                                        if (playable != null) {
                                            libraryVm.addSongToPlaylist(playlist.id, playable)
                                            Toast.makeText(context, "Added to ${playlist.name}", Toast.LENGTH_SHORT).show()
                                        }
                                        showMiniAddToPlaylist = false
                                    }
                                    .padding(vertical = 12.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (playlists.isEmpty()) {
                    TextButton(onClick = {
                        showMiniAddToPlaylist = false
                        navigateToBottomTab(Screen.Library.route)
                    }) {
                        Text("Open Library")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showMiniAddToPlaylist = false }) {
                    Text("Close")
                }
            }
        )
    }

    // Expand the dock automatically and update active screen for telemetry on route changes
    LaunchedEffect(currentRoute) {
        chromeScroll.expand()
        com.myplayer.app.telemetry.MyPlayerTelemetry.setActiveScreen(currentRoute ?: "Home")
    }

    val isLiquidGlass = com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme
    Box(modifier = Modifier.fillMaxSize()) {
        if (isLiquidGlass) {
            com.myplayer.app.ui.theme.LiquidGlassBackdropLayer(
                backdrop = com.myplayer.app.ui.theme.ThemeState.liquidGlassBackdrop,
                modifier = Modifier.fillMaxSize()
            )
        }
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(chromeScroll),
        containerColor = if (isLiquidGlass) Color.Transparent else androidx.compose.material3.MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showNav) {
                val miniSong = currentSong?.let {
                    if (it.albumArt.isNullOrBlank() && !displayArt.isNullOrBlank()) {
                        it.copy(albumArt = displayArt)
                    } else {
                        it
                    }
                } ?: remember(currentOnlineSong, displayArt) {
                    com.myplayer.app.data.local.entity.SongEntity(
                        id = currentOnlineSong?.videoId ?: "",
                        title = displayTitle ?: "",
                        artist = displayArtist ?: "",
                        album = "",
                        duration = 0,
                        path = displayArt ?: "",
                        albumArt = displayArt,
                        dateAdded = 0
                    )
                }

                MorphingBottomChrome(
                    collapsed = chromeScroll.collapsed,
                    currentRoute = currentRoute,
                    onNavigate = navigateToBottomTab,
                    onExpand = { chromeScroll.expand() },
                    hasMiniPlayer = hasAnySong,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned {
                            val measured = with(density) { it.size.height.toDp() }
                            if (barHeight != measured) {
                                barHeight = measured
                                com.myplayer.app.data.preferences.StudioRuntimeBridge.bottomBarPadding = measured
                            }
                        },
                    miniPlayerContent = { collapseProgress, miniModifier ->
                        MiniPlayer(
                            song = miniSong,
                            isPlaying = isPlaying,
                            onPlayPauseClick = remember(viewModel) { { viewModel.playPause() } },
                            onNextClick = remember(viewModel) { { viewModel.skipToNext() } },
                            onPreviousClick = remember(viewModel) { { viewModel.skipToPrevious() } },
                            onStartRadio = remember(viewModel) { { viewModel.startRadioForCurrentSong() } },
                            onDownload = remember(viewModel) { { viewModel.downloadCurrentSong() } },
                            onSleepTimer = remember(viewModel) { { viewModel.cycleSleepTimerQuick() } },
                            onToggleShuffle = remember(viewModel) { { viewModel.toggleShuffle() } },
                            onCycleRepeat = remember(viewModel) { { viewModel.cycleRepeatMode() } },
                            onAddToPlaylist = {
                                if (hasAnySong) {
                                    showMiniAddToPlaylist = true
                                }
                            },
                            onSubscribeArtist = {
                                if (currentArtistName.isBlank()) {
                                    Toast.makeText(context, "No artist info for current track", Toast.LENGTH_SHORT).show()
                                } else {
                                    val updated = subscribedArtists.toMutableSet()
                                    val existing = updated.firstOrNull { it.equals(currentArtistName, ignoreCase = true) }
                                    if (existing != null) {
                                        updated.remove(existing)
                                        Toast.makeText(context, "Unsubscribed from $currentArtistName", Toast.LENGTH_SHORT).show()
                                    } else {
                                        updated.add(currentArtistName)
                                        Toast.makeText(context, "Subscribed to $currentArtistName", Toast.LENGTH_SHORT).show()
                                    }
                                    subscribedArtists = updated
                                    miniArtistPrefs.edit().putStringSet("subscribed_artists", updated).apply()
                                }
                            },
                            onViewArtist = {
                                if (currentArtistName.isNotBlank()) {
                                    Toast.makeText(context, "Search \"$currentArtistName\" for artist page", Toast.LENGTH_SHORT).show()
                                }
                                navigateToBottomTab(Screen.Search.route)
                            },
                            isArtistSubscribed = isCurrentArtistSubscribed,
                            collapseProgress = collapseProgress,
                            modifier = miniModifier,
                            mainViewModel = viewModel,
                            onPlayerClick = remember(navController) {
                                {
                                    navController.navigate(Screen.NowPlaying.route) { launchSingleTop = true }
                                }
                            }
                        )
                    }
                )
            }
        }
    ) { innerPadding ->
        val startRoute = rememberSaveable {
            com.myplayer.app.data.preferences.StudioRuntimeBridge.resolveDefaultTabRoute()
        }
        NavHost(
            navController = navController,
            startDestination = startRoute,
            enterTransition = {
                if (!myplayerState.smoothAnimations) androidx.compose.animation.EnterTransition.None else slideInHorizontally(
                    initialOffsetX = { fullWidth -> fullWidth / 4 },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ) + scaleIn(
                    initialScale = 0.92f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ) + fadeIn(tween(180))
            },
            exitTransition = {
                if (!myplayerState.smoothAnimations) androidx.compose.animation.ExitTransition.None else scaleOut(
                    targetScale = 0.94f,
                    animationSpec = tween(150)
                ) + fadeOut(tween(150))
            },
            popEnterTransition = {
                slideInHorizontally(
                    initialOffsetX = { fullWidth -> -fullWidth / 4 },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ) + scaleIn(initialScale = 0.94f) + fadeIn(tween(180))
            },
            popExitTransition = {
                scaleOut(targetScale = 0.92f) + fadeOut(tween(150))
            },
            modifier = Modifier
                .fillMaxSize()
        ) {
            composable(Screen.Home.route) {
                HomeScreen(
                    onNavigateToNowPlaying = {
                        navController.navigate(Screen.NowPlaying.route) { launchSingleTop = true }
                    },
                    onNavigateToSettings = {
                        navigateToBottomTab(Screen.Settings.route)
                    },
                    bottomPadding = barHeight,
                    // Reuse the instance created above: a second hiltViewModel() here would run
                    // refreshAiRecommendations / trending / library sync a second time at startup.
                    viewModel = homeViewModel
                )
            }
            composable(Screen.Search.route) {
                SearchScreen(
                    onNavigateToNowPlaying = {
                        navController.navigate(Screen.NowPlaying.route) { launchSingleTop = true }
                    },
                    bottomPadding = barHeight
                )
            }
            composable(Screen.Trending.route) {
                com.myplayer.app.ui.screens.trending.TrendingScreen(
                    onNavigateToNowPlaying = {
                        navController.navigate(Screen.NowPlaying.route) { launchSingleTop = true }
                    },
                    onNavigateToSyncPlay = {
                        navController.navigate(Screen.SyncPlay.route) { launchSingleTop = true }
                    },
                    onNavigateToDualBud = {
                        navController.navigate(Screen.DualBud.route) { launchSingleTop = true }
                    },
                    bottomPadding = barHeight,
                    viewModel = homeViewModel
                )
            }
            composable(Screen.Library.route) {
                LibraryScreen(
                    onPlaylistClick = { playlistId ->
                        navController.navigate("playlist_detail/$playlistId") { launchSingleTop = true }
                    },
                    onPlaySong = { songs, index ->
                        viewModel.setPlaylistMixContext(null, false)
                        viewModel.playPlaylist(songs, index)
                        navController.navigate(Screen.NowPlaying.route) { launchSingleTop = true }
                    },
                    onNavigateToSettings = {
                        navigateToBottomTab(Screen.Settings.route)
                    },
                    myplayerState = myplayerState,
                    onOpenCustomizeStyles = { showStylePicker = true },
                    onOpenAudioLab = { navController.navigate(Screen.MyPlayerAudioLab.route) { launchSingleTop = true } },
                    onOpenAppearance = { navController.navigate(Screen.MyPlayerAppearance.route) { launchSingleTop = true } },
                    onNavigateToSyncPlay = { navController.navigate(Screen.SyncPlay.route) { launchSingleTop = true } },
                    onNavigateToDualBud = { navController.navigate(Screen.DualBud.route) { launchSingleTop = true } },
                    bottomPadding = barHeight
                )
            }
            composable("playlist_detail/{playlistId}") { backStackEntry ->
                val playlistId = backStackEntry.arguments?.getString("playlistId")?.toLongOrNull() ?: -1L
                PlaylistDetailScreen(
                    playlistId = playlistId,
                    onBack = { navController.popBackStack() },
                    onPlaySong = { songs: List<com.myplayer.app.data.repository.PlayableSong>, index: Int ->
                        viewModel.playPlaylist(songs, index)
                        navController.navigate(Screen.NowPlaying.route) { launchSingleTop = true }
                    }
                )
            }
            composable(
                route = Screen.NowPlaying.route,
                enterTransition = {
                    slideInVertically(
                        initialOffsetY = { it },
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) + scaleIn(initialScale = 0.90f) + fadeIn()
                },
                exitTransition = {
                    slideOutVertically(targetOffsetY = { it }) + fadeOut()
                },
                popExitTransition = {
                    slideOutVertically(targetOffsetY = { it }) +
                        scaleOut(targetScale = 0.90f) +
                        fadeOut()
                }
            ) {
                val sleepTimerRemaining by viewModel.sleepTimerRemainingSeconds.collectAsStateWithLifecycle()
                val sleepTimerPauseWhenSongEnd by viewModel.sleepTimerPauseWhenSongEnd.collectAsStateWithLifecycle()
                val sleepTimerFadeSeconds by viewModel.sleepTimerFadeSeconds.collectAsStateWithLifecycle()
                val sleepTimerStopAfterSong by viewModel.sleepTimerStopAfterSong.collectAsStateWithLifecycle()
                val btCodecTelemetry by viewModel.bluetoothCodecTelemetry.collectAsStateWithLifecycle()
                val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
                val isShuffleOn by viewModel.isShuffleOn.collectAsStateWithLifecycle()
                val repeatMode by viewModel.repeatMode.collectAsStateWithLifecycle()
                val liveDuration by viewModel.currentDuration.collectAsStateWithLifecycle()
                val durationMs = if (liveDuration > 0L) {
                    liveDuration
                } else {
                    currentSong?.duration?.takeIf { it > 0L }
                        ?: currentOnlineSong?.durationMs?.takeIf { it > 0L }
                        ?: 0L
                }
                val canDownload by viewModel.isCurrentSongOnline.collectAsStateWithLifecycle()
                val isDownloaded by viewModel.isCurrentSongDownloaded.collectAsStateWithLifecycle()
                val isDownloading by viewModel.isCurrentSongDownloading.collectAsStateWithLifecycle()
                val currentAudioQuality by viewModel.currentAudioQuality.collectAsStateWithLifecycle()
                val phoneHiResSampleRateHz by viewModel.phoneHiResSampleRateHz.collectAsStateWithLifecycle()
                val automixTelemetry by viewModel.automixTelemetry.collectAsStateWithLifecycle()
                val positionState = viewModel.currentPosition.collectAsStateWithLifecycle()
                val queue by viewModel.playbackQueue.collectAsStateWithLifecycle()
                NowPlayingScreen(
                    myplayerState = myplayerState,
                    canDownload = canDownload,
                    isDownloaded = isDownloaded,
                    isDownloading = isDownloading,
                    onDownloadClick = { viewModel.downloadCurrentSong() },
                    onRemoveDownloadClick = { viewModel.removeCurrentSongDownload() },
                    onExportAudioFileClick = { fmt -> viewModel.exportCurrentSongAsFile(fmt) },
                    audioQuality = currentAudioQuality,
                    btCodecTelemetry = btCodecTelemetry,
                    phoneHiResSampleRateHz = phoneHiResSampleRateHz,
                    onSelectPhoneHiResSampleRate = { viewModel.setPhoneHiResSampleRateHz(it) },
                    automixTelemetry = automixTelemetry,
                    title = displayTitle,
                    artist = displayArtist,
                    artUri = currentSong?.albumArt ?: currentOnlineSong?.thumbnailUrl,
                    durationMs = durationMs,
                    isPlaying = isPlaying,
                    positionState = positionState,
                    onPlayPauseClick = { viewModel.playPause() },
                    onNextClick = { viewModel.skipToNext() },
                    onPreviousClick = { viewModel.skipToPrevious() },
                    onSeek = { viewModel.seekTo(it) },
                    onBackClick = { navController.popBackStack() },
                    isFavorite = isFavorite,
                    onToggleFavorite = { viewModel.toggleFavorite() },
                    sleepTimerRemaining = sleepTimerRemaining,
                    sleepTimerPauseWhenSongEnd = sleepTimerPauseWhenSongEnd,
                    sleepTimerFadeSeconds = sleepTimerFadeSeconds,
                    sleepTimerStopAfterSong = sleepTimerStopAfterSong,
                    onStartSleepTimer = { viewModel.startSleepTimer(it) },
                    onStartEndOfTrackSleepTimer = { viewModel.startEndOfTrackSleepTimer() },
                    onSleepFadeSecondsChange = { viewModel.setSleepTimerFadeSeconds(it) },
                    onSleepStopAfterSongChange = { viewModel.setSleepTimerStopAfterSong(it) },
                    onCancelSleepTimer = { viewModel.cancelSleepTimer() },
                    isShuffleOn = isShuffleOn,
                    onToggleShuffle = { viewModel.toggleShuffle() },
                    repeatMode = repeatMode,
                    onCycleRepeatMode = { viewModel.cycleRepeatMode() },
                    onNavigateToSettings = { navigateToBottomTab(Screen.Settings.route) },
                    queue = queue,
                    onPlayQueueIndex = { viewModel.playQueueIndex(it) },
                    onRemoveQueueItem = { viewModel.removeFromQueue(it) },
                    onMoveQueueItem = { from, to -> viewModel.moveQueueItem(from, to) },
                    onPlayNextInQueue = { viewModel.playNextInQueue(it) },
                    onOpenCustomizeStyles = { showStylePicker = true },
                    onOpenStemStudio = { navController.navigate(Screen.StemStudio.route) { launchSingleTop = true } },
                    currentLocalPath = currentSong?.path?.takeIf {
                        it.startsWith("/") || it.startsWith("content://") || it.startsWith("file://")
                    }
                )
            }
            composable(Screen.Settings.route) {
                SettingsScreen(
                    onBack = {
                        val popped = navController.popBackStack()
                        if (!popped) {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(Screen.Home.route) { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                    },
                    onNavigateToDualBud = { navController.navigate(Screen.DualBud.route) { launchSingleTop = true } },
                    onNavigateToSyncPlay = { navController.navigate(Screen.SyncPlay.route) { launchSingleTop = true } },
                    onNavigateToAudioPlayback = { navController.navigate(Screen.AudioPlayback.route) { launchSingleTop = true } },
                    myplayerState = myplayerState,
                    onNavigateToPlayerStyles = { showStylePicker = true },
                    onNavigateToMyPlayerAppearance = { navController.navigate(Screen.MyPlayerAppearance.route) { launchSingleTop = true } },
                    onNavigateToMyPlayerAudioLab = { navController.navigate(Screen.MyPlayerAudioLab.route) { launchSingleTop = true } },
                    onNavigateToStemStudio = { navController.navigate(Screen.StemStudio.route) { launchSingleTop = true } },
                    onNavigateToRemoteNotifications = { navController.navigate(Screen.RemoteNotifications.route) { launchSingleTop = true } },
                    bottomPadding = barHeight
                )
            }
            composable(Screen.MyPlayerAudioLab.route) {
                MyPlayerAudioLabHubScreen(
                    myplayerState = myplayerState,
                    onOpenEqualizer = { navController.navigate(Screen.MyPlayerEqualizer.route) { launchSingleTop = true } },
                    onOpenStemStudio = { navController.navigate(Screen.StemStudio.route) { launchSingleTop = true } },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Screen.StemStudio.route) {
                val activeUri = currentSong?.path?.takeIf {
                    it.startsWith("/") || it.startsWith("content://") || it.startsWith("file://") || it.startsWith("http")
                } ?: currentOnlineSong?.streamUrl?.takeIf { it.startsWith("http") }
                val activeId = currentSong?.id ?: currentOnlineSong?.videoId
                com.myplayer.app.stems.ui.StemStudioScreen(
                    currentTrackId = activeId,
                    currentTrackTitle = displayTitle,
                    currentTrackArtist = displayArtist,
                    currentSourceUri = activeUri,
                    onPauseMainPlayer = { if (isPlaying) viewModel.playPause() },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Screen.MyPlayerEqualizer.route) {
                MyPlayerEqualizerScreen(
                    myplayerState = myplayerState,
                    onApplyGainsToEngine = { enabled, gains, preamp -> MyPlayerAudioFxDspBridge.setEq(enabled, gains, preamp) },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Screen.MyPlayerAppearance.route) {
                MyPlayerAppearanceSettingsScreen(
                    myplayerState = myplayerState,
                    onOpenStylesPicker = { showStylePicker = true },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Screen.DualBud.route) {
                com.myplayer.app.dualbud.ui.DualBudScreen(
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Screen.SyncPlay.route) {
                com.myplayer.app.sync.ui.SyncPlayScreen(
                    onBack = { navController.popBackStack() },
                    onNavigateToNowPlaying = { navController.navigate(Screen.NowPlaying.route) { launchSingleTop = true } }
                )
            }
            composable(Screen.AudioPlayback.route) {
                val settingsVm: com.myplayer.app.ui.screens.settings.SettingsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
                com.myplayer.app.ui.settings.AudioAndPlaybackScreen(
                    store = settingsVm.audioPlaybackStore,
                    featureManagers = settingsVm.audioFeatureManagers,
                    onBack = { navController.popBackStack() },
                    myplayerState = myplayerState
                )
            }
            composable(Screen.RemoteNotifications.route) {
                com.myplayer.app.ui.myplayer.MyPlayerRemoteNotificationsCenterScreen(
                    myplayerState = myplayerState,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
    }
}