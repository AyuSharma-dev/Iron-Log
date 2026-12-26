package com.ironlog.app.domain

import com.ironlog.app.data.model.Equipment
import kotlin.math.abs
import kotlin.math.roundToInt

/** One logged row from a past session, in the units stored in the database. */
data class LoggedSet(
    val weightKg: Double? = null,
    val reps: Int? = null,
    val durationMin: Int? = null
)

/** What to put into one set row today. */
data class SuggestedSet(
    val weightKg: Double? = null,
    val reps: Int? = null,
    val durationMin: Int? = null
)

enum class SuggestionKind { ADD_WEIGHT, ADD_REPS, DELOAD, CARDIO }

data class Suggestion(
    val kind: SuggestionKind,
    val sets: List<SuggestedSet>,
    val lastLabel: String,
    val tryLabel: String
) {
    val hint: String get() = "Last: $lastLabel → Try $tryLabel"
}

/**
 * Double progression. Work inside a rep range (default 8-12, or inferred from what
 * was lifted): once every working set reaches the top of the range the weight goes
 * up and reps drop back to the bottom; until then the weight stays and the weakest
 * sets are asked for one more rep. Two sessions in a row that went nowhere at the
 * same weight trigger a 5-10% deload instead.
 *
 * Pure and Android-free so it can be unit tested directly.
 */
object ProgressiveOverload {

    const val DEFAULT_BOTTOM = 8
    const val DEFAULT_TOP = 12

    /** Applying a suggestion always fills at least this many working sets. */
    const val MIN_SETS = 3

    /** kg added when the weight goes up. */
    const val WEIGHT_STEP_KG = 5.0

    /**
     * [sessions] are the previous sessions of this exercise, most recent first (only
     * the first two are looked at). Returns null when there is nothing to build on.
     */
    fun suggest(
        equipment: Equipment,
        isCardio: Boolean,
        sessions: List<List<LoggedSet>>
    ): Suggestion? = suggestRaw(equipment, isCardio, sessions)?.paddedToMinSets()

    /** Pads a strength suggestion to [MIN_SETS] rows, repeating its last row. */
    private fun Suggestion.paddedToMinSets(): Suggestion {
        if (kind == SuggestionKind.CARDIO || sets.isEmpty() || sets.size >= MIN_SETS) return this
        val filled = sets + List(MIN_SETS - sets.size) { sets.last() }
        return copy(sets = filled, tryLabel = tryLabel + " × ${filled.size} sets")
    }

    private fun suggestRaw(
        equipment: Equipment,
        isCardio: Boolean,
        sessions: List<List<LoggedSet>>
    ): Suggestion? {
        if (isCardio) return suggestCardio(sessions.firstOrNull().orEmpty())

        val last = working(sessions.firstOrNull().orEmpty()) ?: return null
        val previous = sessions.getOrNull(1)?.let { working(it) }

        val (bottom, top) = rangeFor(last.sets.map { it.reps })
        val hitTop = last.sets.all { (it.reps ?: 0) >= top }
        val lastLabel = label(last.weight, last.sets.map { it.reps })

        // Stalled: same weight twice, neither time topped out, no more reps than before.
        if (!hitTop && previous != null && previous.weight == last.weight) {
            val (_, prevTop) = rangeFor(previous.sets.map { it.reps })
            val prevHit = previous.sets.all { (it.reps ?: 0) >= prevTop }
            val lastTotal = last.sets.sumOf { it.reps ?: 0 }
            val prevTotal = previous.sets.sumOf { it.reps ?: 0 }
            if (!prevHit && lastTotal <= prevTotal && last.weight > 0) {
                val factor = if (lastTotal < prevTotal) 0.90 else 0.95
                val inc = roundingFor(equipment)
                var w = roundTo(last.weight * factor, inc)
                if (w >= last.weight) w = last.weight - inc
                w = w.coerceAtLeast(0.0)
                val reps = List(last.sets.size) { top }
                return Suggestion(
                    SuggestionKind.DELOAD,
                    reps.map { SuggestedSet(w, it) },
                    lastLabel,
                    label(w, reps)
                )
            }
        }

        if (hitTop) {
            if (last.weight > 0) {
                val w = last.weight + WEIGHT_STEP_KG
                val reps = List(last.sets.size) { bottom }
                return Suggestion(
                    SuggestionKind.ADD_WEIGHT,
                    reps.map { SuggestedSet(w, it) },
                    lastLabel,
                    label(w, reps)
                )
            }
            // Bodyweight with no load: there is no weight to add, so keep adding reps.
            val reps = last.sets.map { (it.reps ?: 0) + 1 }
            return Suggestion(
                SuggestionKind.ADD_REPS,
                reps.map { SuggestedSet(null, it) },
                lastLabel,
                label(0.0, reps)
            )
        }

        val lowest = last.sets.minOf { it.reps ?: 0 }
        val reps = last.sets.map { s ->
            val r = s.reps ?: 0
            if (r == lowest) r + 1 else r
        }
        val weight = last.weight.takeIf { it > 0 }
        return Suggestion(
            SuggestionKind.ADD_REPS,
            reps.map { SuggestedSet(weight, it) },
            lastLabel,
            label(last.weight, reps)
        )
    }

    /** Heaviest-weight sets of a session; lighter ones are treated as warm-ups. */
    private class Working(val weight: Double, val sets: List<LoggedSet>)

    private fun working(session: List<LoggedSet>): Working? {
        val valid = session.filter { (it.reps ?: 0) > 0 }
        if (valid.isEmpty()) return null
        val max = valid.maxOf { it.weightKg ?: 0.0 }
        val sets = valid.filter { (it.weightKg ?: 0.0) == max }
        return Working(max, sets)
    }

    /** Rep range (bottom, top) implied by the reps that were actually done. */
    internal fun rangeFor(reps: List<Int?>): Pair<Int, Int> {
        val best = reps.maxOfOrNull { it ?: 0 } ?: DEFAULT_TOP
        return when {
            best in DEFAULT_BOTTOM..DEFAULT_TOP -> DEFAULT_BOTTOM to DEFAULT_TOP
            best > DEFAULT_TOP -> (best - 4) to best
            else -> best.coerceAtLeast(1) to best.coerceAtLeast(1)
        }
    }

    private fun suggestCardio(session: List<LoggedSet>): Suggestion? {
        val minutes = session.maxOfOrNull { it.durationMin ?: 0 } ?: 0
        if (minutes <= 0) return null
        return Suggestion(
            SuggestionKind.CARDIO,
            listOf(SuggestedSet(durationMin = minutes + 1)),
            "$minutes min",
            "${minutes + 1} min"
        )
    }

    private fun roundingFor(equipment: Equipment): Double = when (equipment) {
        Equipment.BARBELL, Equipment.MACHINE, Equipment.CABLE -> 2.5
        Equipment.DUMBBELL -> 1.0
        else -> 0.5
    }

    private fun roundTo(value: Double, increment: Double): Double =
        (value / increment).roundToInt() * increment

    private fun kg(value: Double): String =
        if (abs(value - value.roundToInt()) < 1e-9) value.roundToInt().toString()
        else value.toString().trimEnd('0').trimEnd('.')

    /** "60 kg × 8,8,7", collapsing equal reps to "60 kg × 8" and dropping a zero weight. */
    private fun label(weight: Double, reps: List<Int?>): String {
        val r = reps.map { it ?: 0 }
        val repText = if (r.distinct().size == 1) r.first().toString() else r.joinToString(",")
        return if (weight > 0) "${kg(weight)} kg × $repText" else "$repText reps"
    }
}
