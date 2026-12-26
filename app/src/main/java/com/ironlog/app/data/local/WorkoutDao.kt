package com.ironlog.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Pure interface DAO: every method is abstract and takes explicit arguments.
 * Multi-step work that needs atomicity lives in the repository behind
 * `db.withTransaction { }` rather than in a DAO method body.
 */
@Dao
interface WorkoutDao {

    // ------------------------------------------------------------------ reads

    @Query("SELECT date FROM workouts ORDER BY date DESC")
    fun observeAllDates(): Flow<List<String>>

    @Query("SELECT * FROM workouts WHERE date = :date LIMIT 1")
    suspend fun findByDate(date: String): WorkoutEntity?

    @Query("SELECT * FROM workouts WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): WorkoutEntity?

    @Transaction
    @Query("SELECT * FROM workouts WHERE date = :date LIMIT 1")
    fun observeWorkoutByDate(date: String): Flow<WorkoutWithExercises?>

    @Transaction
    @Query("SELECT * FROM workouts WHERE id = :id LIMIT 1")
    fun observeWorkoutById(id: Long): Flow<WorkoutWithExercises?>

    @Query(
        """
        SELECT w.yearMonth AS yearMonth,
               COUNT(DISTINCT w.id) AS workoutCount,
               COUNT(DISTINCT we.id) AS exerciseCount,
               COALESCE(SUM(s.weightKg), 0.0) AS totalWeight,
               COALESCE(SUM(s.weightKg * s.reps), 0.0) AS volume
        FROM workouts w
        LEFT JOIN workout_exercises we ON we.workoutId = w.id
        LEFT JOIN set_entries s ON s.workoutExerciseId = we.id
        GROUP BY w.yearMonth
        ORDER BY w.yearMonth DESC
        """
    )
    fun observeMonthSummaries(): Flow<List<MonthSummary>>

    @Query(
        """
        SELECT w.id AS id,
               w.date AS date,
               w.note AS note,
               COUNT(DISTINCT we.id) AS exerciseCount,
               COUNT(s.id) AS setCount,
               COALESCE(SUM(s.weightKg), 0.0) AS totalWeight,
               COALESCE(SUM(s.weightKg * s.reps), 0.0) AS volume,
               COALESCE(GROUP_CONCAT(DISTINCT we.bodyPart), '') AS bodyParts
        FROM workouts w
        LEFT JOIN workout_exercises we ON we.workoutId = w.id
        LEFT JOIN set_entries s ON s.workoutExerciseId = we.id
        WHERE w.yearMonth = :yearMonth
        GROUP BY w.id
        ORDER BY w.date DESC
        """
    )
    fun observeWorkoutsInMonth(yearMonth: String): Flow<List<WorkoutSummary>>

    @Query(
        """
        SELECT we.bodyPart AS bodyPart,
               COUNT(DISTINCT we.workoutId) AS sessions,
               COUNT(s.id) AS setCount,
               COALESCE(SUM(s.weightKg), 0.0) AS totalWeight,
               COALESCE(SUM(s.weightKg * s.reps), 0.0) AS volume
        FROM workout_exercises we
        LEFT JOIN set_entries s ON s.workoutExerciseId = we.id
        GROUP BY we.bodyPart
        ORDER BY totalWeight DESC
        """
    )
    fun observeBodyPartTotals(): Flow<List<BodyPartTotal>>

    /** Heaviest weight per exercise across every session strictly before [beforeDate]. */
    @Query(
        """
        SELECT we.exerciseKey AS exerciseKey, MAX(s.weightKg) AS bestKg
        FROM set_entries s
        JOIN workout_exercises we ON we.id = s.workoutExerciseId
        JOIN workouts w ON w.id = we.workoutId
        WHERE w.date < :beforeDate AND s.weightKg > 0
        GROUP BY we.exerciseKey
        """
    )
    fun observeBestsBefore(beforeDate: String): Flow<List<ExerciseBest>>

    /** Sets of the two most recent sessions of [exerciseKey] strictly before [beforeDate], newest first. */
    @Query(
        """
        SELECT w.date AS date, s.setNumber AS setNumber, s.weightKg AS weightKg,
               s.reps AS reps, s.durationMin AS durationMin
        FROM set_entries s
        JOIN workout_exercises we ON we.id = s.workoutExerciseId
        JOIN workouts w ON w.id = we.workoutId
        WHERE we.exerciseKey = :exerciseKey
          AND w.date IN (
              SELECT w2.date FROM workouts w2
              JOIN workout_exercises we2 ON we2.workoutId = w2.id
              WHERE we2.exerciseKey = :exerciseKey AND w2.date < :beforeDate
              ORDER BY w2.date DESC
              LIMIT 2
          )
        ORDER BY w.date DESC, s.setNumber ASC
        """
    )
    suspend fun recentSetsFor(exerciseKey: String, beforeDate: String): List<PastSetRow>

    /** Every weighted set ever logged, oldest first, for personal-record history. */
    @Query(
        """
        SELECT we.exerciseKey AS exerciseKey, we.exerciseName AS exerciseName,
               we.bodyPart AS bodyPart, w.date AS date,
               s.weightKg AS weightKg, s.reps AS reps
        FROM set_entries s
        JOIN workout_exercises we ON we.id = s.workoutExerciseId
        JOIN workouts w ON w.id = we.workoutId
        WHERE s.weightKg > 0 AND we.isCardio = 0
        ORDER BY w.date ASC, we.position ASC, s.setNumber ASC
        """
    )
    fun observeSetLog(): Flow<List<SetLogRow>>

    /** Most recent session started from [templateId] strictly before [beforeDate]. */
    @Transaction
    @Query(
        """
        SELECT * FROM workouts
        WHERE templateId = :templateId AND date < :beforeDate
        ORDER BY date DESC
        LIMIT 1
        """
    )
    suspend fun lastWorkoutForTemplate(templateId: Long, beforeDate: String): WorkoutWithExercises?

    /** Every workout from [from] to [to] inclusive (ISO dates), oldest first. */
    @Transaction
    @Query("SELECT * FROM workouts WHERE date BETWEEN :from AND :to ORDER BY date ASC")
    suspend fun workoutsBetween(from: String, to: String): List<WorkoutWithExercises>

    @Query("SELECT MIN(date) FROM workouts")
    suspend fun firstWorkoutDate(): String?

    @Query("SELECT * FROM workout_templates")
    suspend fun allTemplates(): List<TemplateEntity>

    @Transaction
    @Query("SELECT * FROM workout_templates")
    suspend fun allTemplatesWithExercises(): List<TemplateWithExercises>

    @Query("SELECT COUNT(*) FROM workouts")
    fun observeWorkoutCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM set_entries")
    fun observeSetCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(weightKg * reps), 0.0) FROM set_entries")
    fun observeTotalVolume(): Flow<Double>

