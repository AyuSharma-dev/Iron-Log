package com.ironlog.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ironlog.app.data.model.BodyPart
import com.ironlog.app.ui.icons.AppIcon
import com.ironlog.app.ui.icons.IconSpec
import com.ironlog.app.ui.icons.icon
import com.ironlog.app.ui.theme.TextSecondary
import com.ironlog.app.ui.theme.TextTertiary

/** Rounded square holding a body part icon, tinted with that part's accent. */
@Composable
fun BodyPartBadge(
    bodyPart: BodyPart,
    modifier: Modifier = Modifier,
    boxSize: Int = 40,
    iconSize: Int = 22
) {
    Box(
        modifier = modifier
            .size(boxSize.dp)
            .background(bodyPart.accent.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        AppIcon(
            spec = bodyPart.icon(),
            contentDescription = bodyPart.label,
            modifier = Modifier.size(iconSize.dp),
            tint = bodyPart.accent
        )
    }
}

/** Small circular badge for equipment, used inside exercise rows. */
@Composable
fun EquipmentBadge(
    spec: IconSpec,
    accent: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(34.dp)
            .background(accent.copy(alpha = 0.12f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        AppIcon(
            spec = spec,
            contentDescription = contentDescription,
            modifier = Modifier.size(18.dp),
            tint = accent
        )
    }
}

/** Selectable body part pill used on the picker and the "start a day" row. */
@Composable
fun BodyPartChip(
    bodyPart: BodyPart,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = bodyPart.accent
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .background(
                if (selected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer,
                shape
            )
            .border(
                BorderStroke(
                    1.dp,
                    if (selected) accent.copy(alpha = 0.75f) else MaterialTheme.colorScheme.outline
                ),
                shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AppIcon(
            spec = bodyPart.icon(),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = if (selected) accent else TextSecondary
        )
        Text(
            text = bodyPart.label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) accent else TextSecondary,
            maxLines = 1
        )
    }
}

/** Compact read-only pill showing which body parts a saved workout covered. */
@Composable
fun BodyPartTag(bodyPart: BodyPart, modifier: Modifier = Modifier) {
    val accent = bodyPart.accent
    Row(
        modifier = modifier
            .background(accent.copy(alpha = 0.13f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AppIcon(
            spec = bodyPart.icon(),
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = accent
        )
        Text(
            text = bodyPart.label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            maxLines = 1
        )
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = TextTertiary,
        modifier = modifier
    )
}

/** Number / value pair used across the stat rows. */
@Composable
fun StatTile(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    /** Optional smaller line under the label, e.g. the volume next to total weight. */
    detail: String? = null
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextTertiary,
            maxLines = 1
        )
        if (detail != null) {
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary.copy(alpha = 0.7f),
                maxLines = 1
            )
        }
    }
}

/**
 * Small centred numeric input for the set rows. Built on BasicTextField because
 * OutlinedTextField's 56dp minimum height is far too tall for a dense table.
 */
@Composable
fun CompactNumberField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    decimal: Boolean = false,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    val shape = RoundedCornerShape(10.dp)
    BasicTextField(
        value = value,
        onValueChange = { onValueChange(sanitizeNumeric(it, decimal)) },
        singleLine = true,
        textStyle = MaterialTheme.typography.titleMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        ),
        cursorBrush = SolidColor(accent),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number
        ),
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, shape)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        decorationBox = { innerTextField ->
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextTertiary
                    )
                }
                innerTextField()
            }
        }
    )
}

/** Keeps input to digits, with at most one decimal point when [decimal] is set. */
private fun sanitizeNumeric(input: String, decimal: Boolean): String {
    val filtered = input.filter { it.isDigit() || (decimal && it == '.') }
    if (!decimal) return filtered.take(4)
    val dot = filtered.indexOf('.')
    if (dot == -1) return filtered.take(5)
    val head = filtered.substring(0, dot + 1)
    val tail = filtered.substring(dot + 1).filter { it.isDigit() }.take(2)
    return (head + tail).take(7)
}

@Composable
fun EmptyState(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = TextTertiary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium, color = TextSecondary) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    )
}
