package com.myplayer.app.data.youtube

import android.content.Context
import android.util.Log
import com.myplayer.app.data.account.SavedAccount
import com.myplayer.app.data.account.SavedAccountsStore
import com.myplayer.app.data.local.dao.FavoriteDao
import com.myplayer.app.data.local.dao.PlaylistDao
import com.myplayer.app.data.local.dao.SongDao
import com.myplayer.app.data.local.entity.FavoriteEntity
import com.myplayer.app.data.local.entity.PlaylistEntity
import com.myplayer.app.data.local.entity.PlaylistSongCrossReference
import com.myplayer.app.data.local.entity.SongEntity
import com.myplayer.app.data.online.InnertubeApi
import com.myplayer.app.data.online.model.OnlineSong
import com.myplayer.app.data.recommendation.ai.OnDeviceMusicAiModel
import com.myplayer.app.security.StringEncryptionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.security.MessageDigest
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class YouTubeTrackSeed(
    val videoId: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val weight: Float,
    val thumbnailUrl: String? = null
)

data class YouTubePlaylistSummary(
    val playlistId: String,
    val title: String,
    val subtitle: String?,
    val thumbnailUrl: String?,
    val trackCount: Int
)

data class YouTubeFullSyncResult(
    val likedSongsCount: Int,
    val playlistsCount: Int,
    val recommendationsCount: Int,
    val totalTracksSynced: Int
)

