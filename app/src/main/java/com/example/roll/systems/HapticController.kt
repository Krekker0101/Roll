package com.example.roll.systems

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import kotlin.math.roundToInt

/**
 * Rich, velocity-scaled tactile event signals emitted by the game simulation thread.
 */
sealed interface HapticSignal {
    data class Seam(val speedRatio: Float, val wetness: Float) : HapticSignal
    data class Crystal(val comboCount: Int) : HapticSignal
    data object Boost : HapticSignal
    data object Launch : HapticSignal
    data class Landing(val impactSpeed: Float) : HapticSignal
    data class Curb(val impactSpeed: Float) : HapticSignal
    data class NearMiss(val tightnessLevel: Int) : HapticSignal
    data class ComboTierUp(val tierLevel: Int) : HapticSignal
    data class Crash(val rotatingBeam: Boolean, val impactSpeed: Float) : HapticSignal
    data class Fall(val isSewer: Boolean) : HapticSignal
    data object Record : HapticSignal
}

/**
 * Pure math helpers for generating velocity-graded haptic durations and amplitudes.
 */
object HapticPatterns {
    fun seamDurationMs(speedRatio: Float): Long =
        (7L + (speedRatio.coerceIn(0f, 1.2f) * 5f).roundToInt()).coerceIn(6L, 14L)

    fun seamAmplitude(speedRatio: Float, wetness: Float): Int {
        val damping = 1f - wetness.coerceIn(0f, 1f) * 0.35f
        val base = 22f + speedRatio.coerceIn(0f, 1.2f) * 34f
        return (base * damping).roundToInt().coerceIn(14, 72)
    }

    fun grainAmplitude(speedRatio: Float, lateralRatio: Float, wetness: Float): Int {
        val drive = (lateralRatio.coerceIn(0f, 1.2f) * 0.65f + speedRatio.coerceIn(0f, 1.1f) * 0.35f)
        val damping = 1f - wetness.coerceIn(0f, 1f) * 0.25f
        return (18f + drive * 38f * damping).roundToInt().coerceIn(14, 68)
    }

    fun crystalWaveform(comboCount: Int): Pair<LongArray, IntArray> {
        val step = comboCount.coerceIn(1, 8)
        val primaryAmp = (95 + step * 14).coerceIn(95, 210)
        val tailAmp = (65 + step * 12).coerceIn(65, 175)
        return if (step >= 3) {
            // Crisp ascending sparkle double-tick for chained pickups
            longArrayOf(0L, 14L, 26L, 11L) to intArrayOf(0, primaryAmp, 0, tailAmp)
        } else {
            longArrayOf(0L, 15L) to intArrayOf(0, primaryAmp)
        }
    }

    fun curbWaveform(impactSpeed: Float): Pair<LongArray, IntArray> {
        val severity = (impactSpeed / 5.5f).coerceIn(0.18f, 1.0f)
        return if (severity < 0.48f) {
            val amp = (55f + severity * 140f).roundToInt().coerceIn(50, 140)
            longArrayOf(0L, 16L) to intArrayOf(0, amp)
        } else {
            val amp1 = (135f + severity * 105f).roundToInt().coerceIn(135, 240)
            val amp2 = (75f + severity * 80f).roundToInt().coerceIn(75, 155)
            longArrayOf(0L, 24L, 36L, 16L) to intArrayOf(0, amp1, 0, amp2)
        }
    }

    fun landingWaveform(impactSpeed: Float): Pair<LongArray, IntArray> {
        val sev = (impactSpeed / 9.0f).coerceIn(0.18f, 1.0f)
        return if (sev < 0.48f) {
            val amp = (70f + sev * 130f).roundToInt().coerceIn(70, 160)
            longArrayOf(0L, 18L) to intArrayOf(0, amp)
        } else {
            val amp1 = (145f + sev * 95f).roundToInt().coerceIn(145, 240)
            val amp2 = (65f + sev * 60f).roundToInt().coerceIn(65, 130)
            longArrayOf(0L, 28L, 44L, 14L) to intArrayOf(0, amp1, 0, amp2)
        }
    }

    fun nearMissWaveform(tightnessLevel: Int): Pair<LongArray, IntArray> = when (tightnessLevel.coerceIn(0, 2)) {
        2 -> longArrayOf(0L, 12L, 22L, 16L) to intArrayOf(0, 115, 0, 175) // INSANE flutter
        1 -> longArrayOf(0L, 14L, 24L, 9L) to intArrayOf(0, 95, 0, 110)   // RAZOR crisp pulse
        else -> longArrayOf(0L, 11L) to intArrayOf(0, 72)                 // TIGHT subtle flick
    }

