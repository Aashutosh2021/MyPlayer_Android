package com.myplayer.app.ui.screens.main

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
    var showDualUiTour by remember { mutableStateOf(DualUiTourPrefs.shouldShow(context)) }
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

    // Mandatory email check: existing users without a saved email must enter one to use the app.
    if (savedUserEmail.isNullOrBlank() && !showWhatsNew && !showDualUiTour && !showStylePicker) {
        val isPromptEmailValid = com.myplayer.app.telemetry.MyPlayerTelemetry.isValidEmail(missingEmailInput)
        AlertDialog(
            onDismissRequest = { /* Compulsory email required before using MyPlayer */ },
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            ),
            containerColor = com.myplayer.app.ui.theme.liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(24.dp),
            icon = {
                Icon(
                    imageVector = Icons.Filled.Email,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface
                )
            },
            title = {
                Text(
                    text = "Email Required",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column {
                    Text(
                        text = "Please enter your email address to verify your Account and continue using MyPlayer.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = missingEmailInput,
                        onValueChange = { missingEmailInput = it },
                        singleLine = true,
                        isError = missingEmailInput.isNotBlank() && !isPromptEmailValid,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Done
                        ),
                        placeholder = {
                            Text(
                                text = "you@example.com",
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            errorBorderColor = Color(0xFFFF5B5B),
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            cursorColor = MaterialTheme.colorScheme.onSurface
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (missingEmailInput.isNotBlank() && !isPromptEmailValid) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Please enter a valid email address",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFF6B6B)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = isPromptEmailValid,
                    onClick = {
                        com.myplayer.app.telemetry.MyPlayerTelemetry.registerUser(
                            name = accountDisplayName.ifBlank { myplayerState.username },
                            email = missingEmailInput
                        )
                        Toast.makeText(context, "Email saved to Account", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Save & Continue", fontWeight = FontWeight.Bold)
                }
            }
        )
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
            onSwitchVibeClick = { viewModel.skipToNext() }
        )
    }

    // Content draws behind the transparent miniplayer + navbar; screens get the bar height as list padding.
    val density = androidx.compose.ui.platform.LocalDensity.current
    var barHeight by remember { mutableStateOf(0.dp) }
    val chromeScroll = rememberChromeScroll()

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
                        .onGloballyPositioned { barHeight = with(density) { it.size.height.toDp() } },
                    miniPlayerContent = { collapseProgress, miniModifier ->
                        MiniPlayer(
                            song = miniSong,
                            isPlaying = isPlaying,
                            onPlayPauseClick = remember(viewModel) { { viewModel.playPause() } },
                            onNextClick = remember(viewModel) { { viewModel.skipToNext() } },
                            onPreviousClick = remember(viewModel) { { viewModel.skipToPrevious() } },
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
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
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
                    onStartSleepTimer = { viewModel.startSleepTimer(it) },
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
                    onOpenStemStudio = { navController.navigate(Screen.StemStudio.route) { launchSingleTop = true } }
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