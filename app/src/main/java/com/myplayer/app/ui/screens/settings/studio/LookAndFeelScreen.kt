package com.myplayer.app.ui.screens.settings.studio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.myplayer.app.data.preferences.StudioCatalogs
import com.myplayer.app.data.preferences.StudioDarkMode
import com.myplayer.app.data.preferences.StudioDefaultTab
import com.myplayer.app.data.preferences.StudioGridSize
import com.myplayer.app.data.preferences.StudioLyricsPosition
import com.myplayer.app.data.preferences.StudioMiniPlayerAction
import com.myplayer.app.data.preferences.StudioMiniPlayerBgStyle
import com.myplayer.app.data.preferences.StudioMiniPlayerDesign
import com.myplayer.app.data.preferences.StudioNavBarStyle
import com.myplayer.app.data.preferences.StudioSettingsSnapshot
import com.myplayer.app.data.preferences.StudioSettingsStore
import com.myplayer.app.ui.theme.ThemeState
import java.util.Calendar

private enum class LookAndFeelTab(val label: String) {
    THEME("Theme"),
    PLAYER("Player"),
    MINI("Mini-player"),
    LYRICS("Lyrics"),
    HOME("Home")
}

private data class SwatchPreset(
    val label: String,
    val color: Color,
    val isDynamic: Boolean = false
)

/**
 * 21 curated 2-tone palette swatches: 1 Dynamic sentinel + MyPlayer accents + curated hues.
 */
private val LookAndFeelSwatches: List<SwatchPreset> = listOf(
    SwatchPreset("Dynamic", Color.Transparent, isDynamic = true),
    SwatchPreset("Electric Violet", Color(0xFF8B5CF6)),
    SwatchPreset("Ocean Cyan", Color(0xFF38BDF8)),
    SwatchPreset("Sunset Rose", Color(0xFFFF5E7E)),
    SwatchPreset("Royal Gold", Color(0xFFF59E0B)),
    SwatchPreset("Crimson Red", Color(0xFFE53935)),
    SwatchPreset("Pure Silver", Color(0xFF94A3B8)),
    SwatchPreset("Rose", Color(0xFFD81B60)),
    SwatchPreset("Purple", Color(0xFF8E24AA)),
    SwatchPreset("Deep Purple", Color(0xFF5E35B1)),
    SwatchPreset("Indigo", Color(0xFF3949AB)),
    SwatchPreset("Blue", Color(0xFF1E88E5)),
    SwatchPreset("Sky Blue", Color(0xFF039BE5)),
    SwatchPreset("Cyan", Color(0xFF00ACC1)),
    SwatchPreset("Teal", Color(0xFF00897B)),
    SwatchPreset("Green", Color(0xFF43A047)),
    SwatchPreset("Light Green", Color(0xFF7CB342)),
    SwatchPreset("Lime", Color(0xFFC0CA33)),
    SwatchPreset("Amber", Color(0xFFFFB300)),
    SwatchPreset("Orange", Color(0xFFFB8C00)),
    SwatchPreset("Deep Orange", Color(0xFFF4511E))
)

/**
 * Studio Look & Feel live-preview hub wired cleanly to [StudioSettingsSnapshot] & [StudioSettingsStore].
 * Uses MyPlayer's MaterialTheme.colorScheme / ThemeState exclusively.
 */
