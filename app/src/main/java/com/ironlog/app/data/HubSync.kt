package com.ironlog.app.data

import android.content.Context
import androidx.room.InvalidationTracker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ironlog.app.IronLogApplication
import com.ironlog.app.data.local.IronLogDatabase
import com.ironlog.app.data.local.TemplateWithExercises
import com.ironlog.app.data.local.WorkoutWithExercises
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Copies workouts and templates to the Life Hub on the user's laptop (app = "ironlog").
 *
 * The phone stays the main copy. Each push builds a record per workout day and per template, compares
 * it with a hash of what the hub last received, and sends only what changed (plus deletions for
 * records that no longer exist). Room tells us when a table changed, so a push is queued shortly
 * after every edit; a periodic job and the "Sync now" button cover the rest.
 */
class HubSync(private val context: Context) {

    /** The hub said no (bad token, bad data); retrying won't help until something changes. */
    class Rejected(message: String) : IOException(message)

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var url: String
        get() = prefs.getString(KEY_URL, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_URL, value.trim()).apply()

    var token: String
        get() = prefs.getString(KEY_TOKEN, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_TOKEN, value.trim()).apply()

    val isConfigured: Boolean get() = url.isNotBlank() && token.isNotBlank()

    val lastSyncMillis: Long get() = prefs.getLong(KEY_LAST_SYNC, 0L)

    val lastError: String get() = prefs.getString(KEY_LAST_ERROR, "").orEmpty()

    /** Saves the connection and resends everything. */
    fun saveConnection(url: String, token: String) {
        this.url = url
        this.token = token
        prefs.edit().remove(KEY_SENT).remove(KEY_LAST_ERROR).apply()
        requestSync(immediately = true)
    }

    /** Starts watching [db]; call once. Edits queue a push after a short quiet period. */
    fun watch(db: IronLogDatabase) {
        db.invalidationTracker.addObserver(object : InvalidationTracker.Observer(TABLES) {
            override fun onInvalidated(tables: Set<String>) {
                if (isConfigured) requestSync(immediately = false)
            }
        })
    }

