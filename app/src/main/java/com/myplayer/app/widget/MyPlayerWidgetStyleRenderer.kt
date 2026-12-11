package com.myplayer.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Renders album-art-adaptive widget visuals matching the modern frosted-art,
 * dynamic-accent circular control & progress ring design across all 3 MyPlayer widgets.
 *
 * All generated bitmaps are software ARGB_8888 and strictly size-bounded to stay well under
 * RemoteViews Binder transaction limits.
 */
object MyPlayerWidgetStyleRenderer {

    const val DEFAULT_ACCENT_COLOR: Int = 0xFF8ED1B2.toInt()
    const val ICON_ON_ACCENT_COLOR: Int = 0xFF0E1916.toInt()
    const val DEFAULT_BG_TOP: Int = 0xFF1A3A34.toInt()
    const val DEFAULT_BG_BOTTOM: Int = 0xFF0B1715.toInt()

    enum class TransportIcon {
        PLAY, PAUSE, PREV, NEXT
    }

    /**
     * Extracts a vibrant, high-contrast pastel-bright accent color from the artwork bitmap
     * (similar to Material/Palette lightVibrant), guaranteed legible on dark scrimmed artwork
     * and crisp behind dark charcoal transport icons.
     */
    fun extractAccentColor(source: Bitmap?): Int {
        if (source == null || source.isRecycled) return DEFAULT_ACCENT_COLOR
        val sample = runCatching { Bitmap.createScaledBitmap(source, 24, 24, true) }.getOrNull()
            ?: return DEFAULT_ACCENT_COLOR
        return try {
            val bins = FloatArray(36)
            val satSum = FloatArray(36)
            val valSum = FloatArray(36)
            val count = IntArray(36)
            val hsv = FloatArray(3)
            val pixels = IntArray(24 * 24)
            sample.getPixels(pixels, 0, 24, 0, 0, 24, 24)

            for (px in pixels) {
                if (Color.alpha(px) < 128) continue
                Color.colorToHSV(px, hsv)
                val s = hsv[1]
                val v = hsv[2]
                if (v < 0.14f || s < 0.12f) continue
                val bin = ((hsv[0] / 10f).toInt()).coerceIn(0, 35)
                val weight = (s * s) * (0.4f + 0.6f * v)
                bins[bin] += weight
                satSum[bin] += s * weight
                valSum[bin] += v * weight
                count[bin]++
            }

            var bestBin = -1
            var bestScore = 0f
            for (i in 0 until 36) {
                if (bins[i] > bestScore) {
                    bestScore = bins[i]
                    bestBin = i
                }
            }

            if (bestBin < 0 || count[bestBin] == 0) {
                DEFAULT_ACCENT_COLOR
            } else {
                val hue = bestBin * 10f + 5f
                val avgSat = (satSum[bestBin] / bestScore).coerceIn(0.38f, 0.78f)
                val targetVal = (valSum[bestBin] / bestScore).coerceIn(0.80f, 0.94f)
                Color.HSVToColor(floatArrayOf(hue, avgSat, targetVal))
            }
        } catch (_: Throwable) {
            DEFAULT_ACCENT_COLOR
        } finally {
            if (sample !== source) sample.recycle()
        }
    }

    /**
     * Renders a full-bleed rounded-corner card background from album art with optional
     * multi-step soft blur and a smooth dark hue-tinted scrim for high text contrast.
     *
     * @param blurLevel 0 = crisp, 1 = soft background (2x2 & 4x1), 2 = dreamy bokeh blur (4x2 wide)
     */
    fun renderCardBackground(
        source: Bitmap?,
        widthPx: Int,
        heightPx: Int,
        cornerRadiusPx: Float,
        accentColor: Int,
        blurLevel: Int
    ): Bitmap {
        val w = widthPx.coerceIn(96, 360)
        val h = heightPx.coerceIn(64, 360)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())

