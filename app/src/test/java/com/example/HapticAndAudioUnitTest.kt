package com.example

import com.example.roll.systems.HapticPatterns
import com.example.roll.systems.ProceduralSynth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class HapticAndAudioUnitTest {

    @Test
    fun seamHapticsScaleWithSpeedAndDampWhenWet() {
        val slowDry = HapticPatterns.seamAmplitude(speedRatio = 0.2f, wetness = 0f)
        val fastDry = HapticPatterns.seamAmplitude(speedRatio = 1.0f, wetness = 0f)
        val fastWet = HapticPatterns.seamAmplitude(speedRatio = 1.0f, wetness = 1.0f)

        assertTrue("Faster rolling should feel stronger", fastDry > slowDry)
        assertTrue("Wet asphalt should soften seam pulse", fastWet < fastDry)
        assertTrue(
            "Fast seam pulse duration should be >= slow",
            HapticPatterns.seamDurationMs(1.0f) >= HapticPatterns.seamDurationMs(0.2f),
        )
    }

    @Test
    fun crystalCurbLandingAndCrashWaveformsMatchImpactSeverity() {
        val (cLowT, cLowA) = HapticPatterns.crystalWaveform(comboCount = 1)
        val (cHighT, cHighA) = HapticPatterns.crystalWaveform(comboCount = 6)
        assertEquals(cLowT.size, cLowA.size)
        assertEquals(cHighT.size, cHighA.size)
        assertTrue("Chained pickups add sparkle double-tick", cHighT.size > cLowT.size)
        assertTrue(cHighA.max() > cLowA.max())

        val (curbSoftT, curbSoftA) = HapticPatterns.curbWaveform(impactSpeed = 1.0f)
        val (curbHardT, curbHardA) = HapticPatterns.curbWaveform(impactSpeed = 5.0f)
        assertTrue("Hard curb slam uses double-bump waveform", curbHardT.size > curbSoftT.size)
        assertTrue(curbHardA.max() > curbSoftA.max())

        val (landLightT, landLightA) = HapticPatterns.landingWaveform(impactSpeed = 2.0f)
        val (landHeavyT, landHeavyA) = HapticPatterns.landingWaveform(impactSpeed = 8.5f)
        assertTrue("Heavy landing includes rebound pulse", landHeavyT.size > landLightT.size)
        assertTrue(landHeavyA.max() > landLightA.max())

        val (wallT, wallA) = HapticPatterns.crashWaveform(rotatingBeam = false, impactSpeed = 15f)
        val (beamT, beamA) = HapticPatterns.crashWaveform(rotatingBeam = true, impactSpeed = 15f)
        assertEquals(wallT.size, wallA.size)
        assertEquals(beamT.size, beamA.size)
        assertTrue("Beam crash produces extra metallic jolt pulses", beamT.size > wallT.size)
        assertTrue(wallA.max() in 185..255)
        assertTrue(beamA.max() in 185..255)
    }

    @Test
    fun nearMissComboAndRecordWaveformsAreWellFormed() {
        for (level in 0..2) {
            val (t, a) = HapticPatterns.nearMissWaveform(level)
            assertEquals(t.size, a.size)
            assertTrue(a.all { it in 0..255 })
        }
        for (tier in 1..4) {
            val (t, a) = HapticPatterns.comboTierWaveform(tier)
            assertEquals(t.size, a.size)
            assertTrue(a.max() in 120..240)
        }
        val (recT, recA) = HapticPatterns.recordWaveform()
        assertEquals(recT.size, recA.size)
        assertTrue(recT.size >= 6)
    }

    @Test
    fun newProceduralSynthAssetsProduceCleanNonSilentAudio() {
        val sr = 22050
        val samples = mapOf(
            "crystalSparkle" to ProceduralSynth.synthesizeCrystalSparkle(sr),
            "barrierHit" to ProceduralSynth.synthesizeBarrierHit(sr),
            "ceramicChip" to ProceduralSynth.synthesizeCeramicChip(sr),
            "puddleSplash" to ProceduralSynth.synthesizePuddleSplash(sr),
        )
        samples.forEach { (name, pcm) ->
            assertTrue("$name should have substantial length", pcm.size > sr / 10)
            val peak = pcm.maxOf { abs(it.toInt()) }
            assertTrue("$name peak ($peak) should be clearly audible", peak > 3000)
            assertTrue("$name should not hard-clip", peak <= 32767)
        }
    }
}
