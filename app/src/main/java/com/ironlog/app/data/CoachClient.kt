package com.ironlog.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

enum class CoachScope(val wire: String, val label: String) {
    DAY("day", "Today"),
    WEEK("week", "This week")
}

data class RiskNote(val exercise: String, val concern: String)

data class Alternative(val exercise: String, val instead: String, val why: String)

/** The structured part of a reply. Zero rating / calories mean "not assessed this time". */
data class CoachReview(
    val rating: Double,
    val caloriesBurned: Int,
    val improvements: List<String>,
    val risks: List<RiskNote>,
    val alternatives: List<Alternative>
) {
    val isEmpty: Boolean
        get() = rating <= 0.0 && caloriesBurned <= 0 &&
            improvements.isEmpty() && risks.isEmpty() && alternatives.isEmpty()
}

data class ProposedExercise(val name: String, val bodyPart: String, val equipment: String)

/** A template Claude built from exercise info the user gave. Nothing is saved until the user taps save. */
data class ProposedTemplate(val name: String, val exercises: List<ProposedExercise>)

data class CoachReply(val text: String, val review: CoachReview?, val templates: List<ProposedTemplate>)

/** What Claude is told besides the message: the log and the facts it needs to build templates. */
data class CoachContext(
    /** Markdown training log for the scope, or null when nothing is logged. */
    val log: String?,
    val bodyWeightKg: Double?,
    /** Newest first: (ISO date, kg). */
    val weights: List<Pair<String, Double>>,
    /** "Chest: Barbell Bench Press, ..." so templates reuse exercises the app already has. */
    val exerciseCatalog: String,
    val templateNames: List<String>
)

/**
 * Talks to the Sensei bridge (Daily-Diet-Checklist/server/bridge.py, POST /ironlog/ask) running
 * Claude Code on the laptop. Calls block, so run them off the main thread. Failures surface as
 * [IOException] with a message fit to show the user.
 */
class CoachClient(baseUrl: String, private val token: String) {

    private val base = baseUrl.trim().trimEnd('/')

    fun health() {
        val conn = open("/health", "GET", CONNECT_TIMEOUT_MS)
        try {
            if (conn.responseCode != 200) throw IOException("Bridge answered ${conn.responseCode}")
        } finally {
            conn.disconnect()
        }
    }

    /**
     * @param review true when the user asked for a rating + calories + notes, not just a chat reply.
     */
    fun ask(
        message: String,
        scope: CoachScope,
        today: String,
        context: CoachContext,
        review: Boolean
    ): CoachReply {
        val body = JSONObject()
            .put("message", message)
            .put("date", today)
            .put("scope", scope.wire)
            .put("review", review)
            .put("log", context.log ?: "")
            .put("bodyWeightKg", context.bodyWeightKg ?: JSONObject.NULL)
            .put("weights", JSONArray(context.weights.map { JSONObject().put("date", it.first).put("kg", it.second) }))
            .put("exerciseCatalog", context.exerciseCatalog)
            .put("templateNames", JSONArray(context.templateNames))

        val conn = open("/ironlog/ask", "POST", READ_TIMEOUT_MS)
        try {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull()
            when {
                code == 401 -> throw IOException("The bridge rejected the token. Check the connection settings.")
                code == 404 -> throw IOException("The bridge doesn't know IronLog yet. Restart it on the laptop.")
                code !in 200..299 ->
                    throw IOException(json?.optString("error")?.takeIf { it.isNotBlank() } ?: "Bridge error $code")
                json == null -> throw IOException("The bridge sent something that isn't JSON.")
            }
            return parse(json!!)
        } finally {
            conn.disconnect()
        }
    }

    private fun open(path: String, method: String, readTimeout: Int): HttpURLConnection {
        if (base.isEmpty()) throw IOException("Set the bridge address in the connection settings first.")
        val url = runCatching { URL(base + path) }
            .getOrElse { throw IOException("“$base” isn't a valid address.") }
        return (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            this.readTimeout = readTimeout
            setRequestProperty("Authorization", "Bearer $token")
        }
    }

    private fun parse(o: JSONObject): CoachReply {
        val review = CoachReview(
            rating = o.optDouble("rating", 0.0),
            caloriesBurned = o.optInt("caloriesBurned", 0),
            improvements = o.optJSONArray("improvements").strings(),
            risks = o.optJSONArray("risks").objects().map {
                RiskNote(it.optString("exercise"), it.optString("concern"))
            },
            alternatives = o.optJSONArray("alternatives").objects().map {
                Alternative(it.optString("exercise"), it.optString("instead"), it.optString("why"))
            }
        )
        val templates = o.optJSONArray("templates").objects().map { t ->
            ProposedTemplate(
                t.optString("name"),
                t.optJSONArray("exercises").objects().map {
                    ProposedExercise(it.optString("name"), it.optString("bodyPart"), it.optString("equipment"))
                }
            )
        }
        return CoachReply(o.optString("reply", ""), review.takeUnless { it.isEmpty }, templates)
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 180_000
    }
}
