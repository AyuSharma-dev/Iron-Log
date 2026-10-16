package com.ironlog.app.data.model

/**
 * A movement you can log. [key] is stable and is what gets written into a workout,
 * so renaming a label later never orphans historical data.
 *
 * Cardio movements are logged as duration + distance instead of weight + reps.
 */
data class Exercise(
    val key: String,
    val name: String,
    val bodyPart: BodyPart,
    val equipment: Equipment,
    val isCardio: Boolean = false
)

object ExerciseCatalog {

    private fun ex(
        name: String,
        bodyPart: BodyPart,
        equipment: Equipment,
        isCardio: Boolean = false
    ): Exercise = Exercise(
        key = buildKey(bodyPart, name),
        name = name,
        bodyPart = bodyPart,
        equipment = equipment,
        isCardio = isCardio
    )

    fun buildKey(bodyPart: BodyPart, name: String): String {
        val slug = name.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
        return "${bodyPart.name.lowercase()}:$slug"
    }

    val all: List<Exercise> = listOf(
        // ---------------- Chest ----------------
        ex("Barbell Bench Press", BodyPart.CHEST, Equipment.BARBELL),
        ex("Incline Barbell Bench Press", BodyPart.CHEST, Equipment.BARBELL),
        ex("Decline Barbell Bench Press", BodyPart.CHEST, Equipment.BARBELL),
        ex("Dumbbell Bench Press", BodyPart.CHEST, Equipment.DUMBBELL),
        ex("Incline Dumbbell Press", BodyPart.CHEST, Equipment.DUMBBELL),
        ex("Dumbbell Fly", BodyPart.CHEST, Equipment.DUMBBELL),
        ex("Incline Dumbbell Fly", BodyPart.CHEST, Equipment.DUMBBELL),
        ex("Machine Chest Press", BodyPart.CHEST, Equipment.MACHINE),
        ex("Pec Deck Fly", BodyPart.CHEST, Equipment.MACHINE),
        ex("Cable Crossover", BodyPart.CHEST, Equipment.CABLE),
        ex("Low Cable Fly", BodyPart.CHEST, Equipment.CABLE),
        ex("Push-Up", BodyPart.CHEST, Equipment.BODYWEIGHT),
        ex("Chest Dip", BodyPart.CHEST, Equipment.BODYWEIGHT),

        // ---------------- Shoulders ----------------
        ex("Overhead Barbell Press", BodyPart.SHOULDERS, Equipment.BARBELL),
        ex("Seated Dumbbell Shoulder Press", BodyPart.SHOULDERS, Equipment.DUMBBELL),
        ex("Arnold Press", BodyPart.SHOULDERS, Equipment.DUMBBELL),
        ex("Lateral Raise", BodyPart.SHOULDERS, Equipment.DUMBBELL),
        ex("Front Raise", BodyPart.SHOULDERS, Equipment.DUMBBELL),
        ex("Rear Delt Fly", BodyPart.SHOULDERS, Equipment.DUMBBELL),
        ex("Cable Lateral Raise", BodyPart.SHOULDERS, Equipment.CABLE),
        ex("Face Pull", BodyPart.SHOULDERS, Equipment.CABLE),
        ex("Upright Row", BodyPart.SHOULDERS, Equipment.BARBELL),
        ex("Machine Shoulder Press", BodyPart.SHOULDERS, Equipment.MACHINE),
        ex("Reverse Pec Deck", BodyPart.SHOULDERS, Equipment.MACHINE),
        ex("Barbell Shrug", BodyPart.SHOULDERS, Equipment.BARBELL),

        // ---------------- Back ----------------
        ex("Deadlift", BodyPart.BACK, Equipment.BARBELL),
        ex("Barbell Bent-Over Row", BodyPart.BACK, Equipment.BARBELL),
        ex("Pendlay Row", BodyPart.BACK, Equipment.BARBELL),
        ex("T-Bar Row", BodyPart.BACK, Equipment.BARBELL),
        ex("One-Arm Dumbbell Row", BodyPart.BACK, Equipment.DUMBBELL),
        ex("Lat Pulldown", BodyPart.BACK, Equipment.CABLE),
        ex("Close-Grip Pulldown", BodyPart.BACK, Equipment.CABLE),
        ex("Seated Cable Row", BodyPart.BACK, Equipment.CABLE),
        ex("Straight-Arm Pulldown", BodyPart.BACK, Equipment.CABLE),
        ex("Pull-Up", BodyPart.BACK, Equipment.BODYWEIGHT),
        ex("Chin-Up", BodyPart.BACK, Equipment.BODYWEIGHT),
        ex("Machine Row", BodyPart.BACK, Equipment.MACHINE),
        ex("Back Extension", BodyPart.BACK, Equipment.BODYWEIGHT),

        // ---------------- Legs ----------------
        ex("Barbell Back Squat", BodyPart.LEGS, Equipment.BARBELL),
        ex("Front Squat", BodyPart.LEGS, Equipment.BARBELL),
        ex("Romanian Deadlift", BodyPart.LEGS, Equipment.BARBELL),
        ex("Hip Thrust", BodyPart.LEGS, Equipment.BARBELL),
        ex("Leg Press", BodyPart.LEGS, Equipment.MACHINE),
        ex("Hack Squat", BodyPart.LEGS, Equipment.MACHINE),
        ex("Leg Extension", BodyPart.LEGS, Equipment.MACHINE),
        ex("Lying Leg Curl", BodyPart.LEGS, Equipment.MACHINE),
        ex("Seated Leg Curl", BodyPart.LEGS, Equipment.MACHINE),
        ex("Walking Lunge", BodyPart.LEGS, Equipment.DUMBBELL),
        ex("Bulgarian Split Squat", BodyPart.LEGS, Equipment.DUMBBELL),
        ex("Goblet Squat", BodyPart.LEGS, Equipment.DUMBBELL),
        ex("Standing Calf Raise", BodyPart.LEGS, Equipment.MACHINE),
        ex("Seated Calf Raise", BodyPart.LEGS, Equipment.MACHINE),

        // ---------------- Biceps ----------------
        ex("Barbell Curl", BodyPart.BICEPS, Equipment.BARBELL),
        ex("EZ-Bar Curl", BodyPart.BICEPS, Equipment.BARBELL),
        ex("Dumbbell Curl", BodyPart.BICEPS, Equipment.DUMBBELL),
        ex("Alternating Dumbbell Curl", BodyPart.BICEPS, Equipment.DUMBBELL),
        ex("Hammer Curl", BodyPart.BICEPS, Equipment.DUMBBELL),
        ex("Incline Dumbbell Curl", BodyPart.BICEPS, Equipment.DUMBBELL),
        ex("Concentration Curl", BodyPart.BICEPS, Equipment.DUMBBELL),
        ex("Spider Curl", BodyPart.BICEPS, Equipment.DUMBBELL),
        ex("Preacher Curl", BodyPart.BICEPS, Equipment.MACHINE),
        ex("Cable Curl", BodyPart.BICEPS, Equipment.CABLE),
        ex("Rope Hammer Curl", BodyPart.BICEPS, Equipment.CABLE),

        // ---------------- Triceps ----------------
        ex("Close-Grip Bench Press", BodyPart.TRICEPS, Equipment.BARBELL),
        ex("Skull Crusher", BodyPart.TRICEPS, Equipment.BARBELL),
        ex("Overhead Dumbbell Extension", BodyPart.TRICEPS, Equipment.DUMBBELL),
        ex("Dumbbell Kickback", BodyPart.TRICEPS, Equipment.DUMBBELL),
        ex("Triceps Pushdown", BodyPart.TRICEPS, Equipment.CABLE),
        ex("Rope Pushdown", BodyPart.TRICEPS, Equipment.CABLE),
        ex("Overhead Cable Extension", BodyPart.TRICEPS, Equipment.CABLE),
        ex("Triceps Dip", BodyPart.TRICEPS, Equipment.BODYWEIGHT),
        ex("Bench Dip", BodyPart.TRICEPS, Equipment.BODYWEIGHT),
        ex("Diamond Push-Up", BodyPart.TRICEPS, Equipment.BODYWEIGHT),
        ex("Machine Triceps Extension", BodyPart.TRICEPS, Equipment.MACHINE),

        // ---------------- Abs ----------------
        ex("Crunch", BodyPart.ABS, Equipment.BODYWEIGHT),
        ex("Hanging Leg Raise", BodyPart.ABS, Equipment.BODYWEIGHT),
        ex("Lying Leg Raise", BodyPart.ABS, Equipment.BODYWEIGHT),
        ex("Cable Crunch", BodyPart.ABS, Equipment.CABLE),
        ex("Plank", BodyPart.ABS, Equipment.BODYWEIGHT),
        ex("Russian Twist", BodyPart.ABS, Equipment.DUMBBELL),
        ex("Ab Wheel Rollout", BodyPart.ABS, Equipment.BODYWEIGHT),
        ex("Bicycle Crunch", BodyPart.ABS, Equipment.BODYWEIGHT),
        ex("Mountain Climber", BodyPart.ABS, Equipment.BODYWEIGHT),
        ex("Decline Sit-Up", BodyPart.ABS, Equipment.BODYWEIGHT),

        // ---------------- Cardio ----------------
        ex("Treadmill Run", BodyPart.CARDIO, Equipment.CARDIO, isCardio = true),
        ex("Incline Treadmill Walk", BodyPart.CARDIO, Equipment.CARDIO, isCardio = true),
        ex("Outdoor Run", BodyPart.CARDIO, Equipment.CARDIO, isCardio = true),
        ex("Stationary Cycling", BodyPart.CARDIO, Equipment.CARDIO, isCardio = true),
        ex("Elliptical", BodyPart.CARDIO, Equipment.CARDIO, isCardio = true),
        ex("Rowing Machine", BodyPart.CARDIO, Equipment.CARDIO, isCardio = true),
        ex("Stair Climber", BodyPart.CARDIO, Equipment.CARDIO, isCardio = true),
        ex("Jump Rope", BodyPart.CARDIO, Equipment.CARDIO, isCardio = true),
        ex("Swimming", BodyPart.CARDIO, Equipment.CARDIO, isCardio = true),
        ex("HIIT Circuit", BodyPart.CARDIO, Equipment.CARDIO, isCardio = true)
    )

    private val byKey: Map<String, Exercise> = all.associateBy { it.key }

    fun find(key: String): Exercise? = byKey[key]

    fun forBodyPart(bodyPart: BodyPart): List<Exercise> = all.filter { it.bodyPart == bodyPart }
}
