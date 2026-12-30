package com.myplayer.app.ui.components

import com.myplayer.app.ui.theme.liquidGlassSurface
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myplayer.app.ui.navigation.Screen
import androidx.compose.ui.graphics.RectangleShape
import com.myplayer.app.ui.theme.CrimsonDayInk
import com.myplayer.app.ui.theme.CrimsonGold
import com.myplayer.app.ui.theme.CrimsonNavBarActiveBg
import com.myplayer.app.ui.theme.CrimsonNavBarBg
import com.myplayer.app.ui.theme.brutalistShadow
import com.myplayer.app.ui.theme.contrastInkFor
import com.myplayer.app.ui.theme.ThemeState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class NavItem(
    val route: String,
    val label: String,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector
)

/**
 * Primary dock tabs inside the left expanding/collapsing pill.
 * Search is rendered as the dedicated right-side circular SearchOrb (just like the reference video!).
 */
val dockTabItems = listOf(
    NavItem(Screen.Home.route,     "Home",     Icons.Filled.Home,         Icons.Outlined.Home),
    NavItem(Screen.Trending.route, "Hotlist",  Icons.Filled.Whatshot,     Icons.Outlined.Whatshot),
    NavItem(Screen.Library.route,  "Library",  Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic),
    NavItem(Screen.Settings.route, "Settings", Icons.Filled.Settings,     Icons.Outlined.Settings)
)

val bottomNavItems = listOf(
    NavItem(Screen.Home.route,     "Home",     Icons.Filled.Home,         Icons.Outlined.Home),
    NavItem(Screen.Search.route,   "Search",   Icons.Filled.Search,       Icons.Outlined.Search),
    NavItem(Screen.Library.route,  "Library",  Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic),
    NavItem(Screen.Trending.route, "Hotlist",  Icons.Filled.Whatshot,     Icons.Outlined.Whatshot),
    NavItem(Screen.Settings.route, "Settings", Icons.Filled.Settings,     Icons.Outlined.Settings)
)

val CHROME_TAB_HEIGHT = 64.dp
val CHROME_MINI_EXPANDED_HEIGHT = 134.dp // Full height for MyPlayer's protruding-art MiniPlayer (tablet & large font-scale safe)
private val MINI_ROW_HEIGHT = 58.dp
private val CARD_GAP = 8.dp
private val SEARCH_GAP = 8.dp
private val DOCK_INSET = 5.dp
private val LENS_SHAPE = RoundedCornerShape(26.dp)

/**
 * Scroll connection that tracks vertical list scrolling across any screen:
 * - Scrolling down (>= thresholdPx) sets `collapsed = true`:
 *   DockPill contracts left into a single circular active-tab button, SearchOrb stays on the right,
 *   and MiniPlayer glides down into the center slot between them!
 * - Scrolling up (>= thresholdPx) or tapping the collapsed left circle sets `collapsed = false`:
 *   DockPill expands back to full 4-tab width and MiniPlayer lifts back above the navbar!
 */
class ChromeScrollConnection(private val thresholdPx: Float) : NestedScrollConnection {
    var collapsed by mutableStateOf(false)
        private set
    private var accumulated = 0f

    fun expand() {
        collapsed = false
        accumulated = 0f
    }

    fun collapse() {
        collapsed = true
        accumulated = 0f
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource
    ): Offset {
        val dy = consumed.y
        if (dy == 0f) return Offset.Zero
        if ((accumulated > 0f && dy < 0f) || (accumulated < 0f && dy > 0f)) {
            accumulated = 0f
        }
        accumulated += dy
        if (accumulated <= -thresholdPx && !collapsed) {
            collapsed = true
            accumulated = 0f
        } else if (accumulated >= thresholdPx && collapsed) {
            collapsed = false
            accumulated = 0f
        }
        return Offset.Zero
    }
}

@Composable
fun rememberChromeScroll(threshold: Dp = 42.dp): ChromeScrollConnection {
    val px = with(LocalDensity.current) { threshold.toPx() }
    return remember(px) { ChromeScrollConnection(px) }
}

