package com.example.roll.weather

import kotlin.math.abs

enum class WeatherStage(
    val id: String,
    val displayName: String,
    val startMeters: Float,
    val endMeters: Float,
) {
    CLEAR_MORNING("clear_morning", "CLEAR MORNING", 0f, 300f),
    CLOUDY("cloudy", "CLOUDY", 300f, 600f),
    FOGGY_SUNSET("foggy_sunset", "FOGGY SUNSET", 600f, 900f),
    LIGHT_RAIN("light_rain", "LIGHT RAIN", 900f, 1200f),
    HEAVY_STORM("heavy_storm", "HEAVY STORM", 1200f, 1600f),
    NIGHT_RAIN("night_rain", "NIGHT RAIN", 1600f, 2000f),
    COLD_MORNING("cold_morning", "COLD MORNING", 2000f, 2400f);

    companion object {
        const val CYCLE_LENGTH_METERS = 2400f

        fun stageForDistance(distanceMeters: Float): WeatherStage {
            val d = wrapDistance(distanceMeters)
            return entries.firstOrNull { d >= it.startMeters && d < it.endMeters } ?: CLEAR_MORNING
        }

        fun wrapDistance(distanceMeters: Float): Float {
            if (distanceMeters <= 0f) return 0f
            val mod = distanceMeters % CYCLE_LENGTH_METERS
            return if (mod < 0f) mod + CYCLE_LENGTH_METERS else mod
        }
    }
}

/**
 * Immutable weather environment preset calibrated in linear color space for ACES Filmic rendering.
 */
