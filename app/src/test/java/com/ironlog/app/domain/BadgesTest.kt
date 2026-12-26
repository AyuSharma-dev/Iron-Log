package com.ironlog.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BadgesTest {
    private fun unlocked(best: Int, workouts: Int = 0, pr: Boolean = false) =
        Badges.evaluate(best, workouts, pr).filter { it.unlocked }.map { it.badge.id }

    @Test
    fun streakBadgesUnlockAtTheirThreshold() {
        assertEquals(emptyList<String>(), unlocked(2))
        assertEquals(listOf("streak_3", "streak_7"), unlocked(9))
        assertTrue("streak_365" in unlocked(400))
    }

    @Test
    fun otherBadges() {
        assertTrue("workouts_100" in unlocked(0, workouts = 100))
        assertFalse("workouts_100" in unlocked(0, workouts = 99))
        assertTrue("first_pr" in unlocked(0, pr = true))
    }

    @Test
    fun progressIsCapped() {
        val s = Badges.evaluate(5, 0, false).first { it.badge.id == "streak_7" }
        assertEquals(5, s.progress)
        assertEquals(7, Badges.evaluate(50, 0, false).first { it.badge.id == "streak_7" }.progress)
    }
}
