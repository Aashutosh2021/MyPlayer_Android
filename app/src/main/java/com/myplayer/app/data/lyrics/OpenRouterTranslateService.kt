package com.myplayer.app.data.lyrics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

const val DEFAULT_AI_SYSTEM_PROMPT = """You are a precise lyrics translation assistant. Your output must ALWAYS be a valid JSON array of strings.

CRITICAL RULES:
1. Output ONLY a JSON array: ["line1", "line2", "line3"]
2. NO explanations, NO questions, NO additional text
3. Each input line maps to exactly one output line
4. Preserve empty lines as empty strings ""
5. Return EXACTLY {lineCount} items in the array
6. If uncertain, provide best approximation but maintain line count"""

/**
 * Multi-provider AI lyrics translation, romanization, and transcription service
 * backed by OkHttp and `org.json`.
 *
 * Supports OpenRouter, OpenAI, Perplexity (`X-Pplx-Integration: myplayer`), Claude
 * (both native `/v1/messages` and OpenAI-compat endpoints), Gemini OpenAI-compat,
 * XAi, Mistral, and Custom `baseUrl` endpoints.
 */
object OpenRouterTranslateService {
    const val DEFAULT_BASE_URL = "https://openrouter.ai/api/v1/chat/completions"
    const val DEFAULT_MODEL = "google/gemini-2.5-flash-lite"

    private const val ANTHROPIC_VERSION = "2023-06-01"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    val PROVIDER_BASE_URLS: Map<String, String> = mapOf(
        "OpenRouter" to "https://openrouter.ai/api/v1/chat/completions",
        "OpenAI" to "https://api.openai.com/v1/chat/completions",
        "Perplexity" to "https://api.perplexity.ai/chat/completions",
        "Claude" to "https://api.anthropic.com/v1/messages",
        "Gemini" to "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
        "XAi" to "https://api.x.ai/v1/chat/completions",
        "Mistral" to "https://api.mistral.ai/v1/chat/completions",
        "Custom" to "",
    )

    val DEFAULT_MODELS_BY_PROVIDER: Map<String, List<String>> = mapOf(
        "OpenRouter" to listOf(
            "google/gemini-2.5-flash-lite",
            "google/gemini-2.5-flash",
            "x-ai/grok-4.1-fast",
            "deepseek/deepseek-v3.1-terminus:exacto",
            "openai/gpt-4o-mini",
            "meta-llama/llama-4-scout",
            "openai/gpt-5-nano",
            "openai/gpt-oss-120b",
            "google/gemini-3-flash-preview",
        ),
        "OpenAI" to listOf("gpt-4o-mini", "gpt-4o", "gpt-4-turbo"),
        "Perplexity" to listOf("sonar", "sonar-pro", "sonar-reasoning"),
        "Claude" to listOf("claude-opus-4-6", "claude-sonnet-4-6", "claude-haiku-4-5-20251001"),
        "Gemini" to listOf(
            "gemini-flash-lite-latest",
            "gemini-2.5-flash-lite",
            "gemini-flash-latest",
            "gemini-2.5-flash",
            "gemini-3-flash-preview",
        ),
        "XAi" to listOf("grok-4-1-fast", "grok-vision-beta"),
        "Mistral" to listOf(
            "mistral-large-latest",
            "mistral-medium-latest",
            "mistral-small-latest",
            "mistral-tiny-latest",
        ),
        "Custom" to emptyList(),
    )

