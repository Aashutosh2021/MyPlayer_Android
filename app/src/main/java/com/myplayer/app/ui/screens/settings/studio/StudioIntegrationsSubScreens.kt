package com.myplayer.app.ui.screens.settings.studio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SmartButton
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.myplayer.app.data.`import`.MultiSourcePlaylistImporter
import com.myplayer.app.data.`import`.PlaylistSourceType
import com.myplayer.app.data.preferences.StudioCatalogs
import com.myplayer.app.data.preferences.StudioRuntimeBridge
import com.myplayer.app.data.preferences.StudioSettingsSnapshot
import com.myplayer.app.data.preferences.StudioSettingsStore
import com.myplayer.app.ui.theme.ThemeState
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val DEFAULT_DISCORD_ACTIVITY_TYPE = "2"
private const val DEFAULT_DISCORD_STATE_TEMPLATE = "{artist.name}"
private const val DEFAULT_DISCORD_DETAILS_TEMPLATE = "{song.name}"
private const val DEFAULT_DISCORD_BUTTON1_LABEL = "Listen on YouTube Music"
private const val DEFAULT_DISCORD_BUTTON1_URL = "https://music.youtube.com/watch?v={song.id}"
private const val DEFAULT_DISCORD_BUTTON2_LABEL = "Visit MyPlayer"
private const val DEFAULT_DISCORD_BUTTON2_URL = "https://github.com/Aashutosh2021/MyPlayer_Android"
private const val DEFAULT_DISCORD_USER_STATUS = "online"

private const val DEFAULT_SCROBBLE_MIN_DURATION_SEC = 30
private const val DEFAULT_SCROBBLE_DELAY_PERCENT = 0.5f
private const val DEFAULT_SCROBBLE_DELAY_SECONDS = 180

private fun integrationShape(radius: Dp, isCrimson: Boolean): Shape =
    if (isCrimson) RectangleShape else RoundedCornerShape(radius)

private fun integrationCircleOrSquare(isCrimson: Boolean): Shape =
    if (isCrimson) RectangleShape else CircleShape

@Composable
private fun integrationBorder(width: Dp = 1.5.dp): BorderStroke? =
    if (ThemeState.isCrimsonTheme) BorderStroke(width, MaterialTheme.colorScheme.outline) else null

private fun renderDiscordPreviewTemplate(template: String): String =
    template
        .replace("{song.name}", "Midnight Echoes")
        .replace("{artist.name}", "Luna Rivera")
        .replace("{album.name}", "Night Drive")
        .replace("{song.id}", "dQw4w9WgXcQ")
        .ifBlank { "—" }

private fun formatDiscordStatusLabel(status: String): String = when (status.lowercase()) {
    "online" -> "Online"
    "idle" -> "Idle"
    "dnd" -> "Do Not Disturb"
    "invisible" -> "Invisible"
    else -> status.replaceFirstChar { it.uppercase() }
}

private fun formatDurationCompact(seconds: Int): String {
    val clamped = seconds.coerceAtLeast(0)
    val mins = clamped / 60
    val secs = clamped % 60
    return if (mins > 0) "${clamped}s (${mins}m ${secs}s)" else "${clamped}s"
}

private enum class DiscordEditorField(
    val title: String,
    val placeholder: String,
    val supportsTemplateChips: Boolean,
    val defaultValue: String,
    val helperText: String? = null
) {
    ACTIVITY_NAME(
        title = "Activity Name",
        placeholder = "MyPlayer",
        supportsTemplateChips = false,
        defaultValue = "",
        helperText = "Leave blank to display MyPlayer."
    ),
    DETAILS_TEMPLATE(
        title = "Details Template",
        placeholder = DEFAULT_DISCORD_DETAILS_TEMPLATE,
        supportsTemplateChips = true,
        defaultValue = DEFAULT_DISCORD_DETAILS_TEMPLATE,
        helperText = "Shown as the main line in your Rich Presence card."
    ),
    STATE_TEMPLATE(
        title = "State Template",
        placeholder = DEFAULT_DISCORD_STATE_TEMPLATE,
        supportsTemplateChips = true,
        defaultValue = DEFAULT_DISCORD_STATE_TEMPLATE,
        helperText = "Shown directly below the details line."
    ),
    BUTTON1_LABEL(
        title = "Button 1 Label",
        placeholder = DEFAULT_DISCORD_BUTTON1_LABEL,
        supportsTemplateChips = false,
        defaultValue = DEFAULT_DISCORD_BUTTON1_LABEL
    ),
    BUTTON1_URL(
        title = "Button 1 URL",
        placeholder = DEFAULT_DISCORD_BUTTON1_URL,
        supportsTemplateChips = true,
        defaultValue = DEFAULT_DISCORD_BUTTON1_URL,
        helperText = "Use {song.id} to link directly to the active track."
    ),
    BUTTON2_LABEL(
        title = "Button 2 Label",
        placeholder = DEFAULT_DISCORD_BUTTON2_LABEL,
        supportsTemplateChips = false,
        defaultValue = DEFAULT_DISCORD_BUTTON2_LABEL
    ),
    BUTTON2_URL(
        title = "Button 2 URL",
        placeholder = DEFAULT_DISCORD_BUTTON2_URL,
        supportsTemplateChips = false,
        defaultValue = DEFAULT_DISCORD_BUTTON2_URL
    )
}

