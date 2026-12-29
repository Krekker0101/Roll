package com.example.roll.render

import android.opengl.GLES30
import android.opengl.Matrix
import com.example.roll.city.CityLayoutConstants
import com.example.roll.city.CityRoadSegment
import com.example.roll.city.CityStreamer
import com.example.roll.core.GameLocation
import com.example.roll.core.QualityProfile
import com.example.roll.weather.BlendedWeatherState
import com.example.roll.world.TrackSegment
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * High-performance OpenGL ES 3.0 renderer for the ground-level urban boulevard environment.
 * Optimizations:
 * - Material-grouped passes (Asphalt -> Concrete -> EnvCube) eliminate redundant texture rebinds
 * - Direct analytical TRS matrix builder eliminates Matrix.setIdentityM/translate/rotate/scale loops
 * - Per-pass uniform state cache skips redundant glUniform* uploads across shared prop materials
 * - Behind-camera & quality-scaled LOD culling trims parked car wheels, awnings, extra canopy lobes,
 *   and street furniture beyond crisp viewing distance
 * - Zero per-frame heap allocations
 */
class CityEnvironmentRenderer {
    val streamer = CityStreamer(poolCapacity = 20)

    private var boxMesh: Mesh? = null
    private var canopyMesh: Mesh? = null
    private var domeMesh: Mesh? = null
    private var shoulderMesh: DynamicLitMesh? = null
    private var sidewalkMesh: DynamicLitMesh? = null
    private val shoulderRangeStart = IntArray(32)
    private val shoulderRangeCount = IntArray(32)
    private val shoulderHasCw = BooleanArray(32)

    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val normalMatrix = FloatArray(9)
    private val tmpFrame = FloatArray(4)
    private val identityMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val identityNormal = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

    // Uniform state cache (reset at start of each frame pass)
    private var cachedMode = Int.MIN_VALUE
    private var cachedMetallic = Float.NaN
    private var cachedRoughness = Float.NaN
    private var cachedEmissive = Float.NaN
    private var cachedShadowEn = Float.NaN
    private var cachedBase: FloatArray? = null
    private var cachedAccent: FloatArray? = null
    private var cachedCrosswalk = -1f

    // Pre-allocated color scratch arrays
    private val darkMetal = floatArrayOf(0.14f, 0.16f, 0.19f)
    private val wheelDark = floatArrayOf(0.06f, 0.06f, 0.07f)
    private val glassTint = floatArrayOf(0.10f, 0.17f, 0.24f)
    private val trunkBark = floatArrayOf(0.24f, 0.18f, 0.12f)
    private val planterGrass = floatArrayOf(0.19f, 0.31f, 0.15f)
    private val concreteStone = floatArrayOf(0.58f, 0.59f, 0.60f)
    private val whiteTrim = floatArrayOf(0.88f, 0.90f, 0.92f)
    private val cityGround = floatArrayOf(0.26f, 0.28f, 0.26f)
    private val redSignal = floatArrayOf(0.95f, 0.18f, 0.14f)
    private val amberSignal = floatArrayOf(0.98f, 0.72f, 0.16f)
    private val greenSignal = floatArrayOf(0.18f, 0.92f, 0.42f)
    private val benchWood = floatArrayOf(0.42f, 0.28f, 0.17f)

    fun initOnGlThread() {
        release()
        boxMesh = MeshFactory.createBox()
        canopyMesh = MeshFactory.createUvSphere(radius = 1.0f, slices = 6, stacks = 4)
        domeMesh = MeshFactory.createUvSphere(radius = 1.0f, slices = 10, stacks = 6)
        shoulderMesh = DynamicLitMesh(maxVertices = 1024, maxIndices = 4096, ringSlots = 4)
        sidewalkMesh = DynamicLitMesh(maxVertices = 1024, maxIndices = 4096, ringSlots = 4)
        streamer.reset()
        resetUniformCache()
    }

    fun resetForNewRun() {
        streamer.reset()
    }

    fun resetUniformCache() {
        cachedMode = Int.MIN_VALUE
        cachedMetallic = Float.NaN
        cachedRoughness = Float.NaN
        cachedEmissive = Float.NaN
        cachedShadowEn = Float.NaN
        cachedBase = null
        cachedAccent = null
        cachedCrosswalk = -1f
    }

