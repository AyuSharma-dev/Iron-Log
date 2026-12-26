package com.ironlog.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.core.compactVolume
import com.ironlog.app.core.longLabel
import com.ironlog.app.core.monthKey
import com.ironlog.app.data.WorkoutRepository
import com.ironlog.app.data.local.TemplateWithExercises
import com.ironlog.app.data.local.WorkoutWithExercises
import com.ironlog.app.data.model.BodyPart
import com.ironlog.app.data.model.Quotes
import com.ironlog.app.domain.DayMark
import com.ironlog.app.domain.DayMarkKind
import com.ironlog.app.domain.DayStatus
import com.ironlog.app.domain.StreakInfo
import com.ironlog.app.domain.recentDayStatuses
import com.ironlog.app.domain.computeStreak
import com.ironlog.app.domain.totalWeight
import com.ironlog.app.domain.volume
import com.ironlog.app.ui.components.BodyPartChip
import com.ironlog.app.ui.components.DayActionSheet
import com.ironlog.app.ui.components.DayPickerDialog
import com.ironlog.app.ui.components.accent
import com.ironlog.app.ui.components.icon
import com.ironlog.app.ui.components.BodyPartTag
import com.ironlog.app.ui.components.SectionLabel
import com.ironlog.app.ui.components.StatTile
import com.ironlog.app.ui.theme.Ember
import com.ironlog.app.ui.theme.Mint
import com.ironlog.app.ui.theme.TextPrimary
import com.ironlog.app.ui.theme.TextSecondary
import com.ironlog.app.ui.theme.TextTertiary
import com.ironlog.app.ui.theme.Violet
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class TodayUiState(
    val today: LocalDate,
    val quote: String,
    val streak: StreakInfo = StreakInfo(),
    val week: List<Pair<LocalDate, DayStatus>> = emptyList(),
    val marks: List<DayMark> = emptyList(),
    val trainedDates: Set<LocalDate> = emptySet(),
    val workout: WorkoutWithExercises? = null,
    val monthWorkouts: Int = 0,
    val monthWeight: Double = 0.0,
    val monthVolume: Double = 0.0,
    val templates: List<TemplateWithExercises> = emptyList()
)

class TodayViewModel(private val repository: WorkoutRepository) : ViewModel() {

    private val today: LocalDate = LocalDate.now()

    val state: StateFlow<TodayUiState> = combine(
        repository.allDates,
        repository.observeWorkout(today),
        repository.monthSummaries,
        repository.templates,
        repository.dayMarks
    ) { dates, workout, months, templates, marks ->
        val thisMonth = months.firstOrNull { it.yearMonth == today.monthKey() }
        TodayUiState(
            today = today,
            quote = Quotes.forDate(today),
            streak = computeStreak(
                dates, today,
                marks.filter { it.kind == DayMarkKind.TRAVEL }.map { it.date }
            ),
            week = recentDayStatuses(dates, marks, today),
            marks = marks,
            trainedDates = dates.toSet(),
            workout = workout,
            monthWorkouts = thisMonth?.workoutCount ?: 0,
            monthWeight = thisMonth?.totalWeight ?: 0.0,
            monthVolume = thisMonth?.volume ?: 0.0,
            templates = templates
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TodayUiState(today = today, quote = Quotes.forDate(today))
    )

    fun setDayMark(date: LocalDate, kind: DayMarkKind?) {
        viewModelScope.launch { repository.setDayMark(date, kind) }
    }

    fun startFromTemplate(templateId: Long, onReady: () -> Unit) {
        viewModelScope.launch {
            repository.startFromTemplate(today, templateId)
            onReady()
        }
    }
}

@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    /** Opens today's editor. [startSession] shows the pre-workout quote. */
    onOpenToday: (bodyPart: BodyPart?, startSession: Boolean) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onManageTemplates: () -> Unit,
    onOpenBadges: () -> Unit = {},
    /** Tap on the sync icon: sync right away when connected. Long-press: connection settings. */
    onSync: () -> Unit,
    onOpenSyncSettings: () -> Unit,
    contentPadding: PaddingValues
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showDayPicker by remember { mutableStateOf(false) }
    var sheetDay by remember { mutableStateOf<LocalDate?>(null) }

