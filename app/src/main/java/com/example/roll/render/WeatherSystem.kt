package com.example.roll.render

import com.example.roll.core.GameLocation
import com.example.roll.core.QualityProfile
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class WeatherType(
    val shaderMode: Int, // 0 = rain streak, 1 = dust/mist puff, 2 = snow flake
    val baseCount: Int,
) {
    NONE(shaderMode = 0, baseCount = 0),
    DUST_STORM(shaderMode = 1, baseCount = 86),
    RAIN(shaderMode = 0, baseCount = 128),
    DRIZZLE(shaderMode = 0, baseCount = 72),
    SNOW_DRIFT(shaderMode = 2, baseCount = 84),
    MIST(shaderMode = 1, baseCount = 52),
    QUARRY_DUST(shaderMode = 1, baseCount = 56);

    companion object {
        fun forLocation(location: GameLocation): WeatherType = when (location) {
            GameLocation.DESERT_DUNES -> DUST_STORM
            GameLocation.NIGHT_CITY -> RAIN
            GameLocation.PAMIR_TAJIKISTAN -> SNOW_DRIFT
            GameLocation.NORDIC_MIST -> MIST
            GameLocation.GOLDEN_QUARRY -> QUARRY_DUST
            GameLocation.ALPINE_OBSIDIAN -> DRIZZLE
            GameLocation.STUDIO_CONCRETE -> NONE
        }
    }
}

/**
 * Zero-allocation weather particle volume anchored in camera-relative world coordinates.
 * Particles wrap seamlessly across a scrolling box aligned to the track yaw so turns and
 * high speeds remain continuous without popping or spawning gaps.
 */
class WeatherSystem(val maxParticles: Int = 140) {

    // Local coordinates relative to anchor (X = right, Y = up, Z = forward along track)
    val lx = FloatArray(maxParticles)
    val ly = FloatArray(maxParticles)
    val lz = FloatArray(maxParticles)
    val speedMul = FloatArray(maxParticles)
    val sizeW = FloatArray(maxParticles)
    val sizeH = FloatArray(maxParticles)
    val phase = FloatArray(maxParticles)
    val baseAlpha = FloatArray(maxParticles)
    val cr = FloatArray(maxParticles)
    val cg = FloatArray(maxParticles)
    val cb = FloatArray(maxParticles)

    var activeType: WeatherType = WeatherType.NONE
        private set
    var activeCount: Int = 0
        private set
    var intensity: Float = 0f
        private set
    var gustStrength: Float = 0.5f
        private set

    // Current world-space anchor frame cached for renderer batching
    var anchorX = 0f
        private set
    var anchorY = 0f
        private set
    var anchorZ = 0f
        private set
    var anchorYaw = 0f
        private set
    var anchorCosYaw = 1f
        private set
    var anchorSinYaw = 0f
        private set

    private var elapsedSec = 0f
    private val rng = Random(1337)
    private var lastQuality: QualityProfile = QualityProfile.HIGH

    // Wrapping volume dimensions (meters around the anchor)
    private var halfWidth = 11f
    private var minY = -0.8f
    private var maxY = 10.5f
    private var minZ = -4.5f
    private var maxZ = 28f

    fun configureFor(type: WeatherType, quality: QualityProfile, forceRespawn: Boolean = false) {
        if (!forceRespawn && type == activeType && quality == lastQuality) return
        activeType = type
        lastQuality = quality

        val qScale = when (quality) {
            QualityProfile.HIGH -> 1.0f
            QualityProfile.MEDIUM -> 0.65f
            QualityProfile.LOW -> 0.35f
        }
        activeCount = if (type == WeatherType.NONE) {
            0
        } else {
            (type.baseCount * qScale).toInt().coerceIn(0, maxParticles)
        }

        when (type) {
            WeatherType.DUST_STORM -> {
                halfWidth = 12.5f; minY = -0.3f; maxY = 6.2f; minZ = -3.5f; maxZ = 26f
            }
            WeatherType.RAIN -> {
                halfWidth = 10.5f; minY = -0.6f; maxY = 11.5f; minZ = -4.0f; maxZ = 24f
            }
            WeatherType.DRIZZLE -> {
                halfWidth = 11.0f; minY = -0.6f; maxY = 11.0f; minZ = -4.0f; maxZ = 24f
            }
            WeatherType.SNOW_DRIFT -> {
                halfWidth = 12.0f; minY = -0.6f; maxY = 10.5f; minZ = -4.0f; maxZ = 27f
            }
            WeatherType.MIST, WeatherType.QUARRY_DUST -> {
                halfWidth = 13.5f; minY = -0.2f; maxY = 5.4f; minZ = -3.5f; maxZ = 28f
            }
            WeatherType.NONE -> {
                halfWidth = 10f; minY = 0f; maxY = 8f; minZ = -3f; maxZ = 20f
            }
        }

        val spanW = halfWidth * 2f
        val spanY = maxY - minY
        val spanZ = maxZ - minZ

        for (i in 0 until activeCount) {
            lx[i] = (rng.nextFloat() - 0.5f) * spanW
            ly[i] = minY + rng.nextFloat() * spanY
            lz[i] = minZ + rng.nextFloat() * spanZ
            phase[i] = rng.nextFloat() * 6.28318f
            speedMul[i] = 0.76f + rng.nextFloat() * 0.54f
            initAppearance(i, type)
        }
    }

