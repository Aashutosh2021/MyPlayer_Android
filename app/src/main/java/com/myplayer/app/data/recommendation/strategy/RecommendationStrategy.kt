package com.myplayer.app.data.recommendation.strategy

import com.myplayer.app.data.recommendation.model.RecommendationSeed
import com.myplayer.app.data.recommendation.model.RecommendationSong
import com.myplayer.app.data.recommendation.utils.RecommendationConstants
import javax.inject.Inject
import javax.inject.Singleton

interface RecommendationStrategy {
    fun scoreAndRank(seed: RecommendationSeed, candidates: List<RecommendationSong>): List<RecommendationSong>
}

@Singleton
class DefaultRankingStrategy @Inject constructor() : RecommendationStrategy {
    companion object {
        private val TOKEN_REGEX = Regex("\\W+")
        private val RETRO_90S_REGEX = Regex("\\b(19[5-9]\\d|80s|90s|retro|classic|old\\s+hindi|evergreen|purane)\\b", RegexOption.IGNORE_CASE)
        private val INDIAN_SOUNDTRACK_REGEX = Regex("\\(from\\s+[\"'“]|\\b(bollywood|hindi|punjabi|tamil|telugu|malayalam|kannada|marathi|bhojpuri|desi|ghazal|qawwali|bhajan|filmi|t-series|saregama|tips\\s+official|sony\\s+music\\s+india|zee\\s+music)\\b", RegexOption.IGNORE_CASE)
        private val INDIAN_ARTIST_CUES = setOf(
            "kumar sanu", "udit narayan", "alka yagnik", "lata mangeshkar", "kishore kumar",
            "asha bhosle", "mohammed rafi", "sonu nigam", "arijit singh", "shreya ghoshal",
            "atif aslam", "kk", "pritam", "a.r. rahman", "ar rahman", "vishal-shekhar",
            "shankar-ehsaan-loy", "anirudh", "sidhu moose wala", "diljit dosanjh", "ap dhillon",
            "badshah", "yo yo honey singh", "neha kakkar", "jubin nautiyal", "darshan raval",
            "armann malik", "armaan malik", "rahat fateh ali khan", "nusrat fateh ali khan",
            "mohit chauhan", "sunidhi chauhan", "kavita krishnamurthy", "abhijeet", "s.p. balasubrahmanyam",
            "ilayaraja", "ilaiyaraaja", "yuvan shankar raja", "harris jayaraj", "devi sri prasad",
            "thaman", "karan aujla", "shubh", "king", "mitraz", "anuv jain", "prateek kuhad",
            "nadeem-shravan", "jatin-lalit", "anu malik", "himesh reshammiya", "salim-sulaiman"
        )
        private val HINDI_ROMAN_CUES = setOf(
            "tera", "teri", "tere", "mera", "meri", "mere", "dil", "pyaar", "pyar", "ishq",
            "mohabbat", "tum", "tumhe", "tumse", "tumhara", "humsafar", "sanam", "jaanam",
            "zindagi", "duniya", "sapna", "khwab", "aankhein", "chahat", "bewafa", "deewana",
            "yaad", "yaadein", "saath", "saathiya", "dhadkan", "ehsaas", "pal", "raat",
            "chand", "barish", "baarish", "sawan", "hawa", "khuda", "rabba", "maahi", "mahi",
            "soniye", "heeriye", "channa", "sajna", "ve", "naa", "nahi", "kuch", "kabhi",
            "aise", "kaise", "kyun", "kya", "hai", "hain", "mein", "hoon", "kar", "karna"
        )
    }

    private enum class CulturalBucket {
        WESTERN_ENGLISH,
        INDIAN_REGIONAL,
        OTHER_NON_LATIN,
        NEUTRAL
    }

    private fun detectScriptGroup(text: String): String {
        for (ch in text) {
            when {
                ch in '\u0900'..'\u097F' -> return "DEVANAGARI"
                ch in '\u0B80'..'\u0BFF' -> return "TAMIL"
                ch in '\u0C00'..'\u0C7F' -> return "TELUGU"
                ch in '\u0C80'..'\u0CFF' -> return "KANNADA"
                ch in '\u0D00'..'\u0D7F' -> return "MALAYALAM"
                ch in '\u0980'..'\u09FF' -> return "BENGALI"
                ch in '\u0A00'..'\u0A7F' -> return "GURMUKHI"
                ch in '\u0600'..'\u06FF' -> return "ARABIC"
                ch in '\u3040'..'\u30FF' || ch in '\u4E00'..'\u9FFF' -> return "CJK"
                ch in '\uAC00'..'\uD7AF' -> return "HANGUL"
                ch in '\u0400'..'\u04FF' -> return "CYRILLIC"
            }
        }
        return "LATIN"
    }

