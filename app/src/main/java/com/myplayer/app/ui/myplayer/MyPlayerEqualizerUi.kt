package com.myplayer.app.ui.myplayer

import com.myplayer.app.ui.theme.liquidGlassIfActive
import com.myplayer.app.ui.theme.liquidGlassPill







import android.content.Context



import androidx.compose.animation.*



import androidx.compose.animation.core.*



import androidx.compose.foundation.*



import androidx.activity.compose.BackHandler



import androidx.compose.foundation.gestures.detectDragGestures



import androidx.compose.foundation.gestures.detectHorizontalDragGestures



import androidx.compose.foundation.gestures.detectTapGestures



import androidx.compose.foundation.interaction.MutableInteractionSource



import androidx.compose.foundation.layout.*



import androidx.compose.foundation.lazy.*



import androidx.compose.foundation.lazy.grid.GridCells



import androidx.compose.foundation.lazy.grid.LazyVerticalGrid



import androidx.compose.foundation.lazy.grid.items



import androidx.compose.foundation.pager.HorizontalPager



import androidx.compose.foundation.pager.rememberPagerState



import androidx.compose.foundation.shape.CircleShape



import androidx.compose.foundation.shape.RoundedCornerShape



import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight



import androidx.compose.material.icons.automirrored.filled.ArrowBack



import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.MenuBook



import androidx.compose.material.icons.filled.*



import androidx.compose.material3.*



import androidx.compose.runtime.*



import androidx.compose.ui.Alignment



import androidx.compose.ui.Modifier



import androidx.compose.ui.draw.alpha



import androidx.compose.ui.draw.clip



import androidx.compose.ui.draw.rotate



import androidx.compose.ui.draw.scale



import androidx.compose.ui.draw.shadow



import androidx.compose.ui.geometry.CornerRadius



import androidx.compose.ui.geometry.Offset



import androidx.compose.ui.geometry.Size



import androidx.compose.ui.graphics.*



import androidx.compose.ui.graphics.drawscope.DrawScope



import androidx.compose.ui.graphics.drawscope.Stroke



import androidx.compose.ui.graphics.drawscope.rotate



import androidx.compose.ui.graphics.vector.ImageVector



import androidx.compose.ui.input.pointer.pointerInput



import androidx.compose.ui.layout.ContentScale



import androidx.compose.ui.layout.boundsInWindow



import androidx.compose.ui.layout.onGloballyPositioned



import androidx.compose.ui.platform.LocalView



import com.myplayer.app.myplayerfx.audio.MyPlayerAudioTap



import kotlinx.coroutines.flow.first



import androidx.compose.ui.platform.LocalContext



import androidx.compose.ui.text.font.FontFamily



import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight



import androidx.compose.ui.text.style.TextAlign



import androidx.compose.ui.text.style.TextOverflow



import androidx.compose.ui.unit.Dp



import androidx.compose.ui.unit.dp



import androidx.compose.ui.unit.sp



import androidx.compose.ui.window.Dialog



import androidx.compose.ui.window.DialogProperties



import com.myplayer.app.data.local.entity.SongEntity



import com.myplayer.app.data.recommendation.model.RecommendationSong



import com.myplayer.app.data.spotify.SpotifyIntegrationManager
import com.myplayer.app.data.youtube.YouTubeIntegrationManager



import com.myplayer.app.playback.AudioOutputRouterManager

import com.myplayer.app.playback.AudioQualityInfo

