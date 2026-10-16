package com.ironlog.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.data.WorkoutRepository
import com.ironlog.app.data.local.TemplateWithExercises
import com.ironlog.app.data.model.BodyPart
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.Exercise
import com.ironlog.app.data.model.ExerciseCatalog
import com.ironlog.app.ui.components.BodyPartTag
import com.ironlog.app.ui.components.ConfirmDialog
import com.ironlog.app.ui.components.EmptyState
import com.ironlog.app.ui.components.EquipmentBadge
import com.ironlog.app.ui.icons.icon
import com.ironlog.app.ui.theme.Ember
import com.ironlog.app.ui.theme.TextPrimary
import com.ironlog.app.ui.theme.TextSecondary
import com.ironlog.app.ui.theme.TextTertiary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------
// Shared picker: used on Today and in an empty workout
// ---------------------------------------------------------------------------

/**
 * One chip per saved template, plus a "New" chip for a blank session. Tapping a
 * template fills the day from it (and from the last session of that template).
 */
@Composable
fun TemplatePickerRow(
    templates: List<TemplateWithExercises>,
    onPick: (Long) -> Unit,
    onNew: (() -> Unit)?,
    onManage: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        templates.forEach { item ->
            PillButton(
                label = item.template.name,
                icon = { Icon(Icons.Filled.PlayArrow, null, tint = Ember, modifier = Modifier.size(16.dp)) },
                highlighted = true,
                onClick = { onPick(item.template.id) }
            )
        }
        if (onNew != null) {
            PillButton(
                label = "New",
                icon = { Icon(Icons.Filled.Add, null, tint = TextSecondary, modifier = Modifier.size(16.dp)) },
                highlighted = false,
                onClick = onNew
            )
        }
        PillButton(
            label = if (templates.isEmpty()) "Create a template" else "Manage",
            icon = null,
            highlighted = false,
            onClick = onManage
        )
    }
}

@Composable
private fun PillButton(
    label: String,
    icon: (@Composable () -> Unit)?,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .background(
                if (highlighted) Ember.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
                shape
            )
            .border(
                BorderStroke(
                    1.dp,
                    if (highlighted) Ember.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline
                ),
                shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        icon?.invoke()
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (highlighted) Ember else TextSecondary,
            maxLines = 1
        )
    }
}

// ---------------------------------------------------------------------------
// Template list
// ---------------------------------------------------------------------------

class TemplatesViewModel(private val repository: WorkoutRepository) : ViewModel() {

    val templates: StateFlow<List<TemplateWithExercises>> = repository.templates.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    fun delete(id: Long) {
        viewModelScope.launch { repository.deleteTemplate(id) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplatesScreen(
    viewModel: TemplatesViewModel,
    onBack: () -> Unit,
    onEdit: (Long?) -> Unit
) {
    val templates by viewModel.templates.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<TemplateWithExercises?>(null) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Workout templates", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = TextPrimary,
                    navigationIconContentColor = TextPrimary
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onEdit(null) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Text("New template", style = MaterialTheme.typography.labelLarge)
            }
        }
    ) { padding ->
        if (templates.isEmpty()) {
            EmptyState(
                title = "No templates yet",
                subtitle = "Create one for each workout you repeat, like \"Push day\" or \"Legs A\". " +
                    "When you start it, your numbers from last time are filled in.",
                modifier = Modifier.padding(padding)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = padding.calculateTopPadding() + 4.dp,
                    bottom = padding.calculateBottomPadding() + 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(templates, key = { it.template.id }) { item ->
                    TemplateCard(
                        item = item,
                        onClick = { onEdit(item.template.id) },
                        onDelete = { pendingDelete = item },
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )
                }
            }
        }
    }

