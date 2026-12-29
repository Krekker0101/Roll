package com.example.roll.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import com.example.R
import com.example.roll.core.QualityProfile
import com.example.roll.weather.BlendedWeatherState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * OpenGL ES 3.0 PBR Material & Texture Manager.
 * Loads our bundled 1024x1024 seamless asphalt & concrete Base Color maps with mipmaps and
 * trilinear/anisotropic filtering, derives matching Normal / Roughness / AO maps directly from
 * the loaded pixels, and maintains a lightweight 6-face procedural Environment Cubemap for
 * dynamic glossy ball and wet-road reflections.
 */
class MaterialSystem(private val context: Context) {

    // Road asphalt PBR texture set
    var dryAsphaltTex = 0
        private set
    var wetAsphaltTex = 0
        private set
    var asphaltNormalTex = 0
        private set
    var asphaltRoughnessTex = 0
        private set
    var asphaltAoTex = 0
        private set

    // Architectural concrete PBR texture set
    var concreteAlbedoTex = 0
        private set
    var concreteNormalTex = 0
        private set
    var concreteRoughnessTex = 0
        private set
    var concreteAoTex = 0
        private set

    // Shared 6-face dynamic environment cubemap (updated softly from WeatherManager state)
    var envCubeTex = 0
        private set

    var isReady = false
        private set

    private var maxAniso = 1f
    private val cubeSize = 16
    private val cubePixelBytes = ByteArray(cubeSize * cubeSize * 4)
    private val cubeBuffer: ByteBuffer = ByteBuffer.allocateDirect(cubePixelBytes.size)
        .order(ByteOrder.nativeOrder())
    private var cubeUpdateTimer = 10f
    private var lastCubeSig = Float.NaN
    private var lastCubeFlash = -1f

    fun initOnGlThread(quality: QualityProfile) {
        if (isReady) return
        val maxAnisoCap = when (quality) {
            QualityProfile.HIGH -> 4f
            QualityProfile.MEDIUM -> 2f
            QualityProfile.LOW -> 1f
        }
        maxAniso = if (maxAnisoCap <= 1f) 1f else queryMaxAnisotropy().coerceAtMost(maxAnisoCap)

        val maxDim = when (quality) {
            QualityProfile.HIGH -> 1024
            QualityProfile.MEDIUM -> 512
            QualityProfile.LOW -> 256
        }
        val derivedMaxDim = when (quality) {
            QualityProfile.HIGH -> 256
            QualityProfile.MEDIUM -> 192
            QualityProfile.LOW -> 128
        }

        val dryBmp = decodeSampledBitmap(R.drawable.img_dark_asphalt_albedo, maxDim)
        val wetBmp = decodeSampledBitmap(R.drawable.img_wet_asphalt_albedo, maxDim)
        val concBmp = decodeSampledBitmap(R.drawable.img_dark_concrete_albedo, maxDim)

        if (dryBmp != null) {
            dryAsphaltTex = uploadBitmapTexture(dryBmp, srgbRepeat = true)
            val derived = buildDerivedMaps(
                source = dryBmp,
                mapSize = minOf(derivedMaxDim, dryBmp.width),
                normalStrength = 2.6f,
                baseRoughness = 0.80f,
                roughnessSpread = 0.14f,
                aoStrength = 0.34f,
            )
            asphaltNormalTex = derived.normalTex
            asphaltRoughnessTex = derived.roughnessTex
            asphaltAoTex = derived.aoTex
            dryBmp.recycle()
        }

        if (wetBmp != null) {
            wetAsphaltTex = uploadBitmapTexture(wetBmp, srgbRepeat = true)
            wetBmp.recycle()
        } else {
            wetAsphaltTex = dryAsphaltTex
        }

        if (concBmp != null) {
            concreteAlbedoTex = uploadBitmapTexture(concBmp, srgbRepeat = true)
            val derived = buildDerivedMaps(
                source = concBmp,
                mapSize = minOf(derivedMaxDim, concBmp.width),
                normalStrength = 2.0f,
                baseRoughness = 0.85f,
                roughnessSpread = 0.12f,
                aoStrength = 0.30f,
            )
            concreteNormalTex = derived.normalTex
            concreteRoughnessTex = derived.roughnessTex
            concreteAoTex = derived.aoTex
            concBmp.recycle()
        }

        envCubeTex = createEnvironmentCubemap()
        cubeUpdateTimer = 10f
        isReady = dryAsphaltTex != 0 && concreteAlbedoTex != 0 && envCubeTex != 0
    }