    /**
     * Batches and draws ALL visible boulevard asphalt shoulders with ONE GPU upload per frame.
     */
    fun drawVisibleAsphaltShoulders(
        shader: PBRShader,
        vpMatrix: FloatArray,
        segs: List<TrackSegment>,
        visibleIndices: IntArray,
        visibleCount: Int,
        activeMinSegId: Int,
        ballDistance: Float,
        quality: QualityProfile,
        loc: GameLocation,
        weather: BlendedWeatherState,
    ) {
        val dyn = shoulderMesh ?: return
        if (visibleCount <= 0) return
        val samples = TrackSegment.SAMPLES
        val lodDist = detailDistance(quality)

        dyn.reset()
        var partCount = 0
        for (k in 0 until visibleCount) {
            if (partCount >= shoulderRangeStart.size) break
            val seg = segs[visibleIndices[k]]
            val city = streamer.getOrBuild(seg, activeMinSegId)
            val distAhead = seg.startDistance + seg.length * 0.5f - ballDistance
            val hasCw = city.hasCrosswalk && distAhead < lodDist
            val step = if (isFlatStraight(seg)) samples else 2
            val ds = seg.length / samples
            val outerHW = city.roadHalfWidth
            val startIdx = dyn.indexCount

            for (sideIdx in 0..1) {
                val sign = if (sideIdx == 0) -1f else 1f
                val baseRow = dyn.vertexCount
                var rows = 0
                var i = 0
                while (true) {
                    val cx = seg.sampleX[i]
                    val cy = seg.sampleY[i] - 0.032f
                    val cz = seg.sampleZ[i]
                    val rx = -seg.sampleCosYaw[i]
                    val rz = seg.sampleSinYaw[i]
                    val innerHW = (seg.sampleWidth[i] * 0.5f - 0.04f).coerceAtLeast(1.0f)
                    val v = seg.startDistance + i * ds

                    dyn.addVertex(cx + rx * (sign * innerHW), cy, cz + rz * (sign * innerHW), 0f, 1f, 0f, 0f, v)
                    dyn.addVertex(cx + rx * (sign * outerHW), cy, cz + rz * (sign * outerHW), 0f, 1f, 0f, 1f, v)
                    rows++
                    if (i >= samples) break
                    i = (i + step).coerceAtMost(samples)
                }
                for (r in 0 until rows - 1) {
                    val a = baseRow + r * 2
                    val b = baseRow + (r + 1) * 2
                    if (sideIdx == 0) {
                        dyn.addQuad((a + 1).toShort(), a.toShort(), b.toShort(), (b + 1).toShort())
                    } else {
                        dyn.addQuad(a.toShort(), (a + 1).toShort(), (b + 1).toShort(), b.toShort())
                    }
                }
            }
            val count = dyn.indexCount - startIdx
            if (count > 0) {
                shoulderRangeStart[partCount] = startIdx
                shoulderRangeCount[partCount] = count
                shoulderHasCw[partCount] = hasCw
                partCount++
            }
        }

        if (partCount == 0 || !dyn.uploadOnly()) return
        bindTransform(shader, vpMatrix, identityMatrix, identityNormal)
        setMat(shader, loc.trackBase, loc.trackLine, 0.02f, weather.surfaceRoughness, 0f, 16, 0f)
        for (p in 0 until partCount) {
            val cw = if (shoulderHasCw[p]) 1f else 0f
            if (cw != cachedCrosswalk) {
                GLES30.glUniform1f(shader.uCrosswalkFlag, cw)
                cachedCrosswalk = cw
            }
            dyn.drawRange(shoulderRangeStart[p], shoulderRangeCount[p])
        }
        clearCrosswalkFlag(shader)
    }

    fun clearCrosswalkFlag(shader: PBRShader) {
        if (cachedCrosswalk != 0f) {
            GLES30.glUniform1f(shader.uCrosswalkFlag, 0f)
            cachedCrosswalk = 0f
        }
    }

    /**
     * Draws the continuous ground plane safely below the lowest visible road point while Concrete PBR is bound.
     */
    fun drawCityGroundPlane(
        shader: PBRShader,
        vpMatrix: FloatArray,
        camX: Float,
        groundY: Float,
        camZ: Float,
        trackYaw: Float,
        weather: BlendedWeatherState,
    ) {
        val mesh = boxMesh ?: return
        val fwdX = sin(trackYaw)
        val fwdZ = cos(trackYaw)
        val cx = camX + fwdX * 56f
        val cz = camZ + fwdZ * 56f
        buildTRS(cx, groundY - 0.65f, cz, 1f, 0f, 200f, 0.24f, 200f, modelMatrix)
        setYawScaleNormalMatrix(1f, 0f, 200f, 0.24f, 200f, normalMatrix)
        bindTransform(shader, vpMatrix, modelMatrix, normalMatrix)
        setMat(shader, cityGround, weather.fogColor, 0.02f, 0.90f, 0f, 6, 0f)
        mesh.draw()
    }

