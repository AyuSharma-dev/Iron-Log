package com.ironlog.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.core.toLocalDateOrNull
import com.ironlog.app.core.shortLabel
import com.ironlog.app.core.trimZeros
import com.ironlog.app.data.WorkoutRepository
import com.ironlog.app.data.model.BodyPart
import com.ironlog.app.domain.ExercisePr
import com.ironlog.app.ui.components.BodyPartBadge
import com.ironlog.app.ui.components.BodyPartChip
import com.ironlog.app.ui.components.EmptyState
import com.ironlog.app.ui.components.SectionLabel
import com.ironlog.app.ui.theme.Ember
import com.ironlog.app.ui.theme.Mint
import com.ironlog.app.ui.theme.TextPrimary
import com.ironlog.app.ui.theme.TextSecondary
import com.ironlog.app.ui.theme.TextTertiary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlin.math.roundToInt

class PersonalRecordsViewModel(repository: WorkoutRepository) : ViewModel() {
    val records: StateFlow<List<ExercisePr>?> = repository.personalRecords.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )
}

private enum class PrSort(val label: String) {
    NAME("A-Z"), HEAVIEST("Heaviest"), ONE_RM("Est. 1RM"), RECENT("Recent")
}

private fun String.pretty(): String = toLocalDateOrNull()?.shortLabel() ?: this

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalRecordsScreen(viewModel: PersonalRecordsViewModel, onBack: () -> Unit) {
    val records by viewModel.records.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var part by remember { mutableStateOf<BodyPart?>(null) }
    var sort by remember { mutableStateOf(PrSort.NAME) }
    var selectedKey by remember { mutableStateOf<String?>(null) }

    val shown = remember(records, query, part, sort) {
        val filtered = records.orEmpty().filter { pr ->
            (part == null || pr.bodyPart.equals(part?.name, ignoreCase = true)) &&
                pr.name.contains(query.trim(), ignoreCase = true)
        }
        when (sort) {
            PrSort.NAME -> filtered
            PrSort.HEAVIEST -> filtered.sortedByDescending { it.bestKg }
            PrSort.ONE_RM -> filtered.sortedByDescending { it.estOneRepMax }
            PrSort.RECENT -> filtered.sortedByDescending { it.date }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Personal records", style = MaterialTheme.typography.titleMedium) },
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
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("Search exercises") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp)
                )
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BodyPart.entries.filter { it != BodyPart.CARDIO }.forEach { bp ->
                        BodyPartChip(
                            bodyPart = bp,
                            selected = part == bp,
                            onClick = { part = if (part == bp) null else bp }
                        )
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel("Sort", modifier = Modifier.padding(end = 2.dp))
                    PrSort.entries.forEach { option ->
                        FilterChip(
                            selected = sort == option,
                            onClick = { sort = option },
                            label = { Text(option.label) }
                        )
                    }
                }
            }

            when {
                records == null -> Unit
                shown.isEmpty() -> item {
                    EmptyState(
                        title = if (records.isNullOrEmpty()) "No records yet" else "No matches",
                        subtitle = if (records.isNullOrEmpty()) "Log a weighted set and your heaviest lifts will show up here."
                        else "Try a different search or body part."
                    )
                }
                else -> items(shown, key = { it.exerciseKey }) { pr ->
                    PrRow(pr, onClick = { selectedKey = pr.exerciseKey },
                        modifier = Modifier.padding(horizontal = 18.dp))
                }
            }
        }
    }

    val selected = records.orEmpty().firstOrNull { it.exerciseKey == selectedKey }
    if (selected != null) {
        ModalBottomSheet(
            onDismissRequest = { selectedKey = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            PrDetail(selected)
        }
    }
}

@Composable
private fun PrRow(pr: ExercisePr, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val bodyPart = BodyPart.fromName(pr.bodyPart) ?: BodyPart.CHEST
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BodyPartBadge(bodyPart = bodyPart, boxSize = 38, iconSize = 21)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = pr.name,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${pr.date.pretty()} \u00B7 est. 1RM ${pr.estOneRepMax.roundToInt()} kg",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "${pr.bestKg.trimZeros()} kg",
                style = MaterialTheme.typography.titleMedium,
                color = bodyPart.accent
            )
            pr.bestReps?.let {
                Text(
                    text = "\u00D7 $it reps",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun PrDetail(pr: ExercisePr) {
    val accent = (BodyPart.fromName(pr.bodyPart) ?: BodyPart.CHEST).accent
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp)
            .padding(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionLabel("PR history")
        Text(pr.name, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        Text(
            text = "Best ${pr.bestKg.trimZeros()} kg" + (pr.bestReps?.let { " \u00D7 $it" } ?: "") +
                " \u00B7 est. 1RM ${pr.estOneRepMax.roundToInt()} kg \u00B7 ${pr.sessions} sessions",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        if (pr.history.size >= 2) {
            PrChart(pr.history.map { it.weightKg }, accent, Modifier.fillMaxWidth().height(120.dp))
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().height(
                (pr.history.size.coerceAtMost(6) * 52).dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(pr.history.asReversed()) { event ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = event.date.pretty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${event.weightKg.trimZeros()} kg" + (event.reps?.let { " \u00D7 $it" } ?: ""),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (event == pr.history.last()) Ember else TextPrimary
                    )
                }
            }
        }
    }
}

/** Best weight over time: one point per PR, evenly spaced. */
@Composable
private fun PrChart(values: List<Double>, color: Color, modifier: Modifier = Modifier) {
    val grid = MaterialTheme.colorScheme.outline
    Canvas(modifier = modifier) {
        val lo = values.min()
        val hi = values.max()
        val span = (hi - lo).takeIf { it > 0 } ?: 1.0
        val pad = 10.dp.toPx()
        fun point(i: Int): Offset {
            val x = pad + (size.width - 2 * pad) * i / (values.size - 1)
            val y = pad + (size.height - 2 * pad) * (1f - ((values[i] - lo) / span).toFloat())
            return Offset(x, y)
        }
        for (g in 0..2) {
            val y = pad + (size.height - 2 * pad) * g / 2f
            drawLine(grid, Offset(pad, y), Offset(size.width - pad, y), strokeWidth = 1.dp.toPx())
        }
        val path = Path()
        values.indices.forEach { i ->
            val p = point(i)
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        drawPath(path, color, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        values.indices.forEach { i -> drawCircle(color, 4.5.dp.toPx(), point(i)) }
    }
}