@Composable
fun LookAndFeelScreen(
    snapshot: StudioSettingsSnapshot,
    onUpdate: (suspend StudioSettingsStore.() -> Unit) -> Unit,
    @Suppress("UNUSED_PARAMETER") store: StudioSettingsStore,
    @Suppress("UNUSED_PARAMETER") onApplyThemeMode: (StudioDarkMode, Boolean) -> Unit,
    onOpenPlayerDesignGallery: () -> Unit,
    onBack: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val cs = MaterialTheme.colorScheme
    val bottomBarInset = com.myplayer.app.data.preferences.StudioRuntimeBridge.bottomBarPadding
    val safeBottomPadding = maxOf(
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
        bottomBarInset
    )
    var activeTab by rememberSaveable { mutableStateOf(LookAndFeelTab.THEME) }
    var showSliderDialog by rememberSaveable { mutableStateOf(false) }
    var showLyricsPositionDialog by rememberSaveable { mutableStateOf(false) }
    var showDefaultTabDialog by rememberSaveable { mutableStateOf(false) }
    var showGridSizeDialog by rememberSaveable { mutableStateOf(false) }
    var showNavBarStyleDialog by rememberSaveable { mutableStateOf(false) }
    var showCustomColorDialog by rememberSaveable { mutableStateOf(false) }

    val configuration = LocalConfiguration.current
    val sideBySide = configuration.screenWidthDp > configuration.screenHeightDp
    val screenHeightDp = configuration.screenHeightDp.toFloat()
    val frameHeight = if (sideBySide) {
        (screenHeightDp * 0.86f).coerceIn(200f, 440f).dp
    } else {
        (screenHeightDp * 0.45f).coerceIn(250f, 450f).dp
    }

    val previewColorScheme = rememberPreviewColorScheme(
        darkMode = snapshot.darkMode,
        pureBlack = snapshot.pureBlack,
        dynamicTheme = snapshot.dynamicTheme,
        selectedThemeColorArgb = snapshot.selectedThemeColorArgb,
        baseScheme = cs
    )

    val preview: @Composable (Dp) -> Unit = { height ->
        val useScaledPlayer = activeTab == LookAndFeelTab.PLAYER
        MaterialTheme(colorScheme = previewColorScheme) {
            if (useScaledPlayer) {
                StudioScaledPhoneMock(height = height, baseWidth = 248.dp) {
                    PlayerDesignMockPreview(
                        design = snapshot.playerDesign,
                        sliderStyle = snapshot.sliderStyle
                    )
                }
            } else {
                StudioPhoneMockFrame(modifier = Modifier.height(height)) {
                    when (activeTab) {
                        LookAndFeelTab.LYRICS -> LyricsSampleInterior(
                            snapshot = snapshot,
                            darkMode = snapshot.darkMode
                        )
                        else -> HomePhonePreviewInterior(snapshot = snapshot)
                    }
                }
            }
        }
    }

    val controls: @Composable () -> Unit = {
        Crossfade(targetState = activeTab, label = "look_and_feel_tab") { tab ->
            when (tab) {
                LookAndFeelTab.THEME -> ThemeTabControls(
                    snapshot = snapshot,
                    onSelectMode = { mode, pureBlack ->
                        val resolvedPureBlack = if (mode == StudioDarkMode.OFF) false else pureBlack
                        com.myplayer.app.data.preferences.StudioRuntimeBridge.applyDarkMode(context, mode, resolvedPureBlack)
                        com.myplayer.app.ui.myplayer.MyPlayerAppearanceThemeBridge.amoledBlack = resolvedPureBlack
                        if (!ThemeState.isCrimsonTheme && !ThemeState.isLiquidGlassTheme) {
                            ThemeState.isDarkMode = when (mode) {
                                StudioDarkMode.AUTO -> systemDark
                                StudioDarkMode.ON -> true
                                StudioDarkMode.OFF -> false
                            }
                        }
                        onUpdate {
                            setDarkModeAndPureBlack(mode, resolvedPureBlack)
                        }
                    },
                    onSelectDynamic = {
                        com.myplayer.app.data.preferences.StudioRuntimeBridge.applyThemeColor(context, 0, dynamic = true)
                        com.myplayer.app.ui.myplayer.MyPlayerAppearanceThemeBridge.accentOption =
                            com.myplayer.app.ui.myplayer.MyPlayerAccentOption.PURE_EDITORIAL
                        onUpdate {
                            setThemeColor(dynamic = true, argb = 0)
                        }
                    },
                    onSelectColor = { color ->
                        val argb = color.toArgb()
                        com.myplayer.app.data.preferences.StudioRuntimeBridge.applyThemeColor(context, argb, dynamic = false)
                        com.myplayer.app.ui.myplayer.MyPlayerAccentOption.entries
                            .firstOrNull { it.color.toArgb() == argb }
                            ?.let { com.myplayer.app.ui.myplayer.MyPlayerAppearanceThemeBridge.accentOption = it }
                        onUpdate {
                            setThemeColor(dynamic = false, argb = argb)
                        }
                    },
                    onOpenCustomColor = { showCustomColorDialog = true }
                )

                LookAndFeelTab.PLAYER -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    StudioExpressiveGroup(
                        items = listOf(
                            StudioExpressiveItem(
                                icon = Icons.Rounded.Palette,
                                title = "Player theme",
                                subtitle = snapshot.playerDesign.label,
                                onClick = onOpenPlayerDesignGallery
                            ),
                            StudioExpressiveItem(
                                icon = Icons.Rounded.LinearScale,
                                title = "Player slider style",
                                subtitle = snapshot.sliderStyle.label,
                                onClick = { showSliderDialog = true }
                            )
                        )
                    )
                }

                LookAndFeelTab.MINI -> Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        StudioExpressiveGroup(
                            items = listOf(
                                StudioExpressiveItem(
                                    icon = Icons.Rounded.ViewAgenda,
                                    title = "Use Studio mini-player",
                                    subtitle = "Enable customizable mini-player designs & action slots",
                                    trailing = {
                                        Switch(
                                            checked = snapshot.useStudioMiniPlayer,
                                            onCheckedChange = { enabled ->
                                                com.myplayer.app.data.preferences.StudioRuntimeBridge.applyUseStudioMiniPlayer(context, enabled)
                                                onUpdate { setUseStudioMiniPlayer(enabled) }
                                            }
                                        )
                                    },
                                    onClick = {
                                        val next = !snapshot.useStudioMiniPlayer
                                        com.myplayer.app.data.preferences.StudioRuntimeBridge.applyUseStudioMiniPlayer(context, next)
                                        onUpdate { setUseStudioMiniPlayer(next) }
                                    }
                                ),
                                StudioExpressiveItem(
                                    icon = Icons.Rounded.Bedtime,
                                    title = "Pure Black MiniPlayer",
                                    subtitle = "Use true #000000 OLED surface for the mini-player",
                                    trailing = {
                                        Switch(
                                            checked = snapshot.pureBlackMiniPlayer,
                                            onCheckedChange = { enabled ->
                                                com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                                                    context,
                                                    com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.copy(pureBlackMiniPlayer = enabled)
                                                )
                                                onUpdate { setPureBlackMiniPlayer(enabled) }
                                            }
                                        )
                                    },
                                    onClick = {
                                        val next = !snapshot.pureBlackMiniPlayer
                                        com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                                            context,
                                            com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.copy(pureBlackMiniPlayer = next)
                                        )
                                        onUpdate { setPureBlackMiniPlayer(next) }
                                    }
                                )
                            )
                        )
                    }
                    MiniPlayerBgStyleChips(
                        selected = snapshot.miniPlayerBgStyle,
                        onSelect = { style ->
                            com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                                context,
                                com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.copy(miniPlayerBgStyle = style)
                            )
                            onUpdate { setMiniPlayerBgStyle(style) }
                        }
                    )
                    MiniPlayerDesignGridPicker(
                        selected = snapshot.miniPlayerDesign,
                        snapshot = snapshot,
                        onSelect = { design ->
                            com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                                context,
                                com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.copy(
                                    miniPlayerDesign = design,
                                    useStudioMiniPlayer = true
                                )
                            )
                            onUpdate {
                                setMiniPlayerDesign(design)
                                setUseStudioMiniPlayer(true)
                            }
                        }
                    )
                    MiniPlayerButtonsCustomizer(
                        design = snapshot.miniPlayerDesign,
                        chosen = snapshot.getMiniPlayerButtons(snapshot.miniPlayerDesign),
                        onSlotAssign = { slotIndex, action ->
                            onUpdate { updateMiniPlayerSlot(snapshot.miniPlayerDesign, slotIndex, action) }
                        },
                        onReset = {
                            onUpdate { resetMiniPlayerButtons(snapshot.miniPlayerDesign) }
                        }
                    )
                }

                LookAndFeelTab.LYRICS -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    StudioExpressiveGroup(
                        items = listOf(
                            StudioExpressiveItem(
                                icon = Icons.Rounded.Lyrics,
                                title = "Lyrics text position",
                                subtitle = snapshot.lyricsPosition.label,
                                onClick = { showLyricsPositionDialog = true }
                            )
                        )
                    )
                }

                LookAndFeelTab.HOME -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    StudioExpressiveGroup(
                        items = listOf(
                            StudioExpressiveItem(
                                icon = Icons.Rounded.Home,
                                title = "Default open tab",
                                subtitle = snapshot.defaultTab.label,
                                onClick = { showDefaultTabDialog = true }
                            ),
                            StudioExpressiveItem(
                                icon = Icons.Rounded.GridView,
                                title = "Grid cell size",
                                subtitle = snapshot.gridSize.label,
                                onClick = { showGridSizeDialog = true }
                            ),
                            StudioExpressiveItem(
                                icon = Icons.Rounded.ViewAgenda,
                                title = "Navigation bar style",
                                subtitle = navBarStyleDisplayLabel(snapshot.navBarStyle),
                                onClick = { showNavBarStyleDialog = true }
                            ),
                            StudioExpressiveItem(
                                icon = Icons.Rounded.SpaceDashboard,
                                title = "Slim bottom navigation bar",
                                subtitle = "Tighter bar with compact indicators",
                                trailing = {
                                    Switch(
                                        checked = snapshot.slimNavBar,
                                        onCheckedChange = { enabled ->
                                            com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                                                context,
                                                com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.copy(slimNavBar = enabled)
                                            )
                                            onUpdate { setSlimNavBar(enabled) }
                                        }
                                    )
                                },
                                onClick = {
                                    val next = !snapshot.slimNavBar
                                    com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.copy(slimNavBar = next)
                                    )
                                    onUpdate { setSlimNavBar(next) }
                                }
                            ),
                            StudioExpressiveItem(
                                icon = Icons.Rounded.AutoAwesome,
                                title = "Show greeting card",
                                subtitle = "Display time-aware banner on Home",
                                trailing = {
                                    Switch(
                                        checked = snapshot.showHomeGreeting,
                                        onCheckedChange = { enabled ->
                                            com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                                                context,
                                                com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.copy(showHomeGreeting = enabled)
                                            )
                                            onUpdate { setShowHomeGreeting(enabled) }
                                        }
                                    )
                                },
                                onClick = {
                                    val next = !snapshot.showHomeGreeting
                                    com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.copy(showHomeGreeting = next)
                                    )
                                    onUpdate { setShowHomeGreeting(next) }
                                }
                            ),
                            StudioExpressiveItem(
                                icon = Icons.Rounded.Search,
                                title = "Show search bar on Home",
                                subtitle = "Quick search pill right on your Home feed",
                                trailing = {
                                    Switch(
                                        checked = snapshot.showHomeSearchBar,
                                        onCheckedChange = { enabled ->
                                            com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                                                context,
                                                com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.copy(showHomeSearchBar = enabled)
                                            )
                                            onUpdate { setShowHomeSearchBar(enabled) }
                                        }
                                    )
                                },
                                onClick = {
                                    val next = !snapshot.showHomeSearchBar
                                    com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.copy(showHomeSearchBar = next)
                                    )
                                    onUpdate { setShowHomeSearchBar(next) }
                                }
                            ),
                            StudioExpressiveItem(
                                icon = Icons.Rounded.Celebration,
                                title = "Festival touches",
                                subtitle = "Subtle seasonal accents across Home",
                                trailing = {
                                    Switch(
                                        checked = snapshot.festivalTouches,
                                        onCheckedChange = { enabled ->
                                            com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                                                context,
                                                com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.copy(festivalTouches = enabled)
                                            )
                                            onUpdate { setFestivalTouches(enabled) }
                                        }
                                    )
                                },
                                onClick = {
                                    val next = !snapshot.festivalTouches
                                    com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                                        context,
                                        com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.copy(festivalTouches = next)
                                    )
                                    onUpdate { setFestivalTouches(next) }
                                }
                            )
                        )
                    )
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
            .statusBarsPadding()
    ) {
        // Top App Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 8.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = cs.onSurface
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "Look & Feel",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        if (sideBySide) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    preview((maxHeight - 8.dp).coerceAtMost(frameHeight))
                }
                Column(
                    modifier = Modifier
                        .weight(1.05f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LookAndFeelTabStrip(
                        selected = activeTab,
                        onSelect = { activeTab = it }
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        controls()
                        Spacer(modifier = Modifier.height(28.dp + safeBottomPadding))
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(8.dp))
                preview(frameHeight)
                Spacer(modifier = Modifier.height(18.dp))
                LookAndFeelTabStrip(
                    selected = activeTab,
                    onSelect = { activeTab = it }
                )
                Spacer(modifier = Modifier.height(16.dp))
                controls()
                Spacer(modifier = Modifier.height(36.dp + safeBottomPadding))
            }
        }
    }

    if (showSliderDialog) {
        SliderStylePickerDialog(
            current = snapshot.sliderStyle,
            onSelect = { style ->
                com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                    context,
                    com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.copy(sliderStyle = style)
                )
                onUpdate { setSliderStyle(style) }
                showSliderDialog = false
            },
            onDismiss = { showSliderDialog = false }
        )
    }

    if (showLyricsPositionDialog) {
        StudioRadioPickerDialog(
            title = "Lyrics text position",
            options = StudioLyricsPosition.entries.map { it to it.label },
            selected = snapshot.lyricsPosition,
            onSelect = { pos ->
                com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                    context,
                    com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.copy(lyricsPosition = pos)
                )
                onUpdate { setLyricsPosition(pos) }
            },
            onDismiss = { showLyricsPositionDialog = false }
        )
    }

    if (showDefaultTabDialog) {
        StudioRadioPickerDialog(
            title = "Default open tab",
            options = StudioDefaultTab.entries.map { it to it.label },
            selected = snapshot.defaultTab,
            onSelect = { tab ->
                com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                    context,
                    com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.copy(defaultTab = tab)
                )
                onUpdate { setDefaultTab(tab) }
            },
            onDismiss = { showDefaultTabDialog = false }
        )
    }

    if (showGridSizeDialog) {
        StudioRadioPickerDialog(
            title = "Grid cell size",
            options = StudioGridSize.entries.map { it to it.label },
            selected = snapshot.gridSize,
            onSelect = { size ->
                com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                    context,
                    com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.copy(gridSize = size)
                )
                onUpdate { setGridSize(size) }
            },
            onDismiss = { showGridSizeDialog = false }
        )
    }

    if (showNavBarStyleDialog) {
        StudioRadioPickerDialog(
            title = "Navigation bar style",
            options = StudioNavBarStyle.entries.map { it to navBarStyleDisplayLabel(it) },
            selected = snapshot.navBarStyle,
            onSelect = { style ->
                com.myplayer.app.data.preferences.StudioRuntimeBridge.syncSnapshot(
                    context,
                    com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.copy(navBarStyle = style)
                )
                onUpdate { setNavBarStyle(style) }
            },
            onDismiss = { showNavBarStyleDialog = false }
        )
    }

    if (showCustomColorDialog) {
        val seed = if (!snapshot.dynamicTheme && snapshot.selectedThemeColorArgb != 0) {
            Color(snapshot.selectedThemeColorArgb)
        } else {
            cs.primary
        }
        StudioHueColorPickerDialog(
            initialColor = seed,
            onDismiss = { showCustomColorDialog = false },
            onConfirm = { picked ->
                val argb = picked.toArgb()
                com.myplayer.app.data.preferences.StudioRuntimeBridge.applyThemeColor(context, argb, dynamic = false)
                com.myplayer.app.ui.myplayer.MyPlayerAccentOption.entries
                    .firstOrNull { it.color.toArgb() == argb }
                    ?.let { com.myplayer.app.ui.myplayer.MyPlayerAppearanceThemeBridge.accentOption = it }
                onUpdate {
                    setThemeColor(dynamic = false, argb = argb)
                }
                showCustomColorDialog = false
            }
        )
    }
}

