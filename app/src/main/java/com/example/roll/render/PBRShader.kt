package com.example.roll.render

/**
 * OpenGL ES 3.0 Cook-Torrance GGX PBR shader suite with:
 * - Real Base Color, Normal, Roughness, AO, and optional Metallic texture maps
 * - Dry <-> Wet asphalt blending driven by WeatherManager roadWetness & puddleAmount
 * - Subtle animated concentric water ripples inside wet road puddles during rainfall
 * - Dynamic procedural cubemap environment reflections (IBL Fresnel + GGX specular)
 * - Grounded ball & obstacle contact AO shadows
 * - Resolution-stable exponential + smoothstep distance fog
 * - Dual output mode: HDR linear output (when PostProcessingRenderer bloom is active)
 *   or direct ACES Filmic + sRGB gamma output (when bypassed on LOW quality).
 */
class PBRShader(enablePitCutout: Boolean) {
    private val program = ShaderProgram(
        VERTEX_SHADER,
        if (enablePitCutout) PIT_DECK_FRAGMENT_SHADER else FRAGMENT_SHADER,
    )

    val uMvp = program.uniformLocation("uMVP")
    val uModel = program.uniformLocation("uModel")
    val uNormal = program.uniformLocation("uNormalMatrix")
    val uBase = program.uniformLocation("uBaseColor")
    val uAccent = program.uniformLocation("uAccentColor")
    val uMetallic = program.uniformLocation("uMetallic")
    val uRoughness = program.uniformLocation("uRoughness")
    val uEmissive = program.uniformLocation("uEmissive")
    val uMode = program.uniformLocation("uSurfaceMode")
    val uUseTextures = program.uniformLocation("uUseTextures")

    val uAlbedoMap = program.uniformLocation("uAlbedoMap")
    val uWetAlbedoMap = program.uniformLocation("uWetAlbedoMap")
    val uNormalMap = program.uniformLocation("uNormalMap")
    val uRoughnessMap = program.uniformLocation("uRoughnessMap")
    val uAoMap = program.uniformLocation("uAoMap")
    val uEnvCube = program.uniformLocation("uEnvCube")

    val uCamPos = program.uniformLocation("uCameraPos")
    val uSunDir = program.uniformLocation("uSunDir")
    val uSunColor = program.uniformLocation("uSunColor")
    val uSunIntensity = program.uniformLocation("uSunIntensity")
    val uAmbSky = program.uniformLocation("uAmbSkyColor")
    val uAmbGround = program.uniformLocation("uAmbGroundColor")
    val uAmbIntensity = program.uniformLocation("uAmbIntensity")
    val uFillDir = program.uniformLocation("uFillDir")
    val uFillColor = program.uniformLocation("uFillColor")
    val uFillIntensity = program.uniformLocation("uFillIntensity")
    val uLightningFlash = program.uniformLocation("uLightningFlash")

    val uFogColor = program.uniformLocation("uFogColor")
    val uFogDensity = program.uniformLocation("uFogDensity")
    val uFogStart = program.uniformLocation("uFogStart")
    val uFogEnd = program.uniformLocation("uFogEnd")

    val uExposure = program.uniformLocation("uExposure")
    val uOutputLinear = program.uniformLocation("uOutputLinear")
    val uWetness = program.uniformLocation("uTrackWetness")
    val uPuddleAmount = program.uniformLocation("uPuddleAmount")
    val uRainIntensity = program.uniformLocation("uRainIntensity")
    val uTime = program.uniformLocation("uTime")
    val uTrackGrainScale = program.uniformLocation("uTrackGrainScale")
    val uAlpha = program.uniformLocation("uAlpha")
    val uHighQ = program.uniformLocation("uHighQuality")
    val uNightFactor = program.uniformLocation("uNightFactor")
    val uCrosswalkFlag = program.uniformLocation("uCrosswalkFlag")

    val uBallPos = program.uniformLocation("uBallPos")
    val uShadowEn = program.uniformLocation("uShadowEnabled")
    val uObs0 = program.uniformLocation("uObsShadow0")
    val uObs1 = program.uniformLocation("uObsShadow1")
    val uObs2 = program.uniformLocation("uObsShadow2")

    val uPit0 = program.uniformLocation("uPit0")
    val uPit1 = program.uniformLocation("uPit1")
    val uPitStyle = program.uniformLocation("uPitStyle")

    fun use() = program.use()

    fun bindStaticSamplerUnits() {
        program.use()
        android.opengl.GLES30.glUniform1i(uAlbedoMap, 0)
        android.opengl.GLES30.glUniform1i(uWetAlbedoMap, 1)
        android.opengl.GLES30.glUniform1i(uNormalMap, 2)
        android.opengl.GLES30.glUniform1i(uRoughnessMap, 3)
        android.opengl.GLES30.glUniform1i(uAoMap, 4)
        android.opengl.GLES30.glUniform1i(uEnvCube, 5)
    }

    fun release() = program.release()

