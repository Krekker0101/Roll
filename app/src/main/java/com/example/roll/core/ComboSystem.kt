package com.example.roll.core

import com.example.roll.world.ObstacleType
import kotlin.math.roundToInt

enum class NearMissTier(val basePoints: Int, val label: String) {
    TIGHT(25, "DODGE"),
    RAZOR(50, "RAZOR"),
    INSANE(85, "INSANE");

    companion object {
        fun fromClearance(clearanceMeters: Float): NearMissTier = when {
            clearanceMeters < 0.20f -> INSANE
            clearanceMeters < 0.44f -> RAZOR
            else -> TIGHT
        }
    }
}

/**
 * Progressive visual energy & color tiers for the rolling sphere's combo-reactive particle trail.
 */
enum class ComboTrailTier(
    val level: Int,
    val primaryColor: FloatArray,
    val secondaryColor: FloatArray,
    val intensityBoost: Float,
    val intervalScale: Float,
) {
    NONE(
        level = 0,
        primaryColor = floatArrayOf(0.80f, 0.84f, 0.88f),
        secondaryColor = floatArrayOf(0.55f, 0.62f, 0.70f),
        intensityBoost = 1.00f,
        intervalScale = 1.00f,
    ),
    TURQUOISE(
        level = 1,
        primaryColor = floatArrayOf(0.255f, 0.808f, 0.816f), // #41CED0
        secondaryColor = floatArrayOf(0.58f, 0.96f, 0.98f),
        intensityBoost = 1.15f,
        intervalScale = 0.84f,
    ),
    BLUE(
        level = 2,
        primaryColor = floatArrayOf(0.404f, 0.722f, 0.933f), // #67B8EE
        secondaryColor = floatArrayOf(0.28f, 0.90f, 1.00f),
        intensityBoost = 1.32f,
        intervalScale = 0.68f,
    ),
    ORANGE(
        level = 3,
        primaryColor = floatArrayOf(0.949f, 0.549f, 0.294f), // #F28C4B
        secondaryColor = floatArrayOf(1.00f, 0.82f, 0.28f),
        intensityBoost = 1.48f,
        intervalScale = 0.54f,
    ),
    OVERDRIVE(
        level = 4,
        primaryColor = floatArrayOf(0.96f, 0.32f, 0.28f),    // Vivid Crimson
        secondaryColor = floatArrayOf(1.00f, 0.88f, 0.42f),  // Hot Gold
        intensityBoost = 1.65f,
        intervalScale = 0.44f,
    );

    companion object {
        fun fromCombo(comboCount: Int, multiplier: Float): ComboTrailTier = when {
            comboCount <= 0 -> NONE
            multiplier >= ComboSystem.MAX_MULTIPLIER -> OVERDRIVE
            multiplier >= 3.5f -> ORANGE
            multiplier >= 2.0f -> BLUE
            else -> TURQUOISE
        }
    }
}

/**
 * Immutable snapshot of a single floating score popup delivered to Compose UI.
 */
data class FloatingScorePopup(
    val id: Int,
    val points: Int,
    val tier: NearMissTier,
    val multiplier: Float,
    val comboCount: Int,
    val screenX: Float, // 0..1 normalized horizontal screen position
    val screenY: Float, // 0..1 normalized vertical screen position
    val progress: Float, // 0 (just spawned) -> 1 (expired)
)

/**
 * Dynamic combo multiplier & pooled floating score popup system for tight urban obstacle dodges.
 * Runs exclusively on the game simulation thread with zero per-frame allocations in steady state.
 */
class ComboSystem(val maxPopups: Int = 8) {
    var comboCount: Int = 0
        private set
    var maxComboCount: Int = 0
        private set
    var multiplier: Float = 1.0f
        private set
    var comboTimer: Float = 0f
        private set
    var totalBonusPoints: Int = 0
        private set
    var lastAwardedPoints: Int = 0
        private set
    var lastTier: NearMissTier = NearMissTier.TIGHT
        private set
    var lastPopupVersion: Int = 0
        private set

    val timerNormalized: Float
        get() = if (comboCount <= 0) 0f else (comboTimer / COMBO_WINDOW_SEC).coerceIn(0f, 1f)

    val trailTier: ComboTrailTier
        get() = ComboTrailTier.fromCombo(comboCount, multiplier)

    // Pre-allocated popup pool (no allocations on spawn or tick)
    private val popActive = BooleanArray(maxPopups)
    private val popId = IntArray(maxPopups)
    private val popPoints = IntArray(maxPopups)
    private val popTier = Array(maxPopups) { NearMissTier.TIGHT }
    private val popMult = FloatArray(maxPopups)
    private val popCombo = IntArray(maxPopups)
    private val popScreenX = FloatArray(maxPopups)
    private val popScreenY = FloatArray(maxPopups)
    private val popAge = FloatArray(maxPopups)
    private val popDuration = FloatArray(maxPopups)

