package com.example.roll.world

import com.example.roll.core.GameConfig
import kotlin.math.abs

/**
 * Validates that every generated segment has:
 * 1) Enough safe corridor width for the ball to pass every static obstacle
 * 2) Compatible yaw limit (keeps the track sweeping gracefully without doubling back)
 * 3) Physically reachable ramp gap jump distance for typical play speeds
 *
 * If validation fails, the generator safely falls back to a clean straight segment.
 */
object TrackValidator {
    private const val MIN_CORRIDOR = GameConfig.BALL_RADIUS * GameConfig.MIN_SAFE_CORRIDOR_FACTOR
    private const val MAX_CUMULATIVE_YAW = 0.72f // ~41 degrees left/right so track stays readable forward

    fun isYawCompatible(currentYaw: Float, yawDelta: Float): Boolean {
        return abs(currentYaw + yawDelta) <= MAX_CUMULATIVE_YAW
    }

    fun isGapReachable(
        gapLength: Float,
        rampHeight: Float,
        rampLength: Float,
        assumedSpeed: Float = 6.2f,
    ): Boolean {
        if (rampLength <= 0.1f || rampHeight <= 0.1f) return false
        val slopeTan = (rampHeight / rampLength).coerceAtMost(0.60f)
        val vy = assumedSpeed * slopeTan * 1.15f
        // Exact projectile flight time from launch height y0 = rampHeight to deck y = 0
        val disc = vy * vy + 2f * GameConfig.GRAVITY * rampHeight
        val airTime = (vy + kotlin.math.sqrt(disc)) / GameConfig.GRAVITY
        val maxDistance = assumedSpeed * airTime
        return gapLength <= maxDistance * 0.88f
    }

    fun validateSegment(segment: TrackSegment): Boolean {
        // Road width sanity
        if (segment.startWidth < GameConfig.ROAD_WIDTH_VERY_NARROW - 0.05f ||
            segment.endWidth < GameConfig.ROAD_WIDTH_VERY_NARROW - 0.05f
        ) return false

        // Validate gap jump reachability
        if (segment.hasGap) {
            val gapLen = segment.gapEndS - segment.gapStartS
            var foundRamp = false
            for (i in 0 until segment.obstacleCount) {
                val o = segment.obstacles[i]
                if (o.active && o.type == ObstacleType.RAMP) {
                    if (!isGapReachable(gapLen, o.height, o.length, assumedSpeed = 5.8f)) {
                        return false
                    }
                    foundRamp = true
                }
            }
            if (!foundRamp) return false
        }

        // Validate each static obstacle or pit leaves a clear corridor on at least one side
        for (i in 0 until segment.obstacleCount) {
            val o = segment.obstacles[i]
            if (!o.active || (o.type != ObstacleType.STATIC_BLOCK && o.type != ObstacleType.PIT)) continue
            val roadW = segment.evalWidth(o.s)
            val halfRoad = roadW * 0.5f
            val obsLeft = o.baseLateral - o.width * 0.5f
            val obsRight = o.baseLateral + o.width * 0.5f
            val leftGap = obsLeft - (-halfRoad)
            val rightGap = halfRoad - obsRight
            if (leftGap < MIN_CORRIDOR && rightGap < MIN_CORRIDOR) {
                return false
            }
        }

        return true
    }
}
