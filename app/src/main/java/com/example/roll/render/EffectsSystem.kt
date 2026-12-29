package com.example.roll.render

import com.example.roll.core.BallTrail
import com.example.roll.core.ComboTrailTier
import com.example.roll.core.GameConfig
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-allocation pooled particle system for crystal bursts, curb sparks, crash shards, and speed trail.
 */
class EffectsSystem(maxParticles: Int = 96) {
    val capacity = maxParticles
    val active = BooleanArray(maxParticles)
    val px = FloatArray(maxParticles)
    val py = FloatArray(maxParticles)
    val pz = FloatArray(maxParticles)
    val vx = FloatArray(maxParticles)
    val vy = FloatArray(maxParticles)
    val vz = FloatArray(maxParticles)
    val life = FloatArray(maxParticles)
    val maxLife = FloatArray(maxParticles)
    val size = FloatArray(maxParticles)
    val cr = FloatArray(maxParticles)
    val cg = FloatArray(maxParticles)
    val cb = FloatArray(maxParticles)
    val additive = BooleanArray(maxParticles)
    val isTrail = BooleanArray(maxParticles)

    private var cursor = 0
    private var trailTimer = 0f
    private var trailToggle = false
    private val rng = Random(42)

    // Pre-allocated smoothed combo-tier color state (zero heap allocations per frame)
    private var curComboBlend = 0f
    private var curTrailR = ComboTrailTier.TURQUOISE.primaryColor[0]
    private var curTrailG = ComboTrailTier.TURQUOISE.primaryColor[1]
    private var curTrailB = ComboTrailTier.TURQUOISE.primaryColor[2]
    private var curAltR = ComboTrailTier.TURQUOISE.secondaryColor[0]
    private var curAltG = ComboTrailTier.TURQUOISE.secondaryColor[1]
    private var curAltB = ComboTrailTier.TURQUOISE.secondaryColor[2]
    private val tmpPrimary = FloatArray(3)
    private val tmpSecondary = FloatArray(3)

    val currentComboBlend: Float get() = curComboBlend
    val currentTrailColorR: Float get() = curTrailR
    val currentTrailColorG: Float get() = curTrailG
    val currentTrailColorB: Float get() = curTrailB

    var activeCount = 0
        private set
    var additiveCount = 0
        private set

    fun clear() {
        for (i in 0 until capacity) {
            active[i] = false
            additive[i] = false
            isTrail[i] = false
        }
        trailTimer = 0f
        curComboBlend = 0f
        curTrailR = ComboTrailTier.TURQUOISE.primaryColor[0]
        curTrailG = ComboTrailTier.TURQUOISE.primaryColor[1]
        curTrailB = ComboTrailTier.TURQUOISE.primaryColor[2]
        curAltR = ComboTrailTier.TURQUOISE.secondaryColor[0]
        curAltG = ComboTrailTier.TURQUOISE.secondaryColor[1]
        curAltB = ComboTrailTier.TURQUOISE.secondaryColor[2]
        activeCount = 0
        additiveCount = 0
    }

    private fun spawn(
        x: Float, y: Float, z: Float,
        dvx: Float, dvy: Float, dvz: Float,
        duration: Float, sz: Float,
        color: FloatArray,
        useAdditive: Boolean = false,
        floatingTrail: Boolean = false,
    ) {
        val idx = cursor
        cursor = (cursor + 1) % capacity
        if (!active[idx]) {
            activeCount++
        } else if (additive[idx]) {
            additiveCount--
        }
        active[idx] = true
        additive[idx] = useAdditive
        isTrail[idx] = floatingTrail
        if (useAdditive) additiveCount++
        px[idx] = x; py[idx] = y; pz[idx] = z
        vx[idx] = dvx; vy[idx] = dvy; vz[idx] = dvz
        life[idx] = duration
        maxLife[idx] = duration
        size[idx] = sz
        cr[idx] = color[0]; cg[idx] = color[1]; cb[idx] = color[2]
    }

    fun emitCrystalBurst(x: Float, y: Float, z: Float, countScale: Float) {
        val count = (12 * countScale).toInt().coerceAtLeast(4)
        for (i in 0 until count) {
            val angle = (i.toFloat() / count) * 6.28318f + rng.nextFloat() * 0.4f
            val spd = 1.6f + rng.nextFloat() * 2.2f
            val color = if (i % 3 == 0) GameConfig.COLOR_WHITE else GameConfig.COLOR_TURQUOISE
            spawn(
                x, y, z,
                kotlin.math.cos(angle) * spd,
                1.8f + rng.nextFloat() * 2.4f,
                kotlin.math.sin(angle) * spd,
                0.38f + rng.nextFloat() * 0.24f,
                0.18f + rng.nextFloat() * 0.14f,
                color,
            )
        }
    }