private fun lerp(a: Dp, b: Dp, t: Float): Dp = a + (b - a) * t
private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun Modifier.chromeHeight(progress: () -> Float, openHeight: Dp, foldedHeight: Dp): Modifier =
    this.layout { measurable, constraints ->
        val h = lerp(openHeight, foldedHeight, progress()).roundToPx().coerceAtLeast(0)
        val placeable = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
        layout(placeable.width, h) { placeable.place(0, 0) }
    }

private fun Modifier.placed(
    progress: () -> Float,
    x: (Float) -> Dp,
    bottom: (Float) -> Dp,
    w: (Float) -> Dp,
    h: (Float) -> Dp
): Modifier =
    this.layout { measurable, constraints ->
        val t = progress()
        val pw = w(t).roundToPx().coerceAtLeast(0)
        val ph = h(t).roundToPx().coerceAtLeast(0)
        val placeable = measurable.measure(Constraints.fixed(pw, ph))
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place(x(t).roundToPx(), constraints.maxHeight - bottom(t).roundToPx() - ph)
        }
    }

/**
 * Combined Morphing Bottom Chrome (OpenTune MinimizeChrome Choreography + MyPlayer MiniPlayer):
 * - When `collapsed == false` (`progress = 0f`):
 *   - Full-width MyPlayer MiniPlayer floats on the upper row (`bottom = CHROME_TAB_HEIGHT + CARD_GAP`).
 *   - Full 4-tab `DockPill` + right-side `SearchOrb` sit on the bottom row.
 * - When `collapsed == true` (`progress = 1f`):
 *   - `DockPill` contracts smoothly to the left into a `58.dp` circle showing only the active tab icon.
 *   - `SearchOrb` shrinks to a `58.dp` circle on the right.
 *   - MyPlayer's `MiniPlayer` drops into the center gap between the Left Nav Circle and Right Search Circle!
 */
