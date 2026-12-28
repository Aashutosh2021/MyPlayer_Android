package com.myplayer.app.data.audio

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Filter types supported by AutoEq ParametricEQ.txt profiles.
 */
enum class AutoEqFilterType {
    /** Peaking filter — boosts or cuts around a center frequency. */
    PK,

    /** Low-shelf filter — affects frequencies below the cutoff. */
    LSC,

    /** High-shelf filter — affects frequencies above the cutoff. */
    HSC,

    /** Low-pass filter — attenuates frequencies above the cutoff. */
    LPQ,

    /** High-pass filter — attenuates frequencies below the cutoff. */
    HPQ,
}

/**
 * Searchable measurement entry in the AutoEq repository.
 */
data class AutoEqEntry(
    val label: String,
    val form: String,
    val rig: String,
    val source: String,
    val formDirectory: String,
) {
    /** Format: "{label} by {source} on {rig}". */
    fun getDisplayString(): String {
        val parts = mutableListOf(label)
        if (source != "unknown") parts.add("by $source")
        if (rig != "unknown") parts.add("on $rig")
        return parts.joinToString(" ")
    }

    fun matchesQuery(query: String): Boolean {
        val lower = query.lowercase()
        return label.lowercase().contains(lower) ||
            source.lowercase().contains(lower) ||
            rig.lowercase().contains(lower) ||
            form.lowercase().contains(lower)
    }
}

/**
 * Single parametric EQ filter band parsed from an AutoEq preset file.
 */
data class AutoEqBand(
    val frequency: Double,
    val gain: Double,
    val q: Double = 1.41,
    val filterType: AutoEqFilterType = AutoEqFilterType.PK,
    val enabled: Boolean = true,
)

/**
 * Complete parametric EQ profile parsed from an AutoEq `ParametricEQ.txt` file.
 */
data class AutoEqProfile(
    val preamp: Double,
    val bands: List<AutoEqBand>,
    val metadata: Map<String, String> = emptyMap(),
) {
    companion object {
        const val MAX_BANDS = 20
    }
}

/**
 * GitHub-backed catalog fetcher and search engine for `ndellagrotte/AutoEq`.
 *
 * Uses OkHttp + `org.json` only, with a 24-hour local file cache under `context.cacheDir`.
 * Builds its index from the GitHub Trees API and fetches individual `ParametricEQ.txt`
 * and `name_index.tsv` files on demand, falling back to stale cache if offline.
 */