    fun emitCurbSpark(x: Float, y: Float, z: Float, normalX: Float, countScale: Float) {
        val count = (6 * countScale).toInt().coerceAtLeast(2)
        for (i in 0 until count) {
            spawn(
                x, y, z,
                normalX * (1.2f + rng.nextFloat() * 2.0f),
                0.8f + rng.nextFloat() * 1.4f,
                (rng.nextFloat() - 0.5f) * 1.5f,
                0.24f + rng.nextFloat() * 0.16f,
                0.13f + rng.nextFloat() * 0.08f,
                if (i % 2 == 0) GameConfig.COLOR_BLUE else GameConfig.COLOR_WHITE,
            )
        }
    }

    fun emitCrashBurst(x: Float, y: Float, z: Float, countScale: Float) {
        val count = (18 * countScale).toInt().coerceAtLeast(6)
        for (i in 0 until count) {
            val a = rng.nextFloat() * 6.28318f
            val spd = 1.8f + rng.nextFloat() * 3.8f
            val col = when (i % 3) {
                0 -> GameConfig.COLOR_ORANGE
                1 -> GameConfig.COLOR_RED
                else -> GameConfig.COLOR_WHITE
            }
            spawn(
                x, y, z,
                kotlin.math.cos(a) * spd,
                1.2f + rng.nextFloat() * 3.2f,
                kotlin.math.sin(a) * spd,
                0.45f + rng.nextFloat() * 0.3f,
                0.20f + rng.nextFloat() * 0.16f,
                col,
            )
        }
    }

    /**
     * Emits a compact additive ignition pulse around the sphere when ascending to a higher combo tier.
     */
    fun emitComboTierBurst(
        x: Float,
        y: Float,
        z: Float,
        trackYaw: Float,
        tier: ComboTrailTier,
        countScale: Float,
    ) {
        if (tier == ComboTrailTier.NONE) return
        val count = ((6 + tier.level * 2) * countScale).toInt().coerceIn(4, 14)
        val fwdX = sin(trackYaw)
        val fwdZ = cos(trackYaw)
        val rightX = -fwdZ
        val rightZ = fwdX
        for (i in 0 until count) {
            val angle = (i.toFloat() / count) * 6.28318f + rng.nextFloat() * 0.25f
            val side = cos(angle)
            val lift = sin(angle)
            val spd = 1.4f + tier.level * 0.35f + rng.nextFloat() * 0.9f
            val col = if (i % 2 == 0) tier.primaryColor else tier.secondaryColor
            spawn(
                x - fwdX * 0.18f + rightX * side * 0.22f,
                y + lift * 0.18f,
                z - fwdZ * 0.18f + rightZ * side * 0.22f,
                rightX * side * spd - fwdX * 1.1f,
                lift * spd * 0.65f + 0.35f,
                rightZ * side * spd - fwdZ * 1.1f,
                0.28f + tier.level * 0.04f,
                (0.22f + tier.level * 0.03f) * (0.85f + rng.nextFloat() * 0.3f),
                col,
                useAdditive = true,
                floatingTrail = true,
            )
        }
    }

