package com.ironlog.app.data

import androidx.room.withTransaction
import com.ironlog.app.core.monthKey
import com.ironlog.app.core.toIso
import com.ironlog.app.core.toLocalDateOrNull
import com.ironlog.app.data.local.BodyPartTotal
import com.ironlog.app.data.local.CustomExerciseEntity
import com.ironlog.app.data.local.DayMarkEntity
import com.ironlog.app.data.local.IronLogDatabase
import com.ironlog.app.data.local.MonthSummary
import com.ironlog.app.data.local.SetEntryEntity
import com.ironlog.app.data.local.TemplateEntity
import com.ironlog.app.data.local.TemplateExerciseEntity
import com.ironlog.app.data.local.TemplateWithExercises
import com.ironlog.app.data.local.WorkoutEntity
import com.ironlog.app.data.local.WorkoutExerciseEntity
import com.ironlog.app.data.local.WorkoutSummary
import com.ironlog.app.data.local.WorkoutWithExercises
import com.ironlog.app.data.model.BodyPart
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.Exercise
import com.ironlog.app.data.model.ExerciseCatalog
import com.ironlog.app.domain.ClaudeExport
import com.ironlog.app.domain.DayMark
import com.ironlog.app.domain.DayMarkKind
import com.ironlog.app.domain.ExercisePr
import com.ironlog.app.domain.LoggedSet
import com.ironlog.app.domain.ProgressiveOverload
import com.ironlog.app.domain.Suggestion
import com.ironlog.app.domain.SuggestionKind
import com.ironlog.app.domain.computePersonalRecords
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

class WorkoutRepository(private val db: IronLogDatabase) {

    private val dao = db.workoutDao()

    /**
     * Every keystroke in a set row launches its own save. Without this lock those
     * saves could reach the database out of order (typing "60" might be stored as
     * "6"), which is what made volume totals drift from what was on screen. The
     * lock is fair, so saves land in the order they were typed.
     */
    private val setWrites = Mutex()

    // ------------------------------------------------------------------ reads

    val allDates: Flow<List<LocalDate>> =
        dao.observeAllDates().map { list -> list.mapNotNull { it.toLocalDateOrNull() } }

    /** Every travel / rest mark, newest first. */
    val dayMarks: Flow<List<DayMark>> =
        dao.observeDayMarks().map { rows -> rows.mapNotNull { it.toDomain() } }

    fun observeDayMarksInMonth(yearMonth: String): Flow<List<DayMark>> =
        dao.observeDayMarksInMonth(yearMonth).map { rows -> rows.mapNotNull { it.toDomain() } }

    val monthSummaries: Flow<List<MonthSummary>> = dao.observeMonthSummaries()

    val bodyPartTotals: Flow<List<BodyPartTotal>> = dao.observeBodyPartTotals()

    val workoutCount: Flow<Int> = dao.observeWorkoutCount()

    val setCount: Flow<Int> = dao.observeSetCount()

    val totalVolume: Flow<Double> = dao.observeTotalVolume()

    val totalWeight: Flow<Double> = dao.observeTotalWeight()

    /** Built-in catalogue plus anything the user has added, as one searchable list. */
    val exerciseLibrary: Flow<List<Exercise>> =
        dao.observeCustomExercises().map { custom ->
            ExerciseCatalog.all + custom.map { it.toExercise() }
        }

    val templates: Flow<List<TemplateWithExercises>> = dao.observeTemplates()

    suspend fun findTemplate(id: Long): TemplateWithExercises? = dao.findTemplate(id)

    fun observeWorkout(date: LocalDate): Flow<WorkoutWithExercises?> =
        dao.observeWorkoutByDate(date.toIso())

    fun observeWorkout(id: Long): Flow<WorkoutWithExercises?> = dao.observeWorkoutById(id)

    /** Exercise key -> heaviest kg logged before [date]; that day's sets beat it for a PR. */
    fun observeBestsBefore(date: LocalDate): Flow<Map<String, Double>> =
        dao.observeBestsBefore(date.toIso()).map { rows ->
            rows.associate { it.exerciseKey to it.bestKg }
        }

    /** Every exercise ever lifted with its heaviest set and PR timeline, best first by name. */
    val personalRecords: Flow<List<ExercisePr>> =
        dao.observeSetLog().map { computePersonalRecords(it) }

