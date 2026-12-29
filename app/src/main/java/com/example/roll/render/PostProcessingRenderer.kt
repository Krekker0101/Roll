package com.example.roll.render

import android.opengl.GLES30
import com.example.roll.weather.BlendedWeatherState

/**
 * Lightweight OpenGL ES 3.0 post-processing pipeline:
 * - Offscreen HDR/RGBA16F scene render target (gracefully falls back to RGBA8 if unsupported)
 * - Quarter-resolution bright-pass extraction + 2-pass separable Gaussian blur for subtle bloom
 * - Final composite pass: subtle bloom, WeatherProfile color grading, ACES Filmic tone mapping,
 *   restrained cinematic vignette, and gamma-correct sRGB output.
 *
 * Automatically bypassed cleanly on LOW quality or if framebuffer creation fails.
 */
class PostProcessingRenderer {
    private var sceneFbo = 0
    private var sceneColorTex = 0
    private var sceneDepthRbo = 0

    private var bloomFboA = 0
    private var bloomTexA = 0
    private var bloomFboB = 0
    private var bloomTexB = 0

    private var brightShader: ShaderProgram? = null
    private var blurShader: ShaderProgram? = null
    private var compositeShader: ShaderProgram? = null
    private var quadMesh: Mesh? = null

    private var uBrightTex = -1
    private var uBrightThresh = -1

    private var uBlurTex = -1
    private var uBlurDir = -1

    private var uCompScene = -1
    private var uCompBloom = -1
    private var uCompBloomStrength = -1
    private var uCompTint = -1
    private var uCompContrast = -1
    private var uCompSat = -1

    private var width = 0
    private var height = 0
    private var bloomW = 0
    private var bloomH = 0
    private var extensionsChecked = false
    private var useHalfFloat = false
    private var activeHalfFloat = false
    private var ready = false

    fun isAvailable(): Boolean = ready && sceneFbo != 0

    fun initOrResize(screenWidth: Int, screenHeight: Int, preferHalfFloat: Boolean = true) {
        if (screenWidth <= 0 || screenHeight <= 0) return
        if (!extensionsChecked) {
            val exts = GLES30.glGetString(GLES30.GL_EXTENSIONS) ?: ""
            useHalfFloat = exts.contains("EXT_color_buffer_float") || exts.contains("EXT_color_buffer_half_float")
            extensionsChecked = true
        }
        val targetHalfFloat = preferHalfFloat && useHalfFloat
        if (ready && width == screenWidth && height == screenHeight && activeHalfFloat == targetHalfFloat) return

        release()
        width = screenWidth
        height = screenHeight
        bloomW = (screenWidth / 6).coerceAtLeast(48)
        bloomH = (screenHeight / 6).coerceAtLeast(48)
        activeHalfFloat = targetHalfFloat

        val sceneOk = createSceneTarget(width, height, targetHalfFloat) ||
            createSceneTarget(width, height, halfFloat = false)
        if (!sceneOk) {
            release()
            return
        }

        val bloomOkA = createBloomTarget(bloomW, bloomH, targetHalfFloat) { f, t -> bloomFboA = f; bloomTexA = t } ||
            createBloomTarget(bloomW, bloomH, halfFloat = false) { f, t -> bloomFboA = f; bloomTexA = t }
        val bloomOkB = createBloomTarget(bloomW, bloomH, targetHalfFloat) { f, t -> bloomFboB = f; bloomTexB = t } ||
            createBloomTarget(bloomW, bloomH, halfFloat = false) { f, t -> bloomFboB = f; bloomTexB = t }
        if (!bloomOkA || !bloomOkB) {
            release()
            return
        }

        val bs = ShaderProgram(QUAD_VERT, BRIGHT_FRAG)
        val bls = ShaderProgram(QUAD_VERT, BLUR_FRAG)
        val cs = ShaderProgram(QUAD_VERT, COMPOSITE_FRAG)
        if (bs.programId == 0 || bls.programId == 0 || cs.programId == 0) {
            bs.release(); bls.release(); cs.release()
            release()
            return
        }

        brightShader = bs
        blurShader = bls
        compositeShader = cs
        quadMesh = Mesh.createSkyQuad()

        uBrightTex = bs.uniformLocation("uSceneTex")
        uBrightThresh = bs.uniformLocation("uThreshold")
        uBlurTex = bls.uniformLocation("uInputTex")
        uBlurDir = bls.uniformLocation("uTexelStep")
        uCompScene = cs.uniformLocation("uSceneTex")
        uCompBloom = cs.uniformLocation("uBloomTex")
        uCompBloomStrength = cs.uniformLocation("uBloomStrength")
        uCompTint = cs.uniformLocation("uGradeTint")
        uCompContrast = cs.uniformLocation("uContrast")
        uCompSat = cs.uniformLocation("uSaturation")

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        ready = true
    }