    /**
     * Batches and draws ALL visible concrete sidewalks with ONE GPU upload and draw call per frame.
     */
    fun drawVisibleConcreteSidewalks(
        shader: PBRShader,
        vpMatrix: FloatArray,
        segs: List<TrackSegment>,
        visibleIndices: IntArray,
        visibleCount: Int,
        activeMinSegId: Int,
        weather: BlendedWeatherState,
    ) {
        val dyn = sidewalkMesh ?: return
        if (visibleCount <= 0) return
        val samples = TrackSegment.SAMPLES
        val outerHW = CityLayoutConstants.SIDEWALK_OUTER
        val swH = CityLayoutConstants.SIDEWALK_HEIGHT
        var sidewalkTint = concreteStone

        dyn.reset()
        for (k in 0 until visibleCount) {
            val seg = segs[visibleIndices[k]]
            val city = streamer.getOrBuild(seg, activeMinSegId)
            if (k == 0) sidewalkTint = city.sidewalk.concreteTint
            val step = if (isFlatStraight(seg)) samples else 2
            val ds = seg.length / samples
            val innerHW = city.roadHalfWidth

            for (sideIdx in 0..1) {
                val sign = if (sideIdx == 0) -1f else 1f
                val baseRow = dyn.vertexCount
                var rows = 0
                var i = 0
                while (true) {
                    val cx = seg.sampleX[i]
                    val cy = seg.sampleY[i]
                    val cz = seg.sampleZ[i]
                    val rx = -seg.sampleCosYaw[i]
                    val rz = seg.sampleSinYaw[i]
                    val v = seg.startDistance + i * ds
                    val inx = -sign * rx
                    val inz = -sign * rz

                    dyn.addVertex(cx + rx * (sign * innerHW), cy - 0.12f, cz + rz * (sign * innerHW), inx, 0.15f, inz, 0f, v)
                    dyn.addVertex(cx + rx * (sign * innerHW), cy + swH, cz + rz * (sign * innerHW), 0f, 1f, 0f, 0f, v)
                    dyn.addVertex(cx + rx * (sign * outerHW), cy + swH, cz + rz * (sign * outerHW), 0f, 1f, 0f, 1f, v)
                    rows++
                    if (i >= samples) break
                    i = (i + step).coerceAtMost(samples)
                }
                for (r in 0 until rows - 1) {
                    val a = baseRow + r * 3
                    val b = baseRow + (r + 1) * 3
                    if (sideIdx == 0) {
                        dyn.addQuad((a + 0).toShort(), (b + 0).toShort(), (b + 1).toShort(), (a + 1).toShort())
                        dyn.addQuad((a + 2).toShort(), (a + 1).toShort(), (b + 1).toShort(), (b + 2).toShort())
                    } else {
                        dyn.addQuad((a + 0).toShort(), (a + 1).toShort(), (b + 1).toShort(), (b + 0).toShort())
                        dyn.addQuad((a + 1).toShort(), (a + 2).toShort(), (b + 2).toShort(), (b + 1).toShort())
                    }
                }
            }
        }

        if (dyn.uploadOnly()) {
            bindTransform(shader, vpMatrix, identityMatrix, identityNormal)
            setMat(shader, sidewalkTint, concreteStone, 0.02f, 0.84f - weather.roadWetness * 0.36f, 0f, 15, 0f)
            dyn.drawRange(0, dyn.indexCount)
        }

        val box = boxMesh ?: return
        for (k in 0 until visibleCount) {
            val seg = segs[visibleIndices[k]]
            val city = streamer.getOrBuild(seg, activeMinSegId)
            if (!city.sidewalk.hasRiverRight && !city.sidewalk.hasRiverLeft) continue
            val side = if (city.sidewalk.hasRiverRight) 1f else -1f
            val mid = TrackSegment.SAMPLES / 2
            val c = seg.sampleCosYaw[mid]
            val s = seg.sampleSinYaw[mid]
            val rx = -c
            val rz = s
            val railLat = side * (outerHW - 0.18f)
            drawBox(
                shader, vpMatrix, box,
                seg.sampleX[mid] + rx * railLat, seg.sampleY[mid] + swH + 0.42f, seg.sampleZ[mid] + rz * railLat,
                c, s, 0.32f, 0.84f, seg.length + 0.2f,
                concreteStone, whiteTrim, 0.04f, 0.72f, 0f, 15,
            )
        }
    }

    /**
     * Draws Riverside shimmering water strips (only in segments that have a river).
     */
    fun drawSegmentRiverWater(
        shader: PBRShader,
        vpMatrix: FloatArray,
        seg: TrackSegment,
        activeMinSegId: Int,
    ) {
        val city = streamer.getOrBuild(seg, activeMinSegId)
        if (!city.sidewalk.hasRiverRight && !city.sidewalk.hasRiverLeft) return
        val box = boxMesh ?: return
        val side = if (city.sidewalk.hasRiverRight) 1f else -1f
        val mid = TrackSegment.SAMPLES / 2
        val yaw = seg.sampleYaw[mid]
        val c = seg.sampleCosYaw[mid]
        val s = seg.sampleSinYaw[mid]
        val rx = -c
        val rz = s
        val riverLat = side * (CityLayoutConstants.SIDEWALK_OUTER + 22f)
        drawBox(
            shader, vpMatrix, box,
            seg.sampleX[mid] + rx * riverLat, seg.sampleY[mid] - 0.24f, seg.sampleZ[mid] + rz * riverLat,
            c, s, 44f, 0.12f, seg.length + 2.0f,
            concreteStone, concreteStone, 0.18f, 0.08f, 0f, 17,
        )
        // Suppress unused warning on yaw by using fast precomputed cos/sin
        if (yaw.isNaN()) return
    }

