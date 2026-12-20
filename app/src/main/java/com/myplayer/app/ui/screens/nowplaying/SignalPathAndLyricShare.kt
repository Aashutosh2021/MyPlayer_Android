package com.myplayer.app.ui.screens.nowplaying

import androidx.compose.ui.graphics.RectangleShape
import com.myplayer.app.ui.theme.CrimsonDayBg
import com.myplayer.app.ui.theme.CrimsonDayInk
import com.myplayer.app.ui.theme.CrimsonDayMuted
import com.myplayer.app.ui.theme.CrimsonDaySurface
import com.myplayer.app.ui.theme.CrimsonDaySurfaceHigh
import com.myplayer.app.ui.theme.CrimsonDaySurfaceLow
import com.myplayer.app.ui.theme.CrimsonGold
import com.myplayer.app.ui.theme.CrimsonHeroRed
import com.myplayer.app.ui.theme.CrimsonRoyalBlue
import com.myplayer.app.ui.theme.ThemeState
import com.myplayer.app.ui.theme.brutalistShadow
import com.myplayer.app.ui.theme.liquidGlassIfActive
import com.myplayer.app.ui.theme.liquidGlassPill
import com.myplayer.app.ui.theme.themeCircleOrSquare
import com.myplayer.app.ui.theme.themeShape
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.myplayer.app.data.preferences.PhoneHiResSampleRate
import com.myplayer.app.playback.AudioQualityInfo
import com.myplayer.app.playback.UsbDacStatus
import java.io.File
import java.io.FileOutputStream

/**
 * 1. OpenTune Audiophile Signal Path Inspector Dialog for MyPlayer.
 */