    fun beginScenePass() {
        if (!isAvailable()) return
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, sceneFbo)
        GLES30.glViewport(0, 0, width, height)
    }

    fun endSceneAndComposite(weather: BlendedWeatherState) {
        if (!isAvailable()) return
        val mesh = quadMesh ?: return
        val bs = brightShader ?: return
        val bls = blurShader ?: return
        val cs = compositeShader ?: return

        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDepthMask(false)

        // 1. Bright-pass extract into quarter-res bloomFboA
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFboA)
        GLES30.glViewport(0, 0, bloomW, bloomH)
        bs.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneColorTex)
        GLES30.glUniform1i(uBrightTex, 0)
        GLES30.glUniform1f(uBrightThresh, 0.78f)
        mesh.draw()

        // 2. Separable blur horizontal -> bloomFboB
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFboB)
        bls.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTexA)
        GLES30.glUniform1i(uBlurTex, 0)
        GLES30.glUniform2f(uBlurDir, 1.35f / bloomW, 0f)
        mesh.draw()

        // 3. Separable blur vertical -> bloomFboA
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFboA)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTexB)
        GLES30.glUniform2f(uBlurDir, 0f, 1.35f / bloomH)
        mesh.draw()

        // 4. Composite HDR scene + bloom + color grading + ACES Filmic + gamma onto default framebuffer
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, width, height)
        cs.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneColorTex)
        GLES30.glUniform1i(uCompScene, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTexA)
        GLES30.glUniform1i(uCompBloom, 1)
        GLES30.glUniform1f(uCompBloomStrength, weather.bloomStrength + weather.lightningFlash * 0.25f)
        GLES30.glUniform3fv(uCompTint, 1, weather.colorGradeTint, 0)
        GLES30.glUniform1f(uCompContrast, weather.colorGradeContrast)
        GLES30.glUniform1f(uCompSat, weather.colorGradeSaturation)
        mesh.draw()

        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    private fun createSceneTarget(w: Int, h: Int, halfFloat: Boolean): Boolean {
        val fbos = IntArray(1)
        val texs = IntArray(1)
        val rbos = IntArray(1)
        GLES30.glGenFramebuffers(1, fbos, 0)
        GLES30.glGenTextures(1, texs, 0)
        GLES30.glGenRenderbuffers(1, rbos, 0)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texs[0])
        val internalFmt = if (halfFloat) GLES30.GL_RGBA16F else GLES30.GL_RGBA8
        val type = if (halfFloat) GLES30.GL_HALF_FLOAT else GLES30.GL_UNSIGNED_BYTE
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, internalFmt, w, h, 0, GLES30.GL_RGBA, type, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, rbos[0])
        GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT24, w, h)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbos[0])
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, texs[0], 0)
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rbos[0])

        var ok = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
        if (!ok) {
            GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, rbos[0])
            GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT16, w, h)
            GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rbos[0])
            ok = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
        }
        if (ok) {
            sceneFbo = fbos[0]
            sceneColorTex = texs[0]
            sceneDepthRbo = rbos[0]
        } else {
            GLES30.glDeleteFramebuffers(1, fbos, 0)
            GLES30.glDeleteTextures(1, texs, 0)
            GLES30.glDeleteRenderbuffers(1, rbos, 0)
        }
        return ok
    }

    private fun createBloomTarget(w: Int, h: Int, halfFloat: Boolean, store: (Int, Int) -> Unit): Boolean {
        val fbos = IntArray(1)
        val texs = IntArray(1)
        GLES30.glGenFramebuffers(1, fbos, 0)
        GLES30.glGenTextures(1, texs, 0)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texs[0])
        val internalFmt = if (halfFloat) GLES30.GL_RGBA16F else GLES30.GL_RGBA8
        val type = if (halfFloat) GLES30.GL_HALF_FLOAT else GLES30.GL_UNSIGNED_BYTE
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, internalFmt, w, h, 0, GLES30.GL_RGBA, type, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbos[0])
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, texs[0], 0)

        val ok = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
        if (ok) {
            store(fbos[0], texs[0])
        } else {
            GLES30.glDeleteFramebuffers(1, fbos, 0)
            GLES30.glDeleteTextures(1, texs, 0)
        }
        return ok
    }

    fun release() {
        val fbos = intArrayOf(sceneFbo, bloomFboA, bloomFboB).filter { it != 0 }.toIntArray()
        if (fbos.isNotEmpty()) GLES30.glDeleteFramebuffers(fbos.size, fbos, 0)
        val texs = intArrayOf(sceneColorTex, bloomTexA, bloomTexB).filter { it != 0 }.toIntArray()
        if (texs.isNotEmpty()) GLES30.glDeleteTextures(texs.size, texs, 0)
        if (sceneDepthRbo != 0) GLES30.glDeleteRenderbuffers(1, intArrayOf(sceneDepthRbo), 0)

        sceneFbo = 0; sceneColorTex = 0; sceneDepthRbo = 0
        bloomFboA = 0; bloomTexA = 0; bloomFboB = 0; bloomTexB = 0
        brightShader?.release(); brightShader = null
        blurShader?.release(); blurShader = null
        compositeShader?.release(); compositeShader = null
        quadMesh?.release(); quadMesh = null
        width = 0; height = 0
        ready = false
    }

    companion object {
        private const val QUAD_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec2 aPos;
out vec2 vUv;
void main() {
    vUv = aPos * 0.5 + 0.5;
    gl_Position = vec4(aPos, 0.0, 1.0);
}
"""

        private const val BRIGHT_FRAG = """#version 300 es
precision mediump float;
in vec2 vUv;
uniform sampler2D uSceneTex;
uniform float uThreshold;
out vec4 fragColor;
void main() {
    vec3 c = clamp(texture(uSceneTex, vUv).rgb, vec3(0.0), vec3(16.0));
    float lum = dot(c, vec3(0.2126, 0.7152, 0.0722));
    float contrib = smoothstep(uThreshold, uThreshold + 0.45, lum);
    fragColor = vec4(c * contrib, 1.0);
}
"""

        private const val BLUR_FRAG = """#version 300 es
precision mediump float;
in vec2 vUv;
uniform sampler2D uInputTex;
uniform vec2 uTexelStep;
out vec4 fragColor;
void main() {
    vec3 sum = clamp(texture(uInputTex, vUv).rgb, vec3(0.0), vec3(16.0)) * 0.227027;
    sum += clamp(texture(uInputTex, vUv + uTexelStep * 1.384615).rgb, vec3(0.0), vec3(16.0)) * 0.316216;
    sum += clamp(texture(uInputTex, vUv - uTexelStep * 1.384615).rgb, vec3(0.0), vec3(16.0)) * 0.316216;
    sum += clamp(texture(uInputTex, vUv + uTexelStep * 3.230769).rgb, vec3(0.0), vec3(16.0)) * 0.070270;
    sum += clamp(texture(uInputTex, vUv - uTexelStep * 3.230769).rgb, vec3(0.0), vec3(16.0)) * 0.070270;
    fragColor = vec4(sum, 1.0);
}
"""

        private const val COMPOSITE_FRAG = """#version 300 es
precision mediump float;
in vec2 vUv;
uniform sampler2D uSceneTex;
uniform sampler2D uBloomTex;
uniform float uBloomStrength;
uniform vec3 uGradeTint;
uniform float uContrast;
uniform float uSaturation;
out vec4 fragColor;

vec3 acesFilm(vec3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

void main() {
    vec3 scene = clamp(texture(uSceneTex, vUv).rgb, vec3(0.0), vec3(32.0));
    vec3 bloom = clamp(texture(uBloomTex, vUv).rgb, vec3(0.0), vec3(16.0));
    vec3 col = scene + bloom * uBloomStrength;

    // ACES Filmic tone mapping
    col = acesFilm(col);

    // Subtle weather-driven color grading
    col *= uGradeTint;
    float lum = dot(col, vec3(0.2126, 0.7152, 0.0722));
    col = mix(vec3(lum), col, uSaturation);
    col = (col - 0.5) * uContrast + 0.5;

    // Gentle cinematic vignette
    vec2 vigUv = (vUv - 0.5) * vec2(1.15, 1.05);
    float vig = 1.0 - dot(vigUv, vigUv) * 0.24;
    col *= clamp(vig, 0.78, 1.0);

    // Fast sqrt-based gamma-correct sRGB output (avoids 3x slow pow()/log2/exp2 SFU ops)
    vec3 cc = clamp(col, 0.0, 1.0);
    vec3 s1 = sqrt(cc);
    col = mix(s1, sqrt(s1), 0.19);
    fragColor = vec4(col, 1.0);
}
"""
    }
}
