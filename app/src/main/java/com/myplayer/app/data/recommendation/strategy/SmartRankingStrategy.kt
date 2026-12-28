package com.myplayer.app.data.recommendation.strategy

import com.myplayer.app.data.online.model.OnlineSong
import com.myplayer.app.data.recommendation.ai.OnDeviceMusicAiModel
import com.myplayer.app.data.recommendation.model.RecommendationSeed
import com.myplayer.app.data.recommendation.model.RecommendationSong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Intelligent recommendation ranking and discovery strategy.
 * Inspired by LastWave's multi-tier scoring, Hidden Gem bonus algorithm,
 * genre neighborhood expansion, user taste alignment, and artist/album diversity caps.
 */
enum class DiscoveryMode {
    FAMILIAR,
    BALANCED,
    FRESH_DISCOVERY
}

@Singleton
class SmartRankingStrategy @Inject constructor(
    private val aiModel: OnDeviceMusicAiModel?
) : RecommendationStrategy {

    constructor() : this(null)

    @Volatile
    var discoveryMode: DiscoveryMode = DiscoveryMode.BALANCED

    companion object {
        const val RECO_ARTIST_CAP = 2
        const val RECO_ALBUM_CAP = 2

        /**
         * Widens genre discovery without drifting away from the user's taste.
         */
        val RECO_GENRE_NEIGHBORS = mapOf(
            "indie rock" to listOf("alternative rock", "indie pop"),
            "alternative rock" to listOf("indie rock", "post-grunge"),
            "house" to listOf("deep house", "tech house"),
            "deep house" to listOf("tech house", "house"),
            "techno" to listOf("tech house", "trance", "minimal techno"),
            "hip hop" to listOf("rap", "boom bap", "trap"),
            "rap" to listOf("hip hop", "trap"),
            "metal" to listOf("heavy metal", "hard rock"),
            "heavy metal" to listOf("metal", "hard rock"),
            "pop" to listOf("indie pop", "dance pop", "synth-pop"),
            "indie pop" to listOf("dream pop", "pop", "indie rock"),
            "dream pop" to listOf("shoegaze", "indie pop", "chillwave"),
            "shoegaze" to listOf("dream pop", "post-rock"),
            "jazz" to listOf("soul", "blues", "neo-soul"),
            "soul" to listOf("r&b", "neo-soul", "funk"),
            "r&b" to listOf("soul", "neo-soul", "contemporary r&b"),
            "ambient" to listOf("chillwave", "lo-fi", "lofi", "downtempo"),
            "lo-fi" to listOf("lofi", "chillwave", "ambient", "downtempo", "chillhop"),
            "lofi" to listOf("lo-fi", "chillwave", "ambient", "downtempo", "chillhop"),
            "phonk" to listOf("drift phonk", "brazilian phonk", "trap", "electronic", "hip hop"),
            "drift phonk" to listOf("phonk", "brazilian phonk", "trap", "electronic"),
            "brazilian phonk" to listOf("phonk", "drift phonk", "electronic"),
            "chillwave" to listOf("synthwave", "dream pop", "lo-fi"),
            "synthwave" to listOf("chillwave", "retrowave", "electro"),
            "punk" to listOf("post-punk", "garage rock"),
            "post-punk" to listOf("new wave", "synth-pop", "darkwave"),
            "folk" to listOf("indie folk", "acoustic"),
            "indie folk" to listOf("folk", "acoustic", "singer-songwriter")
        )
    }

    override fun scoreAndRank(
        seed: RecommendationSeed,
        candidates: List<RecommendationSong>
    ): List<RecommendationSong> {
        // Region / Mood / Genre continuity analysis.
        // This is what keeps a Bollywood happy mix from handing autoplay over to
        // global charts: text-derived tags drive language (+18/-20), mood (+12/-6)
        // and genre (+8) alignment scoring. Neutral when either side has no tags.
        val rawSeedContext = SongContextClassifier.analyze(seed.title, seed.artist, seed.album)
        val categoryContext = if (seed.categoryLocked) {
            SongContextClassifier.analyzeCategory(seed.genre.ifBlank { seed.mood })
        } else {
            null
        }
        val seedContext = if (categoryContext != null) {
            SongContextClassifier.SongContext(
                language = categoryContext.language.ifEmpty { rawSeedContext.language },
                mood = categoryContext.mood.ifEmpty { rawSeedContext.mood },
                genre = categoryContext.genre.ifEmpty { rawSeedContext.genre }
            )
        } else {
            rawSeedContext
        }
        val selectedArtists = if (seed.categoryLocked) emptyList() else aiModel?.getSelectedArtists().orEmpty()
            .map { it.trim().lowercase() }
            .filter { it.length >= 2 }
        val selectedGenres = if (seed.categoryLocked) emptyList() else aiModel?.getSelectedGenres().orEmpty()
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        val seedPlusSelectedContext = if (!seed.categoryLocked && seedContext.genre.isEmpty() && selectedGenres.isNotEmpty()) {
            SongContextClassifier.analyze(
                "${seed.title} ${selectedGenres.joinToString(" ")}",
                seed.artist,
                seed.album
            )
        } else {
            seedContext
        }

        val scoredList = candidates.map { candidate ->
            var score = 0
            val reasons = mutableListOf<String>()

            // 1. Same Artist Bonus
            if (seed.artist.isNotBlank() && candidate.artist.equals(seed.artist, ignoreCase = true)) {
                score += 25
                reasons.add("Same Artist")
            }

            // 2. Genre Alignment & Neighbor Expansion
            val seedGenre = seed.genre.trim().lowercase()
            val candidateGenre = (candidate.metadata["genre"] ?: "").trim().lowercase()

            if (seedGenre.isNotEmpty() && candidateGenre.isNotEmpty()) {
                if (seedGenre == candidateGenre) {
                    score += 15
                    reasons.add("Exact Genre")
                } else {
                    val neighbors = RECO_GENRE_NEIGHBORS[seedGenre] ?: emptyList()
                    if (neighbors.any { it.equals(candidateGenre, ignoreCase = true) }) {
                        score += 10
                        reasons.add("Genre Neighbor ($candidateGenre)")
                    }
                }
            }

            // 2b. Region / Mood / Genre continuity (autoplay stays in the same vibe)
            val candidateContext = SongContextClassifier.analyze(candidate.title, candidate.artist, candidate.album)
            if (seedContext.language.isNotEmpty() && candidateContext.language.isNotEmpty()) {
                val languageOverlap = seedContext.language.intersect(candidateContext.language)
                if (languageOverlap.isNotEmpty()) {
                    score += 18
                    reasons.add("Language Match")
                } else {
                    // Bollywood seed + Hollywood candidate (or vice versa): effectively banned
                    // (also removed by the gate below whenever enough on-vibe songs exist).
                    score -= 80
                    reasons.add("Language Shift")
                }
            }

            if (seedContext.mood.isNotEmpty() && candidateContext.mood.isNotEmpty()) {
                if (seedContext.mood.intersect(candidateContext.mood).isNotEmpty()) {
                    score += 12
                    reasons.add("Mood Match")
                } else {
                    // Happy seed me sad/actor track bahut neeche.
                    score -= 6
                    reasons.add("Mood Shift")
                }
                if (SongContextClassifier.moodOpposes(seedContext.mood, candidateContext.mood)) {
                    // Clearly opposite energy (upbeat <-> sad/slow): push far down (stronger when categoryLocked).
                    score -= if (seed.categoryLocked) 45 else 25
                    reasons.add("Mood Opposite")
                }
            }

            if (seedPlusSelectedContext.genre.isNotEmpty() && candidateContext.genre.isNotEmpty() &&
                seedPlusSelectedContext.genre.intersect(candidateContext.genre).isNotEmpty()
            ) {
                score += 16
                reasons.add("Similar Genre")
            } else if (SongContextClassifier.genreConflict(seedPlusSelectedContext, candidateContext)) {
                // Keep Phonk / Lofi sessions from drifting into Bollywood or mainstream Pop
                score -= 65
                reasons.add("Genre Shift")
            }

            // 2c. User Taste Onboarding Alignment (selected creators & genres)
            if (selectedArtists.isNotEmpty()) {
                val candArtistLower = candidate.artist.trim().lowercase()
                val candTitleLower = candidate.title.trim().lowercase()
                if (selectedArtists.any { candArtistLower.contains(it) || candTitleLower.contains(it) }) {
                    score += 32
                    reasons.add("Favorite Creator")
                }
            }
            if (selectedGenres.isNotEmpty()) {
                val candText = "${candidate.title} ${candidate.artist} ${candidate.album}".lowercase()
                val matchesSelectedGenre = selectedGenres.any { g ->
                    candText.contains(g) || candidateContext.genre.any { cg ->
                        cg.equals(g, ignoreCase = true) ||
                            (g.contains("lofi") && cg == "lofi") ||
                            (g.contains("lo-fi") && cg == "lofi") ||
                            (g.contains("phonk") && cg == "phonk")
                    }
                }
                if (matchesSelectedGenre) {
                    score += 18
                    reasons.add("Selected Genre")
                }
            }
            val model = if (seed.categoryLocked) null else aiModel
            if (model != null) {
                val neuralSim = runCatching {
                    model.predictAffinityScore(
                        OnlineSong(
                            videoId = candidate.videoId,
                            title = candidate.title,
                            artist = candidate.artist,
                            thumbnailUrl = candidate.thumbnailUrl,
                            durationMs = candidate.durationMs,
                            durationText = "",
                            streamUrl = null
                        )
                    )
                }.getOrDefault(0f)
                if (neuralSim != 0f) {
                    score += (neuralSim * 15f).toInt()
                }
            }

            // 3. Source Consensus & Affinity Signals (steered by DiscoveryMode)
            if (candidate.source.contains("Collaborative", ignoreCase = true) ||
                candidate.source.contains("ListenBrainz", ignoreCase = true)
            ) {
                score += when (discoveryMode) {
                    DiscoveryMode.FRESH_DISCOVERY -> 24
                    DiscoveryMode.BALANCED -> 16
                    DiscoveryMode.FAMILIAR -> 8
                }
                reasons.add("Collaborative Graph")
            } else if (candidate.source.contains("YouTubeRadio", ignoreCase = true)) {
                score += when (discoveryMode) {
                    DiscoveryMode.FAMILIAR -> 24
                    DiscoveryMode.BALANCED -> 20
                    DiscoveryMode.FRESH_DISCOVERY -> 14
                }
                reasons.add("Related Radio")
            } else if (candidate.source.contains("LastFm", ignoreCase = true)) {
                score += when (discoveryMode) {
                    DiscoveryMode.FRESH_DISCOVERY -> 20
                    DiscoveryMode.BALANCED -> 15
                    DiscoveryMode.FAMILIAR -> 10
                }
                reasons.add("Global Chart")
            }

            // 4. Hidden Gem Bonus Algorithm (Peak score for sweet spot discoveries)
            val rawGemBonus = calculateGemScore(candidate.popularityScore)
            val gemBonus = when (discoveryMode) {
                DiscoveryMode.FRESH_DISCOVERY -> if (rawGemBonus > 0) (rawGemBonus * 1.6f).toInt() else rawGemBonus * 2
                DiscoveryMode.BALANCED -> rawGemBonus
                DiscoveryMode.FAMILIAR -> if (rawGemBonus > 0) (rawGemBonus / 2) else 0
            }
            if (gemBonus > 0) {
                score += gemBonus
                reasons.add("Hidden Gem")
            } else if (gemBonus < 0) {
                score += gemBonus // Minor penalty for extreme mainstream saturation
            }

            // 5. Token Similarity in Titles/Albums
            if (seed.title.isNotBlank() || seed.album.isNotBlank()) {
                val seedTokens = (seed.title + " " + seed.album).lowercase().split(Regex("\\W+")).filter { it.length > 2 }
                val candidateTokens = (candidate.title + " " + candidate.album).lowercase().split(Regex("\\W+")).filter { it.length > 2 }
                val commonTokens = seedTokens.intersect(candidateTokens.toSet())
                if (commonTokens.isNotEmpty()) {
                    score += (commonTokens.size * 4)
                    reasons.add("Title Overlap")
                }
            }

            candidate.copy(
                recommendationScore = score,
                reason = reasons.joinToString(", ")
            )
        }.sortedByDescending { it.recommendationScore }

        // Continuity gate: clear language shifts (Bollywood <-> Hollywood) and genre shifts
        // (Phonk/Lofi -> Mainstream Pop/Bollywood) are removed outright while enough on-vibe
        // candidates remain; otherwise keep them ranked last so the queue never runs dry.
        val onVibeStrict = scoredList.filterNot {
            it.reason.contains("Language Shift") ||
                it.reason.contains("Genre Shift") ||
                (seed.categoryLocked && it.reason.contains("Mood Opposite"))
        }
        val onVibeLanguage = scoredList.filterNot { it.reason.contains("Language Shift") }
        val pool = when {
            onVibeStrict.size >= 5 -> onVibeStrict
            onVibeLanguage.size >= 5 -> onVibeLanguage
            else -> scoredList
        }

        // 5. Diversity Interleaving: Enforce Artist and Album Caps
        return applyDiversityCaps(pool)
    }

    /**
     * LastWave-inspired "Hidden Gem" bonus scoring:
     * - Discovers high-quality, authentic tracks (score 20..60 get highest +9 reward).
     * - Moderate tracks get +4 to +7.
     * - Extremely mainstream tracks (>95 popularity) get -2 to encourage fresh discovery.
     */
    fun calculateGemScore(popularityScore: Int): Int {
        return when {
            popularityScore in 20..50 -> 9   // Peak hidden gem sweet spot
            popularityScore in 10..19 -> 7   // Emerging indie
            popularityScore in 51..75 -> 5   // Established discovery
            popularityScore in 1..9 -> 3     // Niche / rare
            popularityScore > 90 -> -2       // Saturated mainstream
            else -> 0
        }
    }

    /**
     * Filters and interleaves candidates so no artist or album dominates the queue.
     */
    private fun applyDiversityCaps(sorted: List<RecommendationSong>): List<RecommendationSong> {
        val artistCounts = mutableMapOf<String, Int>()
        val albumCounts = mutableMapOf<String, Int>()
        val cappedList = mutableListOf<RecommendationSong>()
        val deferredList = mutableListOf<RecommendationSong>()

        for (song in sorted) {
            val artistKey = song.artist.trim().lowercase()
            val albumKey = song.album.trim().lowercase()

            val currentArtistCount = artistCounts.getOrDefault(artistKey, 0)
            val currentAlbumCount = if (albumKey.isNotEmpty()) albumCounts.getOrDefault(albumKey, 0) else 0

            if (currentArtistCount < RECO_ARTIST_CAP && (albumKey.isEmpty() || currentAlbumCount < RECO_ALBUM_CAP)) {
                artistCounts[artistKey] = currentArtistCount + 1
                if (albumKey.isNotEmpty()) albumCounts[albumKey] = currentAlbumCount + 1
                cappedList.add(song)
            } else {
                deferredList.add(song)
            }
        }

        // Append deferred songs at the tail to preserve queue length
        return cappedList + deferredList
    }
}