@Singleton
class YouTubeIntegrationManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val enc: StringEncryptionManager,
    private val innertubeApi: InnertubeApi,
    private val aiModel: OnDeviceMusicAiModel,
    private val songDao: SongDao,
    private val playlistDao: PlaylistDao,
    private val favoriteDao: FavoriteDao
) {
    companion object {
        private const val TAG = "YouTubeIntegration"
        private const val PREFS_NAME = "youtube_integration_prefs"

        const val LOGIN_URL =
            "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&uilel=3&passive=true&continue=https%3A%2F%2Fmusic.youtube.com%2F"
        const val YTM_ORIGIN = "https://music.youtube.com"
        const val YT_WEB_ORIGIN = "https://www.youtube.com"
        private const val YT_WEB_BASE_URL = "https://www.youtube.com/youtubei/v1"
        private const val YT_WEB_CLIENT_VERSION = "2.20250301.00.00"
        private const val YTM_FRESH_CLIENT_VERSION = "1.20250301.01.00"
        const val USER_AGENT_DESKTOP =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36"

        private val MEDIA_TYPE_JSON = "application/json; charset=utf-8".toMediaType()

        /**
         * Extracts a YouTube / YouTube Music playlist ID from a URL or raw ID.
         * Supports:
         * - https://music.youtube.com/playlist?list=PL...
         * - https://www.youtube.com/playlist?list=PL...
         * - https://www.youtube.com/watch?v=xxx&list=PL...
         * - VLPL..., PL..., OLAK5uy_..., RDCLAK5uy_..., FL..., LL
         */
        fun extractPlaylistId(input: String): String? {
            val trimmed = input.trim()
            if (trimmed.isBlank()) return null

            val listParamRegex = Regex("""[?&]list=([a-zA-Z0-9_-]+)""", RegexOption.IGNORE_CASE)
            listParamRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { raw ->
                return raw.removePrefix("VL")
            }

            val browseIdRegex = Regex("""^(?:VL)?((?:PL|OLAK5uy_|RDCLAK5uy_|UU|FL|LP|RD)[a-zA-Z0-9_-]{10,}|LM|LL)$""")
            browseIdRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }

            if (!trimmed.contains(" ") && !trimmed.contains("/") && trimmed.length in 12..64) {
                return trimmed.removePrefix("VL")
            }
            return null
        }
    }

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val backgroundSyncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fullSyncMutex = Mutex()

    private val _isLoggedIn = MutableStateFlow(false)
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    private val _username = MutableStateFlow<String?>(null)
    val username: StateFlow<String?> = _username.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val BASE_URL: String by lazy { enc.baseUrl }
    private val API_KEY: String by lazy { enc.ytmApiKey }

    init {
        val savedCookies = prefs.getString("yt_cookies", null)
        _isLoggedIn.value = !savedCookies.isNullOrBlank() && extractSapIsid(savedCookies) != null
        _username.value = prefs.getString("yt_username", null)
    }

    private data class AccountMenuProfile(
        val name: String? = null,
        val email: String = "",
        val avatarUrl: String = "",
        val handle: String = "",
        val visitorData: String = ""
    )

    private fun mirrorAccountToStore(
        cookies: String,
        name: String,
        email: String = prefs.getString("yt_email", "").orEmpty(),
        visitorData: String = prefs.getString("yt_visitor_data", "").orEmpty(),
        dataSyncId: String = prefs.getString("yt_page_id", "").orEmpty(),
        avatarUrl: String = prefs.getString("yt_avatar", "").orEmpty(),
        handle: String = prefs.getString("yt_handle", "").orEmpty()
    ) {
        if (cookies.isBlank()) return
        val saved = SavedAccount(
            cookie = cookies,
            visitorData = visitorData,
            dataSyncId = dataSyncId,
            name = name,
            email = email,
            avatar = avatarUrl,
            handle = handle
        )
        SavedAccountsStore.saveOrUpdate(context, saved)
        SavedAccountsStore.setActive(context, saved.key)
    }

    /**
     * Completes YouTube / YouTube Music login using captured Cookie header or SAPISID token.
     * Returns account display name in <1s while full playlist + recommendation sync runs in background.
     */
    suspend fun completeLoginWithCookies(
        rawCookieInput: String,
        delegatedSessionId: String? = null,
        sessionIndex: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedCookies = normalizeCookieString(rawCookieInput)
            val sapisid = extractSapIsid(normalizedCookies)
                ?: throw IllegalArgumentException("SAPISID / __Secure-3PAPISID cookie not found. Please sign in to YouTube Music completely.")

            prefs.edit()
                .putString("yt_cookies", normalizedCookies)
                .putString("yt_sapisid", sapisid)
                .apply {
                    if (!delegatedSessionId.isNullOrBlank()) {
                        putString("yt_page_id", delegatedSessionId.trim())
                    } else {
                        remove("yt_page_id")
                    }
                    if (!sessionIndex.isNullOrBlank()) {
                        putString("yt_auth_user", sessionIndex.trim())
                    } else {
                        putString("yt_auth_user", "0")
                    }
                }
                .apply()

            _isLoggedIn.value = true

            val profile = try {
                fetchAccountProfile(normalizedCookies, sapisid)
            } catch (e: Exception) {
                Log.w(TAG, "Account name lookup delayed, defaulting to YouTube Music User", e)
                AccountMenuProfile()
            }
            val accountName = profile.name?.takeIf { it.isNotBlank() } ?: "YouTube Music User"

            prefs.edit()
                .putString("yt_username", accountName)
                .putString("yt_email", profile.email)
                .putString("yt_avatar", profile.avatarUrl)
                .putString("yt_handle", profile.handle)
                .putString("yt_visitor_data", profile.visitorData)
                .apply()
            _username.value = accountName

            mirrorAccountToStore(
                cookies = normalizedCookies,
                name = accountName,
                email = profile.email,
                visitorData = profile.visitorData,
                dataSyncId = delegatedSessionId?.trim().orEmpty(),
                avatarUrl = profile.avatarUrl,
                handle = profile.handle
            )

            // Immediately sync user's YouTube playlists + Liked Songs + AI taste in background
            backgroundSyncScope.launch {
                runCatching { syncAllYouTubeLibraryAndPlaylists() }
                    .onFailure {
                        Log.w(TAG, "Background YouTube playlist sync error", it)
                        if (it !is CancellationException) {
                            com.myplayer.app.telemetry.MyPlayerTelemetry.recordException(
                                throwable = it,
                                tag = "YouTubeSync",
                                extra = mapOf("op" to "backgroundPlaylistSync")
                            )
                        }
                    }
                runCatching { syncYouTubeTasteIntoAi() }
                    .onFailure {
                        Log.w(TAG, "Background YouTube taste sync error", it)
                        if (it !is CancellationException) {
                            com.myplayer.app.telemetry.MyPlayerTelemetry.recordException(
                                throwable = it,
                                tag = "YouTubeSync",
                                extra = mapOf("op" to "backgroundTasteSync")
                            )
                        }
                    }
            }

            accountName
        }
    }

    /**
     * Switches the active YouTube Music session to a saved account from [SavedAccountsStore]
     * and triggers a background library + taste refresh.
     */
    fun switchSavedAccount(accountId: String) {
        val accounts = SavedAccountsStore.getAll(context)
        val target = accounts.firstOrNull { it.key == accountId }
            ?: accounts.firstOrNull { it.email.isNotBlank() && it.email == accountId }
            ?: accounts.firstOrNull { it.name.isNotBlank() && it.name == accountId }
        if (target == null) {
            Log.w(TAG, "switchSavedAccount: account not found for id=$accountId")
            return
        }
        val normalizedCookies = normalizeCookieString(target.cookie)
        val sapisid = extractSapIsid(normalizedCookies)
        if (sapisid.isNullOrBlank()) {
            Log.w(TAG, "switchSavedAccount: saved account is missing SAPISID")
            return
        }

        backgroundSyncScope.coroutineContext.cancelChildren()
        val displayName = target.name.ifBlank { target.handle.ifBlank { "YouTube Music User" } }
        prefs.edit()
            .putString("yt_cookies", normalizedCookies)
            .putString("yt_sapisid", sapisid)
            .putString("yt_username", displayName)
            .putString("yt_email", target.email)
            .putString("yt_avatar", target.avatar)
            .putString("yt_handle", target.handle)
            .putString("yt_visitor_data", target.visitorData)
            .putString("yt_auth_user", "0")
            .apply {
                if (target.dataSyncId.isNotBlank()) {
                    putString("yt_page_id", target.dataSyncId)
                } else {
                    remove("yt_page_id")
                }
            }
            .apply()

        SavedAccountsStore.setActive(context, target.key)
        _isLoggedIn.value = true
        _username.value = displayName
        aiModel.clearYouTubePersonalizedSeeds()

        backgroundSyncScope.launch {
            runCatching { syncAllYouTubeLibraryAndPlaylists() }
                .onFailure { Log.w(TAG, "Background sync after account switch failed", it) }
            runCatching { syncYouTubeTasteIntoAi() }
                .onFailure { Log.w(TAG, "Taste sync after account switch failed", it) }
        }
    }

    @JvmOverloads
    fun logout(clearLibrary: Boolean = false) {
        backgroundSyncScope.coroutineContext.cancelChildren()
        prefs.edit().clear().apply()
        SavedAccountsStore.setActive(context, null)
        _isLoggedIn.value = false
        _username.value = null
        aiModel.clearYouTubePersonalizedSeeds()

        if (clearLibrary) {
            backgroundSyncScope.launch {
                runCatching {
                    val ytPlaylists = playlistDao.getPlaylistsBySourceSync(PlaylistEntity.SOURCE_YOUTUBE)
                    for (pl in ytPlaylists) {
                        playlistDao.deleteAllSongsFromPlaylist(pl.id)
                        playlistDao.deletePlaylist(pl)
                    }
                }.onFailure { Log.w(TAG, "Failed to clear YouTube playlists on logout", it) }
            }
        }
    }

    /**
     * Normalizes user-pasted cookies or raw SAPISID token into a valid Cookie header string.
     */
    private fun parseCookieMap(cookieHeader: String?): LinkedHashMap<String, String> {
        val map = LinkedHashMap<String, String>()
        if (cookieHeader.isNullOrBlank()) return map
        cookieHeader.split(";").forEach { part ->
            val kv = part.trim().split("=", limit = 2)
            if (kv.size == 2) {
                val k = kv[0].trim()
                val v = kv[1].trim()
                if (k.isNotEmpty() && v.isNotEmpty()) {
                    map[k] = v
                }
            }
        }
        return map
    }

    private fun normalizeCookieString(input: String): String {
        val trimmed = input.trim()
            .removePrefix("Cookie:")
            .removePrefix("cookie:")
            .trim()
        // If user pasted just the raw SAPISID value (no '='), wrap it as SAPISID & __Secure-3PAPISID
        if (!trimmed.contains("=") && trimmed.length >= 16 && !trimmed.contains(" ")) {
            return "SAPISID=$trimmed; __Secure-3PAPISID=$trimmed; CONSENT=YES+"
        }
        val deduped = parseCookieMap(trimmed)
        if (deduped.isEmpty()) return trimmed
        return deduped.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    /**
     * Extracts SAPISID (or __Secure-3PAPISID / __Secure-1PAPISID) from a cookie string.
     */
    fun extractSapIsid(cookieHeader: String?): String? {
        val map = parseCookieMap(cookieHeader)
        return map["SAPISID"]
            ?: map["__Secure-3PAPISID"]
            ?: map["__Secure-1PAPISID"]
    }

    private fun sha1Hex(input: String): String {
        return MessageDigest.getInstance("SHA-1")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    /**
     * Generates the YouTube Innertube SAPISIDHASH Authorization header using each cookie's
     * exact matching token (SAPISID -> SAPISIDHASH, __Secure-1PAPISID -> SAPISID1PHASH,
     * __Secure-3PAPISID -> SAPISID3PHASH) so Google's auth layer never rejects mismatched hashes.
     */
    private fun buildSapisidHashHeader(
        cookies: String?,
        fallbackSapisid: String,
        origin: String = YTM_ORIGIN
    ): String {
        val timestampSec = System.currentTimeMillis() / 1000L
        val map = parseCookieMap(cookies)
        val sapisid0 = map["SAPISID"] ?: map["__Secure-3PAPISID"] ?: fallbackSapisid
        val sapisid1p = map["__Secure-1PAPISID"]
        val sapisid3p = map["__Secure-3PAPISID"]

        val parts = mutableListOf<String>()
        if (sapisid0.isNotBlank()) {
            parts.add("SAPISIDHASH ${timestampSec}_${sha1Hex("$timestampSec $sapisid0 $origin")}")
        }
        if (!sapisid1p.isNullOrBlank()) {
            parts.add("SAPISID1PHASH ${timestampSec}_${sha1Hex("$timestampSec $sapisid1p $origin")}")
        }
        if (!sapisid3p.isNullOrBlank()) {
            parts.add("SAPISID3PHASH ${timestampSec}_${sha1Hex("$timestampSec $sapisid3p $origin")}")
        }
        return parts.joinToString(" ")
    }

    /**
     * Syncs the user's YouTube Music Personalized Home Recommendations, Liked Songs, and History
     * into OnDeviceMusicAiModel, and triggers full library playlist import in the background.
     */
    suspend fun syncYouTubeTasteIntoAi(): List<YouTubeTrackSeed> = withContext(Dispatchers.IO) {
        val cookies = prefs.getString("yt_cookies", null) ?: return@withContext emptyList()
        val sapisid = extractSapIsid(cookies) ?: return@withContext emptyList()

        _isSyncing.value = true
        try {
            val seeds = mutableListOf<YouTubeTrackSeed>()
            val personalizedOnlineSongs = mutableListOf<OnlineSong>()

            // 1. Fetch Personalized YouTube Music Home Shelves (FEmusic_home)
            try {
                val homeTracks = fetchPersonalizedHomeRecommendations(cookies, sapisid, limit = 50)
                homeTracks.forEachIndexed { index, song ->
                    val posFactor = 1.0f - (index.toFloat() / homeTracks.size.coerceAtLeast(1)) * 0.4f
                    seeds.add(
                        YouTubeTrackSeed(
                            videoId = song.videoId,
                            title = song.title,
                            artist = song.artist,
                            durationMs = song.durationMs,
                            weight = 2.0f * posFactor,
                            thumbnailUrl = song.thumbnailUrl
                        )
                    )
                }
                personalizedOnlineSongs.addAll(homeTracks)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(TAG, "FEmusic_home fetch failed", e)
                com.myplayer.app.telemetry.MyPlayerTelemetry.recordException(
                    throwable = e,
                    tag = "YouTubeSync",
                    extra = mapOf("op" to "fetchHome")
                )
            }

            delay(120L)

            // 2. Fetch Liked Songs (FEmusic_liked_videos / VLLM)
            try {
                val likedTracks = fetchLikedSongs(cookies, sapisid, limit = 60)
                likedTracks.forEachIndexed { index, seed ->
                    val posFactor = 1.0f - (index.toFloat() / likedTracks.size.coerceAtLeast(1)) * 0.45f
                    seeds.add(seed.copy(weight = 1.8f * posFactor))
                    personalizedOnlineSongs.add(
                        OnlineSong(
                            videoId = seed.videoId,
                            title = seed.title,
                            artist = seed.artist,
                            thumbnailUrl = seed.thumbnailUrl ?: "https://img.youtube.com/vi/${seed.videoId}/hqdefault.jpg",
                            durationMs = seed.durationMs
                        )
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(TAG, "Liked songs fetch failed", e)
                com.myplayer.app.telemetry.MyPlayerTelemetry.recordException(
                    throwable = e,
                    tag = "YouTubeSync",
                    extra = mapOf("op" to "fetchLiked")
                )
            }

            delay(120L)

            // 3. Fetch Recently Played History (FEmusic_history)
            try {
                val historyTracks = fetchListeningHistory(cookies, sapisid, limit = 40)
                historyTracks.forEachIndexed { index, seed ->
                    val posFactor = 1.0f - (index.toFloat() / historyTracks.size.coerceAtLeast(1)) * 0.45f
                    seeds.add(seed.copy(weight = 1.6f * posFactor))
                }
            } catch (e: Exception) {
                Log.w(TAG, "History fetch failed", e)
            }

            val deduplicated = seeds.distinctBy { it.videoId }
            Log.d(TAG, "Synced ${deduplicated.size} personalized YouTube tracks into OnDeviceMusicAiModel")

            // Push personalized YouTube recommendations directly into OnDeviceMusicAiModel candidate pool
            if (personalizedOnlineSongs.isNotEmpty()) {
                aiModel.registerYouTubePersonalizedSeeds(personalizedOnlineSongs.distinctBy { it.videoId })
            }

            // Train 128-D Neural Hash + RL Bandit with user's YouTube Music signals
            deduplicated.take(70).forEach { track ->
                aiModel.learnFromInteraction(
                    videoId = track.videoId,
                    title = track.title,
                    artist = track.artist,
                    durationMs = track.durationMs,
                    reward = track.weight
                )
            }

            deduplicated
        } finally {
            _isSyncing.value = false
        }
    }

    /**
     * Syncs all user YouTube Music Liked Songs, Saved Playlists, and Personalized Recommendations
     * into MyPlayer Room DB (SongEntity, PlaylistEntity, PlaylistSongCrossReference, FavoriteEntity).
     */
    suspend fun syncAllYouTubeLibraryAndPlaylists(): Result<YouTubeFullSyncResult> = fullSyncMutex.withLock {
        withContext(Dispatchers.IO) {
            _isSyncing.value = true
            runCatching {
                val cookies = prefs.getString("yt_cookies", null)
                    ?: throw IllegalStateException("Not logged in to YouTube Music")
                val sapisid = extractSapIsid(cookies)
                    ?: throw IllegalStateException("Invalid YouTube Music session cookies")

                // Refresh mirrored account metadata in SavedAccountsStore during full sync.
                runCatching {
                    val profile = fetchAccountProfile(cookies, sapisid)
                    val resolvedName = profile.name?.takeIf { it.isNotBlank() }
                        ?: prefs.getString("yt_username", null)?.takeIf { it.isNotBlank() }
                        ?: "YouTube Music User"
                    val resolvedEmail = profile.email.ifBlank { prefs.getString("yt_email", "").orEmpty() }
                    val resolvedAvatar = profile.avatarUrl.ifBlank { prefs.getString("yt_avatar", "").orEmpty() }
                    val resolvedHandle = profile.handle.ifBlank { prefs.getString("yt_handle", "").orEmpty() }
                    val resolvedVisitor = profile.visitorData.ifBlank { prefs.getString("yt_visitor_data", "").orEmpty() }
                    prefs.edit()
                        .putString("yt_username", resolvedName)
                        .putString("yt_email", resolvedEmail)
                        .putString("yt_avatar", resolvedAvatar)
                        .putString("yt_handle", resolvedHandle)
                        .putString("yt_visitor_data", resolvedVisitor)
                        .apply()
                    _username.value = resolvedName
                    mirrorAccountToStore(
                        cookies = cookies,
                        name = resolvedName,
                        email = resolvedEmail,
                        visitorData = resolvedVisitor,
                        dataSyncId = prefs.getString("yt_page_id", "").orEmpty(),
                        avatarUrl = resolvedAvatar,
                        handle = resolvedHandle
                    )
                }

                var totalTracks = 0
                val allCollectedSeeds = mutableListOf<YouTubeTrackSeed>()

                // 1. Sync Personalized Recommendations into AI Brain
                val homeRecos = runCatching {
                    fetchPersonalizedHomeRecommendations(cookies, sapisid, limit = 50)
                }.getOrDefault(emptyList())
                if (homeRecos.isNotEmpty()) {
                    aiModel.registerYouTubePersonalizedSeeds(homeRecos)
                }

                // 2. Sync YouTube Liked Songs into MyPlayer Favorites & Library
                val likedTracks = fetchLikedSongs(cookies, sapisid, limit = 100)
                if (likedTracks.isNotEmpty()) {
                    val songEntities = likedTracks.map { seed ->
                        SongEntity(
                            id = seed.videoId,
                            title = seed.title,
                            artist = seed.artist,
                            album = "YouTube Liked Music",
                            duration = seed.durationMs,
                            path = "online://${seed.videoId}",
                            albumArt = seed.thumbnailUrl ?: "https://img.youtube.com/vi/${seed.videoId}/hqdefault.jpg",
                            dateAdded = System.currentTimeMillis(),
                            videoId = seed.videoId
                        )
                    }
                    songDao.insertSongs(songEntities)
                    favoriteDao.insertFavorites(
                        songEntities.map { FavoriteEntity(songId = it.id, addedAt = System.currentTimeMillis()) }
                    )
                    // Also create/update a dedicated "YouTube Liked Songs" playlist in Library
                    val likedPlName = "YouTube Liked Songs"
                    val likedExtId = "yt_sync:LM"
                    val existingLikedPl = playlistDao.getPlaylistByExternalId(PlaylistEntity.SOURCE_YOUTUBE, likedExtId)
                        ?: playlistDao.getPlaylistByNameAndSource(likedPlName, PlaylistEntity.SOURCE_YOUTUBE)
                            ?.takeIf { it.externalId == null }
                    val likedPlId = if (existingLikedPl != null) {
                        playlistDao.updatePlaylistMetadata(existingLikedPl.id, likedPlName, PlaylistEntity.SOURCE_YOUTUBE, likedExtId)
                        playlistDao.deleteAllSongsFromPlaylist(existingLikedPl.id)
                        existingLikedPl.id
                    } else {
                        playlistDao.insertPlaylist(
                            PlaylistEntity(
                                name = likedPlName,
                                source = PlaylistEntity.SOURCE_YOUTUBE,
                                externalId = likedExtId
                            )
                        )
                    }
                    val likedCrossRefs = songEntities.mapIndexed { pos, entity ->
                        PlaylistSongCrossReference(playlistId = likedPlId, songId = entity.id, position = pos)
                    }
                    playlistDao.insertPlaylistSongs(likedCrossRefs)
                    allCollectedSeeds.addAll(likedTracks)
                    totalTracks += likedTracks.size
                    Log.d(TAG, "Synced ${likedTracks.size} YouTube Liked Songs to Favorites & '$likedPlName' playlist")
                }

                delay(150L)

                // 3. Sync User's YouTube Music Playlists ONLY (skip regular non-music YouTube video playlists)
                val playlists = fetchUserPlaylists(cookies, sapisid)
                var playlistsSynced = 0
                val keptYouTubePlaylistIds = mutableSetOf<Long>()
                playlistDao.getPlaylistByExternalId(PlaylistEntity.SOURCE_YOUTUBE, "yt_sync:LM")?.id?.let {
                    keptYouTubePlaylistIds.add(it)
                }

                for (pl in playlists) {
                    delay(150L)
                    try {
                        val extId = "yt_sync:${pl.playlistId}"
                        val tracks = fetchPlaylistTracks(pl.playlistId, cookies, sapisid, musicOnly = true)
                        if (tracks.isEmpty()) {
                            // Remove if a non-music video playlist was synced in an earlier version
                            val staleVideoPl = playlistDao.getPlaylistByExternalId(PlaylistEntity.SOURCE_YOUTUBE, extId)
                                ?: playlistDao.getPlaylistByNameAndSource(pl.title, PlaylistEntity.SOURCE_YOUTUBE)
                                    ?.takeIf { it.externalId == null }
                            if (staleVideoPl != null) {
                                playlistDao.deleteAllSongsFromPlaylist(staleVideoPl.id)
                                playlistDao.deletePlaylist(staleVideoPl)
                                Log.d(TAG, "Removed non-music YouTube video playlist '${pl.title}'")
                            }
                            continue
                        }

                        val existingPl = playlistDao.getPlaylistByExternalId(PlaylistEntity.SOURCE_YOUTUBE, extId)
                            ?: playlistDao.getPlaylistByNameAndSource(pl.title, PlaylistEntity.SOURCE_YOUTUBE)
                                ?.takeIf { it.externalId == null }
                        val plId = if (existingPl != null) {
                            playlistDao.updatePlaylistMetadata(existingPl.id, pl.title, PlaylistEntity.SOURCE_YOUTUBE, extId)
                            playlistDao.deleteAllSongsFromPlaylist(existingPl.id)
                            existingPl.id
                        } else {
                            playlistDao.insertPlaylist(
                                PlaylistEntity(
                                    name = pl.title,
                                    source = PlaylistEntity.SOURCE_YOUTUBE,
                                    externalId = extId
                                )
                            )
                        }
                        keptYouTubePlaylistIds.add(plId)

                        val trackEntities = mutableListOf<SongEntity>()
                        val crossRefs = mutableListOf<PlaylistSongCrossReference>()

                        tracks.forEachIndexed { pos, seed ->
                            trackEntities.add(
                                SongEntity(
                                    id = seed.videoId,
                                    title = seed.title,
                                    artist = seed.artist,
                                    album = pl.title,
                                    duration = seed.durationMs,
                                    path = "online://${seed.videoId}",
                                    albumArt = seed.thumbnailUrl ?: pl.thumbnailUrl ?: "https://img.youtube.com/vi/${seed.videoId}/hqdefault.jpg",
                                    dateAdded = System.currentTimeMillis(),
                                    videoId = seed.videoId
                                )
                            )
                            crossRefs.add(
                                PlaylistSongCrossReference(
                                    playlistId = plId,
                                    songId = seed.videoId,
                                    position = pos
                                )
                            )
                        }

                        songDao.insertSongs(trackEntities)
                        playlistDao.insertPlaylistSongs(crossRefs)
                        allCollectedSeeds.addAll(tracks)
                        totalTracks += tracks.size
                        playlistsSynced++
                        Log.d(TAG, "Synced YouTube Music playlist '${pl.title}' (${tracks.size} tracks)")
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to sync YouTube playlist '${pl.title}'", e)
                    }
                }

                // Clean up legacy standard-YouTube video playlists synced before source/music filtering
                if (playlists.isNotEmpty() || likedTracks.isNotEmpty()) {
                    val existingYtPlaylists = playlistDao.getPlaylistsBySourceSync(PlaylistEntity.SOURCE_YOUTUBE)
                    for (legacyPl in existingYtPlaylists) {
                        if (legacyPl.id !in keptYouTubePlaylistIds &&
                            legacyPl.externalId == null &&
                            legacyPl.name != "YouTube Liked Songs"
                        ) {
                            playlistDao.deleteAllSongsFromPlaylist(legacyPl.id)
                            playlistDao.deletePlaylist(legacyPl)
                            Log.d(TAG, "Removed legacy non-YTM video playlist '${legacyPl.name}'")
                        }
                    }
                }

                // 4. Train On-Device AI with all synced tracks
                allCollectedSeeds.distinctBy { it.videoId }
                    .take(100)
                    .forEach { track ->
                        aiModel.learnFromInteraction(
                            videoId = track.videoId,
                            title = track.title,
                            artist = track.artist,
                            durationMs = track.durationMs,
                            reward = 1.85f
                        )
                    }

                YouTubeFullSyncResult(
                    likedSongsCount = likedTracks.size,
                    playlistsCount = playlistsSynced,
                    recommendationsCount = homeRecos.size,
                    totalTracksSynced = totalTracks
                )
            }.onFailure { err ->
                if (err !is CancellationException) {
                    com.myplayer.app.telemetry.MyPlayerTelemetry.recordException(
                        throwable = err,
                        tag = "YouTubeSync",
                        extra = mapOf("op" to "fullSync")
                    )
                }
            }.also {
                _isSyncing.value = false
            }
        }
    }

    /**
     * Imports any public, unlisted, or private (when logged in) YouTube / YouTube Music playlist
     * by URL or playlist ID into MyPlayer's Playlists database and trains the AI engine.
     */
    suspend fun importPlaylistByUrl(urlOrId: String): Result<Pair<String, Int>> = withContext(Dispatchers.IO) {
        runCatching {
            val playlistId = extractPlaylistId(urlOrId)
                ?: throw IllegalArgumentException("Invalid YouTube / YouTube Music playlist URL or ID")

            val cookies = prefs.getString("yt_cookies", null)
            val sapisid = extractSapIsid(cookies)

            val (playlistTitle, tracks) = fetchPlaylistDetailsAndTracks(playlistId, cookies, sapisid, musicOnly = false)
            if (tracks.isEmpty()) {
                throw IllegalStateException("Playlist is empty or private (sign in to YouTube Music if it's a private playlist)")
            }

            val extId = "yt_url:${playlistId.removePrefix("VL")}"
            val existingPl = playlistDao.getPlaylistByExternalId(PlaylistEntity.SOURCE_YOUTUBE, extId)
                ?: playlistDao.getPlaylistByNameAndSource(playlistTitle, PlaylistEntity.SOURCE_YOUTUBE)
                    ?.takeIf { it.externalId == null }
            val plId = if (existingPl != null) {
                playlistDao.updatePlaylistMetadata(existingPl.id, playlistTitle, PlaylistEntity.SOURCE_YOUTUBE, extId)
                playlistDao.deleteAllSongsFromPlaylist(existingPl.id)
                existingPl.id
            } else {
                playlistDao.insertPlaylist(
                    PlaylistEntity(
                        name = playlistTitle,
                        source = PlaylistEntity.SOURCE_YOUTUBE,
                        externalId = extId
                    )
                )
            }

            val trackEntities = tracks.map { seed ->
                SongEntity(
                    id = seed.videoId,
                    title = seed.title,
                    artist = seed.artist,
                    album = playlistTitle,
                    duration = seed.durationMs,
                    path = "online://${seed.videoId}",
                    albumArt = seed.thumbnailUrl ?: "https://img.youtube.com/vi/${seed.videoId}/hqdefault.jpg",
                    dateAdded = System.currentTimeMillis(),
                    videoId = seed.videoId
                )
            }

            val crossRefs = tracks.mapIndexed { pos, seed ->
                PlaylistSongCrossReference(playlistId = plId, songId = seed.videoId, position = pos)
            }

            songDao.insertSongs(trackEntities)
            playlistDao.insertPlaylistSongs(crossRefs)

            // Train AI model with imported playlist tracks
            tracks.take(60).forEach { track ->
                aiModel.learnFromInteraction(
                    videoId = track.videoId,
                    title = track.title,
                    artist = track.artist,
                    durationMs = track.durationMs,
                    reward = 1.65f
                )
            }

            playlistTitle to tracks.size
        }.onFailure { err ->
            if (err !is CancellationException) {
                com.myplayer.app.telemetry.MyPlayerTelemetry.recordException(
                    throwable = err,
                    tag = "YouTubeSync",
                    extra = mapOf("op" to "importPlaylist")
                )
            }
        }
    }

    /**
     * Live recommendation bridge when a song is played in MyPlayer:
     * Fetches authenticated YouTube Music radio/up-next recommendations tailored to the user's account
     * and feeds them into OnDeviceMusicAiModel.
     */
    suspend fun reportPlayedSongAndFetchYouTubeRecommendations(
        videoId: String,
        title: String,
        artist: String
    ): List<YouTubeTrackSeed> = withContext(Dispatchers.IO) {
        val cookies = prefs.getString("yt_cookies", null) ?: return@withContext emptyList()
        val sapisid = extractSapIsid(cookies) ?: return@withContext emptyList()
        try {
            val cleanId = InnertubeApi.extractYouTubeVideoId(videoId) ?: videoId.removePrefix("online://").trim()
            val resolvedId = if (cleanId.length == 11) {
                cleanId
            } else {
                innertubeApi.search("$title $artist", filtered = true).songs.firstOrNull()?.videoId ?: return@withContext emptyList()
            }

            val bodyJson = buildClientContextJson().apply {
                put("videoId", resolvedId)
                put("playlistId", "RDAMVM$resolvedId")
                put("isAudioOnly", true)
            }

            val responseStr = innertubePost("next", bodyJson, cookies, sapisid)
            val onlineTracks = parseNextPanelTracks(JSONObject(responseStr), excludeVideoId = resolvedId)

            if (onlineTracks.isNotEmpty()) {
                aiModel.registerYouTubePersonalizedSeeds(onlineTracks.take(20))
            }

            val seeds = onlineTracks.mapIndexed { idx, song ->
                val weight = (2.2f - (idx * 0.12f)).coerceAtLeast(1.0f)
                aiModel.learnFromInteraction(
                    videoId = song.videoId,
                    title = song.title,
                    artist = song.artist,
                    durationMs = song.durationMs,
                    reward = weight
                )
                YouTubeTrackSeed(
                    videoId = song.videoId,
                    title = song.title,
                    artist = song.artist,
                    durationMs = song.durationMs,
                    weight = weight,
                    thumbnailUrl = song.thumbnailUrl
                )
            }
            seeds
        } catch (e: Exception) {
            Log.w(TAG, "Authenticated YouTube next recommendation bridge failed", e)
            emptyList()
        }
    }

    // ── Innertube Authenticated Endpoints ─────────────────────────────────

    private fun fetchAccountProfile(cookies: String, sapisid: String): AccountMenuProfile {
        return try {
            val bodyJson = buildClientContextJson()
            val resp = innertubePost("account/account_menu", bodyJson, cookies, sapisid)
            val root = JSONObject(resp)
            val visitorData = root.optJSONObject("responseContext")?.optString("visitorData").orEmpty()
            val header = root.optJSONArray("actions")
                ?.optJSONObject(0)
                ?.optJSONObject("openPopupAction")
                ?.optJSONObject("popup")
                ?.optJSONObject("multiPageMenuRenderer")
                ?.optJSONObject("header")
                ?.optJSONObject("activeAccountHeaderRenderer")

            val accountName = header?.optJSONObject("accountName")
                ?.optJSONArray("runs")
                ?.optJSONObject(0)
                ?.optString("text")
            val channelHandle = header?.optJSONObject("channelHandle")
                ?.optJSONArray("runs")
                ?.optJSONObject(0)
                ?.optString("text")
                .orEmpty()
            val email = header?.optJSONObject("email")?.let { emailObj ->
                emailObj.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                    ?.takeIf { it.isNotBlank() }
                    ?: emailObj.optString("simpleText")
            }.orEmpty()
            val avatarUrl = header?.optJSONObject("accountPhoto")
                ?.optJSONArray("thumbnails")
                ?.let { arr -> if (arr.length() > 0) arr.optJSONObject(arr.length() - 1)?.optString("url") else null }
                .orEmpty()

            val resolvedName = when {
                !accountName.isNullOrBlank() -> accountName
                channelHandle.isNotBlank() -> channelHandle
                else -> null
            }
            AccountMenuProfile(
                name = resolvedName,
                email = email,
                avatarUrl = avatarUrl,
                handle = channelHandle,
                visitorData = visitorData
            )
        } catch (e: Exception) {
            Log.w(TAG, "fetchAccountProfile failed", e)
            AccountMenuProfile()
        }
    }

    private fun fetchAccountName(cookies: String, sapisid: String): String? =
        fetchAccountProfile(cookies, sapisid).name

    suspend fun fetchPersonalizedHomeRecommendations(
        cookies: String,
        sapisid: String,
        limit: Int = 50
    ): List<OnlineSong> = withContext(Dispatchers.IO) {
        val out = mutableListOf<OnlineSong>()
        try {
            val bodyJson = buildClientContextJson().apply {
                put("browseId", "FEmusic_home")
            }
            val resp = innertubePost("browse", bodyJson, cookies, sapisid)
            val root = JSONObject(resp)
            extractSongsRecursively(root, out, limit)
        } catch (e: Exception) {
            Log.w(TAG, "fetchPersonalizedHomeRecommendations failed", e)
        }
        out.distinctBy { it.videoId }.take(limit)
    }

    suspend fun fetchLikedSongs(
        cookies: String,
        sapisid: String,
        limit: Int = 100
    ): List<YouTubeTrackSeed> = withContext(Dispatchers.IO) {
        val songs = mutableListOf<OnlineSong>()
        for (browseId in listOf("FEmusic_liked_videos", "VLLM")) {
            try {
                val bodyJson = buildClientContextJson().apply {
                    put("browseId", browseId)
                }
                val resp = innertubePost("browse", bodyJson, cookies, sapisid)
                extractSongsRecursively(JSONObject(resp), songs, limit)
                if (songs.isNotEmpty()) break
            } catch (e: Exception) {
                Log.w(TAG, "fetchLikedSongs failed for $browseId", e)
            }
        }
        songs.distinctBy { it.videoId }.take(limit).map { s ->
            YouTubeTrackSeed(
                videoId = s.videoId,
                title = s.title,
                artist = s.artist,
                durationMs = s.durationMs,
                weight = 1.5f,
                thumbnailUrl = s.thumbnailUrl
            )
        }
    }

    suspend fun fetchListeningHistory(
        cookies: String,
        sapisid: String,
        limit: Int = 50
    ): List<YouTubeTrackSeed> = withContext(Dispatchers.IO) {
        val songs = mutableListOf<OnlineSong>()
        try {
            val bodyJson = buildClientContextJson().apply {
                put("browseId", "FEmusic_history")
            }
            val resp = innertubePost("browse", bodyJson, cookies, sapisid)
            extractSongsRecursively(JSONObject(resp), songs, limit)
        } catch (e: Exception) {
            Log.w(TAG, "fetchListeningHistory failed", e)
        }
        songs.distinctBy { it.videoId }.take(limit).map { s ->
            YouTubeTrackSeed(
                videoId = s.videoId,
                title = s.title,
                artist = s.artist,
                durationMs = s.durationMs,
                weight = 1.4f,
                thumbnailUrl = s.thumbnailUrl
            )
        }
    }

    suspend fun fetchUserPlaylists(
        cookies: String,
        sapisid: String
    ): List<YouTubePlaylistSummary> = withContext(Dispatchers.IO) {
        val out = mutableListOf<YouTubePlaylistSummary>()
        // Query ONLY YouTube Music Playlists shelf (FEmusic_liked_playlists on WEB_REMIX).
        // Do NOT query standard YouTube WEB (FEplaylist_aggregation / FElibrary), which pulls
        // regular non-music video playlists from www.youtube.com.
        try {
            val bodyJson = buildClientContextJson().apply {
                put("browseId", "FEmusic_liked_playlists")
            }
            val resp = innertubePost("browse", bodyJson, cookies, sapisid)
            var root = JSONObject(resp)
            extractPlaylistsRecursively(root, out)

            var contCount = 0
            while (contCount < 3) {
                val token = findContinuationToken(root) ?: break
                val contBody = buildClientContextJson().apply {
                    put("continuation", token)
                }
                val contResp = innertubePost("browse", contBody, cookies, sapisid)
                root = JSONObject(contResp)
                val before = out.size
                extractPlaylistsRecursively(root, out)
                if (out.size == before) break
                contCount++
            }
        } catch (e: Exception) {
            Log.w(TAG, "fetchUserPlaylists YTM (FEmusic_liked_playlists) failed: ${e.message}")
        }

        val filtered = out
            .filter { pl ->
                val id = pl.playlistId.trim()
                val sub = pl.subtitle.orEmpty()
                id.isNotBlank() &&
                    id != "LM" &&
                    id != "VLLM" &&
                    id != "LL" &&
                    id != "WL" &&
                    !id.startsWith("SE") &&
                    !id.startsWith("FE") &&
                    !id.startsWith("MPSPP") &&
                    !id.startsWith("RDTMAK") &&
                    !id.startsWith("RDCLAK") &&
                    !sub.contains("Podcast", ignoreCase = true) &&
                    !sub.contains("Episode", ignoreCase = true)
            }
            .distinctBy { it.playlistId }
        Log.d(TAG, "fetchUserPlaylists discovered ${filtered.size} YTM playlists")
        filtered
    }

    suspend fun fetchPlaylistTracks(
        playlistId: String,
        cookies: String? = prefs.getString("yt_cookies", null),
        sapisid: String? = extractSapIsid(cookies),
        musicOnly: Boolean = false
    ): List<YouTubeTrackSeed> {
        return fetchPlaylistDetailsAndTracks(playlistId, cookies, sapisid, musicOnly).second
    }

    private suspend fun fetchPlaylistDetailsAndTracks(
        rawPlaylistId: String,
        cookies: String?,
        sapisid: String?,
        musicOnly: Boolean = false
    ): Pair<String, List<YouTubeTrackSeed>> = withContext(Dispatchers.IO) {
        val cleanId = rawPlaylistId.removePrefix("VL").trim()
        val browseId = if (cleanId.startsWith("VL")) cleanId else "VL$cleanId"
        val collected = mutableListOf<OnlineSong>()
        var playlistTitle = ""

        // 1. Primary: Authenticated YouTube Music (WEB_REMIX) browse VL<playlistId> + continuations
        try {
            val bodyJson = buildClientContextJson().apply {
                put("browseId", browseId)
            }
            val resp = innertubePost("browse", bodyJson, cookies, sapisid)
            var root = JSONObject(resp)
            playlistTitle = extractPlaylistHeaderTitle(root) ?: ""
            extractSongsRecursively(root, collected, 300, musicOnly = musicOnly)

            var contCount = 0
            while (collected.size < 300 && contCount < 3) {
                val token = findContinuationToken(root) ?: break
                val contBody = buildClientContextJson().apply {
                    put("continuation", token)
                }
                val contResp = innertubePost("browse", contBody, cookies, sapisid)
                root = JSONObject(contResp)
                val before = collected.size
                extractSongsRecursively(root, collected, 300, musicOnly = musicOnly)
                if (collected.size == before) break
                contCount++
            }
        } catch (e: Exception) {
            Log.w(TAG, "Innertube YTM browse failed for $browseId: ${e.message}")
        }

        // 2 & 3. Standard YouTube WEB + NewPipe fallbacks ONLY for explicit manual URL imports (!musicOnly).
        // During automatic account sync (musicOnly = true), non-music video playlists return 0 YTM music tracks and are skipped!
        if (!musicOnly && collected.isEmpty()) {
            try {
                val bodyJson = buildYouTubeWebContextJson().apply {
                    put("browseId", browseId)
                }
                val resp = youtubeWebPost("browse", bodyJson, cookies, sapisid)
                val root = JSONObject(resp)
                if (playlistTitle.isBlank()) {
                    playlistTitle = extractPlaylistHeaderTitle(root) ?: ""
                }
                extractSongsRecursively(root, collected, 300, musicOnly = false)
            } catch (e: Exception) {
                Log.w(TAG, "Authenticated YouTube WEB browse failed for $browseId: ${e.message}")
            }
        }

        if (!musicOnly && collected.isEmpty()) {
            try {
                val url = "https://www.youtube.com/playlist?list=$cleanId"
                val extractor = ServiceList.YouTube.getPlaylistExtractor(url)
                extractor.fetchPage()
                if (playlistTitle.isBlank()) {
                    playlistTitle = extractor.name?.takeIf { it.isNotBlank() } ?: "YouTube Playlist"
                }
                val initialItems = extractor.initialPage?.items.orEmpty()
                for (item in initialItems) {
                    val streamItem = item as? StreamInfoItem ?: continue
                    val vId = InnertubeApi.extractYouTubeVideoId(streamItem.url ?: "") ?: continue
                    val title = streamItem.name?.takeIf { it.isNotBlank() } ?: continue
                    val artist = streamItem.uploaderName?.replace(Regex("(?i)-\\s*topic"), "")?.trim()
                        ?.takeIf { it.isNotBlank() } ?: "YouTube"
                    val durMs = (streamItem.duration.coerceAtLeast(0L)) * 1000L
                    val thumb = streamItem.thumbnails?.lastOrNull()?.url
                        ?: "https://img.youtube.com/vi/$vId/hqdefault.jpg"
                    collected.add(
                        OnlineSong(
                            videoId = vId,
                            title = title,
                            artist = artist,
                            thumbnailUrl = thumb,
                            durationMs = durMs
                        )
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "NewPipe playlist fallback failed for $cleanId", e)
            }
        }

        val finalTitle = playlistTitle.ifBlank { "YouTube Playlist" }
        val seeds = collected.distinctBy { it.videoId }.map { s ->
            YouTubeTrackSeed(
                videoId = s.videoId,
                title = s.title,
                artist = s.artist,
                durationMs = s.durationMs,
                weight = 1.5f,
                thumbnailUrl = s.thumbnailUrl
            )
        }
        finalTitle to seeds
    }

    // ── Recursive JSON Parsers for Innertube Renderers ────────────────────

    private fun extractPlaylistHeaderTitle(root: JSONObject): String? {
        val header = root.optJSONObject("header")
        val detailTitle = header?.optJSONObject("musicDetailHeaderRenderer")
            ?.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
        if (!detailTitle.isNullOrBlank()) return detailTitle

        val editableTitle = header?.optJSONObject("musicEditablePlaylistDetailHeaderRenderer")
            ?.optJSONObject("header")?.optJSONObject("musicDetailHeaderRenderer")
            ?.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
        if (!editableTitle.isNullOrBlank()) return editableTitle

        val responsiveTitle = findFirstKeyObject(root, "musicResponsiveHeaderRenderer")
            ?.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
        if (!responsiveTitle.isNullOrBlank()) return responsiveTitle

        val webHeaderTitle = findFirstKeyObject(root, "playlistHeaderRenderer")
            ?.optJSONObject("title")?.optString("simpleText")
        if (!webHeaderTitle.isNullOrBlank()) return webHeaderTitle

        val pageHeaderTitle = findFirstKeyObject(root, "pageHeaderViewModel")
            ?.optJSONObject("title")?.optJSONObject("dynamicTextViewModel")
            ?.optJSONObject("text")?.optString("content")
        return pageHeaderTitle?.takeIf { it.isNotBlank() }
    }

    private fun findContinuationToken(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("continuationCommand")?.optString("token")
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                node.optJSONObject("nextContinuationData")?.optString("continuation")
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                val keys = node.keys()
                while (keys.hasNext()) {
                    findContinuationToken(node.opt(keys.next()))?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findContinuationToken(node.opt(i))?.let { return it }
                }
            }
        }
        return null
    }

    private fun findFirstKeyObject(node: Any?, targetKey: String): JSONObject? {
        when (node) {
            is JSONObject -> {
                if (node.has(targetKey)) {
                    node.optJSONObject(targetKey)?.let { return it }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    findFirstKeyObject(node.opt(k), targetKey)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findFirstKeyObject(node.opt(i), targetKey)?.let { return it }
                }
            }
        }
        return null
    }

    private fun extractSongsRecursively(
        node: Any?,
        out: MutableList<OnlineSong>,
        maxCount: Int,
        musicOnly: Boolean = false
    ) {
        if (out.size >= maxCount || node == null) return
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicResponsiveListItemRenderer")?.let { renderer ->
                    parseResponsiveSongItem(renderer, musicOnly = musicOnly)?.let { song ->
                        out.add(song)
                        if (out.size >= maxCount) return
                    }
                }
                node.optJSONObject("musicTwoRowItemRenderer")?.let { renderer ->
                    parseTwoRowSongItem(renderer)?.let { song ->
                        out.add(song)
                        if (out.size >= maxCount) return
                    }
                }
                if (!musicOnly) {
                    node.optJSONObject("playlistPanelVideoRenderer")?.let { renderer ->
                        parsePanelVideoSongItem(renderer)?.let { song ->
                            out.add(song)
                            if (out.size >= maxCount) return
                        }
                    }
                    node.optJSONObject("playlistVideoRenderer")?.let { renderer ->
                        parsePanelVideoSongItem(renderer)?.let { song ->
                            out.add(song)
                            if (out.size >= maxCount) return
                        }
                    }
                }

                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key == "musicResponsiveListItemRenderer" ||
                        key == "musicTwoRowItemRenderer" ||
                        key == "playlistPanelVideoRenderer" ||
                        key == "playlistVideoRenderer"
                    ) continue
                    extractSongsRecursively(node.opt(key), out, maxCount, musicOnly = musicOnly)
                    if (out.size >= maxCount) return
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    extractSongsRecursively(node.opt(i), out, maxCount, musicOnly = musicOnly)
                    if (out.size >= maxCount) return
                }
            }
        }
    }

    private fun extractPlaylistsRecursively(node: Any?, out: MutableList<YouTubePlaylistSummary>) {
        if (node == null) return
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicTwoRowItemRenderer")?.let { renderer ->
                    parseTwoRowPlaylistItem(renderer)?.let { out.add(it) }
                }
                node.optJSONObject("musicResponsiveListItemRenderer")?.let { renderer ->
                    parseResponsivePlaylistItem(renderer)?.let { out.add(it) }
                }
                node.optJSONObject("gridPlaylistRenderer")?.let { renderer ->
                    parseWebPlaylistRenderer(renderer)?.let { out.add(it) }
                }
                node.optJSONObject("playlistRenderer")?.let { renderer ->
                    parseWebPlaylistRenderer(renderer)?.let { out.add(it) }
                }
                node.optJSONObject("lockupViewModel")?.let { renderer ->
                    parseLockupPlaylistItem(renderer)?.let { out.add(it) }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key == "musicTwoRowItemRenderer" ||
                        key == "musicResponsiveListItemRenderer" ||
                        key == "gridPlaylistRenderer" ||
                        key == "playlistRenderer" ||
                        key == "lockupViewModel"
                    ) continue
                    extractPlaylistsRecursively(node.opt(key), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    extractPlaylistsRecursively(node.opt(i), out)
                }
            }
        }
    }

    private fun parseResponsiveSongItem(renderer: JSONObject, musicOnly: Boolean = false): OnlineSong? {
        if (musicOnly &&
            renderer.optString("musicItemRendererDisplayPolicy") == "MUSIC_ITEM_RENDERER_DISPLAY_POLICY_GREY_OUT"
        ) {
            return null
        }

        val flexColumns = renderer.optJSONArray("flexColumns") ?: return null
        val titleRun = flexColumns.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")
            ?.optJSONObject(0)

        val playWatchEndpoint = renderer.optJSONObject("overlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?: titleRun?.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")

        if (musicOnly) {
            // Non-music YouTube videos in YTM lack a playable watchEndpoint or carry non-music video types
            if (playWatchEndpoint == null) return null
            val musicVideoType = playWatchEndpoint
                .optJSONObject("watchEndpointSupportedConfigs")
                ?.optJSONObject("watchEndpointMusicConfig")
                ?.optString("musicVideoType")
                .orEmpty()
            if (musicVideoType == "MUSIC_VIDEO_TYPE_PODCAST_EPISODE" ||
                musicVideoType == "MUSIC_VIDEO_TYPE_OTHER"
            ) {
                return null
            }
        }

        val videoId = playWatchEndpoint?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: if (!musicOnly) {
                renderer.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.isNotBlank() }
            } else {
                null
            }
            ?: return null

        val title = titleRun
            ?.optString("text")
            ?.takeIf { it.isNotBlank() } ?: return null

        val subtitleRuns = flexColumns.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")

        var artist = "Unknown Artist"
        var durationText = ""
        if (subtitleRuns != null && subtitleRuns.length() > 0) {
            artist = subtitleRuns.optJSONObject(0)?.optString("text")?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
            for (i in subtitleRuns.length() - 1 downTo 0) {
                val txt = subtitleRuns.optJSONObject(i)?.optString("text") ?: continue
                if (txt.contains(":") && txt.first().isDigit()) {
                    durationText = txt
                    break
                }
            }
        }

        // Fixed columns sometimes hold duration in playlist views
        if (durationText.isBlank()) {
            val fixedCols = renderer.optJSONArray("fixedColumns")
            val fixedTxt = fixedCols?.optJSONObject(0)
                ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
                ?.optJSONObject("text")
                ?.optJSONArray("runs")
                ?.optJSONObject(0)
                ?.optString("text")
            if (!fixedTxt.isNullOrBlank() && fixedTxt.contains(":")) {
                durationText = fixedTxt
            }
        }

        val thumbnails = renderer.optJSONObject("thumbnail")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
        val thumbUrl = extractHighResThumb(thumbnails, videoId)

        return OnlineSong(
            videoId = videoId,
            title = title,
            artist = artist,
            thumbnailUrl = thumbUrl,
            durationMs = parseDurationMs(durationText),
            durationText = durationText
        )
    }

    private fun parseTwoRowSongItem(renderer: JSONObject): OnlineSong? {
        val navWatch = renderer.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")
        val overlayWatch = renderer.optJSONObject("thumbnailOverlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
            ?.optJSONObject("watchEndpoint")

        val videoId = navWatch?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: overlayWatch?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: return null

        val title = renderer.optJSONObject("title")
            ?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optString("text")
            ?.takeIf { it.isNotBlank() } ?: return null

        val subtitleRuns = renderer.optJSONObject("subtitle")?.optJSONArray("runs")
        val artist = buildString {
            if (subtitleRuns != null) {
                for (i in 0 until subtitleRuns.length()) {
                    val t = subtitleRuns.optJSONObject(i)?.optString("text") ?: continue
                    if (t == " • " || t.equals("Song", ignoreCase = true) || t.equals("Video", ignoreCase = true)) continue
                    if (isNotEmpty()) break
                    append(t)
                }
            }
        }.ifBlank { "YouTube Music" }

        val thumbnails = renderer.optJSONObject("thumbnailRenderer")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
        val thumbUrl = extractHighResThumb(thumbnails, videoId)

        return OnlineSong(
            videoId = videoId,
            title = title,
            artist = artist,
            thumbnailUrl = thumbUrl,
            durationMs = 0L
        )
    }

    private fun parsePanelVideoSongItem(renderer: JSONObject): OnlineSong? {
        val videoId = renderer.optString("videoId").takeIf { it.isNotBlank() } ?: return null
        val title = renderer.optJSONObject("title")
            ?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optString("text")
            ?.takeIf { it.isNotBlank() } ?: return null
        val artist = renderer.optJSONObject("shortBylineText")
            ?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optString("text")
            ?: renderer.optJSONObject("longBylineText")
                ?.optJSONArray("runs")
                ?.optJSONObject(0)
                ?.optString("text")
            ?: "Unknown Artist"
        val durationText = renderer.optJSONObject("lengthText")
            ?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optString("text") ?: ""
        val thumbnails = renderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val thumbUrl = extractHighResThumb(thumbnails, videoId)

        return OnlineSong(
            videoId = videoId,
            title = title,
            artist = artist,
            thumbnailUrl = thumbUrl,
            durationMs = parseDurationMs(durationText),
            durationText = durationText
        )
    }

    private fun parseTwoRowPlaylistItem(renderer: JSONObject): YouTubePlaylistSummary? {
        val browseId = renderer.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
            ?.optString("browseId")
            ?.takeIf { it.isNotBlank() } ?: return null

        if (!browseId.startsWith("VL") && !browseId.startsWith("PL") && !browseId.startsWith("OLAK")) return null
        val playlistId = browseId.removePrefix("VL")

        val title = renderer.optJSONObject("title")
            ?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optString("text")
            ?.takeIf { it.isNotBlank() } ?: return null

        val subtitleRuns = renderer.optJSONObject("subtitle")?.optJSONArray("runs")
        val subtitle = buildString {
            if (subtitleRuns != null) {
                for (i in 0 until subtitleRuns.length()) {
                    append(subtitleRuns.optJSONObject(i)?.optString("text") ?: "")
                }
            }
        }

        val thumbnails = renderer.optJSONObject("thumbnailRenderer")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
        val thumbUrl = extractHighResThumb(thumbnails, "")

        return YouTubePlaylistSummary(
            playlistId = playlistId,
            title = title,
            subtitle = subtitle.ifBlank { null },
            thumbnailUrl = thumbUrl.ifBlank { null },
            trackCount = 0
        )
    }

    private fun parseResponsivePlaylistItem(renderer: JSONObject): YouTubePlaylistSummary? {
        val browseId = renderer.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
            ?.optString("browseId")
            ?.takeIf { it.isNotBlank() } ?: return null

        if (!browseId.startsWith("VL") && !browseId.startsWith("PL")) return null
        val playlistId = browseId.removePrefix("VL")

        val flexColumns = renderer.optJSONArray("flexColumns") ?: return null
        val title = flexColumns.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optString("text")
            ?.takeIf { it.isNotBlank() } ?: return null

        val thumbnails = renderer.optJSONObject("thumbnail")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
        val thumbUrl = extractHighResThumb(thumbnails, "")

        return YouTubePlaylistSummary(
            playlistId = playlistId,
            title = title,
            subtitle = null,
            thumbnailUrl = thumbUrl.ifBlank { null },
            trackCount = 0
        )
    }

    private fun parseWebPlaylistRenderer(renderer: JSONObject): YouTubePlaylistSummary? {
        val playlistId = renderer.optString("playlistId").takeIf { it.isNotBlank() }
            ?: renderer.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
                ?.optString("browseId")?.removePrefix("VL")?.takeIf { it.isNotBlank() }
            ?: return null
        val title = renderer.optJSONObject("title")?.optString("simpleText")?.takeIf { it.isNotBlank() }
            ?: renderer.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")?.takeIf { it.isNotBlank() }
            ?: return null
        val thumbnails = renderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            ?: renderer.optJSONArray("thumbnails")?.optJSONObject(0)?.optJSONArray("thumbnails")
        val thumbUrl = extractHighResThumb(thumbnails, "")
        return YouTubePlaylistSummary(
            playlistId = playlistId.removePrefix("VL"),
            title = title,
            subtitle = null,
            thumbnailUrl = thumbUrl.ifBlank { null },
            trackCount = 0
        )
    }

    private fun parseLockupPlaylistItem(renderer: JSONObject): YouTubePlaylistSummary? {
        val contentType = renderer.optString("contentType")
        val contentId = renderer.optString("contentId").takeIf { it.isNotBlank() }
        val browseId = renderer.optJSONObject("rendererContext")
            ?.optJSONObject("commandContext")?.optJSONObject("onTap")
            ?.optJSONObject("innertubeCommand")?.optJSONObject("browseEndpoint")
            ?.optString("browseId")?.takeIf { it.isNotBlank() }
        val rawId = when {
            !browseId.isNullOrBlank() && (browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("OLAK")) ->
                browseId.removePrefix("VL")
            !contentId.isNullOrBlank() && (contentType.contains("PLAYLIST", ignoreCase = true) || contentId.startsWith("PL") || contentId.startsWith("OLAK")) ->
                contentId.removePrefix("VL")
            else -> return null
        }
        val title = renderer.optJSONObject("metadata")
            ?.optJSONObject("lockupMetadataViewModel")
            ?.optJSONObject("title")?.optString("content")?.takeIf { it.isNotBlank() }
            ?: return null
        val thumbUrl = renderer.optJSONObject("contentImage")
            ?.optJSONObject("collectionThumbnailViewModel")
            ?.optJSONObject("primaryThumbnail")
            ?.optJSONObject("thumbnailViewModel")
            ?.optJSONObject("image")?.optJSONArray("sources")
            ?.let { arr -> if (arr.length() > 0) arr.optJSONObject(arr.length() - 1)?.optString("url") else null }
        return YouTubePlaylistSummary(
            playlistId = rawId,
            title = title,
            subtitle = null,
            thumbnailUrl = thumbUrl?.takeIf { it.isNotBlank() },
            trackCount = 0
        )
    }

    private fun parseNextPanelTracks(root: JSONObject, excludeVideoId: String?): List<OnlineSong> {
        val out = mutableListOf<OnlineSong>()
        extractSongsRecursively(root, out, 40)
        return out.filter { it.videoId.isNotBlank() && it.videoId != excludeVideoId }.distinctBy { it.videoId }
    }

    private fun extractHighResThumb(thumbnails: JSONArray?, fallbackVideoId: String): String {
        val raw = if (thumbnails != null && thumbnails.length() > 0) {
            thumbnails.optJSONObject(thumbnails.length() - 1)?.optString("url") ?: ""
        } else ""
        return when {
            raw.contains("googleusercontent.com") -> {
                val dimRegex = Regex("""=w\d+-h\d+[^=]*$""")
                if (dimRegex.containsMatchIn(raw)) {
                    raw.replace(dimRegex, "=w800-h800-l90-rj")
                } else {
                    "$raw=w800-h800-l90-rj"
                }
            }
            raw.isNotBlank() -> raw.replace(Regex("""w\d+-h\d+"""), "w800-h800")
            fallbackVideoId.length == 11 -> "https://img.youtube.com/vi/$fallbackVideoId/hqdefault.jpg"
            else -> ""
        }
    }

    private fun parseDurationMs(durationText: String): Long {
        if (durationText.isBlank()) return 0L
        return try {
            val parts = durationText.trim().split(":").map { it.trim().toLong() }
            when (parts.size) {
                3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000L
                2 -> (parts[0] * 60 + parts[1]) * 1000L
                1 -> parts[0] * 1000L
                else -> 0L
            }
        } catch (_: Exception) {
            0L
        }
    }

    private fun buildClientContextJson(): JSONObject {
        val locale = Locale.getDefault()
        val lang = locale.language.ifBlank { "en" }
        val country = locale.country.ifBlank { "IN" }
        return JSONObject().apply {
            put("context", JSONObject().apply {
                put("client", JSONObject().apply {
                    put("clientName", enc.clientWebName)
                    put("clientVersion", YTM_FRESH_CLIENT_VERSION)
                    put("hl", lang)
                    put("gl", country)
                })
            })
        }
    }

    private fun buildYouTubeWebContextJson(): JSONObject {
        val locale = Locale.getDefault()
        val lang = locale.language.ifBlank { "en" }
        val country = locale.country.ifBlank { "IN" }
        return JSONObject().apply {
            put("context", JSONObject().apply {
                put("client", JSONObject().apply {
                    put("clientName", "WEB")
                    put("clientVersion", YT_WEB_CLIENT_VERSION)
                    put("hl", lang)
                    put("gl", country)
                })
            })
        }
    }

    private fun innertubePost(
        endpoint: String,
        bodyJson: JSONObject,
        cookies: String?,
        sapisid: String?
    ): String {
        val authUser = prefs.getString("yt_auth_user", "0").orEmpty().ifBlank { "0" }
        val pageId = prefs.getString("yt_page_id", null)
        val reqBuilder = Request.Builder()
            .url("$BASE_URL/$endpoint?key=$API_KEY&prettyPrint=false")
            .post(bodyJson.toString().toRequestBody(MEDIA_TYPE_JSON))
            .addHeader("User-Agent", USER_AGENT_DESKTOP)
            .addHeader("Content-Type", "application/json")
            .addHeader("Origin", YTM_ORIGIN)
            .addHeader("X-Origin", YTM_ORIGIN)
            .addHeader("Referer", "$YTM_ORIGIN/")
            .addHeader("X-Goog-AuthUser", authUser)
            .addHeader("X-Youtube-Client-Name", "67")
            .addHeader("X-Youtube-Client-Version", YTM_FRESH_CLIENT_VERSION)

        if (!pageId.isNullOrBlank()) {
            reqBuilder.addHeader("X-Goog-PageId", pageId)
        }
        if (!cookies.isNullOrBlank() && !sapisid.isNullOrBlank()) {
            val cleanCookies = normalizeCookieString(cookies)
            reqBuilder.addHeader("Cookie", cleanCookies)
            reqBuilder.addHeader("Authorization", buildSapisidHashHeader(cleanCookies, sapisid, YTM_ORIGIN))
        }

        okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("YouTube Innertube $endpoint HTTP ${response.code}")
            }
            return response.body?.string() ?: "{}"
        }
    }

    private fun youtubeWebPost(
        endpoint: String,
        bodyJson: JSONObject,
        cookies: String?,
        sapisid: String?
    ): String {
        val authUser = prefs.getString("yt_auth_user", "0").orEmpty().ifBlank { "0" }
        val pageId = prefs.getString("yt_page_id", null)
        val reqBuilder = Request.Builder()
            .url("$YT_WEB_BASE_URL/$endpoint?prettyPrint=false")
            .post(bodyJson.toString().toRequestBody(MEDIA_TYPE_JSON))
            .addHeader("User-Agent", USER_AGENT_DESKTOP)
            .addHeader("Content-Type", "application/json")
            .addHeader("Origin", YT_WEB_ORIGIN)
            .addHeader("X-Origin", YT_WEB_ORIGIN)
            .addHeader("Referer", "$YT_WEB_ORIGIN/")
            .addHeader("X-Goog-AuthUser", authUser)
            .addHeader("X-Youtube-Client-Name", "1")
            .addHeader("X-Youtube-Client-Version", YT_WEB_CLIENT_VERSION)

        if (!pageId.isNullOrBlank()) {
            reqBuilder.addHeader("X-Goog-PageId", pageId)
        }
        if (!cookies.isNullOrBlank() && !sapisid.isNullOrBlank()) {
            val cleanCookies = normalizeCookieString(cookies)
            reqBuilder.addHeader("Cookie", cleanCookies)
            reqBuilder.addHeader("Authorization", buildSapisidHashHeader(cleanCookies, sapisid, YT_WEB_ORIGIN))
        }

        okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("YouTube WEB $endpoint HTTP ${response.code}")
            }
            return response.body?.string() ?: "{}"
        }
    }
}