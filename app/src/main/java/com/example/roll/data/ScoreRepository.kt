package com.example.roll.data

import com.example.roll.core.BallSkin
import kotlinx.coroutines.flow.Flow

data class RecordedRunResult(
    val entryId: Long,
    val rankInLocation: Int,
)

/**
 * Repository abstracting local Room leaderboard persistence and safe per-location pruning.
 */
class ScoreRepository(
    private val scoreDao: ScoreDao,
    private val maxEntriesPerLocation: Int = 50,
) {
    val topScoresAll: Flow<List<ScoreEntry>> = scoreDao.observeTopScores(limit = 100)

    val topCombosAll: Flow<List<ScoreEntry>> = scoreDao.observeTopCombos(limit = 100)

    val locationBests: Flow<List<LocationBestStats>> = scoreDao.observeLocationBests()

    fun observeTopScoresForLocation(locationId: String): Flow<List<ScoreEntry>> =
        scoreDao.observeTopScoresForLocation(locationId = locationId, limit = maxEntriesPerLocation)

    fun observeTopCombosForLocation(locationId: String): Flow<List<ScoreEntry>> =
        scoreDao.observeTopCombosForLocation(locationId = locationId, limit = maxEntriesPerLocation)

    suspend fun recordRun(
        locationId: String,
        distanceMeters: Int,
        crystalsEarned: Int,
        ballId: String,
        deathReason: String,
        timestampMs: Long = System.currentTimeMillis(),
        maxCombo: Int = 0,
        comboBonusPoints: Int = 0,
    ): RecordedRunResult? {
        if (distanceMeters <= 0 && crystalsEarned <= 0 && maxCombo <= 0) return null
        val entry = ScoreEntry(
            locationId = locationId,
            distanceMeters = distanceMeters,
            crystalsEarned = crystalsEarned,
            ballId = ballId,
            deathReason = deathReason,
            timestampMs = timestampMs,
            maxCombo = maxCombo.coerceAtLeast(0),
            comboBonusPoints = comboBonusPoints.coerceAtLeast(0),
        )
        val id = scoreDao.insertScore(entry)
        val rank = scoreDao.getRankForLocation(locationId, distanceMeters, timestampMs)
        scoreDao.trimLocationEntries(locationId, maxEntriesPerLocation)
        return RecordedRunResult(entryId = id, rankInLocation = rank)
    }

    /**
     * One-time migration helper so players who already had a personal best in SharedPreferences
     * immediately see it in their local leaderboard.
     */
    suspend fun seedLegacyBestIfEmpty(legacyBest: Int, defaultLocationId: String) {
        if (legacyBest <= 0) return
        if (scoreDao.getTotalCount() == 0) {
            scoreDao.insertScore(
                ScoreEntry(
                    locationId = defaultLocationId,
                    distanceMeters = legacyBest,
                    crystalsEarned = 0,
                    ballId = BallSkin.ALL.first().id,
                    deathReason = "",
                ),
            )
        }
    }

    suspend fun getGlobalBest(): Int = scoreDao.getGlobalBest() ?: 0

    suspend fun getBestForLocation(locationId: String): Int = scoreDao.getBestForLocation(locationId) ?: 0

    suspend fun getBestScoreEntryForLocation(locationId: String): ScoreEntry? =
        scoreDao.getBestScoreEntryForLocation(locationId)

    suspend fun getBestComboEntryForLocation(locationId: String): ScoreEntry? =
        scoreDao.getBestComboEntryForLocation(locationId)

    suspend fun getGlobalBestCombo(): Int = scoreDao.getGlobalBestCombo() ?: 0

    suspend fun getBestComboForLocation(locationId: String): Int =
        scoreDao.getBestComboForLocation(locationId) ?: 0

    suspend fun clearLocation(locationId: String) {
        scoreDao.clearForLocation(locationId)
    }

    suspend fun clearAll() {
        scoreDao.clearAll()
    }
}
