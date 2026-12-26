package com.ironlog.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class StreakTest {

    // Wednesday 23 Sep 2026. Weeks start Mon 7, Mon 14, Mon 21 Sep.
    private val today = LocalDate.of(2026, 9, 23)
    private fun d(day: Int) = LocalDate.of(2026, 9, day)

    @Test
    fun fiveDaysAWeekKeepsTheStreak() {
        val dates = (7..11).map(::d) + (14..18).map(::d) + listOf(d(21), d(22))
        val streak = computeStreak(dates, today)
        // 7 Sep through yesterday, weekends included as allowed rest days.
        assertEquals(16, streak.current)
        assertEquals(16, streak.best)
        // Today isn't over, so it hasn't used a rest day yet.
        assertEquals(2, streak.restDaysLeftThisWeek)
    }

    @Test
    fun thirdRestDayInOneWeekBreaksIt() {
        // Week of 14 Sep: only Mon-Thu trained -> Fri, Sat, Sun off = 3 rest days.
        val dates = (7..11).map(::d) + (14..17).map(::d) + listOf(d(21), d(22))
        val streak = computeStreak(dates, today)
        assertEquals(2, streak.current)
        // The broken run is 7-17 Sep, ending on its last workout.
        assertEquals(11, streak.best)
    }

    @Test
    fun restDaysLeftCountsThisWeek() {
        // Trained Mon 21 only; Tue 22 was a rest day.
        val dates = (14..18).map(::d) + listOf(d(21))
        val streak = computeStreak(dates, today)
        assertEquals(1, streak.restDaysLeftThisWeek)
        assertEquals(9, streak.current) // 14 -> 22 Sep
    }

    @Test
    fun tooManyRestDaysThisWeekEndsTheStreak() {
        // Nothing since Fri 18: Sat, Sun are week 14's rest; Mon, Tue fine; still alive.
        val alive = computeStreak((14..18).map(::d), today)
        assertEquals(9, alive.current)
        assertEquals(0, alive.restDaysLeftThisWeek)

        // Nothing since Thu 17: Fri, Sat, Sun = 3 rest days in week 14 -> broken.
        val broken = computeStreak((14..17).map(::d), today)
        assertEquals(0, broken.current)
        assertEquals(4, broken.best)
    }

    @Test
    fun trainingTodayCountsToday() {
        val dates = (14..18).map(::d) + (21..23).map(::d)
        assertEquals(10, computeStreak(dates, today).current)
    }

    @Test
    fun emptyHistory() {
        assertEquals(StreakInfo(), computeStreak(emptyList(), today))
    }

    @Test
    fun travelDaysKeepTheStreakAlive() {
        // Trained Mon-Wed 7-9 Sep, away Thu-Sun 10-13, then trained 14-22 again.
        // Four missed days in one week would normally break the run.
        val dates = listOf(d(7), d(8), d(9)) + (14..22).map(::d)
        val travel = (10..13).map(::d)
        assertEquals(9, computeStreak(dates, today).current)
        val with = computeStreak(dates, today, travel)
        assertEquals(16, with.current)
        assertEquals(12, with.totalDays)
    }

    @Test
    fun travelIsNotAWorkout() {
        val streak = computeStreak(listOf(d(21)), today, listOf(d(22)))
        assertEquals(1, streak.totalDays)
        assertEquals(2, streak.current)
    }

    @Test
    fun restMarksStatusOnlyAndNeverCountsAsTrained() {
        val marks = listOf(DayMark(d(22), DayMarkKind.REST), DayMark(d(21), DayMarkKind.TRAVEL))
        val week = recentDayStatuses(listOf(d(20)), marks, today, days = 4).map { it.second }
        assertEquals(listOf(DayStatus.TRAINED, DayStatus.TRAVEL, DayStatus.REST, DayStatus.NONE), week)
    }
}