private fun navBarStyleDisplayLabel(style: StudioNavBarStyle): String = when (style) {
    StudioNavBarStyle.PILL -> "Pill (Material)"
    StudioNavBarStyle.GRADIENT -> "Gradient capsule"
    StudioNavBarStyle.UNDERLINE -> "Underline"
    StudioNavBarStyle.OUTLINED -> "Outlined box"
}

@Composable
private fun MiniPlayerBgStyleChips(
    selected: StudioMiniPlayerBgStyle,
    onSelect: (StudioMiniPlayerBgStyle) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme
    val cardShape = if (isCrimson) RectangleShape else RoundedCornerShape(24.dp)
    val chipShape = if (isCrimson) RectangleShape else RoundedCornerShape(50)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh),
        border = if (isCrimson) BorderStroke(1.5.dp, cs.outline) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "MiniPlayer background style",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioMiniPlayerBgStyle.entries.forEach { style ->
                    val active = style == selected
                    Surface(
                        shape = chipShape,
                        color = if (active) cs.primary else cs.surfaceContainerHighest,
                        border = if (isCrimson) BorderStroke(1.dp, cs.outline) else null,
                        modifier = Modifier.clickable { onSelect(style) }
                    ) {
                        Text(
                            text = style.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) cs.onPrimary else cs.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberPreviewColorScheme(
    darkMode: StudioDarkMode,
    pureBlack: Boolean,
    dynamicTheme: Boolean,
    selectedThemeColorArgb: Int,
    baseScheme: ColorScheme
): ColorScheme {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (darkMode) {
        StudioDarkMode.AUTO -> systemDark
        StudioDarkMode.ON -> true
        StudioDarkMode.OFF -> false
    }
    return remember(useDark, pureBlack, dynamicTheme, selectedThemeColorArgb, baseScheme) {
        val hasCustomSeed = !dynamicTheme && selectedThemeColorArgb != 0
        val seed = if (hasCustomSeed) Color(selectedThemeColorArgb) else baseScheme.primary
        val accent = if (hasCustomSeed || dynamicTheme) seed else if (useDark) Color(0xFFE2E8F0) else Color(0xFF17171C)
        val onAccent = if (accent.luminance() > 0.5f) Color(0xFF101014) else Color.White
        val tertiary = if (hasCustomSeed || dynamicTheme) lerp(accent, Color(0xFF22D3EE), 0.35f) else Color(0xFF8B5CF6)

        if (useDark) {
            val bg = if (pureBlack) Color.Black else Color(0xFF0B0B0F)
            val surf = if (pureBlack) Color(0xFF08080A) else Color(0xFF141419)
            val surfHigh = if (pureBlack) Color(0xFF121216) else Color(0xFF1E1E26)
            val surfHighest = if (pureBlack) Color(0xFF1B1B20) else Color(0xFF282832)
            darkColorScheme(
                primary = accent,
                onPrimary = onAccent,
                primaryContainer = lerp(accent, Color.Black, 0.55f),
                onPrimaryContainer = Color.White,
                secondary = lerp(accent, Color.White, 0.35f),
                onSecondary = Color(0xFF101014),
                secondaryContainer = surfHigh,
                onSecondaryContainer = Color.White,
                tertiary = tertiary,
                onTertiary = if (tertiary.luminance() > 0.5f) Color.Black else Color.White,
                background = bg,
                onBackground = Color(0xFFF5F5F7),
                surface = surf,
                onSurface = Color(0xFFF5F5F7),
                surfaceVariant = surfHigh,
                onSurfaceVariant = Color(0xFFA0A0AE),
                surfaceContainerLowest = bg,
                surfaceContainerLow = surf,
                surfaceContainer = surf,
                surfaceContainerHigh = surfHigh,
                surfaceContainerHighest = surfHighest,
                outline = Color(0xFF34343E),
                outlineVariant = Color(0xFF26262E)
            )
        } else {
            val bg = Color(0xFFF9F9FB)
            val surf = Color(0xFFFFFFFF)
            val surfHigh = Color(0xFFF0F0F5)
            val surfHighest = Color(0xFFE4E4EC)
            lightColorScheme(
                primary = accent,
                onPrimary = onAccent,
                primaryContainer = lerp(accent, Color.White, 0.78f),
                onPrimaryContainer = Color(0xFF17171C),
                secondary = lerp(accent, Color.Black, 0.25f),
                onSecondary = Color.White,
                secondaryContainer = surfHigh,
                onSecondaryContainer = Color(0xFF17171C),
                tertiary = tertiary,
                onTertiary = Color.White,
                background = bg,
                onBackground = Color(0xFF17171C),
                surface = surf,
                onSurface = Color(0xFF17171C),
                surfaceVariant = surfHigh,
                onSurfaceVariant = Color(0xFF5F5F6D),
                surfaceContainerLowest = surf,
                surfaceContainerLow = Color(0xFFF5F5F8),
                surfaceContainer = surfHigh,
                surfaceContainerHigh = surfHigh,
                surfaceContainerHighest = surfHighest,
                outline = Color(0xFFD6D6E0),
                outlineVariant = Color(0xFFE4E4EC)
            )
        }
    }
}

/* ─────────────────────────── Pill Tab Strip ─────────────────────────── */

@Composable
private fun LookAndFeelTabStrip(
    selected: LookAndFeelTab,
    onSelect: (LookAndFeelTab) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LookAndFeelTab.entries.forEach { tab ->
            val active = tab == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (active) cs.primary else cs.surfaceContainerHighest)
                    .clickable { onSelect(tab) }
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) cs.onPrimary else cs.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

/* ─────────────────────────── Theme Tab ─────────────────────────── */

@Composable
private fun ThemeTabControls(
    snapshot: StudioSettingsSnapshot,
    onSelectMode: (StudioDarkMode, Boolean) -> Unit,
    onSelectDynamic: () -> Unit,
    onSelectColor: (Color) -> Unit,
    onOpenCustomColor: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme
    val cardShape = if (isCrimson) RectangleShape else RoundedCornerShape(24.dp)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh),
        border = if (isCrimson) BorderStroke(1.5.dp, cs.outline) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Theme Mode 4-circle row: Auto | divider | Light | Dark | Pure black
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Theme mode",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ModeCircleButton(
                        label = "Auto",
                        fillColor = cs.surfaceContainerHighest,
                        selected = snapshot.darkMode == StudioDarkMode.AUTO,
                        showSyncIcon = true,
                        onClick = { onSelectMode(StudioDarkMode.AUTO, snapshot.pureBlack) }
                    )

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(34.dp)
                            .background(cs.outlineVariant)
                    )

                    ModeCircleButton(
                        label = "Light",
                        fillColor = Color(0xFFF6F6FA),
                        selected = snapshot.darkMode == StudioDarkMode.OFF && !snapshot.pureBlack,
                        showSyncIcon = false,
                        onClick = { onSelectMode(StudioDarkMode.OFF, false) }
                    )

                    ModeCircleButton(
                        label = "Dark",
                        fillColor = Color(0xFF1C1C24),
                        selected = snapshot.darkMode == StudioDarkMode.ON && !snapshot.pureBlack,
                        showSyncIcon = false,
                        onClick = { onSelectMode(StudioDarkMode.ON, false) }
                    )

                    ModeCircleButton(
                        label = "Black",
                        fillColor = Color.Black,
                        selected = snapshot.darkMode == StudioDarkMode.ON && snapshot.pureBlack,
                        showSyncIcon = false,
                        onClick = { onSelectMode(StudioDarkMode.ON, true) }
                    )
                }
            }

            // Color Palette 21-swatch 2-tone row + Custom ARGB hue-wheel dialog
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Color palette",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface
                )

                val currentColor = Color(snapshot.selectedThemeColorArgb)
                val isCustomColor = !snapshot.dynamicTheme &&
                    snapshot.selectedThemeColorArgb != 0 &&
                    LookAndFeelSwatches.none { !it.isDynamic && it.color.toArgb() == snapshot.selectedThemeColorArgb }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(LookAndFeelSwatches) { preset ->
                        val isSelected = if (preset.isDynamic) {
                            snapshot.dynamicTheme || snapshot.selectedThemeColorArgb == 0
                        } else {
                            !snapshot.dynamicTheme && preset.color.toArgb() == snapshot.selectedThemeColorArgb
                        }
                        TwoTonePaletteSwatch(
                            seedColor = if (preset.isDynamic) cs.primary else preset.color,
                            isDynamic = preset.isDynamic,
                            isSelected = isSelected,
                            onClick = {
                                if (preset.isDynamic) onSelectDynamic() else onSelectColor(preset.color)
                            }
                        )
                    }
                    item {
                        CustomHuePaletteButton(
                            currentColor = currentColor,
                            isSelected = isCustomColor,
                            onClick = onOpenCustomColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeCircleButton(
    label: String,
    fillColor: Color,
    selected: Boolean,
    showSyncIcon: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val borderWidth by animateDpAsState(
        targetValue = if (selected) 3.dp else 1.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "mode_border"
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.07f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "mode_scale"
    )
    val iconTint = if (fillColor.luminance() > 0.5f) Color(0xFF17171C) else Color.White

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .background(fillColor)
                .border(
                    width = borderWidth,
                    color = if (selected) cs.primary else cs.outlineVariant,
                    shape = CircleShape
                )
                .clickable(onClick = onClick)
        ) {
            if (showSyncIcon) {
                Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                androidx.compose.animation.AnimatedVisibility(
                    visible = selected,
                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.4f),
                    exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.4f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = label,
                        tint = if (fillColor == Color.Black) cs.primary else iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) cs.primary else cs.onSurfaceVariant
        )
    }
}