        val clipPath = Path().apply {
            addRoundRect(rect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

        val darkTintTop = blendDarkTint(accentColor, 0.24f)
        val darkTintBottom = blendDarkTint(accentColor, 0.12f)

        if (source != null && !source.isRecycled) {
            val baseArt = if (blurLevel > 0) {
                fastSoftBlur(source, w, h, blurLevel)
            } else {
                centerCropBitmap(source, w, h)
            }
            val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(baseArt, 0f, 0f, artPaint)
            if (baseArt !== source) baseArt.recycle()

            val scrimTopAlpha = if (blurLevel >= 2) 0x8C else 0x7A
            val scrimMidAlpha = if (blurLevel >= 2) 0x9C else 0x86
            val scrimBotAlpha = if (blurLevel >= 2) 0xB8 else 0xA8
            val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    intArrayOf(
                        setAlpha(darkTintTop, scrimTopAlpha),
                        setAlpha(darkTintBottom, scrimMidAlpha),
                        setAlpha(0xFF060A09.toInt(), scrimBotAlpha)
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(rect, scrimPaint)
        } else {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    DEFAULT_BG_TOP,
                    DEFAULT_BG_BOTTOM,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(rect, bgPaint)
        }

        // Subtle glass rim highlight around the rounded card edge
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = setAlpha(accentColor, 0x26)
        }
        canvas.drawRoundRect(
            RectF(0.75f, 0.75f, w - 0.75f, h - 0.75f),
            cornerRadiusPx,
            cornerRadiusPx,
            borderPaint
        )

        canvas.restore()
        return out
    }

    /**
     * Renders the 4x2 Wide widget's circular album art framed by an accent-colored
     * circular progress ring starting at 12 o'clock.
     */
    fun renderCircularArtWithProgress(
        source: Bitmap?,
        sizePx: Int,
        progressFraction: Float,
        accentColor: Int
    ): Bitmap {
        val size = sizePx.coerceIn(72, 240)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cx = size * 0.5f
        val cy = size * 0.5f
        val strokeW = (size * 0.055f).coerceIn(4f, 11f)
        val ringRadius = (size * 0.5f) - strokeW * 0.5f - 1.5f
        val ringRect = RectF(
            cx - ringRadius,
            cy - ringRadius,
            cx + ringRadius,
            cy + ringRadius
        )

        // Background track ring
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            color = 0x55FFFFFF
        }
        canvas.drawOval(ringRect, trackPaint)

        // Active progress arc (12 o'clock clockwise)
        val clamped = progressFraction.coerceIn(0f, 1f)
        val sweep = if (clamped > 0f) (clamped * 360f).coerceAtLeast(10f) else 0f
        if (sweep > 0f) {
            val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeW
                strokeCap = Paint.Cap.ROUND
                color = accentColor
            }
            canvas.drawArc(ringRect, -90f, sweep, false, arcPaint)
        }