data class WeatherProfile(
    val stage: WeatherStage,
    val skyTop: FloatArray,
    val skyMid: FloatArray,
    val skyHorizon: FloatArray,
    val sunDir: FloatArray,
    val sunColor: FloatArray,
    val sunIntensity: Float,
    val ambSkyColor: FloatArray,
    val ambGroundColor: FloatArray,
    val ambIntensity: Float,
    val fillDir: FloatArray,
    val fillColor: FloatArray,
    val fillIntensity: Float,
    val fogDensity: Float,
    val fogColor: FloatArray,
    val fogStart: Float,
    val fogEnd: Float,
    val rainIntensity: Float,
    val windStrength: Float,
    val roadWetness: Float,
    val puddleAmount: Float,
    val surfaceRoughness: Float,
    val colorGradeTint: FloatArray,
    val colorGradeContrast: Float,
    val colorGradeSaturation: Float,
    val bloomStrength: Float,
    val exposure: Float,
    val cloudCoverage: Float,
    val starVisibility: Float,
    val lightningActivity: Float,
    val gripMultiplier: Float,
    val coastMultiplier: Float,
) {
    companion object {
        val CLEAR_MORNING = WeatherProfile(
            stage = WeatherStage.CLEAR_MORNING,
            skyTop = floatArrayOf(0.08f, 0.21f, 0.48f),
            skyMid = floatArrayOf(0.24f, 0.44f, 0.68f),
            skyHorizon = floatArrayOf(0.62f, 0.72f, 0.80f),
            sunDir = floatArrayOf(-0.48f, 0.56f, 0.67f),
            sunColor = floatArrayOf(1.00f, 0.94f, 0.84f),
            sunIntensity = 1.72f,
            ambSkyColor = floatArrayOf(0.38f, 0.52f, 0.72f),
            ambGroundColor = floatArrayOf(0.18f, 0.16f, 0.14f),
            ambIntensity = 0.56f,
            fillDir = floatArrayOf(0.65f, 0.42f, -0.58f),
            fillColor = floatArrayOf(0.54f, 0.68f, 0.84f),
            fillIntensity = 0.34f,
            fogDensity = 0.0085f,
            fogColor = floatArrayOf(0.50f, 0.60f, 0.70f),
            fogStart = 42f,
            fogEnd = 108f,
            rainIntensity = 0.0f,
            windStrength = 0.12f,
            roadWetness = 0.04f,
            puddleAmount = 0.02f,
            surfaceRoughness = 0.80f,
            colorGradeTint = floatArrayOf(1.01f, 1.00f, 0.98f),
            colorGradeContrast = 1.03f,
            colorGradeSaturation = 1.04f,
            bloomStrength = 0.14f,
            exposure = 0.96f,
            cloudCoverage = 0.18f,
            starVisibility = 0.0f,
            lightningActivity = 0.0f,
            gripMultiplier = 1.00f,
            coastMultiplier = 1.00f,
        )

        val CLOUDY = WeatherProfile(
            stage = WeatherStage.CLOUDY,
            skyTop = floatArrayOf(0.14f, 0.19f, 0.27f),
            skyMid = floatArrayOf(0.28f, 0.34f, 0.42f),
            skyHorizon = floatArrayOf(0.49f, 0.54f, 0.60f),
            sunDir = floatArrayOf(-0.24f, 0.68f, 0.69f),
            sunColor = floatArrayOf(0.92f, 0.94f, 0.96f),
            sunIntensity = 1.08f,
            ambSkyColor = floatArrayOf(0.36f, 0.42f, 0.49f),
            ambGroundColor = floatArrayOf(0.14f, 0.15f, 0.16f),
            ambIntensity = 0.66f,
            fillDir = floatArrayOf(0.62f, 0.45f, -0.58f),
            fillColor = floatArrayOf(0.46f, 0.52f, 0.59f),
            fillIntensity = 0.40f,
            fogDensity = 0.0135f,
            fogColor = floatArrayOf(0.39f, 0.44f, 0.50f),
            fogStart = 32f,
            fogEnd = 88f,
            rainIntensity = 0.0f,
            windStrength = 0.32f,
            roadWetness = 0.14f,
            puddleAmount = 0.08f,
            surfaceRoughness = 0.72f,
            colorGradeTint = floatArrayOf(0.97f, 0.99f, 1.02f),
            colorGradeContrast = 1.02f,
            colorGradeSaturation = 0.90f,
            bloomStrength = 0.10f,
            exposure = 0.98f,
            cloudCoverage = 0.72f,
            starVisibility = 0.0f,
            lightningActivity = 0.0f,
            gripMultiplier = 0.99f,
            coastMultiplier = 0.99f,
        )

        val FOGGY_SUNSET = WeatherProfile(
            stage = WeatherStage.FOGGY_SUNSET,
            skyTop = floatArrayOf(0.13f, 0.13f, 0.24f),
            skyMid = floatArrayOf(0.48f, 0.28f, 0.24f),
            skyHorizon = floatArrayOf(0.88f, 0.50f, 0.28f),
            sunDir = floatArrayOf(0.44f, 0.24f, 0.86f),
            sunColor = floatArrayOf(1.00f, 0.66f, 0.36f),
            sunIntensity = 1.88f,
            ambSkyColor = floatArrayOf(0.48f, 0.35f, 0.34f),
            ambGroundColor = floatArrayOf(0.16f, 0.11f, 0.09f),
            ambIntensity = 0.58f,
            fillDir = floatArrayOf(-0.62f, 0.36f, -0.60f),
            fillColor = floatArrayOf(0.32f, 0.38f, 0.58f),
            fillIntensity = 0.36f,
            fogDensity = 0.0195f,
            fogColor = floatArrayOf(0.56f, 0.36f, 0.26f),
            fogStart = 20f,
            fogEnd = 74f,
            rainIntensity = 0.0f,
            windStrength = 0.28f,
            roadWetness = 0.20f,
            puddleAmount = 0.12f,
            surfaceRoughness = 0.64f,
            colorGradeTint = floatArrayOf(1.05f, 0.98f, 0.93f),
            colorGradeContrast = 1.06f,
            colorGradeSaturation = 1.08f,
            bloomStrength = 0.22f,
            exposure = 0.95f,
            cloudCoverage = 0.56f,
            starVisibility = 0.05f,
            lightningActivity = 0.0f,
            gripMultiplier = 0.98f,
            coastMultiplier = 0.98f,
        )

        val LIGHT_RAIN = WeatherProfile(
            stage = WeatherStage.LIGHT_RAIN,
            skyTop = floatArrayOf(0.05f, 0.09f, 0.15f),
            skyMid = floatArrayOf(0.14f, 0.20f, 0.27f),
            skyHorizon = floatArrayOf(0.28f, 0.34f, 0.41f),
            sunDir = floatArrayOf(0.25f, 0.50f, 0.83f),
            sunColor = floatArrayOf(0.76f, 0.85f, 0.96f),
            sunIntensity = 1.02f,
            ambSkyColor = floatArrayOf(0.24f, 0.31f, 0.40f),
            ambGroundColor = floatArrayOf(0.08f, 0.10f, 0.12f),
            ambIntensity = 0.60f,
            fillDir = floatArrayOf(-0.66f, 0.38f, -0.56f),
            fillColor = floatArrayOf(0.32f, 0.44f, 0.58f),
            fillIntensity = 0.40f,
            fogDensity = 0.0175f,
            fogColor = floatArrayOf(0.23f, 0.29f, 0.35f),
            fogStart = 24f,
            fogEnd = 78f,
            rainIntensity = 0.48f,
            windStrength = 0.48f,
            roadWetness = 0.62f,
            puddleAmount = 0.42f,
            surfaceRoughness = 0.38f,
            colorGradeTint = floatArrayOf(0.95f, 0.99f, 1.04f),
            colorGradeContrast = 1.05f,
            colorGradeSaturation = 0.92f,
            bloomStrength = 0.18f,
            exposure = 1.04f,
            cloudCoverage = 0.84f,
            starVisibility = 0.0f,
            lightningActivity = 0.0f,
            gripMultiplier = 0.92f,
            coastMultiplier = 0.94f,
        )

        val HEAVY_STORM = WeatherProfile(
            stage = WeatherStage.HEAVY_STORM,
            skyTop = floatArrayOf(0.018f, 0.032f, 0.058f),
            skyMid = floatArrayOf(0.052f, 0.078f, 0.118f),
            skyHorizon = floatArrayOf(0.115f, 0.155f, 0.205f),
            sunDir = floatArrayOf(-0.34f, 0.56f, 0.75f),
            sunColor = floatArrayOf(0.66f, 0.78f, 0.98f),
            sunIntensity = 0.82f,
            ambSkyColor = floatArrayOf(0.14f, 0.20f, 0.29f),
            ambGroundColor = floatArrayOf(0.045f, 0.055f, 0.075f),
            ambIntensity = 0.52f,
            fillDir = floatArrayOf(0.66f, 0.36f, -0.58f),
            fillColor = floatArrayOf(0.22f, 0.34f, 0.50f),
            fillIntensity = 0.42f,
            fogDensity = 0.0240f,
            fogColor = floatArrayOf(0.105f, 0.140f, 0.185f),
            fogStart = 16f,
            fogEnd = 62f,
            rainIntensity = 1.00f,
            windStrength = 0.92f,
            roadWetness = 0.98f,
            puddleAmount = 0.82f,
            surfaceRoughness = 0.18f,
            colorGradeTint = floatArrayOf(0.92f, 0.98f, 1.06f),
            colorGradeContrast = 1.08f,
            colorGradeSaturation = 0.88f,
            bloomStrength = 0.24f,
            exposure = 1.12f,
            cloudCoverage = 0.98f,
            starVisibility = 0.0f,
            lightningActivity = 1.0f,
            gripMultiplier = 0.86f,
            coastMultiplier = 0.90f,
        )

        val NIGHT_RAIN = WeatherProfile(
            stage = WeatherStage.NIGHT_RAIN,
            skyTop = floatArrayOf(0.010f, 0.018f, 0.044f),
            skyMid = floatArrayOf(0.026f, 0.044f, 0.095f),
            skyHorizon = floatArrayOf(0.120f, 0.100f, 0.135f),
            sunDir = floatArrayOf(0.32f, 0.44f, 0.84f),
            sunColor = floatArrayOf(0.92f, 0.78f, 0.58f),
            sunIntensity = 1.24f,
            ambSkyColor = floatArrayOf(0.12f, 0.20f, 0.35f),
            ambGroundColor = floatArrayOf(0.05f, 0.05f, 0.07f),
            ambIntensity = 0.52f,
            fillDir = floatArrayOf(-0.68f, 0.34f, -0.58f),
            fillColor = floatArrayOf(0.16f, 0.58f, 0.84f),
            fillIntensity = 0.46f,
            fogDensity = 0.0185f,
            fogColor = floatArrayOf(0.075f, 0.085f, 0.130f),
            fogStart = 18f,
            fogEnd = 68f,
            rainIntensity = 0.64f,
            windStrength = 0.46f,
            roadWetness = 0.88f,
            puddleAmount = 0.68f,
            surfaceRoughness = 0.22f,
            colorGradeTint = floatArrayOf(0.94f, 0.99f, 1.05f),
            colorGradeContrast = 1.08f,
            colorGradeSaturation = 1.04f,
            bloomStrength = 0.26f,
            exposure = 1.16f,
            cloudCoverage = 0.62f,
            starVisibility = 0.52f,
            lightningActivity = 0.20f,
            gripMultiplier = 0.89f,
            coastMultiplier = 0.92f,
        )

        val COLD_MORNING = WeatherProfile(
            stage = WeatherStage.COLD_MORNING,
            skyTop = floatArrayOf(0.07f, 0.17f, 0.36f),
            skyMid = floatArrayOf(0.22f, 0.38f, 0.58f),
            skyHorizon = floatArrayOf(0.56f, 0.68f, 0.78f),
            sunDir = floatArrayOf(-0.56f, 0.38f, 0.73f),
            sunColor = floatArrayOf(0.90f, 0.95f, 1.00f),
            sunIntensity = 1.48f,
            ambSkyColor = floatArrayOf(0.32f, 0.46f, 0.66f),
            ambGroundColor = floatArrayOf(0.14f, 0.16f, 0.19f),
            ambIntensity = 0.58f,
            fillDir = floatArrayOf(0.62f, 0.40f, -0.58f),
            fillColor = floatArrayOf(0.46f, 0.64f, 0.84f),
            fillIntensity = 0.36f,
            fogDensity = 0.0145f,
            fogColor = floatArrayOf(0.42f, 0.54f, 0.66f),
            fogStart = 28f,
            fogEnd = 90f,
            rainIntensity = 0.06f,
            windStrength = 0.38f,
            roadWetness = 0.34f,
            puddleAmount = 0.22f,
            surfaceRoughness = 0.56f,
            colorGradeTint = floatArrayOf(0.95f, 0.99f, 1.05f),
            colorGradeContrast = 1.04f,
            colorGradeSaturation = 0.96f,
            bloomStrength = 0.16f,
            exposure = 1.00f,
            cloudCoverage = 0.38f,
            starVisibility = 0.0f,
            lightningActivity = 0.0f,
            gripMultiplier = 0.96f,
            coastMultiplier = 0.96f,
        )

        val ALL: List<WeatherProfile> = listOf(
            CLEAR_MORNING,
            CLOUDY,
            FOGGY_SUNSET,
            LIGHT_RAIN,
            HEAVY_STORM,
            NIGHT_RAIN,
            COLD_MORNING,
        )

        fun forStage(stage: WeatherStage): WeatherProfile = ALL[stage.ordinal]

        fun nextProfile(stage: WeatherStage): WeatherProfile = ALL[(stage.ordinal + 1) % ALL.size]
    }
}

