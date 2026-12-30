package com.myplayer.app.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.myplayer.app.data.local.dao.RecentSearchDao
import com.myplayer.app.data.local.entity.RecentSearchEntity
import com.myplayer.app.data.online.InnertubeApi
import com.myplayer.app.data.online.model.OnlineSong
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OnlineSearchRepository @Inject constructor(
    private val innertubeApi: InnertubeApi,
    private val recentSearchDao: RecentSearchDao
) {
    fun search(query: String, broadSearch: Boolean = false): Flow<PagingData<OnlineSong>> {
        return Pager(
            config = PagingConfig(pageSize = 20, prefetchDistance = 8, initialLoadSize = 20, enablePlaceholders = false),
            pagingSourceFactory = { InnertubeSearchPagingSource(innertubeApi, query, broadSearch) }
        ).flow
    }

    fun getRecentSearches(): Flow<List<RecentSearchEntity>> = recentSearchDao.getRecentSearches()

    suspend fun saveSearch(query: String) {
        if (query.isBlank() || StudioRuntimeBridge.snapshot.pauseSearchHistory) return
        recentSearchDao.insert(RecentSearchEntity(query = query.trim()))
        recentSearchDao.trimOldEntries()
    }

    suspend fun deleteSearch(query: String) = recentSearchDao.delete(query)

    suspend fun clearAllSearches() = recentSearchDao.clearAll()
}

class InnertubeSearchPagingSource(
    private val innertubeApi: InnertubeApi,
    private val query: String,
    private val broadSearch: Boolean = false
) : PagingSource<String, OnlineSong>() {

    private val seenVideoIds = mutableSetOf<String>()
    private var broadenedFallbackUsed = broadSearch

    private fun isAllowed(song: OnlineSong): Boolean {
        val durationSec = if (song.durationMs > 0L) (song.durationMs / 1000L).toInt() else null
        return !StudioRuntimeBridge.isTrackBlocked(
            id = song.videoId,
            artist = song.artist,
            isExplicit = song.isExplicit,
            isVideo = song.isVideo,
            durationSec = durationSec
        )
    }

    override fun getRefreshKey(state: PagingState<String, OnlineSong>): String? = null

    override suspend fun load(params: LoadParams<String>): LoadResult<String, OnlineSong> {
        return try {
            val key = params.key
            if (key == null) {
                // YouTube link / ID direct search
                val ytVideoId = innertubeApi.extractYouTubeVideoId(query)
                if (ytVideoId != null) {
                    val page = innertubeApi.searchByVideoId(ytVideoId)
                    val distinct = page.songs.filter { isAllowed(it) && seenVideoIds.add(it.videoId) }
                    return LoadResult.Page(
                        data = distinct,
                        prevKey = null,
                        nextKey = null
                    )
                }

                // First page load:
                val (songs, nextKey) = if (broadSearch) {
                    val page = innertubeApi.search(query, continuationToken = null, filtered = false)
                    val distinct = page.songs.filter { isAllowed(it) && seenVideoIds.add(it.videoId) }
                    distinct to page.continuationToken?.let { "broadened:$it" }
                } else {
                    val filteredPage = innertubeApi.search(query, continuationToken = null, filtered = true)
                    val filteredDistinct = filteredPage.songs.filter { isAllowed(it) && seenVideoIds.add(it.videoId) }

                    // If filtered search returns fewer than 8 items, broaden immediately;
                    // otherwise if filtered search has no continuation token, queue a broadened next page
                    // so scrolling past 20 songs seamlessly loads more results instead of stopping at 20.
                    if (filteredDistinct.size < 8) {
                        broadenedFallbackUsed = true
                        val broadenedPage = innertubeApi.search(query, continuationToken = null, filtered = false)
                        val broadenedDistinct = broadenedPage.songs.filter { isAllowed(it) && seenVideoIds.add(it.videoId) }
                        val combined = filteredDistinct + broadenedDistinct
                        val next = broadenedPage.continuationToken?.let { "broadened:$it" }
                            ?: filteredPage.continuationToken?.let { "filtered:$it" }
                        combined to next
                    } else {
                        val next = filteredPage.continuationToken?.let { "filtered:$it" }
                            ?: if (!broadenedFallbackUsed) "broadened_init" else null
                        filteredDistinct to next
                    }
                }

                // Prefetch first few visible search results so tapping starts immediately
                val topVisibleIds = songs.take(4).map { it.videoId }
                if (topVisibleIds.isNotEmpty()) {
                    innertubeApi.prefetchVisibleStreams(topVisibleIds)
                }

                LoadResult.Page(
                    data = songs,
                    prevKey = null,
                    nextKey = nextKey
                )
            } else if (key == "broadened_init") {
                broadenedFallbackUsed = true
                val page = innertubeApi.search(query, continuationToken = null, filtered = false)
                val distinct = page.songs.filter { isAllowed(it) && seenVideoIds.add(it.videoId) }
                LoadResult.Page(
                    data = distinct,
                    prevKey = null,
                    nextKey = page.continuationToken?.let { "broadened:$it" }
                )
            } else {
                // Subsequent page loads:
                val isBroad = key.startsWith("broadened:") || broadSearch
                val cleanToken = key.removePrefix("broadened:").removePrefix("filtered:")
                val page = innertubeApi.search(query, continuationToken = cleanToken, filtered = !isBroad)
                var distinct = page.songs.filter { isAllowed(it) && seenVideoIds.add(it.videoId) }
                val nextPrefix = if (isBroad) "broadened:" else "filtered:"
                var nextKey = page.continuationToken?.let { "$nextPrefix$it" }

                // If filtered continuation ended or yielded 0 new songs, seamlessly transition to broadened search
                if (!isBroad && !broadenedFallbackUsed && (distinct.isEmpty() || nextKey == null)) {
                    broadenedFallbackUsed = true
                    val broadenedPage = innertubeApi.search(query, continuationToken = null, filtered = false)
                    val extra = broadenedPage.songs.filter { isAllowed(it) && seenVideoIds.add(it.videoId) }
                    distinct = distinct + extra
                    nextKey = broadenedPage.continuationToken?.let { "broadened:$it" }
                }

                LoadResult.Page(
                    data = distinct,
                    prevKey = null,
                    nextKey = nextKey
                )
            }
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }
}
