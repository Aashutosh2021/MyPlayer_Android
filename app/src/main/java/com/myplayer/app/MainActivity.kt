package com.myplayer.app

import android.Manifest
import android.app.LocaleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.util.Log
import android.view.WindowManager
import java.util.Locale
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.myplayer.app.data.lyrics.BetterLyricsV2Client
import com.myplayer.app.data.preferences.StudioDarkMode
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicBoolean
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.myplayer.app.data.local.datastore.SettingsDataStore
import com.myplayer.app.data.update.InAppUpdateManager
import com.myplayer.app.data.update.UpdateChecker
import com.myplayer.app.data.update.UpdateInfo
import com.myplayer.app.data.update.UpdateNotifier
import com.myplayer.app.tv.TvMainScreen
import com.myplayer.app.tv.isTelevisionDevice
import com.myplayer.app.ui.components.MyPlayerInAppUpdateSheet
import com.myplayer.app.ui.components.WhatsNewDialog
import com.myplayer.app.ui.components.WhatsNewRepository
import com.myplayer.app.ui.screens.main.MainScreen
import com.myplayer.app.ui.theme.AppIconManager
import com.myplayer.app.ui.theme.AppUiTheme
import com.myplayer.app.ui.theme.CrimsonCustomPalette
import com.myplayer.app.ui.theme.CrimsonDayInk
import com.myplayer.app.ui.theme.CrimsonGold
import com.myplayer.app.ui.theme.CrimsonHeroRed
import com.myplayer.app.ui.theme.brutalistShadow
import com.myplayer.app.ui.theme.themeCircleOrSquare
import com.myplayer.app.ui.theme.MyPlayerTheme
import com.myplayer.app.ui.theme.ThemeState
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var updateChecker: UpdateChecker
    @Inject lateinit var updateNotifier: UpdateNotifier
    @Inject lateinit var inAppUpdateManager: InAppUpdateManager
    @Inject lateinit var settingsDataStore: SettingsDataStore
    @Inject lateinit var studioSettingsStore: com.myplayer.app.data.preferences.StudioSettingsStore

    private var launchUpdateAvailable by mutableStateOf<UpdateInfo?>(null)
    private var showWhatsNew by mutableStateOf(false)
    private var showStartupSplash by mutableStateOf(true)
    private var lastAppliedAppLanguage: String? = null
    private val betterLyricsWarmupStarted = AtomicBoolean(false)

    private val requestNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                com.myplayer.app.ui.myplayer.MyPlayerRemoteNotificationManager.onNotificationPermissionGranted(this)
                if (StudioRuntimeBridge.snapshot.autoCheckUpdates) {
                    checkForUpdatesOnLaunch(forceShowEvenIfSnoozed = false)
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. Read saved theme & UI style synchronously before 1st frame (prevents flash on startup)
        val prefs = getSharedPreferences("theme_sync_prefs", MODE_PRIVATE)
        val initialUiThemeKey = prefs.getString("app_ui_theme", AppUiTheme.ORIGINAL.key)
            ?: AppUiTheme.ORIGINAL.key
        val initialUiTheme = AppUiTheme.fromKey(initialUiThemeKey)
        val initialDark = if (initialUiTheme == AppUiTheme.CRIMSON_POSTER) {
            false
        } else {
            prefs.getBoolean("dark_mode_enabled", true)
        }
        val initialPaletteRaw = prefs.getString("crimson_custom_palette", "") ?: ""
        val initialLiquidBackdrop = com.myplayer.app.ui.theme.LiquidGlassBackdrop.fromKey(
            prefs.getString("liquid_glass_backdrop", com.myplayer.app.ui.theme.LiquidGlassBackdrop.EMERALD_SILK.key)
        )
        ThemeState.uiTheme = initialUiTheme
        ThemeState.isDarkMode = if (initialUiTheme == AppUiTheme.LIQUID_GLASS) true else initialDark
        ThemeState.crimsonPalette = CrimsonCustomPalette.deserialize(initialPaletteRaw)
        ThemeState.liquidGlassBackdrop = initialLiquidBackdrop
        com.myplayer.app.ui.myplayer.MyPlayerAppearanceThemeBridge.initFromPrefs(this)
        StudioRuntimeBridge.initFromPrefs(this)
        val initialStudioSnap = StudioRuntimeBridge.snapshot
        if (initialStudioSnap.disableScreenshot) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        if (initialStudioSnap.keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        applyRefreshRate(initialStudioSnap.enableHighRefreshRate)
        val initialLang = initialStudioSnap.appLanguage.trim().ifEmpty { "system" }
        if (initialLang.equals("system", ignoreCase = true)) {
            lastAppliedAppLanguage = "system"
        } else {
            applyAppLanguage(initialLang)
        }

        enableEdgeToEdge()

        val openedFromUpdateNotif = intent?.action == UpdateNotifier.ACTION_OPEN_IN_APP_UPDATE
        handleNotificationIntent(intent)

        requestNotificationPermissionIfNeeded()
        if (openedFromUpdateNotif || initialStudioSnap.autoCheckUpdates) {
            checkForUpdatesOnLaunch(forceShowEvenIfSnoozed = openedFromUpdateNotif)
        }
        maybeWarmUpBetterLyrics(initialStudioSnap.enableBetterLyrics)

        // Fresh users get What's New right after onboarding (MainScreen shows it),
        // so skip the launch-time dialog until onboarding is done.
        val onboardingDone = getSharedPreferences("myplayer_ui_prefs", MODE_PRIVATE)
            .getBoolean("onboarding_done", false)
        if (onboardingDone && WhatsNewRepository.shouldShow(this)) {
            showWhatsNew = true
        }

        setContent {
            val scope = rememberCoroutineScope()
            val dataStoreUiThemeKey by settingsDataStore.uiThemeKey.collectAsStateWithLifecycle(
                initialValue = initialUiThemeKey
            )
            val dataStorePaletteRaw by settingsDataStore.crimsonPaletteSerialized.collectAsStateWithLifecycle(
                initialValue = initialPaletteRaw
            )
            val savedUserName by settingsDataStore.userName.collectAsStateWithLifecycle(
                initialValue = ""
            )
            val studioSnap by studioSettingsStore.settingsFlow.collectAsStateWithLifecycle(
                initialValue = StudioRuntimeBridge.snapshot
            )
            val systemDark = isSystemInDarkTheme()

            // Sync Studio customization settings live into runtime bridge + window flags
            LaunchedEffect(studioSnap) {
                StudioRuntimeBridge.syncSnapshot(this@MainActivity, studioSnap)
                if (studioSnap.disableScreenshot) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                if (studioSnap.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                applyRefreshRate(studioSnap.enableHighRefreshRate)
                applyAppLanguage(studioSnap.appLanguage)
                maybeWarmUpBetterLyrics(studioSnap.enableBetterLyrics)
                if (studioSnap.pureBlack != com.myplayer.app.ui.myplayer.MyPlayerAppearanceThemeBridge.amoledBlack) {
                    com.myplayer.app.ui.myplayer.MyPlayerAppearanceThemeBridge.amoledBlack = studioSnap.pureBlack
                    getSharedPreferences("myplayer_ui_prefs", MODE_PRIVATE)
                        .edit()
                        .putBoolean("amoled_black", studioSnap.pureBlack)
                        .apply()
                }
            }

            // 2. When DataStore emits values, keep ThemeState & SharedPreferences synced (no launcher alias toggle so app never restarts)
            LaunchedEffect(dataStoreUiThemeKey) {
                val resolvedTheme = AppUiTheme.fromKey(dataStoreUiThemeKey)
                ThemeState.uiTheme = resolvedTheme
                prefs.edit()
                    .putString("app_ui_theme", resolvedTheme.key)
                    .apply()
            }
            LaunchedEffect(studioSnap.darkMode, systemDark, ThemeState.uiTheme) {
                val effectiveDark = when (ThemeState.uiTheme) {
                    AppUiTheme.CRIMSON_POSTER -> false
                    AppUiTheme.LIQUID_GLASS -> true
                    AppUiTheme.ORIGINAL -> when (studioSnap.darkMode) {
                        StudioDarkMode.AUTO -> systemDark
                        StudioDarkMode.ON -> true
                        StudioDarkMode.OFF -> false
                    }
                }
                if (ThemeState.isDarkMode != effectiveDark) {
                    ThemeState.isDarkMode = effectiveDark
                }
                prefs.edit()
                    .putBoolean("dark_mode_enabled", effectiveDark)
                    .apply()
            }
            LaunchedEffect(dataStorePaletteRaw) {
                ThemeState.crimsonPalette = CrimsonCustomPalette.deserialize(dataStorePaletteRaw)
                prefs.edit().putString("crimson_custom_palette", dataStorePaletteRaw).apply()
            }

            // 3. When HomeScreen or SettingsScreen changes Dark Mode, UI Theme, or Crimson Palette,
            // automatically persist to both SharedPreferences and DataStore seamlessly in-place!
            DisposableEffect(Unit) {
                ThemeState.onThemeChanged = { enabled ->
                    prefs.edit().putBoolean("dark_mode_enabled", enabled).apply()
                    scope.launch {
                        settingsDataStore.setDarkMode(enabled)
                    }
                    if (!ThemeState.isCrimsonTheme && !ThemeState.isLiquidGlassTheme) {
                        val nextMode = if (enabled) StudioDarkMode.ON else StudioDarkMode.OFF
                        StudioRuntimeBridge.applyDarkMode(
                            this@MainActivity,
                            nextMode,
                            StudioRuntimeBridge.snapshot.pureBlack
                        )
                        scope.launch {
                            studioSettingsStore.setDarkMode(nextMode)
                        }
                    }
                }
                ThemeState.onUiThemeChanged = { selectedTheme ->
                    prefs.edit().putString("app_ui_theme", selectedTheme.key).apply()
                    scope.launch {
                        settingsDataStore.setUiThemeKey(selectedTheme.key)
                    }
                }
                ThemeState.onCrimsonPaletteChanged = { palette ->
                    val raw = palette.serialize()
                    prefs.edit().putString("crimson_custom_palette", raw).apply()
                    scope.launch {
                        settingsDataStore.setCrimsonPaletteSerialized(raw)
                    }
                }
                ThemeState.onLiquidGlassBackdropChanged = { backdrop ->
                    prefs.edit().putString("liquid_glass_backdrop", backdrop.key).apply()
                }
                onDispose {
                    ThemeState.onThemeChanged = null
                    ThemeState.onUiThemeChanged = null
                    ThemeState.onCrimsonPaletteChanged = null
                    ThemeState.onLiquidGlassBackdropChanged = null
                }
            }

            val baseDensity = LocalDensity.current
            val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
            val landscapeFactor = if (isLandscape && studioSnap.enableLandscapeScaling) 0.88f else 1f
            val scaledDensity = remember(baseDensity, studioSnap.densityScale, landscapeFactor) {
                Density(
                    density = baseDensity.density * studioSnap.densityScale.scale * landscapeFactor,
                    fontScale = baseDensity.fontScale
                )
            }
            CompositionLocalProvider(LocalDensity provides scaledDensity) {
                MyPlayerTheme(
                    darkTheme = ThemeState.isDarkMode,
                    uiTheme = ThemeState.uiTheme
                ) {
                    if (isTelevisionDevice(this@MainActivity)) {
                        TvMainScreen()
                    } else {
                        MainScreen()
                    }

                    launchUpdateAvailable?.let { update ->
                        MyPlayerInAppUpdateSheet(
                            updateInfo = update,
                            inAppUpdateManager = inAppUpdateManager,
                            userName = savedUserName,
                            onSnooze24h = {
                                updateChecker.snoozeUpdateFor24Hours(update.updateKey)
                                launchUpdateAvailable = null
                            },
                            onDismiss = {
                                launchUpdateAvailable = null
                            }
                        )
                    }

                    if (launchUpdateAvailable == null && showWhatsNew) {
                        WhatsNewDialog(
                            onDismiss = {
                                showWhatsNew = false
                                WhatsNewRepository.markSeen(this@MainActivity)
                            }
                        )
                    }

                    if (showStartupSplash) {
                        MyPlayerStartupSplash(
                            onFinished = { showStartupSplash = false }
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun MyPlayerStartupSplash(onFinished: () -> Unit) {
        val badgeScale = remember { Animatable(0.72f) }
        val badgeAlpha = remember { Animatable(0f) }
        val ringScale = remember { Animatable(1f) }
        val ringAlpha = remember { Animatable(0f) }
        val overlayAlpha = remember { Animatable(1f) }

        val splashBg = if (ThemeState.isCrimsonTheme) CrimsonHeroRed else Color.Black
        val splashRingColor = if (ThemeState.isCrimsonTheme) CrimsonGold else Color.White

        LaunchedEffect(Unit) {
            launch {
                badgeAlpha.animateTo(1f, tween(durationMillis = 120, easing = FastOutSlowInEasing))
            }
            badgeScale.animateTo(1f, tween(durationMillis = 160, easing = FastOutSlowInEasing))

            launch {
                ringAlpha.snapTo(0.55f)
                ringAlpha.animateTo(0f, tween(durationMillis = 220, easing = FastOutSlowInEasing))
            }
            launch {
                ringScale.animateTo(2.15f, tween(durationMillis = 220, easing = FastOutSlowInEasing))
            }

            delay(40L)
            overlayAlpha.animateTo(0f, tween(durationMillis = 140, easing = FastOutSlowInEasing))
            onFinished()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(overlayAlpha.value)
                .background(splashBg),
            contentAlignment = Alignment.Center
        ) {
            val splashShape = themeCircleOrSquare()
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .scale(ringScale.value)
                    .alpha(ringAlpha.value)
                    .border(
                        width = if (ThemeState.isCrimsonTheme) 3.dp else 1.5.dp,
                        color = splashRingColor,
                        shape = splashShape
                    )
            )
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .scale(badgeScale.value)
                    .alpha(badgeAlpha.value)
                    .brutalistShadow(offsetX = 5.dp, offsetY = 5.dp, shadowColor = CrimsonDayInk)
                    .clip(splashShape)
                    .background(Color.White)
                    .then(
                        if (ThemeState.isCrimsonTheme) {
                            Modifier.border(width = 2.5.dp, color = CrimsonDayInk, shape = splashShape)
                        } else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.inside_logo),
                    contentDescription = "MyPlayer",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(54.dp)
                )
            }
        }
    }

    private fun applyRefreshRate(enabled: Boolean) {
        runCatching {
            val lp = window.attributes
            val targetModeId: Int
            val targetRate: Float
            if (enabled) {
                val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    display
                } else {
                    @Suppress("DEPRECATION")
                    windowManager.defaultDisplay
                }
                val modes = currentDisplay?.supportedModes
                val activeMode = currentDisplay?.mode
                val sameResModes = if (activeMode != null) {
                    modes?.filter {
                        it.physicalWidth == activeMode.physicalWidth &&
                            it.physicalHeight == activeMode.physicalHeight
                    }?.ifEmpty { modes.toList() }
                } else {
                    modes?.toList()
                }
                val bestMode = sameResModes?.maxByOrNull { it.refreshRate }
                targetModeId = bestMode?.modeId ?: 0
                targetRate = bestMode?.refreshRate ?: 0f
            } else {
                targetModeId = 0
                targetRate = 0f
            }
            if (lp.preferredDisplayModeId != targetModeId || lp.preferredRefreshRate != targetRate) {
                lp.preferredDisplayModeId = targetModeId
                lp.preferredRefreshRate = targetRate
                window.attributes = lp
            }
        }
    }

    private fun applyAppLanguage(langTag: String) {
        val normalized = langTag.trim().ifEmpty { "system" }
        if (lastAppliedAppLanguage == normalized) return
        lastAppliedAppLanguage = normalized
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val lm = getSystemService(LocaleManager::class.java)
                val target = if (normalized.equals("system", ignoreCase = true)) {
                    LocaleList.getEmptyLocaleList()
                } else {
                    LocaleList.forLanguageTags(normalized)
                }
                if (lm != null && lm.applicationLocales != target) {
                    lm.applicationLocales = target
                }
            }
        } else {
            runCatching {
                val locale = if (normalized.equals("system", ignoreCase = true)) {
                    val sysList = Resources.getSystem().configuration.locales
                    if (!sysList.isEmpty) sysList[0] else Locale.getDefault()
                } else {
                    Locale.forLanguageTag(normalized)
                }
                Locale.setDefault(locale)
                val config = Configuration(resources.configuration)
                config.setLocale(locale)
                @Suppress("DEPRECATION")
                resources.updateConfiguration(config, resources.displayMetrics)
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun maybeWarmUpBetterLyrics(enabled: Boolean) {
        if (!enabled) return
        if (!betterLyricsWarmupStarted.compareAndSet(false, true)) return
        lifecycleScope.launch(Dispatchers.IO) {
            delay(2500L)
            runCatching {
                BetterLyricsV2Client.warmUp(applicationContext)
            }
        }
    }

    private fun checkForUpdatesOnLaunch(forceShowEvenIfSnoozed: Boolean = false) {
        lifecycleScope.launch {
            try {
                val update = updateChecker.checkForUpdate()
                if (update != null) {
                    if (forceShowEvenIfSnoozed || !updateChecker.isUpdateSnoozed(update.updateKey)) {
                        launchUpdateAvailable = update
                    }
                    if (updateChecker.shouldNotifyFor(update)) {
                        updateNotifier.show(update)
                        updateChecker.markNotified(update)
                    }
                }
            } catch (e: Exception) {
                Log.w("MainActivity", "Launch update check failed: ${e.message}")
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Sync the launcher icon ONLY when leaving the app to background (never during live foreground switch
        // or configuration changes). Keeps Original UI <-> Original Icon and Crimson UI <-> Crimson Icon
        // 100% in sync while guaranteeing zero app close/restart on theme toggle.
        if (!isChangingConfigurations) {
            AppIconManager.syncForTheme(applicationContext, ThemeState.uiTheme)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == UpdateNotifier.ACTION_OPEN_IN_APP_UPDATE) {
            checkForUpdatesOnLaunch(forceShowEvenIfSnoozed = true)
        }
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val action = intent?.action
        val dataStr = intent?.dataString
        val isAlarmIntent = action == "com.myplayer.app.ACTION_MUSIC_ALARM" ||
            dataStr?.startsWith("myplayer://alarm_play", ignoreCase = true) == true
        if (isAlarmIntent) {
            val playlistId = intent?.getStringExtra("playlist_id")?.takeIf { it.isNotBlank() }
                ?: intent?.getStringExtra("playlistId")?.takeIf { it.isNotBlank() }
                ?: intent?.data?.getQueryParameter("playlist_id")?.takeIf { it.isNotBlank() }
                ?: intent?.data?.getQueryParameter("playlistId")?.takeIf { it.isNotBlank() }
                ?: intent?.data?.getQueryParameter("id")?.takeIf { it.isNotBlank() }
            if (!playlistId.isNullOrBlank()) {
                com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.dispatchExternalPlaybackAction(
                    "PLAY_PLAYLIST:$playlistId"
                )
            } else {
                com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.dispatchExternalPlaybackAction(
                    "PLAYPAUSE"
                )
            }
            return
        }

        if (intent?.getBooleanExtra("open_donate", false) == true ||
            intent?.getStringExtra("action_url")?.contains("donate", ignoreCase = true) == true) {
            com.myplayer.app.ui.myplayer.MyPlayerRemoteNotificationManager.highlightDonateSection = true
            com.myplayer.app.ui.myplayer.MyPlayerRemoteNotificationManager.pendingNavigateToSettings = true
        }

        val parsed = com.myplayer.app.ui.navigation.ExternalIntentParser.parseIntent(intent) ?: return
        com.myplayer.app.ui.navigation.ExternalIntentParser.markConsumed(intent)

        when (parsed) {
            is com.myplayer.app.ui.navigation.ParsedExternalIntent.MyPlayerDeepLink -> {
                com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.dispatch(parsed.url)
            }
            is com.myplayer.app.ui.navigation.ParsedExternalIntent.YouTubeVideo -> {
                com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.dispatch(
                    "myplayer://play?id=${android.net.Uri.encode(parsed.videoId)}"
                )
            }
            is com.myplayer.app.ui.navigation.ParsedExternalIntent.YouTubePlaylist -> {
                com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.dispatchExternalPlaybackAction(
                    "PLAY_PLAYLIST:${parsed.playlistId}"
                )
            }
            is com.myplayer.app.ui.navigation.ParsedExternalIntent.SearchQuery -> {
                com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.dispatchExternalPlaybackAction(
                    "PLAY_QUERY:${parsed.query}"
                )
            }
            is com.myplayer.app.ui.navigation.ParsedExternalIntent.LocalAudioFile -> {
                runCatching {
                    val uri = android.net.Uri.parse(parsed.uriString)
                    val takeFlags = (intent?.flags ?: 0) and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    if (takeFlags != 0) {
                        contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
                com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.dispatchExternalPlaybackAction(
                    "LOCAL_URI:${parsed.uriString}"
                )
            }
        }
    }
}