    private val defaultClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    suspend fun translate(
        text: String,
        targetLanguage: String,
        apiKey: String,
        baseUrl: String = DEFAULT_BASE_URL,
        model: String = DEFAULT_MODEL,
        mode: String = "Literal",
        maxRetries: Int = 3,
        sourceLanguage: String? = null,
        customSystemPrompt: String = "",
        httpClient: OkHttpClient = defaultClient,
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        if (text.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Input text is empty"))
        }

        val prepared = prepareLyricsInput(text)
        if (prepared.translatableLines.isEmpty()) {
            return@withContext Result.success(prepared.originalLines)
        }

        val targetUrl = baseUrl.trim().ifBlank { DEFAULT_BASE_URL }
        val parsedUri = runCatching { URI(targetUrl) }.getOrNull()
        val host = parsedUri?.host
        val path = parsedUri?.path.orEmpty()
        val isPerplexity = host.equals("api.perplexity.ai", ignoreCase = true)
        val isAnthropicNative = host.equals("api.anthropic.com", ignoreCase = true) && !path.contains("/openai", ignoreCase = true)

        val lineCount = prepared.translatableLines.size
        val payloadText = prepared.translatableLines.joinToString("\n")
        val systemPrompt = resolveLyricsSystemPrompt(customSystemPrompt, lineCount)
        val userPrompt = buildLyricsUserPrompt(
            text = payloadText,
            lineCount = lineCount,
            targetLanguage = targetLanguage,
            mode = mode,
            sourceLanguage = sourceLanguage,
        )

        val trimmedModel = model.trim()
        val maxTokens = (lineCount * 100).coerceIn(256, 8192)
        val jsonBody = if (isAnthropicNative) {
            JSONObject().apply {
                if (trimmedModel.isNotBlank()) {
                    put("model", trimmedModel)
                }
                put("system", systemPrompt)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", userPrompt)
                    })
                })
                put("temperature", 0.3)
                put("max_tokens", maxTokens)
            }
        } else {
            JSONObject().apply {
                if (trimmedModel.isNotBlank()) {
                    put("model", trimmedModel)
                }
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "system")
                        put("content", systemPrompt)
                    })
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", userPrompt)
                    })
                })
                put("temperature", 0.3)
                put("max_tokens", maxTokens)
            }
        }

        val attempts = maxRetries.coerceAtLeast(1)
        var lastError: Throwable? = null
        var currentAttempt = 0

        while (currentAttempt < attempts) {
            try {
                val request = Request.Builder()
                    .url(targetUrl)
                    .apply {
                        val trimmedKey = apiKey.trim()
                        if (trimmedKey.isNotBlank()) {
                            if (isAnthropicNative) {
                                addHeader("x-api-key", trimmedKey)
                                addHeader("anthropic-version", ANTHROPIC_VERSION)
                            } else {
                                addHeader("Authorization", "Bearer $trimmedKey")
                            }
                        } else if (isAnthropicNative) {
                            addHeader("anthropic-version", ANTHROPIC_VERSION)
                        }
                        if (isPerplexity) {
                            addHeader("X-Pplx-Integration", "myplayer")
                        }
                    }
                    .addHeader("Content-Type", "application/json")
                    .addHeader("HTTP-Referer", "https://github.com/myplayer")
                    .addHeader("X-Title", "MyPlayer")
                    .post(jsonBody.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                val retryDelayMs = httpClient.newCall(request).execute().use { response ->
                    val responseBody = response.body?.string()

                    if (!response.isSuccessful) {
                        if (response.code == 429 || response.code >= 500) {
                            lastError = Exception(extractAiErrorMessage(response.code, response.message, responseBody))
                            return@use parseAiRetryAfterMs(response.header("Retry-After"))
                                ?: (1000L * (currentAttempt + 1))
                        }

                        return@withContext Result.failure(
                            Exception("Translation failed: ${extractAiErrorMessage(response.code, response.message, responseBody)}")
                        )
                    }

                    if (responseBody.isNullOrBlank()) {
                        lastError = Exception("Empty response from AI provider")
                        return@use 1000L * (currentAttempt + 1)
                    }

                    val content = extractChatCompletionText(JSONObject(responseBody))
                    val parsedLines = content?.let { parseLyricsJsonArray(it) }
                    if (!parsedLines.isNullOrEmpty()) {
                        return@withContext Result.success(prepared.restore(parsedLines))
                    }

                    lastError = Exception("Could not parse AI translation response")
                    1000L * (currentAttempt + 1)
                }

                currentAttempt++
                if (currentAttempt < attempts) {
                    delay(retryDelayMs)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastError = e
                currentAttempt++
                if (currentAttempt >= attempts) {
                    return@withContext Result.failure(e)
                }
                delay(1000L * currentAttempt)
            }
        }

        Result.failure(lastError ?: Exception("Max retries exceeded"))
    }
}

