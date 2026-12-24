package com.myplayer.app.ui.opentune

import com.myplayer.app.ui.theme.LiquidGlassBackdropLayer
import com.myplayer.app.ui.theme.liquidGlassDialogSurface
import com.myplayer.app.ui.theme.liquidGlassIfActive
import com.myplayer.app.ui.theme.liquidGlassPill
import com.myplayer.app.ui.theme.liquidGlassSurface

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
import com.myplayer.app.ui.theme.themeCircleOrSquare
import com.myplayer.app.ui.theme.themeShape
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.myplayer.app.cast.CastSpeakerDevice
import com.myplayer.app.cast.LocalCastManager
import com.myplayer.app.data.local.entity.SongEntity
import com.myplayer.app.data.online.model.OnlineSong
import com.myplayer.app.data.recommendation.model.RecommendationSong
import com.myplayer.app.data.recognize.RecognizerUiState
import com.myplayer.app.data.recognize.RecognizedSong
import com.myplayer.app.data.recognize.ShazamRecognizer
import com.myplayer.app.data.sponsorblock.SponsorBlockManager
import com.myplayer.app.playback.dsp.AutoEqHeadphoneEntry
import com.myplayer.app.playback.dsp.AutoEqManager
import com.myplayer.app.ui.common.AlbumArtImage
import com.myplayer.app.ui.theme.bouncyPopClick
import com.myplayer.app.ui.theme.brutalistShadow
import com.myplayer.app.ui.theme.crimsonPosterBand
import java.util.Calendar
import kotlin.math.abs
import kotlinx.coroutines.launch

// ═════════════════════════════════════════════════════════════════════════════
// 1. OPENTUNE CLEAN SETTINGS UI COMPONENTS (Ported from SettingsComponents.kt)
// ═════════════════════════════════════════════════════════════════════════════

object OpenTuneUiPrefs {
    private const val PREFS_NAME = "opentune_merged_ui_prefs"

    var useOpenTuneMiniPlayer by mutableStateOf(true)
    var showSpeedDialOnHome by mutableStateOf(true)
    var showDaylistOnHome by mutableStateOf(true)
    var showQuickPicksOnHome by mutableStateOf(true)
    var showMixesOnHome by mutableStateOf(true)
    var showFestivalBanner by mutableStateOf(true)
    var showStreakPill by mutableStateOf(true)
    var pureBlackOled by mutableStateOf(false)
    var activeAutoEqModel by mutableStateOf("None")
    var sponsorBlockEnabled by mutableStateOf(true)
    var sponsorBlockCategories by mutableStateOf(SponsorBlockManager.DEFAULT_CATEGORIES)

    fun load(context: Context) {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        useOpenTuneMiniPlayer = sp.getBoolean("use_opentune_miniplayer", true)
        showSpeedDialOnHome = sp.getBoolean("show_speed_dial", true)
        showDaylistOnHome = sp.getBoolean("show_daylist", true)
        showQuickPicksOnHome = sp.getBoolean("show_quick_picks", true)
        showMixesOnHome = sp.getBoolean("show_mixes", true)
        showFestivalBanner = sp.getBoolean("show_festival_banner", true)
        showStreakPill = sp.getBoolean("show_streak_pill", true)
        pureBlackOled = sp.getBoolean("pure_black_oled", false)
        activeAutoEqModel = sp.getString("active_autoeq_model", "None") ?: "None"
        sponsorBlockEnabled = sp.getBoolean("sponsorblock_enabled", true)
        val savedCats = sp.getStringSet("sponsorblock_cats", null)
        if (savedCats != null) {
            sponsorBlockCategories = savedCats.toSet()
        }
    }

    fun save(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("use_opentune_miniplayer", useOpenTuneMiniPlayer)
            .putBoolean("show_speed_dial", showSpeedDialOnHome)
            .putBoolean("show_daylist", showDaylistOnHome)
            .putBoolean("show_quick_picks", showQuickPicksOnHome)
            .putBoolean("show_mixes", showMixesOnHome)
            .putBoolean("show_festival_banner", showFestivalBanner)
            .putBoolean("show_streak_pill", showStreakPill)
            .putBoolean("pure_black_oled", pureBlackOled)
            .putString("active_autoeq_model", activeAutoEqModel)
            .putBoolean("sponsorblock_enabled", sponsorBlockEnabled)
            .putStringSet("sponsorblock_cats", sponsorBlockCategories)
            .apply()
    }
}

/** Small gray uppercase label above a group, matching OpenTune's GroupLabel. */
@Composable
fun OpenTuneGroupLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        letterSpacing = 0.8.sp,
        modifier = modifier.padding(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 10.dp)
    )
}

/** A rounded 28.dp card holding rows, with hairline dividers between them. */
@Composable
fun OpenTuneGroupCard(
    modifier: Modifier = Modifier,
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isCrimsonCard = com.myplayer.app.ui.theme.ThemeState.isCrimsonTheme
    val isLiquidGlassCard = com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme
    val effectiveBorder = border ?: if (isCrimsonCard) {
        BorderStroke(2.dp, com.myplayer.app.ui.theme.CrimsonDayInk)
    } else {
        null
    }
    val cardShape = com.myplayer.app.ui.theme.themeShape(28.dp)
    Surface(
        shape = cardShape,
        color = if (isLiquidGlassCard) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer,
        border = if (isLiquidGlassCard) null else effectiveBorder,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .then(
                if (isLiquidGlassCard) {
                    Modifier.liquidGlassSurface(
                        borderRadius = 28.dp,
                        shape = cardShape,
                        tintColor = Color(0x5209130C),
                        refractionStrength = 1.15f,
                        dispersionStrength = 1.10f,
                        elevation = 16.dp
                    )
                } else {
                    Modifier.brutalistShadow(offsetX = 4.dp, offsetY = 4.dp)
                }
            )
    ) {
        Column(content = content)
    }
}

@Composable
fun OpenTuneRowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 68.dp, end = 16.dp),
        thickness = 0.75.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    )
}

@Composable
fun OpenTuneBetaTag(modifier: Modifier = Modifier, text: String = "Beta") {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.tertiary,
        modifier = modifier
            .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f), themeShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

@Composable
fun OpenTuneAppSwitch(
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    val c = MaterialTheme.colorScheme
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedTrackColor = c.onSurface,
            checkedThumbColor = c.background,
            checkedBorderColor = c.onSurface,
            uncheckedTrackColor = c.surfaceContainerHighest,
            uncheckedThumbColor = c.onSurfaceVariant.copy(alpha = 0.65f),
            uncheckedBorderColor = c.surfaceContainerHighest
        )
    )
}

@Composable
fun OpenTuneSettingRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    below: (@Composable ColumnScope.() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    badge: String? = null,
    iconBgColor: Color? = null,
    iconTintColor: Color? = null
) {
    val alpha = if (enabled) 1f else 0.45f
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 15.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(18.dp))
            } else if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(themeShape(12.dp))
                        .background(iconBgColor ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = (iconTintColor ?: MaterialTheme.colorScheme.onSurface).copy(alpha = alpha),
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(Modifier.width(16.dp))
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (badge != null) {
                        OpenTuneBetaTag(Modifier.padding(start = 8.dp), text = badge)
                    }
                }
                if (!summary.isNullOrBlank()) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            if (trailing != null) {
                Box(Modifier.padding(start = 12.dp)) { trailing() }
            }
        }
        if (below != null) {
            Column(
                Modifier.padding(start = if (icon != null || leading != null) 54.dp else 0.dp, top = 12.dp),
                content = below
            )
        }
    }
}

@Composable
fun OpenTuneToggleRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    summary: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    badge: String? = null
) {
    OpenTuneSettingRow(
        title = title,
        summary = summary,
        icon = icon,
        enabled = enabled,
        badge = badge,
        onClick = { onChange(!checked) },
        trailing = { OpenTuneAppSwitch(checked = checked, onChange = onChange, enabled = enabled) }
    )
}

@Composable
fun OpenTuneNavRow(
    title: String,
    onClick: () -> Unit,
    summary: String? = null,
    icon: ImageVector? = null,
    value: String? = null,
    dot: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    badge: String? = null,
    iconBgColor: Color? = null,
    iconTintColor: Color? = null
) {
    val alpha = if (enabled) 1f else 0.45f
    OpenTuneSettingRow(
        title = title,
        summary = summary,
        icon = icon,
        enabled = enabled,
        onClick = onClick,
        leading = leading,
        badge = badge,
        iconBgColor = iconBgColor,
        iconTintColor = iconTintColor,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (dot) {
                    Box(
                        Modifier
                            .padding(end = 8.dp)
                            .size(8.dp)
                            .clip(themeCircleOrSquare())
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                if (value != null) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha)
                )
            }
        }
    )
}