@Composable
fun MorphingBottomChrome(
    collapsed: Boolean,
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    onExpand: () -> Unit,
    hasMiniPlayer: Boolean,
    miniPlayerContent: @Composable (collapseProgress: Float, modifier: Modifier) -> Unit,
    modifier: Modifier = Modifier
) {
    // Non-bouncy, ultra-smooth iOS/OpenTune minimize spring (dampingRatio = 0.9f, stiffness = 300f)
    val progressState = animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.9f,
            stiffness = 300f,
            visibilityThreshold = 0.001f
        ),
        label = "morphingChromeProgress"
    )
    val progressProvider = { progressState.value }

    val selectedTabIndex = remember(currentRoute) {
        dockTabItems.indexOfFirst { it.route == currentRoute }.takeIf { it >= 0 }
    }
    val searchSelected = currentRoute == Screen.Search.route

    val isCrimson = ThemeState.isCrimsonTheme
    val studioSnap = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot
    val isSlim = studioSnap.slimNavBar
    val tabBarHeight by animateDpAsState(
        targetValue = if (isSlim) 54.dp else CHROME_TAB_HEIGHT,
        animationSpec = tween(220),
        label = "chromeTabBarHeight"
    )
    val foldedRowHeight by animateDpAsState(
        targetValue = if (isSlim) 54.dp else MINI_ROW_HEIGHT,
        animationSpec = tween(220),
        label = "chromeFoldedRowHeight"
    )
    val miniExpandedHeight by animateDpAsState(
        targetValue = if (!isCrimson && studioSnap.useStudioMiniPlayer) 68.dp else CHROME_MINI_EXPANDED_HEIGHT,
        animationSpec = tween(220),
        label = "chromeMiniExpandedHeight"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        val totalWidth = maxWidth
        val fullDockWidth = totalWidth - tabBarHeight - SEARCH_GAP
        val openTotalHeight = if (hasMiniPlayer) {
            miniExpandedHeight + CARD_GAP + tabBarHeight
        } else {
            tabBarHeight
        }
        val foldedTotalHeight = foldedRowHeight

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .chromeHeight(progressProvider, openTotalHeight, foldedTotalHeight)
        ) {
            val rowHeight = { t: Float -> lerp(tabBarHeight, foldedRowHeight, t) }

            // 1. MyPlayer MiniPlayer (Morphs from full-width top row -> center docked slot between orbs!)
            if (hasMiniPlayer) {
                MiniPlayerSlot(
                    progressProvider = progressProvider,
                    modifier = Modifier.placed(
                        progress = progressProvider,
                        x = { t -> lerp(0.dp, foldedRowHeight + SEARCH_GAP, t) },
                        bottom = { t -> lerp(tabBarHeight + CARD_GAP, 0.dp, t) },
                        w = { t -> lerp(totalWidth, totalWidth - (foldedRowHeight + SEARCH_GAP) * 2, t) },
                        h = { t -> lerp(miniExpandedHeight, foldedRowHeight, t) }
                    ),
                    content = miniPlayerContent
                )
            }

            // 2. Left Contracting / Expanding DockPill (4 Tabs -> 1 Active Tab Circle)
            DockPill(
                tabs = dockTabItems,
                selectedIndex = selectedTabIndex,
                fullWidth = fullDockWidth,
                folded = collapsed,
                foldProgress = progressProvider,
                anchor = foldedRowHeight / 2,
                slim = isSlim,
                onSelectTab = { idx -> onNavigate(dockTabItems[idx].route) },
                onExpand = onExpand,
                modifier = Modifier.placed(
                    progress = progressProvider,
                    x = { 0.dp },
                    bottom = { 0.dp },
                    w = { t -> lerp(fullDockWidth, foldedRowHeight, t) },
                    h = rowHeight
                )
            )

            // 3. Right Circular SearchOrb
            SearchOrb(
                selected = searchSelected,
                slim = isSlim,
                onClick = {
                    if (collapsed) {
                        onExpand()
                    }
                    onNavigate(Screen.Search.route)
                },
                modifier = Modifier.placed(
                    progress = progressProvider,
                    x = { t -> totalWidth - rowHeight(t) },
                    bottom = { 0.dp },
                    w = rowHeight,
                    h = rowHeight
                )
            )
        }
    }
}

@Composable
private fun MiniPlayerSlot(
    progressProvider: () -> Float,
    modifier: Modifier,
    content: @Composable (collapseProgress: Float, modifier: Modifier) -> Unit
) {
    content(progressProvider(), modifier)
}

