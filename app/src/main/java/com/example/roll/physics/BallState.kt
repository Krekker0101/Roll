package com.example.roll.physics

import com.example.roll.core.GameConfig
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class BallState {
    // Current physics state (track-relative + world-derived)
    var distance = 6f
    var lateral = 0f
    var heightOffset = 0f
    var forwardSpeed = 0f
    var lateralVelocity = 0f
    var verticalVelocity = 0f
    var targetLateral = 0f
    var pendingSteerDelta = 0f

    // World coordinates derived from segment frame
    var worldX = 0f
    var worldY = GameConfig.BALL_RADIUS
    var worldZ = 0f
    var trackYaw = 0f

    // Previous state for fixed-step render interpolation
    var prevWorldX = 0f
    var prevWorldY = GameConfig.BALL_RADIUS
    var prevWorldZ = 0f
    var prevDistance = 6f
    var prevLateral = 0f
    var prevQx = 0f
    var prevQy = 0f
    var prevQz = 0f
    var prevQw = 1f

    // Physical rolling orientation quaternion
    var qx = 0f
    var qy = 0f
    var qz = 0f
    var qw = 1f

    // Status flags
    var isGrounded = true
    var isFalling = false
    var isOnRamp = false
    var fallTimer = 0f
    var curbHitCooldown = 0f

    // Pre-allocated temp array for frame eval
    val tmpFrame = FloatArray(4)

    fun reset(startDistance: Float = 6f) {
        distance = startDistance
        prevDistance = startDistance
        lateral = 0f
        prevLateral = 0f
        heightOffset = 0f
        forwardSpeed = 0f
        lateralVelocity = 0f
        verticalVelocity = 0f
        targetLateral = 0f
        pendingSteerDelta = 0f
        worldX = 0f
        worldY = GameConfig.BALL_RADIUS
        worldZ = 0f
        prevWorldX = 0f
        prevWorldY = GameConfig.BALL_RADIUS
        prevWorldZ = 0f
        trackYaw = 0f
        qx = 0f; qy = 0f; qz = 0f; qw = 1f
        prevQx = 0f; prevQy = 0f; prevQz = 0f; prevQw = 1f
        isGrounded = true
        isFalling = false
        isOnRamp = false
        fallTimer = 0f
        curbHitCooldown = 0f
    }

    fun snapshotPrevious() {
        prevWorldX = worldX
        prevWorldY = worldY
        prevWorldZ = worldZ
        prevDistance = distance
        prevLateral = lateral
        prevQx = qx
        prevQy = qy
        prevQz = qz
        prevQw = qw
    }

    /**
     * Left-multiplies the ball's orientation quaternion by an incremental axis-angle rotation
     * representing physical rolling without slip: angle = traveledDistance / ballRadius.
     */
    fun applyRollRotation(axisX: Float, axisY: Float, axisZ: Float, angleRad: Float) {
        if (angleRad < 1e-6f) return
        val half = angleRad * 0.5f
        val s = sin(half)
        val c = cos(half)
        val rx = axisX * s
        val ry = axisY * s
        val rz = axisZ * s
        val rw = c

        // qNext = r * q
        val nx = rw * qx + rx * qw + ry * qz - rz * qy
        val ny = rw * qy - rx * qz + ry * qw + rz * qx
        val nz = rw * qz + rx * qy - ry * qx + rz * qw
        val nw = rw * qw - rx * qx - ry * qy - rz * qz

        val invLen = 1f / sqrt(nx * nx + ny * ny + nz * nz + nw * nw).coerceAtLeast(1e-6f)
        qx = nx * invLen
        qy = ny * invLen
        qz = nz * invLen
        qw = nw * invLen
    }
}
