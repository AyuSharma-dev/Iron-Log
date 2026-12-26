package com.ironlog.app.domain

import com.ironlog.app.data.local.SetLogRow

/** A day on which an exercise's heaviest weight went up. */
data class PrEvent(val date: String, val weightKg: Double, val reps: Int?)

data class ExercisePr(
    val exerciseKey: String,
    val name: String,
    val bodyPart: String,
    val bestKg: Double,
    /** Reps of the best set (the most reps managed at [bestKg]). */
    val bestReps: Int?,
    /** Date [bestKg] was first lifted. */
    val date: String,
    /** Best Epley estimate across every set ever logged. */
    val estOneRepMax: Double,
    val sessions: Int,
    /** Oldest first; each entry beat the one before it. */
    val history: List<PrEvent>
)

/** Epley: weight x (1 + reps/30). One rep is the weight itself. */
fun epley(weightKg: Double, reps: Int?): Double {
    val r = reps ?: return weightKg
    return if (r <= 1) weightKg else weightKg * (1 + r / 30.0)
}

/**
 * Folds the flat set log (oldest first) into one record per exercise. A PR is a
 * strictly heavier weight than anything before; several PRs on the same day collapse
 * into that day's final one, and extra reps at the current best weight upgrade it.
 */
fun computePersonalRecords(rows: List<SetLogRow>): List<ExercisePr> =
    rows.groupBy { it.exerciseKey }.map { (key, sets) ->
        val history = ArrayList<PrEvent>()
        var best1rm = 0.0
        for (set in sets) {
            best1rm = maxOf(best1rm, epley(set.weightKg, set.reps))
            val top = history.lastOrNull()
            when {
                top == null || set.weightKg > top.weightKg -> {
                    val event = PrEvent(set.date, set.weightKg, set.reps)
                    if (top != null && top.date == set.date) history[history.lastIndex] = event
                    else history.add(event)
                }
                set.weightKg == top.weightKg && (set.reps ?: 0) > (top.reps ?: 0) ->
                    history[history.lastIndex] = top.copy(reps = set.reps)
            }
        }
        val best = history.last()
        ExercisePr(
            exerciseKey = key,
            name = sets.last().exerciseName,
            bodyPart = sets.last().bodyPart,
            bestKg = best.weightKg,
            bestReps = best.reps,
            date = best.date,
            estOneRepMax = best1rm,
            sessions = sets.map { it.date }.distinct().size,
            history = history
        )
    }.sortedBy { it.name.lowercase() }