    /**
     * Overload suggestion for one exercise today, built from its last two sessions
     * before [date]. Null when it has never been logged before.
     */
    suspend fun suggestionFor(
        exerciseKey: String,
        equipment: String,
        isCardio: Boolean,
        date: LocalDate
    ): Suggestion? {
        val rows = dao.recentSetsFor(exerciseKey, date.toIso())
        if (rows.isEmpty()) return null
        val sessions = rows.groupBy { it.date }.entries
            .sortedByDescending { it.key }
            .map { (_, sets) ->
                sets.sortedBy { it.setNumber }.map { LoggedSet(it.weightKg, it.reps, it.durationMin) }
            }
        return ProgressiveOverload.suggest(Equipment.fromName(equipment), isCardio, sessions)
    }

    /**
     * Writes a suggestion into the exercise's set rows, adding rows when it needs more
     * (a suggestion always covers at least [ProgressiveOverload.MIN_SETS] sets). Rows it
     * overwrites are re-inserted under a new id: the editor seeds each row's text field
     * once per id, so an in-place update would change the database but not the screen.
     */
    suspend fun applySuggestion(workoutExerciseId: Long, suggestion: Suggestion) = setWrites.withLock {
        db.withTransaction {
            val existing = dao.setsFor(workoutExerciseId)
            suggestion.sets.forEachIndexed { index, planned ->
                val row = existing.getOrNull(index)
                if (row != null) {
                    val updated = if (suggestion.kind == SuggestionKind.CARDIO) {
                        row.copy(durationMin = planned.durationMin ?: row.durationMin)
                    } else {
                        row.copy(
                            weightKg = planned.weightKg ?: row.weightKg,
                            reps = planned.reps ?: row.reps
                        )
                    }
                    dao.deleteSetById(row.id)
                    dao.insertSet(updated.copy(id = 0))
                } else {
                    dao.insertSet(
                        SetEntryEntity(
                            workoutExerciseId = workoutExerciseId,
                            setNumber = index + 1,
                            weightKg = planned.weightKg,
                            reps = planned.reps,
                            durationMin = planned.durationMin
                        )
                    )
                }
            }
        }
    }

    fun observeWorkoutsInMonth(yearMonth: String): Flow<List<WorkoutSummary>> =
        dao.observeWorkoutsInMonth(yearMonth)

    /**
     * Markdown export of every workout between [from] and [to] inclusive, ready to
     * paste into a Claude chat. A null [from] means from the very first workout.
     * Returns null when the range holds no workouts, so there is nothing to share.
     */
    suspend fun exportForClaude(
        from: LocalDate?,
        to: LocalDate,
        title: String,
        prompt: String? = ClaudeExport.DEFAULT_PROMPT
    ): String? {
        val start = from?.toIso() ?: dao.firstWorkoutDate() ?: return null
        val workouts = dao.workoutsBetween(start, to.toIso())
        if (workouts.isEmpty()) return null
        val templateNames = dao.allTemplates().associate { it.id to it.name }
        return ClaudeExport.format(workouts, title, templateNames, prompt)
    }

    /** Everything, for the laptop hub's sync. */
    suspend fun allWorkouts(): List<WorkoutWithExercises> = dao.workoutsBetween("0000-01-01", "9999-12-31")

    suspend fun allTemplatesWithExercises(): List<TemplateWithExercises> = dao.allTemplatesWithExercises()

    // ----------------------------------------------------------------- writes

    /** Flags [date] as travel or rest, or clears the flag when [kind] is null. */
    suspend fun setDayMark(date: LocalDate, kind: DayMarkKind?) {
        if (kind == null) dao.deleteDayMark(date.toIso())
        else dao.upsertDayMark(DayMarkEntity(date = date.toIso(), kind = kind.name))
    }

    /**
     * Persists a new exercise order for [date]. [orderedIds] are workout-exercise ids in the
     * wanted order; ids that don't belong to the day are ignored.
     */
    suspend fun reorderExercises(date: LocalDate, orderedIds: List<Long>) {
        db.withTransaction {
            val workout = dao.findByDate(date.toIso()) ?: return@withTransaction
            val valid = dao.exerciseIdsIn(workout.id).toHashSet()
            orderedIds.filter { it in valid }.forEachIndexed { index, id ->
                dao.updateExercisePosition(id, index)
            }
            dao.touchWorkout(workout.id, System.currentTimeMillis())
        }
    }

    /** Returns the workout row for [date], creating it the first time it is needed. */
    private suspend fun ensureWorkout(date: LocalDate): Long {
        dao.findByDate(date.toIso())?.let { return it.id }
        return dao.insertWorkout(
            WorkoutEntity(date = date.toIso(), yearMonth = date.monthKey())
        )
    }

