package com.example.roll.input

import android.view.MotionEvent
import kotlin.math.abs
import kotlin.math.exp

/**
 * Precision mobile touch drag & swipe steering controller:
 * - Processes batched historical samples (`event.historySize`) for silky curves on 60/90/120Hz panels
 * - Drift-free residual pixel deadzone suppresses capacitive jitter without dropping slow drags
 * - Sampling-rate-independent velocity-adaptive gain (surgical micro-drags + effortless wide sweeps)
 * - Fast horizontal swipe detection triggers a subtle bounded dodge impulse with anti-double-fire cooldown
 * - Seamless pointer handoff on `ACTION_POINTER_UP` so steering never glitches during two-thumb shifts
 * - Vertical movement ignored; release keeps forward coast inertia
 */
class InputController(val state: InputState = InputState()) {
    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var lastX = 0f
    private var lastEventTimeMs = 0L

    // Micro-jitter suppression accumulator (flushed immediately on reversal so zero drag is ever lost)
    private var pendingDxPx = 0f

    // Smoothed horizontal velocity in normalized view-widths per second
    private var smoothVelNormPerSec = 0f

    // Directional swipe stroke tracking (for crisp quick-flick dodge impulse)
    private var swipeStartXNorm = 0f
    private var swipeAccumAbsNorm = 0f
    private var swipeDirSign = 0
    private var lastSwipeTimeMs = -10_000L

    @Volatile
    var sensitivity: Float = 1.0f

    fun onTouchEvent(event: MotionEvent, viewWidth: Int): Boolean {
        val width = viewWidth.coerceAtLeast(1)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (activePointerId == MotionEvent.INVALID_POINTER_ID) {
                    activePointerId = event.getPointerId(0)
                    beginPointerTracking(event.getX(0), event.eventTime, width)
                    state.setHolding(true)
                }
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                // Keep primary steering finger active and ignore secondary touches
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val index = event.findPointerIndex(activePointerId)
                if (index >= 0) {
                    // Drain historical samples first so fast swipes stay smooth across frames
                    val historyCount = event.historySize
                    for (h in 0 until historyCount) {
                        processMoveSample(
                            x = event.getHistoricalX(index, h),
                            eventTimeMs = event.getHistoricalEventTime(h),
                            viewWidth = width,
                        )
                    }
                    processMoveSample(
                        x = event.getX(index),
                        eventTimeMs = event.eventTime,
                        viewWidth = width,
                    )
                }
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val liftedIndex = event.actionIndex
                val liftedId = event.getPointerId(liftedIndex)
                if (liftedId == activePointerId) {
                    // Hand off seamlessly to another resting finger if present (zero jump)
                    var nextIndex = -1
                    for (i in 0 until event.pointerCount) {
                        if (i != liftedIndex) {
                            nextIndex = i
                            break
                        }
                    }
                    if (nextIndex >= 0) {
                        activePointerId = event.getPointerId(nextIndex)
                        beginPointerTracking(event.getX(nextIndex), event.eventTime, width)
                    } else {
                        clearTracking()
                        state.setHolding(false)
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                clearTracking()
                state.setHolding(false)
                return true
            }
        }
        return false
    }

    /**
     * Pure JVM-testable pointer start entry point (also used on seamless pointer handoff).
     */
    fun beginPointerTracking(x: Float, eventTimeMs: Long, viewWidth: Int) {
        val width = viewWidth.coerceAtLeast(1).toFloat()
        lastX = x
        lastEventTimeMs = eventTimeMs
        pendingDxPx = 0f
        smoothVelNormPerSec = 0f
        swipeStartXNorm = x / width
        swipeAccumAbsNorm = 0f
        swipeDirSign = 0
        state.setSteerVelocity(0f)
    }

