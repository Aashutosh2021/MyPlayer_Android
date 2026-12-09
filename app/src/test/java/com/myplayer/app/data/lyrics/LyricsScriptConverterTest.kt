package com.myplayer.app.data.lyrics

import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicInteger

class LyricsScriptConverterTest {

    private fun fakeClient(handler: (host: String, queryText: String, sl: String) -> Pair<Int, String>): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val url = chain.request().url
                val q = URLDecoder.decode(url.queryParameter("q") ?: url.queryParameter("text") ?: "", "UTF-8")
                val sl = url.queryParameter("sl").orEmpty()
                val (code, body) = handler(url.host, q, sl)
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code == 200) "OK" else "ERR")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()
    }

    private fun translatePayload(translatedText: String, detectedLang: String): String {
        val seg = JSONArray().apply { put(translatedText) }
        val segs = JSONArray().apply { put(seg) }
        return JSONArray().apply {
            put(segs)
            put(JSONArray())
            put(detectedLang)
        }.toString()
    }

    @Test
    fun englishTranslation_preservesTagsAndBlanks_andBatchesLines() = runBlocking {
        val translateCalls = AtomicInteger(0)
        val converter = LyricsScriptConverter(fakeClient { _, q, _ ->
            translateCalls.incrementAndGet()
            val mapped = q.lines().joinToString("\n") { line ->
                when (line) {
                    "तुम ही हो" -> "You are the only one"
                    "मेरा दिल" -> "My heart"
                    else -> line
                }
            }
            200 to translatePayload(mapped, "hi")
        })

        val input = listOf("[Chorus]", "तुम ही हो", "", "(Instrumental)", "मेरा दिल")
        val out = converter.convert(input, DetectedScript.DEVANAGARI, LyricsScript.ENGLISH)

        assertEquals(listOf("[Chorus]", "You are the only one", "", "(Instrumental)", "My heart"), out)
        assertEquals(1, translateCalls.get())
    }

    @Test
    fun englishTranslation_hinglishConvertsViaDevanagariFirst() = runBlocking {
        val converter = LyricsScriptConverter(fakeClient { host, q, sl ->
            if (host == "inputtools.google.com") {
                200 to """["SUCCESS",[["$q",["तुम ही हो"]]]]"""
            } else {
                val out = if (sl == "hi" && q == "तुम ही हो") "You are the one" else q
                200 to translatePayload(out, "hi")
            }
        })

        val out = converter.convert(listOf("tum hi ho"), DetectedScript.HINGLISH, LyricsScript.ENGLISH)
        assertEquals(listOf("You are the one"), out)
    }

    @Test
    fun englishTranslation_batchLineCountMismatchFallsBackPerLine() = runBlocking {
        val converter = LyricsScriptConverter(fakeClient { _, q, _ ->
            if ('\n' in q) {
                // Simulate mismatched line count in batch response
                200 to translatePayload("Merged single line", "ko")
            } else {
                val mapped = when (q) {
                    "사랑해" -> "I love you"
                    "보고 싶어" -> "I miss you"
                    else -> q
                }
                200 to translatePayload(mapped, "ko")
            }
        })

        val out = converter.convert(listOf("사랑해", "보고 싶어"), DetectedScript.OTHER_NON_LATIN, LyricsScript.ENGLISH)
        assertEquals(listOf("I love you", "I miss you"), out)
    }

    @Test
    fun englishTranslation_translatesNonEnglishLatin_andPreservesTrueEnglish() = runBlocking {
        val converter = LyricsScriptConverter(fakeClient { _, q, _ ->
            if (q == "Quiero respirar") {
                200 to translatePayload("I want to breathe", "es")
            } else {
                200 to translatePayload("Reworded english text", "en")
            }
        })

        assertEquals(
            listOf("I want to breathe"),
            converter.convert(listOf("Quiero respirar"), DetectedScript.ENGLISH, LyricsScript.ENGLISH)
        )
        assertEquals(
            listOf("Hello darkness my old friend"),
            converter.convert(listOf("Hello darkness my old friend"), DetectedScript.ENGLISH, LyricsScript.ENGLISH)
        )
    }

    @Test
    fun englishTranslation_offlineFailureIsNotCached_andRetriesCleanly() = runBlocking {
        var fail = true
        val converter = LyricsScriptConverter(fakeClient { _, q, _ ->
            if (fail) 503 to "" else 200 to translatePayload("Thank you", "ja")
        })

        assertEquals(listOf("ありがとう"), converter.convert(listOf("ありがとう"), DetectedScript.OTHER_NON_LATIN, LyricsScript.ENGLISH))
        fail = false
        assertEquals(listOf("Thank you"), converter.convert(listOf("ありがとう"), DetectedScript.OTHER_NON_LATIN, LyricsScript.ENGLISH))
    }
}