    @Query("SELECT COALESCE(SUM(weightKg), 0.0) FROM set_entries")
    fun observeTotalWeight(): Flow<Double>

    // ----------------------------------------------------------------- writes

    @Insert
    suspend fun insertWorkout(workout: WorkoutEntity): Long

    @Query("UPDATE workouts SET note = :note, updatedAt = :now WHERE id = :workoutId")
    suspend fun updateNote(workoutId: Long, note: String, now: Long)

    @Query("UPDATE workouts SET templateId = :templateId, updatedAt = :now WHERE id = :workoutId")
    suspend fun setWorkoutTemplate(workoutId: Long, templateId: Long?, now: Long)

    @Query("UPDATE workouts SET updatedAt = :now WHERE id = :workoutId")
    suspend fun touchWorkout(workoutId: Long, now: Long)

    @Query("DELETE FROM workouts WHERE id = :workoutId")
    suspend fun deleteWorkoutById(workoutId: Long)

    @Insert
    suspend fun insertWorkoutExercise(entity: WorkoutExerciseEntity): Long

    @Query("DELETE FROM workout_exercises WHERE id = :id")
    suspend fun deleteWorkoutExerciseById(id: Long)

    @Query("SELECT COALESCE(MAX(position), -1) FROM workout_exercises WHERE workoutId = :workoutId")
    suspend fun maxExercisePosition(workoutId: Long): Int

    @Query("SELECT exerciseKey FROM workout_exercises WHERE workoutId = :workoutId")
    suspend fun exerciseKeysIn(workoutId: Long): List<String>

