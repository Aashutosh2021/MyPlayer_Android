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
import android.media.MediaRouter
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
    val isSystemActiveRoute: Boolean = false,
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
        // Separate Sound disabled for now; set true to re-enable UI and audio routing hooks.
        const val MULTI_OUTPUT_ENABLED = false

        private val MAC_REGEX = Regex("([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}")
        internal const val AUTO_TRANSFER_COOLDOWN_MS = 6000L
        internal const val AUTO_TRANSFER_WINDOW_MS = 30_000L
        internal const val AUTO_TRANSFER_MAX_IN_WINDOW = 1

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

        /**
         * True whenever Separate Sound pins MyPlayer to a Bluetooth A2DP/LE output sink,
         * allowing [com.myplayer.app.playback.dsp.UsbBitPerfectFormatProcessor] to skip
         * unnecessary 96 kHz phone-rate software upsampling into 44.1/48 kHz A2DP threads.
         */
        @Volatile
        var isSplitBluetoothPinActive: Boolean = false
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

    // Idempotency tracking to prevent redundant AudioTrack recreation / zig-zag loops
    private var lastAppliedPlayer: ExoPlayer? = null
    private var lastAppliedIgnoreFocus: Boolean? = null
    private var lastAppliedDeviceId: Int = NO_DEVICE_ID
    private var lastExternalResyncRealtimeMs: Long = 0L
    private var transferInFlightUntilMs: Long = 0L
    private var systemRouteMovedByMyPlayer: Boolean = false
    private var savedPinnedAddress: String = prefs.getString(KEY_PINNED_ADDRESS, "").orEmpty()
    private val transferLimiter = SystemTransferLimiter()

    /**
     * Prevents <1s ping-pong between MediaRouterService.restoreRoute() and MediaRouter2.transferTo().
     * User taps bypass cooldown and reset any tripped route; automatic retries enforce >=1.8s
     * spacing and trip a circuit breaker if the OS keeps reverting the same route 3x within 12s.
     */
    internal class SystemTransferLimiter(
        private val cooldownMs: Long = AUTO_TRANSFER_COOLDOWN_MS,
        private val windowMs: Long = AUTO_TRANSFER_WINDOW_MS,
        private val maxAttemptsInWindow: Int = AUTO_TRANSFER_MAX_IN_WINDOW
    ) {
        private var lastAttemptMs: Long = 0L
        private var lastRouteId: String? = null
        private val recentAutoAttemptsMs = ArrayDeque<Long>()
        var blockedRouteId: String? = null
            private set

        @Synchronized
        fun shouldAllowTransfer(targetRouteId: String, nowMs: Long, userInitiated: Boolean): Boolean {
            if (userInitiated) {
                blockedRouteId = null
                lastRouteId = targetRouteId
                lastAttemptMs = nowMs
                recentAutoAttemptsMs.clear()
                return true
            }
            if (blockedRouteId == targetRouteId) return false
            if (lastRouteId != targetRouteId) {
                recentAutoAttemptsMs.clear()
                lastRouteId = targetRouteId
            }
            if (lastAttemptMs > 0L && (nowMs - lastAttemptMs) < cooldownMs) {
                return false
            }
            while (recentAutoAttemptsMs.isNotEmpty() && (nowMs - recentAutoAttemptsMs.first()) > windowMs) {
                recentAutoAttemptsMs.removeFirst()
            }
            if (recentAutoAttemptsMs.size >= maxAttemptsInWindow) {
                blockedRouteId = targetRouteId
                return false
            }
            recentAutoAttemptsMs.addLast(nowMs)
            lastAttemptMs = nowMs
            return true
        }

        @Synchronized
        fun reset() {
            lastAttemptMs = 0L
            lastRouteId = null
            blockedRouteId = null
            recentAutoAttemptsMs.clear()
        }
    }

    // MediaRouter2 (API 30+) state for monitoring & transferring Android's SYSTEM_SESSION route
    private var mediaRouter2Obj: Any? = null
    private var mr2RouteCallbackObj: Any? = null
    private var mr2TransferCallbackObj: Any? = null
    private var mr2BoundWithBtPermission: Boolean = false

    // Legacy android.media.MediaRouter state:
    // - On Android 15+ (AudioManagerBluetoothRouteController / ROUTE_ID_BUILTIN_SPEAKER), selects a
    //   ROUTE_TYPE_USER route to neutralize MediaRouterService.restoreRoute(uid) 500ms reverts.
    // - On Android 11–14 & Samsung One UI (LegacyBluetoothRouteController / DEVICE_ROUTE, where
    //   MediaRouter2.transferTo(DEVICE_ROUTE) disconnects Bluetooth A2DP via removeActiveDevice),
    //   pulses ROUTE_TYPE_LIVE_AUDIO defaultRoute while MyPlayer plays to set FOR_MEDIA=FORCE_NO_BT_A2DP
    //   without disconnecting A2DP, routing Reels/YouTube to Built-in Speaker while MyPlayer stays on BT.
    private var legacyMediaRouterObj: Any? = null
    private var legacyNeutralCategoryObj: Any? = null
    private var legacyNeutralUserRouteObj: Any? = null
    @Volatile
    private var legacyForceNoBtModeActive: Boolean = false
    private var wasLegacyForceNoBtApplied: Boolean = false

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<AudioOutputRouterState> = _state.asStateFlow()

    val isSplitRoutingActive: Boolean
        get() {
            if (!MULTI_OUTPUT_ENABLED) return false
            val s = _state.value
            return s.activeScenario != MultiOutputScenario.DEFAULT_SYSTEM ||
                s.pinnedDeviceId != null ||
                s.pinnedCategory != null ||
                !s.otherAppsTargetRouteId.isNullOrBlank() ||
                s.otherAppsTargetCategory != null
        }

    val shouldHandleStandardAudioFocus: Boolean
        get() = when {
            com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.ignoreAudioFocus -> false
            !MULTI_OUTPUT_ENABLED -> true
            else -> !_state.value.ignoreAudioFocus
        }

    private val debouncedCallbackRefreshRunnable = Runnable {
        refreshConnectedDevicesAndApplyRouting(forceReapply = false, attemptSystemTransfer = true, userInitiated = false)
    }

    private val postTransferPinReassertRunnable = Runnable {
        reassertMyPlayerHardwarePinOnly()
    }

    private val legacyForceNoBtSnapRunnable = Runnable {
        if (legacyForceNoBtModeActive && isMyPlayerAudioActive()) {
            @Suppress("DEPRECATION")
            val a2dpGlobalDefault = runCatching { audioManager.isBluetoothA2dpOn }.getOrDefault(false)
            if (a2dpGlobalDefault) {
                pulseLegacyForceNoBtA2dp()
            }
        }
    }

    private val audioPlaybackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<android.media.AudioPlaybackConfiguration>?) {
            if (!legacyForceNoBtModeActive || !isMyPlayerAudioActive()) return
            mainHandler.removeCallbacks(legacyForceNoBtSnapRunnable)
            mainHandler.postDelayed(legacyForceNoBtSnapRunnable, 90L)
            mainHandler.postDelayed(legacyForceNoBtSnapRunnable, 580L)
        }
    }

    /**
     * Route Guardian: While Separate Sound is active, verifies periodically that:
     * 1. MyPlayer's target hardware sink port ID has not changed (e.g. BT reconnect).
     * 2. Legacy MediaRouter state stays aligned (FORCE_NO_BT_A2DP on LegacyBluetoothRouteController,
     *    or ROUTE_TYPE_USER neutralizer on Android 15+ AudioManagerBluetoothRouteController).
     */
    private val routeGuardianRunnable = object : Runnable {
        override fun run() {
            val s = _state.value
            if (isSplitRoutingActive) {
                if (legacyForceNoBtModeActive) {
                    if (isMyPlayerAudioActive()) {
                        @Suppress("DEPRECATION")
                        val a2dpGlobalDefault = runCatching { audioManager.isBluetoothA2dpOn }.getOrDefault(false)
                        if (a2dpGlobalDefault) {
                            pulseLegacyForceNoBtA2dp()
                        }
                    }
                } else {
                    ensureLegacyMediaRouterNeutralized()
                }
                val rawSinks = getRawOutputSinks()
                val targetInfo = resolveTargetAudioDeviceInfo(
                    rawSinks = rawSinks,
                    scenario = s.activeScenario,
                    pinnedId = s.pinnedDeviceId,
                    pinnedCategory = s.pinnedCategory,
                    pinnedAddress = savedPinnedAddress,
                    excludeOtherAppsAddress = extractMacOrEmpty(s.otherAppsTargetRouteId)
                )
                val targetId = targetInfo?.id ?: -1
                if (targetId != lastAppliedDeviceId) {
                    refreshConnectedDevicesAndApplyRouting(
                        forceReapply = true,
                        attemptSystemTransfer = false,
                        userInitiated = false
                    )
                } else {
                    refreshConnectedDevicesAndApplyRouting(
                        forceReapply = false,
                        attemptSystemTransfer = false,
                        userInitiated = false
                    )
                }
                mainHandler.postDelayed(this, 4000L)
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
                if (legacyForceNoBtModeActive) {
                    mainHandler.removeCallbacks(legacyForceNoBtSnapRunnable)
                    mainHandler.postDelayed({ if (legacyForceNoBtModeActive) pulseLegacyForceNoBtA2dp() }, 150L)
                    mainHandler.postDelayed(legacyForceNoBtSnapRunnable, 580L)
                } else {
                    ensureLegacyMediaRouterNeutralized()
                }
                refreshConnectedDevicesAndApplyRouting(
                    forceReapply = false,
                    attemptSystemTransfer = false,
                    userInitiated = false
                )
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
            isSplitBluetoothPinActive = false
        }
    }

    private fun isMyPlayerAudioActive(): Boolean =
        attachedPlayer?.isPlaying == true ||
            auxiliaryPlayers.any { runCatching { it.isPlaying }.getOrDefault(false) } ||
            synchronized(auxiliaryAudioTracks) {
                auxiliaryAudioTracks.any { runCatching { it.playState == AudioTrack.PLAYSTATE_PLAYING }.getOrDefault(false) }
            }

    internal fun isDestructiveLegacyDeviceRoute(
        routeId: String,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): Boolean {
        if (routeId.contains("BUILTIN_SPEAKER", ignoreCase = true)) return false
        return sdkInt <= 34 ||
            routeId.endsWith("DEVICE_ROUTE", ignoreCase = true) ||
            routeId.equals("DEFAULT_ROUTE", ignoreCase = true)
    }

    private fun getOrInitLegacyUserRoute(mr: MediaRouter): MediaRouter.UserRouteInfo {
        val cat = (legacyNeutralCategoryObj as? MediaRouter.RouteCategory)
            ?: mr.createRouteCategory("MyPlayerSeparateSound", false).also {
                legacyNeutralCategoryObj = it
            }
        val userRoute = (legacyNeutralUserRouteObj as? MediaRouter.UserRouteInfo)
            ?: mr.createUserRoute(cat).apply {
                name = "MyPlayer Separate Sound Pin"
            }.also { created ->
                mr.addUserRoute(created)
                legacyNeutralUserRouteObj = created
            }
        var registered = false
        for (i in 0 until mr.routeCount) {
            if (mr.getRouteAt(i) === userRoute) {
                registered = true
                break
            }
        }
        if (!registered) {
            mr.addUserRoute(userRoute)
        }
        return userRoute
    }

    /**
     * On Android 11–14 & Samsung One UI (`LegacyBluetoothRouteController`), sets
     * `FOR_MEDIA = FORCE_NO_BT_A2DP` via `MediaRouterService.setBluetoothA2dpOn(client, false)`
     * without disconnecting Bluetooth A2DP, so `ExoPlayer.setPreferredAudioDevice(btSink)` keeps
     * playing on Bluetooth while Reels / YouTube / Chrome route to the Built-in Speaker.
     */
    private fun pulseLegacyForceNoBtA2dp() {
        runOnMainImmediate {
            runCatching {
                val mr = (legacyMediaRouterObj as? MediaRouter)
                    ?: (appContext.getSystemService(Context.MEDIA_ROUTER_SERVICE) as? MediaRouter)?.also {
                        legacyMediaRouterObj = it
                    } ?: return@runCatching
                val defaultRoute = mr.defaultRoute ?: return@runCatching
                val userRoute = getOrInitLegacyUserRoute(mr)
                // Toggle via ROUTE_TYPE_USER first so selectRouteStatic sees oldRoute != defaultRoute
                // and invokes IMediaRouterService.setBluetoothA2dpOn(mClient, false) over Binder.
                mr.selectRoute(MediaRouter.ROUTE_TYPE_USER, userRoute)
                mr.selectRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO, defaultRoute)
                wasLegacyForceNoBtApplied = true
                Log.d(TAG, "Pulsed legacy FORCE_NO_BT_A2DP for Other Apps -> Built-in Speaker")
            }.onFailure { e ->
                Log.w(TAG, "pulseLegacyForceNoBtA2dp skipped: ${e.message}")
            }
        }
    }

    private fun clearLegacyForceNoBtA2dpIfNeeded() {
        if (!wasLegacyForceNoBtApplied) return
        wasLegacyForceNoBtApplied = false
        runOnMainImmediate {
            runCatching {
                val mr = (legacyMediaRouterObj as? MediaRouter)
                    ?: (appContext.getSystemService(Context.MEDIA_ROUTER_SERVICE) as? MediaRouter)?.also {
                        legacyMediaRouterObj = it
                    } ?: return@runCatching
                for (i in 0 until mr.routeCount) {
                    val r = mr.getRouteAt(i)
                    if (r !== mr.defaultRoute && (r.supportedTypes and MediaRouter.ROUTE_TYPE_LIVE_AUDIO) != 0) {
                        mr.selectRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO, r)
                        Log.d(TAG, "Cleared legacy FORCE_NO_BT_A2DP back to Bluetooth route ${r.name}")
                        break
                    }
                }
            }
        }
    }

    private fun extractMacOrEmpty(value: String?): String =
        if (value.isNullOrBlank()) "" else MAC_REGEX.find(value)?.value.orEmpty()

    /**
     * Neutralizes AOSP `MediaRouterService.restoreRoute(uid)` (which otherwise fires 500ms after
     * active player transitions while Reels/Shorts loop and calls `restoreBluetoothA2dp(true)`,
     * yanking Reels back onto Bluetooth in a <1s zig-zag loop).
     *
     * Selecting a `ROUTE_TYPE_USER` [MediaRouter.UserRouteInfo] clears `ClientRecord.mSelectedRouteId`
     * in `MediaRouterService` to `null` without calling `AudioService.setBluetoothA2dpOn(false)` and
     * makes `MediaRouter.Client.onRestoreRoute()` a permanent no-op.
     */
    private fun ensureLegacyMediaRouterNeutralized() {
        if (legacyForceNoBtModeActive) return
        clearLegacyForceNoBtA2dpIfNeeded()
        runOnMainImmediate {
            runCatching {
                val mr = (legacyMediaRouterObj as? MediaRouter)
                    ?: (appContext.getSystemService(Context.MEDIA_ROUTER_SERVICE) as? MediaRouter)?.also {
                        legacyMediaRouterObj = it
                    } ?: return@runCatching
                val userRoute = getOrInitLegacyUserRoute(mr)
                if (mr.getSelectedRoute(MediaRouter.ROUTE_TYPE_USER) !== userRoute) {
                    mr.selectRoute(MediaRouter.ROUTE_TYPE_USER, userRoute)
                    Log.d(TAG, "Neutralized legacy MediaRouter auto-restore via ROUTE_TYPE_USER")
                }
            }.onFailure { e ->
                Log.w(TAG, "Legacy MediaRouter neutralization skipped: ${e.message}")
            }
        }
    }

    private fun restoreLegacyMediaRouterIfNeeded() {
        legacyForceNoBtModeActive = false
        clearLegacyForceNoBtA2dpIfNeeded()
        runOnMainImmediate {
            runCatching {
                val mr = (legacyMediaRouterObj as? MediaRouter) ?: return@runCatching
                val userRoute = (legacyNeutralUserRouteObj as? MediaRouter.UserRouteInfo) ?: return@runCatching
                mr.removeUserRoute(userRoute)
                legacyNeutralUserRouteObj = null
                Log.d(TAG, "Restored legacy MediaRouter default route selection")
            }
        }
    }

    private fun reassertMyPlayerHardwarePinOnly() {
        if (!isSplitRoutingActive || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val current = _state.value
        val resolvedRawInfo = resolveTargetAudioDeviceInfo(
            rawSinks = getRawOutputSinks(),
            scenario = current.activeScenario,
            pinnedId = current.pinnedDeviceId,
            pinnedCategory = current.pinnedCategory,
            pinnedAddress = savedPinnedAddress,
            excludeOtherAppsAddress = extractMacOrEmpty(current.otherAppsTargetRouteId)
        ) ?: return
        runOnMainImmediate {
            runCatching {
                attachedPlayer?.setPreferredAudioDevice(resolvedRawInfo)
                for (aux in auxiliaryPlayers) {
                    runCatching { aux.setPreferredAudioDevice(resolvedRawInfo) }
                }
                synchronized(auxiliaryAudioTracks) {
                    for (track in auxiliaryAudioTracks) {
                        runCatching { track.setPreferredDevice(resolvedRawInfo) }
                    }
                }
                lastAppliedDeviceId = resolvedRawInfo.id
            }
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
        if (!MULTI_OUTPUT_ENABLED) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            initOrRebindMediaRouter2IfNeeded(forceRebind = true)
        }
        refreshConnectedDevicesAndApplyRouting(forceReapply = true, attemptSystemTransfer = true, userInitiated = true)
        mainHandler.postDelayed({
            refreshConnectedDevicesAndApplyRouting(forceReapply = false, attemptSystemTransfer = true, userInitiated = false)
        }, 400L)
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
                    // Refresh UI route state ONLY; never auto-call transferTo() from onRoutesUpdated
                    // to prevent feedback loops with MediaRouterService.
                    refreshConnectedDevicesAndApplyRouting(
                        forceReapply = false,
                        attemptSystemTransfer = false
                    )
                }
            }
            val transferCb = object : MediaRouter2.TransferCallback() {
                override fun onTransfer(
                    oldController: MediaRouter2.RoutingController,
                    newController: MediaRouter2.RoutingController
                ) {
                    // Update UI state without force-reapplying AudioTrack.setPreferredDevice
                    // unless lastAppliedDeviceId actually changed (avoids re-triggering
                    // MediaRouterService.onAudioPlayerActiveStateChanged).
                    refreshConnectedDevicesAndApplyRouting(
                        forceReapply = false,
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
        if (!MULTI_OUTPUT_ENABLED) return
        auxiliaryPlayers.remove(player)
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
        if (!MULTI_OUTPUT_ENABLED) return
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
            pinnedAddress = savedPinnedAddress,
            excludeOtherAppsAddress = extractMacOrEmpty(current.otherAppsTargetRouteId)
        )
        runOnMainImmediate {
            runCatching {
                val effectiveIgnoreFocus = current.ignoreAudioFocus ||
                    com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.ignoreAudioFocus
                auxPlayer.setHandleAudioBecomingNoisy(!effectiveIgnoreFocus)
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
        if (!MULTI_OUTPUT_ENABLED) return
        auxiliaryAudioTracks.add(track)
        if (!isSplitRoutingActive || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val current = _state.value
        val target = resolveTargetAudioDeviceInfo(
            rawSinks = getRawOutputSinks(),
            scenario = current.activeScenario,
            pinnedId = current.pinnedDeviceId,
            pinnedCategory = current.pinnedCategory,
            pinnedAddress = savedPinnedAddress,
            excludeOtherAppsAddress = extractMacOrEmpty(current.otherAppsTargetRouteId)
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
            isSplitBluetoothPinActive = false
            legacyForceNoBtModeActive = false
            transferLimiter.reset()
            restoreLegacyMediaRouterIfNeeded()
            restoreDefaultSystemMediaRouteIfNeeded()
        }

        refreshConnectedDevicesAndApplyRouting(
            forceReapply = true,
            attemptSystemTransfer = (scenario != MultiOutputScenario.DEFAULT_SYSTEM),
            userInitiated = true
        )
        scheduleRouteGuardianIfNeeded()

        if (scenario != MultiOutputScenario.DEFAULT_SYSTEM) {
            mainHandler.postDelayed({
                refreshConnectedDevicesAndApplyRouting(forceReapply = false, attemptSystemTransfer = false)
            }, 600L)
        }
    }

    /**
     * Samsung-style Picker 1: Explicitly selects which output device plays **MyPlayer**.
     * Strictly decoupled from Picker 2 — NEVER overwrites or flips the user's Reels / YouTube / Shorts choice.
     */
    fun selectMyPlayerOutputDevice(device: ConnectedAudioOutputDevice?) {
        pinSpecificDevice(device, keepScenario = null)
    }

    /**
     * Samsung-style Picker 2: Explicitly selects which output route plays **Other Apps**
     * (Instagram Reels, YouTube, YouTube Shorts) via Android's `SYSTEM_SESSION` ([MediaRouter2]).
     * Preserves any existing MyPlayer pin; if MyPlayer was still on System Default, auto-locks
     * MyPlayer to the complementary connected output so `transferTo` does not drag MyPlayer along.
     */
    fun selectOtherAppsOutputRoute(route: SystemRouteOption) {
        if (!MULTI_OUTPUT_ENABLED) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            initOrRebindMediaRouter2IfNeeded()
        }

        val current = _state.value
        val hasExplicitMyPlayerPin = current.pinnedDeviceId != null || current.pinnedCategory != null
        val availableDevices = current.connectedDevices.ifEmpty { mapRawSinksToUiDevices(getRawOutputSinks()) }
        val autoComplementMyPlayer = if (!hasExplicitMyPlayerPin) {
            availableDevices.firstOrNull { dev ->
                dev.id >= 0 &&
                    !areSamePhysicalOutput(dev, route) &&
                    dev.category != OutputDeviceCategory.PHONE_SPEAKER &&
                    dev.category != OutputDeviceCategory.EARPIECE
            } ?: availableDevices.firstOrNull { dev ->
                !areSamePhysicalOutput(dev, route) &&
                    dev.category != OutputDeviceCategory.PHONE_SPEAKER &&
                    dev.category != OutputDeviceCategory.EARPIECE
            } ?: availableDevices.firstOrNull { dev ->
                !areSamePhysicalOutput(dev, route)
            }
        } else null

        val effectiveMyPlayerId = if (hasExplicitMyPlayerPin) current.pinnedDeviceId else autoComplementMyPlayer?.id
        val effectiveMyPlayerCat = if (hasExplicitMyPlayerPin) current.pinnedCategory else autoComplementMyPlayer?.category
        if (!hasExplicitMyPlayerPin && autoComplementMyPlayer != null) {
            savedPinnedAddress = autoComplementMyPlayer.address
            isSplitOutputPinActive = true
        }

        val nextScenario = if (effectiveMyPlayerCat != null) {
            deriveScenarioForSelections(
                myPlayerCategory = effectiveMyPlayerCat,
                otherAppsCategory = route.category
            )
        } else {
            MultiOutputScenario.DEFAULT_SYSTEM
        }

        prefs.edit()
            .putString(KEY_SCENARIO, nextScenario.id)
            .putBoolean(KEY_IGNORE_FOCUS, true)
            .putString(KEY_OTHER_APPS_ROUTE_ID, route.routeId)
            .putString(KEY_OTHER_APPS_CATEGORY, route.category.name)
            .putString(KEY_OTHER_APPS_NAME, route.name)
            .apply {
                if (!hasExplicitMyPlayerPin && autoComplementMyPlayer != null) {
                    putInt(KEY_PINNED_DEVICE_ID, autoComplementMyPlayer.id)
                    putString(KEY_PINNED_CATEGORY, autoComplementMyPlayer.category.name)
                    if (autoComplementMyPlayer.address.isNotBlank()) {
                        putString(KEY_PINNED_ADDRESS, autoComplementMyPlayer.address)
                    } else {
                        remove(KEY_PINNED_ADDRESS)
                    }
                }
            }
            .apply()

        _state.update {
            it.copy(
                activeScenario = nextScenario,
                ignoreAudioFocus = true,
                pinnedDeviceId = effectiveMyPlayerId,
                pinnedCategory = effectiveMyPlayerCat,
                otherAppsTargetRouteId = route.routeId,
                otherAppsTargetCategory = route.category,
                otherAppsTargetName = route.name
            )
        }

        val activatedStandby = if (!hasExplicitMyPlayerPin &&
            autoComplementMyPlayer != null &&
            autoComplementMyPlayer.id < 0 &&
            autoComplementMyPlayer.address.isNotBlank() &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        ) {
            activateStandbyBluetoothSinkIfNeeded(autoComplementMyPlayer.address)
        } else false

        refreshConnectedDevicesAndApplyRouting(
            forceReapply = autoComplementMyPlayer != null,
            attemptSystemTransfer = !activatedStandby,
            userInitiated = true
        )
        scheduleRouteGuardianIfNeeded()

        mainHandler.postDelayed({
            refreshConnectedDevicesAndApplyRouting(
                forceReapply = activatedStandby,
                attemptSystemTransfer = activatedStandby,
                userInitiated = activatedStandby
            )
        }, 550L)
    }

    /**
     * Pins MyPlayer directly to a specific hardware [ConnectedAudioOutputDevice] chosen from the live list.
     * Strictly preserves any existing Reels / YouTube / Shorts selection; if Other Apps had no explicit
     * route yet, initializes it to the complementary non-colliding output.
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

        val current = _state.value
        val rawSinks = getRawOutputSinks()
        val hasExplicitOtherTarget = !current.otherAppsTargetRouteId.isNullOrBlank() ||
            current.otherAppsTargetCategory != null
        val availableRoutes = current.systemOutputRoutes.ifEmpty {
            val devs = current.connectedDevices.ifEmpty { mapRawSinksToUiDevices(rawSinks) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                queryMediaRouter2SystemRoutes(devs).ifEmpty { buildFallbackSystemRoutes(devs) }
            } else {
                buildFallbackSystemRoutes(devs)
            }
        }
        val autoComplementOther = if (!hasExplicitOtherTarget) {
            chooseAutoComplementOtherRoute(device, availableRoutes, rawSinks)
        } else null

        val effectiveOtherRouteId = if (hasExplicitOtherTarget) current.otherAppsTargetRouteId else autoComplementOther?.routeId
        val effectiveOtherCat = if (hasExplicitOtherTarget) current.otherAppsTargetCategory else autoComplementOther?.category
        val effectiveOtherName = if (hasExplicitOtherTarget) current.otherAppsTargetName else autoComplementOther?.name.orEmpty()

        val inferredScenario = keepScenario ?: deriveScenarioForSelections(
            myPlayerCategory = device.category,
            otherAppsCategory = effectiveOtherCat
        )

        savedPinnedAddress = device.address
        isSplitOutputPinActive = true

        prefs.edit()
            .putString(KEY_SCENARIO, inferredScenario.id)
            .putBoolean(KEY_IGNORE_FOCUS, true)
            .putInt(KEY_PINNED_DEVICE_ID, device.id)
            .putString(KEY_PINNED_CATEGORY, device.category.name)
            .apply {
                if (device.address.isNotBlank()) putString(KEY_PINNED_ADDRESS, device.address)
                else remove(KEY_PINNED_ADDRESS)
                if (!hasExplicitOtherTarget && autoComplementOther != null) {
                    putString(KEY_OTHER_APPS_ROUTE_ID, autoComplementOther.routeId)
                    putString(KEY_OTHER_APPS_CATEGORY, autoComplementOther.category.name)
                    putString(KEY_OTHER_APPS_NAME, autoComplementOther.name)
                }
            }
            .apply()

        _state.update {
            it.copy(
                activeScenario = inferredScenario,
                ignoreAudioFocus = true,
                pinnedDeviceId = device.id,
                pinnedCategory = device.category,
                otherAppsTargetRouteId = effectiveOtherRouteId,
                otherAppsTargetCategory = effectiveOtherCat,
                otherAppsTargetName = effectiveOtherName
            )
        }

        val activatedStandby = if (device.id < 0 && device.address.isNotBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activateStandbyBluetoothSinkIfNeeded(device.address)
        } else false

        refreshConnectedDevicesAndApplyRouting(
            forceReapply = true,
            attemptSystemTransfer = !activatedStandby,
            userInitiated = true
        )
        scheduleRouteGuardianIfNeeded()

        mainHandler.postDelayed({
            refreshConnectedDevicesAndApplyRouting(
                forceReapply = activatedStandby,
                attemptSystemTransfer = activatedStandby,
                userInitiated = activatedStandby
            )
        }, 550L)
    }

    /**
     * Bidirectional 1-tap swap: Flips MyPlayer's output device and Reels / YouTube / Shorts' output route
     * (e.g., MyPlayer = BT Speaker & Reels = Phone <-> MyPlayer = Phone & Reels = BT Speaker,
     * or Speaker <-> Earbuds).
     */
    fun swapMyPlayerAndOtherAppsOutputs() {
        if (!MULTI_OUTPUT_ENABLED) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            initOrRebindMediaRouter2IfNeeded()
        }
        val current = _state.value
        val devices = current.connectedDevices.ifEmpty { mapRawSinksToUiDevices(getRawOutputSinks()) }
        val routes = current.systemOutputRoutes.ifEmpty {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                queryMediaRouter2SystemRoutes(devices).ifEmpty { buildFallbackSystemRoutes(devices) }
            } else {
                buildFallbackSystemRoutes(devices)
            }
        }
        if (devices.isEmpty() || routes.isEmpty()) return

        val currentMyPlayerDev = devices.firstOrNull { it.isPinnedByMyPlayer }
            ?: devices.firstOrNull { it.id == current.pinnedDeviceId }
            ?: devices.firstOrNull { savedPinnedAddress.isNotBlank() && it.address.equals(savedPinnedAddress, ignoreCase = true) }
            ?: devices.firstOrNull { it.category == current.pinnedCategory }
            ?: devices.firstOrNull { it.category != OutputDeviceCategory.PHONE_SPEAKER }
            ?: devices.first()

        val currentOtherRoute = routes.firstOrNull { it.isSelectedForOtherApps }
            ?: routes.firstOrNull { !areSamePhysicalOutput(currentMyPlayerDev, it) }
            ?: routes.first()

        val (newMyPlayerDev, newOtherRoute) = resolveSwappedPair(
            devices = devices,
            routes = routes,
            currentMyPlayerDev = currentMyPlayerDev,
            currentOtherRoute = currentOtherRoute
        ) ?: return

        val nextScenario = deriveScenarioForSelections(
            myPlayerCategory = newMyPlayerDev.category,
            otherAppsCategory = newOtherRoute.category
        )
        savedPinnedAddress = newMyPlayerDev.address
        isSplitOutputPinActive = true

        prefs.edit()
            .putString(KEY_SCENARIO, nextScenario.id)
            .putBoolean(KEY_IGNORE_FOCUS, true)
            .putInt(KEY_PINNED_DEVICE_ID, newMyPlayerDev.id)
            .putString(KEY_PINNED_CATEGORY, newMyPlayerDev.category.name)
            .putString(KEY_OTHER_APPS_ROUTE_ID, newOtherRoute.routeId)
            .putString(KEY_OTHER_APPS_CATEGORY, newOtherRoute.category.name)
            .putString(KEY_OTHER_APPS_NAME, newOtherRoute.name)
            .apply {
                if (newMyPlayerDev.address.isNotBlank()) putString(KEY_PINNED_ADDRESS, newMyPlayerDev.address)
                else remove(KEY_PINNED_ADDRESS)
            }
            .apply()

        _state.update {
            it.copy(
                activeScenario = nextScenario,
                ignoreAudioFocus = true,
                pinnedDeviceId = newMyPlayerDev.id,
                pinnedCategory = newMyPlayerDev.category,
                otherAppsTargetRouteId = newOtherRoute.routeId,
                otherAppsTargetCategory = newOtherRoute.category,
                otherAppsTargetName = newOtherRoute.name
            )
        }

        val activatedStandby = if (newMyPlayerDev.id < 0 && newMyPlayerDev.address.isNotBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activateStandbyBluetoothSinkIfNeeded(newMyPlayerDev.address)
        } else false

        refreshConnectedDevicesAndApplyRouting(
            forceReapply = true,
            attemptSystemTransfer = !activatedStandby,
            userInitiated = true
        )
        scheduleRouteGuardianIfNeeded()

        mainHandler.postDelayed({
            refreshConnectedDevicesAndApplyRouting(
                forceReapply = activatedStandby,
                attemptSystemTransfer = activatedStandby,
                userInitiated = activatedStandby
            )
        }, 550L)
    }

    internal fun resolveSwappedPair(
        devices: List<ConnectedAudioOutputDevice>,
        routes: List<SystemRouteOption>,
        currentMyPlayerDev: ConnectedAudioOutputDevice,
        currentOtherRoute: SystemRouteOption
    ): Pair<ConnectedAudioOutputDevice, SystemRouteOption>? {
        val newMyPlayerDev = devices.firstOrNull { areSamePhysicalOutput(it, currentOtherRoute) }
            ?: devices.firstOrNull { it.category == currentOtherRoute.category }
            ?: return null
        val newOtherRoute = routes.firstOrNull { areSamePhysicalOutput(currentMyPlayerDev, it) }
            ?: routes.firstOrNull { it.category == currentMyPlayerDev.category }
            ?: return null
        return newMyPlayerDev to newOtherRoute
    }

    private fun chooseAutoComplementOtherRoute(
        myPlayerDevice: ConnectedAudioOutputDevice,
        availableRoutes: List<SystemRouteOption>,
        rawSinks: List<AudioDeviceInfo>
    ): SystemRouteOption? {
        val nonColliding = availableRoutes.filter { !areSamePhysicalOutput(myPlayerDevice, it) }
        if (nonColliding.isEmpty()) return null
        if (myPlayerDevice.category == OutputDeviceCategory.PHONE_SPEAKER ||
            myPlayerDevice.category == OutputDeviceCategory.EARPIECE
        ) {
            return nonColliding.firstOrNull {
                it.category != OutputDeviceCategory.PHONE_SPEAKER &&
                    it.category != OutputDeviceCategory.EARPIECE
            } ?: nonColliding.first()
        }
        val liveExternalAddresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            rawSinks.mapNotNull { sink ->
                runCatching { sink.address?.takeIf { it.isNotBlank() }?.uppercase() }.getOrNull()
            }.toSet()
        } else emptySet()

        val simultaneousSecondExternal = nonColliding.firstOrNull { r ->
            when (r.category) {
                OutputDeviceCategory.WIRED_AUX_HEADPHONES,
                OutputDeviceCategory.USB_DAC_SPEAKER,
                OutputDeviceCategory.BLUETOOTH_LE -> true
                OutputDeviceCategory.BLUETOOTH_A2DP ->
                    r.address.isNotBlank() && r.address.uppercase() in liveExternalAddresses
                else -> false
            }
        }
        return simultaneousSecondExternal
            ?: nonColliding.firstOrNull { it.category == OutputDeviceCategory.PHONE_SPEAKER }
            ?: nonColliding.first()
    }

    /**
     * Refreshes connected sinks & MediaRouter2 system routes, pins MyPlayer's AudioTrack,
     * and optionally transfers Android's `SYSTEM_SESSION` route for Reels / YouTube / Shorts.
     */
    fun refreshConnectedDevicesAndApplyRouting(
        forceReapply: Boolean = false,
        attemptSystemTransfer: Boolean = false,
        userInitiated: Boolean = false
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
            pinnedAddress = savedPinnedAddress,
            excludeOtherAppsAddress = extractMacOrEmpty(current.otherAppsTargetRouteId)
        )

        val splitActive = current.activeScenario != MultiOutputScenario.DEFAULT_SYSTEM ||
            current.pinnedDeviceId != null ||
            current.pinnedCategory != null ||
            !current.otherAppsTargetRouteId.isNullOrBlank() ||
            current.otherAppsTargetCategory != null
        val resolvedCat = resolvedRawInfo?.let { categorizeDevice(it.type) }
        val wantsMyPlayerPin = current.activeScenario != MultiOutputScenario.DEFAULT_SYSTEM ||
            current.pinnedDeviceId != null ||
            current.pinnedCategory != null
        isSplitOutputPinActive = resolvedRawInfo != null || (splitActive && wantsMyPlayerPin)
        isSplitBluetoothPinActive = resolvedCat == OutputDeviceCategory.BLUETOOTH_A2DP ||
            resolvedCat == OutputDeviceCategory.BLUETOOTH_LE
        val targetDeviceId = resolvedRawInfo?.id ?: -1

        if (!splitActive) {
            restoreLegacyMediaRouterIfNeeded()
        }

        runOnMainImmediate {
            val player = attachedPlayer
            if (player != null) {
                val effectiveIgnoreFocus = current.ignoreAudioFocus ||
                    com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.ignoreAudioFocus
                val playerChanged = (lastAppliedPlayer !== player)
                val focusChanged = (lastAppliedIgnoreFocus != effectiveIgnoreFocus)
                val deviceChanged = (lastAppliedDeviceId != targetDeviceId)

                if (playerChanged || focusChanged) {
                    runCatching {
                        player.setAudioAttributes(baseAudioAttributes, /* handleAudioFocus = */ !effectiveIgnoreFocus)
                        player.setHandleAudioBecomingNoisy(!effectiveIgnoreFocus)
                        for (aux in auxiliaryPlayers) {
                            runCatching { aux.setHandleAudioBecomingNoisy(!effectiveIgnoreFocus) }
                        }
                        lastAppliedIgnoreFocus = effectiveIgnoreFocus
                        Log.d(TAG, "Applied handleAudioFocus=${!effectiveIgnoreFocus}")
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
                                synchronized(auxiliaryAudioTracks) {
                                    for (track in auxiliaryAudioTracks) {
                                        runCatching { track.setPreferredDevice(resolvedRawInfo) }
                                    }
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
            val pinnedMatch = when {
                resolvedId != null -> dev.id == resolvedId
                splitActive && savedPinnedAddress.isNotBlank() && dev.address.isNotBlank() ->
                    dev.address.equals(savedPinnedAddress, ignoreCase = true)
                else -> false
            }
            dev.copy(isPinnedByMyPlayer = pinnedMatch)
        }
        val pinnedDeviceObj = updatedDevices.firstOrNull { it.isPinnedByMyPlayer }

        // Query & optionally transfer MediaRouter2 SYSTEM_SESSION for Reels / YouTube / Shorts
        var rawSystemRoutes: List<SystemRouteOption> = buildFallbackSystemRoutes(updatedDevices)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (attemptSystemTransfer && splitActive) {
                tryTransferSystemSessionForOtherApps(
                    myPlayerDevice = pinnedDeviceObj,
                    desiredRouteId = current.otherAppsTargetRouteId,
                    desiredCategory = current.otherAppsTargetCategory,
                    desiredName = current.otherAppsTargetName,
                    scenario = current.activeScenario,
                    userInitiated = userInitiated
                )
            }
            val mr2Snapshot = queryMediaRouter2SystemRoutes(updatedDevices)
            if (mr2Snapshot.isNotEmpty()) {
                rawSystemRoutes = mr2Snapshot
            }
        }

        val hasExplicitOtherTarget = !current.otherAppsTargetRouteId.isNullOrBlank() ||
            current.otherAppsTargetCategory != null
        val matchedExplicitIndex = if (hasExplicitOtherTarget) {
            findMatchingOtherAppsRouteIndex(
                routes = rawSystemRoutes,
                desiredRouteId = current.otherAppsTargetRouteId,
                desiredCategory = current.otherAppsTargetCategory,
                desiredName = current.otherAppsTargetName,
                excludeDeviceForCategoryFallback = pinnedDeviceObj
            )
        } else {
            -1
        }

        val systemRoutesRaw: List<SystemRouteOption> = rawSystemRoutes.mapIndexed { index, opt ->
            val selectedForOther = if (matchedExplicitIndex >= 0) {
                index == matchedExplicitIndex
            } else {
                opt.isSystemActiveRoute
            }
            opt.copy(isSelectedForOtherApps = selectedForOther)
        }

        val prelimSelectedOther = systemRoutesRaw.firstOrNull { it.isSelectedForOtherApps }
        val myPlayerWantsBt = pinnedDeviceObj?.category == OutputDeviceCategory.BLUETOOTH_A2DP ||
            pinnedDeviceObj?.category == OutputDeviceCategory.BLUETOOTH_LE ||
            current.pinnedCategory == OutputDeviceCategory.BLUETOOTH_A2DP ||
            current.pinnedCategory == OutputDeviceCategory.BLUETOOTH_LE ||
            current.activeScenario == MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE
        val otherWantsSpeaker = prelimSelectedOther?.category == OutputDeviceCategory.PHONE_SPEAKER ||
            current.otherAppsTargetCategory == OutputDeviceCategory.PHONE_SPEAKER ||
            (prelimSelectedOther == null && current.activeScenario == MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE)
        val phoneRouteIdSample = systemRoutesRaw.firstOrNull { it.category == OutputDeviceCategory.PHONE_SPEAKER }?.routeId.orEmpty()
        val usesLegacyForceNoBtSplit = splitActive &&
            myPlayerWantsBt &&
            otherWantsSpeaker &&
            isDestructiveLegacyDeviceRoute(phoneRouteIdSample)

        if (splitActive) {
            if (usesLegacyForceNoBtSplit) {
                legacyForceNoBtModeActive = true
                if (isMyPlayerAudioActive()) {
                    @Suppress("DEPRECATION")
                    val a2dpGlobalDefault = runCatching { audioManager.isBluetoothA2dpOn }.getOrDefault(false)
                    if (a2dpGlobalDefault || userInitiated) {
                        mainHandler.postDelayed({
                            if (legacyForceNoBtModeActive && isMyPlayerAudioActive()) pulseLegacyForceNoBtA2dp()
                        }, 80L)
                    }
                }
            } else {
                legacyForceNoBtModeActive = false
                ensureLegacyMediaRouterNeutralized()
            }
        }

        // On LegacyBluetoothRouteController (Android 11–14 / Samsung One UI), SystemMR2Provider
        // intentionally remains on Bluetooth so A2DP stays connected while FORCE_NO_BT_A2DP routes
        // Reels/YouTube to Built-in Speaker whenever MyPlayer plays.
        val systemRoutes: List<SystemRouteOption> = if (usesLegacyForceNoBtSplit && resolvedRawInfo != null) {
            systemRoutesRaw.map { opt ->
                val activeForOtherApps = opt.category == OutputDeviceCategory.PHONE_SPEAKER
                opt.copy(isSystemActiveRoute = activeForOtherApps)
            }
        } else {
            systemRoutesRaw
        }

        val selectedOtherRoute = systemRoutes.firstOrNull { it.isSelectedForOtherApps }
        val activeSystemOtherRoute = systemRoutes.firstOrNull { it.isSystemActiveRoute } ?: selectedOtherRoute

        val myPlayerOutputLabel = pinnedDeviceObj?.productName ?: "System Default Output"
        val otherAppsOutputLabel = selectedOtherRoute?.name
            ?: current.otherAppsTargetName.ifBlank { "System Default Output" }

        val userPickedSameDevice = pinnedDeviceObj != null &&
            selectedOtherRoute != null &&
            areSamePhysicalOutput(pinnedDeviceObj, selectedOtherRoute)

        val trueDualSplit = splitActive &&
            pinnedDeviceObj != null &&
            resolvedRawInfo != null &&
            activeSystemOtherRoute != null &&
            !areSamePhysicalOutput(pinnedDeviceObj, activeSystemOtherRoute) &&
            (selectedOtherRoute == null || selectedOtherRoute.isSystemActiveRoute)

        val needsManualSwitch = splitActive &&
            !usesLegacyForceNoBtSplit &&
            pinnedDeviceObj != null &&
            !userPickedSameDevice &&
            (
                (selectedOtherRoute != null && !selectedOtherRoute.isSystemActiveRoute) ||
                    (activeSystemOtherRoute != null && areSamePhysicalOutput(pinnedDeviceObj, activeSystemOtherRoute))
                ) &&
            updatedDevices.size >= 2

        val summaryText = when {
            trueDualSplit -> {
                val myLabel = pinnedDeviceObj?.productName?.let { shortDeviceName(it) }.orEmpty()
                val otherLabel = (selectedOtherRoute ?: activeSystemOtherRoute)?.name.orEmpty()
                "MyPlayer -> $myLabel • Reels/YT -> $otherLabel"
            }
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

        val promotedId = if (resolvedRawInfo != null &&
            current.pinnedDeviceId != null &&
            current.pinnedDeviceId < 0
        ) {
            prefs.edit().putInt(KEY_PINNED_DEVICE_ID, resolvedRawInfo.id).apply()
            resolvedRawInfo.id
        } else {
            current.pinnedDeviceId
        }

        _state.update {
            it.copy(
                pinnedDeviceId = promotedId,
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
                initOrRebindMediaRouter2IfNeeded(forceRebind = false)
            }
            refreshConnectedDevicesAndApplyRouting(
                forceReapply = true,
                attemptSystemTransfer = true,
                userInitiated = true
            )
            mainHandler.postDelayed({
                refreshConnectedDevicesAndApplyRouting(forceReapply = false, attemptSystemTransfer = false)
            }, 500L)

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
        val sysCtrl = runCatching { mr2.systemController }.getOrNull()
            ?: runCatching { mr2.controllers.firstOrNull() }.getOrNull()
        val selected = runCatching { sysCtrl?.selectedRoutes.orEmpty() }.getOrDefault(emptyList())
        val transferable = runCatching { sysCtrl?.transferableRoutes.orEmpty() }.getOrDefault(emptyList())
        val selectable = runCatching { sysCtrl?.selectableRoutes.orEmpty() }.getOrDefault(emptyList())
        val discovered = runCatching { mr2.routes }.getOrDefault(emptyList())

        val byId = LinkedHashMap<String, MediaRoute2Info>()
        for (r in selected + transferable + selectable + discovered) {
            if (!r.isSystemRoute && !r.id.contains("SystemMediaRoute2Provider", ignoreCase = true) &&
                !r.id.contains("BUILTIN_SPEAKER", ignoreCase = true) &&
                !r.id.contains("DEVICE_ROUTE", ignoreCase = true) &&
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
                val isSelected = isMediaRouteAlreadySelected(r, routes, selectedIds)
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
                            isSystemActiveRoute = isSelected,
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
                    val btSelected = matchingMr2 != null && matchingMr2.id in selectedIds
                    options.add(
                        SystemRouteOption(
                            routeId = matchingMr2?.id ?: addr,
                            name = name,
                            category = OutputDeviceCategory.BLUETOOTH_A2DP,
                            address = addr,
                            isSelectedForOtherApps = btSelected,
                            isSystemActiveRoute = btSelected,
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
        desiredName: String = "",
        scenario: MultiOutputScenario,
        userInitiated: Boolean = false
    ) {
        runCatching {
            val mr2 = (mediaRouter2Obj as? MediaRouter2) ?: MediaRouter2.getInstance(appContext).also {
                mediaRouter2Obj = it
            }
            val (routes, selectedIds) = collectAllMediaRouter2Routes()
            if (routes.isEmpty()) return

            val explicitById: MediaRoute2Info? = if (!desiredRouteId.isNullOrBlank()) {
                routes.firstOrNull { r ->
                    r.id == desiredRouteId ||
                        r.id.endsWith(":$desiredRouteId", ignoreCase = true) ||
                        (MAC_REGEX.find(desiredRouteId)?.value?.let { mac ->
                            r.id.contains(mac, ignoreCase = true)
                        } == true)
                }
            } else null

            val explicitByName: MediaRoute2Info? = if (explicitById == null && desiredName.isNotBlank()) {
                val targetName = shortDeviceName(desiredName)
                routes.firstOrNull { r ->
                    val rName = shortDeviceName(r.name?.toString()?.trim().orEmpty())
                    rName.equals(targetName, ignoreCase = true) &&
                        (desiredCategory == null || categorizeMediaRoute2Info(r) == desiredCategory)
                }
            } else null

            val explicitByCategory: MediaRoute2Info? = if (explicitById == null && explicitByName == null && desiredCategory != null) {
                routes.firstOrNull { r ->
                    categorizeMediaRoute2Info(r) == desiredCategory &&
                        (myPlayerDevice == null || !isRouteMatchingDevice(r, myPlayerDevice))
                }
            } else null

            val targetRoute: MediaRoute2Info? = explicitById
                ?: explicitByName
                ?: explicitByCategory
                ?: when (scenario) {
                    MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE -> {
                        routes.firstOrNull { categorizeMediaRoute2Info(it) == OutputDeviceCategory.PHONE_SPEAKER }
                    }
                    MultiOutputScenario.SCENARIO_2_MYPLAYER_SPEAKER_REELS_EARBUDS -> {
                        routes.firstOrNull { r ->
                            val cat = categorizeMediaRoute2Info(r)
                            (cat == OutputDeviceCategory.BLUETOOTH_A2DP || cat == OutputDeviceCategory.BLUETOOTH_LE) &&
                                (myPlayerDevice == null || !isRouteMatchingDevice(r, myPlayerDevice))
                        }
                    }
                    MultiOutputScenario.SCENARIO_3_DUAL_EXTERNAL_SINKS -> {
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
                    MultiOutputScenario.DEFAULT_SYSTEM -> null
                }

            if (targetRoute != null) {
                val targetCat = categorizeMediaRoute2Info(targetRoute)
                val myPlayerWantsBluetooth = myPlayerDevice?.category == OutputDeviceCategory.BLUETOOTH_A2DP ||
                    myPlayerDevice?.category == OutputDeviceCategory.BLUETOOTH_LE ||
                    _state.value.pinnedCategory == OutputDeviceCategory.BLUETOOTH_A2DP ||
                    _state.value.pinnedCategory == OutputDeviceCategory.BLUETOOTH_LE ||
                    scenario == MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE

                // CRITICAL (Samsung One UI & Android 11–14 LegacyBluetoothRouteController):
                // Never call MediaRouter2.transferTo(DEVICE_ROUTE) when MyPlayer wants Bluetooth,
                // because LegacyBluetoothRouteController calls BluetoothAdapter.removeActiveDevice(),
                // disconnecting AUDIO_DEVICE_OUT_BLUETOOTH_A2DP globally!
                // Instead, ensure MyPlayer's Bluetooth A2DP sink IS active in MR2, and route Other Apps
                // to Built-in Speaker via FORCE_NO_BT_A2DP (pulseLegacyForceNoBtA2dp).
                if (targetCat == OutputDeviceCategory.PHONE_SPEAKER &&
                    myPlayerWantsBluetooth &&
                    isDestructiveLegacyDeviceRoute(targetRoute.id)
                ) {
                    legacyForceNoBtModeActive = true
                    val desiredBtMac = myPlayerDevice?.address?.ifBlank { savedPinnedAddress } ?: savedPinnedAddress
                    val reconnectBtRoute = routes.firstOrNull { r ->
                        val c = categorizeMediaRoute2Info(r)
                        (c == OutputDeviceCategory.BLUETOOTH_A2DP || c == OutputDeviceCategory.BLUETOOTH_LE) &&
                            (desiredBtMac.isBlank() || r.id.contains(desiredBtMac, ignoreCase = true))
                    }
                    if (reconnectBtRoute != null && !isMediaRouteAlreadySelected(reconnectBtRoute, routes, selectedIds)) {
                        val now = SystemClock.elapsedRealtime()
                        transferInFlightUntilMs = now + 900L
                        Log.d(TAG, "Re-activating Bluetooth A2DP sink ${reconnectBtRoute.id} for MyPlayer before FORCE_NO_BT_A2DP split")
                        mr2.transferTo(reconnectBtRoute)
                        mainHandler.removeCallbacks(postTransferPinReassertRunnable)
                        mainHandler.postDelayed(postTransferPinReassertRunnable, 450L)
                    }
                    if (isMyPlayerAudioActive()) {
                        mainHandler.postDelayed({
                            if (legacyForceNoBtModeActive && isMyPlayerAudioActive()) pulseLegacyForceNoBtA2dp()
                        }, 80L)
                    }
                    return
                }

                legacyForceNoBtModeActive = false
                clearLegacyForceNoBtA2dpIfNeeded()

                if (!isMediaRouteAlreadySelected(targetRoute, routes, selectedIds)) {
                    val now = SystemClock.elapsedRealtime()
                    if (!transferLimiter.shouldAllowTransfer(targetRoute.id, now, userInitiated)) {
                        Log.d(TAG, "Skipped auto transferTo(${targetRoute.name}) by cooldown/breaker")
                        return
                    }
                    transferInFlightUntilMs = now + 900L
                    Log.d(TAG, "Transferring SYSTEM_SESSION (Other Apps, user=$userInitiated) to route=${targetRoute.id} (${targetRoute.name})")
                    mr2.transferTo(targetRoute)
                    systemRouteMovedByMyPlayer = true
                    mainHandler.removeCallbacks(postTransferPinReassertRunnable)
                    mainHandler.postDelayed(postTransferPinReassertRunnable, 350L)
                }
            }
        }.onFailure { e ->
            Log.w(TAG, "MediaRouter2 transferTo skipped: ${e.message}")
        }
    }

    private fun restoreDefaultSystemMediaRouteIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        runCatching {
            val mr2 = (mediaRouter2Obj as? MediaRouter2) ?: return
            val (routes, selectedIds) = collectAllMediaRouter2Routes()
            val selectedIsPhone = routes.any {
                it.id in selectedIds && categorizeMediaRoute2Info(it) == OutputDeviceCategory.PHONE_SPEAKER
            }
            if (!systemRouteMovedByMyPlayer && !selectedIsPhone) return
            val btOrExternal = routes.firstOrNull { r ->
                val cat = categorizeMediaRoute2Info(r)
                cat == OutputDeviceCategory.BLUETOOTH_A2DP ||
                    cat == OutputDeviceCategory.BLUETOOTH_LE ||
                    cat == OutputDeviceCategory.WIRED_AUX_HEADPHONES ||
                    cat == OutputDeviceCategory.USB_DAC_SPEAKER
            }
            if (btOrExternal != null && btOrExternal.id !in selectedIds) {
                val now = SystemClock.elapsedRealtime()
                transferInFlightUntilMs = now + 900L
                mr2.transferTo(btOrExternal)
            }
            systemRouteMovedByMyPlayer = false
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun isMediaRouteAlreadySelected(
        target: MediaRoute2Info,
        allRoutes: List<MediaRoute2Info>,
        selectedIds: Set<String>
    ): Boolean {
        if (target.id in selectedIds) return true
        val targetCat = categorizeMediaRoute2Info(target)
        val targetMac = MAC_REGEX.find(target.id)?.value.orEmpty()
        val targetOption = SystemRouteOption(
            routeId = target.id,
            name = target.name?.toString()?.trim().orEmpty(),
            category = targetCat,
            address = targetMac
        )
        return allRoutes.any { sel ->
            if (sel.id !in selectedIds) return@any false
            val selOption = SystemRouteOption(
                routeId = sel.id,
                name = sel.name?.toString()?.trim().orEmpty(),
                category = categorizeMediaRoute2Info(sel),
                address = MAC_REGEX.find(sel.id)?.value.orEmpty()
            )
            areSystemRoutesEquivalent(targetOption, selOption)
        }
    }

    internal fun areSystemRoutesEquivalent(
        a: SystemRouteOption,
        b: SystemRouteOption
    ): Boolean {
        if (a.routeId.equals(b.routeId, ignoreCase = true)) return true
        if (a.category == OutputDeviceCategory.PHONE_SPEAKER &&
            b.category == OutputDeviceCategory.PHONE_SPEAKER
        ) {
            return true
        }
        val macA = a.address.ifBlank { extractMacOrEmpty(a.routeId) }
        val macB = b.address.ifBlank { extractMacOrEmpty(b.routeId) }
        if (macA.isNotBlank() && macB.isNotBlank()) {
            return macA.equals(macB, ignoreCase = true)
        }
        if (a.category == b.category && (
                a.category == OutputDeviceCategory.WIRED_AUX_HEADPHONES ||
                    a.category == OutputDeviceCategory.USB_DAC_SPEAKER ||
                    a.category == OutputDeviceCategory.HDMI_TV
                )
        ) {
            return true
        }
        return false
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun activateStandbyBluetoothSinkIfNeeded(macAddress: String): Boolean {
        return runCatching {
            val mr2 = (mediaRouter2Obj as? MediaRouter2) ?: MediaRouter2.getInstance(appContext).also {
                mediaRouter2Obj = it
            }
            val (routes, selectedIds) = collectAllMediaRouter2Routes()
            val btRoute = routes.firstOrNull { it.id.contains(macAddress, ignoreCase = true) } ?: return false
            if (btRoute.id !in selectedIds) {
                transferInFlightUntilMs = SystemClock.elapsedRealtime() + 900L
                mr2.transferTo(btRoute)
                true
            } else {
                false
            }
        }.getOrDefault(false)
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
                idUpper.contains("DEVICE_ROUTE") ||
                idUpper.contains("DEFAULT_ROUTE") ||
                nameLower == "phone" ||
                nameLower == "tablet" ||
                nameLower.contains("phone speaker") ||
                nameLower.contains("tablet speaker") ||
                nameLower.contains("built-in speaker") ||
                nameLower.contains("this phone") ||
                nameLower.contains("this tablet") -> OutputDeviceCategory.PHONE_SPEAKER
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

    internal fun areSamePhysicalOutput(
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
        val devShort = shortDeviceName(device.productName)
        val routeShort = shortDeviceName(route.name)
        if (device.category == route.category && devShort.isNotBlank() && routeShort.isNotBlank() &&
            devShort.equals(routeShort, ignoreCase = true)
        ) {
            return true
        }
        return false
    }

    internal fun deriveScenarioForSelections(
        myPlayerCategory: OutputDeviceCategory?,
        otherAppsCategory: OutputDeviceCategory?
    ): MultiOutputScenario {
        if (myPlayerCategory == null) return MultiOutputScenario.DEFAULT_SYSTEM
        return when {
            myPlayerCategory == OutputDeviceCategory.PHONE_SPEAKER ||
                myPlayerCategory == OutputDeviceCategory.EARPIECE ->
                MultiOutputScenario.SCENARIO_2_MYPLAYER_SPEAKER_REELS_EARBUDS
            otherAppsCategory == OutputDeviceCategory.PHONE_SPEAKER ->
                MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE
            otherAppsCategory != null &&
                otherAppsCategory != OutputDeviceCategory.PHONE_SPEAKER &&
                otherAppsCategory != OutputDeviceCategory.EARPIECE ->
                MultiOutputScenario.SCENARIO_3_DUAL_EXTERNAL_SINKS
            myPlayerCategory == OutputDeviceCategory.BLUETOOTH_A2DP ||
                myPlayerCategory == OutputDeviceCategory.BLUETOOTH_LE ->
                MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE
            else ->
                MultiOutputScenario.SCENARIO_3_DUAL_EXTERNAL_SINKS
        }
    }

    internal fun findMatchingOtherAppsRouteIndex(
        routes: List<SystemRouteOption>,
        desiredRouteId: String?,
        desiredCategory: OutputDeviceCategory?,
        desiredName: String,
        excludeDeviceForCategoryFallback: ConnectedAudioOutputDevice? = null
    ): Int {
        if (routes.isEmpty()) return -1
        if (!desiredRouteId.isNullOrBlank()) {
            val byId = routes.indexOfFirst { opt ->
                opt.routeId == desiredRouteId ||
                    opt.routeId.endsWith(":$desiredRouteId", ignoreCase = true) ||
                    (MAC_REGEX.find(desiredRouteId)?.value?.let { mac ->
                        opt.address.equals(mac, ignoreCase = true) ||
                            opt.routeId.contains(mac, ignoreCase = true)
                    } == true)
            }
            if (byId >= 0) return byId
        }
        if (desiredName.isNotBlank()) {
            val targetShort = shortDeviceName(desiredName)
            val byName = routes.indexOfFirst { opt ->
                shortDeviceName(opt.name).equals(targetShort, ignoreCase = true) &&
                    (desiredCategory == null || opt.category == desiredCategory)
            }
            if (byName >= 0) return byName
        }
        if (desiredCategory != null) {
            val byCat = routes.indexOfFirst { opt ->
                opt.category == desiredCategory &&
                    (excludeDeviceForCategoryFallback == null || !areSamePhysicalOutput(excludeDeviceForCategoryFallback, opt))
            }
            if (byCat >= 0) return byCat
            if (excludeDeviceForCategoryFallback != null &&
                excludeDeviceForCategoryFallback.category != OutputDeviceCategory.PHONE_SPEAKER
            ) {
                val phoneFallback = routes.indexOfFirst { it.category == OutputDeviceCategory.PHONE_SPEAKER }
                if (phoneFallback >= 0) return phoneFallback
            }
        }
        return -1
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
                isSystemActiveRoute = defaultSelected,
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

        // Surface paired & connected standby Bluetooth audio devices (e.g. 2nd connected Earbuds or Speaker)
        // in Picker 1 as well so both Picker 1 and Picker 2 show all connected wireless devices.
        if (hasBluetoothRoutingPermission()) {
            runCatching {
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
                    if (mapped.any {
                            (it.address.isNotBlank() && it.address.equals(addr, ignoreCase = true)) ||
                                shortDeviceName(it.productName).equals(name, ignoreCase = true)
                        }
                    ) {
                        continue
                    }
                    val isAudio = runCatching {
                        val major = btDev.bluetoothClass?.majorDeviceClass
                        major == android.bluetooth.BluetoothClass.Device.Major.AUDIO_VIDEO ||
                            EARBUDS_KEYWORDS.any { name.lowercase().contains(it) } ||
                            SPEAKER_KEYWORDS.any { name.lowercase().contains(it) }
                    }.getOrDefault(false)
                    if (!isAudio) continue

                    val syntheticId = -((addr.uppercase().hashCode() and 0x3FFFFFFF) + 1000)
                    val typeLabel = "Bluetooth Connected"
                    val friendly = "$name ($typeLabel)"
                    mapped.add(
                        ConnectedAudioOutputDevice(
                            id = syntheticId,
                            productName = friendly,
                            type = AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                            typeLabel = typeLabel,
                            category = OutputDeviceCategory.BLUETOOTH_A2DP,
                            address = addr,
                            isLikelySpeaker = isDeviceLikelySpeaker(OutputDeviceCategory.BLUETOOTH_A2DP, 0, friendly)
                        )
                    )
                }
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
        pinnedAddress: String = "",
        excludeOtherAppsAddress: String = ""
    ): AudioDeviceInfo? {
        if (scenario == MultiOutputScenario.DEFAULT_SYSTEM && pinnedId == null && pinnedCategory == null) {
            return null
        }

        // 1. Exact hardware device ID match if still connected (positive OS AudioDeviceInfo IDs)
        if (pinnedId != null && pinnedId >= 0) {
            rawSinks.firstOrNull {
                it.id == pinnedId &&
                    (pinnedCategory == null || categorizeDevice(it.type) == pinnedCategory)
            }?.let { return it }
        }

        // 2. Reconnected Bluetooth MAC address match (survives disconnect/reconnect port ID change)
        if (pinnedAddress.isNotBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            rawSinks.firstOrNull {
                runCatching { it.address.equals(pinnedAddress, ignoreCase = true) }.getOrDefault(false)
            }?.let { return it }
            // When user pinned a specific BT device by MAC address, do not silently fall back to
            // a DIFFERENT Bluetooth device that is currently assigned to Reels / Other Apps.
            if (pinnedCategory == OutputDeviceCategory.BLUETOOTH_A2DP ||
                pinnedCategory == OutputDeviceCategory.BLUETOOTH_LE
            ) {
                rawSinks.firstOrNull { sink ->
                    categorizeDevice(sink.type) == pinnedCategory &&
                        (excludeOtherAppsAddress.isBlank() ||
                            !runCatching { sink.address.equals(excludeOtherAppsAddress, ignoreCase = true) }.getOrDefault(false)) &&
                        runCatching { sink.address.isNullOrBlank() }.getOrDefault(true)
                }?.let { return it }
                return null
            }
        }

        // 2b. Direct category match if user explicitly pinned a category (e.g., Phone Speaker)
        if (pinnedCategory != null) {
            rawSinks.firstOrNull { sink ->
                categorizeDevice(sink.type) == pinnedCategory &&
                    (excludeOtherAppsAddress.isBlank() ||
                        Build.VERSION.SDK_INT < Build.VERSION_CODES.P ||
                        !runCatching { sink.address.equals(excludeOtherAppsAddress, ignoreCase = true) }.getOrDefault(false))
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
        if (pinned != null && selectedOtherRoute != null && areSamePhysicalOutput(pinned, selectedOtherRoute)) {
            return "Both MyPlayer and Reels/YouTube are currently set to ${shortDeviceName(pinned.productName)}. Pick a different device in section 1 or 2 to split audio."
        }
        if (needsManualSwitch && pinned != null) {
            val activeExternalCount = allDevices.count {
                it.category == OutputDeviceCategory.BLUETOOTH_A2DP || it.category == OutputDeviceCategory.BLUETOOTH_LE
            }
            if ((selectedOtherRoute?.category == OutputDeviceCategory.BLUETOOTH_A2DP) && activeExternalCount < 2) {
                return "Phone Bluetooth hardware currently keeps 1 active Classic A2DP stream (${shortDeviceName(pinned.productName)}). Pick Phone Speaker / LE Audio / Wired Earbuds for Reels/YouTube, or tap 'Switch Reels/YT Output'."
            }
            val targetOtherLabel = selectedOtherRoute?.name ?: "Phone Speaker or 2nd Earbuds"
            return "MyPlayer is locked to ${shortDeviceName(pinned.productName)}. Tap 'Switch Reels/YT Output' below and select '$targetOtherLabel' to confirm on OS."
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
            initOrRebindMediaRouter2IfNeeded(forceRebind = false)
            refreshConnectedDevicesAndApplyRouting(
                forceReapply = false,
                attemptSystemTransfer = true,
                userInitiated = true
            )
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
        mainHandler.postDelayed({ refreshConnectedDevicesAndApplyRouting(forceReapply = false, attemptSystemTransfer = false) }, 900L)
        mainHandler.postDelayed({ refreshConnectedDevicesAndApplyRouting(forceReapply = false, attemptSystemTransfer = false) }, 2200L)
    }

    fun openOemSeparateAppSoundSettings(activityOrContext: Context) {
        if (!MULTI_OUTPUT_ENABLED) return
        val oemIntents = listOf(
            Intent().setClassName(
                "com.samsung.android.setting.multisound",
                "com.samsung.android.setting.multisound.MultiSoundSettingsActivity"
            ),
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
