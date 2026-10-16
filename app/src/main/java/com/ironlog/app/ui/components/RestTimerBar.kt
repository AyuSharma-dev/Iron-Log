package com.ironlog.app.ui.components

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ironlog.app.rest.RestState
import com.ironlog.app.rest.RestTimer
import com.ironlog.app.ui.theme.Ember
import com.ironlog.app.ui.theme.TextPrimary
import com.ironlog.app.ui.theme.TextTertiary
import kotlinx.coroutines.delay

/**
 * The running rest, docked at the bottom of the workout editor: a wavy ring that
 * drains as the rest runs out, plus quick -15 / +15 / skip controls.
 */
@Composable
fun RestTimerBar(
    state: RestState,
    onAdjust: (seconds: Int) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Re-read the clock every frame so the ring drains smoothly, not in 1 s steps.
    val now by produceState(SystemClock.elapsedRealtime(), state) {
        while (true) withFrameMillis { value = SystemClock.elapsedRealtime() }
    }
    val secondsLeft = ((state.remainingMillis(now) + 999) / 1000).toInt()

    // The service normally clears a finished rest. If it could not start, don't
    // leave the bar stuck on 0:00.
    LaunchedEffect(state) {
        delay(state.remainingMillis() + 1_500)
        onSkip()
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.Center) {
                CircularWavyProgressIndicator(
                    progress = { 1f - state.fraction(now) },
                    color = Ember,
                    trackColor = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(58.dp)
                )
                Text(
                    text = formatClock(secondsLeft),
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                SectionLabel("Rest")
                Text(
                    text = state.exerciseName,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${formatClock(state.totalSeconds)} total",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // Expressive shapes: buttons squish towards a square while pressed.
                OutlinedButton(
                    onClick = { onAdjust(-RestTimer.STEP_SECONDS) },
                    shapes = ButtonDefaults.shapes(),
                    contentPadding = CompactPadding
                ) { Text("−${RestTimer.STEP_SECONDS}") }
                OutlinedButton(
                    onClick = { onAdjust(RestTimer.STEP_SECONDS) },
                    shapes = ButtonDefaults.shapes(),
                    contentPadding = CompactPadding
                ) { Text("+${RestTimer.STEP_SECONDS}") }
                Button(
                    onClick = onSkip,
                    shapes = ButtonDefaults.shapes(),
                    contentPadding = CompactPadding
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Skip rest",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

private val CompactPadding = PaddingValues(horizontal = 12.dp)

private fun formatClock(totalSeconds: Int): String =
    "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
