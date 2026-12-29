package com.example

import com.example.roll.city.CityDistrict
import com.example.roll.city.CityLayoutConstants
import com.example.roll.city.CityStreamer
import com.example.roll.core.GameConfig
import com.example.roll.weather.WeatherStage
import com.example.roll.world.TrackGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CityEnvironmentUnitTest {

    @Test
    fun allFiveDistrictsCycleIndependentlyOfWeather() {
        assertEquals(CityDistrict.DOWNTOWN, CityDistrict.districtAt(0f))
        assertEquals(CityDistrict.RESIDENTIAL, CityDistrict.districtAt(450f))
        assertEquals(CityDistrict.OLD_TOWN, CityDistrict.districtAt(850f))
        assertEquals(CityDistrict.BUSINESS_DISTRICT, CityDistrict.districtAt(1250f))
        assertEquals(CityDistrict.RIVERSIDE, CityDistrict.districtAt(1650f))
        assertEquals(CityDistrict.DOWNTOWN, CityDistrict.districtAt(2000f))

        // At 2000m, city wraps to Downtown while weather is in Cold Morning (independent cycles!)
        assertEquals(CityDistrict.DOWNTOWN, CityDistrict.districtAt(2000f))
        assertEquals(WeatherStage.COLD_MORNING, WeatherStage.stageForDistance(2000f))
        assertNotEquals(CityDistrict.CYCLE_LENGTH_METERS, WeatherStage.CYCLE_LENGTH_METERS)
    }

    @Test
    fun buildingSetbacksAndParkedCarsKeepBoulevardSpaciousAndClearOfPlayableLane() {
        val track = TrackGenerator(seed = 2026L)
        track.reset(seed = 2026L, drawDistance = 160f)
        val streamer = CityStreamer(poolCapacity = 24)
        val playableHalf = GameConfig.ROAD_WIDTH_STANDARD * 0.5f

        for (seg in track.activeSegments) {
            val city = streamer.getOrBuild(seg, activeMinSegId = 0)
            assertEquals(14.0f, city.roadHalfWidth * 2f, 0.01f)
            assertTrue(city.sidewalk.hasLeftSidewalk && city.sidewalk.hasRightSidewalk)

            for (i in 0 until city.buildingCount) {
                val b = city.buildings[i]
                assertTrue("Building floors must be 3..8, got ${b.floors}", b.floors in 3..8)
                val frontEdge = b.lateral - b.width * 0.5f
                assertTrue(
                    "Building front facade ($frontEdge m) must stay >= ${CityLayoutConstants.MIN_BUILDING_SETBACK} m",
                    frontEdge >= CityLayoutConstants.MIN_BUILDING_SETBACK - 0.05f,
                )
            }

            for (i in 0 until city.parkedCarCount) {
                val c = city.parkedCars[i]
                val innerEdge = c.lateral - c.width * 0.5f
                assertTrue(
                    "Parked car inner edge ($innerEdge m) must stay completely outside playable lane ($playableHalf m)",
                    innerEdge > playableHalf + 1.5f,
                )
            }

            for (i in 0 until city.treeCount) {
                val t = city.trees[i]
                assertTrue(t.lateral > city.roadHalfWidth)
                assertTrue(t.lateral < CityLayoutConstants.SIDEWALK_OUTER)
            }
        }
    }

    @Test
    fun riversideDistrictExposesOpenWaterfrontAndLandmarksUpdate() {
        val streamer = CityStreamer(poolCapacity = 16)
        val track = TrackGenerator(seed = 99L)
        track.reset(seed = 99L, drawDistance = 120f)
        val seg = track.activeSegments.first()
        seg.startDistance = 1700f
        seg.id = 77

        val city = streamer.getOrBuild(seg, activeMinSegId = 70)
        assertEquals(CityDistrict.RIVERSIDE, city.district)
        assertTrue("Riverside should open river waterfront on one side", city.sidewalk.hasRiverRight)
        // Right waterfront side must not have blocking buildings
        for (i in 0 until city.buildingCount) {
            assertTrue("No buildings on waterfront side", city.buildings[i].side < 0f)
        }

        streamer.updateLandmarks(1700f)
        val bridgeFound = streamer.landmarks.any { it.active && it.style == 4 }
        assertTrue("Expected Riverside arched bridge landmark", bridgeFound)
    }

    @Test
    fun cameraConfigMatchesOpenBoulevardFraming() {
        assertTrue(GameConfig.CAMERA_DISTANCE in 7.5f..8.8f)
        assertTrue(GameConfig.CAMERA_HEIGHT in 4.0f..5.0f)
        assertTrue(GameConfig.CAMERA_FOV_BASE in 58f..64f)
    }
}
