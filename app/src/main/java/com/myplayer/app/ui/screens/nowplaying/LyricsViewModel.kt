package com.myplayer.app.ui.screens.nowplaying

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myplayer.app.data.lyrics.DeepLTranslateService
import com.myplayer.app.data.lyrics.DetectedScript
import com.myplayer.app.data.lyrics.LyricsRepository
import com.myplayer.app.data.lyrics.LyricsResult
import com.myplayer.app.data.lyrics.LyricsScript
import com.myplayer.app.data.lyrics.LyricsScriptConverter
import com.myplayer.app.data.lyrics.MistralTranslateService
import com.myplayer.app.data.lyrics.OpenRouterTranslateService
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import com.myplayer.app.playback.MusicController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class LyricsUiState {
    object Idle : LyricsUiState()
    object Loading : LyricsUiState()
    data class Found(
        val result: LyricsResult,
        val syncedLines: List<Pair<Long, String>>,
        val secondaryLines: List<String?> = emptyList()
    ) : LyricsUiState()
    object NotFound : LyricsUiState()
}

data class LyricsMetadata(
    val songId: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long,
    val localPath: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LyricsViewModel @Inject constructor(
    @param:dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    private val lyricsRepository: LyricsRepository,
    private val scriptConverter: LyricsScriptConverter,
    private val musicController: MusicController,
    private val audioPlaybackStore: com.myplayer.app.data.preferences.AudioPlaybackStore
) : ViewModel() {
    private val offsetPrefs by lazy {
        appContext.getSharedPreferences("myplayer_lyrics_offsets", android.content.Context.MODE_PRIVATE)
    }
    private val _lyricsOffsetMs = MutableStateFlow(0L)
    val lyricsOffsetMs: StateFlow<Long> = _lyricsOffsetMs.asStateFlow()

    fun adjustLyricsOffset(deltaMs: Long) {
        val next = (_lyricsOffsetMs.value + deltaMs).coerceIn(-5000L, 5000L)
        _lyricsOffsetMs.value = next
        lastMetadata?.songId?.takeIf { it.isNotBlank() }?.let { id ->
            offsetPrefs.edit().putLong("offset_$id", next).apply()
        }
    }

    fun resetLyricsOffset() {
        _lyricsOffsetMs.value = 0L
        lastMetadata?.songId?.takeIf { it.isNotBlank() }?.let { id ->
            offsetPrefs.edit().remove("offset_$id").apply()
        }
    }

    private val rawState = MutableStateFlow<LyricsUiState>(LyricsUiState.Idle)

    private val _scriptMode = MutableStateFlow(LyricsScript.ORIGINAL)
    val scriptMode: StateFlow<LyricsScript> = _scriptMode.asStateFlow()
    private val _detectedScript = MutableStateFlow(DetectedScript.UNKNOWN)
    val detectedScript: StateFlow<DetectedScript> = _detectedScript.asStateFlow()
    private val _converting = MutableStateFlow(false)
    val converting: StateFlow<Boolean> = _converting.asStateFlow()

    init {
        viewModelScope.launch {
            audioPlaybackStore.lyricsScriptModeFlow.collect { saved ->
                val parsed = runCatching { LyricsScript.valueOf(saved) }.getOrDefault(LyricsScript.ORIGINAL)
                if (_scriptMode.value != parsed) {
                    _scriptMode.value = parsed
                }
            }
        }
    }

    fun setScriptMode(mode: LyricsScript) {
        _scriptMode.value = mode
        viewModelScope.launch {
            audioPlaybackStore.setLyricsScriptMode(mode.name)
        }
    }

    val lyricsState: StateFlow<LyricsUiState> = combine(rawState, _scriptMode) { raw, mode -> raw to mode }
        .mapLatest { (raw, mode) -> applyScript(raw, mode) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, LyricsUiState.Idle)

    val romanizeAsMain: Boolean
        get() = StudioRuntimeBridge.snapshot.lyricsRomanizeAsMain

    private suspend fun applyScript(raw: LyricsUiState, mode: LyricsScript): LyricsUiState {
        if (raw !is LyricsUiState.Found) {
            _detectedScript.value = DetectedScript.UNKNOWN
            return raw
        }
        val synced = raw.syncedLines
        val lines = if (synced.isNotEmpty()) synced.map { it.second } else (raw.result.plainLyrics ?: "").lines()
        val from = scriptConverter.detect(lines)
        _detectedScript.value = from

        if (mode == LyricsScript.ORIGINAL) {
            if (StudioRuntimeBridge.snapshot.lyricsRomanizeAsMain && lines.isNotEmpty()) {
                val (primary, secondary) = scriptConverter.applyRomanizeAsMain(lines)
                if (secondary != null) {
                    return if (synced.isNotEmpty()) {
                        raw.copy(
                            syncedLines = synced.mapIndexed { i, (t, _) -> t to primary[i] },
                            secondaryLines = secondary
                        )
                    } else {
                        raw.copy(
                            result = raw.result.copy(plainLyrics = primary.joinToString("\n")),
                            secondaryLines = secondary
                        )
                    }
                }
            }
            return raw
        }

        if (mode != LyricsScript.ENGLISH && !from.convertible) return raw
        _converting.value = true
        try {
            val out = if (mode == LyricsScript.ENGLISH) {
                translateWithAiOrFallback(lines, from, mode)
            } else {
                scriptConverter.convert(lines, from, mode)
            }
            return if (synced.isNotEmpty()) {
                raw.copy(
                    syncedLines = synced.mapIndexed { i, (t, _) -> t to out[i] },
                    secondaryLines = emptyList()
                )
            } else {
                raw.copy(
                    result = raw.result.copy(plainLyrics = out.joinToString("\n")),
                    secondaryLines = emptyList()
                )
            }
        } finally {
            _converting.value = false
        }
    }

    private suspend fun translateWithAiOrFallback(
        lines: List<String>,
        from: DetectedScript,
        mode: LyricsScript
    ): List<String> {
        val snap = StudioRuntimeBridge.snapshot
        val targetLanguage = snap.translateLanguage.trim().ifBlank { "en" }
        val joined = lines.joinToString("\n")
        if (joined.isNotBlank()) {
            val aiResult: Result<List<String>>? = try {
                when (snap.aiProvider.trim().lowercase()) {
                    "deepl" -> {
                        if (snap.deeplApiKey.isNotBlank()) {
                            DeepLTranslateService.translate(
                                text = joined,
                                targetLanguage = targetLanguage,
                                apiKey = snap.deeplApiKey,
                                formality = snap.deeplFormality
                            )
                        } else null
                    }
                    "mistral" -> {
                        if (snap.aiApiKey.isNotBlank()) {
                            MistralTranslateService.translate(
                                text = joined,
                                targetLanguage = targetLanguage,
                                apiKey = snap.aiApiKey,
                                model = snap.aiModel.trim().ifBlank { MistralTranslateService.DEFAULT_MODEL },
                                mode = snap.translateMode,
                                customSystemPrompt = snap.aiSystemPrompt
                            )
                        } else null
                    }
                    else -> {
                        if (snap.aiApiKey.isNotBlank()) {
                            val resolvedBaseUrl = snap.aiBaseUrl.trim().ifBlank {
                                OpenRouterTranslateService.PROVIDER_BASE_URLS.entries
                                    .firstOrNull { it.key.equals(snap.aiProvider.trim(), ignoreCase = true) }
                                    ?.value
                                    ?.takeIf { it.isNotBlank() }
                                    ?: OpenRouterTranslateService.DEFAULT_BASE_URL
                            }
                            val resolvedModel = snap.aiModel.trim().ifBlank {
                                OpenRouterTranslateService.DEFAULT_MODELS_BY_PROVIDER.entries
                                    .firstOrNull { it.key.equals(snap.aiProvider.trim(), ignoreCase = true) }
                                    ?.value
                                    ?.firstOrNull()
                                    ?: OpenRouterTranslateService.DEFAULT_MODEL
                            }
                            OpenRouterTranslateService.translate(
                                text = joined,
                                targetLanguage = targetLanguage,
                                apiKey = snap.aiApiKey,
                                baseUrl = resolvedBaseUrl,
                                model = resolvedModel,
                                mode = snap.translateMode,
                                customSystemPrompt = snap.aiSystemPrompt
                            )
                        } else null
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                null
            }

            val translated = aiResult?.getOrNull()
            if (translated != null && translated.size == lines.size && translated.any { it.isNotBlank() }) {
                return translated
            }
        }
        return scriptConverter.convert(lines, from, mode)
    }

    val currentPosition = musicController.currentPosition

    val keepScreenAwakeLyrics = audioPlaybackStore.stateFlow
        .map { it.keepScreenAwakeLyrics }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    init {
        viewModelScope.launch {
            combine(musicController.currentSong, musicController.currentOnlineSong) { local, online ->
                when {
                    local != null -> LyricsMetadata(
                        songId = local.videoId?.takeIf { it.isNotBlank() } ?: local.id,
                        title = local.title,
                        artist = local.artist,
                        album = local.album,
                        durationMs = local.duration.takeIf { it > 0L } ?: musicController.currentDuration.value,
                        localPath = local.path
                    )
                    online != null -> LyricsMetadata(
                        songId = online.videoId,
                        title = online.title,
                        artist = online.artist,
                        album = null,
                        durationMs = online.durationMs.takeIf { it > 0L } ?: musicController.currentDuration.value,
                        localPath = null
                    )
                    else -> null
                }
            }.distinctUntilChanged().collectLatest { metadata ->
                lastMetadata = metadata
                if (metadata == null) {
                    _lyricsOffsetMs.value = 0L
                    rawState.value = LyricsUiState.Idle
                    return@collectLatest
                }
                _lyricsOffsetMs.value = offsetPrefs.getLong("offset_${metadata.songId}", 0L).coerceIn(-5000L, 5000L)
                fetchLyrics(metadata)
            }
        }
    }

    private var lastMetadata: LyricsMetadata? = null
    private var fetchJob: kotlinx.coroutines.Job? = null

    fun retryLyrics() {
        val local = musicController.currentSong.value
        val online = musicController.currentOnlineSong.value
        val fallback = lastMetadata
        val meta = when {
            local != null -> LyricsMetadata(
                songId = local.videoId?.takeIf { it.isNotBlank() } ?: local.id,
                title = local.title,
                artist = local.artist,
                album = local.album,
                durationMs = if (local.duration > 0L) local.duration else musicController.currentDuration.value,
                localPath = local.path
            )
            online != null -> LyricsMetadata(
                songId = online.videoId,
                title = online.title,
                artist = online.artist,
                album = null,
                durationMs = if (online.durationMs > 0L) online.durationMs else musicController.currentDuration.value,
                localPath = null
            )
            fallback != null -> {
                val dur = if (fallback.durationMs > 0L) fallback.durationMs else musicController.currentDuration.value
                fallback.copy(durationMs = dur)
            }
            else -> null
        } ?: return

        lastMetadata = meta
        fetchLyricsInternal(meta, forceRefresh = true)
    }

    fun saveCustomLyrics(lyricsText: String) {
        val metadata = lastMetadata ?: return
        fetchJob?.cancel()
        viewModelScope.launch {
            rawState.value = LyricsUiState.Loading
            val result = lyricsRepository.saveCustomLyrics(
                songId = metadata.songId,
                trackName = metadata.title,
                artistName = metadata.artist,
                lyricsText = lyricsText
            )
            val synced = result.syncedLyrics?.let { lyricsRepository.parseSyncedLyrics(it) } ?: emptyList()
            rawState.value = LyricsUiState.Found(result, synced)
        }
    }

    fun deleteLyrics() {
        val metadata = lastMetadata ?: return
        viewModelScope.launch {
            lyricsRepository.deleteLyrics(metadata.songId, metadata.title, metadata.artist)
            retryLyrics()
        }
    }

    fun getCurrentMetadata(): LyricsMetadata? = lastMetadata

    fun fetchLyrics(metadata: LyricsMetadata) {
        fetchLyricsInternal(metadata, forceRefresh = false)
    }

    private fun fetchLyricsInternal(metadata: LyricsMetadata, forceRefresh: Boolean) {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            rawState.value = LyricsUiState.Loading
            if (forceRefresh) {
                lyricsRepository.deleteLyrics(metadata.songId, metadata.title, metadata.artist)
            }
            val durationSec = (metadata.durationMs / 1000).toInt()
            val result = lyricsRepository.fetchLyrics(
                songId = metadata.songId,
                trackName = metadata.title,
                artistName = metadata.artist,
                durationSeconds = durationSec,
                albumName = metadata.album,
                localPath = metadata.localPath
            )
            rawState.value = if (result != null) {
                val synced = result.syncedLyrics?.let { lyricsRepository.parseSyncedLyrics(it) } ?: emptyList()
                LyricsUiState.Found(result, synced)
            } else {
                LyricsUiState.NotFound
            }
        }
    }
}
