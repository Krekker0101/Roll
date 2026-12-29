package com.example.roll.physics

import com.example.roll.core.GameConfig
import com.example.roll.core.TrackModifier
import com.example.roll.world.CurbType
import com.example.roll.world.ObstacleType
import com.example.roll.world.TrackGenerator
import com.example.roll.world.TrackSegment
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

data class PhysicsStepEvents(
    var hitCurb: Boolean = false,
    var curbNormalX: Float = 0f,
    var curbImpactSpeed: Float = 0f,
    var launchedRamp: Boolean = false,
    var landed: Boolean = false,
    var landingSpeed: Float = 0f,
    var startedFalling: Boolean = false,
    var fellInPit: Boolean = false,
) {
    fun clear() {
        hitCurb = false
        curbNormalX = 0f
        curbImpactSpeed = 0f
        launchedRamp = false
        landed = false
        landingSpeed = 0f
        startedFalling = false
        fellInPit = false
    }
}

class BallPhysics {
    fun step(
        ball: BallState,
        track: TrackGenerator,
        dt: Float,
        isHolding: Boolean,
        steerDeltaNormalized: Float,
        events: PhysicsStepEvents,
        modifiers: Set<TrackModifier> = emptySet(),
        worldTimeSec: Float = 0f,
        weatherGripMultiplier: Float = 1.0f,
        weatherCoastMultiplier: Float = 1.0f,
        swipeImpulseNormalized: Float = 0f,
    ) {
        events.clear()
        ball.snapshotPrevious()

        if (ball.curbHitCooldown > 0f) {
            ball.curbHitCooldown = (ball.curbHitCooldown - dt).coerceAtLeast(0f)
        }

        val seg = track.findSegmentAtDistance(ball.distance) ?: return
        val localS = (ball.distance - seg.startDistance).coerceIn(0f, seg.length)
        val slopeSin = seg.evalSlopeSin(localS)
        val slopeGravity = GameConfig.GRAVITY * slopeSin * 0.48f
        val speedCap = track.speedCapAt(ball.distance)

        // Falling state: ball continues forward ballistically under gravity
        if (ball.isFalling) {
            ball.fallTimer += dt
            ball.verticalVelocity -= GameConfig.GRAVITY * dt
            ball.heightOffset += ball.verticalVelocity * dt
            ball.distance += ball.forwardSpeed * dt
            ball.lateral += ball.lateralVelocity * dt
            ball.forwardSpeed = (ball.forwardSpeed - 0.6f * dt).coerceAtLeast(0f)
            updateWorldPositionAndSpin(ball, track, dt)
            return
        }

        // Longitudinal acceleration model (ТЗ section 4.2)
        val holdAccel = if (modifiers.contains(TrackModifier.HYPER_PACE)) {
            GameConfig.ACCEL_HOLD * 1.25f
        } else {
            GameConfig.ACCEL_HOLD
        }
        val coastDecel = GameConfig.DECEL_COAST * weatherCoastMultiplier.coerceIn(0.82f, 1.10f)
        val accel = if (isHolding) {
            holdAccel - GameConfig.ROLLING_RESISTANCE - slopeGravity
        } else {
            -coastDecel - GameConfig.ROLLING_RESISTANCE - slopeGravity
        }
        ball.forwardSpeed = (ball.forwardSpeed + accel * dt).coerceIn(0f, speedCap)

        // If ball stops completely on flat ground while not holding, zero out tiny jitter
        if (!isHolding && ball.forwardSpeed < 0.04f) {
            ball.forwardSpeed = 0f
        }

        // Smooth lateral target steering with fast exponential delta distribution
        // so bursty touch events glide silkily across fixed-timestep physics frames
        val roadW = seg.evalWidth(localS)
        val halfRoad = roadW * 0.5f
        val maxTarget = halfRoad + 0.35f
        val steerScale = roadW * 1.42f

        if (abs(steerDeltaNormalized) > 1e-6f) {
            // Instant reversal cancels stale residual tail so changing lanes feels razor sharp
            if (ball.pendingSteerDelta != 0f && (steerDeltaNormalized > 0f) != (ball.pendingSteerDelta > 0f)) {
                ball.pendingSteerDelta = 0f
            }
            ball.pendingSteerDelta = (ball.pendingSteerDelta + steerDeltaNormalized).coerceIn(-2.5f, 2.5f)
        }

        val hasPendingSteer = abs(ball.pendingSteerDelta) > 1e-5f
        if (hasPendingSteer) {
            val blend = 1f - exp(-dt * 48f)
            val stepDelta = if (abs(ball.pendingSteerDelta) < 0.002f) {
                ball.pendingSteerDelta
            } else {
                ball.pendingSteerDelta * blend
            }
            ball.pendingSteerDelta -= stepDelta
            ball.targetLateral = (ball.targetLateral + stepDelta * steerScale).coerceIn(-maxTarget, maxTarget)
        } else {
            ball.pendingSteerDelta = 0f
            if (!isHolding) {
                // Smoothly relax target toward current position on release
                ball.targetLateral += (ball.lateral - ball.targetLateral) * (3.5f * dt)
            }
        }

        val err = ball.targetLateral - ball.lateral
        val isSlick = modifiers.contains(TrackModifier.SLICK_ROAD)
        val baseDamping = if (isSlick) GameConfig.LATERAL_DAMPING * 0.58f else GameConfig.LATERAL_DAMPING
        val damping = baseDamping * weatherGripMultiplier.coerceIn(0.80f, 1.10f)
        val maxLatSpeed = if (isSlick) GameConfig.MAX_LATERAL_SPEED * 1.12f else GameConfig.MAX_LATERAL_SPEED
        val windAccel = if (modifiers.contains(TrackModifier.CROSSWIND) && ball.forwardSpeed > 0.8f) {
            sin(worldTimeSec * 0.85f) * 3.1f + sin(worldTimeSec * 0.37f) * 1.4f
        } else {
            0f
        }
        val latAccel = (err * GameConfig.LATERAL_TARGET_GAIN - ball.lateralVelocity * damping + windAccel)
            .coerceIn(-GameConfig.LATERAL_ACCEL * 2.4f, GameConfig.LATERAL_ACCEL * 2.4f)
        var nextLatVel = ball.lateralVelocity + latAccel * dt

        // Crisp bounded velocity impulse on fast horizontal swipe / flick gestures
        if (abs(swipeImpulseNormalized) > 1e-4f) {
            val impulse = swipeImpulseNormalized.coerceIn(-0.9f, 0.9f)
            nextLatVel += impulse * roadW * 1.45f
            ball.targetLateral = (ball.targetLateral + impulse * roadW * 0.38f).coerceIn(-maxTarget, maxTarget)
        }
        ball.lateralVelocity = nextLatVel.coerceIn(-maxLatSpeed, maxLatSpeed)

        // Integrate forward & lateral movement
        val prevLat = ball.lateral
        ball.distance += ball.forwardSpeed * dt
        ball.lateral += ball.lateralVelocity * dt

        // Re-evaluate segment after moving forward
        val nextSeg = track.findSegmentAtDistance(ball.distance) ?: seg
        val nextS = (ball.distance - nextSeg.startDistance).coerceIn(0f, nextSeg.length)
        val nextRoadW = nextSeg.evalWidth(nextS)
        val nextHalf = nextRoadW * 0.5f
        val safeEdge = nextHalf - GameConfig.BALL_RADIUS

        // Check ramp contact for smooth upward roll & automatic jump launch
        var onRampNow = false
        var rampSurfaceY = 0f
        for (i in 0 until nextSeg.obstacleCount) {
            val o = nextSeg.obstacles[i]
            if (!o.active || o.type != ObstacleType.RAMP) continue
            val halfL = o.length * 0.5f
            val halfW = o.width * 0.5f
            val inWidth = kotlin.math.abs(ball.lateral - o.currentLateral) <= halfW + GameConfig.BALL_RADIUS * 0.45f
            if (inWidth && nextS >= o.s - halfL && nextS <= o.s + halfL + 0.15f) {
                val t = ((nextS - (o.s - halfL)) / o.length).coerceIn(0f, 1f)
                rampSurfaceY = o.height * t
                onRampNow = true
                if (ball.heightOffset <= rampSurfaceY + 0.18f) {
                    ball.heightOffset = rampSurfaceY
                    ball.isGrounded = true
                    ball.verticalVelocity = ball.forwardSpeed * (o.height / o.length) * 1.15f
                }
            }
        }

        // Launch cleanly when leaving the top lip of a ramp!
        if (ball.isOnRamp && !onRampNow && ball.isGrounded) {
            ball.isGrounded = false
            ball.verticalVelocity = ball.verticalVelocity.coerceAtLeast(ball.forwardSpeed * 0.42f)
            events.launchedRamp = true
        }
        ball.isOnRamp = onRampNow

        // Vertical jump / gap / pit / ground resolution
        val overGap = nextSeg.isInsideGap(nextS)
        val overPit = if (!onRampNow && ball.heightOffset <= 0.14f) nextSeg.findPitAt(nextS, ball.lateral, radiusFactor = 0.88f) else null
        val overVoid = overGap || (overPit != null)
        if (!ball.isGrounded || (overVoid && !onRampNow)) {
            if (ball.isGrounded && overVoid) {
                ball.isGrounded = false
                if (overPit != null) {
                    // Gently nudge ball toward pit center so it visibly drops inside the shaft
                    ball.lateralVelocity += (overPit.currentLateral - ball.lateral) * 6.5f * dt
                    ball.forwardSpeed *= 0.45f
                    ball.verticalVelocity = ball.verticalVelocity.coerceAtMost(-1.8f)
                }
            }
            ball.verticalVelocity -= GameConfig.GRAVITY * dt
            ball.heightOffset += ball.verticalVelocity * dt

            if (overPit != null) {
                ball.forwardSpeed *= (1f - 3.0f * dt).coerceAtLeast(0f)
                ball.lateralVelocity *= (1f - 3.5f * dt).coerceAtLeast(0f)
            }

            if (!overVoid && ball.heightOffset <= 0f && ball.verticalVelocity <= 0f) {
                if (kotlin.math.abs(ball.lateral) <= nextHalf + GameConfig.BALL_RADIUS * 0.35f && ball.heightOffset > -0.7f) {
                    if (ball.verticalVelocity < -1.5f) {
                        events.landed = true
                        events.landingSpeed = -ball.verticalVelocity
                    }
                    ball.heightOffset = 0f
                    ball.verticalVelocity = 0f
                    ball.isGrounded = true
                }
            }

            val fallThreshold = if (overPit != null) -0.32f else -0.55f
            if (ball.heightOffset < fallThreshold) {
                ball.isFalling = true
                events.startedFalling = true
                events.fellInPit = (overPit != null)
                if (overPit != null) {
                    ball.forwardSpeed *= 0.25f
                }
            }
        } else {
            if (!onRampNow) {
                ball.heightOffset = 0f
                ball.verticalVelocity = 0f
            }
        }

        // Curbs vs unprotected drop-off edges (skip tight curb bounce while jumping high)
        if (!ball.isFalling && ball.heightOffset < 0.45f) {
            // Right edge (+lateral -> screen RIGHT)
            if (ball.lateral > safeEdge) {
                if (nextSeg.curbRight != CurbType.NONE) {
                    ball.lateral = safeEdge
                    ball.targetLateral = ball.targetLateral.coerceAtMost(safeEdge)
                    if (ball.lateralVelocity > 0.35f) {
                        val impact = ball.lateralVelocity
                        ball.lateralVelocity = -ball.lateralVelocity * GameConfig.CURB_BOUNCE_RESTITUTION
                        ball.forwardSpeed *= GameConfig.CURB_SPEED_PENALTY
                        if (ball.curbHitCooldown <= 0f) {
                            events.hitCurb = true
                            events.curbNormalX = 1f
                            events.curbImpactSpeed = impact
                            ball.curbHitCooldown = 0.16f
                        }
                    } else {
                        ball.lateralVelocity = 0f
                    }
                } else if (ball.lateral > nextHalf + GameConfig.BALL_RADIUS * 0.4f) {
                    ball.isFalling = true
                    ball.isGrounded = false
                    events.startedFalling = true
                }
            }

            // Left edge (-lateral -> screen LEFT)
            if (ball.lateral < -safeEdge) {
                if (nextSeg.curbLeft != CurbType.NONE) {
                    ball.lateral = -safeEdge
                    ball.targetLateral = ball.targetLateral.coerceAtLeast(-safeEdge)
                    if (ball.lateralVelocity < -0.35f) {
                        val impact = -ball.lateralVelocity
                        ball.lateralVelocity = -ball.lateralVelocity * GameConfig.CURB_BOUNCE_RESTITUTION
                        ball.forwardSpeed *= GameConfig.CURB_SPEED_PENALTY
                        if (ball.curbHitCooldown <= 0f) {
                            events.hitCurb = true
                            events.curbNormalX = -1f
                            events.curbImpactSpeed = impact
                            ball.curbHitCooldown = 0.16f
                        }
                    } else {
                        ball.lateralVelocity = 0f
                    }
                } else if (ball.lateral < -(nextHalf + GameConfig.BALL_RADIUS * 0.4f)) {
                    ball.isFalling = true
                    ball.isGrounded = false
                    events.startedFalling = true
                }
            }
        }

        // Prevent NaN / drift if ball bounced gently off curb
        if (kotlin.math.abs(ball.lateral - prevLat) > 1.5f) {
            ball.lateral = prevLat
        }

        updateWorldPositionAndSpin(ball, track, dt)
    }

