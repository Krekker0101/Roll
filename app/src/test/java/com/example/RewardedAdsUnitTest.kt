package com.example

import com.example.roll.ads.FullscreenAdState
import com.example.roll.ads.REWARDED_AD_UNIT_ID
import com.example.roll.ads.REWARDED_COINS_AMOUNT
import com.example.roll.ads.RewardedAdGuard
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RewardedAdsUnitTest {

    @Before
    fun setUp() {
        FullscreenAdState.isFullscreenAdShowing = false
    }

    @After
    fun tearDown() {
        FullscreenAdState.isFullscreenAdShowing = false
    }

    @Test
    fun usesYandexRewardedAdUnitAndFixedFiftyCoinReward() {
        assertEquals("R-M-20768095-2", REWARDED_AD_UNIT_ID)
        assertEquals(50, REWARDED_COINS_AMOUNT)
    }

    @Test
    fun guardAllowsShowingOnlyWhenLoadedAndNoFullscreenAdIsVisible() {
        assertTrue(
            RewardedAdGuard.canShow(
                hasLoadedAd = true,
                isShowingThisAd = false,
                isAnyFullscreenAdShowing = false,
            ),
        )
        assertFalse(
            RewardedAdGuard.canShow(
                hasLoadedAd = false,
                isShowingThisAd = false,
                isAnyFullscreenAdShowing = false,
            ),
        )
        assertFalse(
            RewardedAdGuard.canShow(
                hasLoadedAd = true,
                isShowingThisAd = true,
                isAnyFullscreenAdShowing = false,
            ),
        )
        assertFalse(
            RewardedAdGuard.canShow(
                hasLoadedAd = true,
                isShowingThisAd = false,
                isAnyFullscreenAdShowing = true,
            ),
        )
    }
}
