package com.myplayer.app.ui.myplayer.stage

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myplayer.app.myplayerfx.stage.OutputKind
import com.myplayer.app.myplayerfx.stage.StageNative
import com.myplayer.app.myplayerfx.stage.StageObject
import com.myplayer.app.myplayerfx.stage.StageOutput
import com.myplayer.app.myplayerfx.stage.StagePresets
import com.myplayer.app.myplayerfx.stage.StageSettings
import com.myplayer.app.myplayerfx.stage.StageSource
import com.myplayer.app.myplayerfx.stage.StageSpeakers
import com.myplayer.app.myplayerfx.stage.StageWalls
import com.myplayer.app.ui.myplayer.audiolab.AudioLabPage
import com.myplayer.app.ui.myplayer.audiolab.LabCard
import com.myplayer.app.ui.myplayer.audiolab.LabChip
import com.myplayer.app.ui.myplayer.audiolab.LabChips
import com.myplayer.app.ui.myplayer.audiolab.LabColors
import com.myplayer.app.ui.myplayer.audiolab.LabPanel
import com.myplayer.app.ui.myplayer.audiolab.LabSegmented
import com.myplayer.app.ui.myplayer.audiolab.LabSlider
import com.myplayer.app.ui.myplayer.audiolab.LabTextAction
import com.myplayer.app.ui.myplayer.audiolab.LabTitle
import com.myplayer.app.ui.theme.InterFontFamily
import kotlin.math.roundToInt

@Composable
fun StageScreen(
    stage: StageSettings,
    stageLevels: FloatArray,
    onUpdateStage: ((StageSettings) -> StageSettings) -> Unit,
    onBack: () -> Unit,
    isPlaying: () -> Boolean = { true },
) {
    val stageState = rememberUpdatedState(stage)
    var showAddSheet by remember { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<Int?>(stage.objects.firstOrNull()?.id) }
    // A removed sub can't stay picked; derived, so dragging a dot doesn't recompose the whole page.
    val shownSelection by remember {
        derivedStateOf { selected?.takeIf { it == ListenerKey || stageState.value.objects.any { o -> o.id == it } } }
    }

    AudioLabPage(
        title = LabTitle(
            "3D",
            "Sims",
            firstSize = 40.sp,
            secondSize = 84.sp,
            firstDim = true,
        ),
        onBack = onBack,
    ) {
        StageRoom(
            stage = stageState,
            selected = shownSelection,
            onSelect = { selected = it },
            onMove = { key, spot ->
                if (key == ListenerKey) {
                    onUpdateStage { s ->
                        s.copy(listener = s.listener.copy(x = spot.x, y = spot.y, z = spot.z), presetId = null)
                    }
                } else {
                    onUpdateStage { s ->
                        s.copy(
                            objects = s.objects.map { if (it.id == key) it.copy(x = spot.x, y = spot.y, z = spot.z) else it },
                            presetId = null,
                        )
                    }
                }
            },
            levels = stageLevels,
            isPlaying = isPlaying,
            onAdd = { showAddSheet = true },
            onReset = {
                onUpdateStage { s ->
                    StageSettings(enabled = s.enabled, outputKinds = s.outputKinds)
                }
                selected = StagePresets.Default.objects.firstOrNull()?.id
            },
        )
        Spacer(Modifier.height(14.dp))
        StageControlsCard(stageState, shownSelection, { selected = it }, onUpdateStage)
        Spacer(Modifier.height(14.dp))
        PresetsCard(stageState, onUpdateStage)
        Spacer(Modifier.height(14.dp))
        RoomCard(stageState, onUpdateStage)
        Spacer(Modifier.height(14.dp))
        OutputCard(stageState, onUpdateStage)
        Spacer(Modifier.height(14.dp))
        Footnote("Surround and Atmos songs use their own channels as the sounds, from the next song.")
        Footnote("Ear measurements from the MIT Media Lab KEMAR set by Bill Gardner and Keith Martin.")
    }

    if (showAddSheet) {
        StageAddSheet(
            stage = stageState.value,
            onDismiss = { showAddSheet = false },
            onPick = { source ->
                if (stageState.value.objects.count { it.source == source } < StageNative.Copies) {
                    val newId = (stageState.value.objects.maxOfOrNull { it.id } ?: -1) + 1
                    onUpdateStage { s ->
                        val same = s.objects.filter { it.source == source }
                        if (same.size >= StageNative.Copies) return@onUpdateStage s
                        val last = same.lastOrNull()
                        val id = (s.objects.maxOfOrNull { it.id } ?: -1) + 1
                        val x = last?.let { if (it.x > 0.5f) it.x - 0.4f else it.x + 0.4f } ?: 0f
                        val copy = last?.copy(id = id, x = x, solo = false)
                            ?: StageObject(id, source, x, if (source == StageSource.Sub) 0.05f else 0.4f, 0.5f)
                        s.copy(objects = s.objects + copy, presetId = null)
                    }
                    selected = newId
                }
            },
        )
    }
}

@Composable
private fun PresetsCard(
    stage: State<StageSettings>,
    onUpdateStage: ((StageSettings) -> StageSettings) -> Unit,
) {
    val presetId by remember { derivedStateOf { stage.value.presetId } }
    LabCard(padding = 14.dp) {
        StageSectionLabel("Rooms", Modifier.padding(horizontal = 6.dp))
        LabChips(
            chips = StagePresets.All.map { LabChip(it.id, it.name) },
            selectedKey = presetId,
            onSelect = { id ->
                val preset = StagePresets.All.firstOrNull { it.id == id } ?: return@LabChips
                onUpdateStage { StagePresets.apply(it, preset) }
            },
        )
    }
}

