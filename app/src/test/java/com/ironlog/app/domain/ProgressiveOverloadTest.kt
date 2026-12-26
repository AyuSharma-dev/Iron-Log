package com.ironlog.app.domain

import com.ironlog.app.data.model.Equipment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProgressiveOverloadTest {

    private fun session(weight: Double, vararg reps: Int) =
        reps.map { LoggedSet(weightKg = weight, reps = it) }

    private fun suggest(equipment: Equipment, vararg sessions: List<LoggedSet>) =
        ProgressiveOverload.suggest(equipment, false, sessions.toList())

    @Test
    fun noHistoryMeansNoSuggestion() {
        assertNull(suggest(Equipment.BARBELL))
        assertNull(suggest(Equipment.BARBELL, emptyList()))
        assertNull(suggest(Equipment.BARBELL, listOf(LoggedSet())))
    }

    @Test
    fun hittingTopOfRangeAddsWeightAndResetsReps() {
        val s = suggest(Equipment.BARBELL, session(60.0, 12, 12, 12))!!
        assertEquals(SuggestionKind.ADD_WEIGHT, s.kind)
        assertEquals(listOf(SuggestedSet(65.0, 8), SuggestedSet(65.0, 8), SuggestedSet(65.0, 8)), s.sets)
        assertEquals("Last: 60 kg × 12 → Try 65 kg × 8", s.hint)
    }

    @Test
    fun weightAlwaysGoesUpByFiveKgAndFillsThreeSets() {
        val s = suggest(Equipment.DUMBBELL, session(20.0, 12))!!
        assertEquals(listOf(25.0, 25.0, 25.0), s.sets.map { it.weightKg })
        assertEquals(listOf(8, 8, 8), s.sets.map { it.reps })
    }

    @Test
    fun missedSetsKeepWeightAndAddARepToTheWeakest() {
        val s = suggest(Equipment.BARBELL, session(60.0, 8, 8, 7))!!
        assertEquals(SuggestionKind.ADD_REPS, s.kind)
        assertEquals(listOf(8, 8, 8), s.sets.map { it.reps })
        assertEquals(60.0, s.sets.first().weightKg!!, 0.0)
        assertEquals("Last: 60 kg × 8,8,7 → Try 60 kg × 8", s.hint)
    }

    @Test
    fun unevenRepsOnlyBumpTheLowestSets() {
        val s = suggest(Equipment.MACHINE, session(50.0, 10, 9, 9))!!
        assertEquals(listOf(10, 10, 10), s.sets.map { it.reps })
    }

    @Test
    fun repRangeIsInferredFromHighRepSets() {
        val s = suggest(Equipment.CABLE, session(30.0, 15, 15, 15))!!
        assertEquals(SuggestionKind.ADD_WEIGHT, s.kind)
        assertEquals(35.0, s.sets.first().weightKg!!, 0.0)
        assertEquals(11, s.sets.first().reps)
    }

    @Test
    fun heavyLowRepSetsKeepTheirReps() {
        val s = suggest(Equipment.BARBELL, session(100.0, 5, 5, 5))!!
        assertEquals(SuggestionKind.ADD_WEIGHT, s.kind)
        assertEquals(5, s.sets.first().reps)
    }

    @Test
    fun twoStalledSessionsDeload() {
        val s = suggest(
            Equipment.BARBELL,
            session(60.0, 8, 7, 7),
            session(60.0, 8, 8, 7)
        )!!
        assertEquals(SuggestionKind.DELOAD, s.kind)
        assertEquals(55.0, s.sets.first().weightKg!!, 0.0) // -10% = 54 -> 55
        assertEquals(12, s.sets.first().reps)
    }

    @Test
    fun progressBetweenSessionsDoesNotDeload() {
        val s = suggest(
            Equipment.BARBELL,
            session(60.0, 9, 8, 8),
            session(60.0, 8, 8, 7)
        )!!
        assertEquals(SuggestionKind.ADD_REPS, s.kind)
    }

    @Test
    fun warmUpSetsAreIgnored() {
        val s = suggest(
            Equipment.BARBELL,
            listOf(LoggedSet(40.0, 10)) + session(80.0, 12, 12)
        )!!
        assertEquals(SuggestionKind.ADD_WEIGHT, s.kind)
        assertEquals(3, s.sets.size)
        assertEquals(85.0, s.sets.first().weightKg!!, 0.0)
    }

    @Test
    fun bodyweightWithoutLoadJustAddsReps() {
        val s = suggest(Equipment.BODYWEIGHT, listOf(LoggedSet(null, 10), LoggedSet(null, 9)))!!
        assertEquals(SuggestionKind.ADD_REPS, s.kind)
        assertEquals(listOf(10, 10, 10), s.sets.map { it.reps })
        assertNull(s.sets.first().weightKg)
    }

    @Test
    fun cardioAddsAMinute() {
        val s = ProgressiveOverload.suggest(
            Equipment.CARDIO, true, listOf(listOf(LoggedSet(durationMin = 20)))
        )
        assertNotNull(s)
        assertEquals(SuggestionKind.CARDIO, s!!.kind)
        assertEquals(21, s.sets.single().durationMin)
        assertNull(ProgressiveOverload.suggest(Equipment.CARDIO, true, emptyList()))
    }
}
