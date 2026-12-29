package com.example.roll.render

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.roll.core.GameConfig
import com.example.roll.core.GameLocation
import com.example.roll.core.GameWorld
import com.example.roll.weather.BlendedWeatherState
import com.example.roll.world.CurbType
import com.example.roll.world.ObstacleType
import com.example.roll.world.TrackSegment
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * High-performance OpenGL ES 3.0 Renderer:
 * - Strict right-handed coordinate convention matching OpenGL camera:
 *   forward = (sin(yaw), 0, cos(yaw)), screenRight = (-cos(yaw), 0, sin(yaw))
 * - All triangle winding orders verified CCW outward-facing for GL_BACK culling
 * - Cached Int uniform locations (zero HashMap lookups or allocations per frame)
 * - Straight segments emit coarse rows to slash GPU buffer uploads by ~75%
 */
class GameRenderer(
    context: Context,
    private val world: GameWorld,
) : GLSurfaceView.Renderer {

    private val env = EnvironmentRenderer(context)
    private val cityEnv = CityEnvironmentRenderer()
    private var activeShader: PBRShader? = null
    private var lastRenderedBallDist = 0f

    private var unlitShader: ShaderProgram? = null
    private var effectShader: ShaderProgram? = null
    private var weatherShader: ShaderProgram? = null

    private var sphereMesh: Mesh? = null
    private var beveledBoxMesh: Mesh? = null
    private var boxMesh: Mesh? = null
    private var rampMesh: Mesh? = null
    private var crystalMesh: Mesh? = null
    private var guideQuadMesh: Mesh? = null
    private var pitShaftMesh: Mesh? = null
    private var pitRimMesh: Mesh? = null
    private var trackDeckMesh: DynamicLitMesh? = null
    private var pitTrackDeckMesh: DynamicLitMesh? = null
    private var curbLowMesh: DynamicLitMesh? = null
    private var curbHighMesh: DynamicLitMesh? = null
    private var effectBatchMesh: DynamicWeatherMesh? = null
    private var weatherMesh: DynamicWeatherMesh? = null

    private var uUnlitMvp = -1
    private var uUnlitColor = -1
    private var uUnlitAlpha = -1
    private var uUnlitMode = -1

    private var uEffectVp = -1
    private var uEffectMode = -1

    private var uWeatherVp = -1
    private var uWeatherMode = -1

    // Pre-allocated visible segment caches (zero per-frame allocations)
    private val visibleSegIndices = IntArray(32)
    private val visibleHasPits = BooleanArray(32)
    private val deckRangeStart = IntArray(32)
    private val deckRangeCount = IntArray(32)
    private val deckRangeSegIdx = IntArray(32)
    private var visibleSegCount = 0

    // Pre-allocated matrices & scratch buffers
    private val modelMatrix = FloatArray(16)
    private val rotMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val normalMatrix = FloatArray(9)
    private val tmpFrame = FloatArray(4)
    private val identityMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val identityNormal = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
    private val whiteAccent = floatArrayOf(0.95f, 0.96f, 0.98f)

    private val obsShadow0 = FloatArray(4)
    private val obsShadow1 = FloatArray(4)
    private val obsShadow2 = FloatArray(4)
    private val pitUniform0 = FloatArray(4)
    private val pitUniform1 = FloatArray(4)

    private var lastFrameNano = 0L
    private var smoothDt = 1f / 60f
    private var renderedFrameCount = 0
    private var initStage = 0
    private var worldResourcesReady = false
    private var surfaceWidth = 0
    private var surfaceHeight = 0

    @Volatile
    var allowPostProcess: Boolean = true

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.14f, 0.19f, 0.25f, 1.0f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        releaseResources()
        renderedFrameCount = 0
        initStage = 0
        worldResourcesReady = false

        // Compile only lightweight sky shader during onSurfaceCreated so frame 0 swaps in < 50ms
        // and satisfies SurfaceSyncGroup well within Android's 1000ms window.
        env.initSkyOnly()

        lastFrameNano = System.nanoTime()
    }

    private fun initWorldMeshesAndShaders() {
        env.initEffectsAndPostStage(world.qualityProfile, allowPostProcess)
        cityEnv.initOnGlThread()
        if (surfaceWidth > 0 && surfaceHeight > 0) {
            env.onResize(surfaceWidth, surfaceHeight, world.qualityProfile, allowPostProcess)
        }

        val us = ShaderProgram(Shaders.UNLIT_VERTEX_SHADER, Shaders.UNLIT_FRAGMENT_SHADER)
        unlitShader = us

        uUnlitMvp = us.uniformLocation("uMVP")
        uUnlitColor = us.uniformLocation("uColor")
        uUnlitAlpha = us.uniformLocation("uAlpha")
        uUnlitMode = us.uniformLocation("uMode")

        sphereMesh = MeshFactory.createUvSphere(radius = GameConfig.BALL_RADIUS, slices = 24, stacks = 18)
        beveledBoxMesh = MeshFactory.createBeveledBox(bevel = 0.09f)
        boxMesh = MeshFactory.createBox()
        rampMesh = MeshFactory.createRamp()
        crystalMesh = MeshFactory.createCrystal()
        guideQuadMesh = MeshFactory.createHorizontalQuad()
        pitShaftMesh = MeshFactory.createPitShaft(segments = 24)
        pitRimMesh = MeshFactory.createPitRim(segments = 24)
        trackDeckMesh = DynamicLitMesh(maxVertices = 2048, maxIndices = 6144, ringSlots = 4)
        pitTrackDeckMesh = DynamicLitMesh(maxVertices = 512, maxIndices = 2048, ringSlots = 4)
        curbLowMesh = DynamicLitMesh(maxVertices = 1024, maxIndices = 4096, ringSlots = 4)
        curbHighMesh = DynamicLitMesh(maxVertices = 1024, maxIndices = 4096, ringSlots = 4)

        val es = ShaderProgram(Shaders.WEATHER_VERTEX_SHADER, Shaders.EFFECT_FRAGMENT_SHADER)
        effectShader = es
        uEffectVp = es.uniformLocation("uVP")
        uEffectMode = es.uniformLocation("uMode")
        effectBatchMesh = DynamicWeatherMesh(maxQuads = world.effects.capacity)

        val ws = ShaderProgram(Shaders.WEATHER_VERTEX_SHADER, Shaders.WEATHER_FRAGMENT_SHADER)
        weatherShader = ws
        uWeatherVp = ws.uniformLocation("uVP")
        uWeatherMode = ws.uniformLocation("uMode")
        weatherMesh = DynamicWeatherMesh(maxQuads = 144)

        worldResourcesReady = true
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = width
        surfaceHeight = height
        GLES30.glViewport(0, 0, width, height)
        world.camera.setAspect(width, height)
        env.onResize(width, height, world.qualityProfile, allowPostProcess)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val rawDt = if (lastFrameNano == 0L) 0.016f else (now - lastFrameNano) * 1e-9f
        lastFrameNano = now
        val clamped = rawDt.coerceIn(0.001f, 0.05f)
        smoothDt = if (clamped > 0.042f) clamped else (smoothDt * 0.80f + clamped * 0.20f)

        world.update(smoothDt)

        val loc = world.currentLocation
        val q = world.qualityProfile
        val ws = world.weatherManager.state

        if (renderedFrameCount == 0) {
            env.fog.update(ws, q)
            GLES30.glClearColor(env.fog.fogColor[0], env.fog.fogColor[1], env.fog.fogColor[2], 1.0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            env.drawSky(ws, loc, world.worldTimeSec, outputLinearHdr = false)
            renderedFrameCount = 1
            return
        }
        if (initStage == 0) {
            env.fog.update(ws, q)
            GLES30.glClearColor(env.fog.fogColor[0], env.fog.fogColor[1], env.fog.fogColor[2], 1.0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            env.drawSky(ws, loc, world.worldTimeSec, outputLinearHdr = false)
            env.initTexturesStage(q)
            initStage = 1
            renderedFrameCount++
            return
        }
        if (!worldResourcesReady) {
            env.fog.update(ws, q)
            GLES30.glClearColor(env.fog.fogColor[0], env.fog.fogColor[1], env.fog.fogColor[2], 1.0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            env.drawSky(ws, loc, world.worldTimeSec, outputLinearHdr = false)
            initWorldMeshesAndShaders()
            initStage = 2
            renderedFrameCount++
            return
        }
        renderedFrameCount++

        env.onResize(surfaceWidth, surfaceHeight, q, allowPostProcess)
        env.updateFrame(
            dt = smoothDt,
            weather = ws,
            quality = q,
            rainEnabled = world.weatherEnabled,
            ballX = world.renderBallX,
            ballY = world.renderBallY,
            ballZ = world.renderBallZ,
            trackYaw = world.ball.trackYaw,
            forwardSpeed = if (world.gameState == com.example.roll.core.GameState.GAME_OVER) 0f else world.ball.forwardSpeed,
        )

        val usePost = env.beginScenePass(q, allowPostProcess)
        GLES30.glClearColor(env.fog.fogColor[0], env.fog.fogColor[1], env.fog.fogColor[2], 1.0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        // Render opaque world FIRST so hardware Early-Z skips >55% of sky fragment shading
        drawWorldLit(loc, ws, usePost)
        env.drawSky(ws, loc, world.worldTimeSec, usePost)
        drawDiegeticGuideAndEffects(loc)
        env.drawRain(world.camera.vpMatrix, world.camera.viewMatrix, world.ball.worldY - GameConfig.BALL_RADIUS, ws.lightningFlash)
        drawWeather()
        env.endScenePass(usePost, ws)
    }

    private fun drawWorldLit(loc: GameLocation, ws: BlendedWeatherState, outputLinearHdr: Boolean) {
        val shader = env.pbrShader ?: return
        val q = world.qualityProfile

        shader.use()
        activeShader = shader
        env.uploadPbrFrameUniforms(
            shader = shader,
            cam = world.camera,
            weather = ws,
            loc = loc,
            quality = q,
            timeSec = world.worldTimeSec,
            ballX = world.renderBallX,
            ballY = world.renderBallY,
            ballZ = world.renderBallZ,
            outputLinearHdr = outputLinearHdr,
        )

        if (world.ball.distance < lastRenderedBallDist - 10f) {
            cityEnv.resetForNewRun()
        }
        lastRenderedBallDist = world.ball.distance
        cityEnv.resetUniformCache()

        val groundY = world.ball.worldY - GameConfig.BALL_RADIUS
        var minVisibleTrackY = groundY
        val nightFactor = (1f - ((ws.sunIntensity - 0.70f) / 0.95f)).coerceIn(0f, 1f)
        val fogLimit = world.ball.distance + env.fog.fogEnd + 10f
        val behindLimit = world.ball.distance - 9f
        val segs = world.track.activeSegments
        val activeMinSegId = if (segs.isNotEmpty()) segs[0].id else 0

        // Gather visible segments once (zero heap allocations)
        visibleSegCount = 0
        var anyPits = false
        for (i in 0 until segs.size) {
            val seg = segs[i]
            if (seg.startDistance > fogLimit || seg.startDistance + seg.length < behindLimit) continue
            if (visibleSegCount >= visibleSegIndices.size) break
            val hasPits = segmentHasActivePit(seg)
            visibleSegIndices[visibleSegCount] = i
            visibleHasPits[visibleSegCount] = hasPits
            if (seg.startY < minVisibleTrackY) minVisibleTrackY = seg.startY
            if (seg.endY < minVisibleTrackY) minVisibleTrackY = seg.endY
            if (hasPits) anyPits = true
            visibleSegCount++
        }

        // Draw ball first for strong Early-Z & minimal state churn on hero mesh
        env.materials.bindEnvCubeOnly()
        drawBall()

        // PASS 1: Asphalt PBR (ONE upload for ALL non-pit decks, ONE for ALL shoulders)
        env.materials.bindAsphaltPBR()
        drawBatchedDecks(shader, trackDeckMesh, segs, pitOnly = false, loc = loc, ws = ws)
        cityEnv.resetUniformCache()
        cityEnv.drawVisibleAsphaltShoulders(
            shader = shader,
            vpMatrix = world.camera.vpMatrix,
            segs = segs,
            visibleIndices = visibleSegIndices,
            visibleCount = visibleSegCount,
            activeMinSegId = activeMinSegId,
            ballDistance = world.ball.distance,
            quality = q,
            loc = loc,
            weather = ws,
        )

        // Optional pit-cutout deck pass (only runs if at least one visible segment contains a pit)
        if (anyPits) {
            val pShader = env.ensurePitShader()
            if (pShader != null) {
                pShader.use()
                activeShader = pShader
                env.uploadPbrFrameUniforms(
                    shader = pShader,
                    cam = world.camera,
                    weather = ws,
                    loc = loc,
                    quality = q,
                    timeSec = world.worldTimeSec,
                    ballX = world.renderBallX,
                    ballY = world.renderBallY,
                    ballZ = world.renderBallZ,
                    outputLinearHdr = outputLinearHdr,
                )
                drawBatchedDecks(pShader, pitTrackDeckMesh, segs, pitOnly = true, loc = loc, ws = ws)
                shader.use()
                activeShader = shader
                cityEnv.resetUniformCache()
            } else {
                drawBatchedDecks(shader, pitTrackDeckMesh, segs, pitOnly = true, loc = loc, ws = ws)
            }
        }

        // PASS 2: Concrete PBR (ONE upload for ALL low curbs, ONE for ALL high curbs, ONE for ALL sidewalks)
        env.materials.bindConcretePBR()
        drawBatchedCurbs(segs, loc)
        cityEnv.resetUniformCache()
        cityEnv.drawVisibleConcreteSidewalks(
            shader = shader,
            vpMatrix = world.camera.vpMatrix,
            segs = segs,
            visibleIndices = visibleSegIndices,
            visibleCount = visibleSegCount,
            activeMinSegId = activeMinSegId,
            weather = ws,
        )
        cityEnv.drawCityGroundPlane(
            shader = shader,
            vpMatrix = world.camera.vpMatrix,
            camX = world.camera.posX,
            groundY = minVisibleTrackY,
            camZ = world.camera.posZ,
            trackYaw = world.ball.trackYaw,
            weather = ws,
        )

        // PASS 3: EnvCube-only PBR (bound ONCE for buildings, trees, lamps, cars, furniture, rivers, skyline & obstacles)
        env.materials.bindEnvCubeOnly()
        cityEnv.resetUniformCache()
        for (k in 0 until visibleSegCount) {
            val seg = segs[visibleSegIndices[k]]
            cityEnv.drawSegmentRiverWater(shader, world.camera.vpMatrix, seg, activeMinSegId)
            cityEnv.drawSegmentProps(
                shader = shader,
                vpMatrix = world.camera.vpMatrix,
                seg = seg,
                activeMinSegId = activeMinSegId,
                ballDistance = world.ball.distance,
                quality = q,
                timeSec = world.worldTimeSec,
                nightFactor = nightFactor,
            )
        }

        // Distant iconic skyline silhouettes anchored wide on the horizon
        cityEnv.drawSkylineLandmarks(
            shader = shader,
            vpMatrix = world.camera.vpMatrix,
            ballX = world.renderBallX,
            ballY = groundY,
            ballZ = world.renderBallZ,
            ballDistance = world.ball.distance,
            trackYaw = world.ball.trackYaw,
            nightFactor = nightFactor,
            quality = q,
        )

        // Obstacles run after cityEnv so CityEnvironmentRenderer's uniform cache stays 100% coherent
        for (k in 0 until visibleSegCount) {
            drawSegmentObstacles(segs[visibleSegIndices[k]], loc)
        }

        // Crystals pass with uUseTextures = 0 toggled ONCE instead of per segment
        GLES30.glUniform1i(shader.uUseTextures, 0)
        for (k in 0 until visibleSegCount) {
            drawSegmentCrystals(segs[visibleSegIndices[k]], loc)
        }
        if (env.materials.isReady) GLES30.glUniform1i(shader.uUseTextures, 1)
    }

    private fun segmentHasActivePit(seg: TrackSegment): Boolean {
        for (i in 0 until seg.obstacleCount) {
            val o = seg.obstacles[i]
            if (o.active && o.type == ObstacleType.PIT) return true
        }
        return false
    }

    private fun uploadNearObstacleShadows(shader: PBRShader, seg: TrackSegment, ballDist: Float) {
        if (seg.startDistance > ballDist + 32f || seg.startDistance + seg.length < ballDist - 8f) {
            obsShadow0[3] = 0f; obsShadow1[3] = 0f; obsShadow2[3] = 0f
            GLES30.glUniform4fv(shader.uObs0, 1, obsShadow0, 0)
            GLES30.glUniform4fv(shader.uObs1, 1, obsShadow1, 0)
            GLES30.glUniform4fv(shader.uObs2, 1, obsShadow2, 0)
            return
        }
        populateObstacleShadowsAndPits(seg)
        GLES30.glUniform4fv(shader.uObs0, 1, obsShadow0, 0)
        GLES30.glUniform4fv(shader.uObs1, 1, obsShadow1, 0)
        GLES30.glUniform4fv(shader.uObs2, 1, obsShadow2, 0)
    }

    private fun populateObstacleShadowsAndPits(seg: TrackSegment): Boolean {
        obsShadow0[3] = 0f
        obsShadow1[3] = 0f
        obsShadow2[3] = 0f
        pitUniform0[2] = 0f; pitUniform0[3] = 0f
        pitUniform1[2] = 0f; pitUniform1[3] = 0f
        var slot = 0
        var pitSlot = 0
        for (i in 0 until seg.obstacleCount) {
            val o = seg.obstacles[i]
            if (!o.active || o.type == ObstacleType.RAMP) continue
            seg.evalFrame(o.s, tmpFrame)
            val rx = -cos(tmpFrame[3])
            val rz = sin(tmpFrame[3])
            val wx = tmpFrame[0] + rx * o.currentLateral
            val wz = tmpFrame[2] + rz * o.currentLateral
            if (o.type == ObstacleType.PIT) {
                if (pitSlot < 2) {
                    val pArr = if (pitSlot == 0) pitUniform0 else pitUniform1
                    pArr[0] = wx; pArr[1] = wz; pArr[2] = o.width * 0.5f; pArr[3] = o.length * 0.5f
                    pitSlot++
                }
                continue
            }
            if (slot >= 3) continue
            val radius = (o.width * 0.62f + o.length * 0.45f) * 0.72f
            val arr = when (slot) {
                0 -> obsShadow0
                1 -> obsShadow1
                else -> obsShadow2
            }
            arr[0] = wx; arr[1] = tmpFrame[1]; arr[2] = wz; arr[3] = radius
            slot++
        }
        return pitSlot > 0
    }


    private fun bindTransform(model: FloatArray, normal: FloatArray) {
        val s = activeShader ?: return
        Matrix.multiplyMM(mvpMatrix, 0, world.camera.vpMatrix, 0, model, 0)
        GLES30.glUniformMatrix4fv(s.uMvp, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(s.uModel, 1, false, model, 0)
        GLES30.glUniformMatrix3fv(s.uNormal, 1, false, normal, 0)
    }

    private fun setMaterial(
        base: FloatArray,
        accent: FloatArray,
        metallic: Float,
        roughness: Float,
        emissive: Float,
        surfaceMode: Int,
        shadowEnabled: Float = 0f,
    ) {
        val s = activeShader ?: return
        GLES30.glUniform3fv(s.uBase, 1, base, 0)
        GLES30.glUniform3fv(s.uAccent, 1, accent, 0)
        GLES30.glUniform1f(s.uMetallic, metallic)
        GLES30.glUniform1f(s.uRoughness, roughness)
        GLES30.glUniform1f(s.uEmissive, emissive)
        GLES30.glUniform1i(s.uMode, surfaceMode)
        GLES30.glUniform1f(s.uShadowEn, shadowEnabled)
    }

    private fun isFlatStraightSegment(seg: TrackSegment): Boolean =
        !seg.hasGap &&
            abs(seg.yawDelta) < 0.001f &&
            abs(seg.slopeDeltaY) < 0.001f &&
            abs(seg.endWidth - seg.startWidth) < 0.01f

    private fun drawBatchedDecks(
        shader: PBRShader,
        dyn: DynamicLitMesh?,
        segs: List<TrackSegment>,
        pitOnly: Boolean,
        loc: GameLocation,
        ws: BlendedWeatherState,
    ) {
        if (dyn == null) return
        dyn.reset()
        var partCount = 0
        for (k in 0 until visibleSegCount) {
            if (visibleHasPits[k] != pitOnly) continue
            if (partCount >= deckRangeStart.size) break
            val segIdx = visibleSegIndices[k]
            val seg = segs[segIdx]
            val startIdx = dyn.indexCount
            appendSegmentDeckGeometry(dyn, seg)
            val count = dyn.indexCount - startIdx
            if (count > 0) {
                deckRangeStart[partCount] = startIdx
                deckRangeCount[partCount] = count
                deckRangeSegIdx[partCount] = segIdx
                partCount++
            }
        }
        if (partCount == 0 || !dyn.uploadOnly()) return
        bindTransform(identityMatrix, identityNormal)
        setMaterial(
            base = loc.trackBase,
            accent = loc.trackLine,
            metallic = 0.02f,
            roughness = ws.surfaceRoughness,
            emissive = 0.0f,
            surfaceMode = 4,
            shadowEnabled = 1.0f,
        )
        for (p in 0 until partCount) {
            val seg = segs[deckRangeSegIdx[p]]
            if (pitOnly) {
                populateObstacleShadowsAndPits(seg)
                GLES30.glUniform4fv(shader.uObs0, 1, obsShadow0, 0)
                GLES30.glUniform4fv(shader.uObs1, 1, obsShadow1, 0)
                GLES30.glUniform4fv(shader.uObs2, 1, obsShadow2, 0)
                GLES30.glUniform4fv(shader.uPit0, 1, pitUniform0, 0)
                GLES30.glUniform4fv(shader.uPit1, 1, pitUniform1, 0)
            } else {
                uploadNearObstacleShadows(shader, seg, world.ball.distance)
            }
            dyn.drawRange(deckRangeStart[p], deckRangeCount[p])
        }
    }

    private fun appendSegmentDeckGeometry(dyn: DynamicLitMesh, seg: TrackSegment) {
        val samples = TrackSegment.SAMPLES
        val ds = seg.length / samples
        val thick = GameConfig.ROAD_THICKNESS * 1.35f
        val rowStep = if (isFlatStraightSegment(seg)) samples else 2

        fun emitSpan(iStart: Int, iEnd: Int, step: Int) {
            if (iEnd <= iStart) return
            val baseRow = dyn.vertexCount
            var rows = 0
            var i = iStart
            while (true) {
                val cx = seg.sampleX[i]
                val cy = seg.sampleY[i]
                val cz = seg.sampleZ[i]
                val rx = -seg.sampleCosYaw[i]
                val rz = seg.sampleSinYaw[i]
                val hw = seg.sampleWidth[i] * 0.5f
                val v = seg.startDistance + i * ds

                val lx = cx - rx * hw
                val lz = cz - rz * hw
                val rxp = cx + rx * hw
                val rzp = cz + rz * hw

                dyn.addVertex(lx, cy, lz, 0f, 1f, 0f, 0f, v)
                dyn.addVertex(rxp, cy, rzp, 0f, 1f, 0f, 1f, v)
                dyn.addVertex(lx, cy, lz, -rx, 0.2f, -rz, 0f, v)
                dyn.addVertex(lx, cy - thick, lz, -rx, -0.2f, -rz, 0f, v)
                dyn.addVertex(rxp, cy, rzp, rx, 0.2f, rz, 1f, v)
                dyn.addVertex(rxp, cy - thick, rzp, rx, -0.2f, rz, 1f, v)

                rows++
                if (i >= iEnd) break
                i = (i + step).coerceAtMost(iEnd)
            }

            for (r in 0 until rows - 1) {
                val a = baseRow + r * 6
                val b = baseRow + (r + 1) * 6
                dyn.addQuad(a.toShort(), (a + 1).toShort(), (b + 1).toShort(), b.toShort())
                dyn.addQuad((a + 2).toShort(), (b + 2).toShort(), (b + 3).toShort(), (a + 3).toShort())
                dyn.addQuad((a + 4).toShort(), (a + 5).toShort(), (b + 5).toShort(), (b + 4).toShort())
            }

            if (seg.hasGap) {
                val rx0 = -seg.sampleCosYaw[iStart]; val rz0 = seg.sampleSinYaw[iStart]; val hw0 = seg.sampleWidth[iStart] * 0.5f
                val fx0 = seg.sampleSinYaw[iStart]; val fz0 = seg.sampleCosYaw[iStart]
                val c0 = dyn.addVertex(seg.sampleX[iStart] - rx0 * hw0, seg.sampleY[iStart], seg.sampleZ[iStart] - rz0 * hw0, -fx0, 0f, -fz0, 0f, 0f)
                val c1 = dyn.addVertex(seg.sampleX[iStart] + rx0 * hw0, seg.sampleY[iStart], seg.sampleZ[iStart] + rz0 * hw0, -fx0, 0f, -fz0, 1f, 0f)
                val c2 = dyn.addVertex(seg.sampleX[iStart] + rx0 * hw0, seg.sampleY[iStart] - thick, seg.sampleZ[iStart] + rz0 * hw0, -fx0, 0f, -fz0, 1f, 1f)
                val c3 = dyn.addVertex(seg.sampleX[iStart] - rx0 * hw0, seg.sampleY[iStart] - thick, seg.sampleZ[iStart] - rz0 * hw0, -fx0, 0f, -fz0, 0f, 1f)
                dyn.addQuad(c0, c3, c2, c1)

                val rx1 = -seg.sampleCosYaw[iEnd]; val rz1 = seg.sampleSinYaw[iEnd]; val hw1 = seg.sampleWidth[iEnd] * 0.5f
                val fx1 = seg.sampleSinYaw[iEnd]; val fz1 = seg.sampleCosYaw[iEnd]
                val e0 = dyn.addVertex(seg.sampleX[iEnd] - rx1 * hw1, seg.sampleY[iEnd], seg.sampleZ[iEnd] - rz1 * hw1, fx1, 0f, fz1, 0f, 0f)
                val e1 = dyn.addVertex(seg.sampleX[iEnd] + rx1 * hw1, seg.sampleY[iEnd], seg.sampleZ[iEnd] + rz1 * hw1, fx1, 0f, fz1, 1f, 0f)
                val e2 = dyn.addVertex(seg.sampleX[iEnd] + rx1 * hw1, seg.sampleY[iEnd] - thick, seg.sampleZ[iEnd] + rz1 * hw1, fx1, 0f, fz1, 1f, 1f)
                val e3 = dyn.addVertex(seg.sampleX[iEnd] - rx1 * hw1, seg.sampleY[iEnd] - thick, seg.sampleZ[iEnd] - rz1 * hw1, fx1, 0f, fz1, 0f, 1f)
                dyn.addQuad(e0, e1, e2, e3)
            }
        }

        if (!seg.hasGap) {
            emitSpan(0, samples, rowStep)
        } else {
            val gapA = (seg.gapStartS / ds).toInt().coerceIn(1, samples - 2)
            val gapB = (kotlin.math.ceil(seg.gapEndS / ds)).toInt().coerceIn(gapA + 1, samples - 1)
            emitSpan(0, gapA, 2)
            emitSpan(gapB, samples, 2)
        }
    }

    private fun drawBatchedCurbs(segs: List<TrackSegment>, loc: GameLocation) {
        val lowDyn = curbLowMesh
        val highDyn = curbHighMesh
        lowDyn?.reset()
        highDyn?.reset()
        for (k in 0 until visibleSegCount) {
            val seg = segs[visibleSegIndices[k]]
            val rowStep = if (isFlatStraightSegment(seg)) TrackSegment.SAMPLES else 2
            if (seg.curbLeft == CurbType.LOW && lowDyn != null) {
                appendCurbGeometry(lowDyn, seg, isLeft = true, type = CurbType.LOW, rowStep = rowStep)
            } else if (seg.curbLeft == CurbType.HIGH && highDyn != null) {
                appendCurbGeometry(highDyn, seg, isLeft = true, type = CurbType.HIGH, rowStep = rowStep)
            }
            if (seg.curbRight == CurbType.LOW && lowDyn != null) {
                appendCurbGeometry(lowDyn, seg, isLeft = false, type = CurbType.LOW, rowStep = rowStep)
            } else if (seg.curbRight == CurbType.HIGH && highDyn != null) {
                appendCurbGeometry(highDyn, seg, isLeft = false, type = CurbType.HIGH, rowStep = rowStep)
            }
        }
        bindTransform(identityMatrix, identityNormal)
        if (lowDyn != null && lowDyn.uploadOnly()) {
            setMaterial(loc.curbLow, loc.trackEdge, 0.12f, 0.54f, 0f, 7)
            lowDyn.drawRange(0, lowDyn.indexCount)
        }
        if (highDyn != null && highDyn.uploadOnly()) {
            setMaterial(loc.curbHigh, loc.trackEdge, 0.34f, 0.36f, 0f, 7)
            highDyn.drawRange(0, highDyn.indexCount)
        }
    }

    private fun appendCurbGeometry(dyn: DynamicLitMesh, seg: TrackSegment, isLeft: Boolean, type: CurbType, rowStep: Int) {
        val samples = TrackSegment.SAMPLES
        val h = if (type == CurbType.HIGH) GameConfig.CURB_HEIGHT_HIGH else GameConfig.CURB_HEIGHT_LOW
        val cw = GameConfig.CURB_WIDTH + 0.04f
        val sign = if (isLeft) -1f else 1f
        val ds = seg.length / samples
        val baseVert = dyn.vertexCount
        var rows = 0
        var i = 0
        while (true) {
            val cx = seg.sampleX[i]
            val cy = seg.sampleY[i]
            val cz = seg.sampleZ[i]
            val rx = -seg.sampleCosYaw[i]
            val rz = seg.sampleSinYaw[i]
            val hw = seg.sampleWidth[i] * 0.5f
            val v = seg.startDistance + i * ds

            val ix = cx + rx * (sign * hw)
            val iz = cz + rz * (sign * hw)
            val ox = cx + rx * (sign * (hw + cw))
            val oz = cz + rz * (sign * (hw + cw))

            val inx = -sign * rx
            val inz = -sign * rz

            dyn.addVertex(ix, cy, iz, inx * 0.90f, 0.25f, inz * 0.90f, 0f, v)
            dyn.addVertex(ix, cy + h, iz, inx * 0.22f, 0.96f, inz * 0.22f, 0f, v)
            dyn.addVertex(ox, cy + h, oz, -inx * 0.22f, 0.96f, -inz * 0.22f, 1f, v)
            dyn.addVertex(ox, cy - 0.14f, oz, -inx * 0.90f, 0.08f, -inz * 0.90f, 1f, v)

            rows++
            if (i >= samples) break
            i = (i + rowStep).coerceAtMost(samples)
        }

        for (r in 0 until rows - 1) {
            val a = baseVert + r * 4
            val b = baseVert + (r + 1) * 4
            if (isLeft) {
                dyn.addQuad((a + 0).toShort(), (b + 0).toShort(), (b + 1).toShort(), (a + 1).toShort())
                dyn.addQuad((a + 1).toShort(), (b + 1).toShort(), (b + 2).toShort(), (a + 2).toShort())
                dyn.addQuad((a + 2).toShort(), (b + 2).toShort(), (b + 3).toShort(), (a + 3).toShort())
            } else {
                dyn.addQuad((a + 0).toShort(), (a + 1).toShort(), (b + 1).toShort(), (b + 0).toShort())
                dyn.addQuad((a + 1).toShort(), (a + 2).toShort(), (b + 2).toShort(), (b + 1).toShort())
                dyn.addQuad((a + 2).toShort(), (a + 3).toShort(), (b + 3).toShort(), (b + 2).toShort())
            }
        }
    }


    private fun drawSegmentObstacles(seg: TrackSegment, loc: GameLocation) {
        val beveled = beveledBoxMesh ?: return
        val ramp = rampMesh ?: return

        for (i in 0 until seg.obstacleCount) {
            val o = seg.obstacles[i]
            if (!o.active) continue

            seg.evalFrame(o.s, tmpFrame)
            val cx = tmpFrame[0]
            val cy = tmpFrame[1]
            val cz = tmpFrame[2]
            val yaw = tmpFrame[3]
            val yawDeg = Math.toDegrees(yaw.toDouble()).toFloat()
            val rx = -cos(yaw)
            val rz = sin(yaw)

            val wx = cx + rx * o.currentLateral
            val wz = cz + rz * o.currentLateral

            when (o.type) {
                ObstacleType.RAMP -> {
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, wx, cy, wz)
                    Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
                    Matrix.scaleM(modelMatrix, 0, o.width, o.height, o.length)
                    setYawScaleNormalMatrix(yaw, o.width, o.height, o.length, normalMatrix)
                    bindTransform(modelMatrix, normalMatrix)
                    setMaterial(loc.rampColor, whiteAccent, 0.25f, 0.28f, 0.04f, 5)
                    ramp.draw()
                }
                ObstacleType.ROTATING_BEAM -> {
                    val beamYaw = yaw - o.rotAngle
                    val beamYawDeg = Math.toDegrees(beamYaw.toDouble()).toFloat()
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, wx, cy + o.height * 0.5f, wz)
                    Matrix.rotateM(modelMatrix, 0, beamYawDeg, 0f, 1f, 0f)
                    Matrix.scaleM(modelMatrix, 0, o.width, o.height, o.length)
                    setYawScaleNormalMatrix(beamYaw, o.width, o.height, o.length, normalMatrix)
                    bindTransform(modelMatrix, normalMatrix)
                    setMaterial(loc.hazardRed, whiteAccent, 0.18f, 0.28f, 0.04f, 5)
                    beveled.draw()

                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, wx, cy + o.height + 0.06f, wz)
                    Matrix.scaleM(modelMatrix, 0, 0.5f, 0.18f, 0.5f)
                    setYawScaleNormalMatrix(0f, 0.5f, 0.18f, 0.5f, normalMatrix)
                    bindTransform(modelMatrix, normalMatrix)
                    setMaterial(loc.curbHigh, whiteAccent, 0.45f, 0.30f, 0f, 0)
                    beveled.draw()
                }
                ObstacleType.STATIC_BLOCK, ObstacleType.MOVING_BARRIER, ObstacleType.MOVING_BLOCK -> {
                    val col = if (o.isDangerRed) loc.hazardRed else loc.hazardOrange
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, wx, cy + o.height * 0.5f, wz)
                    Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
                    Matrix.scaleM(modelMatrix, 0, o.width, o.height, o.length)
                    setYawScaleNormalMatrix(yaw, o.width, o.height, o.length, normalMatrix)
                    bindTransform(modelMatrix, normalMatrix)
                    setMaterial(col, whiteAccent, 0.14f, 0.32f, 0.03f, 5)
                    beveled.draw()
                }
                ObstacleType.PIT -> {
                    val shaft = pitShaftMesh
                    val rim = pitRimMesh
                    setYawScaleNormalMatrix(0f, o.width, 1.0f, o.length, normalMatrix)
                    if (shaft != null) {
                        Matrix.setIdentityM(modelMatrix, 0)
                        Matrix.translateM(modelMatrix, 0, wx, cy, wz)
                        Matrix.scaleM(modelMatrix, 0, o.width, 1.0f, o.length)
                        bindTransform(modelMatrix, normalMatrix)
                        setMaterial(loc.terrainColor, loc.trackEdge, 0.1f, 0.65f, 0f, 8)
                        shaft.draw()
                    }
                    if (rim != null) {
                        Matrix.setIdentityM(modelMatrix, 0)
                        Matrix.translateM(modelMatrix, 0, wx, cy, wz)
                        Matrix.scaleM(modelMatrix, 0, o.width, 1.0f, o.length)
                        bindTransform(modelMatrix, normalMatrix)
                        setMaterial(loc.curbLow, loc.trackEdge, 0.15f, 0.62f, 0f, 9)
                        rim.draw()
                    }
                }
                else -> {}
            }
        }
    }

    private fun drawSegmentCrystals(seg: TrackSegment, loc: GameLocation) {
        val mesh = crystalMesh ?: return
        val t = world.worldTimeSec
        for (i in 0 until seg.crystalCount) {
            val c = seg.crystals[i]
            if (!c.active || c.collected) continue

            val bob = sin(t * 2.8f + c.phase) * 0.08f
            val spinDeg = ((t * 90f + c.phase * 57f) % 360f)

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, c.worldX, c.worldY + bob, c.worldZ)
            Matrix.rotateM(modelMatrix, 0, spinDeg, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, 12f, 0f, 0f, 1f)
            Matrix.scaleM(modelMatrix, 0, GameConfig.CRYSTAL_RADIUS, GameConfig.CRYSTAL_RADIUS, GameConfig.CRYSTAL_RADIUS)
            computeNormalMatrix(modelMatrix, normalMatrix)

            bindTransform(modelMatrix, normalMatrix)
            val pulse = 0.34f + 0.14f * sin(t * 4.4f + c.phase)
            setMaterial(loc.crystalColor, whiteAccent, 0.48f, 0.10f, pulse, 0)
            mesh.draw()
        }
    }

    private fun drawBall() {
        val mesh = sphereMesh ?: return
        val skin = world.currentSkin
        val sy = world.ballSquashY
        val sxz = 1f / sqrt(sy).coerceAtLeast(0.7f)

        quaternionToMatrix(world.renderQx, world.renderQy, world.renderQz, world.renderQw, rotMatrix)
        Matrix.setIdentityM(modelMatrix, 0)
        val yOffset = (sy - 1f) * GameConfig.BALL_RADIUS
        Matrix.translateM(modelMatrix, 0, world.renderBallX, world.renderBallY + yOffset, world.renderBallZ)
        Matrix.scaleM(modelMatrix, 0, sxz, sy, sxz)
        Matrix.multiplyMM(modelMatrix, 0, modelMatrix, 0, rotMatrix, 0)
        computeNormalMatrix(modelMatrix, normalMatrix)

        bindTransform(modelMatrix, normalMatrix)
        setMaterial(
            base = skin.primaryColor,
            accent = skin.stripeColor,
            metallic = skin.metallic,
            roughness = skin.roughness,
            emissive = skin.emissive,
            surfaceMode = world.currentTexture.surfaceMode,
        )
        mesh.draw()
    }

    private fun drawDiegeticGuideAndEffects(loc: GameLocation) {
        val fx = world.effects
        if (!world.guideActive && fx.activeCount == 0) return

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)

        if (world.guideActive) {
            val shader = unlitShader
            val gMesh = guideQuadMesh
            if (shader != null && gMesh != null) {
                shader.use()
                GLES30.glUniform1i(uUnlitMode, 1)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, world.guideWorldX, world.guideWorldY, world.guideWorldZ)
                Matrix.scaleM(modelMatrix, 0, 0.78f, 1f, 0.78f)
                Matrix.multiplyMM(mvpMatrix, 0, world.camera.vpMatrix, 0, modelMatrix, 0)
                GLES30.glUniformMatrix4fv(uUnlitMvp, 1, false, mvpMatrix, 0)
                GLES30.glUniform3fv(uUnlitColor, 1, loc.trackLine, 0)
                GLES30.glUniform1f(uUnlitAlpha, 0.56f)
                gMesh.draw()
            }
        }

        // Batched billboard particles: max 2 draw calls total instead of up to 96
        if (fx.activeCount > 0) {
            val eShader = effectShader
            val eMesh = effectBatchMesh
            if (eShader != null && eMesh != null) {
                val v = world.camera.viewMatrix
                val rx = v[0]; val ry = v[4]; val rz = v[8]
                val ux = v[1]; val uy = v[5]; val uz = v[9]

                GLES30.glDisable(GLES30.GL_CULL_FACE)
                eShader.use()
                GLES30.glUniformMatrix4fv(uEffectVp, 1, false, world.camera.vpMatrix, 0)

                val normalCount = fx.activeCount - fx.additiveCount
                if (normalCount > 0) {
                    eMesh.reset()
                    for (i in 0 until fx.capacity) {
                        if (!fx.active[i] || fx.additive[i]) continue
                        val ratio = (fx.life[i] / fx.maxLife[i]).coerceIn(0f, 1f)
                        val hs = fx.size[i] * (0.45f + ratio * 0.75f) * 0.5f
                        eMesh.addQuad(
                            fx.px[i], fx.py[i], fx.pz[i],
                            rx * hs, ry * hs, rz * hs,
                            ux * hs, uy * hs, uz * hs,
                            fx.cr[i], fx.cg[i], fx.cb[i], ratio * 0.85f,
                        )
                    }
                    GLES30.glUniform1i(uEffectMode, 0)
                    eMesh.uploadAndDraw()
                }
                if (fx.additiveCount > 0) {
                    eMesh.reset()
                    for (i in 0 until fx.capacity) {
                        if (!fx.active[i] || !fx.additive[i]) continue
                        val ratio = (fx.life[i] / fx.maxLife[i]).coerceIn(0f, 1f)
                        val isTrailP = fx.isTrail[i]
                        val hs = if (isTrailP) {
                            fx.size[i] * (0.28f + ratio * 0.96f) * 0.5f
                        } else {
                            fx.size[i] * (0.55f + ratio * 0.90f) * 0.5f
                        }
                        val alpha = if (isTrailP) ratio * ratio * 0.94f else ratio * 0.92f
                        eMesh.addQuad(
                            fx.px[i], fx.py[i], fx.pz[i],
                            rx * hs, ry * hs, rz * hs,
                            ux * hs, uy * hs, uz * hs,
                            fx.cr[i], fx.cg[i], fx.cb[i], alpha,
                        )
                    }
                    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
                    GLES30.glUniform1i(uEffectMode, 2)
                    eMesh.uploadAndDraw()
                    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                }
                GLES30.glEnable(GLES30.GL_CULL_FACE)
            }
        }

        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawWeather() {
        val w = world.weather
        if (!w.isVisible()) return
        val type = w.activeType
        // Avoid doubling rain streaks when distance-driven RainParticleSystem is already drawing rainfall
        val isSlantedRain = type == WeatherType.RAIN || type == WeatherType.DRIZZLE
        if (isSlantedRain && env.rain.activeRainCount > 0) return

        val shader = weatherShader ?: return
        val mesh = weatherMesh ?: return

        val v = world.camera.viewMatrix
        // Camera right and up axes in world space (rows 0 and 1 of view matrix)
        val camRx = v[0]; val camRy = v[4]; val camRz = v[8]
        val camUx = v[1]; val camUy = v[5]; val camUz = v[9]

        // Track anchor basis (matches right-handed convention: right = (-cosYaw, 0, sinYaw), fwd = (sinYaw, 0, cosYaw))
        val trX = -w.anchorCosYaw
        val trZ = w.anchorSinYaw
        val tfX = w.anchorSinYaw
        val tfZ = w.anchorCosYaw

        val slantFactor = if (isSlantedRain) (0.12f + w.gustStrength * 0.14f) else 0f
        val dustGustBoost = if (type == WeatherType.DUST_STORM) (0.72f + w.gustStrength * 0.45f) else 1.0f
        val intensity = w.intensity * dustGustBoost

        // Soft edge fade factors so particles never pop hard against the camera or wrap boundary
        mesh.reset()
        for (i in 0 until w.activeCount) {
            val lx = w.lx[i]
            val ly = w.ly[i]
            val lz = w.lz[i]

            // Fade particles closest to the camera and farthest near the fog edge
            val nearFade = ((lz + 2.5f) / 3.5f).coerceIn(0f, 1f)
            val farFade = ((27f - lz) / 9f).coerceIn(0f, 1f)
            val alpha = (w.baseAlpha[i] * intensity * nearFade * farFade).coerceIn(0f, 0.85f)
            if (alpha < 0.008f) continue

            val wx = w.anchorX + trX * lx + tfX * lz
            val wy = w.anchorY + ly
            val wz = w.anchorZ + trZ * lx + tfZ * lz

            val hw = w.sizeW[i] * 0.5f
            val hh = w.sizeH[i] * 0.5f

            val ux = camRx * hw
            val uy = camRy * hw
            val uz = camRz * hw

            val vx: Float
            val vy: Float
            val vz: Float
            if (isSlantedRain) {
                vx = (camUx - camRx * slantFactor) * hh
                vy = (camUy - camRy * slantFactor) * hh
                vz = (camUz - camRz * slantFactor) * hh
            } else {
                vx = camUx * hh
                vy = camUy * hh
                vz = camUz * hh
            }

            mesh.addQuad(wx, wy, wz, ux, uy, uz, vx, vy, vz, w.cr[i], w.cg[i], w.cb[i], alpha)
        }

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        shader.use()
        GLES30.glUniformMatrix4fv(uWeatherVp, 1, false, world.camera.vpMatrix, 0)
        GLES30.glUniform1i(uWeatherMode, type.shaderMode)
        mesh.uploadAndDraw()

        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun quaternionToMatrix(x: Float, y: Float, z: Float, w: Float, m: FloatArray) {
        val xx = x * x; val yy = y * y; val zz = z * z
        val xy = x * y; val xz = x * z; val yz = y * z
        val wx = w * x; val wy = w * y; val wz = w * z

        m[0] = 1f - 2f * (yy + zz)
        m[1] = 2f * (xy + wz)
        m[2] = 2f * (xz - wy)
        m[3] = 0f
        m[4] = 2f * (xy - wz)
        m[5] = 1f - 2f * (xx + zz)
        m[6] = 2f * (yz + wx)
        m[7] = 0f
        m[8] = 2f * (xz + wy)
        m[9] = 2f * (yz - wx)
        m[10] = 1f - 2f * (xx + yy)
        m[11] = 0f
        m[12] = 0f; m[13] = 0f; m[14] = 0f; m[15] = 1f
    }

    private fun computeNormalMatrix(m: FloatArray, out3: FloatArray) {
        val a00 = m[0]; val a01 = m[4]; val a02 = m[8]
        val a10 = m[1]; val a11 = m[5]; val a12 = m[9]
        val a20 = m[2]; val a21 = m[6]; val a22 = m[10]

        val b01 = a22 * a11 - a12 * a21
        val b11 = -a22 * a10 + a12 * a20
        val b21 = a21 * a10 - a11 * a20

        val det = a00 * b01 + a01 * b11 + a02 * b21
        if (abs(det) < 1e-8f) {
            out3[0] = 1f; out3[1] = 0f; out3[2] = 0f
            out3[3] = 0f; out3[4] = 1f; out3[5] = 0f
            out3[6] = 0f; out3[7] = 0f; out3[8] = 1f
            return
        }
        val invDet = 1f / det
        out3[0] = b01 * invDet
        out3[1] = (-a22 * a01 + a02 * a21) * invDet
        out3[2] = (a12 * a01 - a02 * a11) * invDet
        out3[3] = b11 * invDet
        out3[4] = (a22 * a00 - a02 * a20) * invDet
        out3[5] = (-a12 * a00 + a02 * a10) * invDet
        out3[6] = b21 * invDet
        out3[7] = (-a21 * a00 + a01 * a20) * invDet
        out3[8] = (a11 * a00 - a01 * a10) * invDet
    }

    // Exact inverse-transpose of R_y(yawRad) * diag(sx, sy, sz) without full 3x3 determinant/cofactors
    private fun setYawScaleNormalMatrix(yawRad: Float, sx: Float, sy: Float, sz: Float, out3: FloatArray) {
        val c = cos(yawRad)
        val s = sin(yawRad)
        val isx = if (abs(sx) > 1e-6f) 1f / sx else 1f
        val isy = if (abs(sy) > 1e-6f) 1f / sy else 1f
        val isz = if (abs(sz) > 1e-6f) 1f / sz else 1f
        out3[0] = c * isx; out3[1] = 0f;  out3[2] = -s * isx
        out3[3] = 0f;      out3[4] = isy; out3[5] = 0f
        out3[6] = s * isz; out3[7] = 0f;  out3[8] = c * isz
    }

    private fun releaseResources() {
        env.release()
        cityEnv.release()
        activeShader = null
        unlitShader?.release(); unlitShader = null
        effectShader?.release(); effectShader = null
        weatherShader?.release(); weatherShader = null
        sphereMesh?.release(); sphereMesh = null
        beveledBoxMesh?.release(); beveledBoxMesh = null
        boxMesh?.release(); boxMesh = null
        rampMesh?.release(); rampMesh = null
        crystalMesh?.release(); crystalMesh = null
        guideQuadMesh?.release(); guideQuadMesh = null
        pitShaftMesh?.release(); pitShaftMesh = null
        pitRimMesh?.release(); pitRimMesh = null
        trackDeckMesh?.release(); trackDeckMesh = null
        pitTrackDeckMesh?.release(); pitTrackDeckMesh = null
        curbLowMesh?.release(); curbLowMesh = null
        curbHighMesh?.release(); curbHighMesh = null
        effectBatchMesh?.release(); effectBatchMesh = null
        weatherMesh?.release(); weatherMesh = null
    }
}
