package com.ironlog.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.ironlog.app.core.longLabel
import com.ironlog.app.domain.DayMarkKind
import com.ironlog.app.ui.theme.Ember
import com.ironlog.app.ui.theme.Mint
import com.ironlog.app.ui.theme.TextPrimary
import com.ironlog.app.ui.theme.TextSecondary
import com.ironlog.app.ui.theme.TextTertiary
import com.ironlog.app.ui.theme.Violet
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Accent shown for each kind of marked day, shared by the week strip and the month list. */
fun DayMarkKind.accent(): Color = when (this) {
    DayMarkKind.TRAVEL -> Violet
    DayMarkKind.REST -> Mint
}

fun DayMarkKind.icon(): ImageVector = when (this) {
    DayMarkKind.TRAVEL -> Icons.Filled.Flight
    DayMarkKind.REST -> Icons.Filled.Bedtime
}

/** Calendar for choosing any day, past or planned, to log or flag. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayPickerDialog(
    initial: LocalDate = LocalDate.now(),
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    // The picker speaks UTC midnight millis, so dates go in and out through UTC.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = {
                    state.selectedDateMillis?.let {
                        onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                }
            ) { Text("Select") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    ) {
        DatePicker(state = state)
    }
}

/**
 * What to do with one day: log a workout on it, flag it as travel (keeps the streak)
 * or rest (a label only), or clear a flag that is already there.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayActionSheet(
    date: LocalDate,
    hasWorkout: Boolean,
    current: DayMarkKind?,
    onOpenWorkout: () -> Unit,
    onMark: (DayMarkKind?) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = date.longLabel(),
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            Spacer(Modifier.size(4.dp))

            val isFuture = date.isAfter(LocalDate.now())
            if (!isFuture) {
                ActionRow(
                    icon = Icons.Filled.FitnessCenter,
                    accent = Ember,
                    title = if (hasWorkout) "Open workout" else "Log a workout",
                    subtitle = if (hasWorkout) "View or edit what you did" else "Enter exercises and sets for this day",
                    selected = false,
                    onClick = onOpenWorkout
                )
            }
            DayMarkKind.entries.forEach { kind ->
                ActionRow(
                    icon = kind.icon(),
                    accent = kind.accent(),
                    title = if (kind == DayMarkKind.TRAVEL) "Travel day" else "Rest day",
                    subtitle = if (kind == DayMarkKind.TRAVEL) "Keeps your streak going"
                    else "Marked as rest; doesn't count toward the streak",
                    selected = current == kind,
                    onClick = { onMark(if (current == kind) null else kind) }
                )
            }
            if (current != null) {
                ActionRow(
                    icon = Icons.Filled.Close,
                    accent = TextTertiary,
                    title = "Clear ${current.label.lowercase()} mark",
                    subtitle = null,
                    selected = false,
                    onClick = { onMark(null) }
                )
            }
        }
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(38.dp).background(accent.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        if (selected) Text("Selected", style = MaterialTheme.typography.labelSmall, color = accent)
    }
}