    /**
     * Call while EnvCube-only mode is bound (no asphalt/concrete texture rebinds).
     * Draws setback buildings, trees, lamps, traffic lights, parked cars, and street furniture.
     */
    fun drawSegmentProps(
        shader: PBRShader,
        vpMatrix: FloatArray,
        seg: TrackSegment,
        activeMinSegId: Int,
        ballDistance: Float,
        quality: QualityProfile,
        timeSec: Float,
        nightFactor: Float,
    ) {
        val city = streamer.getOrBuild(seg, activeMinSegId)
        val distAhead = seg.startDistance + seg.length * 0.5f - ballDistance
        val lodDist = detailDistance(quality)
        val isNearLod = distAhead < lodDist
        val isMidDetail = distAhead < (lodDist * 0.68f)
        val behindCutoff = ballDistance - 10.5f

        drawBuildings(shader, vpMatrix, seg, city, isNearLod && isMidDetail, nightFactor, behindCutoff)
        drawTrees(shader, vpMatrix, seg, city, isMidDetail, timeSec, behindCutoff)

        if (isNearLod) {
            drawStreetLamps(shader, vpMatrix, seg, city, isMidDetail, nightFactor, behindCutoff)
            drawTrafficLights(shader, vpMatrix, seg, city, timeSec, nightFactor, behindCutoff)
            drawParkedCars(shader, vpMatrix, seg, city, isMidDetail && quality != QualityProfile.LOW, behindCutoff)
            if (quality != QualityProfile.LOW) {
                drawStreetFurniture(shader, vpMatrix, seg, city, isMidDetail, nightFactor, behindCutoff)
            }
        }
    }

    /**
     * Draws distant iconic city skyline landmarks across all 5 districts.
     */
    fun drawSkylineLandmarks(
        shader: PBRShader,
        vpMatrix: FloatArray,
        ballX: Float,
        ballY: Float,
        ballZ: Float,
        ballDistance: Float,
        trackYaw: Float,
        nightFactor: Float,
        quality: QualityProfile = QualityProfile.HIGH,
    ) {
        val box = boxMesh ?: return
        val dome = domeMesh ?: box
        val includeDetail = quality != QualityProfile.LOW
        streamer.updateLandmarks(ballDistance)

        val c = cos(trackYaw)
        val s = sin(trackYaw)
        val rightX = -c
        val rightZ = s

        for (i in streamer.landmarks.indices) {
            val lm = streamer.landmarks[i]
            if (!lm.active) continue
            val wx = ballX + s * lm.forwardOffset + rightX * lm.lateralOffset
            val wz = ballZ + c * lm.forwardOffset + rightZ * lm.lateralOffset
            val baseY = ballY - 0.35f

            when (lm.style) {
                0 -> {
                    drawBox(shader, vpMatrix, box, wx, baseY + lm.height * 0.5f, wz, c, s, lm.width, lm.height, lm.depth, lm.baseColor, lm.accentColor, 0.38f, 0.24f, 0f, 14)
                    if (includeDetail) {
                        drawBox(shader, vpMatrix, box, wx, baseY + lm.height + 5.5f, wz, c, s, lm.width * 0.62f, 11f, lm.depth * 0.62f, lm.baseColor, lm.accentColor, 0.42f, 0.20f, 0f, 14)
                        drawBox(shader, vpMatrix, box, wx, baseY + lm.height + 18f, wz, c, s, 0.7f, 14f, 0.7f, whiteTrim, lm.accentColor, 0.55f, 0.25f, nightFactor * 0.25f, 0)
                    }
                }
                1 -> {
                    drawBox(shader, vpMatrix, box, wx, baseY + lm.height * 0.5f, wz, c, s, lm.width, lm.height, lm.depth, lm.baseColor, lm.accentColor, 0.14f, 0.62f, 0f, 14)
                    if (includeDetail) {
                        drawBox(shader, vpMatrix, box, wx, baseY + lm.height + 4.5f, wz, c, s, lm.width * 0.8f, 9f, lm.depth * 0.8f, concreteStone, lm.accentColor, 0.18f, 0.52f, nightFactor * 0.18f, 0)
                    }
                }
                2 -> {
                    drawBox(shader, vpMatrix, box, wx, baseY + lm.height * 0.42f, wz, c, s, lm.width, lm.height * 0.84f, lm.depth, lm.baseColor, lm.accentColor, 0.12f, 0.68f, 0f, 14)
                    if (includeDetail) {
                        buildTRS(wx, baseY + lm.height * 0.82f, wz, 1f, 0f, lm.width * 0.46f, lm.height * 0.36f, lm.depth * 0.46f, modelMatrix)
                        setYawScaleNormalMatrix(1f, 0f, lm.width * 0.46f, lm.height * 0.36f, lm.depth * 0.46f, normalMatrix)
                        bindTransform(shader, vpMatrix, modelMatrix, normalMatrix)
                        setMat(shader, lm.accentColor, lm.baseColor, 0.36f, 0.36f, 0f, 0, 0f)
                        dome.draw()
                    }
                }
                3 -> {
                    drawBox(shader, vpMatrix, box, wx, baseY + lm.height * 0.45f, wz, c, s, lm.width, lm.height * 0.90f, lm.depth, lm.baseColor, lm.accentColor, 0.50f, 0.16f, 0f, 14)
                    if (includeDetail) {
                        drawBox(shader, vpMatrix, box, wx + rightX * 1.4f, baseY + lm.height * 0.98f, wz + rightZ * 1.4f, c, s, lm.width * 0.66f, lm.height * 0.32f, lm.depth * 0.66f, lm.baseColor, lm.accentColor, 0.55f, 0.14f, 0f, 14)
                    }
                }
                else -> {
                    val pylonOff = 11f
                    drawBox(shader, vpMatrix, box, wx - rightX * pylonOff, baseY + lm.height * 0.5f, wz - rightZ * pylonOff, c, s, 2.2f, lm.height, 2.4f, whiteTrim, lm.accentColor, 0.28f, 0.42f, 0f, 0)
                    drawBox(shader, vpMatrix, box, wx + rightX * pylonOff, baseY + lm.height * 0.5f, wz + rightZ * pylonOff, c, s, 2.2f, lm.height, 2.4f, whiteTrim, lm.accentColor, 0.28f, 0.42f, 0f, 0)
                    if (includeDetail) {
                        drawBox(shader, vpMatrix, box, wx, baseY + 11.5f, wz, c, s, 28f, 1.5f, 4.2f, concreteStone, lm.accentColor, 0.20f, 0.50f, 0f, 0)
                        drawBox(shader, vpMatrix, box, wx, baseY + lm.height * 0.88f, wz, c, s, 22f, 1.1f, 1.2f, whiteTrim, lm.accentColor, 0.30f, 0.40f, nightFactor * 0.15f, 0)
                    }
                }
            }
        }
    }



