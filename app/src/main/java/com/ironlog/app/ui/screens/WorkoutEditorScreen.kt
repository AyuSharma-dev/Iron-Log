package com.ironlog.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material3.Button
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.core.Haptics
import com.ironlog.app.core.compactVolume
import com.ironlog.app.core.longLabel
import com.ironlog.app.core.relativeLabel
import com.ironlog.app.core.shareExport
import com.ironlog.app.core.trimZeros
import com.ironlog.app.data.BodyWeightLog
import com.ironlog.app.data.WorkoutRepository
import com.ironlog.app.data.local.SetEntryEntity
import com.ironlog.app.data.local.TemplateWithExercises
import com.ironlog.app.data.local.WorkoutExerciseWithSets
import com.ironlog.app.data.local.WorkoutWithExercises
import com.ironlog.app.data.model.BodyPart
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.Exercise
import com.ironlog.app.data.model.ExerciseCatalog
import com.ironlog.app.data.model.Quotes
import com.ironlog.app.domain.totalWeight
import com.ironlog.app.domain.volume
import com.ironlog.app.rest.RestState
import com.ironlog.app.rest.RestTimer
import com.ironlog.app.ui.components.BodyPartBadge
import com.ironlog.app.ui.components.CompactNumberField
import com.ironlog.app.ui.components.ConfirmDialog
import com.ironlog.app.ui.components.WeightPromptDialog
import com.ironlog.app.ui.components.EquipmentBadge
import com.ironlog.app.ui.components.RestTimerBar
import com.ironlog.app.ui.components.SectionLabel
import com.ironlog.app.ui.icons.icon
import com.ironlog.app.ui.theme.Ember
import com.ironlog.app.ui.theme.TextPrimary
import com.ironlog.app.ui.theme.TextSecondary
import com.ironlog.app.ui.theme.Mint
import com.ironlog.app.ui.theme.TextTertiary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import com.ironlog.app.domain.Suggestion
import kotlinx.coroutines.launch
import java.time.LocalDate