    /**
     * Pure JVM-testable move sample processor for exact drag & swipe curve computation.
     */
    fun processMoveSample(x: Float, eventTimeMs: Long, viewWidth: Int) {
        val width = viewWidth.coerceAtLeast(1).toFloat()
        val rawDx = x - lastX
        lastX = x

        val dtMs = (eventTimeMs - lastEventTimeMs)
        val dtSec = (dtMs * 0.001f).coerceIn(MIN_DT_SEC, MAX_DT_SEC)
        lastEventTimeMs = eventTimeMs

        // If finger reverses direction, clear stale micro-jitter residual immediately for crisp reversal
        if (rawDx != 0f && pendingDxPx != 0f && (rawDx > 0f) != (pendingDxPx > 0f)) {
            pendingDxPx = 0f
        }
        pendingDxPx += rawDx

        // Drift-free micro-jitter deadzone: ignores sub-pixel noise while preserving slow intentional drags
        val absPending = abs(pendingDxPx)
        val emittedDx = if (absPending >= JITTER_DEADZONE_PX) {
            val out = pendingDxPx
            pendingDxPx = 0f
            out
        } else {
            // Decay velocity gently when resting still
            val decay = exp(-dtSec / VEL_SMOOTH_TAU_SEC)
            smoothVelNormPerSec *= decay
            if (abs(smoothVelNormPerSec) < 0.01f) smoothVelNormPerSec = 0f
            state.setSteerVelocity(smoothVelNormPerSec)
            return
        }

        val dxNorm = emittedDx / width
        val instVel = (dxNorm / dtSec).coerceIn(-6.5f, 6.5f)
        val alpha = 1f - exp(-dtSec / VEL_SMOOTH_TAU_SEC)
        smoothVelNormPerSec += (instVel - smoothVelNormPerSec) * alpha
        state.setSteerVelocity(smoothVelNormPerSec)

        // Velocity-adaptive gain (independent of touch sampling rate!):
        // Slow drags stay surgical (0.98x); rapid swipes ramp smoothly up to 1.42x
        val speedNorm = abs(smoothVelNormPerSec)
        val boostT = ((speedNorm - SLOW_DRAG_VEL) / (FAST_SWIPE_VEL - SLOW_DRAG_VEL)).coerceIn(0f, 1f)
        val smoothBoost = boostT * boostT * (3f - 2f * boostT)
        val gain = BASE_GAIN + (MAX_GAIN - BASE_GAIN) * smoothBoost
        val scaledDelta = dxNorm * sensitivity.coerceIn(0.5f, 1.8f) * gain
        state.addSteerDelta(scaledDelta)

        // Track continuous directional swipe strokes for crisp quick-flick obstacle dodges
        val dirSign = if (dxNorm > 0f) 1 else -1
        if (dirSign != swipeDirSign) {
            swipeDirSign = dirSign
            swipeStartXNorm = x / width
            swipeAccumAbsNorm = abs(dxNorm)
        } else {
            swipeAccumAbsNorm += abs(dxNorm)
        }

        val cooldownElapsed = eventTimeMs - lastSwipeTimeMs
        if (cooldownElapsed >= SWIPE_COOLDOWN_MS &&
            swipeAccumAbsNorm >= SWIPE_MIN_DIST_NORM &&
            speedNorm >= SWIPE_TRIGGER_VEL_NORM
        ) {
            val strength = ((speedNorm - SWIPE_TRIGGER_VEL_NORM) / 2.2f).coerceIn(0f, 1f)
            val impulse = dirSign * (SWIPE_IMPULSE_BASE + strength * SWIPE_IMPULSE_EXTRA) *
                sensitivity.coerceIn(0.6f, 1.6f)
            state.addSwipeImpulse(impulse)
            lastSwipeTimeMs = eventTimeMs
            swipeAccumAbsNorm = 0f
        }
    }

    private fun clearTracking() {
        activePointerId = MotionEvent.INVALID_POINTER_ID
        lastX = 0f
        lastEventTimeMs = 0L
        pendingDxPx = 0f
        smoothVelNormPerSec = 0f
        swipeAccumAbsNorm = 0f
        swipeDirSign = 0
        state.setSteerVelocity(0f)
    }

    fun reset() {
        clearTracking()
        lastSwipeTimeMs = -10_000L
        state.reset()
    }

    companion object {
        private const val JITTER_DEADZONE_PX = 1.2f
        private const val MIN_DT_SEC = 0.002f
        private const val MAX_DT_SEC = 0.080f
        private const val VEL_SMOOTH_TAU_SEC = 0.022f

        // Velocity-adaptive steering gain curve (unitless multiplier on normalized screen delta)
        private const val BASE_GAIN = 0.98f
        private const val MAX_GAIN = 1.42f
        private const val SLOW_DRAG_VEL = 0.35f   // viewWidths/sec
        private const val FAST_SWIPE_VEL = 2.40f  // viewWidths/sec

        // Quick-swipe flick impulse tuning
        private const val SWIPE_MIN_DIST_NORM = 0.042f
        private const val SWIPE_TRIGGER_VEL_NORM = 1.35f
        private const val SWIPE_COOLDOWN_MS = 140L
        private const val SWIPE_IMPULSE_BASE = 0.16f
        private const val SWIPE_IMPULSE_EXTRA = 0.18f
    }
}
