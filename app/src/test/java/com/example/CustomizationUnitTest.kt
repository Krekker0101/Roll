package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.roll.core.BallSkin
import com.example.roll.core.BallTexture
import com.example.roll.core.BallTrail
import com.example.roll.render.EffectsSystem
import com.example.roll.systems.SaveManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CustomizationUnitTest {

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
    fun scorePoints_seedsOnceFromLegacyBestScore() {
        val prefs = context.getSharedPreferences("roll_game_prefs", Context.MODE_PRIVATE)
        prefs.edit().putInt("best_score", 420).commit()

        val saveManager = SaveManager(context)
        assertEquals(420, saveManager.scorePoints)

        // Spend part of the balance and ensure reading again or recreating SaveManager does not re-seed.
        assertTrue(saveManager.spendScorePoints(120))
        assertEquals(300, saveManager.scorePoints)

        val reloaded = SaveManager(context)
        assertEquals(300, reloaded.scorePoints)
    }

    @Test
    fun saveRunResult_accumulatesScorePointsAcrossRuns() {
        val saveManager = SaveManager(context)
        assertEquals(0, saveManager.scorePoints)

        saveManager.saveRunResult("pamir", distance = 250, earnedCrystals = 5)
        assertEquals(250, saveManager.scorePoints)

        // Lower run than PB still grants score points equal to distance.
        saveManager.saveRunResult("pamir", distance = 110, earnedCrystals = 2)
        assertEquals(360, saveManager.scorePoints)
        assertEquals(250, saveManager.getBestScoreForLocation("pamir"))
    }

    @Test
    fun spendScorePoints_preventsOverspendingAndZeroSpendSucceeds() {
        val saveManager = SaveManager(context)
        saveManager.scorePoints = 150

        assertTrue(saveManager.spendScorePoints(0))
        assertEquals(150, saveManager.scorePoints)

        assertFalse(saveManager.spendScorePoints(151))
        assertEquals(150, saveManager.scorePoints)

        assertTrue(saveManager.spendScorePoints(100))
        assertEquals(50, saveManager.scorePoints)
    }

    @Test
    fun unlockAndEquip_materialsTexturesAndTrails_persistCorrectly() {
        val saveManager = SaveManager(context)
        assertEquals(setOf(BallSkin.ALL.first().id), saveManager.getUnlockedBalls())
        assertEquals(setOf(BallTexture.ALL.first().id), saveManager.getUnlockedTextures())
        assertEquals(setOf(BallTrail.ALL.first().id), saveManager.getUnlockedTrails())

        saveManager.scorePoints = 1000
        val obsidian = BallSkin.byId("obsidian_gold")
        val carbon = BallTexture.byId("carbon")
        val cyan = BallTrail.byId("cyan_glow")

        assertTrue(saveManager.spendScorePoints(obsidian.scoreCost))
        saveManager.unlockBall(obsidian.id)
        saveManager.selectedBallId = obsidian.id

        // Simulate spending remaining points for texture; trail should fail if unaffordable.
        assertFalse(saveManager.spendScorePoints(carbon.scoreCost))
        saveManager.scorePoints = 500
        assertTrue(saveManager.spendScorePoints(carbon.scoreCost))
        saveManager.unlockTexture(carbon.id)
        saveManager.selectedTextureId = carbon.id

        assertTrue(saveManager.spendScorePoints(cyan.scoreCost))
        saveManager.unlockTrail(cyan.id)
        saveManager.selectedTrailId = cyan.id

        val reloaded = SaveManager(context)
        assertTrue(reloaded.getUnlockedBalls().contains(obsidian.id))
        assertEquals(obsidian.id, reloaded.selectedBallId)
        assertTrue(reloaded.getUnlockedTextures().contains(carbon.id))
        assertEquals(carbon.id, reloaded.selectedTextureId)
        assertTrue(reloaded.getUnlockedTrails().contains(cyan.id))
        assertEquals(cyan.id, reloaded.selectedTrailId)
        assertEquals(40, reloaded.scorePoints)
    }

    @Test
    fun legacyCrystalUnlockedBall_remainsUnlocked() {
        val prefs = context.getSharedPreferences("roll_game_prefs", Context.MODE_PRIVATE)
        prefs.edit().putStringSet("unlocked_balls", setOf("pearl", "glacier")).commit()

        val saveManager = SaveManager(context)
        assertTrue(saveManager.getUnlockedBalls().contains("glacier"))
    }

    @Test
    fun effectsSystem_customGlowingTrailEmitsAdditiveParticlesAndDecays() {
        val effects = EffectsSystem(maxParticles = 32)
        val glowingTrail = BallTrail.byId("aurora")
        val mistTrail = BallTrail.byId("mist")

        // Mist is non-additive even at high speed.
        effects.emitSpeedTrail(dt = 0.1f, x = 0f, y = 0.5f, z = 0f, speedRatio = 0.9f, trail = mistTrail)
        assertTrue(effects.activeCount > 0)
        assertEquals(0, effects.additiveCount)

        effects.clear()
        assertEquals(0, effects.activeCount)
        assertEquals(0, effects.additiveCount)

        // Glowing trail emits additive particles and decays back to zero.
        effects.emitSpeedTrail(dt = 0.1f, x = 0f, y = 0.5f, z = 0f, speedRatio = 0.8f, trail = glowingTrail)
        assertTrue(effects.activeCount > 0)
        assertEquals(effects.activeCount, effects.additiveCount)

        repeat(20) {
            effects.update(0.1f)
        }
        assertEquals(0, effects.activeCount)
        assertEquals(0, effects.additiveCount)
    }

    @Test
    fun catalogs_haveUniqueIdsFreeStarterAndValidFallbacks() {
        assertEquals(BallSkin.ALL.size, BallSkin.ALL.map { it.id }.toSet().size)
        assertEquals(0, BallSkin.ALL.first().scoreCost)
        assertEquals(BallSkin.ALL.first().id, BallSkin.byId("missing").id)

        assertEquals(BallTexture.ALL.size, BallTexture.ALL.map { it.id }.toSet().size)
        assertEquals(0, BallTexture.ALL.first().scoreCost)
        assertEquals(BallTexture.ALL.first().id, BallTexture.byId("missing").id)
        assertTrue(BallTexture.ALL.all { it.surfaceMode in setOf(1, 2, 3, 11, 12, 13) })

        assertEquals(BallTrail.ALL.size, BallTrail.ALL.map { it.id }.toSet().size)
        assertEquals(0, BallTrail.ALL.first().scoreCost)
        assertEquals(BallTrail.ALL.first().id, BallTrail.byId("missing").id)
        assertTrue(BallTrail.ALL.drop(1).all { it.isAdditive })
    }
}
