package com.example.roll.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local Room entity storing completed runs for global and per-location leaderboards.
 */
@Entity(
    tableName = "high_scores",
    indices = [
        Index(value = ["locationId", "distanceMeters"]),
        Index(value = ["distanceMeters"]),
        Index(value = ["maxCombo"]),
        Index(value = ["locationId", "maxCombo"]),
    ],
)
data class ScoreEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val locationId: String,
    val distanceMeters: Int,
    val crystalsEarned: Int,
    val ballId: String,
    val deathReason: String = "",
    val timestampMs: Long = System.currentTimeMillis(),
    val maxCombo: Int = 0,
    val comboBonusPoints: Int = 0,
)

/**
 * Aggregated personal best & participation stats for a single location.
 */
data class LocationBestStats(
    val locationId: String,
    val bestDistance: Int,
    val runCount: Int,
    val totalCrystals: Int,
    val bestCombo: Int = 0,
)
