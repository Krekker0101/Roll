package com.example

import com.example.roll.core.GameConfig
import com.example.roll.input.InputController
import com.example.roll.physics.BallPhysics
import com.example.roll.physics.BallState
import com.example.roll.physics.PhysicsStepEvents
import com.example.roll.world.TrackGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class InputControllerUnitTest {

    @Test
    fun subPixelJitterProducesZeroSteeringDrift() {
        val controller = InputController()
        controller.beginPointerTracking(x = 500f, eventTimeMs = 0L, viewWidth = 1000)

        var t = 16L
        repeat(20) { i ->
            val jitter = if (i % 2 == 0) 0.4f else -0.4f
            controller.processMoveSample(x = 500f + jitter, eventTimeMs = t, viewWidth = 1000)
            t += 16L
        }

        assertEquals(0f, controller.state.consumeSteerDelta(), 1e-6f)
        assertEquals(0f, controller.state.consumeSwipeImpulse(), 1e-6f)
    }

    @Test
    fun slowSteadyDragAccumulatesAcrossDeadzoneWithoutLosingMotion() {
        val controller = InputController()
        controller.beginPointerTracking(x = 500f, eventTimeMs = 0L, viewWidth = 1000)

        var x = 500f
        var t = 16L
        repeat(40) {
            x += 0.5f // below 1.2px deadzone per single sample, but 20px total intentional drag
            controller.processMoveSample(x = x, eventTimeMs = t, viewWidth = 1000)
            t += 16L
        }

        val totalDelta = controller.state.consumeSteerDelta()
        assertTrue("Expected ~0.0196 normalized drag delta, got $totalDelta", totalDelta in 0.017f..0.024f)
    }

    @Test
    fun velocityAdaptiveCurveIsSamplingRateIndependent() {
        fun simulateDrag(sampleCount: Int, totalTimeMs: Long): Float {
            val c = InputController()
            val startX = 200f
            val endX = 600f
            val width = 1000
            c.beginPointerTracking(x = startX, eventTimeMs = 0L, viewWidth = width)
            for (i in 1..sampleCount) {
                val frac = i.toFloat() / sampleCount
                val x = startX + (endX - startX) * frac
                val t = (totalTimeMs * frac).toLong()
                c.processMoveSample(x = x, eventTimeMs = t, viewWidth = width)
            }
            return c.state.consumeSteerDelta()
        }

        val delta60Hz = simulateDrag(sampleCount = 15, totalTimeMs = 250L)
        val delta120Hz = simulateDrag(sampleCount = 30, totalTimeMs = 250L)
        assertTrue("Expected fast swipe boost above 1:1 (0.40)", delta60Hz > 0.44f)
        assertTrue("60Hz ($delta60Hz) and 120Hz ($delta120Hz) drags should match closely", abs(delta60Hz - delta120Hz) < 0.03f)
    }

    @Test
    fun fastSwipeTriggersBoundedImpulseWithCooldown() {
        val controller = InputController()
        controller.beginPointerTracking(x = 300f, eventTimeMs = 0L, viewWidth = 1000)

        // Rapid rightward flick (~3.0 viewWidths/sec)
        controller.processMoveSample(x = 350f, eventTimeMs = 16L, viewWidth = 1000)
        controller.processMoveSample(x = 410f, eventTimeMs = 32L, viewWidth = 1000)
        val firstImpulse = controller.state.consumeSwipeImpulse()
        assertTrue("Expected positive swipe impulse, got $firstImpulse", firstImpulse > 0.14f)
        assertTrue("Swipe impulse must stay bounded", firstImpulse <= 0.6f)

        // Continued motion within 140ms cooldown must NOT double-fire
        controller.processMoveSample(x = 470f, eventTimeMs = 48L, viewWidth = 1000)
        controller.processMoveSample(x = 530f, eventTimeMs = 64L, viewWidth = 1000)
        assertEquals(0f, controller.state.consumeSwipeImpulse(), 1e-6f)
    }

    @Test
    fun directionReversalIsImmediateAndPhysicsSmoothsBurstDeltas() {
        val controller = InputController()
        controller.beginPointerTracking(x = 500f, eventTimeMs = 0L, viewWidth = 1000)
        controller.processMoveSample(x = 500.9f, eventTimeMs = 16L, viewWidth = 1000) // tiny right residual
        controller.processMoveSample(x = 497.0f, eventTimeMs = 32L, viewWidth = 1000) // immediate left move
        val revDelta = controller.state.consumeSteerDelta()
        assertTrue("Direction reversal should emit negative delta immediately, got $revDelta", revDelta < -0.002f)

        val track = TrackGenerator(101L).apply { reset(101L, drawDistance = 100f) }
        val ball = BallState().apply { reset(6f) }
        val physics = BallPhysics()
        val events = PhysicsStepEvents()
        physics.syncWorldImmediate(ball, track)

        // Single burst drag + swipe impulse should move smoothly across frames without snapping
        physics.step(
            ball = ball,
            track = track,
            dt = GameConfig.FIXED_DT,
            isHolding = true,
            steerDeltaNormalized = 0.25f,
            events = events,
            swipeImpulseNormalized = 0.22f,
        )
        val afterStep1 = ball.targetLateral
        assertTrue("Step 1 should apply most of burst immediately", afterStep1 > 0.4f)
        assertTrue("Residual delta should carry smoothly into next step", ball.pendingSteerDelta > 0.01f)

        repeat(15) {
            physics.step(
                ball = ball,
                track = track,
                dt = GameConfig.FIXED_DT,
                isHolding = true,
                steerDeltaNormalized = 0f,
                events = events,
            )
        }
        assertEquals(0f, ball.pendingSteerDelta, 1e-4f)
        assertTrue("Ball should smoothly glide right toward target", ball.lateral > 0.8f)

        controller.reset()
        assertEquals(0f, controller.state.steerVelocity, 1e-6f)
        assertEquals(0f, controller.state.consumeSteerDelta(), 1e-6f)
        assertEquals(0f, controller.state.consumeSwipeImpulse(), 1e-6f)
    }
}
