package com.myplayer.app.playback

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaRoute2Info
import android.media.MediaRouter2
import android.media.RouteDiscoveryPreference
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton

enum class MultiOutputScenario(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String
) {
    DEFAULT_SYSTEM(
        id = "default_system",
        title = "Standard Android Routing",
        subtitle = "Follows system default output & pauses when Reels/YouTube start",
        badge = "Default"
    ),
    SCENARIO_1_MYPLAYER_BT_REELS_PHONE(
        id = "myplayer_bt_reels_phone",
        title = "MyPlayer on Bluetooth • Reels/YouTube on Phone Speaker",
        subtitle = "Locks MyPlayer to Bluetooth Speaker while Reels, YouTube & Shorts play on Phone Speaker",
        badge = "BT + Phone"
    ),
    SCENARIO_2_MYPLAYER_SPEAKER_REELS_EARBUDS(
        id = "myplayer_speaker_reels_earbuds",
        title = "MyPlayer on Phone/Wired Speaker • Reels/YouTube on Earbuds",
        subtitle = "Locks MyPlayer to Phone/AUX/USB Speaker while Reels & YouTube play in Bluetooth Earbuds",
        badge = "Speaker + Buds"
    ),
    SCENARIO_3_DUAL_EXTERNAL_SINKS(
        id = "dual_speaker_and_earbuds",
        title = "Dual Connected Devices (BT Speaker + Earbuds Split)",
        subtitle = "Locks MyPlayer to your Speaker while connected Earbuds play Reels, YouTube & Shorts",
        badge = "Dual Split"
    );

    companion object {
        fun fromId(id: String?): MultiOutputScenario =
            entries.firstOrNull { it.id == id } ?: DEFAULT_SYSTEM
    }
}

enum class OutputDeviceCategory {
    PHONE_SPEAKER,
    EARPIECE,
    BLUETOOTH_A2DP,
    BLUETOOTH_LE,
    WIRED_AUX_HEADPHONES,
    USB_DAC_SPEAKER,
    HDMI_TV,
    OTHER_SINK
}

data class ConnectedAudioOutputDevice(
    val id: Int,
    val productName: String,
    val type: Int,
    val typeLabel: String,
    val category: OutputDeviceCategory,
    val address: String = "",
    val isPinnedByMyPlayer: Boolean = false,
    val isLikelySpeaker: Boolean = false
)

data class SystemRouteOption(
    val routeId: String,
    val name: String,
    val category: OutputDeviceCategory,
    val address: String = "",
    val isSelectedForOtherApps: Boolean = false,
    val isLikelySpeaker: Boolean = false
)

data class AudioOutputRouterState(
    val activeScenario: MultiOutputScenario = MultiOutputScenario.DEFAULT_SYSTEM,
    val ignoreAudioFocus: Boolean = false,
    val autoSyncExternalStream: Boolean = false,
    val independentAppVolume: Float = 1.0f,
    val pinnedDeviceId: Int? = null,
    val pinnedCategory: OutputDeviceCategory? = null,
    val connectedDevices: List<ConnectedAudioOutputDevice> = emptyList(),
    val otherAppsTargetRouteId: String? = null,
    val otherAppsTargetCategory: OutputDeviceCategory? = null,
    val otherAppsTargetName: String = "",
    val systemOutputRoutes: List<SystemRouteOption> = emptyList(),
    val activeMyPlayerOutputName: String = "System Default",
    val activeOtherAppsOutputName: String = "System Default",
    val isTrueDualSplitActive: Boolean = false,
    val needsManualSystemRouteSwitch: Boolean = false,
    val hasBluetoothPermission: Boolean = true,
    val activeRouteSummary: String = "System Default Output",
    val statusHint: String = "Standard Android audio routing active."
)

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AudioOutputRouterEntryPoint {
    fun audioOutputRouterManager(): AudioOutputRouterManager
}

/**
 * Samsung-style Separate Sound & Multi-Output Router for MyPlayer (Android 9–16+).
 *
 * Architecture:
 * 1. Unified Hilt Singleton: [getInstance] always resolves the single Hilt [SingletonComponent]
 *    instance via [EntryPointAccessors], eliminating split-instance state bugs between UI dialogs,
 *    deep links, [PlayerModule], and [MusicService].
 * 2. Track-Level Preferred Output Pinning: Locks primary [ExoPlayer], crossfade auxiliary
 *    [ExoPlayer] decks, and 4-Stem [AudioTrack] onto the user's chosen MyPlayer output device via
 *    `setPreferredAudioDevice` / `AudioTrack.setPreferredDevice`, protected via [isSplitOutputPinActive]
 *    so [BitPerfectUsbController] and [UsbDirectAudioSink] never wipe or hijack the route.
 * 3. System-Wide Secondary App Routing ([MediaRouter2]): Programmatically transfers Android's
 *    `SYSTEM_SESSION` (`SystemMediaRoute2Provider`) to Phone Built-in Speaker or a second connected
 *    Bluetooth Earbuds route so Instagram Reels, YouTube, and YouTube Shorts play on the secondary
 *    output even when MyPlayer moves to the background—never calling legacy `MediaRouter.selectRoute`
 *    (which causes foreground-only `FORCE_NO_BT_A2DP` flipping on Android 12–16).
 * 4. Seamless AudioFocus Coexistence: Keeps `handleAudioFocus = false` across startup and crossfade
 *    deck promotions whenever Separate Sound is active so Reels/YouTube/Shorts never pause MyPlayer.
 */