@Composable
fun StudioDiscordAdvancedSection(
    snapshot: StudioSettingsSnapshot,
    onUpdate: (StudioSettingsSnapshot) -> Unit,
    modifier: Modifier = Modifier
) {
    var showActivityTypeDialog by remember { mutableStateOf(false) }
    var showUserStatusDialog by remember { mutableStateOf(false) }
    var activeEditor by remember { mutableStateOf<DiscordEditorField?>(null) }

    val activityTypeLabel = StudioCatalogs.DiscordActivityTypes[snapshot.discordActivityType]
        ?: "Listening"
    val effectiveActivityName = snapshot.discordActivityName.ifBlank { "MyPlayer" }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StudioExpressiveGroup(
            title = "Discord Rich Presence",
            items = listOf(
                StudioExpressiveItem(
                    icon = Icons.Rounded.Tune,
                    title = "Advanced mode",
                    subtitle = "Customize activity type, templates, buttons, and status",
                    isHighlighted = snapshot.discordAdvancedMode,
                    onClick = {
                        onUpdate(snapshot.copy(discordAdvancedMode = !snapshot.discordAdvancedMode))
                    },
                    trailing = {
                        Switch(
                            checked = snapshot.discordAdvancedMode,
                            onCheckedChange = { enabled ->
                                onUpdate(snapshot.copy(discordAdvancedMode = enabled))
                            }
                        )
                    }
                )
            )
        )

        AnimatedVisibility(
            visible = snapshot.discordAdvancedMode,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                DiscordRichPresencePreviewCard(
                    activityTypeLabel = activityTypeLabel,
                    activityName = effectiveActivityName,
                    detailsText = renderDiscordPreviewTemplate(snapshot.discordDetailsTemplate),
                    stateText = renderDiscordPreviewTemplate(snapshot.discordStateTemplate),
                    userStatus = snapshot.discordUserStatus,
                    button1Label = snapshot.discordButton1Label.takeIf { snapshot.discordButton1Enabled && it.isNotBlank() },
                    button2Label = snapshot.discordButton2Label.takeIf { snapshot.discordButton2Enabled && it.isNotBlank() }
                )

                StudioExpressiveGroup(
                    title = "Presence Content",
                    items = listOf(
                        StudioExpressiveItem(
                            icon = Icons.Rounded.SportsEsports,
                            title = "Activity Type",
                            subtitle = activityTypeLabel,
                            onClick = { showActivityTypeDialog = true }
                        ),
                        StudioExpressiveItem(
                            icon = Icons.Rounded.TextFields,
                            title = "Activity Name",
                            subtitle = effectiveActivityName,
                            onClick = { activeEditor = DiscordEditorField.ACTIVITY_NAME }
                        ),
                        StudioExpressiveItem(
                            icon = Icons.Rounded.MusicNote,
                            title = "Details Template",
                            subtitle = snapshot.discordDetailsTemplate.ifBlank { "Not set" },
                            onClick = { activeEditor = DiscordEditorField.DETAILS_TEMPLATE }
                        ),
                        StudioExpressiveItem(
                            icon = Icons.Rounded.GraphicEq,
                            title = "State Template",
                            subtitle = snapshot.discordStateTemplate.ifBlank { "Not set" },
                            onClick = { activeEditor = DiscordEditorField.STATE_TEMPLATE }
                        ),
                        StudioExpressiveItem(
                            icon = Icons.Rounded.CheckCircle,
                            title = "User Status",
                            subtitle = formatDiscordStatusLabel(snapshot.discordUserStatus),
                            onClick = { showUserStatusDialog = true }
                        )
                    )
                )

                StudioExpressiveGroup(
                    title = "Presence Buttons",
                    items = listOf(
                        StudioExpressiveItem(
                            icon = Icons.Rounded.SmartButton,
                            title = "Button 1",
                            subtitle = if (snapshot.discordButton1Enabled) "Shown on your Discord card" else "Hidden",
                            onClick = {
                                onUpdate(snapshot.copy(discordButton1Enabled = !snapshot.discordButton1Enabled))
                            },
                            trailing = {
                                Switch(
                                    checked = snapshot.discordButton1Enabled,
                                    onCheckedChange = { enabled ->
                                        onUpdate(snapshot.copy(discordButton1Enabled = enabled))
                                    }
                                )
                            }
                        ),
                        StudioExpressiveItem(
                            icon = Icons.Rounded.TextFields,
                            title = "Button 1 Label",
                            subtitle = snapshot.discordButton1Label.ifBlank { "Not set" },
                            enabled = snapshot.discordButton1Enabled,
                            onClick = { activeEditor = DiscordEditorField.BUTTON1_LABEL }
                        ),
                        StudioExpressiveItem(
                            icon = Icons.Rounded.Link,
                            title = "Button 1 URL",
                            subtitle = snapshot.discordButton1Url.ifBlank { "Not set" },
                            enabled = snapshot.discordButton1Enabled,
                            onClick = { activeEditor = DiscordEditorField.BUTTON1_URL }
                        ),
                        StudioExpressiveItem(
                            icon = Icons.Rounded.SmartButton,
                            title = "Button 2",
                            subtitle = if (snapshot.discordButton2Enabled) "Shown on your Discord card" else "Hidden",
                            onClick = {
                                onUpdate(snapshot.copy(discordButton2Enabled = !snapshot.discordButton2Enabled))
                            },
                            trailing = {
                                Switch(
                                    checked = snapshot.discordButton2Enabled,
                                    onCheckedChange = { enabled ->
                                        onUpdate(snapshot.copy(discordButton2Enabled = enabled))
                                    }
                                )
                            }
                        ),
                        StudioExpressiveItem(
                            icon = Icons.Rounded.TextFields,
                            title = "Button 2 Label",
                            subtitle = snapshot.discordButton2Label.ifBlank { "Not set" },
                            enabled = snapshot.discordButton2Enabled,
                            onClick = { activeEditor = DiscordEditorField.BUTTON2_LABEL }
                        ),
                        StudioExpressiveItem(
                            icon = Icons.Rounded.Link,
                            title = "Button 2 URL",
                            subtitle = snapshot.discordButton2Url.ifBlank { "Not set" },
                            enabled = snapshot.discordButton2Enabled,
                            onClick = { activeEditor = DiscordEditorField.BUTTON2_URL }
                        )
                    )
                )
            }
        }
    }

    if (showActivityTypeDialog) {
        val options = listOf(
            "2" to "Listening",
            "0" to "Playing",
            "3" to "Watching",
            "5" to "Competing"
        )
        StudioRadioPickerDialog(
            title = "Activity Type",
            options = options,
            selected = snapshot.discordActivityType.ifBlank { DEFAULT_DISCORD_ACTIVITY_TYPE },
            onSelect = { selected ->
                onUpdate(snapshot.copy(discordActivityType = selected))
            },
            onDismiss = { showActivityTypeDialog = false }
        )
    }

    if (showUserStatusDialog) {
        val options = listOf("online", "idle", "dnd").map { status ->
            status to formatDiscordStatusLabel(status)
        }
        StudioRadioPickerDialog(
            title = "User Status",
            options = options,
            selected = snapshot.discordUserStatus.ifBlank { DEFAULT_DISCORD_USER_STATUS },
            onSelect = { selected ->
                onUpdate(snapshot.copy(discordUserStatus = selected))
            },
            onDismiss = { showUserStatusDialog = false }
        )
    }

    activeEditor?.let { field ->
        val currentValue = when (field) {
            DiscordEditorField.ACTIVITY_NAME -> snapshot.discordActivityName
            DiscordEditorField.DETAILS_TEMPLATE -> snapshot.discordDetailsTemplate
            DiscordEditorField.STATE_TEMPLATE -> snapshot.discordStateTemplate
            DiscordEditorField.BUTTON1_LABEL -> snapshot.discordButton1Label
            DiscordEditorField.BUTTON1_URL -> snapshot.discordButton1Url
            DiscordEditorField.BUTTON2_LABEL -> snapshot.discordButton2Label
            DiscordEditorField.BUTTON2_URL -> snapshot.discordButton2Url
        }
        StudioTextEditorDialog(
            title = field.title,
            initialValue = currentValue,
            placeholder = field.placeholder,
            helperText = field.helperText,
            templateTokens = if (field.supportsTemplateChips) {
                if (field == DiscordEditorField.BUTTON1_URL) {
                    listOf("{song.id}")
                } else {
                    listOf("{song.name}", "{artist.name}", "{album.name}")
                }
            } else {
                emptyList()
            },
            onReset = {
                val updated = when (field) {
                    DiscordEditorField.ACTIVITY_NAME -> snapshot.copy(discordActivityName = field.defaultValue)
                    DiscordEditorField.DETAILS_TEMPLATE -> snapshot.copy(discordDetailsTemplate = field.defaultValue)
                    DiscordEditorField.STATE_TEMPLATE -> snapshot.copy(discordStateTemplate = field.defaultValue)
                    DiscordEditorField.BUTTON1_LABEL -> snapshot.copy(discordButton1Label = field.defaultValue)
                    DiscordEditorField.BUTTON1_URL -> snapshot.copy(discordButton1Url = field.defaultValue)
                    DiscordEditorField.BUTTON2_LABEL -> snapshot.copy(discordButton2Label = field.defaultValue)
                    DiscordEditorField.BUTTON2_URL -> snapshot.copy(discordButton2Url = field.defaultValue)
                }
                onUpdate(updated)
            },
            onConfirm = { value ->
                val trimmed = value.trim()
                val updated = when (field) {
                    DiscordEditorField.ACTIVITY_NAME -> snapshot.copy(discordActivityName = trimmed)
                    DiscordEditorField.DETAILS_TEMPLATE -> snapshot.copy(discordDetailsTemplate = trimmed)
                    DiscordEditorField.STATE_TEMPLATE -> snapshot.copy(discordStateTemplate = trimmed)
                    DiscordEditorField.BUTTON1_LABEL -> snapshot.copy(discordButton1Label = trimmed)
                    DiscordEditorField.BUTTON1_URL -> snapshot.copy(discordButton1Url = trimmed)
                    DiscordEditorField.BUTTON2_LABEL -> snapshot.copy(discordButton2Label = trimmed)
                    DiscordEditorField.BUTTON2_URL -> snapshot.copy(discordButton2Url = trimmed)
                }
                onUpdate(updated)
            },
            onDismiss = { activeEditor = null }
        )
    }
}

