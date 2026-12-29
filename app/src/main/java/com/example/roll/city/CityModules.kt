package com.example.roll.city

/**
 * Reusable pooled urban environment modules attached to each streamed TrackSegment.
 * All lateral offsets are measured perpendicular to the road centerline:
 * - Playable center lane: ±2.2 m (kept strictly clear of all city modules)
 * - Outer boulevard asphalt + parking bays: ±2.2 m .. ±7.0 m (total boulevard width 14.0 m)
 * - Raised concrete sidewalks: ±7.0 m .. ±10.6 m (3.6 m wide)
 * - Building setback facade line: ±12.6 m .. ±18.0 m (open, spacious streetscape)
 */
object CityLayoutConstants {
    const val BOULEVARD_HALF_WIDTH = 7.0f      // 14.0 m total asphalt road width
    const val SIDEWALK_WIDTH = 3.6f            // 3.6 m wide sidewalks each side
    const val SIDEWALK_OUTER = BOULEVARD_HALF_WIDTH + SIDEWALK_WIDTH // 10.6 m
    const val SIDEWALK_HEIGHT = 0.16f          // Realistic concrete curb step
    const val PARKING_LANE_LATERAL = 5.45f     // Safely outside playable corridor
    const val TREE_LINE_LATERAL = 8.15f        // Landscaped tree verges on outer edge of sidewalk
    const val LAMP_LATERAL = 7.42f             // Curb-side street lamps
    const val MIN_BUILDING_SETBACK = 12.6f     // Guarantees open, non-claustrophobic street corridor
    const val LOD_DETAIL_DISTANCE = 74.0f      // Full detail inside 74m; simplified box LOD beyond
    const val MAX_LANDMARKS_AHEAD = 6
}

class StorefrontModule {
    var active = false
    var awningHeight = 3.2f
    var awningDepth = 1.4f
    val awningColor = FloatArray(3)
    var glowAmount = 0.25f

    fun reset() {
        active = false
        awningHeight = 3.2f
        awningDepth = 1.4f
        glowAmount = 0.25f
    }
}

class BuildingModule {
    var active = false
    var side = 1f           // -1 = screen LEFT, +1 = screen RIGHT
    var s = 0f              // longitudinal offset inside segment
    var lateral = 16f       // center lateral distance from road center
    var width = 8f          // perpendicular X depth
    var length = 11f        // along-road Z length
    var floors = 5
    var height = 16f
    var roofStyle = 0       // 0 = flat parapet, 1 = stepped penthouse, 2 = warm gabled cap
    var windowDensity = 1.0f
    var districtCode = 0
    val baseColor = FloatArray(3)
    val accentColor = FloatArray(3)
    val storefront = StorefrontModule()

    fun reset() {
        active = false
        storefront.reset()
    }
}

class TreeModule {
    var active = false
    var side = 1f
    var s = 0f
    var lateral = CityLayoutConstants.TREE_LINE_LATERAL
    var trunkHeight = 2.6f
    var canopyRadius = 1.6f
    var canopyHeight = 2.2f
    var swayPhase = 0f
    val foliageColor = FloatArray(3)

    fun reset() {
        active = false
    }
}

class StreetLampModule {
    var active = false
    var side = 1f
    var s = 0f
    var lateral = CityLayoutConstants.LAMP_LATERAL
    var poleHeight = 5.4f
    var armLength = 1.55f
    var isDoubleArm = false
    val lightColor = FloatArray(3)

    fun reset() {
        active = false
    }
}

class TrafficLightModule {
    var active = false
    var side = 1f
    var s = 0f
    var lateral = CityLayoutConstants.LAMP_LATERAL
    var poleHeight = 5.2f
    var armLength = 2.8f
    var phaseOffset = 0f

    fun reset() {
        active = false
    }
}

class ParkedCarModule {
    var active = false
    var side = 1f
    var s = 0f
    var lateral = CityLayoutConstants.PARKING_LANE_LATERAL
    var width = 1.82f
    var length = 4.15f
    var height = 1.42f
    var facingSign = 1f // +1 facing forward, -1 facing opposite
    var isSuv = false
    val bodyColor = FloatArray(3)

    fun reset() {
        active = false
    }
}

class StreetFurnitureModule {
    var active = false
    var side = 1f
    var s = 0f
    var lateral = 8.95f
    var isBusStop = false // true = glass bus stop shelter, false = wooden park bench
    val accentColor = FloatArray(3)

    fun reset() {
        active = false
    }
}

class SidewalkSegment {
    var hasLeftSidewalk = true
    var hasRightSidewalk = true
    var hasRiverRight = false
    var hasRiverLeft = false
    val concreteTint = FloatArray(3) { 0.58f }
    val foliageTint = FloatArray(3) { 0.20f }

    fun reset() {
        hasLeftSidewalk = true
        hasRightSidewalk = true
        hasRiverRight = false
        hasRiverLeft = false
    }
}

class LandmarkModule {
    var active = false
    var style = 0          // 0=spire, 1=clock tower, 2=cathedral dome, 3=glass supertall, 4=arched bridge
    var lateralOffset = 0f // wide spread across distant horizon
    var forwardOffset = 140f
    var width = 14f
    var depth = 14f
    var height = 48f
    val baseColor = FloatArray(3)
    val accentColor = FloatArray(3)

    fun reset() {
        active = false
    }
}

/**
 * Complete modular urban decoration bundle pooled per TrackSegment.
 * Zero allocations after initial pool creation.
 */
class CityRoadSegment {
    var boundSegmentId = -1
    var district: CityDistrict = CityDistrict.DOWNTOWN
    var secondaryDistrict: CityDistrict = CityDistrict.DOWNTOWN
    var districtBlend = 0f
    var hasCrosswalk = false
    var crosswalkS = 0f
    var roadHalfWidth = CityLayoutConstants.BOULEVARD_HALF_WIDTH

    val sidewalk = SidewalkSegment()

    val buildings = Array(MAX_BUILDINGS) { BuildingModule() }
    var buildingCount = 0

    val trees = Array(MAX_TREES) { TreeModule() }
    var treeCount = 0

    val lamps = Array(MAX_LAMPS) { StreetLampModule() }
    var lampCount = 0

    val trafficLights = Array(MAX_TRAFFIC_LIGHTS) { TrafficLightModule() }
    var trafficLightCount = 0

    val parkedCars = Array(MAX_CARS) { ParkedCarModule() }
    var parkedCarCount = 0

    val furniture = Array(MAX_FURNITURE) { StreetFurnitureModule() }
    var furnitureCount = 0

    fun reset() {
        boundSegmentId = -1
        hasCrosswalk = false
        crosswalkS = 0f
        sidewalk.reset()
        for (i in 0 until MAX_BUILDINGS) buildings[i].reset()
        buildingCount = 0
        for (i in 0 until MAX_TREES) trees[i].reset()
        treeCount = 0
        for (i in 0 until MAX_LAMPS) lamps[i].reset()
        lampCount = 0
        for (i in 0 until MAX_TRAFFIC_LIGHTS) trafficLights[i].reset()
        trafficLightCount = 0
        for (i in 0 until MAX_CARS) parkedCars[i].reset()
        parkedCarCount = 0
        for (i in 0 until MAX_FURNITURE) furniture[i].reset()
        furnitureCount = 0
    }

    companion object {
        const val MAX_BUILDINGS = 6
        const val MAX_TREES = 6
        const val MAX_LAMPS = 4
        const val MAX_TRAFFIC_LIGHTS = 2
        const val MAX_CARS = 4
        const val MAX_FURNITURE = 3
    }
}
