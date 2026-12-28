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
 * Mistral AI lyrics translation, romanization, and transcription service
 * backed by OkHttp and `org.json`.
 *
 * Uses `https://api.mistral.ai/v1/chat/completions`, supports `Literal`, `Romanized`,
 * and `Transcribed` modes plus custom system prompts (`{lineCount}` placeholder),
 * parses responses via a 4-strategy JSON array parser, preserves blank and `[tag]` lines,
 * retries 5xx/429 responses, and guarantees line-count alignment.
 */
object MistralTranslateService {
    const val DEFAULT_BASE_URL = "https://api.mistral.ai/v1/chat/completions"
    const val DEFAULT_MODEL = "mistral-small-latest"

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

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

        val lineCount = prepared.translatableLines.size
        val payloadText = prepared.translatableLines.joinToString("\n")
        val resolvedModel = model.trim().ifBlank { DEFAULT_MODEL }
        val systemPrompt = resolveLyricsSystemPrompt(customSystemPrompt, lineCount)
        val userPrompt = buildLyricsUserPrompt(
            text = payloadText,
            lineCount = lineCount,
            targetLanguage = targetLanguage,
            mode = mode,
            sourceLanguage = sourceLanguage,
        )

        val messages = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", systemPrompt)
            })
            put(JSONObject().apply {
                put("role", "user")
                put("content", userPrompt)
            })
        }

        val jsonBody = JSONObject().apply {
            put("model", resolvedModel)
            put("messages", messages)
            put("temperature", 0.3)
            put("max_tokens", (lineCount * 100).coerceIn(256, 8192))
        }

        val attempts = maxRetries.coerceAtLeast(1)
        var lastError: Throwable? = null
        var currentAttempt = 0

        while (currentAttempt < attempts) {
            try {
                val request = Request.Builder()
                    .url(DEFAULT_BASE_URL)
                    .apply {
                        val trimmedKey = apiKey.trim()
                        if (trimmedKey.isNotBlank()) {
                            addHeader("Authorization", "Bearer $trimmedKey")
                        }
                    }
                    .addHeader("Content-Type", "application/json")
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
                        lastError = Exception("Empty response from Mistral")
                        return@use 1000L * (currentAttempt + 1)
                    }

                    val content = extractChatCompletionText(JSONObject(responseBody))
                    val parsedLines = content?.let { parseLyricsJsonArray(it) }
                    if (!parsedLines.isNullOrEmpty()) {
                        return@withContext Result.success(prepared.restore(parsedLines))
                    }

                    lastError = Exception("Could not parse Mistral translation response")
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
