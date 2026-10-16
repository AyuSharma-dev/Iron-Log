package com.ironlog.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.ironlog.app.data.WorkoutRepository
import com.ironlog.app.data.local.MonthSummary
import com.ironlog.app.ui.components.EmptyState
import com.ironlog.app.ui.components.SectionLabel
import com.ironlog.app.ui.theme.Ember
import com.ironlog.app.ui.theme.TextPrimary
import com.ironlog.app.ui.theme.TextTertiary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Ranges offered by the History export menu. A null [weeks] means all time. */
enum class ExportRange(val label: String, val weeks: Long?) {
    LAST_4_WEEKS("Last 4 weeks", 4),
    LAST_12_WEEKS("Last 12 weeks", 12),
    ALL_TIME("All time", null)
}

class HistoryViewModel(private val repository: WorkoutRepository) : ViewModel() {
    val months: StateFlow<List<MonthSummary>> = repository.monthSummaries.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    /** Builds the Claude export for [range], ending today, and hands it to [onReady]. */
    fun export(range: ExportRange, onReady: (String?) -> Unit) {
        val today = LocalDate.now()
        val from = range.weeks?.let { today.minusWeeks(it).plusDays(1) }
        viewModelScope.launch {
            onReady(repository.exportForClaude(from, today, range.label))
        }
    }
}

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onOpenMonth: (String) -> Unit,
    contentPadding: PaddingValues
) {
    val context = LocalContext.current
    val months by viewModel.months.collectAsStateWithLifecycle()
    var showExportMenu by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    SectionLabel("History")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Your months",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                }
                if (months.isNotEmpty()) {
                    Box {
                        IconButton(onClick = { showExportMenu = true }) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = "Share log for Claude",
                                tint = TextTertiary
                            )
                        }
                        DropdownMenu(
                            expanded = showExportMenu,
                            onDismissRequest = { showExportMenu = false }
                        ) {
                            ExportRange.entries.forEach { range ->
                                DropdownMenuItem(
                                    text = { Text(range.label) },
                                    onClick = {
                                        showExportMenu = false
                                        viewModel.export(range) {
                                            context.shareExport(it, "IronLog log")
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (months.isEmpty()) {
            item {
                EmptyState(
                    title = "No sessions yet",
                    subtitle = "Once you log a workout it gets filed into a folder for that month."
                )
            }
        } else {
            items(months, key = { it.yearMonth }) { month ->
                MonthFolderCard(
                    month = month,
                    onClick = { onOpenMonth(month.yearMonth) },
                    modifier = Modifier.padding(horizontal = 18.dp)
                )
            }
        }
    }
}

@Composable
private fun MonthFolderCard(
    month: MonthSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(Ember.copy(alpha = 0.13f), RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.FolderOpen,
                contentDescription = null,
                tint = Ember,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = monthKeyToTitle(month.yearMonth),
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = buildString {
                    append(month.workoutCount)
                    append(if (month.workoutCount == 1) " session" else " sessions")
                    append(" · ")
                    append(month.exerciseCount)
                    append(" exercises")
                    if (month.totalWeight > 0) {
                        append(" · ")
                        append(month.totalWeight.compactVolume())
                        append(" kg")
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = TextTertiary
            )
        }

        Icon(
            imageVector = Icons.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = TextTertiary
        )
    }
}
