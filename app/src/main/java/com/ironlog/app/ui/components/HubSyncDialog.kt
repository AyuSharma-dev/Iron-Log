package com.ironlog.app.ui.components

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import com.ironlog.app.data.HubSync
import com.ironlog.app.data.WorkoutRepository
import com.ironlog.app.ui.theme.DangerRed
import com.ironlog.app.ui.theme.Ember
import com.ironlog.app.ui.theme.Mint
import com.ironlog.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Connection settings for the laptop's Life Hub, with a test button and a manual "Sync now". */
@Composable
fun HubSyncDialog(hub: HubSync, repository: WorkoutRepository, onDismiss: () -> Unit) {
    var url by remember { mutableStateOf(hub.url) }
    var token by remember { mutableStateOf(hub.token) }
    var status by remember { mutableStateOf<String?>(null) }
    var statusOk by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun lastSynced(): String {
        val last = hub.lastSyncMillis
        val text = if (last == 0L) "Not synced yet" else "Last synced " +
            DateUtils.getRelativeTimeSpanString(last, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
        return if (hub.lastError.isNotBlank()) "$text\n${hub.lastError}" else text
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sync to laptop", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Turn Tailscale on, then enter the hub address and HUB_TOKEN_IRONLOG. " +
                        "Once saved, workouts and templates sync automatically a few seconds after each change.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = url, onValueChange = { url = it }, singleLine = true,
                    label = { Text("Hub address") }, placeholder = { Text("https://laptop.tailnet.ts.net:8443") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = token, onValueChange = { token = it }, singleLine = true,
                    label = { Text("Token") }, modifier = Modifier.fillMaxWidth()
                )
                Text(
                    status ?: if (hub.isConfigured) lastSynced() else "Not connected",
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        status == null -> TextSecondary
                        statusOk -> Mint
                        else -> DangerRed
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && url.isNotBlank() && token.isNotBlank(),
                onClick = {
                    hub.saveConnection(url, token)
                    onDismiss()
                }
            ) { Text("Save", color = Ember) }
        },
        dismissButton = {
            Row {
                TextButton(
                    enabled = !busy && url.isNotBlank() && token.isNotBlank(),
                    onClick = {
                        busy = true
                        status = "Testing…"
                        statusOk = false
                        scope.launch {
                            val error = withContext(Dispatchers.IO) { hub.health(url, token) }
                            statusOk = error == null
                            status = error ?: "Connected"
                            busy = false
                        }
                    }
                ) { Text("Test", color = TextSecondary) }
                TextButton(
                    enabled = !busy && url.isNotBlank() && token.isNotBlank(),
                    onClick = {
                        busy = true
                        status = "Syncing…"
                        statusOk = false
                        hub.url = url
                        hub.token = token
                        scope.launch {
                            val error = hub.syncNow(repository)
                            statusOk = error == null
                            status = error ?: "Synced just now"
                            if (error == null) hub.ensurePeriodic()
                            busy = false
                        }
                    }
                ) { Text("Sync now", color = Ember) }
                TextButton(onClick = onDismiss) { Text("Close", color = TextSecondary) }
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    )
}