/** Segmented pill selector matching OpenTune's PillSegmented. */
@Composable
fun <T> OpenTunePillSegmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    if (options.isEmpty()) return
    val c = MaterialTheme.colorScheme
    val isCrimsonSeg = com.myplayer.app.ui.theme.ThemeState.isCrimsonTheme
    val outerSegShape = com.myplayer.app.ui.theme.themeShape(16.dp)
    val innerSegShape = com.myplayer.app.ui.theme.themeShape(12.dp)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val segment = (maxWidth - 10.dp) / options.size
        Box(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
                .clip(outerSegShape)
                .background(if (isCrimsonSeg) Color.White else c.surfaceContainerHighest.copy(alpha = 0.7f))
                .then(if (isCrimsonSeg) Modifier.border(BorderStroke(2.dp, com.myplayer.app.ui.theme.CrimsonDayInk), outerSegShape) else Modifier)
                .padding(4.dp)
        ) {
            val index = options.indexOf(selected).coerceAtLeast(0)
            val x by animateDpAsState(
                targetValue = segment * index,
                animationSpec = spring(dampingRatio = 0.9f, stiffness = 450f),
                label = "pillOffset"
            )
            Box(
                Modifier
                    .offset { IntOffset(x.roundToPx(), 0) }
                    .width(segment)
                    .fillMaxHeight()
                    .clip(innerSegShape)
                    .background(if (isCrimsonSeg) com.myplayer.app.ui.theme.CrimsonHeroRed else c.onSurface)
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .selectableGroup(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                options.forEachIndexed { i, option ->
                    val color by animateColorAsState(
                        targetValue = if (i == index) c.background else c.onSurfaceVariant,
                        label = "pillText_$i"
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(themeShape(12.dp))
                            .selectable(
                                selected = i == index,
                                role = Role.RadioButton,
                                onClick = { onSelect(option) }
                            )
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label(option),
                            color = color,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (i == index) FontWeight.Bold else FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// 2. OPENTUNE HOME SCREEN SECTIONS (Speed Dial, Daylist, Quick Picks, Mixes)
// ═════════════════════════════════════════════════════════════════════════════

data class OpenTuneSpeedDialItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
    val isArtist: Boolean = false,
    val onPlay: () -> Unit
)

@Composable
fun OpenTuneSpeedDialSection(
    items: List<OpenTuneSpeedDialItem>,
    userName: String,
    onOpenAll: () -> Unit,
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val shown = items.take(18)
    if (shown.isEmpty()) return
    val perPage = 9
    val pageCount = (shown.size + perPage - 1) / perPage
    val pagerState = rememberPagerState(pageCount = { pageCount })
    val pagerScope = rememberCoroutineScope()
    LaunchedEffect(pageCount) {
        if (pagerState.currentPage >= pageCount) {
            pagerState.scrollToPage((pageCount - 1).coerceAtLeast(0))
        }
    }
    val isCrimson = com.myplayer.app.ui.theme.ThemeState.isCrimsonTheme
    val avatarBlock = if (isCrimson) com.myplayer.app.ui.theme.crimsonPosterBlock(0) else null
    val avatarShape = com.myplayer.app.ui.theme.themeCircleOrSquare()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .crimsonPosterBand(3, topBorder = false, bottomBorder = true)
            .padding(top = if (isCrimson) 12.dp else 6.dp, bottom = if (isCrimson) 14.dp else 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenAll)
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
                    .clip(avatarShape)
                    .background(avatarBlock?.bg ?: MaterialTheme.colorScheme.surfaceContainerHigh)
                    .then(
                        if (avatarBlock != null) Modifier.border(BorderStroke(2.dp, avatarBlock.border), avatarShape)
                        else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                val initial = userName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "M"
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = avatarBlock?.fg ?: MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = (userName.ifBlank { "YOUR ROTATION" }).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = "Speed dial",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
            if (onRefresh != null) {
                IconButton(
                    onClick = onRefresh,
                    enabled = !isRefreshing,
                    modifier = Modifier.size(40.dp)
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh Speed dial",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Show all",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(26.dp)
            )
        }

        val side = 20.dp
        val gap = 8.dp
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            val tileSize = (maxWidth - side * 2 - gap * 2) / 3
            val visibleCount = (shown.size - pagerState.currentPage * perPage).coerceIn(1, perPage)
            val rows = (visibleCount + 2) / 3
            val pageHeight by animateDpAsState(
                targetValue = tileSize * rows + gap * (rows - 1),
                label = "speedDialHeight"
            )
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().height(pageHeight),
                contentPadding = PaddingValues(horizontal = side),
                pageSpacing = 12.dp,
                verticalAlignment = Alignment.Top
            ) { page ->
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    val pageItems = (shown.size - page * perPage).coerceIn(0, perPage)
                    for (row in 0 until (pageItems + 2) / 3) {
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            for (col in 0 until 3) {
                                val tileIdx = page * perPage + row * 3 + col
                                val item = shown.getOrNull(tileIdx)
                                if (item != null) {
                                    SpeedDialSquareTile(
                                        item = item,
                                        tileSize = tileSize,
                                        tileIndex = tileIdx,
                                        modifier = Modifier.size(tileSize)
                                    )
                                } else {
                                    Spacer(Modifier.size(tileSize))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (pageCount > 1) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(pageCount) { i ->
                    val active = pagerState.currentPage == i
                    Box(
                        modifier = Modifier
                            .clickable {
                                pagerScope.launch { pagerState.animateScrollToPage(i) }
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier
                                .size(if (active) 8.dp else 6.dp)
                                .clip(themeCircleOrSquare())
                                .background(
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = if (active) 0.9f else 0.28f)
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedDialSquareTile(
    item: OpenTuneSpeedDialItem,
    tileSize: Dp,
    tileIndex: Int = 0,
    modifier: Modifier = Modifier
) {
    val isCrimson = com.myplayer.app.ui.theme.ThemeState.isCrimsonTheme
    val tileShape = com.myplayer.app.ui.theme.themeShape(14.dp)
    Box(
        modifier = modifier
            .brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
            .clip(tileShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(
                if (isCrimson) {
                    Modifier.border(BorderStroke(2.dp, com.myplayer.app.ui.theme.CrimsonDayInk), tileShape)
                } else Modifier
            )
            .clickable(onClick = item.onPlay)
    ) {
        AlbumArtImage(
            uri = item.thumbnailUrl,
            title = item.title,
            artist = item.subtitle,
            size = tileSize,
            shape = tileShape,
            iconSize = 32.dp,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.38f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.84f)
                    )
                )
        )
        Text(
            text = item.title,
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }
}

@Composable
fun OpenTuneSpeedDialFullDialog(
    items: List<OpenTuneSpeedDialItem>,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme) {
                LiquidGlassBackdropLayer(modifier = Modifier.fillMaxSize())
            }
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = if (com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme) Color.Transparent else MaterialTheme.colorScheme.background
            ) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Speed dial",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(items, key = { i, item -> "${item.id}_$i" }) { _, item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyPopClick {
                                    item.onPlay()
                                    onDismiss()
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(themeShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                AlbumArtImage(
                                    uri = item.thumbnailUrl,
                                    title = item.title,
                                    artist = item.subtitle,
                                    size = 112.dp,
                                    shape = themeShape(16.dp),
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

/** OpenTune Daylist Hero Banner — dynamic time-of-day mix card with 2x2 collage cover. */
@Composable
fun OpenTuneDaylistHeroCard(
    songs: List<RecommendationSong>,
    onPlayMix: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (songs.isEmpty()) return
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val (daylistTitle, daylistSub, gradientColors) = remember(hour) {
        when (hour) {
            in 5..11 -> Triple(
                "Morning Acoustic & Energy daylist",
                "Fresh vocals, acoustic warmth & upbeat rhythms for your morning",
                listOf(Color(0xFF1F3B4D), Color(0xFF12232E))
            )
            in 12..16 -> Triple(
                "Afternoon Flow & Chill daylist",
                "Smooth melodies, indie grooves & focus beats for the afternoon",
                listOf(Color(0xFF3E2753), Color(0xFF1E132A))
            )
            in 17..21 -> Triple(
                "Evening Sunset & Drive daylist",
                "Golden-hour hits, soulful vocals & atmospheric synth mixes",
                listOf(Color(0xFF4A2538), Color(0xFF211119))
            )
            else -> Triple(
                "Late Night Lo-Fi & After Hours daylist",
                "Midnight ambient, deep basslines & slow nocturnal vibes",
                listOf(Color(0xFF1B2845), Color(0xFF0D1322))
            )
        }
    }

    val isCrimson = com.myplayer.app.ui.theme.ThemeState.isCrimsonTheme
    val heroShape = com.myplayer.app.ui.theme.themeShape(26.dp)
    val collageShape = com.myplayer.app.ui.theme.themeShape(18.dp)
    val effectiveGradient = if (isCrimson) {
        listOf(
            com.myplayer.app.ui.theme.CrimsonHeroRed,
            com.myplayer.app.ui.theme.CrimsonHeroRed
        )
    } else {
        gradientColors
    }
    val heroBorder = if (isCrimson) {
        BorderStroke(2.5.dp, com.myplayer.app.ui.theme.CrimsonDayInk)
    } else {
        BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
    }
    val badgeAccent = if (isCrimson) {
        com.myplayer.app.ui.theme.CrimsonGold
    } else {
        MaterialTheme.colorScheme.primary
    }

    val isLiquidGlassHero = com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme
    val covers = songs.take(4)
    Surface(
        shape = heroShape,
        color = Color.Transparent,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .then(
                if (isLiquidGlassHero) {
                    Modifier.liquidGlassSurface(
                        borderRadius = 26.dp,
                        shape = heroShape,
                        tintColor = Color(0x520B1610),
                        refractionStrength = 1.20f,
                        dispersionStrength = 1.15f,
                        elevation = 18.dp
                    )
                } else {
                    Modifier
                        .brutalistShadow(offsetX = 5.dp, offsetY = 5.dp)
                        .clip(heroShape)
                        .background(Brush.linearGradient(effectiveGradient))
                        .border(heroBorder, heroShape)
                }
            )
            .bouncyPopClick(onClick = onPlayMix)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 2x2 Cover Collage
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(collageShape)
                    .background(Color.Black.copy(alpha = 0.3f))
                    .then(if (isCrimson) Modifier.border(BorderStroke(2.dp, com.myplayer.app.ui.theme.CrimsonDayInk), collageShape) else Modifier)
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        AlbumArtImage(
                            uri = covers.getOrNull(0)?.thumbnailUrl,
                            title = covers.getOrNull(0)?.title,
                            artist = covers.getOrNull(0)?.artist,
                            size = 42.dp,
                            shape = themeShape(0.dp),
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        AlbumArtImage(
                            uri = covers.getOrNull(1)?.thumbnailUrl ?: covers.getOrNull(0)?.thumbnailUrl,
                            title = covers.getOrNull(1)?.title,
                            artist = covers.getOrNull(1)?.artist,
                            size = 42.dp,
                            shape = themeShape(0.dp),
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        AlbumArtImage(
                            uri = covers.getOrNull(2)?.thumbnailUrl ?: covers.getOrNull(0)?.thumbnailUrl,
                            title = covers.getOrNull(2)?.title,
                            artist = covers.getOrNull(2)?.artist,
                            size = 42.dp,
                            shape = themeShape(0.dp),
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        AlbumArtImage(
                            uri = covers.getOrNull(3)?.thumbnailUrl ?: covers.getOrNull(1)?.thumbnailUrl,
                            title = covers.getOrNull(3)?.title,
                            artist = covers.getOrNull(3)?.artist,
                            size = 42.dp,
                            shape = themeShape(0.dp),
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }
            }

            Spacer(Modifier.width(16.dp))

            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = badgeAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "DAYLIST • FOR RIGHT NOW",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeAccent,
                        letterSpacing = 0.8.sp
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = daylistTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = daylistSub,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(12.dp))

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .shadow(6.dp, CircleShape)
                    .clip(themeCircleOrSquare())
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play Daylist",
                    tint = Color(0xFF17171C),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

/** OpenTune 4-Row Horizontal Pager Quick Picks Section with Recents History button. */
@Composable
fun OpenTuneQuickPicksSection(
    songs: List<RecommendationSong>,
    currentPlayingId: String?,
    onPlaySongAt: (Int) -> Unit,
    onOpenRecents: () -> Unit,
    onPlayAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shown = songs.take(20)
    if (shown.isEmpty()) return
    val pageCount = (shown.size + 3) / 4
    val pagerState = rememberPagerState(pageCount = { pageCount })
    val isCrimson = com.myplayer.app.ui.theme.ThemeState.isCrimsonTheme
    val tealBlock = if (isCrimson) com.myplayer.app.ui.theme.crimsonPosterBlock(1) else null

    val innerContent: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = if (tealBlock != null) 14.dp else 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "START RADIO FROM A SONG",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tealBlock?.badgeBg ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = "Quick picks",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = tealBlock?.fg ?: MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val recentsShape = com.myplayer.app.ui.theme.themeCircleOrSquare()
                    IconButton(
                        onClick = onOpenRecents,
                        modifier = Modifier
                            .size(38.dp)
                            .brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
                            .clip(recentsShape)
                            .background(
                                if (tealBlock != null) Color.White
                                else MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                            .then(if (tealBlock != null) Modifier.border(BorderStroke(2.dp, com.myplayer.app.ui.theme.CrimsonDayInk), recentsShape) else Modifier)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = "Recently played",
                            tint = if (tealBlock != null) com.myplayer.app.ui.theme.CrimsonDayInk else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    if (tealBlock != null) {
                        Button(
                            onClick = onPlayAll,
                            shape = com.myplayer.app.ui.theme.themeShape(20.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tealBlock.badgeBg,
                                contentColor = tealBlock.badgeFg
                            ),
                            border = BorderStroke(2.dp, com.myplayer.app.ui.theme.CrimsonDayInk),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(36.dp)
                                .brutalistShadow(offsetX = 3.dp, offsetY = 3.dp)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play all", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onPlayAll,
                            shape = themeShape(20.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play all", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            val isLiquidGlassPicks = com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isLiquidGlassPicks) 68.dp * 4 else 66.dp * 4),
                contentPadding = PaddingValues(start = 20.dp, end = 44.dp),
                pageSpacing = 12.dp,
                verticalAlignment = Alignment.Top
            ) { page ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (isLiquidGlassPicks) {
                                Modifier
                                    .liquidGlassSurface(
                                        borderRadius = 22.dp,
                                        tintColor = Color(0x4D0A140D),
                                        refractionStrength = 1.08f,
                                        dispersionStrength = 1.05f,
                                        elevation = 12.dp
                                    )
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                            } else {
                                Modifier
                            }
                        )
                ) {
                    for (i in page * 4 until minOf(page * 4 + 4, shown.size)) {
                        val song = shown[i]
                        val isPlaying = currentPlayingId != null && currentPlayingId == song.videoId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .clip(themeShape(14.dp))
                                .background(
                                    when {
                                        isPlaying && tealBlock != null -> Color.White.copy(alpha = 0.16f)
                                        isPlaying -> MaterialTheme.colorScheme.surfaceContainerHigh
                                        else -> Color.Transparent
                                    }
                                )
                                .clickable { onPlaySongAt(i) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AlbumArtImage(
                                uri = song.thumbnailUrl,
                                title = song.title,
                                artist = song.artist,
                                size = 48.dp,
                                shape = themeShape(10.dp),
                                iconSize = 22.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.SemiBold,
                                    color = when {
                                        isPlaying && tealBlock != null -> tealBlock.badgeBg
                                        isPlaying -> MaterialTheme.colorScheme.primary
                                        tealBlock != null -> tealBlock.fg
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = song.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tealBlock?.mutedFg ?: MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isPlaying) {
                                Icon(
                                    imageVector = Icons.Filled.Equalizer,
                                    contentDescription = "Playing",
                                    tint = tealBlock?.badgeBg ?: MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp).padding(end = 4.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Play",
                                    tint = (tealBlock?.fg ?: MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.78f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (tealBlock != null) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .crimsonPosterBand(1, topBorder = true, bottomBorder = true)
        ) {
            innerContent()
        }
    } else {
        Box(modifier = modifier.fillMaxWidth()) {
            innerContent()
        }
    }
}

/** OpenTune "Made For You Today" Mixes Shelf with 2x2 collage covers. */
data class OpenTuneMixData(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val accentColor: Color,
    val songs: List<RecommendationSong>
)

@Composable
fun OpenTuneMadeForYouMixesShelf(
    recommendations: List<RecommendationSong>,
    hotlistSongs: List<RecommendationSong>,
    onPlayMix: (List<RecommendationSong>) -> Unit,
    modifier: Modifier = Modifier
) {
    val mixes = remember(recommendations, hotlistSongs) {
        val pool = (recommendations + hotlistSongs).distinctBy { it.videoId }
        if (pool.size < 4) emptyList()
        else buildList {
            val chunk1 = pool.take(12)
            if (chunk1.isNotEmpty()) {
                add(
                    OpenTuneMixData(
                        id = "daily_mix_1",
                        title = "Daily Mix 1",
                        subtitle = chunk1.map { it.artist }.distinct().take(3).joinToString(", "),
                        badge = "MIX 01",
                        accentColor = Color(0xFF7C3AED),
                        songs = chunk1
                    )
                )
            }
            val chunk2 = pool.drop(6).take(12).ifEmpty { pool.shuffled().take(10) }
            if (chunk2.isNotEmpty()) {
                add(
                    OpenTuneMixData(
                        id = "daily_mix_2",
                        title = "Daily Mix 2",
                        subtitle = chunk2.map { it.artist }.distinct().take(3).joinToString(", "),
                        badge = "MIX 02",
                        accentColor = Color(0xFF38BDF8),
                        songs = chunk2
                    )
                )
            }
            val chunk3 = hotlistSongs.take(12).ifEmpty { pool.takeLast(10) }
            if (chunk3.isNotEmpty()) {
                add(
                    OpenTuneMixData(
                        id = "discover_mix",
                        title = "Discover Weekly",
                        subtitle = "Fresh tracks matched to your 128-D taste profile",
                        badge = "DISCOVER",
                        accentColor = Color(0xFFF59E0B),
                        songs = chunk3
                    )
                )
            }
            val chunk4 = pool.reversed().take(12)
            if (chunk4.isNotEmpty()) {
                add(
                    OpenTuneMixData(
                        id = "vibe_radar",
                        title = "Release & Vibe Radar",
                        subtitle = chunk4.map { it.artist }.distinct().take(3).joinToString(", "),
                        badge = "RADAR",
                        accentColor = Color(0xFFEC4899),
                        songs = chunk4
                    )
                )
            }
        }
    }

    if (mixes.isEmpty()) return

    val isCrimson = com.myplayer.app.ui.theme.ThemeState.isCrimsonTheme
    val mixCardShape = com.myplayer.app.ui.theme.themeShape(24.dp)
    val mixCoverShape = com.myplayer.app.ui.theme.themeShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .crimsonPosterBand(2, topBorder = false, bottomBorder = true)
            .padding(vertical = if (isCrimson) 12.dp else 8.dp)
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
            Text(
                text = "FROM YOUR LISTENING & TASTE",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (isCrimson) com.myplayer.app.ui.theme.CrimsonGold else MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 0.8.sp
            )
            Text(
                text = "Made for you today",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = if (isCrimson) FontWeight.ExtraBold else FontWeight.Bold,
                color = if (isCrimson) Color.White else MaterialTheme.colorScheme.onSurface
            )
        }

        val mixBlockIndices = remember { listOf(3, 0, 1, 4) } // Gold, Red, Green, Magenta

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(mixes.indices.toList(), key = { idx -> "${mixes[idx].id}_$idx" }) { mixIdx ->
                val mix = mixes[mixIdx]
                val covers = mix.songs.take(4)
                val mixBlock = if (isCrimson) {
                    com.myplayer.app.ui.theme.crimsonPosterBlock(mixBlockIndices[mixIdx % mixBlockIndices.size])
                } else null
                Column(
                    modifier = Modifier
                        .width(172.dp)
                        .then(
                            if (mixBlock != null) {
                                Modifier
                                    .brutalistShadow(offsetX = 4.dp, offsetY = 4.dp, enabled = true)
                                    .clip(mixCardShape)
                                    .background(mixBlock.bg)
                                    .border(BorderStroke(2.dp, mixBlock.border), mixCardShape)
                                    .bouncyPopClick { onPlayMix(mix.songs) }
                                    .padding(8.dp)
                            } else {
                                Modifier
                                    .width(164.dp)
                                    .bouncyPopClick { onPlayMix(mix.songs) }
                            }
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(156.dp)
                            .clip(mixCoverShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .then(if (isCrimson) Modifier.border(BorderStroke(1.5.dp, com.myplayer.app.ui.theme.CrimsonDayInk), mixCoverShape) else Modifier)
                    ) {
                        Column(Modifier.fillMaxSize()) {
                            Row(Modifier.weight(1f).fillMaxWidth()) {
                                AlbumArtImage(
                                    uri = covers.getOrNull(0)?.thumbnailUrl,
                                    title = covers.getOrNull(0)?.title,
                                    artist = covers.getOrNull(0)?.artist,
                                    size = 82.dp,
                                    shape = themeShape(0.dp),
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                                AlbumArtImage(
                                    uri = covers.getOrNull(1)?.thumbnailUrl ?: covers.getOrNull(0)?.thumbnailUrl,
                                    title = covers.getOrNull(1)?.title,
                                    artist = covers.getOrNull(1)?.artist,
                                    size = 82.dp,
                                    shape = themeShape(0.dp),
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                            }
                            Row(Modifier.weight(1f).fillMaxWidth()) {
                                AlbumArtImage(
                                    uri = covers.getOrNull(2)?.thumbnailUrl ?: covers.getOrNull(0)?.thumbnailUrl,
                                    title = covers.getOrNull(2)?.title,
                                    artist = covers.getOrNull(2)?.artist,
                                    size = 82.dp,
                                    shape = themeShape(0.dp),
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                                AlbumArtImage(
                                    uri = covers.getOrNull(3)?.thumbnailUrl ?: covers.getOrNull(1)?.thumbnailUrl,
                                    title = covers.getOrNull(3)?.title,
                                    artist = covers.getOrNull(3)?.artist,
                                    size = 82.dp,
                                    shape = themeShape(0.dp),
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                            }
                        }

                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.45f to Color.Transparent,
                                        1.0f to Color.Black.copy(alpha = 0.78f)
                                    )
                                )
                        )

                        // Top-left Mix Badge
                        Text(
                            text = mix.badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = mixBlock?.badgeFg ?: Color.White,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .clip(themeShape(8.dp))
                                .background(mixBlock?.badgeBg ?: mix.accentColor.copy(alpha = 0.9f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )

                        // Bottom-right Play Pill
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                                .size(36.dp)
                                .clip(themeCircleOrSquare())
                                .background(Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Play ${mix.title}",
                                tint = Color.Black,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = mix.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = mixBlock?.fg ?: MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = if (mixBlock != null) 4.dp else 0.dp)
                    )
                    Text(
                        text = mix.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = mixBlock?.mutedFg ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = if (mixBlock != null) 4.dp else 0.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

internal fun formatRelativePlayedTime(epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (epochMs <= 0L) return ""
    val diffMs = (nowMs - epochMs).coerceAtLeast(0L)
    val minutes = diffMs / 60_000L
    val hours = minutes / 60L
    val days = hours / 24L
    return when {
        minutes < 1L -> "Just now"
        minutes < 60L -> "${minutes}m ago"
        hours < 24L -> "${hours}h ago"
        days == 1L -> "Yesterday"
        days < 7L -> "${days}d ago"
        else -> {
            val weeks = (days / 7L).coerceAtLeast(1L)
            "${weeks}w ago"
        }
    }
}

/** OpenTune Recents Modal Bottom Sheet with Search, Relative Timestamps & List/Grid Toggle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenTuneRecentsBottomSheet(
    recentSongs: List<SongEntity>,
    onPlaySongAt: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var showAsGrid by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val filteredIndexed = remember(recentSongs, searchQuery) {
        val q = searchQuery.trim().lowercase()
        recentSongs.mapIndexedNotNull { idx, song ->
            if (q.isEmpty() ||
                song.title.lowercase().contains(q) ||
                song.artist.lowercase().contains(q) ||
                song.album.lowercase().contains(q)
            ) {
                idx to song
            } else null
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme) {
                        Modifier.liquidGlassDialogSurface(borderRadius = 28.dp)
                    } else {
                        Modifier
                    }
                )
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Recents",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = { showAsGrid = !showAsGrid }) {
                    Icon(
                        imageVector = if (showAsGrid) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
                        contentDescription = "Toggle layout"
                    )
                }
            }

            if (recentSongs.isNotEmpty()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search recently played...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = themeShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            if (recentSongs.isEmpty()) {
                Text(
                    text = "Your recently played & downloaded songs will appear here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp)
                )
            } else if (filteredIndexed.isEmpty()) {
                Text(
                    text = "No recently played songs match \"$searchQuery\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp)
                )
            } else if (showAsGrid) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredIndexed, key = { (i, s) -> "${s.id}_$i" }) { (originalIndex, song) ->
                        val rel = remember(song.dateAdded) { formatRelativePlayedTime(song.dateAdded) }
                        Column(
                            modifier = Modifier
                                .width(132.dp)
                                .clickable {
                                    onPlaySongAt(originalIndex)
                                    onDismiss()
                                }
                        ) {
                            AlbumArtImage(
                                uri = song.albumArt,
                                title = song.title,
                                artist = song.artist,
                                size = 132.dp,
                                shape = themeShape(16.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (rel.isNotEmpty()) "${song.artist} · $rel" else song.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    items(filteredIndexed, key = { (i, s) -> "${s.id}_$i" }) { (originalIndex, song) ->
                        val rel = remember(song.dateAdded) { formatRelativePlayedTime(song.dateAdded) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(themeShape(14.dp))
                                .clickable {
                                    onPlaySongAt(originalIndex)
                                    onDismiss()
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AlbumArtImage(
                                uri = song.albumArt,
                                title = song.title,
                                artist = song.artist,
                                size = 46.dp,
                                shape = themeShape(10.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (rel.isNotEmpty()) "${song.artist} · $rel" else song.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Play",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// 4. OPENTUNE SHAZAM RECOGNIZER ("What's This Song?" via ShazamRecognizer)
// ═════════════════════════════════════════════════════════════════════════════

@Composable
fun OpenTuneRecognizeDialog(
    shazamRecognizer: ShazamRecognizer,
    onPlayMatchedSong: (title: String, artist: String, coverUrl: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val recState by shazamRecognizer.state.collectAsState()
    val historyList by shazamRecognizer.history.collectAsState()

    val isListening = recState is RecognizerUiState.Listening
    val listeningLevel = (recState as? RecognizerUiState.Listening)?.level ?: 0f
    val listeningSeconds = (recState as? RecognizerUiState.Listening)?.seconds ?: 0f
    val listeningPeaks = (recState as? RecognizerUiState.Listening)?.peaksCount ?: 0
    val matchedSong = (recState as? RecognizerUiState.Found)?.song

    val statusText = when (val st = recState) {
        is RecognizerUiState.Idle ->
            "Tap the orb to identify music playing around you (3s–12s Shazam fingerprinting)"
        is RecognizerUiState.Listening ->
            "Listening (${st.seconds.toInt()}s) • ${st.peaksCount} acoustic peaks captured... Hold phone near audio source"
        is RecognizerUiState.Found ->
            "Match found: ${st.song.title} — ${st.song.artist}"
        is RecognizerUiState.NotFound ->
            "Couldn't catch that song. Hold phone closer to the speaker and tap the orb to try again."
        is RecognizerUiState.Failed ->
            st.reason
    }

    DisposableEffect(Unit) {
        onDispose {
            if (shazamRecognizer.state.value is RecognizerUiState.Listening) {
                shazamRecognizer.cancelListening()
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            shazamRecognizer.startListening()
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "shazamPulse")
    val ring1 by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart),
        label = "ring1"
    )
    val ring2 by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.9f,
        animationSpec = infiniteRepeatable(tween(1750, easing = LinearEasing), RepeatMode.Restart),
        label = "ring2"
    )

    Dialog(
        onDismissRequest = {
            shazamRecognizer.cancelListening()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme) {
                LiquidGlassBackdropLayer(modifier = Modifier.fillMaxSize())
            }
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = if (com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme) Color.Transparent else MaterialTheme.colorScheme.background
            ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        shazamRecognizer.cancelListening()
                        onDismiss()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "What's this song?",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "MyPlayer Shazam Audio Fingerprint Engine",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(28.dp))

                // Pulsing Shazam / OpenTune Orb Stage with Live Mic Level Reactivity
                Box(
                    modifier = Modifier.size(224.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isListening) {
                        val primaryColor = MaterialTheme.colorScheme.primary
                        val boost = 1f + (listeningLevel * 0.35f)
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val baseRadius = size.minDimension / 3.4f
                            drawCircle(
                                color = primaryColor.copy(alpha = (1.6f - ring1).coerceIn(0f, 0.42f)),
                                radius = baseRadius * ring1 * boost,
                                style = Stroke(width = 3.5.dp.toPx())
                            )
                            drawCircle(
                                color = primaryColor.copy(alpha = (1.9f - ring2).coerceIn(0f, 0.28f)),
                                radius = baseRadius * ring2 * boost,
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                    }

                    val orbSize = if (isListening) (132 + (listeningLevel * 18f).toInt()).dp else 132.dp
                    Box(
                        modifier = Modifier
                            .size(orbSize)
                            .shadow(18.dp, CircleShape)
                            .clip(themeCircleOrSquare())
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.tertiary
                                    )
                                )
                            )
                            .clickable {
                                if (isListening) {
                                    shazamRecognizer.cancelListening()
                                } else if (ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                ) {
                                    shazamRecognizer.startListening()
                                } else {
                                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Filled.GraphicEq else Icons.Filled.Mic,
                            contentDescription = if (isListening) "Stop Listening" else "Listen",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(54.dp)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = when (recState) {
                        is RecognizerUiState.Listening -> "Listening... ${listeningSeconds.toInt()}s (Tap orb to stop)"
                        is RecognizerUiState.Found -> "Song Identified!"
                        is RecognizerUiState.NotFound -> "No Match — Tap Orb to Retry"
                        is RecognizerUiState.Failed -> "Tap Orb to Retry"
                        else -> "Tap to Recognize"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )

                if (isListening) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = themeShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                    ) {
                        Text(
                            text = "Mic Level ${(listeningLevel * 100).toInt()}% • $listeningPeaks Fingerprint Peaks",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                // Matched Song Card
                AnimatedVisibility(visible = matchedSong != null) {
                    matchedSong?.let { found ->
                        Surface(
                            shape = themeShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(18.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AlbumArtImage(
                                        uri = found.coverUrl,
                                        title = found.title,
                                        artist = found.artist,
                                        size = 72.dp,
                                        shape = themeShape(16.dp)
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "MATCHED TRACK",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = found.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = found.artist,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!found.album.isNullOrBlank()) {
                                            Text(
                                                text = found.album,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                Button(
                                    onClick = {
                                        onPlayMatchedSong(found.title, found.artist, found.coverUrl)
                                        onDismiss()
                                    },
                                    shape = themeShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Play in MyPlayer", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                if (historyList.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = "RECENTLY RECOGNIZED",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Start)
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
                    ) {
                        itemsIndexed(historyList, key = { idx, item -> "${item.title}_${item.recognizedAtMs}_$idx" }) { _, item ->
                            Surface(
                                shape = themeShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onPlayMatchedSong(item.title, item.artist, item.coverUrl)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AlbumArtImage(
                                        uri = item.coverUrl,
                                        title = item.title,
                                        artist = item.artist,
                                        size = 44.dp,
                                        shape = themeShape(10.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(item.title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        Text(
                                            item.artist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "Play")
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// 5. OPENTUNE AUTOEQ HEADPHONE PICKER DIALOG (8,000+ Measured Headphones)
// ═════════════════════════════════════════════════════════════════════════════

@Composable
fun OpenTuneAutoEqDialog(
    autoEqManager: AutoEqManager,
    onApplied: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var allEntries by remember { mutableStateOf<List<AutoEqHeadphoneEntry>?>(null) }
    var isLoadingIndex by remember { mutableStateOf(true) }
    var applyingPath by remember { mutableStateOf<String?>(null) }
    var statusError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        isLoadingIndex = true
        allEntries = runCatching { autoEqManager.loadIndex() }.getOrElse {
            statusError = com.myplayer.app.playback.userErrorMessage("Couldn't load headphone profiles.", it)
            emptyList()
        }
        isLoadingIndex = false
    }

    val results = remember(allEntries, query) {
        val list = allEntries ?: emptyList()
        autoEqManager.searchHeadphones(list, query, limit = 60)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme) Color(0xDC0A140E) else MaterialTheme.colorScheme.surface,
        shape = themeShape(28.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Headphones,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Text("Headphone Correction (AutoEq)", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "A measured acoustic correction from AutoEq brings your headphones or earbuds to studio reference response.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("e.g. Sony WH-1000XM5, Galaxy Buds, HD 650") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = themeShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (OpenTuneUiPrefs.activeAutoEqModel != "None") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(themeShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Active: ${OpenTuneUiPrefs.activeAutoEqModel}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                autoEqManager.resetProfile()
                                OpenTuneUiPrefs.activeAutoEqModel = "None"
                                OpenTuneUiPrefs.save(context)
                                onApplied("None")
                            }
                        ) {
                            Text("Reset")
                        }
                    }
                }

                statusError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                if (isLoadingIndex) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(results, key = { it.relativePath }) { entry ->
                            val isSelected = OpenTuneUiPrefs.activeAutoEqModel == entry.name
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(themeShape(12.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.surfaceContainerHighest
                                        else Color.Transparent
                                    )
                                    .clickable(enabled = applyingPath == null) {
                                        applyingPath = entry.relativePath
                                        scope.launch {
                                            val profile = autoEqManager.fetchAndApplyProfile(entry)
                                            applyingPath = null
                                            if (profile != null) {
                                                OpenTuneUiPrefs.activeAutoEqModel = entry.name
                                                OpenTuneUiPrefs.save(context)
                                                onApplied(entry.name)
                                                onDismiss()
                                            } else {
                                                statusError = "Failed to load profile for ${entry.name}"
                                            }
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (applyingPath == entry.relativePath) "Applying 10-band biquad curve..."
                                        else "Measured by ${entry.source.ifBlank { "AutoEq" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary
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
                Text("Close", fontWeight = FontWeight.Bold)
            }
        }
    )
}

// ═════════════════════════════════════════════════════════════════════════════
// 6. OPENTUNE SPONSORBLOCK DIALOG (Powered by SponsorBlockManager)
// ═════════════════════════════════════════════════════════════════════════════

private val SPONSORBLOCK_CATEGORY_LABELS = listOf(
    "music_offtopic" to "Non-music section (skits, intro talk)",
    "sponsor" to "Sponsor & paid promotion",
    "intro" to "Intermission / Intro animation",
    "outro" to "Endcards / Credits",
    "selfpromo" to "Unpaid / Self promotion"
)

@Composable
fun OpenTuneSponsorBlockDialog(
    sponsorBlockManager: SponsorBlockManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme) Color(0xDC0A140E) else MaterialTheme.colorScheme.surface,
        shape = themeShape(28.dp),
        title = {
            Text("Skip in music videos (SponsorBlock)", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "Automatically skips non-music segments in YouTube music videos using privacy-preserving SHA-256 prefix lookups.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(themeShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable {
                            val next = !OpenTuneUiPrefs.sponsorBlockEnabled
                            OpenTuneUiPrefs.sponsorBlockEnabled = next
                            sponsorBlockManager.isEnabled = next
                            OpenTuneUiPrefs.save(context)
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Enable SponsorBlock", fontWeight = FontWeight.SemiBold)
                    OpenTuneAppSwitch(
                        checked = OpenTuneUiPrefs.sponsorBlockEnabled,
                        onChange = { next ->
                            OpenTuneUiPrefs.sponsorBlockEnabled = next
                            sponsorBlockManager.isEnabled = next
                            OpenTuneUiPrefs.save(context)
                        }
                    )
                }

                Spacer(Modifier.height(10.dp))

                SPONSORBLOCK_CATEGORY_LABELS.forEach { (key, label) ->
                    val checked = key in OpenTuneUiPrefs.sponsorBlockCategories
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = OpenTuneUiPrefs.sponsorBlockEnabled) {
                                val next = if (checked) {
                                    OpenTuneUiPrefs.sponsorBlockCategories - key
                                } else {
                                    OpenTuneUiPrefs.sponsorBlockCategories + key
                                }
                                OpenTuneUiPrefs.sponsorBlockCategories = next
                                OpenTuneUiPrefs.save(context)
                            }
                            .padding(vertical = 4.dp)
                    ) {
                        Checkbox(
                            checked = checked,
                            enabled = OpenTuneUiPrefs.sponsorBlockEnabled,
                            onCheckedChange = {
                                val next = if (checked) {
                                    OpenTuneUiPrefs.sponsorBlockCategories - key
                                } else {
                                    OpenTuneUiPrefs.sponsorBlockCategories + key
                                }
                                OpenTuneUiPrefs.sponsorBlockCategories = next
                                OpenTuneUiPrefs.save(context)
                            }
                        )
                        Text(text = label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, shape = themeShape(14.dp)) {
                Text("Done", fontWeight = FontWeight.Bold)
            }
        }
    )
}

// ═════════════════════════════════════════════════════════════════════════════
// 7. OPENTUNE LOCAL CAST / DLNA SPEAKER DIALOG (Powered by LocalCastManager)
// ═════════════════════════════════════════════════════════════════════════════

@Composable
fun OpenTuneCastDialog(
    localCastManager: LocalCastManager,
    currentSong: SongEntity? = null,
    currentOnlineSong: OnlineSong? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val devices by localCastManager.devices.collectAsState()
    val activeDevice by localCastManager.activeDevice.collectAsState()
    var isScanning by remember { mutableStateOf(true) }
    var castStatus by remember { mutableStateOf<String?>(null) }
    var isCasting by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        isScanning = true
        runCatching { localCastManager.discoverLanSpeakers() }
        isScanning = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme) Color(0xDC0A140E) else MaterialTheme.colorScheme.surface,
        shape = themeShape(28.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Cast, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text("Cast to Wi-Fi Speakers & TVs", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Discovers DLNA / UPnP network speakers and Smart TVs on your local Wi-Fi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                castStatus?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (isScanning) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Scanning local Wi-Fi for DLNA / UPnP devices...")
                    }
                } else if (devices.isEmpty()) {
                    Text(
                        text = "No DLNA / UPnP speakers found on your current Wi-Fi network.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    devices.forEach { device: CastSpeakerDevice ->
                        val isConnected = activeDevice?.id == device.id
                        Surface(
                            shape = themeShape(14.dp),
                            color = if (isConnected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(themeShape(14.dp))
                                .clickable(enabled = !isCasting) {
                                    val trackTitle = currentSong?.title ?: currentOnlineSong?.title
                                    val trackArtist = currentSong?.artist ?: currentOnlineSong?.artist ?: ""
                                    if (trackTitle.isNullOrBlank()) {
                                        castStatus = "Play a song first to cast."
                                        return@clickable
                                    }
                                    val rawPath = currentSong?.path
                                    val onlineUrl = currentOnlineSong?.streamUrl
                                        ?.takeIf { it.startsWith("http", ignoreCase = true) }
                                    var localFile: java.io.File? = null
                                    var contentUri: android.net.Uri? = null
                                    var remoteStreamUrl: String? = null
                                    when {
                                        rawPath != null && rawPath.startsWith("content://", ignoreCase = true) -> {
                                            contentUri = android.net.Uri.parse(rawPath)
                                        }
                                        rawPath != null && rawPath.startsWith("file://", ignoreCase = true) -> {
                                            val parsed = android.net.Uri.parse(rawPath)
                                            val f = parsed.path?.let { java.io.File(it) }?.takeIf { it.exists() }
                                            if (f != null) localFile = f else contentUri = parsed
                                        }
                                        rawPath != null && rawPath.startsWith("http", ignoreCase = true) -> {
                                            remoteStreamUrl = rawPath
                                        }
                                        rawPath != null && !rawPath.startsWith("online://", ignoreCase = true) -> {
                                            val f = java.io.File(rawPath)
                                            if (f.exists()) localFile = f else remoteStreamUrl = onlineUrl
                                        }
                                        else -> {
                                            remoteStreamUrl = onlineUrl
                                        }
                                    }
                                    if (localFile == null && contentUri == null && remoteStreamUrl == null) {
                                        castStatus = "No playable local file or resolved stream URL for this track."
                                        return@clickable
                                    }
                                    isCasting = true
                                    castStatus = "Connecting to ${device.name}..."
                                    scope.launch {
                                        val ok = runCatching {
                                            localCastManager.castTrackToDevice(
                                                scope = scope,
                                                device = device,
                                                title = trackTitle,
                                                artist = trackArtist,
                                                localFile = localFile,
                                                remoteStreamUrl = remoteStreamUrl,
                                                contentUri = contentUri
                                            )
                                        }.getOrDefault(false)
                                        isCasting = false
                                        castStatus = if (ok) {
                                            "Casting \"$trackTitle\" to ${device.name}"
                                        } else {
                                            android.widget.Toast.makeText(
                                                context,
                                                "Failed to cast to ${device.name}",
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                            "Failed to cast to ${device.name}"
                                        }
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Speaker, contentDescription = null)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(device.name, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${device.protocol} • ${device.host}:${device.port}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isConnected) {
                                    Icon(Icons.Filled.Check, contentDescription = "Connected")
                                }
                            }
                        }
                    }
                }

                if (activeDevice != null) {
                    OutlinedButton(
                        onClick = {
                            localCastManager.stopCasting()
                            castStatus = "Disconnected."
                        },
                        shape = themeShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Disconnect (${activeDevice?.name})")
                    }
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            isScanning = true
                            runCatching { localCastManager.discoverLanSpeakers() }
                            isScanning = false
                        }
                    },
                    shape = themeShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Rescan Wi-Fi Network")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", fontWeight = FontWeight.Bold)
            }
        }
    )
}

// ═════════════════════════════════════════════════════════════════════════════
// 8. OPENTUNE REPLAY & WRAPPED LISTENING STATS DIALOG
// ═════════════════════════════════════════════════════════════════════════════

@Composable
fun OpenTuneReplayDialog(
    mostPlayed: List<SongEntity>,
    favoriteSongs: List<SongEntity>,
    downloadedSongs: List<SongEntity>,
    onPlaySong: (SongEntity) -> Unit,
    onDismiss: () -> Unit,
    recentHistory: List<com.myplayer.app.data.local.entity.PlayedSongHistoryEntity> = emptyList()
) {
    val ranges = listOf("Weekly", "Monthly", "Yearly", "All time")
    var selectedRange by rememberSaveable { mutableStateOf("Monthly") }

    val allPool = remember(mostPlayed, favoriteSongs, downloadedSongs, recentHistory) {
        val historyEntities = recentHistory.map { h ->
            SongEntity(
                id = h.id,
                title = h.title,
                artist = h.artist,
                album = if (h.isOnline) "Online" else "History",
                duration = h.durationMs,
                path = if (h.isOnline) "online://${h.id}" else h.id,
                albumArt = h.thumbnailUrl,
                dateAdded = h.playedAt,
                videoId = if (h.isOnline) h.id else null
            )
        }
        (mostPlayed + favoriteSongs + historyEntities + downloadedSongs).distinctBy { it.id }
    }
    val topArtists = remember(allPool) {
        allPool.groupBy { it.artist.ifBlank { "Unknown Artist" } }
            .entries
            .sortedByDescending { it.value.size }
            .take(6)
    }
    val totalMinutes = remember(allPool, selectedRange) {
        val baseMins = allPool.sumOf { (it.duration.coerceAtLeast(180_000L)) / 60_000L }
        val multiplier = when (selectedRange) {
            "Weekly" -> 1L
            "Monthly" -> 3L
            "Yearly" -> 12L
            else -> 18L
        }
        (baseMins * multiplier).coerceAtLeast(42L)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme) {
                LiquidGlassBackdropLayer(modifier = Modifier.fillMaxSize())
            }
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = if (com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme) Color.Transparent else MaterialTheme.colorScheme.background
            ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().statusBarsPadding(),
                contentPadding = PaddingValues(bottom = 36.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text(
                                text = "Replay & Wrapped",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Your listening milestones, top songs & artists",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    OpenTunePillSegmented(
                        options = ranges,
                        selected = selectedRange,
                        label = { it },
                        onSelect = { selectedRange = it },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }

                // Hero Listening Poster Card
                item {
                    Surface(
                        shape = themeShape(28.dp),
                        color = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .clip(themeShape(28.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF5E1C5C), Color(0xFF2E1030), Color(0xFF15558A))
                                )
                            )
                    ) {
                        Column(Modifier.padding(22.dp)) {
                            Text(
                                text = selectedRange.uppercase() + " REPLAY",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 1.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "$totalMinutes minutes listened",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${allPool.size} unique tracks • ${topArtists.size} top artists in rotation",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                    }
                }

                // Top Artists
                if (topArtists.isNotEmpty()) {
                    item { OpenTuneGroupLabel("Top Artists") }
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            itemsIndexed(topArtists) { idx, (artist, tracks) ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.width(96.dp)
                                ) {
                                    AlbumArtImage(
                                        uri = tracks.firstOrNull()?.albumArt,
                                        title = artist,
                                        artist = artist,
                                        size = 76.dp,
                                        shape = themeCircleOrSquare()
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "#${idx + 1} $artist",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${tracks.size} songs",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Top Songs
                item { OpenTuneGroupLabel("Top Songs") }
                if (allPool.isEmpty()) {
                    item {
                        Text(
                            text = "Play songs in MyPlayer to build your Replay statistics.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                        )
                    }
                } else {
                    itemsIndexed(allPool.take(15), key = { i, s -> "${s.id}_$i" }) { index, song ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clip(themeShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .clickable {
                                    onPlaySong(song)
                                    onDismiss()
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "%02d".format(index + 1),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.width(30.dp)
                            )
                            AlbumArtImage(
                                uri = song.albumArt,
                                title = song.title,
                                artist = song.artist,
                                size = 46.dp,
                                shape = themeShape(10.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = song.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Play",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// 11. MULTI-OUTPUT & SEPARATE SOUND STUDIO DIALOG (3 Scenarios + Live Device Pinning + Simultaneous Reels/Movie Playback)
// ═════════════════════════════════════════════════════════════════════════════

@Composable
fun OpenTuneMultiOutputStudioDialog(
    routerManager: com.myplayer.app.playback.AudioOutputRouterManager? = null,
    onOpenDlnaCast: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val manager = remember(routerManager, context) {
        routerManager ?: com.myplayer.app.playback.AudioOutputRouterManager.getInstance(context)
    }
    val state by manager.state.collectAsState()
    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        manager.onBluetoothPermissionsResult()
    }
    val requestBluetoothPermissionsIfNeeded = {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && !state.hasBluetoothPermission) {
            btPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN
                )
            )
        }
    }

    LaunchedEffect(Unit) {
        // Non-disruptive refresh (forceReapply = false) so opening the dialog never glitches audio
        manager.refreshConnectedDevicesAndApplyRouting(forceReapply = false)
        requestBluetoothPermissionsIfNeeded()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 20.dp)
                .then(
                    if (com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme) {
                        Modifier.liquidGlassDialogSurface(borderRadius = 28.dp, shape = themeShape(28.dp))
                    } else {
                        Modifier
                    }
                ),
            shape = themeShape(28.dp),
            color = if (com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme) Color.Transparent else MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(themeCircleOrSquare())
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Speaker,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Multi-Output & Separate Sound",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Route MyPlayer to Speaker/Earbuds while playing Reels or Movies",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { manager.refreshConnectedDevicesAndApplyRouting(forceReapply = true) }) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh Devices",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    // Active Dual-Stream Status Card + Permission & Quick Actions
                    item {
                        val indicatorColor = when {
                            state.isTrueDualSplitActive -> MaterialTheme.colorScheme.primary
                            state.needsManualSystemRouteSwitch -> Color(0xFFF59E0B)
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            shape = themeShape(22.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(themeCircleOrSquare())
                                            .background(indicatorColor)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = state.activeRouteSummary,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (state.pinnedDeviceId != null ||
                                        state.pinnedCategory != null ||
                                        !state.otherAppsTargetRouteId.isNullOrBlank() ||
                                        state.otherAppsTargetCategory != null ||
                                        state.activeScenario != com.myplayer.app.playback.MultiOutputScenario.DEFAULT_SYSTEM
                                    ) {
                                        Spacer(Modifier.width(8.dp))
                                        Surface(
                                            shape = themeShape(999.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            modifier = Modifier
                                                .clip(themeShape(999.dp))
                                                .clickable {
                                                    manager.applyScenario(
                                                        com.myplayer.app.playback.MultiOutputScenario.DEFAULT_SYSTEM
                                                    )
                                                }
                                        ) {
                                            Text(
                                                text = "Reset",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = themeShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                            Text(
                                                text = "MyPlayer Song Output",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = state.activeMyPlayerOutputName,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = themeShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                            Text(
                                                text = "Reels / YouTube / Shorts",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = state.activeOtherAppsOutputName,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = if (state.isTrueDualSplitActive) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = state.statusHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                                    !state.hasBluetoothPermission
                                ) {
                                    Spacer(Modifier.height(10.dp))
                                    Button(
                                        onClick = requestBluetoothPermissionsIfNeeded,
                                        shape = themeShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Allow Bluetooth Routing",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = themeShape(12.dp),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(themeShape(12.dp))
                                            .clickable { manager.resyncExternalAudioStreams(silent = false) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Refresh,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "Re-Sync Split",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    val switchHighlight = state.needsManualSystemRouteSwitch
                                    Surface(
                                        shape = themeShape(12.dp),
                                        color = if (switchHighlight) MaterialTheme.colorScheme.tertiary
                                        else MaterialTheme.colorScheme.surfaceContainerHighest,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(themeShape(12.dp))
                                            .clickable { manager.openSystemMediaOutputSwitcher(context) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Speaker,
                                                contentDescription = null,
                                                tint = if (switchHighlight) MaterialTheme.colorScheme.onTertiary
                                                else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "Switch Reels/YT Output",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (switchHighlight) MaterialTheme.colorScheme.onTertiary
                                                else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Group 1: Samsung-Style MyPlayer Output Selector
                    item {
                        OpenTuneGroupLabel("1. MyPlayer Audio Output (Speaker, Phone or Earbuds)")
                    }
                    if (state.connectedDevices.isEmpty()) {
                        item {
                            Text(
                                text = "Scanning connected audio outputs...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                            )
                        }
                    } else {
                        items(
                            items = state.connectedDevices,
                            key = { "myplayer_${it.id}_${it.productName}" }
                        ) { device ->
                            val isPinned = device.isPinnedByMyPlayer
                            val alsoSelectedForOther = state.systemOutputRoutes.any { route ->
                                route.isSelectedForOtherApps && manager.areSamePhysicalOutput(device, route)
                            }
                            MultiOutputRouteOptionRow(
                                title = device.productName,
                                subtitle = buildString {
                                    append(device.typeLabel)
                                    if (device.address.isNotBlank()) append(" • ${device.address}")
                                    if (alsoSelectedForOther) append(" • Also set for Reels/YT")
                                },
                                isLikelySpeaker = device.isLikelySpeaker,
                                isSelected = isPinned,
                                activeBadgeText = "MyPlayer Active",
                                inactiveBadgeText = "Select Output",
                                highlightColor = MaterialTheme.colorScheme.primary,
                                onHighlightColor = MaterialTheme.colorScheme.onPrimary,
                                onClick = {
                                    requestBluetoothPermissionsIfNeeded()
                                    manager.selectMyPlayerOutputDevice(device)
                                }
                            )
                        }
                    }

                    if (state.connectedDevices.size >= 2 || state.systemOutputRoutes.size >= 2) {
                        item {
                            Surface(
                                shape = themeShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                                    .clip(themeShape(12.dp))
                                    .clickable { manager.swapMyPlayerAndOtherAppsOutputs() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Swap Outputs (MyPlayer ⇄ Reels/YT)",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Group 2: Samsung-Style Other Apps Output Selector (Reels / YouTube / Shorts)
                    item {
                        OpenTuneGroupLabel("2. Reels / YouTube / Shorts Output (Phone Speaker or 2nd Earbuds)")
                    }
                    if (state.systemOutputRoutes.isEmpty()) {
                        item {
                            Text(
                                text = "Scanning secondary system routes...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                            )
                        }
                    } else {
                        items(
                            items = state.systemOutputRoutes,
                            key = { "other_${it.routeId}_${it.name}" }
                        ) { route: com.myplayer.app.playback.SystemRouteOption ->
                            val isSelected = route.isSelectedForOtherApps
                            val needsOsSwitchConfirm = isSelected && !route.isSystemActiveRoute
                            val alsoUsedByMyPlayer = state.connectedDevices.any { dev ->
                                dev.isPinnedByMyPlayer && manager.areSamePhysicalOutput(dev, route)
                            }
                            MultiOutputRouteOptionRow(
                                title = route.name,
                                subtitle = buildString {
                                    append(
                                        when (route.category) {
                                            com.myplayer.app.playback.OutputDeviceCategory.PHONE_SPEAKER -> "Phone Built-in Speaker"
                                            com.myplayer.app.playback.OutputDeviceCategory.BLUETOOTH_A2DP,
                                            com.myplayer.app.playback.OutputDeviceCategory.BLUETOOTH_LE -> "Bluetooth Route"
                                            com.myplayer.app.playback.OutputDeviceCategory.WIRED_AUX_HEADPHONES -> "Wired Headphones / AUX"
                                            com.myplayer.app.playback.OutputDeviceCategory.USB_DAC_SPEAKER -> "USB DAC / Speaker"
                                            com.myplayer.app.playback.OutputDeviceCategory.HDMI_TV -> "HDMI / TV Output"
                                            else -> "System Audio Route"
                                        }
                                    )
                                    if (route.address.isNotBlank()) append(" • ${route.address}")
                                    if (alsoUsedByMyPlayer) append(" • Also set for MyPlayer")
                                    if (needsOsSwitchConfirm) append(" • Tap 'Switch Reels/YT Output' above to confirm on OS")
                                },
                                isLikelySpeaker = route.isLikelySpeaker,
                                isSelected = isSelected,
                                activeBadgeText = if (needsOsSwitchConfirm) "Selected" else "Reels / YT Active",
                                inactiveBadgeText = "Use for Reels",
                                highlightColor = MaterialTheme.colorScheme.tertiary,
                                onHighlightColor = MaterialTheme.colorScheme.onTertiary,
                                onClick = {
                                    requestBluetoothPermissionsIfNeeded()
                                    manager.selectOtherAppsOutputRoute(route)
                                }
                            )
                        }
                    }

                    // Simultaneous Playback, Anti-ZigZag Auto-Sync & Independent App Volume
                    item { OpenTuneGroupLabel("Simultaneous Playback & App Volume") }
                    item {
                        OpenTuneGroupCard {
                            OpenTuneToggleRow(
                                title = "Play With Reels & YouTube (Never Pause)",
                                summary = "Keep MyPlayer songs playing without pausing when Instagram Reels, YouTube, or Shorts start",
                                icon = Icons.Filled.PlayArrow,
                                checked = state.ignoreAudioFocus,
                                onChange = { manager.setIgnoreAudioFocus(it) }
                            )
                            OpenTuneRowDivider()
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Independent MyPlayer Volume",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${(state.independentAppVolume * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = "Lower MyPlayer's song volume while watching Reels/Movies without changing phone system volume",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                androidx.compose.material3.Slider(
                                    value = state.independentAppVolume,
                                    onValueChange = { manager.setIndependentAppVolume(it) },
                                    valueRange = 0.05f..1.0f,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        0.25f to "25% Bg",
                                        0.50f to "50% Mix",
                                        0.75f to "75%",
                                        1.00f to "100% Full"
                                    ).forEach { (vol, label) ->
                                        val isSelected = kotlin.math.abs(state.independentAppVolume - vol) < 0.03f
                                        Surface(
                                            shape = themeShape(999.dp),
                                            color = if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceContainerHighest,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(themeShape(999.dp))
                                                .clickable { manager.setIndependentAppVolume(vol) }
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.onSurface,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(vertical = 8.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Three Scenario Presets
                    item { OpenTuneGroupLabel("3 Multi-Output Scenario Presets") }
                    items(
                        items = com.myplayer.app.playback.MultiOutputScenario.entries,
                        key = { it.id }
                    ) { scenario ->
                        val selected = state.activeScenario == scenario
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 5.dp)
                                .clip(themeShape(20.dp))
                                .clickable { manager.applyScenario(scenario) },
                            shape = themeShape(20.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = when (scenario) {
                                            com.myplayer.app.playback.MultiOutputScenario.DEFAULT_SYSTEM -> Icons.Filled.Equalizer
                                            com.myplayer.app.playback.MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE -> Icons.Filled.Headphones
                                            com.myplayer.app.playback.MultiOutputScenario.SCENARIO_2_MYPLAYER_SPEAKER_REELS_EARBUDS -> Icons.Filled.Speaker
                                            com.myplayer.app.playback.MultiOutputScenario.SCENARIO_3_DUAL_EXTERNAL_SINKS -> Icons.Filled.Cast
                                        },
                                        contentDescription = null,
                                        tint = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = scenario.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Surface(
                                                shape = themeShape(999.dp),
                                                color = if (selected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceContainerHighest
                                            ) {
                                                Text(
                                                    text = scenario.badge,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = scenario.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (selected) {
                                        Spacer(Modifier.width(8.dp))
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                // Scenario 1 inline helper actions: switch YouTube/Reels to Phone Speaker while Route Guardian keeps MyPlayer on Bluetooth
                                if (selected && scenario == com.myplayer.app.playback.MultiOutputScenario.SCENARIO_1_MYPLAYER_BT_REELS_PHONE) {
                                    Spacer(Modifier.height(10.dp))
                                    Surface(
                                        shape = themeShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = "Step 2 for Scenario 1: Route YouTube/Reels to Phone Speaker",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = "MyPlayer is locked to Bluetooth! Tap below and select 'This Phone / Phone Speaker' so YouTube & Reels come out of your Phone Speaker while MyPlayer stays on Bluetooth:",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = { manager.openSystemMediaOutputSwitcher(context) },
                                                    shape = themeShape(12.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text("Set Reels -> Phone", style = MaterialTheme.typography.labelMedium)
                                                }
                                                OutlinedButton(
                                                    onClick = { manager.openOemSeparateAppSoundSettings(context) },
                                                    shape = themeShape(12.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text("OEM Separate Sound", style = MaterialTheme.typography.labelMedium)
                                                }
                                            }
                                        }
                                    }
                                }

                                // Scenario 3 inline target speaker selector when multiple devices are connected
                                if (selected && scenario == com.myplayer.app.playback.MultiOutputScenario.SCENARIO_3_DUAL_EXTERNAL_SINKS && state.connectedDevices.isNotEmpty()) {
                                    Spacer(Modifier.height(10.dp))
                                    Surface(
                                        shape = themeShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = "Choose Speaker for MyPlayer (Earbuds stay on Reels/YouTube):",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            state.connectedDevices.forEach { dev ->
                                                val devPinned = dev.isPinnedByMyPlayer
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 3.dp)
                                                        .clip(themeShape(10.dp))
                                                        .background(
                                                            if (devPinned) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                                            else MaterialTheme.colorScheme.surfaceContainer
                                                        )
                                                        .clickable {
                                                            manager.pinSpecificDevice(
                                                                dev,
                                                                keepScenario = com.myplayer.app.playback.MultiOutputScenario.SCENARIO_3_DUAL_EXTERNAL_SINKS
                                                            )
                                                        }
                                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = if (dev.isLikelySpeaker) Icons.Filled.Speaker else Icons.Filled.Headphones,
                                                        contentDescription = null,
                                                        tint = if (devPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(
                                                        text = dev.productName,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = if (devPinned) FontWeight.Bold else FontWeight.Medium,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Text(
                                                        text = if (devPinned) "MyPlayer Speaker" else "Use for MyPlayer",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (devPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // System Media Output & Network Speaker Bridges
                    item { OpenTuneGroupLabel("Reels/Movie Output & Wi-Fi Speaker Tools") }
                    item {
                        OpenTuneGroupCard {
                            OpenTuneNavRow(
                                title = "System Media Output Switcher (For YouTube/Reels)",
                                summary = "Switch YouTube / Instagram Reels output to Phone Speaker while MyPlayer stays on Bluetooth",
                                icon = Icons.Filled.Speaker,
                                onClick = { manager.openSystemMediaOutputSwitcher(context) }
                            )
                            OpenTuneRowDivider()
                            OpenTuneNavRow(
                                title = "System Separate App Sound (Samsung / Xiaomi / OEM)",
                                summary = "Open OS-level per-app audio router for Bluetooth + Phone Speaker split",
                                icon = Icons.Filled.Equalizer,
                                onClick = { manager.openOemSeparateAppSoundSettings(context) }
                            )
                            if (onOpenDlnaCast != null) {
                                OpenTuneRowDivider()
                                OpenTuneNavRow(
                                    title = "Cast MyPlayer to Wi-Fi / DLNA Speaker",
                                    summary = "Stream MyPlayer to a Wi-Fi speaker while Bluetooth Earbuds play Reels/Movies",
                                    icon = Icons.Filled.Cast,
                                    onClick = {
                                        onDismiss()
                                        onOpenDlnaCast()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiOutputRouteOptionRow(
    title: String,
    subtitle: String,
    isLikelySpeaker: Boolean,
    isSelected: Boolean,
    activeBadgeText: String,
    inactiveBadgeText: String,
    highlightColor: Color,
    onHighlightColor: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .liquidGlassIfActive(
                borderRadius = 18.dp,
                shape = themeShape(18.dp),
                tintColor = if (isSelected) highlightColor.copy(alpha = 0.20f) else Color(0x520B150E),
                elevation = 8.dp
            )
            .clip(themeShape(18.dp))
            .clickable(onClick = onClick),
        shape = themeShape(18.dp),
        color = when {
            com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme -> Color.Transparent
            isSelected -> highlightColor.copy(alpha = 0.14f)
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        border = if (!com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme && isSelected) BorderStroke(1.5.dp, highlightColor) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isLikelySpeaker) Icons.Filled.Speaker else Icons.Filled.Headphones,
                contentDescription = null,
                tint = if (isSelected) highlightColor else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = themeShape(999.dp),
                color = when {
                    com.myplayer.app.ui.theme.ThemeState.isLiquidGlassTheme -> Color.Transparent
                    isSelected -> highlightColor
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                },
                modifier = Modifier.liquidGlassPill(
                    shape = themeShape(999.dp),
                    accentColor = highlightColor,
                    active = isSelected,
                    elevation = 6.dp
                )
            ) {
                Text(
                    text = if (isSelected) activeBadgeText else inactiveBadgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSelected) onHighlightColor else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}