@Composable
private fun TwoTonePaletteSwatch(
    seedColor: Color,
    isDynamic: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val cornerRadius by animateDpAsState(
        targetValue = if (isSelected) 13.dp else 24.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "swatch_corner"
    )
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.08f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "swatch_scale"
    )
    val shape = RoundedCornerShape(cornerRadius)
    val topTone = if (isDynamic) cs.primary else seedColor
    val leftTone = if (isDynamic) cs.secondaryContainer else lerp(seedColor, Color.Black, 0.32f)
    val rightTone = if (isDynamic) cs.tertiary else lerp(seedColor, Color.White, 0.38f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .then(
                if (isSelected) Modifier.border(3.dp, cs.onSurface, shape)
                else Modifier.border(1.dp, cs.outlineVariant.copy(alpha = 0.55f), shape)
            )
            .clickable(onClick = onClick)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Top half
            drawRect(
                color = topTone,
                topLeft = Offset.Zero,
                size = Size(size.width, size.height / 2f)
            )
            // Bottom-left quadrant
            drawRect(
                color = leftTone,
                topLeft = Offset(0f, size.height / 2f),
                size = Size(size.width / 2f, size.height / 2f)
            )
            // Bottom-right quadrant
            drawRect(
                color = rightTone,
                topLeft = Offset(size.width / 2f, size.height / 2f),
                size = Size(size.width / 2f, size.height / 2f)
            )
        }
        if (isSelected) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.48f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        } else if (isDynamic) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = "Dynamic",
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun CustomHuePaletteButton(
    currentColor: Color,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val cornerRadius by animateDpAsState(
        targetValue = if (isSelected) 13.dp else 24.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "custom_corner"
    )
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.08f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "custom_scale"
    )
    val shape = RoundedCornerShape(cornerRadius)
    val hueWheel = remember {
        Brush.sweepGradient(
            (0..6).map { Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f))) }
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .then(
                if (isSelected) Modifier.border(3.dp, cs.onSurface, shape)
                else Modifier
            )
            .background(if (isSelected) SolidColor(currentColor) else hueWheel)
            .clickable(onClick = onClick)
    ) {
        Icon(
            imageVector = Icons.Rounded.Palette,
            contentDescription = "Custom color",
            tint = if (isSelected) {
                if (currentColor.luminance() > 0.5f) Color.Black else Color.White
            } else {
                Color.White
            },
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
private fun StudioHueColorPickerDialog(
    initialColor: Color,
    onDismiss: () -> Unit,
    onConfirm: (Color) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme
    val initialHsv = remember(initialColor) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initialColor.toArgb(), it) }
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1].coerceAtLeast(0.15f)) }
    var value by remember { mutableFloatStateOf(initialHsv[2].coerceAtLeast(0.25f)) }

    val pickedColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, value)))
    val hex = remember(pickedColor) { "%06X".format(pickedColor.toArgb() and 0xFFFFFF) }
    var hexInput by remember(hex) { mutableStateOf(hex) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = if (isCrimson) RectangleShape else RoundedCornerShape(24.dp),
            color = cs.surfaceContainerHigh,
            border = if (isCrimson) BorderStroke(2.dp, cs.outline) else null,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Custom accent color",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface
                )

                // Saturation / Value pad
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.45f)
                        .clip(RoundedCornerShape(14.dp))
                        .pointerInput(Unit) {
                            detectTapGestures { pos ->
                                saturation = (pos.x / size.width).coerceIn(0f, 1f)
                                value = 1f - (pos.y / size.height).coerceIn(0f, 1f)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                saturation = (change.position.x / size.width).coerceIn(0f, 1f)
                                value = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                            }
                        }
                ) {
                    val pureHue = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                    Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Color.White, pureHue))))
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black))))
                    Canvas(Modifier.matchParentSize()) {
                        val cx = saturation * size.width
                        val cy = (1f - value) * size.height
                        drawCircle(Color.White, 9.dp.toPx(), Offset(cx, cy), style = Stroke(2.dp.toPx()))
                        drawCircle(Color.Black.copy(alpha = 0.55f), 11.dp.toPx(), Offset(cx, cy), style = Stroke(1.dp.toPx()))
                    }
                }

                // Hue rail
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                (0..6).map { Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f))) }
                            )
                        )
                        .pointerInput(Unit) {
                            detectTapGestures { pos ->
                                hue = (pos.x / size.width).coerceIn(0f, 1f) * 360f
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                hue = (change.position.x / size.width).coerceIn(0f, 1f) * 360f
                            }
                        }
                ) {
                    Canvas(Modifier.matchParentSize()) {
                        val cx = (hue / 360f) * size.width
                        drawCircle(Color.White, 10.dp.toPx(), Offset(cx, size.height / 2f), style = Stroke(2.5.dp.toPx()))
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(pickedColor)
                            .border(1.dp, cs.outline, RoundedCornerShape(12.dp))
                    )
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { raw ->
                            val clean = raw.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }.take(6)
                            hexInput = clean
                            if (clean.length == 6) {
                                runCatching {
                                    val argb = android.graphics.Color.parseColor("#$clean")
                                    val hsv = FloatArray(3)
                                    android.graphics.Color.colorToHSV(argb, hsv)
                                    hue = hsv[0]
                                    saturation = hsv[1]
                                    value = hsv[2]
                                }
                            }
                        },
                        label = { Text("Hex") },
                        prefix = { Text("#") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = cs.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    TextButton(onClick = { onConfirm(pickedColor) }) {
                        Text("Apply", color = cs.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/* ─────────────────────────── Mini-Player Tab ─────────────────────────── */

@Composable
private fun MiniPlayerDesignGridPicker(
    selected: StudioMiniPlayerDesign,
    snapshot: StudioSettingsSnapshot,
    onSelect: (StudioMiniPlayerDesign) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Text(
            text = "Mini-player design",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = cs.onSurface
        )
        Text(
            text = "Pick the shape and layout of the collapsed mini-player",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))

        StudioMiniPlayerDesign.entries.chunked(2).forEach { rowDesigns ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                rowDesigns.forEach { design ->
                    MiniPlayerDesignTile(
                        design = design,
                        actions = snapshot.getMiniPlayerButtons(design),
                        selected = design == selected,
                        onClick = { onSelect(design) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowDesigns.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MiniPlayerDesignTile(
    design: StudioMiniPlayerDesign,
    actions: List<StudioMiniPlayerAction>,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme
    val cardShape = if (isCrimson) RectangleShape else RoundedCornerShape(18.dp)
    val borderColor = if (selected) cs.primary else cs.outlineVariant.copy(alpha = if (isCrimson) 1f else 0.7f)

    Column(
        modifier = modifier
            .clip(cardShape)
            .clickable(onClick = onClick)
            .background(cs.surfaceContainerHigh, cardShape)
            .border(if (selected) 2.dp else 1.dp, borderColor, cardShape)
            .padding(12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(cs.surfaceContainerLowest)
                .padding(horizontal = 8.dp)
        ) {
            val barShape = when (design) {
                StudioMiniPlayerDesign.FLAT -> RoundedCornerShape(6.dp)
                StudioMiniPlayerDesign.FLOATING -> RoundedCornerShape(12.dp)
                else -> RoundedCornerShape(50)
            }
            val artShape = if (design == StudioMiniPlayerDesign.FLAT || design == StudioMiniPlayerDesign.FLOATING) {
                RoundedCornerShape(5.dp)
            } else {
                CircleShape
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (design == StudioMiniPlayerDesign.FLOATING) 0.90f else 1f)
                    .then(if (design == StudioMiniPlayerDesign.FLOATING) Modifier.shadow(6.dp, barShape, clip = false) else Modifier)
                    .height(42.dp)
                    .clip(barShape)
                    .background(cs.surfaceContainerHighest),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(artShape)
                            .background(cs.primary.copy(alpha = 0.28f))
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(cs.onSurface.copy(alpha = 0.35f))
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.45f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(cs.onSurfaceVariant.copy(alpha = 0.32f))
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    actions.forEachIndexed { idx, action ->
                        if (idx > 0) Spacer(modifier = Modifier.width(2.dp))
                        if (action == StudioMiniPlayerAction.PLAY_PAUSE && design != StudioMiniPlayerDesign.FLAT) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(cs.primary)
                            ) {
                                Icon(
                                    imageVector = miniPlayerActionIcon(action),
                                    contentDescription = null,
                                    tint = cs.onPrimary,
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                        } else {
                            Icon(
                                imageVector = miniPlayerActionIcon(action),
                                contentDescription = null,
                                tint = cs.onSurface.copy(alpha = 0.8f),
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }
                if (design == StudioMiniPlayerDesign.FLAT) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth(0.44f)
                            .height(2.dp)
                            .background(cs.primary)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = design.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) cs.primary else cs.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MiniPlayerButtonsCustomizer(
    design: StudioMiniPlayerDesign,
    chosen: List<StudioMiniPlayerAction>,
    onSlotAssign: (Int, StudioMiniPlayerAction) -> Unit,
    onReset: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme
    val defaults = StudioCatalogs.DefaultMiniPlayerButtons[design]
    val isDefault = chosen == defaults
    var selectedSlot by remember(design) { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Buttons",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface
                )
                Text(
                    text = "Select slot 1, 2, or 3 then tap an action to swap",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            if (!isDefault) {
                TextButton(
                    onClick = {
                        onReset()
                        selectedSlot = 0
                    }
                ) {
                    Text("Reset", color = cs.primary, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 3 selectable slot cards
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            chosen.forEachIndexed { index, action ->
                val isSelectedSlot = index == selectedSlot
                val slotShape = if (isCrimson) RectangleShape else RoundedCornerShape(16.dp)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(slotShape)
                        .background(if (isSelectedSlot) cs.primaryContainer else cs.surfaceContainerHigh, slotShape)
                        .border(
                            width = if (isSelectedSlot) 2.dp else 1.dp,
                            color = if (isSelectedSlot) cs.primary else cs.outlineVariant.copy(alpha = 0.6f),
                            shape = slotShape
                        )
                        .clickable { selectedSlot = index }
                        .padding(vertical = 12.dp, horizontal = 6.dp)
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (isSelectedSlot) cs.primary else cs.surfaceContainerHighest)
                        ) {
                            Icon(
                                imageVector = miniPlayerActionIcon(action),
                                contentDescription = action.label,
                                tint = if (isSelectedSlot) cs.onPrimary else cs.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(if (isSelectedSlot) cs.onPrimary else cs.primary)
                        ) {
                            Text(
                                text = "${index + 1}",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelectedSlot) cs.primary else cs.onPrimary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = action.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelectedSlot) cs.onPrimaryContainer else cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // FlowRow of all 12 action chips with automatic slot swapping
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            StudioMiniPlayerAction.entries.forEach { action ->
                val assignedIndex = chosen.indexOf(action)
                val inUse = assignedIndex >= 0
                val chipShape = if (isCrimson) RectangleShape else RoundedCornerShape(50)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier
                        .clip(chipShape)
                        .background(if (inUse) cs.secondaryContainer else cs.surfaceContainerHigh, chipShape)
                        .border(
                            width = 1.dp,
                            color = if (inUse) cs.primary.copy(alpha = 0.65f) else cs.outlineVariant.copy(alpha = 0.6f),
                            shape = chipShape
                        )
                        .clickable {
                            onSlotAssign(selectedSlot, action)
                            selectedSlot = (selectedSlot + 1) % 3
                        }
                        .padding(start = 10.dp, end = 13.dp, top = 8.dp, bottom = 8.dp)
                ) {
                    if (inUse) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(cs.primary)
                        ) {
                            Text(
                                text = "${assignedIndex + 1}",
                                color = cs.onPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Icon(
                            imageVector = miniPlayerActionIcon(action),
                            contentDescription = null,
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Text(
                        text = action.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (inUse) cs.onSecondaryContainer else cs.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun miniPlayerActionIcon(action: StudioMiniPlayerAction): ImageVector = when (action) {
    StudioMiniPlayerAction.PLAY_PAUSE -> Icons.Rounded.PlayArrow
    StudioMiniPlayerAction.PREVIOUS -> Icons.Rounded.SkipPrevious
    StudioMiniPlayerAction.NEXT -> Icons.Rounded.SkipNext
    StudioMiniPlayerAction.LIKE -> Icons.Rounded.FavoriteBorder
    StudioMiniPlayerAction.ADD_TO_PLAYLIST -> Icons.AutoMirrored.Rounded.PlaylistAdd
    StudioMiniPlayerAction.SUBSCRIBE_ARTIST -> Icons.Rounded.PersonAdd
    StudioMiniPlayerAction.VIEW_ARTIST -> Icons.Rounded.Person
    StudioMiniPlayerAction.START_RADIO -> Icons.Rounded.Radio
    StudioMiniPlayerAction.DOWNLOAD -> Icons.Rounded.Download
    StudioMiniPlayerAction.SLEEP_TIMER -> Icons.Rounded.Bedtime
    StudioMiniPlayerAction.SHUFFLE -> Icons.Rounded.Shuffle
    StudioMiniPlayerAction.REPEAT -> Icons.Rounded.Repeat
}

/* ─────────────────────────── Live Phone Previews ─────────────────────────── */

private fun greetingByHour(): String {
    return when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..20 -> "Good evening"
        else -> "Good night"
    }
}

@Composable
private fun HomePhonePreviewInterior(snapshot: StudioSettingsSnapshot) {
    val cs = MaterialTheme.colorScheme
    val systemDark = isSystemInDarkTheme()
    val useDark = when (snapshot.darkMode) {
        StudioDarkMode.AUTO -> systemDark
        StudioDarkMode.ON -> true
        StudioDarkMode.OFF -> false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
            .padding(horizontal = 10.dp, vertical = 14.dp)
    ) {
        // Header row: account · wordmark · settings
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Person, null, tint = cs.onSurface.copy(alpha = 0.78f), modifier = Modifier.size(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (snapshot.festivalTouches) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(9.dp)
                    )
                }
                Text(
                    text = "MyPlayer",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface
                )
            }
            Icon(Icons.Rounded.Settings, null, tint = cs.onSurface.copy(alpha = 0.78f), modifier = Modifier.size(12.dp))
        }

        Spacer(modifier = Modifier.height(7.dp))

        // Optional Greeting Card
        if (snapshot.showHomeGreeting) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                cs.primary,
                                lerp(cs.primary, Color.Black, if (useDark) 0.34f else 0.2f)
                            )
                        )
                    )
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Column {
                        Text(
                            text = greetingByHour(),
                            color = cs.onPrimary,
                            fontSize = 8.sp,
                            lineHeight = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (snapshot.festivalTouches) "Festive vibes ready" else "Enjoy your music",
                            color = cs.onPrimary.copy(alpha = 0.85f),
                            fontSize = 6.sp,
                            lineHeight = 7.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(cs.onPrimary.copy(alpha = 0.2f))
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Rounded.Star, null, tint = cs.onPrimary, modifier = Modifier.size(6.dp))
                            Spacer(modifier = Modifier.width(2.dp))
                            Text("For you", color = cs.onPrimary, fontSize = 4.8.sp, lineHeight = 5.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(11.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(cs.onPrimary.copy(alpha = 0.2f))
                        ) {
                            Icon(Icons.Rounded.GridView, null, tint = cs.onPrimary, modifier = Modifier.size(6.dp))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(7.dp))
        }

        // Optional Home Search Bar
        if (snapshot.showHomeSearchBar) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .height(21.dp)
                        .clip(CircleShape)
                        .background(cs.surfaceContainerHighest)
                        .padding(horizontal = 8.dp)
                ) {
                    Icon(Icons.Rounded.Search, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(9.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Search songs...",
                        fontSize = 6.sp,
                        lineHeight = 7.sp,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(21.dp)
                        .clip(CircleShape)
                        .background(cs.primary)
                ) {
                    Icon(Icons.Rounded.GraphicEq, null, tint = cs.onPrimary, modifier = Modifier.size(10.dp))
                }
            }
            Spacer(modifier = Modifier.height(7.dp))
        }

        // Mood chips rail
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState(), enabled = false)
        ) {
            listOf("Energize", "Chill", "Workout", "Focus").forEach { chip ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(cs.surfaceContainerHigh)
                        .padding(horizontal = 6.dp)
                ) {
                    Text(chip, fontSize = 4.5.sp, lineHeight = 5.sp, color = cs.onSurfaceVariant, maxLines = 1)
                }
            }
        }

        Spacer(modifier = Modifier.height(7.dp))

        // Section header
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Quick picks",
                fontSize = 7.5.sp,
                fontWeight = FontWeight.Bold,
                color = cs.primary
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .border(0.6.dp, cs.primary.copy(alpha = 0.65f), CircleShape)
                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
            ) {
                Text("Play all", fontSize = 4.2.sp, lineHeight = 4.8.sp, color = cs.primary, fontWeight = FontWeight.Medium)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Track rows (art size reflects Grid cell size)
        val artSize = if (snapshot.gridSize == StudioGridSize.BIG) 25.dp else 18.dp
        val artColors = listOf(cs.primaryContainer, cs.secondaryContainer, cs.tertiaryContainer)
        Column(
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            repeat(if (snapshot.gridSize == StudioGridSize.BIG) 3 else 4) { i ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(artSize)
                            .clip(RoundedCornerShape(5.dp))
                            .background(artColors[i % artColors.size])
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.72f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(cs.onSurface.copy(alpha = 0.82f))
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.45f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(cs.onSurfaceVariant.copy(alpha = 0.55f))
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.size(9.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Live Mini-Player inside preview
        val miniDesign = snapshot.miniPlayerDesign
        val isFlat = miniDesign == StudioMiniPlayerDesign.FLAT
        val isFloating = miniDesign == StudioMiniPlayerDesign.FLOATING
        val miniShape = when {
            isFlat -> RoundedCornerShape(5.dp)
            isFloating -> RoundedCornerShape(10.dp)
            else -> RoundedCornerShape(50)
        }
        val miniArtShape = if (isFlat) RoundedCornerShape(4.dp) else CircleShape
        val onMini = when {
            snapshot.pureBlackMiniPlayer -> Color.White
            snapshot.miniPlayerBgStyle == StudioMiniPlayerBgStyle.GRADIENT -> cs.onPrimary
            else -> cs.onSurface
        }
        val miniBgMod = when {
            snapshot.pureBlackMiniPlayer -> Modifier.background(Color.Black)
            snapshot.miniPlayerBgStyle == StudioMiniPlayerBgStyle.GRADIENT ->
                Modifier.background(Brush.horizontalGradient(listOf(cs.primary, cs.primary.copy(alpha = 0.72f))))
            else -> Modifier.background(cs.surfaceContainerHighest)
        }
        val miniActions = snapshot.getMiniPlayerButtons(miniDesign)

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .fillMaxWidth(if (isFloating) 0.94f else 1f)
                    .then(if (isFloating) Modifier.shadow(4.dp, miniShape, clip = false) else Modifier)
                    .height(29.dp)
                    .clip(miniShape)
                    .then(miniBgMod)
                    .then(if (isFlat) Modifier else Modifier.border(0.6.dp, onMini.copy(alpha = 0.24f), miniShape))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                ) {
                    val ringColor = if (snapshot.miniPlayerBgStyle == StudioMiniPlayerBgStyle.GRADIENT) onMini else cs.primary
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(if (isFlat) 19.dp else 22.dp)
                            .then(
                                if (isFlat) Modifier
                                else Modifier.drawWithContent {
                                    drawContent()
                                    val stroke = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
                                    val inset = stroke.width / 2f
                                    val arcSize = Size(size.width - stroke.width, size.height - stroke.width)
                                    drawArc(onMini.copy(alpha = 0.2f), 0f, 360f, false, Offset(inset, inset), arcSize, style = stroke)
                                    drawArc(ringColor, -90f, 130f, false, Offset(inset, inset), arcSize, style = stroke)
                                }
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (isFlat) 19.dp else 17.dp)
                                .clip(miniArtShape)
                                .background(cs.primary.copy(alpha = 0.85f))
                        )
                    }
                    Spacer(modifier = Modifier.width(5.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Starlight", color = onMini, fontSize = 5.5.sp, lineHeight = 6.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Aarav", color = onMini.copy(alpha = 0.7f), fontSize = 4.5.sp, lineHeight = 5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(modifier = Modifier.width(3.dp))
                    miniActions.forEachIndexed { idx, action ->
                        if (idx > 0) Spacer(modifier = Modifier.width(2.dp))
                        if (action == StudioMiniPlayerAction.PLAY_PAUSE && !isFlat) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(13.dp)
                                    .clip(CircleShape)
                                    .background(onMini)
                            ) {
                                Icon(
                                    imageVector = miniPlayerActionIcon(action),
                                    contentDescription = null,
                                    tint = if (snapshot.miniPlayerBgStyle == StudioMiniPlayerBgStyle.GRADIENT) cs.primary else cs.surface,
                                    modifier = Modifier.size(8.dp)
                                )
                            }
                        } else {
                            Icon(
                                imageVector = miniPlayerActionIcon(action),
                                contentDescription = null,
                                tint = onMini.copy(alpha = 0.85f),
                                modifier = Modifier.size(9.dp)
                            )
                        }
                    }
                }
                if (isFlat) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth(0.4f)
                            .height(1.5.dp)
                            .background(cs.primary)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(if (snapshot.slimNavBar) 5.dp else 8.dp))

        // Live Bottom Navigation Bar
        val navItems = listOf(
            StudioDefaultTab.HOME to Icons.Rounded.Home,
            StudioDefaultTab.SEARCH to Icons.Rounded.Search,
            StudioDefaultTab.LIBRARY to Icons.Rounded.LibraryMusic
        )
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            navItems.forEach { (tab, icon) ->
                val active = tab == snapshot.defaultTab
                val baseTint = if (active) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.55f)
                val navStyle = snapshot.navBarStyle
                val pillModifier = when {
                    !active -> Modifier
                    navStyle == StudioNavBarStyle.PILL ->
                        Modifier
                            .clip(CircleShape)
                            .background(cs.primary.copy(alpha = 0.22f))
                    navStyle == StudioNavBarStyle.GRADIENT ->
                        Modifier
                            .clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(cs.primary, cs.tertiary)))
                    navStyle == StudioNavBarStyle.OUTLINED ->
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .border(0.9.dp, cs.primary, RoundedCornerShape(6.dp))
                            .background(cs.primary.copy(alpha = 0.08f))
                    else -> Modifier
                }
                val iconTint = if (active && navStyle == StudioNavBarStyle.GRADIENT) cs.onPrimary else baseTint

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = pillModifier.padding(
                            horizontal = if (active && navStyle != StudioNavBarStyle.UNDERLINE) 6.dp else 2.dp,
                            vertical = if (active && navStyle != StudioNavBarStyle.UNDERLINE) 2.5.dp else 1.dp
                        )
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(if (snapshot.slimNavBar) 10.dp else 12.dp)
                        )
                    }
                    if (navStyle == StudioNavBarStyle.UNDERLINE && active) {
                        Box(
                            modifier = Modifier
                                .width(12.dp)
                                .height(2.dp)
                                .clip(CircleShape)
                                .background(cs.primary)
                        )
                    } else if (!snapshot.slimNavBar && navStyle != StudioNavBarStyle.GRADIENT) {
                        Box(
                            modifier = Modifier
                                .width(9.dp)
                                .height(2.dp)
                                .clip(CircleShape)
                                .background(baseTint.copy(alpha = if (active) 0.9f else 0.3f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsSampleInterior(
    snapshot: StudioSettingsSnapshot,
    @Suppress("UNUSED_PARAMETER") darkMode: StudioDarkMode
) {
    val cs = MaterialTheme.colorScheme
    val horizontal = when (snapshot.lyricsPosition) {
        StudioLyricsPosition.LEFT -> Alignment.Start
        StudioLyricsPosition.CENTER -> Alignment.CenterHorizontally
        StudioLyricsPosition.RIGHT -> Alignment.End
    }
    val textAlign = when (snapshot.lyricsPosition) {
        StudioLyricsPosition.LEFT -> TextAlign.Start
        StudioLyricsPosition.CENTER -> TextAlign.Center
        StudioLyricsPosition.RIGHT -> TextAlign.End
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(lerp(cs.primary, Color.Black, 0.58f), cs.background)
                )
            )
            .padding(horizontal = 11.dp, vertical = 12.dp)
    ) {
        // Language pill
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Icon(Icons.Rounded.Translate, null, tint = Color.White, modifier = Modifier.size(6.5.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text("Romanized", color = Color.White, fontSize = 5.sp, lineHeight = 6.sp)
            }
        }

        // Stanzas aligned strictly by snapshot.lyricsPosition
        Column(
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = horizontal,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Text(
                text = "Baatein teri,\nraatein teri\nyaad aati hain",
                color = Color.White.copy(alpha = 0.30f),
                fontSize = 8.5.sp,
                lineHeight = 10.5.sp,
                fontWeight = FontWeight.Bold,
                textAlign = textAlign,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Chasing echoes\nthrough the night,\nunder neon sky",
                color = Color.White,
                fontSize = 11.sp,
                lineHeight = 13.5.sp,
                fontWeight = FontWeight.Bold,
                textAlign = textAlign,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Every beat stays\nin the air till\nthe morning light",
                color = Color.White.copy(alpha = 0.30f),
                fontSize = 8.5.sp,
                lineHeight = 10.5.sp,
                fontWeight = FontWeight.Bold,
                textAlign = textAlign,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Mini song bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(cs.primary)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Starlight Drift", color = Color.White, fontSize = 6.sp, lineHeight = 6.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text("Aarav", color = Color.White.copy(alpha = 0.7f), fontSize = 4.8.sp, lineHeight = 5.5.sp, maxLines = 1)
            }
            listOf(Icons.Rounded.Fullscreen, Icons.Rounded.Palette, Icons.Rounded.MoreHoriz).forEach { icon ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .padding(start = 2.5.dp)
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                ) {
                    Icon(icon, null, tint = Color.Black, modifier = Modifier.size(6.5.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(5.dp))
        StudioSliderPreviewCanvas(
            style = snapshot.sliderStyle,
            progress = 0.48f,
            activeColor = cs.primary,
            inactiveColor = Color.White.copy(alpha = 0.25f),
            thumbColor = cs.onPrimary,
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp),
            compact = false,
            animate = false
        )
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("1:42", color = Color.White.copy(alpha = 0.78f), fontSize = 4.5.sp)
            Text("3:42", color = Color.White.copy(alpha = 0.78f), fontSize = 4.5.sp)
        }
        Spacer(modifier = Modifier.height(5.dp))
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Shuffle, null, tint = Color.White, modifier = Modifier.size(8.dp))
            Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(9.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White)
            ) {
                Icon(Icons.Rounded.Pause, null, tint = Color.Black, modifier = Modifier.size(11.dp))
            }
            Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(9.dp))
            Icon(Icons.Rounded.Repeat, null, tint = Color.White, modifier = Modifier.size(8.dp))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier.fillMaxWidth()
        ) {
            listOf(
                Icons.AutoMirrored.Rounded.QueueMusic to "Queue",
                Icons.Rounded.Cast to "Cast",
                Icons.Rounded.Bedtime to "Timer",
                Icons.Rounded.Lyrics to "Lyrics"
            ).forEach { (icon, label) ->
                val active = label == "Lyrics"
                val tint = if (active) cs.primary else Color.White.copy(alpha = 0.8f)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(icon, null, tint = tint, modifier = Modifier.size(7.dp))
                    Text(label, color = tint, fontSize = 4.sp, lineHeight = 4.5.sp)
                }
            }
        }
    }
}
