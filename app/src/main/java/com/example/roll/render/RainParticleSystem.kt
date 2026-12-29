package com.example.roll.render

import android.opengl.GLES30
import com.example.roll.core.QualityProfile
import com.example.roll.weather.BlendedWeatherState
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pooled zero-allocation rain streak & asphalt collision splash system driven by WeatherManager.
 * - Uses primitive arrays only (zero per-frame GC allocation).
 * - Anchors wrapped particles to the visible track frustum around the camera/ball.
 * - Keeps consistent wind slant aligned with WeatherProfile windStrength.
 * - Emits subtle expanding splash rings directly on the wet road deck during rain/storm stages.
 */
class RainParticleSystem(
    val maxRaindrops: Int = 180,
    val maxSplashes: Int = 36,
) {
    // Pooled raindrop coordinates relative to anchor (X = right, Y = up, Z = forward)
    val rx = FloatArray(maxRaindrops)
    val ry = FloatArray(maxRaindrops)
    val rz = FloatArray(maxRaindrops)
    val rSpeed = FloatArray(maxRaindrops)
    val rLen = FloatArray(maxRaindrops)
    val rWidth = FloatArray(maxRaindrops)
    val rAlpha = FloatArray(maxRaindrops)

    // Pooled horizontal road-splash rings (world-local anchored ahead of ball)
    val sx = FloatArray(maxSplashes)
    val sz = FloatArray(maxSplashes)
    val sAge = FloatArray(maxSplashes)
    val sMaxAge = FloatArray(maxSplashes)
    val sSize = FloatArray(maxSplashes)
    private var splashSpawnAccum = 0f

    var activeRainCount: Int = 0
        private set
    var activeSplashCount: Int = 0
        private set

    var rainIntensity: Float = 0f
        private set
    var windStrength: Float = 0.2f
        private set

    private var anchorX = 0f
    private var anchorY = 0f
    private var anchorZ = 0f
    private var anchorCosYaw = 1f
    private var anchorSinYaw = 0f

    private var rainShader: ShaderProgram? = null
    private var rainMesh: DynamicWeatherMesh? = null
    private var splashMesh: DynamicWeatherMesh? = null
    private var uVp = -1
    private var uMode = -1

    private val rng = Random(2026)

    init {
        seedPools()
    }

    private fun seedPools() {
        for (i in 0 until maxRaindrops) {
            rx[i] = (rng.nextFloat() - 0.5f) * (HALF_W * 2f)
            ry[i] = MIN_Y + rng.nextFloat() * (MAX_Y - MIN_Y)
            rz[i] = MIN_Z + rng.nextFloat() * (MAX_Z - MIN_Z)
            rSpeed[i] = 14.0f + rng.nextFloat() * 7.0f
            rLen[i] = 0.72f + rng.nextFloat() * 0.78f
            rWidth[i] = 0.022f + rng.nextFloat() * 0.018f
            rAlpha[i] = 0.20f + rng.nextFloat() * 0.26f
        }
        for (i in 0 until maxSplashes) {
            sAge[i] = 10f
            sMaxAge[i] = 0.34f
        }
    }

    fun initOnGlThread() {
        release()
        val s = ShaderProgram(Shaders.WEATHER_VERTEX_SHADER, SPLASH_AND_RAIN_FRAGMENT)
        rainShader = s
        uVp = s.uniformLocation("uVP")
        uMode = s.uniformLocation("uMode")
        rainMesh = DynamicWeatherMesh(maxQuads = maxRaindrops)
        splashMesh = DynamicWeatherMesh(maxQuads = maxSplashes)
    }

    fun update(
        dt: Float,
        weather: BlendedWeatherState,
        quality: QualityProfile,
        enabled: Boolean,
        ballX: Float,
        ballY: Float,
        ballZ: Float,
        trackYaw: Float,
        forwardSpeed: Float,
    ) {
        val targetIntensity = if (enabled) weather.rainIntensity.coerceIn(0f, 1f) else 0f
        rainIntensity = targetIntensity
        windStrength = weather.windStrength.coerceIn(0f, 1f)

        anchorX = ballX
        anchorY = ballY
        anchorZ = ballZ
        anchorCosYaw = cos(trackYaw)
        anchorSinYaw = sin(trackYaw)

        if (rainIntensity <= 0.01f) {
            activeRainCount = 0
            activeSplashCount = 0
            return
        }

        val qScale = when (quality) {
            QualityProfile.HIGH -> 1.0f
            QualityProfile.MEDIUM -> 0.65f
            QualityProfile.LOW -> 0.36f
        }
        activeRainCount = (maxRaindrops * qScale * (0.28f + 0.72f * rainIntensity))
            .toInt()
            .coerceIn(0, maxRaindrops)

        val spanW = HALF_W * 2f
        val spanY = MAX_Y - MIN_Y
        val spanZ = MAX_Z - MIN_Z
        val windX = 1.6f + windStrength * 4.8f
        val rollScroll = forwardSpeed * dt

        for (i in 0 until activeRainCount) {
            rx[i] += windX * dt
            ry[i] -= rSpeed[i] * (0.85f + rainIntensity * 0.30f) * dt
            rz[i] -= rollScroll * 0.90f + (1.2f + windStrength * 1.4f) * dt

            var x = rx[i]
            while (x > HALF_W) x -= spanW
            while (x < -HALF_W) x += spanW
            rx[i] = x

            var y = ry[i]
            while (y < MIN_Y) y += spanY
            while (y > MAX_Y) y -= spanY
            ry[i] = y

            var z = rz[i]
            while (z < MIN_Z) z += spanZ
            while (z > MAX_Z) z -= spanZ
            rz[i] = z
        }

        // Update pooled road collision splash rings
        val splashCap = (maxSplashes * qScale * rainIntensity).toInt().coerceIn(0, maxSplashes)
        var alive = 0
        for (i in 0 until maxSplashes) {
            if (sAge[i] < sMaxAge[i]) {
                sAge[i] += dt
                sz[i] -= rollScroll
                if (sAge[i] < sMaxAge[i] && sz[i] > -2f) {
                    alive++
                }
            }
        }

        val spawnRate = (18f + rainIntensity * 44f) * qScale
        splashSpawnAccum += dt * spawnRate
        while (splashSpawnAccum >= 1f && alive < splashCap) {
            splashSpawnAccum -= 1f
            val slot = findFreeSplash()
            if (slot >= 0) {
                sx[slot] = (rng.nextFloat() - 0.5f) * 3.9f
                sz[slot] = 1.5f + rng.nextFloat() * 19.0f
                sAge[slot] = 0f
                sMaxAge[slot] = 0.24f + rng.nextFloat() * 0.16f
                sSize[slot] = 0.20f + rng.nextFloat() * 0.22f
                alive++
            }
        }
        activeSplashCount = alive
    }

    private fun findFreeSplash(): Int {
        for (i in 0 until maxSplashes) {
            if (sAge[i] >= sMaxAge[i] || sz[i] <= -2f) return i
        }
        return -1
    }

    fun draw(vpMatrix: FloatArray, viewMatrix: FloatArray, roadY: Float, lightningFlash: Float) {
        if (rainIntensity <= 0.01f) return
        val shader = rainShader ?: return
        val rMesh = rainMesh ?: return
        val sMesh = splashMesh ?: return

        val camRx = viewMatrix[0]; val camRy = viewMatrix[4]; val camRz = viewMatrix[8]
        val camUx = viewMatrix[1]; val camUy = viewMatrix[5]; val camUz = viewMatrix[9]

        val trX = -anchorCosYaw
        val trZ = anchorSinYaw
        val tfX = anchorSinYaw
        val tfZ = anchorCosYaw

        val slant = 0.10f + windStrength * 0.26f
        val flashLift = (lightningFlash * 0.55f).coerceIn(0f, 0.45f)
        val colR = (0.72f + flashLift).coerceAtMost(1f)
        val colG = (0.84f + flashLift * 0.8f).coerceAtMost(1f)
        val colB = (0.96f + flashLift * 0.4f).coerceAtMost(1f)

        rMesh.reset()
        for (i in 0 until activeRainCount) {
            val lz = rz[i]
            val nearFade = ((lz + 2.0f) / 3.8f).coerceIn(0f, 1f)
            val farFade = ((MAX_Z - lz) / 8.5f).coerceIn(0f, 1f)
            val alpha = (rAlpha[i] * (0.35f + 0.65f * rainIntensity) * nearFade * farFade).coerceIn(0f, 0.72f)
            if (alpha < 0.008f) continue

            val wx = anchorX + trX * rx[i] + tfX * lz
            val wy = anchorY + ry[i]
            val wz = anchorZ + trZ * rx[i] + tfZ * lz

            val hw = rWidth[i] * 0.5f
            val hh = rLen[i] * (0.5f + rainIntensity * 0.25f)

            val ux = camRx * hw; val uy = camRy * hw; val uz = camRz * hw
            val vx = (camUx - camRx * slant) * hh
            val vy = (camUy - camRy * slant) * hh
            val vz = (camUz - camRz * slant) * hh
            rMesh.addQuad(wx, wy, wz, ux, uy, uz, vx, vy, vz, colR, colG, colB, alpha)
        }

        sMesh.reset()
        for (i in 0 until maxSplashes) {
            val age = sAge[i]
            val maxA = sMaxAge[i]
            if (age >= maxA || sz[i] <= -2f) continue
            val t = (age / maxA).coerceIn(0f, 1f)
            val r = sSize[i] * (0.28f + t * 0.92f)
            val alpha = (1f - t) * (1f - t) * 0.34f * rainIntensity
            if (alpha < 0.008f) continue

            val wx = anchorX + trX * sx[i] + tfX * sz[i]
            val wy = roadY + 0.028f
            val wz = anchorZ + trZ * sx[i] + tfZ * sz[i]

            sMesh.addQuad(
                wx, wy, wz,
                trX * r, 0f, trZ * r,
                tfX * r, 0f, tfZ * r,
                colR, colG, colB, alpha,
            )
        }

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        shader.use()
        GLES30.glUniformMatrix4fv(uVp, 1, false, vpMatrix, 0)

        GLES30.glUniform1i(uMode, 0)
        rMesh.uploadAndDraw()

        if (activeSplashCount > 0) {
            GLES30.glUniform1i(uMode, 3)
            sMesh.uploadAndDraw()
        }

        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    fun release() {
        rainShader?.release(); rainShader = null
        rainMesh?.release(); rainMesh = null
        splashMesh?.release(); splashMesh = null
    }

    companion object {
        private const val HALF_W = 10.5f
        private const val MIN_Y = -0.5f
        private const val MAX_Y = 11.5f
        private const val MIN_Z = -3.8f
        private const val MAX_Z = 25.0f

        const val SPLASH_AND_RAIN_FRAGMENT = """#version 300 es
precision mediump float;

in vec2 vTexCoord;
in vec3 vColor;
in float vAlpha;

uniform int uMode; // 0 = rain streak, 3 = expanding horizontal road splash ring

out vec4 fragColor;

void main() {
    vec2 p = vTexCoord - vec2(0.5);
    float a = 0.0;
    if (uMode == 3) {
        float d = length(p) * 2.0;
        float ring = 1.0 - smoothstep(0.08, 0.24, abs(d - 0.72));
        float dotC = (1.0 - smoothstep(0.0, 0.22, d)) * 0.45;
        a = clamp(ring + dotC, 0.0, 1.0) * vAlpha;
    } else {
        float rx = abs(p.x) * 2.0;
        float ry = abs(p.y) * 2.0;
        float core = exp(-rx * rx * 5.4) * (1.0 - smoothstep(0.18, 1.0, ry));
        float tip = smoothstep(1.0, 0.20, ry);
        a = core * tip * vAlpha;
    }
    if (a < 0.005) discard;
    fragColor = vec4(vColor, a);
}
"""
    }
}