class WorkoutEditorViewModel(
    private val repository: WorkoutRepository,
    private val restTimer: RestTimer,
    val weights: BodyWeightLog,
    val date: LocalDate
) : ViewModel() {

    val rest: StateFlow<RestState?> = restTimer.state

    /** Heaviest kg per exercise before this day: beating it in a set is a PR. */
    val bests: StateFlow<Map<String, Double>> = repository.observeBestsBefore(date).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyMap()
    )

    val workout: StateFlow<WorkoutWithExercises?> = repository.observeWorkout(date).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )

    /**
     * Progressive-overload hint per exercise key, built from sessions before today.
     * Recomputed only when the set of exercises changes, never on each keystroke.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val suggestions: StateFlow<Map<String, Suggestion>> = workout
        .map { w ->
            w?.exercises.orEmpty().map { Triple(it.exercise.exerciseKey, it.exercise.equipment, it.exercise.isCardio) }
        }
        .distinctUntilChanged()
        .mapLatest { list ->
            list.mapNotNull { (key, equipment, cardio) ->
                repository.suggestionFor(key, equipment, cardio, date)?.let { key to it }
            }.toMap()
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyMap()
        )

    fun applySuggestion(workoutExerciseId: Long, suggestion: Suggestion) {
        viewModelScope.launch { repository.applySuggestion(workoutExerciseId, suggestion) }
    }

    val library: StateFlow<List<Exercise>> = repository.exerciseLibrary.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ExerciseCatalog.all
    )

    val templates: StateFlow<List<TemplateWithExercises>> = repository.templates.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    fun startFromTemplate(templateId: Long) {
        viewModelScope.launch { repository.startFromTemplate(date, templateId) }
    }

    fun saveAsTemplate(name: String) {
        viewModelScope.launch { repository.saveWorkoutAsTemplate(date, name) }
    }

    fun addExercises(keys: List<String>) {
        viewModelScope.launch { repository.addExercises(date, keys) }
    }

    fun addSet(workoutExerciseId: Long) {
        viewModelScope.launch { repository.addSet(workoutExerciseId) }
    }

    fun setWeight(setId: Long, value: Double?) {
        viewModelScope.launch { repository.setWeight(setId, value) }
    }

    fun setReps(setId: Long, value: Int?) {
        viewModelScope.launch { repository.setReps(setId, value) }
    }

    fun setDuration(setId: Long, value: Int?) {
        viewModelScope.launch { repository.setDuration(setId, value) }
    }

    fun setDistance(setId: Long, value: Double?) {
        viewModelScope.launch { repository.setDistance(setId, value) }
    }

    fun deleteSet(setId: Long) {
        viewModelScope.launch { repository.deleteSet(setId) }
    }

    fun reorderExercises(orderedIds: List<Long>) {
        viewModelScope.launch { repository.reorderExercises(date, orderedIds) }
    }

    fun deleteExercise(workoutExerciseId: Long) {
        viewModelScope.launch { repository.deleteExercise(workoutExerciseId) }
    }

    fun deleteWorkout(onDone: () -> Unit) {
        val id = workout.value?.workout?.id ?: return onDone()
        viewModelScope.launch {
            repository.deleteWorkout(id)
            onDone()
        }
    }

    fun setNote(text: String) {
        viewModelScope.launch { repository.setNote(date, text) }
    }

    /** Builds the Claude export for just this day and hands it to [onReady]. */
    fun export(onReady: (String?) -> Unit) {
        viewModelScope.launch {
            onReady(repository.exportForClaude(date, date, date.longLabel()))
        }
    }

    fun startRest(exerciseName: String) = restTimer.start(exerciseName)

    fun adjustRest(seconds: Int) = restTimer.adjust(seconds)

    fun skipRest() = restTimer.skip()

    fun createCustomExercise(name: String, bodyPart: BodyPart, equipment: Equipment) {
        viewModelScope.launch { repository.addCustomExercise(name, bodyPart, equipment) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutEditorScreen(
    viewModel: WorkoutEditorViewModel,
    initialBodyPart: BodyPart?,
    /** True when a session is being started now: greet it with a random quote first. */
    showStartQuote: Boolean,
    onBack: () -> Unit,
    onManageTemplates: () -> Unit
) {
    val context = LocalContext.current
    val workout by viewModel.workout.collectAsStateWithLifecycle()
    val library by viewModel.library.collectAsStateWithLifecycle()
    val templates by viewModel.templates.collectAsStateWithLifecycle()
    val rest by viewModel.rest.collectAsStateWithLifecycle()
    val bests by viewModel.bests.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    // Keeps the bar's content on screen while it animates away after the rest ends.
    var lastRest by remember { mutableStateOf<RestState?>(null) }
    LaunchedEffect(rest) { if (rest != null) lastRest = rest }

    // The timer runs either way; the permission only decides whether the Live
    // Update and the "rest over" alert are visible outside the app.
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    val startRest: (String) -> Unit = { exerciseName ->
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        viewModel.startRest(exerciseName)
    }
    val templateName = templates
        .firstOrNull { it.template.id == workout?.workout?.templateId }
        ?.template?.name
    var showSaveTemplate by remember { mutableStateOf(false) }

    // Saveable so rotating the phone neither re-shows the quote nor picks a new one.
    var startQuote by rememberSaveable {
        mutableStateOf(if (showStartQuote) Quotes.random(exclude = Quotes.forDate(LocalDate.now())) else null)
    }
    // With a quote up, the body-part picker waits until it is dismissed.
    var showPicker by rememberSaveable { mutableStateOf(initialBodyPart != null && startQuote == null) }
    // Once a day, when a session is started: ask for today's weight (after the quote, before the picker).
    var askWeight by rememberSaveable {
        mutableStateOf(showStartQuote && viewModel.weights.weightOn(viewModel.date) == null)
    }
    val openPickerIfEmpty = {
        if (initialBodyPart != null && workout?.exercises.isNullOrEmpty()) showPicker = true
    }
    var confirmDeleteWorkout by remember { mutableStateOf(false) }
    var confirmDeleteExercise by remember { mutableStateOf<WorkoutExerciseWithSets?>(null) }

    // Note is edited locally and written back on a short debounce so we are not
    // hitting the database on every keystroke.
    var note by rememberSaveable { mutableStateOf("") }
    var noteLoaded by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(workout?.workout?.id) {
        val loaded = workout
        if (!noteLoaded && loaded != null) {
            note = loaded.workout.note
            noteLoaded = true
        }
    }

    LaunchedEffect(note, noteLoaded) {
        if (noteLoaded) {
            delay(400)
            viewModel.setNote(note)
        }
    }

    // Exercises in saved order. While one is being dragged [dragOrder] holds the live
    // order; after the drop [pendingOrder] bridges the gap until the database catches up.
    val sorted = remember(workout) {
        (workout?.exercises ?: emptyList()).sortedBy { it.exercise.position }
    }
    val sortedIds = sorted.map { it.exercise.id }
    val listState = rememberLazyListState()
    val dragScope = rememberCoroutineScope()
    val spacingPx = with(LocalDensity.current) { 12.dp.toPx() }
    var dragOrder by remember { mutableStateOf<List<Long>?>(null) }
    var pendingOrder by remember { mutableStateOf<List<Long>?>(null) }
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(sortedIds) { pendingOrder = null }
    val displayed = remember(sorted, dragOrder, pendingOrder) {
        val ids = dragOrder ?: pendingOrder
        if (ids == null) sorted else {
            val byId = sorted.associateBy { it.exercise.id }
            ids.mapNotNull { byId[it] }
        }
    }
    val displayedNow by rememberUpdatedState(displayed)
    val sortedIdsNow by rememberUpdatedState(sortedIds)
    val bodyPartCounts = remember(sorted) { sorted.groupingBy { it.exercise.bodyPart }.eachCount() }

    val onDragStart: (Long) -> Unit = { id ->
        draggingId = id
        dragOffset = 0f
        dragOrder = displayedNow.map { it.exercise.id }
    }
    val onDrag: (Float) -> Unit = onDrag@{ dy ->
        val id = draggingId ?: return@onDrag
        val order = dragOrder ?: return@onDrag
        dragOffset += dy
        val infos = listState.layoutInfo.visibleItemsInfo
        val cur = infos.firstOrNull { it.key == id } ?: return@onDrag
        val index = order.indexOf(id)
        val next = order.getOrNull(index + 1)?.let { n -> infos.firstOrNull { it.key == n } }
        val prev = order.getOrNull(index - 1)?.let { n -> infos.firstOrNull { it.key == n } }
        val center = cur.offset + cur.size / 2f + dragOffset
        if (next != null && center > next.offset + next.size / 2f) {
            dragOrder = order.toMutableList().apply { add(index + 1, removeAt(index)) }
            dragOffset -= next.size + spacingPx
        } else if (prev != null && center < prev.offset + prev.size / 2f) {
            dragOrder = order.toMutableList().apply { add(index - 1, removeAt(index)) }
            dragOffset += prev.size + spacingPx
        }
        // Nudge the list when the card is held near the top or bottom edge.
        val top = cur.offset + dragOffset
        val bottom = top + cur.size
        val step = when {
            top < listState.layoutInfo.viewportStartOffset + 80f -> -24f
            bottom > listState.layoutInfo.viewportEndOffset - 80f -> 24f
            else -> 0f
        }
        if (step != 0f) dragScope.launch { dragOffset += listState.scrollBy(step) }
    }
    val onDragEnd: () -> Unit = {
        val order = dragOrder
        draggingId = null
        dragOffset = 0f
        if (order != null && order != sortedIdsNow) {
            pendingOrder = order
            viewModel.reorderExercises(order)
        }
        dragOrder = null
    }

    val addedKeys = remember(workout) {
        (workout?.exercises ?: emptyList()).map { it.exercise.exerciseKey }.toHashSet()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = viewModel.date.relativeLabel(LocalDate.now()),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (!workout?.exercises.isNullOrEmpty()) {
                        IconButton(onClick = {
                            viewModel.export { context.shareExport(it, "IronLog workout") }
                        }) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = "Share for Claude",
                                tint = TextTertiary
                            )
                        }
                        IconButton(onClick = { showSaveTemplate = true }) {
                            Icon(
                                imageVector = Icons.Filled.BookmarkAdd,
                                contentDescription = "Save as template",
                                tint = TextTertiary
                            )
                        }
                    }
                    if (workout != null) {
                        IconButton(onClick = { confirmDeleteWorkout = true }) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Delete session",
                                tint = TextTertiary
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = TextPrimary,
                    navigationIconContentColor = TextPrimary
                )
            )
        },
        bottomBar = {
            AnimatedVisibility(
                visible = rest != null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                (rest ?: lastRest)?.let { shown ->
                    RestTimerBar(
                        state = shown,
                        onAdjust = viewModel::adjustRest,
                        onSkip = viewModel::skipRest
                    )
                }
            }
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
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                EditorHeader(
                    date = viewModel.date,
                    workout = workout,
                    templateName = templateName,
                    modifier = Modifier.padding(horizontal = 18.dp)
                )
            }

            if (sorted.isEmpty()) {
                item(key = "empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "No exercises yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextSecondary
                        )
                        Text(
                            text = "Tap Add exercise to pick what you trained. You can mix as many body parts as you like.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextTertiary
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Or start from a template:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextTertiary
                        )
                        TemplatePickerRow(
                            templates = templates,
                            onPick = viewModel::startFromTemplate,
                            onNew = null,
                            onManage = onManageTemplates
                        )
                    }
                }
            }

            itemsIndexed(displayed, key = { _, it -> it.exercise.id }) { index, item ->
                val bodyPart = BodyPart.fromName(item.exercise.bodyPart) ?: BodyPart.CHEST
                val id = item.exercise.id
                val isDragging = draggingId == id
                val startsGroup = index == 0 ||
                    displayed[index - 1].exercise.bodyPart != item.exercise.bodyPart
                Column(
                    modifier = Modifier
                        .then(if (isDragging) Modifier else Modifier.animateItem())
                        .zIndex(if (isDragging) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (isDragging) dragOffset else 0f
                            if (isDragging) {
                                scaleX = 1.02f
                                scaleY = 1.02f
                                shadowElevation = 24f
                            }
                        },
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (startsGroup) {
                        GroupHeader(
                            bodyPart = bodyPart,
                            exerciseCount = bodyPartCounts[item.exercise.bodyPart] ?: 1,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp)
                        )
                    }
                    ExerciseCard(
                        item = item,
                        accent = bodyPart.accent,
                        previousBest = bests[item.exercise.exerciseKey],
                        suggestion = suggestions[item.exercise.exerciseKey],
                        onApplySuggestion = { s -> viewModel.applySuggestion(item.exercise.id, s) },
                        onAddSet = {
                            Haptics.setAdded(context)
                            viewModel.addSet(item.exercise.id)
                        },
                        onRest = { startRest(item.exercise.exerciseName) },
                        onWeight = viewModel::setWeight,
                        onReps = viewModel::setReps,
                        onDuration = viewModel::setDuration,
                        onDistance = viewModel::setDistance,
                        onDeleteSet = viewModel::deleteSet,
                        onDeleteExercise = { confirmDeleteExercise = item },
                        handleModifier = Modifier.pointerInput(id) {
                            detectDragGestures(
                                onDragStart = { onDragStart(id) },
                                onDrag = { change, amount ->
                                    change.consume()
                                    onDrag(amount.y)
                                },
                                onDragEnd = { onDragEnd() },
                                onDragCancel = { onDragEnd() }
                            )
                        },
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )
                }
            }

            item(key = "note") {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionLabel("Session note")
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        placeholder = {
                            Text("How did it feel? Anything to remember?", color = TextTertiary)
                        },
                        minLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    startQuote?.let { quote ->
        StartQuoteDialog(
            quote = quote,
            onGo = {
                startQuote = null
                if (!askWeight) openPickerIfEmpty()
            }
        )
    }

    if (askWeight && startQuote == null) {
        WeightPromptDialog(
            lastKg = viewModel.weights.latest(viewModel.date),
            onSave = {
                viewModel.weights.set(viewModel.date, it)
                askWeight = false
                openPickerIfEmpty()
            },
            onSkip = {
                askWeight = false
                openPickerIfEmpty()
            }
        )
    }

    if (showPicker) {
        ExercisePickerSheet(
            library = library,
            alreadyAdded = addedKeys,
            initialBodyPart = initialBodyPart,
            onDismiss = { showPicker = false },
            onConfirm = { keys ->
                viewModel.addExercises(keys)
                showPicker = false
            },
            onCreateCustom = viewModel::createCustomExercise
        )
    }

    if (showSaveTemplate) {
        SaveTemplateDialog(
            initialName = templateName.orEmpty(),
            onSave = { name ->
                viewModel.saveAsTemplate(name)
                showSaveTemplate = false
            },
            onDismiss = { showSaveTemplate = false }
        )
    }

    if (confirmDeleteWorkout) {
        ConfirmDialog(
            title = "Delete this session?",
            message = "Everything logged on ${viewModel.date.longLabel()} will be removed.",
            confirmLabel = "Delete",
            onConfirm = {
                confirmDeleteWorkout = false
                viewModel.deleteWorkout(onBack)
            },
            onDismiss = { confirmDeleteWorkout = false }
        )
    }

    confirmDeleteExercise?.let { target ->
        ConfirmDialog(
            title = "Remove ${target.exercise.exerciseName}?",
            message = "Its ${target.sets.size} logged set(s) will be deleted too.",
            confirmLabel = "Remove",
            onConfirm = {
                viewModel.deleteExercise(target.exercise.id)
                confirmDeleteExercise = null
            },
            onDismiss = { confirmDeleteExercise = null }
        )
    }
}

