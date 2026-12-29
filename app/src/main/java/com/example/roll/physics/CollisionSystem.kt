package com.example.roll.physics

import com.example.roll.core.GameConfig
import com.example.roll.world.ObstacleType
import com.example.roll.world.TrackGenerator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class CollisionResult {
    var hitHazard = false
    var hitRotatingBeam = false
    var hitBarrier = false
    var hitSide = 0f // -1 = obstacle hit on left, +1 = right, 0 = center
    var hitImpactSpeed = 0f
    var nearMiss = false
    var nearMissClearance = 0f
    var nearMissType = ObstacleType.NONE
    var nearMissSide = 0f // -1 = obstacle on left, +1 = obstacle on right
    var collectedCrystals = 0
    var lastCrystalX = 0f
    var lastCrystalY = 0f
    var lastCrystalZ = 0f

    fun clear() {
        hitHazard = false
        hitRotatingBeam = false
        hitBarrier = false
        hitSide = 0f
        hitImpactSpeed = 0f
        nearMiss = false
        nearMissClearance = 0f
        nearMissType = ObstacleType.NONE
        nearMissSide = 0f
        collectedCrystals = 0
    }
}

/**
 * FPS-independent swept collision detection between the rolling sphere and:
 * - Static / moving blocks & barriers (Sphere vs AABB in track-local coordinates)
 * - Rotating beams (Sphere vs OBB in beam-local coordinates)
 * - Collectible crystals (Sphere vs Sphere)
 */
class CollisionSystem {
    private val r = GameConfig.BALL_RADIUS

    fun checkCollisions(
        ball: BallState,
        track: TrackGenerator,
        result: CollisionResult,
    ) {
        result.clear()
        if (ball.isFalling) return

        val d0 = ball.prevDistance
        val d1 = ball.distance
        val l0 = ball.prevLateral
        val l1 = ball.lateral
        val travel = abs(d1 - d0) + abs(l1 - l0)
        // Sub-step swept checks so high-speed ball never tunnels through thin barriers
        val subSteps = (travel / 0.22f).toInt().coerceIn(1, 4)

        val segs = track.activeSegments
        for (si in 0 until segs.size) {
            val seg = segs[si]
            val segEnd = seg.startDistance + seg.length
            if (segEnd < d0 - 1.5f || seg.startDistance > d1 + 1.5f) continue

            // Crystal pickups
            for (ci in 0 until seg.crystalCount) {
                val c = seg.crystals[ci]
                if (!c.active || c.collected) continue
                val cDist = seg.startDistance + c.s
                if (cDist < d0 - 1.2f || cDist > d1 + 1.2f) continue

                val dy = ball.heightOffset - c.heightOffset - 0.15f
                if (abs(dy) > 1.05f) continue

                val ds = d1 - cDist
                val dl = l1 - c.lateral
                val distSq = ds * ds + dl * dl
                if (distSq <= GameConfig.CRYSTAL_COLLECT_RADIUS * GameConfig.CRYSTAL_COLLECT_RADIUS) {
                    c.collected = true
                    result.collectedCrystals++
                    result.lastCrystalX = c.worldX
                    result.lastCrystalY = c.worldY
                    result.lastCrystalZ = c.worldZ
                }
            }

            // Hazard collisions
            for (oi in 0 until seg.obstacleCount) {
                val o = seg.obstacles[oi]
                if (!o.active || o.type == ObstacleType.RAMP || o.type == ObstacleType.PIT) continue

                // Height clearance check (ball soaring over obstacle via ramp passes safely!)
                if (ball.heightOffset > o.height - 0.08f) continue

                val oDist = seg.startDistance + o.s
                if (oDist < d0 - 2.2f || oDist > d1 + 2.2f) continue

                // Slightly forgiving inner hitbox (90%) for fair, polished arcade feel
                val halfW = o.width * 0.45f
                val halfL = o.length * 0.45f

                for (step in 1..subSteps) {
                    val t = step.toFloat() / subSteps
                    val sampleDist = d0 + (d1 - d0) * t
                    val sampleLat = l0 + (l1 - l0) * t
                    val relS = sampleDist - oDist
                    val relL = sampleLat - o.currentLateral

                    val hit = when (o.type) {
                        ObstacleType.STATIC_BLOCK,
                        ObstacleType.MOVING_BARRIER,
                        ObstacleType.MOVING_BLOCK -> {
                            sphereVsBox2D(relL, relS, halfW, halfL, r * 0.88f)
                        }
                        ObstacleType.ROTATING_BEAM -> {
                            val cosA = cos(-o.rotAngle)
                            val sinA = sin(-o.rotAngle)
                            val localX = relL * cosA - relS * sinA
                            val localZ = relL * sinA + relS * cosA
                            sphereVsBox2D(localX, localZ, halfW, halfL, r * 0.86f)
                        }
                        else -> false
                    }

                    if (hit) {
                        result.hitHazard = true
                        result.hitRotatingBeam = (o.type == ObstacleType.ROTATING_BEAM)
                        result.hitBarrier = (o.type == ObstacleType.MOVING_BARRIER)
                        result.hitSide = when {
                            relL > 0.14f -> -1f // obstacle is to ball's left
                            relL < -0.14f -> 1f // obstacle is to ball's right
                            else -> 0f
                        }
                        result.hitImpactSpeed = sqrt(ball.forwardSpeed * ball.forwardSpeed + ball.lateralVelocity * ball.lateralVelocity)
                        o.hitTriggered = true
                        return
                    }
                }

                // Near-miss pass-by check (fires once when ball clears obstacle tightly at speed)
                if (!o.hitTriggered && ball.forwardSpeed > 5.0f && d0 < oDist && d1 >= oDist) {
                    val relL = l1 - o.currentLateral
                    val clearance = if (o.type == ObstacleType.ROTATING_BEAM) {
                        val cosA = cos(-o.rotAngle)
                        val sinA = sin(-o.rotAngle)
                        val localX = relL * cosA
                        val localZ = relL * sinA
                        val dx = (abs(localX) - halfW).coerceAtLeast(0f)
                        val dz = (abs(localZ) - halfL).coerceAtLeast(0f)
                        sqrt(dx * dx + dz * dz) - r
                    } else {
                        abs(relL) - halfW - r
                    }
                    if (clearance > 0f && clearance < 0.85f) {
                        result.nearMiss = true
                        result.nearMissClearance = clearance
                        result.nearMissType = o.type
                        result.nearMissSide = if (relL >= 0f) -1f else 1f
                        o.hitTriggered = true
                    }
                }
            }
        }
    }

    private fun sphereVsBox2D(px: Float, pz: Float, halfX: Float, halfZ: Float, radius: Float): Boolean {
        val closestX = px.coerceIn(-halfX, halfX)
        val closestZ = pz.coerceIn(-halfZ, halfZ)
        val dx = px - closestX
        val dz = pz - closestZ
        return (dx * dx + dz * dz) <= (radius * radius)
    }
}