private val LYRICS_TAG_LINE_REGEX = Regex("^\\[[^\\]]+\\]$")

internal data class PreparedLyricsInput(
    val originalLines: List<String>,
    val translatableIndices: List<Int>,
    val translatableLines: List<String>,
) {
    /** Merges translated output back at original indices, preserving blank and `[tag]` lines. */
    fun restore(translatedLines: List<String>): List<String> {
        val alignedTranslations = alignLyricsLines(translatedLines, translatableIndices.size)
        val merged = originalLines.toMutableList()
        translatableIndices.forEachIndexed { translatedIdx, originalIdx ->
            merged[originalIdx] = alignedTranslations[translatedIdx]
        }
        return alignLyricsLines(merged, originalLines.size)
    }
}

internal fun prepareLyricsInput(text: String): PreparedLyricsInput {
    val originalLines = text.lines()
    val indices = ArrayList<Int>(originalLines.size)
    val lines = ArrayList<String>(originalLines.size)

    originalLines.forEachIndexed { index, line ->
        val trimmed = line.trim()
        if (trimmed.isNotEmpty() && !LYRICS_TAG_LINE_REGEX.matches(trimmed)) {
            indices.add(index)
            lines.add(line)
        }
    }

    return PreparedLyricsInput(originalLines, indices, lines)
}

internal fun resolveLyricsSystemPrompt(customSystemPrompt: String, lineCount: Int): String =
    customSystemPrompt
        .takeIf { it.isNotBlank() }
        ?.replace("{lineCount}", lineCount.toString())
        ?: DEFAULT_AI_SYSTEM_PROMPT.replace("{lineCount}", lineCount.toString())

internal fun buildLyricsUserPrompt(
    text: String,
    lineCount: Int,
    targetLanguage: String,
    mode: String,
    sourceLanguage: String?,
): String {
    val sourceClause = sourceLanguage?.trim()?.takeIf { it.isNotBlank() }?.let { " from $it" }.orEmpty()
    return when (mode) {
        "Romanized" -> """Romanize/transliterate the following $lineCount lines$sourceClause into simple Latin script using ONLY basic English letters (a-z, A-Z).

CRITICAL REQUIREMENTS:
- Use ONLY simple ASCII characters (a-z, A-Z, 0-9, basic punctuation)
- NO special characters like ā, ī, ū, ñ, ç, etc.
- NO diacritics or accent marks
- If text is already in Latin script, return it UNCHANGED
- For non-Latin scripts (Hindi, Chinese, Japanese, Korean, Cyrillic, etc.), provide simple romanization
- DO NOT translate meaning, only convert script to simple English letters
- Keep all punctuation and formatting
- Preserve line-by-line structure exactly

Examples of correct simple romanization:
- Sanskrit/Hindi "आ" → "aa" (not "ā")
- Japanese "東京" → "toukyou" or "tokyo" (not "tōkyō")
- Korean "서울" → "seoul" (not "sŏul")

Input ($lineCount lines):
$text

Output MUST be a JSON array with EXACTLY $lineCount strings using ONLY simple ASCII characters."""

        "Transcribed" -> """Transcribe/transliterate the following $lineCount lines$sourceClause phonetically into $targetLanguage script.

CRITICAL REQUIREMENTS:
- Convert the SOUND/PRONUNCIATION of the original text into $targetLanguage script
- DO NOT translate the meaning - only represent how the original words SOUND
- Use the native script of $targetLanguage (e.g., Devanagari for Hindi, Hangul for Korean, etc.)
- Preserve the original pronunciation as closely as possible in the target script
- Keep punctuation and formatting
- Preserve line-by-line structure exactly
- If text is already in $targetLanguage script, return it UNCHANGED

Examples:
- Japanese "こんにちは" to Hindi → "कोन्निचिवा" (phonetic, not translation)
- English "Hello" to Hindi → "हेलो" (phonetic)
- Korean "안녕하세요" to Hindi → "अन्न्योंग हासेयो" (phonetic)

Input ($lineCount lines):
$text

Output MUST be a JSON array with EXACTLY $lineCount strings in $targetLanguage script."""

        else -> """Translate the following $lineCount lines$sourceClause to $targetLanguage.

IMPORTANT:
- Provide natural, accurate translation
- Maintain poetic flow and meaning
- Keep punctuation appropriate for target language
- Preserve line-by-line structure exactly
- For song lyrics, prioritize singability

Input ($lineCount lines):
$text

Output MUST be a JSON array with EXACTLY $lineCount strings."""
    }
}