import com.myplayer.app.myplayerfx.EightDSettings
import com.myplayer.app.myplayerfx.LoudnessSettings
import com.myplayer.app.myplayerfx.PlaybackSettings
import com.myplayer.app.myplayerfx.ReverbSettings
import com.myplayer.app.myplayerfx.SpatialSettings
import com.myplayer.app.myplayerfx.VolumeSettings
import com.myplayer.app.ui.myplayer.audiolab.AudioLabPage
import com.myplayer.app.ui.myplayer.audiolab.FxCardStack
import com.myplayer.app.ui.myplayer.audiolab.FxPresetsSection
import com.myplayer.app.ui.myplayer.audiolab.LabChip
import com.myplayer.app.ui.myplayer.audiolab.LabChips
import com.myplayer.app.ui.myplayer.audiolab.LabCollapsible
import com.myplayer.app.ui.myplayer.audiolab.LabPanel
import com.myplayer.app.ui.myplayer.audiolab.LabSlider
import com.myplayer.app.ui.myplayer.audiolab.LabStage
import com.myplayer.app.ui.myplayer.audiolab.LabTitle
import com.myplayer.app.ui.myplayer.audiolab.SpeedPicture
import com.myplayer.app.ui.myplayer.audiolab.VolumeCurvePicture
import com.myplayer.app.ui.myplayer.audiolab.activeEffects
import com.myplayer.app.ui.myplayer.mixer.BusScreen
import com.myplayer.app.ui.myplayer.mixer.LiveprogEditorScreen
import com.myplayer.app.ui.myplayer.mixer.MixerCard
import com.myplayer.app.ui.myplayer.mixer.MixerScreen
import com.myplayer.app.ui.myplayer.stage.StageCard
import com.myplayer.app.ui.myplayer.stage.StageScreen



import com.myplayer.app.ui.common.AlbumArtImage



import androidx.hilt.navigation.compose.hiltViewModel



import androidx.lifecycle.compose.collectAsStateWithLifecycle



import androidx.media3.common.Player



import com.myplayer.app.ui.screens.nowplaying.CustomLyricsDialog



import com.myplayer.app.ui.screens.nowplaying.NowPlayingVisual



import com.myplayer.app.ui.screens.nowplaying.LyricsTab



import com.myplayer.app.ui.screens.nowplaying.LyricsUiState



import com.myplayer.app.ui.screens.nowplaying.LyricsViewModel



import com.myplayer.app.ui.screens.nowplaying.SleepTimerDialog



import com.myplayer.app.ui.screens.settings.SpotifyLoginDialog
import com.myplayer.app.ui.screens.settings.YouTubeLoginDialog



import com.myplayer.app.ui.theme.*



import kotlinx.coroutines.delay



import kotlinx.coroutines.launch



import java.text.SimpleDateFormat



import java.util.*



import kotlin.math.*



import kotlin.random.Random

