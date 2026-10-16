package com.ironlog.app.core

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RequiresApi

/**
 * The app's few signature vibrations. On Android 16 hardware that supports it they
 * are drawn as envelope effects (intensity and sharpness shaped over time), which is
 * what makes a swell feel like a swell. Older phones fall back to haptic primitives,
 * then to plain predefined effects, so every device gets something sensible.
 *
 * Newer effect constants are compile-time ints, so naming them is safe on old
 * phones; each is only played after the matching version / capability check.
 */
@SuppressLint("InlinedApi")
object Haptics {

    /** A set row was added: one crisp tick. */
    fun setAdded(context: Context) = context.play(Usage.TOUCH) {
        envelope(initialSharpness = 0.9f, 0.6f to 30L, 0f to 30L)
            ?: primitives(VibrationEffect.Composition.PRIMITIVE_CLICK to 0.7f)
            ?: predefined(VibrationEffect.EFFECT_CLICK)
    }

    /** The last few seconds of a rest: a light, sharp tick per second. */
    fun restCountdown(context: Context) = context.play(Usage.ALARM) {
        envelope(initialSharpness = 1f, 0.35f to 20L, 0f to 20L)
            ?: primitives(VibrationEffect.Composition.PRIMITIVE_TICK to 0.6f)
            ?: predefined(VibrationEffect.EFFECT_TICK)
    }

    /** Rest is over: two rising swells, like a hand on the shoulder. */
    fun restOver(context: Context) = context.play(Usage.ALARM) {
        envelope(
            initialSharpness = 0.2f,
            0.8f to 260L, 0f to 90L,
            0f to 110L,
            1f to 300L, 0f to 120L
        ) ?: primitives(
            VibrationEffect.Composition.PRIMITIVE_SLOW_RISE to 0.8f,
            VibrationEffect.Composition.PRIMITIVE_QUICK_FALL to 0.8f,
            VibrationEffect.Composition.PRIMITIVE_SLOW_RISE to 1f,
            VibrationEffect.Composition.PRIMITIVE_QUICK_FALL to 1f
        ) ?: VibrationEffect.createWaveform(longArrayOf(0, 300, 120, 400), -1)
    }

    /** A new heaviest weight for an exercise: a deep thump that brightens as it fades. */
    fun personalBest(context: Context) = context.play(Usage.TOUCH) {
        envelope(
            initialSharpness = 0.1f,
            1f to 60L,
            0.7f to 180L,
            0f to 260L
        ) ?: primitives(
            VibrationEffect.Composition.PRIMITIVE_THUD to 1f,
            VibrationEffect.Composition.PRIMITIVE_SPIN to 0.6f
        ) ?: predefined(VibrationEffect.EFFECT_HEAVY_CLICK)
    }

    private enum class Usage { TOUCH, ALARM }

    private fun Context.play(usage: Usage, build: Vibrator.() -> VibrationEffect?) {
        val vibrator = vibrator() ?: return
        if (!vibrator.hasVibrator()) return
        val effect = runCatching { vibrator.build() }.getOrNull() ?: return
        if (Build.VERSION.SDK_INT >= 33) {
            // Touch vibrations follow the user's touch-feedback setting; alarm-class
            // ones still reach the phone while the app is in the background.
            vibrator.vibrate(
                effect,
                VibrationAttributes.createForUsage(
                    if (usage == Usage.TOUCH) VibrationAttributes.USAGE_TOUCH
                    else VibrationAttributes.USAGE_ALARM
                )
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(
                effect,
                AudioAttributes.Builder()
                    .setUsage(
                        if (usage == Usage.TOUCH) AudioAttributes.USAGE_ASSISTANCE_SONIFICATION
                        else AudioAttributes.USAGE_ALARM
                    )
                    .build()
            )
        }
    }

    private fun Context.vibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }

    /**
     * Android 16 envelope: each point is (intensity, milliseconds to ramp to it).
     * Null when the phone cannot play envelopes or this shape exceeds its limits.
     */
    private fun Vibrator.envelope(
        initialSharpness: Float,
        vararg points: Pair<Float, Long>
    ): VibrationEffect? {
        if (Build.VERSION.SDK_INT < 36 || !areEnvelopeEffectsSupported()) return null
        return buildEnvelope(initialSharpness, points)
    }

    @RequiresApi(36)
    private fun Vibrator.buildEnvelope(
        initialSharpness: Float,
        points: Array<out Pair<Float, Long>>
    ): VibrationEffect? {
        val info = envelopeEffectInfo
        val minStep = info.minControlPointDurationMillis
        val maxStep = info.maxControlPointDurationMillis
        if (maxStep < minStep) return null
        val steps = points.map { (intensity, ms) -> intensity to ms.coerceIn(minStep, maxStep) }
        if (steps.size > info.maxSize || steps.sumOf { it.second } > info.maxDurationMillis) return null
        val builder = VibrationEffect.BasicEnvelopeBuilder().setInitialSharpness(initialSharpness)
        // Sharpness tracks intensity a little, so peaks feel crisper than the ramps.
        steps.forEach { (intensity, ms) ->
            builder.addControlPoint(intensity, (initialSharpness + intensity * 0.3f).coerceAtMost(1f), ms)
        }
        return builder.build()
    }

    /** Android 11+ haptic primitives, when the motor supports every one of them. */
    @SuppressLint("WrongConstant") // every caller passes Composition.PRIMITIVE_* constants
    private fun Vibrator.primitives(vararg steps: Pair<Int, Float>): VibrationEffect? {
        if (Build.VERSION.SDK_INT < 30) return null
        if (!areAllPrimitivesSupported(*steps.map { it.first }.toIntArray())) return null
        val composition = VibrationEffect.startComposition()
        steps.forEach { (primitive, scale) -> composition.addPrimitive(primitive, scale) }
        return composition.compose()
    }

    private fun predefined(effect: Int): VibrationEffect =
        if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(effect)
        else VibrationEffect.createOneShot(30, VibrationEffect.DEFAULT_AMPLITUDE)
}