@Composable
private fun DiscordRichPresencePreviewCard(
    activityTypeLabel: String,
    activityName: String,
    detailsText: String,
    stateText: String,
    userStatus: String,
    button1Label: String?,
    button2Label: String?
) {
    val isCrimson = ThemeState.isCrimsonTheme
    val cs = MaterialTheme.colorScheme
    val cardShape = integrationShape(20.dp, isCrimson)
    val artShape = integrationShape(14.dp, isCrimson)
    val pillShape = integrationCircleOrSquare(isCrimson)
    val statusColor = when (userStatus.lowercase()) {
        "online" -> cs.primary
        "idle" -> cs.tertiary
        "dnd" -> cs.error
        else -> cs.outlineVariant
    }

    Surface(
        shape = cardShape,
        color = cs.surfaceContainerHigh,
        border = integrationBorder(),
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "$activityTypeLabel to $activityName".uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = pillShape,
                    color = cs.surfaceContainerHighest,
                    tonalElevation = 0.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = formatDiscordStatusLabel(userStatus),
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(artShape)
                        .background(cs.primaryContainer)
                        .then(
                            if (isCrimson) Modifier.border(1.dp, cs.outline, artShape) else Modifier
                        )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = cs.onPrimaryContainer,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = detailsText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stateText,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(pillShape)
                            .background(cs.surfaceContainerHighest)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.42f)
                                .height(4.dp)
                                .clip(pillShape)
                                .background(cs.primary)
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "1:28",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                        Text(
                            text = "3:32",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }

            if (button1Label != null || button2Label != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOfNotNull(button1Label, button2Label).forEach { label ->
                        Surface(
                            shape = integrationShape(10.dp, isCrimson),
                            color = cs.surfaceContainerHighest,
                            border = if (isCrimson) BorderStroke(1.dp, cs.outline) else null,
                            tonalElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = cs.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = "Live preview with sample track metadata",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant.copy(alpha = 0.75f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioTextEditorDialog(
    title: String,
    initialValue: String,
    placeholder: String,
    helperText: String? = null,
    templateTokens: List<String> = emptyList(),
    onReset: () -> Unit,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val isCrimson = ThemeState.isCrimsonTheme
    val cs = MaterialTheme.colorScheme
    val dialogShape = integrationShape(24.dp, isCrimson)
    var text by remember(initialValue) { mutableStateOf(initialValue) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = dialogShape,
            color = cs.surfaceContainerHigh,
            border = integrationBorder(2.dp),
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface
                )

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(placeholder) },
                    singleLine = true,
                    shape = integrationShape(14.dp, isCrimson),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = cs.primary,
                        unfocusedBorderColor = cs.outlineVariant,
                        focusedTextColor = cs.onSurface,
                        unfocusedTextColor = cs.onSurface
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (helperText != null) {
                    Text(
                        text = helperText,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }

                if (templateTokens.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        templateTokens.forEach { token ->
                            SuggestionChip(
                                onClick = {
                                    text = if (text.isEmpty() || text.endsWith(" ")) {
                                        text + token
                                    } else {
                                        "$text $token"
                                    }
                                },
                                label = {
                                    Text(
                                        text = token,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = {
                        onReset()
                        onDismiss()
                    }) {
                        Text("Reset", color = cs.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = cs.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    TextButton(onClick = {
                        onConfirm(text)
                        onDismiss()
                    }) {
                        Text("Save", color = cs.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private fun maskLastfmValue(value: String): String = when {
    value.isBlank() -> "Using built-in default"
    value.length <= 6 -> "••••••"
    else -> "${value.take(3)}••••••${value.takeLast(3)}"
}

@Composable
fun StudioScrobbleConfigSection(
    snapshot: StudioSettingsSnapshot,
    onUpdate: (StudioSettingsSnapshot) -> Unit,
    modifier: Modifier = Modifier,
    store: StudioSettingsStore? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val resolvedStore = remember(store, context) {
        store ?: runCatching {
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                StudioSubScreenEntryPoint::class.java
            ).studioSettingsStore()
        }.getOrNull()
    }

    var showMinDurationDialog by remember { mutableStateOf(false) }
    var showDelayPercentDialog by remember { mutableStateOf(false) }
    var showDelaySecondsDialog by remember { mutableStateOf(false) }
    var showCustomApiKeyDialog by remember { mutableStateOf(false) }
    var showCustomApiSecretDialog by remember { mutableStateOf(false) }

    val delayPercentInt = (snapshot.scrobbleDelayPercent * 100f).roundToInt().coerceIn(30, 95)

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        StudioExpressiveGroup(
            title = "Scrobbling Rules",
            items = listOf(
                StudioExpressiveItem(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Now Playing",
                    subtitle = "Update your live listening status as soon as playback starts",
                    onClick = {
                        onUpdate(snapshot.copy(lastfmUseNowPlaying = !snapshot.lastfmUseNowPlaying))
                    },
                    trailing = {
                        Switch(
                            checked = snapshot.lastfmUseNowPlaying,
                            onCheckedChange = { enabled ->
                                onUpdate(snapshot.copy(lastfmUseNowPlaying = enabled))
                            }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.Favorite,
                    title = "Send Likes",
                    subtitle = "Mirror liked tracks as loved songs on Last.fm",
                    onClick = {
                        onUpdate(snapshot.copy(lastfmUseSendLikes = !snapshot.lastfmUseSendLikes))
                    },
                    trailing = {
                        Switch(
                            checked = snapshot.lastfmUseSendLikes,
                            onCheckedChange = { enabled ->
                                onUpdate(snapshot.copy(lastfmUseSendLikes = enabled))
                            }
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.Timer,
                    title = "Min track duration",
                    subtitle = "Skip scrobbling tracks shorter than ${snapshot.scrobbleMinDurationSec}s",
                    onClick = { showMinDurationDialog = true }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.Percent,
                    title = "Scrobble delay percent",
                    subtitle = "Scrobble after $delayPercentInt% of track playback",
                    onClick = { showDelayPercentDialog = true }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.Schedule,
                    title = "Scrobble delay seconds",
                    subtitle = "Or after ${formatDurationCompact(snapshot.scrobbleDelaySeconds)}, whichever comes first",
                    onClick = { showDelaySecondsDialog = true }
                )
            )
        )

        StudioExpressiveGroup(
            title = "Custom Last.fm API Credentials (Optional)",
            items = listOf(
                StudioExpressiveItem(
                    icon = Icons.Rounded.Key,
                    title = "Custom API key",
                    subtitle = maskLastfmValue(snapshot.lastfmCustomApiKey),
                    onClick = { showCustomApiKeyDialog = true }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.Key,
                    title = "Custom shared secret",
                    subtitle = maskLastfmValue(snapshot.lastfmCustomApiSecret),
                    onClick = { showCustomApiSecretDialog = true }
                )
            )
        )
    }

    if (showCustomApiKeyDialog) {
        StudioTextInputDialog(
            title = "Last.fm API key",
            initialValue = snapshot.lastfmCustomApiKey,
            placeholder = "Leave blank to use default",
            helperText = "Optional personal Last.fm API key stored only on this device.",
            onReset = {
                val updated = snapshot.copy(lastfmCustomApiKey = "")
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(lastfmCustomApiKey = "")
                )
                onUpdate(updated)
                scope.launch { resolvedStore?.setLastfmCustomApiKey("") }
            },
            onConfirm = { raw ->
                val cleaned = raw.trim()
                val updated = snapshot.copy(lastfmCustomApiKey = cleaned)
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(lastfmCustomApiKey = cleaned)
                )
                onUpdate(updated)
                scope.launch { resolvedStore?.setLastfmCustomApiKey(cleaned) }
            },
            onDismiss = { showCustomApiKeyDialog = false }
        )
    }

    if (showCustomApiSecretDialog) {
        StudioTextInputDialog(
            title = "Last.fm shared secret",
            initialValue = snapshot.lastfmCustomApiSecret,
            placeholder = "Leave blank to use default",
            helperText = "Optional personal Last.fm shared secret used to sign scrobble requests.",
            isSecret = true,
            onReset = {
                val updated = snapshot.copy(lastfmCustomApiSecret = "")
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(lastfmCustomApiSecret = "")
                )
                onUpdate(updated)
                scope.launch { resolvedStore?.setLastfmCustomApiSecret("") }
            },
            onConfirm = { raw ->
                val cleaned = raw.trim()
                val updated = snapshot.copy(lastfmCustomApiSecret = cleaned)
                StudioRuntimeBridge.syncSnapshot(
                    context,
                    StudioRuntimeBridge.snapshot.copy(lastfmCustomApiSecret = cleaned)
                )
                onUpdate(updated)
                scope.launch { resolvedStore?.setLastfmCustomApiSecret(cleaned) }
            },
            onDismiss = { showCustomApiSecretDialog = false }
        )
    }

    if (showMinDurationDialog) {
        StudioSliderDialog(
            title = "Min track duration",
            value = snapshot.scrobbleMinDurationSec.toFloat(),
            range = 10f..60f,
            steps = 49,
            valueLabel = { "${it.roundToInt()}s" },
            onReset = {
                onUpdate(snapshot.copy(scrobbleMinDurationSec = DEFAULT_SCROBBLE_MIN_DURATION_SEC))
            },
            onConfirm = { next ->
                onUpdate(snapshot.copy(scrobbleMinDurationSec = next.roundToInt().coerceIn(10, 60)))
            },
            onDismiss = { showMinDurationDialog = false }
        )
    }

    if (showDelayPercentDialog) {
        StudioSliderDialog(
            title = "Scrobble delay percent",
            value = (snapshot.scrobbleDelayPercent * 100f).coerceIn(30f, 95f),
            range = 30f..95f,
            steps = 12,
            valueLabel = { "${it.roundToInt()}%" },
            onReset = {
                onUpdate(snapshot.copy(scrobbleDelayPercent = DEFAULT_SCROBBLE_DELAY_PERCENT))
            },
            onConfirm = { next ->
                onUpdate(snapshot.copy(scrobbleDelayPercent = (next.roundToInt().coerceIn(30, 95)) / 100f))
            },
            onDismiss = { showDelayPercentDialog = false }
        )
    }

    if (showDelaySecondsDialog) {
        StudioSliderDialog(
            title = "Scrobble delay seconds",
            value = snapshot.scrobbleDelaySeconds.toFloat(),
            range = 30f..360f,
            steps = 32,
            valueLabel = { formatDurationCompact(it.roundToInt()) },
            onReset = {
                onUpdate(snapshot.copy(scrobbleDelaySeconds = DEFAULT_SCROBBLE_DELAY_SECONDS))
            },
            onConfirm = { next ->
                onUpdate(snapshot.copy(scrobbleDelaySeconds = next.roundToInt().coerceIn(30, 360)))
            },
            onDismiss = { showDelaySecondsDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioMultiSourceImportDialog(
    onImportUrl: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val isCrimson = ThemeState.isCrimsonTheme
    val cs = MaterialTheme.colorScheme
    val dialogShape = integrationShape(24.dp, isCrimson)
    val badgeShape = integrationCircleOrSquare(isCrimson)

    var url by remember { mutableStateOf("") }
    val detectedSource = remember(url) { MultiSourcePlaylistImporter.detectSource(url) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = true)
    ) {
        Surface(
            shape = dialogShape,
            color = cs.surfaceContainerHigh,
            border = integrationBorder(2.dp),
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(integrationShape(12.dp, isCrimson))
                            .background(cs.primaryContainer)
                            .then(
                                if (isCrimson) Modifier.border(1.dp, cs.outline, integrationShape(12.dp, isCrimson)) else Modifier
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Import Playlist or Album",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface
                        )
                        Text(
                            text = "No login or API key needed",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PlaylistSourceType.entries.forEach { source ->
                        val isDetected = source == detectedSource
                        Surface(
                            shape = badgeShape,
                            color = if (isDetected) cs.primaryContainer else cs.surfaceContainerHighest,
                            border = if (isDetected) {
                                BorderStroke(1.dp, cs.primary)
                            } else if (isCrimson) {
                                BorderStroke(1.dp, cs.outline)
                            } else {
                                null
                            },
                            tonalElevation = 0.dp
                        ) {
                            Text(
                                text = source.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isDetected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isDetected) cs.onPrimaryContainer else cs.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Playlist or album URL") },
                    placeholder = { Text("https://open.spotify.com/playlist/...") },
                    singleLine = true,
                    trailingIcon = {
                        if (url.isNotEmpty()) {
                            IconButton(onClick = { url = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear URL",
                                    tint = cs.onSurfaceVariant
                                )
                            }
                        }
                    },
                    shape = integrationShape(14.dp, isCrimson),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = cs.primary,
                        unfocusedBorderColor = cs.outlineVariant,
                        focusedTextColor = cs.onSurface,
                        unfocusedTextColor = cs.onSurface
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                val badgeBg = when {
                    url.isBlank() -> cs.surfaceContainerHighest
                    detectedSource != null -> cs.primaryContainer
                    else -> cs.errorContainer
                }
                val badgeTint = when {
                    url.isBlank() -> cs.onSurfaceVariant
                    detectedSource != null -> cs.onPrimaryContainer
                    else -> cs.onErrorContainer
                }
                val badgeIcon = when {
                    url.isBlank() -> Icons.Rounded.Link
                    detectedSource != null -> Icons.Rounded.CheckCircle
                    else -> Icons.Rounded.ErrorOutline
                }
                val badgeText = when {
                    url.isBlank() -> "Paste a public link from Spotify, Apple Music, JioSaavn, Deezer, or Gaana."
                    detectedSource != null -> "${detectedSource.label} link detected — ready to import."
                    else -> "Link not recognized. Check that it is a public playlist or album URL."
                }

                Surface(
                    shape = integrationShape(12.dp, isCrimson),
                    color = badgeBg,
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            tint = badgeTint,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (detectedSource != null) FontWeight.Medium else FontWeight.Normal,
                            color = badgeTint
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = cs.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onImportUrl(url.trim())
                            onDismiss()
                        },
                        enabled = detectedSource != null,
                        shape = integrationShape(14.dp, isCrimson)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import")
                    }
                }
            }
        }
    }
}

@Composable
fun StudioUpdaterSummaryCard(
    currentVersion: String,
    versionCode: Int,
    autoCheck: Boolean,
    notificationsEnabled: Boolean,
    betaEnabled: Boolean,
    onAutoCheckChange: (Boolean) -> Unit,
    onNotificationsChange: (Boolean) -> Unit,
    onBetaChange: (Boolean) -> Unit,
    onCheckNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isCrimson = ThemeState.isCrimsonTheme
    val cs = MaterialTheme.colorScheme
    val cardShape = integrationShape(24.dp, isCrimson)
    val badgeShape = integrationShape(14.dp, isCrimson)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = cardShape,
            color = cs.surfaceContainerHigh,
            border = integrationBorder(),
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(badgeShape)
                            .background(cs.primaryContainer)
                            .then(
                                if (isCrimson) Modifier.border(1.dp, cs.outline, badgeShape) else Modifier
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "MyPlayer $currentVersion",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface
                        )
                        Text(
                            text = "Build $versionCode • ${if (betaEnabled) "Beta channel" else "Stable channel"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                Button(
                    onClick = onCheckNow,
                    shape = integrationShape(14.dp, isCrimson),
                    contentPadding = PaddingValues(vertical = 12.dp, horizontal = 16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Update,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Check for updates", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        StudioExpressiveGroup(
            title = "Update Preferences",
            items = listOf(
                StudioExpressiveItem(
                    icon = Icons.Rounded.Update,
                    title = "Auto-check for updates",
                    subtitle = "Automatically check GitHub releases in the background",
                    onClick = { onAutoCheckChange(!autoCheck) },
                    trailing = {
                        Switch(
                            checked = autoCheck,
                            onCheckedChange = onAutoCheckChange
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.Notifications,
                    title = "Update notifications",
                    subtitle = "Alert when a newer build is ready to install",
                    enabled = autoCheck,
                    onClick = { onNotificationsChange(!notificationsEnabled) },
                    trailing = {
                        Switch(
                            checked = notificationsEnabled,
                            onCheckedChange = onNotificationsChange,
                            enabled = autoCheck
                        )
                    }
                ),
                StudioExpressiveItem(
                    icon = Icons.Rounded.BugReport,
                    title = "Beta updates",
                    subtitle = "Include pre-release builds with early features",
                    onClick = { onBetaChange(!betaEnabled) },
                    trailing = {
                        Switch(
                            checked = betaEnabled,
                            onCheckedChange = onBetaChange
                        )
                    }
                )
            )
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioBugReportDialog(
    appVersion: String,
    versionCode: Int,
    deviceSummary: String,
    onSendEmail: (category: String, notes: String) -> Unit,
    onCopyInfo: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val isCrimson = ThemeState.isCrimsonTheme
    val cs = MaterialTheme.colorScheme
    val dialogShape = integrationShape(24.dp, isCrimson)
    val categories = remember { listOf("Playback", "Crash", "Lyrics", "UI", "Downloads", "Other") }

    var selectedCategory by remember { mutableStateOf(categories.first()) }
    var notes by remember { mutableStateOf("") }

    val formattedReport = remember(appVersion, versionCode, deviceSummary, selectedCategory, notes) {
        buildString {
            appendLine("MyPlayer Bug Report")
            appendLine("Category: $selectedCategory")
            appendLine("Version: $appVersion ($versionCode)")
            appendLine("Device: $deviceSummary")
            if (notes.isNotBlank()) {
                appendLine()
                appendLine("Notes:")
                appendLine(notes.trim())
            }
        }.trim()
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = dialogShape,
            color = cs.surfaceContainerHigh,
            border = integrationBorder(2.dp),
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(integrationShape(12.dp, isCrimson))
                            .background(cs.errorContainer)
                            .then(
                                if (isCrimson) Modifier.border(1.dp, cs.outline, integrationShape(12.dp, isCrimson)) else Modifier
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = null,
                            tint = cs.onErrorContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Report a Bug",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface
                        )
                        Text(
                            text = "Review attached info before sending",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Category",
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.primary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        categories.forEach { category ->
                            val isSelected = category == selectedCategory
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedCategory = category },
                                label = {
                                    Text(
                                        text = category,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = cs.primaryContainer,
                                    selectedLabelColor = cs.onPrimaryContainer
                                )
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("What happened? (optional)") },
                    placeholder = { Text("Steps to reproduce, track name, or error message...") },
                    minLines = 3,
                    maxLines = 5,
                    shape = integrationShape(14.dp, isCrimson),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = cs.primary,
                        unfocusedBorderColor = cs.outlineVariant,
                        focusedTextColor = cs.onSurface,
                        unfocusedTextColor = cs.onSurface
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    shape = integrationShape(14.dp, isCrimson),
                    color = cs.surfaceContainer,
                    border = if (isCrimson) BorderStroke(1.dp, cs.outline) else null,
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Device & App Info Preview",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurfaceVariant
                        )
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
                        Text(
                            text = formattedReport,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { onCopyInfo(formattedReport) },
                        shape = integrationShape(14.dp, isCrimson),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy Info")
                    }
                    Button(
                        onClick = {
                            onSendEmail(selectedCategory, notes.trim())
                            onDismiss()
                        },
                        shape = integrationShape(14.dp, isCrimson),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Email,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Send Email")
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
