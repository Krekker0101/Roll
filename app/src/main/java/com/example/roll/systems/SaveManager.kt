package com.example.roll.systems

import android.content.Context
import android.content.SharedPreferences
import com.example.roll.core.BallSkin
import com.example.roll.core.BallTexture
import com.example.roll.core.BallTrail
import com.example.roll.core.DailyChallenge
import com.example.roll.core.QualityProfile
import kotlin.math.roundToInt

class SaveManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var bestScore: Int
        get() = prefs.getInt(KEY_BEST_SCORE, 0)
        set(value) { prefs.edit().putInt(KEY_BEST_SCORE, value).apply() }

    var bestCombo: Int
        get() = prefs.getInt(KEY_BEST_COMBO, 0)
        set(value) { prefs.edit().putInt(KEY_BEST_COMBO, value.coerceAtLeast(0)).apply() }

    var totalCrystals: Int
        get() = prefs.getInt(KEY_CRYSTALS, 0)
        set(value) { prefs.edit().putInt(KEY_CRYSTALS, value.coerceAtLeast(0)).apply() }

    var selectedBallId: String
        get() = prefs.getString(KEY_SELECTED_BALL, BallSkin.ALL.first().id) ?: BallSkin.ALL.first().id
        set(value) { prefs.edit().putString(KEY_SELECTED_BALL, value).apply() }

    var sfxEnabled: Boolean
        get() = prefs.getBoolean(KEY_SFX_ENABLED, true)
        set(value) { prefs.edit().putBoolean(KEY_SFX_ENABLED, value).apply() }

    var musicEnabled: Boolean
        get() = prefs.getBoolean(KEY_MUSIC_ENABLED, true)
        set(value) { prefs.edit().putBoolean(KEY_MUSIC_ENABLED, value).apply() }

    var sfxVolume: Float
        get() = prefs.getFloat(KEY_SFX_VOLUME, 1.0f).coerceIn(0f, 1f)
        set(value) { prefs.edit().putFloat(KEY_SFX_VOLUME, value.coerceIn(0f, 1f)).apply() }

    var musicVolume: Float
        get() = prefs.getFloat(KEY_MUSIC_VOLUME, 1.0f).coerceIn(0f, 1f)
        set(value) { prefs.edit().putFloat(KEY_MUSIC_VOLUME, value.coerceIn(0f, 1f)).apply() }

    var sensitivity: Float
        get() = prefs.getFloat(KEY_SENSITIVITY, 1.0f).coerceIn(0.6f, 1.6f)
        set(value) { prefs.edit().putFloat(KEY_SENSITIVITY, value.coerceIn(0.6f, 1.6f)).apply() }

    private val defaultQualityProfile: QualityProfile = QualityProfile.detectRecommended(context.applicationContext)

    var qualityProfile: QualityProfile
        get() {
            val saved = prefs.getString(KEY_QUALITY, null)
            return if (saved != null) QualityProfile.fromId(saved) else defaultQualityProfile
        }
        set(value) { prefs.edit().putString(KEY_QUALITY, value.id).apply() }

    var selectedLocationId: String
        get() = prefs.getString(KEY_LOCATION, com.example.roll.core.GameLocation.NORDIC_MIST.id)
            ?: com.example.roll.core.GameLocation.NORDIC_MIST.id
        set(value) { prefs.edit().putString(KEY_LOCATION, value).apply() }

    var hapticsEnabled: Boolean
        get() = prefs.getBoolean(KEY_HAPTICS, true)
        set(value) { prefs.edit().putBoolean(KEY_HAPTICS, value).apply() }

    var weatherEnabled: Boolean
        get() = prefs.getBoolean(KEY_WEATHER_ENABLED, true)
        set(value) { prefs.edit().putBoolean(KEY_WEATHER_ENABLED, value).apply() }

    var scorePoints: Int
        get() {
            if (!prefs.getBoolean(KEY_SCORE_POINTS_SEEDED, false)) {
                val seeded = prefs.getInt(KEY_BEST_SCORE, 0).coerceAtLeast(0)
                prefs.edit()
                    .putInt(KEY_SCORE_POINTS, seeded)
                    .putBoolean(KEY_SCORE_POINTS_SEEDED, true)
                    .apply()
                return seeded
            }
            return prefs.getInt(KEY_SCORE_POINTS, 0).coerceAtLeast(0)
        }
        set(value) {
            prefs.edit()
                .putInt(KEY_SCORE_POINTS, value.coerceAtLeast(0))
                .putBoolean(KEY_SCORE_POINTS_SEEDED, true)
                .apply()
        }

    var selectedTextureId: String
        get() = prefs.getString(KEY_SELECTED_TEXTURE, BallTexture.ALL.first().id) ?: BallTexture.ALL.first().id
        set(value) { prefs.edit().putString(KEY_SELECTED_TEXTURE, value).apply() }

    var selectedTrailId: String
        get() = prefs.getString(KEY_SELECTED_TRAIL, BallTrail.ALL.first().id) ?: BallTrail.ALL.first().id
        set(value) { prefs.edit().putString(KEY_SELECTED_TRAIL, value).apply() }

    fun getUnlockedBalls(): Set<String> {
        val saved = prefs.getStringSet(KEY_UNLOCKED_BALLS, null)
        return if (saved.isNullOrEmpty()) setOf(BallSkin.ALL.first().id) else saved.toSet()
    }

    fun unlockBall(id: String) {
        val next = getUnlockedBalls().toMutableSet()
        next.add(id)
        prefs.edit().putStringSet(KEY_UNLOCKED_BALLS, next).apply()
    }

    fun getUnlockedTextures(): Set<String> {
        val saved = prefs.getStringSet(KEY_UNLOCKED_TEXTURES, null)
        return if (saved.isNullOrEmpty()) setOf(BallTexture.ALL.first().id) else saved.toSet()
    }

    fun unlockTexture(id: String) {
        val next = getUnlockedTextures().toMutableSet()
        next.add(id)
        prefs.edit().putStringSet(KEY_UNLOCKED_TEXTURES, next).apply()
    }

    fun getUnlockedTrails(): Set<String> {
        val saved = prefs.getStringSet(KEY_UNLOCKED_TRAILS, null)
        return if (saved.isNullOrEmpty()) setOf(BallTrail.ALL.first().id) else saved.toSet()
    }

    fun unlockTrail(id: String) {
        val next = getUnlockedTrails().toMutableSet()
        next.add(id)
        prefs.edit().putStringSet(KEY_UNLOCKED_TRAILS, next).apply()
    }

    fun spendScorePoints(amount: Int): Boolean {
        if (amount <= 0) return true
        val current = scorePoints
        if (current < amount) return false
        scorePoints = current - amount
        return true
    }

    fun addCrystals(amount: Int): Int {
        if (amount <= 0) return totalCrystals
        val updated = totalCrystals + amount
        totalCrystals = updated
        return updated
    }

    data class RunSaveResult(
        val isNewGlobalBest: Boolean,
        val isNewLocationBest: Boolean,
        val globalBest: Int,
        val locationBest: Int,
    )

    fun getBestScoreForLocation(locationId: String): Int =
        prefs.getInt(locationBestKey(locationId), 0)

    fun setBestScoreForLocation(locationId: String, score: Int) {
        prefs.edit().putInt(locationBestKey(locationId), score.coerceAtLeast(0)).apply()
    }

    fun getAllLocationBests(locationIds: Iterable<String>): Map<String, Int> =
        locationIds.associateWith { getBestScoreForLocation(it) }

    fun clearLocationBest(locationId: String, allLocationIds: Iterable<String>) {
        val editor = prefs.edit()
        editor.remove(locationBestKey(locationId))
        val newGlobal = allLocationIds
            .filter { it != locationId }
            .maxOfOrNull { getBestScoreForLocation(it) } ?: 0
        editor.putInt(KEY_BEST_SCORE, newGlobal)
        editor.apply()
    }

    fun clearAllBests(allLocationIds: Iterable<String>) {
        val editor = prefs.edit()
        editor.putInt(KEY_BEST_SCORE, 0)
        editor.putInt(KEY_BEST_COMBO, 0)
        allLocationIds.forEach { editor.remove(locationBestKey(it)) }
        editor.apply()
    }

    fun saveRunResult(
        locationId: String,
        distance: Int,
        earnedCrystals: Int,
        bonusPoints: Int = 0,
    ): RunSaveResult {
        val currentPoints = scorePoints
        val editor = prefs.edit()
        val prevGlobal = bestScore
        val prevLocation = getBestScoreForLocation(locationId)
        val isNewGlobal = distance > prevGlobal
        val isNewLocation = distance > prevLocation
        val nextGlobal = if (isNewGlobal) distance else prevGlobal
        val nextLocation = if (isNewLocation) distance else prevLocation
        if (isNewGlobal) editor.putInt(KEY_BEST_SCORE, distance)
        if (isNewLocation) editor.putInt(locationBestKey(locationId), distance)
        if (earnedCrystals > 0) editor.putInt(KEY_CRYSTALS, totalCrystals + earnedCrystals)
        val earnedPoints = distance.coerceAtLeast(0) + bonusPoints.coerceAtLeast(0)
        if (earnedPoints > 0) {
            editor.putInt(KEY_SCORE_POINTS, currentPoints + earnedPoints)
            editor.putBoolean(KEY_SCORE_POINTS_SEEDED, true)
        }
        editor.apply()
        return RunSaveResult(
            isNewGlobalBest = isNewGlobal,
            isNewLocationBest = isNewLocation,
            globalBest = nextGlobal,
            locationBest = nextLocation,
        )
    }

    fun saveRunResult(distance: Int, earnedCrystals: Int): Boolean =
        saveRunResult(selectedLocationId, distance, earnedCrystals).isNewGlobalBest

    data class DailyProgress(
        val dayKey: String,
        val bestDistance: Int,
        val bestScore: Int,
        val completed: Boolean,
        val streak: Int,
    )

    data class DailySaveResult(
        val multipliedPoints: Int,
        val bonusPoints: Int,
        val bonusCrystals: Int,
        val totalCrystalsAwarded: Int,
        val isNewDailyBest: Boolean,
        val completedNow: Boolean,
        val progress: DailyProgress,
        val locationSave: RunSaveResult,
    )

    fun getDailyProgress(dayKey: String, yesterdayKey: String = DailyChallenge.yesterdayKey()): DailyProgress {
        val storedKey = prefs.getString(KEY_DAILY_KEY, null)
        val lastCompletedKey = prefs.getString(KEY_DAILY_LAST_COMPLETED_KEY, null)
        val rawStreak = prefs.getInt(KEY_DAILY_STREAK, 0)
        val activeStreak = if (lastCompletedKey == dayKey || lastCompletedKey == yesterdayKey) rawStreak else 0
        if (storedKey != dayKey) {
            return DailyProgress(
                dayKey = dayKey,
                bestDistance = 0,
                bestScore = 0,
                completed = false,
                streak = activeStreak,
            )
        }
        return DailyProgress(
            dayKey = dayKey,
            bestDistance = prefs.getInt(KEY_DAILY_BEST_DISTANCE, 0),
            bestScore = prefs.getInt(KEY_DAILY_BEST_SCORE, 0),
            completed = prefs.getBoolean(KEY_DAILY_COMPLETED, false),
            streak = activeStreak,
        )
    }

    fun recordDailyRun(
        challenge: DailyChallenge,
        distance: Int,
        runCrystals: Int,
        yesterdayKey: String = DailyChallenge.yesterdayKey(),
        bonusPoints: Int = 0,
    ): DailySaveResult {
        val currentPoints = scorePoints
        val prevProgress = getDailyProgress(challenge.dayKey, yesterdayKey)
        val multipliedPoints = (distance * challenge.scoreMultiplier).roundToInt().coerceAtLeast(0)
        val multipliedCrystals = (runCrystals * challenge.crystalMultiplier).coerceAtLeast(0)
        val reachedGoal = distance >= challenge.targetDistanceMeters
        val completedNow = reachedGoal && !prevProgress.completed
        val bonusPts = if (completedNow) challenge.bonusPoints else 0
        val bonusCrys = if (completedNow) challenge.bonusCrystals else 0
        val totalPts = multipliedPoints + bonusPts + bonusPoints.coerceAtLeast(0)
        val totalCrys = multipliedCrystals + bonusCrys

        val nextBestDist = maxOf(prevProgress.bestDistance, distance)
        val nextBestScore = maxOf(prevProgress.bestScore, multipliedPoints)
        val isNewDailyBest = multipliedPoints > prevProgress.bestScore
        val nextCompleted = prevProgress.completed || completedNow
        val nextStreak = if (completedNow) {
            val lastCompletedKey = prefs.getString(KEY_DAILY_LAST_COMPLETED_KEY, null)
            if (lastCompletedKey == yesterdayKey) prevProgress.streak + 1 else 1
        } else {
            prevProgress.streak
        }

        val prevGlobal = bestScore
        val prevLocation = getBestScoreForLocation(challenge.location.id)
        val isNewGlobal = distance > prevGlobal
        val isNewLocation = distance > prevLocation

        val editor = prefs.edit()
        if (isNewGlobal) editor.putInt(KEY_BEST_SCORE, distance)
        if (isNewLocation) editor.putInt(locationBestKey(challenge.location.id), distance)
        if (totalCrys > 0) editor.putInt(KEY_CRYSTALS, totalCrystals + totalCrys)
        if (totalPts > 0) {
            editor.putInt(KEY_SCORE_POINTS, currentPoints + totalPts)
            editor.putBoolean(KEY_SCORE_POINTS_SEEDED, true)
        }
        editor.putString(KEY_DAILY_KEY, challenge.dayKey)
        editor.putInt(KEY_DAILY_BEST_DISTANCE, nextBestDist)
        editor.putInt(KEY_DAILY_BEST_SCORE, nextBestScore)
        editor.putBoolean(KEY_DAILY_COMPLETED, nextCompleted)
        if (completedNow) {
            editor.putInt(KEY_DAILY_STREAK, nextStreak)
            editor.putString(KEY_DAILY_LAST_COMPLETED_KEY, challenge.dayKey)
        }
        editor.apply()

        val nextProgress = DailyProgress(
            dayKey = challenge.dayKey,
            bestDistance = nextBestDist,
            bestScore = nextBestScore,
            completed = nextCompleted,
            streak = nextStreak,
        )
        return DailySaveResult(
            multipliedPoints = multipliedPoints,
            bonusPoints = bonusPts,
            bonusCrystals = bonusCrys,
            totalCrystalsAwarded = totalCrys,
            isNewDailyBest = isNewDailyBest,
            completedNow = completedNow,
            progress = nextProgress,
            locationSave = RunSaveResult(
                isNewGlobalBest = isNewGlobal,
                isNewLocationBest = isNewLocation,
                globalBest = if (isNewGlobal) distance else prevGlobal,
                locationBest = if (isNewLocation) distance else prevLocation,
            ),
        )
    }

    companion object {
        private const val PREFS_NAME = "roll_game_prefs"
        private const val KEY_BEST_SCORE = "best_score"
        private const val KEY_BEST_COMBO = "best_combo"
        private const val KEY_BEST_LOCATION_PREFIX = "best_score_loc_"
        private const val KEY_CRYSTALS = "total_crystals"
        private const val KEY_SCORE_POINTS = "score_points"
        private const val KEY_SCORE_POINTS_SEEDED = "score_points_seeded"
        private const val KEY_SELECTED_BALL = "selected_ball"
        private const val KEY_UNLOCKED_BALLS = "unlocked_balls"
        private const val KEY_SELECTED_TEXTURE = "selected_texture"
        private const val KEY_UNLOCKED_TEXTURES = "unlocked_textures"
        private const val KEY_SELECTED_TRAIL = "selected_trail"
        private const val KEY_UNLOCKED_TRAILS = "unlocked_trails"
        private const val KEY_SFX_ENABLED = "sfx_enabled"
        private const val KEY_MUSIC_ENABLED = "music_enabled"
        private const val KEY_SFX_VOLUME = "sfx_volume"
        private const val KEY_MUSIC_VOLUME = "music_volume"
        private const val KEY_SENSITIVITY = "sensitivity"
        private const val KEY_QUALITY = "quality_profile"
        private const val KEY_LOCATION = "selected_location"
        private const val KEY_HAPTICS = "haptics_enabled"
        private const val KEY_WEATHER_ENABLED = "weather_enabled"
        private const val KEY_DAILY_KEY = "daily_key"
        private const val KEY_DAILY_BEST_DISTANCE = "daily_best_distance"
        private const val KEY_DAILY_BEST_SCORE = "daily_best_score"
        private const val KEY_DAILY_COMPLETED = "daily_completed"
        private const val KEY_DAILY_STREAK = "daily_streak"
        private const val KEY_DAILY_LAST_COMPLETED_KEY = "daily_last_completed_key"

        private fun locationBestKey(locationId: String): String = "$KEY_BEST_LOCATION_PREFIX$locationId"
    }
}