    private fun drawBuildings(
        shader: PBRShader,
        vpMatrix: FloatArray,
        seg: TrackSegment,
        city: CityRoadSegment,
        includeDetail: Boolean,
        nightFactor: Float,
        behindCutoff: Float,
    ) {
        val box = boxMesh ?: return
        val swH = CityLayoutConstants.SIDEWALK_HEIGHT
        for (i in 0 until city.buildingCount) {
            val b = city.buildings[i]
            if (!b.active) continue
            if (seg.startDistance + b.s + b.length * 0.5f < behindCutoff) continue
            seg.evalFrame(b.s, tmpFrame)
            val yaw = tmpFrame[3]
            val c = cos(yaw)
            val s = sin(yaw)
            val rx = -c
            val rz = s

            val wx = tmpFrame[0] + rx * (b.side * b.lateral)
            val wy = tmpFrame[1] + swH
            val wz = tmpFrame[2] + rz * (b.side * b.lateral)

            drawBox(
                shader, vpMatrix, box,
                wx, wy + b.height * 0.5f, wz,
                c, s, b.width, b.height, b.length,
                b.baseColor, b.accentColor, 0.18f, 0.52f, 0f, 14,
            )

            if (!includeDetail) continue

            if (b.roofStyle == 1) {
                drawBox(
                    shader, vpMatrix, box,
                    wx, wy + b.height + 1.15f, wz,
                    c, s, b.width * 0.62f, 2.3f, b.length * 0.56f,
                    b.baseColor, b.accentColor, 0.22f, 0.48f, 0f, 0,
                )
            } else if (b.roofStyle == 2) {
                drawBox(
                    shader, vpMatrix, box,
                    wx, wy + b.height + 0.55f, wz,
                    c, s, b.width + 0.5f, 1.1f, b.length + 0.4f,
                    b.accentColor, b.baseColor, 0.12f, 0.66f, 0f, 0,
                )
            }

            val sf = b.storefront
            if (sf.active) {
                val frontDist = b.lateral - b.width * 0.5f - sf.awningDepth * 0.45f
                drawBox(
                    shader, vpMatrix, box,
                    tmpFrame[0] + rx * (b.side * frontDist), wy + sf.awningHeight, tmpFrame[2] + rz * (b.side * frontDist),
                    c, s, sf.awningDepth, 0.24f, b.length * 0.72f,
                    sf.awningColor, whiteTrim, 0.08f, 0.62f, nightFactor * 0.08f, 0,
                )
            }
        }
    }

    private fun drawTrees(
        shader: PBRShader,
        vpMatrix: FloatArray,
        seg: TrackSegment,
        city: CityRoadSegment,
        includeDetail: Boolean,
        timeSec: Float,
        behindCutoff: Float,
    ) {
        val box = boxMesh ?: return
        val canopy = canopyMesh ?: return
        val swH = CityLayoutConstants.SIDEWALK_HEIGHT

        for (i in 0 until city.treeCount) {
            val t = city.trees[i]
            if (!t.active) continue
            if (seg.startDistance + t.s + t.canopyRadius < behindCutoff) continue
            seg.evalFrame(t.s, tmpFrame)
            val yaw = tmpFrame[3]
            val c = cos(yaw)
            val s = sin(yaw)
            val rx = -c
            val rz = s
            val wx = tmpFrame[0] + rx * (t.side * t.lateral)
            val wy = tmpFrame[1] + swH
            val wz = tmpFrame[2] + rz * (t.side * t.lateral)

            if (includeDetail) {
                drawBox(
                    shader, vpMatrix, box,
                    wx, wy + 0.04f, wz,
                    c, s, 1.35f, 0.08f, 1.55f,
                    planterGrass, concreteStone, 0f, 0.90f, 0f, 0,
                )
            }

            drawBox(
                shader, vpMatrix, box,
                wx, wy + t.trunkHeight * 0.5f, wz,
                c, s, 0.26f, t.trunkHeight, 0.26f,
                trunkBark, trunkBark, 0f, 0.88f, 0f, 0,
            )

            val sway = sin(timeSec * 1.4f + t.swayPhase) * 0.06f
            buildTRS(wx + sway, wy + t.trunkHeight + t.canopyHeight * 0.36f, wz, 1f, 0f, t.canopyRadius, t.canopyHeight * 0.62f, t.canopyRadius, modelMatrix)
            setYawScaleNormalMatrix(1f, 0f, t.canopyRadius, t.canopyHeight * 0.62f, t.canopyRadius, normalMatrix)
            bindTransform(shader, vpMatrix, modelMatrix, normalMatrix)
            setMat(shader, t.foliageColor, planterGrass, 0f, 0.82f, 0f, 18, 0f)
            canopy.draw()

            if (includeDetail) {
                buildTRS(
                    wx + sway * 1.3f,
                    wy + t.trunkHeight + t.canopyHeight * 0.72f,
                    wz + rx * 0.18f,
                    1f, 0f,
                    t.canopyRadius * 0.72f, t.canopyHeight * 0.44f, t.canopyRadius * 0.72f,
                    modelMatrix,
                )
                setYawScaleNormalMatrix(1f, 0f, t.canopyRadius * 0.72f, t.canopyHeight * 0.44f, t.canopyRadius * 0.72f, normalMatrix)
                bindTransform(shader, vpMatrix, modelMatrix, normalMatrix)
                canopy.draw()
            }
        }
    }

