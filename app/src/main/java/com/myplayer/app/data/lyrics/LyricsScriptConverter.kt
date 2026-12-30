package com.myplayer.app.data.lyrics

import android.icu.text.Transliterator
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** What the user picks in the lyrics screen. */
enum class LyricsScript(val label: String) {
    ORIGINAL("Original"), ENGLISH("English"), HINGLISH("Hinglish"), HINDI("हिन्दी"), URDU("اردو")
}

/** What the lyrics are written in. Script transliteration skips English; English translation works for any non-English language. */
enum class DetectedScript { DEVANAGARI, URDU, HINGLISH, OTHER_NON_LATIN, ENGLISH, UNKNOWN;
    val convertible: Boolean get() = this == DEVANAGARI || this == URDU || this == HINGLISH || this == OTHER_NON_LATIN
}

/**
 * Hindi (Devanagari) <-> Hinglish (Latin) <-> Urdu (Arabic script) for song lyrics.
 *  - Devanagari -> Latin: offline (ICU + Hinglish clean-up: schwa drop, ā->a, ṁ->n ...)
 *  - Latin -> Devanagari / Urdu: Google Input Tools (online, word-aware); Devanagari falls back to ICU offline
 *  - Urdu -> Latin: offline ICU; Urdu does not write short vowels, so this direction is approximate
 */
@Singleton
class LyricsScriptConverter @Inject constructor(private val client: OkHttpClient) {

    private val cache = ConcurrentHashMap<String, String>()
    private val devaToLatin by lazy { Transliterator.getInstance("Devanagari-Latin") }
    private val latinToDeva by lazy { Transliterator.getInstance("Latin-Devanagari") }
    private val latinAscii by lazy { Transliterator.getInstance("Latin-ASCII") }
    private val arabicToLatin by lazy { Transliterator.getInstance("Arabic-Latin; Latin-ASCII") }
    private val anyToLatin by lazy {
        Transliterator.getInstance("Any-Latin; NFD; [:Nonspacing Mark:] Remove; NFC; Latin-ASCII")
    }

    fun detect(lines: List<String>): DetectedScript {
        var deva = 0; var arab = 0; var otherNonLatin = 0; var latin = 0
        val words = ArrayList<String>()
        for (line in lines) for (ch in line) when {
            ch in '\u0900'..'\u097F' -> deva++
            ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' || ch in '\uFB50'..'\uFDFF' || ch in '\uFE70'..'\uFEFF' -> arab++
            ch in 'a'..'z' || ch in 'A'..'Z' -> latin++
            Character.isLetter(ch) && ch.code > 0x024F -> otherNonLatin++
        }
        val total = deva + arab + otherNonLatin + latin
        if (total < 12) return DetectedScript.UNKNOWN
        if (deva > total * 0.3 && deva >= arab && deva >= otherNonLatin) return DetectedScript.DEVANAGARI
        if (arab > total * 0.3 && arab >= otherNonLatin) return DetectedScript.URDU
        if (otherNonLatin >= 8 && otherNonLatin > total * 0.2) return DetectedScript.OTHER_NON_LATIN
        for (line in lines) for (w in WORD.findAll(line.lowercase())) words += w.value
        if (words.size < 8) return DetectedScript.UNKNOWN
        val hits = words.count { it in HINGLISH_WORDS }
        return if (hits >= 4 && hits >= words.size * 0.12) DetectedScript.HINGLISH else DetectedScript.ENGLISH
    }

    /**
     * Romanizes lines using [OfflineRomanizers] while honoring `StudioRuntimeBridge.snapshot`:
     * - `romanizeLanguages` (map of language name -> enabled Boolean)
     * - `lyricsRomanizeCyrillicByLine` (per-line vs full-song Cyrillic language detection)
     * Returns `null` for lines where no enabled offline romanizer produced a change.
     */
    fun romanizeOffline(lines: List<String>): List<String?> {
        if (lines.isEmpty()) return emptyList()
        val snap = StudioRuntimeBridge.snapshot
        val enabled = snap.romanizeLanguages
        val byLine = snap.lyricsRomanizeCyrillicByLine
        if (byLine || lines.any { it.contains('\n') }) {
            return lines.map { line ->
                if (line.isBlank() || TAG.matches(line.trim())) null
                else OfflineRomanizers.detectAndRomanize(line, enabled)
            }
        }
        val fullText = lines.joinToString("\n")
        val romanizedLines = OfflineRomanizers.romanizeMultiline(fullText, enabled, byLine = false).lines()
        if (romanizedLines.size != lines.size) {
            return lines.map { line ->
                if (line.isBlank() || TAG.matches(line.trim())) null
                else OfflineRomanizers.detectAndRomanize(line, enabled)
            }
        }
        return lines.mapIndexed { index, line ->
            if (line.isBlank() || TAG.matches(line.trim())) null
            else romanizedLines[index].takeIf { it.trim() != line.trim() }
        }
    }

