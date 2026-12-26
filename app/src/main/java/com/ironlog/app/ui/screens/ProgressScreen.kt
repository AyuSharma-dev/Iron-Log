package com.ironlog.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.core.compactVolume
import com.ironlog.app.data.WorkoutRepository
import com.ironlog.app.data.local.BodyPartTotal
import com.ironlog.app.data.model.BodyPart
import com.ironlog.app.domain.StreakInfo
import com.ironlog.app.domain.computeStreak
import com.ironlog.app.ui.components.BodyPartBadge
import com.ironlog.app.ui.components.EmptyState
import com.ironlog.app.ui.components.SectionLabel
import com.ironlog.app.ui.components.StatTile
import com.ironlog.app.ui.theme.Ember
import com.ironlog.app.ui.theme.Mint
import com.ironlog.app.ui.theme.TextPrimary
import com.ironlog.app.ui.theme.TextTertiary
import com.ironlog.app.ui.theme.Violet
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class ProgressUiState(
    val workouts: Int = 0,
    val sets: Int = 0,
    val weight: Double = 0.0,
    val volume: Double = 0.0,
    val streak: StreakInfo = StreakInfo(),
    val byBodyPart: List<BodyPartTotal> = emptyList()
)

class ProgressViewModel(repository: WorkoutRepository) : ViewModel() {

    val state: StateFlow<ProgressUiState> = combine(
        repository.workoutCount,
        repository.setCount,
        repository.totalVolume,
        repository.totalWeight,
        repository.bodyPartTotals,
        repository.allDates,
        repository.dayMarks
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val totals = values[4] as List<BodyPartTotal>
        @Suppress("UNCHECKED_CAST")
        val dates = values[5] as List<LocalDate>
        @Suppress("UNCHECKED_CAST")
        val marks = values[6] as List<com.ironlog.app.domain.DayMark>
        ProgressUiState(
            workouts = values[0] as Int,
            sets = values[1] as Int,
            volume = values[2] as Double,
            weight = values[3] as Double,
            streak = computeStreak(
                dates, LocalDate.now(),
                marks.filter { it.kind == com.ironlog.app.domain.DayMarkKind.TRAVEL }.map { it.date }
            ),
            byBodyPart = totals
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProgressUiState()
    )
}

@Composable
fun ProgressScreen(
    viewModel: ProgressViewModel,
    contentPadding: PaddingValues,
    onOpenRecords: () -> Unit = {},
    onOpenBadges: () -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val maxWeight = state.byBodyPart.maxOfOrNull { it.totalWeight } ?: 0.0

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                SectionLabel("Progress")
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "All time",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatTile(
                    value = state.workouts.toString(),
                    label = "Sessions",
                    accent = Mint,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    value = state.sets.toString(),
                    label = "Sets logged",
                    accent = Violet,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatTile(
                    value = "${state.weight.compactVolume()} kg",
                    label = "Total weight",
                    detail = "Volume ${state.volume.compactVolume()} kg",
                    accent = Ember,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    value = state.streak.best.toString(),
                    label = "Best streak",
                    accent = Ember,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NavCard("Personal records", "Heaviest lifts & PR history", Ember, onOpenRecords, Modifier.weight(1f))
                NavCard("Badges", "Streak milestones to share", Violet, onOpenBadges, Modifier.weight(1f))
            }
        }

        item {
            SectionLabel(
                text = "Weight by body part",
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
            )
        }

        if (state.byBodyPart.isEmpty()) {
            item {
                EmptyState(
                    title = "Nothing to chart yet",
                    subtitle = "Log a few sessions and your split will show up here."
                )
            }
        } else {
            items(state.byBodyPart, key = { it.bodyPart }) { total ->
                val part = BodyPart.fromName(total.bodyPart)
                if (part != null) {
                    BodyPartBar(
                        bodyPart = part,
                        total = total,
                        fraction = if (maxWeight > 0) (total.totalWeight / maxWeight).toFloat() else 0f,
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BodyPartBar(
    bodyPart: BodyPart,
    total: BodyPartTotal,
    fraction: Float,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BodyPartBadge(bodyPart = bodyPart, boxSize = 36, iconSize = 20)

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = bodyPart.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (total.totalWeight > 0) "${total.totalWeight.compactVolume()} kg"
                    else "${total.setCount} sets",
                    style = MaterialTheme.typography.labelLarge,
                    color = bodyPart.accent
                )
            }

            Spacer(Modifier.height(7.dp))

            // Expressive wavy bar that springs out to its value when the screen opens.
            // A minimum fill keeps a tiny value from vanishing entirely.
            val fill = remember { Animatable(0f) }
            val springSpec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
            LaunchedEffect(fraction) {
                fill.animateTo(fraction.coerceIn(0.04f, 1f), springSpec)
            }
            LinearWavyProgressIndicator(
                progress = { fill.value },
                color = bodyPart.accent,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(5.dp))

            Text(
                text = buildString {
                    append("${total.sessions} sessions · ${total.setCount} sets")
                    if (total.volume > 0) append(" · volume ${total.volume.compactVolume()} kg")
                },
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary
            )
        }
    }
}

@Composable
private fun NavCard(
    title: String,
    subtitle: String,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .background(accent.copy(alpha = 0.10f), shape)
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = accent)
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
    }
}
