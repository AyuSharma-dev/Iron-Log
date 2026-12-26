package com.ironlog.app.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/**
 * One row per training day. The day is the container, which is what lets a single
 * date hold several body parts at once.
 */
@Entity(
    tableName = "workouts",
    indices = [
        Index(value = ["date"], unique = true),
        Index(value = ["yearMonth"]),
        Index(value = ["templateId"])
    ]
)
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** ISO date, "2026-09-04". */
    val date: String,
    /** "2026-09" — the month folder this workout files into. */
    val yearMonth: String,
    val note: String = "",
    /**
     * The template this session was started from, if any. Deliberately not a foreign
     * key: deleting a template must never touch the history logged with it.
     */
    val templateId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * A day flagged as "travel" or "rest" instead of (or alongside) a workout. Travel keeps
 * the streak alive; rest is only a label. One row per date.
 */
@Entity(tableName = "day_marks")
data class DayMarkEntity(
    /** ISO date, "2026-09-04". */
    @PrimaryKey val date: String,
    /** [com.ironlog.app.domain.DayMarkKind] name. */
    val kind: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * An exercise as performed inside one workout. Name / body part / equipment are
 * denormalised on purpose: history stays readable even if the catalogue changes.
 */
@Entity(
    tableName = "workout_exercises",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["workoutId"])]
)
data class WorkoutExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val exerciseKey: String,
    val exerciseName: String,
    val bodyPart: String,
    val equipment: String,
    val isCardio: Boolean = false,
    val position: Int = 0
)

/** A single logged row: set + weight + reps, or duration + distance for cardio. */
@Entity(
    tableName = "set_entries",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutExerciseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["workoutExerciseId"])]
)
data class SetEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutExerciseId: Long,
    val setNumber: Int,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val durationMin: Int? = null,
    val distanceKm: Double? = null
)

/** Movements the user added themselves, surfaced alongside the built-in catalogue. */
@Entity(
    tableName = "custom_exercises",
    indices = [Index(value = ["exerciseKey"], unique = true)]
)
data class CustomExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val exerciseKey: String,
    val name: String,
    val bodyPart: String,
    val equipment: String,
    val isCardio: Boolean = false
)

/** A predefined workout ("Push day", "Legs A") the user can start a session from. */
@Entity(tableName = "workout_templates")
data class TemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

/** One planned exercise inside a template. Denormalised like [WorkoutExerciseEntity]. */
@Entity(
    tableName = "template_exercises",
    foreignKeys = [
        ForeignKey(
            entity = TemplateEntity::class,
            parentColumns = ["id"],
            childColumns = ["templateId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["templateId"])]
)
data class TemplateExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val templateId: Long,
    val exerciseKey: String,
    val exerciseName: String,
    val bodyPart: String,
    val equipment: String,
    val isCardio: Boolean = false,
    val position: Int = 0
)

// ---------------------------------------------------------------------------
// Read models
// ---------------------------------------------------------------------------

data class WorkoutExerciseWithSets(
    @Embedded val exercise: WorkoutExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "workoutExerciseId")
    val sets: List<SetEntryEntity>
)

data class WorkoutWithExercises(
    @Embedded val workout: WorkoutEntity,
    @Relation(
        entity = WorkoutExerciseEntity::class,
        parentColumn = "id",
        entityColumn = "workoutId"
    )
    val exercises: List<WorkoutExerciseWithSets>
)

data class TemplateWithExercises(
    @Embedded val template: TemplateEntity,
    @Relation(parentColumn = "id", entityColumn = "templateId")
    val exercises: List<TemplateExerciseEntity>
) {
    val orderedExercises: List<TemplateExerciseEntity> get() = exercises.sortedBy { it.position }
}

/** Aggregate for a month folder card. */
data class MonthSummary(
    val yearMonth: String,
    val workoutCount: Int,
    val exerciseCount: Int,
    /** kg of every set added up — the headline "total weight". */
    val totalWeight: Double,
    /** kg x reps, summed — training volume. */
    val volume: Double
)

/** Aggregate for one workout row inside a month. */
data class WorkoutSummary(
    val id: Long,
    val date: String,
    val note: String,
    val exerciseCount: Int,
    val setCount: Int,
    val totalWeight: Double,
    val volume: Double,
    /** Comma-separated body part names, e.g. "CHEST,TRICEPS". */
    val bodyParts: String
)

/** Aggregate for the progress screen. */
data class BodyPartTotal(
    val bodyPart: String,
    val sessions: Int,
    val setCount: Int,
    val totalWeight: Double,
    val volume: Double
)

/** Heaviest weight ever logged for one exercise, for spotting personal bests. */
data class ExerciseBest(
    val exerciseKey: String,
    val bestKg: Double
)

/** One past set of a single exercise with the day it was logged; feeds overload suggestions. */
data class PastSetRow(
    val date: String,
    val setNumber: Int,
    val weightKg: Double?,
    val reps: Int?,
    val durationMin: Int?
)

/** Every weighted set ever logged, flattened with its exercise and date; feeds the PRs page. */
data class SetLogRow(
    val exerciseKey: String,
    val exerciseName: String,
    val bodyPart: String,
    val date: String,
    val weightKg: Double,
    val reps: Int?
)