@Composable
fun MyPlayerEqualizerScreen(



    myplayerState: MyPlayerUiStateHolder,



    onApplyGainsToEngine: (enabled: Boolean, gains10: List<Float>, preampDb: Float) -> Unit,



    onBack: () -> Unit



) {



    var selectedTab by remember { mutableStateOf("Bands") } // Graph | Bands | AutoEQ

    val pendingEqTab = com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.pendingEqualizerTab
    LaunchedEffect(pendingEqTab) {
        val tab = com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.consumeEqualizerTab()
        if (!tab.isNullOrBlank()) {
            selectedTab = tab
        }
    }



    var selectedNodeIdx by remember { mutableIntStateOf(0) }







    Column(



        modifier = Modifier



            .fillMaxSize()



            .background(MyPlayerBlack)



            .statusBarsPadding()



            .verticalScroll(rememberScrollState())



            .padding(horizontal = 20.dp, vertical = 14.dp)



    ) {



        // Header



        Row(verticalAlignment = Alignment.CenterVertically) {



            Surface(



                shape = themeShape(20.dp),



                color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,



                modifier = Modifier
                    .liquidGlassPill(shape = themeShape(20.dp), elevation = 10.dp)
                    .clickable(onClick = onBack)



            ) {



                Row(



                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),



                    verticalAlignment = Alignment.CenterVertically



                ) {



                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = MyPlayerTextPrimary, modifier = Modifier.size(18.dp))



                    Spacer(Modifier.width(6.dp))



                    Text("Audio Lab", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MyPlayerTextPrimary)



                }



            }



        }







        Spacer(Modifier.height(14.dp))



        Text("Equalizer", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = MyPlayerTextPrimary)



        Spacer(Modifier.height(14.dp))







        // Master Equalizer On/Off Pill Card (02:49, 03:05)



        Surface(



            shape = themeShape(24.dp),



            color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,



            border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),



            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassIfActive(borderRadius = 24.dp, shape = themeShape(24.dp), elevation = 12.dp)



        ) {



            Row(



                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),



                verticalAlignment = Alignment.CenterVertically,



                horizontalArrangement = Arrangement.SpaceBetween



            ) {



                Row(verticalAlignment = Alignment.CenterVertically) {



                    Box(



                        modifier = Modifier



                            .size(16.dp)



                            .clip(CircleShape)



                            .background(if (myplayerState.eqEnabled) MyPlayerTextPrimary else Color.Gray)



                    )



                    Spacer(Modifier.width(14.dp))



                    Column {



                        Text("Equalizer", fontWeight = FontWeight.Bold, color = MyPlayerTextPrimary)



                        Text(



                            if (myplayerState.eqEnabled) "On • ${myplayerState.eqPreset.label}" else "Off",



                            fontSize = 12.sp,



                            color = MyPlayerTextSecondary



                        )



                    }



                }



                Switch(



                    checked = myplayerState.eqEnabled,



                    onCheckedChange = {



                        myplayerState.eqEnabled = it



                        onApplyGainsToEngine(it, myplayerState.eqBands, myplayerState.preampDb)



                    }



                )



            }



        }







        Spacer(Modifier.height(14.dp))







        // 3-Tab Switcher: Graph | Bands | AutoEQ (02:49 - 03:22)



        Surface(



            shape = themeShape(26.dp),



            color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,



            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassIfActive(borderRadius = 26.dp, shape = themeShape(26.dp), elevation = 12.dp)



        ) {



            Row(modifier = Modifier.padding(4.dp)) {



                listOf("Graph", "Bands", "AutoEQ").forEach { tab ->



                    val active = selectedTab == tab



                    Box(



                        modifier = Modifier



                            .weight(1f)



                            .clip(themeShape(22.dp))



                            .background(if (active) MyPlayerTextPrimary else Color.Transparent)



                            .clickable { selectedTab = tab }



                            .padding(vertical = 10.dp),



                        contentAlignment = Alignment.Center



                    ) {



                        Text(



                            text = tab,



                            fontWeight = FontWeight.Bold,



                            color = if (active) MyPlayerBlack else MyPlayerTextPrimary



                        )



                    }



                }



            }



        }







        Spacer(Modifier.height(18.dp))







        if (selectedTab != "AutoEQ") {



            // Presets Header + Reset / + Save



            Row(



                modifier = Modifier.fillMaxWidth(),



                horizontalArrangement = Arrangement.SpaceBetween,



                verticalAlignment = Alignment.CenterVertically



            ) {



                Text("PRESETS", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MyPlayerTextSecondary)



                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {



                    Text(



                        text = "↻ Reset",



                        fontSize = 13.sp,



                        fontWeight = FontWeight.SemiBold,



                        color = MyPlayerTextPrimary,



                        modifier = Modifier.clickable {
                            myplayerState.eqPreset = MyPlayerEqPreset.FLAT
                            myplayerState.activeCustomEqPresetName = null
                            myplayerState.eqBands = MyPlayerEqPreset.FLAT.gains.toList()
                            myplayerState.saveAudioLabToPrefs()
                            onApplyGainsToEngine(myplayerState.eqEnabled, myplayerState.eqBands, myplayerState.preampDb)
                        }



                    )



                    val eqContext = androidx.compose.ui.platform.LocalContext.current
                    var showSaveEqDialog by remember { mutableStateOf(false) }
                    var customPresetDraftName by remember { mutableStateOf("") }

                    Text(
                        text = "+ Save",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MyPlayerTextPrimary,
                        modifier = Modifier
                            .clip(themeShape(12.dp))
                            .clickable {
                                customPresetDraftName = myplayerState.activeCustomEqPresetName ?: ""
                                showSaveEqDialog = true
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )

                    if (showSaveEqDialog) {
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { showSaveEqDialog = false },
                            title = { Text("Save Custom EQ Preset", fontWeight = FontWeight.Bold) },
                            text = {
                                Column {
                                    Text(
                                        text = "Save your current 10-band equalizer curve so you can reuse it anytime.",
                                        fontSize = 13.sp,
                                        color = MyPlayerTextSecondary
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    androidx.compose.material3.OutlinedTextField(
                                        value = customPresetDraftName,
                                        onValueChange = { if (it.length <= 28) customPresetDraftName = it },
                                        singleLine = true,
                                        placeholder = { Text("e.g. Deep Bass Night") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            },
                            confirmButton = {
                                androidx.compose.material3.TextButton(
                                    enabled = customPresetDraftName.trim().isNotEmpty(),
                                    onClick = {
                                        val savedName = customPresetDraftName.trim()
                                        val saved = myplayerState.saveCustomEqPreset(savedName, myplayerState.eqBands)
                                        if (saved) {
                                            onApplyGainsToEngine(true, myplayerState.eqBands, myplayerState.preampDb)
                                            android.widget.Toast.makeText(
                                                eqContext,
                                                "Saved EQ preset: $savedName",
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                        showSaveEqDialog = false
                                    }
                                ) {
                                    Text("Save", fontWeight = FontWeight.Bold)
                                }
                            },
                            dismissButton = {
                                androidx.compose.material3.TextButton(onClick = { showSaveEqDialog = false }) {
                                    Text("Cancel")
                                }
                            }
                        )
                    }

                }
            }

            Spacer(Modifier.height(10.dp))

            // Saved Custom EQ Presets Row (when user has saved one or more custom presets)
            if (myplayerState.customEqPresets.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    items(myplayerState.customEqPresets, key = { "custom_eq_${it.first}" }) { (presetName, presetBands) ->
                        val isCustomActive = myplayerState.eqPreset == MyPlayerEqPreset.CUSTOM &&
                            myplayerState.activeCustomEqPresetName.equals(presetName, ignoreCase = true)
                        Surface(
                            shape = themeShape(20.dp),
                            color = if (isCustomActive) MyPlayerTextPrimary else MyPlayerSurface,
                            modifier = Modifier.clickable {
                                myplayerState.eqPreset = MyPlayerEqPreset.CUSTOM
                                myplayerState.activeCustomEqPresetName = presetName
                                myplayerState.eqBands = presetBands.toList()
                                myplayerState.eqEnabled = true
                                myplayerState.saveAudioLabToPrefs()
                                onApplyGainsToEngine(true, myplayerState.eqBands, myplayerState.preampDb)
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp)
                            ) {
                                Text(
                                    text = "★ $presetName",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isCustomActive) MyPlayerBlack else MyPlayerTextPrimary
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "×",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCustomActive) MyPlayerBlack.copy(alpha = 0.75f) else MyPlayerTextSecondary,
                                    modifier = Modifier
                                        .clickable { myplayerState.deleteCustomEqPreset(presetName) }
                                        .padding(horizontal = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Horizontal Presets Row (Flat, Acoustic, Bass Booster, Classical, Dance, Pop, Rock...)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MyPlayerEqPreset.entries) { preset ->
                    val active = myplayerState.eqPreset == preset &&
                        (preset != MyPlayerEqPreset.CUSTOM || myplayerState.activeCustomEqPresetName == null)
                    Surface(
                        shape = themeShape(20.dp),
                        color = if (active) MyPlayerTextPrimary else MyPlayerSurface,
                        modifier = Modifier.clickable {
                            myplayerState.eqPreset = preset
                            myplayerState.activeCustomEqPresetName = null
                            // Preserve user's current sliders when tapping the Custom chip instead of resetting to Flat
                            if (preset != MyPlayerEqPreset.CUSTOM) {
                                myplayerState.eqBands = preset.gains.toList()
                            }
                            myplayerState.eqEnabled = true
                            myplayerState.saveAudioLabToPrefs()
                            onApplyGainsToEngine(true, myplayerState.eqBands, myplayerState.preampDb)
                        }



                    ) {



                        Text(



                            text = preset.label,



                            fontSize = 13.sp,



                            fontWeight = FontWeight.Bold,



                            color = if (active) MyPlayerBlack else MyPlayerTextPrimary,



                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)



                        )



                    }



                }



            }







            Spacer(Modifier.height(18.dp))



        }







        when (selectedTab) {



            // ── TAB 1: GRAPH EDITOR (02:49 - 02:58) ─────────────────────────



            "Graph" -> {



                Text("GRAPH EDITOR", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MyPlayerTextSecondary)



                Spacer(Modifier.height(8.dp))



                Surface(



                    shape = themeShape(24.dp),



                    color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,



                    border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),



                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassIfActive(borderRadius = 24.dp, shape = themeShape(24.dp), elevation = 12.dp)



                ) {



                    Column(modifier = Modifier.padding(16.dp)) {



                        Row(



                            modifier = Modifier.fillMaxWidth(),



                            horizontalArrangement = Arrangement.SpaceBetween



                        ) {



                            Text("FREQUENCY RESPONSE", fontSize = 11.sp, color = MyPlayerTextSecondary)



                            val nodeFreq = Eq10Frequencies[selectedNodeIdx]



                            val nodeGain = myplayerState.eqBands[selectedNodeIdx]



                            Text(



                                "${nodeFreq}Hz  ${"%.1f".format(nodeGain)} dB",



                                fontSize = 11.sp,



                                fontWeight = FontWeight.Bold,



                                color = EqRainbowColors[selectedNodeIdx]



                            )



                        }



                        Spacer(Modifier.height(10.dp))



                        MyPlayerRainbowEqCanvas(



                            bands = myplayerState.eqBands,



                            onBandChanged = { idx, newDb ->



                                selectedNodeIdx = idx



                                val updated = myplayerState.eqBands.toMutableList()



                                updated[idx] = newDb
                                myplayerState.eqBands = updated
                                myplayerState.eqPreset = MyPlayerEqPreset.CUSTOM
                                myplayerState.activeCustomEqPresetName = null
                                myplayerState.eqEnabled = true
                                myplayerState.saveAudioLabToPrefs()
                                onApplyGainsToEngine(true, updated, myplayerState.preampDb)



                            }



                        )



                        Spacer(Modifier.height(8.dp))



                        Text(



                            "Drag a node to shape the sound • double-tap to reset",



                            fontSize = 11.sp,



                            color = MyPlayerTextSecondary,



                            modifier = Modifier.align(Alignment.CenterHorizontally)



                        )



                    }



                }



            }







            // ── TAB 2: SWEEPABLE 10-BAND SLIDERS (02:59 - 03:21, 03:28) ────



            "Bands" -> {



                Text("BANDS", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MyPlayerTextSecondary)



                Spacer(Modifier.height(8.dp))



                Surface(



                    shape = themeShape(24.dp),



                    color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,



                    border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),



                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassIfActive(borderRadius = 24.dp, shape = themeShape(24.dp), elevation = 12.dp)



                ) {



                    Column(modifier = Modifier.padding(16.dp)) {



                        MyPlayerSweepable10BandSliders(



                            bands = myplayerState.eqBands,



                            onBandsUpdated = { updated ->
                                myplayerState.eqBands = updated
                                myplayerState.eqPreset = MyPlayerEqPreset.CUSTOM
                                myplayerState.activeCustomEqPresetName = null
                                myplayerState.eqEnabled = true
                                myplayerState.saveAudioLabToPrefs()
                                onApplyGainsToEngine(true, updated, myplayerState.preampDb)



                            }



                        )



                        Spacer(Modifier.height(10.dp))



                        Text(



                            text = "Sweep across the sliders to draw a curve",



                            fontSize = 11.sp,



                            color = MyPlayerTextSecondary



                        )



                    }



                }







                Spacer(Modifier.height(18.dp))



                Text("OUTPUT", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MyPlayerTextSecondary)



                Spacer(Modifier.height(8.dp))



                Surface(



                    shape = themeShape(24.dp),



                    color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,



                    border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),



                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassIfActive(borderRadius = 24.dp, shape = themeShape(24.dp), elevation = 12.dp)



                ) {



                    Column(modifier = Modifier.padding(18.dp)) {



                        Row(



                            modifier = Modifier.fillMaxWidth(),



                            horizontalArrangement = Arrangement.SpaceBetween



                        ) {



                            Text("Preamp", fontWeight = FontWeight.Bold, color = MyPlayerTextPrimary)



                            Text("${"%.1f".format(myplayerState.preampDb)} dB", color = MyPlayerTextSecondary)



                        }



                        Slider(



                            value = myplayerState.preampDb,



                            onValueChange = {



                                myplayerState.preampDb = it



                                onApplyGainsToEngine(myplayerState.eqEnabled, myplayerState.eqBands, it)



                            },



                            valueRange = -12f..12f



                        )



                        HorizontalDivider(color = MyPlayerCardBorder)



                        Spacer(Modifier.height(10.dp))



                        Row(



                            modifier = Modifier.fillMaxWidth(),



                            horizontalArrangement = Arrangement.SpaceBetween,



                            verticalAlignment = Alignment.CenterVertically



                        ) {



                            Column(modifier = Modifier.weight(1f)) {



                                Text("Auto preamp", fontWeight = FontWeight.Bold, color = MyPlayerTextPrimary)



                                val maxBoost = (myplayerState.eqBands.maxOrNull() ?: 0f).coerceAtLeast(0f)



                                Text(



                                    "Lowering by ${"%.1f".format(maxBoost)} dB, the limiter catches the rest",



                                    fontSize = 12.sp,



                                    color = MyPlayerTextSecondary



                                )



                            }



                            Switch(



                                checked = myplayerState.autoPreamp,



                                onCheckedChange = {
                                    myplayerState.autoPreamp = it
                                    MyPlayerAudioFxDspBridge.syncFromUiState(myplayerState)
                                    onApplyGainsToEngine(myplayerState.eqEnabled, myplayerState.eqBands, myplayerState.preampDb)
                                    myplayerState.saveAudioLabToPrefs()
                                }



                            )



                        }



                    }



                }



            }







            // ── TAB 3: AUTOEQ HEADPHONE DATABASE (03:22 - 03:27) ───────────



            "AutoEQ" -> {



                var searchModel by remember { mutableStateOf("") }



                val models = remember {



                    listOf(



                        "1Custom SA02" to "crinacle - 711",



                        "1Custom SA03" to "crinacle - 711",



                        "1MORE Aero (ANC Off)" to "HypetheSonics - GRAS RA0045",



                        "1MORE Aero (ANC On)" to "HypetheSonics - GRAS RA0045",



                        "1MORE ComfoBuds Mini" to "DHRME",



                        "Apple AirPods Pro 2" to "oratory1990",



                        "Sony WH-1000XM5" to "oratory1990",



                        "Sennheiser HD 600" to "oratory1990"



                    )



                }



                Surface(



                    shape = themeShape(24.dp),



                    color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,



                    border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),



                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassIfActive(borderRadius = 24.dp, shape = themeShape(24.dp), elevation = 12.dp)



                ) {



                    Column(modifier = Modifier.padding(18.dp)) {



                        Row(



                            modifier = Modifier.fillMaxWidth(),



                            horizontalArrangement = Arrangement.SpaceBetween



                        ) {



                            Text("Database", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MyPlayerTextPrimary)



                            Text("6,033 models", fontSize = 12.sp, color = MyPlayerTextSecondary)



                        }



                        Text("AutoEq • measured by reviewers", fontSize = 12.sp, color = MyPlayerTextSecondary)



                        Spacer(Modifier.height(12.dp))



                        OutlinedTextField(



                            value = searchModel,



                            onValueChange = { searchModel = it },



                            singleLine = true,



                            placeholder = { Text("Search model (e.g. HD 600)", color = MyPlayerTextSecondary) },



                            shape = themeShape(16.dp),



                            modifier = Modifier.fillMaxWidth()



                        )



                        Spacer(Modifier.height(12.dp))



                        models.filter { it.first.contains(searchModel, ignoreCase = true) }.forEach { (name, source) ->



                            Row(



                                modifier = Modifier



                                    .fillMaxWidth()



                                    .clickable {



                                        myplayerState.selectedAutoEqModel = name



                                        myplayerState.eqBands = listOf(2.5f, 3.0f, 1.5f, -0.5f, -1.5f, 0.5f, 2.5f, 3.5f, 2.0f, 1.0f)



                                        myplayerState.eqEnabled = true



                                        onApplyGainsToEngine(true, myplayerState.eqBands, myplayerState.preampDb)



                                    }



                                    .padding(vertical = 10.dp),



                                verticalAlignment = Alignment.CenterVertically



                            ) {



                                Icon(Icons.Default.Headphones, null, tint = MyPlayerTextSecondary)



                                Spacer(Modifier.width(12.dp))



                                Column {



                                    Text(name, fontWeight = FontWeight.Bold, color = MyPlayerTextPrimary)



                                    Text(source, fontSize = 12.sp, color = MyPlayerTextSecondary)



                                }



                            }



                        }



                    }



                }



            }



        }



        Spacer(Modifier.height(90.dp))



    }



}







