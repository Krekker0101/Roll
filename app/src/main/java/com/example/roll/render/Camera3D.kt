package com.example.roll.render

import android.opengl.Matrix
import com.example.roll.core.GameConfig
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

class Camera3D {
    val viewMatrix = FloatArray(16)
    val projectionMatrix = FloatArray(16)
    val vpMatrix = FloatArray(16)

    var posX = 0f
    var posY = GameConfig.CAMERA_HEIGHT
    var posZ = -GameConfig.CAMERA_DISTANCE

    private var lookX = 0f
    private var lookY = 0.6f
    private var lookZ = 6f
    private var currentYaw = 0f
    private var currentRoll = 0f
    private var currentFov = GameConfig.CAMERA_FOV_BASE

    private var shakeIntensity = 0f
    private var shakeTime = 0f
    private var aspectRatio = 0.5f

    private var initialized = false

    fun setAspect(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        aspectRatio = width.toFloat() / height.toFloat()
        updateProjection()
    }

    private fun updateProjection() {
        Matrix.perspectiveM(projectionMatrix, 0, currentFov, aspectRatio, 0.5f, 185f)
    }

    fun snapTo(ballX: Float, ballY: Float, ballZ: Float, yaw: Float) {
        val sinY = sin(yaw)
        val cosY = cos(yaw)
        currentYaw = yaw
        currentRoll = 0f
        posX = ballX - sinY * GameConfig.CAMERA_DISTANCE
        posY = ballY + GameConfig.CAMERA_HEIGHT
        posZ = ballZ - cosY * GameConfig.CAMERA_DISTANCE
        lookX = ballX + sinY * GameConfig.CAMERA_LOOK_AHEAD
        lookY = ballY + 0.45f
        lookZ = ballZ + cosY * GameConfig.CAMERA_LOOK_AHEAD
        currentFov = GameConfig.CAMERA_FOV_BASE
        shakeIntensity = 0f
        initialized = true
        updateProjection()
        updateView()
    }

    fun addShake(amount: Float) {
        if (amount > shakeIntensity) {
            shakeIntensity = amount.coerceAtMost(0.30f)
        }
    }

    fun updateFollow(
        dt: Float,
        ballX: Float,
        ballY: Float,
        ballZ: Float,
        targetYaw: Float,
        speedRatio: Float,
        lateralVelocity: Float,
        isFalling: Boolean,
        menuMode: Boolean,
        timeSec: Float,
    ) {
        if (!initialized) {
            snapTo(ballX, ballY, ballZ, targetYaw)
            return
        }

        val yawAlpha = 1f - exp(-GameConfig.CAMERA_SMOOTH_YAW * dt)
        val yawRate = targetYaw - currentYaw
        currentYaw += yawRate * yawAlpha
        val sinY = sin(currentYaw)
        val cosY = cos(currentYaw)

        // Realistic physical banking / Dutch roll into lateral steers & curves!
        val desiredRoll = if (menuMode) {
            sin(timeSec * 0.42f) * 0.022f
        } else {
            (-lateralVelocity * 0.0155f + yawRate * 0.14f).coerceIn(-0.072f, 0.072f)
        }
        currentRoll += (desiredRoll - currentRoll) * (1f - exp(-7.2f * dt))

        val dist = if (menuMode) 6.8f else GameConfig.CAMERA_DISTANCE + speedRatio * 1.1f
        val height = if (menuMode) 3.1f else GameConfig.CAMERA_HEIGHT + speedRatio * 0.26f
        val sideOffset = if (menuMode) sin(timeSec * 0.40f) * 1.15f else 0f

        val targetPosX = ballX - sinY * dist + cosY * sideOffset
        val targetPosY = (if (isFalling) ballY.coerceAtLeast(-2.5f) else ballY) + height
        val targetPosZ = ballZ - cosY * dist - sinY * sideOffset

        val lookAhead = if (menuMode) 5.2f else GameConfig.CAMERA_LOOK_AHEAD + speedRatio * 2.0f
        val targetLookX = ballX + sinY * lookAhead
        val targetLookY = (if (isFalling) ballY * 0.65f else ballY) + if (menuMode) 0.72f else 0.56f
        val targetLookZ = ballZ + cosY * lookAhead

        val posAlpha = 1f - exp(-GameConfig.CAMERA_SMOOTH_POS * dt)
        val lookAlpha = 1f - exp(-GameConfig.CAMERA_SMOOTH_LOOK * dt)

        posX += (targetPosX - posX) * posAlpha
        posY += (targetPosY - posY) * posAlpha
        posZ += (targetPosZ - posZ) * posAlpha

        lookX += (targetLookX - lookX) * lookAlpha
        lookY += (targetLookY - lookY) * lookAlpha
        lookZ += (targetLookZ - lookZ) * lookAlpha

        val desiredFov = GameConfig.CAMERA_FOV_BASE + (if (menuMode) -5f else speedRatio * GameConfig.CAMERA_FOV_SPEED_ADD)
        if (kotlin.math.abs(desiredFov - currentFov) > 0.05f) {
            currentFov += (desiredFov - currentFov) * (1f - exp(-5.0f * dt))
            updateProjection()
        }

        shakeTime += dt
        if (shakeIntensity > 0.001f) {
            shakeIntensity *= exp(-9.0f * dt)
        } else {
            shakeIntensity = 0f
        }

        updateView()
    }

    private fun updateView() {
        val sx = if (shakeIntensity > 0f) sin(shakeTime * 57f) * shakeIntensity else 0f
        val sy = if (shakeIntensity > 0f) cos(shakeTime * 71f) * shakeIntensity * 0.7f else 0f
        // Up vector tilted subtly along screenRight = (-cos(yaw), 0, sin(yaw))
        val upX = -sin(currentRoll) * cos(currentYaw)
        val upY = cos(currentRoll)
        val upZ = sin(currentRoll) * sin(currentYaw)
        Matrix.setLookAtM(
            viewMatrix, 0,
            posX + sx, posY + sy, posZ,
            lookX, lookY, lookZ,
            upX, upY, upZ,
        )
        Matrix.multiplyMM(vpMatrix, 0, projectionMatrix, 0, viewMatrix, 0)
    }
}
