package com.myplayer.app.data.analytics

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates a SimpMusic / Receiptify-style shareable PNG Listening Receipt.
 */
object ListeningReceiptExporter {

    fun shareReceiptPng(
        context: Context,
        userName: String,
        snapshot: AnalyticsSnapshot
    ) {
        val width = 1080
        val height = 1680
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Warm thermal receipt paper background
        canvas.drawColor(Color.parseColor("#F8F6F0"))

        val inkDark = Color.parseColor("#18181B")
        val inkMuted = Color.parseColor("#52525B")

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark
            textSize = 54f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 28f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val rowLeftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark
            textSize = 30f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val rowBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark
            textSize = 32f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val rowRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkDark
            textSize = 30f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            strokeWidth = 3f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
        }

        val left = 80f
        val right = width - 80f
        var y = 110f

        canvas.drawText("MYPLAYER RECEIPT", width / 2f, y, titlePaint)
        y += 46f
        val dateStr = SimpleDateFormat("EEEE, MMM d, yyyy", Locale.US).format(Date()).uppercase(Locale.US)
        canvas.drawText("ORDER #MP-${snapshot.totalPlays.toString().padStart(4, '0')}  •  ${snapshot.range.label}", width / 2f, y, subPaint)
        y += 38f
        canvas.drawText(dateStr, width / 2f, y, subPaint)
        y += 38f
        canvas.drawText("LISTENER: ${userName.ifBlank { "MUSIC LOVER" }.uppercase(Locale.US).take(24)}", width / 2f, y, subPaint)

        y += 44f
        canvas.drawLine(left, y, right, y, dashPaint)
        y += 46f

        canvas.drawText("QTY  ITEM", left, y, rowBoldPaint)
        canvas.drawText("MINS", right, y, rowRightPaint)
        y += 26f
        canvas.drawLine(left, y, right, y, dashPaint)
        y += 52f

        val tracks = snapshot.topTracks.take(10)
        if (tracks.isEmpty()) {
            canvas.drawText("Play some tracks to print your receipt!", width / 2f, y + 40f, subPaint)
            y += 120f
        } else {
            for ((idx, track) in tracks.withIndex()) {
                val qty = (idx + 1).toString().padStart(2, '0')
                val label = "$qty  ${track.title}".take(34)
                val artistLine = "     ${track.artist} (${track.playCount}x)".take(38)
                canvas.drawText(label, left, y, rowBoldPaint)
                canvas.drawText("${track.totalMinutes}m", right, y, rowRightPaint)
                y += 34f
                canvas.drawText(artistLine, left, y, rowLeftPaint.apply { color = inkMuted; textSize = 24f })
                rowLeftPaint.color = inkDark
                rowLeftPaint.textSize = 30f
                y += 46f
            }
        }

        y += 14f
        canvas.drawLine(left, y, right, y, dashPaint)
        y += 50f

        canvas.drawText("TOTAL PLAYS:", left, y, rowBoldPaint)
        canvas.drawText("${snapshot.totalPlays}", right, y, rowRightPaint)
        y += 44f
        canvas.drawText("TOTAL TIME:", left, y, rowBoldPaint)
        canvas.drawText("${snapshot.totalMinutes} MIN", right, y, rowRightPaint)
        y += 44f
        canvas.drawText("PEAK VIBE:", left, y, rowBoldPaint)
        canvas.drawText(snapshot.peakHourLabel.take(22), right, y, rowRightPaint)
        y += 44f
        canvas.drawText("STREAK:", left, y, rowBoldPaint)
        canvas.drawText("${snapshot.currentStreakDays}d (Best ${snapshot.longestStreakDays}d)", right, y, rowRightPaint)

        y += 42f
        canvas.drawLine(left, y, right, y, dashPaint)
        y += 54f

        // Decorative barcode
        val barPaint = Paint().apply { color = inkDark }
        var bx = 180f
        val seed = (snapshot.totalPlays * 31 + snapshot.totalMinutes * 17 + 913).coerceAtLeast(1)
        var pattern = seed
        while (bx < width - 180f) {
            val w = ((pattern % 4) + 2) * 3f
            canvas.drawRect(bx, y, bx + w, y + 95f, barPaint)
            bx += w + (((pattern / 3) % 3) + 2) * 3f
            pattern = (pattern * 1103515245 + 12345) and 0x7fffffff
        }

        y += 135f
        canvas.drawText("THANK YOU FOR LISTENING ON MYPLAYER", width / 2f, y, subPaint)

        val shareDir = File(context.cacheDir, "shared_receipts").apply { mkdirs() }
        val outFile = File(shareDir, "myplayer_listening_receipt.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Listening Receipt"))
    }
}
