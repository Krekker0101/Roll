package com.example.roll.render

object Shaders {

    const val LIT_VERTEX_SHADER = """#version 300 es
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

    private const val LIT_FRAGMENT_BODY = """
in vec3 vWorldPos;
in vec3 vWorldNormal;
in vec3 vLocalPos;
in vec2 vTexCoord;

uniform vec3 uBaseColor;
uniform vec3 uAccentColor;
uniform float uMetallic;
uniform float uRoughness;
uniform float uEmissive;
uniform int uSurfaceMode; // 0 = architecture, 1..3 = ball skins, 4 = track deck, 5 = hazard, 6 = floor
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
uniform vec3 uFogColor;
uniform float uFogStart;
uniform float uFogEnd;
uniform float uExposure;
uniform float uTrackWetness;
uniform float uTrackGrainScale;
uniform float uAlpha;
uniform int uHighQuality;
uniform vec3 uBallPos;
uniform float uShadowEnabled;

uniform vec4 uObsShadow0;
uniform vec4 uObsShadow1;
uniform vec4 uObsShadow2;

uniform vec4 uPit0;
uniform vec4 uPit1;
uniform int uPitStyle; // 0 = road sinkhole, 1 = sewer manhole, 2 = sand sinkhole, 3 = alpine rock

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

vec3 acesFilm(vec3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

float obsAO(vec3 wp, vec4 sh) {
    if (sh.w <= 0.01) return 1.0;
    vec2 d = wp.xz - sh.xz;
    float d2 = dot(d, d);
    return 1.0 - exp(-d2 / (sh.w * sh.w * 0.55)) * 0.44;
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
    vec3 N = normalize(vWorldNormal);
    vec3 V = normalize(uCameraPos - vWorldPos);
    vec3 L = normalize(uSunDir);

    vec3 albedo = uBaseColor;
    float roughness = clamp(uRoughness, 0.08, 1.0);
    float metallic = clamp(uMetallic, 0.0, 1.0);
    float ao = 1.0;

    if (uSurfaceMode == 0) {
        // Architectural poured concrete / stone with subtle formwork seams & vertical AO gradient
        float grad = smoothstep(-0.8, 1.2, vLocalPos.y);
        float cNoise = fastNoise(vWorldPos.xz * 0.65 + vWorldPos.y * 0.45);
        float formSeam = 1.0 - smoothstep(0.0, 0.035, abs(fract(vWorldPos.y * 0.45) - 0.5));
        albedo *= (0.90 + cNoise * 0.16) * (1.0 - formSeam * 0.10);
        ao *= mix(0.76, 1.0, grad);
    } else if (uSurfaceMode == 1) {
        vec3 lp = normalize(vLocalPos);
        float eq = stripMask(lp.y, 0.16);
        float eqRim = stripMask(lp.y, 0.21) - eq;
        float pole = smoothstep(0.89, 0.93, abs(lp.y));
        float tick = smoothstep(0.90, 0.95, abs(lp.x)) * (1.0 - smoothstep(0.24, 0.30, abs(lp.y)));
        albedo = mix(albedo, vec3(0.06, 0.08, 0.10), eqRim * 0.55);
        albedo = mix(albedo, uAccentColor, max(eq, pole * 0.88));
        albedo = mix(albedo, vec3(0.92, 0.94, 0.96), tick * 0.38);
    } else if (uSurfaceMode == 2) {
        vec3 lp = normalize(vLocalPos);
        float b1 = stripMask(lp.x, 0.13);
        float b2 = stripMask(lp.z, 0.13);
        albedo = mix(albedo, uAccentColor, max(b1, b2));
    } else if (uSurfaceMode == 3) {
        vec3 lp = normalize(vLocalPos);
        float d1 = stripMask((lp.x + lp.y) * 0.7071, 0.12);
        float d2 = stripMask((lp.y - lp.z) * 0.7071, 0.12);
        albedo = mix(albedo, uAccentColor, max(d1, d2));
    } else if (uSurfaceMode == 11) {
        // Carbon fiber woven twill pattern with crisp accent meridian
        vec3 lp = normalize(vLocalPos);
        float u = atan(lp.z, lp.x + 1e-6) * 3.8197; // ~12 wraps
        float v = asin(clamp(lp.y, -1.0, 1.0)) * 7.6394;
        float diag = fract((u + v) * 0.5);
        float crossDiag = fract((u - v) * 0.5);
        float checker = step(0.5, fract(u * 0.5)) * step(0.5, fract(v * 0.5)) +
            (1.0 - step(0.5, fract(u * 0.5))) * (1.0 - step(0.5, fract(v * 0.5)));
        float weave = mix(smoothstep(0.0, 0.35, diag), smoothstep(0.0, 0.35, crossDiag), checker);
        albedo *= mix(0.68, 1.12, weave);
        roughness = clamp(mix(roughness + 0.16, roughness * 0.72, weave), 0.10, 0.90);
        float eqPin = stripMask(lp.y, 0.055);
        albedo = mix(albedo, uAccentColor, eqPin * 0.92);
    } else if (uSurfaceMode == 12) {
        // Geodesic architectural faceted lattice
        vec3 lp = normalize(vLocalPos);
        float l1 = abs(fract((lp.x * 0.866 + lp.y * 0.5) * 3.2) - 0.5);
        float l2 = abs(fract((lp.x * 0.866 - lp.y * 0.5) * 3.2) - 0.5);
        float l3 = abs(fract((lp.z * 0.866 + lp.y * 0.5) * 3.2) - 0.5);
        float edge = 1.0 - smoothstep(0.02, 0.09, min(min(l1, l2), l3));
        albedo = mix(albedo, uAccentColor, edge * 0.88);
        roughness = mix(roughness, 0.14, edge * 0.65);
    } else if (uSurfaceMode == 13) {
        // Fine latitudinal brushed machined rings with studio equator highlight
        vec3 lp = normalize(vLocalPos);
        float brush = 0.5 + 0.5 * sin(lp.y * 62.0);
        float groove = smoothstep(0.84, 0.98, abs(sin(lp.y * 12.566)));
        albedo *= mix(0.86, 1.08, brush);
        albedo = mix(albedo, uAccentColor, groove * 0.85);
        roughness = clamp(roughness + (0.5 - brush) * 0.14, 0.10, 0.85);
    } else if (uSurfaceMode == 4) {
        // High-craft procedural asphalt/concrete viaduct deck (matched to 4m slab audio seams)
        float u = vTexCoord.x;
        float v = vTexCoord.y;
        float edgeDist = min(u, 1.0 - u);

        float slabId = floor(v * 0.25);
        float slabTone = hash21(vec2(slabId, 3.7));
        float slabLocal = fract(v * 0.25);
        float seamDist = min(slabLocal, 1.0 - slabLocal);

        vec2 gp = vec2(u * 4.4, v) * uTrackGrainScale;
        float broad = fastNoise(gp * 0.38 + vec2(slabTone * 2.1, 0.0));
        float mid = fastNoise(gp * 2.05);
        float fine = mix(mid, fract(dot(floor(gp * 14.0), vec2(0.1031, 0.11369))), 0.45);

        // Distinct cured slab tone + multi-scale mineral aggregate
        albedo *= (0.91 + slabTone * 0.13);
        albedo *= (0.83 + broad * 0.22 + (mid - 0.5) * 0.12 + (fine - 0.5) * 0.08);

        if (N.y > 0.55) {
#ifdef ALLOW_PIT_DISCARD
            // Check realistic cutout pits / open city sewer manholes
            if (uPit0.z > 0.05 || uPit1.z > 0.05) {
                float p0 = pitNormDist(vWorldPos.xz, uPit0);
                float p1 = pitNormDist(vWorldPos.xz, uPit1);
                float pDist = min(p0, p1);
                // Slightly organic jagged rim on dirt/rock sinkholes; crisp circle on iron sewer manhole
                float rimJagged = (uPitStyle == 1) ? 0.0 : (fastNoise(vWorldPos.xz * 7.5) - 0.5) * 0.14;
                if (pDist + rimJagged < 0.94) {
                    discard;
                }

                // Cracked asphalt / dust halo / wet dark collar surrounding pit opening
                if (pDist < 1.48) {
                    float halo = 1.0 - smoothstep(0.95, 1.46, pDist + rimJagged);
                    if (uPitStyle == 1) {
                        // Oil-damp dark rim + subtle warning yellow/amber arc near manhole
                        albedo *= (1.0 - halo * 0.46);
                        float dashAng = fract(atan(vWorldPos.z - (p0 < p1 ? uPit0.y : uPit1.y), vWorldPos.x - (p0 < p1 ? uPit0.x : uPit1.x) + 1e-6) * 1.273);
                        float warn = smoothstep(1.22, 1.26, pDist) * (1.0 - smoothstep(1.30, 1.34, pDist)) * step(0.45, dashAng);
                        albedo = mix(albedo, vec3(0.95, 0.62, 0.12), warn * 0.72);
                    } else {
                        float dustCol = (uPitStyle == 2) ? 1.20 : 0.78;
                        albedo *= mix(1.0, dustCol, halo * 0.52);
                        float crack = (1.0 - smoothstep(0.0, 0.09, abs(fastNoise(vWorldPos.xz * 9.0) - 0.5))) * halo;
                        albedo *= (1.0 - crack * 0.62);
                    }
                }
            }
#endif

            // Subtle center + dual wheel/ball wear tracks (direct squaring avoids GLSL pow(neg, 2))
            float dc = (u - 0.5) * 4.0;
            float dl = (u - 0.30) * 6.5;
            float dr = (u - 0.70) * 6.5;
            float wCenter = exp(-dc * dc);
            float wLeft = exp(-dl * dl);
            float wRight = exp(-dr * dr);
            float wear = clamp(wCenter * 0.65 + (wLeft + wRight) * 0.55, 0.0, 1.0);
            albedo *= (1.0 - wear * 0.12);
            roughness = mix(roughness, roughness * 0.74, wear);

            // Recessed drainage gutter film beside both curbs
            float gutter = 1.0 - smoothstep(0.015, 0.058, edgeDist);
            albedo *= (1.0 - gutter * 0.24);
            roughness = mix(roughness, 0.22, gutter * (0.4 + uTrackWetness * 0.6));

            // Beveled 4m concrete expansion joint (dark groove + sunlit/shadowed chamfer lips)
            float jointGroove = 1.0 - smoothstep(0.002, 0.015, seamDist);
            float jointLipHi = (1.0 - smoothstep(0.012, 0.032, abs(slabLocal - 0.022))) * 0.14;
            float jointLipLo = (1.0 - smoothstep(0.012, 0.032, abs(slabLocal - 0.978))) * 0.12;
            albedo *= (1.0 - jointGroove * 0.48 - jointLipLo + jointLipHi);
            metallic = mix(metallic, 0.42, jointGroove * 0.5);

            // Weathered thermo-plastic lane lines + 2m shoulder speed ticks
            float railLine = stripMask(edgeDist - 0.072, 0.010);
            float outerPin = stripMask(edgeDist - 0.044, 0.0045);
            float dashPeriod = fract(v * 0.25);
            float centerDash = (1.0 - smoothstep(0.007, 0.015, abs(u - 0.5))) * (1.0 - smoothstep(0.40, 0.46, dashPeriod));
            float tickPeriod = fract(v * 0.5);
            float speedTick = (1.0 - smoothstep(0.0, 0.038, abs(edgeDist - 0.112))) *
                (1.0 - smoothstep(0.14, 0.20, tickPeriod)) * 0.34;
            float paintWear = 0.80 + 0.20 * mid;
            float painted = clamp((railLine * 0.80 + centerDash * 0.62 + outerPin * 0.35 + speedTick) * paintWear, 0.0, 1.0);
            albedo = mix(albedo, uAccentColor, painted * 0.90);
            roughness = mix(roughness, 0.34, painted * 0.55);

            // Damp puddles absorb diffuse light and reflect crisp sky sheen
            float puddle = smoothstep(0.40, 0.74, broad) * uTrackWetness;
            albedo *= (1.0 - puddle * 0.30);
            roughness = mix(roughness, 0.09, puddle);

            // Analytical micro-bump normal perturbation (rakes low sun across grain & slab joints)
            float bumpScale = (1.0 - puddle * 0.80) * 0.085;
            float jointSlope = (smoothstep(0.0, 0.025, slabLocal) - smoothstep(0.975, 1.0, slabLocal));
            vec2 bumpGrad = vec2((mid - 0.5) * 0.55 + (fine - 0.5) * 0.45, (fine - 0.5) * 0.55 - (1.0 - jointSlope) * 0.95);
            N = normalize(N + vec3(bumpGrad.x * bumpScale, 0.0, bumpGrad.y * bumpScale));

            // Extra subtle horizon sky tint inside puddles
            if (puddle > 0.05) {
                albedo = mix(albedo, uAmbSkyColor * 0.42, puddle * 0.24 * (1.0 - max(dot(N, V), 0.0)));
            }

            // Grounded AO along both curb edges
            ao = mix(0.46, 1.0, smoothstep(0.0, 0.14, edgeDist));

            if (uShadowEnabled > 0.5) {
                float h = max(0.0, uBallPos.y - vWorldPos.y - 0.36);
                vec2 sd = vWorldPos.xz - uBallPos.xz + L.xz * (0.24 + h * 0.55);
                float sr = 0.44 + h * 0.24;
                float softS = exp(-dot(sd, sd) / (sr * sr * 0.58));
                float fade = clamp(1.0 - h * 0.18, 0.18, 1.0);
                ao *= (1.0 - softS * 0.70 * fade);

                vec2 cd = vWorldPos.xz - uBallPos.xz;
                float coreAO = exp(-dot(cd, cd) / (0.14 + h * 0.22));
                ao *= (1.0 - coreAO * 0.54 * clamp(1.0 - h * 0.45, 0.0, 1.0));
            }

            ao *= obsAO(vWorldPos, uObsShadow0);
            ao *= obsAO(vWorldPos, uObsShadow1);
            ao *= obsAO(vWorldPos, uObsShadow2);
        } else {
            // Viaduct side fascia: keep aligned 4m slab joints & underside ambient shadow
            float skirtJoint = 1.0 - smoothstep(0.004, 0.022, seamDist);
            albedo *= (0.82 - skirtJoint * 0.34);
            ao *= mix(0.58, 0.96, smoothstep(-0.3, 0.4, N.y + 0.35));
        }
    } else if (uSurfaceMode == 5) {
        // Painted obstacle block with crisp warning stripe & base contact AO
        float band = stripMask(vTexCoord.y - 0.52, 0.11);
        float cNoise = fastNoise(vWorldPos.xz * 2.5 + vWorldPos.y * 2.0);
        albedo *= (0.93 + cNoise * 0.12);
        albedo = mix(albedo, uAccentColor, band * 0.56);
        ao *= mix(0.62, 1.0, smoothstep(0.0, 0.32, vTexCoord.y));
    } else if (uSurfaceMode == 7) {
        // Architectural concrete/stone curb rails with 2m expansion joints & caution chamfer
        float v = vTexCoord.y;
        float blockLocal = fract(v * 0.5);
        float blockSeam = 1.0 - smoothstep(0.006, 0.028, min(blockLocal, 1.0 - blockLocal));
        float stoneNoise = fastNoise(vec2(v * 1.4, vWorldPos.y * 2.2));
        float topMask = smoothstep(0.62, 0.92, N.y);

        albedo *= (0.88 + stoneNoise * 0.18) * (1.0 - blockSeam * 0.38);
        // Subtle sunlit chamfer highlight along curb cap & base dirt AO
        albedo = mix(albedo, uAccentColor, topMask * 0.16);
        if (uMetallic > 0.25) {
            // High protective wall: architectural diagonal warning ticks every 2m
            float diag = step(0.52, fract((v * 0.5 + vWorldPos.y * 0.65)));
            albedo = mix(albedo, uAccentColor * 0.72, diag * (1.0 - topMask) * 0.22);
        }
        ao *= mix(0.56, 1.0, smoothstep(0.0, 0.55, N.y + 0.45));
    } else if (uSurfaceMode == 8) {
        // 3D vertical pit / sewer shaft wall fading realistically into abyss darkness
        float u = vTexCoord.x;
        float v = vTexCoord.y; // 0 = road surface lip, 1 = deep bottom (-9.5m)
        float depthFade = exp(-v * 6.8);
        if (uPitStyle == 1) {
            // Night City sewer shaft: wet brick courses & damp mortar sheen
            float row = floor(v * 34.0);
            float brickU = fract(u * 14.0 + mod(row, 2.0) * 0.5);
            float brickV = fract(v * 34.0);
            float mortar = (1.0 - smoothstep(0.02, 0.08, min(brickU, 1.0 - brickU))) +
                (1.0 - smoothstep(0.04, 0.12, min(brickV, 1.0 - brickV)));
            vec3 brick = vec3(0.24, 0.11, 0.08) * (0.82 + 0.30 * hash21(vec2(floor(u * 14.0), row)));
            albedo = mix(brick, vec3(0.07, 0.07, 0.07), clamp(mortar, 0.0, 1.0));
            roughness = 0.28;
            albedo *= depthFade;
        } else if (uPitStyle == 2) {
            // Desert sand sinkhole: warm layered ochre sandstone strata
            float strata = 0.68 + 0.32 * sin(v * 42.0 + fastNoise(vec2(u * 8.0, v * 12.0)) * 3.0);
            albedo = vec3(0.42, 0.26, 0.13) * strata * depthFade;
        } else if (uPitStyle == 3) {
            // Pamir rock washout: jagged granite strata & limestone rim crust
            float rock = fastNoise(vec2(u * 12.0, v * 28.0));
            vec3 rimDust = vec3(0.42, 0.39, 0.34);
            vec3 cliff = vec3(0.14, 0.15, 0.17) * (0.65 + rock * 0.65);
            albedo = mix(rimDust, cliff, smoothstep(0.0, 0.14, v)) * depthFade;
        } else {
            // Road sinkhole: top asphalt lip -> aggregate gravel sub-base -> dark earth cavity
            float n = fastNoise(vec2(u * 14.0, v * 26.0));
            vec3 subBase = mix(vec3(0.12, 0.11, 0.10), vec3(0.24, 0.18, 0.13), smoothstep(0.04, 0.16, v));
            albedo = subBase * (0.72 + n * 0.56) * depthFade;
        }
        ao = clamp(depthFade * 1.15, 0.0, 1.0);
    } else if (uSurfaceMode == 9) {
        // Raised beveled pit rim / cast-iron city sewer manhole flange ring
        float u = vTexCoord.x;
        float n = fastNoise(vec2(u * 18.0, vTexCoord.y * 8.0));
        if (uPitStyle == 1) {
            // Heavy bolted cast-iron collar with safety reflectors
            float bolts = smoothstep(0.86, 0.96, abs(sin(u * 3.14159 * 12.0))) * smoothstep(0.35, 0.65, vTexCoord.y);
            albedo = mix(vec3(0.08, 0.09, 0.11), vec3(0.24, 0.26, 0.29), bolts * 0.65);
            float stripe = step(0.55, fract(u * 6.0)) * smoothstep(0.68, 0.94, vTexCoord.y);
            albedo = mix(albedo, vec3(0.95, 0.56, 0.10), stripe * 0.34);
            metallic = 0.72;
            roughness = 0.30;
        } else {
            albedo = uBaseColor * (0.78 + n * 0.36);
            roughness = 0.80;
        }
    } else if (uSurfaceMode == 10) {
        // Night City flanking skyscraper facade with realistic glowing lit office windows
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
        // Inject warm window glow via emissive
        if (isLit > 0.5) {
            albedo = winCol;
        }
    }

    // Balanced linear lighting
    float hemi = N.y * 0.5 + 0.5;
    vec3 F0 = mix(vec3(0.04), albedo, metallic);
    vec3 diffCol = albedo * (1.0 - metallic);

    vec3 ambient = mix(uAmbGroundColor, uAmbSkyColor, hemi) * uAmbIntensity * diffCol * ao;
    float ndl = max(dot(N, L), 0.0);
    vec3 keyDiff = diffCol * uSunColor * (ndl * uSunIntensity * 0.68) * ao;

    vec3 color = ambient + keyDiff;

    if (uHighQuality == 1) {
        float ndl2 = max(dot(N, normalize(uFillDir)), 0.0);
        color += diffCol * uFillColor * (ndl2 * uFillIntensity * 0.42);
    }

    // Fast crisp Blinn-Phong specular + Fresnel rim
    vec3 H = normalize(L + V);
    float shininess = mix(96.0, 10.0, roughness * roughness);
    float specPow = pow(max(dot(N, H), 1e-5), shininess);
    float specAmt = specPow * mix(0.26, 0.88, metallic) * (1.0 - roughness * 0.62) * ndl;
    color += mix(uSunColor, albedo * uSunColor, metallic) * uSunIntensity * specAmt * ao;

    float ndv = max(dot(N, V), 0.0);
    float omv = 1.0 - ndv;
    float f2 = omv * omv;
    float fresnel = f2 * f2;
    vec3 envColor = mix(uAmbGroundColor, uAmbSkyColor * 1.35, clamp(N.y * 0.5 + 0.5, 0.0, 1.0));
    color += envColor * mix(F0, vec3(1.0), fresnel) * fresnel * (1.0 - roughness * 0.68) * 0.42;

    color += albedo * uEmissive;

    // Smooth atmospheric fog
    float dist = length(uCameraPos - vWorldPos);
    float fogFactor = smoothstep(uFogStart, uFogEnd, dist);
    color = mix(color, uFogColor, fogFactor);

    // ACES Filmic Tone Mapping + sRGB gamma
    color = acesFilm(color * uExposure);
    color = pow(clamp(color, 0.0, 1.0), vec3(0.4545));

    fragColor = vec4(color, uAlpha);
}
"""

    // Ultra-fast, high-craft PBR-inspired shader with ACES Filmic tone mapping,
    // real track deck grain/joints/wetness, crisp contact AO, and zero discard for Early-Z/HSR.
    const val LIT_FRAGMENT_SHADER: String = """#version 300 es
precision highp float;
$LIT_FRAGMENT_BODY
"""

    // Separate deck shader variant with pit cutout discard used solely on segments containing pits.
    const val PIT_DECK_FRAGMENT_SHADER: String = """#version 300 es
precision highp float;
#define ALLOW_PIT_DISCARD 1
$LIT_FRAGMENT_BODY
"""

    const val UNLIT_VERTEX_SHADER = """#version 300 es
precision highp float;

layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec2 aTexCoord;

uniform mat4 uMVP;

out vec2 vTexCoord;

void main() {
    vTexCoord = aTexCoord;
    gl_Position = uMVP * vec4(aPosition, 1.0);
}
"""

    const val UNLIT_FRAGMENT_SHADER = """#version 300 es
precision mediump float;

in vec2 vTexCoord;

uniform vec3 uColor;
uniform float uAlpha;
uniform int uMode; // 0 = soft radial particle, 1 = diegetic steering ring, 2 = glowing additive trail orb

out vec4 fragColor;

void main() {
    vec2 centered = vTexCoord - vec2(0.5);
    float d = length(centered) * 2.0;
    if (uMode == 2) {
        float halo = exp(-d * d * 4.4);
        float core = exp(-d * d * 18.0);
        float a = clamp(halo * 0.72 + core * 0.55, 0.0, 1.0) * uAlpha;
        if (a < 0.008) discard;
        vec3 glowCol = mix(uColor, vec3(1.0), core * 0.45);
        fragColor = vec4(glowCol, a);
        return;
    }
    float a = (uMode == 0)
        ? smoothstep(1.0, 0.14, d) * uAlpha
        : ((1.0 - smoothstep(0.05, 0.13, abs(d - 0.78))) + smoothstep(0.16, 0.04, d) * 0.42) * uAlpha;
    if (a < 0.008) discard;
    fragColor = vec4(uColor, a);
}
"""

    const val SKY_VERTEX_SHADER = """#version 300 es
precision highp float;

layout(location = 0) in vec2 aPos;

out vec2 vUv;

void main() {
    vUv = aPos * 0.5 + 0.5;
    gl_Position = vec4(aPos, 1.0, 1.0);
}
"""

    const val SKY_FRAGMENT_SHADER = """#version 300 es
precision highp float;

in vec2 vUv;

uniform vec3 uTopColor;
uniform vec3 uMidColor;
uniform vec3 uBottomColor;
uniform vec3 uSunColor;
uniform vec2 uSunScreenPos;
uniform float uExposure;
uniform float uTime;
uniform int uSkyStyle; // 0 = default, 1 = desert dunes, 2 = night city skyline, 3 = Pamir snow peaks

out vec4 fragColor;

float skyHash(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec3 acesFilm(vec3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

void main() {
    float y = clamp(vUv.y, 0.0, 1.0);
    vec3 col = (y < 0.45)
        ? mix(uBottomColor, uMidColor, smoothstep(0.0, 0.45, y))
        : mix(uMidColor, uTopColor, smoothstep(0.45, 1.0, y));

    if (uSkyStyle == 2) {
        // Midnight stars in upper sky
        vec2 starGrid = floor(vUv * vec2(110.0, 160.0));
        float star = step(0.992, skyHash(starGrid)) * smoothstep(0.42, 0.82, y);
        col += vec3(0.82, 0.88, 1.0) * star * (0.55 + 0.45 * sin(uTime * 1.8 + starGrid.x));
    } else {
        // Soft silky horizon band clouds
        float cloudMask = smoothstep(0.36, 0.54, y) * (1.0 - smoothstep(0.76, 0.95, y));
        float wave = 0.5 + 0.5 * sin(vUv.x * 7.5 + uTime * 0.06 + sin(y * 16.0) * 1.1);
        col += mix(uMidColor, uSunColor, 0.25) * wave * cloudMask * 0.14;
    }

    // Atmospheric Mie sun / moon glow
    vec2 sDiff = (vUv - uSunScreenPos) * vec2(0.85, 1.45);
    float sDist = length(sDiff);
    float glowAmt = (uSkyStyle == 2) ? 0.22 : 0.34;
    float coreAmt = (uSkyStyle == 2) ? 0.30 : 0.48;
    col += uSunColor * (exp(-sDist * 3.5) * glowAmt + exp(-sDist * 16.0) * coreAmt);

    if (uSkyStyle == 3) {
        // PAMIR HIGHWAY, TAJIKISTAN: Towering jagged snow-capped mountain range!
        float p1 = 0.28 + abs(sin(vUv.x * 5.2 + 0.4)) * 0.14 + sin(vUv.x * 16.0) * 0.025 + sin(vUv.x * 31.0) * 0.011;
        float p2 = 0.23 + abs(sin(vUv.x * 7.8 + 1.9)) * 0.085 + sin(vUv.x * 22.0) * 0.018;
        if (y < p1) {
            float snow = smoothstep(p1 - 0.065, p1 - 0.012, y);
            float ridgeShade = 0.72 + 0.28 * cos(vUv.x * 16.0 + 0.4);
            vec3 rockCol = mix(uBottomColor * 0.58, vec3(0.28, 0.32, 0.39), 0.55) * ridgeShade;
            vec3 snowCol = mix(vec3(0.68, 0.78, 0.90), uSunColor * 1.05, ridgeShade);
            col = mix(rockCol, snowCol, snow);
        }
        if (y < p2) {
            vec3 nearSlope = mix(uBottomColor * 0.44, vec3(0.24, 0.21, 0.18), smoothstep(0.0, p2, y));
            col = mix(nearSlope, col, smoothstep(p2 - 0.025, p2, y) * 0.35);
        }
    } else if (uSkyStyle == 2) {
        // NIGHT CITY: Crisp illuminated skyscraper skyline silhouettes!
        float bx = floor(vUv.x * 28.0);
        float bh = 0.21 + skyHash(vec2(bx, 1.0)) * 0.125;
        if (y < bh) {
            vec3 bCol = vec3(0.022, 0.030, 0.056);
            float win = step(0.35, fract(vUv.x * 112.0)) * step(0.38, fract(y * 120.0));
            float lit = step(0.76, skyHash(vec2(floor(vUv.x * 112.0), floor(y * 120.0)))) * win;
            vec3 wCol = mix(vec3(1.0, 0.76, 0.42), vec3(0.45, 0.80, 1.0), skyHash(vec2(bx, 4.2)));
            col = mix(bCol, wCol, lit * 0.75 * smoothstep(0.14, bh, y));
        }
    } else if (uSkyStyle == 1) {
        // DESERT DUNES: Sweeping golden layered sand ridges!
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
        // Grounded layered mountain ridge silhouettes
        float m1 = 0.26 + sin(vUv.x * 6.2 + 0.8) * 0.042 + sin(vUv.x * 13.5) * 0.017;
        float m2 = 0.215 + sin(vUv.x * 8.0 + 2.6) * 0.032 + sin(vUv.x * 18.0) * 0.013;
        if (y < m1) {
            col = mix(uBottomColor * 0.68, col, smoothstep(m1 - 0.05, m1, y) * 0.6 + 0.15);
        }
        if (y < m2) {
            col = mix(uBottomColor * 0.48, uBottomColor * 0.68, smoothstep(0.0, m2, y));
        }
    }

    col = acesFilm(col * uExposure);
    col = pow(clamp(col, 0.0, 1.0), vec3(0.4545));

    fragColor = vec4(col, 1.0);
}
"""

    const val WEATHER_VERTEX_SHADER = """#version 300 es
precision highp float;

layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec2 aTexCoord;
layout(location = 2) in vec3 aColor;
layout(location = 3) in float aAlpha;

uniform mat4 uVP;

out vec2 vTexCoord;
out vec3 vColor;
out float vAlpha;

void main() {
    vTexCoord = aTexCoord;
    vColor = aColor;
    vAlpha = aAlpha;
    gl_Position = uVP * vec4(aPosition, 1.0);
}
"""

    const val WEATHER_FRAGMENT_SHADER = """#version 300 es
precision mediump float;

in vec2 vTexCoord;
in vec3 vColor;
in float vAlpha;

uniform int uMode; // 0 = crisp rain streak, 1 = soft dust/mist wisp, 2 = soft glowing snow flake

out vec4 fragColor;

void main() {
    vec2 p = vTexCoord - vec2(0.5);
    float a = 0.0;
    if (uMode == 0) {
        // Tapered raindrop streak with bright center core
        float rx = abs(p.x) * 2.0;
        float ry = abs(p.y) * 2.0;
        float core = exp(-rx * rx * 5.2) * (1.0 - smoothstep(0.18, 1.0, ry));
        float tip = smoothstep(1.0, 0.2, ry);
        a = core * tip * vAlpha;
    } else if (uMode == 1) {
        // Soft billowing desert dust / coastal mist cloud wisp
        vec2 e = p * vec2(2.0, 2.0);
        float d2 = dot(e, e);
        a = exp(-d2 * 3.1) * (1.0 - smoothstep(0.45, 1.0, sqrt(d2))) * vAlpha;
    } else {
        // Soft alpine snowflake crystal dot
        float d = length(p) * 2.0;
        a = (exp(-d * d * 4.5) * 0.65 + (1.0 - smoothstep(0.18, 0.52, d)) * 0.35) * vAlpha;
    }
    if (a < 0.004) discard;
    fragColor = vec4(vColor, a);
}
"""

    const val EFFECT_FRAGMENT_SHADER = """#version 300 es
precision mediump float;

in vec2 vTexCoord;
in vec3 vColor;
in float vAlpha;

uniform int uMode; // 0 = soft radial particle, 2 = glowing additive trail orb

out vec4 fragColor;

void main() {
    vec2 centered = vTexCoord - vec2(0.5);
    float d2 = dot(centered, centered) * 4.0;
    if (d2 > 1.0) discard;
    if (uMode == 2) {
        float halo = exp(-d2 * 4.4);
        float core = exp(-d2 * 18.0);
        float a = clamp(halo * 0.72 + core * 0.55, 0.0, 1.0) * vAlpha;
        if (a < 0.008) discard;
        vec3 glowCol = mix(vColor, vec3(1.0), core * 0.45);
        fragColor = vec4(glowCol, a);
        return;
    }
    float d = sqrt(d2);
    float a = smoothstep(1.0, 0.14, d) * vAlpha;
    if (a < 0.008) discard;
    fragColor = vec4(vColor, a);
}
"""
}