/**
 * Reusable zero-allocation mutable weather state populated each frame by WeatherManager.
 */
class BlendedWeatherState {
    var primaryStage: WeatherStage = WeatherStage.CLEAR_MORNING
    var targetStage: WeatherStage = WeatherStage.CLEAR_MORNING
    var blendFactor: Float = 0f

    val skyTop = FloatArray(3)
    val skyMid = FloatArray(3)
    val skyHorizon = FloatArray(3)
    val sunDir = FloatArray(3)
    val sunColor = FloatArray(3)
    var sunIntensity: Float = 1.5f
    val ambSkyColor = FloatArray(3)
    val ambGroundColor = FloatArray(3)
    var ambIntensity: Float = 0.55f
    val fillDir = FloatArray(3)
    val fillColor = FloatArray(3)
    var fillIntensity: Float = 0.35f
    var fogDensity: Float = 0.01f
    val fogColor = FloatArray(3)
    var fogStart: Float = 36f
    var fogEnd: Float = 96f
    var rainIntensity: Float = 0f
    var windStrength: Float = 0.15f
    var roadWetness: Float = 0f
    var puddleAmount: Float = 0f
    var surfaceRoughness: Float = 0.8f
    val colorGradeTint = FloatArray(3) { 1f }
    var colorGradeContrast: Float = 1f
    var colorGradeSaturation: Float = 1f
    var bloomStrength: Float = 0.15f
    var exposure: Float = 1f
    var cloudCoverage: Float = 0.2f
    var starVisibility: Float = 0f
    var lightningActivity: Float = 0f
    var lightningFlash: Float = 0f
    var gripMultiplier: Float = 1f
    var coastMultiplier: Float = 1f

