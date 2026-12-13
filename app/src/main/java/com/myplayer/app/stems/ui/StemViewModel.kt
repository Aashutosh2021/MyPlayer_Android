package com.myplayer.app.stems.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myplayer.app.stems.data.StemGesturePresetStore
import com.myplayer.app.stems.model.StemGestureLoopMode
import com.myplayer.app.stems.model.StemGesturePreset
import com.myplayer.app.stems.model.StemRecordedGesture
import com.myplayer.app.stems.data.StemCacheManager
import com.myplayer.app.stems.data.StemModelDownloader
import com.myplayer.app.stems.engine.StemPlaybackMixer
import com.myplayer.app.stems.engine.StemSeparationCoordinator
import com.myplayer.app.stems.engine.StemSeparationService
import com.myplayer.app.stems.model.SeparatedStemTrack
import com.myplayer.app.stems.model.StemMixPreset
import com.myplayer.app.stems.model.StemMixState
import com.myplayer.app.stems.model.StemModelTier
import com.myplayer.app.stems.model.StemSeparationState
import com.myplayer.app.stems.model.StemManualPath
import com.myplayer.app.stems.model.StemSpatial8dConfig
import com.myplayer.app.stems.model.StemSpatialMotionMode
import com.myplayer.app.stems.model.StemSpatialPoint
import com.myplayer.app.stems.model.StemSpatialTelemetry
import com.myplayer.app.stems.model.StemType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Hilt ViewModel connecting [StemStudioScreen] & [StemMixerBottomSheet] to
 * [StemSeparationCoordinator], [StemPlaybackMixer], [StemModelDownloader], and [StemCacheManager].
 */
