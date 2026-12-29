package com.example.roll.ads

/**
 * App-wide frequency cap for interstitial ads across all transition points.
 */
object InterstitialFrequency {
    const val MIN_INTERVAL_MS = 60_000L
    var lastShownAtMs: Long = -MIN_INTERVAL_MS

    fun canShow(elapsedRealtimeMs: Long): Boolean =
        (elapsedRealtimeMs - lastShownAtMs) >= MIN_INTERVAL_MS

    fun markShown(elapsedRealtimeMs: Long) {
        lastShownAtMs = elapsedRealtimeMs
    }

    fun resetForTest() {
        lastShownAtMs = -MIN_INTERVAL_MS
    }
}
