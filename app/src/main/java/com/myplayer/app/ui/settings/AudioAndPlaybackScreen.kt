package com.myplayer.app.ui.settings

import androidx.compose.ui.graphics.RectangleShape
import com.myplayer.app.ui.theme.CrimsonDayBg
import com.myplayer.app.ui.theme.CrimsonDayInk
import com.myplayer.app.ui.theme.CrimsonDayMuted
import com.myplayer.app.ui.theme.CrimsonDaySurface
import com.myplayer.app.ui.theme.CrimsonDaySurfaceHigh
import com.myplayer.app.ui.theme.CrimsonGold
import com.myplayer.app.ui.theme.CrimsonHeroRed
import com.myplayer.app.ui.theme.ThemeState
import com.myplayer.app.ui.theme.brutalistShadow
import com.myplayer.app.ui.theme.themeCircleOrSquare
import com.myplayer.app.ui.theme.liquidGlassDialogColor
import com.myplayer.app.ui.theme.liquidGlassDialogSurface
import com.myplayer.app.ui.theme.liquidGlassIfActive
import com.myplayer.app.ui.theme.themeShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.myplayer.app.data.preferences.*
import com.myplayer.app.playback.AudioFeatureManagers
import com.myplayer.app.playback.dsp.MasterAudioDspProcessor
import com.myplayer.app.ui.components.ClayIconButton
import com.myplayer.app.ui.theme.*
import kotlinx.coroutines.launch

private enum class SubScreen { MAIN, STREAMING_QUALITY, DOWNLOAD_QUALITY, EQUALIZER_15 }

