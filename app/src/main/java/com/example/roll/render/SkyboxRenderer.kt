package com.example.roll.render

import android.opengl.GLES30
import com.example.roll.core.GameLocation
import com.example.roll.weather.BlendedWeatherState

/**
 * Dynamic atmospheric sky dome renderer blending the active WeatherManager sky gradient,
 * volumetric-style drifting clouds, sun/moon Mie scatter, storm lightning glow, night stars,
 * and location horizon silhouettes (Pamir peaks, Night City skyline, Desert dunes, mountains).
 */
class SkyboxRenderer {
    private var shader: ShaderProgram? = null
    private var skyMesh: Mesh? = null

    private var uTop = -1
    private var uMid = -1
    private var uBot = -1
    private var uSunCol = -1
    private var uSunPos = -1
    private var uExposure = -1
    private var uTime = -1
    private var uSkyStyle = -1
    private var uCloudCoverage = -1
    private var uStarVisibility = -1
    private var uLightning = -1
    private var uOutputLinear = -1

    fun initOnGlThread() {
        release()
        val s = ShaderProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        shader = s
        uTop = s.uniformLocation("uTopColor")
        uMid = s.uniformLocation("uMidColor")
        uBot = s.uniformLocation("uBottomColor")
        uSunCol = s.uniformLocation("uSunColor")
        uSunPos = s.uniformLocation("uSunScreenPos")
        uExposure = s.uniformLocation("uExposure")
        uTime = s.uniformLocation("uTime")
        uSkyStyle = s.uniformLocation("uSkyStyle")
        uCloudCoverage = s.uniformLocation("uCloudCoverage")
        uStarVisibility = s.uniformLocation("uStarVisibility")
        uLightning = s.uniformLocation("uLightningFlash")
        uOutputLinear = s.uniformLocation("uOutputLinear")
        skyMesh = Mesh.createSkyQuad()
    }

    fun draw(
        weather: BlendedWeatherState,
        location: GameLocation,
        timeSec: Float,
        outputLinearHdr: Boolean,
    ) {
        val s = shader ?: return
        val mesh = skyMesh ?: return
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDepthMask(false)
        s.use()
        GLES30.glUniform3fv(uTop, 1, weather.skyTop, 0)
        GLES30.glUniform3fv(uMid, 1, weather.skyMid, 0)
        GLES30.glUniform3fv(uBot, 1, weather.skyHorizon, 0)
        GLES30.glUniform3fv(uSunCol, 1, weather.sunColor, 0)
        val sunScreenX = (0.5f + weather.sunDir[0] * 0.42f).coerceIn(0.12f, 0.88f)
        val sunScreenY = (0.42f + weather.sunDir[1] * 0.34f).coerceIn(0.26f, 0.84f)
        GLES30.glUniform2f(uSunPos, sunScreenX, sunScreenY)
        GLES30.glUniform1f(uExposure, weather.exposure)
        GLES30.glUniform1f(uTime, timeSec)
        GLES30.glUniform1i(uSkyStyle, location.skyStyle.code)
        GLES30.glUniform1f(uCloudCoverage, weather.cloudCoverage)
        GLES30.glUniform1f(uStarVisibility, weather.starVisibility)
        GLES30.glUniform1f(uLightning, weather.lightningFlash)
        GLES30.glUniform1i(uOutputLinear, if (outputLinearHdr) 1 else 0)
        mesh.draw()
        GLES30.glDepthMask(true)
    }

    fun release() {
        shader?.release(); shader = null
        skyMesh?.release(); skyMesh = null
    }

