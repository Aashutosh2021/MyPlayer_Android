package com.myplayer.app.ui.screens.settings.studio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.myplayer.app.ui.theme.ThemeState

private fun studioShape(radius: Dp, isCrimson: Boolean): Shape =
    if (isCrimson) RectangleShape else RoundedCornerShape(radius)

private fun studioCircleOrSquare(isCrimson: Boolean): Shape =
    if (isCrimson) RectangleShape else CircleShape

private fun studioSegmentedShape(index: Int, count: Int, isCrimson: Boolean): Shape {
    if (isCrimson) return RectangleShape
    return when {
        count <= 1 -> RoundedCornerShape(24.dp)
        index == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
        index == count - 1 -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
        else -> RoundedCornerShape(6.dp)
    }
}

@Composable
private fun studioCrimsonBorder(width: Dp = 1.5.dp): BorderStroke? =
    if (ThemeState.isCrimsonTheme) BorderStroke(width, MaterialTheme.colorScheme.outline) else null

@Composable
private fun studioBadgeColors(tone: Int): Pair<Color, Color> {
    val cs = MaterialTheme.colorScheme
    return when (Math.floorMod(tone, 3)) {
        0 -> cs.primary to cs.onPrimary
        1 -> cs.secondary to cs.onSecondary
        else -> cs.tertiary to cs.onTertiary
    }
}

@Composable
fun StudioExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = modifier,
        thumbContent = {
            Icon(
                imageVector = if (checked) Icons.Rounded.Check else Icons.Rounded.Close,
                contentDescription = null,
                modifier = Modifier.size(SwitchDefaults.IconSize)
            )
        }
    )
}

@Composable
fun StudioAccountCard(
    name: String,
    subtitle: String,
    avatarUrl: String? = null,
    isSignedIn: Boolean,
    expanded: Boolean = false,
    onToggleExpand: () -> Unit = {},
    onSignInClick: () -> Unit = {},
    onManageClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    expandedContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    val isCrimson = ThemeState.isCrimsonTheme
    val cs = MaterialTheme.colorScheme
    val cardShape = studioShape(20.dp, isCrimson)
    val avatarShape = studioCircleOrSquare(isCrimson)
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "studio_account_chevron"
    )
    val hasExpandPanel = expandedContent != null

    val onRowClick: () -> Unit = {
        when {
            !isSignedIn -> onSignInClick()
            hasExpandPanel -> onToggleExpand()
            onManageClick != null -> onManageClick()
            else -> onToggleExpand()
        }
    }

    Surface(
        shape = cardShape,
        color = cs.surfaceContainerHigh,
        border = studioCrimsonBorder(),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onRowClick)
                    .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)
            ) {
                if (isSignedIn && !avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(avatarShape)
                            .then(
                                if (isCrimson) Modifier.border(1.dp, cs.outline, avatarShape) else Modifier
                            )
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(avatarShape)
                            .background(cs.primaryContainer)
                            .then(
                                if (isCrimson) Modifier.border(1.dp, cs.outline, avatarShape) else Modifier
                            )
                    ) {
                        Icon(
                            imageVector = if (isSignedIn) Icons.Rounded.Person else Icons.Rounded.Add,
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isSignedIn && onManageClick != null && hasExpandPanel) {
                    TextButton(
                        onClick = onManageClick,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Manage",
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.primary
                        )
                    }
                }

                when {
                    hasExpandPanel -> {
                        IconButton(onClick = onToggleExpand) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = if (expanded) "Collapse" else "Expand",
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.rotate(chevronRotation)
                            )
                        }
                    }
                    isSignedIn && onManageClick != null -> {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = cs.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(20.dp)
                        )
                    }
                    !isSignedIn -> {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = cs.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(20.dp)
                        )
                    }
                }
            }

            if (expandedContent != null) {
                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = cs.outlineVariant.copy(alpha = if (isCrimson) 1f else 0.45f)
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            content = expandedContent
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StudioSearchPill(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String = "Search settings",
    modifier: Modifier = Modifier
) {
    val isCrimson = ThemeState.isCrimsonTheme
    val cs = MaterialTheme.colorScheme
    val shape = studioCircleOrSquare(isCrimson)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cs.surfaceContainerHighest, shape)
            .then(
                if (isCrimson) Modifier.border(1.5.dp, cs.outline, shape) else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = cs.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    color = cs.onSurfaceVariant,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = cs.onSurface,
                    fontSize = 15.sp
                ),
                cursorBrush = SolidColor(cs.primary),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotBlank()) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Clear search",
                tint = cs.onSurfaceVariant,
                modifier = Modifier
                    .size(20.dp)
                    .clip(studioCircleOrSquare(isCrimson))
                    .clickable { onQueryChange("") }
            )
        }
    }
}