    /** Daily-ish safety net for pushes that were dropped while the laptop was unreachable. */
    fun ensurePeriodic() {
        if (!isConfigured) return
        val request = PeriodicWorkRequestBuilder<HubSyncWorker>(12, TimeUnit.HOURS)
            .setConstraints(NETWORK)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Queues a push. [immediately] skips the batching delay (used by the Sync now button). */
    fun requestSync(immediately: Boolean) {
        if (!isConfigured) return
        ensurePeriodic()
        val request = OneTimeWorkRequestBuilder<HubSyncWorker>()
            .setConstraints(NETWORK)
            .setInitialDelay(if (immediately) 0 else PUSH_DELAY_SECONDS, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(ONE_TIME_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    /** Returns null when the hub answered, otherwise a message to show. */
    fun health(url: String, token: String): String? = try {
        val conn = open(url, "/health", "GET", token)
        try {
            if (conn.responseCode == 200) null else "Hub answered ${conn.responseCode}"
        } finally {
            conn.disconnect()
        }
    } catch (e: IOException) {
        e.message ?: "Can't reach the laptop. Is Tailscale on?"
    }

    /** Pushes whatever changed since the last successful push. Blocks; run off the main thread. */
    suspend fun push(repo: WorkoutRepository) {
        try {
            val sent = loadSent()
            val now = Instant.now().toString()
            val current = LinkedHashMap<String, JSONObject>()  // "kind:id" -> record

            repo.allWorkouts().forEach { w -> workoutRecord(w)?.let { current["workout:" + it.getString("id")] = it } }
            repo.allTemplatesWithExercises().forEach { t -> templateRecord(t).let { current["template:" + it.getString("id")] = it } }

            val changed = JSONArray()
            val newSent = HashMap<String, String>()
            current.forEach { (key, record) ->
                val hash = hash(record.getJSONObject("data").toString())
                newSent[key] = hash
                if (sent[key] != hash) changed.put(record.put("updated_at", now))
            }
            (sent.keys - current.keys).forEach { key ->
                val (kind, id) = key.split(":", limit = 2)
                val deleted = JSONObject().put("kind", kind).put("id", id).put("updated_at", now)
                    .put("deleted", true).put("data", JSONObject())
                if (kind == "workout") deleted.put("date", id)
                changed.put(deleted)
            }

            for (i in 0 until changed.length() step BATCH_SIZE) {
                val batch = JSONArray()
                for (j in i until minOf(i + BATCH_SIZE, changed.length())) batch.put(changed.get(j))
                post(JSONObject().put("app", APP).put("records", batch))
            }
            saveSent(newSent)
            prefs.edit().putLong(KEY_LAST_SYNC, System.currentTimeMillis()).remove(KEY_LAST_ERROR).apply()
        } catch (e: IOException) {
            prefs.edit().putString(KEY_LAST_ERROR, e.message ?: "Network error").apply()
            throw e
        }
    }

    /** Runs a push right now for the Sync now button. Returns null on success, else a message. */
    suspend fun syncNow(repo: WorkoutRepository): String? = withContext(Dispatchers.IO) {
        try {
            push(repo)
            null
        } catch (e: IOException) {
            e.message ?: "Can't reach the laptop. Is Tailscale on?"
        }
    }

    // region Records

    private fun workoutRecord(w: WorkoutWithExercises): JSONObject? {
        val date = w.workout.date
        var volume = 0.0
        var weight = 0.0
        var setCount = 0
        val exercises = JSONArray()
        w.exercises.sortedBy { it.exercise.position }.forEach { we ->
            val sets = JSONArray()
            we.sets.sortedBy { it.setNumber }.forEach { s ->
                setCount++
                weight += s.weightKg ?: 0.0
                volume += (s.weightKg ?: 0.0) * (s.reps ?: 0)
                sets.put(JSONObject().put("set", s.setNumber)
                    .put("weightKg", s.weightKg ?: JSONObject.NULL)
                    .put("reps", s.reps ?: JSONObject.NULL)
                    .put("durationMin", s.durationMin ?: JSONObject.NULL)
                    .put("distanceKm", s.distanceKm ?: JSONObject.NULL))
            }
            exercises.put(JSONObject().put("key", we.exercise.exerciseKey).put("name", we.exercise.exerciseName)
                .put("bodyPart", we.exercise.bodyPart).put("equipment", we.exercise.equipment)
                .put("isCardio", we.exercise.isCardio).put("sets", sets))
        }
        val data = JSONObject().put("date", date).put("note", w.workout.note)
            .put("exercises", exercises).put("exerciseCount", w.exercises.size)
            .put("setCount", setCount).put("totalWeightKg", weight).put("volumeKg", volume)
        return JSONObject().put("kind", "workout").put("id", date).put("date", date).put("data", data)
    }

    private fun templateRecord(t: TemplateWithExercises): JSONObject {
        val exercises = JSONArray()
        t.orderedExercises.forEach { e ->
            exercises.put(JSONObject().put("key", e.exerciseKey).put("name", e.exerciseName)
                .put("bodyPart", e.bodyPart).put("equipment", e.equipment).put("isCardio", e.isCardio))
        }
        val data = JSONObject().put("name", t.template.name).put("exercises", exercises)
        return JSONObject().put("kind", "template").put("id", t.template.id.toString()).put("data", data)
    }

    // endregion

    private fun post(body: JSONObject) {
        val conn = open(url, "/sync", "POST", token)
        try {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            if (code in 200..299) return
            val error = conn.errorStream?.bufferedReader()?.use { it.readText() }
                ?.let { runCatching { JSONObject(it).optString("error") }.getOrNull() }
                ?.takeIf { it.isNotBlank() }
            when (code) {
                401 -> throw Rejected("The hub rejected the token (HUB_TOKEN_IRONLOG).")
                403 -> throw Rejected(error ?: "This token can't write IronLog data.")
                in 400..499 -> throw Rejected(error ?: "Hub refused the data ($code)")
                else -> throw IOException(error ?: "Hub error $code")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun open(baseUrl: String, path: String, method: String, token: String): HttpURLConnection {
        val base = baseUrl.trim().trimEnd('/')
        if (base.isEmpty()) throw Rejected("Set the hub address first.")
        val target = runCatching { URL(base + path) }.getOrElse { throw Rejected("“$base” isn't a valid address.") }
        return (target.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer ${token.trim()}")
        }
    }

    private fun hash(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun loadSent(): Map<String, String> {
        val raw = prefs.getString(KEY_SENT, null) ?: return emptyMap()
        return runCatching {
            val o = JSONObject(raw)
            o.keys().asSequence().associateWith { o.getString(it) }
        }.getOrDefault(emptyMap())
    }

    private fun saveSent(map: Map<String, String>) {
        prefs.edit().putString(KEY_SENT, JSONObject(map).toString()).apply()
    }

    private companion object {
        const val APP = "ironlog"
        const val PREFS_NAME = "hub_sync"
        const val KEY_URL = "url"
        const val KEY_TOKEN = "token"
        const val KEY_SENT = "sent"
        const val KEY_LAST_SYNC = "last_sync"
        const val KEY_LAST_ERROR = "last_error"
        const val ONE_TIME_WORK = "hub_sync"
        const val PERIODIC_WORK = "hub_sync_periodic"
        const val PUSH_DELAY_SECONDS = 15L
        const val BATCH_SIZE = 200
        const val TIMEOUT_MS = 20_000
        val TABLES = arrayOf("workouts", "workout_exercises", "set_entries", "workout_templates", "template_exercises")
        val NETWORK = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    }
}

class HubSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as IronLogApplication).container
        val sync = container.hubSync
        if (!sync.isConfigured) return Result.success()
        return try {
            sync.push(container.repository)
            Result.success()
        } catch (e: HubSync.Rejected) {
            Result.failure()
        } catch (e: IOException) {
            Result.retry()
        }
    }
}
