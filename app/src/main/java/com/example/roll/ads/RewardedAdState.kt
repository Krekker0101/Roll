package com.example.roll.ads

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import com.yandex.mobile.ads.common.AdError
import com.yandex.mobile.ads.common.AdRequest
import com.yandex.mobile.ads.common.ImpressionData
import com.yandex.mobile.ads.compose.rememberRewardedAdLoader
import com.yandex.mobile.ads.rewarded.Reward
import com.yandex.mobile.ads.rewarded.RewardedAd
import com.yandex.mobile.ads.rewarded.RewardedAdEventListener
import com.yandex.mobile.ads.rewarded.RewardedAdLoadResult

private const val TAG = "YandexRewarded"

// Production Yandex Rewarded Ad Unit ID.
const val REWARDED_AD_UNIT_ID = "R-M-20768095-2"

// Fixed reward granted strictly inside RewardedAdEventListener.onRewarded.
const val REWARDED_COINS_AMOUNT = 50

@Stable
class RewardedAdController internal constructor(
    val isReady: Boolean,
    val isLoading: Boolean,
    val isShowing: Boolean,
    private val onShow: (onRewarded: () -> Unit) -> Unit,
) {
    fun showAd(onRewarded: () -> Unit) = onShow(onRewarded)
}

/**
 * Pure helper validating whether a rewarded ad can be presented right now.
 */
object RewardedAdGuard {
    fun canShow(
        hasLoadedAd: Boolean,
        isShowingThisAd: Boolean,
        isAnyFullscreenAdShowing: Boolean,
    ): Boolean = hasLoadedAd && !isShowingThisAd && !isAnyFullscreenAdShowing
}

/**
 * Preloads a Yandex rewarded ad while composed and exposes a controller whose [RewardedAdController.isReady]
 * flag is true only while an ad is loaded and no full-screen ad is currently displayed.
 * Grants the reward strictly inside [RewardedAdEventListener.onRewarded], at most once per impression.
 */
@Composable
fun rememberRewardedAdController(): RewardedAdController {
    val activity = LocalContext.current.findActivity()
    val loader = rememberRewardedAdLoader()
    var rewardedAd by remember { mutableStateOf<RewardedAd?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var shownAd by remember { mutableStateOf<RewardedAd?>(null) }
    var loadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(loadKey) {
        if (loadKey == 0) return@LaunchedEffect
        isLoading = true
        when (val result = loader.loadAd(AdRequest.Builder(REWARDED_AD_UNIT_ID).build())) {
            is RewardedAdLoadResult.Success -> rewardedAd = result.ad
            is RewardedAdLoadResult.Failure -> Log.w(TAG, result.error.description)
        }
        isLoading = false
    }

    LifecycleStartEffect(Unit) {
        if (rewardedAd == null && !isLoading && shownAd == null) {
            loadKey++
        }
        onStopOrDispose { }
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

    val isReady = RewardedAdGuard.canShow(
        hasLoadedAd = rewardedAd != null,
        isShowingThisAd = shownAd != null,
        isAnyFullscreenAdShowing = FullscreenAdState.isFullscreenAdShowing,
    )

    return RewardedAdController(
        isReady = isReady,
        isLoading = isLoading,
        isShowing = shownAd != null,
        onShow = { onRewarded ->
            val ad = rewardedAd ?: return@RewardedAdController
            if (!RewardedAdGuard.canShow(
                    hasLoadedAd = true,
                    isShowingThisAd = shownAd != null,
                    isAnyFullscreenAdShowing = FullscreenAdState.isFullscreenAdShowing,
                )
            ) {
                return@RewardedAdController
            }

            var finished = false
            var rewardGranted = false
            fun onFinished() {
                if (finished) return
                finished = true
                shownAd?.setAdEventListener(null)
                shownAd = null
                FullscreenAdState.isFullscreenAdShowing = false
                loadKey++
            }

            rewardedAd = null
            shownAd = ad
            ad.setAdEventListener(object : RewardedAdEventListener {
                override fun onAdShown() = Unit

                override fun onAdFailedToShow(adError: AdError) {
                    Log.w(TAG, "Failed to show rewarded ad: ${adError.description}")
                    onFinished()
                }

                override fun onAdDismissed() = onFinished()
                override fun onAdClicked() = Unit
                override fun onAdImpression(impressionData: ImpressionData?) = Unit

                override fun onRewarded(reward: Reward) {
                    if (rewardGranted) return
                    rewardGranted = true
                    onRewarded()
                }
            })
            FullscreenAdState.isFullscreenAdShowing = true
            ad.show(activity)
        },
    )
}