@Composable
private fun StartQuoteDialog(quote: String, onGo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onGo,
        icon = {
            Icon(
                imageVector = Icons.Filled.Bolt,
                contentDescription = null,
                tint = Mint,
                modifier = Modifier.size(34.dp)
            )
        },
        title = {
            Text(
                text = quote,
                style = MaterialTheme.typography.headlineSmall.copy(fontStyle = FontStyle.Italic),
                color = TextPrimary,
                textAlign = TextAlign.Center
            )
        },
        confirmButton = {
            Button(onClick = onGo, modifier = Modifier.fillMaxWidth()) {
                Text("Let's go", style = MaterialTheme.typography.labelLarge)
            }
        }
    )
}

@Composable
private fun SaveTemplateDialog(
    initialName: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save as template") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Saves this session's exercises as a new template. Next time you start it, this session's sets, kg and reps are filled in.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextTertiary
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    placeholder = { Text("e.g. Push day", color = TextTertiary) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun EditorHeader(
    date: LocalDate,
    workout: WorkoutWithExercises?,
    templateName: String?,
    modifier: Modifier = Modifier
) {
    val exercises = workout?.exercises ?: emptyList()
    val sets = exercises.sumOf { it.sets.size }
    val weight = exercises.totalWeight()
    val volume = exercises.volume()

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = date.longLabel(),
            style = MaterialTheme.typography.headlineSmall,
            color = TextPrimary
        )
        if (templateName != null) {
            SectionLabel(templateName)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            HeaderStat(exercises.size.toString(), "exercises")
            HeaderStat(sets.toString(), "sets")
            HeaderStat("${weight.compactVolume()} kg", "total weight")
        }
        if (volume > 0) VolumeLine(volume)
    }
}