    fun comboTierWaveform(tierLevel: Int): Pair<LongArray, IntArray> {
        val level = tierLevel.coerceIn(1, 4)
        val peak = (120 + level * 30).coerceIn(130, 240)
        return when {
            level >= 4 -> longArrayOf(0L, 16L, 24L, 18L, 22L, 28L) to intArrayOf(0, 130, 0, 185, 0, peak)
            level == 3 -> longArrayOf(0L, 14L, 24L, 22L) to intArrayOf(0, 120, 0, peak)
            else -> longArrayOf(0L, 14L, 22L, 14L) to intArrayOf(0, 95, 0, peak)
        }
    }

    fun crashWaveform(rotatingBeam: Boolean, impactSpeed: Float): Pair<LongArray, IntArray> {
        val sev = (impactSpeed / 16f).coerceIn(0.45f, 1.0f)
        val main = (185f + sev * 70f).roundToInt().coerceIn(185, 255)
        val mid = (125f + sev * 65f).roundToInt().coerceIn(125, 190)
        val tail = (70f + sev * 45f).roundToInt().coerceIn(70, 115)
        return if (rotatingBeam) {
            // Sharp metallic double-jolt + spinning deflection rattle
            longArrayOf(0L, 38L, 32L, 34L, 38L, 18L, 36L, 12L) to
                intArrayOf(0, main, 0, main, 0, mid, 0, tail)
        } else {
            // Heavy concrete crunch + shockwave decay
            longArrayOf(0L, 58L, 36L, 26L, 34L, 16L) to
                intArrayOf(0, main, 0, mid, 0, tail)
        }
    }

    fun recordWaveform(): Pair<LongArray, IntArray> =
        longArrayOf(0L, 18L, 42L, 20L, 42L, 34L) to intArrayOf(0, 110, 0, 160, 0, 220)
}

/**
 * Hardware-aware tactile haptic feedback engine supporting amplitude-graded VibrationEffect
 * waveforms on API 26+, VibratorManager on API 31+, and clean fallback to View haptics.
 */
class HapticController(context: Context) {
    private val appContext = context.applicationContext
    private val vibrator: Vibrator? = resolveVibrator(appContext)
    private val hasHardwareVibrator: Boolean = vibrator?.hasVibrator() == true
    private val hasAmplitudeControl: Boolean =
        hasHardwareVibrator && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            (vibrator?.hasAmplitudeControl() == true)

    @Volatile
    var enabled: Boolean = true
        set(value) {
            field = value
            if (!value) cancel()
        }

    // Strict cooldowns (nanoseconds) so continuous road texture feels crisp, never buzzy
    @Volatile private var lastSeamNano = 0L
    @Volatile private var lastGrainNano = 0L
    @Volatile private var lastEventPriority = 0
    @Volatile private var lastPriorityNano = 0L

    fun updateRollingGrain(
        speedRatio: Float,
        lateralRatio: Float,
        grounded: Boolean,
        falling: Boolean,
        wetness: Float,
    ) {
        if (!enabled || !hasHardwareVibrator || !grounded || falling) return
        // Trigger subtle tactile micro-grain only during brisk carving or fast cruising
        val carveDrive = lateralRatio - 0.32f
        val speedDrive = speedRatio - 0.65f
        if (carveDrive <= 0f && speedDrive <= 0f) return

        val now = System.nanoTime()
        // Never interrupt a higher-priority impact/pickup vibration
        if (lastEventPriority > PRIORITY_TEXTURE && now - lastPriorityNano < 120_000_000L) return

        val minIntervalMs = (145f - (lateralRatio * 42f) - (speedRatio * 18f)).coerceIn(85f, 150f)
        if (now - lastGrainNano < (minIntervalMs * 1_000_000f).toLong()) return

        lastGrainNano = now
        val amp = HapticPatterns.grainAmplitude(speedRatio, lateralRatio, wetness)
        playOneShot(durationMs = 8L, amplitude = amp, priority = PRIORITY_TEXTURE)
    }

