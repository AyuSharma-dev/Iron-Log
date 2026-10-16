package com.ironlog.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Rest days allowed in each Monday–Sunday week before the streak breaks (5 of 7 = on track). */
const val REST_DAYS_PER_WEEK = 2

data class StreakInfo(
    /** Calendar days in the running streak, rest days included. */
    val current: Int = 0,
    val best: Int = 0,
    val totalDays: Int = 0,
    /** Rest days still allowed this week before the running streak would break. */
    val restDaysLeftThisWeek: Int = REST_DAYS_PER_WEEK
)

private fun LocalDate.weekStart(): LocalDate =
    with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

private fun daysInclusive(from: LocalDate, to: LocalDate): Int =
    ChronoUnit.DAYS.between(from, to).toInt() + 1

/**
 * A streak is a run of days that starts on a workout and survives rest days, as
 * long as no Monday–Sunday week inside the run has more than [REST_DAYS_PER_WEEK]
 * of them. Training 5 days a week therefore keeps it going indefinitely; the third
 * missed day in the same week ends it.
 *
 * Today is never counted against you: until it is over it is neither a rest day
 * nor part of the length, unless you have already trained.
 */
fun computeStreak(dates: Collection<LocalDate>, today: LocalDate): StreakInfo {
    val unique = dates.filter { !it.isAfter(today) }.toHashSet()
    if (unique.isEmpty()) return StreakInfo(totalDays = dates.toSet().size)

    var best = 0
    var runStart: LocalDate? = null
    var lastTrained: LocalDate? = null
    val restByWeek = HashMap<LocalDate, Int>()

    var day = unique.min()
    while (!day.isAfter(today)) {
        if (day in unique) {
            if (runStart == null) {
                runStart = day
                restByWeek.clear()
            }
            lastTrained = day
        } else if (runStart != null && day != today) {
            val week = day.weekStart()
            val used = (restByWeek[week] ?: 0) + 1
            if (used > REST_DAYS_PER_WEEK) {
                // A finished streak ends on its last workout, not on the rest days after it.
                best = maxOf(best, daysInclusive(runStart, lastTrained!!))
                runStart = null
            } else {
                restByWeek[week] = used
            }
        }
        day = day.plusDays(1)
    }

    val start = runStart
    val current = if (start == null) 0 else {
        val end = if (today in unique) today else today.minusDays(1)
        daysInclusive(start, maxOf(start, end))
    }
    val restLeft = if (start == null) REST_DAYS_PER_WEEK
    else REST_DAYS_PER_WEEK - (restByWeek[today.weekStart()] ?: 0)

    return StreakInfo(
        current = current,
        best = maxOf(best, current),
        totalDays = dates.toSet().size,
        restDaysLeftThisWeek = restLeft
    )
}

/** The last [days] calendar days ending today, flagged with whether each was trained. */
fun recentDayFlags(
    dates: Collection<LocalDate>,
    today: LocalDate,
    days: Int = 7
): List<Pair<LocalDate, Boolean>> {
    val unique = dates.toHashSet()
    return (days - 1 downTo 0).map { offset ->
        val day = today.minusDays(offset.toLong())
        day to unique.contains(day)
    }
}