    /**
     * When `StudioRuntimeBridge.snapshot.lyricsRomanizeAsMain` is enabled, returns romanized
     * primary display lines paired with the original lines as secondary text (or `null` when unchanged).
     */
    fun applyRomanizeAsMain(lines: List<String>): Pair<List<String>, List<String?>?> {
        if (!StudioRuntimeBridge.snapshot.lyricsRomanizeAsMain || lines.isEmpty()) {
            return lines to null
        }
        val offline = romanizeOffline(lines)
        var changed = false
        val primary = ArrayList<String>(lines.size)
        val secondary = ArrayList<String?>(lines.size)
        lines.forEachIndexed { index, orig ->
            val rom = offline.getOrNull(index)
            if (rom != null && rom.isNotBlank() && rom.trim() != orig.trim()) {
                changed = true
                primary.add(rom)
                secondary.add(orig)
            } else {
                primary.add(orig)
                secondary.add(null)
            }
        }
        return if (changed) primary to secondary else lines to null
    }

    private fun isOfflineScriptDisabled(line: String, enabled: Map<String, Boolean>): Boolean {
        fun isOff(lang: String): Boolean =
            enabled.entries.firstOrNull { it.key.equals(lang, ignoreCase = true) }?.value == false
        return when {
            OfflineRomanizers.isKorean(line) -> isOff("Korean")
            OfflineRomanizers.isPunjabi(line) -> isOff("Punjabi")
            OfflineRomanizers.isHindi(line) -> isOff("Hindi")
            OfflineRomanizers.isCyrillic(line) -> {
                val langs = listOf("Russian", "Ukrainian", "Serbian", "Bulgarian", "Belarusian", "Kyrgyz", "Macedonian")
                when {
                    OfflineRomanizers.isRussian(line) && isOff("Russian") -> true
                    OfflineRomanizers.isUkrainian(line) && isOff("Ukrainian") -> true
                    OfflineRomanizers.isSerbian(line) && isOff("Serbian") -> true
                    OfflineRomanizers.isBulgarian(line) && isOff("Bulgarian") -> true
                    OfflineRomanizers.isBelarusian(line) && isOff("Belarusian") -> true
                    OfflineRomanizers.isKyrgyz(line) && isOff("Kyrgyz") -> true
                    OfflineRomanizers.isMacedonian(line) && isOff("Macedonian") -> true
                    else -> langs.all { isOff(it) }
                }
            }
            else -> false
        }
    }

    /** Same number of lines back; a line that fails to convert stays as it was. */
    suspend fun convert(lines: List<String>, from: DetectedScript, target: LyricsScript): List<String> {
        if (target == LyricsScript.ORIGINAL) return lines
        if (target == LyricsScript.ENGLISH) return translateToEnglish(lines, from)
        if (!from.convertible) return lines
        if (target == LyricsScript.HINGLISH && (from == DetectedScript.DEVANAGARI || from == DetectedScript.OTHER_NON_LATIN)) {
            val enabled = StudioRuntimeBridge.snapshot.romanizeLanguages
            val offline = romanizeOffline(lines)
            val gate = Semaphore(6)
            return coroutineScope {
                lines.mapIndexed { idx, line ->
                    async(Dispatchers.IO) {
                        val rom = offline.getOrNull(idx)
                        when {
                            rom != null -> rom
                            line.isBlank() || TAG.matches(line.trim()) -> line
                            isOfflineScriptDisabled(line, enabled) -> line
                            else -> gate.withPermit { convertLine(line, from, target) }
                        }
                    }
                }.awaitAll()
            }
        }
        val gate = Semaphore(6)
        return coroutineScope {
            lines.map { line -> async(Dispatchers.IO) { gate.withPermit { convertLine(line, from, target) } } }.awaitAll()
        }
    }