    /**
     * Appends exercises to a day, skipping ones already present so tapping an
     * exercise twice in the picker can never produce a duplicate row.
     */
    suspend fun addExercises(date: LocalDate, keys: List<String>) {
        if (keys.isEmpty()) return
        val byKey = libraryByKey()

        db.withTransaction {
            val workoutId = ensureWorkout(date)
            val existing = dao.exerciseKeysIn(workoutId).toHashSet()
            var position = dao.maxExercisePosition(workoutId)

            for (key in keys) {
                if (!existing.add(key)) continue
                val exercise = byKey[key] ?: continue
                position++
                val weId = dao.insertWorkoutExercise(
                    WorkoutExerciseEntity(
                        workoutId = workoutId,
                        exerciseKey = exercise.key,
                        exerciseName = exercise.name,
                        bodyPart = exercise.bodyPart.name,
                        equipment = exercise.equipment.name,
                        isCardio = exercise.isCardio,
                        position = position
                    )
                )
                // Start every exercise with one blank row so there is something to type into.
                dao.insertSet(SetEntryEntity(workoutExerciseId = weId, setNumber = 1))
            }
            dao.touchWorkout(workoutId, System.currentTimeMillis())
        }
    }

    private suspend fun libraryByKey(): Map<String, Exercise> =
        (ExerciseCatalog.all + dao.allCustomExercises().map { it.toExercise() })
            .associateBy { it.key }

    /** Adds a set, carrying the previous set's numbers forward as a starting point. */
    suspend fun addSet(workoutExerciseId: Long) = setWrites.withLock {
        db.withTransaction {
            val existing = dao.setsFor(workoutExerciseId)
            val last = existing.lastOrNull()
            dao.insertSet(
                SetEntryEntity(
                    workoutExerciseId = workoutExerciseId,
                    setNumber = existing.size + 1,
                    weightKg = last?.weightKg,
                    reps = last?.reps,
                    durationMin = last?.durationMin,
                    distanceKm = last?.distanceKm
                )
            )
        }
    }

    suspend fun setWeight(setId: Long, weightKg: Double?) =
        setWrites.withLock { dao.updateSetWeight(setId, weightKg) }

    suspend fun setReps(setId: Long, reps: Int?) =
        setWrites.withLock { dao.updateSetReps(setId, reps) }

    suspend fun setDuration(setId: Long, minutes: Int?) =
        setWrites.withLock { dao.updateSetDuration(setId, minutes) }

    suspend fun setDistance(setId: Long, km: Double?) =
        setWrites.withLock { dao.updateSetDistance(setId, km) }

    /** Deletes a set and closes the gap so numbering stays 1, 2, 3... */
    suspend fun deleteSet(setId: Long) = setWrites.withLock {
        db.withTransaction {
            val target = dao.findSet(setId) ?: return@withTransaction
            dao.deleteSetById(setId)
            dao.setsFor(target.workoutExerciseId).forEachIndexed { index, entry ->
                val wanted = index + 1
                if (entry.setNumber != wanted) dao.updateSet(entry.copy(setNumber = wanted))
            }
        }
    }

    suspend fun deleteExercise(workoutExerciseId: Long) {
        db.withTransaction {
            val workoutId = dao.workoutIdForExercise(workoutExerciseId)
            dao.deleteWorkoutExerciseById(workoutExerciseId)
            if (workoutId != null) pruneIfEmpty(workoutId)
        }
    }

    suspend fun deleteWorkout(workoutId: Long) = dao.deleteWorkoutById(workoutId)

    suspend fun setNote(date: LocalDate, note: String) {
        db.withTransaction {
            if (note.isBlank() && dao.findByDate(date.toIso()) == null) return@withTransaction
            val workoutId = ensureWorkout(date)
            dao.updateNote(workoutId, note, System.currentTimeMillis())
            pruneIfEmpty(workoutId)
        }
    }

    /**
     * A day with no exercises and no note is not a workout — drop it so it never
     * pads the streak or clutters the month folder.
     */
    private suspend fun pruneIfEmpty(workoutId: Long) {
        if (dao.exerciseCountIn(workoutId) > 0) return
        val workout = dao.findById(workoutId) ?: return
        if (workout.note.isBlank()) dao.deleteWorkoutById(workoutId)
    }

    // -------------------------------------------------------------- templates

