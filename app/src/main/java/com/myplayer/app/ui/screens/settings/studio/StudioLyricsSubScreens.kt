package com.myplayer.app.ui.screens.settings.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatLineSpacing
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.myplayer.app.data.preferences.AiProviderPreset
import com.myplayer.app.data.preferences.StudioCatalogs
import com.myplayer.app.data.preferences.StudioLyricsAnimStyle
import com.myplayer.app.data.preferences.StudioLyricsPosition
import com.myplayer.app.data.preferences.StudioSettingsSnapshot
import com.myplayer.app.data.preferences.StudioSettingsStore
import com.myplayer.app.ui.theme.ThemeState
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

// ─── Shared internal helpers for Studio sub-screens ─────────────────────────

internal fun subScreenShape(radius: Dp, isCrimson: Boolean): Shape =
    if (isCrimson) RectangleShape else RoundedCornerShape(radius)

@Composable
internal fun subScreenCrimsonBorder(width: Dp = 1.5.dp): BorderStroke? =
    if (ThemeState.isCrimsonTheme) BorderStroke(width, MaterialTheme.colorScheme.outline) else null

@Composable
internal fun StudioSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    val cs = MaterialTheme.colorScheme
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = cs.onPrimary,
            checkedTrackColor = cs.primary,
            uncheckedThumbColor = cs.onSurfaceVariant,
            uncheckedTrackColor = cs.surfaceContainerHighest,
            uncheckedBorderColor = cs.outlineVariant
        )
    )
}

@Composable
internal fun StudioChevron() {
    Icon(
        imageVector = Icons.Rounded.ChevronRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
        modifier = Modifier.size(20.dp)
    )
}