@Composable
fun StudioQuickToggleRow(
    darkModeLabel: String,
    isDarkActive: Boolean,
    onCycleDarkMode: () -> Unit,
    dynamicActive: Boolean,
    onToggleDynamic: () -> Unit,
    pureBlackActive: Boolean,
    onTogglePureBlack: () -> Unit,
    modifier: Modifier = Modifier,
    dynamicLabel: String = "Dynamic",
    pureBlackLabel: String = "Pure black"
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        StudioQuickToggleTile(
            icon = Icons.Rounded.Contrast,
            label = darkModeLabel,
            active = isDarkActive,
            onClick = onCycleDarkMode,
            modifier = Modifier.weight(1f)
        )
        StudioQuickToggleTile(
            icon = Icons.Rounded.Palette,
            label = dynamicLabel,
            active = dynamicActive,
            onClick = onToggleDynamic,
            modifier = Modifier.weight(1f)
        )
        StudioQuickToggleTile(
            icon = Icons.Rounded.DarkMode,
            label = pureBlackLabel,
            active = pureBlackActive,
            onClick = onTogglePureBlack,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StudioQuickToggleTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isCrimson = ThemeState.isCrimsonTheme
    val cs = MaterialTheme.colorScheme
    val shape = studioShape(16.dp, isCrimson)
    val bgColor = if (active) cs.primary.copy(alpha = 0.16f) else cs.surfaceContainer
    val contentColor = if (active) cs.primary else cs.onSurfaceVariant
    val borderWidth = when {
        active -> 1.5.dp
        isCrimson -> 1.dp
        else -> 0.dp
    }
    val borderColor = when {
        active -> cs.primary
        isCrimson -> cs.outline
        else -> Color.Transparent
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick)
            .background(bgColor, shape)
            .border(width = borderWidth, color = borderColor, shape = shape)
            .padding(vertical = 12.dp, horizontal = 8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StudioSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title.uppercase(),
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 6.dp, bottom = 8.dp)
    )
}

data class StudioHubRowItem(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val badgeDot: Boolean = false,
    val badgeTone: Int = 0,
    val onClick: () -> Unit
)

@Composable
fun StudioHubCard(
    rows: List<StudioHubRowItem>,
    modifier: Modifier = Modifier
) {
    if (rows.isEmpty()) return
    val isCrimson = ThemeState.isCrimsonTheme
    val cs = MaterialTheme.colorScheme
    val cardShape = studioShape(20.dp, isCrimson)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(cs.surfaceContainer, cardShape)
            .then(
                if (isCrimson) Modifier.border(1.5.dp, cs.outline, cardShape) else Modifier
            )
    ) {
        rows.forEachIndexed { index, row ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .padding(start = 68.dp)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(cs.outlineVariant.copy(alpha = if (isCrimson) 0.7f else 0.4f))
                )
            }
            StudioHubRow(row = row, isCrimson = isCrimson)
        }
    }
}

@Composable
private fun StudioHubRow(
    row: StudioHubRowItem,
    isCrimson: Boolean
) {
    val cs = MaterialTheme.colorScheme
    val (badgeBg, badgeTint) = studioBadgeColors(row.badgeTone)
    val badgeShape = studioShape(12.dp, isCrimson)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = row.onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(badgeShape)
                .background(badgeBg, badgeShape)
                .then(
                    if (isCrimson) Modifier.border(1.dp, cs.outline, badgeShape) else Modifier
                )
        ) {
            Icon(
                imageVector = row.icon,
                contentDescription = null,
                tint = badgeTint,
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = row.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (row.badgeDot) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Badge(containerColor = cs.error)
                }
            }
            Text(
                text = row.subtitle,
                fontSize = 12.5.sp,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = cs.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun StudioSubScreenScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(cs.background)
            .statusBarsPadding()
    ) {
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
            Text(
                text = title,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            actions()
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = com.myplayer.app.data.preferences.StudioRuntimeBridge.resolveSafeBottomPadding(navBottomPadding, 28.dp)
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content
        )
    }
}

data class StudioExpressiveItem(
    val icon: ImageVector? = null,
    val title: String,
    val subtitle: String? = null,
    val enabled: Boolean = true,
    val isHighlighted: Boolean = false,
    val showBadge: Boolean = false,
    val onClick: (() -> Unit)? = null,
    val trailing: (@Composable () -> Unit)? = null
)

@Composable
fun StudioExpressiveGroup(
    title: String? = null,
    items: List<StudioExpressiveItem>,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val isCrimson = ThemeState.isCrimsonTheme
    val cs = MaterialTheme.colorScheme

    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = cs.primary,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 8.dp)
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items.forEachIndexed { index, item ->
                val shape = studioSegmentedShape(index, items.size, isCrimson)
                Surface(
                    shape = shape,
                    color = cs.surfaceContainer,
                    border = studioCrimsonBorder(),
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize()
                ) {
                    StudioExpressiveItemRow(item = item, isCrimson = isCrimson)
                }
            }
        }
    }
}

