package com.example.roll.world

import com.example.roll.core.GameConfig
import com.example.roll.core.TrackModifier
import kotlin.random.Random

/**
 * Difficulty curve directly matching ТЗ section 7.4:
 *   0–60 m    : Straight tutorial
 *  60–150 m   : Simple curbs & gentle rewards
 * 150–300 m   : Narrow road
 * 300–500 m   : Curved sections
 * 500–800 m   : Moving obstacles
 * 800–1200 m  : Combinations & gaps
 * 1200+ m     : High challenge with periodic recovery breathers
 */
class DifficultyManager {
    private var hardStreak = 0
    private var lastType = SegmentType.STRAIGHT
    var activeModifiers: Set<TrackModifier> = emptySet()
        private set

    fun reset(modifiers: Set<TrackModifier> = emptySet()) {
        hardStreak = 0
        lastType = SegmentType.STRAIGHT
        activeModifiers = modifiers
    }

    fun speedCapForDistance(distance: Float): Float {
        // Starts crisp at 11.4 m/s and ramps noticeably faster as score/distance climbs
        val t = ((distance - 40f) / 860f).coerceIn(0f, 1f)
        val eased = t * (1.28f - 0.28f * t)
        val base = GameConfig.MAX_FORWARD_SPEED + (GameConfig.MAX_BOOST_SPEED - GameConfig.MAX_FORWARD_SPEED) * eased
        return if (activeModifiers.contains(TrackModifier.HYPER_PACE)) base * 1.22f else base
    }

    fun obstacleSpeedScale(distance: Float): Float {
        val base = 1.0f + ((distance - 180f) / 1100f).coerceIn(0f, 0.90f)
        return if (activeModifiers.contains(TrackModifier.HAZARD_SURGE)) base * 1.20f else base
    }

    fun pickNextSegmentType(distance: Float, rng: Random): SegmentType {
        val effectiveDist = if (activeModifiers.contains(TrackModifier.HAZARD_SURGE)) distance + 280f else distance
        if (hardStreak >= 3) {
            hardStreak = 0
            lastType = SegmentType.RECOVERY
            return SegmentType.RECOVERY
        }

        val chosen = when {
            effectiveDist < 48f -> {
                if (rng.nextFloat() < 0.55f) SegmentType.STRAIGHT else SegmentType.REWARD
            }
            effectiveDist < 130f -> {
                val r = rng.nextFloat()
                when {
                    r < 0.30f -> SegmentType.PIT
                    r < 0.60f -> SegmentType.OBSTACLE
                    r < 0.80f -> SegmentType.REWARD
                    else -> SegmentType.STRAIGHT
                }
            }
            effectiveDist < 280f -> {
                val r = rng.nextFloat()
                when {
                    r < 0.28f -> SegmentType.PIT
                    r < 0.50f -> SegmentType.NARROW
                    r < 0.76f -> SegmentType.OBSTACLE
                    else -> SegmentType.REWARD
                }
            }
            effectiveDist < 520f -> {
                val r = rng.nextFloat()
                when {
                    r < 0.26f -> SegmentType.PIT
                    r < 0.48f -> SegmentType.CURVED
                    r < 0.66f -> SegmentType.NARROW
                    r < 0.82f -> SegmentType.OBSTACLE
                    r < 0.92f -> SegmentType.GAP
                    else -> SegmentType.REWARD
                }
            }
            effectiveDist < 850f -> {
                val r = rng.nextFloat()
                when {
                    r < 0.24f -> SegmentType.PIT
                    r < 0.44f -> SegmentType.MOVING
                    r < 0.62f -> SegmentType.CURVED
                    r < 0.76f -> SegmentType.GAP
                    r < 0.90f -> SegmentType.CHALLENGE
                    else -> SegmentType.RECOVERY
                }
            }
            else -> {
                val r = rng.nextFloat()
                when {
                    r < 0.24f -> SegmentType.CHALLENGE
                    r < 0.46f -> SegmentType.PIT
                    r < 0.64f -> SegmentType.MOVING
                    r < 0.78f -> SegmentType.GAP
                    r < 0.90f -> SegmentType.CURVED
                    else -> SegmentType.RECOVERY
                }
            }
        }

        val finalType = if (chosen == lastType && (chosen == SegmentType.GAP || chosen == SegmentType.CHALLENGE || chosen == SegmentType.CURVED)) {
            SegmentType.OBSTACLE
        } else {
            chosen
        }

        lastType = finalType
        if (finalType == SegmentType.CHALLENGE || finalType == SegmentType.GAP || finalType == SegmentType.MOVING) {
            hardStreak++
        } else if (finalType == SegmentType.RECOVERY || finalType == SegmentType.STRAIGHT || finalType == SegmentType.REWARD) {
            hardStreak = (hardStreak - 1).coerceAtLeast(0)
        }
        return finalType
    }
}
