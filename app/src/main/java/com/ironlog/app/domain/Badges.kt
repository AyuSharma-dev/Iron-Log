package com.ironlog.app.domain

enum class BadgeKind { STREAK, WORKOUTS, FIRST_PR }

data class Badge(
    val id: String,
    val kind: BadgeKind,
    /** Streak days / workout count needed; 1 for the first-PR badge. */
    val threshold: Int,
    val title: String,
    /** Short line under the big number on the share card, e.g. "DAY STREAK". */
    val unit: String
)

data class BadgeStatus(
    val badge: Badge,
    val unlocked: Boolean,
    /** Where the user stands towards the threshold (capped at it). */
    val progress: Int
)

object Badges {
    val streakMilestones = listOf(3, 7, 14, 30, 60, 100, 200, 365)

    private fun streakTitle(days: Int) = when (days) {
        3 -> "Getting Started"
        7 -> "One Week Strong"
        14 -> "Two Weeks In"
        30 -> "Iron Month"
        60 -> "Unstoppable"
        100 -> "Centurion"
        200 -> "Relentless"
        365 -> "A Full Year"
        else -> "$days-Day Streak"
    }

    val all: List<Badge> =
        streakMilestones.map { Badge("streak_$it", BadgeKind.STREAK, it, streakTitle(it), "DAY STREAK") } +
            Badge("workouts_100", BadgeKind.WORKOUTS, 100, "100 Workouts", "WORKOUTS") +
            Badge("first_pr", BadgeKind.FIRST_PR, 1, "First PR", "PERSONAL RECORD")

    /** [bestStreak] counts, not the current one: a badge earned stays earned. */
    fun evaluate(bestStreak: Int, workouts: Int, hasPr: Boolean): List<BadgeStatus> =
        all.map { badge ->
            val value = when (badge.kind) {
                BadgeKind.STREAK -> bestStreak
                BadgeKind.WORKOUTS -> workouts
                BadgeKind.FIRST_PR -> if (hasPr) 1 else 0
            }
            BadgeStatus(badge, value >= badge.threshold, value.coerceAtMost(badge.threshold))
        }
}