    private fun drawStreetLamps(
        shader: PBRShader,
        vpMatrix: FloatArray,
        seg: TrackSegment,
        city: CityRoadSegment,
        includeDetail: Boolean,
        nightFactor: Float,
        behindCutoff: Float,
    ) {
        val box = boxMesh ?: return
        val swH = CityLayoutConstants.SIDEWALK_HEIGHT
        val glow = 0.25f + nightFactor * 1.35f

        for (i in 0 until city.lampCount) {
            val l = city.lamps[i]
            if (!l.active) continue
            if (seg.startDistance + l.s + 0.5f < behindCutoff) continue
            seg.evalFrame(l.s, tmpFrame)
            val yaw = tmpFrame[3]
            val c = cos(yaw)
            val s = sin(yaw)
            val rx = -c
            val rz = s
            val wx = tmpFrame[0] + rx * (l.side * l.lateral)
            val wy = tmpFrame[1] + swH
            val wz = tmpFrame[2] + rz * (l.side * l.lateral)

            drawBox(shader, vpMatrix, box, wx, wy + l.poleHeight * 0.5f, wz, c, s, 0.14f, l.poleHeight, 0.14f, darkMetal, darkMetal, 0.65f, 0.34f, 0f, 0)
            val inward = -l.side
            drawBox(shader, vpMatrix, box, wx + rx * (inward * l.armLength * 0.5f), wy + l.poleHeight - 0.08f, wz + rz * (inward * l.armLength * 0.5f), c, s, l.armLength, 0.10f, 0.10f, darkMetal, darkMetal, 0.65f, 0.34f, 0f, 0)
            if (includeDetail && l.isDoubleArm) {
                drawBox(shader, vpMatrix, box, wx + rx * (l.side * l.armLength * 0.5f), wy + l.poleHeight - 0.08f, wz + rz * (l.side * l.armLength * 0.5f), c, s, l.armLength, 0.10f, 0.10f, darkMetal, darkMetal, 0.65f, 0.34f, 0f, 0)
            }
            drawBox(shader, vpMatrix, box, wx + rx * (inward * l.armLength * 0.92f), wy + l.poleHeight - 0.18f, wz + rz * (inward * l.armLength * 0.92f), c, s, 0.42f, 0.12f, 0.22f, l.lightColor, whiteTrim, 0.2f, 0.2f, glow, 0)
        }
    }

    private fun drawTrafficLights(
        shader: PBRShader,
        vpMatrix: FloatArray,
        seg: TrackSegment,
        city: CityRoadSegment,
        timeSec: Float,
        nightFactor: Float,
        behindCutoff: Float,
    ) {
        val box = boxMesh ?: return
        val swH = CityLayoutConstants.SIDEWALK_HEIGHT
        val sigGlow = 0.72f + nightFactor * 0.85f

        for (i in 0 until city.trafficLightCount) {
            val tl = city.trafficLights[i]
            if (!tl.active) continue
            if (seg.startDistance + tl.s + 0.5f < behindCutoff) continue
            seg.evalFrame(tl.s, tmpFrame)
            val yaw = tmpFrame[3]
            val c = cos(yaw)
            val s = sin(yaw)
            val rx = -c
            val rz = s
            val wx = tmpFrame[0] + rx * (tl.side * tl.lateral)
            val wy = tmpFrame[1] + swH
            val wz = tmpFrame[2] + rz * (tl.side * tl.lateral)
            val inward = -tl.side

            drawBox(shader, vpMatrix, box, wx, wy + tl.poleHeight * 0.5f, wz, c, s, 0.18f, tl.poleHeight, 0.18f, darkMetal, darkMetal, 0.62f, 0.35f, 0f, 0)
            drawBox(shader, vpMatrix, box, wx + rx * (inward * tl.armLength * 0.5f), wy + tl.poleHeight - 0.12f, wz + rz * (inward * tl.armLength * 0.5f), c, s, tl.armLength, 0.12f, 0.12f, darkMetal, darkMetal, 0.62f, 0.35f, 0f, 0)

            val hx = wx + rx * (inward * (tl.armLength * 0.82f))
            val hz = wz + rz * (inward * (tl.armLength * 0.82f))
            drawBox(shader, vpMatrix, box, hx, wy + tl.poleHeight - 0.48f, hz, c, s, 0.32f, 0.74f, 0.24f, wheelDark, darkMetal, 0.4f, 0.4f, 0f, 0)

            val phase = (timeSec + tl.phaseOffset) % 10f
            val sigCol = when {
                phase < 5.5f -> greenSignal
                phase < 7.0f -> amberSignal
                else -> redSignal
            }
            val sigY = when {
                phase < 5.5f -> -0.22f
                phase < 7.0f -> 0.0f
                else -> 0.22f
            }
            drawBox(shader, vpMatrix, box, hx, wy + tl.poleHeight - 0.48f + sigY, hz, c, s, 0.18f, 0.18f, 0.28f, sigCol, sigCol, 0.1f, 0.2f, sigGlow, 0)
        }
    }

