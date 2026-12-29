package com.example.roll.core

import android.app.ActivityManager
import android.content.Context

enum class QualityProfile(
    val id: String,
    val label: String,
    val renderScale: Float,
    val fogStart: Float,
    val fogEnd: Float,
    val maxParticles: Int,
    val drawDistance: Float,
    val highLighting: Boolean,
) {
    HIGH(
        id = "high",
        label = "High",
        renderScale = 1.0f,
        fogStart = 38f,
        fogEnd = 92f,
        maxParticles = 96,
        drawDistance = 98f,
        highLighting = true,
    ),
    MEDIUM(
        id = "medium",
        label = "Medium",
        renderScale = 0.80f,
        fogStart = 30f,
        fogEnd = 74f,
        maxParticles = 48,
        drawDistance = 80f,
        highLighting = true,
    ),
    LOW(
        id = "low",
        label = "Low",
        renderScale = 0.65f,
        fogStart = 24f,
        fogEnd = 56f,
        maxParticles = 24,
        drawDistance = 64f,
        highLighting = false,
    );

    companion object {
        fun fromId(id: String?): QualityProfile = entries.firstOrNull { it.id == id } ?: HIGH

        fun recommendForSpecs(
            isLowRamDevice: Boolean,
            memoryClassMb: Int,
            cpuCores: Int,
        ): QualityProfile = when {
            isLowRamDevice || memoryClassMb < 192 || cpuCores <= 4 -> LOW
            memoryClassMb < 384 || cpuCores <= 6 -> MEDIUM
            else -> HIGH
        }

        fun detectRecommended(context: Context): QualityProfile {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val isLowRam = am?.isLowRamDevice ?: false
            val memClass = am?.memoryClass ?: 256
            val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
            return recommendForSpecs(
                isLowRamDevice = isLowRam,
                memoryClassMb = memClass,
                cpuCores = cores,
            )
        }
    }
}
