package com.example.roll.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScoreDao {
    @Query("SELECT * FROM high_scores ORDER BY distanceMeters DESC, timestampMs DESC LIMIT :limit")
    fun observeTopScores(limit: Int = 50): Flow<List<ScoreEntry>>

    @Query(
        "SELECT * FROM high_scores " +
            "WHERE locationId = :locationId " +
            "ORDER BY distanceMeters DESC, timestampMs DESC LIMIT :limit"
    )
    fun observeTopScoresForLocation(locationId: String, limit: Int = 50): Flow<List<ScoreEntry>>

    @Query(
        "SELECT * FROM high_scores " +
            "WHERE maxCombo > 0 " +
            "ORDER BY maxCombo DESC, comboBonusPoints DESC, distanceMeters DESC, timestampMs DESC " +
            "LIMIT :limit"
    )
    fun observeTopCombos(limit: Int = 50): Flow<List<ScoreEntry>>

    @Query(
        "SELECT * FROM high_scores " +
            "WHERE locationId = :locationId AND maxCombo > 0 " +
            "ORDER BY maxCombo DESC, comboBonusPoints DESC, distanceMeters DESC, timestampMs DESC " +
            "LIMIT :limit"
    )
    fun observeTopCombosForLocation(locationId: String, limit: Int = 50): Flow<List<ScoreEntry>>

    @Query(
        "SELECT locationId, MAX(distanceMeters) AS bestDistance, " +
            "COUNT(*) AS runCount, SUM(crystalsEarned) AS totalCrystals, " +
            "MAX(maxCombo) AS bestCombo " +
            "FROM high_scores GROUP BY locationId"
    )
    fun observeLocationBests(): Flow<List<LocationBestStats>>

    @Query("SELECT MAX(distanceMeters) FROM high_scores WHERE locationId = :locationId")
    suspend fun getBestForLocation(locationId: String): Int?

    @Query(
        "SELECT * FROM high_scores WHERE locationId = :locationId " +
            "ORDER BY distanceMeters DESC, timestampMs DESC LIMIT 1"
    )
    suspend fun getBestScoreEntryForLocation(locationId: String): ScoreEntry?

    @Query(
        "SELECT * FROM high_scores WHERE locationId = :locationId AND maxCombo > 0 " +
            "ORDER BY maxCombo DESC, comboBonusPoints DESC, timestampMs DESC LIMIT 1"
    )
    suspend fun getBestComboEntryForLocation(locationId: String): ScoreEntry?

    @Query("SELECT MAX(distanceMeters) FROM high_scores")
    suspend fun getGlobalBest(): Int?

    @Query("SELECT MAX(maxCombo) FROM high_scores")
    suspend fun getGlobalBestCombo(): Int?

    @Query("SELECT MAX(maxCombo) FROM high_scores WHERE locationId = :locationId")
    suspend fun getBestComboForLocation(locationId: String): Int?

    @Query("SELECT COUNT(*) FROM high_scores")
    suspend fun getTotalCount(): Int

    @Query(
        "SELECT COUNT(*) + 1 FROM high_scores " +
            "WHERE locationId = :locationId AND " +
            "(distanceMeters > :distance OR (distanceMeters = :distance AND timestampMs > :timestampMs))"
    )
    suspend fun getRankForLocation(locationId: String, distance: Int, timestampMs: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScore(entry: ScoreEntry): Long

    @Query(
        "DELETE FROM high_scores " +
            "WHERE locationId = :locationId " +
            "AND id NOT IN (" +
            "SELECT id FROM high_scores WHERE locationId = :locationId " +
            "ORDER BY distanceMeters DESC, timestampMs DESC LIMIT :keepPerLocation" +
            ") " +
            "AND id NOT IN (" +
            "SELECT id FROM high_scores WHERE locationId = :locationId AND maxCombo > 0 " +
            "ORDER BY maxCombo DESC, comboBonusPoints DESC, timestampMs DESC LIMIT :keepPerLocation" +
            ")"
    )
    suspend fun trimLocationEntries(locationId: String, keepPerLocation: Int = 50)

    @Query("DELETE FROM high_scores WHERE locationId = :locationId")
    suspend fun clearForLocation(locationId: String)

    @Query("DELETE FROM high_scores")
    suspend fun clearAll()
}