@Composable
private fun DockPill(
    tabs: List<NavItem>,
    selectedIndex: Int?,
    fullWidth: Dp,
    folded: Boolean,
    foldProgress: () -> Float,
    anchor: Dp,
    slim: Boolean,
    onSelectTab: (Int) -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = ThemeState.effectiveDarkMode
    val isCrimson = ThemeState.isCrimsonTheme
    val isLiquidGlass = ThemeState.isLiquidGlassTheme
    val pillShape = if (isCrimson) RectangleShape else RoundedCornerShape(percent = 50)
    val lensShape = if (isCrimson) RectangleShape else LENS_SHAPE
    val dockInset = if (slim) 4.dp else DOCK_INSET
    val slotWidth = (fullWidth - dockInset * 2) / tabs.size

    var restingIndex by remember { mutableIntStateOf(selectedIndex ?: 0) }
    if (selectedIndex != null) restingIndex = selectedIndex

    var dragTarget by remember { mutableStateOf<Int?>(null) }
    var suppressTap by remember { mutableStateOf(false) }
    var fingerDown by remember { mutableStateOf(false) }
    var dragCentre by remember { mutableStateOf<Dp?>(null) }
    val currentShown by rememberUpdatedState(selectedIndex)

    val glassGradient = remember(isCrimson, isDark) {
        Brush.verticalGradient(
            colors = when {
                isCrimson -> listOf(CrimsonNavBarBg, CrimsonNavBarBg)
                isDark -> listOf(Color(0xEE1F1F2E), Color(0xF512121C))
                else -> listOf(Color(0xF2F7F7FC), Color(0xF8EAEAF2))
            }
        )
    }
    val borderBrush = remember(isCrimson, isDark) {
        Brush.verticalGradient(
            colors = when {
                isCrimson -> listOf(CrimsonDayInk, CrimsonDayInk)
                isDark -> listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.06f))
                else -> listOf(Color.White.copy(alpha = 0.75f), Color.Black.copy(alpha = 0.10f))
            }
        )
    }

    Box(
        modifier = modifier
            .then(
                if (isCrimson) {
                    Modifier.brutalistShadow(offsetX = 4.dp, offsetY = 4.dp, shadowColor = CrimsonDayInk, enabled = true)
                } else {
                    Modifier.shadow(
                        elevation = 18.dp,
                        shape = pillShape,
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = 0.35f),
                        spotColor = Color.Black.copy(alpha = 0.55f)
                    )
                }
            )
            .then(
                if (isLiquidGlass) {
                    Modifier.liquidGlassSurface(
                        borderRadius = 32.dp,
                        shape = pillShape,
                        tintColor = Color(0xC20B1310),
                        refractionStrength = 1.15f,
                        dispersionStrength = 1.15f,
                        elevation = 18.dp
                    )
                } else {
                    Modifier
                        .clip(pillShape)
                        .background(glassGradient)
                        .border(BorderStroke(if (isCrimson) 2.5.dp else 1.dp, borderBrush), pillShape)
                }
            )
            .pointerInput(tabs.size, folded, slotWidth) {
                if (!folded) {
                    val slotPx = slotWidth.toPx()
                    val insetPx = dockInset.toPx()
                    val strayPx = 48.dp.toPx()
                    fun slotAt(x: Float): Int =
                        ((x - insetPx) / slotPx).toInt().coerceIn(0, tabs.size - 1)
                    fun centreAt(x: Float): Dp {
                        val half = slotPx / 2f
                        return (x - insetPx).coerceIn(half, slotPx * tabs.size - half).toDp()
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        suppressTap = false
                        try {
                            var lastX = down.position.x
                            val engaged = withTimeoutOrNull(160L) {
                                var alive = true
                                while (alive) {
                                    val e = awaitPointerEvent(PointerEventPass.Initial)
                                    val ch = e.changes.firstOrNull { it.id == down.id }
                                    if (ch == null || !ch.pressed) alive = false else lastX = ch.position.x
                                }
                                false
                            } ?: true
                            if (engaged) {
                                fingerDown = true
                                dragTarget = slotAt(lastX)
                                dragCentre = centreAt(lastX)
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        suppressTap = true
                                        val target = dragTarget
                                        val strayed = abs(change.position.y - down.position.y) > strayPx
                                        if (target != null && !strayed && target != currentShown) {
                                            onSelectTab(target)
                                        }
                                        break
                                    }
                                    change.consume()
                                    dragCentre = centreAt(change.position.x)
                                    val s = slotAt(change.position.x)
                                    if (s != dragTarget) dragTarget = s
                                }
                            }
                        } finally {
                            dragTarget = null
                            fingerDown = false
                            dragCentre = null
                        }
                    }
                }
            }
    ) {
        val (leftEdge, rightEdge) = rememberStretchingLens(
            index = dragTarget ?: restingIndex,
            slot = slotWidth,
            dragCentre = dragCentre
        )
        val lensScale by animateFloatAsState(
            targetValue = if (fingerDown) 1.08f else 1f,
            animationSpec = spring(dampingRatio = 0.45f, stiffness = 400f),
            label = "lensScale"
        )
        val lensAlpha by animateFloatAsState(
            targetValue = if (selectedIndex != null) 1f else 0f,
            animationSpec = tween(240, easing = FastOutSlowInEasing),
            label = "lensAlpha"
        )

        val primaryColor = MaterialTheme.colorScheme.primary

        // Inner sliding track: keeps full dock layout width while sliding active tab to [anchor] as fold -> 1f
        Box(
            modifier = Modifier.layout { measurable, constraints ->
                val inset = dockInset.roundToPx()
                val w = (fullWidth - dockInset * 2).roundToPx()
                val h = (constraints.maxHeight - inset * 2).coerceAtLeast(0)
                val placeable = measurable.measure(Constraints.fixed(w, h))
                val slidePx = (anchor - dockInset - slotWidth * (restingIndex + 0.5f)).toPx() * foldProgress()
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place(inset + slidePx.roundToInt(), inset)
                }
            }
        ) {
            // Stretching Active Tab Pill Lens
            Box(
                modifier = Modifier
                    .offset { IntOffset(leftEdge().roundToPx(), 0) }
                    .layout { measurable, constraints ->
                        val w = (rightEdge() - leftEdge()).roundToPx().coerceAtLeast(0)
                        val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                    }
                    .fillMaxHeight()
                    .graphicsLayer {
                        // In Crimson UI, keep the bold red square lens visible while folded so the white active icon never blends into the cream dock!
                        alpha = if (isCrimson) lensAlpha else lensAlpha * (1f - foldProgress()).coerceIn(0f, 1f)
                        scaleX = lensScale
                        scaleY = lensScale
                    }
                    .clip(lensShape)
                    .then(
                        when {
                            isCrimson -> Modifier
                                .background(CrimsonNavBarActiveBg)
                                .border(2.dp, CrimsonDayInk, lensShape)
                            else -> when (com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.navBarStyle) {
                                com.myplayer.app.data.preferences.StudioNavBarStyle.PILL -> Modifier
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                primaryColor.copy(alpha = if (isDark) 0.28f else 0.20f),
                                                primaryColor.copy(alpha = if (isDark) 0.16f else 0.10f)
                                            )
                                        )
                                    )
                                    .border(
                                        1.dp,
                                        Brush.verticalGradient(
                                            listOf(
                                                primaryColor.copy(alpha = 0.48f),
                                                primaryColor.copy(alpha = 0.10f)
                                            )
                                        ),
                                        lensShape
                                    )
                                com.myplayer.app.data.preferences.StudioNavBarStyle.GRADIENT -> Modifier
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                primaryColor.copy(alpha = 0.42f),
                                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.26f)
                                            )
                                        )
                                    )
                                com.myplayer.app.data.preferences.StudioNavBarStyle.OUTLINED -> Modifier
                                    .background(primaryColor.copy(alpha = 0.08f))
                                    .border(1.5.dp, primaryColor.copy(alpha = 0.85f), lensShape)
                                com.myplayer.app.data.preferences.StudioNavBarStyle.UNDERLINE -> Modifier
                            }
                        }
                    )
            )

            Row(modifier = Modifier.fillMaxSize()) {
                tabs.forEachIndexed { idx, item ->
                    DockTabCell(
                        item = item,
                        selected = idx == selectedIndex,
                        isDark = isDark,
                        slim = slim,
                        collapse = foldProgress,
                        modifier = Modifier
                            .width(slotWidth)
                            .fillMaxHeight()
                            .graphicsLayer {
                                if (idx != restingIndex) {
                                    alpha = (1f - foldProgress() * 1.65f).coerceIn(0f, 1f)
                                }
                            },
                        onClick = {
                            if (suppressTap) {
                                suppressTap = false
                            } else {
                                onSelectTab(idx)
                            }
                        }
                    )
                }
            }
        }

        // When folded into the left circle, tapping it expands the navigation bar back out!
        if (folded) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onExpand
                    )
                    .semantics { role = Role.Button }
            )
        }
    }
}

