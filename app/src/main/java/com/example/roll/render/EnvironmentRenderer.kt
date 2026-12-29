package com.example.roll.render

import android.content.Context
import android.opengl.GLES30
import com.example.roll.core.GameLocation
import com.example.roll.core.QualityProfile
import com.example.roll.weather.BlendedWeatherState

/**
 * Coordinates the modular OpenGL ES 3.0 cinematic environment pipeline:
 * - SkyboxRenderer (dynamic gradient, clouds, stars, Mie glow, storm lightning sheet, biome horizon)
 * - MaterialSystem (real 1024x1024 dry/wet asphalt & concrete PBR maps + derived Normal/Roughness/AO + cubemap IBL)
 * - PBRShader (Cook-Torrance GGX standard + pit-cutout variant)
 * - FogRenderer (resolution-stable exponential + smoothstep distance fog)
 * - RainParticleSystem (pooled zero-allocation streaks + horizontal road splashes)
 * - PostProcessingRenderer (optional HDR FBO + quarter-res bloom + weather color grading + ACES + gamma)
 *
 * Strictly executes GL calls on the active EGL thread and releases all resources cleanly on context loss.
 */
class EnvironmentRenderer(context: Context) {
    val materials = MaterialSystem(context)
    val sky = SkyboxRenderer()
    val fog = FogRenderer()
    val rain = RainParticleSystem(maxRaindrops = 180, maxSplashes = 36)
    val post = PostProcessingRenderer()

    var pbrShader: PBRShader? = null
        private set
    private var pitPbrShader: PBRShader? = null

    private var surfaceWidth = 0
    private var surfaceHeight = 0
    private var lastQuality: QualityProfile? = null
    private var worldReady = false

    /**
     * Minimal frame-0 setup so the first EGL swap finishes well within Android's SurfaceSyncGroup budget.
     */
    fun initSkyOnly() {
        sky.initOnGlThread()
        worldReady = false
    }

    /**
     * Stage 1 GPU init: compiles PBR shader and uploads textures without stalling alongside FBO creation.
     */
    fun initTexturesStage(quality: QualityProfile) {
        if (pbrShader == null) {
            val base = PBRShader(enablePitCutout = false)
            base.bindStaticSamplerUnits()
            pbrShader = base
        }
        materials.initOnGlThread(quality)
        lastQuality = quality
    }

    /**
     * Stage 2 GPU init: initializes rain shaders/buffers and optional HDR post-processing FBOs.
     */
    fun initEffectsAndPostStage(quality: QualityProfile, allowPostProcess: Boolean = true) {
        if (worldReady) return
        rain.initOnGlThread()
        lastQuality = quality
        if (quality == QualityProfile.HIGH && allowPostProcess && surfaceWidth > 0 && surfaceHeight > 0) {
            post.initOrResize(surfaceWidth, surfaceHeight, preferHalfFloat = true)
        }
        worldReady = true
    }

    /**
     * Deferred frame-1 GPU asset initialization (textures, mipmaps, derived PBR maps, cubemap, shaders, rain).
     */
    fun initWorldResources(quality: QualityProfile, allowPostProcess: Boolean = true) {
        if (worldReady) return
        initTexturesStage(quality)
        initEffectsAndPostStage(quality, allowPostProcess)
    }

    fun ensurePitShader(): PBRShader? {
        pitPbrShader?.let { return it }
        val pit = PBRShader(enablePitCutout = true)
        pit.bindStaticSamplerUnits()
        pitPbrShader = pit
        return pit
    }

    fun onResize(width: Int, height: Int, quality: QualityProfile, allowPostProcess: Boolean = true) {
        if (width <= 0 || height <= 0) return
        val sizeChanged = (width != surfaceWidth || height != surfaceHeight)
        val qualityChanged = (lastQuality != null && lastQuality != quality)
        val wantPost = (quality == QualityProfile.HIGH && allowPostProcess)
        surfaceWidth = width
        surfaceHeight = height
        lastQuality = quality

        if (!worldReady) return
        if (!wantPost) {
            if (post.isAvailable()) post.release()
        } else if (sizeChanged || qualityChanged || !post.isAvailable()) {
            post.initOrResize(width, height, preferHalfFloat = true)
        }
    }

    fun updateFrame(
        dt: Float,
        weather: BlendedWeatherState,
        quality: QualityProfile,
        rainEnabled: Boolean,
        ballX: Float,
        ballY: Float,
        ballZ: Float,
        trackYaw: Float,
        forwardSpeed: Float,
    ) {
        fog.update(weather, quality)
        if (!worldReady) return
        materials.updateEnvironmentCubemap(weather, dt)
        rain.update(
            dt = dt,
            weather = weather,
            quality = quality,
            enabled = rainEnabled,
            ballX = ballX,
            ballY = ballY,
            ballZ = ballZ,
            trackYaw = trackYaw,
            forwardSpeed = forwardSpeed,
        )
    }