    /**
     * Fills [date] from a template. If the template was used before, the most recent
     * such session is copied as it was (same exercises, sets, kg and reps) so last
     * time's numbers are right there to edit. Template exercises that weren't in that
     * session, or all of them the first time, start with one blank set.
     */
    suspend fun startFromTemplate(date: LocalDate, templateId: Long) {
        val template = dao.findTemplate(templateId) ?: return
        setWrites.withLock {
            db.withTransaction {
                val previous = dao.lastWorkoutForTemplate(templateId, date.toIso())
                val workoutId = ensureWorkout(date)
                dao.setWorkoutTemplate(workoutId, templateId, System.currentTimeMillis())

                val existing = dao.exerciseKeysIn(workoutId).toHashSet()
                var position = dao.maxExercisePosition(workoutId)

                previous?.exercises.orEmpty().sortedBy { it.exercise.position }.forEach { past ->
                    if (!existing.add(past.exercise.exerciseKey)) return@forEach
                    position++
                    val weId = dao.insertWorkoutExercise(
                        past.exercise.copy(id = 0, workoutId = workoutId, position = position)
                    )
                    val sets = past.sets.sortedBy { it.setNumber }
                    if (sets.isEmpty()) {
                        dao.insertSet(SetEntryEntity(workoutExerciseId = weId, setNumber = 1))
                    }
                    sets.forEachIndexed { index, set ->
                        dao.insertSet(set.copy(id = 0, workoutExerciseId = weId, setNumber = index + 1))
                    }
                }

                template.orderedExercises.forEach { planned ->
                    if (!existing.add(planned.exerciseKey)) return@forEach
                    position++
                    val weId = dao.insertWorkoutExercise(
                        WorkoutExerciseEntity(
                            workoutId = workoutId,
                            exerciseKey = planned.exerciseKey,
                            exerciseName = planned.exerciseName,
                            bodyPart = planned.bodyPart,
                            equipment = planned.equipment,
                            isCardio = planned.isCardio,
                            position = position
                        )
                    )
                    dao.insertSet(SetEntryEntity(workoutExerciseId = weId, setNumber = 1))
                }
            }
        }
    }

    /**
     * Creates a template (when [id] is null) or replaces an existing one's name and
     * exercise list. Returns the template id, or null if the name is blank.
     */
    suspend fun saveTemplate(id: Long?, name: String, keys: List<String>): Long? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        val byKey = libraryByKey()
        return db.withTransaction {
            val templateId = if (id == null) {
                dao.insertTemplate(TemplateEntity(name = clean))
            } else {
                dao.renameTemplate(id, clean)
                dao.deleteTemplateExercises(id)
                id
            }
            keys.distinct().mapNotNull { byKey[it] }.forEachIndexed { index, exercise ->
                dao.insertTemplateExercise(
                    TemplateExerciseEntity(
                        templateId = templateId,
                        exerciseKey = exercise.key,
                        exerciseName = exercise.name,
                        bodyPart = exercise.bodyPart.name,
                        equipment = exercise.equipment.name,
                        isCardio = exercise.isCardio,
                        position = index
                    )
                )
            }
            templateId
        }
    }

    /**
     * Turns the session on [date] into a new template and links the session to it,
     * so the next time that template is started these exact numbers are pre-filled.
     */
    suspend fun saveWorkoutAsTemplate(date: LocalDate, name: String): Long? {
        val workout = dao.findByDate(date.toIso()) ?: return null
        val keys = dao.exerciseKeysOrdered(workout.id)
        val templateId = saveTemplate(null, name, keys) ?: return null
        dao.setWorkoutTemplate(workout.id, templateId, System.currentTimeMillis())
        return templateId
    }

    suspend fun deleteTemplate(id: Long) = dao.deleteTemplate(id)

    // -------------------------------------------------------- custom exercises

    suspend fun addCustomExercise(
        name: String,
        bodyPart: BodyPart,
        equipment: Equipment
    ): String? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        val key = ExerciseCatalog.buildKey(bodyPart, clean)
        if (ExerciseCatalog.find(key) != null) return key
        dao.insertCustomExercise(
            CustomExerciseEntity(
                exerciseKey = key,
                name = clean,
                bodyPart = bodyPart.name,
                equipment = equipment.name,
                isCardio = bodyPart == BodyPart.CARDIO
            )
        )
        return key
    }
}

private fun DayMarkEntity.toDomain(): DayMark? {
    val day = date.toLocalDateOrNull() ?: return null
    val markKind = DayMarkKind.entries.firstOrNull { it.name == kind } ?: return null
    return DayMark(day, markKind)
}

private fun CustomExerciseEntity.toExercise(): Exercise = Exercise(
    key = exerciseKey,
    name = name,
    bodyPart = BodyPart.fromName(bodyPart) ?: BodyPart.CHEST,
    equipment = Equipment.fromName(equipment),
    isCardio = isCardio
)