@Composable
private fun DockTabCell(
    item: NavItem,
    selected: Boolean,
    isDark: Boolean,
    slim: Boolean,
    collapse: () -> Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.90f
            selected -> 1.06f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 320f),
        label = "dockTabScale"
    )
    val isCrimson = ThemeState.isCrimsonTheme
    val navStyle = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.navBarStyle
    val fgColor by animateColorAsState(
        targetValue = when {
            selected && isCrimson -> contrastInkFor(CrimsonNavBarActiveBg)
            selected -> if (isDark) Color.White else MaterialTheme.colorScheme.primary
            isCrimson -> contrastInkFor(CrimsonNavBarBg)
            isDark -> Color.White.copy(alpha = 0.78f)
            else -> Color(0xFF5A5A66)
        },
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "dockTabFg"
    )

    val iconSize = if (slim) 20.dp else 24.dp
    val labelSize = if (slim) 10.sp else 11.sp
    val labelTopPad = if (slim) 1.dp else 2.dp
    val foldDropDp = if (slim) 6.dp else 9.dp

    Column(
        modifier = modifier
            .clip(LENS_SHAPE)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .semantics {
                role = Role.Tab
                this.selected = selected
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Crossfade(
            targetState = selected,
            animationSpec = tween(240, easing = FastOutSlowInEasing),
            label = "dockIconCrossfade"
        ) { isOn ->
            Icon(
                imageVector = if (isOn) item.activeIcon else item.inactiveIcon,
                contentDescription = item.label,
                tint = fgColor,
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer {
                        val c = collapse()
                        val s = scale * (1f + 0.05f * c)
                        scaleX = s
                        scaleY = s
                        translationY = foldDropDp.toPx() * c
                    }
            )
        }
        Text(
            text = item.label,
            fontSize = labelSize,
            lineHeight = if (slim) 11.sp else 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = fgColor,
            maxLines = 1,
            modifier = Modifier
                .padding(top = labelTopPad)
                .graphicsLayer {
                    val c = collapse()
                    alpha = (1f - c * 2.5f).coerceIn(0f, 1f)
                    translationY = (if (slim) 4.dp else 6.dp).toPx() * c
                }
        )
        if (selected && !isCrimson &&
            navStyle == com.myplayer.app.data.preferences.StudioNavBarStyle.UNDERLINE
        ) {
            Box(
                modifier = Modifier
                    .padding(top = if (slim) 1.dp else 2.dp)
                    .graphicsLayer {
                        alpha = (1f - collapse() * 2.5f).coerceIn(0f, 1f)
                    }
                    .size(width = if (slim) 16.dp else 20.dp, height = 2.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

@Composable
private fun SearchOrb(
    selected: Boolean,
    slim: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = ThemeState.effectiveDarkMode
    val isCrimson = ThemeState.isCrimsonTheme
    val isLiquidGlass = ThemeState.isLiquidGlassTheme
    val navStyle = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.navBarStyle
    val orbShape = if (isCrimson) RectangleShape else CircleShape
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 600f),
        label = "searchOrbScale"
    )
    val glassGradient = remember(isCrimson, isDark) {
        Brush.verticalGradient(
            colors = when {
                isCrimson -> listOf(CrimsonGold, CrimsonGold)
                isDark -> listOf(Color(0xEE1F1F2E), Color(0xF512121C))
                else -> listOf(Color(0xF2F7F7FC), Color(0xF8EAEAF2))
            }
        )
    }
    val borderBrush = remember(isCrimson, isDark) {
        Brush.verticalGradient(
            colors = when {
                isCrimson -> listOf(CrimsonDayInk, CrimsonDayInk)
                isDark -> listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.06f))
                else -> listOf(Color.White.copy(alpha = 0.75f), Color.Black.copy(alpha = 0.10f))
            }
        )
    }
    val primaryColor = MaterialTheme.colorScheme.primary
    val innerFill by animateColorAsState(
        targetValue = when {
            selected && isCrimson -> CrimsonNavBarActiveBg
            selected && navStyle == com.myplayer.app.data.preferences.StudioNavBarStyle.OUTLINED ->
                primaryColor.copy(alpha = 0.10f)
            selected && navStyle == com.myplayer.app.data.preferences.StudioNavBarStyle.UNDERLINE ->
                Color.Transparent
            selected -> primaryColor.copy(alpha = 0.28f)
            else -> Color.Transparent
        },
        animationSpec = spring(stiffness = 500f),
        label = "searchOrbFill"
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            selected && isCrimson -> contrastInkFor(CrimsonNavBarActiveBg)
            selected -> if (isDark) Color.White else primaryColor
            isCrimson -> contrastInkFor(CrimsonGold)
            isDark -> Color.White.copy(alpha = 0.88f)
            else -> Color(0xFF4A4A56)
        },
        label = "searchOrbFg"
    )
    val orbInset = if (slim) 4.dp else DOCK_INSET
    val orbMax = if (slim) 54.dp else CHROME_TAB_HEIGHT

    Box(
        modifier = modifier
            .sizeIn(maxWidth = orbMax, maxHeight = orbMax)
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                if (isCrimson && pressed) {
                    translationX = 3.dp.toPx()
                    translationY = 3.dp.toPx()
                }
            }
            .then(
                if (isCrimson) {
                    Modifier.brutalistShadow(offsetX = 4.dp, offsetY = 4.dp, shadowColor = CrimsonDayInk, enabled = true)
                } else {
                    Modifier.shadow(
                        elevation = 18.dp,
                        shape = orbShape,
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = 0.35f),
                        spotColor = Color.Black.copy(alpha = 0.55f)
                    )
                }
            )
            .then(
                if (isLiquidGlass) {
                    Modifier.liquidGlassSurface(
                        borderRadius = 29.dp,
                        shape = orbShape,
                        tintColor = Color(0xC20B1310),
                        refractionStrength = 1.2f,
                        dispersionStrength = 1.2f,
                        elevation = 18.dp
                    )
                } else {
                    Modifier
                        .clip(orbShape)
                        .background(glassGradient)
                        .border(BorderStroke(if (isCrimson) 2.5.dp else 1.dp, borderBrush), orbShape)
                }
            )
            .padding(orbInset)
            .clip(orbShape)
            .then(
                if (selected && !isCrimson && navStyle == com.myplayer.app.data.preferences.StudioNavBarStyle.GRADIENT) {
                    Modifier.background(
                        Brush.horizontalGradient(
                            listOf(
                                primaryColor.copy(alpha = 0.45f),
                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.30f)
                            )
                        )
                    )
                } else {
                    Modifier.background(innerFill)
                }
            )
            .then(
                if (selected && !isCrimson && navStyle == com.myplayer.app.data.preferences.StudioNavBarStyle.OUTLINED) {
                    Modifier.border(1.5.dp, primaryColor.copy(alpha = 0.85f), orbShape)
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = "Search",
            tint = iconTint,
            modifier = Modifier.size(if (slim) 22.dp else 25.dp)
        )
        if (selected && !isCrimson && navStyle == com.myplayer.app.data.preferences.StudioNavBarStyle.UNDERLINE) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp)
                    .size(width = 14.dp, height = 2.dp)
                    .clip(CircleShape)
                    .background(primaryColor)
            )
        }
    }
}

