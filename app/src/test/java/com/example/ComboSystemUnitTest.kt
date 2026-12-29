package com.example

import com.example.roll.core.BallTrail
import com.example.roll.core.ComboSystem
import com.example.roll.core.ComboTrailTier
import com.example.roll.core.GameConfig
import com.example.roll.core.NearMissTier
import com.example.roll.physics.BallState
import com.example.roll.physics.CollisionResult
import com.example.roll.physics.CollisionSystem
import com.example.roll.render.EffectsSystem
import com.example.roll.world.ObstacleType
import com.example.roll.world.TrackGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComboSystemUnitTest {

    @Test
    fun tiers_followClearanceThresholds() {
        assertEquals(NearMissTier.INSANE, NearMissTier.fromClearance(0.05f))
        assertEquals(NearMissTier.INSANE, NearMissTier.fromClearance(0.19f))
        assertEquals(NearMissTier.RAZOR, NearMissTier.fromClearance(0.20f))
        assertEquals(NearMissTier.RAZOR, NearMissTier.fromClearance(0.43f))
        assertEquals(NearMissTier.TIGHT, NearMissTier.fromClearance(0.44f))
        assertEquals(NearMissTier.TIGHT, NearMissTier.fromClearance(0.84f))
    }

    @Test
    fun multiplier_escalatesAndCapsAtFive() {
        assertEquals(1.0f, ComboSystem.multiplierForCombo(0), 0.001f)
        assertEquals(1.0f, ComboSystem.multiplierForCombo(1), 0.001f)
        assertEquals(1.5f, ComboSystem.multiplierForCombo(2), 0.001f)
        assertEquals(2.0f, ComboSystem.multiplierForCombo(3), 0.001f)
        assertEquals(5.0f, ComboSystem.multiplierForCombo(9), 0.001f)
        assertEquals(5.0f, ComboSystem.multiplierForCombo(20), 0.001f)
    }

    @Test
    fun registerNearMiss_appliesTypeBonusAndMultiplierAndTracksMax() {
        val combo = ComboSystem()
        val first = combo.registerNearMiss(0.60f, ObstacleType.STATIC_BLOCK, 0.5f, 0.4f)
        assertEquals(25, first)
        assertEquals(1, combo.comboCount)
        assertEquals(1.0f, combo.multiplier, 0.001f)

        // 2nd dodge: 1.5x multiplier, MOVING_BARRIER (+10), RAZOR (50) => 60 * 1.5 = 90
        val second = combo.registerNearMiss(0.30f, ObstacleType.MOVING_BARRIER, 0.4f, 0.45f)
        assertEquals(90, second)
        assertEquals(2, combo.comboCount)
        assertEquals(1.5f, combo.multiplier, 0.001f)

        // 3rd dodge: 2.0x multiplier, ROTATING_BEAM (+20), INSANE (85) => 105 * 2.0 = 210
        val third = combo.registerNearMiss(0.10f, ObstacleType.ROTATING_BEAM, 0.6f, 0.42f)
        assertEquals(210, third)
        assertEquals(3, combo.comboCount)
        assertEquals(3, combo.maxComboCount)
        assertEquals(2.0f, combo.multiplier, 0.001f)
        assertEquals(25 + 90 + 210, combo.totalBonusPoints)
        assertEquals(3, combo.snapshotPopups().size)
    }

    @Test
    fun update_expiresComboAfterWindowAndCleansPopups() {
        val combo = ComboSystem()
        combo.registerNearMiss(0.6f, ObstacleType.STATIC_BLOCK, 0.5f, 0.5f)
        assertTrue(combo.timerNormalized > 0.99f)

        // Advance past popup duration (0.90s) but inside combo window (3.6f)
        assertTrue(combo.update(1.2f))
        assertEquals(0, combo.activePopupCount)
        assertEquals(1, combo.comboCount)
        assertTrue(combo.timerNormalized in 0.60f..0.72f)

        // Expire remaining combo window
        assertTrue(combo.update(2.5f))
        assertEquals(0, combo.comboCount)
        assertEquals(1.0f, combo.multiplier, 0.001f)
        assertEquals(0f, combo.timerNormalized, 0.001f)

        // Idle update reports no visual change
        assertFalse(combo.update(0.1f))
    }

    @Test
    fun breakCombo_keepsRunTotalsAndResetsStreak() {
        val combo = ComboSystem()
        combo.registerNearMiss(0.3f, ObstacleType.STATIC_BLOCK, 0.5f, 0.5f)
        combo.registerNearMiss(0.3f, ObstacleType.STATIC_BLOCK, 0.5f, 0.5f)
        val earned = combo.totalBonusPoints
        assertTrue(earned > 0)

        combo.breakCombo()
        assertEquals(0, combo.comboCount)
        assertEquals(1.0f, combo.multiplier, 0.001f)
        assertEquals(2, combo.maxComboCount)
        assertEquals(earned, combo.totalBonusPoints)

        combo.reset()
        assertEquals(0, combo.maxComboCount)
        assertEquals(0, combo.totalBonusPoints)
        assertEquals(0, combo.activePopupCount)
    }

    @Test
    fun popupPool_capsAtMaxPopupsWithoutOverflow() {
        val combo = ComboSystem(maxPopups = 8)
        for (i in 0 until 15) {
            combo.registerNearMiss(0.5f, ObstacleType.STATIC_BLOCK, 0.5f, 0.5f)
        }
        assertEquals(8, combo.activePopupCount)
        assertEquals(8, combo.snapshotPopups().size)
        assertEquals(15, combo.comboCount)
        assertEquals(5.0f, combo.multiplier, 0.001f)
    }

    @Test
    fun collisionSystem_reportsNearMissClearanceTypeAndSide() {
        val track = TrackGenerator(seed = 42L)
        track.reset(seed = 42L, drawDistance = 120f)
        val seg = track.activeSegments.first()
        seg.obstacleCount = 1
        val obs = seg.obstacles[0]
        obs.active = true
        obs.hitTriggered = false
        obs.type = ObstacleType.MOVING_BARRIER
        obs.s = 10f
        obs.currentLateral = 0f
        obs.width = 1.6f
        obs.length = 0.8f
        obs.height = 1.2f
        obs.rotAngle = 0f

        val oDist = seg.startDistance + obs.s
        val halfW = obs.width * 0.45f
        val ballRightLat = halfW + GameConfig.BALL_RADIUS + 0.30f

        val ball = BallState().apply {
            reset(startDistance = oDist - 0.5f)
            prevDistance = oDist - 0.5f
            distance = oDist + 0.2f
            prevLateral = ballRightLat
            lateral = ballRightLat
            forwardSpeed = 12f
            heightOffset = 0f
            isFalling = false
        }

        val result = CollisionResult()
        CollisionSystem().checkCollisions(ball, track, result)
        assertFalse(result.hitHazard)
        assertTrue(result.nearMiss)
        assertEquals(ObstacleType.MOVING_BARRIER, result.nearMissType)
        assertEquals(0.30f, result.nearMissClearance, 0.02f)
        assertEquals(-1f, result.nearMissSide, 0.001f) // obstacle on left of ball

        // Pass tightly on the opposite side (obstacle on right of ball -> +1f)
        obs.hitTriggered = false
        ball.prevLateral = -ballRightLat
        ball.lateral = -ballRightLat
        CollisionSystem().checkCollisions(ball, track, result)
        assertTrue(result.nearMiss)
        assertEquals(1f, result.nearMissSide, 0.001f)
    }

    @Test
    fun comboTrailTier_mapsAllMultiplierBands() {
        assertEquals(ComboTrailTier.NONE, ComboTrailTier.fromCombo(0, 1.0f))
        assertEquals(ComboTrailTier.TURQUOISE, ComboTrailTier.fromCombo(1, 1.0f))
        assertEquals(ComboTrailTier.TURQUOISE, ComboTrailTier.fromCombo(2, 1.5f))
        assertEquals(ComboTrailTier.BLUE, ComboTrailTier.fromCombo(3, 2.0f))
        assertEquals(ComboTrailTier.BLUE, ComboTrailTier.fromCombo(5, 3.0f))
        assertEquals(ComboTrailTier.ORANGE, ComboTrailTier.fromCombo(6, 3.5f))
        assertEquals(ComboTrailTier.ORANGE, ComboTrailTier.fromCombo(8, 4.5f))
        assertEquals(ComboTrailTier.OVERDRIVE, ComboTrailTier.fromCombo(9, 5.0f))
    }

    @Test
    fun effectsTrail_shiftsColorAndPromotesAdditiveGlowForComboTiers() {
        val fx = EffectsSystem(maxParticles = 128)
        val mist = BallTrail.byId("mist")
        assertFalse(mist.isAdditive)

        // Advance into Overdrive (5.0x) with default non-additive Mist trail
        for (i in 0 until 40) {
            fx.emitSpeedTrail(
                dt = 0.016f,
                x = 0f,
                y = 0.38f,
                z = i * 0.2f,
                speedRatio = 0.72f,
                trail = mist,
                trackYaw = 0f,
                comboTier = ComboTrailTier.OVERDRIVE,
                qualityScale = 1.0f,
            )
            fx.update(0.016f)
        }

        assertTrue(fx.currentComboBlend > 0.90f)
        assertTrue(fx.additiveCount > 0)
        // Red channel should have shifted strongly toward crimson Overdrive primary
        assertTrue(fx.currentTrailColorR > 0.85f)
        assertTrue(fx.currentTrailColorG < 0.45f)
        assertTrue(fx.activeCount <= fx.capacity)

        // Dropping back to NONE smoothly fades combo blend down
        val peakBlend = fx.currentComboBlend
        for (i in 0 until 20) {
            fx.emitSpeedTrail(
                dt = 0.016f,
                x = 0f,
                y = 0.38f,
                z = 10f + i * 0.2f,
                speedRatio = 0.72f,
                trail = mist,
                trackYaw = 0f,
                comboTier = ComboTrailTier.NONE,
                qualityScale = 1.0f,
            )
            fx.update(0.016f)
        }
        assertTrue(fx.currentComboBlend < peakBlend)

        // Tier-up burst spawns additive trail orbs within pool capacity
        fx.clear()
        fx.emitComboTierBurst(0f, 0.38f, 0f, 0.4f, ComboTrailTier.ORANGE, 1.0f)
        assertTrue(fx.activeCount > 0)
        assertEquals(fx.activeCount, fx.additiveCount)
        assertTrue(fx.activeCount <= fx.capacity)
    }
}