    private suspend fun convertLine(line: String, from: DetectedScript, target: LyricsScript): String {
        if (line.isBlank() || TAG.matches(line.trim())) return line
        val key = "$from|$target|$line"
        cache[key]?.let { return it }
        val out = runCatching {
            when (from) {
                DetectedScript.DEVANAGARI -> when (target) {
                    LyricsScript.HINDI -> line
                    LyricsScript.HINGLISH -> hindiToHinglish(line)
                    else -> toIndic(hindiToHinglish(line), "ur") ?: line
                }
                DetectedScript.HINGLISH -> when (target) {
                    LyricsScript.HINGLISH -> line
                    LyricsScript.HINDI -> toIndic(line, "hi") ?: latinToDeva.transliterate(line)
                    else -> toIndic(line, "ur") ?: line
                }
                DetectedScript.URDU -> {
                    val latin = urduToHinglish(line)
                    when (target) {
                        LyricsScript.HINGLISH -> latin
                        LyricsScript.HINDI -> toIndic(latin, "hi") ?: latinToDeva.transliterate(latin)
                        else -> line
                    }
                }
                DetectedScript.OTHER_NON_LATIN -> when (target) {
                    LyricsScript.HINGLISH -> anyScriptToRomanized(line)
                    else -> line
                }
                else -> line
            }
        }.getOrDefault(line)
        if (cache.size > 6000) cache.clear()
        cache[key] = out
        return out
    }

    // ---- Any language -> English (meaning translation, preserving synced line count & section tags) ----
    private suspend fun translateToEnglish(lines: List<String>, from: DetectedScript): List<String> {
        val out = lines.toMutableList()
        val uncached = ArrayList<Int>()
        for (i in lines.indices) {
            val line = lines[i]
            if (line.isBlank() || TAG.matches(line.trim())) continue
            val cached = cache["$from|${LyricsScript.ENGLISH}|$line"]
            if (cached != null) out[i] = cached else uncached += i
        }
        if (uncached.isEmpty()) return out

        val chunks = buildTranslationChunks(lines, uncached)
        val batchGate = Semaphore(4)
        val lineGate = Semaphore(6)
        coroutineScope {
            chunks.map { chunk ->
                async(Dispatchers.IO) {
                    val batchInput = chunk.map { lines[it] }
                    val batchTranslated = batchGate.withPermit { translateBatchToEnglish(batchInput, from) }
                    if (batchTranslated != null) {
                        chunk.forEachIndexed { pos, lineIdx ->
                            storeEnglishCache(from, lines[lineIdx], batchTranslated[pos])
                            out[lineIdx] = batchTranslated[pos]
                        }
                    } else {
                        chunk.map { lineIdx ->
                            async(Dispatchers.IO) {
                                val translated = lineGate.withPermit { translateSingleLineToEnglish(lines[lineIdx], from) }
                                if (translated != null) {
                                    storeEnglishCache(from, lines[lineIdx], translated)
                                    out[lineIdx] = translated
                                }
                            }
                        }.awaitAll()
                    }
                }
            }.awaitAll()
        }
        return out
    }

    private fun buildTranslationChunks(lines: List<String>, indices: List<Int>): List<List<Int>> {
        val chunks = ArrayList<List<Int>>()
        var current = ArrayList<Int>()
        var charCount = 0
        for (idx in indices) {
            val len = lines[idx].length + 1
            if (current.isNotEmpty() && (current.size >= 12 || charCount + len > 900)) {
                chunks += current
                current = ArrayList()
                charCount = 0
            }
            current += idx
            charCount += len
        }
        if (current.isNotEmpty()) chunks += current
        return chunks
    }

    private fun storeEnglishCache(from: DetectedScript, srcLine: String, translated: String) {
        if (cache.size > 6000) cache.clear()
        cache["$from|${LyricsScript.ENGLISH}|$srcLine"] = translated
    }

