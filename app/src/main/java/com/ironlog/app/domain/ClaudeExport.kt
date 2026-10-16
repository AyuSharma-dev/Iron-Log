package com.ironlog.app.domain

import com.ironlog.app.core.toLocalDateOrNull
import com.ironlog.app.core.trimZeros
import com.ironlog.app.data.local.SetEntryEntity
import com.ironlog.app.data.local.WorkoutExerciseWithSets
import com.ironlog.app.data.local.WorkoutWithExercises
import com.ironlog.app.data.model.BodyPart
import com.ironlog.app.data.model.Equipment
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Turns logged workouts into compact Markdown meant to be pasted into a Claude chat.
 * Markdown rather than JSON: it costs far fewer tokens, so months of history fit in
 * one message, and it stays readable if the user wants to check it before sending.
 *
 * Output is deliberately locale-independent (US digits and day names) so the same
 * log always produces the same text.
 */
object ClaudeExport {

    private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE", Locale.US)

    /** The ask goes last: models answer best when the question follows the data. */
    const val DEFAULT_PROMPT =
        "Please review this training log. Point out progress and stalls per lift, any " +
            "muscle-group imbalances or recovery concerns, and suggest concrete targets " +
            "(weight x reps) for my next sessions."

    /**
     * @param title heading for the export, e.g. "September 2026".
     * @param templateNames template id -> name, so sessions show "Push A" rather than an id.
     * @param prompt the request appended after the data; null leaves it out.
     */
    fun format(
        workouts: List<WorkoutWithExercises>,
        title: String,
        templateNames: Map<Long, String> = emptyMap(),
        prompt: String? = DEFAULT_PROMPT
    ): String = buildString {
        val sorted = workouts.sortedBy { it.workout.date }

        append("# IronLog training log: ").append(title).append('\n')
        if (sorted.isNotEmpty()) {
            append("Range: ").append(sorted.first().workout.date)
                .append(" to ").append(sorted.last().workout.date)
                .append(" · ").append(plural(sorted.size, "session")).append('\n')
        }
        append("Units: kg, km, min. Sets are weight×reps; BW = bodyweight, ? = not logged.\n")

        sorted.forEach { appendWorkout(it, templateNames) }

        if (sorted.isNotEmpty()) appendSummary(sorted)

        if (prompt != null) append("\n---\n").append(prompt).append('\n')
    }

    private fun StringBuilder.appendWorkout(
        w: WorkoutWithExercises,
        templateNames: Map<Long, String>
    ) {
        val date = w.workout.date
        val day = date.toLocalDateOrNull()?.format(DAY)
        append("\n## ")
        if (day != null) append(day).append(' ')
        append(date)
        w.workout.templateId?.let(templateNames::get)?.let { append(" · ").append(it) }
        append('\n')

        if (w.workout.note.isNotBlank()) {
            append("Note: ").append(w.workout.note.trim().replace('\n', ' ')).append('\n')
        }

        val exercises = w.exercises.sortedBy { it.exercise.position }
        exercises.forEach { appendExercise(it) }

        val sets = exercises.sumOf { we -> we.sets.count { !it.isBlank() } }
        val volume = exercises.volume()
        if (sets > 0) {
            append("Session: ").append(plural(sets, "set"))
            if (volume > 0) append(" · volume ").append(kg(volume))
            append('\n')
        }
    }

    private fun StringBuilder.appendExercise(we: WorkoutExerciseWithSets) {
        val e = we.exercise
        val sets = we.sets.sortedBy { it.setNumber }.filterNot { it.isBlank() }
        if (sets.isEmpty()) return

        val part = BodyPart.fromName(e.bodyPart)?.label ?: e.bodyPart
        val equipment = Equipment.fromName(e.equipment)
        append("- **").append(e.exerciseName).append("** (").append(part)
        if (!e.isCardio && equipment != Equipment.CARDIO) append(", ").append(equipment.label)
        append("): ")
        append(sets.joinToString(", ") { if (e.isCardio) cardio(it) else strength(it, equipment) })
        append('\n')
    }

    private fun strength(s: SetEntryEntity, equipment: Equipment): String {
        val weight = s.weightKg?.trimZeros()
            ?: if (equipment == Equipment.BODYWEIGHT) "BW" else "?"
        return "$weight×${s.reps ?: "?"}"
    }

    private fun cardio(s: SetEntryEntity): String = listOfNotNull(
        s.durationMin?.let { "$it min" },
        s.distanceKm?.let { "${it.trimZeros()} km" }
    ).joinToString(" / ")

    private fun StringBuilder.appendSummary(workouts: List<WorkoutWithExercises>) {
        val all = workouts.flatMap { it.exercises }
        val sets = all.sumOf { we -> we.sets.count { !it.isBlank() } }
        val volume = all.volume()

        append("\n## Summary\n")
        append("- ").append(plural(workouts.size, "session"))
            .append(" · ").append(plural(sets, "set"))
        if (volume > 0) append(" · volume ").append(kg(volume))
        append('\n')

        // Per body part: how many sessions hit it and how many sets it got.
        val byPart = all
            .filter { we -> we.sets.any { !it.isBlank() } }
            .groupBy { it.exercise.bodyPart }
            .map { (part, list) ->
                Triple(
                    BodyPart.fromName(part)?.label ?: part,
                    list.map { it.exercise.workoutId }.distinct().size,
                    list.sumOf { we -> we.sets.count { !it.isBlank() } }
                )
            }
            .sortedByDescending { it.third }
        if (byPart.isNotEmpty()) {
            append("- By body part: ")
            append(byPart.joinToString("; ") { (label, sessions, partSets) ->
                "$label ${plural(sessions, "session")}, ${plural(partSets, "set")}"
            })
            append('\n')
        }
    }

    /** A row the user added but never filled in, e.g. the blank set every exercise starts with. */
    private fun SetEntryEntity.isBlank(): Boolean =
        weightKg == null && reps == null && durationMin == null && distanceKm == null

    private fun plural(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"

    private fun kg(value: Double) = String.format(Locale.US, "%,d kg", Math.round(value))
}
