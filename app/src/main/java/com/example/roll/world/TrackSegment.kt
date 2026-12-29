package com.example.roll.world

import com.example.roll.core.GameConfig
import kotlin.math.cos
import kotlin.math.sin

/**
 * Reusable pooled 3D track segment storing a cached centerline polyline so
 * physics, collisions, obstacles, crystals, and rendered deck mesh match exactly.
 */
class TrackSegment {
    companion object {
        const val SAMPLES = 16
        const val MAX_OBSTACLES = 6
        const val MAX_CRYSTALS = 10
    }

    var id: Int = 0
    var type: SegmentType = SegmentType.STRAIGHT
    var startDistance: Float = 0f
    var length: Float = 22f

    var startX: Float = 0f
    var startY: Float = 0f
    var startZ: Float = 0f
    var startYaw: Float = 0f
    var yawDelta: Float = 0f

    var endX: Float = 0f
    var endY: Float = 0f
    var endZ: Float = 0f
    var endYaw: Float = 0f

    var startWidth: Float = GameConfig.ROAD_WIDTH_STANDARD
    var endWidth: Float = GameConfig.ROAD_WIDTH_STANDARD
    var slopeDeltaY: Float = 0f

    var curbLeft: CurbType = CurbType.LOW
    var curbRight: CurbType = CurbType.LOW

    // Optional gap (requires ramp launch)
    var hasGap: Boolean = false
    var gapStartS: Float = 0f
    var gapEndS: Float = 0f

    // Accent tint flag for subtle milestone progression
    var deckTintIndex: Int = 0

    // Pre-allocated centerline samples (0..SAMPLES)
    val sampleX = FloatArray(SAMPLES + 1)
    val sampleY = FloatArray(SAMPLES + 1)
    val sampleZ = FloatArray(SAMPLES + 1)
    val sampleYaw = FloatArray(SAMPLES + 1)
    val sampleWidth = FloatArray(SAMPLES + 1)
    val sampleCosYaw = FloatArray(SAMPLES + 1)
    val sampleSinYaw = FloatArray(SAMPLES + 1)

    val obstacles = Array(MAX_OBSTACLES) { ObstacleData() }
    var obstacleCount = 0

    val crystals = Array(MAX_CRYSTALS) { CrystalData() }
    var crystalCount = 0

    fun clearContents() {
        for (i in 0 until MAX_OBSTACLES) obstacles[i].reset()
        obstacleCount = 0
        for (i in 0 until MAX_CRYSTALS) crystals[i].reset()
        crystalCount = 0
        hasGap = false
        gapStartS = 0f
        gapEndS = 0f
    }

    fun buildCenterline() {
        val ds = length / SAMPLES
        var cx = startX
        var cy = startY
        var cz = startZ
        var yaw = startYaw

        for (i in 0..SAMPLES) {
            val t = i.toFloat() / SAMPLES
            val smoothT = t * t * (3f - 2f * t)
            // Gentle sinusoidal ease for curvature so transition into/out of turns feels silky
            sampleX[i] = cx
            sampleY[i] = startY + slopeDeltaY * smoothT
            sampleZ[i] = cz
            sampleYaw[i] = yaw
            sampleSinYaw[i] = sin(yaw)
            sampleCosYaw[i] = cos(yaw)
            sampleWidth[i] = startWidth + (endWidth - startWidth) * smoothT

            if (i < SAMPLES) {
                val midT = (i + 0.5f) / SAMPLES
                val midYaw = startYaw + yawDelta * (midT * midT * (3f - 2f * midT))
                cx += sin(midYaw) * ds
                cz += cos(midYaw) * ds
                val nextT = (i + 1f) / SAMPLES
                yaw = startYaw + yawDelta * (nextT * nextT * (3f - 2f * nextT))
            }
        }

        endX = sampleX[SAMPLES]
        endY = sampleY[SAMPLES]
        endZ = sampleZ[SAMPLES]
        endYaw = sampleYaw[SAMPLES]

        // Refresh cached crystal world positions
        val out = FloatArray(4)
        for (i in 0 until crystalCount) {
            val c = crystals[i]
            if (!c.active) continue
            evalFrame(c.s, out)
            val rightX = -cos(out[3])
            val rightZ = sin(out[3])
            c.worldX = out[0] + rightX * c.lateral
            c.worldY = out[1] + GameConfig.CRYSTAL_HOVER_Y + c.heightOffset
            c.worldZ = out[2] + rightZ * c.lateral
        }
    }