class GitHubAutoEqCatalog(
    context: Context,
    private val client: OkHttpClient = defaultClient(),
) {
    @Volatile
    private var entries: List<AutoEqEntry> = emptyList()

    @Volatile
    private var isIndexed: Boolean = false

    // Map<source, Map<headphoneName, rig>>
    private val rigLookupCache = ConcurrentHashMap<String, Map<String, String>>()

    private val cacheDir = File(context.cacheDir, "autoeq_cache")
    private val treeFile = File(cacheDir, "tree.json")
    private val treeTimestampFile = File(cacheDir, "tree_timestamp")

    companion object {
        private const val TAG = "GitHubAutoEqCatalog"
        private const val REPO_OWNER = "ndellagrotte"
        private const val REPO_NAME = "AutoEq"
        private const val BRANCH = "master"
        private const val TREE_API_URL =
            "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/git/trees/$BRANCH?recursive=1"
        private const val RAW_BASE_URL =
            "https://raw.githubusercontent.com/$REPO_OWNER/$REPO_NAME/$BRANCH"
        private const val CACHE_TTL_MS = 24L * 60L * 60L * 1000L // 24 hours

        private val PARENS_REGEX = Regex("""\s*\([^)]*\)\s*""")
        private val PREAMP_REGEX = Regex("""Preamp:\s*([-+]?\d+(?:\.\d+)?)\s*dB""", RegexOption.IGNORE_CASE)
        private val FILTER_ON_REGEX = Regex("""\bON\b""", RegexOption.IGNORE_CASE)
        private val FILTER_TYPE_REGEX = Regex("""\b(LSC|HSC|PK|LPQ|HPQ)\b""", RegexOption.IGNORE_CASE)
        private val FC_REGEX = Regex("""Fc\s+([-+]?\d+(?:\.\d+)?)\s*Hz""", RegexOption.IGNORE_CASE)
        private val GAIN_REGEX = Regex("""Gain\s+([-+]?\d+(?:\.\d+)?)\s*dB""", RegexOption.IGNORE_CASE)
        private val Q_REGEX = Regex("""Q\s+([-+]?\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

        private val FORM_KEYWORDS = listOf("in-ear", "over-ear", "earbud")

        private fun defaultClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build()

        /**
         * Parse AutoEq `ParametricEQ.txt` content into an [AutoEqProfile].
         */
        fun parseParametricEq(content: String): AutoEqProfile {
            var preamp = 0.0
            val bands = mutableListOf<AutoEqBand>()
            val metadata = mutableMapOf<String, String>()

            for (rawLine in content.lines()) {
                val line = rawLine.trim()
                if (line.isEmpty()) continue

                when {
                    line.startsWith("Preamp:", ignoreCase = true) -> {
                        preamp = PREAMP_REGEX.find(line)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                    }

                    line.startsWith("Filter", ignoreCase = true) -> {
                        parseFilterLine(line)?.let(bands::add)
                    }

                    else -> {
                        val parts = line.split(":", limit = 2)
                        if (parts.size == 2) {
                            metadata[parts[0].trim()] = parts[1].trim()
                        }
                    }
                }
            }

            return AutoEqProfile(preamp = preamp, bands = bands, metadata = metadata)
        }

        private fun parseFilterLine(line: String): AutoEqBand? {
            if (!FILTER_ON_REGEX.containsMatchIn(line)) return null
            val typeToken = FILTER_TYPE_REGEX.find(line)?.groupValues?.get(1)?.uppercase() ?: return null
            val filterType = runCatching { AutoEqFilterType.valueOf(typeToken) }.getOrNull() ?: return null
            val frequency = FC_REGEX.find(line)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
            val gain = GAIN_REGEX.find(line)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
            val q = Q_REGEX.find(line)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
            if (frequency <= 0.0 || q <= 0.0) return null
            return AutoEqBand(
                frequency = frequency,
                gain = gain,
                q = q,
                filterType = filterType,
                enabled = true,
            )
        }

        fun normalizeModelName(modelName: String): String =
            modelName.replace(PARENS_REGEX, "").trim()
    }

    /** Returns true if a cached repository tree file already exists locally. */
    fun isDatabaseCached(): Boolean = treeFile.exists()

    /** Returns true after [buildIndex] has completed successfully at least once. */
    fun hasIndex(): Boolean = isIndexed

    /**
     * Builds the searchable headphone index from the GitHub Trees API.
     * Reuses the local tree cache when fresh (< 24h) unless [forceRefresh] is true.
     */
    suspend fun buildIndex(forceRefresh: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        try {
            cacheDir.mkdirs()

            val treeJson = getCachedOrFetchTree(forceRefresh) ?: return@withContext false
            val root = JSONObject(treeJson)
            if (root.optBoolean("truncated", false)) {
                Log.w(TAG, "GitHub tree response was truncated; some entries may be missing")
            }

            val treeArray = root.optJSONArray("tree") ?: return@withContext false
            val newEntries = ArrayList<AutoEqEntry>(treeArray.length() / 10)

            for (i in 0 until treeArray.length()) {
                val node = treeArray.optJSONObject(i) ?: continue
                if (node.optString("type") != "blob") continue
                val path = node.optString("path")
                if (!path.startsWith("results/") || !path.endsWith(" ParametricEQ.txt")) continue
                parseEntryFromPath(path)?.let(newEntries::add)
            }

            entries = newEntries
            isIndexed = true
            Log.d(TAG, "Indexed ${newEntries.size} AutoEq entries")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to build AutoEq index", e)
            false
        }
    }

    /**
     * Searches indexed models by normalized name substring.
     * Returns a map of normalized model name -> matching variants, ordered by relevance:
     * exact match > prefix match > substring match, then alphabetically.
     */
    fun searchModels(query: String, maxResults: Int = 100): Map<String, List<AutoEqEntry>> {
        if (!isIndexed) {
            Log.w(TAG, "Index not built yet; call buildIndex() before searchModels()")
            return emptyMap()
        }

        val snapshot = entries
        val lowerQuery = query.lowercase().trim()

        val filtered = if (lowerQuery.isEmpty()) {
            snapshot
        } else {
            snapshot.filter { normalizeModelName(it.label).lowercase().contains(lowerQuery) }
        }

        val grouped = filtered.groupBy { normalizeModelName(it.label) }
        val sortedNames = grouped.keys.sortedWith(
            compareByDescending<String> { name ->
                val lower = name.lowercase()
                when {
                    lowerQuery.isEmpty() -> 0
                    lower == lowerQuery -> 2000
                    lower.startsWith(lowerQuery) -> 1000
                    else -> 100
                }
            }.thenBy { it }
        ).take(maxResults.coerceAtLeast(0))

        return sortedNames.associateWith { grouped.getValue(it) }
    }

    /** Returns all measurement variants for a given headphone model name. */
    fun getVariantsForModel(modelName: String): List<AutoEqEntry> {
        val normalized = normalizeModelName(modelName)
        return entries.filter { normalizeModelName(it.label).equals(normalized, ignoreCase = true) }
    }

    /** Returns a snapshot of all indexed entries. */
    fun getAllEntries(): List<AutoEqEntry> = entries

    /**
     * Fetches and parses the parametric EQ profile for [entry] from GitHub (with 24h file cache).
     */
    suspend fun loadParametricEq(entry: AutoEqEntry): AutoEqProfile? = withContext(Dispatchers.IO) {
        try {
            val eqPath = getEqPath(entry)
            val content = fetchRawFile(eqPath) ?: return@withContext null
            parseParametricEq(content)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load ParametricEQ for ${entry.label}", e)
            null
        }
    }

    private fun parseEntryFromPath(path: String): AutoEqEntry? {
        // Expected: results/{source}/{formRig}/{headphoneName}/{headphoneName} ParametricEQ.txt
        val parts = path.split("/")
        if (parts.size < 5) return null

        val source = parts[1]
        val formRigDir = parts[2]
        val headphoneName = parts[3]

        val (rigFromDir, parsedForm) = parseFormAndRig(formRigDir)
        val finalRig = determineRig(
            rigFromDirectory = rigFromDir,
            source = source,
            headphoneName = headphoneName,
        )

        return AutoEqEntry(
            label = headphoneName,
            form = parsedForm,
            rig = finalRig,
            source = source,
            formDirectory = formRigDir,
        )
    }

    private fun getCachedOrFetchTree(forceRefresh: Boolean): String? {
        if (!forceRefresh && treeFile.exists() && treeTimestampFile.exists()) {
            val savedAt = runCatching { treeTimestampFile.readText().trim().toLong() }.getOrDefault(0L)
            if (System.currentTimeMillis() - savedAt < CACHE_TTL_MS) {
                return runCatching { treeFile.readText() }.getOrNull()
            }
        }

        return try {
            val request = Request.Builder()
                .url(TREE_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "MyPlayer/7.5")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "GitHub tree API returned HTTP ${response.code}")
                    return if (treeFile.exists()) runCatching { treeFile.readText() }.getOrNull() else null
                }

                val body = response.body?.string() ?: return null
                treeFile.parentFile?.mkdirs()
                treeFile.writeText(body)
                treeTimestampFile.writeText(System.currentTimeMillis().toString())
                body
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch AutoEq tree from GitHub", e)
            if (treeFile.exists()) runCatching { treeFile.readText() }.getOrNull() else null
        }
    }

    private fun fetchRawFile(repoPath: String): String? {
        val cacheFile = resolveSafeCacheFile(repoPath) ?: return null
        if (cacheFile.exists() && System.currentTimeMillis() - cacheFile.lastModified() < CACHE_TTL_MS) {
            return runCatching { cacheFile.readText() }.getOrNull()
        }

        return try {
            val url = "$RAW_BASE_URL/${repoPath.encodePathSegments()}"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "MyPlayer/7.5")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Failed to fetch $repoPath: HTTP ${response.code}")
                    return if (cacheFile.exists()) runCatching { cacheFile.readText() }.getOrNull() else null
                }

                val body = response.body?.string() ?: return null
                cacheFile.parentFile?.mkdirs()
                cacheFile.writeText(body)
                body
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch $repoPath", e)
            if (cacheFile.exists()) runCatching { cacheFile.readText() }.getOrNull() else null
        }
    }

    private fun resolveSafeCacheFile(repoPath: String): File? {
        val baseCanonical = cacheDir.canonicalFile
        val target = File(cacheDir, repoPath.replace("/", File.separator)).canonicalFile
        val basePath = baseCanonical.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
        return if (target.path.startsWith(basePath)) target else null
    }

    private fun String.encodePathSegments(): String =
        split("/").joinToString("/") { segment ->
            URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }

    private fun determineRig(rigFromDirectory: String, source: String, headphoneName: String): String {
        if (rigFromDirectory != "unknown" && rigFromDirectory.isNotBlank()) {
            return rigFromDirectory
        }

        val rigFromIndex = lookupRigInNameIndex(source, headphoneName)
        if (rigFromIndex != null && rigFromIndex != "unknown") {
            return rigFromIndex
        }

        return when (source) {
            "Headphone.com Legacy", "Innerfidelity" -> "HMS II.3"
            else -> "unknown"
        }
    }

    private fun lookupRigInNameIndex(source: String, headphoneName: String): String? {
        return try {
            val map = rigLookupCache[source] ?: loadNameIndexForSource(source).also {
                rigLookupCache[source] = it
            }
            map[headphoneName]
        } catch (_: Exception) {
            null
        }
    }

    private fun loadNameIndexForSource(source: String): Map<String, String> {
        val content = fetchRawFile("measurements/$source/name_index.tsv") ?: return emptyMap()
        val rigMap = mutableMapOf<String, String>()
        content.lines().drop(1).forEach { line ->
            val columns = line.split("\t")
            if (columns.size >= 5) {
                val name = columns[2].trim()
                val rig = columns[4].trim()
                if (name.isNotBlank() && rig.isNotBlank() && rig != "ignore") {
                    rigMap[name] = rig
                }
            }
        }
        return rigMap
    }

    private fun parseFormAndRig(formRig: String): Pair<String, String> {
        val foundForm = FORM_KEYWORDS.firstOrNull { formRig.contains(it, ignoreCase = true) } ?: "unknown"
        val rig = formRig.replace(foundForm, "", ignoreCase = true).trim()
        return Pair(rig.ifEmpty { "unknown" }, foundForm)
    }

    private fun getEqPath(entry: AutoEqEntry): String =
        "results/${entry.source}/${entry.formDirectory}/${entry.label}/${entry.label} ParametricEQ.txt"
}