    fun blendFrom(a: WeatherProfile, b: WeatherProfile, tRaw: Float) {
        val t = smoothstep(tRaw)
        primaryStage = a.stage
        targetStage = b.stage
        blendFactor = t

        lerpVec3(skyTop, a.skyTop, b.skyTop, t)
        lerpVec3(skyMid, a.skyMid, b.skyMid, t)
        lerpVec3(skyHorizon, a.skyHorizon, b.skyHorizon, t)
        lerpVec3(sunDir, a.sunDir, b.sunDir, t)
        normalizeVec3(sunDir)
        lerpVec3(sunColor, a.sunColor, b.sunColor, t)
        sunIntensity = lerp(a.sunIntensity, b.sunIntensity, t)
        lerpVec3(ambSkyColor, a.ambSkyColor, b.ambSkyColor, t)
        lerpVec3(ambGroundColor, a.ambGroundColor, b.ambGroundColor, t)
        ambIntensity = lerp(a.ambIntensity, b.ambIntensity, t)
        lerpVec3(fillDir, a.fillDir, b.fillDir, t)
        normalizeVec3(fillDir)
        lerpVec3(fillColor, a.fillColor, b.fillColor, t)
        fillIntensity = lerp(a.fillIntensity, b.fillIntensity, t)
        fogDensity = lerp(a.fogDensity, b.fogDensity, t)
        lerpVec3(fogColor, a.fogColor, b.fogColor, t)
        fogStart = lerp(a.fogStart, b.fogStart, t)
        fogEnd = lerp(a.fogEnd, b.fogEnd, t)
        rainIntensity = lerp(a.rainIntensity, b.rainIntensity, t)
        windStrength = lerp(a.windStrength, b.windStrength, t)
        roadWetness = lerp(a.roadWetness, b.roadWetness, t)
        puddleAmount = lerp(a.puddleAmount, b.puddleAmount, t)
        surfaceRoughness = lerp(a.surfaceRoughness, b.surfaceRoughness, t)
        lerpVec3(colorGradeTint, a.colorGradeTint, b.colorGradeTint, t)
        colorGradeContrast = lerp(a.colorGradeContrast, b.colorGradeContrast, t)
        colorGradeSaturation = lerp(a.colorGradeSaturation, b.colorGradeSaturation, t)
        bloomStrength = lerp(a.bloomStrength, b.bloomStrength, t)
        exposure = lerp(a.exposure, b.exposure, t)
        cloudCoverage = lerp(a.cloudCoverage, b.cloudCoverage, t)
        starVisibility = lerp(a.starVisibility, b.starVisibility, t)
        lightningActivity = lerp(a.lightningActivity, b.lightningActivity, t)
        gripMultiplier = lerp(a.gripMultiplier, b.gripMultiplier, t)
        coastMultiplier = lerp(a.coastMultiplier, b.coastMultiplier, t)
    }

