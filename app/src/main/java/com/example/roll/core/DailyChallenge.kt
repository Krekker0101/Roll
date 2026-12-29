package com.example.roll.core

import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

enum class TrackModifier(
    val id: String,
    val title: String,
    val shortLabel: String,
    val description: String,
    val bonusAdd: Float,
) {
    HYPER_PACE(
        id = "hyper_pace",
        title = "Hyper Pace",
        shortLabel = "FAST",
        description = "Higher top speed & faster acceleration",
        bonusAdd = 0.5f,
    ),
    NO_CURBS(
        id = "no_curbs",
        title = "Open Edge",
        shortLabel = "NO CURBS",
        description = "No side guard rails past the launch zone",
        bonusAdd = 0.6f,
    ),
    NARROW_RIDGE(
        id = "narrow_ridge",
        title = "Narrow Ridge",
        shortLabel = "NARROW",
        description = "Tighter bridge lanes test your precision",
        bonusAdd = 0.5f,
    ),
    CROSSWIND(
        id = "crosswind",
        title = "Crosswind",
        shortLabel = "WIND",
        description = "Steady pulsing gusts push the ball sideways",
        bonusAdd = 0.4f,
    ),
    HAZARD_SURGE(
        id = "hazard_surge",
        title = "Hazard Rush",
        shortLabel = "HAZARDS",
        description = "More pits, moving walls, and gaps sooner",
        bonusAdd = 0.5f,
    ),
    SLICK_ROAD(
        id = "slick_road",
        title = "Slick Surface",
        shortLabel = "DRIFT",
        description = "Lower grip for lively sweeping carves",
        bonusAdd = 0.4f,
    ),
}

data class DailyChallenge(
    val dayKey: String,
    val dateLabel: String,
    val title: String,
    val seed: Long,
    val location: GameLocation,
    val modifiers: List<TrackModifier>,
    val scoreMultiplier: Float,
    val crystalMultiplier: Int,
    val targetDistanceMeters: Int,
    val bonusPoints: Int,
    val bonusCrystals: Int,
) {
    val modifierSet: Set<TrackModifier> = modifiers.toSet()

    fun formattedMultiplier(): String {
        val rounded = (scoreMultiplier * 10f).roundToInt() / 10f
        return String.format(Locale.US, "%.1f×", rounded)
    }

    companion object {
        private val TITLES = listOf(
            "Ridge Sprint",
            "Gale Crossing",
            "Edge Trial",
            "Drift Line",
            "Iron Gauntlet",
            "Horizon Dash",
            "Canyon Rush",
        )

        private val MONTHS = arrayOf(
            "JAN", "FEB", "MAR", "APR", "MAY", "JUN",
            "JUL", "AUG", "SEP", "OCT", "NOV", "DEC",
        )

        private val TARGET_STEPS = intArrayOf(220, 260, 300, 340, 380)

        fun todayKey(calendar: Calendar = Calendar.getInstance()): String {
            val y = calendar.get(Calendar.YEAR)
            val m = calendar.get(Calendar.MONTH) + 1
            val d = calendar.get(Calendar.DAY_OF_MONTH)
            return String.format(Locale.US, "%04d%02d%02d", y, m, d)
        }

        fun yesterdayKey(calendar: Calendar = Calendar.getInstance()): String {
            val cal = calendar.clone() as Calendar
            cal.add(Calendar.DAY_OF_YEAR, -1)
            return todayKey(cal)
        }

        fun today(calendar: Calendar = Calendar.getInstance()): DailyChallenge {
            val key = todayKey(calendar)
            val monthIdx = calendar.get(Calendar.MONTH).coerceIn(0, 11)
            val day = calendar.get(Calendar.DAY_OF_MONTH)
            val dateLabel = "${MONTHS[monthIdx]} $day"
            return forDayKey(key, dateLabel)
        }

        fun forDayKey(dayKey: String, dateLabel: String = dayKey): DailyChallenge {
            val numeric = dayKey.toLongOrNull() ?: 20260101L
            val seed = (numeric * 6364136223846793005L) xor 0x2545F4914F6CDD1DL
            val rng = Random(seed)

            val locations = GameLocation.entries
            val locIdx = ((numeric + rng.nextInt(locations.size)).toInt() and 0x7FFFFFFF) % locations.size
            val location = locations[locIdx]

            val pool = TrackModifier.entries.toMutableList()
            val first = pool.removeAt(rng.nextInt(pool.size))
            // Keep Hyper Pace + No Curbs + Narrow Ridge balanced: pick any distinct second modifier
            val second = pool.removeAt(rng.nextInt(pool.size))
            val modifiers = listOf(first, second)

            val rawMult = 1.0f + modifiers.sumOf { it.bonusAdd.toDouble() }.toFloat()
            val scoreMultiplier = ((rawMult * 10f).roundToInt() / 10f)
            val targetDistance = TARGET_STEPS[rng.nextInt(TARGET_STEPS.size)]
            val title = TITLES[rng.nextInt(TITLES.size)]

            return DailyChallenge(
                dayKey = dayKey,
                dateLabel = dateLabel,
                title = title,
                seed = seed,
                location = location,
                modifiers = modifiers,
                scoreMultiplier = scoreMultiplier,
                crystalMultiplier = 2,
                targetDistanceMeters = targetDistance,
                bonusPoints = 250,
                bonusCrystals = 20,
            )
        }
    }
}
