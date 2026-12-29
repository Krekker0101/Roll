package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.roll.core.DailyChallenge
import com.example.roll.core.TrackModifier
import com.example.roll.physics.BallPhysics
import com.example.roll.physics.BallState
import com.example.roll.physics.PhysicsStepEvents
import com.example.roll.systems.SaveManager
import com.example.roll.world.CurbType
import com.example.roll.world.DifficultyManager
import com.example.roll.world.TrackGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DailyChallengeUnitTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("roll_game_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun forDayKey_isDeterministicAndProducesTwoDistinctModifiersAndValidMultipliers() {
        val c1 = DailyChallenge.forDayKey("20261228", "DEC 28")
        val c2 = DailyChallenge.forDayKey("20261228", "DEC 28")
        val cNext = DailyChallenge.forDayKey("20261229", "DEC 29")

        assertEquals(c1, c2)
        assertEquals(2, c1.modifiers.size)
        assertEquals(2, c1.modifierSet.size)
        assertNotEquals(c1.modifiers[0], c1.modifiers[1])
        assertEquals(2, c1.crystalMultiplier)

        val expectedMult = ((1.0f + c1.modifiers.sumOf { it.bonusAdd.toDouble() }.toFloat()) * 10f).roundToInt() / 10f
        assertEquals(expectedMult, c1.scoreMultiplier, 0.001f)
        assertTrue(c1.targetDistanceMeters in 220..380)
        assertNotEquals(c1.seed, cNext.seed)
    }

    @Test
    fun difficultyManager_appliesHyperPaceAndHazardSurgeModifiers() {
        val normal = DifficultyManager().apply { reset(emptySet()) }
        val hyper = DifficultyManager().apply { reset(setOf(TrackModifier.HYPER_PACE)) }
        val surge = DifficultyManager().apply { reset(setOf(TrackModifier.HAZARD_SURGE)) }

        assertEquals(
            normal.speedCapForDistance(200f) * 1.22f,
            hyper.speedCapForDistance(200f),
            0.001f,
        )
        assertEquals(
            normal.obstacleSpeedScale(300f) * 1.20f,
            surge.obstacleSpeedScale(300f),
            0.001f,
        )
    }

    @Test
    fun trackGenerator_noCurbsAndNarrowRidgeAffectPostIntroSegments() {
        val normal = TrackGenerator(seed = 42L)
        normal.reset(seed = 42L, drawDistance = 160f, modifiers = emptySet())

        val noCurbsNarrow = TrackGenerator(seed = 42L)
        noCurbsNarrow.reset(
            seed = 42L,
            drawDistance = 160f,
            modifiers = setOf(TrackModifier.NO_CURBS, TrackModifier.NARROW_RIDGE),
        )

        val postIntro = noCurbsNarrow.activeSegments.drop(2)
        assertTrue(postIntro.isNotEmpty())
        assertTrue(postIntro.all { it.curbLeft == CurbType.NONE && it.curbRight == CurbType.NONE })

        val normalAvgWidth = normal.activeSegments.drop(2).map { it.endWidth }.average()
        val narrowAvgWidth = postIntro.map { it.endWidth }.average()
        assertTrue("Expected narrowed segments ($narrowAvgWidth) < normal ($normalAvgWidth)", narrowAvgWidth < normalAvgWidth)
    }

    @Test
    fun ballPhysics_crosswindProducesLateralDriftWhileMovingForward() {
        val track = TrackGenerator(seed = 77L)
        track.reset(seed = 77L, drawDistance = 120f)
        val physics = BallPhysics()
        val events = PhysicsStepEvents()

        val ball = BallState().apply {
            reset(startDistance = 6f)
            forwardSpeed = 8.0f
        }
        val initialLateral = ball.lateral
        var t = 1.2f
        repeat(45) {
            physics.step(
                ball = ball,
                track = track,
                dt = 1f / 60f,
                isHolding = true,
                steerDeltaNormalized = 0f,
                events = events,
                modifiers = setOf(TrackModifier.CROSSWIND),
                worldTimeSec = t,
            )
            t += 1f / 60f
        }
        assertTrue("Expected crosswind drift > 0.05m, got ${abs(ball.lateral - initialLateral)}", abs(ball.lateral - initialLateral) > 0.05f)
    }

    @Test
    fun saveManager_recordDailyRun_multipliesAwardsGivesOneTimeBonusAndTracksStreak() {
        val saveManager = SaveManager(context)
        val day1 = DailyChallenge.forDayKey("20261227", "DEC 27")
        val day2 = DailyChallenge.forDayKey("20261228", "DEC 28")

        // First run below target: multiplied points & crystals, no bonus, not completed
        val below = saveManager.recordDailyRun(
            challenge = day1,
            distance = 100,
            runCrystals = 4,
            yesterdayKey = "20261226",
        )
        val expectedPts1 = (100 * day1.scoreMultiplier).roundToInt()
        assertEquals(expectedPts1, below.multipliedPoints)
        assertEquals(0, below.bonusPoints)
        assertEquals(0, below.bonusCrystals)
        assertEquals(8, below.totalCrystalsAwarded)
        assertFalse(below.completedNow)
        assertFalse(below.progress.completed)
        assertEquals(0, below.progress.streak)
        assertEquals(expectedPts1, saveManager.scorePoints)
        assertEquals(8, saveManager.totalCrystals)

        // Second run meets target: one-time bonus awarded, streak -> 1
        val hitDist = day1.targetDistanceMeters
        val hit = saveManager.recordDailyRun(
            challenge = day1,
            distance = hitDist,
            runCrystals = 5,
            yesterdayKey = "20261226",
        )
        assertTrue(hit.completedNow)
        assertTrue(hit.progress.completed)
        assertEquals(day1.bonusPoints, hit.bonusPoints)
        assertEquals(day1.bonusCrystals, hit.bonusCrystals)
        assertEquals(1, hit.progress.streak)

        // Third run same day also past target: NO duplicate bonus, streak remains 1
        val repeat = saveManager.recordDailyRun(
            challenge = day1,
            distance = hitDist + 20,
            runCrystals = 2,
            yesterdayKey = "20261226",
        )
        assertFalse(repeat.completedNow)
        assertEquals(0, repeat.bonusPoints)
        assertEquals(0, repeat.bonusCrystals)
        assertEquals(1, repeat.progress.streak)

        // Next day fresh progress keeps active streak, completing increments streak -> 2
        val day2Before = saveManager.getDailyProgress(day2.dayKey, yesterdayKey = day1.dayKey)
        assertEquals(0, day2Before.bestDistance)
        assertFalse(day2Before.completed)
        assertEquals(1, day2Before.streak)

        val day2Done = saveManager.recordDailyRun(
            challenge = day2,
            distance = day2.targetDistanceMeters,
            runCrystals = 3,
            yesterdayKey = day1.dayKey,
        )
        assertTrue(day2Done.completedNow)
        assertEquals(2, day2Done.progress.streak)

        // Skipping a day resets streak to 0
        val skipped = saveManager.getDailyProgress("20261230", yesterdayKey = "20261229")
        assertEquals(0, skipped.streak)
    }
}
