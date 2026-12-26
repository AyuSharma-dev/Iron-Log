package com.ironlog.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class CoachStoreTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun chatSurvivesRestart_withReviewTemplatesAndSavedState() {
        val review = CoachReview(
            rating = 4.5,
            caloriesBurned = 420,
            improvements = listOf("Add a back-off set"),
            risks = listOf(RiskNote("Bench", "Big jump")),
            alternatives = listOf(Alternative("Upright row", "Face pull", "Kinder to shoulders"))
        )
        val template = ProposedTemplate("Push A", listOf(ProposedExercise("Bench Press", "CHEST", "BARBELL")))
        val chats = mapOf(
            CoachScope.DAY to listOf(
                CoachMessage(true, "rate it"),
                CoachMessage(false, "Solid.", review, templates = listOf(template), savedTemplates = setOf(0)),
                CoachMessage(false, "bridge offline", isError = true)
            )
        )

        CoachHistory(context).save(chats)
        val loaded = CoachHistory(context).load()

        val messages = loaded.getValue(CoachScope.DAY)
        assertEquals(2, messages.size) // the error bubble is not kept
        assertEquals(review, messages[1].review)
        assertEquals(listOf(template), messages[1].templates)
        assertEquals(setOf(0), messages[1].savedTemplates)
        assertNull(loaded[CoachScope.WEEK])
    }

    @Test
    fun bodyWeight_latestAndPerDay() {
        val log = BodyWeightLog(context)
        val today = LocalDate.of(2026, 11, 2)
        assertNull(log.latest(today))

        log.set(today.minusDays(3), 79.5)
        log.set(today, 78.0)

        assertEquals(78.0, log.weightOn(today)!!, 0.0)
        assertNull(log.weightOn(today.minusDays(1)))
        assertEquals(79.5, log.latest(today.minusDays(1))!!, 0.0) // falls back to the last known weight
        assertEquals(listOf(today.toString(), today.minusDays(3).toString()), log.recent().map { it.first })
    }
}
