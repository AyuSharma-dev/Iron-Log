package com.ironlog.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One chat bubble, plus the structured extras a coach reply can carry. */
data class CoachMessage(
    val fromUser: Boolean,
    val text: String,
    val review: CoachReview? = null,
    val isError: Boolean = false,
    /** Templates Claude proposed; the user saves them with a tap. */
    val templates: List<ProposedTemplate> = emptyList(),
    /** Indexes into [templates] that were already saved. */
    val savedTemplates: Set<Int> = emptySet()
)

/**
 * The chat transcript, one list per scope, kept in a JSON file so it survives the app being closed.
 * Errors are not kept: they describe a moment (bridge offline), not the conversation.
 */
class CoachHistory(context: Context) {

    private val file = File(context.filesDir, "coach_history.json")

    fun load(): Map<CoachScope, List<CoachMessage>> {
        val root = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return emptyMap()
        return CoachScope.entries.associateWith { scope ->
            val arr = root.optJSONArray(scope.wire) ?: JSONArray()
            (0 until arr.length()).mapNotNull { runCatching { message(arr.getJSONObject(it)) }.getOrNull() }
        }.filterValues { it.isNotEmpty() }
    }

    fun save(chats: Map<CoachScope, List<CoachMessage>>) {
        val root = JSONObject()
        chats.forEach { (scope, messages) ->
            val arr = JSONArray()
            messages.filterNot { it.isError }.takeLast(MAX_PER_SCOPE).forEach { arr.put(json(it)) }
            root.put(scope.wire, arr)
        }
        // Write-then-rename so a crash mid-write can't leave a half file behind.
        val tmp = File(file.parentFile, file.name + ".tmp")
        runCatching {
            tmp.writeText(root.toString())
            tmp.renameTo(file)
        }
    }

    private fun json(m: CoachMessage) = JSONObject()
        .put("user", m.fromUser)
        .put("text", m.text)
        .put("saved", JSONArray(m.savedTemplates.toList()))
        .apply {
            m.review?.let { r ->
                put("review", JSONObject()
                    .put("rating", r.rating)
                    .put("kcal", r.caloriesBurned)
                    .put("improvements", JSONArray(r.improvements))
                    .put("risks", JSONArray(r.risks.map {
                        JSONObject().put("exercise", it.exercise).put("concern", it.concern)
                    }))
                    .put("alternatives", JSONArray(r.alternatives.map {
                        JSONObject().put("exercise", it.exercise).put("instead", it.instead).put("why", it.why)
                    })))
            }
            if (m.templates.isNotEmpty()) {
                put("templates", JSONArray(m.templates.map { t ->
                    JSONObject().put("name", t.name).put("exercises", JSONArray(t.exercises.map {
                        JSONObject().put("name", it.name).put("bodyPart", it.bodyPart).put("equipment", it.equipment)
                    }))
                }))
            }
        }

    private fun message(o: JSONObject): CoachMessage {
        val review = o.optJSONObject("review")?.let { r ->
            CoachReview(
                rating = r.optDouble("rating", 0.0),
                caloriesBurned = r.optInt("kcal", 0),
                improvements = r.optJSONArray("improvements").strings(),
                risks = r.optJSONArray("risks").objects().map { RiskNote(it.optString("exercise"), it.optString("concern")) },
                alternatives = r.optJSONArray("alternatives").objects()
                    .map { Alternative(it.optString("exercise"), it.optString("instead"), it.optString("why")) }
            )
        }
        val templates = o.optJSONArray("templates").objects().map { t ->
            ProposedTemplate(
                t.optString("name"),
                t.optJSONArray("exercises").objects().map {
                    ProposedExercise(it.optString("name"), it.optString("bodyPart"), it.optString("equipment"))
                }
            )
        }
        val saved = o.optJSONArray("saved")?.let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() }.orEmpty()
        return CoachMessage(o.getBoolean("user"), o.getString("text"), review, false, templates, saved)
    }

    private companion object {
        const val MAX_PER_SCOPE = 200
    }
}

internal fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { getString(it) }

internal fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }
