package com.ironlog.app.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.ironlog.app.data.local.IronLogDatabase
import com.ironlog.app.domain.SuggestionKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class OverloadRepositoryTest {
    private lateinit var db: IronLogDatabase
    private lateinit var repo: WorkoutRepository
    private val bench = "chest:barbell_bench_press"

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), IronLogDatabase::class.java
        ).build()
        repo = WorkoutRepository(db)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun log(date: LocalDate, vararg reps: Int, kg: Double = 60.0) {
        repo.addExercises(date, listOf(bench))
        val ex = repo.observeWorkout(date).first()!!.exercises.single()
        reps.forEachIndexed { i, r ->
            val set = if (i == 0) ex.sets.single().id else {
                repo.addSet(ex.exercise.id)
                repo.observeWorkout(date).first()!!.exercises.single().sets.maxBy { it.setNumber }.id
            }
            repo.setWeight(set, kg)
            repo.setReps(set, r)
        }
    }

    @Test
    fun suggestsFromLastSessionsAndAppliesIt() = runBlocking {
        val d1 = LocalDate.of(2026, 9, 1)
        val d2 = LocalDate.of(2026, 9, 3)
        val today = LocalDate.of(2026, 9, 5)
        assertNull(repo.suggestionFor(bench, "BARBELL", false, d1))

        log(d1, 8, 8, 7)
        log(d2, 8, 7, 7)
        val s = repo.suggestionFor(bench, "BARBELL", false, today)!!
        assertEquals(SuggestionKind.DELOAD, s.kind)
        // Only sessions strictly before the date count.
        assertEquals(SuggestionKind.ADD_REPS, repo.suggestionFor(bench, "BARBELL", false, d2)!!.kind)

        repo.addExercises(today, listOf(bench))
        val ex = repo.observeWorkout(today).first()!!.exercises.single()
        repo.applySuggestion(ex.exercise.id, s)
        val sets = repo.observeWorkout(today).first()!!.exercises.single().sets.sortedBy { it.setNumber }
        assertEquals(3, sets.size)
        assertEquals(listOf(12, 12, 12), sets.map { it.reps })
        assertEquals(55.0, sets.first().weightKg!!, 0.0)
    }
}
