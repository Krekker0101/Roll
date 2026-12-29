package com.example

import com.example.roll.core.QualityProfile
import com.example.roll.render.DynamicResolutionScaler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceOptimizationUnitTest {

    @Test
    fun recommendsAppropriateQualityProfileForHardwareSpecs() {
        assertEquals(QualityProfile.LOW, QualityProfile.recommendForSpecs(isLowRamDevice = true, memoryClassMb = 512, cpuCores = 8))
        assertEquals(QualityProfile.LOW, QualityProfile.recommendForSpecs(isLowRamDevice = false, memoryClassMb = 128, cpuCores = 8))
        assertEquals(QualityProfile.LOW, QualityProfile.recommendForSpecs(isLowRamDevice = false, memoryClassMb = 256, cpuCores = 4))
        assertEquals(QualityProfile.MEDIUM, QualityProfile.recommendForSpecs(isLowRamDevice = false, memoryClassMb = 256, cpuCores = 8))
        assertEquals(QualityProfile.HIGH, QualityProfile.recommendForSpecs(isLowRamDevice = false, memoryClassMb = 512, cpuCores = 8))
    }

    @Test
    fun scalerDisablesBloomFirstThenLowersScaleUnderSustainedLag() {
        val scaler = DynamicResolutionScaler(QualityProfile.HIGH)
        assertTrue(scaler.allowPostProcess)
        assertEquals(1.0f, scaler.currentScale, 0.001f)

        // Single outlier frame stall (GC / shader compile) must be ignored.
        assertFalse(scaler.recordFrameWork(workMs = 250f, elapsedMs = 250f))
        assertTrue(scaler.allowPostProcess)

        // Sustained slow frames first disable offscreen HDR bloom.
        var droppedBloom = false
        repeat(60) {
            if (scaler.recordFrameWork(workMs = 28f, elapsedMs = 28f)) {
                droppedBloom = !scaler.allowPostProcess
            }
        }
        assertTrue("Expected bloom to be disabled before resolution drops", droppedBloom)
        assertEquals(1.0f, scaler.currentScale, 0.001f)

        // Continued lag after bloom is off scales down internal resolution.
        var loweredScale = false
        repeat(120) {
            if (scaler.recordFrameWork(workMs = 28f, elapsedMs = 28f)) {
                loweredScale = scaler.currentScale < 1.0f
            }
        }
        assertTrue("Expected internal scale to drop below 1.0 under sustained lag", loweredScale)
        assertTrue(scaler.currentScale >= 0.68f)
    }

    @Test
    fun mediumAndLowProfilesBypassPostProcessingByDefault() {
        assertFalse(DynamicResolutionScaler(QualityProfile.MEDIUM).allowPostProcess)
        assertFalse(DynamicResolutionScaler(QualityProfile.LOW).allowPostProcess)
        assertTrue(DynamicResolutionScaler(QualityProfile.HIGH).allowPostProcess)
    }
}