@Composable
private fun RoomCard(
    stage: State<StageSettings>,
    onUpdateStage: ((StageSettings) -> StageSettings) -> Unit,
) {
    val room by remember { derivedStateOf { RoomLook(stage.value) } }
    LabCard(padding = 14.dp) {
        StageSectionLabel("Room", Modifier.padding(horizontal = 6.dp))
        LabSegmented(
            options = listOf("Soft", "Wood", "Concrete"),
            selectedIndex = room.walls.ordinal,
            onSelect = { i -> onUpdateStage { it.copy(walls = StageWalls.entries[i], presetId = null) } },
            height = 42.dp,
        )
        Spacer(Modifier.height(10.dp))
        LabPanel {
            LabSlider(
                "Size",
                "${room.width.roundToInt()} × ${room.depth.roundToInt()} m",
                room.size,
                { v -> onUpdateStage { it.copy(roomSize = v, presetId = null) } },
                0f..1f,
            )
            LabSlider(
                "Room sound",
                stagePct(room.amount),
                room.amount,
                { v -> onUpdateStage { it.copy(roomAmount = v, presetId = null) } },
                0f..1f,
            )
            LabSlider(
                "Output level",
                dbText(room.level),
                room.level,
                { v -> onUpdateStage { it.copy(levelDb = (v * 2).roundToInt() / 2f) } },
                -12f..6f,
            )
        }
    }
}

// Only what the room card shows, so moving a dot doesn't redraw it.
private data class RoomLook(val size: Float, val width: Float, val depth: Float, val walls: StageWalls, val amount: Float, val level: Float) {
    constructor(s: StageSettings) : this(s.roomSize, s.box.width, s.box.depth, s.walls, s.roomAmount, s.levelDb)
}

@Composable
private fun OutputCard(
    stage: State<StageSettings>,
    onUpdateStage: ((StageSettings) -> StageSettings) -> Unit,
) {
    val output = rememberStageOutput()
    val kinds by remember { derivedStateOf { stage.value.outputKinds } }
    val onSpeakers by remember { derivedStateOf { stage.value.onSpeakers } }
    val chosen = kinds[output.key]
    val speaker = chosen ?: output.guessedSpeaker

    LabCard(padding = 14.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Playing on", fontFamily = InterFontFamily, fontSize = 12.sp, color = LabColors.Secondary)
                Text(outputName(output), fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = LabColors.Primary)
            }
            if (!speaker) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.Headphones,
                    contentDescription = "Headphones",
                    tint = LabColors.Secondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        LabSegmented(
            options = listOf("Headphones", "Speaker"),
            selectedIndex = if (speaker) 1 else 0,
            onSelect = { i ->
                val isSpeaker = i == 1
                onUpdateStage { s -> s.copy(outputKinds = s.outputKinds + (output.key to isSpeaker)) }
            },
            height = 42.dp,
        )
        if (chosen == null) {
            Footnote("MyPlayer guessed this from the device. Wrong? Pick the right one.")
        } else {
            Footnote("You picked this for this device.")
            LabTextAction("Let MyPlayer guess") {
                onUpdateStage { s -> s.copy(outputKinds = s.outputKinds - output.key) }
            }
        }
        Spacer(Modifier.height(14.dp))
        StageSectionLabel("On speakers", Modifier.padding(horizontal = 6.dp))
        LabSegmented(
            options = listOf("Off", "Plain stereo", "Keep 3D"),
            selectedIndex = onSpeakers.ordinal,
            onSelect = { i -> onUpdateStage { it.copy(onSpeakers = StageSpeakers.entries[i]) } },
            height = 42.dp,
        )
        Footnote("3D sound is made for two ears. On a speaker, plain stereo keeps your layout as left and right, and the room stays.")
    }
}

@Composable
private fun rememberStageOutput(): StageOutput {
    val context = LocalContext.current
    var output by remember { mutableStateOf(resolveStageOutput(context)) }
    DisposableEffect(context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am == null) {
            onDispose {}
        } else {
            val callback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    output = resolveStageOutput(context)
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    output = resolveStageOutput(context)
                }
            }
            am.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
            onDispose { am.unregisterAudioDeviceCallback(callback) }
        }
    }
    return output
}

private fun resolveStageOutput(context: Context): StageOutput {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return StageOutput.PhoneSpeaker
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val mediaAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        runCatching { am.getAudioDevicesForAttributes(mediaAttrs).firstOrNull() }.getOrNull()?.let {
            return StageOutput.of(context, it)
        }
    }
    val outputs = runCatching {
        am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.isSink }
    }.getOrDefault(emptyList())
    val activeDevice = outputs.firstOrNull { StageOutput.kindOf(it.type) == OutputKind.USB_DAC }
        ?: outputs.firstOrNull { StageOutput.kindOf(it.type) == OutputKind.WIRED }
        ?: outputs.firstOrNull { StageOutput.kindOf(it.type) == OutputKind.BLUETOOTH }
        ?: outputs.firstOrNull { StageOutput.kindOf(it.type) == OutputKind.HDMI }
        ?: outputs.firstOrNull { StageOutput.kindOf(it.type) == OutputKind.PHONE }
    return StageOutput.of(context, activeDevice)
}

private fun outputName(output: StageOutput): String = output.name.ifBlank {
    when (output.kind) {
        OutputKind.PHONE -> "Phone speaker"
        OutputKind.WIRED -> "Wired headphones"
        OutputKind.USB_DAC -> "USB audio"
        OutputKind.BLUETOOTH -> "Bluetooth"
        OutputKind.HDMI -> "TV or HDMI"
    }
}

@Composable
private fun StageSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        letterSpacing = 1.4.sp,
        color = LabColors.Secondary,
        modifier = modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun Footnote(text: String) {
    Text(
        text,
        fontFamily = InterFontFamily,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = LabColors.Secondary,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
    )
}