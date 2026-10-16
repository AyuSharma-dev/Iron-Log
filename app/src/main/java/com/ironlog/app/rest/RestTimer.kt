package com.ironlog.app.rest

import android.content.Context
import android.os.SystemClock
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A rest in progress. Times are [SystemClock.elapsedRealtime] so clock changes can't skew it. */
data class RestState(
    val exerciseName: String,
    val totalSeconds: Int,
    val endsAtElapsed: Long
) {
    fun remainingMillis(now: Long = SystemClock.elapsedRealtime()): Long =
        (endsAtElapsed - now).coerceAtLeast(0)

    /** 0 at the start of the rest, 1 when it is over. */
    fun fraction(now: Long = SystemClock.elapsedRealtime()): Float =
        1f - remainingMillis(now) / (totalSeconds * 1000f)
}

/**
 * The single rest countdown between sets. The UI reads [state]; [RestTimerService]
 * keeps it alive in the background, shows it as a Live Update and buzzes at the end.
 *
 * Adjusting a rest also makes that length the default for the next one, so the
 * timer settles on however long you actually rest after a session or two.
 */
class RestTimer(private val context: Context) {

    private val prefs = context.getSharedPreferences("rest_timer", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow<RestState?>(null)
    val state: StateFlow<RestState?> = _state.asStateFlow()

    private val defaultSeconds: Int
        get() = prefs.getInt(KEY_SECONDS, DEFAULT_SECONDS)

    fun start(exerciseName: String) {
        val total = defaultSeconds
        _state.value = RestState(
            exerciseName = exerciseName,
            totalSeconds = total,
            endsAtElapsed = SystemClock.elapsedRealtime() + total * 1000L
        )
        RestTimerService.start(context)
    }

    /** Lengthens (or shortens, for a negative [seconds]) the running rest. */
    fun adjust(seconds: Int) {
        val current = _state.value ?: return
        val total = (current.totalSeconds + seconds).coerceIn(MIN_SECONDS, MAX_SECONDS)
        val delta = (total - current.totalSeconds) * 1000L
        if (delta == 0L) return
        val endsAt = current.endsAtElapsed + delta
        // Shortening past "now" just ends the rest on the next tick.
        _state.value = current.copy(totalSeconds = total, endsAtElapsed = endsAt)
        prefs.edit { putInt(KEY_SECONDS, total) }
    }

    fun skip() {
        _state.value = null
    }

    /** Called by the service when [finished] ran out; ignores a rest that was replaced meanwhile. */
    internal fun complete(finished: RestState) {
        _state.compareAndSet(finished, null)
    }

    companion object {
        const val DEFAULT_SECONDS = 90
        const val MIN_SECONDS = 15
        const val MAX_SECONDS = 10 * 60
        const val STEP_SECONDS = 15
        private const val KEY_SECONDS = "seconds"
    }
}