    fun dispatch(signal: HapticSignal, fallbackView: View? = null) {
        if (!enabled) return
        val now = System.nanoTime()
        when (signal) {
            is HapticSignal.Seam -> {
                if (!hasHardwareVibrator || signal.speedRatio < 0.16f) return
                if (lastEventPriority > PRIORITY_TEXTURE && now - lastPriorityNano < 110_000_000L) return
                if (now - lastSeamNano < 110_000_000L) return
                lastSeamNano = now
                playOneShot(
                    durationMs = HapticPatterns.seamDurationMs(signal.speedRatio),
                    amplitude = HapticPatterns.seamAmplitude(signal.speedRatio, signal.wetness),
                    priority = PRIORITY_TEXTURE,
                )
            }
            is HapticSignal.Crystal -> {
                val (timings, amps) = HapticPatterns.crystalWaveform(signal.comboCount)
                playWaveform(timings, amps, PRIORITY_PICKUP, fallbackView, HapticFeedbackConstants.CLOCK_TICK)
            }
            HapticSignal.Boost -> {
                playOneShot(18L, 125, PRIORITY_PICKUP, fallbackView, HapticFeedbackConstants.CLOCK_TICK)
            }
            HapticSignal.Launch -> {
                playOneShot(24L, 165, PRIORITY_MEDIUM, fallbackView, HapticFeedbackConstants.CLOCK_TICK)
            }
            is HapticSignal.Landing -> {
                val (timings, amps) = HapticPatterns.landingWaveform(signal.impactSpeed)
                playWaveform(timings, amps, PRIORITY_MEDIUM, fallbackView, HapticFeedbackConstants.VIRTUAL_KEY)
            }
            is HapticSignal.Curb -> {
                val (timings, amps) = HapticPatterns.curbWaveform(signal.impactSpeed)
                playWaveform(timings, amps, PRIORITY_MEDIUM, fallbackView, HapticFeedbackConstants.VIRTUAL_KEY)
            }
            is HapticSignal.NearMiss -> {
                val (timings, amps) = HapticPatterns.nearMissWaveform(signal.tightnessLevel)
                playWaveform(timings, amps, PRIORITY_PICKUP, fallbackView, HapticFeedbackConstants.CLOCK_TICK)
            }
            is HapticSignal.ComboTierUp -> {
                val (timings, amps) = HapticPatterns.comboTierWaveform(signal.tierLevel)
                playWaveform(timings, amps, PRIORITY_HIGH, fallbackView, HapticFeedbackConstants.VIRTUAL_KEY)
            }
            is HapticSignal.Crash -> {
                val (timings, amps) = HapticPatterns.crashWaveform(signal.rotatingBeam, signal.impactSpeed)
                playWaveform(timings, amps, PRIORITY_CRITICAL, fallbackView, HapticFeedbackConstants.LONG_PRESS)
            }
            is HapticSignal.Fall -> {
                val timings = if (signal.isSewer) longArrayOf(0L, 28L, 65L, 48L) else longArrayOf(0L, 40L)
                val amps = if (signal.isSewer) intArrayOf(0, 175, 0, 130) else intArrayOf(0, 155)
                playWaveform(timings, amps, PRIORITY_CRITICAL, fallbackView, HapticFeedbackConstants.LONG_PRESS)
            }
            HapticSignal.Record -> {
                val (timings, amps) = HapticPatterns.recordWaveform()
                playWaveform(timings, amps, PRIORITY_HIGH, fallbackView, HapticFeedbackConstants.VIRTUAL_KEY)
            }
        }
    }

    fun cancel() {
        try {
            vibrator?.cancel()
        } catch (_: Throwable) {
        }
    }

    private fun playOneShot(
        durationMs: Long,
        amplitude: Int,
        priority: Int,
        fallbackView: View? = null,
        fallbackConstant: Int = HapticFeedbackConstants.CLOCK_TICK,
    ) {
        if (!hasHardwareVibrator || vibrator == null) {
            fallbackView?.performHapticFeedback(fallbackConstant)
            return
        }
        val now = System.nanoTime()
        if (priority < lastEventPriority && now - lastPriorityNano < 90_000_000L) return
        lastEventPriority = priority
        lastPriorityNano = now
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effAmp = if (hasAmplitudeControl) amplitude.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs.coerceAtLeast(1L), effAmp))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs.coerceAtLeast(1L))
            }
        } catch (_: Throwable) {
            fallbackView?.performHapticFeedback(fallbackConstant)
        }
    }

    private fun playWaveform(
        timings: LongArray,
        amplitudes: IntArray,
        priority: Int,
        fallbackView: View?,
        fallbackConstant: Int,
    ) {
        if (!hasHardwareVibrator || vibrator == null) {
            fallbackView?.performHapticFeedback(fallbackConstant)
            return
        }
        val now = System.nanoTime()
        if (priority < lastEventPriority && now - lastPriorityNano < 90_000_000L) return
        lastEventPriority = priority
        lastPriorityNano = now
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (hasAmplitudeControl) {
                    VibrationEffect.createWaveform(timings, amplitudes, -1)
                } else {
                    VibrationEffect.createWaveform(timings, -1)
                }
                vibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(timings, -1)
            }
        } catch (_: Throwable) {
            fallbackView?.performHapticFeedback(fallbackConstant)
        }
    }

    companion object {
        private const val PRIORITY_TEXTURE = 0
        private const val PRIORITY_PICKUP = 1
        private const val PRIORITY_MEDIUM = 2
        private const val PRIORITY_HIGH = 3
        private const val PRIORITY_CRITICAL = 4

        private fun resolveVibrator(context: Context): Vibrator? {
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    manager?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
            } catch (_: Throwable) {
                null
            }
        }
    }
}