    private var nextPopupId = 1
    private var cursor = 0
    var activePopupCount: Int = 0
        private set

    fun reset() {
        comboCount = 0
        maxComboCount = 0
        multiplier = 1.0f
        comboTimer = 0f
        totalBonusPoints = 0
        lastAwardedPoints = 0
        lastTier = NearMissTier.TIGHT
        activePopupCount = 0
        for (i in 0 until maxPopups) {
            popActive[i] = false
            popAge[i] = 0f
        }
    }

    /**
     * Breaks the active combo streak immediately (e.g., on hazard impact or fall) while letting
     * existing floating popups finish fading naturally.
     */
    fun breakCombo() {
        comboCount = 0
        multiplier = 1.0f
        comboTimer = 0f
    }

    /**
     * Registers a successful tight dodge and returns the multiplied bonus points awarded.
     */
    fun registerNearMiss(
        clearanceMeters: Float,
        obstacleType: ObstacleType,
        screenX: Float,
        screenY: Float,
    ): Int {
        val tier = NearMissTier.fromClearance(clearanceMeters)
        comboCount++
        if (comboCount > maxComboCount) maxComboCount = comboCount
        multiplier = multiplierForCombo(comboCount)
        comboTimer = COMBO_WINDOW_SEC

        val typeBonus = when (obstacleType) {
            ObstacleType.ROTATING_BEAM -> 20
            ObstacleType.MOVING_BARRIER, ObstacleType.MOVING_BLOCK -> 10
            else -> 0
        }
        val awarded = ((tier.basePoints + typeBonus) * multiplier).roundToInt().coerceAtLeast(10)
        totalBonusPoints += awarded
        lastAwardedPoints = awarded
        lastTier = tier
        lastPopupVersion++

        val clampedX = screenX.coerceIn(0.18f, 0.82f)
        val clampedY = screenY.coerceIn(0.24f, 0.68f)
        spawnPopup(
            points = awarded,
            tier = tier,
            mult = multiplier,
            combo = comboCount,
            x = clampedX,
            y = clampedY,
        )
        return awarded
    }

    private fun spawnPopup(
        points: Int,
        tier: NearMissTier,
        mult: Float,
        combo: Int,
        x: Float,
        y: Float,
    ) {
        val idx = cursor
        cursor = (cursor + 1) % maxPopups
        if (!popActive[idx]) activePopupCount++
        popActive[idx] = true
        popId[idx] = nextPopupId++
        popPoints[idx] = points
        popTier[idx] = tier
        popMult[idx] = mult
        popCombo[idx] = combo
        // Slight vertical stagger if another popup is very fresh so rapid double-dodges never overlap
        val staggerY = (idx % 3) * 0.032f
        popScreenX[idx] = x
        popScreenY[idx] = (y - staggerY).coerceIn(0.22f, 0.68f)
        popAge[idx] = 0f
        popDuration[idx] = when (tier) {
            NearMissTier.INSANE -> 1.15f
            NearMissTier.RAZOR -> 1.02f
            NearMissTier.TIGHT -> 0.90f
        }
    }

    /**
     * Advances combo window and popup lifetimes. Returns true when UI state changed visibly.
     */
    fun update(dt: Float): Boolean {
        var changed = false
        if (comboCount > 0) {
            comboTimer -= dt
            if (comboTimer <= 0f) {
                comboTimer = 0f
                comboCount = 0
                multiplier = 1.0f
            }
            changed = true
        }
        if (activePopupCount > 0) {
            var alive = 0
            for (i in 0 until maxPopups) {
                if (!popActive[i]) continue
                popAge[i] += dt
                if (popAge[i] >= popDuration[i]) {
                    popActive[i] = false
                } else {
                    alive++
                }
            }
            activePopupCount = alive
            changed = true
        }
        return changed
    }

    /**
     * Builds an immutable snapshot list only when active popups exist (emptyList() otherwise).
     */
    fun snapshotPopups(): List<FloatingScorePopup> {
        if (activePopupCount == 0) return emptyList()
        val out = ArrayList<FloatingScorePopup>(activePopupCount)
        for (i in 0 until maxPopups) {
            if (!popActive[i]) continue
            val dur = popDuration[i].coerceAtLeast(0.1f)
            out.add(
                FloatingScorePopup(
                    id = popId[i],
                    points = popPoints[i],
                    tier = popTier[i],
                    multiplier = popMult[i],
                    comboCount = popCombo[i],
                    screenX = popScreenX[i],
                    screenY = popScreenY[i],
                    progress = (popAge[i] / dur).coerceIn(0f, 1f),
                )
            )
        }
        return out
    }

    companion object {
        const val COMBO_WINDOW_SEC = 3.6f
        const val MAX_MULTIPLIER = 5.0f

        fun multiplierForCombo(count: Int): Float {
            if (count <= 1) return 1.0f
            return (1.0f + (count - 1) * 0.5f).coerceAtMost(MAX_MULTIPLIER)
        }
    }
}
