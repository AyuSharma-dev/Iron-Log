package com.ironlog.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ironlog.app.data.model.BodyPart
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.Exercise
import com.ironlog.app.ui.components.BodyPartChip
import com.ironlog.app.ui.components.EquipmentBadge
import com.ironlog.app.ui.icons.icon
import com.ironlog.app.ui.theme.TextPrimary
import com.ironlog.app.ui.theme.TextSecondary
import com.ironlog.app.ui.theme.TextTertiary

/**
 * Swallows whatever scroll the exercise list doesn't use. Without this, scrolling
 * up past the top of the list is handed to the sheet, which drags it down and
 * closes it. The sheet still closes with the X, back, or a tap outside.
 */
private val KeepSheetOpen = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        available

    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = available
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisePickerSheet(
    library: List<Exercise>,
    alreadyAdded: Set<String>,
    initialBodyPart: BodyPart?,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit,
    onCreateCustom: (String, BodyPart, Equipment) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(initialBodyPart) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var showCustomDialog by remember { mutableStateOf(false) }

    val visible = remember(library, query, filter, alreadyAdded) {
        library.asSequence()
            .filter { filter == null || it.bodyPart == filter }
            .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
            .sortedBy { it.name }
            .toList()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null
    ) {
        Column(modifier = Modifier.fillMaxWidth().nestedScroll(KeepSheetOpen)) {

            // ---- header -------------------------------------------------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Add exercises",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { showCustomDialog = true }) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Custom", style = MaterialTheme.typography.labelLarge)
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close",
                        tint = TextSecondary
                    )
                }
            }

            // ---- search -------------------------------------------------
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search exercises", color = TextTertiary) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = TextTertiary,
                        modifier = Modifier.size(19.dp)
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
            )

            Spacer(Modifier.height(12.dp))

            // ---- body part filter ---------------------------------------
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "all") {
                    FilterPill(
                        label = "All",
                        selected = filter == null,
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = { filter = null }
                    )
                }
                items(BodyPart.entries.toList(), key = { it.name }) { part ->
                    BodyPartChip(
                        bodyPart = part,
                        selected = filter == part,
                        onClick = { filter = if (filter == part) null else part }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // ---- list ---------------------------------------------------
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (visible.isEmpty()) {
                    item {
                        Text(
                            text = "No exercises match. Use \"Custom\" to add your own.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextTertiary,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    }
                }
                items(visible, key = { it.key }) { exercise ->
                    val added = exercise.key in alreadyAdded
                    ExercisePickerRow(
                        exercise = exercise,
                        added = added,
                        checked = exercise.key in selected,
                        onToggle = {
                            selected = if (exercise.key in selected) {
                                selected - exercise.key
                            } else {
                                selected + exercise.key
                            }
                        }
                    )
                }
            }

            // ---- confirm ------------------------------------------------
            Button(
                onClick = { onConfirm(selected.toList()) },
                enabled = selected.isNotEmpty(),
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp)
                    .height(50.dp)
            ) {
                Text(
                    text = when (selected.size) {
                        0 -> "Select exercises"
                        1 -> "Add 1 exercise"
                        else -> "Add ${selected.size} exercises"
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }

    if (showCustomDialog) {
        CustomExerciseDialog(
            defaultBodyPart = filter ?: BodyPart.CHEST,
            onDismiss = { showCustomDialog = false },
            onCreate = { name, part, equipment ->
                onCreateCustom(name, part, equipment)
                showCustomDialog = false
                filter = part
                query = ""
            }
        )
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .background(
                if (selected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer,
                shape
            )
            .border(
                1.dp,
                if (selected) accent.copy(alpha = 0.75f) else MaterialTheme.colorScheme.outline,
                shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) accent else TextSecondary
        )
    }
}

@Composable
private fun ExercisePickerRow(
    exercise: Exercise,
    added: Boolean,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val accent = exercise.bodyPart.accent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (checked) accent.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceContainer,
                RoundedCornerShape(14.dp)
            )
            .clickable(enabled = !added, onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EquipmentBadge(
            spec = exercise.equipment.icon(),
            accent = if (added) TextTertiary else accent,
            contentDescription = exercise.equipment.label
        )

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = exercise.name,
                style = MaterialTheme.typography.titleSmall,
                color = if (added) TextTertiary else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${exercise.bodyPart.label} · ${exercise.equipment.label}",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary
            )
        }

        Spacer(Modifier.width(8.dp))

        when {
            added -> Text(
                text = "Added",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary
            )

            checked -> Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(accent, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.background,
                    modifier = Modifier.size(15.dp)
                )
            }

            else -> Box(
                modifier = Modifier
                    .size(24.dp)
                    .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
            )
        }
    }
}

@Composable
private fun CustomExerciseDialog(
    defaultBodyPart: BodyPart,
    onDismiss: () -> Unit,
    onCreate: (String, BodyPart, Equipment) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var bodyPart by remember { mutableStateOf(defaultBodyPart) }
    var equipment by remember { mutableStateOf(Equipment.BARBELL) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("New exercise", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Exercise name", color = TextTertiary) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Body part", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BodyPart.entries.toList(), key = { it.name }) { part ->
                        BodyPartChip(
                            bodyPart = part,
                            selected = bodyPart == part,
                            onClick = { bodyPart = part }
                        )
                    }
                }

                Text("Equipment", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(Equipment.entries.toList(), key = { it.name }) { item ->
                        FilterPill(
                            label = item.label,
                            selected = equipment == item,
                            accent = MaterialTheme.colorScheme.primary,
                            onClick = { equipment = item }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name, bodyPart, equipment) },
                enabled = name.isNotBlank()
            ) {
                Text("Create", color = MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        }
    )
}