    private fun translateBatchToEnglish(chunkLines: List<String>, from: DetectedScript): List<String>? {
        val joined = chunkLines.joinToString("\n")
        val (sl, queryText) = prepareEnglishQuery(joined, chunkLines.size, from)
        val result = requestEnglishTranslation(queryText, sl, from) ?: return null
        val parts = result.split('\n').let {
            if (it.size == chunkLines.size + 1 && it.last().isEmpty()) it.dropLast(1) else it
        }.map { it.trim() }
        return parts.takeIf { it.size == chunkLines.size && it.none { part -> part.isBlank() } }
    }

    private fun translateSingleLineToEnglish(line: String, from: DetectedScript): String? {
        val (sl, queryText) = prepareEnglishQuery(line, 1, from)
        return requestEnglishTranslation(queryText, sl, from)
            ?.replace('\n', ' ')
            ?.trim()
            ?.takeIf { it.isNotBlank() }
    }

    private fun prepareEnglishQuery(text: String, expectedLines: Int, from: DetectedScript): Pair<String, String> {
        if (from == DetectedScript.HINGLISH) {
            val devanagari = toIndic(text, "hi")
            if (devanagari != null && (expectedLines == 1 || devanagari.count { it == '\n' } + 1 == expectedLines)) {
                return "hi" to devanagari
            }
        }
        return "auto" to text
    }

    private fun requestEnglishTranslation(text: String, sourceLang: String, from: DetectedScript): String? {
        val url = "https://translate.googleapis.com/translate_a/single?client=gtx" +
            "&sl=$sourceLang&tl=en&dt=t&q=${URLEncoder.encode(text, "UTF-8")}"
        return try {
            client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = JSONArray(resp.body?.string() ?: return@use null)
                val detectedLang = root.optString(2)
                if (detectedLang.equals("en", ignoreCase = true) && from == DetectedScript.ENGLISH) {
                    return@use text
                }
                val segments = root.optJSONArray(0) ?: return@use null
                val sb = StringBuilder()
                for (i in 0 until segments.length()) {
                    sb.append(segments.optJSONArray(i)?.optString(0).orEmpty())
                }
                sb.toString().takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
            null
        }
    }

    // ---- Devanagari -> Hinglish ----
    private fun hindiToHinglish(line: String): String {
        val latin = devaToLatin.transliterate(line)
        return WORD_LATIN.replace(latin) { m -> hinglishWord(m.value) }
    }

    private fun hinglishWord(raw: String): String {
        var w = raw.lowercase()
        // a word ending in a short "a" after a consonant lost its vowel in speech: pyāra -> pyār
        if (w.length > 2 && w.last() == 'a' && w[w.length - 2] !in VOWELS) w = w.dropLast(1)
        w = w.replace("m̐", "n").replace("ṁ", "n").replace("ṃ", "n").replace("ṅ", "n").replace("ñ", "n")
            .replace("ṇ", "n").replace("ṭ", "t").replace("ḍ", "d").replace("ṛ", "r").replace("ś", "sh")
            .replace("ṣ", "sh").replace("ḥ", "h").replace("ṝ", "ri")
            .replace("ā", "a").replace("ī", "i").replace("ū", "u").replace("ē", "e").replace("ō", "o")
        w = latinAscii.transliterate(w)
        return FIXES[w] ?: w
    }

    // ---- Tamil / Telugu / Kannada / Malayalam / Bengali / Punjabi / CJK / Cyrillic -> English Letters ----
    private val anyToRawLatin by lazy { Transliterator.getInstance("Any-Latin") }