    private fun initAppearance(i: Int, type: WeatherType) {
        val tone = rng.nextFloat()
        when (type) {
            WeatherType.DUST_STORM -> {
                // Mix of crisp golden sand streaks and soft billowing dust puffs
                val isStreak = i % 3 == 0
                if (isStreak) {
                    sizeW[i] = 1.6f + rng.nextFloat() * 2.2f
                    sizeH[i] = 0.14f + rng.nextFloat() * 0.16f
                    baseAlpha[i] = 0.16f + rng.nextFloat() * 0.16f
                } else {
                    sizeW[i] = 2.0f + rng.nextFloat() * 2.6f
                    sizeH[i] = 0.75f + rng.nextFloat() * 0.95f
                    baseAlpha[i] = 0.085f + rng.nextFloat() * 0.095f
                }
                // Warm sunlit desert sand / ochre linear colors
                cr[i] = 0.90f + tone * 0.10f
                cg[i] = 0.66f + tone * 0.14f
                cb[i] = 0.36f + tone * 0.12f
            }
            WeatherType.RAIN -> {
                sizeW[i] = 0.030f + rng.nextFloat() * 0.018f
                sizeH[i] = 0.82f + rng.nextFloat() * 0.58f
                baseAlpha[i] = 0.24f + rng.nextFloat() * 0.24f
                // Subtle cool cyan/silver raindrops with occasional warm city sodium glint
                if (tone > 0.78f) {
                    cr[i] = 0.96f; cg[i] = 0.86f; cb[i] = 0.68f
                } else {
                    cr[i] = 0.62f + tone * 0.22f
                    cg[i] = 0.82f + tone * 0.14f
                    cb[i] = 0.98f
                }
            }
            WeatherType.DRIZZLE -> {
                sizeW[i] = 0.024f + rng.nextFloat() * 0.014f
                sizeH[i] = 0.58f + rng.nextFloat() * 0.38f
                baseAlpha[i] = 0.18f + rng.nextFloat() * 0.16f
                cr[i] = 0.72f + tone * 0.18f
                cg[i] = 0.86f + tone * 0.10f
                cb[i] = 1.00f
            }
            WeatherType.SNOW_DRIFT -> {
                val sz = 0.075f + rng.nextFloat() * 0.085f
                sizeW[i] = sz
                sizeH[i] = sz
                baseAlpha[i] = 0.36f + rng.nextFloat() * 0.34f
                cr[i] = 0.92f + tone * 0.08f
                cg[i] = 0.95f + tone * 0.05f
                cb[i] = 1.00f
            }
            WeatherType.MIST -> {
                sizeW[i] = 2.6f + rng.nextFloat() * 2.8f
                sizeH[i] = 0.95f + rng.nextFloat() * 1.1f
                baseAlpha[i] = 0.065f + rng.nextFloat() * 0.070f
                cr[i] = 0.68f + tone * 0.14f
                cg[i] = 0.76f + tone * 0.12f
                cb[i] = 0.84f + tone * 0.10f
            }
            WeatherType.QUARRY_DUST -> {
                sizeW[i] = 1.4f + rng.nextFloat() * 2.0f
                sizeH[i] = 0.60f + rng.nextFloat() * 0.80f
                baseAlpha[i] = 0.075f + rng.nextFloat() * 0.085f
                cr[i] = 0.94f + tone * 0.06f
                cg[i] = 0.64f + tone * 0.16f
                cb[i] = 0.36f + tone * 0.10f
            }
            WeatherType.NONE -> {
                sizeW[i] = 0f; sizeH[i] = 0f; baseAlpha[i] = 0f
            }
        }
    }