    companion object {
        const val VERTEX_SHADER = """#version 300 es
precision highp float;

layout(location = 0) in vec2 aPos;

out vec2 vUv;

void main() {
    vUv = aPos * 0.5 + 0.5;
    gl_Position = vec4(aPos, 1.0, 1.0);
}
"""

        const val FRAGMENT_SHADER = """#version 300 es
precision mediump float;

in vec2 vUv;

uniform vec3 uTopColor;
uniform vec3 uMidColor;
uniform vec3 uBottomColor;
uniform vec3 uSunColor;
uniform vec2 uSunScreenPos;
uniform float uExposure;
uniform highp float uTime;
uniform int uSkyStyle;
uniform float uCloudCoverage;
uniform float uStarVisibility;
uniform float uLightningFlash;
uniform int uOutputLinear;

out vec4 fragColor;

float skyHash(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float cloudNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = skyHash(i);
    float b = skyHash(i + vec2(1.0, 0.0));
    float c = skyHash(i + vec2(0.0, 1.0));
    float d = skyHash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

vec3 acesFilm(vec3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

void main() {
    float y = clamp(vUv.y, 0.0, 1.0);
    vec3 col = (y < 0.46)
        ? mix(uBottomColor, uMidColor, smoothstep(0.0, 0.46, y))
        : mix(uMidColor, uTopColor, smoothstep(0.46, 1.0, y));

    // Distant night stars fading naturally during daytime or heavy cloud cover
    float starAmt = uStarVisibility * (1.0 - uCloudCoverage * 0.72);
    if (starAmt > 0.02 || uSkyStyle == 2) {
        float effStar = max(starAmt, (uSkyStyle == 2) ? 0.55 * (1.0 - uCloudCoverage * 0.5) : 0.0);
        vec2 starGrid = floor(vUv * vec2(110.0, 160.0));
        float star = step(0.992, skyHash(starGrid)) * smoothstep(0.42, 0.85, y);
        col += vec3(0.84, 0.90, 1.0) * star * effStar * (0.60 + 0.40 * sin(uTime * 1.9 + starGrid.x));
    }

    // Multi-layer soft drifting clouds tied to WeatherProfile cloudCoverage
    float cloudMask = smoothstep(0.32, 0.54, y) * (1.0 - smoothstep(0.86, 1.0, y));
    if (cloudMask > 0.01 && uCloudCoverage > 0.05) {
        vec2 cuv = vec2(vUv.x * 4.6 + uTime * 0.018, (y - 0.30) * 5.2);
        float c1 = cloudNoise(cuv);
        float c2 = cloudNoise(cuv * 2.15 + vec2(-uTime * 0.012, 1.7));
        float fbm = c1 * 0.65 + c2 * 0.35;
        float thresh = mix(0.74, 0.24, clamp(uCloudCoverage, 0.0, 1.0));
        float density = smoothstep(thresh, thresh + 0.32, fbm) * cloudMask;
        vec3 cloudCol = mix(uMidColor * 0.86, mix(uBottomColor, uSunColor, 0.32) * 1.18, c2 * 0.7 + 0.3);
        // Subtle blue-white under-lit cloud glow during storm lightning
        cloudCol += vec3(0.55, 0.70, 1.0) * uLightningFlash * (0.45 + c1 * 0.95);
        col = mix(col, cloudCol, density * (0.28 + uCloudCoverage * 0.52));
    }

    // Atmospheric Mie sun / moon glow softened naturally by thick clouds
    vec2 sDiff = (vUv - uSunScreenPos) * vec2(0.85, 1.45);
    float sDist = length(sDiff);
    float sunVis = 1.0 - uCloudCoverage * 0.62;
    float glowAmt = ((uSkyStyle == 2) ? 0.22 : 0.36) * sunVis;
    float coreAmt = ((uSkyStyle == 2) ? 0.32 : 0.56) * sunVis;
    col += uSunColor * (exp(-sDist * 3.4) * glowAmt + exp(-sDist * 18.0) * coreAmt);

    // Ambient distant lightning sheet flash on upper horizon
    if (uLightningFlash > 0.005) {
        float horizonSheet = exp(-abs(y - 0.44) * 5.2);
        col += vec3(0.52, 0.68, 1.0) * uLightningFlash * (0.24 + horizonSheet * 0.72);
    }

    // Biome-specific distant horizon silhouettes
    if (uSkyStyle == 3) {
        float p1 = 0.28 + abs(sin(vUv.x * 5.2 + 0.4)) * 0.14 + sin(vUv.x * 16.0) * 0.025 + sin(vUv.x * 31.0) * 0.011;
        float p2 = 0.23 + abs(sin(vUv.x * 7.8 + 1.9)) * 0.085 + sin(vUv.x * 22.0) * 0.018;
        if (y < p1) {
            float snow = smoothstep(p1 - 0.065, p1 - 0.012, y);
            float ridgeShade = 0.72 + 0.28 * cos(vUv.x * 16.0 + 0.4);
            vec3 rockCol = mix(uBottomColor * 0.52, vec3(0.24, 0.28, 0.36), 0.55) * ridgeShade;
            vec3 snowCol = mix(vec3(0.62, 0.74, 0.88), uSunColor * 1.02, ridgeShade);
            col = mix(rockCol, snowCol, snow);
        }
        if (y < p2) {
            vec3 nearSlope = mix(uBottomColor * 0.42, vec3(0.20, 0.19, 0.18), smoothstep(0.0, p2, y));
            col = mix(nearSlope, col, smoothstep(p2 - 0.025, p2, y) * 0.35);
        }
    } else if (uSkyStyle == 2) {
        float bx = floor(vUv.x * 28.0);
        float bh = 0.21 + skyHash(vec2(bx, 1.0)) * 0.125;
        if (y < bh) {
            vec3 bCol = vec3(0.022, 0.030, 0.056);
            float win = step(0.35, fract(vUv.x * 112.0)) * step(0.38, fract(y * 120.0));
            float lit = step(0.76, skyHash(vec2(floor(vUv.x * 112.0), floor(y * 120.0)))) * win;
            vec3 wCol = mix(vec3(1.0, 0.76, 0.42), vec3(0.45, 0.80, 1.0), skyHash(vec2(bx, 4.2)));
            col = mix(bCol, wCol * 1.25, lit * 0.78 * smoothstep(0.14, bh, y));
        }
    } else if (uSkyStyle == 1) {
        float d1 = 0.265 + sin(vUv.x * 4.5 + 0.6) * 0.038 + cos(vUv.x * 9.0) * 0.015;
        float d2 = 0.220 + sin(vUv.x * 6.0 + 2.3) * 0.028;
        if (y < d1) {
            float sunlit = smoothstep(d1 - 0.04, d1, y);
            col = mix(uBottomColor * 0.66, uSunColor * 0.72, sunlit * 0.55);
        }
        if (y < d2) {
            col = mix(uBottomColor * 0.42, uBottomColor * 0.68, smoothstep(0.0, d2, y));
        }
    } else {
        float m1 = 0.26 + sin(vUv.x * 6.2 + 0.8) * 0.042 + sin(vUv.x * 13.5) * 0.017;
        float m2 = 0.215 + sin(vUv.x * 8.0 + 2.6) * 0.032 + sin(vUv.x * 18.0) * 0.013;
        if (y < m1) {
            col = mix(uBottomColor * 0.66, col, smoothstep(m1 - 0.05, m1, y) * 0.6 + 0.15);
        }
        if (y < m2) {
            col = mix(uBottomColor * 0.46, uBottomColor * 0.66, smoothstep(0.0, m2, y));
        }
    }

    if (uOutputLinear == 1) {
        fragColor = vec4(col * uExposure, 1.0);
    } else {
        vec3 cc = clamp(acesFilm(col * uExposure), 0.0, 1.0);
        vec3 s1 = sqrt(cc);
        col = mix(s1, sqrt(s1), 0.19);
        fragColor = vec4(col, 1.0);
    }
}
"""
    }
}