/**



 * Interactive 10-Band Slider Matrix where dragging horizontally OR vertically sweeps



 * across all 10 rainbow bands smoothly ("Sweep across the sliders to draw a curve" - 03:03 & 03:28)



 */



@Composable



fun MyPlayerSweepable10BandSliders(



    bands: List<Float>,



    onBandsUpdated: (List<Float>) -> Unit



) {



    val currentBands by rememberUpdatedState(bands)







    Column(modifier = Modifier.fillMaxWidth()) {



        // Top dB Value Labels (+4.5, +6.5, etc.)



        Row(



            modifier = Modifier.fillMaxWidth(),



            horizontalArrangement = Arrangement.SpaceBetween



        ) {



            currentBands.forEach { db ->



                val text = when {



                    abs(db) < 0.1f -> "0"



                    db > 0f -> "+${if (db % 1f == 0f) db.toInt() else "%.1f".format(db)}"



                    else -> "${if (db % 1f == 0f) db.toInt() else "%.1f".format(db)}"



                }



                Text(



                    text = text,



                    fontSize = 10.sp,



                    fontWeight = FontWeight.Bold,



                    color = if (abs(db) > 0.1f) MyPlayerTextPrimary else MyPlayerTextSecondary,



                    modifier = Modifier.width(28.dp),



                    textAlign = TextAlign.Center



                )



            }



        }







        Spacer(Modifier.height(8.dp))







        // Interactive Canvas supporting both single-band vertical drag AND multi-band horizontal sweep!



        Canvas(



            modifier = Modifier



                .fillMaxWidth()



                .height(220.dp)



                .pointerInput(Unit) {



                    fun updateAtPointer(pos: Offset) {



                        val w = size.width.toFloat().coerceAtLeast(1f)



                        val h = size.height.toFloat().coerceAtLeast(1f)



                        val bandIdx = ((pos.x / w) * 10f).toInt().coerceIn(0, 9)



                        val fraction = (1f - (pos.y / h)).coerceIn(0f, 1f)



                        val rawDb = (fraction * 24f) - 12f



                        val snappedDb = if (abs(rawDb) < 0.4f) 0f else (round(rawDb * 2f) / 2f)



                        val mutable = currentBands.toMutableList()



                        if (mutable[bandIdx] != snappedDb) {



                            mutable[bandIdx] = snappedDb



                            onBandsUpdated(mutable)



                        }



                    }







                    detectTapGestures(onPress = { pos -> updateAtPointer(pos) })



                }



                .pointerInput(Unit) {



                    fun updateAtPointer(pos: Offset) {



                        val w = size.width.toFloat().coerceAtLeast(1f)



                        val h = size.height.toFloat().coerceAtLeast(1f)



                        val bandIdx = ((pos.x / w) * 10f).toInt().coerceIn(0, 9)



                        val fraction = (1f - (pos.y / h)).coerceIn(0f, 1f)



                        val rawDb = (fraction * 24f) - 12f



                        val snappedDb = if (abs(rawDb) < 0.4f) 0f else (round(rawDb * 2f) / 2f)



                        val mutable = currentBands.toMutableList()



                        if (mutable[bandIdx] != snappedDb) {



                            mutable[bandIdx] = snappedDb



                            onBandsUpdated(mutable)



                        }



                    }







                    detectDragGestures(



                        onDragStart = { pos -> updateAtPointer(pos) },



                        onDrag = { change, _ ->



                            change.consume()



                            updateAtPointer(change.position)



                        }



                    )



                }



        ) {



            val w = size.width



            val h = size.height



            val midY = h / 2f



            val colW = w / 10f







            // Connect curve line behind thumbs



            val curvePath = Path()



            currentBands.forEachIndexed { idx, db ->



                val cx = colW * idx + colW / 2f



                val cy = midY - (db / 12f) * (midY * 0.85f)



                if (idx == 0) curvePath.moveTo(cx, cy) else curvePath.lineTo(cx, cy)



            }



            drawPath(



                path = curvePath,



                color = Color.White.copy(alpha = 0.16f),



                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)



            )







            // Draw each band track, active rainbow bar, and pill thumb



            currentBands.forEachIndexed { idx, db ->



                val cx = colW * idx + colW / 2f



                val cy = midY - (db / 12f) * (midY * 0.85f)



                val bandColor = EqRainbowColors[idx]







                // Vertical track line



                drawLine(



                    color = Color.White.copy(alpha = 0.08f),



                    start = Offset(cx, h * 0.06f),



                    end = Offset(cx, h * 0.94f),



                    strokeWidth = 3.dp.toPx(),



                    cap = StrokeCap.Round



                )







                // Active colored bar from center (0 dB) to current dB



                drawLine(



                    color = bandColor,



                    start = Offset(cx, midY),



                    end = Offset(cx, cy),



                    strokeWidth = 4.dp.toPx(),



                    cap = StrokeCap.Round



                )







                // Horizontal white pill thumb (exact match to 03:08 - 03:20)



                drawRoundRect(



                    color = if (abs(db) > 0.1f) Color.White else Color(0xFF7C7C86),



                    topLeft = Offset(cx - 11.dp.toPx(), cy - 5.dp.toPx()),



                    size = Size(22.dp.toPx(), 10.dp.toPx()),



                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())



                )



            }



        }







        Spacer(Modifier.height(8.dp))







        // Bottom Frequency Labels (31, 62, 125, 250, 500, 1.0k, 2.0k, 4.0k, 8.0k, 16k)



        Row(



            modifier = Modifier.fillMaxWidth(),



            horizontalArrangement = Arrangement.SpaceBetween



        ) {



            Eq10Frequencies.forEach { freq ->



                Text(



                    text = freq,



                    fontSize = 10.sp,



                    color = MyPlayerTextSecondary,



                    modifier = Modifier.width(28.dp),



                    textAlign = TextAlign.Center



                )



            }



        }



    }



}







