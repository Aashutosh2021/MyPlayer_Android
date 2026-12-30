package com.myplayer.app.ui.screens.settings.studio

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Surface
import androidx.compose.ui.platform.LocalContext
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import com.myplayer.app.ui.myplayer.PlayerStyleMode
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myplayer.app.data.preferences.StudioPlayerDesign
import com.myplayer.app.data.preferences.StudioSliderStyle
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Unified 12-style Player Design Gallery showcasing both:
 * 1. MyPlayer Signature Styles (6 [PlayerStyleMode]s)
 * 2. Studio Player Designs (6 [StudioPlayerDesign]s: Classic, Full Art, Record, Cassette, Radio, Video)
 */
@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface PlayerDesignGalleryStudioEntryPoint {
    fun studioSettingsStore(): com.myplayer.app.data.preferences.StudioSettingsStore
}

@Composable
fun PlayerDesignGalleryScreen(
    current: StudioPlayerDesign,
    onApply: (StudioPlayerDesign) -> Unit,
    onBack: () -> Unit,
    sliderStyle: StudioSliderStyle = StudioSliderStyle.CAPSULE,
    useStudioPlayerDesign: Boolean = StudioRuntimeBridge.snapshot.useStudioPlayerDesign,
    activeMyPlayerStyle: PlayerStyleMode = PlayerStyleMode.RADIAL_MYPLAYER,
    onSelectMyPlayerStyle: ((PlayerStyleMode) -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()
    val studioStore = remember(appContext) {
        runCatching {
            dagger.hilt.android.EntryPointAccessors.fromApplication(
                appContext,
                PlayerDesignGalleryStudioEntryPoint::class.java
            ).studioSettingsStore()
        }.getOrNull()
    }
    val myPlayerStyles = remember { PlayerStyleMode.entries }
    val studioDesigns = remember { StudioPlayerDesign.entries }
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val safeBottomPadding = StudioRuntimeBridge.resolveSafeBottomPadding(navInset, extra = 28.dp)

    val handleSelectMyPlayer: (PlayerStyleMode) -> Unit = { style ->
        if (onSelectMyPlayerStyle != null) {
            onSelectMyPlayerStyle(style)
        } else {
            runCatching {
                context.getSharedPreferences("myplayer_ui_prefs", android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putString("player_style", style.name)
                    .apply()
            }
            StudioRuntimeBridge.applyUseStudioPlayerDesign(context, false)
            studioStore?.let { store ->
                scope.launch {
                    withContext(NonCancellable) {
                        runCatching { store.setUseStudioPlayerDesign(false) }
                    }
                }
            }
            onBack()
        }
    }

    val handleSelectStudio: (StudioPlayerDesign) -> Unit = { design ->
        StudioRuntimeBridge.applyStudioPlayerDesign(context, design)
        onApply(design)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
            .statusBarsPadding()
    ) {
        // Top Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 8.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = cs.onSurface
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Player themes",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (useStudioPlayerDesign) {
                        "Active: Studio • ${current.label} (12 styles)"
                    } else {
                        "Active: MyPlayer • ${activeMyPlayerStyle.title} (12 styles)"
                    },
                    fontSize = 12.sp,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = safeBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Section 1: MyPlayer Signature Styles (6)
            item(key = "header_myplayer") {
                GallerySectionHeader(
                    title = "MyPlayer Signature Styles",
                    subtitle = "6 original designs"
                )
            }

            items(
                items = myPlayerStyles.chunked(2),
                key = { row -> "mp_${row.joinToString("_") { it.name }}" }
            ) { rowStyles ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowStyles.forEach { style ->
                        val isActive = !useStudioPlayerDesign && activeMyPlayerStyle == style
                        GalleryStyleCard(
                            title = style.title,
                            subtitle = style.subtitle,
                            isActive = isActive,
                            onClick = { handleSelectMyPlayer(style) },
                            modifier = Modifier.weight(1f)
                        ) {
                            MyPlayerStyleMockPreview(
                                style = style,
                                sliderStyle = sliderStyle,
                                animate = isActive
                            )
                        }
                    }
                    if (rowStyles.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            // Section 2: Studio Player Designs (6)
            item(key = "header_studio") {
                Spacer(modifier = Modifier.height(6.dp))
                GallerySectionHeader(
                    title = "Studio Player Designs",
                    subtitle = "6 curated themes"
                )
            }

            items(
                items = studioDesigns.chunked(2),
                key = { row -> "st_${row.joinToString("_") { it.name }}" }
            ) { rowDesigns ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowDesigns.forEach { design ->
                        val isActive = useStudioPlayerDesign && current == design
                        GalleryStyleCard(
                            title = design.label,
                            subtitle = studioDesignSubtitle(design),
                            isActive = isActive,
                            onClick = { handleSelectStudio(design) },
                            modifier = Modifier.weight(1f)
                        ) {
                            PlayerDesignMockPreview(
                                design = design,
                                sliderStyle = sliderStyle,
                                animate = isActive
                            )
                        }
                    }
                    if (rowDesigns.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private fun studioDesignSubtitle(design: StudioPlayerDesign): String = when (design) {
    StudioPlayerDesign.CLASSIC -> "Centered cover & clean controls"
    StudioPlayerDesign.FULL_ART -> "Edge-to-edge album artwork"
    StudioPlayerDesign.RECORD -> "Spinning vinyl & tonearm"
    StudioPlayerDesign.CASSETTE -> "Dual reels & waveform strip"
    StudioPlayerDesign.RADIO -> "FM dial & volume knob"
    StudioPlayerDesign.VIDEO -> "Ken-Burns stage & compact bar"
}

@Composable
private fun GallerySectionHeader(
    title: String,
    subtitle: String
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = cs.onBackground
        )
        Text(
            text = subtitle,
            fontSize = 12.sp,
            color = cs.onSurfaceVariant
        )
    }
}

@Composable
private fun GalleryStyleCard(
    title: String,
    subtitle: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    previewContent: @Composable () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val cardShape = RoundedCornerShape(20.dp)
    Surface(
        onClick = onClick,
        shape = cardShape,
        color = if (isActive) cs.primaryContainer.copy(alpha = 0.28f) else cs.surfaceContainerLow,
        modifier = modifier
            .border(
                width = if (isActive) 2.dp else 1.dp,
                color = if (isActive) cs.primary else cs.outlineVariant.copy(alpha = 0.45f),
                shape = cardShape
            )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                StudioScaledPhoneMock(
                    height = 200.dp,
                    baseWidth = 248.dp
                ) {
                    previewContent()
                }
                if (isActive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 0.dp)
                            .clip(CircleShape)
                            .background(cs.primary)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Active",
                            tint = cs.onPrimary,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "Active",
                            color = cs.onPrimary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (isActive) cs.primary else cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 10.5.sp,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MyPlayerStyleMockPreview(
    style: PlayerStyleMode,
    sliderStyle: StudioSliderStyle,
    animate: Boolean = false
) {
    val cs = MaterialTheme.colorScheme
    val ink = Color.White
    val darkBg = Brush.verticalGradient(
        listOf(
            lerp(cs.primary, Color(0xFF0E131D), 0.70f),
            Color(0xFF0B0E14)
        )
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(darkBg)
    ) {
        when (style) {
            PlayerStyleMode.RADIAL_MYPLAYER -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    PreviewHeader(ink = ink)
                    Box(
                        modifier = Modifier
                            .size(134.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(cs.primary, cs.tertiary))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.MusicNote, null, tint = ink, modifier = Modifier.size(54.dp))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        PreviewTitleRow(ink = ink)
                        Spacer(Modifier.height(10.dp))
                        Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                            val cx = size.width / 2f
                            val r = size.width * 0.56f
                            val cy = r + 10.dp.toPx()
                            drawCircle(Color(0xFF1A2230), radius = r, center = Offset(cx, cy))
                            drawArc(
                                color = cs.primary.copy(alpha = 0.25f),
                                startAngle = 216f,
                                sweepAngle = 108f,
                                useCenter = false,
                                topLeft = Offset(cx - r, cy - r),
                                size = Size(r * 2f, r * 2f),
                                style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = cs.primary,
                                startAngle = 216f,
                                sweepAngle = 68f,
                                useCenter = false,
                                topLeft = Offset(cx - r, cy - r),
                                size = Size(r * 2f, r * 2f),
                                style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                }
            }

            PlayerStyleMode.DEFAULT -> ClassicDesignPreview(sliderStyle = sliderStyle, ink = ink)

            PlayerStyleMode.TURNTABLE -> RecordDesignPreview(sliderStyle = sliderStyle, ink = ink, animate = animate)

            PlayerStyleMode.POSTER -> FullArtDesignPreview(sliderStyle = sliderStyle)

            PlayerStyleMode.TIMELINE -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Brush.linearGradient(listOf(cs.primary, cs.tertiary)))
                        )
                        Column {
                            Text("Midnight Echoes", fontSize = 11.sp, color = ink, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text("Timeline", fontSize = 9.sp, color = ink.copy(alpha = 0.65f))
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text("01:24", fontSize = 54.sp, fontWeight = FontWeight.Black, color = ink)
                        Text("03:45", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = ink.copy(alpha = 0.45f))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PreviewProgressRow(sliderStyle = sliderStyle, progress = 0.42f, ink = ink)
                        PreviewTransportControls(ink = ink)
                    }
                }
            }

            PlayerStyleMode.LYRICS_STAGE -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    PreviewHeader(ink = ink)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("Every beat", fontSize = 15.sp, color = ink.copy(alpha = 0.40f), fontWeight = FontWeight.SemiBold)
                        Text("Lights up the", fontSize = 20.sp, color = ink, fontWeight = FontWeight.ExtraBold)
                        Text("night sky", fontSize = 20.sp, color = cs.primary, fontWeight = FontWeight.ExtraBold)
                        Text("with pure sound", fontSize = 15.sp, color = ink.copy(alpha = 0.40f), fontWeight = FontWeight.SemiBold)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PreviewProgressRow(sliderStyle = sliderStyle, progress = 0.56f, ink = ink)
                        PreviewTransportControls(ink = ink)
                    }
                }
            }
        }
    }
}

