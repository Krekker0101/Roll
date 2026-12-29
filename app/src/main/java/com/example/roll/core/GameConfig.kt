package com.example.roll.core

object GameConfig {
    // Fixed timestep physics (1/60s)
    const val FIXED_DT = 1.0f / 60.0f
    const val MAX_FRAME_DT = 0.05f
    const val MAX_PHYSICS_STEPS_PER_FRAME = 4

    // Ball physics constants (tuned for crisp, faster, progressively thrilling pace)
    const val BALL_RADIUS = 0.38f
    const val MAX_FORWARD_SPEED = 11.4f
    const val MAX_BOOST_SPEED = 18.6f // progressive high-score speed cap
    const val ACCEL_HOLD = 6.2f
    const val DECEL_COAST = 3.2f
    const val ROLLING_RESISTANCE = 0.22f
    const val MAX_LATERAL_SPEED = 4.9f
    const val LATERAL_ACCEL = 15.5f
    const val LATERAL_DAMPING = 5.8f
    const val LATERAL_TARGET_GAIN = 28.0f
    const val GRAVITY = 9.81f
    const val CURB_BOUNCE_RESTITUTION = 0.42f
    const val CURB_SPEED_PENALTY = 0.86f

    // Track geometry dimensions (from ТЗ section 5.2)
    const val ROAD_WIDTH_STANDARD = 4.4f
    const val ROAD_WIDTH_NARROW = 3.1f
    const val ROAD_WIDTH_VERY_NARROW = 2.4f
    const val ROAD_THICKNESS = 0.36f
    const val CURB_WIDTH = 0.24f
    const val CURB_HEIGHT_LOW = 0.24f
    const val CURB_HEIGHT_HIGH = 0.56f
    const val SEGMENT_LENGTH_MIN = 20.0f
    const val SEGMENT_LENGTH_MAX = 26.0f
    const val TRACK_DESPAWN_BEHIND = 20.0f
    const val MAX_ACTIVE_SEGMENTS = 14

    // Camera settings (tuned for spacious open city boulevard + readable skyline)
    const val CAMERA_HEIGHT = 4.4f
    const val CAMERA_DISTANCE = 8.0f
    const val CAMERA_LOOK_AHEAD = 8.2f
    const val CAMERA_FOV_BASE = 60.0f
    const val CAMERA_FOV_SPEED_ADD = 6.5f
    const val CAMERA_SMOOTH_POS = 7.5f
    const val CAMERA_SMOOTH_LOOK = 9.5f
    const val CAMERA_SMOOTH_YAW = 4.5f

    // Validation & Reachability
    const val REACTION_TIME_SEC = 1.5f
    const val MIN_SAFE_CORRIDOR_FACTOR = 2.75f // * BALL_RADIUS
    const val DEFAULT_SEED = 20261227L

    // Color palette floats (RGB 0..1)
    val COLOR_WHITE = floatArrayOf(0.957f, 0.961f, 0.969f)       // #F4F5F7
    val COLOR_LIGHT_GRAY = floatArrayOf(0.851f, 0.867f, 0.886f)  // #D9DDE2
    val COLOR_MEDIUM_GRAY = floatArrayOf(0.573f, 0.604f, 0.643f) // #929AA4
    val COLOR_GRAPHITE = floatArrayOf(0.204f, 0.231f, 0.267f)    // #343B44
    val COLOR_TURQUOISE = floatArrayOf(0.255f, 0.808f, 0.816f)   // #41CED0
    val COLOR_BLUE = floatArrayOf(0.404f, 0.722f, 0.933f)        // #67B8EE
    val COLOR_ORANGE = floatArrayOf(0.949f, 0.549f, 0.294f)      // #F28C4B
    val COLOR_RED = floatArrayOf(0.910f, 0.357f, 0.333f)         // #E85B55

    // Crystal
    const val CRYSTAL_RADIUS = 0.30f
    const val CRYSTAL_COLLECT_RADIUS = 0.66f
    const val CRYSTAL_HOVER_Y = 0.62f

    // Fall & Game Over thresholds
    const val FALL_DEATH_DROP_Y = -8.5f
    const val HIT_FREEZE_DELAY_SEC = 0.65f
}
