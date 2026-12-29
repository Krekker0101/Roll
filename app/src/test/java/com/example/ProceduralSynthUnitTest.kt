package com.example

import com.example.roll.systems.ProceduralSynth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ProceduralSynthUnitTest {

    private val sr = 22050

    @Test
    fun synthesizeNearMiss_producesAudibleBoundedWaveformsAcrossTiers() {
        val tight = ProceduralSynth.synthesizeNearMiss(sr, tightnessLevel = 0)
        val razor = ProceduralSynth.synthesizeNearMiss(sr, tightnessLevel = 1)
        val insane = ProceduralSynth.synthesizeNearMiss(sr, tightnessLevel = 2)

        assertTrue(tight.size < razor.size && razor.size < insane.size)
        for (buf in listOf(tight, razor, insane)) {
            val peak = buf.maxOf { abs(it.toInt()) }
            assertTrue("Expected audible waveform peak, got $peak", peak in 4000..32767)
        }
    }

    @Test
    fun synthesizeComboTierUp_escalatesDurationAndFadesOutCleanly() {
        var prevLen = 0
        for (tier in 1..4) {
            val buf = ProceduralSynth.synthesizeComboTierUp(sr, tierLevel = tier)
            assertTrue("Tier $tier should lengthen stinger", buf.size > prevLen)
            prevLen = buf.size
            val peak = buf.maxOf { abs(it.toInt()) }
            assertTrue("Tier $tier should be audible", peak in 5000..32767)
            // Tail sample should fade smoothly near zero to avoid click
            assertTrue("Tier $tier tail should fade out", abs(buf.last().toInt()) < 400)
        }
    }

    @Test
    fun computeWetSlideIntensity_respondsToWetnessSlipAndGround() {
        // Dry asphalt stays silent
        assertEquals(0f, ProceduralSynth.computeWetSlideIntensity(0f, 1.0f, 1.0f, 1f), 0.001f)
        // Straight cruising on wet asphalt stays silent (deadzone)
        assertEquals(0f, ProceduralSynth.computeWetSlideIntensity(1.0f, 0.05f, 1.0f, 1f), 0.001f)
        // Airborne produces no slide audio
        assertEquals(0f, ProceduralSynth.computeWetSlideIntensity(1.0f, 1.0f, 1.0f, 0f), 0.001f)

        val moderate = ProceduralSynth.computeWetSlideIntensity(0.6f, 0.55f, 0.6f, 1f)
        val hardWetSlide = ProceduralSynth.computeWetSlideIntensity(1.0f, 1.0f, 1.0f, 1f)
        assertTrue(moderate > 0.05f)
        assertTrue(hardWetSlide > moderate)
        assertEquals(1.0f, hardWetSlide, 0.001f)
    }

    @Test
    fun computeStereoPanGains_pansTowardObstacleSide() {
        val (centerL, centerR) = ProceduralSynth.computeStereoPanGains(0f)
        assertEquals(centerL, centerR, 0.001f)

        val (leftObsL, leftObsR) = ProceduralSynth.computeStereoPanGains(-1f)
        assertTrue(leftObsL > leftObsR)

        val (rightObsL, rightObsR) = ProceduralSynth.computeStereoPanGains(1f)
        assertTrue(rightObsR > rightObsL)
    }
}