    fun bindAsphaltPBR() {
        if (!isReady) return
        bindUnit(0, dryAsphaltTex)
        bindUnit(1, wetAsphaltTex)
        bindUnit(2, asphaltNormalTex)
        bindUnit(3, asphaltRoughnessTex)
        bindUnit(4, asphaltAoTex)
        bindCube(5, envCubeTex)
    }

    fun bindConcretePBR() {
        if (!isReady) return
        bindUnit(0, concreteAlbedoTex)
        bindUnit(1, concreteAlbedoTex)
        bindUnit(2, concreteNormalTex)
        bindUnit(3, concreteRoughnessTex)
        bindUnit(4, concreteAoTex)
        bindCube(5, envCubeTex)
    }

    fun bindEnvCubeOnly() {
        if (envCubeTex != 0) bindCube(5, envCubeTex)
    }

    private fun bindUnit(unit: Int, texId: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
    }

    private fun bindCube(unit: Int, texId: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_CUBE_MAP, texId)
    }

    /**
     * Refreshes the 6-face procedural sky/horizon/sun/ground environment cubemap softly so
     * the pearl ceramic ball and wet road puddles mirror the live distance-based weather.
     * Throttled (~0.35s) except during storm lightning flashes for zero overhead.
     */
    fun updateEnvironmentCubemap(weather: BlendedWeatherState, dt: Float) {
        if (envCubeTex == 0) return
        cubeUpdateTimer += dt
        val flash = weather.lightningFlash
        val minInterval = if (flash > 0.04f) 0.06f else 0.35f
        if (cubeUpdateTimer < minInterval) return

        val top = weather.skyTop
        val mid = weather.skyMid
        val hor = weather.skyHorizon
        val gnd = weather.ambGroundColor
        val sunDir = weather.sunDir
        val sunCol = weather.sunColor
        val sunI = (weather.sunIntensity * 0.55f).coerceIn(0f, 1.4f)

        // Cheap signature check avoids re-uploading all 6 cubemap faces when weather is static
        val sig = top[0] + top[2] * 1.3f + hor[0] * 1.7f + hor[2] * 2.1f + sunDir[1] * 3.1f + sunI * 2.7f + gnd[0] * 0.9f
        if (!lastCubeSig.isNaN() && abs(sig - lastCubeSig) < 0.0035f && abs(flash - lastCubeFlash) < 0.01f) {
            cubeUpdateTimer = 0f
            return
        }
        lastCubeSig = sig
        lastCubeFlash = flash
        cubeUpdateTimer = 0f

        GLES30.glBindTexture(GLES30.GL_TEXTURE_CUBE_MAP, envCubeTex)
        val s = cubeSize
        val inv = 2.0f / s.toFloat()

        for (face in 0 until 6) {
            var p = 0
            for (y in 0 until s) {
                val v = (y + 0.5f) * inv - 1.0f
                for (x in 0 until s) {
                    val u = (x + 0.5f) * inv - 1.0f
                    var dx: Float
                    var dy: Float
                    var dz: Float
                    when (face) {
                        0 -> { dx = 1f; dy = -v; dz = -u }  // +X
                        1 -> { dx = -1f; dy = -v; dz = u }  // -X
                        2 -> { dx = u; dy = 1f; dz = v }    // +Y
                        3 -> { dx = u; dy = -1f; dz = -v }  // -Y
                        4 -> { dx = u; dy = -v; dz = 1f }   // +Z
                        else -> { dx = -u; dy = -v; dz = -1f } // -Z
                    }
                    val invLen = 1f / sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
                    dx *= invLen; dy *= invLen; dz *= invLen

                    var r: Float
                    var g: Float
                    var b: Float
                    if (dy >= 0f) {
                        val tLow = (dy * 2.2f).coerceIn(0f, 1f)
                        val tHigh = ((dy - 0.35f) * 1.54f).coerceIn(0f, 1f)
                        r = hor[0] + (mid[0] - hor[0]) * tLow
                        g = hor[1] + (mid[1] - hor[1]) * tLow
                        b = hor[2] + (mid[2] - hor[2]) * tLow
                        r += (top[0] - r) * tHigh
                        g += (top[1] - g) * tHigh
                        b += (top[2] - b) * tHigh

                        // Crisp sun/moon reflection lobe using fast multiplications (no Math.pow)
                        val sDot = max(0f, dx * sunDir[0] + dy * sunDir[1] + dz * sunDir[2])
                        val s2 = sDot * sDot
                        val s4 = s2 * s2
                        val s8 = s4 * s4
                        val s16 = s8 * s8
                        val s40 = s16 * s16 * s8
                        val glow = s8 * 0.45f + s40 * 1.25f
                        r += sunCol[0] * sunI * glow
                        g += sunCol[1] * sunI * glow
                        b += sunCol[2] * sunI * glow

                        if (flash > 0.01f) {
                            val flashLift = flash * (0.45f + dy * 0.85f)
                            r += 0.60f * flashLift
                            g += 0.74f * flashLift
                            b += 1.00f * flashLift
                        }
                    } else {
                        val gt = (-dy * 2.5f).coerceIn(0f, 1f)
                        r = hor[0] * 0.55f + (gnd[0] - hor[0] * 0.55f) * gt
                        g = hor[1] * 0.55f + (gnd[1] - hor[1] * 0.55f) * gt
                        b = hor[2] * 0.55f + (gnd[2] - hor[2] * 0.55f) * gt
                    }

                    // Store as RGBA8 clamped linear reflection energy
                    cubePixelBytes[p++] = (r.coerceIn(0f, 1f) * 255f).toInt().toByte()
                    cubePixelBytes[p++] = (g.coerceIn(0f, 1f) * 255f).toInt().toByte()
                    cubePixelBytes[p++] = (b.coerceIn(0f, 1f) * 255f).toInt().toByte()
                    cubePixelBytes[p++] = 255.toByte()
                }
            }
            cubeBuffer.position(0)
            cubeBuffer.put(cubePixelBytes, 0, cubePixelBytes.size)
            cubeBuffer.position(0)
            GLES30.glTexSubImage2D(
                GLES30.GL_TEXTURE_CUBE_MAP_POSITIVE_X + face,
                0, 0, 0, s, s,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, cubeBuffer,
            )
        }
    }

    private fun createEnvironmentCubemap(): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_CUBE_MAP, id)
        cubeBuffer.position(0)
        for (face in 0 until 6) {
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_CUBE_MAP_POSITIVE_X + face,
                0, GLES30.GL_RGBA, cubeSize, cubeSize, 0,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, cubeBuffer,
            )
        }
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_CUBE_MAP, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_CUBE_MAP, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_CUBE_MAP, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_CUBE_MAP, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_CUBE_MAP, GLES30.GL_TEXTURE_WRAP_R, GLES30.GL_CLAMP_TO_EDGE)
        return id
    }

    private data class DerivedMaps(val normalTex: Int, val roughnessTex: Int, val aoTex: Int)

    private fun buildDerivedMaps(
        source: Bitmap,
        mapSize: Int,
        normalStrength: Float,
        baseRoughness: Float,
        roughnessSpread: Float,
        aoStrength: Float,
    ): DerivedMaps {
        val scaled = if (source.width != mapSize || source.height != mapSize) {
            Bitmap.createScaledBitmap(source, mapSize, mapSize, true)
        } else {
            source
        }
        val pixels = IntArray(mapSize * mapSize)
        scaled.getPixels(pixels, 0, mapSize, 0, 0, mapSize, mapSize)
        if (scaled !== source) scaled.recycle()

        val luma = FloatArray(mapSize * mapSize)
        var mean = 0f
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = ((c shr 16) and 0xFF) / 255f
            val g = ((c shr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            val l = r * 0.299f + g * 0.587f + b * 0.114f
            luma[i] = l
            mean += l
        }
        mean /= pixels.size.toFloat().coerceAtLeast(1f)

        val nBytes = ByteArray(mapSize * mapSize * 4)
        val rBytes = ByteArray(mapSize * mapSize)
        val aoBytes = ByteArray(mapSize * mapSize)

        val mask = mapSize - 1
        val isPow2 = (mapSize and mask) == 0

        fun sampleLuma(x: Int, y: Int): Float {
            val wx = if (isPow2) x and mask else ((x % mapSize) + mapSize) % mapSize
            val wy = if (isPow2) y and mask else ((y % mapSize) + mapSize) % mapSize
            return luma[wy * mapSize + wx]
        }

        var np = 0
        for (y in 0 until mapSize) {
            for (x in 0 until mapSize) {
                val idx = y * mapSize + x
                val hL = sampleLuma(x - 1, y)
                val hR = sampleLuma(x + 1, y)
                val hD = sampleLuma(x, y - 1)
                val hU = sampleLuma(x, y + 1)

                val nx = (hL - hR) * normalStrength
                val ny = (hD - hU) * normalStrength
                val nz = 1.0f
                val invLen = 1f / sqrt(nx * nx + ny * ny + nz * nz)

                nBytes[np++] = (((nx * invLen) * 0.5f + 0.5f).coerceIn(0f, 1f) * 255f).toInt().toByte()
                nBytes[np++] = (((ny * invLen) * 0.5f + 0.5f).coerceIn(0f, 1f) * 255f).toInt().toByte()
                nBytes[np++] = (((nz * invLen) * 0.5f + 0.5f).coerceIn(0f, 1f) * 255f).toInt().toByte()
                nBytes[np++] = 255.toByte()

                val dev = (luma[idx] - mean)
                // Dark micro-cavities -> slightly rougher & occluded; raised mineral grains -> slightly smoother
                val rVal = (baseRoughness - dev * roughnessSpread * 5.2f).coerceIn(0.18f, 0.96f)
                rBytes[idx] = (rVal * 255f).toInt().toByte()

                val aoVal = (1.0f - max(0f, -dev * 3.8f * aoStrength)).coerceIn(0.55f, 1.0f)
                aoBytes[idx] = (aoVal * 255f).toInt().toByte()
            }
        }

        return DerivedMaps(
            normalTex = uploadBytesTexture(nBytes, mapSize, mapSize, GLES30.GL_RGBA, GLES30.GL_RGBA),
            roughnessTex = uploadBytesTexture(rBytes, mapSize, mapSize, GLES30.GL_R8, GLES30.GL_RED),
            aoTex = uploadBytesTexture(aoBytes, mapSize, mapSize, GLES30.GL_R8, GLES30.GL_RED),
        )
    }

    private fun decodeSampledBitmap(resId: Int, targetMaxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, resId, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetMaxDim && bounds.outHeight / (sample * 2) >= targetMaxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeResource(context.resources, resId, opts)
    }

    private fun uploadBitmapTexture(bitmap: Bitmap, srgbRepeat: Boolean): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        configureRepeatMipmapFiltering(srgbRepeat)
        return id
    }

    private fun uploadBytesTexture(data: ByteArray, w: Int, h: Int, internalFmt: Int, fmt: Int): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        val buf = ByteBuffer.allocateDirect(data.size).order(ByteOrder.nativeOrder())
        buf.put(data)
        buf.position(0)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, internalFmt, w, h, 0, fmt, GLES30.GL_UNSIGNED_BYTE, buf)
        configureRepeatMipmapFiltering(true)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 4)
        return id
    }

    private fun configureRepeatMipmapFiltering(repeat: Boolean) {
        val wrap = if (repeat) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        if (maxAniso > 1.0f) {
            GLES30.glTexParameterf(GLES30.GL_TEXTURE_2D, GL_TEXTURE_MAX_ANISOTROPY_EXT, maxAniso)
        }
    }

    private fun queryMaxAnisotropy(): Float {
        val exts = GLES30.glGetString(GLES30.GL_EXTENSIONS) ?: return 1f
        if (!exts.contains("EXT_texture_filter_anisotropic")) return 1f
        val out = FloatArray(1)
        GLES30.glGetFloatv(GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT, out, 0)
        return out[0].coerceIn(1f, 4f)
    }

    fun release() {
        val ids = intArrayOf(
            dryAsphaltTex, wetAsphaltTex, asphaltNormalTex, asphaltRoughnessTex, asphaltAoTex,
            concreteAlbedoTex, concreteNormalTex, concreteRoughnessTex, concreteAoTex,
            envCubeTex,
        )
        val nonZero = ids.filter { it != 0 }.toIntArray()
        if (nonZero.isNotEmpty()) {
            GLES30.glDeleteTextures(nonZero.size, nonZero, 0)
        }
        dryAsphaltTex = 0; wetAsphaltTex = 0; asphaltNormalTex = 0
        asphaltRoughnessTex = 0; asphaltAoTex = 0
        concreteAlbedoTex = 0; concreteNormalTex = 0; concreteRoughnessTex = 0
        concreteAoTex = 0; envCubeTex = 0
        isReady = false
    }

    companion object {
        private const val GL_TEXTURE_MAX_ANISOTROPY_EXT = 0x84FE
        private const val GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT = 0x84FF
    }
}