    private fun anyScriptToRomanized(line: String): String {
        val raw = runCatching { anyToRawLatin.transliterate(line) }
            .getOrElse { runCatching { anyToLatin.transliterate(line) }.getOrDefault(line) }
        // Convert ISO-15919 Tamil/Dravidian/Indic diacritics into readable English letters (e.g. ḻ -> zh)
        val phonetic = raw
            .replace("ḻ", "zh").replace("Ḻ", "Zh")
            .replace("ṅ", "ng").replace("Ṅ", "Ng")
            .replace("ñ", "nj").replace("Ñ", "Nj")
            .replace("ṇ", "n").replace("Ṇ", "N")
            .replace("ṉ", "n").replace("Ṉ", "N")
            .replace("ṭ", "t").replace("Ṭ", "T")
            .replace("ḍ", "d").replace("Ḍ", "D")
            .replace("ṟ", "r").replace("Ṟ", "R")
            .replace("ṛ", "ri").replace("Ṛ", "Ri")
            .replace("ś", "sh").replace("Ś", "Sh")
            .replace("ṣ", "sh").replace("Ṣ", "Sh")
            .replace("ā", "aa").replace("Ā", "Aa")
            .replace("ī", "ee").replace("Ī", "Ee")
            .replace("ū", "oo").replace("Ū", "Oo")
            .replace("ē", "e").replace("Ē", "E")
            .replace("ō", "o").replace("Ō", "O")
            .replace("ṁ", "m").replace("ṃ", "m").replace("ḥ", "h")
        return runCatching { latinAscii.transliterate(phonetic) }.getOrDefault(phonetic)
            .replace("'", "")
            .replace("`", "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    // ---- Urdu -> Hinglish (approximate: short vowels are not written) ----
    private fun urduToHinglish(line: String): String {
        val latin = arabicToLatin.transliterate(line).lowercase()
        return WORD_LATIN.replace(latin) { m ->
            val w = m.value
            // no vowel at all: a consonant skeleton, give it an "a" between consonants
            if (w.length > 1 && w.none { it in VOWELS }) w.dropLast(1).map { "${it}a" }.joinToString("") + w.last() else w
        }
    }

    // ---- Latin -> Hindi / Urdu through Google Input Tools ----
    private fun toIndic(text: String, lang: String): String? {
        val url = "https://inputtools.google.com/request?text=${URLEncoder.encode(text, "UTF-8")}" +
            "&itc=$lang-t-i0-und&num=1&cp=0&cs=1&ie=utf-8&oe=utf-8&app=test"
        return try {
            client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = JSONArray(resp.body?.string() ?: return@use null)
                if (root.optString(0) != "SUCCESS") return@use null
                root.getJSONArray(1).getJSONArray(0).getJSONArray(1).optString(0).takeIf { it.isNotBlank() }
            }
        } catch (e: Exception) {
            null // offline / blocked: callers fall back
        }
    }

    private companion object {
        val WORD = Regex("[a-z']+")
        val WORD_LATIN = Regex("[\\p{L}\\u0310\\u0307\\u0323]+")
        val TAG = Regex("""\[[^\]]*\]|\([^)]*\)""")
        const val VOWELS = "aeiouāīūēō"
        val FIXES = mapOf("men" to "mein", "nahin" to "nahi")

        /** Hinglish words that are not English words (so "to", "me", "do", "main" are left out on purpose). */
        val HINGLISH_WORDS = setOf(
            "hai", "hain", "tha", "thi", "ho", "hoon", "hu", "hoga", "hogi", "tu", "tum", "tera", "teri", "tere",
            "mera", "meri", "mere", "hum", "humne", "humein", "tumhe", "tumhari", "tumhara", "mujhe", "mujhko", "mein",
            "mai", "ka", "ki", "ke", "ko", "se", "pe", "par", "aur", "na", "nahi", "nahin", "mat", "kya", "kyun", "kyu",
            "kaise", "kab", "kahan", "kaun", "jab", "tab", "jo", "woh", "wo", "yeh", "ye", "ab", "abhi", "phir", "bas",
            "sirf", "bhi", "toh", "lekin", "magar", "agar", "dil", "pyar", "pyaar", "ishq", "mohabbat", "jaan",
            "zindagi", "zindagi", "dard", "khushi", "gham", "yaad", "yaadein", "raat", "din", "subah", "aankhen", "nazar",
            "chehra", "saath", "sath", "mil", "milna", "mile", "jaana", "jaa", "jaaye", "aaja", "aaye", "aana", "aa",
            "kar", "karna", "kiya", "karte", "karo", "de", "dena", "diya", "le", "lena", "liya", "chal", "chalo",
            "dekh", "dekho", "dekha", "bol", "bolo", "suno", "sun", "kuch", "koi", "sab", "sabse", "bahut", "bohot",
            "accha", "acha", "bura", "naya", "purana", "dost", "yaar", "sanam", "sajna", "saajan", "rab", "khuda",
            "duniya", "waqt", "waqt", "baatein", "baat", "kal", "aaj", "ek", "teen", "bina", "tak", "liye",
            "wala", "wali", "rahe", "raha", "rahi", "rehna", "reh", "gaya", "gayi", "gaye", "hua", "hui", "hue",
        )
    }
}