    /**
     * Blends a subtle portion of the active location palette so each biome retains its identity
     * while the distance-based weather stages still drive overall sky, lighting, fog, and wetness.
     */
    fun applyLocationBias(
        skyTopBias: FloatArray,
        skyMidBias: FloatArray,
        skyHorizonBias: FloatArray,
        fogBias: FloatArray,
        baseWetness: Float,
        strength: Float,
    ) {
        val k = strength.coerceIn(0f, 0.55f)
        if (k > 0.001f) {
            for (i in 0..2) {
                skyTop[i] = lerp(skyTop[i], skyTopBias[i], k * 0.65f)
                skyMid[i] = lerp(skyMid[i], skyMidBias[i], k * 0.60f)
                skyHorizon[i] = lerp(skyHorizon[i], skyHorizonBias[i], k * 0.65f)
                fogColor[i] = lerp(fogColor[i], fogBias[i], k * 0.55f)
            }
        }
        // Only lift wetness slightly for naturally damp locations (like Night City); never suppress storm wetness.
        if (baseWetness > roadWetness) {
            roadWetness = lerp(roadWetness, baseWetness, 0.45f)
            puddleAmount = (puddleAmount + baseWetness * 0.25f).coerceIn(0f, 1f)
            surfaceRoughness = (surfaceRoughness - baseWetness * 0.22f).coerceIn(0.14f, 0.90f)
        }
    }

    companion object {
        fun smoothstep(x: Float): Float {
            val c = x.coerceIn(0f, 1f)
            return c * c * (3f - 2f * c)
        }

        private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

        private fun lerpVec3(out: FloatArray, a: FloatArray, b: FloatArray, t: Float) {
            out[0] = a[0] + (b[0] - a[0]) * t
            out[1] = a[1] + (b[1] - a[1]) * t
            out[2] = a[2] + (b[2] - a[2]) * t
        }

        private fun normalizeVec3(v: FloatArray) {
            val len = kotlin.math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
            if (abs(len) > 1e-6f) {
                v[0] /= len
                v[1] /= len
                v[2] /= len
            }
        }
    }
}
