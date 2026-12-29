package com.example.roll.world

enum class SegmentType {
    STRAIGHT,
    NARROW,
    CURVED,
    OBSTACLE,
    PIT,
    GAP,
    MOVING,
    REWARD,
    CHALLENGE,
    RECOVERY,
}

enum class CurbType {
    NONE,
    LOW,
    HIGH,
}

enum class ObstacleType {
    NONE,
    STATIC_BLOCK,
    MOVING_BARRIER,
    MOVING_BLOCK,
    ROTATING_BEAM,
    RAMP,
    PIT,
}

class ObstacleData {
    var active = false
    var type = ObstacleType.NONE
    var s = 0f               // longitudinal distance along segment (meters)
    var baseLateral = 0f     // center offset relative to segment centerline
    var currentLateral = 0f  // animated offset
    var width = 1.2f         // X size (local to track)
    var height = 0.9f        // Y size
    var length = 0.8f        // Z size
    var moveRange = 0f       // +/- oscillation distance
    var moveSpeed = 0f       // rad/s
    var phase = 0f
    var rotAngle = 0f        // rad (for rotating beam)
    var rotSpeed = 0f        // rad/s
    var isDangerRed = false  // true = #E85B55, false = #F28C4B
    var hitTriggered = false

    fun reset() {
        active = false
        type = ObstacleType.NONE
        s = 0f
        baseLateral = 0f
        currentLateral = 0f
        width = 1.2f
        height = 0.9f
        length = 0.8f
        moveRange = 0f
        moveSpeed = 0f
        phase = 0f
        rotAngle = 0f
        rotSpeed = 0f
        isDangerRed = false
        hitTriggered = false
    }

    fun update(timeSec: Float) {
        if (!active) return
        when (type) {
            ObstacleType.MOVING_BARRIER, ObstacleType.MOVING_BLOCK -> {
                currentLateral = baseLateral + kotlin.math.sin(timeSec * moveSpeed + phase) * moveRange
            }
            ObstacleType.ROTATING_BEAM -> {
                currentLateral = baseLateral
                rotAngle = timeSec * rotSpeed + phase
            }
            else -> {
                currentLateral = baseLateral
            }
        }
    }
}

class CrystalData {
    var active = false
    var collected = false
    var s = 0f
    var lateral = 0f
    var heightOffset = 0f
    var phase = 0f
    var worldX = 0f
    var worldY = 0f
    var worldZ = 0f

    fun reset() {
        active = false
        collected = false
        s = 0f
        lateral = 0f
        heightOffset = 0f
        phase = 0f
        worldX = 0f
        worldY = 0f
        worldZ = 0f
    }
}
