package com.myplayer.app.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myplayer.app.data.integrations.DiscordRpcManager
import com.myplayer.app.data.integrations.ScrobbleManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DiscordRpcSettingsDialog(
    discordRpcManager: DiscordRpcManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val enabled by discordRpcManager.enabled.collectAsStateWithLifecycle()
    val hasToken by discordRpcManager.hasToken.collectAsStateWithLifecycle()
    val connected by discordRpcManager.connected.collectAsStateWithLifecycle()
    var tokenInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Discord Rich Presence", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Show live \"Listening to [Song] on MyPlayer\" status on your Discord profile.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (connected) "Status: Connected" else if (hasToken) "Status: Ready" else "Status: Token required",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(
                        checked = enabled,
                        onCheckedChange = { discordRpcManager.setEnabled(it) }
                    )
                }
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text(if (hasToken) "Replace Discord Token" else "Discord User Token") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (hasToken) {
                    OutlinedButton(
                        onClick = {
                            discordRpcManager.clearToken()
                            Toast.makeText(context, "Discord RPC disconnected", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Disconnect & Clear Token")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (tokenInput.isNotBlank()) {
                        discordRpcManager.saveToken(tokenInput)
                        discordRpcManager.setEnabled(true)
                        Toast.makeText(context, "Discord RPC token saved", Toast.LENGTH_SHORT).show()
                    }
                    onDismiss()
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun ScrobblingSettingsDialog(
    scrobbleManager: ScrobbleManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lastFmEnabled by scrobbleManager.lastFmEnabled.collectAsStateWithLifecycle()
    val lastFmUser by scrobbleManager.lastFmUsername.collectAsStateWithLifecycle()
    val lbEnabled by scrobbleManager.listenBrainzEnabled.collectAsStateWithLifecycle()
    val lbHasToken by scrobbleManager.listenBrainzHasToken.collectAsStateWithLifecycle()
    val pendingCount by scrobbleManager.pendingQueueCount.collectAsStateWithLifecycle()

    var lbToken by remember { mutableStateOf("") }
    var lfmUser by remember { mutableStateOf(lastFmUser ?: "") }
    var lfmPass by remember { mutableStateOf("") }
    var lfmApiKey by remember { mutableStateOf("") }
    var lfmSecret by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Last.fm & ListenBrainz Scrobbling", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Scrobble plays automatically at 50% (or 4 min). Offline plays are queued ($pendingCount pending) and synced when online.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // ListenBrainz
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (lbHasToken) "ListenBrainz (Connected)" else "ListenBrainz",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Switch(
                        checked = lbEnabled,
                        onCheckedChange = { scrobbleManager.setListenBrainzEnabled(it) }
                    )
                }
                OutlinedTextField(
                    value = lbToken,
                    onValueChange = { lbToken = it },
                    label = { Text(if (lbHasToken) "Update ListenBrainz User Token" else "ListenBrainz User Token") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (lbToken.isNotBlank()) {
                                scrobbleManager.saveListenBrainzToken(lbToken)
                                lbToken = ""
                                Toast.makeText(context, "ListenBrainz connected!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = lbToken.isNotBlank()
                    ) { Text("Save Token") }
                    if (lbHasToken) {
                        OutlinedButton(onClick = { scrobbleManager.disconnectListenBrainz() }) {
                            Text("Disconnect")
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                // Last.fm
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (!lastFmUser.isNullOrBlank()) "Last.fm (@$lastFmUser)" else "Last.fm",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Switch(
                        checked = lastFmEnabled,
                        onCheckedChange = { scrobbleManager.setLastFmEnabled(it) }
                    )
                }
                if (lastFmUser.isNullOrBlank()) {
                    OutlinedTextField(
                        value = lfmUser,
                        onValueChange = { lfmUser = it },
                        label = { Text("Last.fm Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = lfmPass,
                        onValueChange = { lfmPass = it },
                        label = { Text("Last.fm Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = lfmApiKey,
                        onValueChange = { lfmApiKey = it },
                        label = { Text("Last.fm API Key") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = lfmSecret,
                        onValueChange = { lfmSecret = it },
                        label = { Text("Last.fm API Secret") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            busy = true
                            scope.launch(Dispatchers.IO) {
                                val res = scrobbleManager.authenticateLastFm(lfmUser, lfmPass, lfmApiKey, lfmSecret)
                                withContext(Dispatchers.Main) {
                                    busy = false
                                    res.onSuccess { name ->
                                        Toast.makeText(context, "Last.fm signed in as $name", Toast.LENGTH_SHORT).show()
                                    }.onFailure { err ->
                                        Toast.makeText(context, err.message ?: "Last.fm login failed", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        },
                        enabled = !busy && lfmUser.isNotBlank() && lfmPass.isNotBlank() && lfmApiKey.isNotBlank() && lfmSecret.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (busy) "Signing in…" else "Sign in to Last.fm")
                    }
                } else {
                    OutlinedButton(
                        onClick = { scrobbleManager.disconnectLastFm() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Disconnect Last.fm") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}
