package com.example.roll.core

/**
 * Procedural surface texture patterns rendered directly on the 3D ball sphere.
 * Maps cleanly to shader surface modes in Shaders.kt.
 */
data class BallTexture(
    val id: String,
    val name: String,
    val subtitle: String,
    val scoreCost: Int,
    val surfaceMode: Int, // 1=classic, 2=meridian, 3=cross, 11=carbon, 12=geodesic, 13=brushed
) {
    companion object {
        val ALL: List<BallTexture> = listOf(
            BallTexture(
                id = "classic",
                name = "Classic",
                subtitle = "Band & Caps",
                scoreCost = 0,
                surfaceMode = 1,
            ),
            BallTexture(
                id = "meridian",
                name = "Meridian",
                subtitle = "Dual Stripe",
                scoreCost = 120,
                surfaceMode = 2,
            ),
            BallTexture(
                id = "orbital",
                name = "Orbital",
                subtitle = "Cross Rings",
                scoreCost = 220,
                surfaceMode = 3,
            ),
            BallTexture(
                id = "carbon",
                name = "Carbon",
                subtitle = "Woven Twill",
                scoreCost = 360,
                surfaceMode = 11,
            ),
            BallTexture(
                id = "geodesic",
                name = "Geodesic",
                subtitle = "Facet Grid",
                scoreCost = 520,
                surfaceMode = 12,
            ),
            BallTexture(
                id = "brushed",
                name = "Brushed",
                subtitle = "Machined Rings",
                scoreCost = 680,
                surfaceMode = 13,
            ),
        )

        fun byId(id: String?): BallTexture = ALL.firstOrNull { it.id == id } ?: ALL.first()
    }
}

/**
 * Custom glowing particle trails emitted while rolling, earned with in-game score points.
 * Colors are calibrated in linear RGB for ACES Filmic & additive glow blending.
 */
data class BallTrail(
    val id: String,
    val name: String,
    val subtitle: String,
    val scoreCost: Int,
    val primaryColor: FloatArray,
    val secondaryColor: FloatArray,
    val isAdditive: Boolean,
    val sizeScale: Float,
    val durationSec: Float,
    val emitIntervalSec: Float,
    val minSpeedRatio: Float,
    val driftSpread: Float,
) {
    companion object {
        val ALL: List<BallTrail> = listOf(
            BallTrail(
                id = "mist",
                name = "Mist",
                subtitle = "Subtle Trail",
                scoreCost = 0,
                primaryColor = floatArrayOf(0.80f, 0.84f, 0.88f),
                secondaryColor = floatArrayOf(0.55f, 0.62f, 0.70f),
                isAdditive = false,
                sizeScale = 0.85f,
                durationSec = 0.26f,
                emitIntervalSec = 0.048f,
                minSpeedRatio = 0.56f,
                driftSpread = 0.16f,
            ),
            BallTrail(
                id = "cyan_glow",
                name = "Cyan Glow",
                subtitle = "Luminous Wake",
                scoreCost = 100,
                primaryColor = floatArrayOf(0.16f, 0.90f, 0.92f),
                secondaryColor = floatArrayOf(0.24f, 0.58f, 0.98f),
                isAdditive = true,
                sizeScale = 1.25f,
                durationSec = 0.36f,
                emitIntervalSec = 0.032f,
                minSpeedRatio = 0.24f,
                driftSpread = 0.20f,
            ),
            BallTrail(
                id = "solar",
                name = "Solar",
                subtitle = "Warm Embers",
                scoreCost = 220,
                primaryColor = floatArrayOf(1.00f, 0.54f, 0.14f),
                secondaryColor = floatArrayOf(1.00f, 0.86f, 0.32f),
                isAdditive = true,
                sizeScale = 1.32f,
                durationSec = 0.40f,
                emitIntervalSec = 0.030f,
                minSpeedRatio = 0.22f,
                driftSpread = 0.26f,
            ),
            BallTrail(
                id = "aurora",
                name = "Aurora",
                subtitle = "Prism Drift",
                scoreCost = 380,
                primaryColor = floatArrayOf(0.20f, 0.96f, 0.74f),
                secondaryColor = floatArrayOf(0.32f, 0.62f, 1.00f),
                isAdditive = true,
                sizeScale = 1.42f,
                durationSec = 0.46f,
                emitIntervalSec = 0.028f,
                minSpeedRatio = 0.20f,
                driftSpread = 0.28f,
            ),
            BallTrail(
                id = "crimson",
                name = "Crimson",
                subtitle = "Kinetic Pulse",
                scoreCost = 550,
                primaryColor = floatArrayOf(1.00f, 0.24f, 0.22f),
                secondaryColor = floatArrayOf(1.00f, 0.62f, 0.18f),
                isAdditive = true,
                sizeScale = 1.40f,
                durationSec = 0.42f,
                emitIntervalSec = 0.028f,
                minSpeedRatio = 0.20f,
                driftSpread = 0.24f,
            ),
            BallTrail(
                id = "starlight",
                name = "Starlight",
                subtitle = "Bright Shimmer",
                scoreCost = 800,
                primaryColor = floatArrayOf(0.95f, 0.97f, 1.00f),
                secondaryColor = floatArrayOf(0.45f, 0.86f, 1.00f),
                isAdditive = true,
                sizeScale = 1.50f,
                durationSec = 0.50f,
                emitIntervalSec = 0.024f,
                minSpeedRatio = 0.18f,
                driftSpread = 0.34f,
            ),
        )

        fun byId(id: String?): BallTrail = ALL.firstOrNull { it.id == id } ?: ALL.first()
    }
}