@Composable
internal fun StudioNoteBanner(
    text: String,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme
    Surface(
        shape = subScreenShape(18.dp, isCrimson),
        color = cs.surfaceContainerHigh,
        border = subScreenCrimsonBorder(1.dp),
        tonalElevation = 0.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = cs.primary,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(18.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
internal fun StudioConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String = "Clear",
    destructive: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = subScreenShape(24.dp, isCrimson),
            color = cs.surfaceContainerHigh,
            border = subScreenCrimsonBorder(2.dp),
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
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(text = "Cancel", color = cs.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    TextButton(onClick = {
                        onConfirm()
                        onDismiss()
                    }) {
                        Text(
                            text = confirmLabel,
                            color = if (destructive) cs.error else cs.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun StudioTextInputDialog(
    title: String,
    initialValue: String,
    placeholder: String = "",
    helperText: String? = null,
    singleLine: Boolean = true,
    isSecret: Boolean = false,
    suggestions: List<String> = emptyList(),
    onReset: (() -> Unit)? = null,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    var revealSecret by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = subScreenShape(24.dp, isCrimson),
            color = cs.surfaceContainerHigh,
            border = subScreenCrimsonBorder(2.dp),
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
                if (!helperText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = helperText,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = if (placeholder.isNotEmpty()) {
                        { Text(placeholder, color = cs.onSurfaceVariant.copy(alpha = 0.7f)) }
                    } else null,
                    singleLine = singleLine,
                    minLines = if (singleLine) 1 else 4,
                    maxLines = if (singleLine) 1 else 8,
                    visualTransformation = if (isSecret && !revealSecret) {
                        PasswordVisualTransformation()
                    } else {
                        VisualTransformation.None
                    },
                    trailingIcon = if (isSecret) {
                        {
                            IconButton(onClick = { revealSecret = !revealSecret }) {
                                Icon(
                                    imageVector = if (revealSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (revealSecret) "Hide value" else "Show value",
                                    tint = cs.onSurfaceVariant
                                )
                            }
                        }
                    } else null,
                    shape = subScreenShape(14.dp, isCrimson),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = cs.primary,
                        unfocusedBorderColor = cs.outlineVariant,
                        focusedTextColor = cs.onSurface,
                        unfocusedTextColor = cs.onSurface,
                        cursorColor = cs.primary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (suggestions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        suggestions.forEach { suggestion ->
                            FilterChip(
                                selected = text == suggestion,
                                onClick = { text = suggestion },
                                label = {
                                    Text(
                                        text = suggestion,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                shape = subScreenShape(12.dp, isCrimson),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = cs.primaryContainer,
                                    selectedLabelColor = cs.onPrimaryContainer
                                )
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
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
                        onConfirm(text.trim())
                        onDismiss()
                    }) {
                        Text(text = "Save", color = cs.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private fun maskApiKey(key: String): String = when {
    key.isBlank() -> "Not set"
    key.length <= 8 -> "••••••••"
    else -> "${key.take(4)}••••••${key.takeLast(4)}"
}

private fun lyricsProviderDisplayName(id: String): String = when (id) {
    "Paxsenix" -> "Paxsenix"
    "LrcLib" -> "LRCLIB"
    "BetterLyrics" -> "BetterLyrics"
    "LyricsPlus" -> "LyricsPlus"
    "KuGou" -> "KuGou"
    "YouTubeSubtitle" -> "YouTube Subtitles"
    "YouTube" -> "YouTube Music"
    else -> id
}

private fun isLyricsProviderEnabled(snapshot: StudioSettingsSnapshot, id: String): Boolean = when (id) {
    "Paxsenix" -> snapshot.enablePaxsenix
    "LrcLib" -> snapshot.enableLrcLib
    "BetterLyrics" -> snapshot.enableBetterLyrics
    "LyricsPlus" -> snapshot.enableLyricsPlus
    "KuGou" -> snapshot.enableKugou
    else -> true
}

// ─── 1. Lyrics Settings ──────────────────────────────────────────────────────

@Composable
fun StudioLyricsSettingsScreen(
    snapshot: StudioSettingsSnapshot,
    store: StudioSettingsStore,
    onBack: () -> Unit,
    onOpenAiTranslation: () -> Unit = {},
    onOpenRomanization: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme

    var showPositionDialog by remember { mutableStateOf(false) }
    var showTextSizeDialog by remember { mutableStateOf(false) }
    var showLineSpacingDialog by remember { mutableStateOf(false) }
    var showAnimStyleDialog by remember { mutableStateOf(false) }

    val enabledRomanizeCount = snapshot.romanizeLanguages.values.count { it }
    val targetLangLabel = StudioCatalogs.LanguageOptions[snapshot.translateLanguage] ?: snapshot.translateLanguage

    StudioSubScreenScaffold(
        title = "Lyrics",
        onBack = onBack,
        modifier = modifier
    ) {
        item {
            StudioExpressiveGroup(
                title = "Providers",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Lyrics,
                        title = "Paxsenix",
                        subtitle = "Word-synced lyrics with broad catalog coverage",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.enablePaxsenix,
                                onCheckedChange = { scope.launch { store.setEnablePaxsenix(it) } }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Lyrics,
                        title = "LRCLIB",
                        subtitle = "Open community synced & plain lyrics",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.enableLrcLib,
                                onCheckedChange = { scope.launch { store.setEnableLrcLib(it) } }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Lyrics,
                        title = "BetterLyrics",
                        subtitle = "Time-synced TTML lyrics with word timing",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.enableBetterLyrics,
                                onCheckedChange = { scope.launch { store.setEnableBetterLyrics(it) } }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Lyrics,
                        title = "LyricsPlus",
                        subtitle = "Apple-style rich synced fallback source",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.enableLyricsPlus,
                                onCheckedChange = { scope.launch { store.setEnableLyricsPlus(it) } }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Lyrics,
                        title = "KuGou",
                        subtitle = "Large Asian and international lyric database",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.enableKugou,
                                onCheckedChange = { scope.launch { store.setEnableKugou(it) } }
                            )
                        }
                    )
                )
            )
        }

        item {
            StudioNoteBanner(
                text = "YouTube Music & YouTube Subtitles are always kept available as built-in fallback providers. Reorder all sources below to set lookup priority."
            )
        }

        item {
            val order = snapshot.lyricsProviderOrder
            StudioExpressiveGroup(
                title = "Provider priority",
                items = order.mapIndexed { index, providerId ->
                    val enabled = isLyricsProviderEnabled(snapshot, providerId)
                    StudioExpressiveItem(
                        title = "${index + 1}. ${lyricsProviderDisplayName(providerId)}",
                        subtitle = when {
                            providerId == "YouTube" || providerId == "YouTubeSubtitle" -> "Built-in fallback"
                            enabled -> "Enabled"
                            else -> "Disabled"
                        },
                        enabled = enabled,
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = { scope.launch { store.moveProvider(index, index - 1) } },
                                    enabled = index > 0,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowUpward,
                                        contentDescription = "Move up",
                                        tint = if (index > 0) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.3f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { scope.launch { store.moveProvider(index, index + 1) } },
                                    enabled = index < order.lastIndex,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDownward,
                                        contentDescription = "Move down",
                                        tint = if (index < order.lastIndex) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.3f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    )
                }
            )
        }

        item {
            StudioExpressiveGroup(
                title = "Language tools",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "AI lyrics translation",
                        subtitle = "${snapshot.aiProvider} • Target: $targetLangLabel",
                        onClick = onOpenAiTranslation,
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Translate,
                        title = "Romanization",
                        subtitle = buildString {
                            append(if (snapshot.lyricsRomanizeAsMain) "Main text • " else "")
                            append("$enabledRomanizeCount of ${StudioCatalogs.DefaultRomanizeLanguages.size} languages")
                        },
                        onClick = onOpenRomanization,
                        trailing = { StudioChevron() }
                    )
                )
            )
        }

        item {
            StudioExpressiveGroup(
                title = "Display",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.FormatAlignCenter,
                        title = "Lyrics text position",
                        subtitle = snapshot.lyricsPosition.label,
                        onClick = { showPositionDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.FormatSize,
                        title = "Text size",
                        subtitle = "${snapshot.lyricsTextSize.roundToInt()} sp",
                        onClick = { showTextSizeDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.FormatLineSpacing,
                        title = "Line spacing",
                        subtitle = String.format(Locale.US, "%.1f×", snapshot.lyricsLineSpacing),
                        onClick = { showLineSpacingDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Animation style",
                        subtitle = snapshot.lyricsAnimStyle.label,
                        onClick = { showAnimStyleDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Glow effect",
                        subtitle = "Soft luminous highlight on the active lyric line",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.lyricsGlowEffect,
                                onCheckedChange = { scope.launch { store.setLyricsGlowEffect(it) } }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.People,
                        title = "Respect agent positioning",
                        subtitle = "Align duet and multi-singer lines on opposite sides",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.respectAgentPositioning,
                                onCheckedChange = { scope.launch { store.setRespectAgentPositioning(it) } }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.TouchApp,
                        title = "Change lyrics on tap",
                        subtitle = "Seek playback to a line when tapped",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.lyricsClick,
                                onCheckedChange = { scope.launch { store.setLyricsClick(it) } }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Fullscreen,
                        title = "Hide status bar on fullscreen",
                        subtitle = "Immersive lyrics view without system status icons",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.hideStatusBarOnFullscreen,
                                onCheckedChange = { scope.launch { store.setHideStatusBarOnFullscreen(it) } }
                            )
                        }
                    )
                )
            )
        }

        if (isCrimson) {
            item { Spacer(modifier = Modifier.height(4.dp)) }
        }
    }

    if (showPositionDialog) {
        StudioRadioPickerDialog(
            title = "Lyrics text position",
            options = StudioLyricsPosition.entries.map { it to it.label },
            selected = snapshot.lyricsPosition,
            onSelect = { scope.launch { store.setLyricsPosition(it) } },
            onDismiss = { showPositionDialog = false }
        )
    }

    if (showTextSizeDialog) {
        StudioSliderDialog(
            title = "Lyrics text size",
            value = snapshot.lyricsTextSize.coerceIn(24f, 48f),
            range = 24f..48f,
            steps = 23,
            valueLabel = { "${it.roundToInt()} sp" },
            onReset = { scope.launch { store.setLyricsTextSize(36f) } },
            onConfirm = { scope.launch { store.setLyricsTextSize(it.roundToInt().toFloat()) } },
            onDismiss = { showTextSizeDialog = false }
        )
    }

    if (showLineSpacingDialog) {
        StudioSliderDialog(
            title = "Line spacing",
            value = snapshot.lyricsLineSpacing.coerceIn(1.0f, 1.8f),
            range = 1.0f..1.8f,
            steps = 7,
            valueLabel = { String.format(Locale.US, "%.1f×", it) },
            onReset = { scope.launch { store.setLyricsLineSpacing(1.3f) } },
            onConfirm = { value ->
                val snapped = (value * 10f).roundToInt() / 10f
                scope.launch { store.setLyricsLineSpacing(snapped) }
            },
            onDismiss = { showLineSpacingDialog = false }
        )
    }

    if (showAnimStyleDialog) {
        StudioRadioPickerDialog(
            title = "Animation style",
            options = StudioLyricsAnimStyle.entries.map { it to it.label },
            selected = snapshot.lyricsAnimStyle,
            onSelect = { scope.launch { store.setLyricsAnimStyle(it) } },
            onDismiss = { showAnimStyleDialog = false }
        )
    }
}

// ─── 2. AI Lyrics Translation ────────────────────────────────────────────────

@Composable
fun StudioAiTranslationScreen(
    snapshot: StudioSettingsSnapshot,
    store: StudioSettingsStore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val preset: AiProviderPreset? = remember(snapshot.aiProvider) {
        StudioCatalogs.findAiPreset(snapshot.aiProvider)
    }
    val isDeepL = snapshot.aiProvider.equals("DeepL", ignoreCase = true)

    var showProviderDialog by remember { mutableStateOf(false) }
    var showBaseUrlDialog by remember { mutableStateOf(false) }
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var showDeepLApiKeyDialog by remember { mutableStateOf(false) }
    var showDeepLFormalityDialog by remember { mutableStateOf(false) }
    var showModelDialog by remember { mutableStateOf(false) }
    var showModeDialog by remember { mutableStateOf(false) }
    var showPromptDialog by remember { mutableStateOf(false) }
    var showTargetLangDialog by remember { mutableStateOf(false) }

    val translateModes = remember {
        listOf("Literal", "Transcribed") + StudioCatalogs.TranslateModes.filterNot {
            it.equals("Literal", ignoreCase = true) || it.equals("Transcribed", ignoreCase = true)
        }
    }
    val targetLanguageOptions = remember {
        StudioCatalogs.LanguageOptions.entries
            .filterNot { it.key == "system" }
            .map { it.key to it.value }
    }
    val currentTargetLabel = StudioCatalogs.LanguageOptions[snapshot.translateLanguage] ?: snapshot.translateLanguage

    StudioSubScreenScaffold(
        title = "AI lyrics translation",
        onBack = onBack,
        modifier = modifier
    ) {
        item {
            StudioExpressiveGroup(
                title = "Provider",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "AI provider",
                        subtitle = preset?.label ?: snapshot.aiProvider,
                        onClick = { showProviderDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Link,
                        title = "Custom base URL",
                        subtitle = snapshot.aiBaseUrl.ifBlank { "Not configured" },
                        onClick = { showBaseUrlDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Key,
                        title = "API key",
                        subtitle = maskApiKey(snapshot.aiApiKey),
                        onClick = { showApiKeyDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Memory,
                        title = "Model",
                        subtitle = snapshot.aiModel.ifBlank { "Default / not set" },
                        enabled = !isDeepL,
                        onClick = { showModelDialog = true },
                        trailing = { StudioChevron() }
                    )
                )
            )
        }

        item {
            StudioExpressiveGroup(
                title = "DeepL",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Key,
                        title = "DeepL API key",
                        subtitle = maskApiKey(snapshot.deeplApiKey),
                        isHighlighted = isDeepL,
                        onClick = { showDeepLApiKeyDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Tune,
                        title = "Formality",
                        subtitle = snapshot.deeplFormality.replaceFirstChar { it.uppercase() }.replace('_', ' '),
                        onClick = { showDeepLFormalityDialog = true },
                        trailing = { StudioChevron() }
                    )
                )
            )
        }

        item {
            StudioExpressiveGroup(
                title = "Translation behavior",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Translate,
                        title = "Target language",
                        subtitle = currentTargetLabel,
                        onClick = { showTargetLangDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Tune,
                        title = "Translation mode",
                        subtitle = snapshot.translateMode.ifBlank { "Literal" },
                        onClick = { showModeDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Code,
                        title = "System prompt",
                        subtitle = snapshot.aiSystemPrompt.ifBlank { "Using built-in translation prompt" },
                        onClick = { showPromptDialog = true },
                        trailing = { StudioChevron() }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.RestartAlt,
                        title = "Reset system prompt",
                        subtitle = "Restore default instructions for line-by-line accuracy",
                        enabled = snapshot.aiSystemPrompt.isNotBlank(),
                        onClick = { scope.launch { store.setAiSystemPrompt("") } }
                    )
                )
            )
        }

        item {
            StudioNoteBanner(
                text = "API keys are stored only on this device. Choose Literal for faithful meaning or Transcribed for phonetic output."
            )
        }
    }

    if (showProviderDialog) {
        StudioRadioPickerDialog(
            title = "AI provider",
            options = StudioCatalogs.AiProviderPresets.map { it.id to it.label },
            selected = snapshot.aiProvider,
            onSelect = { selectedId ->
                val selectedPreset = StudioCatalogs.findAiPreset(selectedId)
                scope.launch {
                    if (selectedPreset != null) {
                        store.setAiProviderPreset(selectedPreset)
                    } else {
                        store.setAiProvider(selectedId)
                    }
                }
            },
            onDismiss = { showProviderDialog = false }
        )
    }

    if (showBaseUrlDialog) {
        StudioTextInputDialog(
            title = "Custom base URL",
            initialValue = snapshot.aiBaseUrl,
            placeholder = "https://api.openai.com/v1/chat/completions",
            helperText = "OpenAI-compatible endpoint URL used for lyrics translation.",
            onReset = preset?.baseUrl?.takeIf { it.isNotEmpty() }?.let { defaultUrl ->
                { scope.launch { store.setAiBaseUrl(defaultUrl) } }
            },
            onConfirm = { scope.launch { store.setAiBaseUrl(it) } },
            onDismiss = { showBaseUrlDialog = false }
        )
    }

    if (showApiKeyDialog) {
        StudioTextInputDialog(
            title = "API key",
            initialValue = snapshot.aiApiKey,
            placeholder = "sk-...",
            helperText = "Stored locally and sent directly to ${preset?.label ?: snapshot.aiProvider}.",
            isSecret = true,
            onConfirm = { scope.launch { store.setAiApiKey(it) } },
            onDismiss = { showApiKeyDialog = false }
        )
    }

    if (showDeepLApiKeyDialog) {
        StudioTextInputDialog(
            title = "DeepL API key",
            initialValue = snapshot.deeplApiKey,
            placeholder = "xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx:fx",
            helperText = "Supports both DeepL Free (:fx) and Pro keys.",
            isSecret = true,
            onConfirm = { scope.launch { store.setDeeplApiKey(it) } },
            onDismiss = { showDeepLApiKeyDialog = false }
        )
    }

    if (showDeepLFormalityDialog) {
        StudioRadioPickerDialog(
            title = "DeepL formality",
            options = StudioCatalogs.DeepLFormalityOptions.map { key ->
                key to key.replaceFirstChar { it.uppercase() }.replace('_', ' ')
            },
            selected = snapshot.deeplFormality,
            onSelect = { scope.launch { store.setDeeplFormality(it) } },
            onDismiss = { showDeepLFormalityDialog = false }
        )
    }

    if (showModelDialog) {
        StudioTextInputDialog(
            title = "Model",
            initialValue = snapshot.aiModel,
            placeholder = preset?.defaultModel ?: "model-id",
            helperText = "Tap a suggested model below or type a custom model identifier.",
            suggestions = preset?.suggestedModels.orEmpty(),
            onReset = preset?.defaultModel?.takeIf { it.isNotEmpty() }?.let { defaultModel ->
                { scope.launch { store.setAiModel(defaultModel) } }
            },
            onConfirm = { scope.launch { store.setAiModel(it) } },
            onDismiss = { showModelDialog = false }
        )
    }

    if (showModeDialog) {
        StudioRadioPickerDialog(
            title = "Translation mode",
            options = translateModes.map { it to it },
            selected = snapshot.translateMode,
            onSelect = { scope.launch { store.setTranslateMode(it) } },
            onDismiss = { showModeDialog = false }
        )
    }

    if (showPromptDialog) {
        StudioTextInputDialog(
            title = "System prompt",
            initialValue = snapshot.aiSystemPrompt,
            placeholder = "Translate each lyric line accurately while preserving rhythm and line breaks.",
            helperText = "Leave blank to use the built-in default prompt.",
            singleLine = false,
            onReset = { scope.launch { store.setAiSystemPrompt("") } },
            onConfirm = { scope.launch { store.setAiSystemPrompt(it) } },
            onDismiss = { showPromptDialog = false }
        )
    }

    if (showTargetLangDialog) {
        StudioRadioPickerDialog(
            title = "Target language",
            options = targetLanguageOptions,
            selected = snapshot.translateLanguage,
            onSelect = { scope.launch { store.setTranslateLanguage(it) } },
            onDismiss = { showTargetLangDialog = false }
        )
    }
}

// ─── 3. Romanization ─────────────────────────────────────────────────────────

@Composable
fun StudioRomanizationScreen(
    snapshot: StudioSettingsSnapshot,
    store: StudioSettingsStore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val isCrimson = ThemeState.isCrimsonTheme
    val languages = remember { StudioCatalogs.DefaultRomanizeLanguages.keys.toList() }
    val allSelected = languages.all { snapshot.romanizeLanguages[it] == true }
    val selectedCount = languages.count { snapshot.romanizeLanguages[it] == true }

    StudioSubScreenScaffold(
        title = "Romanization",
        onBack = onBack,
        modifier = modifier
    ) {
        item {
            StudioExpressiveGroup(
                title = "Display",
                items = listOf(
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Translate,
                        title = "Romanize as main",
                        subtitle = "Show transliterated text as the primary lyric line",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.lyricsRomanizeAsMain,
                                onCheckedChange = { scope.launch { store.setLyricsRomanizeAsMain(it) } }
                            )
                        }
                    ),
                    StudioExpressiveItem(
                        icon = Icons.Rounded.Language,
                        title = "Cyrillic line by line",
                        subtitle = "Romanize Cyrillic lines individually for mixed-language songs",
                        trailing = {
                            StudioSwitch(
                                checked = snapshot.lyricsRomanizeCyrillicByLine,
                                onCheckedChange = { scope.launch { store.setLyricsRomanizeCyrillicByLine(it) } }
                            )
                        }
                    )
                )
            )
        }

        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp)
            ) {
                Text(
                    text = "Languages ($selectedCount/${languages.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.primary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = {
                        val next = !allSelected
                        val updated = languages.associateWith { next }
                        scope.launch { store.setRomanizeLanguages(updated) }
                    }
                ) {
                    Text(
                        text = if (allSelected) "Deselect all" else "Select all",
                        color = cs.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                languages.forEachIndexed { index, language ->
                    val checked = snapshot.romanizeLanguages[language] == true
                    val shape = when {
                        isCrimson -> RectangleShape
                        languages.size <= 1 -> RoundedCornerShape(24.dp)
                        index == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                        index == languages.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
                        else -> RoundedCornerShape(6.dp)
                    }
                    Surface(
                        shape = shape,
                        color = cs.surfaceContainer,
                        border = subScreenCrimsonBorder(),
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch { store.setRomanizeLanguage(language, !checked) }
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    scope.launch { store.setRomanizeLanguage(language, isChecked) }
                                },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = cs.primary,
                                    checkmarkColor = cs.onPrimary,
                                    uncheckedColor = cs.onSurfaceVariant
                                )
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = language,
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (checked) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(if (isCrimson) RectangleShape else CircleShape)
                                        .background(cs.primary)
                                        .then(
                                            if (isCrimson) Modifier.border(1.dp, cs.outline, RectangleShape) else Modifier
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
