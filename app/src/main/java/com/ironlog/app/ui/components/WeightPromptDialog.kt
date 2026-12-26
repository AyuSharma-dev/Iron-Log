package com.ironlog.app.ui.components

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import com.ironlog.app.core.trimZeros
import com.ironlog.app.ui.theme.Ember
import com.ironlog.app.ui.theme.TextSecondary

/**
 * Asked once a day when a session starts. The coach uses it for calorie estimates and body-weight trends.
 * [lastKg] pre-fills the field, since weight barely moves day to day.
 */
@Composable
fun WeightPromptDialog(
    lastKg: Double?,
    onSave: (Double) -> Unit,
    onSkip: () -> Unit
) {
    var text by rememberSaveable { mutableStateOf(lastKg?.trimZeros().orEmpty()) }
    val kg = text.toDoubleOrNull()?.takeIf { it in 20.0..400.0 }

    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text("Today's weight", style = MaterialTheme.typography.titleMedium) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter { c -> c.isDigit() || c == '.' }.take(6) },
                singleLine = true,
                label = { Text("kg") },
                supportingText = { Text("Helps your coach estimate calories burned.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
        },
        confirmButton = {
            TextButton(enabled = kg != null, onClick = { kg?.let(onSave) }) {
                Text("Save", color = if (kg != null) Ember else TextSecondary)
            }
        },
        dismissButton = {
            TextButton(onClick = onSkip) { Text("Skip", color = TextSecondary) }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    )
}
