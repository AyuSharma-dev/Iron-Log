package com.ironlog.app.data

import android.content.Context
import com.ironlog.app.core.toIso
import org.json.JSONObject
import java.time.LocalDate

/**
 * One body weight (kg) per day, asked for when a session starts. Stored as a small JSON map
 * (ISO date -> kg) in preferences, which is plenty for a daily number and avoids a database migration.
 * The latest entries go to the coach so calorie estimates use the real weight.
 */
class BodyWeightLog(context: Context) {

    private val prefs = context.getSharedPreferences("body_weight", Context.MODE_PRIVATE)

    private fun load(): Map<String, Double> {
        val json = runCatching { JSONObject(prefs.getString(KEY, "{}").orEmpty()) }.getOrNull()
            ?: return emptyMap()
        return json.keys().asSequence().associateWith { json.getDouble(it) }
    }

    fun weightOn(date: LocalDate): Double? = load()[date.toIso()]

    /** The most recent entry on or before [date], or null if nothing was ever logged. */
    fun latest(date: LocalDate = LocalDate.now()): Double? =
        load().filterKeys { it <= date.toIso() }.maxByOrNull { it.key }?.value

    /** Newest first. */
    fun recent(count: Int = RECENT): List<Pair<String, Double>> =
        load().entries.sortedByDescending { it.key }.take(count).map { it.key to it.value }

    fun set(date: LocalDate, kg: Double) {
        val json = JSONObject(load())
        json.put(date.toIso(), kg)
        prefs.edit().putString(KEY, json.toString()).apply()
    }

    private companion object {
        const val KEY = "weights"
        const val RECENT = 14
    }
}