@Composable



fun MyPlayerRainbowEqCanvas(



    bands: List<Float>,



    onBandChanged: (index: Int, newGainDb: Float) -> Unit



) {



    val currentBands by rememberUpdatedState(bands)







    Canvas(



        modifier = Modifier



            .fillMaxWidth()



            .height(210.dp)



            .pointerInput(Unit) {



                fun handleTouch(pos: Offset) {



                    val idx = ((pos.x / size.width.toFloat()) * 10f).toInt().coerceIn(0, 9)



                    val frac = (1f - (pos.y / size.height.toFloat())).coerceIn(0f, 1f)



                    val db = round(((frac * 24f) - 12f) * 2f) / 2f



                    onBandChanged(idx, db.coerceIn(-12f, 12f))



                }



                detectDragGestures(



                    onDragStart = { handleTouch(it) },



                    onDrag = { change, _ ->



                        change.consume()



                        handleTouch(change.position)



                    }



                )



            }



    ) {



        val w = size.width



        val h = size.height



        val midY = h / 2f



        drawLine(Color.White.copy(alpha = 0.12f), Offset(0f, midY), Offset(w, midY), strokeWidth = 1.dp.toPx())







        val stepX = w / 9f



        val path = Path()



        currentBands.forEachIndexed { i, db ->



            val x = i * stepX



            val y = midY - (db / 12f) * (midY * 0.82f)



            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)



        }



        drawPath(path, color = Color.White.copy(alpha = 0.4f), style = Stroke(width = 2.5.dp.toPx()))







        currentBands.forEachIndexed { i, db ->



            val x = i * stepX



            val y = midY - (db / 12f) * (midY * 0.82f)



            drawCircle(color = EqRainbowColors[i], radius = 7.dp.toPx(), center = Offset(x, y))



        }



    }



}







// ═════════════════════════════════════════════════════════════════════════════



// 7. SHARED MYPLAYER UI ATOMS (PILL BUTTONS, BADGES, CIRCLE CONTROLS)



// ═════════════════════════════════════════════════════════════════════════════
