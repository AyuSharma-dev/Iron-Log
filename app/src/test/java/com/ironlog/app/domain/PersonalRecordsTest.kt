package com.ironlog.app.domain

import com.ironlog.app.data.local.SetLogRow
import org.junit.Assert.assertEquals
import org.junit.Test

class PersonalRecordsTest {

    private fun row(date: String, kg: Double, reps: Int?, key: String = "chest:bench") =
        SetLogRow(key, "Bench", "CHEST", date, kg, reps)

    @Test
    fun tracksStrictlyHeavierWeightsAsPrs() {
        val prs = computePersonalRecords(
            listOf(
                row("2026-01-01", 60.0, 8),
                row("2026-01-08", 60.0, 10),
                row("2026-01-15", 65.0, 5),
                row("2026-01-22", 62.5, 8)
            )
        ).single()
        assertEquals(65.0, prs.bestKg, 0.0)
        assertEquals(5, prs.bestReps)
        assertEquals("2026-01-15", prs.date)
        assertEquals(listOf("2026-01-01", "2026-01-15"), prs.history.map { it.date })
        // Extra reps at the same weight upgrade the existing record without a new event.
        assertEquals(10, prs.history.first().reps)
        assertEquals(4, prs.sessions)
    }

    @Test
    fun sameDayPrsCollapse() {
        val prs = computePersonalRecords(
            listOf(row("2026-01-01", 60.0, 8), row("2026-01-01", 70.0, 3))
        ).single()
        assertEquals(1, prs.history.size)
        assertEquals(70.0, prs.bestKg, 0.0)
    }

    @Test
    fun epleyEstimate() {
        assertEquals(100.0, epley(100.0, 1), 0.0)
        assertEquals(133.333, epley(100.0, 10), 0.001)
    }

    @Test
    fun separatesExercises() {
        val prs = computePersonalRecords(
            listOf(row("2026-01-01", 60.0, 8), row("2026-01-01", 100.0, 5, key = "legs:squat"))
        )
        assertEquals(2, prs.size)
    }
}