/**
 * Reusable thin rounded metallic phone bezel used by both PlayerDesignGalleryScreen
 * and LookAndFeelScreen. Scales corner radii proportionally to frame width.
 */
@Composable
internal fun StudioPhoneMockFrame(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    BoxWithConstraints(modifier = modifier.aspectRatio(9f / 19.3f)) {
        val width = maxWidth
        val outerShape = RoundedCornerShape(width * 0.115f)
        val innerShape = RoundedCornerShape(width * 0.097f)
        val bezelPadding = (width * 0.022f).coerceIn(3.dp, 7.dp)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(
                    elevation = width * 0.06f,
                    shape = outerShape,
                    clip = false,
                    ambientColor = cs.primary.copy(alpha = 0.22f),
                    spotColor = Color.Black.copy(alpha = 0.45f)
                )
                .clip(outerShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF42434A),
                            Color(0xFF232429),
                            Color(0xFF16171B)
                        )
                    )
                )
                .border(
                    width = (width * 0.005f).coerceAtLeast(1.dp),
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.42f),
                            Color.White.copy(alpha = 0.10f),
                            Color.White.copy(alpha = 0.24f)
                        )
                    ),
                    shape = outerShape
                )
                .padding(bezelPadding)
                .clip(innerShape)
                .background(cs.background)
        ) {
            content()
            // Top speaker slit
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = width * 0.022f)
                    .size(width = width * 0.13f, height = (width * 0.014f).coerceAtLeast(2.5.dp))
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
            )
        }
    }
}

