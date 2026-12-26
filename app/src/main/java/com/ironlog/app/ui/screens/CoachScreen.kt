package com.ironlog.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarHalf
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.core.toIso
import com.ironlog.app.core.trimZeros
import com.ironlog.app.data.BodyWeightLog
import com.ironlog.app.data.CoachClient
import com.ironlog.app.data.CoachContext
import com.ironlog.app.data.CoachHistory
import com.ironlog.app.data.CoachMessage
import com.ironlog.app.data.ProposedTemplate
import com.ironlog.app.data.model.BodyPart
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.CoachReview
import com.ironlog.app.data.CoachScope
import com.ironlog.app.data.CoachSettings
import com.ironlog.app.data.WorkoutRepository
import com.ironlog.app.ui.components.ConfirmDialog
import com.ironlog.app.ui.components.SectionLabel
import com.ironlog.app.ui.theme.DangerRed
import com.ironlog.app.ui.theme.Ember
import com.ironlog.app.ui.theme.EmberDim
import com.ironlog.app.ui.theme.Mint
import com.ironlog.app.ui.theme.TextPrimary
import com.ironlog.app.ui.theme.TextSecondary
import com.ironlog.app.ui.theme.TextTertiary
import com.ironlog.app.ui.theme.Violet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

data class CoachUiState(
    val scope: CoachScope = CoachScope.DAY,
    /** Kept per scope: the bridge keeps a separate Claude conversation for each. */
    val chats: Map<CoachScope, List<CoachMessage>> = emptyMap(),
    val sending: Boolean = false
) {
    val messages: List<CoachMessage> get() = chats[scope].orEmpty()
}

/** The ask behind the "Review" chip. The bridge's prompt turns this into rating, calories and notes. */
private const val REVIEW_MESSAGE =
    "Review this workout: rate it out of 5 stars, estimate the total calories I burned, tell me what I " +
        "could have done better, flag any risks, and suggest better alternatives for exercises that need them."