    fun update(
        dt: Float,
        location: GameLocation,
        quality: QualityProfile,
        enabled: Boolean,
        ballX: Float,
        ballY: Float,
        ballZ: Float,
        trackYaw: Float,
        forwardSpeed: Float,
    ) {
        val desiredType = WeatherType.forLocation(location)
        if (desiredType != activeType || quality != lastQuality) {
            configureFor(desiredType, quality)
        }

        val targetIntensity = if (enabled && activeType != WeatherType.NONE) 1f else 0f
        val fadeRate = if (targetIntensity > intensity) 2.6f else 3.2f
        intensity = when {
            intensity < targetIntensity -> (intensity + fadeRate * dt).coerceAtMost(targetIntensity)
            intensity > targetIntensity -> (intensity - fadeRate * dt).coerceAtLeast(targetIntensity)
            else -> intensity
        }

        anchorX = ballX
        anchorY = ballY
        anchorZ = ballZ
        anchorYaw = trackYaw
        anchorCosYaw = cos(trackYaw)
        anchorSinYaw = sin(trackYaw)

        if (activeCount == 0 || intensity <= 0.004f) return

        elapsedSec += dt
        gustStrength = (0.58f + 0.34f * sin(elapsedSec * 0.55f) + 0.14f * sin(elapsedSec * 1.37f))
            .coerceIn(0.25f, 1.0f)

        val spanW = halfWidth * 2f
        val spanY = maxY - minY
        val spanZ = maxZ - minZ
        val rollScroll = forwardSpeed * dt

        for (i in 0 until activeCount) {
            val sm = speedMul[i]
            val p = phase[i]
            when (activeType) {
                WeatherType.DUST_STORM -> {
                    val windX = (6.8f + gustStrength * 6.4f) * sm
                    lx[i] += windX * dt
                    ly[i] += (sin(elapsedSec * 1.8f + p) * 0.55f - 0.18f) * dt
                    lz[i] -= rollScroll * (0.85f + 0.35f * sm) + 1.2f * gustStrength * dt
                }
                WeatherType.RAIN -> {
                    lx[i] += (1.1f + gustStrength * 1.4f) * sm * dt
                    ly[i] -= (14.5f * sm) * dt
                    lz[i] -= rollScroll * 0.92f + 1.4f * dt
                }
                WeatherType.DRIZZLE -> {
                    lx[i] += (0.7f + gustStrength * 0.9f) * sm * dt
                    ly[i] -= (10.5f * sm) * dt
                    lz[i] -= rollScroll * 0.88f + 0.8f * dt
                }
                WeatherType.SNOW_DRIFT -> {
                    lx[i] += (sin(elapsedSec * 1.2f + p) * 1.15f + gustStrength * 0.8f) * dt
                    ly[i] -= (1.55f * sm) * dt
                    lz[i] -= rollScroll * 0.86f
                }
                WeatherType.MIST -> {
                    lx[i] += (1.4f + gustStrength * 1.6f) * sm * dt
                    ly[i] += sin(elapsedSec * 0.9f + p) * 0.14f * dt
                    lz[i] -= rollScroll * 0.72f
                }
                WeatherType.QUARRY_DUST -> {
                    lx[i] += (2.8f + gustStrength * 2.6f) * sm * dt
                    ly[i] += (sin(elapsedSec * 1.4f + p) * 0.32f - 0.10f) * dt
                    lz[i] -= rollScroll * 0.80f
                }
                WeatherType.NONE -> {}
            }

            // Seamless wrap-around inside anchor volume
            var x = lx[i]
            while (x > halfWidth) x -= spanW
            while (x < -halfWidth) x += spanW
            lx[i] = x

            var y = ly[i]
            while (y < minY) y += spanY
            while (y > maxY) y -= spanY
            ly[i] = y

            var z = lz[i]
            while (z < minZ) z += spanZ
            while (z > maxZ) z -= spanZ
            lz[i] = z
        }
    }

    fun isVisible(): Boolean = activeType != WeatherType.NONE && activeCount > 0 && intensity > 0.005f
}