/**
 * Scaled phone-frame wrapper that renders content at [baseWidth] and scales cleanly.
 */
@Composable
internal fun StudioScaledPhoneMock(
    height: Dp,
    baseWidth: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val baseHeight = baseWidth * 19.3f / 9f
    val scale = (height / baseHeight).coerceIn(0.18f, 1.1f)
    Box(
        modifier = modifier.size(baseWidth * scale, baseHeight * scale),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .requiredSize(baseWidth, baseHeight)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            StudioPhoneMockFrame(modifier = Modifier.fillMaxSize()) {
                content()
            }
        }
    }
}

/**
 * Renders any of the 6 Studio player design previews cleanly using MaterialTheme.colorScheme ONLY.
 */
@Composable
internal fun PlayerDesignMockPreview(
    design: StudioPlayerDesign,
    sliderStyle: StudioSliderStyle,
    modifier: Modifier = Modifier,
    animate: Boolean = false
) {
    val cs = MaterialTheme.colorScheme
    val bgBrush = Brush.verticalGradient(
        listOf(
            lerp(cs.primary, Color.Black, 0.62f),
            lerp(cs.surfaceContainer, Color.Black, 0.38f),
            cs.background
        )
    )
    val ink = Color.White

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (design == StudioPlayerDesign.FULL_ART || design == StudioPlayerDesign.VIDEO) {
                    Modifier.background(cs.background)
                } else {
                    Modifier.background(bgBrush)
                }
            )
    ) {
        when (design) {
            StudioPlayerDesign.CLASSIC -> ClassicDesignPreview(sliderStyle, ink)
            StudioPlayerDesign.FULL_ART -> FullArtDesignPreview(sliderStyle)
            StudioPlayerDesign.RECORD -> RecordDesignPreview(sliderStyle, ink, animate = animate)
            StudioPlayerDesign.CASSETTE -> CassetteDesignPreview(ink, animate = animate)
            StudioPlayerDesign.RADIO -> RadioDesignPreview(ink)
            StudioPlayerDesign.VIDEO -> VideoDesignPreview(sliderStyle, animate = animate)
        }
    }
}

