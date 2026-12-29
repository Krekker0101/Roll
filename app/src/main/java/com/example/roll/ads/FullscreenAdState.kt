package com.example.roll.ads

/**
 * App-level guard indicating whether any full-screen Yandex ad is currently visible.
 */
object FullscreenAdState {
    @Volatile
    var isFullscreenAdShowing: Boolean = false
}