    pendingDelete?.let { target ->
        ConfirmDialog(
            title = "Delete \"${target.template.name}\"?",
            message = "Only the template is removed. Workouts you already logged with it stay in your history.",
            confirmLabel = "Delete",
            onConfirm = {
                viewModel.delete(target.template.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun TemplateCard(
    item: TemplateWithExercises,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val parts = remember(item) {
        item.orderedExercises.mapNotNull { BodyPart.fromName(it.bodyPart) }.distinct()
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = item.template.name,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete template",
                    tint = TextTertiary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        if (parts.isNotEmpty()) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                parts.forEach { BodyPartTag(it) }
            }
        }
        Text(
            text = item.orderedExercises.joinToString(" · ") { it.exerciseName }
                .ifEmpty { "No exercises yet" },
            style = MaterialTheme.typography.bodyMedium,
            color = TextTertiary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ---------------------------------------------------------------------------
// Template editor
// ---------------------------------------------------------------------------

class TemplateEditorViewModel(
    private val repository: WorkoutRepository,
    /** Null when creating a new template. */
    val templateId: Long?
) : ViewModel() {

    var name by mutableStateOf("")
    /** Exercise keys in the order they will be logged. */
    val keys = mutableStateListOf<String>()
    var loaded by mutableStateOf(templateId == null)
        private set

    val library: StateFlow<List<Exercise>> = repository.exerciseLibrary.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ExerciseCatalog.all
    )

    init {
        if (templateId != null) {
            viewModelScope.launch {
                repository.findTemplate(templateId)?.let { found ->
                    name = found.template.name
                    keys.addAll(found.orderedExercises.map { it.exerciseKey })
                }
                loaded = true
            }
        }
    }

    fun add(newKeys: List<String>) {
        newKeys.forEach { if (it !in keys) keys.add(it) }
    }

    fun remove(key: String) {
        keys.remove(key)
    }

    fun save(onDone: () -> Unit) {
        viewModelScope.launch {
            if (repository.saveTemplate(templateId, name, keys.toList()) != null) onDone()
        }
    }

    fun createCustomExercise(name: String, bodyPart: BodyPart, equipment: Equipment) {
        viewModelScope.launch { repository.addCustomExercise(name, bodyPart, equipment) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplateEditorScreen(
    viewModel: TemplateEditorViewModel,
    onBack: () -> Unit
) {
    val library by viewModel.library.collectAsStateWithLifecycle()
    val byKey = remember(library) { library.associateBy { it.key } }
    var showPicker by remember { mutableStateOf(false) }
    val canSave = viewModel.loaded && viewModel.name.isNotBlank()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (viewModel.templateId == null) "New template" else "Edit template",
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = { viewModel.save(onBack) }, enabled = canSave) {
                        Text("Save", style = MaterialTheme.typography.labelLarge)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = TextPrimary,
                    navigationIconContentColor = TextPrimary
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showPicker = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add exercise", style = MaterialTheme.typography.labelLarge)
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "name") {
                OutlinedTextField(
                    value = viewModel.name,
                    onValueChange = { viewModel.name = it },
                    label = { Text("Name") },
                    placeholder = { Text("e.g. Push day", color = TextTertiary) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                )
            }

            if (viewModel.keys.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = "Add the exercises you do in this workout. Sets, kg and reps come " +
                            "from the last time you did it, so you don't need to enter them here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextTertiary,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                    )
                }
            }

            items(viewModel.keys.toList(), key = { it }) { key ->
                val exercise = byKey[key]
                TemplateExerciseRow(
                    name = exercise?.name ?: key,
                    bodyPart = exercise?.bodyPart,
                    equipment = exercise?.equipment ?: Equipment.BODYWEIGHT,
                    onRemove = { viewModel.remove(key) },
                    modifier = Modifier.padding(horizontal = 18.dp)
                )
            }
        }
    }

    if (showPicker) {
        ExercisePickerSheet(
            library = library,
            alreadyAdded = viewModel.keys.toHashSet(),
            initialBodyPart = null,
            onDismiss = { showPicker = false },
            onConfirm = { keys ->
                viewModel.add(keys)
                showPicker = false
            },
            onCreateCustom = viewModel::createCustomExercise
        )
    }
}

@Composable
private fun TemplateExerciseRow(
    name: String,
    bodyPart: BodyPart?,
    equipment: Equipment,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = bodyPart?.accent ?: TextSecondary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EquipmentBadge(spec = equipment.icon(), accent = accent, contentDescription = null)
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (bodyPart != null) {
                Text(bodyPart.label, style = MaterialTheme.typography.labelSmall, color = accent)
            }
        }
        IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Remove exercise",
                tint = TextTertiary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