    fun emitSpeedTrail(
        dt: Float,
        x: Float,
        y: Float,
        z: Float,
        speedRatio: Float,
        trail: BallTrail,
        trackYaw: Float = 0f,
        comboTier: ComboTrailTier = ComboTrailTier.NONE,
        qualityScale: Float = 1.0f,
    ) {
        val comboActive = comboTier != ComboTrailTier.NONE
        val blendTarget = if (comboActive) 1.0f else 0.0f
        val blendRate = if (comboActive) 8.5f else 3.8f
        curComboBlend += (blendTarget - curComboBlend) * (dt * blendRate).coerceIn(0f, 1f)

        if (comboActive) {
            val colorLerp = (dt * 9.0f).coerceIn(0f, 1f)
            val tp = comboTier.primaryColor
            val ts = comboTier.secondaryColor
            curTrailR += (tp[0] - curTrailR) * colorLerp
            curTrailG += (tp[1] - curTrailG) * colorLerp
            curTrailB += (tp[2] - curTrailB) * colorLerp
            curAltR += (ts[0] - curAltR) * colorLerp
            curAltG += (ts[1] - curAltG) * colorLerp
            curAltB += (ts[2] - curAltB) * colorLerp
        }

        val minSpeed = if (comboActive) trail.minSpeedRatio.coerceAtMost(0.18f) else trail.minSpeedRatio
        if (speedRatio < minSpeed) {
            trailTimer = 0f
            return
        }

        val blend = curComboBlend
        val boost = 1.0f + (comboTier.intensityBoost - 1.0f) * blend
        val intervalScale = 1.0f + (comboTier.intervalScale - 1.0f) * blend
        val qualityIntervalMult = (1.0f / qualityScale.coerceIn(0.45f, 1.0f))

        trailTimer += dt
        val baseInterval = if (comboActive) trail.emitIntervalSec.coerceAtMost(0.036f) else trail.emitIntervalSec
        val interval = (baseInterval * intervalScale * qualityIntervalMult * (1.22f - speedRatio * 0.42f))
            .coerceAtLeast(0.016f)

        if (trailTimer >= interval) {
            trailTimer = (trailTimer - interval).coerceAtMost(interval * 0.5f)
            trailToggle = !trailToggle

            tmpPrimary[0] = trail.primaryColor[0] + (curTrailR - trail.primaryColor[0]) * blend
            tmpPrimary[1] = trail.primaryColor[1] + (curTrailG - trail.primaryColor[1]) * blend
            tmpPrimary[2] = trail.primaryColor[2] + (curTrailB - trail.primaryColor[2]) * blend
            tmpSecondary[0] = trail.secondaryColor[0] + (curAltR - trail.secondaryColor[0]) * blend
            tmpSecondary[1] = trail.secondaryColor[1] + (curAltG - trail.secondaryColor[1]) * blend
            tmpSecondary[2] = trail.secondaryColor[2] + (curAltB - trail.secondaryColor[2]) * blend

            val col = if (trailToggle) tmpPrimary else tmpSecondary
            val useAdditive = trail.isAdditive || blend > 0.12f

            val fwdX = sin(trackYaw)
            val fwdZ = cos(trackYaw)
            val rightX = -fwdZ
            val rightZ = fwdX
            val spread = trail.driftSpread * (1.0f + (boost - 1.0f) * 0.55f)
            val sideOff = (rng.nextFloat() - 0.5f) * spread
            val backOff = 0.20f + rng.nextFloat() * 0.12f
            val baseLife = if (comboActive) trail.durationSec.coerceAtLeast(0.32f) else trail.durationSec
            val lifeSec = baseLife * (0.85f + rng.nextFloat() * 0.28f) * (1.0f + (boost - 1.0f) * 0.38f)
            val baseScale = if (comboActive) trail.sizeScale.coerceAtLeast(1.12f) else trail.sizeScale
            val particleSize = (0.24f + rng.nextFloat() * 0.08f) * baseScale * boost * (0.58f + speedRatio * 0.52f)
            val sideDrift = (rng.nextFloat() - 0.5f) * spread * 1.35f
            val backDrift = -(0.45f + speedRatio * 0.65f)

            spawn(
                x - fwdX * backOff + rightX * sideOff,
                y - 0.14f + rng.nextFloat() * 0.14f,
                z - fwdZ * backOff + rightZ * sideOff,
                rightX * sideDrift + fwdX * backDrift,
                if (useAdditive) 0.10f + rng.nextFloat() * 0.18f else 0.08f,
                rightZ * sideDrift + fwdZ * backDrift,
                lifeSec,
                particleSize,
                col,
                useAdditive = useAdditive,
                floatingTrail = useAdditive,
            )

            // Twin flanking embers on Orange (3.5x+) and Overdrive (5.0x) tiers for high-energy ribbon feel
            if (comboTier.level >= ComboTrailTier.ORANGE.level && speedRatio > 0.32f && qualityScale >= 0.6f) {
                val flankSign = if (trailToggle) 1f else -1f
                val flankOff = flankSign * (0.24f + rng.nextFloat() * 0.08f)
                val flankCol = if (trailToggle) tmpSecondary else tmpPrimary
                spawn(
                    x - fwdX * 0.16f + rightX * flankOff,
                    y - 0.10f + rng.nextFloat() * 0.12f,
                    z - fwdZ * 0.16f + rightZ * flankOff,
                    rightX * flankSign * (0.35f + rng.nextFloat() * 0.35f) + fwdX * (backDrift * 0.85f),
                    0.16f + rng.nextFloat() * 0.24f,
                    rightZ * flankSign * (0.35f + rng.nextFloat() * 0.35f) + fwdZ * (backDrift * 0.85f),
                    lifeSec * 0.72f,
                    particleSize * 0.56f,
                    flankCol,
                    useAdditive = true,
                    floatingTrail = true,
                )
            }
        }
    }

    fun emitSpeedTrail(dt: Float, x: Float, y: Float, z: Float, speedRatio: Float, color: FloatArray) {
        if (speedRatio < 0.62f) {
            trailTimer = 0f
            return
        }
        trailTimer += dt
        val interval = 0.045f - speedRatio * 0.018f
        if (trailTimer >= interval) {
            trailTimer = 0f
            spawn(
                x + (rng.nextFloat() - 0.5f) * 0.18f,
                y - 0.24f + rng.nextFloat() * 0.08f,
                z - 0.15f,
                (rng.nextFloat() - 0.5f) * 0.2f,
                0.12f,
                -0.4f,
                0.28f,
                0.22f * speedRatio,
                color,
            )
        }
    }

    fun update(dt: Float) {
        if (activeCount == 0) return
        var alive = 0
        var aliveAdd = 0
        for (i in 0 until capacity) {
            if (!active[i]) continue
            life[i] -= dt
            if (life[i] <= 0f) {
                active[i] = false
                additive[i] = false
                isTrail[i] = false
                continue
            }
            alive++
            if (additive[i]) aliveAdd++
            if (isTrail[i]) {
                val drag = (1f - 1.35f * dt).coerceAtLeast(0.8f)
                vx[i] *= drag
                vz[i] *= drag
                vy[i] -= 0.20f * dt
            } else {
                vy[i] -= 6.2f * dt
            }
            px[i] += vx[i] * dt
            py[i] += vy[i] * dt
            pz[i] += vz[i] * dt
        }
        activeCount = alive
        additiveCount = aliveAdd
    }
}
