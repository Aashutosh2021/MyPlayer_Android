package com.myplayer.app.ui.myplayer

import com.myplayer.app.ui.theme.liquidGlassIfActive
import com.myplayer.app.ui.theme.liquidGlassPill
import com.myplayer.app.myplayerfx.audio.AutoSenseTargetMode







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

enum class MyPlayerReverbPreset(



    val label: String,



    val mix: Float,



    val roomSize: Float,



    val damping: Float,



    val wet: Float,



    val dry: Float,



    val width: Float,



    val preDelayMs: Float,



    val lowCutHz: Float



) {



    ROOM("Room", 0.50f, 0.55f, 0.45f, 0.60f, 1.00f, 1.00f, 12f, 180f),



    STUDIO("Studio", 0.40f, 0.30f, 0.65f, 0.45f, 1.00f, 0.80f, 5f, 250f),



    BATHROOM("Bathroom", 0.50f, 0.42f, 0.05f, 0.70f, 1.00f, 0.60f, 2f, 120f),



    PLATE("Plate", 0.45f, 0.65f, 0.10f, 0.55f, 1.00f, 1.00f, 0f, 300f),



    HALL("Hall", 0.50f, 0.78f, 0.35f, 0.60f, 1.00f, 1.00f, 25f, 150f),



    CATHEDRAL("Cathedral", 0.55f, 0.95f, 0.20f, 0.70f, 1.00f, 1.00f, 40f, 120f),



    STADIUM("Stadium", 0.60f, 0.90f, 0.50f, 0.65f, 1.00f, 1.00f, 60f, 200f),



    DREAMY("Dreamy", 0.70f, 0.93f, 0.60f, 0.85f, 1.00f, 1.00f, 30f, 300f)



}







enum class MyPlayerLoudnessPreset(val label: String, val boostDb: Float, val compression: Float) {



    GENTLE("Gentle", 2.0f, 0.15f),



    PUNCHY("Punchy", 4.0f, 0.30f),



    NIGHT_MODE("Night mode", 3.0f, 0.85f),



    MAX("Max", 8.0f, 0.50f)



}







@Composable
fun MyPlayerAudioLabHubScreen(
    myplayerState: MyPlayerUiStateHolder,
    onOpenEqualizer: (() -> Unit)? = null,
    onOpenStemStudio: (() -> Unit)? = null,
    onBack: () -> Unit
) {
    MyPlayerAudioFxScreen(
        myplayerState = myplayerState,
        onOpenEqualizer = onOpenEqualizer,
        onOpenStemStudio = onOpenStemStudio,
        onBack = onBack
    )
}

private const val MinSpeed = 0.10f
private const val MaxSpeed = 8.00f

private sealed interface AudioFxSubScreen {
    object Main : AudioFxSubScreen
    object Equalizer10 : AudioFxSubScreen
    object Stage3D : AudioFxSubScreen
    object MixerRack : AudioFxSubScreen
    data class MixerBus(val busId: Int) : AudioFxSubScreen
    data class Liveprog(val slotUid: Long) : AudioFxSubScreen
}

private fun AudioFxSubScreen.depth(): Int = when (this) {
    AudioFxSubScreen.Main -> 0
    AudioFxSubScreen.Equalizer10, AudioFxSubScreen.Stage3D, AudioFxSubScreen.MixerRack -> 1
    is AudioFxSubScreen.MixerBus -> 2
    is AudioFxSubScreen.Liveprog -> 3
}

