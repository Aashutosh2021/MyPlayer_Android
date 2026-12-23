package com.myplayer.app.ui.components

import com.myplayer.app.ui.theme.liquidGlassDialogSurface
import androidx.compose.ui.graphics.Color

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
import com.myplayer.app.ui.theme.themeCircleOrSquare
import com.myplayer.app.ui.theme.themeShape
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.myplayer.app.BuildConfig

data class WhatsNewFeature(
    val icon: ImageVector,
    val title: String,
    val description: String
)

object WhatsNewRepository {
    private const val PREFS_NAME = "whats_new_prefs"
    private const val KEY_LAST_SEEN_VERSION = "last_seen_version_code"

    fun shouldShow(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastSeen = prefs.getInt(KEY_LAST_SEEN_VERSION, 0)
        return lastSeen < BuildConfig.VERSION_CODE
    }

    fun markSeen(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_LAST_SEEN_VERSION, BuildConfig.VERSION_CODE).apply()
    }

    fun getCurrentFeatures(): List<WhatsNewFeature> = listOf(
        WhatsNewFeature(
            icon = Icons.Filled.Search,
            title = "Search Crash Fixed",
            description = "Fixed an issue where typing or searching for songs could cause the app to crash or close unexpectedly."
        ),
        WhatsNewFeature(
            icon = Icons.Filled.TouchApp,
            title = "Mini Player Controls Fixed",
            description = "Fixed Play/Pause and Previous/Next buttons appearing tiny or clipped at the bottom edge of the Mini Player on tablets and larger screens."
        ),
        WhatsNewFeature(
            icon = Icons.Filled.GraphicEq,
            title = "Hi-Res 96 kHz & Crossfade Fixed",
            description = "Fixed 96 kHz Hi-Res audio dropouts and volume drops on wired earphones, and resolved crossfade audio distortion and unexpected auto-skipping."
        ),
        WhatsNewFeature(
            icon = Icons.Filled.BluetoothAudio,
            title = "Bluetooth Pocket Flickering Fixed",
            description = "Fixed Bluetooth and earbuds audio stuttering or flickering when the phone is placed in a pocket."
        ),
        WhatsNewFeature(
            icon = Icons.Filled.Download,
            title = "Song Download Issues Fixed",
            description = "Fixed song download failures on Android 16/17 devices, expired stream URL errors, and custom download folder permission issues."
        )
    )
}

/**
 * Modern "What's New" Changelog Dialog shown automatically after an app update.
 */
@Composable
fun WhatsNewDialog(
    onDismiss: () -> Unit,
    features: List<WhatsNewFeature> = WhatsNewRepository.getCurrentFeatures(),
    versionName: String = BuildConfig.VERSION_NAME
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .wrapContentHeight()
                .padding(vertical = 24.dp)
                .then(
                    if (com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme) {
                        Modifier.liquidGlassDialogSurface(borderRadius = 28.dp, shape = themeShape(28.dp))
                    } else {
                        Modifier.border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            shape = themeShape(28.dp)
                        )
                    }
                )
                .clip(themeShape(28.dp)),
            shape = themeShape(28.dp),
            color = if (com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme) Color.Transparent else MaterialTheme.colorScheme.surface,
            tonalElevation = if (com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme) 0.dp else 8.dp,
            shadowElevation = if (com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme) 0.dp else 24.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp)
            ) {
                // ── Header: Badge & Close Button ────────────────────────────
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = themeShape(8.dp)
                    ) {
                        val displayVersion = if (versionName.startsWith("v", ignoreCase = true)) versionName else "v$versionName"
                        Text(
                            text = "$displayVersion UPDATE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Text(
                    text = "What's New in MyPlayer",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(Modifier.height(4.dp))

                Text(
                    text = "Bug fixes included in this update.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(18.dp))

                // ── Feature Highlights List ──────────────────────────────────
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(features) { feature ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(themeCircleOrSquare())
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = feature.icon,
                                    contentDescription = feature.title,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Spacer(Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = feature.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = feature.description,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                // ── Primary Action Button ────────────────────────────────────
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = themeShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(
                        text = "Awesome, Got It!",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    )
                }
            }
        }
    }
}
