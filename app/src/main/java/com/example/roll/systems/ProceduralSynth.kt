package com.example.roll.systems

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure Kotlin procedural synthesizer generating oscillator, resonant SVF bandpass, FM shimmer,
 * and wet-asphalt spray waveforms without external assets or WebView overhead.
 */
object ProceduralSynth {
    private const val TWO_PI = 2.0 * PI

    fun softClip(x: Float): Float = x / (1f + abs(x) * 0.55f)

    fun render(sampleRate: Int, durationSec: Float, fn: (Float) -> Float): ShortArray {
        val count = (sampleRate * durationSec).toInt().coerceAtLeast(1)
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val v = fn(t).coerceIn(-1f, 1f)
            out[i] = (v * 32767f).toInt().toShort()
        }
        return out
    }

    /**
     * Computes normalized intensity [0..1] for wet asphalt lateral sliding audio feedback.
     */
    fun computeWetSlideIntensity(
        wetness: Float,
        lateralRatio: Float,
        speedRatio: Float,
        grounded: Float,
    ): Float {
        val w = wetness.coerceIn(0f, 1f)
        val lat = lateralRatio.coerceIn(0f, 1.2f)
        val spd = speedRatio.coerceIn(0f, 1.15f)
        val g = grounded.coerceIn(0f, 1f)
        // Smooth deadzone so gentle straight cruising stays clean and carving pops clearly
        val latDrive = ((lat - 0.10f) / 0.90f).coerceIn(0f, 1f)
        val shaped = latDrive * latDrive * (0.38f + spd * 0.62f)
        return (w * shaped * g).coerceIn(0f, 1f)
    }

    /**
     * Equal-power-like gentle stereo pan gains (left, right) for obstacle side (-1 left, +1 right).
     */
    fun computeStereoPanGains(side: Float, spread: Float = 0.36f): Pair<Float, Float> {
        val s = side.coerceIn(-1f, 1f) * spread.coerceIn(0f, 0.7f)
        val left = (1f - s).coerceIn(0.25f, 1.0f)
        val right = (1f + s).coerceIn(0.25f, 1.0f)
        return left to right
    }

    /**
     * Synthesizes a Doppler resonant whoosh + harmonic pitch-drop zip tailored to near-miss tightness.
     * @param tightnessLevel 0 = TIGHT/DODGE, 1 = RAZOR, 2 = INSANE
     */
    fun synthesizeNearMiss(sampleRate: Int, tightnessLevel: Int): ShortArray {
        val level = tightnessLevel.coerceIn(0, 2)
        val duration = when (level) {
            2 -> 0.34f
            1 -> 0.28f
            else -> 0.24f
        }
        val rng = Random(109 + level * 31)
        var svfLow = 0f
        var svfBand = 0f
        val qDamp = when (level) {
            2 -> 0.54f // focused resonant air whistle
            1 -> 0.62f
            else -> 0.72f
        }
        val startHz = when (level) {
            2 -> 2400f
            1 -> 1950f
            else -> 1500f
        }
        val endHz = when (level) {
            2 -> 420f
            1 -> 340f
            else -> 280f
        }
        val zipBase = when (level) {
            2 -> 1480.0
            1 -> 1080.0
            else -> 780.0
        }
        val zipGain = when (level) {
            2 -> 0.34f
            1 -> 0.22f
            else -> 0.12f
        }

        return render(sampleRate, duration) { t ->
            val norm = (t / duration).coerceIn(0f, 1f)
            val bell = sin(PI * norm).toFloat()
            val whooshEnv = bell * bell

            // Resonant SVF bandpass sweeping downward (Doppler pass-by)
            val centerHz = startHz + (endHz - startHz) * (norm * norm)
            val f = (2.0 * sin(PI * centerHz / sampleRate)).toFloat().coerceIn(0.02f, 0.62f)
            val white = rng.nextFloat() * 2f - 1f
            svfLow += f * svfBand
            val svfHigh = white - svfLow - qDamp * svfBand
            svfBand += f * svfHigh

            // Harmonic FM/pitch-drop zip accent right at apex
            val apex = (norm - 0.12f).coerceAtLeast(0f)
            val zipEnv = exp(-apex * (16f - level * 2.5f)) * (1f - exp(-apex * 160f))
            val zipFreq = zipBase * exp(-apex * 5.2) + 220.0
            val mod = sin(TWO_PI * zipFreq * 2.0 * t) * (0.28 + level * 0.12)
            val zip = (sin(TWO_PI * zipFreq * t + mod) * zipEnv * zipGain).toFloat()

            // Crisp air shimmer tail for INSANE close passes
            val shimmer = if (level == 2) {
                (sin(TWO_PI * 2637.02 * t) * exp(-apex * 12f) * 0.10f).toFloat()
            } else {
                0f
            }

            softClip((svfBand * 0.88f * whooshEnv) + zip + shimmer)
        }
    }

    /**
     * Synthesizes a rich escalating synth arpeggio / chord stinger when upgrading combo trail tier.
     * @param tierLevel 1 = Turquoise, 2 = Blue, 3 = Orange, 4 = Overdrive (5.0x)
     */
    fun synthesizeComboTierUp(sampleRate: Int, tierLevel: Int): ShortArray {
        val level = tierLevel.coerceIn(1, 4)
        val duration = when (level) {
            4 -> 0.72f
            3 -> 0.56f
            2 -> 0.44f
            else -> 0.36f
        }
        val notes: DoubleArray = when (level) {
            4 -> doubleArrayOf(523.25, 659.25, 783.99, 987.77, 1046.50, 1567.98) // Cmaj7 + Octave/5th overdrive
            3 -> doubleArrayOf(392.00, 493.88, 587.33, 783.99) // G major rising punch
            2 -> doubleArrayOf(329.63, 493.88, 659.25) // E5 electric fifth
            else -> doubleArrayOf(523.25, 783.99) // C5 -> G5 bright pluck
        }
        val noteStep = when (level) {
            4 -> 0.048f
            3 -> 0.055f
            2 -> 0.062f
            else -> 0.068f
        }
        val decayRate = when (level) {
            4 -> 4.6f
            3 -> 5.8f
            2 -> 7.2f
            else -> 8.8f
        }

        return render(sampleRate, duration) { t ->
            var mix = 0.0
            for (idx in notes.indices) {
                val nt = t - idx * noteStep
                if (nt < 0f) continue
                val freq = notes[idx]
                val env = exp(-nt * decayRate) * (1f - exp(-nt * 220f))
                // Slightly detuned twin oscillator for warm analog-like chorus shimmer
                val osc1 = sin(TWO_PI * freq * nt)
                val osc2 = sin(TWO_PI * (freq * 1.0045) * nt) * 0.42
                // Subtle upper harmonic bite that blooms more on higher tiers
                val harmonic = sin(TWO_PI * (freq * 2.0) * nt) * (0.14 + level * 0.045) * exp(-nt * 12f)
                mix += (osc1 + osc2 + harmonic) * env
            }

            // Punchy sub-bass ignition drop for Orange (3) and Overdrive (4)
            if (level >= 3) {
                val subGain = if (level == 4) 0.42 else 0.24
                val subFreq = (if (level == 4) 140.0 else 118.0) * exp(-t * 14.0) + 52.0
                mix += sin(TWO_PI * subFreq * t) * exp(-t * 9.5f) * subGain
            }

            // Smooth tail fade to avoid click at end of WAV buffer
            val fadeOut = ((duration - t) / 0.045f).coerceIn(0f, 1f)
            val norm = (mix / (notes.size * 0.58 + 0.6)).toFloat() * fadeOut
            softClip(norm * (0.78f + level * 0.07f))
        }
    }

    /**
     * Bright crystalline pickup sparkle burst layered on top of the main quartz chime.
     */
    fun synthesizeCrystalSparkle(sampleRate: Int): ShortArray {
        val duration = 0.28f
        val rng = Random(211)
        return render(sampleRate, duration) { t ->
            val env1 = exp(-t * 15f) * (1f - exp(-t * 360f))
            val env2 = exp(-t * 9.5f) * (1f - exp(-t * 190f))
            val bell1 = sin(TWO_PI * 2349.32 * t) * 0.36 // D7
            val bell2 = sin(TWO_PI * 3135.96 * t) * 0.24 * exp(-t * 6f) // G7
            val bell3 = sin(TWO_PI * 4186.01 * t) * 0.14 * exp(-t * 10f) // C8 shimmer
            val dust = (rng.nextFloat() * 2f - 1f) * exp(-t * 60f) * 0.18f
            val fadeOut = ((duration - t) / 0.03f).coerceIn(0f, 1f)
            softClip(((bell1 * env1) + ((bell2 + bell3) * env2) + dust).toFloat() * 0.85f * fadeOut)
        }
    }

    /**
     * Distinct hollow urban traffic barrier impact (polymer/sheet-metal thump + short rattle).
     */
    fun synthesizeBarrierHit(sampleRate: Int): ShortArray {
        val duration = 0.48f
        val rng = Random(241)
        var lp = 0f
        return render(sampleRate, duration) { t ->
            val w = rng.nextFloat() * 2f - 1f
            lp += (w - lp) * 0.50f
            val punch = sin(TWO_PI * (190f * exp(-t * 14f) + 62f) * t) * exp(-t * 11f) * 0.72
            val hollow1 = sin(TWO_PI * 285.0 * t) * exp(-t * 13.5f) * 0.36
            val hollow2 = sin(TWO_PI * 468.0 * t) * exp(-t * 17.5f) * 0.22
            val plasticCrack = lp * exp(-t * 24f) * 0.62f
            val rattle = if (t > 0.085f) {
                val rt = t - 0.085f
                (sin(TWO_PI * 245.0 * rt) * 0.26 + sin(TWO_PI * 392.0 * rt) * 0.15) * exp(-rt * 22f)
            } else 0.0
            val fadeOut = ((duration - t) / 0.04f).coerceIn(0f, 1f)
            softClip((punch + hollow1 + hollow2 + plasticCrack + rattle).toFloat() * 0.90f * fadeOut)
        }
    }

    /**
     * Crisp ceramic shell chip/crack transient layered onto high-speed obstacle crashes.
     */
    fun synthesizeCeramicChip(sampleRate: Int): ShortArray {
        val duration = 0.24f
        val rng = Random(277)
        return render(sampleRate, duration) { t ->
            val shard1 = sin(TWO_PI * 1840.0 * t) * exp(-t * 28f) * 0.26
            val shard2 = sin(TWO_PI * 2790.0 * t) * exp(-t * 36f) * 0.18
            val snap = (rng.nextFloat() * 2f - 1f) * exp(-t * 72f) * 0.42f
            val tick = if (t > 0.048f) {
                val rt = t - 0.048f
                sin(TWO_PI * 2180.0 * rt) * exp(-rt * 42f) * 0.18 +
                    (rng.nextFloat() * 2f - 1f) * exp(-rt * 80f) * 0.22f
            } else 0.0
            softClip((shard1 + shard2 + snap + tick).toFloat() * 0.85f)
        }
    }

    /**
     * Short hydroplane puddle splash pop when speeding over wet asphalt.
     */
    fun synthesizePuddleSplash(sampleRate: Int): ShortArray {
        val duration = 0.19f
        val rng = Random(307)
        var lp = 0f
        return render(sampleRate, duration) { t ->
            val w = rng.nextFloat() * 2f - 1f
            lp += (w - lp) * (0.45f - t * 1.4f).coerceIn(0.12f, 0.45f)
            val env = exp(-t * 16f) * (1f - exp(-t * 140f))
            val body = sin(TWO_PI * (340f + t * 520f) * t) * exp(-t * 32f) * 0.16
            val spray = lp * env * 0.65f
            softClip((spray + body).toFloat() * 0.72f)
        }
    }
}