    private fun classifyBucket(title: String, artist: String, album: String = ""): Pair<CulturalBucket, Boolean> {
        val combined = "$title $artist $album".trim()
        val script = detectScriptGroup(combined)
        val isRetro = RETRO_90S_REGEX.containsMatchIn(combined)
        if (script != "LATIN") {
            val isIndianScript = script in setOf("DEVANAGARI", "TAMIL", "TELUGU", "KANNADA", "MALAYALAM", "BENGALI", "GURMUKHI")
            return (if (isIndianScript) CulturalBucket.INDIAN_REGIONAL else CulturalBucket.OTHER_NON_LATIN) to isRetro
        }
        val lower = combined.lowercase()
        val lowerArtist = artist.lowercase()
        if (INDIAN_SOUNDTRACK_REGEX.containsMatchIn(lower) ||
            INDIAN_ARTIST_CUES.any { cue -> lowerArtist.contains(cue) }
        ) {
            return CulturalBucket.INDIAN_REGIONAL to isRetro
        }
        val words = lower.split(TOKEN_REGEX).filter { it.length >= 2 }
        val hindiCueHits = words.count { it in HINDI_ROMAN_CUES }
        if (hindiCueHits >= 2 || (hindiCueHits >= 1 && words.size <= 4)) {
            return CulturalBucket.INDIAN_REGIONAL to isRetro
        }
        if (combined.isBlank()) return CulturalBucket.NEUTRAL to isRetro
        return CulturalBucket.WESTERN_ENGLISH to isRetro
    }

    override fun scoreAndRank(seed: RecommendationSeed, candidates: List<RecommendationSong>): List<RecommendationSong> {
        val seedTokens = listOf(seed.title, seed.album)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .lowercase()
            .split(TOKEN_REGEX)
            .filter { it.isNotBlank() }
            .toSet()

        val (seedBucket, seedIsRetro) = classifyBucket(seed.title, seed.artist, seed.album)
        val seedScript = detectScriptGroup("${seed.title} ${seed.artist}")

        val scored = candidates.mapIndexed { index, candidate ->
            // Preserve natural YouTube Radio order as a gentle baseline so closely related tracks stay near the top
            var score = (30 - index).coerceAtLeast(0)
            val reasons = mutableListOf<String>()

            // Score Same Artist
            if (candidate.artist.isNotBlank() && candidate.artist.equals(seed.artist, ignoreCase = true)) {
                score += RecommendationConstants.SCORE_SAME_ARTIST
                reasons.add("Same Artist")
            }

            // Simple Album/Title matching
            if (seedTokens.isNotEmpty()) {
                val candidateTokens = candidate.title.lowercase().split(TOKEN_REGEX).filter { it.isNotBlank() }.toSet()
                val commonTokens = seedTokens.intersect(candidateTokens)
                if (commonTokens.isNotEmpty()) {
                    score += (commonTokens.size * 5)
                    reasons.add("Similar Title")
                }
            }

            // Language, regional, and era coherence scoring to prevent jarring switches (e.g. English Pop -> 90s Hindi)
            val (candBucket, candIsRetro) = classifyBucket(candidate.title, candidate.artist)
            val candScript = detectScriptGroup("${candidate.title} ${candidate.artist}")
            if (seedBucket != CulturalBucket.NEUTRAL && candBucket != CulturalBucket.NEUTRAL) {
                if (seedBucket == candBucket && (seedScript == "LATIN" || seedScript == candScript)) {
                    score += 45
                    reasons.add("Matched Vibe")
                } else {
                    score -= 90
                }
            }
            if (!seedIsRetro && candIsRetro && seedBucket != candBucket) {
                score -= 30
            }

            candidate.copy(
                recommendationScore = score,
                reason = reasons.joinToString(", ")
            )
        }.sortedByDescending { it.recommendationScore }

        // If we have enough coherent tracks (>= 4), drop hard language/region mismatches completely
        val coherentPool = scored.filter { it.recommendationScore >= 0 }
        val workingList = if (coherentPool.size >= 4) coherentPool else scored

        // Artist diversity interleaving: avoid consecutive tracks from the exact same artist
        val artistCounts = mutableMapOf<String, Int>()
        return workingList.map { candidate ->
            val artistKey = candidate.artist.lowercase().trim()
            val count = artistCounts.getOrDefault(artistKey, 0)
            artistCounts[artistKey] = count + 1

            // If an artist has already appeared 2+ times in the top rankings, apply a slight penalty
            val adjustedScore = if (count >= 2) {
                candidate.recommendationScore - (count * 10)
            } else {
                candidate.recommendationScore
            }
            candidate.copy(recommendationScore = adjustedScore)
        }.sortedByDescending { it.recommendationScore }
    }
}