    /**
     * Evaluate centerline frame at longitudinal s: writes [x, y, z, yaw] into out4.
     */
    fun evalFrame(s: Float, out4: FloatArray) {
        val clamped = s.coerceIn(0f, length)
        val ft = (clamped / length) * SAMPLES
        val idx = ft.toInt().coerceIn(0, SAMPLES - 1)
        val frac = (ft - idx).coerceIn(0f, 1f)
        out4[0] = sampleX[idx] + (sampleX[idx + 1] - sampleX[idx]) * frac
        out4[1] = sampleY[idx] + (sampleY[idx + 1] - sampleY[idx]) * frac
        out4[2] = sampleZ[idx] + (sampleZ[idx + 1] - sampleZ[idx]) * frac
        out4[3] = sampleYaw[idx] + (sampleYaw[idx + 1] - sampleYaw[idx]) * frac
    }

    fun evalWidth(s: Float): Float {
        val clamped = s.coerceIn(0f, length)
        val ft = (clamped / length) * SAMPLES
        val idx = ft.toInt().coerceIn(0, SAMPLES - 1)
        val frac = (ft - idx).coerceIn(0f, 1f)
        return sampleWidth[idx] + (sampleWidth[idx + 1] - sampleWidth[idx]) * frac
    }

    fun evalSlopeSin(s: Float): Float {
        val clamped = s.coerceIn(0f, length)
        val ft = (clamped / length) * SAMPLES
        val idx = ft.toInt().coerceIn(0, SAMPLES - 1)
        val dy = sampleY[idx + 1] - sampleY[idx]
        val ds = length / SAMPLES
        return (dy / ds).coerceIn(-0.4f, 0.4f)
    }

    fun isInsideGap(s: Float): Boolean {
        return hasGap && s > gapStartS && s < gapEndS
    }

    /**
     * Returns the active ObstacleType.PIT if (s, lateral) lies over its elliptical opening.
     */
    fun findPitAt(s: Float, lateral: Float, radiusFactor: Float = 0.84f): ObstacleData? {
        for (i in 0 until obstacleCount) {
            val o = obstacles[i]
            if (!o.active || o.type != ObstacleType.PIT) continue
            val rx = (o.width * 0.5f * radiusFactor).coerceAtLeast(0.3f)
            val rz = (o.length * 0.5f * radiusFactor).coerceAtLeast(0.3f)
            val ds = (s - o.s) / rz
            val dl = (lateral - o.currentLateral) / rx
            if (ds * ds + dl * dl < 1.0f) {
                return o
            }
        }
        return null
    }

    fun addObstacle(): ObstacleData? {
        if (obstacleCount >= MAX_OBSTACLES) return null
        val o = obstacles[obstacleCount++]
        o.reset()
        o.active = true
        return o
    }

    fun addCrystal(s: Float, lateral: Float, heightOffset: Float = 0f, phase: Float = 0f): CrystalData? {
        if (crystalCount >= MAX_CRYSTALS) return null
        val c = crystals[crystalCount++]
        c.reset()
        c.active = true
        c.s = s
        c.lateral = lateral
        c.heightOffset = heightOffset
        c.phase = phase
        return c
    }

    fun updateDynamicObjects(timeSec: Float) {
        for (i in 0 until obstacleCount) {
            obstacles[i].update(timeSec)
        }
    }
}