        // Inner circular album art with a crisp dark gap between ring and art
        val artGap = strokeW * 0.85f
        val artRadius = (ringRadius - artGap).coerceAtLeast(16f)
        if (source != null && !source.isRecycled) {
            val safeSrc = if (source.config == Bitmap.Config.ARGB_8888) {
                source
            } else {
                source.copy(Bitmap.Config.ARGB_8888, false)
            }
            val diameter = artRadius * 2f
            val scale = maxOf(diameter / safeSrc.width.coerceAtLeast(1), diameter / safeSrc.height.coerceAtLeast(1))
            val dx = cx - (safeSrc.width * scale) * 0.5f
            val dy = cy - (safeSrc.height * scale) * 0.5f
            val shader = BitmapShader(safeSrc, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply {
                    setScale(scale, scale)
                    postTranslate(dx, dy)
                })
            }
            val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                this.shader = shader
            }
            canvas.drawCircle(cx, cy, artRadius, artPaint)
        } else {
            val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = blendDarkTint(accentColor, 0.28f)
            }
            canvas.drawCircle(cx, cy, artRadius, discPaint)
            drawMusicNoteGlyph(canvas, cx, cy, artRadius * 0.45f, setAlpha(accentColor, 0xCC))
        }

        return out
    }

    /**
     * Renders a solid accent circular transport button with crisp dark glyph inside,
     * and an optional outer circular progress ring (used on the 2x2 Square Play/Pause button).
     */
    fun renderCircleTransportButton(
        sizePx: Int,
        accentColor: Int,
        icon: TransportIcon,
        progressRingFraction: Float? = null
    ): Bitmap {
        val size = sizePx.coerceIn(48, 180)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cx = size * 0.5f
        val cy = size * 0.5f

        val circleRadius: Float
        if (progressRingFraction != null) {
            val ringStroke = (size * 0.075f).coerceIn(3.5f, 8f)
            val ringR = (size * 0.5f) - ringStroke * 0.5f - 1f
            val ringRect = RectF(cx - ringR, cy - ringR, cx + ringR, cy + ringR)

            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = ringStroke
                color = setAlpha(accentColor, 0x45)
            }
            canvas.drawOval(ringRect, trackPaint)

            val clamped = progressRingFraction.coerceIn(0f, 1f)
            val sweep = if (clamped > 0f) (clamped * 360f).coerceAtLeast(14f) else 0f
            if (sweep > 0f) {
                val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = ringStroke
                    strokeCap = Paint.Cap.ROUND
                    color = lightenColor(accentColor, 0.14f)
                }
                canvas.drawArc(ringRect, -90f, sweep, false, progressPaint)
            }
            circleRadius = (ringR - ringStroke * 0.85f).coerceAtLeast(size * 0.34f)
        } else {
            circleRadius = (size * 0.5f) - 1.5f
        }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accentColor
        }
        canvas.drawCircle(cx, cy, circleRadius, fillPaint)

        val glyphRadius = circleRadius * 0.42f
        when (icon) {
            TransportIcon.PLAY -> drawPlayOutlineGlyph(canvas, cx, cy, glyphRadius, ICON_ON_ACCENT_COLOR)
            TransportIcon.PAUSE -> drawPauseGlyph(canvas, cx, cy, glyphRadius, ICON_ON_ACCENT_COLOR)
            TransportIcon.PREV -> drawSkipGlyph(canvas, cx, cy, glyphRadius, ICON_ON_ACCENT_COLOR, isNext = false)
            TransportIcon.NEXT -> drawSkipGlyph(canvas, cx, cy, glyphRadius, ICON_ON_ACCENT_COLOR, isNext = true)
        }
        return out
    }

    /**
     * Renders a sleek rounded linear progress bar (accent fill over translucent track)
     * for the bottom of the 4x1 Pill and 2x2 Square widgets.
     */
    fun renderLinearProgressBar(
        widthPx: Int,
        heightPx: Int,
        progressFraction: Float,
        accentColor: Int
    ): Bitmap {
        val w = widthPx.coerceIn(80, 360)
        val h = heightPx.coerceIn(6, 18)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val r = h * 0.5f

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x52FFFFFF
        }
        canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, trackPaint)

        val clamped = progressFraction.coerceIn(0f, 1f)
        if (clamped > 0f) {
            val fillW = (w * clamped).coerceAtLeast(h.toFloat())
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
            }
            canvas.drawRoundRect(RectF(0f, 0f, fillW, h.toFloat()), r, r, fillPaint)
        }
        return out
    }

    /**
     * Renders a vector drawable tinted to the exact dynamic accent color (or muted variant).
     */
    fun renderTintedDrawable(
        context: Context,
        @DrawableRes resId: Int,
        sizePx: Int,
        tintColor: Int
    ): Bitmap {
        val size = sizePx.coerceIn(32, 96)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val drawable = ContextCompat.getDrawable(context, resId)?.mutate() ?: return out
        drawable.colorFilter = PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return out
    }

    fun setAlpha(color: Int, alpha: Int): Int {
        return (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)
    }

    private fun blendDarkTint(accentColor: Int, factor: Float): Int {
        val r = (Color.red(accentColor) * factor).roundToInt().coerceIn(0, 255)
        val g = (Color.green(accentColor) * factor).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(accentColor) * factor).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun lightenColor(color: Int, amount: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[1] = (hsv[1] * (1f - amount * 0.4f)).coerceIn(0f, 1f)
        hsv[2] = (hsv[2] + amount).coerceIn(0f, 1f)
        return Color.HSVToColor(hsv)
    }

    private fun centerCropBitmap(source: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val scale = maxOf(
            targetW.toFloat() / source.width.coerceAtLeast(1),
            targetH.toFloat() / source.height.coerceAtLeast(1)
        )
        val dx = (targetW - source.width * scale) * 0.5f
        val dy = (targetH - source.height * scale) * 0.5f
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }
        canvas.drawBitmap(source, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /**
     * Fast, zero-dependency soft blur via center-crop + bilinear downscale/upscale passes.
     * Level 1 keeps artwork recognizable (2x2 & 4x1); Level 2 creates creamy bokeh (4x2 Wide).
     */
    private fun fastSoftBlur(source: Bitmap, targetW: Int, targetH: Int, blurLevel: Int): Bitmap {
        val cropped = centerCropBitmap(source, targetW, targetH)
        val downDivisor = if (blurLevel >= 2) 14 else 3
        val smallW = (targetW / downDivisor).coerceAtLeast(16)
        val smallH = (targetH / downDivisor).coerceAtLeast(12)

        val step1 = Bitmap.createScaledBitmap(cropped, smallW, smallH, true)
        cropped.recycle()

        if (blurLevel >= 2) {
            val midW = (targetW / 6).coerceAtLeast(24)
            val midH = (targetH / 6).coerceAtLeast(18)
            val step2 = Bitmap.createScaledBitmap(step1, midW, midH, true)
            step1.recycle()
            val step3 = Bitmap.createScaledBitmap(step2, smallW, smallH, true)
            step2.recycle()
            val finalBmp = Bitmap.createScaledBitmap(step3, targetW, targetH, true)
            step3.recycle()
            return finalBmp
        }

        val finalBmp = Bitmap.createScaledBitmap(step1, targetW, targetH, true)
        step1.recycle()
        return finalBmp
    }

    private fun drawPlayOutlineGlyph(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val offsetX = r * 0.14f
        val path = Path().apply {
            moveTo(cx - r * 0.62f + offsetX, cy - r * 0.80f)
            lineTo(cx + r * 0.85f + offsetX, cy)
            lineTo(cx - r * 0.62f + offsetX, cy + r * 0.80f)
            close()
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (r * 0.24f).coerceIn(2.5f, 6f)
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            this.color = color
        }
        canvas.drawPath(path, paint)
    }

    private fun drawPauseGlyph(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }
        val barW = r * 0.38f
        val barH = r * 1.48f
        val gap = r * 0.34f
        val rad = barW * 0.4f
        canvas.drawRoundRect(
            RectF(cx - gap * 0.5f - barW, cy - barH * 0.5f, cx - gap * 0.5f, cy + barH * 0.5f),
            rad, rad, paint
        )
        canvas.drawRoundRect(
            RectF(cx + gap * 0.5f, cy - barH * 0.5f, cx + gap * 0.5f + barW, cy + barH * 0.5f),
            rad, rad, paint
        )
    }

    private fun drawSkipGlyph(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int, isNext: Boolean) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }
        val barW = (r * 0.24f).coerceAtLeast(2.2f)
        val halfH = r * 0.72f
        val triW = r * 0.92f
        val gap = r * 0.10f

        if (isNext) {
            val triLeft = cx - (triW + gap + barW) * 0.5f
            val path = Path().apply {
                moveTo(triLeft, cy - halfH)
                lineTo(triLeft + triW, cy)
                lineTo(triLeft, cy + halfH)
                close()
            }
            canvas.drawPath(path, paint)
            val barLeft = triLeft + triW + gap
            canvas.drawRoundRect(
                RectF(barLeft, cy - halfH, barLeft + barW, cy + halfH),
                barW * 0.45f, barW * 0.45f, paint
            )
        } else {
            val barLeft = cx - (triW + gap + barW) * 0.5f
            canvas.drawRoundRect(
                RectF(barLeft, cy - halfH, barLeft + barW, cy + halfH),
                barW * 0.45f, barW * 0.45f, paint
            )
            val triRight = barLeft + barW + gap + triW
            val path = Path().apply {
                moveTo(triRight, cy - halfH)
                lineTo(barLeft + barW + gap, cy)
                lineTo(triRight, cy + halfH)
                close()
            }
            canvas.drawPath(path, paint)
        }
    }

    private fun drawMusicNoteGlyph(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }
        val stemW = (r * 0.22f).coerceAtLeast(2.5f)
        val noteR = min(r * 0.34f, 18f)
        canvas.drawCircle(cx - r * 0.25f, cy + r * 0.45f, noteR, paint)
        canvas.drawRect(
            cx - r * 0.25f + noteR - stemW,
            cy - r * 0.65f,
            cx - r * 0.25f + noteR,
            cy + r * 0.45f,
            paint
        )
        canvas.drawRoundRect(
            RectF(
                cx - r * 0.25f + noteR - stemW,
                cy - r * 0.65f,
                cx + r * 0.58f,
                cy - r * 0.65f + stemW * 1.4f
            ),
            stemW * 0.4f, stemW * 0.4f, paint
        )
    }
}