@Composable
private fun StudioExpressiveItemRow(
    item: StudioExpressiveItem,
    isCrimson: Boolean
) {
    val cs = MaterialTheme.colorScheme
    val iconBadgeShape = studioShape(12.dp, isCrimson)
    val iconTint = when {
        !item.enabled -> cs.onSurface.copy(alpha = 0.38f)
        else -> cs.primary.copy(alpha = 0.90f)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = item.enabled && item.onClick != null) { item.onClick?.invoke() }
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        if (item.icon != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(iconBadgeShape)
                    .background(
                        cs.primary.copy(alpha = if (item.isHighlighted) 0.16f else 0.10f),
                        iconBadgeShape
                    )
                    .then(
                        if (isCrimson) Modifier.border(1.dp, cs.outline, iconBadgeShape) else Modifier
                    )
            ) {
                if (item.showBadge) {
                    BadgedBox(badge = { Badge(containerColor = cs.error) }) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(16.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (item.enabled) cs.onSurface else cs.onSurface.copy(alpha = 0.38f)
            )
            if (!item.subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (item.enabled) cs.onSurfaceVariant else cs.onSurface.copy(alpha = 0.38f)
                )
            }
        }

        if (item.trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            item.trailing.invoke()
        }
    }
}

@Composable
fun <T> StudioRadioPickerDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    val isCrimson = ThemeState.isCrimsonTheme
    val cs = MaterialTheme.colorScheme
    val dialogShape = studioShape(24.dp, isCrimson)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = dialogShape,
            color = cs.surfaceContainerHigh,
            border = studioCrimsonBorder(2.dp),
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(top = 20.dp, bottom = 12.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    options.forEach { (value, label) ->
                        val isSelected = value == selected
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelect(value)
                                    onDismiss()
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = {
                                    onSelect(value)
                                    onDismiss()
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = cs.primary,
                                    unselectedColor = cs.onSurfaceVariant
                                )
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) cs.onSurface else cs.onSurfaceVariant
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(text = "Cancel", color = cs.primary)
                    }
                }
            }
        }
    }
}

@Composable
fun StudioSliderDialog(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    valueLabel: (Float) -> String,
    onReset: (() -> Unit)? = null,
    onConfirm: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val isCrimson = ThemeState.isCrimsonTheme
    val cs = MaterialTheme.colorScheme
    val dialogShape = studioShape(24.dp, isCrimson)
    var currentValue by remember(value, range) {
        mutableFloatStateOf(value.coerceIn(range.start, range.endInclusive))
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = dialogShape,
            color = cs.surfaceContainerHigh,
            border = studioCrimsonBorder(2.dp),
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = valueLabel(currentValue),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.primary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Slider(
                    value = currentValue,
                    onValueChange = { currentValue = it },
                    valueRange = range,
                    steps = steps,
                    colors = SliderDefaults.colors(
                        thumbColor = cs.primary,
                        activeTrackColor = cs.primary,
                        inactiveTrackColor = cs.surfaceContainerHighest
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (onReset != null) {
                        TextButton(onClick = {
                            onReset()
                            onDismiss()
                        }) {
                            Text(text = "Reset", color = cs.onSurfaceVariant)
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) {
                        Text(text = "Cancel", color = cs.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    TextButton(onClick = {
                        onConfirm(currentValue)
                        onDismiss()
                    }) {
                        Text(text = "Done", color = cs.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun <T> StudioMultiSelectDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: Set<T>,
    onConfirm: (Set<T>) -> Unit,
    onDismiss: () -> Unit
) {
    val isCrimson = ThemeState.isCrimsonTheme
    val cs = MaterialTheme.colorScheme
    val dialogShape = studioShape(24.dp, isCrimson)
    var currentSelection by remember(selected) { mutableStateOf(selected) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = dialogShape,
            color = cs.surfaceContainerHigh,
            border = studioCrimsonBorder(2.dp),
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(top = 20.dp, bottom = 12.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    options.forEach { (value, label) ->
                        val isChecked = value in currentSelection
                        val toggle = {
                            currentSelection = if (isChecked) {
                                currentSelection - value
                            } else {
                                currentSelection + value
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = toggle)
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { toggle() },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = cs.primary,
                                    checkmarkColor = cs.onPrimary,
                                    uncheckedColor = cs.onSurfaceVariant
                                )
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isChecked) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isChecked) cs.onSurface else cs.onSurfaceVariant
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(text = "Cancel", color = cs.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    TextButton(onClick = {
                        onConfirm(currentSelection)
                        onDismiss()
                    }) {
                        Text(text = "Apply", color = cs.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
