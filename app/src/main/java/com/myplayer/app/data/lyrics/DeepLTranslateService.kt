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
import java.util.concurrent.TimeUnit

/**
 * DeepL lyrics translation service backed by OkHttp and `org.json`.
 *
 * Automatically routes `:fx` keys to `api-free.deepl.com` and Pro keys to `api.deepl.com`,
 * preserves blank and standalone `[tag]` lines in place, retries 5xx and 429 responses,
 * and guarantees the returned list matches the input line count.
 */
object DeepLTranslateService {
    private const val FREE_ENDPOINT = "https://api-free.deepl.com/v2/translate"
    private const val PRO_ENDPOINT = "https://api.deepl.com/v2/translate"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val SUPPORTED_FORMALITIES = setOf("default", "more", "less", "prefer_more", "prefer_less")
    private val TAG_LINE_REGEX = Regex("^\\[[^\\]]+\\]$")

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
        formality: String = "default",
        maxRetries: Int = 3,
        httpClient: OkHttpClient = defaultClient,
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        if (text.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Input text is empty"))
        }

        val trimmedKey = apiKey.trim()
        if (trimmedKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("DeepL API key is empty"))
        }

        val originalLines = text.lines()
        val translatableIndices = ArrayList<Int>(originalLines.size)
        val translatableLines = ArrayList<String>(originalLines.size)

        originalLines.forEachIndexed { index, line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty() && !TAG_LINE_REGEX.matches(trimmed)) {
                translatableIndices.add(index)
                translatableLines.add(line)
            }
        }

        if (translatableLines.isEmpty()) {
            return@withContext Result.success(originalLines)
        }

        val deeplLangCode = mapTargetLanguage(targetLanguage)
        val normalizedFormality = formality.trim().lowercase()
        val useFormality = normalizedFormality in SUPPORTED_FORMALITIES && normalizedFormality != "default"
        val endpoint = if (trimmedKey.endsWith(":fx", ignoreCase = true)) FREE_ENDPOINT else PRO_ENDPOINT
        val attempts = maxRetries.coerceAtLeast(1)

        var lastError: Throwable? = null
        var currentAttempt = 0

        while (currentAttempt < attempts) {
            try {
                val jsonBody = JSONObject().apply {
                    put("text", JSONArray().apply {
                        translatableLines.forEach { put(it) }
                    })
                    put("target_lang", deeplLangCode)
                    if (useFormality) {
                        put("formality", normalizedFormality)
                    }
                    put("preserve_formatting", true)
                }

                val request = Request.Builder()
                    .url(endpoint)
                    .addHeader("Authorization", "DeepL-Auth-Key $trimmedKey")
                    .addHeader("Content-Type", "application/json")
                    .post(jsonBody.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                val retryDelayMs = httpClient.newCall(request).execute().use { response ->
                    val responseBody = response.body?.string()

                    if (!response.isSuccessful) {
                        if (response.code == 429 || response.code >= 500) {
                            lastError = Exception(extractErrorMessage(response.code, response.message, responseBody))
                            return@use parseRetryAfterMs(response.header("Retry-After"))
                                ?: (1000L * (currentAttempt + 1))
                        }

                        return@withContext Result.failure(
                            Exception("Translation failed: ${extractErrorMessage(response.code, response.message, responseBody)}")
                        )
                    }

                    if (responseBody.isNullOrBlank()) {
                        lastError = Exception("Empty response from DeepL")
                        return@use 1000L * (currentAttempt + 1)
                    }

                    val jsonResponse = JSONObject(responseBody)
                    val translations = jsonResponse.optJSONArray("translations")
                        ?: run {
                            lastError = Exception("Missing translations array in DeepL response")
                            return@use 1000L * (currentAttempt + 1)
                        }

                    val translatedLines = (0 until translations.length()).map { i ->
                        translations.optJSONObject(i)?.optString("text", "") ?: ""
                    }

                    val aligned = restorePreservedLines(
                        originalLines = originalLines,
                        translatableIndices = translatableIndices,
                        translatedLines = translatedLines,
                    )
                    return@withContext Result.success(aligned)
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

    private fun mapTargetLanguage(targetLanguage: String): String {
        val normalized = targetLanguage.trim().lowercase()
        return when (normalized) {
            "zh", "zh-cn", "zh-hans" -> "ZH"
            "zh-tw", "zh-hant" -> "ZH-HANT"
            "en", "en-us" -> "EN-US"
            "en-gb" -> "EN-GB"
            "pt", "pt-pt" -> "PT-PT"
            "pt-br" -> "PT-BR"
            else -> normalized.uppercase().take(2)
        }
    }

    private fun restorePreservedLines(
        originalLines: List<String>,
        translatableIndices: List<Int>,
        translatedLines: List<String>,
    ): List<String> {
        val alignedTranslations = alignLines(translatedLines, translatableIndices.size)
        val merged = originalLines.toMutableList()
        translatableIndices.forEachIndexed { translatedIdx, originalIdx ->
            merged[originalIdx] = alignedTranslations[translatedIdx]
        }
        return alignLines(merged, originalLines.size)
    }

    private fun alignLines(lines: List<String>, expectedCount: Int): List<String> =
        when {
            expectedCount <= 0 -> emptyList()
            lines.size == expectedCount -> lines
            lines.size > expectedCount -> lines.take(expectedCount)
            else -> buildList(expectedCount) {
                addAll(lines)
                while (size < expectedCount) add("")
            }
        }

    private fun extractErrorMessage(code: Int, message: String, body: String?): String {
        if (!body.isNullOrBlank()) {
            val parsed = runCatching {
                val json = JSONObject(body)
                json.optString("message").takeIf { it.isNotBlank() }
                    ?: json.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: json.optString("detail").takeIf { it.isNotBlank() }
            }.getOrNull()
            if (!parsed.isNullOrBlank()) return parsed
        }
        return "HTTP $code: $message"
    }

    private fun parseRetryAfterMs(headerValue: String?): Long? {
        val seconds = headerValue?.trim()?.toLongOrNull() ?: return null
        return seconds.coerceIn(1L, 10L) * 1000L
    }
}
