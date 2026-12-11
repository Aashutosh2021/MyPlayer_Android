package com.myplayer.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Loads, downscales (<=320px), and caches widget artwork into software ARGB_8888 bitmaps
 * so RemoteViews never hits binder size limits or hardware bitmap serialization crashes.
 */
object MyPlayerWidgetArtworkLoader {
    private const val MAX_WIDGET_ART_PX = 320
    private const val RAW_ART_PX = 256
    private const val FAILURE_COOLDOWN_MS = 30_000L
    private const val FETCH_TIMEOUT_MS = 3_500L

    private val cache = object : LruCache<String, Bitmap>(12) {}
    private val rawCache = object : LruCache<String, Bitmap>(8) {}
    private val failedTimestamps = ConcurrentHashMap<String, Long>()

    fun getCachedRaw(artUri: String?): Bitmap? {
        val clean = artUri?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return rawCache.get(clean)?.takeUnless { it.isRecycled }
    }

    suspend fun loadRaw(context: Context, artUri: String?): Bitmap? {
        val clean = artUri?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        rawCache.get(clean)?.takeUnless { it.isRecycled }?.let { return it }

        val failKey = "raw|$clean"
        val now = System.currentTimeMillis()
        val lastFail = failedTimestamps[failKey]
        if (lastFail != null && now - lastFail < FAILURE_COOLDOWN_MS) {
            return null
        }

        val dataModel: Any = when {
            clean.startsWith("/") -> File(clean)
            clean.startsWith("file://") || clean.startsWith("content://") -> Uri.parse(clean)
            else -> clean
        }

        val app = context.applicationContext
        val result = withTimeoutOrNull(FETCH_TIMEOUT_MS) {
            runCatching {
                val request = ImageRequest.Builder(app)
                    .data(dataModel)
                    .size(RAW_ART_PX, RAW_ART_PX)
                    .allowHardware(false)
                    .bitmapConfig(Bitmap.Config.ARGB_8888)
                    .build()
                app.imageLoader.execute(request)
            }.getOrNull()
        }

        val rawBitmap = (result as? SuccessResult)?.drawable?.toBitmap(
            width = RAW_ART_PX,
            height = RAW_ART_PX,
            config = Bitmap.Config.ARGB_8888
        )
        if (rawBitmap == null) {
            failedTimestamps[failKey] = now
            return null
        }

        failedTimestamps.remove(failKey)
        rawCache.put(clean, rawBitmap)
        return rawBitmap
    }

    fun getCached(
        artUri: String?,
        widthPx: Int,
        radiusPx: Float,
        heightPx: Int = widthPx
    ): Bitmap? {
        val clean = artUri?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val targetW = widthPx.coerceIn(64, MAX_WIDGET_ART_PX)
        val targetH = heightPx.coerceIn(64, MAX_WIDGET_ART_PX)
        return cache.get(cacheKey(clean, targetW, targetH, radiusPx))
    }

    suspend fun loadRounded(
        context: Context,
        artUri: String?,
        widthPx: Int,
        radiusPx: Float,
        heightPx: Int = widthPx
    ): Bitmap? {
        val clean = artUri?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val targetW = widthPx.coerceIn(64, MAX_WIDGET_ART_PX)
        val targetH = heightPx.coerceIn(64, MAX_WIDGET_ART_PX)
        val key = cacheKey(clean, targetW, targetH, radiusPx)
        cache.get(key)?.let { return it }

        val rawBitmap = loadRaw(context, clean) ?: return null
        val rounded = cropAndRound(rawBitmap, targetW, targetH, radiusPx)
        cache.put(key, rounded)
        return rounded
    }

    private fun cropAndRound(
        source: Bitmap,
        targetW: Int,
        targetH: Int,
        radiusPx: Float
    ): Bitmap {
        val safeSrc = if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }
        val output = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val shader = BitmapShader(safeSrc, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)

        val srcW = safeSrc.width.toFloat().coerceAtLeast(1f)
        val srcH = safeSrc.height.toFloat().coerceAtLeast(1f)
        val scale = maxOf(targetW / srcW, targetH / srcH)
        val dx = (targetW - srcW * scale) * 0.5f
        val dy = (targetH - srcH * scale) * 0.5f
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }
        shader.setLocalMatrix(matrix)
        paint.shader = shader

        val rect = RectF(0f, 0f, targetW.toFloat(), targetH.toFloat())
        canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
        return output
    }

    private fun cacheKey(uri: String, widthPx: Int, heightPx: Int, radiusPx: Float): String {
        return "$uri|$widthPx|$heightPx|${radiusPx.toInt()}"
    }
}