/** Secondary line under the headline stats: kg x reps, for tracking progress. */
@Composable
fun VolumeLine(volume: Double, modifier: Modifier = Modifier) {
    Text(
        text = "Volume ${volume.compactVolume()} kg (kg × reps)",
        style = MaterialTheme.typography.labelSmall,
        color = TextTertiary,
        modifier = modifier
    )
}

@Composable
private fun HeaderStat(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
    }
}

@Composable
private fun GroupHeader(
    bodyPart: BodyPart,
    exerciseCount: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BodyPartBadge(bodyPart = bodyPart, boxSize = 32, iconSize = 18)
        Spacer(Modifier.width(10.dp))
        Text(
            text = bodyPart.label,
            style = MaterialTheme.typography.titleMedium,
            color = bodyPart.accent
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (exerciseCount == 1) "1 exercise" else "$exerciseCount exercises",
            style = MaterialTheme.typography.labelSmall,
            color = TextTertiary
        )
    }
}

@Composable
private fun ExerciseCard(
    item: WorkoutExerciseWithSets,
    accent: Color,
    /** Heaviest kg logged for this exercise before today, or null if never. */
    previousBest: Double?,
    suggestion: Suggestion?,
    onApplySuggestion: (Suggestion) -> Unit,
    onAddSet: () -> Unit,
    onRest: () -> Unit,
    onWeight: (Long, Double?) -> Unit,
    onReps: (Long, Int?) -> Unit,
    onDuration: (Long, Int?) -> Unit,
    onDistance: (Long, Double?) -> Unit,
    onDeleteSet: (Long) -> Unit,
    onDeleteExercise: () -> Unit,
    /** Attached to the drag handle; carries the reorder gesture. */
    handleModifier: Modifier,
    modifier: Modifier = Modifier
) {
    val isCardio = item.exercise.isCardio
    val sets = remember(item.sets) { item.sets.sortedBy { it.setNumber } }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EquipmentBadge(
                spec = Equipment.fromName(item.exercise.equipment).icon(),
                accent = accent,
                contentDescription = null
            )
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.exercise.exerciseName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = Equipment.fromName(item.exercise.equipment).label,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary
                )
            }
            Box(
                modifier = handleModifier.size(36.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.DragHandle,
                    contentDescription = "Drag to reorder",
                    tint = TextTertiary,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(onClick = onDeleteExercise, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Remove exercise",
                    tint = TextTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (suggestion != null) {
            // Hide the hint once today's rows already hold the suggested numbers.
            val applied = remember(sets, suggestion) {
                suggestion.sets.withIndex().all { (i, planned) ->
                    val row = sets.getOrNull(i)
                    row != null &&
                        (planned.weightKg == null || row.weightKg == planned.weightKg) &&
                        (planned.reps == null || row.reps == planned.reps) &&
                        (planned.durationMin == null || row.durationMin == planned.durationMin)
                }
            }
            if (!applied) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Mint.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .padding(start = 12.dp, top = 2.dp, bottom = 2.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = suggestion.hint,
                        style = MaterialTheme.typography.labelMedium,
                        color = Mint,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { onApplySuggestion(suggestion) }) {
                        Text("Apply", color = Mint, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Column titles for the set table.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "SET",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary,
                modifier = Modifier.width(34.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (isCardio) "MIN" else "KG",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (isCardio) "KM" else "REPS",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(34.dp))
        }

        sets.forEach { entry ->
            key(entry.id) {
                SetRow(
                    entry = entry,
                    isCardio = isCardio,
                    accent = accent,
                    previousBest = previousBest,
                    onPrimary = { text ->
                        if (isCardio) onDuration(entry.id, text.toIntOrNull())
                        else onWeight(entry.id, text.toDoubleOrNull())
                    },
                    onSecondary = { text ->
                        if (isCardio) onDistance(entry.id, text.toDoubleOrNull())
                        else onReps(entry.id, text.toIntOrNull())
                    },
                    onDelete = { onDeleteSet(entry.id) }
                )
            }
        }

        // Expressive shape-morphing buttons: they squish while pressed.
        val buttonColors = ButtonDefaults.filledTonalButtonColors(
            containerColor = accent.copy(alpha = 0.12f),
            contentColor = accent
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = onAddSet,
                shapes = ButtonDefaults.shapes(),
                colors = buttonColors,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Add set", style = MaterialTheme.typography.labelLarge)
            }
            // Cardio has no sets to rest between.
            if (!isCardio) {
                FilledTonalButton(
                    onClick = onRest,
                    shapes = ButtonDefaults.shapes(),
                    colors = buttonColors
                ) {
                    Icon(
                        imageVector = Icons.Filled.Timer,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Rest", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun SetRow(
    entry: SetEntryEntity,
    isCardio: Boolean,
    accent: Color,
    previousBest: Double?,
    onPrimary: (String) -> Unit,
    onSecondary: (String) -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    // Seeded from the database once per set id, then owned locally so that the
    // flow re-emitting after each save never yanks the text out from under you.
    var primary by remember(entry.id) {
        mutableStateOf(
            if (isCardio) entry.durationMin?.toString().orEmpty()
            else entry.weightKg?.trimZeros().orEmpty()
        )
    }
    var secondary by remember(entry.id) {
        mutableStateOf(
            if (isCardio) entry.distanceKm?.trimZeros().orEmpty()
            else entry.reps?.toString().orEmpty()
        )
    }

    // A personal best: heavier than anything logged for this exercise on earlier days.
    val weight = if (isCardio) null else primary.toDoubleOrNull()
    val isPr = weight != null && previousBest != null && weight > previousBest
    // Only celebrate a PR typed just now, not one that was already saved.
    var typed by remember(entry.id) { mutableStateOf(false) }
    LaunchedEffect(isPr, typed) {
        if (isPr && typed) {
            delay(500) // let the number settle before buzzing mid-typing
            Haptics.personalBest(context)
        }
    }

    val motion = MaterialTheme.motionScheme
    val badgeColor by animateColorAsState(
        targetValue = if (isPr) Ember else accent.copy(alpha = 0.12f),
        animationSpec = motion.defaultEffectsSpec(),
        label = "prBadge"
    )
    val badgeScale by animateFloatAsState(
        targetValue = if (isPr) 1.12f else 1f,
        animationSpec = motion.fastSpatialSpec(),
        label = "prScale"
    )

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(34.dp)
                .height(38.dp)
                .scale(badgeScale)
                .background(badgeColor, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = entry.setNumber.toString(),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isPr) MaterialTheme.colorScheme.onPrimary else accent
                )
                if (isPr) {
                    Text(
                        text = "PR",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }

        Spacer(Modifier.width(8.dp))

        CompactNumberField(
            value = primary,
            onValueChange = {
                primary = it
                typed = true
                onPrimary(it)
            },
            placeholder = "0",
            // Weight takes decimals (62.5 kg); cardio duration is whole minutes.
            decimal = !isCardio,
            accent = accent,
            modifier = Modifier.weight(1f)
        )

        Spacer(Modifier.width(8.dp))

        CompactNumberField(
            value = secondary,
            onValueChange = {
                secondary = it
                onSecondary(it)
            },
            placeholder = "0",
            // Reps are whole numbers; cardio distance takes decimals (5.2 km).
            decimal = isCardio,
            accent = accent,
            modifier = Modifier.weight(1f)
        )

        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Delete set",
                tint = TextTertiary,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}