@Composable
private fun PreviewHeader(ink: Color) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
    ) {
        Text(
            text = "Now Playing",
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Bold,
            color = ink
        )
        Text(
            text = "Midnight Echoes",
            fontSize = 8.5.sp,
            lineHeight = 10.sp,
            color = ink.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PreviewArtworkCard(
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(cs.primary, cs.tertiary, lerp(cs.primary, cs.surfaceContainerHighest, 0.5f))
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.14f),
                radius = size.minDimension * 0.44f,
                center = Offset(size.width * 0.78f, size.height * 0.24f)
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.18f),
                radius = size.minDimension * 0.36f,
                center = Offset(size.width * 0.22f, size.height * 0.78f)
            )
        }
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.92f),
            modifier = Modifier.size(48.dp)
        )
    }
}

@Composable
private fun PreviewTitleRow(ink: Color) {
    val pillBg = ink
    val pillTint = if (ink == Color.White) Color.Black else MaterialTheme.colorScheme.surface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Starlight Drift",
                fontSize = 13.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Bold,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Aarav & The Pulse",
                fontSize = 9.5.sp,
                lineHeight = 11.sp,
                color = ink.copy(alpha = 0.74f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Rounded.FavoriteBorder,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(pillBg)
        ) {
            Icon(Icons.Rounded.Palette, null, tint = pillTint, modifier = Modifier.size(12.dp))
        }
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(pillBg)
        ) {
            Icon(Icons.Rounded.MoreHoriz, null, tint = pillTint, modifier = Modifier.size(13.dp))
        }
    }
}

@Composable
private fun PreviewProgressRow(
    sliderStyle: StudioSliderStyle,
    progress: Float,
    ink: Color
) {
    val cs = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        StudioSliderPreviewCanvas(
            style = sliderStyle,
            progress = progress,
            activeColor = cs.primary,
            inactiveColor = ink.copy(alpha = 0.24f),
            thumbColor = if (sliderStyle == StudioSliderStyle.CAPSULE) cs.onPrimary else cs.primary,
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp),
            compact = false
        )
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("1:24", fontSize = 8.5.sp, color = ink.copy(alpha = 0.78f))
            Text("3:42", fontSize = 8.5.sp, color = ink.copy(alpha = 0.78f))
        }
    }
}

@Composable
private fun PreviewTransportControls(ink: Color) {
    val cs = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(Icons.Rounded.Shuffle, null, tint = ink.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
        Icon(Icons.Rounded.SkipPrevious, null, tint = ink, modifier = Modifier.size(22.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(cs.primary)
        ) {
            Icon(Icons.Rounded.Pause, null, tint = cs.onPrimary, modifier = Modifier.size(22.dp))
        }
        Icon(Icons.Rounded.SkipNext, null, tint = ink, modifier = Modifier.size(22.dp))
        Icon(Icons.Rounded.Repeat, null, tint = ink.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun PreviewBottomDock(ink: Color, modifier: Modifier = Modifier) {
    val items = remember {
        listOf(
            Icons.AutoMirrored.Rounded.QueueMusic to "Queue",
            Icons.Rounded.Cast to "Cast",
            Icons.Rounded.Bedtime to "Timer",
            Icons.Rounded.Lyrics to "Lyrics"
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
        modifier = modifier.fillMaxWidth()
    ) {
        items.forEach { (icon, label) ->
            PreviewDockItem(icon = icon, label = label, tint = ink, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun PreviewDockItem(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Icon(icon, null, tint = tint.copy(alpha = 0.88f), modifier = Modifier.size(13.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(label, fontSize = 7.5.sp, lineHeight = 8.5.sp, color = tint.copy(alpha = 0.82f), maxLines = 1)
    }
}

/* ─────────────────────────── 1. CLASSIC ─────────────────────────── */

@Composable
private fun ClassicDesignPreview(sliderStyle: StudioSliderStyle, ink: Color) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        PreviewHeader(ink)
        Spacer(modifier = Modifier.weight(0.45f))
        PreviewArtworkCard(
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .aspectRatio(1f)
        )
        Spacer(modifier = Modifier.height(18.dp))
        PreviewTitleRow(ink)
        Spacer(modifier = Modifier.height(12.dp))
        PreviewProgressRow(sliderStyle, 0.38f, ink)
        Spacer(modifier = Modifier.weight(0.45f))
        PreviewTransportControls(ink)
        Spacer(modifier = Modifier.weight(0.35f))
        PreviewBottomDock(ink)
    }
}

/* ─────────────────────────── 2. FULL ART ─────────────────────────── */

@Composable
private fun FullArtDesignPreview(sliderStyle: StudioSliderStyle) {
    val cs = MaterialTheme.colorScheme
    Box(modifier = Modifier.fillMaxSize()) {
        // Full-bleed artwork background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(
                            lerp(cs.primary, Color.Black, 0.25f),
                            cs.tertiary,
                            lerp(cs.primary, Color.Black, 0.65f)
                        )
                    )
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.16f),
                    radius = size.width * 0.65f,
                    center = Offset(size.width * 0.72f, size.height * 0.28f)
                )
                drawCircle(
                    color = cs.secondary.copy(alpha = 0.22f),
                    radius = size.width * 0.48f,
                    center = Offset(size.width * 0.24f, size.height * 0.46f)
                )
            }
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.34f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 96.dp)
                    .size(72.dp)
            )
        }

        // Scrim for readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.32f),
                        0.36f to Color.Transparent,
                        0.62f to Color.Black.copy(alpha = 0.56f),
                        1.0f to Color.Black.copy(alpha = 0.92f)
                    )
                )
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 14.dp)
        ) {
            PreviewHeader(Color.White)
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            PreviewTitleRow(Color.White)
            Spacer(modifier = Modifier.height(10.dp))
            PreviewProgressRow(sliderStyle, 0.48f, Color.White)
            Spacer(modifier = Modifier.height(10.dp))
            PreviewTransportControls(Color.White)
            Spacer(modifier = Modifier.height(12.dp))
            PreviewBottomDock(Color.White)
        }
    }
}