/**
 * Extracts assistant text from either OpenAI-compatible `choices[0].message.content`
 * or Anthropic native `content[].text` responses.
 */
internal fun extractChatCompletionText(jsonResponse: JSONObject): String? {
    val choices = jsonResponse.optJSONArray("choices")
    if (choices != null && choices.length() > 0) {
        val content = choices.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            ?.trim()
        if (!content.isNullOrBlank()) return content
    }

    val contentBlocks = jsonResponse.optJSONArray("content")
    if (contentBlocks != null && contentBlocks.length() > 0) {
        val text = buildString {
            for (i in 0 until contentBlocks.length()) {
                val block = contentBlocks.optJSONObject(i) ?: continue
                if (block.optString("type") == "text" || block.has("text")) {
                    append(block.optString("text"))
                }
            }
        }.trim()
        if (text.isNotEmpty()) return text
    }

    return null
}

/**
 * 4-strategy JSON array parser for LLM lyrics output:
 * 1. Direct `JSONArray` parse
 * 2. Strip markdown code fences and parse `JSONArray`
 * 3. Extract substring between first `[` and last `]` and parse `JSONArray`
 * 4. Manual line-by-line fallback cleanup
 */
internal fun parseLyricsJsonArray(rawContent: String): List<String>? {
    val trimmed = rawContent.trim()
    if (trimmed.isEmpty()) return null

    // Strategy 1: Direct JSON array parse
    parseJsonStringArray(trimmed)?.let { return it }

    // Strategy 2: Strip markdown code fences (```json ... ``` or ``` ... ```)
    val unfenced = trimmed
        .replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s*```$"), "")
        .replace("```json", "", ignoreCase = true)
        .replace("```", "")
        .trim()
    parseJsonStringArray(unfenced)?.let { return it }

    // Strategy 3: Extract between first '[' and last ']'
    val startIdx = unfenced.indexOf('[')
    val endIdx = unfenced.lastIndexOf(']')
    if (startIdx != -1 && endIdx > startIdx) {
        parseJsonStringArray(unfenced.substring(startIdx, endIdx + 1))?.let { return it }
    }

    // Strategy 4: Manual line-by-line fallback
    val fallback = unfenced.lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() && it != "[" && it != "]" }
        .map { line ->
            line.removeSuffix(",")
                .trim()
                .removeSurrounding("\"")
                .removeSurrounding("'")
                .replace("\\\"", "\"")
        }
    return fallback.takeIf { it.isNotEmpty() }
}

private fun parseJsonStringArray(candidate: String): List<String>? = runCatching {
    val jsonArray = JSONArray(candidate)
    (0 until jsonArray.length()).map { i ->
        if (jsonArray.isNull(i)) "" else jsonArray.optString(i, "")
    }
}.getOrNull()

internal fun alignLyricsLines(lines: List<String>, expectedCount: Int): List<String> =
    when {
        expectedCount <= 0 -> emptyList()
        lines.size == expectedCount -> lines
        lines.size > expectedCount -> lines.take(expectedCount)
        else -> buildList(expectedCount) {
            addAll(lines)
            while (size < expectedCount) add("")
        }
    }

internal fun extractAiErrorMessage(code: Int, message: String, body: String?): String {
    if (!body.isNullOrBlank()) {
        val parsed = runCatching {
            val json = JSONObject(body)
            json.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: json.optString("message").takeIf { it.isNotBlank() }
                ?: json.optString("detail").takeIf { it.isNotBlank() }
        }.getOrNull()
        if (!parsed.isNullOrBlank()) return parsed
    }
    return "HTTP $code: $message"
}

internal fun parseAiRetryAfterMs(headerValue: String?): Long? {
    val seconds = headerValue?.trim()?.toLongOrNull() ?: return null
    return seconds.coerceIn(1L, 10L) * 1000L
}
