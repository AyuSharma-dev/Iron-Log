package com.ironlog.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ironlog.app.core.BadgeImage
import com.ironlog.app.data.WorkoutRepository
import com.ironlog.app.domain.Badge
import com.ironlog.app.domain.BadgeKind
import com.ironlog.app.domain.BadgeStatus
import com.ironlog.app.domain.Badges
import com.ironlog.app.domain.computeStreak
import com.ironlog.app.ui.components.SectionLabel
import com.ironlog.app.ui.theme.Ember
import com.ironlog.app.ui.theme.Mint
import com.ironlog.app.ui.theme.TextPrimary
import com.ironlog.app.ui.theme.TextSecondary
import com.ironlog.app.ui.theme.TextTertiary
import com.ironlog.app.ui.theme.Violet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class BadgesUiState(
    val badges: List<BadgeStatus> = Badges.evaluate(0, 0, false),
    val currentStreak: Int = 0,
    val bestStreak: Int = 0
)

class BadgesViewModel(repository: WorkoutRepository) : ViewModel() {
    val state: StateFlow<BadgesUiState> = combine(
        repository.allDates,
        repository.workoutCount,
        repository.personalRecords,
        repository.dayMarks
    ) { dates, workouts, prs, marks ->
        val travel = marks.filter { it.kind == com.ironlog.app.domain.DayMarkKind.TRAVEL }.map { it.date }
        val streak = computeStreak(dates, LocalDate.now(), travel)
        BadgesUiState(
            badges = Badges.evaluate(streak.best, workouts, prs.any { it.history.size >= 2 }),
            currentStreak = streak.current,
            bestStreak = streak.best
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BadgesUiState()
    )
}

private fun BadgeKind.accent() = when (this) {
    BadgeKind.STREAK -> Ember
    BadgeKind.WORKOUTS -> Violet
    BadgeKind.FIRST_PR -> Mint
}

private fun BadgeKind.icon() = when (this) {
    BadgeKind.STREAK -> Icons.Filled.LocalFireDepartment
    BadgeKind.WORKOUTS -> Icons.Filled.FitnessCenter
    BadgeKind.FIRST_PR -> Icons.Filled.EmojiEvents
}

@Composable
fun BadgesScreen(viewModel: BadgesViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var previewing by remember { mutableStateOf<Badge?>(null) }
    val unlockedCount = state.badges.count { it.unlocked }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Badges", style = MaterialTheme.typography.titleMedium) },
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
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(span = { GridItemSpan(2) }) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionLabel("$unlockedCount of ${state.badges.size} unlocked")
                    Text(
                        text = "Best streak ${state.bestStreak} days \u00B7 current ${state.currentStreak}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Text(
                        text = "Tap an unlocked badge to share it as a story.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary
                    )
                }
            }
            items(state.badges, key = { it.badge.id }) { status ->
                BadgeTile(status, onClick = { if (status.unlocked) previewing = status.badge })
            }
        }
    }

    previewing?.let { BadgePreviewDialog(it, onDismiss = { previewing = null }) }
}

@Composable
private fun BadgeTile(status: BadgeStatus, onClick: () -> Unit) {
    val accent = status.badge.kind.accent()
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, shape)
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .background(
                    if (status.unlocked) accent.copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (status.unlocked) status.badge.kind.icon() else Icons.Filled.Lock,
                contentDescription = if (status.unlocked) "Unlocked" else "Locked",
                tint = if (status.unlocked) accent else TextTertiary,
                modifier = Modifier.size(34.dp)
            )
        }
        Text(
            text = status.badge.title,
            style = MaterialTheme.typography.titleSmall,
            color = if (status.unlocked) TextPrimary else TextTertiary,
            textAlign = TextAlign.Center
        )
        Text(
            text = if (status.unlocked) "Unlocked" else when (status.badge.kind) {
                BadgeKind.FIRST_PR -> "Beat a previous best"
                else -> "${status.progress} / ${status.badge.threshold}"
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (status.unlocked) accent else TextTertiary
        )
    }
}

@Composable
private fun BadgePreviewDialog(badge: Badge, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val image by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, badge) {
        value = withContext(Dispatchers.Default) { BadgeImage.render(badge).asImageBitmap() }
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(24.dp))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .height(430.dp)
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            ) {
                image?.let {
                    Image(
                        bitmap = it,
                        contentDescription = "${badge.title} share image",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text("Close") }
                Button(onClick = { BadgeImage.share(context, badge) }) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Share")
                }
            }
        }
    }
}
