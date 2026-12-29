package com.example.roll.core

import com.example.roll.input.InputState
import com.example.roll.physics.BallPhysics
import com.example.roll.physics.BallState
import com.example.roll.physics.CollisionResult
import com.example.roll.physics.CollisionSystem
import com.example.roll.physics.PhysicsStepEvents
import com.example.roll.render.Camera3D
import com.example.roll.render.EffectsSystem
import com.example.roll.render.WeatherSystem
import com.example.roll.systems.AudioManager
import com.example.roll.systems.HapticSignal
import com.example.roll.systems.SaveManager
import com.example.roll.weather.WeatherManager
import com.example.roll.world.TrackGenerator
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

enum class HapticEvent {
    CRYSTAL,
    CURB,
    JUMP,
    LAND,
    CRASH,
}

data class FinishedRunEvent(
    val locationId: String,
    val distanceMeters: Int,
    val crystalsEarned: Int,
    val ballId: String,
    val deathReason: String,
    val maxCombo: Int = 0,
    val comboBonusPoints: Int = 0,
)

/**
 * Core game simulation coordinator executing exclusively on the GL thread.
 * Uses a fixed 1/60s accumulator loop with state interpolation, realistic squash/banking hooks,
 * and zero per-frame allocation.
 */
class GameWorld(
    val inputState: InputState,
    private val saveManager: SaveManager,
    private val audioManager: AudioManager,
    private val onHaptic: (HapticEvent) -> Unit = {},
    private val onHapticSignal: (HapticSignal) -> Unit = {},
    private val onRollingHaptics: (speedRatio: Float, lateralRatio: Float, grounded: Boolean, falling: Boolean, wetness: Float) -> Unit = { _, _, _, _, _ -> },
    private val onRunFinished: (FinishedRunEvent) -> Unit = {},
    private val onDailyRunCompleted: (SaveManager.DailySaveResult) -> Unit = {},
    private val onSnapshot: (UiSnapshot) -> Unit,
) {
    val ball = BallState()
    val track = TrackGenerator(GameConfig.DEFAULT_SEED)
    val camera = Camera3D()
    val effects = EffectsSystem(maxParticles = 128)
    val weather = WeatherSystem(maxParticles = 140)
    val weatherManager = WeatherManager()
    val combo = ComboSystem()

    private val physics = BallPhysics()
    private val collisions = CollisionSystem()
    private val stepEvents = PhysicsStepEvents()
    private val collisionResult = CollisionResult()

    @Volatile
    var gameState: GameState = GameState.MAIN_MENU
        private set

    @Volatile
    var qualityProfile: QualityProfile = saveManager.qualityProfile

    @Volatile
    var currentSkin: BallSkin = BallSkin.byId(saveManager.selectedBallId)

    @Volatile
    var currentTexture: BallTexture = BallTexture.byId(saveManager.selectedTextureId)

    @Volatile
    var currentTrail: BallTrail = BallTrail.byId(saveManager.selectedTrailId)

    @Volatile
    var currentLocation: GameLocation = GameLocation.fromId(saveManager.selectedLocationId)

    @Volatile
    var weatherEnabled: Boolean = saveManager.weatherEnabled

    private var normalLocation: GameLocation = currentLocation

    @Volatile
    var pendingDailyChallenge: DailyChallenge? = null

    @Volatile
    var activeDailyChallenge: DailyChallenge? = null
        private set

    private val activeModifiers: Set<TrackModifier>
        get() = activeDailyChallenge?.modifierSet ?: emptySet()

    private val activeScoreMultiplier: Float
        get() = activeDailyChallenge?.scoreMultiplier ?: 1.0f

    private val activeCrystalMultiplier: Int
        get() = activeDailyChallenge?.crystalMultiplier ?: 1

    var accumulator = 0f
    var worldTimeSec = 0f
    private var menuTimeSec = 0f
    private var stateTimer = 0f
    private var uiEmitTimer = 0f
    private var lastEmittedDist = -1
    private var lastEmittedCrystals = -1
    private var lastEmittedSpeed = -1f
    private var lastEmittedComboCount = 0
    private var lastEmittedComboTimer = 0f
    private var lastEmittedPopupVersion = 0
    private var puddleSplashCooldown = 0f

    var runStartDistance = 6f
    var runDistanceMeters = 0
    var runCrystals = 0
    var bestScore = saveManager.bestScore
    var locationBestScore = saveManager.getBestScoreForLocation(currentLocation.id)
    @Volatile
    var totalCrystals = saveManager.totalCrystals
    var scorePoints = saveManager.scorePoints
    var isNewRecord = false
    var isNewLocationRecord = false
    var passedRecordThisRun = false
    var passedLocationRecordThisRun = false
    var dailyTargetReachedThisRun = false
    var dailyBonusAwardedPoints = 0
    var dailyBonusAwardedCrystals = 0
    var showGestureHint = true
    var deathReason = ""
    private var lastSlabIndex = -1

    private var pendingCommand: WorldCommand? = null
    private var interpolationAlpha = 0f

    // Interpolated render transforms
    var renderBallX = 0f
    var renderBallY = GameConfig.BALL_RADIUS
    var renderBallZ = 0f
    var renderQx = 0f
    var renderQy = 0f
    var renderQz = 0f
    var renderQw = 1f

    // Subtle physical suspension compression on landing/curb bump
    var ballSquashY = 1.0f
    private var ballSquashVel = 0f

    // Diegetic target ring ground position for realistic visual steering feedback
    var guideWorldX = 0f
    var guideWorldY = 0.02f
    var guideWorldZ = 0f
    var guideActive = false
    private val tmpGuideFrame = FloatArray(4)

    enum class WorldCommand {
        START_GAME,
        START_DAILY_CHALLENGE,
        PAUSE,
        RESUME,
        RESTART,
        GO_HOME,
    }

    init {
        resetWorldForMenu()
    }

    fun requestCommand(cmd: WorldCommand) {
        pendingCommand = cmd
    }

    fun refreshFromSave() {
        bestScore = saveManager.bestScore
        totalCrystals = saveManager.totalCrystals
        scorePoints = saveManager.scorePoints
        currentSkin = BallSkin.byId(saveManager.selectedBallId)
        currentTexture = BallTexture.byId(saveManager.selectedTextureId)
        currentTrail = BallTrail.byId(saveManager.selectedTrailId)
        currentLocation = GameLocation.fromId(saveManager.selectedLocationId)
        locationBestScore = saveManager.getBestScoreForLocation(currentLocation.id)
        qualityProfile = saveManager.qualityProfile
        weatherEnabled = saveManager.weatherEnabled
        emitSnapshot()
    }

    fun setLocation(loc: GameLocation) {
        normalLocation = loc
        if (activeDailyChallenge == null) {
            currentLocation = loc
            locationBestScore = saveManager.getBestScoreForLocation(loc.id)
        }
        emitSnapshot()
    }

    fun startDailyChallenge(challenge: DailyChallenge) {
        pendingDailyChallenge = challenge
        requestCommand(WorldCommand.START_DAILY_CHALLENGE)
    }

    private fun processPendingCommand() {
        val cmd = pendingCommand ?: return
        pendingCommand = null
        when (cmd) {
            WorldCommand.START_GAME -> {
                activeDailyChallenge = null
                currentLocation = normalLocation
                startNewRun(daily = null)
            }
            WorldCommand.START_DAILY_CHALLENGE -> {
                val daily = pendingDailyChallenge ?: DailyChallenge.today()
                activeDailyChallenge = daily
                currentLocation = daily.location
                startNewRun(daily = daily)
            }
            WorldCommand.RESTART -> {
                val existingDaily = activeDailyChallenge
                if (existingDaily != null) {
                    currentLocation = existingDaily.location
                    startNewRun(daily = existingDaily)
                } else {
                    currentLocation = normalLocation
                    startNewRun(daily = null)
                }
            }
            WorldCommand.PAUSE -> {
                if (gameState == GameState.PLAYING || gameState == GameState.READY) {
                    gameState = GameState.PAUSED
                    accumulator = 0f
                    inputState.reset()
                    audioManager.updateRollVelocity(0f, 0f, 0f, false, false, false, currentLocation.trackWetness, currentLocation.trackRoughness)
                    audioManager.playUiClick()
                    emitSnapshot()
                }
            }
            WorldCommand.RESUME -> {
                if (gameState == GameState.PAUSED) {
                    accumulator = 0f
                    inputState.reset()
                    gameState = if (runDistanceMeters == 0 && ball.forwardSpeed < 0.05f) {
                        GameState.READY
                    } else {
                        GameState.PLAYING
                    }
                    audioManager.playUiClick()
                    emitSnapshot()
                }
            }
            WorldCommand.GO_HOME -> {
                activeDailyChallenge = null
                currentLocation = normalLocation
                locationBestScore = saveManager.getBestScoreForLocation(currentLocation.id)
                resetWorldForMenu()
                emitSnapshot()
            }
        }
    }

    private fun resetWorldForMenu() {
        gameState = GameState.MAIN_MENU
        accumulator = 0f
        stateTimer = 0f
        runCrystals = 0
        runDistanceMeters = 0
        isNewRecord = false
        isNewLocationRecord = false
        passedRecordThisRun = false
        passedLocationRecordThisRun = false
        dailyTargetReachedThisRun = false
        dailyBonusAwardedPoints = 0
        dailyBonusAwardedCrystals = 0
        deathReason = ""
        ballSquashY = 1.0f
        ballSquashVel = 0f
        guideActive = false
        inputState.reset()
        effects.clear()
        combo.reset()
        track.reset(GameConfig.DEFAULT_SEED, qualityProfile.drawDistance, emptySet())
        ball.reset(startDistance = 6f)
        physics.syncWorldImmediate(ball, track)
        updateRenderInterpolation(1f)
        camera.snapTo(ball.worldX, ball.worldY, ball.worldZ, ball.trackYaw)
        lastSlabIndex = (ball.distance / 4.0f).toInt()
        weatherManager.reset(currentLocation)
        audioManager.updateRollVelocity(0f, 0f, 0f, false, false, false, currentLocation.trackWetness, currentLocation.trackRoughness)
    }

    private fun startNewRun(daily: DailyChallenge?) {
        accumulator = 0f
        stateTimer = 0f
        runCrystals = 0
        runDistanceMeters = 0
        bestScore = saveManager.bestScore
        locationBestScore = saveManager.getBestScoreForLocation(currentLocation.id)
        isNewRecord = false
        isNewLocationRecord = false
        passedRecordThisRun = false
        passedLocationRecordThisRun = false
        dailyTargetReachedThisRun = false
        dailyBonusAwardedPoints = 0
        dailyBonusAwardedCrystals = 0
        deathReason = ""
        showGestureHint = true
        ballSquashY = 1.0f
        ballSquashVel = 0f
        inputState.reset()
        effects.clear()
        combo.reset()

        val seed = daily?.seed ?: (System.nanoTime() xor 0x5A3C9E17L)
        val mods = daily?.modifierSet ?: emptySet()
        track.reset(seed, qualityProfile.drawDistance, mods)
        ball.reset(startDistance = 6f)
        runStartDistance = ball.distance
        physics.syncWorldImmediate(ball, track)
        updateRenderInterpolation(1f)
        camera.snapTo(ball.worldX, ball.worldY, ball.worldZ, ball.trackYaw)
        gameState = GameState.READY
        lastSlabIndex = (ball.distance / 4.0f).toInt()
        weatherManager.reset(currentLocation)
        audioManager.updateRollVelocity(0f, 0f, 0f, false, false, false, currentLocation.trackWetness, currentLocation.trackRoughness)
        emitSnapshot()
    }

    fun update(rawDt: Float) {
        processPendingCommand()

        val dt = rawDt.coerceIn(0f, GameConfig.MAX_FRAME_DT)
        if (gameState == GameState.PAUSED) {
            return
        }

        worldTimeSec += dt
        stateTimer += dt

        val fixedDt = GameConfig.FIXED_DT
        accumulator = (accumulator + dt).coerceAtMost(fixedDt * GameConfig.MAX_PHYSICS_STEPS_PER_FRAME)
        var steps = 0

        while (accumulator >= fixedDt && steps < GameConfig.MAX_PHYSICS_STEPS_PER_FRAME) {
            stepSimulation(fixedDt)
            accumulator -= fixedDt
            steps++
        }

        // Update spring-damped ball squash/stretch
        val springForce = (1.0f - ballSquashY) * 190f - ballSquashVel * 16f
        ballSquashVel += springForce * dt
        ballSquashY = (ballSquashY + ballSquashVel * dt).coerceIn(0.84f, 1.14f)

        interpolationAlpha = (accumulator / fixedDt).coerceIn(0f, 1f)
        updateRenderInterpolation(interpolationAlpha)
        updateSteeringGuide()

        val speedRatio = (ball.forwardSpeed / GameConfig.MAX_FORWARD_SPEED).coerceIn(0f, 1.3f)
        camera.updateFollow(
            dt = dt,
            ballX = renderBallX,
            ballY = renderBallY,
            ballZ = renderBallZ,
            targetYaw = ball.trackYaw,
            speedRatio = speedRatio.coerceAtMost(1f),
            lateralVelocity = if (gameState == GameState.PLAYING) ball.lateralVelocity else 0f,
            isFalling = gameState == GameState.FALLING || ball.isFalling,
            menuMode = gameState == GameState.MAIN_MENU,
            timeSec = worldTimeSec,
        )

        val trailActiveInPlay = gameState == GameState.PLAYING && ball.isGrounded && !ball.isFalling
        val trailActiveInMenu = gameState == GameState.MAIN_MENU && currentTrail.isAdditive && ball.isGrounded && !ball.isFalling
        if (trailActiveInPlay || trailActiveInMenu) {
            val qScale = when (qualityProfile) {
                QualityProfile.HIGH -> 1.0f
                QualityProfile.MEDIUM -> 0.75f
                QualityProfile.LOW -> 0.50f
            }
            effects.emitSpeedTrail(
                dt = dt,
                x = renderBallX,
                y = renderBallY,
                z = renderBallZ,
                speedRatio = speedRatio.coerceAtMost(1f),
                trail = currentTrail,
                trackYaw = ball.trackYaw,
                comboTier = if (trailActiveInPlay) combo.trailTier else ComboTrailTier.NONE,
                qualityScale = qScale,
            )
        }
        effects.update(dt)
        val traveledMeters = if (gameState == GameState.MAIN_MENU) {
            0f
        } else {
            (ball.distance - runStartDistance).coerceAtLeast(0f)
        }
        weatherManager.update(
            traveledDistanceMeters = traveledMeters,
            dtSec = dt,
            location = currentLocation,
            weatherEffectsEnabled = weatherEnabled,
            isPaused = false,
        )
        weather.update(
            dt = dt,
            location = currentLocation,
            quality = qualityProfile,
            enabled = weatherEnabled,
            ballX = renderBallX,
            ballY = renderBallY,
            ballZ = renderBallZ,
            trackYaw = ball.trackYaw,
            forwardSpeed = if (gameState == GameState.GAME_OVER) 0f else ball.forwardSpeed,
        )

        val lateralRatio = (kotlin.math.abs(ball.lateralVelocity) / GameConfig.MAX_LATERAL_SPEED).coerceIn(0f, 1.2f)
        val effWetness = maxOf(currentLocation.trackWetness, weatherManager.state.roadWetness)
        val isPlayingNow = gameState == GameState.PLAYING
        val isFallingNow = gameState == GameState.FALLING || ball.isFalling
        audioManager.updateRollVelocity(
            speedRatio = speedRatio.coerceAtMost(1.1f),
            lateralRatio = if (isPlayingNow) lateralRatio else 0f,
            realSpeed = ball.forwardSpeed,
            grounded = ball.isGrounded,
            falling = isFallingNow,
            playing = isPlayingNow,
            wetness = effWetness,
            roughness = weatherManager.state.surfaceRoughness,
        )
        if (isPlayingNow) {
            onRollingHaptics(speedRatio, lateralRatio, ball.isGrounded, isFallingNow, effWetness)
            if (puddleSplashCooldown > 0f) puddleSplashCooldown -= dt
            val wetReady = effWetness >= 0.45f && ball.isGrounded && !isFallingNow && ball.forwardSpeed > 6.5f
            if (wetReady && puddleSplashCooldown <= 0f) {
                audioManager.playPuddleSplash(speedRatio)
                puddleSplashCooldown = (0.48f + (1f - effWetness) * 0.45f + (kotlin.math.sin(worldTimeSec * 13.7f) * 0.14f))
                    .coerceIn(0.32f, 1.05f)
            }
        }

        if (gameState == GameState.PLAYING || gameState == GameState.FALLING) {
            combo.update(dt)
        }

        uiEmitTimer += dt
        if (uiEmitTimer >= 0.10f) {
            uiEmitTimer = 0f
            if (gameState == GameState.PLAYING || gameState == GameState.FALLING) {
                val speedNorm = (ball.forwardSpeed / GameConfig.MAX_BOOST_SPEED).coerceIn(0f, 1f)
                val comboChanged = combo.comboCount != lastEmittedComboCount ||
                    combo.lastPopupVersion != lastEmittedPopupVersion ||
                    abs(combo.timerNormalized - lastEmittedComboTimer) >= 0.06f
                if (runDistanceMeters != lastEmittedDist ||
                    runCrystals != lastEmittedCrystals ||
                    abs(speedNorm - lastEmittedSpeed) >= 0.06f ||
                    comboChanged
                ) {
                    emitSnapshot()
                }
            }
        }
    }

    private fun updateSteeringGuide() {
        if (gameState != GameState.PLAYING || ball.isFalling || !ball.isGrounded) {
            guideActive = false
            return
        }
        val seg = track.findSegmentAtDistance(ball.distance + 1.15f)
        if (seg == null) {
            guideActive = false
            return
        }
        val s = (ball.distance + 1.15f - seg.startDistance).coerceIn(0f, seg.length)
        if (seg.isInsideGap(s)) {
            guideActive = false
            return
        }
        seg.evalFrame(s, tmpGuideFrame)
        val yaw = tmpGuideFrame[3]
        val rightX = -kotlin.math.cos(yaw)
        val rightZ = kotlin.math.sin(yaw)
        val leadLat = ball.lateral + (ball.targetLateral - ball.lateral) * 0.65f
        guideWorldX = tmpGuideFrame[0] + rightX * leadLat
        guideWorldY = tmpGuideFrame[1] + 0.025f
        guideWorldZ = tmpGuideFrame[2] + rightZ * leadLat
        guideActive = true
    }

    private fun stepSimulation(dt: Float) {
        track.updateDynamicObjects(worldTimeSec)

        val pScale = when (qualityProfile) {
            QualityProfile.HIGH -> 1.0f
            QualityProfile.MEDIUM -> 0.65f
            QualityProfile.LOW -> 0.35f
        }

        when (gameState) {
            GameState.MAIN_MENU -> {
                menuTimeSec += dt
                val demoSteer = sin(menuTimeSec * 0.62f) * 0.007f
                physics.step(ball, track, dt, isHolding = true, steerDeltaNormalized = demoSteer, stepEvents)
                ball.forwardSpeed = ball.forwardSpeed.coerceAtMost(4.2f)
                track.ensureAhead(ball.distance, qualityProfile.drawDistance)
                track.recycleBehind(ball.distance)
                if (ball.distance > 34f && ball.isFalling) {
                    resetWorldForMenu()
                }
            }

            GameState.READY -> {
                val touchDown = inputState.consumeTouchDown()
                if (touchDown || inputState.isHolding) {
                    gameState = GameState.PLAYING
                    showGestureHint = false
                    audioManager.playBoost()
                    onHapticSignal(HapticSignal.Boost)
                    onHaptic(HapticEvent.JUMP)
                    emitSnapshot()
                } else {
                    inputState.consumeSteerDelta()
                    inputState.consumeSwipeImpulse()
                }
            }

            GameState.PLAYING -> {
                if (inputState.consumeTouchDown()) {
                    audioManager.playBoost()
                    onHapticSignal(HapticSignal.Boost)
                }
                val isHolding = inputState.isHolding
                val steerDelta = inputState.consumeSteerDelta()
                val swipeImpulse = inputState.consumeSwipeImpulse()
                if (showGestureHint && runDistanceMeters >= 12) {
                    showGestureHint = false
                    emitSnapshot()
                }

                physics.step(
                    ball = ball,
                    track = track,
                    dt = dt,
                    isHolding = isHolding,
                    steerDeltaNormalized = steerDelta,
                    events = stepEvents,
                    modifiers = activeModifiers,
                    worldTimeSec = worldTimeSec,
                    weatherGripMultiplier = weatherManager.state.gripMultiplier,
                    weatherCoastMultiplier = weatherManager.state.coastMultiplier,
                    swipeImpulseNormalized = swipeImpulse,
                )
                track.ensureAhead(ball.distance, qualityProfile.drawDistance)
                track.recycleBehind(ball.distance)

                val slabIndex = (ball.distance / 4.0f).toInt()
                if (slabIndex != lastSlabIndex) {
                    lastSlabIndex = slabIndex
                    if (ball.isGrounded && !ball.isFalling && ball.forwardSpeed > 1.2f) {
                        val seamRatio = (ball.forwardSpeed / GameConfig.MAX_FORWARD_SPEED).coerceIn(0f, 1f)
                        val effWet = maxOf(currentLocation.trackWetness, weatherManager.state.roadWetness)
                        audioManager.triggerSlabSeam(seamRatio)
                        onHapticSignal(HapticSignal.Seam(speedRatio = seamRatio, wetness = effWet))
                    }
                }

                if (stepEvents.hitCurb) {
                    val curbSide = (-stepEvents.curbNormalX).coerceIn(-1f, 1f)
                    audioManager.playCurb(stepEvents.curbImpactSpeed, side = curbSide)
                    val shake = (0.045f + (stepEvents.curbImpactSpeed / 6f) * 0.08f).coerceAtMost(0.13f)
                    camera.addShake(shake)
                    ballSquashVel = -(1.0f + (stepEvents.curbImpactSpeed / 6f) * 1.1f)
                    onHapticSignal(HapticSignal.Curb(stepEvents.curbImpactSpeed))
                    onHaptic(HapticEvent.CURB)
                    effects.emitCurbSpark(ball.worldX, ball.worldY - 0.1f, ball.worldZ, stepEvents.curbNormalX, pScale)
                }
                if (stepEvents.launchedRamp) {
                    audioManager.playJump()
                    ballSquashVel = 1.6f
                    onHapticSignal(HapticSignal.Launch)
                    onHaptic(HapticEvent.JUMP)
                }
                if (stepEvents.landed) {
                    audioManager.playLanding(stepEvents.landingSpeed)
                    val landRatio = (stepEvents.landingSpeed / 9f).coerceIn(0.25f, 1f)
                    ballSquashVel = -(1.4f + landRatio * 1.8f)
                    camera.addShake(0.035f + landRatio * 0.08f)
                    onHapticSignal(HapticSignal.Landing(stepEvents.landingSpeed))
                    onHaptic(HapticEvent.LAND)
                }
                if (stepEvents.startedFalling) {
                    combo.breakCombo()
                    gameState = GameState.FALLING
                    stateTimer = 0f
                    val isSewer = stepEvents.fellInPit && currentLocation.pitStyle == PitStyle.SEWER
                    if (isSewer) {
                        deathReason = "FELL IN SEWER"
                        audioManager.playSewerFall()
                    } else {
                        deathReason = if (stepEvents.fellInPit) "FELL IN PIT" else "FELL OFF TRACK"
                        audioManager.playFall()
                    }
                    onHapticSignal(HapticSignal.Fall(isSewer = isSewer))
                    onHaptic(HapticEvent.CRASH)
                    emitSnapshot()
                    return
                }

                val dist = (ball.distance - runStartDistance).toInt().coerceAtLeast(0)
                if (dist > runDistanceMeters) {
                    runDistanceMeters = dist
                    val crossedGlobal = bestScore > 0 && runDistanceMeters > bestScore && !passedRecordThisRun
                    val crossedLocation = locationBestScore > 0 && runDistanceMeters > locationBestScore && !passedLocationRecordThisRun
                    if (crossedGlobal) {
                        passedRecordThisRun = true
                        isNewRecord = true
                    }
                    if (crossedLocation) {
                        passedLocationRecordThisRun = true
                        isNewLocationRecord = true
                    }
                    val daily = activeDailyChallenge
                    val crossedDailyGoal = daily != null &&
                        !dailyTargetReachedThisRun &&
                        runDistanceMeters >= daily.targetDistanceMeters
                    if (crossedDailyGoal) {
                        dailyTargetReachedThisRun = true
                    }
                    if (crossedGlobal || crossedLocation || crossedDailyGoal) {
                        audioManager.playNewRecord()
                        onHapticSignal(HapticSignal.Record)
                        emitSnapshot()
                    }
                }

                collisions.checkCollisions(ball, track, collisionResult)
                if (collisionResult.collectedCrystals > 0) {
                    runCrystals += collisionResult.collectedCrystals
                    audioManager.playCrystal()
                    onHapticSignal(HapticSignal.Crystal(audioManager.currentCrystalStreak))
                    onHaptic(HapticEvent.CRYSTAL)
                    effects.emitCrystalBurst(
                        collisionResult.lastCrystalX,
                        collisionResult.lastCrystalY,
                        collisionResult.lastCrystalZ,
                        pScale,
                    )
                    emitSnapshot()
                }

                if (collisionResult.nearMiss) {
                    val yaw = ball.trackYaw
                    val rightX = -kotlin.math.cos(yaw)
                    val rightZ = kotlin.math.sin(yaw)
                    val wx = renderBallX + rightX * collisionResult.nearMissSide * 0.52f
                    val wy = renderBallY + 0.68f
                    val wz = renderBallZ + rightZ * collisionResult.nearMissSide * 0.52f
                    val m = camera.vpMatrix
                    val cx = m[0] * wx + m[4] * wy + m[8] * wz + m[12]
                    val cy = m[1] * wx + m[5] * wy + m[9] * wz + m[13]
                    val cw = m[3] * wx + m[7] * wy + m[11] * wz + m[15]
                    val sx = if (cw > 0.01f) ((cx / cw) * 0.5f + 0.5f) else 0.5f
                    val sy = if (cw > 0.01f) (0.5f - (cy / cw) * 0.5f) else 0.44f
                    val prevTier = combo.trailTier
                    combo.registerNearMiss(
                        clearanceMeters = collisionResult.nearMissClearance,
                        obstacleType = collisionResult.nearMissType,
                        screenX = sx,
                        screenY = sy,
                    )
                    val nextTier = combo.trailTier
                    if (nextTier.level > prevTier.level) {
                        effects.emitComboTierBurst(
                            x = renderBallX,
                            y = renderBallY,
                            z = renderBallZ,
                            trackYaw = ball.trackYaw,
                            tier = nextTier,
                            countScale = pScale,
                        )
                        audioManager.playComboTierUpgrade(nextTier.level)
                        onHapticSignal(HapticSignal.ComboTierUp(nextTier.level))
                    }
                    audioManager.playNearMiss(
                        comboTier = combo.comboCount,
                        tightnessLevel = combo.lastTier.ordinal,
                        side = collisionResult.nearMissSide,
                    )
                    onHapticSignal(HapticSignal.NearMiss(combo.lastTier.ordinal))
                    when (combo.lastTier) {
                        NearMissTier.INSANE -> camera.addShake(0.045f)
                        NearMissTier.RAZOR -> camera.addShake(0.024f)
                        NearMissTier.TIGHT -> Unit
                    }
                    emitSnapshot()
                }

                if (collisionResult.hitHazard) {
                    combo.breakCombo()
                    deathReason = if (collisionResult.hitRotatingBeam) "BEAM IMPACT" else "OBSTACLE HIT"
                    audioManager.playCrash(
                        rotatingBeam = collisionResult.hitRotatingBeam,
                        impactSpeed = collisionResult.hitImpactSpeed,
                        isBarrier = collisionResult.hitBarrier,
                        side = collisionResult.hitSide,
                    )
                    camera.addShake(0.28f)
                    onHapticSignal(
                        HapticSignal.Crash(
                            rotatingBeam = collisionResult.hitRotatingBeam,
                            impactSpeed = collisionResult.hitImpactSpeed,
                        )
                    )
                    onHaptic(HapticEvent.CRASH)
                    effects.emitCrashBurst(ball.worldX, ball.worldY, ball.worldZ, pScale)
                    triggerGameOver()
                }
            }

            GameState.FALLING -> {
                physics.step(ball, track, dt, isHolding = false, steerDeltaNormalized = 0f, stepEvents)
                if (ball.heightOffset < GameConfig.FALL_DEATH_DROP_Y || stateTimer > 1.35f) {
                    triggerGameOver()
                }
            }

            GameState.PAUSED, GameState.GAME_OVER -> {}
        }
    }

    private fun triggerGameOver() {
        if (gameState == GameState.GAME_OVER) return
        gameState = GameState.GAME_OVER
        inputState.reset()
        audioManager.updateRollVelocity(0f, 0f, 0f, false, false, false, currentLocation.trackWetness, currentLocation.trackRoughness)

        val locId = currentLocation.id
        val daily = activeDailyChallenge
        val comboBonus = combo.totalBonusPoints
        val crystalsAwarded: Int
        if (daily != null) {
            val dailyResult = saveManager.recordDailyRun(daily, runDistanceMeters, runCrystals, bonusPoints = comboBonus)
            bestScore = dailyResult.locationSave.globalBest
            locationBestScore = dailyResult.locationSave.locationBest
            if (dailyResult.locationSave.isNewGlobalBest || passedRecordThisRun) isNewRecord = true
            if (dailyResult.locationSave.isNewLocationBest || passedLocationRecordThisRun) isNewLocationRecord = true
            dailyBonusAwardedPoints = dailyResult.bonusPoints
            dailyBonusAwardedCrystals = dailyResult.bonusCrystals
            crystalsAwarded = dailyResult.totalCrystalsAwarded
            if (dailyResult.completedNow || runDistanceMeters >= daily.targetDistanceMeters) {
                dailyTargetReachedThisRun = true
            }
            onDailyRunCompleted(dailyResult)
        } else {
            val saved = saveManager.saveRunResult(locId, runDistanceMeters, runCrystals, bonusPoints = comboBonus)
            bestScore = saved.globalBest
            locationBestScore = saved.locationBest
            if (saved.isNewGlobalBest || passedRecordThisRun) isNewRecord = true
            if (saved.isNewLocationBest || passedLocationRecordThisRun) isNewLocationRecord = true
            dailyBonusAwardedPoints = 0
            dailyBonusAwardedCrystals = 0
            crystalsAwarded = runCrystals
        }
        totalCrystals = saveManager.totalCrystals
        scorePoints = saveManager.scorePoints
        onRunFinished(
            FinishedRunEvent(
                locationId = locId,
                distanceMeters = runDistanceMeters,
                crystalsEarned = crystalsAwarded,
                ballId = currentSkin.id,
                deathReason = deathReason,
                maxCombo = combo.maxComboCount,
                comboBonusPoints = comboBonus,
            )
        )
        emitSnapshot()
    }

    private fun updateRenderInterpolation(alpha: Float) {
        renderBallX = ball.prevWorldX + (ball.worldX - ball.prevWorldX) * alpha
        renderBallY = ball.prevWorldY + (ball.worldY - ball.prevWorldY) * alpha
        renderBallZ = ball.prevWorldZ + (ball.worldZ - ball.prevWorldZ) * alpha

        val dot = ball.prevQx * ball.qx + ball.prevQy * ball.qy + ball.prevQz * ball.qz + ball.prevQw * ball.qw
        val sign = if (dot < 0f) -1f else 1f
        val qx = ball.prevQx + (ball.qx * sign - ball.prevQx) * alpha
        val qy = ball.prevQy + (ball.qy * sign - ball.prevQy) * alpha
        val qz = ball.prevQz + (ball.qz * sign - ball.prevQz) * alpha
        val qw = ball.prevQw + (ball.qw * sign - ball.prevQw) * alpha
        val len = kotlin.math.sqrt(qx * qx + qy * qy + qz * qz + qw * qw).coerceAtLeast(1e-6f)
        renderQx = qx / len
        renderQy = qy / len
        renderQz = qz / len
        renderQw = qw / len
    }

    fun emitSnapshot() {
        val daily = activeDailyChallenge
        val effectiveScore = if (daily != null) {
            (runDistanceMeters * activeScoreMultiplier).roundToInt()
        } else {
            runDistanceMeters
        }
        val speedNorm = (ball.forwardSpeed / GameConfig.MAX_BOOST_SPEED).coerceIn(0f, 1f)
        val comboTimerNorm = combo.timerNormalized
        lastEmittedDist = runDistanceMeters
        lastEmittedCrystals = runCrystals
        lastEmittedSpeed = speedNorm
        lastEmittedComboCount = combo.comboCount
        lastEmittedComboTimer = comboTimerNorm
        lastEmittedPopupVersion = combo.lastPopupVersion
        onSnapshot(
            UiSnapshot(
                gameState = gameState,
                distanceMeters = runDistanceMeters,
                speedNormalized = speedNorm,
                runCrystals = runCrystals,
                totalCrystals = totalCrystals,
                scorePoints = scorePoints,
                bestScore = bestScore,
                locationBestScore = locationBestScore,
                isNewRecord = isNewRecord,
                isNewLocationRecord = isNewLocationRecord,
                currentLocationId = currentLocation.id,
                showGestureHint = showGestureHint && gameState == GameState.PLAYING,
                deathReason = deathReason,
                weatherEnabled = weatherEnabled,
                isDailyChallenge = daily != null,
                scoreMultiplier = activeScoreMultiplier,
                crystalMultiplier = activeCrystalMultiplier,
                effectiveScore = effectiveScore,
                dailyTargetMeters = daily?.targetDistanceMeters ?: 0,
                dailyTargetReached = dailyTargetReachedThisRun,
                dailyBonusAwardedPoints = dailyBonusAwardedPoints,
                dailyBonusAwardedCrystals = dailyBonusAwardedCrystals,
                comboCount = combo.comboCount,
                maxComboCount = combo.maxComboCount,
                comboMultiplier = combo.multiplier,
                comboTimerNormalized = comboTimerNorm,
                comboBonusPoints = combo.totalBonusPoints,
                scorePopups = combo.snapshotPopups(),
            )
        )
    }
}
