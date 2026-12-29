package com.example

import android.app.Application
import com.yandex.mobile.ads.common.YandexAds
import java.util.concurrent.atomic.AtomicBoolean

class RollApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Keep verbose SDK integration logging off so unused third-party mediation
        // adapters (AppLovin, AdMob, BidMachine, etc.) don't spam E/YandexAds logs.
        YandexAds.enableLogging(false)
        YandexAds.initialize(context = this) {
            isAdsInitialized.set(true)
        }
    }

    companion object {
        private val isAdsInitialized = AtomicBoolean(false)

        val adsInitialized: Boolean
            get() = isAdsInitialized.get()
    }
}
