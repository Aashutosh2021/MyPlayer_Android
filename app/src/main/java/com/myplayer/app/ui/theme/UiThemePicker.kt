package com.myplayer.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Side-by-side Dual UI Theme Picker allowing users to switch live between:
 * 1. Original UI (Monochrome + Signature Purple-Magenta MiniPlayer)
 * 2. Crimson Poster UI (Website-inspired Warm Paper / Midnight OLED + Crimson & Gold)
 */
@Composable
fun UiThemePickerSection(
    selectedTheme: AppUiTheme = ThemeState.uiTheme,
    isDarkMode: Boolean = ThemeState.isDarkMode,
    onSelectTheme: (AppUiTheme) -> Unit = { ThemeState.setUiTheme(it) },
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        UiThemePreviewCard(
            theme = AppUiTheme.ORIGINAL,
            selected = selectedTheme == AppUiTheme.ORIGINAL,
            isDarkMode = isDarkMode,
            onClick = { onSelectTheme(AppUiTheme.ORIGINAL) },
            modifier = Modifier.weight(1f)
        )
        UiThemePreviewCard(
            theme = AppUiTheme.CRIMSON_POSTER,
            selected = selectedTheme == AppUiTheme.CRIMSON_POSTER,
            isDarkMode = isDarkMode,
            onClick = { onSelectTheme(AppUiTheme.CRIMSON_POSTER) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun UiThemePreviewCard(
    theme: AppUiTheme,
    selected: Boolean,
    isDarkMode: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = when (theme) {
        AppUiTheme.ORIGINAL -> if (isDarkMode) Color(0xFF8B5CF6) else Color(0xFF17171C)
        AppUiTheme.CRIMSON_POSTER -> if (isDarkMode) CrimsonBrightRed else CrimsonHeroRed
    }

    val borderColor by animateColorAsState(
        targetValue = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = tween(220),
        label = "uiThemeBorder"
    )

    val cardBg = if (selected) {
        accentColor.copy(alpha = if (isDarkMode) 0.14f else 0.08f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }

    // Mini mockup palette for each theme in current Day/Night state
    val mockCanvasBg = when (theme) {
        AppUiTheme.ORIGINAL -> if (isDarkMode) Color(0xFF070709) else Color(0xFFFFFFFF)
        AppUiTheme.CRIMSON_POSTER -> if (isDarkMode) CrimsonNightBg else CrimsonDayBg
    }
    val mockCardBg = when (theme) {
        AppUiTheme.ORIGINAL -> if (isDarkMode) Color(0xFF141418) else Color(0xFFF3F5F8)
        AppUiTheme.CRIMSON_POSTER -> if (isDarkMode) CrimsonNightHero else CrimsonDaySurface
    }
    val mockHeroBrush = when (theme) {
        AppUiTheme.ORIGINAL -> Brush.horizontalGradient(
            listOf(Color(0xFF5D218E), Color(0xFF831886), Color(0xFFA70F7B))
        )
        AppUiTheme.CRIMSON_POSTER -> if (isDarkMode) {
            Brush.horizontalGradient(listOf(CrimsonNightSurface, CrimsonHeroRed))
        } else {
            Brush.horizontalGradient(listOf(CrimsonHeroRed, CrimsonBrightRed))
        }
    }
    val mockDot1 = when (theme) {
        AppUiTheme.ORIGINAL -> if (isDarkMode) Color(0xFFF5F5F7) else Color(0xFF17171C)
        AppUiTheme.CRIMSON_POSTER -> CrimsonHeroRed
    }
    val mockDot2 = when (theme) {
        AppUiTheme.ORIGINAL -> Color(0xFF8B5CF6)
        AppUiTheme.CRIMSON_POSTER -> if (isDarkMode) CrimsonNightGold else CrimsonGold
    }
    val mockDot3 = when (theme) {
        AppUiTheme.ORIGINAL -> Color(0xFFA70F7B)
        AppUiTheme.CRIMSON_POSTER -> if (isDarkMode) CrimsonNightCyan else CrimsonTeal
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cardBg,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Live Mini App Preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(mockCanvasBg)
                    .border(
                        width = if (theme == AppUiTheme.CRIMSON_POSTER) 1.5.dp else 1.dp,
                        color = if (theme == AppUiTheme.CRIMSON_POSTER) {
                            if (isDarkMode) CrimsonNightGold.copy(alpha = 0.45f) else CrimsonDayInk
                        } else {
                            if (isDarkMode) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.10f)
                        },
                        shape = RoundedCornerShape(14.dp)
                    )
                    .padding(8.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Mock Header + Multi-Color Website Swatches
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .fillMaxWidth(0.42f)
                                .clip(RoundedCornerShape(4.dp))
                                .background(mockDot1.copy(alpha = 0.9f))
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(mockDot1))
                            Box(Modifier.size(7.dp).clip(CircleShape).background(mockDot2))
                            Box(Modifier.size(7.dp).clip(CircleShape).background(mockDot3))
                            if (theme == AppUiTheme.CRIMSON_POSTER) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(CrimsonMagenta))
                                Box(Modifier.size(7.dp).clip(CircleShape).background(CrimsonRoyalBlue))
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    // Mock Card Strip (Multi-color poster blocks for Crimson Poster UI)
                    if (theme == AppUiTheme.CRIMSON_POSTER) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(Modifier.weight(1f).height(16.dp).clip(RoundedCornerShape(5.dp)).background(crimsonPosterBlock(1, isDarkMode).bg))
                            Box(Modifier.weight(1f).height(16.dp).clip(RoundedCornerShape(5.dp)).background(crimsonPosterBlock(2, isDarkMode).bg))
                            Box(Modifier.weight(1f).height(16.dp).clip(RoundedCornerShape(5.dp)).background(crimsonPosterBlock(3, isDarkMode).bg))
                            Box(Modifier.weight(1f).height(16.dp).clip(RoundedCornerShape(5.dp)).background(crimsonPosterBlock(5, isDarkMode).bg))
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(16.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(mockCardBg)
                        )
                    }

                    Spacer(Modifier.height(6.dp))

                    // Mock MiniPlayer Bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(mockHeroBrush)
                            .padding(horizontal = 7.dp),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(
                                    if (theme == AppUiTheme.CRIMSON_POSTER && isDarkMode) {
                                        CrimsonNightGold
                                    } else {
                                        PureWhite
                                    }
                                )
                        )
                    }
                }
            }

            // Title + Active Checkmark
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = theme.displayName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Selected",
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = theme.tagline,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}