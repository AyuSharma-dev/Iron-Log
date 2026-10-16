package com.ironlog.app.domain

import com.ironlog.app.data.local.SetEntryEntity
import com.ironlog.app.data.local.WorkoutEntity
import com.ironlog.app.data.local.WorkoutExerciseEntity
import com.ironlog.app.data.local.WorkoutExerciseWithSets
import com.ironlog.app.data.local.WorkoutWithExercises
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClaudeExportTest {

    private var nextId = 1L

    private fun workout(
        date: String,
        vararg exercises: WorkoutExerciseWithSets,
        note: String = "",
        templateId: Long? = null
    ): WorkoutWithExercises {
        val id = nextId++
        return WorkoutWithExercises(
            workout = WorkoutEntity(
                id = id, date = date, yearMonth = date.take(7), note = note, templateId = templateId
            ),
            exercises = exercises.mapIndexed { i, we ->
                we.copy(exercise = we.exercise.copy(workoutId = id, position = i))
            }
        )
    }

    private fun exercise(
        name: String,
        bodyPart: String,
        equipment: String,
        vararg sets: SetEntryEntity,
        cardio: Boolean = false
    ) = WorkoutExerciseWithSets(
        exercise = WorkoutExerciseEntity(
            id = nextId++, workoutId = 0, exerciseKey = name.lowercase(), exerciseName = name,
            bodyPart = bodyPart, equipment = equipment, isCardio = cardio
        ),
        sets = sets.mapIndexed { i, s -> s.copy(setNumber = i + 1) }
    )

    private fun set(kg: Double? = null, reps: Int? = null, min: Int? = null, km: Double? = null) =
        SetEntryEntity(workoutExerciseId = 0, setNumber = 0, weightKg = kg, reps = reps, durationMin = min, distanceKm = km)

    @Test
    fun formatsFullLogInDateOrder() {
        val legs = workout(
            "2026-09-06",
            exercise("Squat", "LEGS", "BARBELL", set(80.0, 8), set(90.0, 6)),
            exercise("Treadmill", "CARDIO", "CARDIO", set(min = 20, km = 3.1), cardio = true)
        )
        val push = workout(
            "2026-09-04",
            exercise("Bench Press", "CHEST", "BARBELL", set(60.0, 10), set(62.5, 8)),
            note = "felt strong",
            templateId = 7
        )

        val text = ClaudeExport.format(
            listOf(legs, push), "September 2026", mapOf(7L to "Push A"), prompt = "Review it."
        )

        assertEquals(
            """
            # IronLog training log: September 2026
            Range: 2026-09-04 to 2026-09-06 · 2 sessions
            Units: kg, km, min. Sets are weight×reps; BW = bodyweight, ? = not logged.

            ## Fri 2026-09-04 · Push A
            Note: felt strong
            - **Bench Press** (Chest, Barbell): 60×10, 62.5×8
            Session: 2 sets · volume 1,100 kg

            ## Sun 2026-09-06
            - **Squat** (Legs, Barbell): 80×8, 90×6
            - **Treadmill** (Cardio): 20 min / 3.1 km
            Session: 3 sets · volume 1,180 kg

            ## Summary
            - 2 sessions · 5 sets · volume 2,280 kg
            - By body part: Chest 1 session, 2 sets; Legs 1 session, 2 sets; Cardio 1 session, 1 set

            ---
            Review it.

            """.trimIndent(),
            text
        )
    }

    @Test
    fun blankSetsAndEmptyExercisesAreLeftOut() {
        val w = workout(
            "2026-09-04",
            exercise("Bench Press", "CHEST", "BARBELL", set(60.0, 10), set()),
            exercise("Dumbbell Fly", "CHEST", "DUMBBELL", set())
        )
        val text = ClaudeExport.format(listOf(w), "x", prompt = null)

        assertTrue(text.contains("- **Bench Press** (Chest, Barbell): 60×10\n"))
        assertFalse(text.contains("Dumbbell Fly"))
        assertTrue(text.contains("Session: 1 set · volume 600 kg"))
    }

    @Test
    fun missingValuesAreMarked() {
        val w = workout(
            "2026-09-04",
            exercise("Push Up", "CHEST", "BODYWEIGHT", set(reps = 15)),
            exercise("Leg Press", "LEGS", "MACHINE", set(reps = 12), set(kg = 100.0))
        )
        val text = ClaudeExport.format(listOf(w), "x", prompt = null)

        assertTrue(text.contains("- **Push Up** (Chest, Bodyweight): BW×15\n"))
        assertTrue(text.contains("- **Leg Press** (Legs, Machine): ?×12, 100×?\n"))
    }

    @Test
    fun defaultPromptGoesLastAndCanBeDropped() {
        val w = workout("2026-09-04", exercise("Bench Press", "CHEST", "BARBELL", set(60.0, 10)))

        assertTrue(ClaudeExport.format(listOf(w), "x").endsWith(ClaudeExport.DEFAULT_PROMPT + "\n"))
        assertFalse(ClaudeExport.format(listOf(w), "x", prompt = null).contains("---"))
    }
}