@Composable
fun MyPlayerAudioFxScreen(
    myplayerState: MyPlayerUiStateHolder,
    onOpenEqualizer: (() -> Unit)? = null,
    onOpenStemStudio: (() -> Unit)? = null,
    onBack: () -> Unit
) {
    var subScreen by remember { mutableStateOf<AudioFxSubScreen>(AudioFxSubScreen.Main) }
    var lastBusId by remember { mutableIntStateOf(0) }
    var liveprogFromRack by remember { mutableStateOf(false) }

    val pendingAudioLabSub = com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.pendingAudioLabSubScreen
    LaunchedEffect(pendingAudioLabSub) {
        when (com.myplayer.app.ui.navigation.MyPlayerDeepLinkRouter.consumeAudioLabSubScreen()) {
            "stage3d" -> subScreen = AudioFxSubScreen.Stage3D
            "mixer" -> subScreen = AudioFxSubScreen.MixerRack
            "eq10" -> subScreen = AudioFxSubScreen.Equalizer10
        }
    }

    BackHandler(enabled = subScreen != AudioFxSubScreen.Main) {
        subScreen = when (subScreen) {
            is AudioFxSubScreen.Liveprog ->
                if (liveprogFromRack) AudioFxSubScreen.MixerRack else AudioFxSubScreen.MixerBus(lastBusId)
            is AudioFxSubScreen.MixerBus -> AudioFxSubScreen.MixerRack
            AudioFxSubScreen.Equalizer10, AudioFxSubScreen.Stage3D, AudioFxSubScreen.MixerRack -> AudioFxSubScreen.Main
            AudioFxSubScreen.Main -> AudioFxSubScreen.Main
        }
    }

    var selectedReverbPreset by remember(myplayerState.reverbPreset) {
        val activePresetName = myplayerState.reverbPreset.takeIf { it.isNotBlank() }
            ?: MyPlayerAudioFxDspBridge.reverbPresetId
            ?: "Room"
        mutableStateOf(
            MyPlayerReverbPreset.entries.firstOrNull {
                it.label.equals(activePresetName, ignoreCase = true) ||
                    it.name.equals(activePresetName, ignoreCase = true)
            } ?: MyPlayerReverbPreset.ROOM
        )
    }

    var selectedLoudnessPreset by remember {
        mutableStateOf(
            MyPlayerLoudnessPreset.entries.firstOrNull {
                it.label.equals(MyPlayerAudioFxDspBridge.loudnessPresetName, ignoreCase = true)
            } ?: MyPlayerLoudnessPreset.PUNCHY
        )
    }

    val fxContext = LocalContext.current.applicationContext

    // feed the audio tap while the FX screen shows its live pictures
    MyPlayerLabListenToAudio()

    val stageState by MyPlayerAudioFxDspBridge.stage.collectAsState()
    val fxPresets by MyPlayerAudioFxDspBridge.fxPresets.collectAsState()
    val pickedFxPresetId by MyPlayerAudioFxDspBridge.pickedFxPresetId.collectAsState()
    val usbDacStatus by com.myplayer.app.playback.BitPerfectUsbController.liveStatus.collectAsState()

    remember(fxContext) { MyPlayerAudioFxDspBridge.loadFineTune(fxContext); true }

    var loudnessBoostDb by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.loudnessBoostDb) }
    var loudnessCompression by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.loudnessCompression) }
    var reverbDry by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.reverbDry) }
    var reverbWidth by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.reverbWidth) }
    var reverbPreDelayMs by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.reverbPreDelayMs) }
    var reverbLowCutHz by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.reverbLowCutHz) }
    var speakerAngleDeg by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.speakerAngleDeg) }
    var orbitMode by remember { mutableStateOf(MyPlayerAudioFxDspBridge.orbitMode) }
    var orbitSpeedHz by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.orbitSpeedHz) }
    var orbitDepth by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.orbitDepth) }
    var lowOrbitDepth by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.lowOrbitDepth) }
    var lowOrbitSpeedHz by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.lowOrbitSpeedHz) }
    var lowOrbitAngleDeg by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.lowOrbitAngleDeg) }
    var midOrbitDepth by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.midOrbitDepth) }
    var midOrbitSpeedHz by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.midOrbitSpeedHz) }
    var midOrbitAngleDeg by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.midOrbitAngleDeg) }
    var highOrbitDepth by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.highOrbitDepth) }
    var highOrbitSpeedHz by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.highOrbitSpeedHz) }
    var highOrbitAngleDeg by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.highOrbitAngleDeg) }
    var stereoImagerEnabled by remember { mutableStateOf(MyPlayerAudioFxDspBridge.stereoImagerEnabled) }
    var lowWidth by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.lowWidth) }
    var midWidth by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.midWidth) }
    var highWidth by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.highWidth) }
    var lowCrossoverHz by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.lowCrossoverHz) }
    var highCrossoverHz by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.highCrossoverHz) }
    var headphoneSurroundPlus by remember { mutableStateOf(MyPlayerAudioFxDspBridge.headphoneSurroundPlus) }
    var soundstageWidth by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.soundstageWidth) }
    var customBands by remember { mutableStateOf(MyPlayerAudioFxDspBridge.customBands) }
    var bandsRevision by remember { mutableIntStateOf(0) }
    var eightDEnabled by remember { mutableStateOf(MyPlayerAudioFxDspBridge.eightDEnabled) }
    var eightDRotationSpeedHz by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.eightDRotationSpeedHz) }
    var eightDDepth by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.eightDDepth) }
    var eightDReverbLevel by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.eightDReverbLevel) }
    var volumeExponent by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.volumeExponent) }
    var volumeLimit by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.volumeLimit) }
    var dolbyAtmosMode by remember { mutableStateOf(MyPlayerAudioFxDspBridge.dolbyAtmosMode) }
    var atmosObjectSeparation by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.atmosObjectSeparation) }
    var atmosDomeImmersion by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.atmosDomeImmersion) }
    var autoSenseEnabled by remember { mutableStateOf(MyPlayerAudioFxDspBridge.autoSenseEnabled) }
    var autoSenseMode by remember { mutableStateOf(MyPlayerAudioFxDspBridge.autoSenseMode) }
    var autoSenseTargetLufs by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.autoSenseTargetLufs) }
    var autoSenseMaxBoostDb by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.autoSenseMaxBoostDb) }
    var autoSenseLockedLabel by remember { mutableStateOf(MyPlayerAudioFxDspBridge.autoSenseLockedLabel) }
    var liveAutoSenseLufs by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.liveAutoSenseMeasuredLufs) }
    var liveAutoSenseGainDb by remember { mutableFloatStateOf(MyPlayerAudioFxDspBridge.liveAutoSenseAppliedGainDb) }

    LaunchedEffect(autoSenseEnabled) {
        while (autoSenseEnabled) {
            liveAutoSenseLufs = MyPlayerAudioFxDspBridge.liveAutoSenseMeasuredLufs
            liveAutoSenseGainDb = MyPlayerAudioFxDspBridge.liveAutoSenseAppliedGainDb
            kotlinx.coroutines.delay(350L)
        }
    }

    // Sync any state change straight into the real-time DSP bridge!
    LaunchedEffect(
        myplayerState.reverbEnabled, myplayerState.reverbMix, myplayerState.reverbRoomSize,
        myplayerState.reverbDamping, myplayerState.reverbWet, reverbDry, reverbWidth,
        reverbPreDelayMs, reverbLowCutHz, myplayerState.loudnessEnabled, loudnessBoostDb,
        loudnessCompression, myplayerState.evenOutSongs, myplayerState.replayGainMode, myplayerState.replayGainPreampDb,
        myplayerState.spatialAudioEnabled, myplayerState.spatialMode, myplayerState.headShadowHz,
        myplayerState.crossfeedDb, speakerAngleDeg, myplayerState.spatialAmount,
        myplayerState.monoAudio, myplayerState.dolbyAtmosSurround, myplayerState.playbackSpeed,
        myplayerState.preservePitch, myplayerState.pitchSemitones, myplayerState.exponentialVolume,
        orbitMode, orbitSpeedHz, orbitDepth,
        lowOrbitDepth, lowOrbitSpeedHz, lowOrbitAngleDeg,
        midOrbitDepth, midOrbitSpeedHz, midOrbitAngleDeg,
        highOrbitDepth, highOrbitSpeedHz, highOrbitAngleDeg,
        stereoImagerEnabled,
        lowWidth, midWidth, highWidth, lowCrossoverHz, highCrossoverHz, headphoneSurroundPlus, soundstageWidth,
        customBands,
        eightDEnabled, eightDRotationSpeedHz, eightDDepth, eightDReverbLevel,
        volumeExponent, volumeLimit,
        dolbyAtmosMode, atmosObjectSeparation, atmosDomeImmersion,
        autoSenseEnabled, autoSenseMode, autoSenseTargetLufs, autoSenseMaxBoostDb, autoSenseLockedLabel
    ) {
        MyPlayerAudioFxDspBridge.reverbDry = reverbDry
        MyPlayerAudioFxDspBridge.reverbWidth = reverbWidth
        MyPlayerAudioFxDspBridge.reverbPreDelayMs = reverbPreDelayMs
        MyPlayerAudioFxDspBridge.reverbLowCutHz = reverbLowCutHz
        MyPlayerAudioFxDspBridge.loudnessBoostDb = loudnessBoostDb
        MyPlayerAudioFxDspBridge.loudnessCompression = loudnessCompression
        MyPlayerAudioFxDspBridge.speakerAngleDeg = speakerAngleDeg
        MyPlayerAudioFxDspBridge.orbitMode = orbitMode
        MyPlayerAudioFxDspBridge.orbitSpeedHz = orbitSpeedHz
        MyPlayerAudioFxDspBridge.orbitDepth = orbitDepth
        MyPlayerAudioFxDspBridge.lowOrbitDepth = lowOrbitDepth
        MyPlayerAudioFxDspBridge.lowOrbitSpeedHz = lowOrbitSpeedHz
        MyPlayerAudioFxDspBridge.lowOrbitAngleDeg = lowOrbitAngleDeg
        MyPlayerAudioFxDspBridge.midOrbitDepth = midOrbitDepth
        MyPlayerAudioFxDspBridge.midOrbitSpeedHz = midOrbitSpeedHz
        MyPlayerAudioFxDspBridge.midOrbitAngleDeg = midOrbitAngleDeg
        MyPlayerAudioFxDspBridge.highOrbitDepth = highOrbitDepth
        MyPlayerAudioFxDspBridge.highOrbitSpeedHz = highOrbitSpeedHz
        MyPlayerAudioFxDspBridge.highOrbitAngleDeg = highOrbitAngleDeg
        MyPlayerAudioFxDspBridge.stereoImagerEnabled = stereoImagerEnabled
        MyPlayerAudioFxDspBridge.lowWidth = lowWidth
        MyPlayerAudioFxDspBridge.midWidth = midWidth
        MyPlayerAudioFxDspBridge.highWidth = highWidth
        MyPlayerAudioFxDspBridge.lowCrossoverHz = lowCrossoverHz
        MyPlayerAudioFxDspBridge.highCrossoverHz = highCrossoverHz
        MyPlayerAudioFxDspBridge.headphoneSurroundPlus = headphoneSurroundPlus
        MyPlayerAudioFxDspBridge.soundstageWidth = soundstageWidth
        MyPlayerAudioFxDspBridge.customBands = customBands
        MyPlayerAudioFxDspBridge.eightDEnabled = eightDEnabled
        MyPlayerAudioFxDspBridge.eightDRotationSpeedHz = eightDRotationSpeedHz
        MyPlayerAudioFxDspBridge.eightDDepth = eightDDepth
        MyPlayerAudioFxDspBridge.eightDReverbLevel = eightDReverbLevel
        MyPlayerAudioFxDspBridge.volumeExponent = volumeExponent
        MyPlayerAudioFxDspBridge.volumeLimit = volumeLimit
        MyPlayerAudioFxDspBridge.dolbyAtmosMode = dolbyAtmosMode
        MyPlayerAudioFxDspBridge.atmosObjectSeparation = atmosObjectSeparation
        MyPlayerAudioFxDspBridge.atmosDomeImmersion = atmosDomeImmersion
        MyPlayerAudioFxDspBridge.autoSenseEnabled = autoSenseEnabled
        MyPlayerAudioFxDspBridge.autoSenseMode = autoSenseMode
        MyPlayerAudioFxDspBridge.autoSenseTargetLufs = autoSenseTargetLufs
        MyPlayerAudioFxDspBridge.autoSenseMaxBoostDb = autoSenseMaxBoostDb
        MyPlayerAudioFxDspBridge.autoSenseLockedLabel = autoSenseLockedLabel
        MyPlayerAudioFxDspBridge.syncFromUiState(myplayerState, selectedLoudnessPreset)
        MyPlayerAudioFxDspBridge.saveFineTune(fxContext)
    }

    val activeFxList = activeEffects(
        reverb = ReverbSettings(
            enabled = myplayerState.reverbEnabled,
            mix = myplayerState.reverbMix,
            roomSize = myplayerState.reverbRoomSize,
            damping = myplayerState.reverbDamping,
            wet = myplayerState.reverbWet,
            dry = reverbDry,
            width = reverbWidth,
            preDelayMs = reverbPreDelayMs,
            lowCutHz = reverbLowCutHz,
            presetId = selectedReverbPreset.label.lowercase(),
        ),
        loudness = LoudnessSettings(
            enabled = myplayerState.loudnessEnabled,
            boostDb = loudnessBoostDb,
            compression = loudnessCompression,
            presetName = selectedLoudnessPreset.label,
        ),
        spatial = SpatialSettings(
            enabled = myplayerState.spatialAudioEnabled,
            isSpeakersMode = myplayerState.spatialMode == "Speakers",
            headShadowHz = myplayerState.headShadowHz,
            crossfeedDb = myplayerState.crossfeedDb,
            speakerAngleDeg = speakerAngleDeg,
            amount = myplayerState.spatialAmount,
            mono = myplayerState.monoAudio,
            surround = myplayerState.dolbyAtmosSurround,
            atmosModeId = dolbyAtmosMode.id,
            atmosObjectSeparation = atmosObjectSeparation,
            atmosDomeImmersion = atmosDomeImmersion,
        ),
        eightD = EightDSettings(
            enabled = eightDEnabled,
            rotationSpeedHz = eightDRotationSpeedHz,
            depth = eightDDepth,
            reverbLevel = eightDReverbLevel,
        ),
        playback = PlaybackSettings(
            speed = myplayerState.playbackSpeed,
            preservePitch = myplayerState.preservePitch,
            pitchSemitones = myplayerState.pitchSemitones,
        ),
        volume = VolumeSettings(
            enabled = myplayerState.exponentialVolume,
            exponent = volumeExponent,
            limit = volumeLimit,
        ),
        stage = stageState,
    )

    AnimatedContent(
        targetState = subScreen,
        transitionSpec = {
            val forward = targetState.depth() >= initialState.depth()
            if (forward) {
                (slideInHorizontally(tween(260)) { it } + fadeIn(tween(200)))
                    .togetherWith(slideOutHorizontally(tween(260)) { -it / 3 } + fadeOut(tween(200)))
            } else {
                (slideInHorizontally(tween(260)) { -it / 3 } + fadeIn(tween(200)))
                    .togetherWith(slideOutHorizontally(tween(260)) { it } + fadeOut(tween(200)))
            }
        },
        label = "audioFxNav",
    ) { screen ->
        when (screen) {
            AudioFxSubScreen.Equalizer10 -> {
                MyPlayerEqualizerScreen(
                    myplayerState = myplayerState,
                    onApplyGainsToEngine = { enabled, gains, preamp ->
                        MyPlayerAudioFxDspBridge.setEq(enabled, gains, preamp)
                    },
                    onBack = { subScreen = AudioFxSubScreen.Main },
                )
            }
            AudioFxSubScreen.Stage3D -> {
                StageScreen(
                    stage = stageState,
                    stageLevels = MyPlayerAudioFxDspBridge.stageLevels,
                    onUpdateStage = { transform -> MyPlayerAudioFxDspBridge.updateStage(fxContext, transform) },
                    onBack = { subScreen = AudioFxSubScreen.Main },
                )
            }
            AudioFxSubScreen.MixerRack -> {
                val store = MyPlayerAudioFxDspBridge.mixerStore
                if (store != null) {
                    MixerScreen(
                        store = store,
                        onOpenBus = { busId ->
                            lastBusId = busId
                            subScreen = AudioFxSubScreen.MixerBus(busId)
                        },
                        onBack = { subScreen = AudioFxSubScreen.Main },
                        onOpenLiveprog = { uid ->
                            liveprogFromRack = true
                            subScreen = AudioFxSubScreen.Liveprog(uid)
                        },
                    )
                } else {
                    LaunchedEffect(Unit) { subScreen = AudioFxSubScreen.Main }
                }
            }
            is AudioFxSubScreen.MixerBus -> {
                val store = MyPlayerAudioFxDspBridge.mixerStore
                if (store != null) {
                    BusScreen(
                        store = store,
                        busId = screen.busId,
                        onOpenLiveprog = { uid ->
                            liveprogFromRack = false
                            subScreen = AudioFxSubScreen.Liveprog(uid)
                        },
                        onBack = { subScreen = AudioFxSubScreen.MixerRack },
                    )
                } else {
                    LaunchedEffect(Unit) { subScreen = AudioFxSubScreen.Main }
                }
            }
            is AudioFxSubScreen.Liveprog -> {
                val store = MyPlayerAudioFxDspBridge.mixerStore
                if (store != null) {
                    LiveprogEditorScreen(
                        store = store,
                        slotUid = screen.slotUid,
                        onBack = {
                            subScreen = if (liveprogFromRack) {
                                AudioFxSubScreen.MixerRack
                            } else {
                                AudioFxSubScreen.MixerBus(lastBusId)
                            }
                        },
                    )
                } else {
                    LaunchedEffect(Unit) { subScreen = AudioFxSubScreen.Main }
                }
            }
            AudioFxSubScreen.Main -> {
                AudioLabPage(
                    title = LabTitle("Audio", "FX", firstSize = 40.sp, secondSize = 84.sp, firstDim = true),
                    onBack = onBack,
                    art = { hidden -> FxCardStack(effects = activeFxList, hidden = hidden) },
                ) {
                    if (usbDacStatus.connected) {
                        val dacName = usbDacStatus.deviceName?.takeIf { it.isNotBlank() } ?: "External USB DAC"
                        val rateLabel = if (usbDacStatus.activeSampleRateHz > 0) {
                            "${usbDacStatus.activeSampleRateHz / 1000.0} kHz"
                        } else {
                            "Direct"
                        }
                        val dspActive = activeFxList.isNotEmpty() || myplayerState.eqEnabled
                        Surface(
                            shape = themeShape(16.dp),
                            color = MyPlayerSurfaceHigh,
                            border = BorderStroke(1.dp, MyPlayerAccentGreen.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "USB DAC Connected · $dacName",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MyPlayerAccentGreen
                                )
                                Text(
                                    text = if (dspActive) {
                                        "Live Audio FX Lab DSP is actively processing onto your USB DAC ($rateLabel)."
                                    } else {
                                        "Pure Bit-Perfect active · Turn on any Audio FX or Equalizer below to process live on your DAC."
                                    },
                                    fontSize = 11.sp,
                                    color = MyPlayerTextSecondary
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                    FxPresetsSection(
                        presets = fxPresets,
                        pickedId = pickedFxPresetId,
                        onApply = { id ->
                            MyPlayerAudioFxDspBridge.applyFxPreset(fxContext, id, myplayerState)
                            reverbDry = MyPlayerAudioFxDspBridge.reverbDry
                            reverbWidth = MyPlayerAudioFxDspBridge.reverbWidth
                            reverbPreDelayMs = MyPlayerAudioFxDspBridge.reverbPreDelayMs
                            reverbLowCutHz = MyPlayerAudioFxDspBridge.reverbLowCutHz
                            loudnessBoostDb = MyPlayerAudioFxDspBridge.loudnessBoostDb
                            loudnessCompression = MyPlayerAudioFxDspBridge.loudnessCompression
                            speakerAngleDeg = MyPlayerAudioFxDspBridge.speakerAngleDeg
                            dolbyAtmosMode = MyPlayerAudioFxDspBridge.dolbyAtmosMode
                            atmosObjectSeparation = MyPlayerAudioFxDspBridge.atmosObjectSeparation
                            atmosDomeImmersion = MyPlayerAudioFxDspBridge.atmosDomeImmersion
                            eightDEnabled = MyPlayerAudioFxDspBridge.eightDEnabled
                            eightDRotationSpeedHz = MyPlayerAudioFxDspBridge.eightDRotationSpeedHz
                            eightDDepth = MyPlayerAudioFxDspBridge.eightDDepth
                            eightDReverbLevel = MyPlayerAudioFxDspBridge.eightDReverbLevel
                            orbitMode = MyPlayerAudioFxDspBridge.orbitMode
                            orbitSpeedHz = MyPlayerAudioFxDspBridge.orbitSpeedHz
                            orbitDepth = MyPlayerAudioFxDspBridge.orbitDepth
                            lowOrbitDepth = MyPlayerAudioFxDspBridge.lowOrbitDepth
                            lowOrbitSpeedHz = MyPlayerAudioFxDspBridge.lowOrbitSpeedHz
                            lowOrbitAngleDeg = MyPlayerAudioFxDspBridge.lowOrbitAngleDeg
                            midOrbitDepth = MyPlayerAudioFxDspBridge.midOrbitDepth
                            midOrbitSpeedHz = MyPlayerAudioFxDspBridge.midOrbitSpeedHz
                            midOrbitAngleDeg = MyPlayerAudioFxDspBridge.midOrbitAngleDeg
                            highOrbitDepth = MyPlayerAudioFxDspBridge.highOrbitDepth
                            highOrbitSpeedHz = MyPlayerAudioFxDspBridge.highOrbitSpeedHz
                            highOrbitAngleDeg = MyPlayerAudioFxDspBridge.highOrbitAngleDeg
                            stereoImagerEnabled = MyPlayerAudioFxDspBridge.stereoImagerEnabled
                            lowWidth = MyPlayerAudioFxDspBridge.lowWidth
                            midWidth = MyPlayerAudioFxDspBridge.midWidth
                            highWidth = MyPlayerAudioFxDspBridge.highWidth
                            lowCrossoverHz = MyPlayerAudioFxDspBridge.lowCrossoverHz
                            highCrossoverHz = MyPlayerAudioFxDspBridge.highCrossoverHz
                            headphoneSurroundPlus = MyPlayerAudioFxDspBridge.headphoneSurroundPlus
                            soundstageWidth = MyPlayerAudioFxDspBridge.soundstageWidth
                            customBands = MyPlayerAudioFxDspBridge.customBands
                            bandsRevision++
                            volumeExponent = MyPlayerAudioFxDspBridge.volumeExponent
                            volumeLimit = MyPlayerAudioFxDspBridge.volumeLimit
                            selectedReverbPreset = MyPlayerReverbPreset.entries.firstOrNull {
                                it.label.equals(myplayerState.reverbPreset, ignoreCase = true)
                            } ?: MyPlayerReverbPreset.ROOM
                            selectedLoudnessPreset = MyPlayerLoudnessPreset.entries.firstOrNull {
                                it.label.equals(MyPlayerAudioFxDspBridge.loudnessPresetName, ignoreCase = true)
                            } ?: MyPlayerLoudnessPreset.PUNCHY
                        },
                        onRelease = { MyPlayerAudioFxDspBridge.releaseFxPreset(fxContext) },
                        onSaveNew = { name -> MyPlayerAudioFxDspBridge.saveFxPreset(fxContext, name) },
                        onRename = { id, name -> MyPlayerAudioFxDspBridge.renameFxPreset(fxContext, id, name) },
                        onDelete = { id -> MyPlayerAudioFxDspBridge.deleteFxPreset(fxContext, id) },
                    )
                    Spacer(Modifier.height(24.dp))

                    // Quick jump to 10-Band Rainbow ISO Equalizer & AutoEQ
                    Surface(
                        onClick = { onOpenEqualizer?.invoke() ?: run { subScreen = AudioFxSubScreen.Equalizer10 } },
                        shape = themeShape(24.dp),
                        color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,
                        border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(1.dp, if (myplayerState.eqEnabled) MyPlayerAccentGreen.copy(alpha = 0.65f) else MyPlayerCardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassIfActive(borderRadius = 24.dp, shape = themeShape(24.dp), elevation = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "10-Band ISO Equalizer & AutoEQ",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MyPlayerTextPrimary
                                )
                                Text(
                                    text = if (myplayerState.eqEnabled) "Active • Graph Editor, 10-Band Sliders & Headphone AutoEQ"
                                    else "Off • Tap to open Rainbow EQ & Headphone AutoEQ",
                                    fontSize = 12.sp,
                                    color = MyPlayerTextSecondary
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Open Equalizer",
                                tint = MyPlayerTextSecondary
                            )
                        }
                    }

                    if (onOpenStemStudio != null) {
                        Spacer(Modifier.height(12.dp))
                        // Quick jump to On-Device AI 4-Stem Studio
                        Surface(
                            onClick = { onOpenStemStudio() },
                            shape = themeShape(24.dp),
                            color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,
                            border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(1.dp, MyPlayerAccentGreen.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassIfActive(borderRadius = 24.dp, shape = themeShape(24.dp), elevation = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "AI 4-Stem Studio (On-Device)",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MyPlayerTextPrimary
                                    )
                                    Text(
                                        text = "Isolate Vocals, Drums, Bass & Background Music offline",
                                        fontSize = 12.sp,
                                        color = MyPlayerTextSecondary
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Open AI 4-Stem Studio",
                                    tint = MyPlayerAccentGreen
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))

                    StageCard(
                        stage = stageState,
                        onToggle = { on -> MyPlayerAudioFxDspBridge.updateStage(fxContext) { it.copy(enabled = on) } },
                        onOpen = { subScreen = AudioFxSubScreen.Stage3D },
                    )
                    Spacer(Modifier.height(14.dp))

                    MyPlayerAudioFxDspBridge.mixerStore?.let { store ->
                        MixerCard(store = store, onOpen = { subScreen = AudioFxSubScreen.MixerRack })
                        Spacer(Modifier.height(14.dp))
                    }

        // ── CARD 0: APPLE MUSIC STYLE EQUAL-POWER CROSSFADE ────────────────
        Surface(
                shape = themeShape(28.dp),
                color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,
                border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(1.dp, if (myplayerState.autoCrossfade || myplayerState.manualCrossfade) MyPlayerAccentGreen.copy(alpha = 0.65f) else MyPlayerCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassIfActive(borderRadius = 28.dp, shape = themeShape(28.dp), elevation = 14.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    CrossfadeWaveformGraphic(labelLeft = "Outgoing Track", labelRight = "Incoming Track")
                    Spacer(Modifier.height(14.dp))
                    MyPlayerSwitchRow(
                        title = "MyPlayer Smooth Crossfade",
                        subtitle = "Zero-dropout dual-deck full-DSP transition with sample-locked clock",
                        checked = myplayerState.autoCrossfade,
                        onCheckedChange = {
                            myplayerState.autoCrossfade = it
                            MyPlayerAudioFxDspBridge.syncFromUiState(myplayerState)
                            myplayerState.saveAudioLabToPrefs()
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                    MyPlayerSwitchRow(
                        title = "Blend Manual Skips",
                        subtitle = "Crossfade smoothly even when manually tapping Next or selecting a song",
                        checked = myplayerState.manualCrossfade,
                        onCheckedChange = {
                            myplayerState.manualCrossfade = it
                            MyPlayerAudioFxDspBridge.syncFromUiState(myplayerState)
                            myplayerState.saveAudioLabToPrefs()
                        }
                    )
                    AnimatedVisibility(visible = myplayerState.autoCrossfade || myplayerState.manualCrossfade) {
                        Column {
                            Spacer(Modifier.height(10.dp))
                            MyPlayerLabeledSlider(
                                label = "Crossfade overlap",
                                valueText = "${myplayerState.crossfadeLengthSec.roundToInt()}s",
                                value = myplayerState.crossfadeLengthSec,
                                valueRange = 1f..12f,
                                onValueChange = {
                                    myplayerState.crossfadeLengthSec = it
                                    MyPlayerAudioFxDspBridge.syncFromUiState(myplayerState)
                                    myplayerState.saveAudioLabToPrefs()
                                }
                            )
                            Spacer(Modifier.height(10.dp))
                            val fxContext = LocalContext.current
                            var selectedCrossmixStyle by remember {
                                mutableStateOf(MyPlayerAudioFxDspBridge.crossmixStyle)
                            }
                            Text(
                                text = "Crossmix Style: ${selectedCrossmixStyle.label}",
                                color = MyPlayerTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                com.myplayer.app.playback.dsp.MyPlayerCrossmixStyle.entries.forEach { styleOption ->
                                    val isSelected = selectedCrossmixStyle == styleOption
                                    Surface(
                                        shape = themeCircleOrSquare(),
                                        color = if (isSelected) MyPlayerAccentGreen.copy(alpha = 0.22f) else MyPlayerSurfaceHigh,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) MyPlayerAccentGreen else MyPlayerCardBorder
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                selectedCrossmixStyle = styleOption
                                                MyPlayerAudioFxDspBridge.crossmixStyle = styleOption
                                                MyPlayerAudioFxDspBridge.saveFineTune(fxContext)
                                            }
                                    ) {
                                        Text(
                                            text = styleOption.label.substringBefore(" "),
                                            color = if (isSelected) MyPlayerAccentGreen else MyPlayerTextPrimary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    MyPlayerSwitchRow(
                        title = "Smooth Pause & Resume Fade",
                        subtitle = "Gently ramp volume when pausing or resuming playback",
                        checked = myplayerState.enablePauseFade,
                        onCheckedChange = {
                            myplayerState.enablePauseFade = it
                            MyPlayerAudioFxDspBridge.syncFromUiState(myplayerState)
                            myplayerState.saveAudioLabToPrefs()
                        }
                    )
                }
            }
        Spacer(Modifier.height(14.dp))

        // ── CARD 1: REVERB (Exact match to screenshot) ───────────────────────
        Surface(



                shape = themeShape(28.dp),



                color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,



                border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),



                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassIfActive(borderRadius = 28.dp, shape = themeShape(28.dp), elevation = 14.dp)



            ) {



                Column(modifier = Modifier.padding(16.dp)) {



                    // Acoustic Reflection Container



                    Box(



                        modifier = Modifier



                            .fillMaxWidth()



                            .height(118.dp)



                            .clip(themeShape(18.dp))



                            .background(if (ThemeState.isLiquidGlassTheme) Color(0x52050A07) else if (ThemeState.isDarkMode) Color(0xFF09090D) else Color(0xFF121318))



                            .border(1.dp, if (ThemeState.isLiquidGlassTheme) Color.White.copy(alpha = 0.16f) else if (ThemeState.isDarkMode) Color(0xFF181820) else Color(0xFF22232B), themeShape(18.dp))



                    ) {



                        MyPlayerReverbPicture(



                            enabled = myplayerState.reverbEnabled,



                            roomSize = myplayerState.reverbRoomSize,



                            damping = myplayerState.reverbDamping,



                            wet = myplayerState.reverbWet,



                            mix = myplayerState.reverbMix



                        )



                    }







                    Spacer(Modifier.height(16.dp))







                    MyPlayerSwitchRow(



                        title = "Reverb",



                        subtitle = "Reverb the music",



                        checked = myplayerState.reverbEnabled,



                        onCheckedChange = { myplayerState.reverbEnabled = it }



                    )







                    AnimatedVisibility(visible = myplayerState.reverbEnabled) {



                        Column {



                            Spacer(Modifier.height(14.dp))



                            // 8 Reverb Presets Row



                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {



                                items(MyPlayerReverbPreset.entries) { preset ->



                                    val selected = selectedReverbPreset == preset



                                    Surface(



                                        shape = themeShape(20.dp),



                                        color = if (selected) MyPlayerTextPrimary else MyPlayerSurfaceHigh,



                                        modifier = Modifier.clickable {



                                            selectedReverbPreset = preset



                                            myplayerState.reverbPreset = preset.label



                                            myplayerState.reverbMix = preset.mix



                                            myplayerState.reverbRoomSize = preset.roomSize



                                            myplayerState.reverbDamping = preset.damping



                                            myplayerState.reverbWet = preset.wet



                                            reverbDry = preset.dry



                                            reverbWidth = preset.width



                                            reverbPreDelayMs = preset.preDelayMs



                                            reverbLowCutHz = preset.lowCutHz



                                            myplayerState.saveAudioLabToPrefs()



                                            MyPlayerAudioFxDspBridge.reverbPresetId = preset.label.lowercase()
                                            MyPlayerAudioFxDspBridge.reverbDry = preset.dry
                                            MyPlayerAudioFxDspBridge.reverbWidth = preset.width
                                            MyPlayerAudioFxDspBridge.reverbPreDelayMs = preset.preDelayMs
                                            MyPlayerAudioFxDspBridge.reverbLowCutHz = preset.lowCutHz
                                            MyPlayerAudioFxDspBridge.syncFromUiState(myplayerState, selectedLoudnessPreset)
                                            MyPlayerAudioFxDspBridge.saveFineTune(fxContext)



                                        }



                                    ) {



                                        Text(



                                            text = preset.label,



                                            fontSize = 13.sp,



                                            fontWeight = FontWeight.Bold,



                                            color = if (selected) MyPlayerBlack else MyPlayerTextPrimary,



                                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)



                                        )



                                    }



                                }



                            }







                            Spacer(Modifier.height(16.dp))







                            MyPlayerLabeledSlider(



                                label = "Mix",



                                valueText = "${(myplayerState.reverbMix * 100).roundToInt()}%",



                                value = myplayerState.reverbMix,



                                onValueChange = { myplayerState.reverbMix = it }



                            )



                            MyPlayerLabeledSlider(



                                label = "Room size",



                                valueText = "${(myplayerState.reverbRoomSize * 100).roundToInt()}%",



                                value = myplayerState.reverbRoomSize,



                                onValueChange = { myplayerState.reverbRoomSize = it }



                            )



                            MyPlayerLabeledSlider(



                                label = "Damping",



                                valueText = "${(myplayerState.reverbDamping * 100).roundToInt()}%",



                                value = myplayerState.reverbDamping,



                                onValueChange = { myplayerState.reverbDamping = it }



                            )



                            MyPlayerLabeledSlider(



                                label = "Wet",



                                valueText = "${(myplayerState.reverbWet * 100).roundToInt()}%",



                                value = myplayerState.reverbWet,



                                onValueChange = { myplayerState.reverbWet = it }



                            )







                            Spacer(Modifier.height(8.dp))



                            Text("FINE TUNE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MyPlayerTextSecondary)



                            Spacer(Modifier.height(8.dp))







                            MyPlayerLabeledSlider(



                                label = "Dry",



                                valueText = "${(reverbDry * 100).roundToInt()}%",



                                value = reverbDry,



                                onValueChange = { reverbDry = it }



                            )



                            MyPlayerLabeledSlider(



                                label = "Width",



                                valueText = "${(reverbWidth * 100).roundToInt()}%",



                                value = reverbWidth,



                                onValueChange = { reverbWidth = it }



                            )



                            MyPlayerLabeledSlider(



                                label = "Pre-delay",



                                valueText = "${reverbPreDelayMs.roundToInt()} ms",



                                value = reverbPreDelayMs,



                                valueRange = 0f..100f,



                                onValueChange = { reverbPreDelayMs = it }



                            )



                            MyPlayerLabeledSlider(



                                label = "Low cut",



                                valueText = "${reverbLowCutHz.roundToInt()} Hz",



                                value = reverbLowCutHz,



                                valueRange = 20f..500f,



                                onValueChange = { reverbLowCutHz = it }
                            )
                        }
                    }
                }
            }
        Spacer(Modifier.height(14.dp))

        // ── CARD 1B: UNIFIED 8D / 16D SPATIAL ORBIT & 3-BAND STEREO IMAGER ────
        Surface(
            shape = themeShape(28.dp),
            color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,
            border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(
                1.dp,
                if (orbitMode != com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.OFF || stereoImagerEnabled || headphoneSurroundPlus) {
                    MyPlayerAccentGreen.copy(alpha = 0.65f)
                } else {
                    MyPlayerCardBorder
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassIfActive(borderRadius = 28.dp, shape = themeShape(28.dp), elevation = 14.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "8D / 16D / 5-Band Split & Soundstage",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MyPlayerTextPrimary
                        )
                        Text(
                            text = when (orbitMode) {
                                com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.MODE_8D ->
                                    "Full-mix 360° binaural orbit around your head (use headphones)"
                                com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.MODE_16D ->
                                    "Bass anchored deep, Vocals orbiting clockwise, Highs counter-orbiting"
                                com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.MODE_5BAND_SPLIT ->
                                    "Custom unlimited frequency bands (type any Min–Max Hz) with independent rotation & width"
                                else ->
                                    "Rotating 8D/16D/5-Band Split orbit + wide out-of-head soundstage"
                            },
                            fontSize = 12.sp,
                            color = MyPlayerTextSecondary
                        )
                    }
                    IconButton(
                        onClick = {
                            orbitMode = com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.OFF
                            orbitSpeedHz = 0.12f
                            orbitDepth = 0.85f
                            lowOrbitDepth = 0.22f
                            lowOrbitSpeedHz = 0.06f
                            lowOrbitAngleDeg = 0f
                            midOrbitDepth = 0.85f
                            midOrbitSpeedHz = 0.12f
                            midOrbitAngleDeg = 0f
                            highOrbitDepth = 0.85f
                            highOrbitSpeedHz = -0.16f
                            highOrbitAngleDeg = 120f
                            eightDEnabled = false
                            eightDRotationSpeedHz = 0.12f
                            eightDDepth = 0.85f
                            eightDReverbLevel = 0.4f
                            stereoImagerEnabled = false
                            headphoneSurroundPlus = false
                            soundstageWidth = 1.0f
                            customBands = com.myplayer.app.myplayerfx.audio.CustomSpatialBand.DEFAULT_5_BANDS
                            bandsRevision++
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset 8D / 16D settings",
                            tint = MyPlayerTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Live animated orbit radar (drives from unified orbitMode/orbitSpeedHz/orbitDepth)
                val indicatorSpeed = when (orbitMode) {
                    com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.MODE_8D -> orbitSpeedHz
                    com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.MODE_16D ->
                        kotlin.math.abs(midOrbitSpeedHz).coerceAtLeast(kotlin.math.abs(highOrbitSpeedHz))
                    com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.MODE_5BAND_SPLIT ->
                        customBands.firstOrNull { it.rotateEnabled }?.let { kotlin.math.abs(it.speedHz) } ?: 0f
                    com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.OFF -> 0f
                }
                val indicatorDepth = when (orbitMode) {
                    com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.MODE_8D -> orbitDepth
                    com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.MODE_16D ->
                        maxOf(midOrbitDepth, highOrbitDepth)
                    com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.MODE_5BAND_SPLIT ->
                        customBands.maxOfOrNull { if (it.rotateEnabled) it.depth else 0f } ?: 0f
                    com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.OFF -> 0f
                }
                com.myplayer.app.ui.myplayer.audiolab.OrbitIndicator(
                    enabled = orbitMode != com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.OFF,
                    rotationSpeedHz = indicatorSpeed,
                    depth = indicatorDepth
                )

                Spacer(Modifier.height(10.dp))

                // Mode Selector Pills: Off | 8D Audio | 16D Split | 5-Band Split
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.entries.forEach { mode ->
                        val selected = orbitMode == mode
                        Surface(
                            shape = themeShape(20.dp),
                            color = when {
                                selected && ThemeState.isCrimsonTheme -> CrimsonHeroRed
                                selected -> MyPlayerTextPrimary
                                else -> MyPlayerSurfaceHigh
                            },
                            border = if (ThemeState.isCrimsonTheme) BorderStroke(2.dp, CrimsonDayInk) else null,
                            modifier = Modifier
                                .brutalistShadow(offsetX = 2.dp, offsetY = 2.dp)
                                .clickable {
                                    orbitMode = mode
                                    eightDEnabled = mode != com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.OFF
                                }
                        ) {
                            Text(
                                text = mode.label,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    selected && ThemeState.isCrimsonTheme -> Color.White
                                    selected -> if (ThemeState.isDarkMode) Color.Black else Color.White
                                    else -> MyPlayerTextPrimary
                                },
                                modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = orbitMode != com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.OFF) {
                    @Composable
                    fun fxManualNumericField(
                        label: String,
                        value: Float,
                        allowNegative: Boolean,
                        formatValue: (Float) -> String,
                        parseAndCommit: (Float) -> Float,
                        modifier: Modifier = Modifier,
                        minValidForLiveCommit: Float? = null,
                    ) {
                        var focused by remember { mutableStateOf(false) }
                        var text by remember { mutableStateOf(formatValue(value)) }
                        LaunchedEffect(value, focused) {
                            if (!focused) {
                                text = formatValue(value)
                            }
                        }
                        fun commit(normalize: Boolean) {
                            val parsed = text.toFloatOrNull()
                            val nextVal = if (parsed != null) parseAndCommit(parsed) else value
                            if (normalize) {
                                text = formatValue(nextVal)
                            }
                        }
                        OutlinedTextField(
                            value = text,
                            onValueChange = { raw ->
                                val cleaned = if (allowNegative) {
                                    raw.filterIndexed { i, c -> c.isDigit() || c == '.' || (c == '-' && i == 0) }.take(6)
                                } else {
                                    raw.filter { it.isDigit() || it == '.' }.take(7)
                                }
                                text = cleaned
                                val parsed = cleaned.toFloatOrNull()
                                if (parsed != null && (minValidForLiveCommit == null || parsed >= minValidForLiveCommit)) {
                                    parseAndCommit(parsed)
                                }
                            },
                            label = { Text(label, fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { commit(normalize = true) }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = MyPlayerTextPrimary,
                                unfocusedTextColor = MyPlayerTextPrimary,
                                focusedBorderColor = MyPlayerAccentGreen,
                                unfocusedBorderColor = MyPlayerCardBorder,
                                focusedLabelColor = MyPlayerAccentGreen,
                                unfocusedLabelColor = MyPlayerTextSecondary
                            ),
                            modifier = modifier.onFocusChanged { st ->
                                val wasFocused = focused
                                focused = st.isFocused
                                if (wasFocused && !st.isFocused) {
                                    commit(normalize = true)
                                }
                            }
                        )
                    }

                    Column {
                        Spacer(Modifier.height(12.dp))
                        // Quick Orbit Intensity Presets (Chill / Balanced / Extreme)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                Triple("Chill", 0.08f, 0.45f to 0.2f),
                                Triple("Balanced", 0.15f, 0.85f to 0.4f),
                                Triple("Extreme", 0.35f, 1.0f to 0.85f)
                            ).forEach { (label, spd, depthRev) ->
                                val (d, rev) = depthRev
                                val active = kotlin.math.abs(orbitSpeedHz - spd) < 0.01f && kotlin.math.abs(orbitDepth - d) < 0.02f
                                Surface(
                                    shape = themeShape(16.dp),
                                    color = if (active) MyPlayerAccentGreen else MyPlayerSurfaceHigh,
                                    modifier = Modifier.clickable {
                                        val prevSpd = orbitSpeedHz.coerceAtLeast(0.04f)
                                        orbitSpeedHz = spd
                                        orbitDepth = d
                                        eightDRotationSpeedHz = spd
                                        eightDDepth = d
                                        eightDReverbLevel = rev
                                        when (orbitMode) {
                                            com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.MODE_16D -> {
                                                when (label) {
                                                    "Chill" -> {
                                                        lowOrbitDepth = 0.14f; lowOrbitSpeedHz = 0.04f
                                                        midOrbitDepth = 0.45f; midOrbitSpeedHz = 0.08f
                                                        highOrbitDepth = 0.48f; highOrbitSpeedHz = -0.10f
                                                    }
                                                    "Balanced" -> {
                                                        lowOrbitDepth = 0.22f; lowOrbitSpeedHz = 0.06f
                                                        midOrbitDepth = 0.85f; midOrbitSpeedHz = 0.15f
                                                        highOrbitDepth = 0.85f; highOrbitSpeedHz = -0.18f
                                                    }
                                                    else -> {
                                                        lowOrbitDepth = 0.35f; lowOrbitSpeedHz = 0.14f
                                                        midOrbitDepth = 1.0f; midOrbitSpeedHz = 0.35f
                                                        highOrbitDepth = 1.0f; highOrbitSpeedHz = -0.40f
                                                    }
                                                }
                                            }
                                            com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.MODE_5BAND_SPLIT -> {
                                                customBands = customBands.map { b ->
                                                    val sign = if (b.speedHz < 0f) -1f else 1f
                                                    val rel = (kotlin.math.abs(b.speedHz) / prevSpd).coerceIn(0.4f, 2.0f)
                                                    b.copy(
                                                        depth = d,
                                                        speedHz = (sign * spd * rel).coerceIn(-2.0f, 2.0f)
                                                    )
                                                }
                                                bandsRevision++
                                            }
                                            else -> Unit
                                        }
                                    }
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (active) (if (ThemeState.isCrimsonTheme) Color.White else Color.Black) else MyPlayerTextPrimary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        if (orbitMode == com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.MODE_8D) {
                            MyPlayerLabeledSlider(
                                label = "Rotation Speed",
                                valueText = "${"%.2f".format(orbitSpeedHz)} Hz",
                                value = orbitSpeedHz.coerceIn(0.04f, 1.00f),
                                valueRange = 0.04f..1.00f,
                                onValueChange = {
                                    orbitSpeedHz = it
                                    eightDRotationSpeedHz = it
                                }
                            )
                            fxManualNumericField(
                                label = "Speed Hz (0.01–2.00)",
                                value = orbitSpeedHz,
                                allowNegative = false,
                                formatValue = { "%.2f".format(it) },
                                parseAndCommit = { parsed ->
                                    val c = parsed.coerceIn(0.01f, 2.0f)
                                    orbitSpeedHz = c
                                    eightDRotationSpeedHz = c
                                    c
                                },
                                minValidForLiveCommit = 0.01f,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                            )
                            MyPlayerLabeledSlider(
                                label = "3D Orbit Depth",
                                valueText = "${(orbitDepth * 100).roundToInt()}%",
                                value = orbitDepth,
                                valueRange = 0f..1f,
                                onValueChange = {
                                    orbitDepth = it
                                    eightDDepth = it
                                }
                            )
                        }
                        val reverbRoomLabel = when {
                            eightDReverbLevel < 0.4f -> "Small"
                            eightDReverbLevel < 0.75f -> "Medium"
                            else -> "Large"
                        }
                        MyPlayerLabeledSlider(
                            label = "8D Room Reverb",
                            valueText = "${(eightDReverbLevel * 100).roundToInt()}% · $reverbRoomLabel",
                            value = eightDReverbLevel,
                            valueRange = 0f..1f,
                            onValueChange = { eightDReverbLevel = it }
                        )

                        if (orbitMode == com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.MODE_16D) {
                            Spacer(Modifier.height(12.dp))
                            HorizontalDivider(color = MyPlayerCardBorder)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "16D Per-Frequency Depth, Rotation & Angle",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MyPlayerTextPrimary
                            )
                            Spacer(Modifier.height(8.dp))

                            @Composable
                            fun bandOrbitSection(
                                title: String,
                                bandDepth: Float,
                                onDepthChange: (Float) -> Unit,
                                bandSpeed: Float,
                                onSpeedChange: (Float) -> Unit,
                                bandAngle: Float,
                                onAngleChange: (Float) -> Unit
                            ) {
                                Surface(
                                    shape = themeShape(16.dp),
                                    color = MyPlayerSurfaceHigh.copy(alpha = 0.55f),
                                    border = BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = title,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MyPlayerAccentGreen
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        MyPlayerLabeledSlider(
                                            label = "Depth",
                                            valueText = "${(bandDepth * 100).roundToInt()}%",
                                            value = bandDepth,
                                            valueRange = 0f..1f,
                                            onValueChange = onDepthChange
                                        )
                                        val dirLabel = when {
                                            bandSpeed > 0.01f -> "CW"
                                            bandSpeed < -0.01f -> "CCW"
                                            else -> "Fixed"
                                        }
                                        MyPlayerLabeledSlider(
                                            label = "Rotation Speed",
                                            valueText = "${"%.2f".format(bandSpeed)} Hz ($dirLabel)",
                                            value = bandSpeed.coerceIn(-0.40f, 0.40f),
                                            valueRange = -0.40f..0.40f,
                                            onValueChange = onSpeedChange
                                        )
                                        fxManualNumericField(
                                            label = "Speed Hz (-2.0 to 2.0)",
                                            value = bandSpeed,
                                            allowNegative = true,
                                            formatValue = { "%.2f".format(it) },
                                            parseAndCommit = { parsed ->
                                                val c = parsed.coerceIn(-2.0f, 2.0f)
                                                onSpeedChange(c)
                                                c
                                            },
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                        )
                                        MyPlayerLabeledSlider(
                                            label = "Angle Position",
                                            valueText = "${bandAngle.roundToInt()}°",
                                            value = bandAngle,
                                            valueRange = -180f..180f,
                                            onValueChange = onAngleChange
                                        )
                                    }
                                }
                            }

                            bandOrbitSection(
                                title = "Low Frequency (Bass)",
                                bandDepth = lowOrbitDepth,
                                onDepthChange = { lowOrbitDepth = it },
                                bandSpeed = lowOrbitSpeedHz,
                                onSpeedChange = { lowOrbitSpeedHz = it },
                                bandAngle = lowOrbitAngleDeg,
                                onAngleChange = { lowOrbitAngleDeg = it }
                            )
                            bandOrbitSection(
                                title = "Mid Frequency (Vocals)",
                                bandDepth = midOrbitDepth,
                                onDepthChange = { midOrbitDepth = it },
                                bandSpeed = midOrbitSpeedHz,
                                onSpeedChange = { midOrbitSpeedHz = it },
                                bandAngle = midOrbitAngleDeg,
                                onAngleChange = { midOrbitAngleDeg = it }
                            )
                            bandOrbitSection(
                                title = "High Frequency (Treble)",
                                bandDepth = highOrbitDepth,
                                onDepthChange = { highOrbitDepth = it },
                                bandSpeed = highOrbitSpeedHz,
                                onSpeedChange = { highOrbitSpeedHz = it },
                                bandAngle = highOrbitAngleDeg,
                                onAngleChange = { highOrbitAngleDeg = it }
                            )

                            Spacer(Modifier.height(8.dp))
                            MyPlayerLabeledSlider(
                                label = "Low Crossover",
                                valueText = "${lowCrossoverHz.roundToInt()} Hz",
                                value = lowCrossoverHz.coerceIn(40f, 1000f),
                                valueRange = 40f..1000f,
                                onValueChange = { lowCrossoverHz = it }
                            )
                            MyPlayerLabeledSlider(
                                label = "High Crossover",
                                valueText = "${highCrossoverHz.roundToInt()} Hz",
                                value = highCrossoverHz.coerceIn(800f, 16000f),
                                valueRange = 800f..16000f,
                                onValueChange = { highCrossoverHz = it }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                fxManualNumericField(
                                    label = "Low Xover Hz (40–1000)",
                                    value = lowCrossoverHz,
                                    allowNegative = false,
                                    formatValue = { it.roundToInt().toString() },
                                    parseAndCommit = { parsed ->
                                        val c = parsed.coerceIn(40f, 1000f)
                                        lowCrossoverHz = c
                                        c
                                    },
                                    minValidForLiveCommit = 40f,
                                    modifier = Modifier.weight(1f)
                                )
                                fxManualNumericField(
                                    label = "High Xover Hz (800–16000)",
                                    value = highCrossoverHz,
                                    allowNegative = false,
                                    formatValue = { it.roundToInt().toString() },
                                    parseAndCommit = { parsed ->
                                        val c = parsed.coerceIn(800f, 16000f)
                                        highCrossoverHz = c
                                        c
                                    },
                                    minValidForLiveCommit = 800f,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        if (orbitMode == com.myplayer.app.myplayerfx.audio.SpatialOrbitMode.MODE_5BAND_SPLIT) {
                            Spacer(Modifier.height(12.dp))
                            HorizontalDivider(color = MyPlayerCardBorder)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Unlimited Custom Frequency Band Split",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MyPlayerTextPrimary
                            )
                            Text(
                                text = "Type ANY Min Hz and Max Hz (e.g. 200–400, 400–800, 1600–3200, 6400–12800 or anything up to 20kHz+). Add up to 12 bands.",
                                fontSize = 11.sp,
                                color = MyPlayerTextSecondary
                            )
                            Spacer(Modifier.height(10.dp))

                            // Quick Presets + Add Band button
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = themeShape(14.dp),
                                    color = MyPlayerAccentGreen,
                                    border = if (ThemeState.isCrimsonTheme) BorderStroke(2.dp, CrimsonDayInk) else null,
                                    modifier = Modifier
                                        .brutalistShadow(offsetX = 2.dp, offsetY = 2.dp)
                                        .clickable {
                                            if (customBands.size < com.myplayer.app.myplayerfx.audio.CustomSpatialBand.MAX_BANDS) {
                                                val lastMax = customBands.lastOrNull()?.maxHz ?: 200f
                                                val nextMin = lastMax.coerceAtMost(18000f)
                                                val nextMax = (nextMin * 2f).coerceAtMost(20000f).coerceAtLeast(nextMin + 100f)
                                                val idx = customBands.size
                                                val sign = if (idx % 2 == 0) 1f else -1f
                                                customBands = customBands + com.myplayer.app.myplayerfx.audio.CustomSpatialBand(
                                                    minHz = nextMin,
                                                    maxHz = nextMax,
                                                    rotateEnabled = true,
                                                    width = 1.50f,
                                                    depth = 0.85f,
                                                    speedHz = sign * (0.08f + (idx % 5) * 0.04f),
                                                    angleDeg = ((idx * 60) % 360 - 180).toFloat()
                                                )
                                            }
                                        }
                                ) {
                                    Text(
                                        text = "+ Add Band (${customBands.size}/${com.myplayer.app.myplayerfx.audio.CustomSpatialBand.MAX_BANDS})",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (ThemeState.isCrimsonTheme) Color.White else Color.Black,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                                Surface(
                                    shape = themeShape(14.dp),
                                    color = MyPlayerSurfaceHigh,
                                    border = BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),
                                    modifier = Modifier
                                        .brutalistShadow(offsetX = 2.dp, offsetY = 2.dp)
                                        .clickable {
                                            customBands = com.myplayer.app.myplayerfx.audio.CustomSpatialBand.PRO_OCTAVE_6_BANDS
                                            bandsRevision++
                                        }
                                ) {
                                    Text(
                                        text = "Octave 6-Band (200–12.8k)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MyPlayerTextPrimary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                                Surface(
                                    shape = themeShape(14.dp),
                                    color = MyPlayerSurfaceHigh,
                                    border = BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),
                                    modifier = Modifier
                                        .brutalistShadow(offsetX = 2.dp, offsetY = 2.dp)
                                        .clickable {
                                            customBands = com.myplayer.app.myplayerfx.audio.CustomSpatialBand.DEFAULT_5_BANDS
                                            bandsRevision++
                                        }
                                ) {
                                    Text(
                                        text = "Classic 5-Band",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MyPlayerTextPrimary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            customBands.forEachIndexed { idx, band ->
                                key(idx, customBands.size, bandsRevision) {
                                    var minFocused by remember { mutableStateOf(false) }
                                    var maxFocused by remember { mutableStateOf(false) }
                                    var minText by remember(idx, customBands.size, bandsRevision) {
                                        mutableStateOf(band.minHz.roundToInt().toString())
                                    }
                                    var maxText by remember(idx, customBands.size, bandsRevision) {
                                        mutableStateOf(band.maxHz.roundToInt().toString())
                                    }

                                    fun updateBand(updated: com.myplayer.app.myplayerfx.audio.CustomSpatialBand) {
                                        if (idx in customBands.indices) {
                                            customBands = customBands.toMutableList().also { it[idx] = updated }
                                        }
                                    }

                                    fun commitMinMax(newMinRaw: String, newMaxRaw: String, normalizeTexts: Boolean = false) {
                                        val pMin = newMinRaw.toFloatOrNull()
                                        val pMax = newMaxRaw.toFloatOrNull()
                                        val effA = (pMin?.takeIf { it >= 1f } ?: band.minHz).coerceIn(10f, 96000f)
                                        val effB = (pMax?.takeIf { it >= 1f } ?: band.maxHz).coerceIn(10f, 96000f)
                                        val lo = minOf(effA, effB).coerceIn(10f, 95980f)
                                        val hi = maxOf(effA, effB).coerceIn(lo + 15f, 96000f)
                                        updateBand(band.copy(minHz = lo, maxHz = hi))
                                        if (normalizeTexts) {
                                            minText = lo.roundToInt().toString()
                                            maxText = hi.roundToInt().toString()
                                        }
                                    }

                                    Surface(
                                        shape = themeShape(16.dp),
                                        color = MyPlayerSurfaceHigh.copy(alpha = 0.65f),
                                        border = BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 5.dp)
                                            .brutalistShadow(offsetX = 2.dp, offsetY = 2.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Band ${idx + 1} · ${band.minHz.roundToInt()} – ${band.maxHz.roundToInt()} Hz",
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = MyPlayerAccentGreen,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Surface(
                                                        shape = themeShape(12.dp),
                                                        color = if (band.rotateEnabled) MyPlayerAccentGreen else MyPlayerSurface,
                                                        border = if (ThemeState.isCrimsonTheme) BorderStroke(1.5.dp, CrimsonDayInk) else BorderStroke(1.dp, MyPlayerCardBorder),
                                                        modifier = Modifier.clickable {
                                                            updateBand(band.copy(rotateEnabled = !band.rotateEnabled))
                                                        }
                                                    ) {
                                                        Text(
                                                            text = if (band.rotateEnabled) "Rotate ON" else "Static",
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (band.rotateEnabled) (if (ThemeState.isCrimsonTheme) Color.White else Color.Black) else MyPlayerTextSecondary,
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                    if (customBands.size > 1) {
                                                        IconButton(
                                                            onClick = {
                                                                customBands = customBands.toMutableList().also { it.removeAt(idx) }
                                                                bandsRevision++
                                                            },
                                                            modifier = Modifier.size(28.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Close,
                                                                contentDescription = "Remove band",
                                                                tint = MyPlayerTextSecondary,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            Spacer(Modifier.height(8.dp))

                                            // Free numeric Min Hz & Max Hz inputs (no arbitrary limit!)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                OutlinedTextField(
                                                    value = minText,
                                                    onValueChange = { raw ->
                                                        val cleaned = raw.filter { it.isDigit() || it == '.' }.take(7)
                                                        minText = cleaned
                                                        if (cleaned.toFloatOrNull()?.let { it >= 10f } == true) {
                                                            commitMinMax(cleaned, maxText, normalizeTexts = false)
                                                        }
                                                    },
                                                    label = { Text("Min Hz", fontSize = 11.sp) },
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(
                                                        keyboardType = KeyboardType.Number,
                                                        imeAction = ImeAction.Done
                                                    ),
                                                    keyboardActions = KeyboardActions(onDone = {
                                                        commitMinMax(minText, maxText, normalizeTexts = true)
                                                    }),
                                                    colors = OutlinedTextFieldDefaults.colors(
                                                        focusedTextColor = MyPlayerTextPrimary,
                                                        unfocusedTextColor = MyPlayerTextPrimary,
                                                        focusedBorderColor = MyPlayerAccentGreen,
                                                        unfocusedBorderColor = MyPlayerCardBorder,
                                                        focusedLabelColor = MyPlayerAccentGreen,
                                                        unfocusedLabelColor = MyPlayerTextSecondary
                                                    ),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .onFocusChanged { st ->
                                                            val wasFocused = minFocused
                                                            minFocused = st.isFocused
                                                            if (wasFocused && !st.isFocused) {
                                                                commitMinMax(minText, maxText, normalizeTexts = true)
                                                            }
                                                        }
                                                )
                                                Text(
                                                    text = "to",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MyPlayerTextSecondary
                                                )
                                                OutlinedTextField(
                                                    value = maxText,
                                                    onValueChange = { raw ->
                                                        val cleaned = raw.filter { it.isDigit() || it == '.' }.take(7)
                                                        maxText = cleaned
                                                        if (cleaned.toFloatOrNull()?.let { it >= 10f } == true) {
                                                            commitMinMax(minText, cleaned, normalizeTexts = false)
                                                        }
                                                    },
                                                    label = { Text("Max Hz", fontSize = 11.sp) },
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(
                                                        keyboardType = KeyboardType.Number,
                                                        imeAction = ImeAction.Done
                                                    ),
                                                    keyboardActions = KeyboardActions(onDone = {
                                                        commitMinMax(minText, maxText, normalizeTexts = true)
                                                    }),
                                                    colors = OutlinedTextFieldDefaults.colors(
                                                        focusedTextColor = MyPlayerTextPrimary,
                                                        unfocusedTextColor = MyPlayerTextPrimary,
                                                        focusedBorderColor = MyPlayerAccentGreen,
                                                        unfocusedBorderColor = MyPlayerCardBorder,
                                                        focusedLabelColor = MyPlayerAccentGreen,
                                                        unfocusedLabelColor = MyPlayerTextSecondary
                                                    ),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .onFocusChanged { st ->
                                                            val wasFocused = maxFocused
                                                            maxFocused = st.isFocused
                                                            if (wasFocused && !st.isFocused) {
                                                                commitMinMax(minText, maxText, normalizeTexts = true)
                                                            }
                                                        }
                                                )
                                            }

                                            Spacer(Modifier.height(8.dp))
                                            MyPlayerLabeledSlider(
                                                label = "Band Stereo Width",
                                                valueText = "${(band.width * 100).roundToInt()}%",
                                                value = band.width,
                                                valueRange = 0f..2.5f,
                                                onValueChange = { updateBand(band.copy(width = it)) }
                                            )
                                            if (band.rotateEnabled) {
                                                MyPlayerLabeledSlider(
                                                    label = "Orbit Depth",
                                                    valueText = "${(band.depth * 100).roundToInt()}%",
                                                    value = band.depth,
                                                    valueRange = 0f..1f,
                                                    onValueChange = { updateBand(band.copy(depth = it)) }
                                                )
                                                val dir = when {
                                                    band.speedHz > 0.01f -> "CW"
                                                    band.speedHz < -0.01f -> "CCW"
                                                    else -> "Fixed"
                                                }
                                                MyPlayerLabeledSlider(
                                                    label = "Rotation Speed",
                                                    valueText = "${"%.2f".format(band.speedHz)} Hz ($dir)",
                                                    value = band.speedHz.coerceIn(-0.45f, 0.45f),
                                                    valueRange = -0.45f..0.45f,
                                                    onValueChange = { updateBand(band.copy(speedHz = it)) }
                                                )
                                                fxManualNumericField(
                                                    label = "Speed Hz (-2.0 to 2.0)",
                                                    value = band.speedHz,
                                                    allowNegative = true,
                                                    formatValue = { "%.2f".format(it) },
                                                    parseAndCommit = { parsed ->
                                                        val c = parsed.coerceIn(-2.0f, 2.0f)
                                                        updateBand(band.copy(speedHz = c))
                                                        c
                                                    },
                                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                                )
                                                MyPlayerLabeledSlider(
                                                    label = "Start Angle",
                                                    valueText = "${band.angleDeg.roundToInt()}°",
                                                    value = band.angleDeg,
                                                    valueRange = -180f..180f,
                                                    onValueChange = { updateBand(band.copy(angleDeg = it)) }
                                                )
                                            } else {
                                                MyPlayerLabeledSlider(
                                                    label = "Placement Depth",
                                                    valueText = "${(band.depth * 100).roundToInt()}%",
                                                    value = band.depth,
                                                    valueRange = 0f..1f,
                                                    onValueChange = { updateBand(band.copy(depth = it)) }
                                                )
                                                MyPlayerLabeledSlider(
                                                    label = "Static Angle (-90° L · 0° C · +90° R)",
                                                    valueText = "${band.angleDeg.roundToInt()}°",
                                                    value = band.angleDeg,
                                                    valueRange = -180f..180f,
                                                    onValueChange = { updateBand(band.copy(angleDeg = it)) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = MyPlayerCardBorder)
                Spacer(Modifier.height(14.dp))

                // 3-Band Stereo Imager Toggle (Low / Mid / High Width + Crossovers)
                MyPlayerSwitchRow(
                    title = "Stereo Imager (3-Band Split)",
                    subtitle = "Split Low (Bass), Mid (Voice) & High (Treble) stereo width independently",
                    checked = stereoImagerEnabled,
                    onCheckedChange = { stereoImagerEnabled = it }
                )

                AnimatedVisibility(visible = stereoImagerEnabled) {
                    Column {
                        Spacer(Modifier.height(12.dp))
                        MyPlayerLabeledSlider(
                            label = "Low Width (Bass)",
                            valueText = "${(lowWidth * 100).roundToInt()}%",
                            value = lowWidth,
                            valueRange = 0f..2f,
                            onValueChange = { lowWidth = it }
                        )
                        MyPlayerLabeledSlider(
                            label = "Mid Width (Vocals)",
                            valueText = "${(midWidth * 100).roundToInt()}%",
                            value = midWidth,
                            valueRange = 0f..2f,
                            onValueChange = { midWidth = it }
                        )
                        MyPlayerLabeledSlider(
                            label = "High Width (Treble)",
                            valueText = "${(highWidth * 100).roundToInt()}%",
                            value = highWidth,
                            valueRange = 0f..2f,
                            onValueChange = { highWidth = it }
                        )
                        MyPlayerLabeledSlider(
                            label = "Low Crossover",
                            valueText = "${lowCrossoverHz.roundToInt()} Hz",
                            value = lowCrossoverHz.coerceIn(40f, 1000f),
                            valueRange = 40f..1000f,
                            onValueChange = { lowCrossoverHz = it }
                        )
                        MyPlayerLabeledSlider(
                            label = "High Crossover",
                            valueText = "${highCrossoverHz.roundToInt()} Hz",
                            value = highCrossoverHz.coerceIn(800f, 16000f),
                            valueRange = 800f..16000f,
                            onValueChange = { highCrossoverHz = it }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MyPlayerCardBorder)
                Spacer(Modifier.height(12.dp))

                // Master Soundstage Widener (Mid/Side + Haas Out-of-Head Stage)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Soundstage Widener",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MyPlayerTextPrimary
                    )
                    Text(
                        text = "Expands stereo width & out-of-head binaural depth across all bands",
                        fontSize = 12.sp,
                        color = MyPlayerTextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "Normal" to 1.0f,
                            "Wide" to 1.50f,
                            "Concert" to 1.85f,
                            "Ultra Wide" to 2.20f
                        ).forEach { (label, wVal) ->
                            val active = kotlin.math.abs(soundstageWidth - wVal) < 0.04f
                            Surface(
                                shape = themeShape(14.dp),
                                color = if (active) MyPlayerAccentGreen else MyPlayerSurfaceHigh,
                                border = if (ThemeState.isCrimsonTheme) BorderStroke(2.dp, CrimsonDayInk) else null,
                                modifier = Modifier
                                    .brutalistShadow(offsetX = 2.dp, offsetY = 2.dp)
                                    .clickable { soundstageWidth = wVal }
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) (if (ThemeState.isCrimsonTheme) Color.White else Color.Black) else MyPlayerTextPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    MyPlayerLabeledSlider(
                        label = "Soundstage Width",
                        valueText = "${(soundstageWidth * 100).roundToInt()}%",
                        value = soundstageWidth,
                        valueRange = 1.0f..2.2f,
                        onValueChange = { soundstageWidth = it }
                    )
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MyPlayerCardBorder)
                Spacer(Modifier.height(10.dp))

                // Headphone Surround+ Toggle
                MyPlayerSwitchRow(
                    title = "Headphone Surround+",
                    subtitle = "Adds binaural early-reflection widening for an expansive out-of-head soundstage",
                    checked = headphoneSurroundPlus,
                    onCheckedChange = { headphoneSurroundPlus = it }
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        // ── CARD 2: LOUDNESS & REPLAYGAIN (Exact match to screenshot) ─────────
        Surface(



                shape = themeShape(28.dp),



                color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,



                border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),



                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassIfActive(borderRadius = 28.dp, shape = themeShape(28.dp), elevation = 14.dp)



            ) {



                Column(modifier = Modifier.padding(16.dp)) {



                    // Twin-Envelope Waveform Compression Visualizer



                    Box(



                        modifier = Modifier



                            .fillMaxWidth()



                            .height(116.dp)



                            .clip(themeShape(18.dp))



                            .background(if (ThemeState.isLiquidGlassTheme) Color(0x52050A07) else if (ThemeState.isDarkMode) Color(0xFF09090D) else Color(0xFF121318))



                            .border(1.dp, if (ThemeState.isLiquidGlassTheme) Color.White.copy(alpha = 0.16f) else if (ThemeState.isDarkMode) Color(0xFF181820) else Color(0xFF22232B), themeShape(18.dp))



                    ) {



                        MyPlayerLoudnessPicture(



                            enabled = myplayerState.loudnessEnabled,



                            boostDb = loudnessBoostDb,



                            compression = loudnessCompression



                        )



                    }







                    Spacer(Modifier.height(16.dp))







                    MyPlayerSwitchRow(



                        title = "Loudness",



                        subtitle = "Louder and fuller, never clipping",



                        checked = myplayerState.loudnessEnabled,



                        onCheckedChange = { myplayerState.loudnessEnabled = it }



                    )







                    AnimatedVisibility(visible = myplayerState.loudnessEnabled) {



                        Column {



                            Spacer(Modifier.height(14.dp))



                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {



                                MyPlayerLoudnessPreset.entries.forEach { preset ->



                                    val active = selectedLoudnessPreset == preset



                                    Surface(



                                        shape = themeShape(20.dp),



                                        color = if (active) MyPlayerTextPrimary else MyPlayerSurfaceHigh,



                                        modifier = Modifier.clickable {



                                            selectedLoudnessPreset = preset



                                            loudnessBoostDb = preset.boostDb



                                            loudnessCompression = preset.compression



                                            MyPlayerAudioFxDspBridge.loudnessPresetName = preset.label
                                            MyPlayerAudioFxDspBridge.loudnessBoostDb = preset.boostDb
                                            MyPlayerAudioFxDspBridge.loudnessCompression = preset.compression
                                            MyPlayerAudioFxDspBridge.saveFineTune(fxContext)



                                        }



                                    ) {



                                        Text(



                                            text = preset.label,



                                            fontSize = 13.sp,



                                            fontWeight = FontWeight.Bold,



                                            color = if (active) MyPlayerBlack else MyPlayerTextPrimary,



                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)



                                        )



                                    }



                                }



                            }







                            Spacer(Modifier.height(16.dp))



                            MyPlayerLabeledSlider(



                                label = "Boost",



                                valueText = "+${"%.1f".format(loudnessBoostDb)} dB",



                                value = loudnessBoostDb,



                                valueRange = 0f..12f,



                                onValueChange = { loudnessBoostDb = it }



                            )



                            MyPlayerLabeledSlider(



                                label = "Compression",



                                valueText = "${(loudnessCompression * 100).roundToInt()}%",



                                value = loudnessCompression,



                                valueRange = 0f..1f,



                                onValueChange = { loudnessCompression = it }



                            )



                            Text(



                                text = "Compression lifts the quiet parts up toward the loud ones. Night mode keeps whispers and explosions close.",



                                fontSize = 12.sp,



                                color = Color(0xFF757582)



                            )



                        }



                    }







                    Spacer(Modifier.height(18.dp))







                    MyPlayerSwitchRow(



                        title = "Even out songs",



                        subtitle = "Plays every song at the same loudness",



                        checked = myplayerState.evenOutSongs,



                        onCheckedChange = { myplayerState.evenOutSongs = it }



                    )

                    Spacer(Modifier.height(14.dp))

                    // ── Auto-Sense Loudness Match (Real-Time dB / LUFS Matcher) ──
                    Surface(
                        shape = themeShape(20.dp),
                        color = if (autoSenseEnabled) MyPlayerAccentGreen.copy(alpha = 0.08f) else MyPlayerSurfaceHigh,
                        border = BorderStroke(
                            width = if (autoSenseEnabled) 1.5.dp else 1.dp,
                            color = if (autoSenseEnabled) MyPlayerAccentGreen.copy(alpha = 0.65f) else MyPlayerCardBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MyPlayerSwitchRow(
                                title = "Auto-Sense Loudness Match",
                                subtitle = "Auto-boosts quiet songs & tames loud songs to match your preferred dB level",
                                checked = autoSenseEnabled,
                                onCheckedChange = { autoSenseEnabled = it }
                            )

                            if (autoSenseEnabled) {
                                // Live LUFS & Gain Adjustment Readout Pill
                                val targetShow = if (autoSenseMode == AutoSenseTargetMode.USER_LOCK) {
                                    autoSenseTargetLufs
                                } else {
                                    autoSenseMode.defaultTargetLufs
                                }
                                val gainPrefix = if (liveAutoSenseGainDb >= 0f) "+" else ""
                                Surface(
                                    shape = themeShape(12.dp),
                                    color = MyPlayerSurface,
                                    border = BorderStroke(1.dp, MyPlayerCardBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Song: ${"%.1f".format(liveAutoSenseLufs)} LUFS  •  Target: ${"%.1f".format(targetShow)}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MyPlayerTextSecondary
                                        )
                                        Text(
                                            text = "${gainPrefix}${"%.1f".format(liveAutoSenseGainDb)} dB",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MyPlayerAccentGreen
                                        )
                                    }
                                }

                                // 4 Target Mode Chips
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(AutoSenseTargetMode.entries) { mode ->
                                        val selected = autoSenseMode == mode
                                        Surface(
                                            shape = themeShape(18.dp),
                                            color = if (selected) MyPlayerAccentGreen else MyPlayerSurface,
                                            border = BorderStroke(
                                                1.dp,
                                                if (selected) MyPlayerAccentGreen else MyPlayerCardBorder
                                            ),
                                            modifier = Modifier.clickable {
                                                autoSenseMode = mode
                                                if (mode != AutoSenseTargetMode.USER_LOCK) {
                                                    autoSenseTargetLufs = mode.defaultTargetLufs
                                                }
                                            }
                                        ) {
                                            Text(
                                                text = mode.label,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (selected) MyPlayerBlack else MyPlayerTextPrimary,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = if (autoSenseMode == AutoSenseTargetMode.USER_LOCK && !autoSenseLockedLabel.isNullOrBlank()) {
                                        "Locked to \"$autoSenseLockedLabel\" (${"%.1f".format(autoSenseTargetLufs)} LUFS)"
                                    } else {
                                        autoSenseMode.subtitle
                                    },
                                    fontSize = 11.sp,
                                    color = MyPlayerTextSecondary
                                )

                                // 1-Tap "Lock Current Song Level" button
                                OutlinedButton(
                                    onClick = {
                                        val locked = MyPlayerAudioFxDspBridge.lockCurrentSongLoudness(fxContext)
                                        autoSenseEnabled = true
                                        autoSenseMode = AutoSenseTargetMode.USER_LOCK
                                        autoSenseTargetLufs = locked
                                        autoSenseLockedLabel = null
                                    },
                                    shape = themeShape(14.dp),
                                    border = BorderStroke(1.dp, MyPlayerAccentGreen),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.GraphicEq,
                                        contentDescription = null,
                                        tint = MyPlayerAccentGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Lock Current Song's Loudness (${"%.1f".format(liveAutoSenseLufs)} LUFS)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MyPlayerTextPrimary
                                    )
                                }

                                MyPlayerLabeledSlider(
                                    label = "Max Quiet-Song Boost",
                                    valueText = "+${"%.1f".format(autoSenseMaxBoostDb)} dB",
                                    value = autoSenseMaxBoostDb,
                                    valueRange = 0f..12f,
                                    onValueChange = { autoSenseMaxBoostDb = it }
                                )
                            }
                        }
                    }







                    Spacer(Modifier.height(16.dp))



                    Text(



                        text = "REPLAYGAIN",



                        fontSize = 11.sp,



                        fontWeight = FontWeight.Bold,



                        color = Color(0xFF6E6E78),



                        letterSpacing = 0.8.sp



                    )



                    Spacer(Modifier.height(10.dp))



                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {



                        listOf("Track", "Album").forEach { mode ->



                            val selected = myplayerState.replayGainMode == mode



                            Surface(



                                shape = themeShape(20.dp),



                                color = if (selected) MyPlayerTextPrimary else MyPlayerSurfaceHigh,



                                modifier = Modifier.clickable { myplayerState.replayGainMode = mode }



                            ) {



                                Text(



                                    text = mode,



                                    fontSize = 14.sp,



                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,



                                    color = if (selected) MyPlayerBlack else MyPlayerTextPrimary,



                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 11.dp)



                                )



                            }



                        }



                    }







                    Spacer(Modifier.height(16.dp))



                    MyPlayerLabeledSlider(



                        label = "Preamp",



                        valueText = "${if (myplayerState.replayGainPreampDb >= 0f) "+" else ""}${"%.1f".format(myplayerState.replayGainPreampDb)} dB",



                        value = myplayerState.replayGainPreampDb,



                        valueRange = -12f..12f,



                        onValueChange = { myplayerState.replayGainPreampDb = it }
                    )
                }
            }
        Spacer(Modifier.height(14.dp))

        // ── CARD 3: SPATIAL AUDIO (CROSSFEED & SPEAKERS - 00:29 - 00:38) ─────
        Surface(



                shape = themeShape(28.dp),



                color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,



                border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),



                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassIfActive(borderRadius = 28.dp, shape = themeShape(28.dp), elevation = 14.dp)



            ) {



                Column(modifier = Modifier.padding(18.dp)) {



                    // Animated Head & Binaural Soundstage Diagram (00:30 - 00:36)



                    Box(



                        modifier = Modifier



                            .fillMaxWidth()



                            .height(128.dp)



                            .clip(themeShape(20.dp))



                            .background(if (ThemeState.isLiquidGlassTheme) Color(0x52050A07) else Color(0xFF0A0A0D))



                            .border(1.dp, MyPlayerCardBorder, themeShape(20.dp))



                    ) {



                        MyPlayerSpatialPicture(



                            enabled = myplayerState.spatialAudioEnabled,



                            amount = myplayerState.spatialAmount,



                            speakers = myplayerState.spatialMode == "Speakers",



                            speakerAngleDeg = speakerAngleDeg,



                            feedDb = myplayerState.crossfeedDb



                        )



                    }







                    Spacer(Modifier.height(14.dp))







                    MyPlayerSwitchRow(



                        title = "Spatial audio",



                        subtitle = "Takes stereo out of your head and puts it in front of you",



                        checked = myplayerState.spatialAudioEnabled,



                        onCheckedChange = { myplayerState.spatialAudioEnabled = it }



                    )







                    Spacer(Modifier.height(14.dp))







                    // Crossfeed | Speakers Switcher



                    Surface(



                        shape = themeShape(24.dp),



                        color = MyPlayerSurfaceHigh,



                        modifier = Modifier.fillMaxWidth()



                    ) {



                        Row(modifier = Modifier.padding(4.dp)) {



                            listOf("Crossfeed", "Speakers").forEach { tab ->



                                val active = myplayerState.spatialMode == tab



                                Box(



                                    modifier = Modifier



                                        .weight(1f)



                                        .clip(themeShape(20.dp))



                                        .background(if (active) MyPlayerTextPrimary else Color.Transparent)



                                        .clickable {



                                            myplayerState.spatialMode = tab



                                            myplayerState.spatialAudioEnabled = true



                                        }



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







                    Spacer(Modifier.height(14.dp))







                    if (myplayerState.spatialMode == "Crossfeed") {



                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {



                            listOf(



                                Triple("Light", 700f, -4.5f),



                                Triple("Natural", 700f, -6.0f),



                                Triple("Strong", 650f, -9.5f)



                            ).forEach { (presetName, hz, db) ->



                                val active = myplayerState.spatialPreset == presetName



                                Surface(



                                    shape = themeShape(20.dp),



                                    color = if (active) MyPlayerTextPrimary else MyPlayerSurfaceHigh,



                                    modifier = Modifier.clickable {



                                        myplayerState.spatialPreset = presetName



                                        myplayerState.headShadowHz = hz



                                        myplayerState.crossfeedDb = db



                                        myplayerState.spatialAudioEnabled = true



                                    }



                                ) {



                                    Text(



                                        text = presetName,



                                        fontSize = 13.sp,



                                        fontWeight = FontWeight.Bold,



                                        color = if (active) MyPlayerBlack else MyPlayerTextPrimary,



                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)



                                    )



                                }



                            }



                        }







                        Spacer(Modifier.height(14.dp))



                        MyPlayerLabeledSlider(



                            label = "Head shadow",



                            valueText = "${myplayerState.headShadowHz.roundToInt()} Hz",



                            value = myplayerState.headShadowHz,



                            valueRange = 300f..1200f,



                            onValueChange = { myplayerState.headShadowHz = it }



                        )



                        MyPlayerLabeledSlider(



                            label = "Crossfeed",



                            valueText = "${"%.1f".format(myplayerState.crossfeedDb)} dB",



                            value = myplayerState.crossfeedDb,



                            valueRange = -15f..-2f,



                            onValueChange = { myplayerState.crossfeedDb = it }



                        )



                    } else {



                        MyPlayerLabeledSlider(



                            label = "Speaker angle",



                            valueText = "±${speakerAngleDeg.roundToInt()}°",



                            value = speakerAngleDeg,



                            valueRange = 15f..60f,



                            onValueChange = { speakerAngleDeg = it }



                        )



                    }







                    MyPlayerLabeledSlider(



                        label = "Amount",



                        valueText = "${(myplayerState.spatialAmount * 100).roundToInt()}%",



                        value = myplayerState.spatialAmount,



                        valueRange = 0f..1f,



                        onValueChange = { myplayerState.spatialAmount = it }



                    )







                    if (myplayerState.spatialMode == "Speakers") {
                        Text(
                            text = "Two virtual speakers in front of a modelled head; the far ear hears each one a little later and darker, as in a room. 30° is a studio pair.",
                            fontSize = 12.sp,
                            color = MyPlayerTextSecondary
                        )
                    }
                    if (stageState.enabled && myplayerState.spatialAudioEnabled) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "3D Sims is on, so it places the sound instead.",
                            fontSize = 12.sp,
                            color = MyPlayerTextSecondary
                        )
                    }
                }
            }
        Spacer(Modifier.height(14.dp))

        // ── CARD 4: MONO AUDIO (00:38 - 00:42) ───────────────────────────────
        Surface(



                shape = themeShape(24.dp),



                color = MyPlayerSurface,



                border = BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),



                modifier = Modifier.fillMaxWidth()



            ) {



                Box(modifier = Modifier.padding(18.dp)) {



                    MyPlayerSwitchRow(



                        title = "Mono audio",



                        subtitle = "Both ears hear the whole mix: for one earbud, or hearing in one ear",



                        checked = myplayerState.monoAudio,



                        onCheckedChange = { myplayerState.monoAudio = it }
                    )
                }
            }
        Spacer(Modifier.height(14.dp))

        // ── CARD 5: DOLBY ATMOS & SURROUND (00:39 - 00:45) ───────────────────
        Surface(



                shape = themeShape(28.dp),



                color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,



                border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),



                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassIfActive(borderRadius = 28.dp, shape = themeShape(28.dp), elevation = 14.dp)



            ) {



                Column(modifier = Modifier.padding(18.dp)) {



                    // 3D Orbiting Sound Dome Canvas (00:43 - 00:45)



                    Box(



                        modifier = Modifier



                            .fillMaxWidth()



                            .height(126.dp)



                            .clip(themeShape(20.dp))



                            .background(if (ThemeState.isLiquidGlassTheme) Color(0x52050A07) else Color(0xFF0A0A0D))



                            .border(1.dp, MyPlayerCardBorder, themeShape(20.dp))



                    ) {



                        MyPlayerAtmosPicture(



                            enabled = myplayerState.dolbyAtmosSurround,



                            renderOnHeadphones = myplayerState.dolbyAtmosSurround



                        )



                    }







                    Spacer(Modifier.height(14.dp))







                    MyPlayerSwitchRow(



                        title = "Dolby Atmos & Spatial 360°",



                        subtitle = if (myplayerState.dolbyAtmosSurround) {
                            dolbyAtmosMode.subtitle
                        } else {
                            "Fixed 7.1.4 Dolby Atmos binaural engine: keeps lead vocals centered in stereo while placing instruments across virtual surround & overhead speakers."
                        },



                        checked = myplayerState.dolbyAtmosSurround,



                        onCheckedChange = { myplayerState.dolbyAtmosSurround = it }



                    )

                    Spacer(Modifier.height(12.dp))

                    // Apple Spatial 360° | Studio 7.1.4 | Concert Dome Profile Selector
                    Surface(
                        shape = themeShape(22.dp),
                        color = MyPlayerSurfaceHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(4.dp)) {
                            com.myplayer.app.myplayerfx.audio.DolbyAtmosMode.entries.forEach { modeOption ->
                                val active = dolbyAtmosMode == modeOption && myplayerState.dolbyAtmosSurround
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(themeShape(18.dp))
                                        .background(if (active) MyPlayerAccentGreen else Color.Transparent)
                                        .clickable {
                                            dolbyAtmosMode = modeOption
                                            myplayerState.dolbyAtmosSurround = true
                                        }
                                        .padding(vertical = 9.dp, horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = modeOption.label,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        fontWeight = FontWeight.Bold,
                                        color = if (active) {
                                            if (ThemeState.isCrimsonTheme) Color.White else Color.Black
                                        } else {
                                            MyPlayerTextPrimary
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (myplayerState.dolbyAtmosSurround) {
                        Spacer(Modifier.height(12.dp))
                        MyPlayerLabeledSlider(
                            label = "Vocal & Object Separation",
                            valueText = "${(atmosObjectSeparation * 100).roundToInt()}%",
                            value = atmosObjectSeparation,
                            valueRange = 0f..1f,
                            onValueChange = { atmosObjectSeparation = it }
                        )
                        MyPlayerLabeledSlider(
                            label = "360° Dome & Height Immersion",
                            valueText = "${(atmosDomeImmersion * 100).roundToInt()}%",
                            value = atmosDomeImmersion,
                            valueRange = 0f..1f,
                            onValueChange = { atmosDomeImmersion = it }
                        )
                    }



                    Spacer(Modifier.height(12.dp))



                    HorizontalDivider(color = MyPlayerCardBorder)



                    Spacer(Modifier.height(10.dp))



                    Row(



                        modifier = Modifier.fillMaxWidth(),



                        horizontalArrangement = Arrangement.spacedBy(28.dp)



                    ) {



                        Column(modifier = Modifier.weight(1f)) {



                            Text("ATMOS DECODER", fontSize = 10.sp, color = MyPlayerTextSecondary)



                            Text(



                                text = com.myplayer.app.myplayerfx.audio.AtmosPlatformSpatializer.decoderStatusLabel(
                                    myplayerState.dolbyAtmosSurround
                                ),



                                fontSize = 12.sp,



                                fontWeight = FontWeight.Bold,



                                color = if (myplayerState.dolbyAtmosSurround) MyPlayerAccentGreen else MyPlayerTextPrimary



                            )



                        }



                        Column(modifier = Modifier.weight(1f)) {



                            Text("SPATIAL ENGINE", fontSize = 10.sp, color = MyPlayerTextSecondary)



                            Text(
                                text = com.myplayer.app.myplayerfx.audio.AtmosPlatformSpatializer.spatializerStatusLabel(
                                    fxContext,
                                    myplayerState.dolbyAtmosSurround,
                                    dolbyAtmosMode
                                ),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (myplayerState.dolbyAtmosSurround) MyPlayerAccentGreen else MyPlayerTextPrimary
                            )
                        }
                    }
                }
            }
        Spacer(Modifier.height(14.dp))

        // ── CARD 6: PLAYBACK SPEED (NORMAL | SLOWED | SLOWED + REVERB | NIGHTCORE) ──
        Surface(
            shape = themeShape(28.dp),
            color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,
            border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassIfActive(borderRadius = 28.dp, shape = themeShape(28.dp), elevation = 14.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                LabStage(height = 132.dp) {
                    SpeedPicture(
                        speed = myplayerState.playbackSpeed,
                        preservePitch = myplayerState.preservePitch,
                        pitchSemitones = myplayerState.pitchSemitones,
                    )
                }







                    Spacer(Modifier.height(14.dp))







                    Row(



                        modifier = Modifier.fillMaxWidth(),



                        horizontalArrangement = Arrangement.SpaceBetween,



                        verticalAlignment = Alignment.CenterVertically



                    ) {



                        Column(modifier = Modifier.weight(1f)) {



                            Text("Playback speed", fontWeight = FontWeight.Bold, color = MyPlayerTextPrimary)



                            Text(



                                text = if (myplayerState.preservePitch) "Pitch stays where it is" else "Pitch follows the speed, like a record",



                                fontSize = 12.sp,



                                color = MyPlayerTextSecondary



                            )



                        }







                        Surface(



                            shape = themeShape(20.dp),



                            color = MyPlayerSurfaceHigh



                        ) {



                            Row(



                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),



                                verticalAlignment = Alignment.CenterVertically,



                                horizontalArrangement = Arrangement.spacedBy(10.dp)



                            ) {



                                Text(



                                    text = "−",



                                    fontSize = 18.sp,



                                    fontWeight = FontWeight.Bold,



                                    color = MyPlayerTextPrimary,



                                    modifier = Modifier.clickable {
                                        myplayerState.playbackSpeed = (myplayerState.playbackSpeed - 0.05f).coerceIn(MinSpeed, MaxSpeed)
                                    }



                                )



                                Text(



                                    text = "${"%.2f".format(myplayerState.playbackSpeed)}×",



                                    fontSize = 14.sp,



                                    fontWeight = FontWeight.ExtraBold,



                                    color = MyPlayerTextPrimary



                                )



                                Text(



                                    text = "+",



                                    fontSize = 18.sp,



                                    fontWeight = FontWeight.Bold,



                                    color = MyPlayerTextPrimary,



                                    modifier = Modifier.clickable {
                                        myplayerState.playbackSpeed = (myplayerState.playbackSpeed + 0.05f).coerceIn(MinSpeed, MaxSpeed)
                                    }



                                )



                            }



                        }



                    }







                    Spacer(Modifier.height(14.dp))







                    // Speed Presets Row: Normal, Slowed, Slowed + reverb, Nightcore, 0.75x, 1.25x, 1.5x, 2x



                    val speedPresets = listOf("Normal", "Slowed", "Slowed + reverb", "Nightcore", "0.75×", "1.25×", "1.5×", "2×")



                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {



                        items(speedPresets) { mode ->



                            val selected = myplayerState.playbackSpeedMode == mode



                            Surface(



                                shape = themeShape(20.dp),



                                color = if (selected) MyPlayerTextPrimary else MyPlayerSurfaceHigh,



                                modifier = Modifier.clickable {



                                    myplayerState.playbackSpeedMode = mode



                                    when (mode) {



                                        "Normal" -> {



                                            myplayerState.playbackSpeed = 1.00f



                                            myplayerState.preservePitch = true



                                            myplayerState.pitchSemitones = 0f



                                        }



                                        "Slowed" -> {



                                            myplayerState.playbackSpeed = 0.85f



                                            myplayerState.preservePitch = false



                                        }



                                        "Slowed + reverb" -> {



                                            myplayerState.playbackSpeed = 0.85f



                                            myplayerState.preservePitch = false



                                            // Automatically enable Hall Reverb (exact match to 00:52 & 01:00!)



                                            myplayerState.reverbEnabled = true



                                            selectedReverbPreset = MyPlayerReverbPreset.HALL



                                            myplayerState.reverbPreset = "Hall"



                                            myplayerState.reverbMix = 0.50f



                                            myplayerState.reverbRoomSize = 0.78f



                                            myplayerState.reverbDamping = 0.35f



                                            myplayerState.reverbWet = 0.60f



                                            reverbPreDelayMs = 25f



                                            reverbLowCutHz = 150f



                                        }



                                        "Nightcore" -> {



                                            myplayerState.playbackSpeed = 1.25f



                                            myplayerState.preservePitch = false



                                        }



                                        "0.75×" -> { myplayerState.playbackSpeed = 0.75f; myplayerState.preservePitch = true }



                                        "1.25×" -> { myplayerState.playbackSpeed = 1.25f; myplayerState.preservePitch = true }



                                        "1.5×" -> { myplayerState.playbackSpeed = 1.50f; myplayerState.preservePitch = true }



                                        "2×" -> { myplayerState.playbackSpeed = 2.00f; myplayerState.preservePitch = true }



                                    }



                                }



                            ) {



                                Text(



                                    text = mode,



                                    fontSize = 13.sp,



                                    fontWeight = FontWeight.Bold,



                                    color = if (selected) MyPlayerBlack else MyPlayerTextPrimary,



                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)



                                )



                            }



                        }



                    }







                    Spacer(Modifier.height(14.dp))







                    MyPlayerLabeledSlider(
                        label = "Speed",
                        valueText = "${"%.2f".format(myplayerState.playbackSpeed)}×",
                        value = log10(myplayerState.playbackSpeed.coerceIn(MinSpeed, MaxSpeed)),
                        valueRange = log10(MinSpeed)..log10(MaxSpeed),
                        onValueChange = { myplayerState.playbackSpeed = (10f.pow(it) * 100f).roundToInt() / 100f }
                    )







                    MyPlayerSwitchRow(



                        title = "Preserve pitch",



                        subtitle = "Keep the original key when changing speed",



                        checked = myplayerState.preservePitch,



                        onCheckedChange = { myplayerState.preservePitch = it }



                    )







                    AnimatedVisibility(visible = myplayerState.preservePitch) {



                        Column {



                            Spacer(Modifier.height(10.dp))



                            MyPlayerLabeledSlider(



                                label = "Pitch",



                                valueText = "${myplayerState.pitchSemitones.roundToInt()} semitones",



                                value = myplayerState.pitchSemitones,



                                valueRange = -12f..12f,



                                onValueChange = { myplayerState.pitchSemitones = it }



                            )



                        }



                    }







                    Spacer(Modifier.height(6.dp))



                    Text(



                        text = "↻ Reset",



                        fontSize = 13.sp,



                        fontWeight = FontWeight.Bold,



                        color = MyPlayerTextSecondary,



                        modifier = Modifier



                            .align(Alignment.End)



                            .clickable {
                                myplayerState.playbackSpeedMode = "Normal"
                                myplayerState.playbackSpeed = 1.00f
                                myplayerState.preservePitch = true
                                myplayerState.pitchSemitones = 0f
                            }
                    )
                }
            }
        Spacer(Modifier.height(14.dp))

        // ── CARD 7: EXPONENTIAL VOLUME ────────────────────────────────────────
        Surface(
            shape = themeShape(28.dp),
            color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else MyPlayerSurface,
            border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(if (ThemeState.isCrimsonTheme) 2.dp else 1.dp, MyPlayerCardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassIfActive(borderRadius = 28.dp, shape = themeShape(28.dp), elevation = 14.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                LabStage(height = 132.dp) {
                    VolumeCurvePicture(
                        enabled = myplayerState.exponentialVolume,
                        exponent = volumeExponent,
                        limit = volumeLimit,
                        playerVolume = AudioOutputRouterManager.currentIndependentVolumeMultiplier.coerceIn(0f, 1f),
                    )
                }

                Spacer(Modifier.height(14.dp))

                MyPlayerSwitchRow(
                    title = "Exponential volume",
                    subtitle = "A logarithmic curve, for finer control at low volume",
                    checked = myplayerState.exponentialVolume,
                    onCheckedChange = { myplayerState.exponentialVolume = it }
                )

                LabCollapsible(visible = myplayerState.exponentialVolume) {
                    Spacer(Modifier.height(10.dp))
                    val selectedCurveKey = when {
                        abs(volumeExponent - 1.6f) < 0.05f -> "gentle"
                        abs(volumeExponent - 2.2f) < 0.05f -> "exponential"
                        abs(volumeExponent - 3.2f) < 0.05f -> "steep"
                        else -> null
                    }
                    LabChips(
                        chips = listOf(
                            LabChip("gentle", "Gentle"),
                            LabChip("exponential", "Exponential"),
                            LabChip("steep", "Steep"),
                        ),
                        selectedKey = selectedCurveKey,
                        onSelect = { key ->
                            volumeExponent = when (key) {
                                "gentle" -> 1.6f
                                "exponential" -> 2.2f
                                "steep" -> 3.2f
                                else -> volumeExponent
                            }
                        },
                    )
                    Spacer(Modifier.height(10.dp))
                    LabPanel {
                        LabSlider(
                            label = "Curve",
                            valueText = String.format(Locale.US, "x^%.1f", volumeExponent),
                            value = volumeExponent,
                            onValueChange = { volumeExponent = (it * 10f).roundToInt() / 10f },
                            valueRange = 1f..4f,
                            steps = 29,
                        )
                        LabSlider(
                            label = "Volume limit",
                            valueText = "${(volumeLimit * 100).roundToInt()}%",
                            value = volumeLimit,
                            onValueChange = { volumeLimit = it },
                            valueRange = 0.2f..1f,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(90.dp))
                }
            }
        }
    }
}







@Composable



private fun MyPlayerLabeledSlider(



    label: String,



    valueText: String,



    value: Float,



    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,



    onValueChange: (Float) -> Unit



) {



    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {



        Row(



            modifier = Modifier.fillMaxWidth(),



            horizontalArrangement = Arrangement.SpaceBetween,



            verticalAlignment = Alignment.CenterVertically



        ) {



            Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MyPlayerTextPrimary)



            Text(valueText, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MyPlayerTextPrimary)



        }



        Spacer(Modifier.height(4.dp))



        Slider(



            value = value,



            onValueChange = onValueChange,



            valueRange = valueRange,



            colors = SliderDefaults.colors(



                thumbColor = MyPlayerTextPrimary,



                activeTrackColor = MyPlayerTextPrimary,



                inactiveTrackColor = if (ThemeState.isDarkMode) Color(0xFF282832) else Color(0xFFD6D9E0)



            )



        )



    }



}







// ═════════════════════════════════════════════════════════════════════════════



// AUDIO FX LIVE PICTURES — the Audio Lab live cards



// each draws what its



// effect does to the sound, follows the real audio level via MyPlayerAudioTap,



// and only runs on the frame clock while on screen.



// ═════════════════════════════════════════════════════════════════════════════







/** keeps the audio tap fed while the FX screen shows a live picture */



@Composable



internal fun MyPlayerLabListenToAudio() {



    DisposableEffect(Unit) {



        MyPlayerAudioTap.listen()



        onDispose { MyPlayerAudioTap.stopListening() }



    }



}







/** a frame clock and a music follower, shared by every picture */



internal class MyPlayerPictureClock {



    val level = MyPlayerLabLevelFollower()



    private var lastTime = -1f







    /** seconds between this frame and the one before */



    var dt = 0f



        private set







    /** once per drawn frame, works out dt and keeps the music level current */



    fun tick(t: Float) {



        if (t == lastTime) {



            dt = 0f



            return



        }



        dt = if (lastTime < 0f) 0f else (t - lastTime).coerceIn(0f, 0.05f)



        level.update(dt)



        lastTime = t



    }



}







/** a smoothed music level 0..1 for pictures to breathe with, updated from the frame clock */



internal class MyPlayerLabLevelFollower {



    private val scratch = FloatArray(1024)



    var level = 0f



        private set



    var punch = 0f



        private set



    private var slow = 0f







    /** call once per frame with the seconds since the last one */



    fun update(dt: Float) {



        val now = MyPlayerAudioTap.level(scratch)



        level += (now - level) * (if (now > level) 0.5f else 0.12f)



        slow += (now - slow) * 0.03f



        // how far above its own recent average it is: a kick or a downbeat



        val p = ((now - slow * 1.25f) * 6f).coerceIn(0f, 1f)



        punch = if (p > punch) p else (punch - dt * 3f).coerceAtLeast(0f)



    }



}







@Composable



internal fun MyPlayerPictureCanvas(draw: DrawScope.(t: Float, clock: MyPlayerPictureClock) -> Unit) {



    val onScreen = remember { mutableStateOf(true) }



    val time = remember { mutableFloatStateOf(0f) }



    val clock = remember { MyPlayerPictureClock() }



    LaunchedEffect(Unit) {



        var last = 0L



        while (true) {



            if (!onScreen.value) {



                snapshotFlow { onScreen.value }.first { it }



                last = 0L



            }



            withFrameNanos { now ->



                if (last != 0L) time.floatValue += ((now - last) / 1e9f).coerceAtMost(0.05f)



                last = now



            }



        }



    }



    Canvas(Modifier.fillMaxSize().myplayerTrackOnScreen(onScreen)) {



        val t = time.floatValue



        clock.tick(t)



        draw(t, clock)



    }



}







/** true while any part of this is inside the window; written only when it flips */



@Composable



private fun Modifier.myplayerTrackOnScreen(state: MutableState<Boolean>): Modifier {



    val view = LocalView.current



    return onGloballyPositioned { coords ->



        val bounds = coords.boundsInWindow()



        val visible = bounds.height > 0f && bounds.bottom > 0f && bounds.top < view.height.toFloat()



        if (visible != state.value) state.value = visible



    }



}







// ---- loudness: the music's level, lifted by the boost and flattened under the ceiling -----------







private class MyPlayerLevelHistory {



    val values = FloatArray(56)



    var head = 0



    var accumulated = 0f



}







@Composable



fun MyPlayerLoudnessPicture(enabled: Boolean, boostDb: Float, compression: Float) {



    val on by animateFloatAsState(if (enabled) 1f else 0f, tween(400), label = "on")



    val history = remember { MyPlayerLevelHistory() }



    MyPlayerPictureCanvas { t, clock ->



        history.accumulated += clock.dt



        if (history.accumulated > 1f / 24f) {



            history.accumulated = 0f



            val v = if (MyPlayerAudioTap.isLive) clock.level.level * 2.6f



            else 0.18f + 0.12f * sin(t * 2.1f) + 0.1f * sin(t * 5.3f + 1f) + 0.06f * sin(t * 11f)



            history.values[history.head] = v.coerceIn(0.005f, 1.4f)



            history.head = (history.head + 1) % history.values.size



        }



        val w = size.width



        val h = size.height



        val top = 18.dp.toPx()



        val bottom = h - 14.dp.toPx()



        fun yOf(db: Float) = bottom - ((db + 42f) / 42f).coerceIn(0f, 1f) * (bottom - top)



        val ceiling = yOf(-0.5f)







        val compression = compression



        val threshold = -10f - 24f * compression



        val slope = 1f - 1f / (1f + 3f * compression)



        val makeup = if (compression > 0f) -threshold * slope * 0.5f else 0f







        val n = history.values.size



        val barW = (w - 24.dp.toPx()) / n



        for (k in 0 until n) {



            val v = history.values[(history.head + k) % n]



            val inDb = 20f * log10(max(v, 1e-4f))



            val reduced = if (inDb > threshold) (threshold - inDb) * slope else 0f



            val outDb = (inDb + (boostDb + makeup + reduced) * on).coerceAtMost(-0.5f)



            val x = 12.dp.toPx() + k * barW



            val yIn = yOf(min(inDb, 0f))



            val yOut = yOf(outDb)



            val mid = (top + bottom) / 2f



            // what came in, faint; what goes out, solid, mirrored around the middle like a waveform



            val inHalf = (bottom - yIn) / 2f



            val outHalf = (bottom - yOut) / 2f



            drawRoundRect(Color.White.copy(alpha = 0.12f), Offset(x, mid - inHalf), Size(barW * 0.62f, inHalf * 2),



                CornerRadius(barW * 0.3f))



            val limited = on > 0.5f && outDb >= -0.6f



            drawRoundRect(



                if (limited) Color.White else Color.White.copy(alpha = 0.72f),



                Offset(x, mid - outHalf), Size(barW * 0.62f, outHalf * 2), CornerRadius(barW * 0.3f),



            )



        }



        // the ceiling the limiter holds, top and bottom



        val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))



        val mid = (top + bottom) / 2f



        val half = (bottom - ceiling) / 2f



        drawLine(Color.White.copy(alpha = 0.3f * on + 0.08f), Offset(10.dp.toPx(), mid - half), Offset(w - 10.dp.toPx(), mid - half),



            1.dp.toPx(), pathEffect = dash)



        drawLine(Color.White.copy(alpha = 0.3f * on + 0.08f), Offset(10.dp.toPx(), mid + half), Offset(w - 10.dp.toPx(), mid + half),



            1.dp.toPx(), pathEffect = dash)



        // how hard it's working right now



        val reduction = (-MyPlayerAudioTap.loudnessReductionDb).coerceIn(0f, 12f) / 12f * on



        if (reduction > 0.01f) {



            val meterH = (bottom - top) * reduction



            drawRoundRect(Color.White.copy(alpha = 0.85f), Offset(w - 7.dp.toPx(), top), Size(3.dp.toPx(), meterH), CornerRadius(2.dp.toPx()))



        }



    }



}







// ---- spatial: a head from above, and where the sound reaches it from -------------------------







@Composable



fun MyPlayerSpatialPicture(enabled: Boolean, amount: Float, speakers: Boolean, speakerAngleDeg: Float, feedDb: Float) {



    val on by animateFloatAsState(if (enabled) amount else 0f, tween(400), label = "on")



    val onSpeakers by animateFloatAsState(if (speakers) 1f else 0f, tween(500), label = "mode")



    val angle by animateFloatAsState(speakerAngleDeg, spring(dampingRatio = 0.8f, stiffness = 140f), label = "angle")



    val feed by animateFloatAsState(feedDb, tween(300), label = "feed")



    MyPlayerPictureCanvas { t, clock ->



        val w = size.width



        val h = size.height



        val head = Offset(w / 2f, h * 0.66f)



        val r = 17.dp.toPx()



        val earL = Offset(head.x - r, head.y)



        val earR = Offset(head.x + r, head.y)



        val pulse = clock.level.punch







        // head, nose up, ears



        drawCircle(Color.White.copy(alpha = 0.9f), r, head, style = Stroke(1.6.dp.toPx()))



        drawPath(Path().apply {



            moveTo(head.x - 4.dp.toPx(), head.y - r + 1.dp.toPx())



            lineTo(head.x, head.y - r - 6.dp.toPx())



            lineTo(head.x + 4.dp.toPx(), head.y - r + 1.dp.toPx())



        }, Color.White.copy(alpha = 0.9f), style = Stroke(1.6.dp.toPx()))



        drawCircle(Color.White, 3.dp.toPx(), earL)



        drawCircle(Color.White, 3.dp.toPx(), earR)







        // stereo as headphones play it: each side only in its own ear, inside the head



        val inside = 1f - on



        if (inside > 0.01f) {



            drawCircle(Color(0xFF6BBAF2).copy(alpha = 0.7f * inside), 5.dp.toPx() + 2.dp.toPx() * pulse, Offset(head.x - r * 0.45f, head.y))



            drawCircle(Color(0xFFF28BA8).copy(alpha = 0.7f * inside), 5.dp.toPx() + 2.dp.toPx() * pulse, Offset(head.x + r * 0.45f, head.y))



        }







        // virtual speakers out in front, each heard by both ears (the far one later and darker)



        val ring = min(w * 0.36f, h * 0.55f)



        val crossfeedAmount = on * (1f - onSpeakers)



        val speakerAmount = on * onSpeakers



        val rad = Math.toRadians(angle.toDouble())



        val spL = Offset(head.x - (sin(rad) * ring).toFloat(), head.y - (cos(rad) * ring).toFloat())



        val spR = Offset(head.x + (sin(rad) * ring).toFloat(), head.y - (cos(rad) * ring).toFloat())



        if (speakerAmount > 0.01f) {



            listOf(spL to Color(0xFF6BBAF2), spR to Color(0xFFF28BA8)).forEachIndexed { side, (sp, color) ->



                val near = if (side == 0) earL else earR



                val far = if (side == 0) earR else earL



                myplayerFlowLine(sp, near, color.copy(alpha = 0.8f * speakerAmount), t, 1f)



                myplayerFlowLine(sp, far, color.copy(alpha = 0.32f * speakerAmount), t - 0.08f, 0.6f)



                drawRoundRect(color.copy(alpha = speakerAmount), Offset(sp.x - 6.dp.toPx(), sp.y - 8.dp.toPx()),



                    Size(12.dp.toPx(), 16.dp.toPx()), CornerRadius(3.dp.toPx()))



            }



        }



        // crossfeed: each side bleeds round the head into the other ear, softer the lower the feed



        if (crossfeedAmount > 0.01f) {



            val strength = (1f - (feed - 1f) / 14f).coerceIn(0.2f, 1f)



            val lift = r * 2.4f



            listOf(earL to earR to Color(0xFF6BBAF2), earR to earL to Color(0xFFF28BA8)).forEach { (pair, color) ->



                val (from, to) = pair



                val path = Path().apply {



                    moveTo(from.x, from.y - 4.dp.toPx())



                    cubicTo(from.x, from.y - lift, to.x, to.y - lift, to.x, to.y - 4.dp.toPx())



                }



                drawPath(path, color.copy(alpha = 0.55f * crossfeedAmount * strength), style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round,



                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()), -t * 40.dp.toPx())))



            }



            drawCircle(Color(0xFF6BBAF2).copy(alpha = 0.8f * crossfeedAmount), 5.dp.toPx() + 2.dp.toPx() * pulse, Offset(earL.x - 10.dp.toPx(), earL.y))



            drawCircle(Color(0xFFF28BA8).copy(alpha = 0.8f * crossfeedAmount), 5.dp.toPx() + 2.dp.toPx() * pulse, Offset(earR.x + 10.dp.toPx(), earR.y))



        }



    }



}







/** a line with dots running along it, from one point to the other */



private fun DrawScope.myplayerFlowLine(from: Offset, to: Offset, color: Color, t: Float, weight: Float) {



    drawLine(color.copy(alpha = color.alpha * 0.35f), from, to, 1.2.dp.toPx() * weight)



    for (k in 0 until 3) {



        val p = ((t * 0.9f + k / 3f) % 1f)



        drawCircle(color, 2.2.dp.toPx() * weight, Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p))



    }



}







// ---- dolby atmos: a dome of speakers over the head, objects moving through it ----------------







@Composable



fun MyPlayerAtmosPicture(enabled: Boolean, renderOnHeadphones: Boolean) {



    val on by animateFloatAsState(if (enabled) 1f else 0f, tween(500), label = "on")



    val render by animateFloatAsState(if (enabled && renderOnHeadphones) 1f else 0f, tween(500), label = "render")
    val accent = MyPlayerAccentGreen

    MyPlayerPictureCanvas { t, clock ->



        val w = size.width



        val h = size.height



        val c = Offset(w / 2f, h * 0.74f)



        val rx = w * 0.36f



        val ry = h * 0.2f



        val dome = h * 0.56f



        val line = Color.White.copy(alpha = 0.12f + 0.2f * on)







        // floor ring and dome



        drawOval(line, Offset(c.x - rx, c.y - ry), Size(rx * 2, ry * 2), style = Stroke(1.dp.toPx()))



        val domePath = Path().apply {



            moveTo(c.x - rx, c.y)



            cubicTo(c.x - rx, c.y - dome * 1.3f, c.x + rx, c.y - dome * 1.3f, c.x + rx, c.y)



        }



        drawPath(domePath, line.copy(alpha = line.alpha * on), style = Stroke(1.dp.toPx(),



            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))))







        // the bed speakers (7.1) on the floor, four heights in the dome



        val bed = listOf(-30f, 30f, 0f, -110f, 110f, -150f, 150f)



        bed.forEach { az ->



            val a = Math.toRadians(az.toDouble() - 90)



            val p = Offset(c.x + (cos(a) * rx).toFloat(), c.y + (sin(a) * ry).toFloat())



            drawCircle(Color.White.copy(alpha = 0.25f + 0.45f * on), 2.6.dp.toPx(), p)



        }



        if (on > 0.01f) {



            listOf(-45f, 45f, -135f, 135f).forEach { az ->



                val a = Math.toRadians(az.toDouble() - 90)



                val p = Offset(c.x + (cos(a) * rx * 0.62f).toFloat(), c.y + (sin(a) * ry * 0.62f).toFloat() - dome * 0.72f)



                drawCircle(Color.White.copy(alpha = 0.55f * on), 2.6.dp.toPx(), p)



            }



        }







        // the listener + 0° Front Lead Vocal Anchor
        drawCircle(Color.White.copy(alpha = 0.9f), 9.dp.toPx(), Offset(c.x, c.y - 4.dp.toPx()), style = Stroke(1.5.dp.toPx()))
        if (on > 0.01f) {
            val leadPos = Offset(c.x, c.y - ry * 0.92f - dome * 0.14f)
            drawCircle(accent.copy(alpha = (0.30f + 0.22f * clock.level.punch) * on), 10.dp.toPx(), leadPos)
            drawCircle(accent.copy(alpha = 0.95f * on), 4.2.dp.toPx(), leadPos)
        }

        // objects: with atmos they fly around and above, without they flatten into stereo
        val colors = listOf(accent, Color(0xFF6BBAF2), Color(0xFFF28BA8))



        colors.forEachIndexed { k, color ->



            val speed = 0.35f + k * 0.17f



            val phase = t * speed + k * 2.1f



            val height = (0.25f + 0.5f * (0.5f + 0.5f * sin(phase * 1.3f + k))) * dome * on



            val x = c.x + cos(phase) * rx * 0.82f * (0.35f + 0.65f * on)



            val depth = sin(phase)



            val y = c.y + depth * ry * 0.82f * on - height - 4.dp.toPx() * (1f - on)



            val scale = 1f + 0.35f * depth * on



            val glow = 0.25f + 0.2f * clock.level.punch



            drawCircle(color.copy(alpha = glow), 9.dp.toPx() * scale, Offset(x, y))



            drawCircle(color, 4.dp.toPx() * scale, Offset(x, y))



            if (render > 0.01f) {



                drawLine(color.copy(alpha = 0.35f * render), Offset(x, y), Offset(c.x, c.y - 4.dp.toPx()), 1.dp.toPx())



            }



        }



    }



}







// ---- reverb: waves leave the speaker, bounce between the walls and die away -------------------







private class MyPlayerRoomWaves {



    val born = FloatArray(14) { -100f }



    val strength = FloatArray(14)



    var next = 0



    var nextEmit = 0f



    var lastEmit = -10f







    fun emit(t: Float, s: Float) {



        born[next] = t



        strength[next] = s



        next = (next + 1) % born.size



        lastEmit = t



    }



}







@Composable



fun MyPlayerReverbPicture(enabled: Boolean, roomSize: Float, damping: Float, wet: Float, mix: Float) {



    val room by animateFloatAsState(roomSize, spring(dampingRatio = 0.8f, stiffness = 120f), label = "room")



    val on by animateFloatAsState(if (enabled) 1f else 0f, tween(400), label = "on")



    val waves = remember { MyPlayerRoomWaves() }



    MyPlayerPictureCanvas { t, clock ->



        val w = size.width



        val h = size.height



        val cy = h / 2f



        val speakerX = w * 0.15f



        val backX = w * 0.05f



        val wallX = w * (0.52f + 0.4f * room)



        val speed = w * 0.42f







        // a wave on every beat when music plays, a calm pulse when it doesn't



        val live = MyPlayerAudioTap.isLive



        val punch = clock.level.punch



        if (t >= waves.nextEmit || (live && punch > 0.55f && t - waves.lastEmit > 0.28f)) {



            waves.emit(t, if (live) 0.55f + 0.45f * min(1f, clock.level.level * 3f + punch) else 0.75f)



            waves.nextEmit = t + if (live) 0.9f else 1.3f



        }







        val reflectivity = (0.35f + 0.55f * roomSize) * (1f - 0.55f * damping)



        val echoAlpha = on * (0.35f + 0.65f * wet) * (0.4f + 0.6f * mix)



        var flash = 0f



        val span = wallX - backX



        for (i in waves.born.indices) {



            val age = t - waves.born[i]



            if (age < 0f || age > 8f) continue



            val d = age * speed



            val first = wallX - speakerX



            if (d <= first || on < 0.01f) {



                // the direct sound; with the reverb off it passes straight through the wall



                val x = speakerX + d



                if (x > w + 20f) continue



                val a = waves.strength[i] * exp(-d / (w * 1.6f))



                myplayerReverbWave(x, cy, h, d, a * (if (d > first) 1f - on else 1f), rightward = true, softness = 0f)



                continue



            }



            // after the first hit it folds back and forth between the walls, losing energy each time



            val past = d - first



            val bounces = 1 + (past / span).toInt()



            val inLeg = past % span



            val rightward = bounces % 2 == 0



            val x = if (rightward) backX + inLeg else wallX - inLeg



            val a = waves.strength[i] * reflectivity.pow(bounces) * exp(-d / (w * 2.2f)) * echoAlpha



            if (a < 0.02f) continue



            if (inLeg < span * 0.08f && !rightward) flash = max(flash, a * (1f - inLeg / (span * 0.08f)))



            myplayerReverbWave(x, cy, h, d, a, rightward, softness = damping)



        }







        // the wall, lit for a moment by each wave that reaches it



        val wallH = h * 0.62f



        drawRoundRect(



            Color.White.copy(alpha = (0.18f + 0.55f * on + 0.6f * flash).coerceAtMost(1f)),



            Offset(wallX, cy - wallH / 2), Size(5.dp.toPx(), wallH), CornerRadius(3.dp.toPx()),



        )



        myplayerSpeakerIcon(Offset(speakerX, cy), 1f + clock.level.punch * 0.12f)



    }



}







private fun DrawScope.myplayerReverbWave(x: Float, cy: Float, h: Float, travelled: Float, alpha: Float, rightward: Boolean, softness: Float) {



    if (alpha <= 0.005f) return



    val reach = min(h * 0.42f, 14.dp.toPx() + travelled * 0.18f)



    val bulge = reach * 0.42f * if (rightward) 1f else -1f



    val path = Path().apply {



        moveTo(x - bulge * 0.2f, cy - reach)



        quadraticTo(x + bulge, cy, x - bulge * 0.2f, cy + reach)



    }



    if (softness > 0.15f) {



        drawPath(path, Color.White.copy(alpha = alpha * 0.25f * softness), style = Stroke(7.dp.toPx() * softness, cap = StrokeCap.Round))



    }



    drawPath(path, Color.White.copy(alpha = alpha.coerceAtMost(1f)), style = Stroke((2.2f - softness).dp.toPx(), cap = StrokeCap.Round))



}







private fun DrawScope.myplayerSpeakerIcon(center: Offset, scale: Float) {



    val s = 9.dp.toPx() * scale



    val body = Path().apply {



        moveTo(center.x - s * 1.1f, center.y - s * 0.45f)



        lineTo(center.x - s * 0.4f, center.y - s * 0.45f)



        lineTo(center.x + s * 0.5f, center.y - s * 1.1f)



        lineTo(center.x + s * 0.5f, center.y + s * 1.1f)



        lineTo(center.x - s * 0.4f, center.y + s * 0.45f)



        lineTo(center.x - s * 1.1f, center.y + s * 0.45f)



        close()



    }



    drawPath(body, Color.White.copy(alpha = 0.92f), style = Stroke(1.6.dp.toPx()))



}







@Composable



internal fun MyPlayerSwitchRow(



    title: String,



    subtitle: String,



    checked: Boolean,



    onCheckedChange: (Boolean) -> Unit



) {



    Row(



        modifier = Modifier.fillMaxWidth(),



        horizontalArrangement = Arrangement.SpaceBetween,



        verticalAlignment = Alignment.CenterVertically



    ) {



        Column(modifier = Modifier.weight(1f).padding(end = 14.dp)) {



            Text(



                text = title,



                fontSize = 17.sp,



                fontWeight = FontWeight.SemiBold,



                color = MyPlayerTextPrimary



            )



            Spacer(Modifier.height(2.dp))



            Text(



                text = subtitle,



                fontSize = 13.sp,



                lineHeight = 17.sp,



                color = MyPlayerTextSecondary



            )



        }



        Switch(



            checked = checked,



            onCheckedChange = onCheckedChange,



            colors = SwitchDefaults.colors(
                checkedThumbColor = if (ThemeState.isCrimsonTheme) Color.White else if (ThemeState.isDarkMode) Color(0xFF16161D) else Color.White,
                checkedTrackColor = if (ThemeState.isCrimsonTheme) CrimsonHeroRed else if (ThemeState.isDarkMode) Color.White else Color(0xFF17171C),
                uncheckedThumbColor = if (ThemeState.isCrimsonTheme) CrimsonDayInk else if (ThemeState.isDarkMode) Color(0xFF485060) else Color(0xFF9EA3AF),
                uncheckedTrackColor = if (ThemeState.isCrimsonTheme) CrimsonDaySurfaceHigh else if (ThemeState.isDarkMode) Color(0xFF2C3240) else Color(0xFFE2E4E9),
                uncheckedBorderColor = if (ThemeState.isCrimsonTheme) CrimsonDayInk else Color.Transparent,
                checkedBorderColor = if (ThemeState.isCrimsonTheme) CrimsonDayInk else Color.Transparent
            )



        )



    }



}