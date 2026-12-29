package com.example

import com.example.roll.ads.FullscreenAdState
import com.example.roll.ads.INTERSTITIAL_AD_UNIT_ID
import com.example.roll.ads.InterstitialFrequency
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class InterstitialAdsUnitTest {

    @Before
    fun setUp() {
        InterstitialFrequency.resetForTest()
        FullscreenAdState.isFullscreenAdShowing = false
    }

    @After
    fun tearDown() {
        InterstitialFrequency.resetForTest()
        FullscreenAdState.isFullscreenAdShowing = false
    }

    @Test
    fun enforcesAppWideMinimumIntervalBetweenShows() {
        assertEquals("R-M-20768095-1", INTERSTITIAL_AD_UNIT_ID)
        assertTrue("First show must be allowed immediately", InterstitialFrequency.canShow(0L))

        InterstitialFrequency.markShown(10_000L)
        assertFalse("Blocked right after show", InterstitialFrequency.canShow(10_001L))
        assertFalse(
            "Blocked 1ms before minimum interval",
            InterstitialFrequency.canShow(10_000L + InterstitialFrequency.MIN_INTERVAL_MS - 1L),
        )
        assertTrue(
            "Allowed once minimum interval elapses",
            InterstitialFrequency.canShow(10_000L + InterstitialFrequency.MIN_INTERVAL_MS),
        )
    }

    @Test
    fun fullscreenFlagDefaultsToFalseAndTogglesCleanly() {
        assertFalse(FullscreenAdState.isFullscreenAdShowing)
        FullscreenAdState.isFullscreenAdShowing = true
        assertTrue(FullscreenAdState.isFullscreenAdShowing)
        FullscreenAdState.isFullscreenAdShowing = false
        assertFalse(FullscreenAdState.isFullscreenAdShowing)
    }
}
