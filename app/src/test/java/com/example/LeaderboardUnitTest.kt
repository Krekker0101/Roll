package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.roll.core.GameLocation
import com.example.roll.data.RollDatabase
import com.example.roll.data.ScoreRepository
import com.example.roll.systems.SaveManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LeaderboardUnitTest {

    private lateinit var context: Context
    private lateinit var db: RollDatabase
    private lateinit var repository: ScoreRepository
    private lateinit var saveManager: SaveManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, RollDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ScoreRepository(db.scoreDao(), maxEntriesPerLocation = 5)
        saveManager = SaveManager(context)
        saveManager.clearAllBests(GameLocation.entries.map { it.id })
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun recordsRunsOrderedByDistanceWithPerLocationFilteringAndRanking() = runTest {
        val r1 = repository.recordRun("pamir", 120, 4, "pearl", "OBSTACLE HIT", timestampMs = 1_000L)
        val r2 = repository.recordRun("pamir", 250, 9, "pearl", "FELL IN PIT", timestampMs = 2_000L)
        val r3 = repository.recordRun("nightcity", 180, 6, "graphite", "FELL IN SEWER", timestampMs = 3_000L)
        val r4 = repository.recordRun("pamir", 250, 11, "cobalt", "BEAM IMPACT", timestampMs = 4_000L)

        assertNotNull(r1)
        assertEquals(1, r1?.rankInLocation)
        assertEquals(1, r2?.rankInLocation)
        assertEquals(1, r3?.rankInLocation)
        assertEquals(1, r4?.rankInLocation) // tie broken by newer timestamp

        val allScores = repository.topScoresAll.first()
        assertEquals(4, allScores.size)
        assertEquals(listOf(250, 250, 180, 120), allScores.map { it.distanceMeters })
        assertEquals(4_000L, allScores.first().timestampMs)

        val pamirOnly = repository.observeTopScoresForLocation("pamir").first()
        assertEquals(3, pamirOnly.size)
        assertTrue(pamirOnly.all { it.locationId == "pamir" })

        val bestStats = repository.locationBests.first().associateBy { it.locationId }
        assertEquals(250, bestStats["pamir"]?.bestDistance)
        assertEquals(3, bestStats["pamir"]?.runCount)
        assertEquals(24, bestStats["pamir"]?.totalCrystals)
        assertEquals(180, bestStats["nightcity"]?.bestDistance)
        assertEquals(1, bestStats["nightcity"]?.runCount)
        assertEquals(250, repository.getGlobalBest())
    }

    @Test
    fun ignoresZeroDistanceZeroCrystalRuns() = runTest {
        val ignored = repository.recordRun("desert", 0, 0, "pearl", "FELL IN PIT")
        assertNull(ignored)
        assertTrue(repository.topScoresAll.first().isEmpty())
    }

    @Test
    fun pruningIsScopedPerLocationSoOtherLocationsKeepPersonalBests() = runTest {
        repository.recordRun("desert", 95, 2, "pearl", "", timestampMs = 100L)
        repeat(8) { idx ->
            repository.recordRun("pamir", 50 + idx * 10, 1, "pearl", "", timestampMs = 200L + idx)
        }
        val pamir = repository.observeTopScoresForLocation("pamir").first()
        val desert = repository.observeTopScoresForLocation("desert").first()
        assertEquals(5, pamir.size)
        assertEquals(120, pamir.first().distanceMeters)
        assertEquals(1, desert.size)
        assertEquals(95, desert.first().distanceMeters)
    }

    @Test
    fun legacyBestSeedsOnlyWhenDatabaseIsEmpty() = runTest {
        repository.seedLegacyBestIfEmpty(legacyBest = 310, defaultLocationId = "nordic")
        val afterSeed = repository.topScoresAll.first()
        assertEquals(1, afterSeed.size)
        assertEquals(310, afterSeed.first().distanceMeters)
        assertEquals("nordic", afterSeed.first().locationId)

        // Calling again must not duplicate
        repository.seedLegacyBestIfEmpty(legacyBest = 500, defaultLocationId = "pamir")
        assertEquals(1, repository.topScoresAll.first().size)
    }

    @Test
    fun saveManagerTracksGlobalVsLocationBestAndClearsAccurately() = runTest {
        val allIds = GameLocation.entries.map { it.id }

        val firstPamir = saveManager.saveRunResult("pamir", 200, 5)
        assertTrue(firstPamir.isNewGlobalBest)
        assertTrue(firstPamir.isNewLocationBest)
        assertEquals(200, saveManager.bestScore)
        assertEquals(200, saveManager.getBestScoreForLocation("pamir"))

        val firstCity = saveManager.saveRunResult("nightcity", 140, 3)
        assertFalse(firstCity.isNewGlobalBest)
        assertTrue(firstCity.isNewLocationBest)
        assertEquals(200, saveManager.bestScore)
        assertEquals(140, saveManager.getBestScoreForLocation("nightcity"))

        val secondCity = saveManager.saveRunResult("nightcity", 130, 1)
        assertFalse(secondCity.isNewGlobalBest)
        assertFalse(secondCity.isNewLocationBest)
        assertEquals(140, saveManager.getBestScoreForLocation("nightcity"))

        // Clearing Pamir recomputes global best from remaining locations (nightcity = 140)
        saveManager.clearLocationBest("pamir", allIds)
        assertEquals(0, saveManager.getBestScoreForLocation("pamir"))
        assertEquals(140, saveManager.bestScore)

        saveManager.clearAllBests(allIds)
        assertEquals(0, saveManager.bestScore)
        assertEquals(0, saveManager.getBestScoreForLocation("nightcity"))
        assertEquals(0, saveManager.bestCombo)
    }

    @Test
    fun recordsAndRanksTopComboStreaksAndPreservesThemDuringPruning() = runTest {
        repository.recordRun("pamir", 120, 2, "pearl", "", timestampMs = 100L, maxCombo = 9, comboBonusPoints = 780)
        repeat(8) { idx ->
            repository.recordRun(
                locationId = "pamir",
                distanceMeters = 300 + idx * 10,
                crystalsEarned = 3,
                ballId = "pearl",
                deathReason = "",
                timestampMs = 200L + idx,
                maxCombo = if (idx == 0) 4 else 1,
                comboBonusPoints = if (idx == 0) 190 else 25,
            )
        }
        repository.recordRun("nightcity", 150, 3, "cobalt", "", timestampMs = 500L, maxCombo = 12, comboBonusPoints = 1120)

        // Global top combos ordered descending across tracks
        val allCombos = repository.topCombosAll.first()
        assertEquals(12, allCombos.first().maxCombo)
        assertEquals("nightcity", allCombos.first().locationId)
        assertEquals(9, allCombos[1].maxCombo)
        assertEquals("pamir", allCombos[1].locationId)

        // Pruning kept the shorter distance pamir run because it holds the #1 combo streak
        val pamirBestCombo = repository.getBestComboEntryForLocation("pamir")
        assertNotNull(pamirBestCombo)
        assertEquals(9, pamirBestCombo?.maxCombo)
        assertEquals(780, pamirBestCombo?.comboBonusPoints)
        assertEquals(120, pamirBestCombo?.distanceMeters)

        val stats = repository.locationBests.first().associateBy { it.locationId }
        assertEquals(9, stats["pamir"]?.bestCombo)
        assertEquals(12, stats["nightcity"]?.bestCombo)
        assertEquals(12, repository.getGlobalBestCombo())
    }

    @Test
    fun cloudPayloadSanitizesPiiAndMatchesRulesSchema() {
        assertEquals("Roller", com.example.roll.cloud.sanitizePublicDisplayName("alice@example.com"))
        assertEquals("Roller", com.example.roll.cloud.sanitizePublicDisplayName("   "))
        assertEquals("Alex Rivera", com.example.roll.cloud.sanitizePublicDisplayName("Alex   Rivera"))
        assertEquals(40, com.example.roll.cloud.sanitizePublicDisplayName("A".repeat(60)).length)

        val createPayload = com.example.roll.cloud.CloudLeaderboardEntry.createPayload(
            userId = "uid123",
            displayName = "alice@example.com",
            locationId = "pamir",
            distanceMeters = 520,
            maxCombo = 7,
            comboBonusPoints = 410,
            crystalsEarned = 18,
            ballId = "pearl",
        )
        assertEquals("Roller", createPayload["displayName"])
        assertFalse(createPayload.containsKey("id"))
        assertFalse(createPayload.containsKey("email"))
        assertEquals(
            setOf(
                "userId", "displayName", "locationId", "distanceMeters",
                "maxCombo", "comboBonusPoints", "crystalsEarned", "ballId",
                "createdAt", "updatedAt",
            ),
            createPayload.keys,
        )

        val updatePayload = com.example.roll.cloud.CloudLeaderboardEntry.updatePayload(
            displayName = "Alex",
            distanceMeters = 620,
            maxCombo = 9,
            comboBonusPoints = 720,
            crystalsEarned = 22,
            ballId = "cobalt",
        )
        assertFalse(updatePayload.containsKey("userId"))
        assertFalse(updatePayload.containsKey("locationId"))
        assertFalse(updatePayload.containsKey("createdAt"))
        assertEquals(
            setOf(
                "displayName", "distanceMeters", "maxCombo",
                "comboBonusPoints", "crystalsEarned", "ballId", "updatedAt",
            ),
            updatePayload.keys,
        )
    }
}
