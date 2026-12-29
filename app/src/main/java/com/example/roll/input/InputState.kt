package com.example.roll.input

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Lock-free thread-safe bridge carrying single-finger drag & swipe steering data from the
 * Android UI thread to the OpenGL rendering/physics thread without allocating Runnables or objects.
 */
class InputState {
    private val holdingFlag = AtomicBoolean(false)
    private val steerDeltaBits = AtomicInteger(java.lang.Float.floatToRawIntBits(0f))
    private val steerVelocityBits = AtomicInteger(java.lang.Float.floatToRawIntBits(0f))
    private val swipeImpulseBits = AtomicInteger(java.lang.Float.floatToRawIntBits(0f))
    private val touchDownEvent = AtomicBoolean(false)

    val isHolding: Boolean
        get() = holdingFlag.get()

    val steerVelocity: Float
        get() = java.lang.Float.intBitsToFloat(steerVelocityBits.get())

    fun setHolding(holding: Boolean) {
        if (holding && !holdingFlag.get()) {
            touchDownEvent.set(true)
        }
        if (!holding) {
            setSteerVelocity(0f)
        }
        holdingFlag.set(holding)
    }

    fun consumeTouchDown(): Boolean = touchDownEvent.getAndSet(false)

    fun setSteerVelocity(normalizedVelPerSec: Float) {
        val clamped = normalizedVelPerSec.coerceIn(-6f, 6f)
        steerVelocityBits.set(java.lang.Float.floatToRawIntBits(clamped))
    }

    fun addSteerDelta(normalizedDelta: Float) {
        if (normalizedDelta == 0f || !normalizedDelta.isFinite()) return
        while (true) {
            val prevBits = steerDeltaBits.get()
            val prev = java.lang.Float.intBitsToFloat(prevBits)
            val next = (prev + normalizedDelta).coerceIn(-3f, 3f)
            val nextBits = java.lang.Float.floatToRawIntBits(next)
            if (steerDeltaBits.compareAndSet(prevBits, nextBits)) return
        }
    }

    fun consumeSteerDelta(): Float {
        val bits = steerDeltaBits.getAndSet(java.lang.Float.floatToRawIntBits(0f))
        return java.lang.Float.intBitsToFloat(bits)
    }

    fun addSwipeImpulse(normalizedImpulse: Float) {
        if (normalizedImpulse == 0f || !normalizedImpulse.isFinite()) return
        while (true) {
            val prevBits = swipeImpulseBits.get()
            val prev = java.lang.Float.intBitsToFloat(prevBits)
            val next = (prev + normalizedImpulse).coerceIn(-1.2f, 1.2f)
            val nextBits = java.lang.Float.floatToRawIntBits(next)
            if (swipeImpulseBits.compareAndSet(prevBits, nextBits)) return
        }
    }

    fun consumeSwipeImpulse(): Float {
        val bits = swipeImpulseBits.getAndSet(java.lang.Float.floatToRawIntBits(0f))
        return java.lang.Float.intBitsToFloat(bits)
    }

    fun reset() {
        holdingFlag.set(false)
        touchDownEvent.set(false)
        steerDeltaBits.set(java.lang.Float.floatToRawIntBits(0f))
        steerVelocityBits.set(java.lang.Float.floatToRawIntBits(0f))
        swipeImpulseBits.set(java.lang.Float.floatToRawIntBits(0f))
    }
}