    private fun drawParkedCars(
        shader: PBRShader,
        vpMatrix: FloatArray,
        seg: TrackSegment,
        city: CityRoadSegment,
        drawWheels: Boolean,
        behindCutoff: Float,
    ) {
        val box = boxMesh ?: return
        for (i in 0 until city.parkedCarCount) {
            val car = city.parkedCars[i]
            if (!car.active) continue
            if (seg.startDistance + car.s + car.length * 0.5f < behindCutoff) continue
            seg.evalFrame(car.s, tmpFrame)
            val yaw = tmpFrame[3]
            val c = cos(yaw)
            val s = sin(yaw)
            val rx = -c
            val rz = s
            val fx = s * car.facingSign
            val fz = c * car.facingSign

            val wx = tmpFrame[0] + rx * (car.side * car.lateral)
            val wy = tmpFrame[1]
            val wz = tmpFrame[2] + rz * (car.side * car.lateral)

            val chassisH = car.height * 0.46f
            val cabinH = car.height * 0.44f
            drawBox(shader, vpMatrix, box, wx, wy + 0.26f + chassisH * 0.5f, wz, c, s, car.width, chassisH, car.length, car.bodyColor, glassTint, 0.45f, 0.22f, 0f, 0)

            val cabinLen = if (car.isSuv) car.length * 0.66f else car.length * 0.52f
            val cabinShift = if (car.isSuv) -0.18f else -0.22f
            drawBox(shader, vpMatrix, box, wx + fx * cabinShift, wy + 0.26f + chassisH + cabinH * 0.44f, wz + fz * cabinShift, c, s, car.width * 0.86f, cabinH, cabinLen, glassTint, car.bodyColor, 0.58f, 0.12f, 0f, 0)
            drawBox(shader, vpMatrix, box, wx + fx * cabinShift, wy + 0.26f + chassisH + cabinH * 0.88f, wz + fz * cabinShift, c, s, car.width * 0.82f, 0.08f, cabinLen * 0.88f, car.bodyColor, car.bodyColor, 0.45f, 0.24f, 0f, 0)

            if (drawWheels) {
                val wXOff = car.width * 0.44f
                val wZOff = car.length * 0.30f
                for (sx in -1..1 step 2) {
                    for (sz in -1..1 step 2) {
                        val tx = wx + rx * (sx * wXOff) + fx * (sz * wZOff)
                        val tz = wz + rz * (sx * wXOff) + fz * (sz * wZOff)
                        drawBox(shader, vpMatrix, box, tx, wy + 0.25f, tz, c, s, 0.26f, 0.50f, 0.52f, wheelDark, wheelDark, 0.05f, 0.84f, 0f, 0)
                    }
                }
            }
        }
    }

    private fun drawStreetFurniture(
        shader: PBRShader,
        vpMatrix: FloatArray,
        seg: TrackSegment,
        city: CityRoadSegment,
        includeDetail: Boolean,
        nightFactor: Float,
        behindCutoff: Float,
    ) {
        val box = boxMesh ?: return
        val swH = CityLayoutConstants.SIDEWALK_HEIGHT

        for (i in 0 until city.furnitureCount) {
            val f = city.furniture[i]
            if (!f.active) continue
            if (seg.startDistance + f.s + 2.0f < behindCutoff) continue
            seg.evalFrame(f.s, tmpFrame)
            val yaw = tmpFrame[3]
            val c = cos(yaw)
            val s = sin(yaw)
            val rx = -c
            val rz = s
            val wx = tmpFrame[0] + rx * (f.side * f.lateral)
            val wy = tmpFrame[1] + swH
            val wz = tmpFrame[2] + rz * (f.side * f.lateral)

            if (f.isBusStop) {
                drawBox(shader, vpMatrix, box, wx + rx * (f.side * 0.55f), wy + 1.25f, wz + rz * (f.side * 0.55f), c, s, 0.14f, 2.5f, 3.6f, glassTint, whiteTrim, 0.45f, 0.14f, nightFactor * 0.16f, 0)
                drawBox(shader, vpMatrix, box, wx, wy + 2.55f, wz, c, s, 1.55f, 0.14f, 3.9f, darkMetal, f.accentColor, 0.60f, 0.34f, 0f, 0)
                if (includeDetail) {
                    drawBox(shader, vpMatrix, box, wx + rx * (f.side * 0.25f), wy + 0.46f, wz + rz * (f.side * 0.25f), c, s, 0.48f, 0.10f, 2.2f, benchWood, darkMetal, 0.08f, 0.72f, 0f, 0)
                }
            } else {
                drawBox(shader, vpMatrix, box, wx, wy + 0.44f, wz, c, s, 0.52f, 0.10f, 1.9f, benchWood, darkMetal, 0.05f, 0.76f, 0f, 0)
                if (includeDetail) {
                    drawBox(shader, vpMatrix, box, wx + rx * (f.side * 0.22f), wy + 0.72f, wz + rz * (f.side * 0.22f), c, s, 0.08f, 0.42f, 1.9f, benchWood, darkMetal, 0.05f, 0.76f, 0f, 0)
                }
            }
        }
    }

