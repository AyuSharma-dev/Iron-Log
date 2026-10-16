package com.ironlog.app.domain

import com.ironlog.app.data.local.WorkoutExerciseWithSets

/**
 * Total weight: the kg of every set added up, e.g. 30 + 50 + 70 = 150 kg.
 * This is the headline number. Mirrors `SUM(weightKg)` in the DAO summaries.
 */
fun List<WorkoutExerciseWithSets>.totalWeight(): Double =
    sumOf { we -> we.sets.sumOf { it.weightKg ?: 0.0 } }

/**
 * Volume: kg x reps for every set, e.g. 30 kg x 15 reps = 450 kg. Useful for
 * tracking progress, shown as the secondary number. Mirrors `SUM(weightKg * reps)`.
 */
fun List<WorkoutExerciseWithSets>.volume(): Double =
    sumOf { we -> we.sets.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) } }