    companion object {
        private const val PI = 3.14159265f
        private const val INV_PI = 0.31830989f

        const val VERTEX_SHADER = """#version 300 es
precision highp float;

layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aTexCoord;

uniform mat4 uMVP;
uniform mat4 uModel;
uniform mat3 uNormalMatrix;

out vec3 vWorldPos;
out vec3 vWorldNormal;
out vec3 vLocalPos;
out vec2 vTexCoord;

void main() {
    vec4 worldPos = uModel * vec4(aPosition, 1.0);
    vWorldPos = worldPos.xyz;
    vWorldNormal = normalize(uNormalMatrix * aNormal);
    vLocalPos = aPosition;
    vTexCoord = aTexCoord;
    gl_Position = uMVP * vec4(aPosition, 1.0);
}
"""

        private const val FRAGMENT_BODY = """
in vec3 vWorldPos;
in vec3 vWorldNormal;
in vec3 vLocalPos;
in vec2 vTexCoord;

uniform vec3 uBaseColor;
uniform vec3 uAccentColor;
uniform float uMetallic;
uniform float uRoughness;
uniform float uEmissive;
uniform int uSurfaceMode; // 0=concrete arch, 1..3/11..13=ball, 4=asphalt deck, 5=hazard, 6=horizon floor, 7=curb concrete, 8=pit wall, 9=pit rim, 10=city tower
uniform int uUseTextures;

uniform sampler2D uAlbedoMap;
uniform sampler2D uWetAlbedoMap;
uniform sampler2D uNormalMap;
uniform sampler2D uRoughnessMap;
uniform sampler2D uAoMap;
uniform samplerCube uEnvCube;

uniform vec3 uCameraPos;
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform float uSunIntensity;
uniform vec3 uAmbSkyColor;
uniform vec3 uAmbGroundColor;
uniform float uAmbIntensity;
uniform vec3 uFillDir;
uniform vec3 uFillColor;
uniform float uFillIntensity;
uniform float uLightningFlash;

uniform vec3 uFogColor;
uniform float uFogDensity;
uniform float uFogStart;
uniform float uFogEnd;

uniform float uExposure;
uniform int uOutputLinear;
uniform float uTrackWetness;
uniform float uPuddleAmount;
uniform float uRainIntensity;
uniform float uTime;
uniform float uTrackGrainScale;
uniform float uAlpha;
uniform int uHighQuality;
uniform float uNightFactor;
uniform float uCrosswalkFlag;

uniform vec3 uBallPos;
uniform float uShadowEnabled;
uniform vec4 uObsShadow0;
uniform vec4 uObsShadow1;
uniform vec4 uObsShadow2;

uniform vec4 uPit0;
uniform vec4 uPit1;
uniform int uPitStyle;

out vec4 fragColor;

float hash21(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float fastNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float stripMask(float v, float width) {
    return 1.0 - smoothstep(width * 0.80, width * 1.20, abs(v));
}

vec3 srgbToLinear(vec3 c) {
    // Fast cubic sRGB->linear approximation (0 pow/log2/exp2 SFU ops, error < 0.002)
    return c * (c * (c * 0.305306 + 0.682171) + 0.012523);
}

vec3 linearToSrgb(vec3 c) {
    vec3 cc = clamp(c, 0.0, 1.0);
    vec3 s1 = sqrt(cc);
    return mix(s1, sqrt(s1), 0.19);
}

vec3 acesFilm(vec3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

// Animated concentric rain puddle ripples (lightweight cell-based analytic rings)
vec2 rainRippleGrad(vec2 uv, float t) {
    vec2 p = uv * 1.9;
    vec2 cell = floor(p);
    vec2 f = fract(p) - 0.5;
    float rnd = hash21(cell);
    float phase = fract(t * 0.92 + rnd * 3.7);
    vec2 jitter = (vec2(hash21(cell + 1.3), hash21(cell + 7.1)) - 0.5) * 0.42;
    vec2 d = f - jitter;
    float dist = length(d) + 1e-4;
    float ring = sin((dist - phase * 0.46) * 42.0);
    float env = exp(-abs(dist - phase * 0.46) * 18.0) * (1.0 - phase) * step(dist, 0.48);
    return (d / dist) * ring * env;
}

// Cook-Torrance GGX normal distribution (capped for mobile HDR safety)
float distributionGGX(float ndh, float roughness) {
    float a = roughness * roughness;
    float a2 = max(a * a, 0.0001);
    float denom = (ndh * ndh * (a2 - 1.0) + 1.0);
    return min(a2 / max($PI * denom * denom, 0.0001), 64.0);
}

// Schlick-GGX geometry term
float geometrySchlickGGX(float ndx, float k) {
    return ndx / (ndx * (1.0 - k) + k);
}

// Fresnel-Schlick with roughness attenuation for IBL
vec3 fresnelSchlickRoughness(float cosTheta, vec3 F0, float roughness) {
    float omc = clamp(1.0 - cosTheta, 0.0, 1.0);
    float f2 = omc * omc;
    float f5 = f2 * f2 * omc;
    return F0 + (max(vec3(1.0 - roughness), F0) - F0) * f5;
}

float obsAO(vec3 wp, vec4 sh) {
    if (sh.w <= 0.01) return 1.0;
    vec2 d = wp.xz - sh.xz;
    float d2 = dot(d, d);
    return 1.0 - exp(-d2 / (sh.w * sh.w * 0.55)) * 0.46;
}

#ifdef ALLOW_PIT_DISCARD
float pitNormDist(vec2 wpXZ, vec4 pit) {
    if (pit.z <= 0.05) return 99.0;
    vec2 d = wpXZ - pit.xy;
    float nx = d.x / pit.z;
    float nz = d.y / pit.w;
    return sqrt(nx * nx + nz * nz);
}
#endif

void main() {
    float nLen2 = dot(vWorldNormal, vWorldNormal);
    vec3 N = (nLen2 > 1e-6) ? (vWorldNormal * inversesqrt(nLen2)) : vec3(0.0, 1.0, 0.0);
    vec3 vDiff = uCameraPos - vWorldPos;
    float vLen2 = dot(vDiff, vDiff);
    vec3 V = (vLen2 > 1e-6) ? (vDiff * inversesqrt(vLen2)) : vec3(0.0, 0.0, -1.0);
    vec3 L = normalize(uSunDir);

    vec3 albedo = uBaseColor;
    float roughness = clamp(uRoughness, 0.08, 1.0);
    float metallic = clamp(uMetallic, 0.0, 1.0);
    float ao = 1.0;
    float clearcoat = 0.0;
    float puddleMask = 0.0;

    if (uSurfaceMode == 0) {
        // Architectural concrete piers & overhead arches with real Base Color + Normal + Roughness + AO maps
        vec2 cUv = vec2(vWorldPos.x * 0.24 + vWorldPos.z * 0.24, vWorldPos.y * 0.24);
        if (uUseTextures == 1) {
            vec3 texA = srgbToLinear(texture(uAlbedoMap, cUv).rgb);
            vec3 texN = texture(uNormalMap, cUv).rgb * 2.0 - 1.0;
            float texR = texture(uRoughnessMap, cUv).r;
            float texAo = texture(uAoMap, cUv).r;
            albedo = mix(uBaseColor, texA * (uBaseColor / max(vec3(0.11, 0.12, 0.14), vec3(0.03))) * 0.55, 0.72);
            albedo = mix(albedo, texA * 1.12, 0.42);
            roughness = clamp(mix(roughness, texR, 0.78), 0.22, 0.96);
            ao *= mix(0.65, 1.0, texAo);
            // Tangent-free micro-bump on concrete faces
            vec3 bumpN = vec3(texN.x, texN.y * 0.5, texN.y) * 0.22;
            N = normalize(N + bumpN);
        } else {
            float cNoise = fastNoise(vWorldPos.xz * 0.65 + vWorldPos.y * 0.45);
            albedo *= (0.90 + cNoise * 0.16);
        }
        float grad = smoothstep(-0.8, 1.2, vLocalPos.y);
        ao *= mix(0.74, 1.0, grad);
        if (uTrackWetness > 0.05) {
            float rainDark = uTrackWetness * 0.22 * smoothstep(0.0, 0.9, N.y + 0.35);
            albedo *= (1.0 - rainDark);
            roughness = mix(roughness, 0.28, uTrackWetness * 0.48 * max(N.y, 0.0));
        }
    } else if (uSurfaceMode == 1 || uSurfaceMode == 2 || uSurfaceMode == 3 ||
               uSurfaceMode == 11 || uSurfaceMode == 12 || uSurfaceMode == 13) {
        // Premium Glossy Pearl Ceramic Ball (plus custom customization textures)
        vec3 lp = normalize(vLocalPos);
        clearcoat = 0.88;
        if (uSurfaceMode == 1) {
            float eq = stripMask(lp.y, 0.16);
            float eqRim = stripMask(lp.y, 0.21) - eq;
            float pole = smoothstep(0.89, 0.93, abs(lp.y));
            float tick = smoothstep(0.90, 0.95, abs(lp.x)) * (1.0 - smoothstep(0.24, 0.30, abs(lp.y)));
            albedo = mix(albedo, vec3(0.05, 0.07, 0.09), eqRim * 0.60);
            albedo = mix(albedo, uAccentColor, max(eq, pole * 0.88));
            albedo = mix(albedo, vec3(0.94, 0.96, 0.98), tick * 0.40);
            roughness = mix(roughness, 0.11, eq * 0.45);
        } else if (uSurfaceMode == 2) {
            float b1 = stripMask(lp.x, 0.13);
            float b2 = stripMask(lp.z, 0.13);
            albedo = mix(albedo, uAccentColor, max(b1, b2));
        } else if (uSurfaceMode == 3) {
            float d1 = stripMask((lp.x + lp.y) * 0.7071, 0.12);
            float d2 = stripMask((lp.y - lp.z) * 0.7071, 0.12);
            albedo = mix(albedo, uAccentColor, max(d1, d2));
        } else if (uSurfaceMode == 11) {
            float u = atan(lp.z, lp.x + 1e-6) * 3.8197;
            float v = asin(clamp(lp.y, -1.0, 1.0)) * 7.6394;
            float diag = fract((u + v) * 0.5);
            float crossDiag = fract((u - v) * 0.5);
            float checker = step(0.5, fract(u * 0.5)) * step(0.5, fract(v * 0.5)) +
                (1.0 - step(0.5, fract(u * 0.5))) * (1.0 - step(0.5, fract(v * 0.5)));
            float weave = mix(smoothstep(0.0, 0.35, diag), smoothstep(0.0, 0.35, crossDiag), checker);
            albedo *= mix(0.68, 1.12, weave);
            roughness = clamp(mix(roughness + 0.14, roughness * 0.68, weave), 0.08, 0.85);
            float eqPin = stripMask(lp.y, 0.055);
            albedo = mix(albedo, uAccentColor, eqPin * 0.92);
        } else if (uSurfaceMode == 12) {
            float l1 = abs(fract((lp.x * 0.866 + lp.y * 0.5) * 3.2) - 0.5);
            float l2 = abs(fract((lp.x * 0.866 - lp.y * 0.5) * 3.2) - 0.5);
            float l3 = abs(fract((lp.z * 0.866 + lp.y * 0.5) * 3.2) - 0.5);
            float edge = 1.0 - smoothstep(0.02, 0.09, min(min(l1, l2), l3));
            albedo = mix(albedo, uAccentColor, edge * 0.88);
            roughness = mix(roughness, 0.10, edge * 0.70);
        } else if (uSurfaceMode == 13) {
            float brush = 0.5 + 0.5 * sin(lp.y * 62.0);
            float groove = smoothstep(0.84, 0.98, abs(sin(lp.y * 12.566)));
            albedo *= mix(0.86, 1.08, brush);
            albedo = mix(albedo, uAccentColor, groove * 0.85);
            roughness = clamp(roughness + (0.5 - brush) * 0.12, 0.08, 0.80);
        }
        // Subtle rain bead gloss when rolling in rain
        roughness = mix(roughness, 0.06, uRainIntensity * 0.35);
    } else if (uSurfaceMode == 4) {
        // Real PBR Asphalt Deck: Dry Asphalt + Wet Asphalt blending + Puddles + Animated Rain Ripples
        float u = vTexCoord.x;
        float v = vTexCoord.y;
        float edgeDist = min(u, 1.0 - u);

        float slabId = floor(v * 0.25);
        float slabTone = hash21(vec2(slabId, 3.7));
        float slabLocal = fract(v * 0.25);
        float seamDist = min(slabLocal, 1.0 - slabLocal);

        // Tile 1024x1024 PBR maps seamlessly across road width and length
        vec2 roadUv = vec2(u * 1.15, v * 0.24) * uTrackGrainScale;
        float broad = fastNoise(vec2(u * 2.1, v * 0.16) + vec2(slabTone * 1.7, 0.0));
        float mid = fastNoise(vec2(u * 7.5, v * 0.65));

        float camDist = length(uCameraPos - vWorldPos);
        if (uUseTextures == 1) {
            vec3 dryAlb = srgbToLinear(texture(uAlbedoMap, roadUv).rgb);
            // Skip second full-res texture fetch when road is dry
            vec3 texAlbedo = (uTrackWetness > 0.02)
                ? mix(dryAlb, srgbToLinear(texture(uWetAlbedoMap, roadUv).rgb), clamp(uTrackWetness, 0.0, 1.0))
                : dryAlb;
            // Keep subtle location tint while preserving crisp graphite aggregate contrast
            albedo = mix(texAlbedo, texAlbedo * (uBaseColor * 5.2), 0.34);
            if (uHighQuality == 1) {
                vec3 nSample = texture(uNormalMap, roadUv).rgb * 2.0 - 1.0;
                float rSample = texture(uRoughnessMap, roadUv).r;
                float aoSample = texture(uAoMap, roadUv).r;
                roughness = clamp(mix(rSample, uRoughness, 0.36), 0.10, 0.94);
                ao *= mix(0.68, 1.0, aoSample);
                float nStrength = (1.0 - uTrackWetness * 0.55) * 0.55;
                N = normalize(N + vec3(nSample.x * nStrength, 0.0, nSample.y * nStrength));
            } else {
                roughness = clamp(uRoughness, 0.18, 0.92);
            }
        } else {
            albedo *= (0.86 + broad * 0.22 + (mid - 0.5) * 0.12);
        }

        // Subtle cured slab variation
        albedo *= (0.93 + slabTone * 0.12);

        if (N.y > 0.55) {
#ifdef ALLOW_PIT_DISCARD
            if (uPit0.z > 0.05 || uPit1.z > 0.05) {
                float p0 = pitNormDist(vWorldPos.xz, uPit0);
                float p1 = pitNormDist(vWorldPos.xz, uPit1);
                float pDist = min(p0, p1);
                float rimJagged = (uPitStyle == 1) ? 0.0 : (fastNoise(vWorldPos.xz * 7.5) - 0.5) * 0.14;
                if (pDist + rimJagged < 0.94) {
                    discard;
                }
                if (pDist < 1.48) {
                    float halo = 1.0 - smoothstep(0.95, 1.46, pDist + rimJagged);
                    if (uPitStyle == 1) {
                        albedo *= (1.0 - halo * 0.46);
                        vec2 pOff = vWorldPos.xz - (p0 < p1 ? uPit0.xy : uPit1.xy);
                        float dashAng = fract(atan(pOff.y, pOff.x + 1e-6) * 1.273);
                        float warn = smoothstep(1.22, 1.26, pDist) * (1.0 - smoothstep(1.30, 1.34, pDist)) * step(0.45, dashAng);
                        albedo = mix(albedo, vec3(0.95, 0.62, 0.12), warn * 0.72);
                    } else {
                        float dustCol = (uPitStyle == 2) ? 1.18 : 0.78;
                        albedo *= mix(1.0, dustCol, halo * 0.50);
                        float crack = (1.0 - smoothstep(0.0, 0.09, abs(fastNoise(vWorldPos.xz * 9.0) - 0.5))) * halo;
                        albedo *= (1.0 - crack * 0.62);
                    }
                }
            }
#endif
            // Subtle worn tire/ball tracks
            float dc = (u - 0.5) * 4.0;
            float dl = (u - 0.30) * 6.5;
            float dr = (u - 0.70) * 6.5;
            float wear = clamp(exp(-dc * dc) * 0.60 + (exp(-dl * dl) + exp(-dr * dr)) * 0.50, 0.0, 1.0);
            albedo *= (1.0 - wear * 0.11);
            roughness = mix(roughness, roughness * 0.78, wear);

            // Recessed drainage gutter beside curbs
            float gutter = 1.0 - smoothstep(0.014, 0.055, edgeDist);
            albedo *= (1.0 - gutter * 0.22);
            roughness = mix(roughness, 0.14, gutter * (0.35 + uTrackWetness * 0.65));

            // Beveled 4m expansion joint
            float jointGroove = 1.0 - smoothstep(0.002, 0.014, seamDist);
            float jointLipHi = (1.0 - smoothstep(0.012, 0.030, abs(slabLocal - 0.022))) * 0.10;
            float jointLipLo = (1.0 - smoothstep(0.012, 0.030, abs(slabLocal - 0.978))) * 0.10;
            albedo *= (1.0 - jointGroove * 0.44 - jointLipLo + jointLipHi);

            // Painted thermo-plastic lane lines + shoulder speed ticks
            float railLine = stripMask(edgeDist - 0.072, 0.010);
            float outerPin = stripMask(edgeDist - 0.044, 0.0045);
            float dashPeriod = fract(v * 0.25);
            float centerDash = (1.0 - smoothstep(0.007, 0.015, abs(u - 0.5))) * (1.0 - smoothstep(0.40, 0.46, dashPeriod));
            float tickPeriod = fract(v * 0.5);
            float speedTick = (1.0 - smoothstep(0.0, 0.038, abs(edgeDist - 0.112))) *
                (1.0 - smoothstep(0.14, 0.20, tickPeriod)) * 0.32;
            float paintWear = 0.80 + 0.20 * mid;
            float painted = clamp((railLine * 0.82 + centerDash * 0.64 + outerPin * 0.36 + speedTick) * paintWear, 0.0, 1.0);
            albedo = mix(albedo, uAccentColor, painted * 0.88);
            roughness = mix(roughness, 0.30, painted * 0.50);

            // Organic puddle mask driven by WeatherManager roadWetness & puddleAmount
            if (uTrackWetness > 0.02) {
                float puddleNoise = broad * 0.68 + mid * 0.32;
                float threshold = mix(0.76, 0.32, clamp(uPuddleAmount, 0.0, 1.0));
                puddleMask = smoothstep(threshold - 0.12, threshold + 0.10, puddleNoise) * clamp(uTrackWetness * 1.15, 0.0, 1.0);
                albedo *= (1.0 - uTrackWetness * 0.16 - puddleMask * 0.30);
                roughness = mix(roughness, 0.055, puddleMask);
                clearcoat = max(clearcoat, uTrackWetness * 0.35 + puddleMask * 0.65);

                // Flatten micro-normal smoothly inside puddles & add animated rain ripple rings within crisp range
                vec3 flatN = vec3(0.0, 1.0, 0.0);
                N = normalize(mix(N, flatN, puddleMask * 0.88));
                if (uHighQuality == 1 && uRainIntensity > 0.08 && puddleMask > 0.12 && camDist < 42.0) {
                    vec2 rip = rainRippleGrad(vWorldPos.xz, uTime) * (0.095 * uRainIntensity * puddleMask);
                    N = normalize(N + vec3(rip.x, 0.0, rip.y));
                }
            }

            // Grounded AO along curbs
            ao *= mix(0.48, 1.0, smoothstep(0.0, 0.14, edgeDist));

            // Dynamic soft contact shadow beneath ball
            if (uShadowEnabled > 0.5) {
                float h = max(0.0, uBallPos.y - vWorldPos.y - 0.36);
                vec2 sd = vWorldPos.xz - uBallPos.xz + L.xz * (0.24 + h * 0.55);
                float sr = 0.44 + h * 0.24;
                float softS = exp(-dot(sd, sd) / (sr * sr * 0.58));
                float fade = clamp(1.0 - h * 0.18, 0.18, 1.0);
                ao *= (1.0 - softS * 0.72 * fade);

                vec2 cd = vWorldPos.xz - uBallPos.xz;
                float coreAO = exp(-dot(cd, cd) / (0.14 + h * 0.22));
                ao *= (1.0 - coreAO * 0.58 * clamp(1.0 - h * 0.45, 0.0, 1.0));
            }
            ao *= obsAO(vWorldPos, uObsShadow0);
            ao *= obsAO(vWorldPos, uObsShadow1);
            ao *= obsAO(vWorldPos, uObsShadow2);
        } else {
            // Viaduct side fascia uses architectural concrete styling
            float skirtJoint = 1.0 - smoothstep(0.004, 0.022, seamDist);
            albedo *= (0.82 - skirtJoint * 0.34);
            ao *= mix(0.56, 0.96, smoothstep(-0.3, 0.4, N.y + 0.35));
        }
        // Keep asphalt strictly non-metallic for physical realism
        metallic = 0.02;
    } else if (uSurfaceMode == 5) {
        // Hazard block with crisp warning stripe & contact AO
        float band = stripMask(vTexCoord.y - 0.52, 0.11);
        float cNoise = fastNoise(vWorldPos.xz * 2.5 + vWorldPos.y * 2.0);
        albedo *= (0.93 + cNoise * 0.12);
        albedo = mix(albedo, uAccentColor, band * 0.58);
        ao *= mix(0.62, 1.0, smoothstep(0.0, 0.32, vTexCoord.y));
        roughness = mix(roughness, 0.18, uTrackWetness * 0.45);
        clearcoat = uTrackWetness * 0.30;
    } else if (uSurfaceMode == 7) {
        // Detailed Concrete Barriers / Curbs with Base Color + Normal + Roughness + AO maps
        float v = vTexCoord.y;
        float blockLocal = fract(v * 0.5);
        float blockSeam = 1.0 - smoothstep(0.006, 0.028, min(blockLocal, 1.0 - blockLocal));
        float topMask = smoothstep(0.62, 0.92, N.y);

        if (uUseTextures == 1) {
            vec2 bUv = vec2(v * 0.28, vWorldPos.y * 0.42 + vTexCoord.x * 0.30);
            vec3 texA = srgbToLinear(texture(uAlbedoMap, bUv).rgb);
            albedo = mix(uBaseColor, texA * 1.18, 0.65);
            if (uHighQuality == 1) {
                vec3 texN = texture(uNormalMap, bUv).rgb * 2.0 - 1.0;
                float texR = texture(uRoughnessMap, bUv).r;
                float texAo = texture(uAoMap, bUv).r;
                roughness = clamp(mix(0.84, texR, 0.72), 0.30, 0.96);
                ao *= mix(0.68, 1.0, texAo);
                N = normalize(N + vec3(texN.x * 0.20, 0.0, texN.y * 0.20));
            } else {
                roughness = 0.84;
            }
        } else {
            float stoneNoise = fastNoise(vec2(v * 1.4, vWorldPos.y * 2.2));
            albedo *= (0.88 + stoneNoise * 0.18);
        }
        albedo *= (1.0 - blockSeam * 0.40);
        albedo = mix(albedo, uAccentColor, topMask * 0.16);
        if (uMetallic > 0.25) {
            float diag = step(0.52, fract((v * 0.5 + vWorldPos.y * 0.65)));
            albedo = mix(albedo, uAccentColor * 0.72, diag * (1.0 - topMask) * 0.22);
        }
        if (uTrackWetness > 0.05) {
            albedo *= (1.0 - uTrackWetness * 0.20);
            roughness = mix(roughness, 0.30, uTrackWetness * 0.50);
        }
        ao *= mix(0.56, 1.0, smoothstep(0.0, 0.55, N.y + 0.45));
    } else if (uSurfaceMode == 8) {
        float u = vTexCoord.x;
        float v = vTexCoord.y;
        float depthFade = exp(-v * 6.8);
        if (uPitStyle == 1) {
            float row = floor(v * 34.0);
            float brickU = fract(u * 14.0 + mod(row, 2.0) * 0.5);
            float brickV = fract(v * 34.0);
            float mortar = (1.0 - smoothstep(0.02, 0.08, min(brickU, 1.0 - brickU))) +
                (1.0 - smoothstep(0.04, 0.12, min(brickV, 1.0 - brickV)));
            vec3 brick = vec3(0.24, 0.11, 0.08) * (0.82 + 0.30 * hash21(vec2(floor(u * 14.0), row)));
            albedo = mix(brick, vec3(0.07, 0.07, 0.07), clamp(mortar, 0.0, 1.0)) * depthFade;
            roughness = 0.28;
        } else if (uPitStyle == 2) {
            float strata = 0.68 + 0.32 * sin(v * 42.0 + fastNoise(vec2(u * 8.0, v * 12.0)) * 3.0);
            albedo = vec3(0.42, 0.26, 0.13) * strata * depthFade;
        } else if (uPitStyle == 3) {
            float rock = fastNoise(vec2(u * 12.0, v * 28.0));
            vec3 rimDust = vec3(0.42, 0.39, 0.34);
            vec3 cliff = vec3(0.14, 0.15, 0.17) * (0.65 + rock * 0.65);
            albedo = mix(rimDust, cliff, smoothstep(0.0, 0.14, v)) * depthFade;
        } else {
            float n = fastNoise(vec2(u * 14.0, v * 26.0));
            vec3 subBase = mix(vec3(0.12, 0.11, 0.10), vec3(0.24, 0.18, 0.13), smoothstep(0.04, 0.16, v));
            albedo = subBase * (0.72 + n * 0.56) * depthFade;
        }
        ao = clamp(depthFade * 1.15, 0.0, 1.0);
    } else if (uSurfaceMode == 9) {
        float u = vTexCoord.x;
        float n = fastNoise(vec2(u * 18.0, vTexCoord.y * 8.0));
        if (uPitStyle == 1) {
            float bolts = smoothstep(0.86, 0.96, abs(sin(u * 3.14159 * 12.0))) * smoothstep(0.35, 0.65, vTexCoord.y);
            albedo = mix(vec3(0.08, 0.09, 0.11), vec3(0.24, 0.26, 0.29), bolts * 0.65);
            float stripe = step(0.55, fract(u * 6.0)) * smoothstep(0.68, 0.94, vTexCoord.y);
            albedo = mix(albedo, vec3(0.95, 0.56, 0.10), stripe * 0.34);
            metallic = 0.72;
            roughness = mix(0.30, 0.16, uTrackWetness);
        } else {
            albedo = uBaseColor * (0.78 + n * 0.36);
            roughness = mix(0.80, 0.36, uTrackWetness);
        }
    } else if (uSurfaceMode == 10) {
        float winU = vWorldPos.z * 0.55;
        float winV = vWorldPos.y * 0.65;
        vec2 cell = floor(vec2(winU, winV));
        vec2 f = fract(vec2(winU, winV));
        float isWin = step(0.20, f.x) * step(f.x, 0.80) * step(0.26, f.y) * step(f.y, 0.78);
        float litRnd = hash21(cell + vec2(3.1, 7.3));
        float isLit = step(0.62, litRnd) * isWin;
        vec3 winCol = (litRnd > 0.84) ? vec3(0.45, 0.78, 1.00) : vec3(1.00, 0.78, 0.44);
        albedo = mix(uBaseColor, winCol, isLit * 0.88);
        ao = 0.88;
        if (isLit > 0.5) {
            albedo = winCol * 1.45; // triggers subtle cinematic bloom on lit city windows
        }
    } else if (uSurfaceMode == 14) {
        // Architectural multi-story building facade with recessed glass, mullions, spandrels,
        // ground-floor retail windows, cornice trim, and subtle weather-driven interior glow
        vec3 nAbs = abs(N);
        float horizCoord = (nAbs.x > nAbs.z) ? vWorldPos.z : vWorldPos.x;
        float yLocal = vTexCoord.y; // 0 = street base, 1 = roof line
        float yWorld = vWorldPos.y;
        float isRoof = step(0.75, N.y);

        if (isRoof > 0.5) {
            albedo = uBaseColor * 0.72;
            roughness = mix(0.86, 0.34, uTrackWetness);
            ao = 0.90;
        } else {
            // Subtle architectural concrete/plaster grain (skip noise on LOW quality)
            vec3 wallCol = (uHighQuality == 1)
                ? uBaseColor * (0.90 + fastNoise(vec2(horizCoord * 0.55, yWorld * 0.45)) * 0.16)
                : uBaseColor;
            // Ground-floor retail band (0..3.6m)
            float isGroundFloor = 1.0 - smoothstep(0.08, 0.12, yLocal);
            float winU = fract(horizCoord * 0.46);
            float winV = fract(yWorld * 0.31);
            float isUpperWin = step(0.16, winU) * step(winU, 0.84) * step(0.24, winV) * step(winV, 0.86) * (1.0 - isGroundFloor);
            float isShopWin = step(0.10, winU) * step(winU, 0.90) * step(0.25, yWorld) * (1.0 - step(3.2, yWorld));
            float winMask = clamp(isUpperWin + isShopWin, 0.0, 1.0);

            vec2 cell = floor(vec2(horizCoord * 0.46, yWorld * 0.31));
            float rnd = hash21(cell + vec2(5.7, 2.3));
            float litThreshold = mix(0.92, 0.50, clamp(uNightFactor, 0.0, 1.0));
            float isLit = step(litThreshold, rnd) * isUpperWin;
            float shopLit = isShopWin * clamp(0.20 + uNightFactor * 0.80, 0.0, 1.0);

            vec3 glassTint = mix(vec3(0.10, 0.16, 0.24), uAccentColor * 0.45, 0.35);
            vec3 warmInterior = mix(vec3(1.00, 0.82, 0.54), vec3(0.66, 0.84, 1.00), step(0.82, rnd));
            vec3 winColor = mix(glassTint, warmInterior * (0.65 + uNightFactor * 0.85), max(isLit, shopLit * 0.72));

            albedo = mix(wallCol, winColor, winMask);
            roughness = mix(mix(0.82, 0.38, uTrackWetness), 0.10, winMask);
            metallic = mix(0.04, 0.42, winMask);
            clearcoat = max(clearcoat, winMask * 0.75);

            // Subtle floor slab ledge & roof parapet cornice
            float cornice = smoothstep(0.94, 0.97, yLocal);
            float slabLine = 1.0 - smoothstep(0.0, 0.08, abs(winV - 0.05));
            albedo = mix(albedo, uBaseColor * 1.12, cornice * 0.60);
            albedo *= (1.0 - slabLine * 0.14 * (1.0 - isGroundFloor));
            ao *= mix(0.68, 1.0, smoothstep(0.0, 0.18, yLocal));
            if (isLit > 0.5 && uNightFactor > 0.25) {
                albedo += warmInterior * (0.35 * uNightFactor);
            } else if (shopLit > 0.25 && uNightFactor > 0.15) {
                albedo += vec3(1.0, 0.84, 0.56) * (0.28 * shopLit);
            }
        }
    } else if (uSurfaceMode == 15) {
        // Raised Concrete Boulevard Sidewalk with 1.8m paving slab joints & real PBR texture
        float u = vWorldPos.x * 0.34;
        float v = vWorldPos.z * 0.34;
        vec2 sUv = vec2(u, v);
        if (uUseTextures == 1) {
            vec3 texA = srgbToLinear(texture(uAlbedoMap, sUv).rgb);
            albedo = mix(uBaseColor * 0.52, texA * (uBaseColor * 3.8), 0.70);
            if (uHighQuality == 1) {
                vec3 texN = texture(uNormalMap, sUv).rgb * 2.0 - 1.0;
                float texR = texture(uRoughnessMap, sUv).r;
                float texAo = texture(uAoMap, sUv).r;
                roughness = clamp(mix(0.84, texR, 0.68), 0.22, 0.96);
                ao *= mix(0.72, 1.0, texAo);
                N = normalize(N + vec3(texN.x * 0.18, 0.0, texN.y * 0.18));
            } else {
                roughness = 0.84;
            }
        } else {
            albedo *= (0.88 + fastNoise(vWorldPos.xz * 0.9) * 0.18);
        }
        // Subtle 1.8m paving stone joints
        vec2 grid = abs(fract(vWorldPos.xz * 0.55) - 0.5);
        float joint = 1.0 - smoothstep(0.015, 0.055, min(grid.x, grid.y));
        albedo *= (1.0 - joint * 0.18);
        if (uTrackWetness > 0.05) {
            albedo *= (1.0 - uTrackWetness * 0.22);
            roughness = mix(roughness, 0.24, uTrackWetness * 0.62);
            clearcoat = max(clearcoat, uTrackWetness * 0.25);
        }
        metallic = 0.02;
    } else if (uSurfaceMode == 16) {
        // Wide Boulevard Asphalt Road Shoulder + Parking Bay Markings + Zebra Crosswalks
        float u = vTexCoord.x; // 0 = inner playable edge, 1 = outer curb gutter
        float v = vTexCoord.y; // longitudinal meters along road
        vec2 rUv = vec2(vWorldPos.x * 0.19, vWorldPos.z * 0.19);
        float broad = fastNoise(vWorldPos.xz * 0.22);
        float mid = fastNoise(vWorldPos.xz * 0.85);
        float camDist = length(uCameraPos - vWorldPos);
        if (uUseTextures == 1) {
            vec3 dryAlb = srgbToLinear(texture(uAlbedoMap, rUv).rgb);
            vec3 texA = (uTrackWetness > 0.02)
                ? mix(dryAlb, srgbToLinear(texture(uWetAlbedoMap, rUv).rgb), clamp(uTrackWetness, 0.0, 1.0))
                : dryAlb;
            albedo = mix(texA, texA * (uBaseColor * 4.8), 0.26);
            if (uHighQuality == 1) {
                vec3 nSample = texture(uNormalMap, rUv).rgb * 2.0 - 1.0;
                float rSample = texture(uRoughnessMap, rUv).r;
                float aoSample = texture(uAoMap, rUv).r;
                roughness = clamp(mix(rSample, uRoughness, 0.36), 0.10, 0.94);
                ao *= mix(0.70, 1.0, aoSample);
                float nStr = (1.0 - uTrackWetness * 0.55) * 0.48;
                N = normalize(N + vec3(nSample.x * nStr, 0.0, nSample.y * nStr));
            } else {
                roughness = clamp(uRoughness, 0.18, 0.92);
            }
        } else {
            albedo *= (0.86 + broad * 0.20);
        }
        // Subtle dashed traffic lane divider & curb gutter
        float laneDash = (1.0 - smoothstep(0.015, 0.032, abs(u - 0.52))) * (1.0 - smoothstep(0.36, 0.44, fract(v * 0.18)));
        float curbGutter = 1.0 - smoothstep(0.04, 0.14, 1.0 - u);
        albedo = mix(albedo, vec3(0.84, 0.86, 0.88), laneDash * 0.70);
        albedo *= (1.0 - curbGutter * 0.22);
        // Optional crisp white zebra crosswalk stripes near segment entrance
        if (uCrosswalkFlag > 0.5) {
            float cwLen = 1.0 - smoothstep(0.18, 0.26, abs(mod(v, 24.0) - 2.8) * 0.16);
            float stripe = step(0.46, fract(vWorldPos.x * 0.88));
            albedo = mix(albedo, vec3(0.90, 0.91, 0.92), cwLen * stripe * 0.78);
        }
        // Wet puddles matching playable center road (skipped completely when dry)
        if (uTrackWetness > 0.02) {
            float puddleNoise = broad * 0.68 + mid * 0.32;
            float threshold = mix(0.78, 0.34, clamp(uPuddleAmount, 0.0, 1.0));
            puddleMask = smoothstep(threshold - 0.12, threshold + 0.10, puddleNoise) * clamp(uTrackWetness * 1.15, 0.0, 1.0);
            albedo *= (1.0 - uTrackWetness * 0.16 - puddleMask * 0.28);
            roughness = mix(roughness, 0.055, puddleMask);
            clearcoat = max(clearcoat, uTrackWetness * 0.35 + puddleMask * 0.65);
            vec3 flatN = vec3(0.0, 1.0, 0.0);
            N = normalize(mix(N, flatN, puddleMask * 0.86));
            if (uHighQuality == 1 && uRainIntensity > 0.08 && puddleMask > 0.12 && camDist < 38.0) {
                vec2 rip = rainRippleGrad(vWorldPos.xz, uTime) * (0.085 * uRainIntensity * puddleMask);
                N = normalize(N + vec3(rip.x, 0.0, rip.y));
            }
        }
        ao *= mix(0.58, 1.0, smoothstep(0.0, 0.18, 1.0 - u));
        metallic = 0.02;
    } else if (uSurfaceMode == 17) {
        // Shimmering Riverside Water reflecting sky cubemap & gentle animated ripples
        vec2 wUv = vWorldPos.xz * 0.32;
        float r1 = fastNoise(wUv + vec2(uTime * 0.08, -uTime * 0.05));
        float r2 = fastNoise(wUv * 2.1 + vec2(-uTime * 0.06, uTime * 0.09));
        N = normalize(vec3((r1 - 0.5) * 0.14, 1.0, (r2 - 0.5) * 0.14));
        albedo = mix(vec3(0.04, 0.13, 0.20), vec3(0.09, 0.22, 0.30), r1 * 0.7);
        roughness = 0.07;
        metallic = 0.18;
        clearcoat = 0.90;
        puddleMask = 1.0;
    } else if (uSurfaceMode == 18) {
        // Organic Boulevard Tree Foliage with gentle sunlit variation
        float leaf = fastNoise(vWorldPos.xz * 2.2 + vWorldPos.y * 1.8);
        albedo = uBaseColor * (0.72 + leaf * 0.52);
        roughness = 0.78;
        metallic = 0.0;
        ao *= mix(0.58, 1.0, smoothstep(-0.5, 0.6, N.y + 0.25));
    }

    // Cook-Torrance GGX PBR Direct Lighting
    vec3 H = normalize(L + V);
    float ndl = max(dot(N, L), 0.0);
    float ndv = max(dot(N, V), 0.001);
    float ndh = max(dot(N, H), 0.0);
    float hdv = max(dot(H, V), 0.0);

    vec3 F0 = mix(vec3(0.04), albedo, metallic);
    float omhdv = clamp(1.0 - hdv, 0.0, 1.0);
    float f2 = omhdv * omhdv;
    vec3 F = F0 + (1.0 - F0) * (f2 * f2 * omhdv);

    float D = distributionGGX(ndh, roughness);
    float rPlus = roughness + 1.0;
    float k = (rPlus * rPlus) * 0.125;
    float G = geometrySchlickGGX(ndv, k) * geometrySchlickGGX(ndl, k);
    vec3 specular = (D * G * F) / max(4.0 * ndv * ndl, 0.001);

    vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);
    float stormBoost = 1.0 + uLightningFlash * 1.15;
    vec3 sunRadiance = (uSunColor * uSunIntensity + vec3(0.62, 0.76, 1.0) * uLightningFlash * 2.2) * ndl;
    vec3 color = (kD * albedo * $INV_PI + specular) * sunRadiance * ao;

    // Optional soft fill bounce light
    if (uHighQuality == 1) {
        float ndl2 = max(dot(N, normalize(uFillDir)), 0.0);
        color += (kD * albedo) * uFillColor * (ndl2 * uFillIntensity * 0.42);
    }

    // Clearcoat lobe for glossy pearl ceramic ball and wet road water film
    if (clearcoat > 0.01) {
        float ccRough = mix(0.09, 0.04, puddleMask);
        float ccD = distributionGGX(ndh, ccRough);
        float ccF = 0.04 + 0.96 * (f2 * f2 * omhdv);
        color += sunRadiance * (ccD * ccF * 0.18 * clearcoat) * ao;
    }

    // Hemisphere diffuse ambient + lightning sky flash
    float hemi = N.y * 0.5 + 0.5;
    vec3 ambColor = mix(uAmbGroundColor, uAmbSkyColor, hemi) * (uAmbIntensity * stormBoost);
    color += ambColor * kD * albedo * ao;

    // Cubemap IBL Environment Reflections (skip expensive cubemap fetch on matte non-metallic surfaces)
    vec3 R = reflect(-V, N);
    vec3 envF = fresnelSchlickRoughness(ndv, F0, roughness);
    vec3 envDiffuseFallback = mix(uAmbGroundColor, uAmbSkyColor * 1.15, clamp(R.y * 0.5 + 0.5, 0.0, 1.0));
    bool isHeroOrWet = (uSurfaceMode >= 1 && uSurfaceMode <= 3) || (uSurfaceMode >= 11 && uSurfaceMode <= 13) || (puddleMask > 0.15) || (uSurfaceMode == 17);
    bool needsCube = (uUseTextures == 1) && (isHeroOrWet || (uHighQuality == 1 && (clearcoat > 0.02 || metallic > 0.10 || roughness < 0.72)));
    vec3 envRefl = needsCube
        ? mix(texture(uEnvCube, R).rgb, envDiffuseFallback, clamp(roughness * roughness * 0.92, 0.0, 1.0))
        : envDiffuseFallback;
    float envGain = mix(0.45, 1.35, max(clearcoat, puddleMask * 0.95));
    color += envRefl * envF * envGain * (1.0 - roughness * 0.55) * (0.45 + 0.55 * ao) * stormBoost;

    color += albedo * uEmissive;

    // Resolution-stable atmospheric distance fog (exponential haze + smooth range blend)
    float dist = length(uCameraPos - vWorldPos);
    float dFog = max(0.0, dist - uFogStart * 0.35);
    float fogArg = min((dFog * uFogDensity) * (dFog * uFogDensity) * 1.4, 20.0);
    float expFog = 1.0 - exp(-fogArg);
    float rangeT = smoothstep(uFogStart, uFogEnd, dist);
    float fogFactor = clamp(expFog * 0.55 + rangeT * 0.45, 0.0, 1.0);
    color = mix(color, uFogColor, fogFactor);
    color = clamp(color * uExposure, 0.0, 32.0);

    if (uOutputLinear == 1) {
        // Output linear HDR values to PostProcessingRenderer FBO (avoids double tone-mapping)
        fragColor = vec4(color, uAlpha);
    } else {
        // Direct ACES Filmic tone mapping + fast sqrt sRGB gamma output
        fragColor = vec4(linearToSrgb(acesFilm(color)), uAlpha);
    }
}
"""

        const val FRAGMENT_SHADER = """#version 300 es
precision highp float;
$FRAGMENT_BODY
"""

        const val PIT_DECK_FRAGMENT_SHADER = """#version 300 es
precision highp float;
#define ALLOW_PIT_DISCARD 1
$FRAGMENT_BODY
"""
    }
}
