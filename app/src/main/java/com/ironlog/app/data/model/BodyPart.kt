package com.ironlog.app.data.model

import androidx.compose.ui.graphics.Color

/**
 * The muscle groups a session can target. Each one owns an accent colour that is
 * used consistently everywhere it appears: chips, icons, section headers, charts.
 */
enum class BodyPart(val label: String, private val accentArgb: Long) {
    CHEST("Chest", 0xFFFF6B6B),
    SHOULDERS("Shoulders", 0xFFFFA94D),
    BACK("Back", 0xFF4DABF7),
    LEGS("Legs", 0xFF9775FA),
    BICEPS("Biceps", 0xFF22B8CF),
    TRICEPS("Triceps", 0xFFFFD43B),
    ABS("Abs", 0xFFF783AC),
    CARDIO("Cardio", 0xFF51CF66);

    val accent: Color get() = Color(accentArgb)

    companion object {
        fun fromName(value: String?): BodyPart? =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
    }
}

/** How an exercise is loaded — drives the icon shown next to it. */
enum class Equipment(val label: String) {
    BARBELL("Barbell"),
    DUMBBELL("Dumbbell"),
    MACHINE("Machine"),
    CABLE("Cable"),
    BODYWEIGHT("Bodyweight"),
    CARDIO("Cardio");

    companion object {
        fun fromName(value: String?): Equipment =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: BODYWEIGHT
    }
}
