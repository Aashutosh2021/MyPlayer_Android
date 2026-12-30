package com.myplayer.app.playback

import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import java.io.InterruptedIOException

/**
 * OpenTune RenewingDataSource adapted for MyPlayer's NineSecondChunkDataSource pipeline:
 * 1. Handles HTTP 429 (Too Many Requests) by honoring Retry-After or exponential backoff.
 * 2. Handles HTTP 403 / 410 expired stream URLs by invoking [renewStreamUrl]
 *    synchronously to swap in a fresh signed URL at the exact byte offset.
 */
@OptIn(UnstableApi::class)
class RenewingDataSource(
    private val upstream: DataSource,
    private val renewStreamUrl: (failedUrl: String) -> String?,
    private val isPatientHost: (url: String) -> Boolean = { true }
) : DataSource {

    companion object {
        private const val TAG = "RenewingDataSource"
        private const val BUSY_TRIES = 2
        private const val BUSY_WAIT_MS = 1_500L
        private const val BUSY_WAIT_CAP_MS = 8_000L
    }

    @Volatile private var activeUri: Uri? = null
    @Volatile private var currentDataSpec: DataSpec? = null
    @Volatile private var bytesReadInCurrentOpen: Long = 0L
    @Volatile private var midStreamRenewAttempts: Int = 0
    @Volatile private var sameUrlReadAttempts: Int = 0

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        currentDataSpec = dataSpec
        bytesReadInCurrentOpen = 0L
        midStreamRenewAttempts = 0
        sameUrlReadAttempts = 0
        var waits = 0
        var staleSocketRetries = 0
        while (true) {
            try {
                activeUri = dataSpec.uri
                return upstream.open(dataSpec)
            } catch (e: HttpDataSource.HttpDataSourceException) {
                if (e is HttpDataSource.CleartextNotPermittedException || e.cause is InterruptedIOException) {
                    throw e
                }
                val url = dataSpec.uri.toString()
                val invalidCode = (e as? HttpDataSource.InvalidResponseCodeException)?.responseCode

                // When resuming a paused stream after screen-off/Doze, Android may have silently
                // closed the idle TCP socket (invalidCode == null). Reopen once cleanly before failing.
                if (invalidCode == null && staleSocketRetries < 1) {
                    staleSocketRetries++
                    Log.w(TAG, "Stale/dropped network socket on ${url.take(60)}... Retrying open cleanly")
                    runCatching { upstream.close() }
                    try {
                        Thread.sleep(250L)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw e
                    }
                    continue
                }

                if (invalidCode == 429) {
                    val retryAfterHeader = (e as HttpDataSource.InvalidResponseCodeException)
                        .headerFields.entries
                        .firstOrNull { it.key.equals("Retry-After", ignoreCase = true) }
                        ?.value?.firstOrNull()?.trim()?.toLongOrNull()?.times(1_000L)
                    val waitMs = retryAfterHeader ?: (BUSY_WAIT_MS shl waits)
                    if (waits < BUSY_TRIES && waitMs <= BUSY_WAIT_CAP_MS && isPatientHost(url)) {
                        runCatching { upstream.close() }
                        try {
                            Thread.sleep(waitMs)
                        } catch (_: InterruptedException) {
                            Thread.currentThread().interrupt()
                            throw e
                        }
                        waits++
                        continue
                    }
                }

                if (invalidCode != 403 && invalidCode != 410 && invalidCode != 429) {
                    throw e
                }

                Log.w(TAG, "Stream HTTP $invalidCode on ${url.take(60)}... Attempting instant URL renewal")
                val freshUrl = renewStreamUrl(url) ?: throw e
                runCatching { upstream.close() }
                val freshUri = Uri.parse(freshUrl)
                activeUri = freshUri
                val renewedSpec = dataSpec.buildUpon().setUri(freshUri).build()
                return upstream.open(renewedSpec)
            }
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        try {
            val read = upstream.read(buffer, offset, length)
            if (read > 0) {
                bytesReadInCurrentOpen += read
                sameUrlReadAttempts = 0
            }
            return read
        } catch (e: java.io.IOException) {
            if (e is HttpDataSource.CleartextNotPermittedException ||
                e is InterruptedIOException ||
                e.cause is InterruptedIOException
            ) {
                throw e
            }
            val spec = currentDataSpec ?: throw e
            if (midStreamRenewAttempts >= 3) throw e
            val resumePosition = spec.position + bytesReadInCurrentOpen
            val originalUri = activeUri ?: spec.uri
            val url = originalUri.toString()
            val remainingLength = if (spec.length != androidx.media3.common.C.LENGTH_UNSET.toLong()) {
                (spec.length - bytesReadInCurrentOpen).coerceAtLeast(0L)
            } else {
                androidx.media3.common.C.LENGTH_UNSET.toLong()
            }

            // First attempt: reopen the SAME activeUri at resumePosition without excluding clients or renewing URL.
            var shouldRenew = (e as? HttpDataSource.InvalidResponseCodeException)?.responseCode in setOf(403, 410)
            if (!shouldRenew && sameUrlReadAttempts < 1) {
                sameUrlReadAttempts++
                Log.w(TAG, "Mid-stream read drop at byte $resumePosition. Reopening same URL first...")
                runCatching { upstream.close() }
                val sameUrlSpec = spec.buildUpon()
                    .setUri(originalUri)
                    .setPosition(resumePosition)
                    .setLength(remainingLength)
                    .build()
                try {
                    upstream.open(sameUrlSpec)
                    val retryRead = upstream.read(buffer, offset, length)
                    if (retryRead > 0) {
                        bytesReadInCurrentOpen += retryRead
                    }
                    return retryRead
                } catch (reopenError: java.io.IOException) {
                    if (reopenError is HttpDataSource.CleartextNotPermittedException ||
                        reopenError is InterruptedIOException ||
                        reopenError.cause is InterruptedIOException
                    ) {
                        throw reopenError
                    }
                    Log.w(TAG, "Same-URL reopen failed at byte $resumePosition (${reopenError.message}); escalating to URL renewal")
                    shouldRenew = true
                }
            }

            midStreamRenewAttempts++
            Log.w(TAG, "Mid-stream read drop at byte $resumePosition (renewal attempt $midStreamRenewAttempts). Renewing URL...")
            runCatching { upstream.close() }
            val freshUrl = runCatching { renewStreamUrl(url) }.getOrNull()
            if (freshUrl.isNullOrBlank()) {
                throw e
            }
            if (com.myplayer.app.data.preferences.StudioRuntimeBridge.hasStreamItagChanged(url, freshUrl)) {
                Log.w(TAG, "Renewed stream itag changed mid-stream; aborting byte splice for clean MediaItem switch")
                throw HttpDataSource.InvalidResponseCodeException(
                    403,
                    "Stream itag changed during renewal",
                    null,
                    emptyMap(),
                    spec,
                    ByteArray(0)
                )
            }
            val targetUri = Uri.parse(freshUrl)
            activeUri = targetUri
            sameUrlReadAttempts = 0
            val resumedSpec = spec.buildUpon()
                .setUri(targetUri)
                .setPosition(resumePosition)
                .setLength(remainingLength)
                .build()
            upstream.open(resumedSpec)
            val retryRead = upstream.read(buffer, offset, length)
            if (retryRead > 0) {
                bytesReadInCurrentOpen += retryRead
            }
            return retryRead
        }
    }

    override fun getUri(): Uri? = activeUri ?: upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() = upstream.close()

    class Factory(
        private val upstreamFactory: DataSource.Factory,
        private val renewStreamUrl: (failedUrl: String) -> String?
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource {
            return RenewingDataSource(upstreamFactory.createDataSource(), renewStreamUrl)
        }
    }
}