    @Query("SELECT id FROM workout_exercises WHERE workoutId = :workoutId")
    suspend fun exerciseIdsIn(workoutId: Long): List<Long>

    @Query("SELECT exerciseKey FROM workout_exercises WHERE workoutId = :workoutId ORDER BY position ASC")
    suspend fun exerciseKeysOrdered(workoutId: Long): List<String>

    @Query("SELECT COUNT(*) FROM workout_exercises WHERE workoutId = :workoutId")
    suspend fun exerciseCountIn(workoutId: Long): Int

    @Query("SELECT workoutId FROM workout_exercises WHERE id = :id LIMIT 1")
    suspend fun workoutIdForExercise(id: Long): Long?

    @Insert
    suspend fun insertSet(entity: SetEntryEntity): Long

    @Update
    suspend fun updateSet(entity: SetEntryEntity)

    // Single-column updates: each field edit touches only its own column, so saving
    // the weight can never overwrite a reps value that was saved a moment earlier.

    @Query("UPDATE workout_exercises SET position = :position WHERE id = :id")
    suspend fun updateExercisePosition(id: Long, position: Int)

    @Query("UPDATE set_entries SET weightKg = :value WHERE id = :id")
    suspend fun updateSetWeight(id: Long, value: Double?)

    @Query("UPDATE set_entries SET reps = :value WHERE id = :id")
    suspend fun updateSetReps(id: Long, value: Int?)

    @Query("UPDATE set_entries SET durationMin = :value WHERE id = :id")
    suspend fun updateSetDuration(id: Long, value: Int?)

    @Query("UPDATE set_entries SET distanceKm = :value WHERE id = :id")
    suspend fun updateSetDistance(id: Long, value: Double?)

    @Query("DELETE FROM set_entries WHERE id = :id")
    suspend fun deleteSetById(id: Long)

    @Query("SELECT * FROM set_entries WHERE id = :id LIMIT 1")
    suspend fun findSet(id: Long): SetEntryEntity?

    @Query("SELECT * FROM set_entries WHERE workoutExerciseId = :weId ORDER BY setNumber ASC")
    suspend fun setsFor(weId: Long): List<SetEntryEntity>

    // -------------------------------------------------------------- day marks

    @Query("SELECT * FROM day_marks ORDER BY date DESC")
    fun observeDayMarks(): Flow<List<DayMarkEntity>>

    @Query("SELECT * FROM day_marks WHERE date LIKE :monthPrefix || '%' ORDER BY date DESC")
    fun observeDayMarksInMonth(monthPrefix: String): Flow<List<DayMarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDayMark(entity: DayMarkEntity)

    @Query("DELETE FROM day_marks WHERE date = :date")
    suspend fun deleteDayMark(date: String)

    // -------------------------------------------------------- custom exercises

    @Query("SELECT * FROM custom_exercises ORDER BY name ASC")
    fun observeCustomExercises(): Flow<List<CustomExerciseEntity>>

    @Query("SELECT * FROM custom_exercises")
    suspend fun allCustomExercises(): List<CustomExerciseEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCustomExercise(entity: CustomExerciseEntity): Long

    @Query("DELETE FROM custom_exercises WHERE id = :id")
    suspend fun deleteCustomExercise(id: Long)

    // -------------------------------------------------------------- templates

    @Transaction
    @Query("SELECT * FROM workout_templates ORDER BY name COLLATE NOCASE ASC")
    fun observeTemplates(): Flow<List<TemplateWithExercises>>

    @Transaction
    @Query("SELECT * FROM workout_templates WHERE id = :id LIMIT 1")
    suspend fun findTemplate(id: Long): TemplateWithExercises?

    @Insert
    suspend fun insertTemplate(entity: TemplateEntity): Long

    @Query("UPDATE workout_templates SET name = :name WHERE id = :id")
    suspend fun renameTemplate(id: Long, name: String)

    @Query("DELETE FROM workout_templates WHERE id = :id")
    suspend fun deleteTemplate(id: Long)

    @Insert
    suspend fun insertTemplateExercise(entity: TemplateExerciseEntity): Long

    @Query("DELETE FROM template_exercises WHERE templateId = :templateId")
    suspend fun deleteTemplateExercises(templateId: Long)
}