/* ─────────────────────────── 4. RECORD ─────────────────────────── */

@Composable
private fun RecordDesignPreview(
    sliderStyle: StudioSliderStyle,
    ink: Color,
    animate: Boolean = false
) {
    val cs = MaterialTheme.colorScheme
    val spinAngleState = if (animate) {
        val transition = rememberInfiniteTransition(label = "vinyl_spin")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "vinyl_angle"
        )
    } else {
        null
    }
    val grooveFractions = remember { listOf(0.92f, 0.84f, 0.76f, 0.68f, 0.60f, 0.52f) }
    val labelBrush = remember(cs.primary, cs.tertiary) {
        Brush.linearGradient(listOf(cs.primary, cs.tertiary))
    }
    val sheenColors = remember {
        listOf(
            0.0f to Color.Transparent,
            0.12f to Color.White.copy(alpha = 0.14f),
            0.24f to Color.Transparent,
            0.55f to Color.Transparent,
            0.67f to Color.White.copy(alpha = 0.10f),
            0.78f to Color.Transparent,
            1.0f to Color.Transparent
        ).toTypedArray()
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        PreviewHeader(ink)
        Spacer(modifier = Modifier.weight(0.35f))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .aspectRatio(1f)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width * 0.46f, size.height * 0.52f)
                val vinylRadius = size.minDimension * 0.46f

                // Platter shadow
                drawCircle(
                    color = Color.Black.copy(alpha = 0.45f),
                    radius = vinylRadius + 3.dp.toPx(),
                    center = center + Offset(0f, 3.dp.toPx())
                )

                // Spinning vinyl disc
                val spinAngle = spinAngleState?.value ?: -18f
                rotate(degrees = spinAngle, pivot = center) {
                    drawCircle(
                        color = Color(0xFF141519),
                        radius = vinylRadius,
                        center = center
                    )
                    // Specular sheen wedge
                    drawArc(
                        brush = Brush.sweepGradient(
                            *sheenColors,
                            center = center
                        ),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = true,
                        topLeft = Offset(center.x - vinylRadius, center.y - vinylRadius),
                        size = Size(vinylRadius * 2f, vinylRadius * 2f)
                    )
                    // Grooves
                    grooveFractions.forEach { f ->
                        drawCircle(
                            color = Color.White.copy(alpha = 0.08f),
                            radius = vinylRadius * f,
                            center = center,
                            style = Stroke(width = 0.9.dp.toPx())
                        )
                    }
                    // Center album label
                    val labelRadius = vinylRadius * 0.36f
                    drawCircle(
                        brush = labelBrush,
                        radius = labelRadius,
                        center = center
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.35f),
                        radius = labelRadius * 0.82f,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )
                    // Spindle hole
                    drawCircle(
                        color = Color(0xFF0E0F12),
                        radius = vinylRadius * 0.07f,
                        center = center
                    )
                }

                // Tonearm pivot & arm
                val pivot = Offset(size.width * 0.88f, size.height * 0.16f)
                val elbow = Offset(size.width * 0.79f, size.height * 0.42f)
                val head = Offset(size.width * 0.70f, size.height * 0.56f)

                drawCircle(
                    color = Color(0xFF3A3C44),
                    radius = 9.dp.toPx(),
                    center = pivot
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.55f),
                    radius = 4.dp.toPx(),
                    center = pivot
                )
                drawLine(
                    color = Color(0xFFD5D7DD),
                    start = pivot,
                    end = elbow,
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFFD5D7DD),
                    start = elbow,
                    end = head,
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
                // Cartridge head
                drawCircle(
                    color = cs.primary,
                    radius = 3.5.dp.toPx(),
                    center = head
                )
            }
        }

        Spacer(modifier = Modifier.weight(0.3f))
        PreviewTitleRow(ink)
        Spacer(modifier = Modifier.height(12.dp))
        PreviewProgressRow(sliderStyle, 0.44f, ink)
        Spacer(modifier = Modifier.height(12.dp))
        PreviewTransportControls(ink)
        Spacer(modifier = Modifier.weight(0.25f))
        PreviewBottomDock(ink)
    }
}