@Composable
internal fun rememberStretchingLens(
    index: Int,
    slot: Dp,
    dragCentre: Dp? = null
): Pair<() -> Dp, () -> Dp> {
    val currentIndex by rememberUpdatedState(index)
    val currentSlot by rememberUpdatedState(slot)
    val currentCentre by rememberUpdatedState(dragCentre)
    var leftPos by remember { mutableFloatStateOf(slot.value * index) }
    var rightPos by remember { mutableFloatStateOf(slot.value * (index + 1)) }
    var leftVel by remember { mutableFloatStateOf(0f) }
    var rightVel by remember { mutableFloatStateOf(0f) }
    var dragged by remember { mutableStateOf(false) }
    var stretchValue by remember { mutableFloatStateOf(1f) }
    var stretchVel by remember { mutableFloatStateOf(0f) }

    val trackSpring = remember { spring<Float>(dampingRatio = 1f, stiffness = 2800f) }
    val rubberLead = remember { spring<Float>(dampingRatio = 0.55f, stiffness = 380f) }
    val rubberTrail = remember { spring<Float>(dampingRatio = 0.45f, stiffness = 240f) }
    val stretchLead = remember { spring<Float>(dampingRatio = 1f, stiffness = 520f) }
    val stretchFollow = remember { spring<Float>(dampingRatio = 1f, stiffness = 170f) }
    val stretchTrack = remember { spring<Float>(dampingRatio = 0.5f, stiffness = 520f) }
    val stretchReturn = remember { spring<Float>(dampingRatio = 0.4f, stiffness = 300f) }

    LaunchedEffect(Unit) {
        var lastFrame = 0L
        var prevCentreFrame: Float? = null
        var asleep = false
        while (true) {
            if (asleep) {
                val at = Triple(currentIndex, currentSlot, currentCentre)
                snapshotFlow { Triple(currentIndex, currentSlot, currentCentre) }.first { it != at }
                asleep = false
                lastFrame = 0L
            }
            withFrameNanos { frame ->
                val dt = if (lastFrame == 0L) 0.016f else ((frame - lastFrame) / 1e9f).coerceIn(0f, 0.032f)
                lastFrame = frame
                val slotV = currentSlot.value
                val centre = currentCentre
                val stretchTarget: Float
                val stretchSpring: SpringSpec<Float>
                if (centre != null) {
                    dragged = true
                    val speed = abs(centre.value - (prevCentreFrame ?: centre.value))
                    prevCentreFrame = centre.value
                    stretchTarget = (1f + speed / slotV * 0.9f).coerceAtMost(1.45f)
                    stretchSpring = stretchTrack
                } else {
                    prevCentreFrame = null
                    stretchTarget = 1f
                    stretchSpring = stretchReturn
                }
                val toLeft: Float
                val toRight: Float
                val lead: SpringSpec<Float>
                val follow: SpringSpec<Float>
                if (centre != null) {
                    val half = slotV / 2f * stretchValue
                    toLeft = centre.value - half
                    toRight = centre.value + half
                    lead = trackSpring
                    follow = trackSpring
                } else {
                    toLeft = slotV * currentIndex
                    toRight = slotV * (currentIndex + 1)
                    val pair = if (dragged) rubberLead to rubberTrail else stretchLead to stretchFollow
                    lead = pair.first
                    follow = pair.second
                }
                val movingRight = toLeft > leftPos
                val lSpec = if (movingRight) follow else lead
                val rSpec = if (movingRight) lead else follow
                val steps = (dt / 0.0075f).toInt().coerceIn(1, 6)
                val h = dt / steps
                repeat(steps) {
                    val sAccel = stretchSpring.stiffness * (stretchTarget - stretchValue) -
                        2f * stretchSpring.dampingRatio * sqrt(stretchSpring.stiffness) * stretchVel
                    stretchVel += sAccel * h
                    stretchValue += stretchVel * h

                    val lAccel = lSpec.stiffness * (toLeft - leftPos) -
                        2f * lSpec.dampingRatio * sqrt(lSpec.stiffness) * leftVel
                    leftVel += lAccel * h
                    leftPos += leftVel * h

                    val rAccel = rSpec.stiffness * (toRight - rightPos) -
                        2f * rSpec.dampingRatio * sqrt(rSpec.stiffness) * rightVel
                    rightVel += rAccel * h
                    rightPos += rightVel * h
                }
                if (!leftPos.isFinite() || !rightPos.isFinite() || abs(leftPos) > 10000f || abs(rightPos) > 10000f) {
                    leftPos = toLeft
                    rightPos = toRight
                    leftVel = 0f
                    rightVel = 0f
                }
                if (centre == null &&
                    abs(toLeft - leftPos) < 0.01f &&
                    abs(toRight - rightPos) < 0.01f &&
                    abs(leftVel) < 0.05f &&
                    abs(rightVel) < 0.05f
                ) {
                    leftPos = toLeft
                    rightPos = toRight
                    leftVel = 0f
                    rightVel = 0f
                    dragged = false
                    if (abs(stretchValue - 1f) < 0.001f && abs(stretchVel) < 0.01f) {
                        stretchValue = 1f
                        stretchVel = 0f
                        asleep = true
                    }
                }
            }
        }
    }
    return ({ leftPos.dp } to { rightPos.dp })
}