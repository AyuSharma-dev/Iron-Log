package com.ironlog.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.ironlog.app.data.local.IronLogDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.LocalDate

/**
 * Builds a v1 database exactly as the old app did (from the exported 1.json), fills
 * it with a real-looking session, then opens it with the current app setup. Room
 * runs MIGRATION_1_2 and validates the result against the v2 entities on open, so
 * any schema mismatch fails here instead of on the phone.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {

    private val dbName = "migration-test.db"

    private fun createV1Database(context: Context) {
        val schema = JSONObject(
            File("schemas/com.ironlog.app.data.local.IronLogDatabase/1.json").readText()
        ).getJSONObject("database")

        val file = context.getDatabasePath(dbName).apply { parentFile?.mkdirs(); delete() }
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val table = entity.getString("tableName")
            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = entity.optJSONArray("indices") ?: continue
            for (j in 0 until indices.length()) {
                db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
            }
        }
        val setup = schema.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
        db.version = 1

        db.execSQL("INSERT INTO workouts (id, date, yearMonth, note, createdAt, updatedAt) VALUES (1, '2026-09-04', '2026-09', 'felt good', 0, 0)")
        db.execSQL("INSERT INTO workout_exercises (id, workoutId, exerciseKey, exerciseName, bodyPart, equipment, isCardio, position) VALUES (1, 1, 'chest:barbell_bench_press', 'Barbell Bench Press', 'CHEST', 'BARBELL', 0, 0)")
        db.execSQL("INSERT INTO set_entries (id, workoutExerciseId, setNumber, weightKg, reps) VALUES (1, 1, 1, 60.0, 8)")
        db.execSQL("INSERT INTO set_entries (id, workoutExerciseId, setNumber, weightKg, reps) VALUES (2, 1, 2, 62.5, 6)")
        db.close()
    }

    @Test
    fun migrate1To2KeepsExistingLogs() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        createV1Database(context)

        val db = Room.databaseBuilder(context, IronLogDatabase::class.java, dbName)
            .addMigrations(IronLogDatabase.MIGRATION_1_2, IronLogDatabase.MIGRATION_2_3)
            .build()

        runBlocking {
            val repo = WorkoutRepository(db)
            val workout = repo.observeWorkout(LocalDate.of(2026, 9, 4)).first()!!
            assertEquals("felt good", workout.workout.note)
            assertNull(workout.workout.templateId)
            assertEquals(1, workout.exercises.size)
            assertEquals(2, workout.exercises.single().sets.size)
            assertEquals(60.0 * 8 + 62.5 * 6, repo.totalVolume.first(), 0.001)

            // The new tables work on a migrated database too.
            val id = repo.saveTemplate(null, "Push", listOf("chest:barbell_bench_press"))!!
            assertEquals("Push", repo.findTemplate(id)!!.template.name)
        }
        db.close()
    }
}
