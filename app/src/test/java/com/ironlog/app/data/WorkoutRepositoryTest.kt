package com.ironlog.app.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.ironlog.app.data.local.IronLogDatabase
import com.ironlog.app.data.local.WorkoutWithExercises
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class WorkoutRepositoryTest {

    private lateinit var db: IronLogDatabase
    private lateinit var repo: WorkoutRepository

    private val bench = "chest:barbell_bench_press"
    private val fly = "chest:dumbbell_fly"
    private val day1 = LocalDate.of(2026, 9, 1)
    private val day2 = LocalDate.of(2026, 9, 3)

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            IronLogDatabase::class.java
        ).build()
        repo = WorkoutRepository(db)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun workout(date: LocalDate): WorkoutWithExercises =
        repo.observeWorkout(date).first()!!

    private fun WorkoutWithExercises.sets(key: String) =
        exercises.single { it.exercise.exerciseKey == key }.sets.sortedBy { it.setNumber }

    @Test
    fun firstUseOfTemplateStartsWithBlankSets() = runBlocking {
        val id = repo.saveTemplate(null, "Push", listOf(bench, fly))!!
        repo.startFromTemplate(day1, id)

        val w = workout(day1)
        assertEquals(id, w.workout.templateId)
        assertEquals(listOf(bench, fly), w.exercises.sortedBy { it.exercise.position }.map { it.exercise.exerciseKey })
        assertEquals(1, w.sets(bench).size)
        assertNull(w.sets(bench).single().weightKg)
    }

    @Test
    fun nextUseCopiesLastSessionOfSameTemplate() = runBlocking {
        val push = repo.saveTemplate(null, "Push", listOf(bench, fly))!!
        val legs = repo.saveTemplate(null, "Legs", listOf("legs:leg_press"))!!

        repo.startFromTemplate(day1, push)
        val benchId = workout(day1).exercises.single { it.exercise.exerciseKey == bench }.exercise.id
        val set1 = workout(day1).sets(bench).single().id
        repo.setWeight(set1, 60.0)
        repo.setReps(set1, 8)
        repo.addSet(benchId)
        val set2 = workout(day1).sets(bench)[1].id
        repo.setWeight(set2, 62.5)
        repo.setReps(set2, 6)

        // A different template in between must not be what gets copied.
        repo.startFromTemplate(LocalDate.of(2026, 9, 2), legs)

        repo.startFromTemplate(day2, push)
        val copied = workout(day2).sets(bench)
        assertEquals(listOf(60.0, 62.5), copied.map { it.weightKg })
        assertEquals(listOf(8, 6), copied.map { it.reps })
        assertEquals(1, workout(day2).sets(fly).size)

        // Editing today's copy leaves last time's session alone.
        repo.setWeight(copied[0].id, 65.0)
        assertEquals(60.0, workout(day1).sets(bench)[0].weightKg)
    }

    @Test
    fun rapidEditsAllLandInOrder() = runBlocking {
        repo.addExercises(day1, listOf(bench))
        val setId = workout(day1).sets(bench).single().id

        // Mimics fast typing: one save per keystroke, weight and reps interleaved,
        // all fired without waiting, exactly like the editor does.
        coroutineScope {
            repeat(20) {
                launch { repo.setWeight(setId, 6.0) }
                launch { repo.setReps(setId, 1) }
                launch { repo.setWeight(setId, 60.0) }
                launch { repo.setReps(setId, 10) }
            }
            launch { repo.setWeight(setId, 62.5) }
            launch { repo.setReps(setId, 12) }
        }

        val set = workout(day1).sets(bench).single()
        assertEquals(62.5, set.weightKg)
        assertEquals(12, set.reps)
        assertEquals(62.5 * 12, repo.totalVolume.first(), 0.001)
    }

    @Test
    fun saveWorkoutAsTemplateLinksTheSession() = runBlocking {
        repo.addExercises(day1, listOf(fly, bench))
        val id = repo.saveWorkoutAsTemplate(day1, "Chest")!!

        val template = repo.findTemplate(id)!!
        assertEquals(listOf(fly, bench), template.orderedExercises.map { it.exerciseKey })
        assertEquals(id, workout(day1).workout.templateId)
    }

    @Test
    fun exportCoversOnlyTheRequestedRangeWithTemplateNames() = runBlocking {
        val push = repo.saveTemplate(null, "Push", listOf(bench))!!
        repo.startFromTemplate(day1, push)
        val setId = workout(day1).sets(bench).single().id
        repo.setWeight(setId, 60.0)
        repo.setReps(setId, 8)
        repo.addExercises(day2, listOf(fly))

        val onlyDay1 = repo.exportForClaude(day1, day1, "one day")!!
        assertTrue(onlyDay1.contains("## Tue 2026-09-01 · Push"))
        assertTrue(onlyDay1.contains("60×8"))
        assertFalse(onlyDay1.contains("2026-09-03"))

        // A null start means from the first workout ever.
        val all = repo.exportForClaude(null, day2, "all")!!
        assertTrue(all.contains("Range: 2026-09-01 to 2026-09-03"))

        assertNull(repo.exportForClaude(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31), "empty"))
    }
}