    private fun updateWorldPositionAndSpin(ball: BallState, track: TrackGenerator, dt: Float) {
        val seg: TrackSegment = track.findSegmentAtDistance(ball.distance) ?: return
        val localS = (ball.distance - seg.startDistance).coerceIn(0f, seg.length)
        seg.evalFrame(localS, ball.tmpFrame)
        val cx = ball.tmpFrame[0]
        val cy = ball.tmpFrame[1]
        val cz = ball.tmpFrame[2]
        val yaw = ball.tmpFrame[3]
        ball.trackYaw = yaw

        val rightX = -cos(yaw)
        val rightZ = sin(yaw)

        val newX = cx + rightX * ball.lateral
        val newY = cy + GameConfig.BALL_RADIUS + ball.heightOffset
        val newZ = cz + rightZ * ball.lateral

        val dx = newX - ball.prevWorldX
        val dz = newZ - ball.prevWorldZ
        val horizDist = sqrt(dx * dx + dz * dz)

        ball.worldX = newX
        ball.worldY = newY
        ball.worldZ = newZ

        // Physical rolling rotation proportional to traveledDistance / ballRadius (ТЗ section 4.3)
        if (horizDist > 1e-5f && (ball.isGrounded || ball.isFalling)) {
            val rollScale = if (ball.isGrounded) 1.0f else 0.55f
            val dirX = dx / horizDist
            val dirZ = dz / horizDist
            // Right-hand roll axis = up (0, 1, 0) × dir = (dirZ, 0, -dirX)
            val axisX = dirZ
            val axisZ = -dirX
            val angle = (horizDist / GameConfig.BALL_RADIUS) * rollScale
            ball.applyRollRotation(axisX, 0f, axisZ, angle)
        }
    }

    fun syncWorldImmediate(ball: BallState, track: TrackGenerator) {
        val seg = track.findSegmentAtDistance(ball.distance) ?: return
        val localS = (ball.distance - seg.startDistance).coerceIn(0f, seg.length)
        seg.evalFrame(localS, ball.tmpFrame)
        val yaw = ball.tmpFrame[3]
        val rightX = -cos(yaw)
        val rightZ = sin(yaw)
        ball.trackYaw = yaw
        ball.worldX = ball.tmpFrame[0] + rightX * ball.lateral
        ball.worldY = ball.tmpFrame[1] + GameConfig.BALL_RADIUS + ball.heightOffset
        ball.worldZ = ball.tmpFrame[2] + rightZ * ball.lateral
        ball.snapshotPrevious()
    }
}