@Composable
fun AudioAndPlaybackScreen(
    store: AudioPlaybackStore,
    featureManagers: AudioFeatureManagers,
    onBack: () -> Unit,
    myplayerState: com.myplayer.app.ui.myplayer.MyPlayerUiStateHolder? = null
) {
    val state by store.stateFlow.collectAsState(initial = AudioPlaybackState())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var currentSubScreen by remember { mutableStateOf(SubScreen.MAIN) }
    var showClarityPresetDialog by remember { mutableStateOf(false) }

    val pendingSubScreen = com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.pendingAudioPlaybackSubScreen
    LaunchedEffect(pendingSubScreen) {
        when (com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.consumeAudioPlaybackSubScreen()) {
            "STREAMING_QUALITY" -> currentSubScreen = SubScreen.STREAMING_QUALITY
            "DOWNLOAD_QUALITY" -> currentSubScreen = SubScreen.DOWNLOAD_QUALITY
            "EQUALIZER_15" -> currentSubScreen = SubScreen.EQUALIZER_15
        }
    }
    val usbStatus by com.myplayer.app.playback.BitPerfectUsbController.liveStatus.collectAsState()
    var isBatteryUnrestricted by remember { mutableStateOf(featureManagers.isBatteryUnrestricted()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isBatteryUnrestricted = featureManagers.isBatteryUnrestricted()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    androidx.activity.compose.BackHandler(enabled = currentSubScreen != SubScreen.MAIN) {
        currentSubScreen = SubScreen.MAIN
    }

    when (currentSubScreen) {
        SubScreen.STREAMING_QUALITY -> {
            QualityPickerSubScreen(
                title = "Streaming Quality",
                subtitle = "Select preferred audio resolution & bit depth",
                isDownload = false,
                selected = state.streamingQuality,
                onSelect = { scope.launch { store.setStreamingQuality(it) } },
                onBack = { currentSubScreen = SubScreen.MAIN }
            )
            return
        }
        SubScreen.DOWNLOAD_QUALITY -> {
            QualityPickerSubScreen(
                title = "Download Quality",
                subtitle = "Select offline audio resolution & bit depth",
                isDownload = true,
                selected = state.downloadQuality,
                onSelect = { scope.launch { store.setDownloadQuality(it) } },
                onBack = { currentSubScreen = SubScreen.MAIN }
            )
            return
        }
        SubScreen.EQUALIZER_15 -> {
            Equalizer15BandScreen(
                state = state,
                onToggleEq = { scope.launch { store.setEqEnabled(it) } },
                onSelectPreset = { scope.launch { store.setEqPreset(it) } },
                onSaveCustomPreset = { name, bands -> scope.launch { store.saveCustomEqPreset(name, bands) } },
                onSelectCustomPreset = { name, bands -> scope.launch { store.selectCustomEqPreset(name, bands) } },
                onDeleteCustomPreset = { name -> scope.launch { store.deleteCustomEqPreset(name) } },
                onBandChange = { idx, db -> scope.launch { store.setEqBandGain(idx, db, state.eqBandGains) } },
                onReset = { scope.launch { store.setEqPreset(Eq15Preset.DEFAULT) } },
                onBack = { currentSubScreen = SubScreen.MAIN }
            )
            return
        }
        SubScreen.MAIN -> Unit
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ClayIconButton(onClick = onBack, size = 42.dp) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    "Audio & Streaming Output",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.size(42.dp))
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 100.dp)
        ) {
            item {
                Text(
                    "Audio & Streaming",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp, start = 4.dp)
                )
            }

            // 1. Streaming Quality
            item {
                SettingsRowNav(
                    icon = Icons.Default.HighQuality,
                    title = "Streaming Quality",
                    subtitle = "${state.streamingQuality.title} (${state.streamingQuality.subtitle})",
                    onClick = { currentSubScreen = SubScreen.STREAMING_QUALITY }
                )
            }

            // 2. Download Quality
            item {
                SettingsRowNav(
                    icon = Icons.Default.CloudDownload,
                    title = "Download Quality",
                    subtitle = "${state.downloadQuality.title} (${state.downloadQuality.subtitle})",
                    onClick = { currentSubScreen = SubScreen.DOWNLOAD_QUALITY }
                )
            }

            // 3. Bit-Perfect Mode (Direct USB Audio / AAudio Exclusive / Android 14+ Bit-Perfect Mixer)
            item {
                SettingsRowToggle(
                    icon = Icons.Default.Tune,
                    title = "Bit-Perfect Mode (Direct DAC)",
                    subtitle = if (usbStatus.bitPerfectActive) {
                        "On • ${usbStatus.activeTier.label} (${usbStatus.activeBitDepth}-bit / ${usbStatus.activeSampleRateHz} Hz)"
                    } else {
                        "Direct usbdevfs / AAudio / Bit-Perfect Mixer (up to 384 kHz)"
                    },
                    checked = state.bitPerfectMode,
                    onCheckedChange = { enabled ->
                        scope.launch { store.setBitPerfect(enabled) }
                    }
                )
            }

            // 5. Keep Screen Awake on Lyrics
            item {
                SettingsRowToggle(
                    icon = Icons.Default.LightMode,
                    title = "Keep Screen Awake on Lyrics",
                    subtitle = "Prevent screen from turning off while lyrics are open",
                    checked = state.keepScreenAwakeLyrics,
                    onCheckedChange = { scope.launch { store.setKeepAwakeLyrics(it) } }
                )
            }

            // 6. Download Synced Lyrics
            item {
                SettingsRowToggle(
                    icon = Icons.Default.Lyrics,
                    title = "Download Synced Lyrics",
                    subtitle = "Save .lrc companion files & embedded tags",
                    checked = state.downloadSyncedLyrics,
                    onCheckedChange = { scope.launch { store.setDownloadSyncedLyrics(it) } }
                )
            }

            // 7. Background Playback (Battery Unrestricted)
            item {
                SettingsRowNav(
                    icon = Icons.Default.Bolt,
                    title = "Background Playback (Battery)",
                    subtitle = if (isBatteryUnrestricted) "Unrestricted • Exempt from background killer"
                    else "Restricted • Tap to exempt from background kill",
                    onClick = {
                        runCatching { context.startActivity(featureManagers.buildBatteryExemptionIntent()) }
                        isBatteryUnrestricted = featureManagers.isBatteryUnrestricted()
                    }
                )
            }

            item {
                Text(
                    "Output & Loudness",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 14.dp, bottom = 4.dp, start = 4.dp)
                )
            }

            // 8. USB Exclusive Output (Direct usbdevfs / AAudio / Bit-Perfect Mixer)
            item {
                SettingsRowToggle(
                    icon = Icons.Default.Usb,
                    title = "USB Exclusive Output",
                    subtitle = when {
                        usbStatus.bitPerfectActive ->
                            "On • ${usbStatus.activeTier.label} (${usbStatus.activeBitDepth}-bit / ${usbStatus.activeSampleRateHz} Hz)"
                        state.usbExclusiveOutput ->
                            "On • Direct usbdevfs / AAudio / Bit-Perfect Mixer (up to 384 kHz)"
                        else ->
                            "Direct usbdevfs / AAudio / Bit-Perfect Mixer (up to 384 kHz)"
                    },
                    checked = state.usbExclusiveOutput,
                    onCheckedChange = { enabled ->
                        scope.launch { store.setUsbExclusive(enabled) }
                    }
                )
            }

            if (usbStatus.permissionRequired) {
                item {
                    SettingsRowNav(
                        icon = Icons.Default.Usb,
                        title = "Grant USB DAC Permission",
                        subtitle = "Allow direct usbdevfs access for ${usbStatus.deviceName ?: "USB DAC"}",
                        onClick = { com.myplayer.app.playback.BitPerfectUsbController.requestUsbPermission() }
                    )
                }
            }

            // 8b. PassBlockers Diagnostic & 1-Tap Bypass / Restore
            item {
                val activeBlockers = remember(state) {
                    com.myplayer.app.playback.usb.detectPassBlockers(state)
                }
                if ((state.bitPerfectMode || state.usbExclusiveOutput || usbStatus.connected) &&
                    (activeBlockers.isNotEmpty() || state.hasPassBlockersSnapshot)
                ) {
                    Surface(
                        shape = themeShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (activeBlockers.isNotEmpty()) {
                                        "Active DSP: ${activeBlockers.joinToString(", ") { it.label }}"
                                    } else {
                                        "Direct Signal Path Clear"
                                    },
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (activeBlockers.isNotEmpty()) {
                                        "Bypass active FX for strict bit-exact output"
                                    } else {
                                        "Previous FX preset saved & ready to restore"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            if (activeBlockers.isNotEmpty()) {
                                TextButton(onClick = { scope.launch { store.bypassPassBlockers(state) } }) {
                                    Text("Bypass All", fontWeight = FontWeight.Bold)
                                }
                            } else if (state.hasPassBlockersSnapshot) {
                                TextButton(onClick = { scope.launch { store.restorePassBlockers() } }) {
                                    Text("Restore FX", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // 9. Internal Direct Output
            item {
                SettingsRowToggle(
                    icon = Icons.Default.Memory,
                    title = "Internal Direct Output",
                    subtitle = "AAudio Exclusive path bypassing OS mixer when supported",
                    checked = state.internalDirectOutput,
                    onCheckedChange = { scope.launch { store.setInternalDirect(it) } }
                )
            }

            // 9b. Phone Hi-Res Output Sample Rate
            item {
                val selectedPhoneRate = PhoneHiResSampleRate.fromHz(state.phoneHiResSampleRateHz)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .claySurface(borderRadius = 20.dp, backgroundColor = MaterialTheme.colorScheme.surfaceVariant)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clayConcave(borderRadius = 12.dp, backgroundColor = MaterialTheme.colorScheme.surface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Phone Hi-Res Output Sample Rate",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${selectedPhoneRate.label} • ${selectedPhoneRate.subtitle}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PhoneHiResSampleRate.entries.forEach { option ->
                            val isSelected = option == selectedPhoneRate
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(themeCircleOrSquare())
                                    .clickable { scope.launch { store.setPhoneHiResSampleRateHz(option.hz) } },
                                shape = themeCircleOrSquare(),
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Text(
                                    text = option.label,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 10. Software Volume (USB DAC)
            item {
                SettingsRowToggle(
                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                    title = "Software Volume (USB DAC)",
                    subtitle = if (state.softwareVolumeUsb) {
                        "Digital player volume active (software attenuation)"
                    } else if (usbStatus.hardwareVolumeSupported) {
                        "DAC Hardware Volume (${String.format(java.util.Locale.US, "%.1f dB", usbStatus.hardwareVolumeDb ?: 0.0)})"
                    } else {
                        "Use DAC hardware volume when available"
                    },
                    checked = state.softwareVolumeUsb,
                    onCheckedChange = { scope.launch { store.setSoftwareVolumeUsb(it) } }
                )
            }

            // 13. System Audio Effects
            item {
                SettingsRowToggle(
                    icon = Icons.Default.SurroundSound,
                    title = "System Audio Effects",
                    subtitle = "Let OS / external equalizer process hardware audio session",
                    checked = state.systemAudioEffects,
                    onCheckedChange = { scope.launch { store.setSystemAudioEffects(it) } }
                )
            }

            // 14. Studio Master Clarity
            item {
                SettingsRowToggle(
                    icon = Icons.Default.Waves,
                    title = "Studio Master Clarity",
                    subtitle = if (state.studioMasterClarity) "Active • Studio Master Clarity chain"
                    else "Original unshaped output",
                    checked = state.studioMasterClarity,
                    onCheckedChange = { scope.launch { store.setStudioMasterClarity(it) } }
                )
            }

            // 15. Clarity Output Preset Dialog Trigger
            item {
                SettingsRowNav(
                    icon = Icons.Default.Tune,
                    title = "Clarity Output Preset",
                    subtitle = "${state.clarityOutputPreset.title} • ${state.clarityOutputPreset.description}",
                    onClick = { showClarityPresetDialog = true }
                )
            }

            // 15b. Apple Spatial Audio & Dolby Atmos 360°
            item {
                var selectedAtmosMode by remember {
                    mutableStateOf(com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.dolbyAtmosMode)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsRowToggle(
                        icon = Icons.Default.SurroundSound,
                        title = "Dolby Atmos & Spatial 360°",
                        subtitle = if (state.dolbySurroundAtmos) {
                            "${selectedAtmosMode.label} • ${selectedAtmosMode.subtitle}"
                        } else {
                            "Apple-style 7.1.4 & 360° vocal-object separation (lead vocal locked front, backing vocals revolve 360°)"
                        },
                        checked = state.dolbySurroundAtmos,
                        onCheckedChange = { enabled ->
                            com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.dolbySurroundEnabled = enabled
                            com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.pushFx()
                            com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.saveFineTune(context)
                            scope.launch { store.setDolbySurroundAtmos(enabled) }
                        }
                    )
                    if (state.dolbySurroundAtmos) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp)
                        ) {
                            com.myplayer.app.myplayerfx.audio.DolbyAtmosMode.entries.forEach { modeOption ->
                                FilterChip(
                                    selected = selectedAtmosMode == modeOption,
                                    onClick = {
                                        selectedAtmosMode = modeOption
                                        com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.dolbyAtmosMode = modeOption
                                        com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.pushFx()
                                        com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.saveFineTune(context)
                                    },
                                    label = { Text(modeOption.label, maxLines = 1, fontSize = 12.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // 16. Clarity Spatial Bypass
            item {
                SettingsRowToggle(
                    icon = Icons.Default.Hearing,
                    title = "Clarity Spatial Bypass",
                    subtitle = if (state.claritySpatialBypass) "On • Bypass Clarity on Atmos/Spatial"
                    else "Off • Clarity processes all sources",
                    checked = state.claritySpatialBypass,
                    onCheckedChange = { scope.launch { store.setClaritySpatialBypass(it) } }
                )
            }

            item {
                Text(
                    "DJ AutoMix Pro & Haptics",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 14.dp, bottom = 4.dp, start = 4.dp)
                )
            }

            // 17. AutoMix Pro (BPM + Camelot Key + Vocal-Gap Cues)
            item {
                SettingsRowToggle(
                    icon = Icons.Default.QueueMusic,
                    title = "Pro DJ AutoMix (BPM & Harmonic Key)",
                    subtitle = if (state.autoMixProEnabled) {
                        "Analyzes BPM, downbeats, Camelot key & vocal gaps during crossfade"
                    } else {
                        "Fixed-curve crossfade ramp"
                    },
                    checked = state.autoMixProEnabled,
                    onCheckedChange = { scope.launch { store.setAutoMixProEnabled(it) } }
                )
            }

            // 18. Music Haptics (Audio-Synced Vibration)
            item {
                SettingsRowToggle(
                    icon = Icons.Default.Vibration,
                    title = "Music Haptics",
                    subtitle = if (state.musicHapticsEnabled) {
                        "On • ${state.musicHapticsMode.label} (${state.musicHapticsIntensity.label})"
                    } else {
                        "Real-time beat & bass vibration feedback (auto-bypassed on USB DAC)"
                    },
                    checked = state.musicHapticsEnabled,
                    onCheckedChange = { scope.launch { store.setMusicHapticsEnabled(it) } }
                )
            }

            if (state.musicHapticsEnabled) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            com.myplayer.app.playback.haptics.MusicHapticsMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = state.musicHapticsMode == mode,
                                    onClick = { scope.launch { store.setMusicHapticsMode(mode) } },
                                    label = { Text(mode.label, maxLines = 1, fontSize = 12.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            com.myplayer.app.playback.haptics.MusicHapticsIntensity.entries.forEach { intensity ->
                                FilterChip(
                                    selected = state.musicHapticsIntensity == intensity,
                                    onClick = { scope.launch { store.setMusicHapticsIntensity(intensity) } },
                                    label = { Text(intensity.label, maxLines = 1, fontSize = 12.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // CLARITY OUTPUT PRESET DIALOG
    if (showClarityPresetDialog) {
        Dialog(onDismissRequest = { showClarityPresetDialog = false }) {
            Surface(
                modifier = if (ThemeState.isLiquidGlassTheme) {
                    Modifier.liquidGlassDialogSurface(borderRadius = 24.dp, shape = themeShape(24.dp))
                } else {
                    Modifier
                },
                shape = themeShape(24.dp),
                color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MaterialTheme.colorScheme.surface,
                tonalElevation = if (ThemeState.isLiquidGlassTheme) 0.dp else 6.dp
            ) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Clarity Output\nPreset",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        "Tunes the Studio Master Clarity chain to the output. Reference is the unmodified shipping curve.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    ClarityOutputPreset.entries.forEach { preset ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(themeShape(12.dp))
                                .clickable { scope.launch { store.setClarityOutputPreset(preset) } }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = state.clarityOutputPreset == preset,
                                onClick = { scope.launch { store.setClarityOutputPreset(preset) } },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = MaterialTheme.colorScheme.primary,
                                    unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    preset.title,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    preset.description,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = { showClarityPresetDialog = false },
                        modifier = Modifier.align(Alignment.End),
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text("Done", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * STREAMING & DOWNLOAD QUALITY SUB-SCREEN
 */
@Composable
private fun QualityPickerSubScreen(
    title: String,
    subtitle: String,
    isDownload: Boolean,
    selected: AudioQualityTier,
    onSelect: (AudioQualityTier) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ClayIconButton(onClick = onBack, size = 42.dp) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(16.dp))
                Text(
                    "Audio & Playback",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clayConcave(borderRadius = 12.dp, backgroundColor = MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isDownload) Icons.Default.CloudDownload else Icons.Default.HighQuality,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                val actionWord = if (isDownload) "downloads" else "plays"
                Text(
                    "YouTube Music $actionWord strictly as-is (never upgrades). Dolby Atmos $actionWord only when selected — otherwise it never $actionWord. Atmos falls back to Hi-Res → CD → 320 kbps → YouTube. Hi-Res steps down to lower lossless tiers, then YouTube last.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            itemsIndexed(AudioQualityTier.entries) { _, tier ->
                val isSelected = selected == tier
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .claySurface(
                            borderRadius = 18.dp,
                            backgroundColor = if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .then(
                            if (isSelected) {
                                Modifier.border(
                                    width = 1.5.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = themeShape(18.dp)
                                )
                            } else Modifier
                        )
                        .clickable { onSelect(tier) }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                tier.title,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                else MaterialTheme.colorScheme.surfaceContainerHighest,
                                shape = themeShape(6.dp)
                            ) {
                                Text(
                                    tier.badge,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            tier.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(themeCircleOrSquare())
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 15-BAND EQUALIZER SCREEN
 */
@Composable
private fun Equalizer15BandScreen(
    state: AudioPlaybackState,
    onToggleEq: (Boolean) -> Unit,
    onSelectPreset: (Eq15Preset) -> Unit,
    onSaveCustomPreset: (String, List<Float>) -> Unit,
    onSelectCustomPreset: (String, List<Float>) -> Unit,
    onDeleteCustomPreset: (String) -> Unit,
    onBandChange: (Int, Float) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit
) {
    val eq15Context = LocalContext.current
    var showSaveCustomDialog by remember { mutableStateOf(false) }
    var customPresetDraftName by remember { mutableStateOf("") }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ClayIconButton(onClick = onBack, size = 42.dp) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "Equalizer",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "15-band hardware acoustic tuning",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .claySurface(borderRadius = 20.dp, backgroundColor = MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { onReset() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Reset",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            // Enable Equalizer Toggle Card
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .claySurface(borderRadius = 20.dp, backgroundColor = MaterialTheme.colorScheme.surfaceVariant)
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "Enable Equalizer",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "Shaping your music in real-time",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.eqEnabled,
                        onCheckedChange = onToggleEq,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    )
                }
            }

            // Real-Time 15-Point Frequency Response Curve Canvas
            item {
                val lineColor = MaterialTheme.colorScheme.primary
                val outlineColor = MaterialTheme.colorScheme.outlineVariant
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .claySurface(borderRadius = 18.dp, backgroundColor = MaterialTheme.colorScheme.surfaceVariant)
                        .padding(16.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val midY = h / 2f
                        drawLine(outlineColor, Offset(0f, midY), Offset(w, midY), strokeWidth = 2f)

                        val bands = state.eqBandGains
                        val stepX = w / (bands.size - 1).coerceAtLeast(1)
                        val path = Path()

                        bands.forEachIndexed { idx, db ->
                            val x = idx * stepX
                            val y = midY - (db / 12f) * (midY * 0.85f)
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, color = lineColor, style = Stroke(width = 4f, cap = StrokeCap.Round))
                        bands.forEachIndexed { idx, db ->
                            val x = idx * stepX
                            val y = midY - (db / 12f) * (midY * 0.85f)
                            drawCircle(color = lineColor, radius = 6f, center = Offset(x, y))
                        }
                    }
                    Text(
                        "+12dB",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        modifier = Modifier.align(Alignment.TopEnd)
                    )
                    Text(
                        "0dB",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 9.sp,
                        modifier = Modifier.align(Alignment.CenterEnd)
                    )
                    Text(
                        "-12dB",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 9.sp,
                        modifier = Modifier.align(Alignment.BottomEnd)
                    )
                }
            }

            // Presets FlowRow + Save Custom Preset
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Presets",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(
                        onClick = {
                            customPresetDraftName = state.activeCustomEqPresetName ?: ""
                            showSaveCustomDialog = true
                        }
                    ) {
                        Text(
                            "+ Save Custom",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (state.customEqPresets.isNotEmpty()) {
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 10.dp)
                    ) {
                        state.customEqPresets.forEach { (presetName, presetBands) ->
                            val isCustomSelected = state.activeCustomEqPresetName.equals(presetName, ignoreCase = true)
                            FilterChip(
                                selected = isCustomSelected,
                                onClick = { onSelectCustomPreset(presetName, presetBands) },
                                label = { Text("★ $presetName") },
                                trailingIcon = {
                                    Text(
                                        text = "×",
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clickable { onDeleteCustomPreset(presetName) }
                                            .padding(horizontal = 4.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    containerColor = if (ThemeState.isLiquidGlassTheme) Color(0x4C0A140E) else MaterialTheme.colorScheme.surfaceVariant,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isCustomSelected,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                                    selectedBorderColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }
                }

                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Eq15Preset.entries.forEach { preset ->
                        val isSelected = state.activeCustomEqPresetName == null && state.eqPreset == preset
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectPreset(preset) },
                            label = { Text(preset.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = if (ThemeState.isLiquidGlassTheme) Color(0x4C0A140E) else MaterialTheme.colorScheme.surfaceVariant,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                                selectedBorderColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }

                if (showSaveCustomDialog) {
                    AlertDialog(
                        onDismissRequest = { showSaveCustomDialog = false },
                        containerColor = liquidGlassDialogColor(MaterialTheme.colorScheme.surface),
                        title = { Text("Save Custom EQ Preset", fontWeight = FontWeight.Bold) },
                        text = {
                            Column {
                                Text(
                                    "Save your current 15-band equalizer curve so you can reuse it anytime.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = customPresetDraftName,
                                    onValueChange = { if (it.length <= 28) customPresetDraftName = it },
                                    singleLine = true,
                                    placeholder = { Text("e.g. Deep Bass Night") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(
                                enabled = customPresetDraftName.trim().isNotEmpty(),
                                onClick = {
                                    val presetName = customPresetDraftName.trim()
                                    onSaveCustomPreset(presetName, state.eqBandGains)
                                    android.widget.Toast.makeText(
                                        eq15Context,
                                        "Saved EQ preset: $presetName",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                    showSaveCustomDialog = false
                                }
                            ) {
                                Text("Save", fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showSaveCustomDialog = false }) {
                                Text("Cancel")
                            }
                        }
                    )
                }
            }

            // 15 Vertical Faders (25Hz SUB to 16kHz SPARKLE)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .claySurface(borderRadius = 20.dp, backgroundColor = MaterialTheme.colorScheme.surfaceVariant)
                        .padding(16.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("+8 dB (Boost)", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        Text("-8 dB (Cut)", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(12.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        itemsIndexed(MasterAudioDspProcessor.BAND_LABELS) { index, label ->
                            val currentGain = state.eqBandGains.getOrElse(index) { 0f }
                            MyPlayerVerticalFader(
                                gainDb = currentGain,
                                label = label,
                                enabled = state.eqEnabled,
                                onGainChange = { newGain -> onBandChange(index, newGain) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "${state.eqPreset.label} preset active • touch any bar to customize",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }
        }
    }
}

@Composable
private fun MyPlayerVerticalFader(
    gainDb: Float,
    label: String,
    enabled: Boolean,
    onGainChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val normalized = ((gainDb + 8f) / 16f).coerceIn(0f, 1f)
    val latestGain by rememberUpdatedState(gainDb)
    val latestOnGainChange by rememberUpdatedState(onGainChange)

    Column(
        modifier = modifier.width(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Gain value Pill
        Surface(
            shape = themeShape(8.dp),
            color = when {
                !enabled -> MaterialTheme.colorScheme.surface
                gainDb != 0f -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surface
            }
        ) {
            Text(
                text = if (gainDb > 0f) "+${"%.1f".format(gainDb)}" else "%.1f".format(gainDb),
                fontSize = 11.sp,
                fontWeight = if (gainDb != 0f) FontWeight.Bold else FontWeight.Medium,
                color = when {
                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    gainDb != 0f -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        Spacer(Modifier.height(8.dp))

        // Capsule Track (44dp wide x 160dp tall)
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(160.dp)
                .clip(themeShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
                .brutalistShadow(offsetX = 4.dp, offsetY = 4.dp).border(BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, if (ThemeState.isCrimsonTheme) CrimsonDayInk else MaterialTheme.colorScheme.outlineVariant), themeShape(22.dp))
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    val thumbPx = 26.dp.toPx()
                    fun applyTouch(y: Float) {
                        val g = eqGainForTouch(y, size.height.toFloat(), thumbPx)
                        if (g != latestGain) {
                            if (g == 0f) {
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            }
                            latestOnGainChange(g)
                        }
                    }
                    detectVerticalDragGestures(
                        onDragStart = { offset -> applyTouch(offset.y) },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            applyTouch(change.position.y)
                        }
                    )
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    val thumbPx = 26.dp.toPx()
                    detectTapGestures { offset ->
                        val g = eqGainForTouch(offset.y, size.height.toFloat(), thumbPx)
                        if (g != latestGain) latestOnGainChange(g)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            // Center Baseline (0 dB)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )

            // Active Level Fill (between 0 dB baseline and thumb)
            val baselineFraction = 0.5f
            val topFraction = if (normalized >= baselineFraction) 1f - normalized else 1f - baselineFraction
            val heightFraction = Math.abs(normalized - baselineFraction)

            if (heightFraction > 0.01f && enabled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .fillMaxHeight(heightFraction)
                        .align(Alignment.TopCenter)
                        .graphicsLayer {
                            translationY = size.height * topFraction
                        }
                        .clip(themeShape(6.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                )
            }

            // Draggable Thumb with "=" Grip
            val thumbY = (1f - normalized) * (160f - 26f)
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(26.dp)
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        translationY = thumbY
                    }
                    .clip(themeShape(13.dp))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "=",
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Frequency Label
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            lineHeight = 12.sp
        )
    }
}

@Composable
private fun SettingsRowNav(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .claySurface(borderRadius = 20.dp, backgroundColor = MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clayConcave(borderRadius = 12.dp, backgroundColor = MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsRowToggle(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .claySurface(borderRadius = 20.dp, backgroundColor = MaterialTheme.colorScheme.surfaceVariant)
            .clickable { onCheckedChange(!checked) }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clayConcave(borderRadius = 12.dp, backgroundColor = MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        )
    }
}

private fun eqGainForTouch(y: Float, heightPx: Float, thumbPx: Float): Float {
    val travel = (heightPx - thumbPx).coerceAtLeast(1f)
    val fraction = (1f - (y - thumbPx / 2f) / travel).coerceIn(0f, 1f)
    val raw = fraction * 16f - 8f
    return if (raw in -0.3f..0.3f) 0f else Math.round(raw * 2f) / 2f
}