@HiltViewModel
class StemViewModel @Inject constructor(
    private val coordinator: StemSeparationCoordinator,
    private val mixer: StemPlaybackMixer,
    private val modelDownloader: StemModelDownloader,
    private val cacheManager: StemCacheManager,
    private val gesturePresetStore: StemGesturePresetStore
) : ViewModel() {

    val separationState: StateFlow<StemSeparationState> = coordinator.state
    val mixState: StateFlow<StemMixState> = mixer.mixState
    val spatial8dConfig: StateFlow<StemSpatial8dConfig> = mixer.spatial8dConfig
    val spatialTelemetry: StateFlow<StemSpatialTelemetry> = mixer.spatialTelemetry
    val isPlaying: StateFlow<Boolean> = mixer.isPlaying
    val positionMs: StateFlow<Long> = mixer.positionMs
    val durationMs: StateFlow<Long> = mixer.durationMs

    private val _selectedTier = MutableStateFlow(modelDownloader.recommendedTier())
    val selectedTier: StateFlow<StemModelTier> = _selectedTier.asStateFlow()

    private val _downloadedTiers = MutableStateFlow(scanDownloadedTiers())
    val downloadedTiers: StateFlow<Set<StemModelTier>> = _downloadedTiers.asStateFlow()

    private val _savedTracks = MutableStateFlow<List<SeparatedStemTrack>>(emptyList())
    val savedTracks: StateFlow<List<SeparatedStemTrack>> = _savedTracks.asStateFlow()

    private val _gesturePresets = MutableStateFlow<List<StemGesturePreset>>(emptyList())
    val gesturePresets: StateFlow<List<StemGesturePreset>> = _gesturePresets.asStateFlow()

    private var modelDownloadJob: Job? = null

    init {
        refreshSavedTracks()
        _gesturePresets.value = gesturePresetStore.loadPresets()
        gesturePresetStore.loadActiveState()?.let { saved ->
            mixer.restoreSavedManual3dState(saved.manualPositions, saved.recordedGestures)
        }
    }

    fun refreshSavedTracks() {
        _savedTracks.value = cacheManager.getAllSavedTracks()
    }

    fun loadSavedTrack(track: SeparatedStemTrack) {
        cacheManager.setLastCompletedTrackId(track.trackId)
        coordinator.updateState(StemSeparationState.Ready(track))
        mixer.loadTrack(track, autoPlay = true)
    }

    /** Deletes ONLY the specified song's saved 4 stems without touching any other saved song. */
    fun deleteSavedTrack(trackId: String) {
        val currentReady = separationState.value as? StemSeparationState.Ready
        if (currentReady?.track?.trackId == trackId || mixer.activeTrack.value?.trackId == trackId) {
            mixer.stop()
            coordinator.reset()
        }
        cacheManager.deleteTrackCache(trackId)
        refreshSavedTracks()
    }

    fun trackSizeMb(track: SeparatedStemTrack): Float {
        val bytes = track.stemFiles.values.sumOf { if (it.exists()) it.length() else 0L }
        return bytes / (1024f * 1024f)
    }

    private fun scanDownloadedTiers(): Set<StemModelTier> {
        return StemModelTier.entries.filter { modelDownloader.isModelDownloaded(it) }.toSet()
    }

    fun selectTier(tier: StemModelTier) {
        _selectedTier.value = tier
    }

    fun recommendedTier(): StemModelTier = modelDownloader.recommendedTier()
    fun isModelDownloaded(tier: StemModelTier): Boolean = tier in _downloadedTiers.value
    fun deviceRamMb(): Int = modelDownloader.getDeviceTotalRamMb()
    fun cacheSizeMb(): Float = cacheManager.totalCacheBytes() / (1024f * 1024f)

    /**
     * Downloads only the chosen ONNX model in-app (no models bundled in APK).
     * Once complete, refreshes [downloadedTiers] and returns cleanly to [StemSeparationState.Idle]
     * so the user can tap "Separate 4 Stems" immediately.
     */
    fun downloadSelectedModel(tier: StemModelTier = _selectedTier.value) {
        if (modelDownloader.isModelDownloaded(tier)) {
            _downloadedTiers.value = scanDownloadedTiers()
            return
        }
        modelDownloadJob?.cancel()
        modelDownloadJob = viewModelScope.launch {
            try {
                coordinator.updateState(StemSeparationState.DownloadingModel(tier, 0f))
                modelDownloader.ensureModelDownloaded(tier) { progress ->
                    coordinator.updateState(StemSeparationState.DownloadingModel(tier, progress))
                }
                _downloadedTiers.value = scanDownloadedTiers()
                coordinator.reset()
            } catch (_: CancellationException) {
                coordinator.reset()
            } catch (e: Exception) {
                coordinator.updateState(
                    StemSeparationState.Error(
                        "Model download failed: ${e.message ?: "Check internet connection & hosted model URL."}"
                    )
                )
            }
        }
    }

    fun deleteModel(tier: StemModelTier) {
        modelDownloader.deleteModel(tier)
        _downloadedTiers.value = scanDownloadedTiers()
    }

    fun checkCachedOrStart(
        context: Context,
        trackId: String,
        title: String,
        artist: String,
        sourceUri: String
    ) {
        val cached = cacheManager.findCachedTrack(trackId, title, artist)
        if (cached != null) {
            cacheManager.setLastCompletedTrackId(cached.trackId)
            coordinator.updateState(StemSeparationState.Ready(cached))
            mixer.loadTrack(cached, autoPlay = true)
            refreshSavedTracks()
            return
        }
        val tier = _selectedTier.value
        if (!modelDownloader.isModelDownloaded(tier)) {
            // Download user-chosen model first, then automatically start separation
            modelDownloadJob?.cancel()
            modelDownloadJob = viewModelScope.launch {
                try {
                    coordinator.updateState(StemSeparationState.DownloadingModel(tier, 0f))
                    modelDownloader.ensureModelDownloaded(tier) { progress ->
                        coordinator.updateState(StemSeparationState.DownloadingModel(tier, progress))
                    }
                    _downloadedTiers.value = scanDownloadedTiers()
                    StemSeparationService.startSeparation(
                        context = context,
                        trackId = trackId,
                        title = title,
                        artist = artist,
                        sourceUri = sourceUri,
                        tier = tier
                    )
                } catch (_: CancellationException) {
                    coordinator.reset()
                } catch (e: Exception) {
                    coordinator.updateState(
                        StemSeparationState.Error(
                            "Model download failed: ${e.message ?: "Check internet connection & hosted model URL."}"
                        )
                    )
                }
            }
            return
        }
        StemSeparationService.startSeparation(
            context = context,
            trackId = trackId,
            title = title,
            artist = artist,
            sourceUri = sourceUri,
            tier = tier
        )
    }

    fun onTrackReady() {
        val ready = separationState.value as? StemSeparationState.Ready ?: return
        refreshSavedTracks()
        if (mixer.activeTrack.value?.trackId != ready.track.trackId) {
            mixer.loadTrack(ready.track, autoPlay = true)
        }
    }

    fun syncSelectedTrack(trackId: String, title: String = "", artist: String = "") {
        refreshSavedTracks()
        if (trackId.isBlank() && title.isBlank()) return
        val matched = cacheManager.findCachedTrack(trackId, title, artist)
        when (val current = separationState.value) {
            is StemSeparationState.Ready -> {
                val sameCurrent = current.track.trackId == trackId ||
                    (matched != null && matched.trackId == current.track.trackId)
                if (!sameCurrent) {
                    mixer.stop()
                    if (matched != null) {
                        coordinator.updateState(StemSeparationState.Ready(matched))
                    } else {
                        coordinator.reset()
                    }
                }
            }
            is StemSeparationState.Idle, is StemSeparationState.Error -> {
                if (matched != null) {
                    coordinator.updateState(StemSeparationState.Ready(matched))
                }
            }
            else -> Unit
        }
    }

    fun cancelSeparation(context: Context) {
        modelDownloadJob?.cancel()
        modelDownloadJob = null
        StemSeparationService.cancelSeparation(context)
        coordinator.reset()
    }

    fun togglePlayPause() = mixer.togglePlayPause()
    fun seekTo(ms: Long) = mixer.seekTo(ms)
    fun setStemGain(type: StemType, gain: Float) = mixer.setStemGain(type, gain)
    fun toggleMute(type: StemType) = mixer.toggleMute(type)
    fun toggleSolo(type: StemType) = mixer.toggleSolo(type)
    fun applyPreset(preset: StemMixPreset) = mixer.applyPreset(preset)

    fun setSpatial8dEnabled(enabled: Boolean) = mixer.setSpatial8dEnabled(enabled)
    fun setSpatial8dMode(mode: StemSpatialMotionMode) = mixer.setSpatial8dMode(mode)
    fun setSpatial8dSpeed(speedHz: Float) = mixer.setSpatial8dSpeed(speedHz)
    fun setSpatial8dDepth(depth: Float) = mixer.setSpatial8dDepth(depth)
    fun setSpatial8dRoomAmbience(roomAmbience: Float) = mixer.setSpatial8dRoomAmbience(roomAmbience)
    fun setSpatial8dSwapLeftRight(swap: Boolean) = mixer.setSpatial8dSwapLeftRight(swap)
    fun setStemManualPath(stem: StemType, path: StemManualPath) = mixer.setStemManualPath(stem, path)
    private fun persistActiveManual3dState() {
        val cfg = mixer.spatial8dConfig.value
        gesturePresetStore.saveActiveState(cfg.manualPositions, cfg.recordedGestures)
    }

    fun setStemManualPosition(stem: StemType, point: StemSpatialPoint) {
        mixer.setStemManualPosition(stem, point)
        persistActiveManual3dState()
    }

    fun captureAndMoveStem(stem: StemType, point: StemSpatialPoint) {
        mixer.captureAndMoveStem(stem, point)
        persistActiveManual3dState()
    }

    fun resetManualSpatialPositions() {
        mixer.resetManualSpatialPositions()
        persistActiveManual3dState()
    }

    fun setStemRecordedGesture(stem: StemType, gesture: StemRecordedGesture) {
        mixer.setStemRecordedGesture(stem, gesture)
        persistActiveManual3dState()
    }

    fun updateStemGestureSettings(
        stem: StemType,
        loopMode: StemGestureLoopMode? = null,
        speedMultiplier: Float? = null
    ) {
        mixer.updateStemGestureSettings(stem, loopMode, speedMultiplier)
        persistActiveManual3dState()
    }

    fun clearStemRecordedGesture(stem: StemType) {
        mixer.clearStemRecordedGesture(stem)
        persistActiveManual3dState()
    }

    fun saveCurrentAsGesturePreset(name: String) {
        val cfg = mixer.spatial8dConfig.value
        _gesturePresets.value = gesturePresetStore.savePreset(
            name = name,
            manualPositions = cfg.manualPositions,
            recordedGestures = cfg.recordedGestures
        )
    }

    fun applyGesturePreset(preset: StemGesturePreset) {
        mixer.applyGesturePreset(preset)
        persistActiveManual3dState()
    }

    fun deleteGesturePreset(presetId: String) {
        _gesturePresets.value = gesturePresetStore.deletePreset(presetId)
    }
    fun resetManualSpatialPaths() = mixer.resetManualSpatialPaths()

    /**
     * Exports a single separated stem WAV file to `/Music/MyPlayer/Stems/` via MediaStore (API 29+)
     * or legacy public Music directory (API < 29).
     */
    fun exportStemToMusic(
        context: Context,
        trackId: String,
        trackTitle: String,
        stem: StemType,
        onResult: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val track = cacheManager.findCachedTrack(trackId, trackTitle)
                        ?: throw IllegalStateException("Separated stem not found in cache.")
                    val srcFile = track.stemFiles[stem]
                        ?.takeIf { it.exists() && it.length() > 44L }
                        ?: throw IllegalStateException("${stem.label} stem file is missing.")

                    val cleanTitle = trackTitle
                        .replace(Regex("[^a-zA-Z0-9._ -]"), "")
                        .trim()
                        .take(40)
                        .ifBlank { "MyPlayer_Track" }
                    val fileName = "${cleanTitle}_${stem.shortLabel}.wav"

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val values = ContentValues().apply {
                            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                            put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                            put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/MyPlayer/Stems")
                            put(MediaStore.Audio.Media.IS_PENDING, 1)
                        }
                        val resolver = context.contentResolver
                        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                            ?: throw IllegalStateException("Could not create MediaStore entry.")
                        try {
                            resolver.openOutputStream(uri)?.use { out ->
                                srcFile.inputStream().use { input -> input.copyTo(out) }
                            } ?: throw IllegalStateException("Could not open output stream.")
                            values.clear()
                            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                            resolver.update(uri, values, null, null)
                        } catch (t: Throwable) {
                            runCatching { resolver.delete(uri, null, null) }
                            throw t
                        }
                        "Music/MyPlayer/Stems/$fileName"
                    } else {
                        @Suppress("DEPRECATION")
                        val outDir = File(
                            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                            "MyPlayer/Stems"
                        ).apply { mkdirs() }
                        val dest = File(outDir, fileName)
                        srcFile.copyTo(dest, overwrite = true)
                        dest.absolutePath
                    }
                }
            }
            onResult(result)
        }
    }

    /** Shares a single separated stem WAV via Android FileProvider. */
    fun shareStemFile(
        context: Context,
        trackId: String,
        trackTitle: String,
        stem: StemType
    ): Result<Unit> = runCatching {
        val track = cacheManager.findCachedTrack(trackId, trackTitle)
            ?: throw IllegalStateException("Separated stem not found in cache.")
        val srcFile = track.stemFiles[stem]
            ?.takeIf { it.exists() && it.length() > 44L }
            ?: throw IllegalStateException("${stem.label} stem file is missing.")

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            srcFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "$trackTitle - ${stem.label} (MyPlayer AI Stems)")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share ${stem.label} Stem"))
    }

    fun clearCache() {
        mixer.stop()
        cacheManager.clearAll()
        coordinator.reset()
        refreshSavedTracks()
    }

    override fun onCleared() {
        modelDownloadJob?.cancel()
        mixer.pause()
        super.onCleared()
    }
}
