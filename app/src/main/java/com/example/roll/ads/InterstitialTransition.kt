package com.example.roll.ads

import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.yandex.mobile.ads.common.AdError
import com.yandex.mobile.ads.common.AdRequest
import com.yandex.mobile.ads.common.ImpressionData
import com.yandex.mobile.ads.compose.rememberInterstitialAdLoader
import com.yandex.mobile.ads.interstitial.InterstitialAd
import com.yandex.mobile.ads.interstitial.InterstitialAdEventListener
import com.yandex.mobile.ads.interstitial.InterstitialAdLoadResult

private const val TAG = "YandexInterstitial"

// Production Yandex Interstitial Ad Unit ID.
const val INTERSTITIAL_AD_UNIT_ID = "R-M-20768095-1"

/**
 * Preloads a Yandex interstitial ad while composed and exposes a transition trigger that
 * shows the ad only when ready and allowed by [InterstitialFrequency.MIN_INTERVAL_MS].
 * Continues the interrupted transition exactly once on dismiss, failure, or when unavailable.
 */
@Composable
fun rememberInterstitialTransition(): (onContinue: () -> Unit) -> Unit {
    val activity = LocalContext.current.findActivity()
    val loader = rememberInterstitialAdLoader()
    var interstitialAd by remember { mutableStateOf<InterstitialAd?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var shownAd by remember { mutableStateOf<InterstitialAd?>(null) }
    var loadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(loadKey) {
        isLoading = true
        when (val result = loader.loadAd(AdRequest.Builder(INTERSTITIAL_AD_UNIT_ID).build())) {
            is InterstitialAdLoadResult.Success -> interstitialAd = result.ad
            is InterstitialAdLoadResult.Failure -> Log.w(TAG, result.error.description)
        }
        isLoading = false
    }

    DisposableEffect(Unit) {
        onDispose {
            if (shownAd != null) {
                FullscreenAdState.isFullscreenAdShowing = false
            }
            shownAd?.setAdEventListener(null)
            shownAd = null
        }
    }

    return showOrContinue@{ onContinue ->
        // Ignore repeated taps while a full-screen ad is already showing.
        if (shownAd != null || FullscreenAdState.isFullscreenAdShowing) return@showOrContinue

        val ad = interstitialAd
        val nowMs = SystemClock.elapsedRealtime()
        if (ad == null || !InterstitialFrequency.canShow(nowMs)) {
            if (ad == null && !isLoading) loadKey++
            onContinue()
            return@showOrContinue
        }

        var finished = false
        fun finishOnce() {
            if (finished) return
            finished = true
            shownAd?.setAdEventListener(null)
            shownAd = null
            FullscreenAdState.isFullscreenAdShowing = false
            loadKey++
            onContinue()
        }

        interstitialAd = null
        shownAd = ad
        ad.setAdEventListener(object : InterstitialAdEventListener {
            override fun onAdShown() {
                InterstitialFrequency.markShown(SystemClock.elapsedRealtime())
            }

            override fun onAdFailedToShow(adError: AdError) {
                Log.w(TAG, "Failed to show interstitial: ${adError.description}")
                finishOnce()
            }

            override fun onAdDismissed() = finishOnce()
            override fun onAdClicked() = Unit
            override fun onAdImpression(impressionData: ImpressionData?) = Unit
        })
        FullscreenAdState.isFullscreenAdShowing = true
        ad.show(activity)
    }
}
