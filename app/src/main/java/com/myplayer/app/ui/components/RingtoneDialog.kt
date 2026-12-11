package com.myplayer.app.ui.components

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RingVolume
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.myplayer.app.data.ringtone.MyPlayerRingtoneHelper
import com.myplayer.app.data.ringtone.RingtoneTargetType
import com.myplayer.app.ui.theme.CardBorderOlive
import com.myplayer.app.ui.theme.ThemeState
import com.myplayer.app.ui.theme.liquidGlassPill
import com.myplayer.app.ui.theme.themeShape
import kotlinx.coroutines.launch

@Composable
fun RingtoneDialog(
    localPathOrUri: String?,
    title: String?,
    artist: String?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var canWrite by remember { mutableStateOf(MyPlayerRingtoneHelper.canWriteSystemSettings(context)) }
    var isSaving by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canWrite = MyPlayerRingtoneHelper.canWriteSystemSettings(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = if (ThemeState.isLiquidGlassTheme) Color(0xD80A140E) else MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        icon = { Icon(Icons.Filled.NotificationsActive, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Set as Ringtone / Alarm", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = title?.ifBlank { "Current Track" } ?: "Current Track",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (localPathOrUri.isNullOrBlank()) {
                    Text(
                        text = "This track is streaming online. Download it first or play a local audio file to set it as your ringtone or alarm.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else if (!canWrite) {
                    Text(
                        text = "Android requires \"Modify system settings\" permission to apply custom ringtones and alarms.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = themeShape(12.dp)
                    ) {
                        Text("Grant Permission in Settings", fontWeight = FontWeight.SemiBold)
                    }
                } else if (isSaving) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Saving to system audio...", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    Text("Choose where to apply this track:", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(2.dp))
                    val targets = listOf(
                        Triple(RingtoneTargetType.RINGTONE, Icons.Filled.RingVolume, "Set as Phone Ringtone"),
                        Triple(RingtoneTargetType.ALARM, Icons.Filled.Alarm, "Set as Alarm Sound"),
                        Triple(RingtoneTargetType.NOTIFICATION, Icons.Filled.NotificationsActive, "Set as Notification Tone")
                    )
                    targets.forEach { (type, icon, label) ->
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    isSaving = true
                                    val result = MyPlayerRingtoneHelper.setAsRingtone(
                                        context = context,
                                        sourcePathOrUri = localPathOrUri,
                                        title = title,
                                        artist = artist,
                                        targetType = type
                                    )
                                    isSaving = false
                                    result.onSuccess { message ->
                                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                        onDismiss()
                                    }.onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            err.message ?: "Failed to set audio",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassPill(shape = themeShape(12.dp), borderRadius = 12.dp),
                            shape = themeShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (ThemeState.isCrimsonTheme) Color.White else Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.primary
                            ),
                            border = BorderStroke(1.dp, CardBorderOlive)
                        ) {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(label, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = { if (!isSaving) onDismiss() }) {
                Text("Close")
            }
        }
    )
}