    if (showDayPicker) {
        DayPickerDialog(
            onPick = { day ->
                showDayPicker = false
                sheetDay = day
            },
            onDismiss = { showDayPicker = false }
        )
    }
    sheetDay?.let { day ->
        DayActionSheet(
            date = day,
            hasWorkout = day in state.trainedDates,
            current = state.marks.firstOrNull { it.date == day }?.kind,
            onOpenWorkout = {
                sheetDay = null
                onOpenDay(day)
            },
            onMark = { kind ->
                viewModel.setDayMark(day, kind)
                sheetDay = null
            },
            onDismiss = { sheetDay = null }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    SectionLabel("IronLog")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = state.today.longLabel(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { showDayPicker = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = "Log or mark a past day", tint = TextSecondary)
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .combinedClickable(onClick = onSync, onLongClick = onOpenSyncSettings),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Sync, contentDescription = "Sync to laptop (long-press for settings)", tint = TextSecondary)
                }
            }
        }

        item {
            StreakCard(
                state, onOpenDay, onOpenBadges,
                onOpenOther = { sheetDay = it },
                modifier = Modifier.padding(horizontal = 18.dp)
            )
        }

        item { QuoteCard(state.quote, Modifier.padding(horizontal = 18.dp)) }

        item {
            TodaySessionCard(
                state = state,
                onOpen = { onOpenToday(null, false) },
                onNew = { onOpenToday(null, true) },
                onQuickStart = { onOpenToday(it, true) },
                onStartTemplate = { id -> viewModel.startFromTemplate(id) { onOpenToday(null, true) } },
                onManageTemplates = onManageTemplates,
                modifier = Modifier.padding(horizontal = 18.dp)
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatTile(
                    value = state.monthWorkouts.toString(),
                    label = "Sessions this month",
                    accent = Mint,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    value = "${state.monthWeight.compactVolume()} kg",
                    label = "Weight this month",
                    detail = "Volume ${state.monthVolume.compactVolume()} kg",
                    accent = Violet,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun StreakCard(
    state: TodayUiState,
    onOpenDay: (LocalDate) -> Unit,
    onOpenBadges: () -> Unit,
    /** Tap on a day without a workout: log one, or mark it travel / rest. */
    onOpenOther: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    // Read through the configuration so a language change recomposes the day letters.
    val locale = LocalConfiguration.current.locales[0]

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(20.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // The header (flame, count, best) opens the badges; the day dots keep their own taps.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenBadges)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .background(Ember.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.LocalFireDepartment,
                    contentDescription = null,
                    tint = Ember,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    text = state.streak.current.toString(),
                    style = MaterialTheme.typography.displaySmall,
                    color = TextPrimary
                )
                Text(
                    text = "day streak",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                if (state.streak.current > 0) {
                    val left = state.streak.restDaysLeftThisWeek
                    Text(
                        text = when (left) {
                            0 -> "No rest days left this week"
                            1 -> "1 rest day left this week"
                            else -> "$left rest days left this week"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (left == 0) Ember else TextTertiary
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = state.streak.best.toString(),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Ember
                )
                Text(
                    text = "best",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            state.week.forEach { (day, status) ->
                val trained = status == DayStatus.TRAINED
                val markAccent = when (status) {
                    DayStatus.TRAVEL -> DayMarkKind.TRAVEL.accent()
                    DayStatus.REST -> DayMarkKind.REST.accent()
                    else -> null
                }
                // Trained days open that session; any other day offers log / travel / rest.
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { if (trained) onOpenDay(day) else onOpenOther(day) }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = day.dayOfWeek.getDisplayName(
                            java.time.format.TextStyle.NARROW,
                            locale
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .background(
                                when {
                                    trained -> Ember
                                    markAccent != null -> markAccent.copy(alpha = 0.28f)
                                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val kind = when (status) {
                            DayStatus.TRAVEL -> DayMarkKind.TRAVEL
                            DayStatus.REST -> DayMarkKind.REST
                            else -> null
                        }
                        if (kind != null) {
                            Icon(kind.icon(), contentDescription = kind.label, tint = kind.accent(), modifier = Modifier.size(15.dp))
                        } else {
                            Text(
                                text = day.dayOfMonth.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (trained) MaterialTheme.colorScheme.onPrimary else TextTertiary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuoteCard(quote: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(20.dp))
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Bolt,
            contentDescription = null,
            tint = Mint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = quote,
            style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
            color = TextSecondary
        )
    }
}

@Composable
private fun TodaySessionCard(
    state: TodayUiState,
    onOpen: () -> Unit,
    onNew: () -> Unit,
    onQuickStart: (BodyPart) -> Unit,
    onStartTemplate: (Long) -> Unit,
    onManageTemplates: () -> Unit,
    modifier: Modifier = Modifier
) {
    val workout = state.workout

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(20.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionLabel("Today's session")

        if (workout == null || workout.exercises.isEmpty()) {
            Text(
                text = "Nothing logged yet.",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Text(
                text = if (state.templates.isEmpty())
                    "Save the workouts you repeat as templates and start them in one tap, with last time's numbers filled in."
                else
                    "Start a template — last time's sets, kg and reps are filled in for you.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextTertiary
            )
            TemplatePickerRow(
                templates = state.templates,
                onPick = onStartTemplate,
                onNew = onNew,
                onManage = onManageTemplates
            )
            Text(
                text = "Or start fresh with a body part:",
                style = MaterialTheme.typography.bodyMedium,
                color = TextTertiary
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BodyPart.entries.forEach { part ->
                    BodyPartChip(
                        bodyPart = part,
                        selected = false,
                        onClick = { onQuickStart(part) }
                    )
                }
            }
        } else {
            val parts = workout.exercises
                .mapNotNull { BodyPart.fromName(it.exercise.bodyPart) }
                .distinct()
            val setCount = workout.exercises.sumOf { it.sets.size }
            val weight = workout.exercises.totalWeight()
            val volume = workout.exercises.volume()

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                parts.forEach { BodyPartTag(it) }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                MiniStat(workout.exercises.size.toString(), "exercises")
                MiniStat(setCount.toString(), "sets")
                MiniStat("${weight.compactVolume()} kg", "total weight")
            }
            if (volume > 0) VolumeLine(volume)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Ember.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpen)
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    tint = Ember,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Continue session",
                    style = MaterialTheme.typography.labelLarge,
                    color = Ember
                )
            }
        }
    }
}

@Composable
private fun MiniStat(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
    }
}
