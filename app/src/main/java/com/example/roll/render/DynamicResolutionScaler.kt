package com.example.roll.render

import com.example.roll.core.QualityProfile
import kotlin.math.abs

/**
 * Pure, hysteresis-guarded dynamic resolution scaler for the EGL render thread.
 * Watches actual GPU/CPU frame work time (excluding vsync sleep) and smoothly lowers
 * internal resolution (and optionally disables heavy bloom) on lagging devices,
 * then cautiously restores scale once sustained headroom returns.
 */
class DynamicResolutionScaler(
    initialProfile: QualityProfile,
) {
    var baseProfile: QualityProfile = initialProfile
        private set

    var currentScale: Float = initialProfile.renderScale
        private set

    var allowPostProcess: Boolean = (initialProfile == QualityProfile.HIGH)
        private set

    private var emaWorkMs = 14f
    private var slowFrames = 0
    private var fastFrames = 0
    private var cooldownMs = 0f

    fun setBaseProfile(profile: QualityProfile) {
        if (baseProfile == profile) return
        baseProfile = profile
        currentScale = profile.renderScale
        allowPostProcess = (profile == QualityProfile.HIGH)
        slowFrames = 0
        fastFrames = 0
        cooldownMs = 1000f
        emaWorkMs = 14f
    }

    /**
     * Records one frame's active CPU+GPU submit time (in milliseconds).
     * Returns true when [currentScale] or [allowPostProcess] changed significantly and the surface should resize.
     */
    fun recordFrameWork(workMs: Float, elapsedMs: Float = workMs): Boolean {
        // Ignore outlier stalls (initial shader compile, GC pause, ad return, background resume).
        if (workMs <= 0.1f || workMs > 120f) return false

        emaWorkMs = emaWorkMs * 0.88f + workMs * 0.12f
        cooldownMs = (cooldownMs - elapsedMs.coerceIn(1f, 50f)).coerceAtLeast(0f)
        if (cooldownMs > 0f) return false

        val minScale = when (baseProfile) {
            QualityProfile.HIGH -> 0.68f
            QualityProfile.MEDIUM -> 0.60f
            QualityProfile.LOW -> 0.56f
        }

        if (emaWorkMs > SLOW_THRESHOLD_MS) {
            slowFrames++
            fastFrames = 0
            if (slowFrames >= SLOW_FRAMES_TRIGGER) {
                slowFrames = 0
                cooldownMs = RESIZE_COOLDOWN_MS
                // Drop heavy offscreen bloom before sacrificing further resolution sharpness.
                if (allowPostProcess) {
                    allowPostProcess = false
                    return true
                }
                val next = (currentScale - DOWN_STEP).coerceAtLeast(minScale)
                if (abs(next - currentScale) >= MIN_CHANGE_DELTA) {
                    currentScale = next
                    return true
                }
            }
        } else if (emaWorkMs < FAST_THRESHOLD_MS) {
            fastFrames++
            slowFrames = 0
            if (fastFrames >= FAST_FRAMES_TRIGGER) {
                fastFrames = 0
                cooldownMs = RESIZE_COOLDOWN_MS * 1.5f
                if (currentScale < baseProfile.renderScale - MIN_CHANGE_DELTA) {
                    currentScale = (currentScale + UP_STEP).coerceAtMost(baseProfile.renderScale)
                    return true
                }
                if (baseProfile == QualityProfile.HIGH && !allowPostProcess && emaWorkMs < 8.5f) {
                    allowPostProcess = true
                    return true
                }
            }
        } else {
            slowFrames = (slowFrames - 1).coerceAtLeast(0)
            fastFrames = 0
        }

        return false
    }

    companion object {
        const val SLOW_THRESHOLD_MS = 19.5f
        const val FAST_THRESHOLD_MS = 10.5f
        const val SLOW_FRAMES_TRIGGER = 24
        const val FAST_FRAMES_TRIGGER = 120
        const val DOWN_STEP = 0.08f
        const val UP_STEP = 0.06f
        const val MIN_CHANGE_DELTA = 0.04f
        const val RESIZE_COOLDOWN_MS = 1200f
    }
}