    fun beginScenePass(quality: QualityProfile, allowPostProcess: Boolean = true): Boolean {
        val usePost = worldReady && quality == QualityProfile.HIGH && allowPostProcess && post.isAvailable()
        if (usePost) {
            post.beginScenePass()
        }
        return usePost
    }

    fun endScenePass(activePostProcess: Boolean, weather: BlendedWeatherState) {
        if (activePostProcess) {
            post.endSceneAndComposite(weather)
        }
    }

    fun uploadPbrFrameUniforms(
        shader: PBRShader,
        cam: Camera3D,
        weather: BlendedWeatherState,
        loc: GameLocation,
        quality: QualityProfile,
        timeSec: Float,
        ballX: Float,
        ballY: Float,
        ballZ: Float,
        outputLinearHdr: Boolean,
    ) {
        GLES30.glUniform3f(shader.uCamPos, cam.posX, cam.posY, cam.posZ)
        GLES30.glUniform3fv(shader.uSunDir, 1, weather.sunDir, 0)
        GLES30.glUniform3fv(shader.uSunColor, 1, weather.sunColor, 0)
        GLES30.glUniform1f(shader.uSunIntensity, weather.sunIntensity)
        GLES30.glUniform3fv(shader.uAmbSky, 1, weather.ambSkyColor, 0)
        GLES30.glUniform3fv(shader.uAmbGround, 1, weather.ambGroundColor, 0)
        GLES30.glUniform1f(shader.uAmbIntensity, weather.ambIntensity)
        GLES30.glUniform3fv(shader.uFillDir, 1, weather.fillDir, 0)
        GLES30.glUniform3fv(shader.uFillColor, 1, weather.fillColor, 0)
        GLES30.glUniform1f(shader.uFillIntensity, weather.fillIntensity)
        GLES30.glUniform1f(shader.uLightningFlash, weather.lightningFlash)

        GLES30.glUniform3fv(shader.uFogColor, 1, fog.fogColor, 0)
        GLES30.glUniform1f(shader.uFogDensity, fog.fogDensity)
        GLES30.glUniform1f(shader.uFogStart, fog.fogStart)
        GLES30.glUniform1f(shader.uFogEnd, fog.fogEnd)

        GLES30.glUniform1f(shader.uExposure, weather.exposure)
        GLES30.glUniform1i(shader.uOutputLinear, if (outputLinearHdr) 1 else 0)
        GLES30.glUniform1f(shader.uWetness, weather.roadWetness)
        GLES30.glUniform1f(shader.uPuddleAmount, weather.puddleAmount)
        GLES30.glUniform1f(shader.uRainIntensity, weather.rainIntensity)
        GLES30.glUniform1f(shader.uTime, timeSec)
        GLES30.glUniform1f(shader.uTrackGrainScale, loc.trackGrainScale)
        GLES30.glUniform1f(shader.uAlpha, 1.0f)
        GLES30.glUniform1i(shader.uHighQ, if (quality.highLighting) 1 else 0)
        GLES30.glUniform1i(shader.uUseTextures, if (materials.isReady) 1 else 0)
        val nightFactor = (1f - ((weather.sunIntensity - 0.70f) / 0.95f)).coerceIn(0f, 1f)
        GLES30.glUniform1f(shader.uNightFactor, nightFactor)
        GLES30.glUniform1f(shader.uCrosswalkFlag, 0f)

        GLES30.glUniform3f(shader.uBallPos, ballX, ballY, ballZ)
        GLES30.glUniform1i(shader.uPitStyle, loc.pitStyle.code)
    }

    fun drawSky(
        weather: BlendedWeatherState,
        loc: GameLocation,
        timeSec: Float,
        outputLinearHdr: Boolean,
    ) {
        sky.draw(weather, loc, timeSec, outputLinearHdr)
    }

    fun drawRain(vpMatrix: FloatArray, viewMatrix: FloatArray, roadY: Float, lightningFlash: Float) {
        rain.draw(vpMatrix, viewMatrix, roadY, lightningFlash)
    }

    fun release() {
        pbrShader?.release(); pbrShader = null
        pitPbrShader?.release(); pitPbrShader = null
        materials.release()
        sky.release()
        rain.release()
        post.release()
        worldReady = false
    }
}
