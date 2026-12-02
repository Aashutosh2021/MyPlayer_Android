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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Side-by-side Dual UI Theme Picker allowing users to switch live between:
 * 1. Original UI (Smooth rounded monochrome & purple glass — Light & Dark)
 * 2. Crimson UI (Light-Mode-ONLY Neo-Brutalist multi-color poster — sharp square edges & hard black shadows)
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
            isDarkMode = false, // Crimson UI is strictly Light Mode only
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
    val isCrimsonCard = theme == AppUiTheme.CRIMSON_POSTER
    val appIsCrimson = ThemeState.isCrimsonTheme
    val cardShape = if (isCrimsonCard || appIsCrimson) RectangleShape else RoundedCornerShape(20.dp)
    val previewShape = if (isCrimsonCard) RectangleShape else RoundedCornerShape(14.dp)

    val accentColor = when (theme) {
        AppUiTheme.ORIGINAL -> if (isDarkMode) Color(0xFF8B5CF6) else Color(0xFF17171C)
        AppUiTheme.CRIMSON_POSTER -> CrimsonHeroRed
    }

    val borderColor by animateColorAsState(
        targetValue = when {
            isCrimsonCard -> CrimsonDayInk
            selected -> accentColor
            appIsCrimson -> CrimsonDayInk
            else -> MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = tween(220),
        label = "uiThemeBorder"
    )

    val cardBg = when {
        isCrimsonCard && selected -> Color(0xFFFFF3C4)
        isCrimsonCard -> CrimsonDayBg
        selected -> accentColor.copy(alpha = if (isDarkMode) 0.14f else 0.08f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }

    val mockCanvasBg = when (theme) {
        AppUiTheme.ORIGINAL -> if (isDarkMode) Color(0xFF070709) else Color(0xFFFFFFFF)
        AppUiTheme.CRIMSON_POSTER -> CrimsonDayBg
    }
    val mockCardBg = when (theme) {
        AppUiTheme.ORIGINAL -> if (isDarkMode) Color(0xFF141418) else Color(0xFFF3F5F8)
        AppUiTheme.CRIMSON_POSTER -> CrimsonDaySurface
    }
    val mockHeroBrush = when (theme) {
        AppUiTheme.ORIGINAL -> Brush.horizontalGradient(
            listOf(Color(0xFF5D218E), Color(0xFF831886), Color(0xFFA70F7B))
        )
        AppUiTheme.CRIMSON_POSTER -> Brush.horizontalGradient(
            listOf(CrimsonHeroRed, CrimsonHeroRed)
        )
    }

    Surface(
        shape = cardShape,
        color = cardBg,
        border = BorderStroke(if (isCrimsonCard || selected || appIsCrimson) 2.dp else 1.dp, borderColor),
        modifier = modifier
            .then(
                if (isCrimsonCard || appIsCrimson) {
                    Modifier.brutalistShadow(offsetX = 4.dp, offsetY = 4.dp, shadowColor = CrimsonDayInk, enabled = true)
                } else Modifier
            )
            .clip(cardShape)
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
                    .then(
                        if (isCrimsonCard) {
                            Modifier.brutalistShadow(offsetX = 3.dp, offsetY = 3.dp, shadowColor = CrimsonDayInk, enabled = true)
                        } else Modifier
                    )
                    .clip(previewShape)
                    .background(mockCanvasBg)
                    .border(
                        width = if (isCrimsonCard) 2.dp else 1.dp,
                        color = if (isCrimsonCard) {
                            CrimsonDayInk
                        } else {
                            if (isDarkMode) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.10f)
                        },
                        shape = previewShape
                    )
                    .padding(if (isCrimsonCard) 0.dp else 8.dp)
            ) {
                if (isCrimsonCard) {
                    // Multi-color horizontal bands matching the Neo-Brutalist Light Poster screenshots
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Top Red Band with crisp white pill/square button + black shadow
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                                .background(CrimsonHeroRed)
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .height(10.dp)
                                        .fillMaxWidth(0.45f)
                                        .brutalistShadow(2.dp, 2.dp, CrimsonDayInk, enabled = true)
                                        .background(PureWhite)
                                        .border(1.dp, CrimsonDayInk)
                                )
                                Box(
                                    modifier = Modifier
                                        .background(CrimsonGold)
                                        .border(1.dp, CrimsonDayInk)
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = "LIGHT",
                                        fontSize = 7.sp,
                                        fontWeight = FontWeight.Black,
                                        color = CrimsonDayInk
                                    )
                                }
                            }
                        }
                        // Emerald Green Band
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(20.dp)
                                .background(CrimsonEmerald)
                                .border(BorderStroke(1.dp, CrimsonDayInk))
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(7.dp)
                                    .fillMaxWidth(0.62f)
                                    .background(PureWhite)
                            )
                        }
                        // Cobalt Royal Blue Band
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(20.dp)
                                .background(CrimsonRoyalBlue)
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(7.dp)
                                    .fillMaxWidth(0.52f)
                                    .background(CrimsonGold)
                            )
                        }
                        // Sunburst Yellow Footer Band
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(16.dp)
                                .background(CrimsonGold)
                                .border(BorderStroke(1.dp, CrimsonDayInk))
                        )
                    }
                } else {
                    Column(
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val mockDot1 = if (isDarkMode) Color(0xFFF5F5F7) else Color(0xFF17171C)
                        val mockDot2 = Color(0xFF8B5CF6)
                        val mockDot3 = Color(0xFFA70F7B)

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
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(16.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(mockCardBg)
                        )

                        Spacer(Modifier.height(6.dp))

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
                                    .background(PureWhite)
                            )
                        }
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
                    color = if (isCrimsonCard) CrimsonDayInk else MaterialTheme.colorScheme.onSurface,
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
                color = if (isCrimsonCard) CrimsonDayMuted else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}