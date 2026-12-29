package com.example.roll.render

import com.example.roll.core.QualityProfile
import com.example.roll.weather.BlendedWeatherState
import kotlin.math.exp

/**
 * Computes resolution-stable distance fog parameters tied to the active WeatherManager state.
 * Combines smooth exponential visibility falloff (for realistic storm haze) with gentle far clamp
 * so geometry never pops abruptly at any screen resolution or aspect ratio.
 */
class FogRenderer {
    val fogColor = FloatArray(3)
    var fogDensity: Float = 0.01f
        private set
    var fogStart: Float = 32f
        private set
    var fogEnd: Float = 90f
        private set

    fun update(weather: BlendedWeatherState, quality: QualityProfile) {
        val flash = weather.lightningFlash
        // Slight cool blue-white haze lift during distant storm lightning
        fogColor[0] = (weather.fogColor[0] + flash * 0.30f).coerceIn(0f, 1.4f)
        fogColor[1] = (weather.fogColor[1] + flash * 0.36f).coerceIn(0f, 1.4f)
        fogColor[2] = (weather.fogColor[2] + flash * 0.48f).coerceIn(0f, 1.4f)

        val qualityScale = when (quality) {
            QualityProfile.HIGH -> 1.0f
            QualityProfile.MEDIUM -> 1.08f
            QualityProfile.LOW -> 1.18f
        }
        fogDensity = (weather.fogDensity * qualityScale * 0.86f).coerceIn(0.004f, 0.036f)
        fogStart = (weather.fogStart * 1.12f).coerceAtMost(quality.fogStart * 1.28f).coerceAtLeast(16f)
        fogEnd = (weather.fogEnd * 1.22f).coerceAtMost(quality.fogEnd * 1.48f).coerceAtLeast(fogStart + 44f)
    }

    /**
     * Exact CPU mirror of the shader fog equation for unit verification and culling decisions.
     */
    fun computeFogFactor(distanceMeters: Float): Float {
        if (distanceMeters <= 0f) return 0f
        val d = distanceMeters - fogStart * 0.35f
        val expFog = if (d > 0f) 1f - exp(-(d * fogDensity) * (d * fogDensity) * 1.4f) else 0f
        val range = (fogEnd - fogStart).coerceAtLeast(1f)
        val linT = ((distanceMeters - fogStart) / range).coerceIn(0f, 1f)
        val smoothRange = linT * linT * (3f - 2f * linT)
        return (expFog * 0.55f + smoothRange * 0.45f).coerceIn(0f, 1f)
    }
}
