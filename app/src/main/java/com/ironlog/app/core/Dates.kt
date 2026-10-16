package com.ironlog.app.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Dates are stored as ISO strings ("2026-09-04") so they sort lexicographically in SQL. */
private val ISO: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

fun LocalDate.toIso(): String = format(ISO)

fun String.toLocalDateOrNull(): LocalDate? = runCatching { LocalDate.parse(this, ISO) }.getOrNull()

/** Folder key for the month grouping, e.g. "2026-09". Also sorts lexicographically. */
fun LocalDate.monthKey(): String = String.format(Locale.US, "%04d-%02d", year, monthValue)

/** "September 2026" — the folder title. */
fun monthKeyToTitle(key: String): String {
    val year = key.take(4).toIntOrNull() ?: return key
    val month = key.drop(5).toIntOrNull() ?: return key
    if (month !in 1..12) return key
    val name = java.time.Month.of(month)
        .getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault())
    return "$name $year"
}

/** "Thu, 4 Sep" — compact date used in workout lists. */
fun LocalDate.shortLabel(): String =
    format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()))

/** "Thursday, 4 September 2026" — used on the editor header. */
fun LocalDate.longLabel(): String =
    format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.getDefault()))

/** "Today" / "Yesterday" / short label, whichever is most useful. */
fun LocalDate.relativeLabel(today: LocalDate): String = when (this) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> shortLabel()
}

/**
 * Trims trailing zeros so 62.5 stays "62.5", 22.25 stays "22.25" and 60.0 becomes "60".
 * Two decimals because that is what the weight field accepts.
 */
fun Double.trimZeros(): String =
    if (this == this.toLong().toDouble()) this.toLong().toString()
    else String.format(Locale.US, "%.2f", this).trimEnd('0').trimEnd('.')

/** 12,480 kg -> "12.5k". Keeps volume readable on small stat cards. */
fun Double.compactVolume(): String = when {
    this >= 1_000_000 -> String.format(Locale.US, "%.1fM", this / 1_000_000)
    this >= 1_000 -> String.format(Locale.US, "%.1fk", this / 1_000)
    else -> trimZeros()
}