/* ─────────────────────────── 5. CASSETTE ─────────────────────────── */

@Composable
private fun CassetteDesignPreview(
    ink: Color,
    animate: Boolean = false
) {
    val cs = MaterialTheme.colorScheme
    val reelAngleState = if (animate) {
        val transition = rememberInfiniteTransition(label = "cassette_reels")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "reel_angle"
        )
    } else {
        null
    }
    val shellColor = lerp(cs.surfaceContainerHighest, Color.Black, 0.35f)
    val shellBorder = cs.outline.copy(alpha = 0.55f)
    val labelSurface = cs.surfaceContainerHigh
    val shellBrush = remember(shellColor) {
        Brush.verticalGradient(listOf(lerp(shellColor, Color.White, 0.08f), shellColor))
    }
    val waveformBars = remember {
        List(28) { i ->
            val wave = abs(sin(i * 1.6) * 0.55 + sin(i * 0.65 + 1.1) * 0.45)
            (0.28f + 0.68f * wave.toFloat()).coerceIn(0.2f, 1f)
        }
    }
    val progress = 0.42f

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 14.dp)
    ) {
        PreviewHeader(ink)
        Spacer(modifier = Modifier.weight(0.38f))

        // Cassette shell
        Box(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .aspectRatio(1.56f)
                .clip(RoundedCornerShape(14.dp))
                .background(shellBrush)
                .border(1.2.dp, shellBorder, RoundedCornerShape(14.dp))
                .padding(10.dp)
        ) {
            // Corner screws
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = 2.6.dp.toPx()
                val pts = listOf(
                    Offset(r, r),
                    Offset(size.width - r, r),
                    Offset(r, size.height - r),
                    Offset(size.width - r, size.height - r)
                )
                pts.forEach { pt ->
                    drawCircle(Color.White.copy(alpha = 0.32f), r, pt)
                    drawLine(Color.Black.copy(alpha = 0.55f), pt - Offset(r * 0.6f, 0f), pt + Offset(r * 0.6f, 0f), 1.dp.toPx())
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                // Label card with primary stripe
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(labelSurface)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "SIDE A • 90",
                            fontSize = 6.sp,
                            fontWeight = FontWeight.Bold,
                            color = cs.primary
                        )
                        Text(
                            text = "Starlight Drift",
                            fontSize = 7.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(cs.primary)
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    // Tape window with two spinning reels
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF101116))
                            .border(0.8.dp, cs.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val leftCenter = Offset(size.width * 0.25f, size.height / 2f)
                            val rightCenter = Offset(size.width * 0.75f, size.height / 2f)
                            val reelR = size.minDimension * 0.36f
                            val leftTapeR = reelR * (1.28f - progress * 0.32f)
                            val rightTapeR = reelR * (0.94f + progress * 0.32f)

                            // Tape spools
                            drawCircle(cs.primary.copy(alpha = 0.28f), leftTapeR, leftCenter)
                            drawCircle(cs.primary.copy(alpha = 0.28f), rightTapeR, rightCenter)

                            // Tape bridge bar
                            drawRect(
                                color = cs.surfaceContainerHighest.copy(alpha = 0.3f),
                                topLeft = Offset(size.width * 0.38f, size.height * 0.24f),
                                size = Size(size.width * 0.24f, size.height * 0.52f)
                            )

                            val reelAngle = reelAngleState?.value ?: 24f
                            listOf(leftCenter, rightCenter).forEach { c ->
                                rotate(degrees = reelAngle, pivot = c) {
                                    drawCircle(
                                        color = Color.White.copy(alpha = 0.85f),
                                        radius = reelR,
                                        center = c,
                                        style = Stroke(width = 1.6.dp.toPx())
                                    )
                                    for (k in 0 until 6) {
                                        val ang = k * 60.0 * (PI / 180.0)
                                        drawLine(
                                            color = Color.White.copy(alpha = 0.8f),
                                            start = c + Offset((reelR * 0.42f * cos(ang)).toFloat(), (reelR * 0.42f * sin(ang)).toFloat()),
                                            end = c + Offset((reelR * 0.92f * cos(ang)).toFloat(), (reelR * 0.92f * sin(ang)).toFloat()),
                                            strokeWidth = 1.4.dp.toPx(),
                                            cap = StrokeCap.Round
                                        )
                                    }
                                    drawCircle(
                                        color = Color(0xFF101116),
                                        radius = reelR * 0.36f,
                                        center = c
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                // Bottom trapezoid cap strip
                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(2) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.65f))
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(0.35f))
        PreviewTitleRow(ink)
        Spacer(modifier = Modifier.height(10.dp))

        // Compact waveform progress card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(cs.surfaceContainerHigh)
                .border(0.8.dp, cs.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("1:24", fontSize = 7.sp, color = cs.onSurfaceVariant)
                Text("3:42", fontSize = 7.sp, color = cs.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.height(3.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp)
            ) {
                val count = waveformBars.size
                val gap = size.width / count
                val barW = gap * 0.55f
                for (i in 0 until count) {
                    val barH = size.height * waveformBars[i]
                    val filled = (i + 0.5f) / count <= progress
                    drawRoundRect(
                        color = if (filled) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.28f),
                        topLeft = Offset(gap * i + (gap - barW) / 2f, (size.height - barH) / 2f),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        // Tactile key transport buttons
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Shuffle, null, tint = ink.copy(alpha = 0.8f), modifier = Modifier.size(15.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(cs.surfaceContainerHighest)
            ) {
                Icon(Icons.Rounded.SkipPrevious, null, tint = cs.onSurface, modifier = Modifier.size(17.dp))
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1.3f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(cs.primary)
            ) {
                Icon(Icons.Rounded.Pause, null, tint = cs.onPrimary, modifier = Modifier.size(19.dp))
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(cs.surfaceContainerHighest)
            ) {
                Icon(Icons.Rounded.SkipNext, null, tint = cs.onSurface, modifier = Modifier.size(17.dp))
            }
            Icon(Icons.Rounded.Repeat, null, tint = ink.copy(alpha = 0.8f), modifier = Modifier.size(15.dp))
        }

        Spacer(modifier = Modifier.weight(0.28f))
        PreviewBottomDock(
            ink = cs.onSurface,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(cs.surfaceContainerHigh)
                .border(0.8.dp, cs.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                .padding(vertical = 6.dp)
        )
    }
}

/* ─────────────────────────── 6. RADIO ─────────────────────────── */

@Composable
private fun RadioDesignPreview(ink: Color) {
    val cs = MaterialTheme.colorScheme
    val chassisTop = lerp(cs.surfaceContainerHighest, Color.Black, 0.25f)
    val chassisBottom = lerp(cs.surfaceContainer, Color.Black, 0.45f)
    val progress = 0.42f

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 15.dp, vertical = 14.dp)
    ) {
        PreviewHeader(ink)
        Spacer(modifier = Modifier.weight(0.32f))

        // Retro FM Radio body (pure MaterialTheme.colorScheme palette)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.verticalGradient(listOf(chassisTop, chassisBottom)))
                .border(1.2.dp, cs.outline.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // FM badge + ON AIR lamp
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "FM STEREO",
                    fontSize = 6.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = cs.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(cs.primary)
                    )
                    Text(
                        text = "96.4 MHz",
                        fontSize = 6.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = cs.primary
                    )
                }
            }

            // Tuning dial window
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0E1015))
                    .border(1.dp, cs.outline.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val ticks = 24
                    val step = size.width / ticks
                    for (i in 0..ticks) {
                        val isMajor = i % 4 == 0
                        val tickH = if (isMajor) size.height * 0.48f else size.height * 0.25f
                        drawLine(
                            color = if (isMajor) Color.White.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.3f),
                            start = Offset(i * step, size.height - tickH),
                            end = Offset(i * step, size.height),
                            strokeWidth = if (isMajor) 1.4.dp.toPx() else 0.9.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    // Needle
                    val needleX = size.width * progress
                    drawLine(
                        color = cs.primary,
                        start = Offset(needleX, 0f),
                        end = Offset(needleX, size.height),
                        strokeWidth = 2.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = cs.primary,
                        radius = 3.5.dp.toPx(),
                        center = Offset(needleX, 3.dp.toPx())
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                ) {
                    listOf("88", "92", "96", "100", "104", "108").forEach { freq ->
                        Text(
                            text = freq,
                            fontSize = 6.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }
                }
            }

            // Speaker grille + rotary knobs
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Dotted speaker grille
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(66.dp)
                ) {
                    val cols = 9
                    val rows = 5
                    val dx = size.width / (cols + 1)
                    val dy = size.height / (rows + 1)
                    for (r in 1..rows) {
                        for (c in 1..cols) {
                            drawCircle(
                                color = Color.Black.copy(alpha = 0.65f),
                                radius = 2.3.dp.toPx(),
                                center = Offset(c * dx, r * dy)
                            )
                        }
                    }
                }
                // Two rotary tuning knobs
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    repeat(2) { idx ->
                        Canvas(modifier = Modifier.size(28.dp)) {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val radius = size.minDimension / 2f
                            drawCircle(Color(0xFF1A1C22), radius, center)
                            drawCircle(
                                color = cs.outline.copy(alpha = 0.7f),
                                radius = radius - 1.dp.toPx(),
                                center = center,
                                style = Stroke(width = 1.dp.toPx())
                            )
                            val angle = if (idx == 0) -0.8f else 0.7f
                            drawLine(
                                color = cs.primary,
                                start = center,
                                end = Offset(
                                    center.x + radius * 0.72f * cos(angle - PI.toFloat() / 2f),
                                    center.y + radius * 0.72f * sin(angle - PI.toFloat() / 2f)
                                ),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(0.28f))
        PreviewTitleRow(ink)
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
        ) {
            Text("1:24", fontSize = 8.5.sp, color = ink.copy(alpha = 0.78f))
            Text("3:42", fontSize = 8.5.sp, color = ink.copy(alpha = 0.78f))
        }
        Spacer(modifier = Modifier.height(10.dp))
        PreviewTransportControls(ink)
        Spacer(modifier = Modifier.weight(0.28f))
        PreviewBottomDock(ink)
    }
}