@OptIn(UnstableApi::class)
@Singleton
class AudioOutputRouterManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "AudioOutputRouter"
        private const val PREFS_NAME = "multi_output_router_prefs"
        private const val KEY_SCENARIO = "active_scenario"
        private const val KEY_IGNORE_FOCUS = "ignore_audio_focus"
        private const val KEY_AUTO_SYNC_EXTERNAL = "auto_sync_external_stream_v2"
        private const val KEY_APP_VOLUME = "independent_app_volume"
        private const val KEY_PINNED_CATEGORY = "pinned_device_category"
        private const val KEY_PINNED_DEVICE_ID = "pinned_device_id"
        private const val KEY_PINNED_ADDRESS = "pinned_device_address"
        private const val KEY_OTHER_APPS_ROUTE_ID = "other_apps_route_id"
        private const val KEY_OTHER_APPS_CATEGORY = "other_apps_category"
        private const val KEY_OTHER_APPS_NAME = "other_apps_name"
        private const val NO_DEVICE_ID = -999
        private const val MULTI_OUTPUT_ENABLED = true

        private val MAC_REGEX = Regex("([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}")

        private val SPEAKER_KEYWORDS = listOf(
            "speaker", "soundbar", "flip", "charge", "xtreme", "partybox", "boom",
            "go 2", "go 3", "go 4", "clip", "pulse", "marshall", "emberton", "kilburn",
            "stone", "aavante", "blitz", "rugby", "roam", "move", "era", "echo",
            "nest", "homepod", "srs-", "ult field", "wonderboom", "megaboom", "soundlink",
            "tribit", "stormbox", "soundcore", "motion", "select", "mini", "bar", "tv", "hdmi"
        )

        private val EARBUDS_KEYWORDS = listOf(
            "buds", "airpods", "pods", "ear", "headphone", "headset", "neckband",
            "rockerz", "airdopes", "immortal", "nirvana", "wf-", "wh-", "linkbuds",
            "enco", "bullets", "nord", "tws", "dots", "p40i", "liberty", "space",
            "momentum", "quietcomfort", "qc", "xm3", "xm4", "xm5", "tune", "wave", "live"
        )

        @Volatile
        private var instance: AudioOutputRouterManager? = null

        @Volatile
        var currentIndependentVolumeMultiplier: Float = 1.0f
            private set

        /**
         * True whenever Separate Sound actively pins MyPlayer to a specific output sink.
         * Checked by [BitPerfectUsbController] and [com.myplayer.app.playback.usb.UsbDirectAudioSink]
         * so USB controller updates never reset `ExoPlayer.setPreferredAudioDevice(null)`.
         */
        @Volatile
        var isSplitOutputPinActive: Boolean = false
            private set

        fun getInstance(context: Context): AudioOutputRouterManager {
            instance?.let { return it }
            val appCtx = context.applicationContext ?: context
            runCatching {
                EntryPointAccessors.fromApplication(
                    appCtx,
                    AudioOutputRouterEntryPoint::class.java
                ).audioOutputRouterManager()
            }.getOrNull()?.let { hiltInstance ->
                instance = hiltInstance
                return hiltInstance
            }
            return instance ?: synchronized(this) {
                instance ?: AudioOutputRouterManager(appCtx).also {
                    instance = it
                }
            }
        }

        fun attachAuxiliaryAudioTrack(track: AudioTrack) {
            instance?.registerAuxiliaryAudioTrack(track)
        }

        fun detachAuxiliaryAudioTrack(track: AudioTrack) {
            instance?.unregisterAuxiliaryAudioTrack(track)
        }
    }

    private val appContext: Context = context.applicationContext ?: context
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var attachedPlayer: ExoPlayer? = null
    private val auxiliaryPlayers = CopyOnWriteArrayList<ExoPlayer>()
    private val auxiliaryAudioTracks = Collections.newSetFromMap(
        Collections.synchronizedMap(WeakHashMap<AudioTrack, Boolean>())
    )

    private var baseAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .setUsage(C.USAGE_MEDIA)
        .build()

    // Idempotency tracking to prevent redundant AudioTrack recreation
    private var lastAppliedPlayer: ExoPlayer? = null
    private var lastAppliedIgnoreFocus: Boolean? = null
    private var lastAppliedDeviceId: Int = NO_DEVICE_ID
    private var lastExternalResyncRealtimeMs: Long = 0L
    private var lastSystemTransferAttemptMs: Long = 0L
    private var systemRouteMovedByMyPlayer: Boolean = false
    private var savedPinnedAddress: String = prefs.getString(KEY_PINNED_ADDRESS, "").orEmpty()

    // MediaRouter2 (API 30+) state for monitoring & transferring Android's SYSTEM_SESSION route
    private var mediaRouter2Obj: Any? = null
    private var mr2RouteCallbackObj: Any? = null
    private var mr2TransferCallbackObj: Any? = null
    private var mr2BoundWithBtPermission: Boolean = false

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<AudioOutputRouterState> = _state.asStateFlow()

    val isSplitRoutingActive: Boolean
        get() {
            if (!MULTI_OUTPUT_ENABLED) return false
            val s = _state.value
            return s.activeScenario != MultiOutputScenario.DEFAULT_SYSTEM || s.pinnedDeviceId != null
        }

    val shouldHandleStandardAudioFocus: Boolean
        get() = if (!MULTI_OUTPUT_ENABLED) true else !_state.value.ignoreAudioFocus

    private val debouncedCallbackRefreshRunnable = Runnable {
        refreshConnectedDevicesAndApplyRouting(forceReapply = true, attemptSystemTransfer = true)
    }

    private val externalPlaybackRouteSnapRunnable = Runnable {
        if (isSplitRoutingActive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasBluetoothRoutingPermission()) {
            refreshConnectedDevicesAndApplyRouting(forceReapply = false, attemptSystemTransfer = true)
        }
    }

    private val audioPlaybackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<android.media.AudioPlaybackConfiguration>?) {
            if (!isSplitRoutingActive || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
            // Immediately counter MediaRouterService.onAudioPlayerActiveStateChanged(restoreBluetoothA2dp)
            // within 90ms whenever Instagram Reels, YouTube, or Shorts starts a new AudioTrack!
            mainHandler.removeCallbacks(externalPlaybackRouteSnapRunnable)
            mainHandler.postDelayed(externalPlaybackRouteSnapRunnable, 90L)
        }
    }

    /**
     * Route Guardian: While Separate Sound is active, verifies every 2.5s that:
     * 1. MyPlayer's target hardware sink is still connected & pinned.
     * 2. Android's `SYSTEM_SESSION` route for Reels/YouTube has not drifted back onto MyPlayer's
     *    Bluetooth Speaker when Phone Speaker or a 2nd Earbuds device is targeted.
     */
    private val routeGuardianRunnable = object : Runnable {
        override fun run() {
            val s = _state.value
            if (s.activeScenario != MultiOutputScenario.DEFAULT_SYSTEM || s.pinnedDeviceId != null) {
                val rawSinks = getRawOutputSinks()
                val targetInfo = resolveTargetAudioDeviceInfo(
                    rawSinks = rawSinks,
                    scenario = s.activeScenario,
                    pinnedId = s.pinnedDeviceId,
                    pinnedCategory = s.pinnedCategory,
                    pinnedAddress = savedPinnedAddress
                )
                val targetId = targetInfo?.id ?: -1
                if (targetId != lastAppliedDeviceId) {
                    refreshConnectedDevicesAndApplyRouting(forceReapply = true, attemptSystemTransfer = true)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasBluetoothRoutingPermission()) {
                    refreshConnectedDevicesAndApplyRouting(forceReapply = false, attemptSystemTransfer = true)
                }
                mainHandler.postDelayed(this, 2500L)
            }
        }
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            mainHandler.removeCallbacks(debouncedCallbackRefreshRunnable)
            mainHandler.postDelayed(debouncedCallbackRefreshRunnable, 380L)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            mainHandler.removeCallbacks(debouncedCallbackRefreshRunnable)
            mainHandler.postDelayed(debouncedCallbackRefreshRunnable, 380L)
        }
    }

    private val playerPlaybackListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying && isSplitRoutingActive) {
                // Re-verify preferred device & system split route cleanly when playback starts
                refreshConnectedDevicesAndApplyRouting(forceReapply = false, attemptSystemTransfer = true)
            }
        }
    }

    init {
        instance = this
        if (MULTI_OUTPUT_ENABLED) {
            currentIndependentVolumeMultiplier = _state.value.independentAppVolume
            isSplitOutputPinActive = isSplitRoutingActive
            runCatching {
                audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
            }
            runCatching {
                audioManager.registerAudioPlaybackCallback(audioPlaybackCallback, mainHandler)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                initOrRebindMediaRouter2IfNeeded()
            }
            refreshConnectedDevicesAndApplyRouting(forceReapply = false, attemptSystemTransfer = isSplitRoutingActive)
            scheduleRouteGuardianIfNeeded()
        } else {
            currentIndependentVolumeMultiplier = 1.0f
            isSplitOutputPinActive = false
        }
    }

    private fun runOnMainImmediate(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    fun hasBluetoothRoutingPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val hasConnect = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
        val hasScan = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.BLUETOOTH_SCAN
        ) == PackageManager.PERMISSION_GRANTED
        return hasConnect && hasScan
    }

    fun onBluetoothPermissionsResult() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            initOrRebindMediaRouter2IfNeeded(forceRebind = true)
        }
        refreshConnectedDevicesAndApplyRouting(forceReapply = true, attemptSystemTransfer = true)
        mainHandler.postDelayed({
            refreshConnectedDevicesAndApplyRouting(forceReapply = true, attemptSystemTransfer = true)
        }, 350L)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun initOrRebindMediaRouter2IfNeeded(forceRebind: Boolean = false) {
        runCatching {
            val hasBtPerm = hasBluetoothRoutingPermission()
            val mr2 = (mediaRouter2Obj as? MediaRouter2) ?: MediaRouter2.getInstance(appContext).also {
                mediaRouter2Obj = it
            }
            if (!forceRebind && mr2RouteCallbackObj != null && mr2BoundWithBtPermission == hasBtPerm) {
                return
            }
            (mr2RouteCallbackObj as? MediaRouter2.RouteCallback)?.let { cb ->
                runCatching { mr2.unregisterRouteCallback(cb) }
            }
            (mr2TransferCallbackObj as? MediaRouter2.TransferCallback)?.let { cb ->
                runCatching { mr2.unregisterTransferCallback(cb) }
            }

            val routeCb = object : MediaRouter2.RouteCallback() {
                override fun onRoutesUpdated(routes: List<MediaRoute2Info>) {
                    refreshConnectedDevicesAndApplyRouting(
                        forceReapply = false,
                        attemptSystemTransfer = isSplitRoutingActive
                    )
                }
            }
            val transferCb = object : MediaRouter2.TransferCallback() {
                override fun onTransfer(
                    oldController: MediaRouter2.RoutingController,
                    newController: MediaRouter2.RoutingController
                ) {
                    // Whenever Android's SYSTEM_SESSION transfers (e.g., Reels/YouTube moved to Phone Speaker
                    // or 2nd Earbuds), immediately re-assert MyPlayer's pinned hardware device so MyPlayer's
                    // AudioTrack stays locked on its chosen Bluetooth Speaker!
                    refreshConnectedDevicesAndApplyRouting(
                        forceReapply = isSplitRoutingActive,
                        attemptSystemTransfer = false
                    )
                }

                override fun onTransferFailure(requestedRoute: MediaRoute2Info) {
                    Log.w(TAG, "MediaRouter2 transfer failed for route=${requestedRoute.id} (${requestedRoute.name})")
                    refreshConnectedDevicesAndApplyRouting(
                        forceReapply = false,
                        attemptSystemTransfer = false
                    )
                }
            }

            val pref = RouteDiscoveryPreference.Builder(
                listOf(MediaRoute2Info.FEATURE_LIVE_AUDIO),
                true
            ).build()
            val mainExec = ContextCompat.getMainExecutor(appContext)
            mr2.registerRouteCallback(mainExec, routeCb, pref)
            mr2.registerTransferCallback(mainExec, transferCb)
            mr2RouteCallbackObj = routeCb
            mr2TransferCallbackObj = transferCb
            mr2BoundWithBtPermission = hasBtPerm
        }.onFailure { e ->
            Log.w(TAG, "MediaRouter2 init skipped: ${e.message}")
        }
    }

    private fun loadInitialState(): AudioOutputRouterState {
        if (!MULTI_OUTPUT_ENABLED) {
            currentIndependentVolumeMultiplier = 1.0f
            isSplitOutputPinActive = false
            return AudioOutputRouterState()
        }
        val scenario = MultiOutputScenario.fromId(prefs.getString(KEY_SCENARIO, null))
        val ignoreFocus = prefs.getBoolean(KEY_IGNORE_FOCUS, scenario != MultiOutputScenario.DEFAULT_SYSTEM)
        val autoSync = prefs.getBoolean(KEY_AUTO_SYNC_EXTERNAL, false)
        val appVol = prefs.getFloat(KEY_APP_VOLUME, 1.0f).coerceIn(0.05f, 1.0f)
        val savedCat = prefs.getString(KEY_PINNED_CATEGORY, null)?.let { name ->
            runCatching { OutputDeviceCategory.valueOf(name) }.getOrNull()
        }
        val savedId = if (prefs.contains(KEY_PINNED_DEVICE_ID)) {
            prefs.getInt(KEY_PINNED_DEVICE_ID, -1).takeIf { it >= 0 }
        } else null
        val savedOtherRouteId = prefs.getString(KEY_OTHER_APPS_ROUTE_ID, null)?.takeIf { it.isNotBlank() }
        val savedOtherCat = prefs.getString(KEY_OTHER_APPS_CATEGORY, null)?.let { name ->
            runCatching { OutputDeviceCategory.valueOf(name) }.getOrNull()
        }
        val savedOtherName = prefs.getString(KEY_OTHER_APPS_NAME, "").orEmpty()

        currentIndependentVolumeMultiplier = appVol
        isSplitOutputPinActive = (scenario != MultiOutputScenario.DEFAULT_SYSTEM || savedId != null)
        return AudioOutputRouterState(
            activeScenario = scenario,
            ignoreAudioFocus = ignoreFocus,
            autoSyncExternalStream = autoSync,
            independentAppVolume = appVol,
            pinnedDeviceId = savedId,
            pinnedCategory = savedCat,
            otherAppsTargetRouteId = savedOtherRouteId,
            otherAppsTargetCategory = savedOtherCat,
            otherAppsTargetName = savedOtherName,
            hasBluetoothPermission = hasBluetoothRoutingPermission()
        )
    }

    fun attachExoPlayer(player: ExoPlayer, attributes: AudioAttributes) {
        this.attachedPlayer?.removeListener(playerPlaybackListener)
        this.attachedPlayer = player
        this.baseAudioAttributes = attributes
        this.lastAppliedPlayer = null
        this.lastAppliedIgnoreFocus = null
        this.lastAppliedDeviceId = NO_DEVICE_ID
        player.addListener(playerPlaybackListener)
        runOnMainImmediate {
            refreshConnectedDevicesAndApplyRouting(
                forceReapply = true,
                attemptSystemTransfer = isSplitRoutingActive
            )
            scheduleRouteGuardianIfNeeded()
        }
    }

    fun applyCurrentRouteToAuxiliaryPlayer(auxPlayer: ExoPlayer) {
        if (!auxiliaryPlayers.contains(auxPlayer)) {
            auxiliaryPlayers.add(auxPlayer)
        }
        val rawSinks = getRawOutputSinks()
        val current = _state.value
        val resolvedRawInfo: AudioDeviceInfo? = resolveTargetAudioDeviceInfo(
            rawSinks = rawSinks,
            scenario = current.activeScenario,
            pinnedId = current.pinnedDeviceId,
            pinnedCategory = current.pinnedCategory,
            pinnedAddress = savedPinnedAddress
        )
        runOnMainImmediate {
            runCatching {
                auxPlayer.setHandleAudioBecomingNoisy(!current.ignoreAudioFocus)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    if (resolvedRawInfo != null || !BitPerfectUsbController.isDirectUsbRoutingActive) {
                        auxPlayer.setPreferredAudioDevice(resolvedRawInfo)
                    }
                }
            }
        }
    }

    fun detachAuxiliaryPlayer(auxPlayer: ExoPlayer?) {
        if (auxPlayer != null) {
            auxiliaryPlayers.remove(auxPlayer)
        }
    }

    fun registerAuxiliaryAudioTrack(track: AudioTrack) {
        auxiliaryAudioTracks.add(track)
        if (!isSplitRoutingActive || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val current = _state.value
        val target = resolveTargetAudioDeviceInfo(
            rawSinks = getRawOutputSinks(),
            scenario = current.activeScenario,
            pinnedId = current.pinnedDeviceId,
            pinnedCategory = current.pinnedCategory,
            pinnedAddress = savedPinnedAddress
        )
        if (target != null) {
            runCatching { track.setPreferredDevice(target) }
        }
    }

    fun unregisterAuxiliaryAudioTrack(track: AudioTrack) {
        auxiliaryAudioTracks.remove(track)
    }

    fun setIgnoreAudioFocus(ignore: Boolean) {
        if (!MULTI_OUTPUT_ENABLED) return
        prefs.edit().putBoolean(KEY_IGNORE_FOCUS, ignore).apply()
        _state.update { it.copy(ignoreAudioFocus = ignore) }
        refreshConnectedDevicesAndApplyRouting(forceReapply = false, attemptSystemTransfer = false)
    }

    fun setAutoSyncExternalStream(enabled: Boolean) {
        if (!MULTI_OUTPUT_ENABLED) return
        prefs.edit().putBoolean(KEY_AUTO_SYNC_EXTERNAL, enabled).apply()
        _state.update { it.copy(autoSyncExternalStream = enabled) }
    }

    fun setIndependentAppVolume(volume: Float) {
        if (!MULTI_OUTPUT_ENABLED) return
        val clamped = volume.coerceIn(0.05f, 1.0f)
        currentIndependentVolumeMultiplier = clamped
        prefs.edit().putFloat(KEY_APP_VOLUME, clamped).apply()
        _state.update { it.copy(independentAppVolume = clamped) }
        runOnMainImmediate {
            attachedPlayer?.let { player ->
                val currentVol = player.volume
                player.volume = currentVol
            }
        }
    }

    /**
     * Applies one of the Separate Sound presets (or restores Standard Android Routing).
     */
    fun applyScenario(scenario: MultiOutputScenario) {
        if (!MULTI_OUTPUT_ENABLED) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            initOrRebindMediaRouter2IfNeeded()
        }
        val shouldIgnoreFocus = scenario != MultiOutputScenario.DEFAULT_SYSTEM
        val targetMyPlayerCat: OutputDeviceCategory? = when (scenario) {
            MultiOutputScenario.DEFAULT_SYSTEM -> null
            MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE -> OutputDeviceCategory.BLUETOOTH_A2DP
            MultiOutputScenario.SCENARIO_2_MYPLAYER_SPEAKER_REELS_EARBUDS -> OutputDeviceCategory.PHONE_SPEAKER
            MultiOutputScenario.SCENARIO_3_DUAL_EXTERNAL_SINKS -> null
        }
        val targetOtherAppsCat: OutputDeviceCategory? = when (scenario) {
            MultiOutputScenario.DEFAULT_SYSTEM -> null
            MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE -> OutputDeviceCategory.PHONE_SPEAKER
            MultiOutputScenario.SCENARIO_2_MYPLAYER_SPEAKER_REELS_EARBUDS -> OutputDeviceCategory.BLUETOOTH_A2DP
            MultiOutputScenario.SCENARIO_3_DUAL_EXTERNAL_SINKS -> OutputDeviceCategory.BLUETOOTH_A2DP
        }

        savedPinnedAddress = ""
        isSplitOutputPinActive = scenario != MultiOutputScenario.DEFAULT_SYSTEM

        prefs.edit()
            .putString(KEY_SCENARIO, scenario.id)
            .putBoolean(KEY_IGNORE_FOCUS, shouldIgnoreFocus)
            .remove(KEY_PINNED_DEVICE_ID)
            .remove(KEY_PINNED_ADDRESS)
            .remove(KEY_OTHER_APPS_ROUTE_ID)
            .remove(KEY_OTHER_APPS_NAME)
            .apply {
                if (targetMyPlayerCat != null) putString(KEY_PINNED_CATEGORY, targetMyPlayerCat.name)
                else remove(KEY_PINNED_CATEGORY)
                if (targetOtherAppsCat != null) putString(KEY_OTHER_APPS_CATEGORY, targetOtherAppsCat.name)
                else remove(KEY_OTHER_APPS_CATEGORY)
            }
            .apply()

        _state.update {
            it.copy(
                activeScenario = scenario,
                ignoreAudioFocus = shouldIgnoreFocus,
                pinnedDeviceId = null,
                pinnedCategory = targetMyPlayerCat,
                otherAppsTargetRouteId = null,
                otherAppsTargetCategory = targetOtherAppsCat,
                otherAppsTargetName = ""
            )
        }

        if (scenario == MultiOutputScenario.DEFAULT_SYSTEM) {
            restoreDefaultSystemMediaRouteIfNeeded()
        }

        refreshConnectedDevicesAndApplyRouting(forceReapply = true, attemptSystemTransfer = true)
        scheduleRouteGuardianIfNeeded()

        if (scenario != MultiOutputScenario.DEFAULT_SYSTEM) {
            mainHandler.postDelayed({
                refreshConnectedDevicesAndApplyRouting(forceReapply = true, attemptSystemTransfer = true)
            }, 300L)
            mainHandler.postDelayed({
                refreshConnectedDevicesAndApplyRouting(forceReapply = true, attemptSystemTransfer = false)
            }, 800L)
        }
    }

    /**
     * Samsung-style Picker 1: Explicitly selects which output device plays **MyPlayer**,
     * and automatically chooses a separate output for Reels / YouTube / Shorts (2nd connected
     * Earbuds if available, otherwise Phone Built-in Speaker).
     */
    fun selectMyPlayerOutputDevice(device: ConnectedAudioOutputDevice?) {
        pinSpecificDevice(device, keepScenario = null)
    }

    /**
     * Samsung-style Picker 2: Explicitly selects which output route plays **Other Apps**
     * (Instagram Reels, YouTube, YouTube Shorts) via Android's `SYSTEM_SESSION` ([MediaRouter2]),
     * while keeping MyPlayer locked onto its separate output device!
     */
    fun selectOtherAppsOutputRoute(route: SystemRouteOption) {
        if (!MULTI_OUTPUT_ENABLED) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            initOrRebindMediaRouter2IfNeeded()
        }

        val current = _state.value
        val rawSinks = getRawOutputSinks()
        val mappedDevices = mapRawSinksToUiDevices(rawSinks)

        // If Separate Sound wasn't enabled yet or MyPlayer would collide with the newly picked
        // Other-Apps route, automatically pick the best complementary device for MyPlayer!
        var nextScenario = current.activeScenario
        var nextPinnedId = current.pinnedDeviceId
        var nextPinnedCat = current.pinnedCategory

        val currentMyPlayerInfo = resolveTargetAudioDeviceInfo(
            rawSinks = rawSinks,
            scenario = nextScenario,
            pinnedId = nextPinnedId,
            pinnedCategory = nextPinnedCat,
            pinnedAddress = savedPinnedAddress
        )
        val currentMyPlayerDev = mappedDevices.firstOrNull { it.id == currentMyPlayerInfo?.id }

        if (nextScenario == MultiOutputScenario.DEFAULT_SYSTEM ||
            currentMyPlayerDev == null ||
            areSamePhysicalOutput(currentMyPlayerDev, route)
        ) {
            val complementary = mappedDevices.firstOrNull { dev ->
                !areSamePhysicalOutput(dev, route) &&
                    dev.category != OutputDeviceCategory.EARPIECE &&
                    (dev.category == OutputDeviceCategory.BLUETOOTH_A2DP ||
                        dev.category == OutputDeviceCategory.BLUETOOTH_LE ||
                        dev.category == OutputDeviceCategory.WIRED_AUX_HEADPHONES ||
                        dev.category == OutputDeviceCategory.USB_DAC_SPEAKER)
            } ?: mappedDevices.firstOrNull { dev ->
                !areSamePhysicalOutput(dev, route) && dev.category != OutputDeviceCategory.EARPIECE
            }

            if (complementary != null) {
                nextPinnedId = complementary.id
                nextPinnedCat = complementary.category
                savedPinnedAddress = complementary.address
                nextScenario = when {
                    route.category == OutputDeviceCategory.PHONE_SPEAKER ->
                        MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE
                    complementary.category == OutputDeviceCategory.PHONE_SPEAKER ->
                        MultiOutputScenario.SCENARIO_2_MYPLAYER_SPEAKER_REELS_EARBUDS
                    else ->
                        MultiOutputScenario.SCENARIO_3_DUAL_EXTERNAL_SINKS
                }
            }
        }

        isSplitOutputPinActive = true
        prefs.edit()
            .putString(KEY_SCENARIO, nextScenario.id)
            .putBoolean(KEY_IGNORE_FOCUS, true)
            .putString(KEY_OTHER_APPS_ROUTE_ID, route.routeId)
            .putString(KEY_OTHER_APPS_CATEGORY, route.category.name)
            .putString(KEY_OTHER_APPS_NAME, route.name)
            .apply {
                if (nextPinnedId != null) putInt(KEY_PINNED_DEVICE_ID, nextPinnedId)
                if (nextPinnedCat != null) putString(KEY_PINNED_CATEGORY, nextPinnedCat.name)
                if (savedPinnedAddress.isNotBlank()) putString(KEY_PINNED_ADDRESS, savedPinnedAddress)
            }
            .apply()

        _state.update {
            it.copy(
                activeScenario = nextScenario,
                ignoreAudioFocus = true,
                pinnedDeviceId = nextPinnedId,
                pinnedCategory = nextPinnedCat,
                otherAppsTargetRouteId = route.routeId,
                otherAppsTargetCategory = route.category,
                otherAppsTargetName = route.name
            )
        }

        refreshConnectedDevicesAndApplyRouting(forceReapply = true, attemptSystemTransfer = true)
        scheduleRouteGuardianIfNeeded()

        mainHandler.postDelayed({
            refreshConnectedDevicesAndApplyRouting(forceReapply = true, attemptSystemTransfer = false)
        }, 320L)
    }

    /**
     * Pins MyPlayer directly to a specific hardware [ConnectedAudioOutputDevice] chosen from the live list,
     * and automatically routes Other Apps (Reels / YouTube / Shorts) to a complementary secondary output.
     */
    fun pinSpecificDevice(
        device: ConnectedAudioOutputDevice?,
        keepScenario: MultiOutputScenario? = null
    ) {
        if (!MULTI_OUTPUT_ENABLED) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            initOrRebindMediaRouter2IfNeeded()
        }
        if (device == null) {
            applyScenario(MultiOutputScenario.DEFAULT_SYSTEM)
            return
        }

        val allExternal = _state.value.connectedDevices.filter {
            it.category != OutputDeviceCategory.PHONE_SPEAKER &&
                it.category != OutputDeviceCategory.EARPIECE
        }
        val secondExternal = allExternal.firstOrNull { it.id != device.id }

        val inferredScenario = keepScenario ?: when {
            device.category == OutputDeviceCategory.PHONE_SPEAKER ||
                device.category == OutputDeviceCategory.EARPIECE ->
                MultiOutputScenario.SCENARIO_2_MYPLAYER_SPEAKER_REELS_EARBUDS
            secondExternal != null ->
                MultiOutputScenario.SCENARIO_3_DUAL_EXTERNAL_SINKS
            device.category == OutputDeviceCategory.BLUETOOTH_A2DP ||
                device.category == OutputDeviceCategory.BLUETOOTH_LE ->
                MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE
            else ->
                MultiOutputScenario.SCENARIO_3_DUAL_EXTERNAL_SINKS
        }

        // Choose complementary Other-Apps target unless user already chose a non-conflicting route
        val currentOtherId = _state.value.otherAppsTargetRouteId
        val currentRoutes = _state.value.systemOutputRoutes
        val existingOtherRoute = currentRoutes.firstOrNull { it.routeId == currentOtherId }
        val keepExistingOther = existingOtherRoute != null && !areSamePhysicalOutput(device, existingOtherRoute)

        val autoOtherRoute: SystemRouteOption? = if (keepExistingOther) {
            existingOtherRoute
        } else {
            // Prefer a 2nd connected Earbuds/Bluetooth route if MyPlayer is on Speaker (or vice versa),
            // otherwise route Reels/YouTube/Shorts to Phone Built-in Speaker!
            currentRoutes.firstOrNull { opt ->
                !areSamePhysicalOutput(device, opt) &&
                    opt.category != OutputDeviceCategory.PHONE_SPEAKER &&
                    opt.category != OutputDeviceCategory.EARPIECE
            } ?: currentRoutes.firstOrNull { opt ->
                opt.category == OutputDeviceCategory.PHONE_SPEAKER && !areSamePhysicalOutput(device, opt)
            }
        }

        val nextOtherCat = autoOtherRoute?.category ?: when (inferredScenario) {
            MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE -> OutputDeviceCategory.PHONE_SPEAKER
            MultiOutputScenario.SCENARIO_2_MYPLAYER_SPEAKER_REELS_EARBUDS -> OutputDeviceCategory.BLUETOOTH_A2DP
            MultiOutputScenario.SCENARIO_3_DUAL_EXTERNAL_SINKS ->
                secondExternal?.category ?: OutputDeviceCategory.PHONE_SPEAKER
            MultiOutputScenario.DEFAULT_SYSTEM -> null
        }

        savedPinnedAddress = device.address
        isSplitOutputPinActive = true

        prefs.edit()
            .putString(KEY_SCENARIO, inferredScenario.id)
            .putBoolean(KEY_IGNORE_FOCUS, true)
            .putInt(KEY_PINNED_DEVICE_ID, device.id)
            .putString(KEY_PINNED_CATEGORY, device.category.name)
            .putString(KEY_PINNED_ADDRESS, device.address)
            .apply {
                if (autoOtherRoute != null) {
                    putString(KEY_OTHER_APPS_ROUTE_ID, autoOtherRoute.routeId)
                    putString(KEY_OTHER_APPS_NAME, autoOtherRoute.name)
                } else {
                    remove(KEY_OTHER_APPS_ROUTE_ID)
                    remove(KEY_OTHER_APPS_NAME)
                }
                if (nextOtherCat != null) putString(KEY_OTHER_APPS_CATEGORY, nextOtherCat.name)
                else remove(KEY_OTHER_APPS_CATEGORY)
            }
            .apply()

        _state.update {
            it.copy(
                activeScenario = inferredScenario,
                ignoreAudioFocus = true,
                pinnedDeviceId = device.id,
                pinnedCategory = device.category,
                otherAppsTargetRouteId = autoOtherRoute?.routeId,
                otherAppsTargetCategory = nextOtherCat,
                otherAppsTargetName = autoOtherRoute?.name.orEmpty()
            )
        }

        refreshConnectedDevicesAndApplyRouting(forceReapply = true, attemptSystemTransfer = true)
        scheduleRouteGuardianIfNeeded()

        mainHandler.postDelayed({
            refreshConnectedDevicesAndApplyRouting(forceReapply = true, attemptSystemTransfer = false)
        }, 320L)
    }

    /**
     * Refreshes connected sinks & MediaRouter2 system routes, pins MyPlayer's AudioTrack,
     * and optionally transfers Android's `SYSTEM_SESSION` route for Reels / YouTube / Shorts.
     */
    fun refreshConnectedDevicesAndApplyRouting(
        forceReapply: Boolean = false,
        attemptSystemTransfer: Boolean = false
    ) {
        if (!MULTI_OUTPUT_ENABLED) return
        val hasBtPerm = hasBluetoothRoutingPermission()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasBtPerm && !mr2BoundWithBtPermission) {
            initOrRebindMediaRouter2IfNeeded(forceReapply)
        }

        val rawSinks = getRawOutputSinks()
        val mapped = mapRawSinksToUiDevices(rawSinks)
        val current = _state.value

        val resolvedRawInfo: AudioDeviceInfo? = resolveTargetAudioDeviceInfo(
            rawSinks = rawSinks,
            scenario = current.activeScenario,
            pinnedId = current.pinnedDeviceId,
            pinnedCategory = current.pinnedCategory,
            pinnedAddress = savedPinnedAddress
        )

        val splitActive = current.activeScenario != MultiOutputScenario.DEFAULT_SYSTEM || current.pinnedDeviceId != null
        isSplitOutputPinActive = splitActive && resolvedRawInfo != null
        val targetDeviceId = resolvedRawInfo?.id ?: -1

        runOnMainImmediate {
            val player = attachedPlayer
            if (player != null) {
                val playerChanged = (lastAppliedPlayer !== player)
                val focusChanged = (lastAppliedIgnoreFocus != current.ignoreAudioFocus)
                val deviceChanged = (lastAppliedDeviceId != targetDeviceId)

                if (playerChanged || focusChanged) {
                    runCatching {
                        player.setAudioAttributes(baseAudioAttributes, /* handleAudioFocus = */ !current.ignoreAudioFocus)
                        player.setHandleAudioBecomingNoisy(!current.ignoreAudioFocus)
                        lastAppliedIgnoreFocus = current.ignoreAudioFocus
                        Log.d(TAG, "Applied handleAudioFocus=${!current.ignoreAudioFocus}")
                    }.onFailure { e ->
                        Log.w(TAG, "Error updating AudioAttributes: ${e.message}")
                    }
                }

                if (playerChanged || deviceChanged || forceReapply) {
                    runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            if (resolvedRawInfo != null || !BitPerfectUsbController.isDirectUsbRoutingActive) {
                                player.setPreferredAudioDevice(resolvedRawInfo)
                                for (aux in auxiliaryPlayers) {
                                    runCatching { aux.setPreferredAudioDevice(resolvedRawInfo) }
                                }
                            }
                            synchronized(auxiliaryAudioTracks) {
                                for (track in auxiliaryAudioTracks) {
                                    runCatching { track.setPreferredDevice(resolvedRawInfo) }
                                }
                            }
                            lastAppliedDeviceId = targetDeviceId
                            Log.d(TAG, "Pinned MyPlayer to deviceId=$targetDeviceId (${resolvedRawInfo?.productName})")
                        }
                    }.onFailure { e ->
                        Log.w(TAG, "Error setting preferred audio device: ${e.message}")
                    }
                }
                lastAppliedPlayer = player
            }
        }

        val resolvedId = resolvedRawInfo?.id
        val updatedDevices = mapped.map { dev ->
            dev.copy(isPinnedByMyPlayer = (resolvedId != null && dev.id == resolvedId))
        }
        val pinnedDeviceObj = updatedDevices.firstOrNull { it.isPinnedByMyPlayer }

        // Query & optionally transfer MediaRouter2 SYSTEM_SESSION for Reels / YouTube / Shorts
        var systemRoutes: List<SystemRouteOption> = buildFallbackSystemRoutes(updatedDevices)
        var selectedOtherRoute: SystemRouteOption? = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (attemptSystemTransfer && splitActive) {
                tryTransferSystemSessionForOtherApps(
                    myPlayerDevice = pinnedDeviceObj,
                    desiredRouteId = current.otherAppsTargetRouteId,
                    desiredCategory = current.otherAppsTargetCategory,
                    scenario = current.activeScenario
                )
            }
            val mr2Snapshot = queryMediaRouter2SystemRoutes(updatedDevices)
            if (mr2Snapshot.isNotEmpty()) {
                systemRoutes = mr2Snapshot
            }
            selectedOtherRoute = systemRoutes.firstOrNull { it.isSelectedForOtherApps }
        } else {
            selectedOtherRoute = systemRoutes.firstOrNull { it.isSelectedForOtherApps }
        }

        val myPlayerOutputLabel = pinnedDeviceObj?.productName ?: "System Default Output"
        val otherAppsOutputLabel = selectedOtherRoute?.name
            ?: current.otherAppsTargetName.ifBlank { "System Default Output" }

        val trueDualSplit = splitActive &&
            pinnedDeviceObj != null &&
            selectedOtherRoute != null &&
            !areSamePhysicalOutput(pinnedDeviceObj, selectedOtherRoute)

        val needsManualSwitch = splitActive &&
            pinnedDeviceObj != null &&
            selectedOtherRoute != null &&
            areSamePhysicalOutput(pinnedDeviceObj, selectedOtherRoute) &&
            updatedDevices.size >= 2

        val summaryText = when {
            trueDualSplit ->
                "MyPlayer -> ${shortDeviceName(pinnedDeviceObj.productName)} • Reels/YT -> ${selectedOtherRoute.name}"
            pinnedDeviceObj != null ->
                "MyPlayer -> ${pinnedDeviceObj.productName}" +
                    if (current.ignoreAudioFocus) " • Simultaneous ON" else ""
            current.ignoreAudioFocus ->
                "Simultaneous Playback ON (Never pauses on Reels/YouTube)"
            else ->
                "Standard Android Routing (Default Audio Focus)"
        }

        val hintText = buildStatusHint(
            scenario = current.activeScenario,
            pinned = pinnedDeviceObj,
            selectedOtherRoute = selectedOtherRoute,
            allDevices = updatedDevices,
            ignoreFocus = current.ignoreAudioFocus,
            trueDualSplit = trueDualSplit,
            needsManualSwitch = needsManualSwitch,
            hasBtPermission = hasBtPerm
        )

        _state.update {
            it.copy(
                connectedDevices = updatedDevices,
                systemOutputRoutes = systemRoutes,
                activeMyPlayerOutputName = myPlayerOutputLabel,
                activeOtherAppsOutputName = otherAppsOutputLabel,
                isTrueDualSplitActive = trueDualSplit,
                needsManualSystemRouteSwitch = needsManualSwitch,
                hasBluetoothPermission = hasBtPerm,
                activeRouteSummary = summaryText,
                statusHint = hintText
            )
        }
    }

    /**
     * Re-asserts MyPlayer's preferred hardware sink and re-triggers `SYSTEM_SESSION` separation
     * without stealing `AudioFocus` or pausing Instagram Reels / YouTube Shorts!
     */
    fun resyncExternalAudioStreams(silent: Boolean = false) {
        if (!MULTI_OUTPUT_ENABLED) return
        val now = SystemClock.elapsedRealtime()
        if (silent && (now - lastExternalResyncRealtimeMs) < 3000L) {
            return
        }
        lastExternalResyncRealtimeMs = now

        runOnMainImmediate {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                initOrRebindMediaRouter2IfNeeded(forceRebind = true)
            }
            refreshConnectedDevicesAndApplyRouting(forceReapply = true, attemptSystemTransfer = true)
            mainHandler.postDelayed({
                refreshConnectedDevicesAndApplyRouting(forceReapply = true, attemptSystemTransfer = false)
            }, 280L)

            if (!silent) {
                val s = _state.value
                val msg = if (s.isTrueDualSplitActive) {
                    "Verified Split: MyPlayer on ${shortDeviceName(s.activeMyPlayerOutputName)} • Reels/YouTube on ${s.activeOtherAppsOutputName}"
                } else {
                    "Re-locked MyPlayer output route & refreshed system streams"
                }
                Toast.makeText(appContext, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun collectAllMediaRouter2Routes(): Pair<List<MediaRoute2Info>, Set<String>> {
        val mr2 = (mediaRouter2Obj as? MediaRouter2) ?: MediaRouter2.getInstance(appContext).also {
            mediaRouter2Obj = it
        }
        val sysCtrl = mr2.systemController
        val selected = runCatching { sysCtrl.selectedRoutes }.getOrDefault(emptyList())
        val transferable = runCatching { sysCtrl.transferableRoutes }.getOrDefault(emptyList())
        val discovered = runCatching { mr2.routes }.getOrDefault(emptyList())

        val byId = LinkedHashMap<String, MediaRoute2Info>()
        for (r in selected + transferable + discovered) {
            if (!r.isSystemRoute && !r.id.contains("SystemMediaRoute2Provider", ignoreCase = true) &&
                !r.id.contains("BUILTIN_SPEAKER", ignoreCase = true) &&
                !r.id.contains("DEFAULT_ROUTE", ignoreCase = true) &&
                MAC_REGEX.find(r.id) == null
            ) {
                continue
            }
            byId.putIfAbsent(r.id, r)
        }
        val selectedIds = selected.map { it.id }.toSet()
        return Pair(byId.values.toList(), selectedIds)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun queryMediaRouter2SystemRoutes(
        connectedDevices: List<ConnectedAudioOutputDevice>
    ): List<SystemRouteOption> {
        return runCatching {
            val (routes, selectedIds) = collectAllMediaRouter2Routes()
            val options = mutableListOf<SystemRouteOption>()
            val seenKeys = mutableSetOf<String>()

            for (r in routes) {
                val cat = categorizeMediaRoute2Info(r)
                val rawName = r.name?.toString()?.trim().orEmpty()
                val mac = MAC_REGEX.find(r.id)?.value.orEmpty()
                val displayName = when {
                    cat == OutputDeviceCategory.PHONE_SPEAKER -> "Phone Built-in Speaker"
                    rawName.isNotBlank() -> rawName
                    mac.isNotBlank() -> connectedDevices.firstOrNull {
                        it.address.equals(mac, ignoreCase = true)
                    }?.productName ?: "Bluetooth Audio ($mac)"
                    else -> "System Audio Output"
                }
                val isSelected = r.id in selectedIds
                val likelySpeaker = isDeviceLikelySpeaker(cat, 0, displayName)
                val key = "${cat.name}_${mac.ifBlank { displayName.lowercase() }}"
                if (seenKeys.add(key)) {
                    options.add(
                        SystemRouteOption(
                            routeId = r.id,
                            name = displayName,
                            category = cat,
                            address = mac,
                            isSelectedForOtherApps = isSelected,
                            isLikelySpeaker = likelySpeaker
                        )
                    )
                }
            }

            // Also surface any 2nd connected Bluetooth A2DP/LE audio device from BluetoothManager
            // if it is paired & connected at profile level so the user sees all connected earbuds/speakers.
            if (hasBluetoothRoutingPermission()) {
                val btMgr = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                val connectedBt = runCatching {
                    btMgr?.getConnectedDevices(BluetoothProfile.GATT).orEmpty()
                }.getOrDefault(emptyList())
                val adapterBondedConnected = runCatching {
                    btMgr?.adapter?.bondedDevices.orEmpty().filter { dev ->
                        runCatching {
                            val m = dev.javaClass.getMethod("isConnected")
                            (m.invoke(dev) as? Boolean) == true
                        }.getOrDefault(false)
                    }
                }.getOrDefault(emptyList())

                for (btDev in (connectedBt + adapterBondedConnected)) {
                    val addr = runCatching { btDev.address.orEmpty() }.getOrDefault("")
                    val name = runCatching { btDev.name?.trim().orEmpty() }.getOrDefault("")
                    if (addr.isBlank() || name.isBlank()) continue
                    if (options.any { it.address.equals(addr, ignoreCase = true) || it.name.equals(name, ignoreCase = true) }) {
                        continue
                    }
                    // Verify this device is an audio/major-audio-video class device
                    val isAudio = runCatching {
                        val major = btDev.bluetoothClass?.majorDeviceClass
                        major == android.bluetooth.BluetoothClass.Device.Major.AUDIO_VIDEO ||
                            EARBUDS_KEYWORDS.any { name.lowercase().contains(it) } ||
                            SPEAKER_KEYWORDS.any { name.lowercase().contains(it) }
                    }.getOrDefault(false)
                    if (!isAudio) continue

                    val matchingMr2 = routes.firstOrNull { it.id.contains(addr, ignoreCase = true) }
                    options.add(
                        SystemRouteOption(
                            routeId = matchingMr2?.id ?: addr,
                            name = name,
                            category = OutputDeviceCategory.BLUETOOTH_A2DP,
                            address = addr,
                            isSelectedForOtherApps = matchingMr2 != null && matchingMr2.id in selectedIds,
                            isLikelySpeaker = isDeviceLikelySpeaker(OutputDeviceCategory.BLUETOOTH_A2DP, 0, name)
                        )
                    )
                }
            }

            options
        }.getOrDefault(emptyList())
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun tryTransferSystemSessionForOtherApps(
        myPlayerDevice: ConnectedAudioOutputDevice?,
        desiredRouteId: String?,
        desiredCategory: OutputDeviceCategory?,
        scenario: MultiOutputScenario
    ) {
        runCatching {
            val mr2 = (mediaRouter2Obj as? MediaRouter2) ?: MediaRouter2.getInstance(appContext).also {
                mediaRouter2Obj = it
            }
            val (routes, selectedIds) = collectAllMediaRouter2Routes()
            if (routes.isEmpty()) return

            val targetRoute: MediaRoute2Info? = when {
                // 1. Explicit route picked by user for Other Apps (Reels / YouTube / Shorts)
                !desiredRouteId.isNullOrBlank() -> {
                    routes.firstOrNull { r ->
                        r.id == desiredRouteId ||
                            r.id.endsWith(":$desiredRouteId", ignoreCase = true) ||
                            (MAC_REGEX.find(desiredRouteId)?.value?.let { mac ->
                                r.id.contains(mac, ignoreCase = true)
                            } == true)
                    }
                }

                // 2. Scenario 1 (or MyPlayer on single BT device -> Reels/YouTube on Phone Speaker)
                scenario == MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE ||
                    desiredCategory == OutputDeviceCategory.PHONE_SPEAKER -> {
                    routes.firstOrNull { categorizeMediaRoute2Info(it) == OutputDeviceCategory.PHONE_SPEAKER }
                }

                // 3. Scenario 2 (MyPlayer on Phone/Wired Speaker -> Reels/YouTube on Bluetooth Earbuds)
                scenario == MultiOutputScenario.SCENARIO_2_MYPLAYER_SPEAKER_REELS_EARBUDS -> {
                    routes.firstOrNull { r ->
                        val cat = categorizeMediaRoute2Info(r)
                        (cat == OutputDeviceCategory.BLUETOOTH_A2DP || cat == OutputDeviceCategory.BLUETOOTH_LE) &&
                            (myPlayerDevice == null || !isRouteMatchingDevice(r, myPlayerDevice))
                    }
                }

                // 4. Scenario 3 (Dual External Devices: MyPlayer on BT/Wired Speaker -> Reels/YouTube on 2nd Earbuds,
                //    or Phone Speaker if only 1 external Bluetooth speaker is currently connected)
                scenario == MultiOutputScenario.SCENARIO_3_DUAL_EXTERNAL_SINKS -> {
                    routes.firstOrNull { r ->
                        val cat = categorizeMediaRoute2Info(r)
                        cat != OutputDeviceCategory.PHONE_SPEAKER &&
                            cat != OutputDeviceCategory.EARPIECE &&
                            (myPlayerDevice == null || !isRouteMatchingDevice(r, myPlayerDevice))
                    } ?: routes.firstOrNull { r ->
                        categorizeMediaRoute2Info(r) == OutputDeviceCategory.PHONE_SPEAKER &&
                            (myPlayerDevice == null || !isRouteMatchingDevice(r, myPlayerDevice))
                    }
                }

                else -> null
            }

            if (targetRoute != null && targetRoute.id !in selectedIds) {
                lastSystemTransferAttemptMs = SystemClock.elapsedRealtime()
                Log.d(TAG, "Transferring SYSTEM_SESSION (Other Apps) to route=${targetRoute.id} (${targetRoute.name})")
                mr2.transferTo(targetRoute)
                systemRouteMovedByMyPlayer = true
            }
        }.onFailure { e ->
            Log.w(TAG, "MediaRouter2 transferTo skipped: ${e.message}")
        }
    }

    private fun restoreDefaultSystemMediaRouteIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !systemRouteMovedByMyPlayer) return
        runCatching {
            val mr2 = (mediaRouter2Obj as? MediaRouter2) ?: return
            val (routes, selectedIds) = collectAllMediaRouter2Routes()
            val btOrExternal = routes.firstOrNull { r ->
                val cat = categorizeMediaRoute2Info(r)
                cat == OutputDeviceCategory.BLUETOOTH_A2DP ||
                    cat == OutputDeviceCategory.BLUETOOTH_LE ||
                    cat == OutputDeviceCategory.WIRED_AUX_HEADPHONES ||
                    cat == OutputDeviceCategory.USB_DAC_SPEAKER
            }
            if (btOrExternal != null && btOrExternal.id !in selectedIds) {
                mr2.transferTo(btOrExternal)
            }
            systemRouteMovedByMyPlayer = false
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun categorizeMediaRoute2Info(route: MediaRoute2Info): OutputDeviceCategory {
        if (Build.VERSION.SDK_INT >= 34) {
            when (route.type) {
                MediaRoute2Info.TYPE_BUILTIN_SPEAKER -> return OutputDeviceCategory.PHONE_SPEAKER
                MediaRoute2Info.TYPE_BLUETOOTH_A2DP -> return OutputDeviceCategory.BLUETOOTH_A2DP
                MediaRoute2Info.TYPE_BLE_HEADSET -> return OutputDeviceCategory.BLUETOOTH_LE
                MediaRoute2Info.TYPE_WIRED_HEADSET,
                MediaRoute2Info.TYPE_WIRED_HEADPHONES -> return OutputDeviceCategory.WIRED_AUX_HEADPHONES
                MediaRoute2Info.TYPE_USB_DEVICE,
                MediaRoute2Info.TYPE_USB_ACCESSORY,
                MediaRoute2Info.TYPE_USB_HEADSET -> return OutputDeviceCategory.USB_DAC_SPEAKER
                MediaRoute2Info.TYPE_HDMI,
                MediaRoute2Info.TYPE_HDMI_ARC,
                MediaRoute2Info.TYPE_HDMI_EARC -> return OutputDeviceCategory.HDMI_TV
            }
        }
        val idUpper = route.id.uppercase()
        val nameLower = route.name?.toString()?.lowercase().orEmpty()
        return when {
            idUpper.contains("BUILTIN_SPEAKER") ||
                idUpper.contains("DEFAULT_ROUTE") ||
                nameLower == "phone" ||
                nameLower.contains("phone speaker") ||
                nameLower.contains("this phone") -> OutputDeviceCategory.PHONE_SPEAKER
            idUpper.contains("WIRED") || idUpper.contains("HEADPHONE") -> OutputDeviceCategory.WIRED_AUX_HEADPHONES
            idUpper.contains("USB") -> OutputDeviceCategory.USB_DAC_SPEAKER
            idUpper.contains("BLE") -> OutputDeviceCategory.BLUETOOTH_LE
            MAC_REGEX.find(route.id) != null || idUpper.contains("BLUETOOTH") -> OutputDeviceCategory.BLUETOOTH_A2DP
            else -> OutputDeviceCategory.OTHER_SINK
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun isRouteMatchingDevice(route: MediaRoute2Info, device: ConnectedAudioOutputDevice): Boolean {
        val routeCat = categorizeMediaRoute2Info(route)
        if (device.category == OutputDeviceCategory.PHONE_SPEAKER && routeCat == OutputDeviceCategory.PHONE_SPEAKER) {
            return true
        }
        if (device.address.isNotBlank() && route.id.contains(device.address, ignoreCase = true)) {
            return true
        }
        val routeName = route.name?.toString()?.trim().orEmpty()
        if (routeName.isNotBlank() && device.category == routeCat &&
            device.productName.contains(routeName, ignoreCase = true)
        ) {
            return true
        }
        return false
    }

    private fun areSamePhysicalOutput(
        device: ConnectedAudioOutputDevice,
        route: SystemRouteOption
    ): Boolean {
        if (device.category == OutputDeviceCategory.PHONE_SPEAKER &&
            route.category == OutputDeviceCategory.PHONE_SPEAKER
        ) {
            return true
        }
        if (device.address.isNotBlank() && route.address.isNotBlank()) {
            return device.address.equals(route.address, ignoreCase = true)
        }
        if (device.address.isNotBlank() && route.routeId.contains(device.address, ignoreCase = true)) {
            return true
        }
        if (device.category == route.category && route.name.isNotBlank() &&
            device.productName.contains(route.name, ignoreCase = true)
        ) {
            return true
        }
        return false
    }

    private fun buildFallbackSystemRoutes(
        devices: List<ConnectedAudioOutputDevice>
    ): List<SystemRouteOption> {
        val hasExternal = devices.any {
            it.category != OutputDeviceCategory.PHONE_SPEAKER && it.category != OutputDeviceCategory.EARPIECE
        }
        return devices.filter { it.category != OutputDeviceCategory.EARPIECE }.map { dev ->
            val defaultSelected = if (hasExternal) {
                dev.category != OutputDeviceCategory.PHONE_SPEAKER && dev === devices.first {
                    it.category != OutputDeviceCategory.PHONE_SPEAKER && it.category != OutputDeviceCategory.EARPIECE
                }
            } else {
                dev.category == OutputDeviceCategory.PHONE_SPEAKER
            }
            SystemRouteOption(
                routeId = dev.address.ifBlank { "sink_${dev.id}" },
                name = shortDeviceName(dev.productName),
                category = dev.category,
                address = dev.address,
                isSelectedForOtherApps = defaultSelected,
                isLikelySpeaker = dev.isLikelySpeaker
            )
        }
    }

    private fun shortDeviceName(name: String): String =
        name.substringBefore(" (").trim().ifBlank { name }

    private fun scheduleRouteGuardianIfNeeded() {
        mainHandler.removeCallbacks(routeGuardianRunnable)
        if (isSplitRoutingActive) {
            mainHandler.postDelayed(routeGuardianRunnable, 1800L)
        }
    }

    private fun getRawOutputSinks(): List<AudioDeviceInfo> {
        return runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.isSink }
        }.getOrDefault(emptyList())
    }

    private fun mapRawSinksToUiDevices(rawSinks: List<AudioDeviceInfo>): List<ConnectedAudioOutputDevice> {
        val mapped = mutableListOf<ConnectedAudioOutputDevice>()
        val seenKeys = mutableSetOf<String>()

        for (info in rawSinks) {
            val category = categorizeDevice(info.type) ?: continue
            if (category == OutputDeviceCategory.EARPIECE) continue
            val typeLabel = labelForDeviceType(info.type)
            val rawName = info.productName?.toString()?.trim().orEmpty()
            val friendlyName = when (category) {
                OutputDeviceCategory.PHONE_SPEAKER -> "Phone Built-in Speaker"
                OutputDeviceCategory.EARPIECE -> "Phone Top Earpiece Speaker"
                else -> if (rawName.isNotBlank() && !rawName.equals(Build.MODEL, ignoreCase = true)) {
                    "$rawName ($typeLabel)"
                } else {
                    typeLabel
                }
            }
            val addr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching { info.address }.getOrDefault("")
            } else ""

            val likelySpeaker = isDeviceLikelySpeaker(category, info.type, friendlyName)
            val dedupeKey = "${category.name}_${friendlyName}_$addr"
            if (seenKeys.add(dedupeKey)) {
                mapped.add(
                    ConnectedAudioOutputDevice(
                        id = info.id,
                        productName = friendlyName,
                        type = info.type,
                        typeLabel = typeLabel,
                        category = category,
                        address = addr,
                        isLikelySpeaker = likelySpeaker
                    )
                )
            }
        }
        return mapped
    }

    private fun isDeviceLikelySpeaker(
        category: OutputDeviceCategory,
        rawType: Int,
        friendlyName: String
    ): Boolean {
        val lower = friendlyName.lowercase()
        if (EARBUDS_KEYWORDS.any { lower.contains(it) }) return false
        if (SPEAKER_KEYWORDS.any { lower.contains(it) }) return true
        return when (category) {
            OutputDeviceCategory.PHONE_SPEAKER,
            OutputDeviceCategory.HDMI_TV -> true
            OutputDeviceCategory.WIRED_AUX_HEADPHONES,
            OutputDeviceCategory.USB_DAC_SPEAKER -> true
            OutputDeviceCategory.BLUETOOTH_LE -> (rawType == 27 /* TYPE_BLE_SPEAKER */ || rawType == 30)
            else -> false
        }
    }

    private fun resolveTargetAudioDeviceInfo(
        rawSinks: List<AudioDeviceInfo>,
        scenario: MultiOutputScenario,
        pinnedId: Int?,
        pinnedCategory: OutputDeviceCategory?,
        pinnedAddress: String = ""
    ): AudioDeviceInfo? {
        if (scenario == MultiOutputScenario.DEFAULT_SYSTEM && pinnedId == null && pinnedCategory == null) {
            return null
        }

        // 1. Exact hardware device ID match if still connected
        if (pinnedId != null) {
            rawSinks.firstOrNull { it.id == pinnedId }?.let { return it }
        }

        // 2. Reconnected Bluetooth MAC address match (survives disconnect/reconnect port ID change)
        if (pinnedAddress.isNotBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            rawSinks.firstOrNull {
                runCatching { it.address.equals(pinnedAddress, ignoreCase = true) }.getOrDefault(false)
            }?.let { return it }
        }

        // 3. Scenario-specific smart resolution
        return when (scenario) {
            MultiOutputScenario.DEFAULT_SYSTEM -> null

            MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE -> {
                val btSinks = rawSinks.filter {
                    val cat = categorizeDevice(it.type)
                    cat == OutputDeviceCategory.BLUETOOTH_A2DP || cat == OutputDeviceCategory.BLUETOOTH_LE
                }
                // Prefer the Bluetooth Speaker if both a Speaker and Earbuds are connected
                btSinks.firstOrNull { info ->
                    val cat = categorizeDevice(info.type) ?: OutputDeviceCategory.BLUETOOTH_A2DP
                    isDeviceLikelySpeaker(cat, info.type, info.productName?.toString().orEmpty())
                } ?: btSinks.firstOrNull()
            }

            MultiOutputScenario.SCENARIO_2_MYPLAYER_SPEAKER_REELS_EARBUDS -> {
                if (pinnedCategory == OutputDeviceCategory.WIRED_AUX_HEADPHONES ||
                    pinnedCategory == OutputDeviceCategory.USB_DAC_SPEAKER
                ) {
                    rawSinks.firstOrNull { categorizeDevice(it.type) == pinnedCategory }
                        ?: rawSinks.firstOrNull { categorizeDevice(it.type) == OutputDeviceCategory.PHONE_SPEAKER }
                } else {
                    rawSinks.firstOrNull { categorizeDevice(it.type) == OutputDeviceCategory.PHONE_SPEAKER }
                }
            }

            MultiOutputScenario.SCENARIO_3_DUAL_EXTERNAL_SINKS -> {
                val externalSinks = rawSinks.filter {
                    val cat = categorizeDevice(it.type)
                    cat != null &&
                        cat != OutputDeviceCategory.PHONE_SPEAKER &&
                        cat != OutputDeviceCategory.EARPIECE
                }

                when {
                    externalSinks.any {
                        val c = categorizeDevice(it.type)
                        c == OutputDeviceCategory.WIRED_AUX_HEADPHONES ||
                            c == OutputDeviceCategory.USB_DAC_SPEAKER ||
                            c == OutputDeviceCategory.HDMI_TV
                    } -> {
                        externalSinks.firstOrNull { categorizeDevice(it.type) == OutputDeviceCategory.WIRED_AUX_HEADPHONES }
                            ?: externalSinks.firstOrNull { categorizeDevice(it.type) == OutputDeviceCategory.USB_DAC_SPEAKER }
                            ?: externalSinks.firstOrNull { categorizeDevice(it.type) == OutputDeviceCategory.HDMI_TV }
                    }

                    externalSinks.size >= 2 -> {
                        externalSinks.firstOrNull { info ->
                            val cat = categorizeDevice(info.type) ?: OutputDeviceCategory.OTHER_SINK
                            isDeviceLikelySpeaker(cat, info.type, info.productName?.toString().orEmpty())
                        } ?: externalSinks.first()
                    }

                    externalSinks.size == 1 -> {
                        val onlySink = externalSinks.first()
                        val cat = categorizeDevice(onlySink.type) ?: OutputDeviceCategory.OTHER_SINK
                        val name = onlySink.productName?.toString().orEmpty()
                        if (isDeviceLikelySpeaker(cat, onlySink.type, name)) {
                            onlySink
                        } else {
                            rawSinks.firstOrNull { categorizeDevice(it.type) == OutputDeviceCategory.PHONE_SPEAKER }
                        }
                    }

                    else -> {
                        rawSinks.firstOrNull { categorizeDevice(it.type) == OutputDeviceCategory.PHONE_SPEAKER }
                    }
                }
            }
        }
    }

    private fun buildStatusHint(
        scenario: MultiOutputScenario,
        pinned: ConnectedAudioOutputDevice?,
        selectedOtherRoute: SystemRouteOption?,
        allDevices: List<ConnectedAudioOutputDevice>,
        ignoreFocus: Boolean,
        trueDualSplit: Boolean,
        needsManualSwitch: Boolean,
        hasBtPermission: Boolean
    ): String {
        if (scenario == MultiOutputScenario.DEFAULT_SYSTEM && pinned == null) {
            return if (ignoreFocus) {
                "Simultaneous playback active: MyPlayer keeps playing when Reels, YouTube, or Shorts start."
            } else {
                "Standard mode: Select a Bluetooth Speaker for MyPlayer and Phone Speaker or Earbuds for Reels/YouTube below."
            }
        }
        if (trueDualSplit && pinned != null && selectedOtherRoute != null) {
            return "Live Separate Sound Active! MyPlayer plays on ${shortDeviceName(pinned.productName)}, while Instagram Reels, YouTube & Shorts play on ${selectedOtherRoute.name} without pausing MyPlayer."
        }
        if (!hasBtPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return "Tap 'Allow Bluetooth Routing' below so MyPlayer can automatically route Reels, YouTube & Shorts to Phone Speaker or your 2nd Bluetooth Earbuds."
        }
        if (needsManualSwitch && pinned != null) {
            return "MyPlayer is locked to ${shortDeviceName(pinned.productName)}. Tap 'Switch Reels/YouTube Output' below and pick 'Phone' or your 2nd Earbuds — MyPlayer will stay on ${shortDeviceName(pinned.productName)}!"
        }
        val hasBt = allDevices.any {
            it.category == OutputDeviceCategory.BLUETOOTH_A2DP || it.category == OutputDeviceCategory.BLUETOOTH_LE
        }
        if (!hasBt && scenario == MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE) {
            return "Connect your Bluetooth Speaker to lock MyPlayer onto Bluetooth while Reels/YouTube play on Phone Speaker."
        }
        return if (pinned != null) {
            "MyPlayer is locked to ${pinned.productName} with simultaneous Reels/YouTube playback enabled."
        } else {
            "Simultaneous Reels/YouTube playback enabled."
        }
    }

    private fun categorizeDevice(type: Int): OutputDeviceCategory? {
        return when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> OutputDeviceCategory.PHONE_SPEAKER
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> OutputDeviceCategory.EARPIECE
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> OutputDeviceCategory.BLUETOOTH_A2DP
            26 /* TYPE_BLE_HEADSET */,
            27 /* TYPE_BLE_SPEAKER */,
            30 /* TYPE_BLE_BROADCAST */ -> OutputDeviceCategory.BLUETOOTH_LE
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL,
            AudioDeviceInfo.TYPE_AUX_LINE -> OutputDeviceCategory.WIRED_AUX_HEADPHONES
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
            22 /* TYPE_USB_HEADSET */ -> OutputDeviceCategory.USB_DAC_SPEAKER
            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_HDMI_ARC,
            29 /* TYPE_HDMI_EARC */ -> OutputDeviceCategory.HDMI_TV
            else -> null
        }
    }

    private fun labelForDeviceType(type: Int): String {
        return when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Phone Speaker"
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
            26 -> "Bluetooth LE Earbuds"
            27 -> "Bluetooth LE Speaker"
            30 -> "Bluetooth Auracast"
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Earbuds"
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "3.5mm AUX / Headphones"
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_AUX_LINE -> "AUX Line-Out Speaker"
            AudioDeviceInfo.TYPE_USB_DEVICE,
            22 -> "USB-C Audio / Earbuds"
            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_HDMI_ARC,
            29 -> "HDMI / TV Audio"
            else -> "Audio Sink"
        }
    }

    /**
     * Opens Android's native System Media Output Switcher bottom sheet (using Android 14–16's
     * official `MediaRouter2.showSystemOutputSwitcher()` API first, then legacy fallback intents)
     * while Route Guardian keeps MyPlayer locked onto its chosen Bluetooth Speaker!
     */
    fun openSystemMediaOutputSwitcher(activityOrContext: Context) {
        if (!MULTI_OUTPUT_ENABLED) return

        // 1. First attempt direct programmatic MediaRouter2 SYSTEM_SESSION transfer
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            initOrRebindMediaRouter2IfNeeded()
            refreshConnectedDevicesAndApplyRouting(forceReapply = true, attemptSystemTransfer = true)
        }

        // 2. On Android 14+ (API 34–36), launch the native System Media Output Switcher dialog!
        if (Build.VERSION.SDK_INT >= 34) {
            val shown = runCatching {
                MediaRouter2.getInstance(activityOrContext).showSystemOutputSwitcher()
            }.getOrDefault(false)
            if (shown) {
                Toast.makeText(
                    activityOrContext,
                    "Pick 'Phone' or your 2nd Earbuds for Reels/YouTube — MyPlayer stays locked on its Speaker!",
                    Toast.LENGTH_LONG
                ).show()
                schedulePostSwitcherReassertion()
                return
            }
        }

        // 3. Fallback for Android 11–13 or OEM ROMs
        val candidates = listOf(
            Intent("com.android.settings.panel.action.MEDIA_OUTPUT"),
            Intent("android.settings.panel.action.VOLUME"),
            Intent(Settings.ACTION_SOUND_SETTINGS)
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val launched = runCatching {
                activityOrContext.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) {
                Toast.makeText(
                    activityOrContext,
                    "Select 'Phone' or your 2nd Earbuds for Reels/YouTube — MyPlayer stays locked on its Speaker!",
                    Toast.LENGTH_LONG
                ).show()
                schedulePostSwitcherReassertion()
                return
            }
        }
    }

    private fun schedulePostSwitcherReassertion() {
        mainHandler.postDelayed({ refreshConnectedDevicesAndApplyRouting(forceReapply = true) }, 900L)
        mainHandler.postDelayed({ refreshConnectedDevicesAndApplyRouting(forceReapply = true) }, 2200L)
        mainHandler.postDelayed({ refreshConnectedDevicesAndApplyRouting(forceReapply = true) }, 4500L)
    }

    fun openOemSeparateAppSoundSettings(activityOrContext: Context) {
        if (!MULTI_OUTPUT_ENABLED) return
        val oemIntents = listOf(
            Intent().setClassName(
                "com.android.settings",
                "com.android.settings.Settings\$SeparateAppSoundSettingsActivity"
            ),
            Intent("com.samsung.android.settings.action.SEPARATE_APP_SOUND_SETTINGS"),
            Intent().setClassName(
                "com.miui.misound",
                "com.miui.misound.HeadsetSettingsActivity"
            ),
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
            Intent(Settings.ACTION_SOUND_SETTINGS)
        )
        for (intent in oemIntents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = runCatching {
                activityOrContext.startActivity(intent)
                true
            }.getOrDefault(false)
            if (ok) return
        }
    }
}
