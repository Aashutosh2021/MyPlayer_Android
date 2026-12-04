package com.myplayer.app.data.online

import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException

class NewPipeDownloader(private val client: OkHttpClient) : Downloader() {
    companion object {
        private const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }

    override fun execute(request: Request): Response {
        val builder = okhttp3.Request.Builder()
            .url(request.url())

        var hasUserAgent = false
        var hasAcceptLang = false
        request.headers().forEach { (key, values) ->
            if (key.equals("User-Agent", ignoreCase = true)) hasUserAgent = true
            if (key.equals("Accept-Language", ignoreCase = true)) hasAcceptLang = true
            values.forEach { value ->
                builder.addHeader(key, value)
            }
        }
        if (!hasUserAgent) {
            builder.header("User-Agent", DEFAULT_USER_AGENT)
        }
        if (!hasAcceptLang) {
            builder.header("Accept-Language", "en-US,en;q=0.9")
        }

        when (request.httpMethod()) {
            "GET" -> builder.get()
            "POST" -> builder.post(request.dataToSend()?.toRequestBody() ?: "".toRequestBody())
            "PUT" -> builder.put(request.dataToSend()?.toRequestBody() ?: "".toRequestBody())
            "DELETE" -> builder.delete(request.dataToSend()?.toRequestBody())
            "HEAD" -> builder.head()
            "OPTIONS" -> builder.method("OPTIONS", null)
            "TRACE" -> builder.method("TRACE", null)
            "PATCH" -> builder.patch(request.dataToSend()?.toRequestBody() ?: "".toRequestBody())
        }

        return client.newCall(builder.build()).execute().use { okResponse ->
            if (okResponse.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", request.url())
            }
            val headers = mutableMapOf<String, List<String>>()
            okResponse.headers.names().forEach { name ->
                headers[name] = okResponse.headers.values(name)
            }

            Response(
                okResponse.code,
                okResponse.message,
                headers,
                okResponse.body?.string() ?: "",
                okResponse.request.url.toString()
            )
        }
    }
}