package com.example.roll.weather

import com.example.roll.core.GameLocation
import kotlin.math.exp

/**
 * Distance-driven dynamic weather coordinator.
 * All environmental transitions derive strictly from actual traveled distance in meters
 * (never from real-world elapsed clock time), ensuring silky smooth blends even at low speed
 * and zero sudden jumps after pause/resume or restart.
 *
 * Distant lightning flashes occur solely during storm activity with capped intensity so
 * obstacles always remain clearly readable.
 */
class WeatherManager {
    val state = BlendedWeatherState()

    var currentDistanceMeters: Float = 0f
        private set

    var currentStage: WeatherStage = WeatherStage.CLEAR_MORNING
        private set

    // Storm lightning state (subtle, infrequent distant illumination pulses)
    private var lightningTimerSec = 5.5f
    private var lightningPulseAge = 10f
    private var lightningPeak = 0f
    private var lightningSeed = 9173L

    init {
        state.blendFrom(WeatherProfile.CLEAR_MORNING, WeatherProfile.CLEAR_MORNING, 0f)
    }

    /**
     * Resets distance & storm pulse cleanly on restart or returning to menu.
     */
    fun reset(location: GameLocation? = null) {
        currentDistanceMeters = 0f
        currentStage = WeatherStage.CLEAR_MORNING
        lightningTimerSec = 6.2f
        lightningPulseAge = 10f
        lightningPeak = 0f
        state.lightningFlash = 0f
        state.blendFrom(WeatherProfile.CLEAR_MORNING, WeatherProfile.CLEAR_MORNING, 0f)
        if (location != null) {
            applyLocationFlavor(location)
        }
    }

    /**
     * Updates the blended environmental state from actual traveled distance in meters.
     * [dtSec] is used exclusively to decay occasional distant storm lightning pulses (never to advance weather stages).
     */
    fun update(
        traveledDistanceMeters: Float,
        dtSec: Float,
        location: GameLocation,
        weatherEffectsEnabled: Boolean,
        isPaused: Boolean = false,
    ) {
        val dist = traveledDistanceMeters.coerceAtLeast(0f)
        currentDistanceMeters = dist

        val wrapped = WeatherStage.wrapDistance(dist)
        val stage = WeatherStage.stageForDistance(wrapped)
        currentStage = stage

        val profileA = WeatherProfile.forStage(stage)
        val profileB = WeatherProfile.nextProfile(stage)
        val stageLength = stage.endMeters - stage.startMeters
        val blendWindow = (stageLength * BLEND_FRACTION).coerceIn(70f, 120f)
        val blendStart = stage.endMeters - blendWindow
        val rawT = if (wrapped > blendStart) {
            ((wrapped - blendStart) / blendWindow).coerceIn(0f, 1f)
        } else {
            0f
        }

        state.blendFrom(profileA, profileB, rawT)
        applyLocationFlavor(location)

        if (!weatherEffectsEnabled) {
            // Suppress active falling rain & lightning when player toggles weather off; keep road lighting calm
            state.rainIntensity = 0f
            state.lightningActivity = 0f
            state.lightningFlash = 0f
            lightningPulseAge = 10f
            return
        }

        // Subtle, infrequent distant lightning strictly during storm/night-rain activity
        if (!isPaused && state.lightningActivity > 0.15f) {
            updateLightning(dtSec.coerceIn(0f, 0.05f), state.lightningActivity)
        } else {
            state.lightningFlash = 0f
        }
    }

    private fun applyLocationFlavor(location: GameLocation) {
        // Blend subtle location mood (stronger for Desert/Night City silhouettes, gentle for Pamir/Nordic/Studio)
        val flavorStrength = when (location) {
            GameLocation.NIGHT_CITY -> 0.42f
            GameLocation.DESERT_DUNES -> 0.36f
            GameLocation.GOLDEN_QUARRY -> 0.28f
            GameLocation.ALPINE_OBSIDIAN -> 0.30f
            GameLocation.PAMIR_TAJIKISTAN -> 0.20f
            GameLocation.NORDIC_MIST -> 0.22f
            GameLocation.STUDIO_CONCRETE -> 0.25f
        }
        state.applyLocationBias(
            skyTopBias = location.skyTop,
            skyMidBias = location.skyMid,
            skyHorizonBias = location.skyHorizon,
            fogBias = location.fogColor,
            baseWetness = location.trackWetness,
            strength = flavorStrength,
        )
    }

    private fun updateLightning(dt: Float, activity: Float) {
        lightningTimerSec -= dt
        lightningPulseAge += dt

        if (lightningTimerSec <= 0f) {
            // Deterministic LCG interval: 5.5s .. 11.5s between flashes (never overly frequent)
            lightningSeed = (lightningSeed * 1664525L + 1013904223L) and 0x7FFFFFFFL
            val r0 = (lightningSeed and 0xFFFFL) / 65535f
            lightningSeed = (lightningSeed * 1664525L + 1013904223L) and 0x7FFFFFFFL
            val r1 = (lightningSeed and 0xFFFFL) / 65535f

            lightningTimerSec = (11.5f - activity * 5.2f) + r0 * 4.5f
            lightningPulseAge = 0f
            // Modest capped peak (0.28..0.52) keeps obstacles crisp and never blinds the player
            lightningPeak = (0.28f + r1 * 0.24f) * activity
        }

        val t = lightningPulseAge
        val flash = if (t < 0.72f) {
            // Natural distant double-pulse decay envelope
            val p1 = exp(-t * 14f)
            val p2 = if (t > 0.14f) exp(-(t - 0.14f) * 18f) * 0.62f else 0f
            ((p1 + p2) * lightningPeak).coerceIn(0f, MAX_LIGHTNING_FLASH)
        } else {
            0f
        }
        state.lightningFlash = flash
    }

    companion object {
        // Begin blending over the final 35% of each stage for gradual, cinematic transitions
        private const val BLEND_FRACTION = 0.35f
        private const val MAX_LIGHTNING_FLASH = 0.52f
    }
}