@Composable
fun SignalPathInspectorDialog(
    qualityInfo: AudioQualityInfo,
    eqEnabled: Boolean = false,
    spatialEnabled: Boolean = false,
    autoEqModel: String? = null,
    usbStatus: UsbDacStatus = UsbDacStatus(),
    phoneHiResSampleRateHz: Int = 0,
    onSelectPhoneHiResSampleRate: ((Int) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val bitrateText = qualityInfo.bitrateKbps?.let { " ($it kbps)" }.orEmpty()
    val sampleRateText = qualityInfo.sampleRateHz?.let { "$it Hz" } ?: "44100 Hz"
    val bitDepthText = qualityInfo.bitDepth?.let { "$it-bit" } ?: "16-bit"
    val selectedRate = PhoneHiResSampleRate.fromHz(phoneHiResSampleRateHz)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (ThemeState.isLiquidGlassTheme) Color(0xDA0A140E) else Color(0xFF14161F),
        titleContentColor = Color.White,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.GraphicEq, contentDescription = null, tint = com.myplayer.app.ui.theme.Primary)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Audio Signal Path", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(
                        text = if (usbStatus.bitPerfectActive) "Bit-Perfect Lossless Pipeline" else "High-Precision 64-Bit DSP Pipeline",
                        color = com.myplayer.app.ui.theme.Primary,
                        fontSize = 12.sp
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SignalNodeRow(
                    step = "1. Source Stream",
                    title = "${qualityInfo.format.ifBlank { "AUTO" }}$bitrateText",
                    subtitle = if (qualityInfo.isLossless) "Verified Lossless Stream (${qualityInfo.sourceName})" else "${qualityInfo.sourceName} (9s Rolling Buffer)"
                )
                SignalNodeRow(
                    step = "2. Audio Decoder",
                    title = if (qualityInfo.format.contains("EAC3", true)) "Android Dolby Atmos HAL" else "Media3 / FFmpeg Decoder",
                    subtitle = "$sampleRateText • $bitDepthText PCM"
                )
                SignalNodeRow(
                    step = "3. MyPlayer DSP Engine",
                    title = buildString {
                        val active = mutableListOf<String>()
                        if (eqEnabled) active.add("10-Band Rainbow EQ")
                        if (!autoEqModel.isNullOrBlank()) active.add("AutoEq ($autoEqModel)")
                        if (spatialEnabled) active.add("3D Spatial Audio")
                        if (active.isEmpty()) append("Direct Bypass (0 dB Bit-Transparent)") else append(active.joinToString(" + "))
                    },
                    subtitle = if (usbStatus.bitPerfectActive) {
                        "Sonic / Speed & Crossfade Bypassed"
                    } else {
                        "MasterAudioDspProcessor + ReplayGain Normalization"
                    }
                )
                val hwVolSuffix = if (usbStatus.hardwareVolumeSupported) " • UAC2 HW Volume" else ""
                SignalNodeRow(
                    step = "4. Hardware Output",
                    title = if (usbStatus.connected) (usbStatus.deviceName ?: "USB-C External DAC") else "System AudioTrack Sink",
                    subtitle = when {
                        usbStatus.bitPerfectActive ->
                            "${usbStatus.activeTier.label} • ${usbStatus.activeBitDepth}-bit / ${usbStatus.activeSampleRateHz} Hz (OS Mixer Bypassed)$hwVolSuffix"
                        usbStatus.connected ->
                            "${usbStatus.activeTier.label} • ${usbStatus.activeSampleRateHz.takeIf { it > 0 } ?: 48000} Hz$hwVolSuffix"
                        else -> if (selectedRate.hz > 0) {
                            "Phone Hi-Res Output • ${selectedRate.label} (Kaiser-Sinc Resampler)"
                        } else {
                            "${usbStatus.activeTier.label} • ${qualityInfo.sampleRateHz ?: 48000} Hz (Source Native)"
                        }
                    }
                )
                if (!usbStatus.bitPerfectActive && onSelectPhoneHiResSampleRate != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(themeShape(12.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Phone Hi-Res Output Rate",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${selectedRate.label} • ${selectedRate.subtitle}",
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 11.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PhoneHiResSampleRate.entries.forEach { option ->
                                val isSelected = option == selectedRate
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .liquidGlassPill(
                                            shape = themeCircleOrSquare(),
                                            accentColor = com.myplayer.app.ui.theme.Primary,
                                            active = isSelected
                                        )
                                        .clip(themeCircleOrSquare())
                                        .clickable { onSelectPhoneHiResSampleRate(option.hz) },
                                    shape = themeCircleOrSquare(),
                                    color = if (ThemeState.isLiquidGlassTheme) Color.Transparent else if (isSelected) com.myplayer.app.ui.theme.Primary else Color.White.copy(alpha = 0.08f),
                                    border = if (ThemeState.isLiquidGlassTheme) null else BorderStroke(
                                        1.dp,
                                        if (isSelected) com.myplayer.app.ui.theme.Primary else Color.White.copy(alpha = 0.16f)
                                    )
                                ) {
                                    Text(
                                        text = option.label,
                                        color = if (isSelected && !ThemeState.isLiquidGlassTheme) Color(0xFF0A1410) else Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = com.myplayer.app.ui.theme.Primary)
            }
        }
    )
}

@Composable
private fun SignalNodeRow(step: String, title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassIfActive(borderRadius = 14.dp, tintColor = Color(0x520B150E), elevation = 6.dp)
            .clip(themeShape(12.dp))
            .background(if (ThemeState.isLiquidGlassTheme) Color.Transparent else Color.White.copy(alpha = 0.06f))
            .padding(12.dp)
    ) {
        Text(step, color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
    }
}

/**
 * 2. OpenTune Shareable Instagram/WhatsApp Lyric Card Generator for MyPlayer.
 */
enum class LyricCardTheme(val label: String, val colors: IntArray) {
    MIDNIGHT_NEON("Midnight", intArrayOf(0xFF0F172A.toInt(), 0xFF1E1B4B.toInt(), 0xFF064E3B.toInt())),
    SUNSET_GLOW("Sunset", intArrayOf(0xFF450A0A.toInt(), 0xFF9A3412.toInt(), 0xFF701A75.toInt())),
    CRIMSON_EDITORIAL("Crimson", intArrayOf(0xFF1C1917.toInt(), 0xFF7F1D1D.toInt(), 0xFF991B1B.toInt())),
    EMERALD_GLASS("Emerald", intArrayOf(0xFF022C22.toInt(), 0xFF065F46.toInt(), 0xFF0F766E.toInt()))
}

object LyricCardExporter {
    fun shareLyricCardPng(
        context: Context,
        songTitle: String,
        artistName: String,
        selectedLines: List<String>,
        theme: LyricCardTheme = LyricCardTheme.MIDNIGHT_NEON,
        storyAspect: Boolean = false
    ) {
        val width = 1080
        val height = if (storyAspect) 1920 else 1350
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                theme.colors,
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val cardRect = RectF(72f, 120f, width - 72f, height - 120f)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22FFFFFF }
        canvas.drawRoundRect(cardRect, 56f, 56f, cardPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 48f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xB3FFFFFF.toInt()
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        canvas.drawText(songTitle.take(32), 130f, 230f, titlePaint)
        canvas.drawText(artistName.take(40), 130f, 285f, artistPaint)

        val lyricPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        var y = 440f
        for (line in selectedLines.take(6)) {
            val words = line.split(" ")
            var currentLine = StringBuilder()
            for (w in words) {
                val test = if (currentLine.isEmpty()) w else "$currentLine $w"
                if (lyricPaint.measureText(test) > (width - 260f)) {
                    canvas.drawText(currentLine.toString(), 130f, y, lyricPaint)
                    y += 74f
                    currentLine = StringBuilder(w)
                } else {
                    currentLine = StringBuilder(test)
                }
            }
            if (currentLine.isNotEmpty()) {
                canvas.drawText(currentLine.toString(), 130f, y, lyricPaint)
                y += 92f
            }
        }

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("♪ Shared via MyPlayer", 130f, height - 180f, footerPaint)

        val shareDir = File(context.cacheDir, "shared_lyrics").apply { mkdirs() }
        val outFile = File(shareDir, "myplayer_lyric_card.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Lyric Card"))
    }
}


@Composable
fun ShareLyricsDialog(
    songTitle: String,
    artistName: String,
    allLines: List<String>,
    initialSelectedIndices: Set<Int>,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var selected by remember { mutableStateOf(initialSelectedIndices) }
    var selectedTheme by remember { mutableStateOf(LyricCardTheme.MIDNIGHT_NEON) }
    var storyMode by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share Lyrics Card", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Tap up to 6 lines (${selected.size}/6 selected)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LyricCardTheme.entries.forEach { theme ->
                        FilterChip(
                            selected = selectedTheme == theme,
                            onClick = { selectedTheme = theme },
                            label = { Text(theme.label, maxLines = 1) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Instagram Story (9:16)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = storyMode, onCheckedChange = { storyMode = it })
                }
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(allLines.size) { index ->
                        val line = allLines[index]
                        val isSelected = index in selected
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (isSelected) {
                                        selected - index
                                    } else if (selected.size < 6) {
                                        selected + index
                                    } else {
                                        selected
                                    }
                                }
                        ) {
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chosen = selected.sorted().mapNotNull { allLines.getOrNull(it) }
                    if (chosen.isNotEmpty()) {
                        LyricCardExporter.shareLyricCardPng(
                            context = context,
                            songTitle = songTitle,
                            artistName = artistName,
                            selectedLines = chosen,
                            theme = selectedTheme,
                            storyAspect = storyMode
                        )
                        onDismiss()
                    }
                },
                enabled = selected.isNotEmpty()
            ) {
                Text("Share PNG")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