class CoachViewModel(
    private val repository: WorkoutRepository,
    val settings: CoachSettings,
    private val history: CoachHistory,
    val weights: BodyWeightLog
) : ViewModel() {

    private val _state = MutableStateFlow(CoachUiState(chats = history.load()))
    val state: StateFlow<CoachUiState> = _state

    fun setScope(scope: CoachScope) = _state.update { it.copy(scope = scope) }

    fun review() = send(REVIEW_MESSAGE, review = true)

    fun send(message: String, review: Boolean = false) {
        val text = message.trim()
        val current = _state.value
        if (text.isEmpty() || current.sending) return
        val scope = current.scope

        append(scope, CoachMessage(fromUser = true, text = text))
        if (!settings.isConfigured) {
            append(scope, CoachMessage(false, "Set the bridge address and token first (gear icon).", isError = true))
            return
        }
        _state.update { it.copy(sending = true) }

        viewModelScope.launch {
            val today = LocalDate.now()
            val log = exportFor(scope, today)
            if (review && log == null) {
                append(scope, CoachMessage(false, "Nothing is logged ${scope.label.lowercase()} yet, so there is nothing to review."))
                _state.update { it.copy(sending = false) }
                return@launch
            }
            val context = coachContext(log, today)
            val reply = withContext(Dispatchers.IO) {
                runCatching {
                    CoachClient(settings.url, settings.token).ask(text, scope, today.toIso(), context, review)
                }
            }
            reply.onSuccess {
                append(scope, CoachMessage(false, it.text, it.review, templates = it.templates))
            }.onFailure {
                append(scope, CoachMessage(false, it.message ?: "Couldn't reach the bridge.", isError = true))
            }
            _state.update { it.copy(sending = false) }
        }
    }

    /**
     * Creates the template Claude proposed. Exercises already in the library are matched by name;
     * anything else becomes a custom exercise so the template is complete. A template with the same
     * name is replaced rather than duplicated. Returns a short message for a toast.
     */
    suspend fun saveTemplate(messageIndex: Int, templateIndex: Int): String {
        val scope = _state.value.scope
        val message = _state.value.chats[scope]?.getOrNull(messageIndex) ?: return "That message is gone."
        val proposal = message.templates.getOrNull(templateIndex) ?: return "That template is gone."

        val library = repository.exerciseLibrary.first().associateBy { it.name.trim().lowercase() }
        val keys = proposal.exercises.mapNotNull { ex ->
            library[ex.name.trim().lowercase()]?.key
                ?: repository.addCustomExercise(
                    ex.name,
                    BodyPart.fromName(ex.bodyPart) ?: BodyPart.CHEST,
                    Equipment.fromName(ex.equipment)
                )
        }
        val existing = repository.templates.first()
            .firstOrNull { it.template.name.equals(proposal.name.trim(), ignoreCase = true) }
        val id = repository.saveTemplate(existing?.template?.id, proposal.name, keys)
            ?: return "Couldn't save that template."

        _state.update { st ->
            val list = st.chats[scope].orEmpty().toMutableList()
            list[messageIndex] = message.copy(savedTemplates = message.savedTemplates + templateIndex)
            st.copy(chats = st.chats + (scope to list))
        }
        persist()
        return if (existing != null) "Updated “${proposal.name}”" else "Saved “${proposal.name}” (#$id)"
    }

    private suspend fun coachContext(log: String?, today: LocalDate): CoachContext {
        val library = repository.exerciseLibrary.first()
        val catalog = BodyPart.entries.joinToString("\n") { part ->
            part.label + ": " + library.filter { it.bodyPart == part }.joinToString(", ") { it.name }
        }
        return CoachContext(
            log = log,
            bodyWeightKg = weights.latest(today),
            weights = weights.recent(),
            exerciseCatalog = catalog,
            templateNames = repository.templates.first().map { it.template.name }
        )
    }

    private suspend fun exportFor(scope: CoachScope, today: LocalDate): String? {
        val from = when (scope) {
            CoachScope.DAY -> today
            CoachScope.WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        }
        val title = if (scope == CoachScope.DAY) "today" else "this week"
        return repository.exportForClaude(from, today, title, prompt = null)
    }

    private fun append(scope: CoachScope, message: CoachMessage) {
        _state.update { it.copy(chats = it.chats + (scope to it.chats[scope].orEmpty() + message)) }
        persist()
    }

    private fun persist() {
        val chats = _state.value.chats
        viewModelScope.launch(Dispatchers.IO) { history.save(chats) }
    }

    fun clearChat() {
        val scope = _state.value.scope
        _state.update { it.copy(chats = it.chats - scope) }
        persist()
    }

    /** Returns an error message, or null when the bridge answered. */
    suspend fun test(url: String, token: String): String? = withContext(Dispatchers.IO) {
        runCatching { CoachClient(url, token).health() }.exceptionOrNull()?.let {
            it.message ?: "Couldn't reach the bridge."
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachScreen(viewModel: CoachViewModel, contentPadding: PaddingValues) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(!viewModel.settings.isConfigured) }
    var confirmClear by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val imeVisible = WindowInsets.isImeVisible

    // Follow the conversation: new message, a pending spinner, or the keyboard opening.
    LaunchedEffect(state.messages.size, state.sending, imeVisible) {
        val count = state.messages.size + if (state.sending) 1 else 0
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(top = contentPadding.calculateTopPadding())
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                SectionLabel("Coach")
                Spacer(Modifier.height(4.dp))
                Text("Ask Sensei", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            }
            if (state.messages.isNotEmpty()) {
                IconButton(onClick = { confirmClear = true }) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear chat", tint = TextSecondary)
                }
            }
            IconButton(onClick = { showSettings = true }) {
                Icon(Icons.Filled.Settings, contentDescription = "Connection settings", tint = TextSecondary)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CoachScope.entries.forEach { scope ->
                FilterChip(
                    selected = state.scope == scope,
                    onClick = { viewModel.setScope(scope) },
                    label = { Text(scope.label) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            state = listState,
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.messages.isEmpty()) {
                item { CoachIntro(state.scope) }
            }
            itemsIndexed(state.messages) { messageIndex, message ->
                MessageBubble(message) { templateIndex ->
                    scope.launch {
                        val result = viewModel.saveTemplate(messageIndex, templateIndex)
                        Toast.makeText(context, result, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            if (state.sending) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Ember)
                        Text("Sensei is thinking…", style = MaterialTheme.typography.bodySmall, color = TextTertiary)
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SuggestionChip(
                onClick = { input = "Create a workout template: " },
                enabled = !state.sending,
                label = { Text("Create template") }
            )
            SuggestionChip(
                onClick = viewModel::review,
                enabled = !state.sending,
                label = { Text("Rate & review") }
            )
            SuggestionChip(
                onClick = { viewModel.send("How many calories did I burn?") },
                enabled = !state.sending,
                label = { Text("Calories") }
            )
            SuggestionChip(
                onClick = { viewModel.send("Any risky exercises or better alternatives?") },
                enabled = !state.sending,
                label = { Text("Risks") }
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 18.dp, end = 10.dp, top = 4.dp,
                    bottom = if (imeVisible) 8.dp else contentPadding.calculateBottomPadding()
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Ask about your workout…", color = TextTertiary) },
                maxLines = 4,
                shape = RoundedCornerShape(24.dp)
            )
            IconButton(
                onClick = {
                    viewModel.send(input)
                    input = ""
                },
                enabled = input.isNotBlank() && !state.sending
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send",
                    tint = if (input.isNotBlank() && !state.sending) Ember else TextTertiary
                )
            }
        }
    }

    if (confirmClear) {
        ConfirmDialog(
            title = "Clear this chat?",
            message = "Removes the ${state.scope.label.lowercase()} conversation from this phone.",
            confirmLabel = "Clear",
            onConfirm = {
                viewModel.clearChat()
                confirmClear = false
            },
            onDismiss = { confirmClear = false }
        )
    }

    if (showSettings) {
        ConnectionDialog(viewModel = viewModel, onDismiss = { showSettings = false })
    }
}

@Composable
private fun CoachIntro(scope: CoachScope) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("Talk through ${scope.label.lowercase()}'s training", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
        Text(
            "Sensei sees what you logged and can rate the session, estimate calories burned, " +
                "point out what to do better, and flag risky exercises with safer swaps. " +
                "Tap “Rate & review” or just ask.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}

@Composable
private fun MessageBubble(message: CoachMessage, onSaveTemplate: (Int) -> Unit) {
    val fromUser = message.fromUser
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (fromUser) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (message.text.isNotBlank()) {
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (message.isError) DangerRed else TextPrimary,
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .background(
                        if (fromUser) EmberDim else MaterialTheme.colorScheme.surfaceContainer,
                        RoundedCornerShape(18.dp)
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
        message.review?.let { ReviewCard(it) }
        message.templates.forEachIndexed { index, template ->
            TemplateCard(template, saved = index in message.savedTemplates) { onSaveTemplate(index) }
        }
    }
}

@Composable
private fun TemplateCard(template: ProposedTemplate, saved: Boolean, onSave: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("TEMPLATE", style = MaterialTheme.typography.labelSmall, color = Violet)
        Text(template.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        template.exercises.forEach { ex ->
            Text(
                "• ${ex.name}",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary
            )
        }
        Button(onClick = onSave, enabled = !saved) {
            Text(if (saved) "Saved" else "Save template")
        }
    }
}

@Composable
private fun ReviewCard(review: CoachReview) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (review.rating > 0 || review.caloriesBurned > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (review.rating > 0) {
                    Column {
                        Stars(review.rating)
                        Text("${review.rating.trimZeros()} / 5", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                    }
                }
                if (review.caloriesBurned > 0) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("~${review.caloriesBurned} kcal", style = MaterialTheme.typography.titleLarge, color = Ember)
                        Text("estimated burn", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                    }
                }
            }
        }
        NoteSection("Do better", Mint, review.improvements.map { it })
        NoteSection("Risks", DangerRed, review.risks.map { "${it.exercise}: ${it.concern}" })
        NoteSection(
            "Swap ideas", Violet,
            review.alternatives.map { "${it.exercise} → ${it.instead}. ${it.why}" }
        )
    }
}

@Composable
private fun Stars(rating: Double) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 1..5) {
            val icon = when {
                rating >= i -> Icons.Filled.Star
                rating >= i - 0.5 -> Icons.Filled.StarHalf
                else -> Icons.Outlined.StarBorder
            }
            Icon(
                icon,
                contentDescription = null,
                tint = if (rating > i - 1) Ember else TextTertiary,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
private fun NoteSection(title: String, accent: Color, lines: List<String>) {
    if (lines.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = accent)
        lines.forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .padding(top = 7.dp)
                        .size(5.dp)
                        .background(accent, RoundedCornerShape(50))
                )
                Text(line, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
            }
        }
    }
}

@Composable
private fun ConnectionDialog(viewModel: CoachViewModel, onDismiss: () -> Unit) {
    val settings = viewModel.settings
    var url by remember { mutableStateOf(settings.url) }
    var token by remember { mutableStateOf(settings.token) }
    var weight by remember { mutableStateOf(viewModel.weights.weightOn(LocalDate.now())?.trimZeros().orEmpty()) }
    var status by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sensei connection", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Turn Tailscale on, then enter the laptop's address and the same token the Diet app uses.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = url, onValueChange = { url = it }, singleLine = true,
                    label = { Text("Address") }, placeholder = { Text("https://laptop.tailnet.ts.net") }
                )
                OutlinedTextField(
                    value = token, onValueChange = { token = it }, singleLine = true,
                    label = { Text("Token") }
                )
                OutlinedTextField(
                    value = weight, onValueChange = { weight = it.filter { c -> c.isDigit() || c == '.' } },
                    singleLine = true, label = { Text("Today's weight (kg, optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                status?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = if (it == "Connected") Mint else DangerRed)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                settings.url = url
                settings.token = token
                weight.toDoubleOrNull()?.takeIf { it > 0 }?.let { viewModel.weights.set(LocalDate.now(), it) }
                onDismiss()
            }) { Text("Save", color = Ember) }
        },
        dismissButton = {
            Row {
                TextButton(
                    enabled = !testing && url.isNotBlank(),
                    onClick = {
                        testing = true
                        status = "Testing…"
                        scope.launch {
                            status = viewModel.test(url, token) ?: "Connected"
                            testing = false
                        }
                    }
                ) { Text("Test", color = TextSecondary) }
                TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    )
}
