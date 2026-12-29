package com.example

import com.example.roll.core.GameConfig
import com.example.roll.physics.BallPhysics
import com.example.roll.physics.BallState
import com.example.roll.physics.CollisionResult
import com.example.roll.physics.CollisionSystem
import com.example.roll.physics.PhysicsStepEvents
import com.example.roll.world.TrackGenerator
import com.example.roll.world.TrackValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos

class RollCoreUnitTest {

    @Test
    fun ballAcceleratesOnHoldAndCoastsToStopOnRelease() {
        val track = TrackGenerator(1234L).apply { reset(1234L, 120f) }
        val ball = BallState().apply { reset(6f) }
        val physics = BallPhysics()
        val events = PhysicsStepEvents()
        physics.syncWorldImmediate(ball, track)

        // Hold for 1.5s -> should accelerate substantially
        repeat(90) {
            physics.step(ball, track, GameConfig.FIXED_DT, isHolding = true, steerDeltaNormalized = 0f, events)
        }
        val peakSpeed = ball.forwardSpeed
        assertTrue("Expected ball to accelerate significantly, got $peakSpeed", peakSpeed > 4.5f)
        assertTrue("Speed should never exceed cap", peakSpeed <= GameConfig.MAX_FORWARD_SPEED + 0.01f)

        // Release for 4.5s -> should coast smoothly down to stop
        repeat(270) {
            physics.step(ball, track, GameConfig.FIXED_DT, isHolding = false, steerDeltaNormalized = 0f, events)
        }
        assertTrue("Expected ball to coast to near-stop, got ${ball.forwardSpeed}", ball.forwardSpeed < 0.1f)
    }

    @Test
    fun ballRollingQuaternionAdvancesProportionallyToDistance() {
        val track = TrackGenerator(999L).apply { reset(999L, 100f) }
        val ball = BallState().apply { reset(6f) }
        val physics = BallPhysics()
        val events = PhysicsStepEvents()
        physics.syncWorldImmediate(ball, track)

        val startDist = ball.distance
        // Take a few gentle forward steps so rotation < PI radians
        repeat(8) {
            physics.step(ball, track, GameConfig.FIXED_DT, isHolding = true, steerDeltaNormalized = 0f, events)
        }
        val traveled = ball.distance - startDist
        val expectedAngle = traveled / GameConfig.BALL_RADIUS
        val actualAngle = 2f * acos(ball.qw.coerceIn(-1f, 1f))
        assertEquals(expectedAngle, actualAngle, 0.05f)
    }

    @Test
    fun trackGeneratorIsInfiniteAndAlwaysValid() {
        val track = TrackGenerator(2026L).apply { reset(2026L, 104f) }
        var dist = 0f
        repeat(40) {
            dist += 40f
            track.ensureAhead(dist, 104f)
            track.recycleBehind(dist)
            assertTrue("Should keep active segments buffered", track.activeSegments.size >= 4)
            assertTrue("Pool should prevent unbounded growth", track.activeSegments.size <= 18)
            track.activeSegments.forEach { seg ->
                assertTrue("Segment ${seg.id} (${seg.type}) failed validation", TrackValidator.validateSegment(seg))
            }
        }
    }

    @Test
    fun validatorRejectsUnreachableGap() {
        assertTrue(TrackValidator.isGapReachable(gapLength = 3.6f, rampHeight = 0.92f, rampLength = 3.2f, assumedSpeed = 6.2f))
        assertFalse(TrackValidator.isGapReachable(gapLength = 15.0f, rampHeight = 0.92f, rampLength = 3.2f, assumedSpeed = 6.2f))
    }

    @Test
    fun crystalCollectionIncrementsAndMarksCollected() {
        val track = TrackGenerator(42L).apply { reset(42L, 104f) }
        val firstSeg = track.activeSegments.first()
        val crystal = firstSeg.crystals.firstOrNull { it.active }
        assertTrue("Intro segment should contain at least one crystal", crystal != null)
        crystal!!

        val ball = BallState().apply {
            reset(firstSeg.startDistance + crystal.s)
            lateral = crystal.lateral
            prevDistance = distance - 0.1f
            prevLateral = lateral
        }
        val collisions = CollisionSystem()
        val result = CollisionResult()
        collisions.checkCollisions(ball, track, result)
        assertEquals(1, result.collectedCrystals)
        assertTrue(crystal.collected)

        // Second check should not double-collect
        collisions.checkCollisions(ball, track, result)
        assertEquals(0, result.collectedCrystals)
    }

    @Test
    fun curbBounceContainsBallWithoutInstantFailure() {
        val track = TrackGenerator(77L).apply { reset(77L, 100f) }
        val ball = BallState().apply {
            reset(8f)
            forwardSpeed = 5f
            lateral = 1.85f
            lateralVelocity = 2.8f
            targetLateral = 2.5f
        }
        val physics = BallPhysics()
        val events = PhysicsStepEvents()
        physics.syncWorldImmediate(ball, track)

        var bounced = false
        repeat(20) {
            physics.step(ball, track, GameConfig.FIXED_DT, isHolding = true, steerDeltaNormalized = 0f, events)
            if (events.hitCurb) bounced = true
            assertFalse("Low curb should bounce, not kill", ball.isFalling)
            assertTrue("Ball must stay inside road half-width", abs(ball.lateral) <= GameConfig.ROAD_WIDTH_STANDARD * 0.5f)
        }
        assertTrue("Expected curb bounce event", bounced)
    }

    @Test
    fun draggingRightMovesBallTowardScreenRight() {
        val track = TrackGenerator(101L).apply { reset(101L, 100f) }
        val ball = BallState().apply { reset(6f) }
        val physics = BallPhysics()
        val events = PhysicsStepEvents()
        physics.syncWorldImmediate(ball, track)
        val startX = ball.worldX

        // Drag finger RIGHT (positive steer delta) while facing +Z
        repeat(20) { i ->
            val delta = if (i < 6) 0.12f else 0f
            physics.step(ball, track, GameConfig.FIXED_DT, isHolding = true, steerDeltaNormalized = delta, events)
        }
        // In OpenGL right-handed space looking down +Z with up +Y, screen RIGHT is -X!
        assertTrue("Dragging right must increase positive lateral offset", ball.lateral > 0.3f)
        assertTrue("Dragging right must decrease worldX (screen right when facing +Z), was $startX now ${ball.worldX}", ball.worldX < startX - 0.3f)
    }
}