    private fun drawBox(
        shader: PBRShader,
        vpMatrix: FloatArray,
        mesh: Mesh,
        x: Float,
        y: Float,
        z: Float,
        cosY: Float,
        sinY: Float,
        sx: Float,
        sy: Float,
        sz: Float,
        base: FloatArray,
        accent: FloatArray,
        metallic: Float,
        roughness: Float,
        emissive: Float,
        mode: Int,
    ) {
        buildTRS(x, y, z, cosY, sinY, sx, sy, sz, modelMatrix)
        setYawScaleNormalMatrix(cosY, sinY, sx, sy, sz, normalMatrix)
        bindTransform(shader, vpMatrix, modelMatrix, normalMatrix)
        setMat(shader, base, accent, metallic, roughness, emissive, mode, 0f)
        mesh.draw()
    }

    /**
     * Direct analytical column-major T * R_y(yaw) * S(sx, sy, sz) without Android Matrix loops.
     */
    private fun buildTRS(
        x: Float, y: Float, z: Float,
        cosY: Float, sinY: Float,
        sx: Float, sy: Float, sz: Float,
        out: FloatArray,
    ) {
        out[0] = cosY * sx;  out[1] = 0f; out[2] = -sinY * sx; out[3] = 0f
        out[4] = 0f;         out[5] = sy; out[6] = 0f;         out[7] = 0f
        out[8] = sinY * sz;  out[9] = 0f; out[10] = cosY * sz; out[11] = 0f
        out[12] = x;         out[13] = y; out[14] = z;         out[15] = 1f
    }

    private fun bindTransform(shader: PBRShader, vpMatrix: FloatArray, model: FloatArray, normal: FloatArray) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
        GLES30.glUniformMatrix4fv(shader.uMvp, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(shader.uModel, 1, false, model, 0)
        GLES30.glUniformMatrix3fv(shader.uNormal, 1, false, normal, 0)
    }

    private fun setMat(
        shader: PBRShader,
        base: FloatArray,
        accent: FloatArray,
        metallic: Float,
        roughness: Float,
        emissive: Float,
        mode: Int,
        shadowEn: Float,
    ) {
        if (cachedBase !== base) {
            GLES30.glUniform3fv(shader.uBase, 1, base, 0)
            cachedBase = base
        }
        if (cachedAccent !== accent) {
            GLES30.glUniform3fv(shader.uAccent, 1, accent, 0)
            cachedAccent = accent
        }
        if (cachedMetallic != metallic) {
            GLES30.glUniform1f(shader.uMetallic, metallic)
            cachedMetallic = metallic
        }
        if (cachedRoughness != roughness) {
            GLES30.glUniform1f(shader.uRoughness, roughness)
            cachedRoughness = roughness
        }
        if (cachedEmissive != emissive) {
            GLES30.glUniform1f(shader.uEmissive, emissive)
            cachedEmissive = emissive
        }
        if (cachedMode != mode) {
            GLES30.glUniform1i(shader.uMode, mode)
            cachedMode = mode
        }
        if (cachedShadowEn != shadowEn) {
            GLES30.glUniform1f(shader.uShadowEn, shadowEn)
            cachedShadowEn = shadowEn
        }
    }

    private fun setYawScaleNormalMatrix(cosY: Float, sinY: Float, sx: Float, sy: Float, sz: Float, out3: FloatArray) {
        val isx = if (abs(sx) > 1e-6f) 1f / sx else 1f
        val isy = if (abs(sy) > 1e-6f) 1f / sy else 1f
        val isz = if (abs(sz) > 1e-6f) 1f / sz else 1f
        out3[0] = cosY * isx; out3[1] = 0f;  out3[2] = -sinY * isx
        out3[3] = 0f;         out3[4] = isy; out3[5] = 0f
        out3[6] = sinY * isz; out3[7] = 0f;  out3[8] = cosY * isz
    }

    private fun detailDistance(quality: QualityProfile): Float = when (quality) {
        QualityProfile.HIGH -> CityLayoutConstants.LOD_DETAIL_DISTANCE
        QualityProfile.MEDIUM -> 42f
        QualityProfile.LOW -> 24f
    }

    private fun isFlatStraight(seg: TrackSegment): Boolean =
        !seg.hasGap &&
            abs(seg.yawDelta) < 0.001f &&
            abs(seg.slopeDeltaY) < 0.001f &&
            abs(seg.endWidth - seg.startWidth) < 0.01f

    fun release() {
        boxMesh?.release(); boxMesh = null
        canopyMesh?.release(); canopyMesh = null
        domeMesh?.release(); domeMesh = null
        shoulderMesh?.release(); shoulderMesh = null
        sidewalkMesh?.release(); sidewalkMesh = null
    }
}
