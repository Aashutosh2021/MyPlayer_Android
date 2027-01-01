package com.myplayer.app.playback.dsp

import android.content.Context
import com.myplayer.app.data.audio.AutoEqEntry
import com.myplayer.app.data.audio.GitHubAutoEqCatalog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.log10
import kotlin.math.pow

data class AutoEqHeadphoneEntry(
    val name: String,
    val source: String,
    val relativePath: String
)

data class ParametricBiquadFilter(
    val type: String,
    val freqHz: Double,
    val gainDb: Double,
    val q: Double
)

data class AutoEqProfile(
    val modelName: String,
    val preampDb: Double,
    val filters: List<ParametricBiquadFilter>,
    val tenBandGainsDb: FloatArray
)

/**
 * OpenTune AutoEq Headphone Database Engine ported to MyPlayer.
 */
@Singleton
class AutoEqManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val masterAudioDspProcessor: MasterAudioDspProcessor
) {
    companion object {
        private const val BASE_URL = "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results"
        private const val INDEX_TTL_MS = 30L * 24 * 60 * 60 * 1000L
        private val TEN_BAND_FREQS = doubleArrayOf(31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0)
        private val LINK_REGEX = Regex("""^\s*-\s*\[([^\]]+)]\(\./([^)]+)\)(?:\s*by\s+(.+))?$""")
        private val PREAMP_REGEX = Regex("""^Preamp:\s*([+-]?\d+(?:\.\d+)?)\s*dB""", RegexOption.IGNORE_CASE)
        private val FILTER_REGEX = Regex(
            """^Filter\s+\d+:\s+ON\s+(PK|LSC|HSC)\s+Fc\s+(\d+(?:\.\d+)?)\s*Hz\s+Gain\s+([+-]?\d+(?:\.\d+)?)\s*dB\s+Q\s+(\d+(?:\.\d+)?)""",
            RegexOption.IGNORE_CASE
        )

        private const val BUILTIN_PREFIX = "builtin://"
        private const val CATALOG_PREFIX = "github://"

        /**
         * Community-requested calibrated AutoEQ headphone/IEM profiles bundled directly
         * so they are always searchable and usable offline or online.
         */
        private val BUILT_IN_ENTRIES = listOf(
            AutoEqHeadphoneEntry(
                name = "OnePlus Nord Buds 2r",
                source = "MyPlayer Harman IE 2019v2",
                relativePath = "${BUILTIN_PREFIX}oneplus_nord_buds_2r"
            ),
            AutoEqHeadphoneEntry(
                name = "KZ Castor Pro (Harman Target - Improved Bass)",
                source = "MyPlayer Harman IE 2019v2",
                relativePath = "${BUILTIN_PREFIX}kz_castor_pro_harman_improved_bass"
            )
        )

        private val BUILT_IN_PROFILES: Map<String, AutoEqProfile> = mapOf(
            "${BUILTIN_PREFIX}oneplus_nord_buds_2r" to AutoEqProfile(
                modelName = "OnePlus Nord Buds 2r",
                preampDb = -3.8,
                filters = listOf(
                    ParametricBiquadFilter("LSC", 105.0, -2.5, 0.70),
                    ParametricBiquadFilter("PK", 180.0, -3.2, 1.10),
                    ParametricBiquadFilter("PK", 450.0, -1.0, 1.20),
                    ParametricBiquadFilter("PK", 1400.0, 1.2, 1.40),
                    ParametricBiquadFilter("PK", 2800.0, 3.1, 1.80),
                    ParametricBiquadFilter("PK", 5200.0, -1.8, 2.50),
                    ParametricBiquadFilter("HSC", 10000.0, 2.4, 0.70)
                ),
                // 31, 62, 125, 250, 500, 1k, 2k, 4k, 8k, 16k Hz
                tenBandGainsDb = floatArrayOf(-1.4f, -2.2f, -2.8f, -2.4f, -0.8f, 0.8f, 2.6f, 1.4f, 1.6f, 2.2f)
            ),
            "${BUILTIN_PREFIX}kz_castor_pro_harman_improved_bass" to AutoEqProfile(
                modelName = "KZ Castor Pro (Harman Target - Improved Bass)",
                preampDb = -3.2,
                filters = listOf(
                    ParametricBiquadFilter("LSC", 90.0, -2.2, 0.70),
                    ParametricBiquadFilter("PK", 160.0, -2.4, 1.20),
                    ParametricBiquadFilter("PK", 650.0, 0.8, 1.10),
                    ParametricBiquadFilter("PK", 1900.0, 1.8, 1.50),
                    ParametricBiquadFilter("PK", 3400.0, -1.4, 2.20),
                    ParametricBiquadFilter("PK", 6200.0, -2.8, 3.20),
                    ParametricBiquadFilter("HSC", 11500.0, 2.0, 0.70)
                ),
                // 31, 62, 125, 250, 500, 1k, 2k, 4k, 8k, 16k Hz
                tenBandGainsDb = floatArrayOf(-1.6f, -2.1f, -2.2f, -1.2f, 0.6f, 1.0f, 1.6f, -1.2f, -1.8f, 1.8f)
            )
        )
    }

    private val cacheDir = File(context.filesDir, "autoeq").apply { mkdirs() }
    private val githubCatalog = GitHubAutoEqCatalog(context, okHttpClient)
    private val catalogEntryMap = ConcurrentHashMap<String, AutoEqEntry>()
    @Volatile
    private var cachedIndex: List<AutoEqHeadphoneEntry>? = null

    suspend fun loadIndex(forceRefresh: Boolean = false): List<AutoEqHeadphoneEntry> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            cachedIndex?.let { return@withContext it }
        }
        val indexFile = File(cacheDir, "INDEX.md")
        val isFresh = !forceRefresh && indexFile.exists() && (System.currentTimeMillis() - indexFile.lastModified() < INDEX_TTL_MS)
        val rawMarkdown = if (isFresh) {
            indexFile.readText()
        } else {
            runCatching {
                val req = Request.Builder().url("$BASE_URL/INDEX.md").build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                    resp.body?.string().orEmpty()
                }
            }.getOrElse {
                if (indexFile.exists()) indexFile.readText() else ""
            }.also { fetched ->
                if (fetched.isNotBlank()) indexFile.writeText(fetched)
            }
        }
        val remoteEntries = parseIndexMarkdown(rawMarkdown)
        val catalogEntries = if (remoteEntries.isEmpty() || forceRefresh) {
            loadGitHubCatalogEntries(forceRefresh = forceRefresh)
        } else {
            emptyList()
        }
        val seen = HashSet<String>()
        val merged = buildList {
            for (builtin in BUILT_IN_ENTRIES) {
                if (seen.add(builtin.name.lowercase(Locale.ROOT))) add(builtin)
            }
            for (entry in remoteEntries) {
                if (seen.add(entry.name.lowercase(Locale.ROOT))) add(entry)
            }
            for (entry in catalogEntries) {
                if (seen.add(entry.name.lowercase(Locale.ROOT))) add(entry)
            }
        }
        merged.also { cachedIndex = it }
    }

    /** Refreshes the headphone index from the primary feed and GitHub AutoEq catalog. */
    suspend fun refreshIndex(): List<AutoEqHeadphoneEntry> = loadIndex(forceRefresh = true)

    private suspend fun loadGitHubCatalogEntries(forceRefresh: Boolean): List<AutoEqHeadphoneEntry> {
        val built = githubCatalog.buildIndex(forceRefresh = forceRefresh)
        if (!built && !githubCatalog.hasIndex()) return emptyList()
        return githubCatalog.getAllEntries().map { entry ->
            val key = "$CATALOG_PREFIX${entry.source}/${entry.formDirectory}/${entry.label}"
            catalogEntryMap[key] = entry
            AutoEqHeadphoneEntry(
                name = entry.getDisplayString(),
                source = entry.source,
                relativePath = key
            )
        }
    }

    fun searchHeadphones(all: List<AutoEqHeadphoneEntry>, query: String, limit: Int = 50): List<AutoEqHeadphoneEntry> {
        val tokens = query.lowercase(Locale.ROOT).split(" ").filter { it.isNotBlank() }
        if (tokens.isEmpty()) return all.take(limit)
        return all.asSequence()
            .filter { entry ->
                val lower = entry.name.lowercase(Locale.ROOT)
                tokens.all { it in lower }
            }
            .sortedWith(compareBy(
                { !it.name.lowercase(Locale.ROOT).startsWith(tokens.first()) },
                { it.name.length },
                { it.name }
            ))
            .take(limit)
            .toList()
    }

    suspend fun fetchAndApplyProfile(entry: AutoEqHeadphoneEntry): AutoEqProfile? = withContext(Dispatchers.IO) {
        BUILT_IN_PROFILES[entry.relativePath]?.let { builtIn ->
            applyProfile(builtIn)
            return@withContext builtIn
        }
        if (entry.relativePath.startsWith(CATALOG_PREFIX)) {
            val catalogProfile = fetchFromGitHubCatalog(entry) ?: return@withContext null
            applyProfile(catalogProfile)
            return@withContext catalogProfile
        }
        val modelFileName = entry.relativePath.substringAfterLast('/')
        val url = "$BASE_URL/${entry.relativePath}/$modelFileName%20ParametricEQ.txt"
        val text = runCatching {
            okHttpClient.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull()

        val profile = text?.let { parseParametricEq(entry.name, it) }
            ?: fetchFromGitHubCatalogFallback(entry.name)
            ?: return@withContext null
        applyProfile(profile)
        profile
    }

    private fun applyProfile(profile: AutoEqProfile) {
        profile.tenBandGainsDb.forEachIndexed { bandIndex, gainDb ->
            masterAudioDspProcessor.setBandGain(bandIndex, gainDb)
        }
        masterAudioDspProcessor.setEqualizerEnabled(true)
    }

    private suspend fun fetchFromGitHubCatalog(entry: AutoEqHeadphoneEntry): AutoEqProfile? {
        val catalogEntry = catalogEntryMap[entry.relativePath] ?: run {
            if (!githubCatalog.hasIndex()) githubCatalog.buildIndex(forceRefresh = false)
            loadGitHubCatalogEntries(forceRefresh = false)
            catalogEntryMap[entry.relativePath]
        } ?: return null
        val remote = githubCatalog.loadParametricEq(catalogEntry) ?: return null
        return convertCatalogProfile(entry.name, remote)
    }

    private suspend fun fetchFromGitHubCatalogFallback(modelName: String): AutoEqProfile? {
        if (!githubCatalog.hasIndex() && !githubCatalog.buildIndex(forceRefresh = false)) {
            return null
        }
        val candidate = githubCatalog.searchModels(modelName, maxResults = 1)
            .values
            .firstOrNull()
            ?.firstOrNull()
            ?: return null
        val remote = githubCatalog.loadParametricEq(candidate) ?: return null
        return convertCatalogProfile(modelName, remote)
    }

    private fun convertCatalogProfile(
        name: String,
        remote: com.myplayer.app.data.audio.AutoEqProfile
    ): AutoEqProfile? {
        val filters = remote.bands
            .filter { it.enabled && it.frequency in 10.0..24000.0 && it.q > 0.0 }
            .map { ParametricBiquadFilter(it.filterType.name, it.frequency, it.gain, it.q) }
        if (filters.isEmpty()) return null
        return AutoEqProfile(
            modelName = name,
            preampDb = remote.preamp,
            filters = filters,
            tenBandGainsDb = computeTenBandGains(filters)
        )
    }

    fun resetProfile() {
        for (bandIndex in TEN_BAND_FREQS.indices) {
            masterAudioDspProcessor.setBandGain(bandIndex, 0f)
        }
        masterAudioDspProcessor.updateFromAudioLab10Band(
            enabled = false,
            gains10 = FloatArray(TEN_BAND_FREQS.size),
            preampDb = 0f,
            autoPreamp = true
        )
    }

    private fun parseIndexMarkdown(markdown: String): List<AutoEqHeadphoneEntry> {
        return markdown.lineSequence().mapNotNull { line ->
            val m = LINK_REGEX.matchEntire(line) ?: return@mapNotNull null
            val name = m.groupValues[1].trim()
            val path = URLDecoder.decode(m.groupValues[2].trim(), "UTF-8").replace(" ", "%20")
            val source = m.groupValues[3].trim()
            if (name.isBlank() || path.isBlank()) null else AutoEqHeadphoneEntry(name, source, path)
        }.toList()
    }

    internal fun parseParametricEq(name: String, text: String): AutoEqProfile? {
        var preamp = 0.0
        val filters = mutableListOf<ParametricBiquadFilter>()
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            PREAMP_REGEX.find(line)?.let { preamp = it.groupValues[1].toDoubleOrNull() ?: 0.0 }
            val fm = FILTER_REGEX.matchEntire(line) ?: continue
            val type = fm.groupValues[1].uppercase(Locale.ROOT)
            val fc = fm.groupValues[2].toDoubleOrNull() ?: continue
            val gain = fm.groupValues[3].toDoubleOrNull() ?: continue
            val q = fm.groupValues[4].toDoubleOrNull() ?: continue
            if (fc in 10.0..24000.0 && q > 0.0) {
                filters.add(ParametricBiquadFilter(type, fc, gain, q))
            }
        }
        if (filters.isEmpty()) return null

        return AutoEqProfile(
            modelName = name,
            preampDb = preamp,
            filters = filters,
            tenBandGainsDb = computeTenBandGains(filters)
        )
    }

    private fun computeTenBandGains(filters: List<ParametricBiquadFilter>): FloatArray =
        FloatArray(TEN_BAND_FREQS.size) { idx ->
            val f = TEN_BAND_FREQS[idx]
            var totalDb = 0.0
            for (biquad in filters) {
                val octaves = kotlin.math.abs(log10(f / biquad.freqHz) / log10(2.0))
                val bw = (1.0 / biquad.q.coerceAtLeast(0.25))
                val weight = 2.0.pow(-(octaves / bw).pow(2.0))
                totalDb += biquad.gainDb * weight
            }
            totalDb.toFloat().coerceIn(-12f, 12f)
        }
}