/* ─────────────────────────── 7. VIDEO ─────────────────────────── */

@Composable
private fun VideoDesignPreview(
    sliderStyle: StudioSliderStyle,
    animate: Boolean = false
) {
    val cs = MaterialTheme.colorScheme
    val page = cs.background
    val ink = cs.onBackground
    val drift = if (animate) {
        val transition = rememberInfiniteTransition(label = "video_stage_glow")
        val d by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4200, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "video_drift"
        )
        d
    } else {
        0.35f
    }
    val stageBgBrush = remember(cs.primary, cs.tertiary, drift) {
        Brush.linearGradient(
            listOf(
                lerp(cs.primary, Color.Black, 0.25f + drift * 0.15f),
                lerp(cs.tertiary, Color.Black, 0.45f - drift * 0.1f),
                Color(0xFF0A0B0F)
            )
        )
    }
    val fadeBrush = remember(page) {
        Brush.verticalGradient(
            listOf(Color.Transparent, page.copy(alpha = 0.72f), page)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(page)
    ) {
        // Top video stage fading seamlessly into page background
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.60f)
                .background(stageBgBrush)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = cs.primary.copy(alpha = 0.28f),
                    radius = size.width * 0.45f,
                    center = Offset(size.width * (0.28f + 0.44f * drift), size.height * 0.42f)
                )
            }
            // Subtle center play watermark indicating video loop
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 24.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.34f))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            // Bottom gradient fade into page background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.42f)
                    .align(Alignment.BottomCenter)
                    .background(fadeBrush)
            )

            // Video badge pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 24.dp, end = 12.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.48f))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(10.dp)
                )
                Text(
                    text = "VIDEO",
                    fontSize = 6.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 14.dp)
        ) {
            PreviewHeader(Color.White)
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            PreviewTitleRow(ink)
            Spacer(modifier = Modifier.height(10.dp))
            PreviewProgressRow(sliderStyle, 0.54f, ink)
            Spacer(modifier = Modifier.height(10.dp))
            PreviewTransportControls(ink)
            Spacer(modifier = Modifier.height(12.dp))
            PreviewBottomDock(ink)
        }
    }
}
