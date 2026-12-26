package com.ironlog.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.core.compactVolume
import com.ironlog.app.core.monthKeyToTitle
import com.ironlog.app.core.shareExport
import com.ironlog.app.core.shortLabel
import com.ironlog.app.core.toIso
import com.ironlog.app.core.toLocalDateOrNull
import com.ironlog.app.data.WorkoutRepository
import com.ironlog.app.data.local.WorkoutSummary
import com.ironlog.app.data.model.BodyPart
import com.ironlog.app.ui.components.BodyPartTag
import com.ironlog.app.ui.components.ConfirmDialog
import com.ironlog.app.domain.DayMark
import com.ironlog.app.ui.components.EmptyState
import com.ironlog.app.ui.components.accent
import com.ironlog.app.ui.components.icon
import com.ironlog.app.ui.theme.TextPrimary
import com.ironlog.app.ui.theme.TextTertiary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth

class MonthViewModel(
    private val repository: WorkoutRepository,
    val yearMonth: String
) : ViewModel() {

    val workouts: StateFlow<List<WorkoutSummary>> =
        repository.observeWorkoutsInMonth(yearMonth).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val marks: StateFlow<List<DayMark>> =
        repository.observeDayMarksInMonth(yearMonth).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    fun clearMark(date: java.time.LocalDate) {
        viewModelScope.launch { repository.setDayMark(date, null) }
    }

    /** Builds the Claude export for the whole month and hands it to [onReady]. */
    fun export(onReady: (String?) -> Unit) {
        val month = runCatching { YearMonth.parse(yearMonth) }.getOrNull() ?: return onReady(null)
        viewModelScope.launch {
            onReady(
                repository.exportForClaude(
                    from = month.atDay(1),
                    to = month.atEndOfMonth(),
                    title = monthKeyToTitle(yearMonth)
                )
            )
        }
    }

    fun delete(workoutId: Long) {
        viewModelScope.launch { repository.deleteWorkout(workoutId) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthScreen(
    viewModel: MonthViewModel,
    onBack: () -> Unit,
    onOpenWorkout: (String) -> Unit
) {
    val context = LocalContext.current
    val workouts by viewModel.workouts.collectAsStateWithLifecycle()
    val marks by viewModel.marks.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<WorkoutSummary?>(null) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = monthKeyToTitle(viewModel.yearMonth),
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
                    if (workouts.isNotEmpty()) {
                        IconButton(onClick = {
                            viewModel.export { context.shareExport(it, "IronLog log") }
                        }) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = "Share month for Claude",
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
        }
    ) { padding ->
        if (workouts.isEmpty() && marks.isEmpty()) {
            EmptyState(
                title = "Nothing in this month",
                subtitle = "Sessions you log will appear here.",
                modifier = Modifier.padding(padding)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = padding.calculateTopPadding() + 4.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Workouts and travel / rest marks share one timeline, newest first.
                // A day with a workout never shows its mark as well.
                val workoutDates = workouts.map { it.date }.toHashSet()
                val entries = workouts.map { it.date to (it as Any) } +
                    marks.filter { it.date.toIso() !in workoutDates }.map { it.date.toIso() to (it as Any) }
                items(entries.sortedByDescending { it.first }, key = { (date, _) -> date }) { (_, entry) ->
                    when (entry) {
                        is WorkoutSummary -> WorkoutSummaryCard(
                            summary = entry,
                            onClick = { onOpenWorkout(entry.date) },
                            onDelete = { pendingDelete = entry },
                            modifier = Modifier.padding(horizontal = 18.dp)
                        )
                        is DayMark -> DayMarkCard(
                            mark = entry,
                            onClear = { viewModel.clearMark(entry.date) },
                            modifier = Modifier.padding(horizontal = 18.dp)
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        ConfirmDialog(
            title = "Delete this session?",
            message = "${target.date.toLocalDateOrNull()?.shortLabel() ?: target.date} and everything logged in it will be removed. This can't be undone.",
            confirmLabel = "Delete",
            onConfirm = {
                viewModel.delete(target.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun DayMarkCard(mark: DayMark, onClear: () -> Unit, modifier: Modifier = Modifier) {
    val accent = mark.kind.accent()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(accent.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(mark.kind.icon(), contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(mark.date.shortLabel(), style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(
                text = if (mark.kind == com.ironlog.app.domain.DayMarkKind.TRAVEL) "Travel · streak kept" else "Rest day",
                style = MaterialTheme.typography.labelMedium,
                color = accent
            )
        }
        IconButton(onClick = onClear, modifier = Modifier.size(30.dp)) {
            Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = "Clear mark",
                tint = TextTertiary,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun WorkoutSummaryCard(
    summary: WorkoutSummary,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val parts = remember(summary.bodyParts) {
        summary.bodyParts.split(",")
            .mapNotNull { BodyPart.fromName(it.trim()) }
            .distinct()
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
                text = summary.date.toLocalDateOrNull()?.shortLabel() ?: summary.date,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete session",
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
            text = buildString {
                append(summary.exerciseCount)
                append(if (summary.exerciseCount == 1) " exercise" else " exercises")
                append(" · ")
                append(summary.setCount)
                append(if (summary.setCount == 1) " set" else " sets")
                if (summary.totalWeight > 0) {
                    append(" · ")
                    append(summary.totalWeight.compactVolume())
                    append(" kg")
                }
            },
            style = MaterialTheme.typography.bodyMedium,
            color = TextTertiary
        )
        if (summary.volume > 0) VolumeLine(summary.volume)

        if (summary.note.isNotBlank()) {
            Text(
                text = summary.note,
                style = MaterialTheme.typography.bodyMedium,
                color = TextTertiary,
                maxLines = 2
            )
        }
    }
}
